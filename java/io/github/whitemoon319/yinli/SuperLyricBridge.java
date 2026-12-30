package io.github.whitemoon319.yinli;

import com.hchen.superlyricapi.Publisher;
import com.hchen.superlyricapi.SuperLyric;
import com.hchen.superlyricapi.model.Line;
import com.hchen.superlyricapi.model.Lyric;
import com.hchen.superlyricapi.model.Word;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 把我们注入到 QQ 音乐的歌词（com.lyricengine.base.k）再发布给 SuperLyric 4.x。
 *
 * <p>SuperLyric 对 QQ 音乐只做了“身份来源 + 自己联网取词”，不会读宿主歌词对象，
 * 所以我们用它的 SuperLyricApi（4.0）直接从 QQ 音乐进程里调用
 * {@code SuperLyric.publisher().publish(Lyric)}：
 *  - ServiceManager 里的 "super_lyric.v4" Binder 服务在 system_server 侧运行；
 *  - 同包名 com.tencent.qqmusic，publisher 会自动登记到同一会话；
 *  - PublishGuard 会用系统 MediaSession 的 title/时长做一致性校验
 *    （标题需完全一致，时长差 ≤ 2s），我们的标题取自同一个 SongInfo，天然一致。
 */
final class SuperLyricBridge {

    private static volatile int sAvailable = -1; // -1 未知, 0 不可用, 1 可用

    private SuperLyricBridge() {}

    static boolean available() {
        if (sAvailable < 0) {
            try {
                sAvailable = SuperLyric.isAvailable() ? 1 : 0;
                Utils.log("SuperLyric service " + (sAvailable == 1 ? "available" : "not available"));
            } catch (Throwable t) {
                Utils.log("SuperLyric unavailable: " + t);
                sAvailable = 0;
            }
        }
        return sAvailable == 1;
    }

    /**
     * @param k    com.lyricengine.base.k（QQ 音乐解析后的歌词文档）
     * @param song SongInfo
     * @param tag  调用来源（日志用）
     */
    static void publish(Object k, Object song, String tag) {
        try {
            if (k == null || song == null) return;
            if (!Yinli.enabled("super") || !available()) return;

            String title = Songs.title(song);
            if (title == null || title.trim().isEmpty()) {
                Utils.log("SuperLyric skip: blank title");
                return;
            }

            long dur = Songs.duration(song);
            String artistRaw = Songs.artist(song);

            // 优先逐字（网易云 yrc，当轮网易云兜底成功时才有缓存）
            List<Line> lines = null;
            // Prefer the injected document, including per-track edits and offsets.
            String yrc = (Yinli.enabled("word") && Yinli.timeShift(song) == 0 && Yinli.manual(song) == null && !"helper".equals(tag))
                ? NeteaseClient.cachedYrc(title, artistRaw, dur) : null;
            if (yrc != null) {
                lines = linesFromYrc(yrc);
                if (lines == null || lines.isEmpty()) lines = null;
            }
            if (lines == null) {
                lines = toLines(k, dur);   // 逐行（QQ 的 k 对象）
            }
            if (lines.isEmpty()) {
                Utils.log("SuperLyric skip: no lines");
                return;
            }

            String key = Songs.key(song);
            String id = "yinli:" + Integer.toHexString(key == null ? title.hashCode() : key.hashCode());
            String artist = orEmpty(artistRaw);
            String album = orEmpty(Songs.album(song));

            Lyric lyric = new Lyric(id, title, artist, album, dur, lines);
            Publisher.PublishResult r = SuperLyric.publisher().publish(lyric);
            Utils.log("SuperLyric publish(" + tag + "): " + r + ", lines=" + lines.size()
                    + ", words=" + (lines.get(0).getWords() != null)
                    + ", title=" + title + ", dur=" + dur);
            if (r == Publisher.PublishResult.REJECTED_TRACK_MISMATCH) {
                // A fresh track can briefly precede MediaSession metadata. Retry once,
                // through the same public API, only for the verified active track.
                Yinli.retryPublish(song, lyric);
            }
            if (r == Publisher.PublishResult.OK) {
                Thread t = new Thread(() -> {
                    try { Thread.sleep(800); } catch (InterruptedException ignored) {}
                    debugLatest("+0.8s");
                    try { Thread.sleep(3000); } catch (InterruptedException ignored) {}
                    debugLatest("+3.8s");
                }, "QQLrcSlCheck");
                t.setDaemon(true);
                t.start();
            }
        } catch (Throwable t) {
            Utils.logE("SuperLyric publish failed", t);
        }
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }

    private static void debugLatest(String tag) {
        try {
            com.hchen.superlyricapi.LyricView v = SuperLyric.receiver().latest();
            if (v == null) {
                Utils.log("SuperLyric latest(" + tag + "): null");
                return;
            }
            Utils.log("SuperLyric latest(" + tag + "): title=" + v.getLyric().getTitle()
                    + ", lines=" + v.getLyric().getLineCount() + ", index=" + v.getIndex()
                    + ", publisher=" + v.getPublisher());
        } catch (Throwable t) {
            Utils.logE("SuperLyric latest failed", t);
        }
    }

    /**
     * 网易云 yrc（逐字）→ SuperLyric Line + Word。
     * 行格式：`[行起点ms,行时长ms](字起点ms,字时长ms,flag)字...`
     */
    static List<Line> linesFromYrc(String yrc) {
        ArrayList<Line> out = new ArrayList<>();
        if (yrc == null) return out;
        try {
            for (String raw : yrc.split("\n")) {
                String s = raw.trim();
                if (s.length() < 5 || s.charAt(0) != '[') continue;
                int rb = s.indexOf(']');
                if (rb < 0) continue;
                String head = s.substring(1, rb);
                int comma = head.indexOf(',');
                if (comma <= 0) continue;
                long start;
                long lineDur;
                try {
                    start = Long.parseLong(head.substring(0, comma).trim());
                    lineDur = Long.parseLong(head.substring(comma + 1).trim());
                } catch (NumberFormatException e) {
                    continue;
                }

                String rest = s.substring(rb + 1);
                if (rest.isEmpty() || rest.charAt(0) == '{') continue;

                ArrayList<Word> words = new ArrayList<>();
                StringBuilder text = new StringBuilder();
                int pos = 0;
                int len = rest.length();
                java.util.regex.Matcher markers = FakeQrc.YRC_WORD.matcher(rest);
                int marker = markers.find() ? markers.start() : len;
                while (pos < len) {
                    if (pos == marker) {
                        int close = rest.indexOf(')', pos);
                        if (close < 0) break;
                        marker = markers.find() ? markers.start() : len;
                        String inner = rest.substring(pos + 1, close);
                        int c1 = inner.indexOf(',');
                        if (c1 <= 0) { pos = close + 1; continue; }
                        long ws;
                        long wd;
                        try {
                            ws = Long.parseLong(inner.substring(0, c1).trim());
                            int c2 = inner.indexOf(',', c1 + 1);
                            wd = Long.parseLong((c2 > 0 ? inner.substring(c1 + 1, c2) : inner.substring(c1 + 1)).trim());
                        } catch (NumberFormatException e) {
                            pos = close + 1;
                            continue;
                        }
                        int next = marker;
                        String wtext = rest.substring(close + 1, next);
                        words.add(new Word(wtext, ws, ws + Math.max(0, wd)));
                        text.append(wtext);
                        pos = next;
                    } else {
                        int next = marker;
                        text.append(rest, pos, next);
                        pos = next;
                    }
                }
                if (text.length() == 0) continue;
                long end = start + Math.max(0, lineDur);
                out.add(new Line(text.toString(), start, end,
                        words.isEmpty() ? null : words, null, null));
            }
        } catch (Throwable t) {
            Utils.logE("SuperLyric linesFromYrc failed", t);
        }
        return out;
    }

    /**
     * 把 com.lyricengine.base.k 的行列表（t 对象：String 文本 / long 起始 / long 持续时长）
     * 转成 SuperLyric 的 Line 列表。没有结束时间时用下一行起点/歌曲时长兜底。
     */
    static List<Line> toLines(Object k, long songDur) {
        ArrayList<Line> out = new ArrayList<>();
        try {
            Field fe = LyricInjector.lyricLinesField();
            if (fe == null) fe = Utils.field(k.getClass(), "e");
            if (fe != null) fe.setAccessible(true);
            Object listObj = fe == null ? null : fe.get(k);
            if (!(listObj instanceof List)) return out;
            List<?> list = (List<?>) listObj;
            int n = list.size();
            if (n == 0) return out;

            String[] texts = new String[n];
            long[] starts = new long[n];
            long[] durs = new long[n];
            Object[] wordsArr = new Object[n];
            for (int i = 0; i < n; i++) {
                Object t = list.get(i);
                if (t == null) continue;
                String text = null;
                long start = 0;
                long dur = 0;
                int longs = 0;
                for (Field f : t.getClass().getDeclaredFields()) {
                    Class<?> ft = f.getType();
                    if (text == null && ft == String.class) {
                        f.setAccessible(true);
                        Object v = f.get(t);
                        if (v != null) text = v.toString();
                    } else if (ft == long.class) {
                        f.setAccessible(true);
                        long v = f.getLong(t);
                        if (longs == 0) start = v;
                        else if (longs == 1) dur = v;
                        longs++;
                    }
                }
                texts[i] = text;
                starts[i] = start;
                durs[i] = dur;
                wordsArr[i] = readQrcWords(t);
            }

            for (int i = 0; i < n; i++) {
                String text = texts[i];
                if (text == null) continue;
                long start = starts[i];
                long end = durs[i] > 0 ? start + durs[i] : 0;
                if (i + 1 < n && texts[i + 1] != null) {
                    long ns = starts[i + 1];
                    if (ns > start && (end <= start || ns < end)) end = ns;
                }
                if (end <= start) {
                    end = songDur > start ? songDur : start + 3000L;
                }
                @SuppressWarnings("unchecked")
                List<Word> words = (List<Word>) wordsArr[i];
                out.add(new Line(text, start, end, words, null, null));
            }
        } catch (Throwable t) {
            Utils.logE("SuperLyric toLines failed", t);
        }
        return out;
    }

    /** 从 QRC 解析出的 t 对象里读字级列表（字段 g：ArrayList<com.lyricengine.base.a>）。 */
    private static List<Word> readQrcWords(Object t) {
        try {
            Field fg = Utils.field(t.getClass(), "g");
            if (fg == null) {
                // 字段改名时按结构找：元素是“带 String + 两个 long”的字对象的 Collection
                for (Field f : t.getClass().getDeclaredFields()) {
                    if (!java.util.Collection.class.isAssignableFrom(f.getType())) continue;
                    try {
                        f.setAccessible(true);
                        Object v = f.get(t);
                        if (v instanceof java.util.Collection && !((java.util.Collection<?>) v).isEmpty()) {
                            Object first = ((java.util.Collection<?>) v).iterator().next();
                            if (first != null && looksLikeWord(first)) {
                                fg = f;
                                break;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (fg == null) return null;
            fg.setAccessible(true);
            Object wo = fg.get(t);
            if (!(wo instanceof List)) return null;
            List<?> list = (List<?>) wo;
            if (list.isEmpty()) return null;
            ArrayList<Word> out = new ArrayList<>();
            for (Object w : list) {
                if (w == null) continue;
                String wt = null;
                long ws = 0;
                long wd = 0;
                int wl = 0;
                for (Field wf : w.getClass().getDeclaredFields()) {
                    Class<?> wtp = wf.getType();
                    if (wt == null && wtp == String.class) {
                        wf.setAccessible(true);
                        Object v = wf.get(w);
                        if (v != null) wt = v.toString();
                    } else if (wtp == long.class) {
                        wf.setAccessible(true);
                        long v = wf.getLong(w);
                        if (wl == 0) ws = v;
                        else if (wl == 1) wd = v;
                        wl++;
                    }
                }
                if (wt == null || wt.isEmpty()) continue;
                out.add(new Word(wt, ws, ws + Math.max(0, wd)));
            }
            return out.isEmpty() ? null : out;
        } catch (Throwable t2) {
            return null;
        }
    }

    private static boolean looksLikeWord(Object o) {
        boolean str = false;
        int longs = 0;
        for (Field f : o.getClass().getDeclaredFields()) {
            if (f.getType() == String.class) str = true;
            else if (f.getType() == long.class) longs++;
        }
        return str && longs >= 2;
    }
}
