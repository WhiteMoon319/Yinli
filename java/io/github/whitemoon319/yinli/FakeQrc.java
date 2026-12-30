package io.github.whitemoon319.yinli;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 假逐字：把只有行级时间轴的 LRC 合成出字级时间，输出 QQ 音乐的 QRC 文本格式。
 *
 * <p>QQ `com.lyricengine.qrc.b` 的 QRC 明文格式（与网易云 YRC 相反，文字在前）：
 * <pre>
 * [行起点ms,行时长ms]词(字起点ms,字时长ms)版(字起点,字时长)...
 * </pre>
 * 行时长来自下一行起点或估算；中文/假名按字，拉丁文字按估算音节，标点与空白只占很短的过渡。
 * 只用于没有真实逐字（yrc/QRC/KRC）的歌，属于近似动画时间，不保证唱到每个字的精确时刻。
 */
final class FakeQrc {

    // Only numeric YRC markers split words. Parenthesized text belongs to the lyric.
    static final Pattern YRC_WORD = Pattern.compile("\\(\\s*[+-]?\\d+\\s*,\\s*[+-]?\\d+\\s*(?:,[^()]*+)?\\)");

    private static final Pattern TIME_TAG =
            Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern OFFSET_TAG =
            Pattern.compile("\\[offset\\s*:\\s*([+-]?\\d+)]", Pattern.CASE_INSENSITIVE);

    /** 每个音节/汉字的大致时长。标点和空白只使用很小权重，不再按唱字分摊。 */
    private static final double MS_PER_WEIGHT = 330.0;
    private static final double LATIN_SYLLABLE_WEIGHT = 1.45;
    private static final double FINAL_VOCAL_BOOST = 1.25;
    private static final double MAX_LINE_STRETCH = 1.35;
    private static final long MAX_LAST_LINE_MS = 8000L;
    /** 单字虚词通常比实词短；整行空间不足时仍会统一压缩。 */
    private static final String SHORT_PARTICLES = "的了着吗呢吧啊呀哦嗯嘛啦呗么";

    private FakeQrc() {}

    static final class Wt {
        final String text;
        final long start;
        final long dur;

        Wt(String text, long start, long dur) {
            this.text = text;
            this.start = start;
            this.dur = dur;
        }
    }

    static final class Ln {
        final String text;
        final long start;
        final long end;
        final List<Wt> words;

        Ln(String text, long start, long end, List<Wt> words) {
            this.text = text;
            this.start = start;
            this.end = end;
            this.words = words;
        }
    }

    static final class Raw {
        final long start;
        final String text;

        // Absolute word stamps refer to the first occurrence of a repeated line.
        final long wordOffset;

        Raw(long start, String text, long wordOffset) {
            this.wordOffset = wordOffset;
            this.start = start;
            this.text = text;
        }
    }

    // Translation and pronunciation only need timestamps, never estimated words.
    static List<Raw> timedText(String lrc) {
        long offset = 0;
        Matcher om = OFFSET_TAG.matcher(lrc);
        if (om.find()) {
            try {
                offset = Long.parseLong(om.group(1));
            } catch (Throwable ignored) {
            }
        }

        ArrayList<Raw> raws = new ArrayList<>();
        long expanded = 0;
        for (String rawLine : lrc.split("\\r?\\n")) {
            String line = rawLine;
            if (line == null) continue;
            Matcher m = TIME_TAG.matcher(line);
            ArrayList<Long> times = new ArrayList<>();
            int lastEnd = 0;
            while (m.find()) {
                Long ts = parseTime(m);
                if (ts != null) times.add(ts);
                lastEnd = m.end();
            }
            if (times.isEmpty()) continue;
            String text = line.substring(lastEnd).trim();
            if (text.isEmpty()) continue;
            // A repeated timestamp expands the same text into multiple word timelines.
            expanded += (long) times.size() * text.length();
            if (expanded > 420_000 || raws.size() + times.size() > 6000) return new ArrayList<>();
            for (Long ts : times) raws.add(new Raw(ts + offset, text, offset + ts - times.get(0)));
        }

        raws.sort(Comparator.comparingLong(r -> r.start));

        // 去掉完全重复的（同时间同文本）
        ArrayList<Raw> uniq = new ArrayList<>();
        for (Raw r : raws) {
            if (!uniq.isEmpty()) {
                Raw p = uniq.get(uniq.size() - 1);
                if (p.start == r.start && p.text.equals(r.text)) continue;
            }
            uniq.add(r);
        }
        return uniq;
    }

    /** 把 LRC 文本解析成带假逐字的行列表；没有任何时间行时返回空列表。 */
    static List<Ln> fromLrc(String lrc, long songDurationMs) {
        ArrayList<Ln> out = new ArrayList<>();
        if (lrc == null) return out;
        try {
            List<Raw> uniq = timedText(lrc);
            int n = uniq.size();
            for (int i = 0; i < n; i++) {
                Raw cur = uniq.get(i);
                List<String> toks = tokenize(cur.text);
                if (toks.isEmpty()) continue;
                double[] weights = new double[toks.size()];
                double totalW = 0;
                int finalVocal = -1;
                for (int j = 0; j < toks.size(); j++) {
                    double value = weight(toks.get(j));
                    weights[j] = value > 0 ? value : 0.01;
                    totalW += weights[j];
                    if (hasVowelOrDigit(toks.get(j))) finalVocal = j;
                }
                // 句尾真正发声的词通常多拖一点；尾标点不计入。
                if (finalVocal >= 0) {
                    double original = weights[finalVocal];
                    weights[finalVocal] = original * FINAL_VOCAL_BOOST;
                    totalW += weights[finalVocal] - original;
                }
                if (totalW <= 0) {
                    totalW = toks.size();
                    for (int j = 0; j < weights.length; j++) weights[j] = 1.0;
                }

                long est = Math.round(totalW * MS_PER_WEIGHT);
                if (est < 500) est = 500;

                long end;
                long nextStart = nextDistinctStart(uniq, i);
                if (nextStart > cur.start) {
                    long gap = nextStart - cur.start;
                    long target;
                    if (gap < est) {
                        target = gap; // dense line: use available time
                    } else {
                        // Leave some breath before the next line, but don't drag a short line
                        // through a long instrumental pause. This also lets line tempo vary.
                        long upper = Math.round(est * MAX_LINE_STRETCH);
                        long stretch = Math.round(gap * 0.88);
                        target = Math.max(est, Math.min(stretch, upper));
                        target = Math.min(target, gap);
                    }
                    end = cur.start + Math.max(1, target);
                    if (end <= cur.start) end = cur.start + Math.max(1, Math.min(gap, 600));
                } else {
                    long remain = songDurationMs > cur.start ? songDurationMs - cur.start : 0;
                    long cap = remain > 0 ? Math.min(remain, est) : est;
                    if (cap > MAX_LAST_LINE_MS) cap = MAX_LAST_LINE_MS;
                    end = cur.start + Math.max(cap, 300);
                }

                ArrayList<Wt> words = new ArrayList<>(toks.size());
                long span = Math.max(1, end - cur.start);
                double acc = 0;
                for (int j = 0; j < toks.size(); j++) {
                    String tok = toks.get(j);
                    long ws = cur.start + (long) Math.floor(span * acc / totalW + 1e-9);
                    acc += weights[j];
                    long we = (j == toks.size() - 1)
                            ? end
                            : cur.start + (long) Math.floor(span * acc / totalW + 1e-9);
                    if (we <= ws) we = ws + 1;
                    words.add(new Wt(tok, ws, we - ws));
                }
                out.add(new Ln(cur.text, cur.start, end, words));
            }
        } catch (Throwable t) {
            Utils.log("FakeQrc.fromLrc failed: " + t);
        }
        return out;
    }

    /** 后续行可能与前一行共享时间戳；寻找真正更晚的起点，避免前一行被拉得过长。 */
    private static long nextDistinctStart(List<Raw> rows, int index) {
        long origin = rows.get(index).start;
        for (int i = index + 1; i < rows.size(); i++) {
            long start = rows.get(i).start;
            if (start > origin) return start;
        }
        return origin;
    }

    /** 生成 QQ QRC 明文 content：`[行起点,行时长]词(字起点,字时长)版(...)...` */
    static String toQrcContent(List<Ln> lines) {
        if (lines == null || lines.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(4096);
        for (Ln ln : lines) {
            long lineDur = Math.max(1, ln.end - ln.start);
            sb.append('[').append(ln.start).append(',').append(lineDur).append(']');
            for (Wt w : ln.words) {
                if (w.text == null || w.text.isEmpty()) continue;
                sb.append(w.text).append('(').append(w.start).append(',')
                        .append(Math.max(1, w.dur)).append(')');
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ 分词/权重

    /**
     * 按码点分词：拉丁文字（含重音字母）和数字聚成一个词，汉字/假名等逐字成词。
     * 组合附加符号、表情的 ZWJ 序列及国旗区域指示符附着到同一个词，避免零宽字符单独计时。
     * 拼接结果与原文完全一致（SuperLyric 要求 words 串联 == 行文本）。
     */
    static List<String> tokenize(String text) {
        ArrayList<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        StringBuilder latin = new StringBuilder();
        boolean joinNext = false;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int width = Character.charCount(cp);
            String piece = new String(Character.toChars(cp));
            i += width;
            if (joinNext) {
                appendLast(out, piece);
                joinNext = false;
                continue;
            }
            if (latin.length() > 0 && isWordPart(cp)) {
                latin.appendCodePoint(cp);
                continue;
            }
            if (isWordStart(cp)) {
                if (latin.length() > 0) {
                    out.add(latin.toString());
                    latin.setLength(0);
                }
                latin.appendCodePoint(cp);
                continue;
            }
            if (latin.length() > 0) {
                out.add(latin.toString());
                latin.setLength(0);
            }
            if (cp == 0x200D && !out.isEmpty()) { // zero width joiner
                appendLast(out, piece);
                joinNext = true;
                continue;
            }
            if (!out.isEmpty() && (isCombining(cp) || isVariationSelector(cp) || isEmojiModifier(cp))) {
                appendLast(out, piece);
                continue;
            }
            if (!out.isEmpty() && isRegionalIndicator(cp)) {
                String last = out.get(out.size() - 1);
                if (last.codePointCount(0, last.length()) == 1
                        && isRegionalIndicator(last.codePointAt(0))) {
                    appendLast(out, piece);
                    continue;
                }
            }
            out.add(piece);
        }
        if (latin.length() > 0) out.add(latin.toString());
        return out;
    }

    private static void appendLast(List<String> out, String piece) {
        if (out.isEmpty()) out.add(piece);
        else out.set(out.size() - 1, out.get(out.size() - 1) + piece);
    }

    private static boolean isWordStart(int cp) {
        return Character.isDigit(cp)
                || (Character.isLetter(cp)
                && Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN);
    }

    private static boolean isWordPart(int cp) {
        return isWordStart(cp) || cp == '\'' || cp == '\u2019' || isCombining(cp);
    }

    private static boolean isCombining(int cp) {
        int type = Character.getType(cp);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    private static boolean isVariationSelector(int cp) {
        return cp == 0xFE0E || cp == 0xFE0F || (cp >= 0xE0100 && cp <= 0xE01EF);
    }

    private static boolean isEmojiModifier(int cp) {
        return cp >= 0x1F3FB && cp <= 0x1F3FF;
    }

    private static boolean isRegionalIndicator(int cp) {
        return cp >= 0x1F1E6 && cp <= 0x1F1FF;
    }

    private static boolean hasVowelOrDigit(String tok) {
        for (int i = 0; i < tok.length(); ) {
            int cp = tok.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isLetterOrDigit(cp)) return true;
        }
        return false;
    }

    private static boolean isSmallKana(int cp) {
        return cp >= 0x3041 && cp <= 0x3096 || cp >= 0x30A1 && cp <= 0x30FA
                ? "ぁぃぅぇぉっゃゅょゎァィゥェォッャュョヮ".indexOf((char) cp) >= 0
                : false;
    }

    /** 估算拉丁文字的词权重：按音节而不是字符数，数字串按读法给较短权重。 */
    static double weight(String tok) {
        if (tok == null || tok.isEmpty()) return 0.01;
        int cp0 = tok.codePointAt(0);
        if (isWordStart(cp0)) return latinWeight(tok);
        if (Character.isWhitespace(cp0)) return 0.03;
        if (Character.isLetterOrDigit(cp0)) {
            double value = 1.0; // 汉字/假名等
            if (tok.codePointCount(0, tok.length()) == 1) {
                if (cp0 < 0x10000 && SHORT_PARTICLES.indexOf((char) cp0) >= 0) value *= 0.72;
                else if (isSmallKana(cp0)) value *= 0.55;
                else if (cp0 == 0x30FC || cp0 == 0x3093) value *= 0.85; // ー / ん
            }
            return value;
        }
        return symbolWeight(cp0);
    }

    private static double latinWeight(String tok) {
        int digits = 0;
        boolean letters = false;
        for (int i = 0; i < tok.length(); ) {
            int cp = tok.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isDigit(cp)) digits++;
            else if (Character.isLetter(cp)) letters = true;
        }
        if (!letters) return Math.max(1.0, digits * 0.85);
        double value = Math.max(1.0, syllables(tok) * LATIN_SYLLABLE_WEIGHT);
        if (digits > 0) value += digits * 0.55;
        return value;
    }

    /** 轻量英语/拉丁音节估算：元音组、词尾不发音 e、y 作元音。 */
    private static int syllables(String tok) {
        String s = Normalizer.normalize(tok.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        int groups = 0;
        int letters = 0;
        boolean prevVowel = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0300 && c <= 0x036F) continue; // combining accents from NFD
            if (!Character.isLetter(c)) {
                prevVowel = false;
                continue;
            }
            letters++;
            boolean vowel = isBasicVowel(c) || c == 'y' && isYAsVowel(s, i);
            if (vowel && !prevVowel) groups++;
            prevVowel = vowel;
        }
        if (groups > 1 && s.endsWith("e") && !s.endsWith("le")) groups--;
        return Math.max(1, Math.min(groups, Math.max(1, letters)));
    }

    private static boolean isBasicVowel(char c) {
        return c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u';
    }

    private static boolean isYAsVowel(String s, int index) {
        if (index == 0) return false;
        char prev = s.charAt(index - 1);
        if (isBasicVowel(prev)) return false;
        if (index + 1 < s.length() && isBasicVowel(s.charAt(index + 1))) return false;
        return true;
    }

    /** 标点只需短暂的视觉过渡；逗号/句末标点留稍长一点，空白几乎不占时长。 */
    private static double symbolWeight(int cp) {
        switch (cp) {
            case ',':
            case '\uFF0C': // ，
            case '\u3001': // 、
            case ';':
            case '\uFF1B': // ；
            case ':':
            case '\uFF1A': // ：
                return 0.12;
            case '.':
            case '\u3002': // 。
            case '!':
            case '\uFF01': // ！
            case '?':
            case '\uFF1F': // ？
            case '\u2026': // …
                return 0.18;
            default:
                break;
        }
        int type = Character.getType(cp);
        if (type == Character.OTHER_SYMBOL || type == Character.MODIFIER_SYMBOL) return 0.15;
        if (type == Character.START_PUNCTUATION || type == Character.END_PUNCTUATION
                || type == Character.DASH_PUNCTUATION || type == Character.OTHER_PUNCTUATION
                || type == Character.CONNECTOR_PUNCTUATION
                || type == Character.INITIAL_QUOTE_PUNCTUATION
                || type == Character.FINAL_QUOTE_PUNCTUATION) return 0.05;
        return 0.08;
    }

    static Long parseTime(Matcher m) {
        try {
            long min = Long.parseLong(m.group(1));
            long sec = Long.parseLong(m.group(2));
            String frac = m.group(3);
            long ms = 0;
            if (frac != null && !frac.isEmpty()) {
                if (frac.length() == 1) ms = Long.parseLong(frac) * 100;
                else if (frac.length() == 2) ms = Long.parseLong(frac) * 10;
                else ms = Long.parseLong(frac.substring(0, 3));
            }
            return ((min * 60) + sec) * 1000 + ms;
        } catch (Throwable t) {
            return null;
        }
    }
}
