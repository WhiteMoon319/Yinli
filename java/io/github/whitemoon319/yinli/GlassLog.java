package io.github.whitemoon319.yinli;

/** Kotlin 侧往 LSPosed 日志（sInstance.log）写日志的桥。 */
public final class GlassLog {
    private GlassLog() {}

    public static void i(String msg) {
        Utils.log("glass: " + msg);
    }

    public static void w(String msg) {
        Utils.logW("glass: " + msg);
    }

    public static void e(String msg, Throwable t) {
        Utils.logE("glass: " + msg, t);
    }
}
