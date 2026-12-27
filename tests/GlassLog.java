package io.github.whitemoon319.yinli;

/** The real desktop logger is also called from the glass package. Fail loud on unexpected fallbacks. */
public final class GlassLog {
    public static void e(String message,Throwable cause) { throw new AssertionError(message,cause); }
    public static void w(String message) { throw new AssertionError(message); }
}
