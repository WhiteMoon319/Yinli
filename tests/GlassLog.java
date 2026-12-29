package io.github.whitemoon319.yinli;

/** The real desktop logger is also called from the glass package. Fail loud on unexpected fallbacks. */
public final class GlassLog {
    public static void i(String msg) { System.out.println(msg); }
    public static void e(String message,Throwable cause) { throw new AssertionError(message,cause); }
    static boolean expectProbeWarning;
    public static void w(String message) {
        if (expectProbeWarning && message.startsWith("probe INSERT submitted=true")) return;
        throw new AssertionError(message);
    }
}
