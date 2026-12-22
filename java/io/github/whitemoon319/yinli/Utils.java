package io.github.whitemoon319.yinli;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * 通用小工具：日志、反射、文本解码。
 */
final class Utils {
    static final String TAG = "QQMusicLrc";
    static final boolean DEBUG = true;

    /** 模块内日志环形缓冲：启动时先缓存，Yinli 安装 sink 后批量上报到设置进程落盘。 */
    public interface LogSink { void onLog(String line); }
    private static final int LOG_CAP = 4000;
    private static final ArrayDeque<String> sLogs = new ArrayDeque<>();
    private static volatile LogSink sSink;
    private static final SimpleDateFormat LOG_TIME =
            new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);

    private Utils() {}

    static String stamp() {
        try { return LOG_TIME.format(new Date()); } catch (Throwable t) { return ""; }
    }

    private static void append(String level, String msg) {
        String line = stamp() + " " + level + " " + msg;
        LogSink sink;
        synchronized (sLogs) {
            if (sSink == null) {
                if (sLogs.size() >= LOG_CAP) sLogs.removeFirst();
                sLogs.addLast(line);
                return;
            }
            sink = sSink;
        }
        try { sink.onLog(line); } catch (Throwable ignored) {}
    }

    /** 安装上报 sink，返回此前缓存的日志。 */
    public static String installSink(LogSink sink) {
        synchronized (sLogs) {
            StringBuilder sb = new StringBuilder();
            for (String s : sLogs) sb.append(s).append('\n');
            sLogs.clear();
            sSink = sink;
            return sb.toString();
        }
    }

    public static void clearSink(LogSink sink) {
        synchronized (sLogs) {
            if (sSink == sink) sSink = null;
        }
    }

    /** 只记录，不写入 LSPosed 日志（用于入口事件）。 */
    static void record(String level, String msg) {
        if (!DEBUG) return;
        append(level, msg);
    }

    static void recordError(String msg, Throwable t) {
        if (!DEBUG) return;
        StringBuilder sb = new StringBuilder(msg);
        if (t != null) {
            sb.append(" | ").append(t);
            StackTraceElement[] st = t.getStackTrace();
            for (int i = 0; i < Math.min(st.length, 8); i++) sb.append("\n    at ").append(st[i]);
        }
        append("E", sb.toString());
    }

    static void log(String msg) {
        if (!DEBUG) return;
        append("I", msg);
        try {
            Log.i(TAG, msg);
        } catch (Throwable ignored) {
        }
        try {
            if (ModuleMain.sInstance != null) ModuleMain.sInstance.log(Log.INFO, TAG, msg);
        } catch (Throwable ignored) {
        }
    }

    static void logE(String msg, Throwable t) {
        recordError(msg, t);
        try {
            Log.e(TAG, msg, t);
        } catch (Throwable ignored) {
        }
        try {
            if (ModuleMain.sInstance != null) ModuleMain.sInstance.log(Log.ERROR, TAG, msg, t);
        } catch (Throwable ignored) {
        }
    }

    static void logW(String msg) {
        append("W", msg);
        try {
            Log.w(TAG, msg);
        } catch (Throwable ignored) {
        }
        try {
            if (ModuleMain.sInstance != null) ModuleMain.sInstance.log(Log.WARN, TAG, msg);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ 反射

    static Field field(Class<?> cls, String name) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        return null;
    }

    static Object getField(Field f, Object target) {
        if (f == null || target == null) return null;
        try {
            return f.get(target);
        } catch (Throwable t) {
            return null;
        }
    }

    static void setField(Field f, Object target, Object value) {
        if (f == null || target == null) return;
        try {
            f.set(target, value);
        } catch (Throwable t) {
            logE("setField " + f.getName() + " failed", t);
        }
    }

    static Method method(Class<?> cls, String name, Class<?>... params) {
        for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
            try {
                Method m = c.getDeclaredMethod(name, params);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
            }
        }
        return null;
    }

    static boolean isMainThread() {
        try {
            return android.os.Looper.myLooper() == android.os.Looper.getMainLooper();
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ 文本

    /**
     * 尽量正确地把歌词文件的原始字节解码成文本。
     * 依次尝试：BOM → 严格 UTF-8 → GB18030（中文 lrc 常见）→ ISO-8859-1 兜底。
     */
    static String decodeText(byte[] data) {
        if (data == null || data.length == 0) return null;

        if (data.length >= 3 && (data[0] & 0xFF) == 0xEF && (data[1] & 0xFF) == 0xBB && (data[2] & 0xFF) == 0xBF) {
            return new String(data, 3, data.length - 3, StandardCharsets.UTF_8);
        }
        if (data.length >= 2 && (data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xFE) {
            return new String(data, 2, data.length - 2, StandardCharsets.UTF_16LE);
        }
        if (data.length >= 2 && (data[0] & 0xFF) == 0xFE && (data[1] & 0xFF) == 0xFF) {
            return new String(data, 2, data.length - 2, StandardCharsets.UTF_16BE);
        }

        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data))
                    .toString();
        } catch (CharacterCodingException ignored) {
        }
        try {
            return new String(data, Charset.forName("GB18030"));
        } catch (Throwable ignored) {
        }
        return new String(data, StandardCharsets.ISO_8859_1);
    }

    // ------------------------------------------------------------------ IO

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    static byte[] readFileBytes(File f) {
        if (f == null || !f.isFile() || f.length() <= 0 || f.length() > 32 * 1024 * 1024) return null;
        try (InputStream in = new FileInputStream(f)) {
            return readAll(in);
        } catch (Throwable t) {
            return null;
        }
    }
}
