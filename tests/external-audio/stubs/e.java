package com.tencent.qqmusic.sharedfileaccessor;
// Only for the isolated queue reader. Return host defaults without opening its preferences.
public final class e {
    private static final e prefs = new e();
    public static e c() {
        return prefs;
    }
    public int getInt(String k, int def) {
        return def;
    }
    public long getLong(String k, long def) {
        return def;
    }
    public boolean getBoolean(String k, boolean def) {
        return def;
    }
    public String getString(String k, String def) {
        return def;
    }
}
