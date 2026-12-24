package io.github.whitemoon319.yinli;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 假逐字：把只有行级时间轴的 LRC 合成出字级时间，输出 QQ 音乐的 QRC 文本格式。
 *
 * <p>QQ `com.lyricengine.qrc.b` 的 QRC 明文格式（与网易云 YRC 相反，文字在前）：
 * <pre>
 * [行起点ms,行时长ms]词(字起点ms,字时长ms)版(字起点,字时长)...
 * </pre>
 * 行时长来自下一行起点或估算；字时长按字符权重均分（中文单字、英文整词、标点/空格占小权重）。
 *
 * <p>只用于没有真实逐字（yrc/QRC/KRC）的歌，属于近似动画时间，不保证唱到每个字的精确时刻。
 */
final class FakeQrc {

    private static final Pattern TIME_TAG =
            Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern OFFSET_TAG =
            Pattern.compile("\\[offset\\s*:\\s*([+-]?\\d+)]", Pattern.CASE_INSENSITIVE);

    /** 估算单字时长：每“权重单位”约 330ms */
    private static final double MS_PER_WEIGHT = 330.0;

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

        Raw(long start, String text) {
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
            for (Long ts : times) raws.add(new Raw(ts + offset, text));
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
                double totalW = 0;
                for (String t : toks) totalW += weight(t);
                if (totalW <= 0) totalW = toks.size();

                long est = (long) (totalW * MS_PER_WEIGHT);
                if (est < 500) est = 500;

                long end;
                if (i + 1 < n && uniq.get(i + 1).start > cur.start) {
                    long gap = uniq.get(i + 1).start - cur.start;
                    end = cur.start + Math.min(gap, est);
                    if (end <= cur.start) end = cur.start + Math.max(1, Math.min(gap, 600));
                } else {
                    long remain = songDurationMs > cur.start ? songDurationMs - cur.start : 0;
                    long cap = remain > 0 ? Math.min(remain, est) : est;
                    if (cap > 8000) cap = 8000;
                    end = cur.start + Math.max(cap, 300);
                }

                ArrayList<Wt> words = new ArrayList<>(toks.size());
                long span = Math.max(1, end - cur.start);
                double acc = 0;
                for (int j = 0; j < toks.size(); j++) {
                    String tok = toks.get(j);
                    double wj = weight(tok);
                    if (wj <= 0) wj = 0.01;
                    long ws = cur.start + (long) Math.floor(span * acc / totalW);
                    acc += wj;
                    long we = (j == toks.size() - 1)
                            ? end
                            : cur.start + (long) Math.floor(span * acc / totalW);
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
     * 按码点分词：ASCII 字母数字聚成一个词；其余（汉字/假名/标点/空格/emoji）逐字成词。
     * 拼接结果与原文完全一致（SuperLyric 要求 words 串联 == 行文本）。
     */
    static List<String> tokenize(String text) {
        ArrayList<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) return out;
        StringBuilder latin = new StringBuilder();
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            int cc = Character.charCount(cp);
            boolean asciiWord = cp < 128 && (Character.isLetterOrDigit(cp) || cp == '\'');
            if (asciiWord) {
                latin.appendCodePoint(cp);
            } else {
                if (latin.length() > 0) {
                    out.add(latin.toString());
                    latin.setLength(0);
                }
                out.add(new String(Character.toChars(cp)));
            }
            i += cc;
        }
        if (latin.length() > 0) out.add(latin.toString());
        return out;
    }

    static double weight(String tok) {
        if (tok == null || tok.isEmpty()) return 0.01;
        int cp0 = tok.codePointAt(0);
        if (cp0 < 128 && Character.isLetterOrDigit(cp0)) {
            int n = tok.codePointCount(0, tok.length());
            return Math.max(1.0, n * 0.6);
        }
        if (Character.isWhitespace(cp0)) return 0.15;
        if (!Character.isLetterOrDigit(cp0)) return 0.35; // 标点/符号
        return 1.0; // 汉字/假名等
    }

    private static Long parseTime(Matcher m) {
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
