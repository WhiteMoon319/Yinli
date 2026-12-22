package io.github.whitemoon319.yinli;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * QQ 音乐 SongInfo 的反射访问器。
 *
 * <p>方法名由运行时 discovery（QqDiscovery/Targets）给出；未知时回退旧版 20.7.5.8 的
 * 混淆名（l2/j3/V3/x1/a2/H2）。path 额外带一层兜底：扫描 SongInfo 的 String 字段
 * 找真实存在的音频文件路径。</p>
 */
final class Songs {

    private static Method mPath, mTitle, mArtist, mAlbum, mDuration, mId;
    private static boolean inited;

    private Songs() {}

    static void init(Class<?> songInfoClass, Targets t) {
        if (inited || songInfoClass == null) return;
        inited = true;
        Targets tt = t != null ? t : Targets.legacy();
        mPath = pick(songInfoClass, tt.songPathMethod, "l2");
        mTitle = pick(songInfoClass, tt.songTitleMethod, "j3");
        mArtist = pick(songInfoClass, tt.songArtistMethod, "V3");
        mAlbum = pick(songInfoClass, tt.songAlbumMethod, "x1");
        mDuration = pick(songInfoClass, tt.songDurMethod, "a2");
        mId = pick(songInfoClass, tt.songIdMethod, "H2");
        Utils.log("Songs init: path=" + name(mPath) + ", title=" + name(mTitle)
                + ", artist=" + name(mArtist) + ", album=" + name(mAlbum)
                + ", dur=" + name(mDuration) + ", id=" + name(mId));
    }

    private static Method pick(Class<?> cls, String name, String fallback) {
        Method m = null;
        if (name != null && !name.isEmpty()) m = Utils.method(cls, name);
        if (m == null && fallback != null && !fallback.equals(name)) {
            m = Utils.method(cls, fallback);
        }
        return m;
    }

    private static String name(Method m) {
        return m == null ? "null" : m.getName();
    }

    static String path(Object song) {
        String p = callString(mPath, song);
        if (p != null && !p.isEmpty()) return p;
        p = scanPathFromFields(song);
        return p != null ? p : callString(mPath, song);
    }

    static String title(Object song) {
        return callString(mTitle, song);
    }

    static String artist(Object song) {
        return callString(mArtist, song);
    }

    static String album(Object song) {
        return callString(mAlbum, song);
    }

    static long duration(Object song) {
        if (mDuration == null || song == null) return 0L;
        try {
            Object v = mDuration.invoke(song);
            return v instanceof Number ? ((Number) v).longValue() : 0L;
        } catch (Throwable t) {
            return 0L;
        }
    }

    static long id(Object song) {
        if (mId == null || song == null) return 0L;
        try {
            Object v = mId.invoke(song);
            return v instanceof Number ? ((Number) v).longValue() : 0L;
        } catch (Throwable t) {
            return 0L;
        }
    }

    /** 本地歌曲判定：存在本地文件路径，且文件真实存在 */
    static boolean isLocalFile(Object song) {
        String p = path(song);
        if (p == null || p.isEmpty()) return false;
        try {
            return new File(p).isFile();
        } catch (Throwable t) {
            return false;
        }
    }

    static String key(Object song) {
        if (song == null) return null;
        String p = path(song);
        if (p != null && !p.isEmpty()) {
            try {
                if (new File(p).isFile()) return "file:" + p;
            } catch (Throwable ignored) {
            }
        }
        return "song:" + id(song) + ":" + title(song) + ":" + artist(song);
    }

    private static String callString(Method m, Object o) {
        if (m == null || o == null) return null;
        try {
            Object v = m.invoke(o);
            return v == null ? null : v.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ path 兜底扫描

    private static final String[] AUDIO_EXT = {
            ".mp3", ".flac", ".m4a", ".mp4", ".wav", ".ogg", ".oga", ".opus",
            ".ape", ".aac", ".wma", ".mka", ".dsf", ".dff", ".aiff", ".aif", ".amr"
    };

    /** 混淆名找错/失效时，扫 SongInfo（及其一层扩展对象）的 String 字段里真实存在的音频路径。 */
    private static String scanPathFromFields(Object song) {
        if (song == null) return null;
        String p = scanOneObject(song);
        if (p != null) return p;
        try {
            for (Class<?> c = song.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    Class<?> ft = f.getType();
                    if (ft.isPrimitive() || ft == String.class) continue;
                    String tn = ft.getName();
                    if (!tn.startsWith("com.tencent.qqmusic")) continue;
                    if (java.util.Collection.class.isAssignableFrom(ft) || java.util.Map.class.isAssignableFrom(ft)) continue;
                    try {
                        f.setAccessible(true);
                        Object child = f.get(song);
                        if (child == null) continue;
                        p = scanOneObject(child);
                        if (p != null) return p;
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String scanOneObject(Object obj) {
        try {
            for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getType() != String.class) continue;
                    try {
                        f.setAccessible(true);
                        Object v = f.get(obj);
                        if (!(v instanceof String)) continue;
                        String s = (String) v;
                        if (looksLikeAudioPath(s)) return s;
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean looksLikeAudioPath(String s) {
        if (s == null || s.length() < 5 || s.length() > 1024) return false;
        String lower = s.toLowerCase();
        boolean ext = false;
        for (String e : AUDIO_EXT) {
            if (lower.endsWith(e)) {
                ext = true;
                break;
            }
        }
        if (!ext) return false;
        try {
            return new File(s).isFile();
        } catch (Throwable t) {
            return false;
        }
    }
}
