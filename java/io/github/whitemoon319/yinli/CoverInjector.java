package io.github.whitemoon319.yinli;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 歌曲封面注入。
 *
 * <p>QQ 音乐取封面 URL 的入口：`albumpic.c.a(SongInfo,int)` /
 * `albumpic.b.e(SongInfo,int)` / `albumpic.b.i` / `business.image.b.l(SongInfo,int)`。
 * 当原逻辑返回空（本地/微云歌没有专辑 mid）时，返回我们自己的封面 URL：
 *   1) 本地音频内嵌封面（FLAC PICTURE / ID3 APIC / MP4 covr / 同目录图片）
 *      → 写到应用 cache 目录的临时文件 → `file://` URL
 *   2) 网易云专辑封面 URL（网易云搜词时缓存的 album.picUrl）
 */
final class CoverInjector {

    private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

    private CoverInjector() {}
    static void reset() { CACHE.clear(); }

    /** 包一层原方法结果：有原封面就不动，原为空才注入我们的。 */
    static Object after(Object song, Object orig, String tag) {
        try {
            if (!Yinli.enabled("covers")) return orig;
            String custom = Yinli.cover(song, true);
            if (custom != null) return custom;
            String s = orig instanceof String ? (String) orig : null;
            boolean hasOrig = s != null && !s.isEmpty();
            if (hasOrig) {
                Utils.log("cover " + tag + ": orig=" + shortUrl(s) + " song=" + Songs.title(song));
                return orig;
            }
            String url = coverUrlFor(song);
            Utils.log("cover " + tag + ": orig empty -> " + shortUrl(url) + " song=" + Songs.title(song));
            return url != null ? url : orig;
        } catch (Throwable t) {
            Utils.logE("cover after error (" + tag + ")", t);
            return orig;
        }
    }

    static String coverUrlFor(Object song) {
        if (song == null || !Yinli.enabled("covers")) return null;
        String persistent = Yinli.cover(song, false);
        if (persistent != null) return persistent;
        String key = Songs.key(song);
        if (key == null) return null;
        String cached = CACHE.get(key);
        if (cached != null) return cached.isEmpty() ? null : cached;

        String url = resolve(song);
        CACHE.put(key, url == null ? "" : url);
        Utils.log("cover resolved: " + Songs.title(song) + " -> " + shortUrl(url));
        return url;
    }

    private static String resolve(Object song) {
        // 1) 本地文件内嵌封面 / 同目录图片
        try {
            String path = Songs.path(song);
            if (path != null && !path.isEmpty()) {
                File f = new File(path);
                if (f.isFile()) {
                    EmbeddedCover.Cover c = EmbeddedCover.read(f);
                    if (c != null && c.data != null && c.data.length > 0) {
                        String u = writeCoverFile(c.data, c.mime);
                        if (u != null) return u;
                    }
                }
            }
        } catch (Throwable t) {
            Utils.log("cover local error: " + t);
        }
        // 2) 网易云专辑封面（歌名/歌手/时长对应的缓存结果）
        try {
            String net = NeteaseClient.cachedCoverUrl(
                    Songs.title(song), Songs.artist(song), Songs.duration(song));
            if (net != null && !net.isEmpty()) return net;
        } catch (Throwable t) {
            Utils.log("cover netease error: " + t);
        }
        return null;
    }

    private static String writeCoverFile(byte[] img, String mime) {
        try {
            File base = cacheDir();
            if (base == null) return null;
            File dir = new File(base, "yinli_cover");
            if (!dir.isDirectory() && !dir.mkdirs()) return null;
            String name = "c_" + Integer.toHexString(java.util.Arrays.hashCode(img)) + extFor(mime, img);
            File out = new File(dir, name);
            if (!out.isFile() || out.length() != img.length) {
                try (FileOutputStream fo = new FileOutputStream(out)) {
                    fo.write(img);
                    fo.flush();
                }
            }
            return "file://" + out.getAbsolutePath();
        } catch (Throwable t) {
            Utils.log("writeCoverFile failed: " + t);
            return null;
        }
    }

    private static String extFor(String mime, byte[] d) {
        if (mime != null) {
            String m = mime.toLowerCase();
            if (m.contains("png")) return ".png";
            if (m.contains("webp")) return ".webp";
            if (m.contains("gif")) return ".gif";
            if (m.contains("jpeg") || m.contains("jpg")) return ".jpg";
        }
        if (d != null && d.length > 3 && (d[0] & 0xFF) == 0xFF && (d[1] & 0xFF) == 0xD8) return ".jpg";
        if (d != null && d.length > 4 && (d[0] & 0xFF) == 0x89 && d[1] == 'P') return ".png";
        return ".jpg";
    }

    /** QQ 音乐进程的 cache 目录（通过 ActivityThread.currentApplication() 获取）。 */
    private static File cacheDir() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method curApp = at.getMethod("currentApplication");
            Object app = curApp.invoke(null);
            if (app instanceof Context) {
                File d = ((Context) app).getCacheDir();
                if (d != null) return d;
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread != null) {
                Object app = at.getMethod("getApplication").invoke(thread);
                if (app instanceof Context) return ((Context) app).getCacheDir();
            }
        } catch (Throwable ignored) {
        }
        try {
            String tmp = System.getProperty("java.io.tmpdir");
            if (tmp != null && !tmp.isEmpty()) return new File(tmp);
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String shortUrl(String s) {
        if (s == null) return null;
        return s.length() > 90 ? s.substring(0, 90) + "…" : s;
    }
}
