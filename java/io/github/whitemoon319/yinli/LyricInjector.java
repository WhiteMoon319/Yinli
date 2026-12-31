package io.github.whitemoon319.yinli;

import com.hchen.superlyricapi.model.Line;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

/**
 * 歌词注入核心。
 *
 * 工作方式（对应 QQ 音乐 20.7.5.8）：
 *  - `load.model.a`（LyricLoad 基类）的公开回调 `a()` 会被歌词任务状态变化触发，
 *    内部调用 `x()` 把任务状态映射成 UI 状态（成功后走 `z()` 解析，失败则 G(40) 等）。
 *    我们在这里拦截“失败状态”：如果该曲目能通过本地 lrc / 内嵌歌词 / 网易云找到词，
 *    就把 `g`（主歌词 k 对象）塞给 loader 并调用 G(70) 走正常成功回调。
 *  - `load.helper.c.b(task, index, ...)` 是解析入口（index 0 = 主歌词）。
 *    在这里对本地歌曲优先返回本地歌词；原解析结果为空时用网易云兜底。
 *  - 网易云逐字 yrc（`[行起点,行时长](字起点,字时长,flag)字...`）会转成 QQ 音乐的
 *    QRC 明文格式（去掉 flag），经 `helper.c.g(..., isQrc=true, needDecrypt=false, ...)`
 *    解析成 type=20 的 k（带字级时序）；失败才回退行级 LRC。
 */
final class LyricInjector {

    private static final Object LOCK = new Object();
    private static final WeakHashMap<Object, Boolean> INJECTED = new WeakHashMap<>();

    // A later loader read must not cache estimated, possibly shifted words as native QRC.
    private static final WeakHashMap<Object, Object> NATIVE_ORIGINALS = new WeakHashMap<>();

    private static Targets targets;
    private static Class<?> loaderBase;
    private static Class<?> taskClass;
    private static Class<?> helperC;
    private static Field fLyricLines;
    private static Field fLyricType;

    private static Field fLoaderTask;   // load.model.a.d
    private static Field fLoaderSong;   // load.model.a.c
    private static Field fLoaderMain;   // load.model.a.g
    private static Field fLoaderState;  // load.model.a.f
    private static Field fTaskSong;     // load.model.d.s

    private static Method mTaskState;   // load.model.d.z() -> int
    private static Method mG;           // load.model.a.G(int) (private)
    private static Method mHelperB;     // helper.c.b(task, int, boolean) static
    private static Method mHelperParse; // helper.c.d(String, boolean, boolean) static
    private static Method mHelperG;     // helper.c.g(String, isQrc, needDecrypt, ?, ?) (private static)
    private static Method mC;           // load.model.a.C() → I(this.f)

    private static volatile boolean sInited;
    private static volatile boolean sLoggedNonPlayerLoader;

    private LyricInjector() {}

    static boolean init(ClassLoader cl, Targets t) {
        if (sInited) return true;
        synchronized (LOCK) {
            if (sInited) return true;
            try {
                targets = t != null ? t : Targets.legacy();
                loaderBase = Class.forName(targets.loaderBase, false, cl);
                taskClass = Class.forName(targets.taskClass, false, cl);
                helperC = Class.forName(targets.helperClass, false, cl);
                Class<?> songInfoClass = Class.forName(targets.songInfoClass, false, cl);

                fLoaderTask = Utils.field(loaderBase, targets.loaderTaskField);
                fLoaderSong = Utils.field(loaderBase, targets.loaderSongField);
                fLoaderMain = Utils.field(loaderBase, targets.loaderMainField);
                fLoaderState = Utils.field(loaderBase, targets.loaderStateField);
                fTaskSong = Utils.field(taskClass, targets.taskSongField);

                mTaskState = Utils.method(taskClass, targets.taskStateMethod);
                mG = Utils.method(loaderBase, targets.setStateMethod, int.class);
                mHelperB = Utils.method(helperC, targets.helperBMethod, taskClass, int.class, boolean.class);
                mHelperParse = Utils.method(helperC, targets.helperDMethod, String.class, boolean.class, boolean.class);
                mHelperG = Utils.method(helperC, targets.helperGMethod, String.class, boolean.class,
                        boolean.class, boolean.class, boolean.class);
                mC = Utils.method(loaderBase, targets.notifyMethod);

                initLyricFields(cl, targets);
                Songs.init(songInfoClass, targets);

                boolean ok = fLoaderTask != null && fLoaderSong != null && fLoaderMain != null
                        && fTaskSong != null && mTaskState != null && mG != null && mHelperParse != null;
                if (!ok) {
                    Utils.logW("LyricInjector init incomplete: task=" + (fLoaderTask != null)
                            + " song=" + (fLoaderSong != null) + " main=" + (fLoaderMain != null)
                            + " taskSong=" + (fTaskSong != null) + " state=" + (mTaskState != null)
                            + " G=" + (mG != null) + " parse=" + (mHelperParse != null)
                            + " helperB=" + (mHelperB != null) + " notify=" + (mC != null));
                }
                sInited = true;
                Utils.log("LyricInjector init " + (ok ? "OK" : "PARTIAL")
                        + ", qrc=" + (mHelperG != null) + ", discovered=" + targets.isCoreDiscovered());
                return ok;
            } catch (Throwable th) {
                Utils.logE("LyricInjector init failed", th);
                return false;
            }
        }
    }

    private static void initLyricFields(ClassLoader cl, Targets t) {
        try {
            Class<?> k = Class.forName(t.lyricClass, false, cl);
            Field byNameLines = null, byNameType = null;
            for (Field f : k.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                if ("e".equals(f.getName()) && List.class.isAssignableFrom(f.getType())) byNameLines = f;
                if ("a".equals(f.getName()) && f.getType() == int.class) byNameType = f;
            }
            for (Field f : k.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                if (fLyricLines == null && List.class.isAssignableFrom(f.getType())) fLyricLines = f;
                if (fLyricType == null && f.getType() == int.class) fLyricType = f;
            }
            if (byNameLines != null) fLyricLines = byNameLines;
            if (byNameType != null) fLyricType = byNameType;
            if (fLyricLines != null) fLyricLines.setAccessible(true);
            if (fLyricType != null) fLyricType.setAccessible(true);
            Utils.log("lyric fields: lines=" + (fLyricLines != null ? fLyricLines.getName() : null)
                    + ", type=" + (fLyricType != null ? fLyricType.getName() : null));
        } catch (Throwable t2) {
            Utils.logE("initLyricFields failed", t2);
        }
    }

    // ------------------------------------------------------------------ loader.a() hook

    /**
     * 拦截 load.model.a.a()（歌词任务回调）。
     *
     * @return true 表示「本次回调已被处理/抑制」，调用方应跳过原始方法
     */
    static boolean onLoaderCallback(Object loader) {
        try {
            if (loader == null) return false;

            if (!isPlayerLoader(loader)) return false;

            synchronized (LOCK) {
                if (INJECTED.containsKey(loader)) return true;
            }

            Object task = Utils.getField(fLoaderTask, loader);
            if (task == null) return false;
            int state = taskState(task);
            if (state == 0 || state == 5) {
                // 0 = 未开始；5 = 取词成功，接下来会走 z() 解析（由 helper.c.b 钩子兜底）
                return false;
            }

            Object song = Utils.getField(fLoaderSong, loader);
            if (song == null) return false;

            // 1) 本地来源（.lrc / 内嵌歌词）——同步读取，不联网
            NeteaseClient.Result manual = Yinli.manual(song);
            NeteaseClient.Result local = manual != null ? manual : LyricResolver.localOnly(song);
            if (local != null) {
                Object k = parseResult(local, song, manual != null ? "手动指定" : "本地");
                if (k != null && inject(loader, k)) return true;
                return false;
            }

            // 2) 网易云搜词（联网）
            if (Utils.isMainThread()) {
                final Object fLoader = loader;
                final Object fSong = song;
                Thread t = new Thread(() -> {
                    try {
                        NeteaseClient.Result res = LyricResolver.netease(fSong);
                        Object k = parseNetease(res, fSong);
                        if (k != null && fSong == Utils.getField(fLoaderSong, fLoader)) inject(fLoader, k);
                    } catch (Throwable th) {
                        Utils.log("async netease failed: " + th);
                    }
                }, "QQLrcNetease");
                t.setDaemon(true);
                t.start();
                return false;
            } else {
                NeteaseClient.Result res = LyricResolver.netease(song);
                Object k = parseNetease(res, song);
                if (k != null && inject(loader, k)) return true;
                return false;
            }
        } catch (Throwable t) {
            Utils.logE("onLoaderCallback error", t);
            return false;
        }
    }

    /** 当前播放 loader（发现得到的 playerLoaderClass，例如 manager.h$n）。 */
    private static boolean isPlayerLoader(Object loader) {
        String name = loader.getClass().getName();
        if (targets != null && targets.playerLoaderClass != null) {
            if (targets.playerLoaderClass.equals(name)) return true;
        } else if (name.endsWith("$n") && name.contains("lyricnew.load.manager.h")) {
            return true;
        }
        if (!sLoggedNonPlayerLoader) {
            sLoggedNonPlayerLoader = true;
            Utils.log("skip non-player loader: " + name);
        }
        return false;
    }

    // ------------------------------------------------------------------ helper.c.b hook

    /** index == 0 时：本地歌词直接顶掉原解析结果（返回 k；null 表示继续走原始流程） */
    static Object localKForTask(Object task) {
        try {
            Object song = taskSong(task);
            if (song == null) return null;
            NeteaseClient.Result manual = Yinli.manual(song);
            NeteaseClient.Result local = manual != null ? manual : LyricResolver.localOnly(song);
            if (local == null) return null;
            Utils.log("helper.c.b local lyric override: " + Songs.title(song));
            return parseResult(local, song, manual != null ? "手动指定" : "本地");
        } catch (Throwable t) {
            Utils.logE("localKForTask error", t);
            return null;
        }
    }

    /** index == 0 且原解析为 null 时：网易云兜底（联网，仅在非主线程调用） */
    static Object neteaseKForTask(Object task) {
        try {
            if (Utils.isMainThread()) return null; // 不在主线程做网络
            Object song = taskSong(task);
            if (song == null) return null;
            NeteaseClient.Result res = LyricResolver.netease(song);
            return parseNetease(res, song);
        } catch (Throwable t) {
            Utils.logE("neteaseKForTask error", t);
            return null;
        }
    }

    // ------------------------------------------------------------------ parsing

    static Object parseLrc(String text) {
        if (text == null) return null;
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return null;
        try {
            return mHelperParse.invoke(null, trimmed, Boolean.FALSE, Boolean.FALSE);
        } catch (Throwable t) {
            Utils.logE("parseLrc failed", t);
            return null;
        }
    }

    /** 网易云结果 → k：优先逐字 yrc（转 QRC 明文），没有 yrc 时行级 LRC 走假逐字。 */
    static Object parseNetease(NeteaseClient.Result res, Object song) {
        return parseResult(res, song, "联网匹配");
    }

    private static Object parseResult(NeteaseClient.Result res, Object song, String source) {
        if (res == null) return null;
        res = Yinli.adjusted(res, song, source);
        if (Yinli.enabled("word") && res.yrc != null && mHelperG != null) {
            Object qrcK = parseYrcAsQrc(res.yrc);
            if (qrcK != null) {
                Utils.log(source + " yrc parsed as QRC (逐字): " + Songs.title(song));
                return qrcK;
            }
        }
        return parseTimedLine(res.lrc, song);
    }

    // The player may have finished parsing before the module was attached. Read the
    // existing, matching document without re-running or mutating the host loader.
    static Object loadedDocument(Object song) {
        if (song == null || targets == null || loaderBase == null) return null;
        try {
            Class<?> type = Class.forName(targets.managerClass, false, loaderBase.getClassLoader());
            Field singleton = null, current = null;
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) && field.getType() == type) singleton = field;
                if (!Modifier.isStatic(field.getModifiers()) && loaderBase.isAssignableFrom(field.getType())
                        && field.getType().getName().equals(targets.playerLoaderClass)) current = field;
            }
            if (singleton == null || current == null) return null;
            singleton.setAccessible(true); current.setAccessible(true);
            Object manager = singleton.get(null);
            Object loader = manager != null ? current.get(manager) : null;
            Object currentSong = Utils.getField(fLoaderSong, loader);
            if (currentSong == null || (currentSong != song && !Songs.key(song).equals(Songs.key(currentSong)))) return null;
            return originalDocument(Utils.getField(fLoaderMain, loader));
        } catch (Throwable ignored) { return null; }
    }

    static Object captureOriginal(Object orig, Object task) {
        try {
            Object song = taskSong(task);
            if (song == null) return orig;
            Yinli.captureNative(orig, song);
            long shift = Yinli.timeShift(song);
            if (mHelperG != null && Yinli.enabled("word") && Yinli.enabled("fake")) {
                Object estimated = estimateNative(orig, Songs.duration(song), shift);
                if (estimated != null) {
                    SuperLyricBridge.publish(estimated, song, "helper");
                    return estimated;
                }
            }
            if (shift != 0) {
                Object shifted = Yinli.shiftOriginal(orig, song);
                if (shifted != null) return shifted;
            }
        } catch (Throwable t) { Utils.logW("native lyric capture " + t); }
        return orig;
    }

    static Object originalDocument(Object parsed) {
        synchronized (NATIVE_ORIGINALS) {
            return NATIVE_ORIGINALS.getOrDefault(parsed, parsed);
        }
    }

    // QQ 20.7 / 21.0: 10 = Lrc, 11 = Lrc_No_H, 20 = QRC, 30 = plain text, 40 = placeholder.
    // Only replace a complete, timed main document. Never modify QQ's input or its auxiliary tracks.
    static Object estimateNative(Object orig, long duration, long shift) {
        if (orig == null || mHelperG == null) return null;
        try {
            Class<?> type = orig.getClass();
            Field kind = fLyricType != null ? fLyricType : Utils.field(type, "a");
            Field list = fLyricLines != null ? fLyricLines : Utils.field(type, "e");
            if (kind == null || list == null) return null;
            int code = kind.getInt(orig);
            if (code != 10 && code != 11) return null;
            if (!(list.get(orig) instanceof List<?> raw) || raw.isEmpty() || raw.size() > 6000) return null;
            List<Line> lines = SuperLyricBridge.toLines(orig, duration);
            if (lines.size() != raw.size()) return null;
            ArrayList<FakeQrc.Raw> rows = new ArrayList<>(lines.size());
            long previous = -1, chars = 0;
            for (Line line : lines) {
                String text = line.getText();
                long start = line.getStart();
                if (start < 0 || start < previous || text == null) return null;
                chars += text.length();
                if (chars > 420_000 || (line.getWords() != null && !line.getWords().isEmpty())) return null;
                if (lines.size() == 1 && text.contains("微云音乐网盘")) return null;
                previous = start;
                // LrcParser uses 999999 as the final duration. Only the starts are reliable.
                rows.add(new FakeQrc.Raw(Math.max(0, start + shift), text.trim().isEmpty() ? "" : text, 0));
            }
            if (previous == 0 && rows.size() > 1) return null;
            List<FakeQrc.Ln> timed = FakeQrc.fromRows(rows, duration > 0 ? duration + shift : 0);
            if (timed.isEmpty()) return null;
            Object parsed = parseQrcContent(FakeQrc.toQrcContent(timed), false);
            if (parsed == orig || !type.isInstance(parsed) || kind.getInt(parsed) != 20) return null;
            List<Line> checked = SuperLyricBridge.toLines(parsed, duration);
            if (checked.size() != timed.size()) return null;
            for (int i = 0; i < timed.size(); i++) {
                Line actual = checked.get(i);
                FakeQrc.Ln expected = timed.get(i);
                if (!expected.text.equals(actual.getText()) || actual.getStart() != expected.start
                        || actual.getEnd() != expected.end || actual.getWords() == null
                        || actual.getWords().size() != expected.words.size()) return null;
                for (int j = 0; j < expected.words.size(); j++) {
                    FakeQrc.Wt word = expected.words.get(j);
                    var received = actual.getWords().get(j);
                    if (received.getStart() != word.start || received.getEnd() != word.start + word.dur
                            || !word.text.equals(received.getText())) return null;
                }
            }
            // Preserve the title, artist, album and the host's own LRC offset on the new object.
            for (String name : new String[]{"b", "c", "d", "f"}) {
                Field field = Utils.field(type, name);
                if (field != null && !Modifier.isStatic(field.getModifiers())
                        && field.getType() == (name.equals("f") ? int.class : String.class)) {
                    field.set(parsed, field.get(orig));
                }
            }
            synchronized (NATIVE_ORIGINALS) {
                NATIVE_ORIGINALS.put(parsed, orig);
            }
            Utils.log("QQ native LRC estimated as QRC: lines=" + timed.size());
            return parsed;
        } catch (Throwable t) {
            Utils.logW("native lyric estimate skipped: " + t.getClass().getSimpleName());
            return null;
        }
    }

    /**
     * 行级歌词：
     *  1) 假逐字——按 LRC 行时长和字词权重合成字级 QRC 明文 → helper.c.g 解析成 type=20 的 k
     *  2) 失败时回退真实 LRC 解析（helper.c.d）
     */
    static Object parseTimedLine(String lrc, Object song) {
        if (lrc == null) return null;
        if (Yinli.enabled("word") && Yinli.enabled("fake") && mHelperG != null) {
            try {
                long dur = song == null ? 0 : Songs.duration(song);
                List<FakeQrc.Ln> lines = FakeQrc.fromLrc(lrc, dur);
                if (!lines.isEmpty()) {
                    String content = FakeQrc.toQrcContent(lines);
                    Object k = parseQrcContent(content, false);
                    if (k != null) {
                        Utils.log("fake 逐字 QRC parsed: lines=" + lines.size());
                        return k;
                    }
                }
            } catch (Throwable t) {
                Utils.log("fake 逐字 parse failed: " + t);
            }
        }
        return parseLrc(lrc);
    }

    /**
     * 网易云 yrc（marker 在前）→ QQ QRC（文字在前）并解析。
     * <p>yrc: `[行起点,行时长](字起点,字时长,flag)字(字起点,字时长,flag)字...`
     * <p>QRC: `[行起点,行时长]字(字起点,字时长)字(字起点,字时长)...`
     *
     * <p>QQ `com.lyricengine.qrc.b.f()` 的语义是「marker 前的文本 = 该 marker 的字」，
     * 所以必须把 yrc 的 `(…)字` 重排成 `字(…)`。
     */
    static Object parseYrcAsQrc(String yrc) {
        if (yrc == null || mHelperG == null) return null;
        try {
            StringBuilder content = new StringBuilder(8192);
            for (String raw : yrc.split("\n")) {
                String line = raw.trim();
                if (line.length() < 5 || line.charAt(0) != '[') continue;
                int rb = line.indexOf(']');
                if (rb < 0) continue;
                String head = line.substring(1, rb);
                String rest = line.substring(rb + 1);
                if (rest.isEmpty() || rest.charAt(0) == '{') continue;

                StringBuilder out = new StringBuilder();
                StringBuilder prefix = new StringBuilder();
                int pos = 0;
                int len = rest.length();
                java.util.regex.Matcher markers = FakeQrc.YRC_WORD.matcher(rest);
                int marker = markers.find() ? markers.start() : len;
                while (pos < len) {
                    if (pos == marker) {
                        int close = rest.indexOf(')', pos);
                        if (close < 0) break;
                        marker = markers.find() ? markers.start() : len;
                        String inner = rest.substring(pos + 1, close); // a,b[,flag]
                        int c1 = inner.indexOf(',');
                        if (c1 <= 0) {
                            pos = close + 1;
                            continue;
                        }
                        int c2 = inner.indexOf(',', c1 + 1);
                        long ws;
                        long wd;
                        try {
                            ws = Long.parseLong(inner.substring(0, c1).trim());
                            wd = Long.parseLong((c2 > 0 ? inner.substring(c1 + 1, c2) : inner.substring(c1 + 1)).trim());
                        } catch (NumberFormatException e) {
                            pos = close + 1;
                            continue;
                        }
                        int next = marker;
                        String text = rest.substring(close + 1, next);
                        if (prefix.length() > 0) {
                            out.append(prefix);
                            prefix.setLength(0);
                        }
                        if (!text.isEmpty()) {
                            out.append(text).append('(').append(ws).append(',')
                                    .append(Math.max(0, wd)).append(')');
                        }
                        pos = next;
                    } else {
                        int next = marker;
                        prefix.append(rest, pos, next);
                        pos = next;
                    }
                }
                if (prefix.length() > 0) out.append(prefix);
                if (out.length() == 0) continue;
                content.append('[').append(head).append(']').append(out).append('\n');
            }
            if (content.length() == 0) return null;
            return parseQrcContent(content.toString(), true);
        } catch (Throwable t) {
            Utils.logE("parseYrcAsQrc failed", t);
            return null;
        }
    }

    /** 把 QRC 明文 content 包进 QrcInfos/LyricContent 容器并交给 QQ 的 QrcParser。 */
    private static Object parseQrcContent(String content, boolean adjustTime) {
        if (content == null || content.isEmpty() || mHelperG == null) return null;
        try {
            String inner = content.replace('"', '\'');
            String xml = "<QrcInfos><QrcHeadInfo SaveTime=\"0\" Version=\"100\"/>"
                    + "<LyricInfo><Lyric_1 LyricType=\"1\" LyricContent=\"\n"
                    + inner
                    + "\"/></LyricInfo></QrcInfos>";
            // helper.c.g(str, isQrc=true, needDecryption=false, ?, adjustTime)
            return mHelperG.invoke(null, xml, Boolean.TRUE, Boolean.FALSE, Boolean.FALSE,
                    Boolean.valueOf(adjustTime));
        } catch (Throwable t) {
            Utils.logE("parseQrcContent failed", t);
            return null;
        }
    }

    // ------------------------------------------------------------------ inject

    private static boolean inject(Object loader, Object k) {
        if (k == null) return false;
        try {
            if (loaderState(loader) == 70) {
                Utils.log("inject skipped: loader already success");
                return false;
            }
            Object song = Utils.getField(fLoaderSong, loader);
            Utils.setField(fLoaderMain, loader, k);
            mG.invoke(loader, 70);
            synchronized (LOCK) {
                INJECTED.put(loader, Boolean.TRUE);
            }
            Utils.log("inject OK: " + Songs.title(song) + " - " + Songs.artist(song)
                    + " (" + describeK(k) + ")");
            SuperLyricBridge.publish(k, song, "inject");
            return true;
        } catch (Throwable t) {
            Utils.logE("inject failed", t);
            return false;
        }
    }

    private static String describeK(Object k) {
        try {
            Field ft = fLyricType != null ? fLyricType : Utils.field(k.getClass(), "a");
            Field fl = fLyricLines != null ? fLyricLines : Utils.field(k.getClass(), "e");
            Object type = ft != null ? ft.get(k) : null;
            Object lines = fl != null ? fl.get(k) : null;
            int n = lines instanceof java.util.List ? ((java.util.List<?>) lines).size() : -1;
            return "type=" + type + ", lines=" + n;
        } catch (Throwable t) {
            return "?";
        }
    }

    static Field lyricLinesField() {
        return fLyricLines;
    }

    private static int taskState(Object task) {
        try {
            Object v = mTaskState.invoke(task);
            return v instanceof Number ? ((Number) v).intValue() : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static int loaderState(Object loader) {
        Object v = Utils.getField(fLoaderState, loader);
        return v instanceof Number ? ((Number) v).intValue() : -1;
    }

    private static Object taskSong(Object task) {
        return Utils.getField(fTaskSong, task);
    }

    /** helper.c.b 钩子拿到自定义主歌词后，同步发布给 SuperLyric。 */
    static void publishForTask(Object k, Object task) {
        try {
            if (k == null || task == null) return;
            Object song = taskSong(task);
            if (song != null) SuperLyricBridge.publish(k, song, "helper");
        } catch (Throwable t) {
            Utils.logE("publishForTask error", t);
        }
    }

    // ------------------------------------------------------------------ 微云网盘占位词

    /**
     * 微云音乐网盘的歌：manager.h$n.N() 会写死占位词（“音乐来自微云音乐网盘”）并短路，
     * 不走正常歌词加载（两个 hook 都不会被触发）。这里把占位换成我们的歌词：
     * 本地 lrc/内嵌优先，其次网易云。
     *
     * @return true 表示已替换（调用方跳过原 N()；V() 随后会调 C() 通知 UI）
     */
    static boolean onMusicDiskPlaceholder(Object loader) {
        try {
            Object song = Utils.getField(fLoaderSong, loader);
            if (song == null) return false;

            // 1) 本地来源
            NeteaseClient.Result manual = Yinli.manual(song);
            NeteaseClient.Result local = manual != null ? manual : LyricResolver.localOnly(song);
            if (local != null) {
                Object k = parseResult(local, song, manual != null ? "手动指定" : "本地");
                if (k != null) {
                    applyCloudLyric(loader, song, k, "cloud-local");
                    return true;
                }
            }

            // 2) 网易云（联网）
            if (Utils.isMainThread()) {
                final Object fLoader = loader;
                final Object fSong = song;
                Thread t = new Thread(() -> {
                    try {
                        NeteaseClient.Result res = LyricResolver.netease(fSong);
                        Object k = parseNetease(res, fSong);
                        if (k == null) return;
                        // 期间若切歌，旧 loader 会被 g() 关闭（f=80），不能再发通知
                        if (fSong != Utils.getField(fLoaderSong, fLoader) || loaderState(fLoader) != 70) {
                            Utils.log("cloud async skip: loader state=" + loaderState(fLoader));
                            return;
                        }
                        Utils.setField(fLoaderMain, fLoader, k);
                        Utils.setField(fLoaderState, fLoader, 70);
                        if (mC != null) mC.invoke(fLoader); // I(70) → u0，刷新 UI
                        Utils.log("cloud inject OK(async): " + Songs.title(fSong)
                                + " (" + describeK(k) + ")");
                        SuperLyricBridge.publish(k, fSong, "cloud");
                    } catch (Throwable th) {
                        Utils.log("async cloud failed: " + th);
                    }
                }, "QQLrcCloud");
                t.setDaemon(true);
                t.start();
                return false; // 先让占位显示，线程拿到词后再替换
            }

            NeteaseClient.Result res = LyricResolver.netease(song);
            Object k = parseNetease(res, song);
            if (k != null) {
                applyCloudLyric(loader, song, k, "cloud-net");
                return true;
            }
            return false;
        } catch (Throwable t) {
            Utils.logE("onMusicDiskPlaceholder error", t);
            return false;
        }
    }

    private static void applyCloudLyric(Object loader, Object song, Object k, String tag) {
        Utils.setField(fLoaderMain, loader, k);
        Utils.setField(fLoaderState, loader, 70);
        Utils.log("cloud inject OK: " + Songs.title(song) + " (" + describeK(k) + ")");
        SuperLyricBridge.publish(k, song, tag);
    }

    // ------------------------------------------------------------------ hot reload

    /** 热重载后清空静态状态（若新代复用同一 classloader 也能重新初始化）。 */
    static void resetForHotReload() {
        synchronized (LOCK) {
            sInited = false;
            sLoggedNonPlayerLoader = false;
            INJECTED.clear();
            targets = null;
            loaderBase = null;
            taskClass = null;
            helperC = null;
            fLyricLines = null;
            fLyricType = null;
            mHelperB = null;
            fLoaderTask = null;
            fLoaderSong = null;
            fLoaderMain = null;
            fLoaderState = null;
            fTaskSong = null;
            mTaskState = null;
            mG = null;
            mHelperParse = null;
            mHelperG = null;
            mC = null;
        }
    }

    // ------------------------------------------------------------------ getters for hook installer

    static Class<?> loaderBaseClass() {
        return loaderBase;
    }

    static Class<?> taskClass() {
        return taskClass;
    }

    static Class<?> helperCClass() {
        return helperC;
    }

    static Method helperBMethod() {
        return mHelperB;
    }

    static Targets targets() {
        return targets;
    }
}
