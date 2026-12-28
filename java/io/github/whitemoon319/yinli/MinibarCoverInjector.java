package io.github.whitemoon319.yinli;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collection;

/**
 * 首页/底部 minibar 小封面注入。
 *
 * <p>minibar 不走 URL 图片加载：它由 MinibarImageLoaderHelper（类里有日志标签
 * "MinibarImageLoaderHelper"）用 Bitmap LRU 缓存直接分发给监听者。
 * 该加载器用 Tencent ImageLoader 加载 `file://` 封面会失败并缓存成“无封面”，
 * 于是显示默认灰底音符占位图。
 *
 * <p>做法：hook 它的 getSongPic 入口（静态 (SongInfo)V 方法，代码含 "getSongPic" 日志），
 * 当我们的封面是本地内嵌封面（CoverInjector 返回 file://）时：
 *   1) 直接解码封面文件得到 Bitmap；
 *   2) 清掉“无封面”缓存列表；
 *   3) 调它的私有方法把 (url, bitmap) 放进 LRU 缓存；
 *   4) 继续执行原方法 → 原逻辑命中缓存，通过监听者把真封面发给 minibar。
 *
 * <p>所有成员都用反射按签名/字段类型定位（helper 类名与入口方法名来自运行时 discovery）。
 */
final class MinibarCoverInjector {

    private static Class<?> sHelperCls;
    private static Field sHelperField;    // 单例字段（只保存 Field，不在此处 get，避免提前触发类初始化）
    private static Object sHelper;
    private static Method sPutCache;      // (SongInfo, Bitmap, String)V
    private static Field sNullCacheField; // MinibarPicLruList（无封面缓存）
    private static Field sBitmapCacheField; // LruCache<SongInfo, Pair<String,Bitmap>>
    private static Field sCurrentSongField; // 当前 SongInfo
    private static Method sRefreshEntry;    // public void (SongInfo) → 刷新入口

    private MinibarCoverInjector() {}

    static synchronized void init(Class<?> helperCls, Class<?> songCls) {
        sHelperCls = helperCls;
        sHelperField = null;
        sHelper = null;
        sPutCache = null;
        sNullCacheField = null;
        sBitmapCacheField = null;
        sCurrentSongField = null;
        sRefreshEntry = null;
        if (helperCls == null || songCls == null) return;
        try {
            // 只做类结构反射，不读取静态字段（避免触发宿主类 <clinit>）
            for (Field f : helperCls.getDeclaredFields()) {
                int mod = f.getModifiers();
                Class<?> ft = f.getType();
                if (!Modifier.isStatic(mod)) continue;
                if (sHelperField == null && ft == helperCls) {
                    f.setAccessible(true);
                    sHelperField = f;
                } else if (sBitmapCacheField == null && LruCache.class.isAssignableFrom(ft)) {
                    f.setAccessible(true);
                    sBitmapCacheField = f;
                } else if (sNullCacheField == null) {
                    String tn = ft.getName();
                    if (tn.contains("MinibarPicLruList") || "MinibarPicLruList".equals(ft.getSimpleName())
                            || (Collection.class.isAssignableFrom(ft) && "c".equals(f.getName()))) {
                        f.setAccessible(true);
                        sNullCacheField = f;
                    }
                }
                if (songCls.isAssignableFrom(ft) && sCurrentSongField == null && ft != helperCls) {
                    f.setAccessible(true);
                    sCurrentSongField = f;
                }
            }
            for (Method m : helperCls.getDeclaredMethods()) {
                Class<?>[] ps = m.getParameterTypes();
                int mod = m.getModifiers();
                if (m.getReturnType() == void.class && ps.length == 3
                        && ps[0].isAssignableFrom(songCls)
                        && ps[1] == Bitmap.class && ps[2] == String.class) {
                    m.setAccessible(true);
                    sPutCache = m;
                } else if (!Modifier.isStatic(mod) && Modifier.isPublic(mod)
                        && m.getReturnType() == void.class && ps.length == 1
                        && ps[0].isAssignableFrom(songCls)) {
                    m.setAccessible(true);
                    sRefreshEntry = m;
                }
            }
            Utils.log("minibar injector init(meta): helper=" + helperCls.getName()
                    + " singleton=" + (sHelperField != null ? sHelperField.getName() : null)
                    + " put=" + (sPutCache != null ? sPutCache.getName() : null)
                    + " nullCache=" + (sNullCacheField != null ? sNullCacheField.getName() : null)
                    + " bmpCache=" + (sBitmapCacheField != null ? sBitmapCacheField.getName() : null)
                    + " refresh=" + (sRefreshEntry != null ? sRefreshEntry.getName() : null));
        } catch (Throwable t) {
            Utils.logE("MinibarCoverInjector init failed", t);
        }
    }

    /** 延迟到真正调用时再拿单例实例，此时宿主类已由 UI 初始化完成。 */
    private static Object helperInstance() {
        if (sHelper != null) return sHelper;
        try {
            if (sHelperField != null) sHelper = sHelperField.get(null);
        } catch (Throwable ignored) {
        }
        if (sHelper == null && sHelperCls != null) {
            try {
                java.lang.reflect.Constructor<?> c = sHelperCls.getDeclaredConstructor();
                c.setAccessible(true);
                sHelper = c.newInstance();
            } catch (Throwable ignored) {
            }
        }
        return sHelper;
    }

    /** 在 helper 的 getSongPic(SongInfo) 入口前调用：准备我们的本地封面 Bitmap。 */
    static void beforeSongPic(Object song) {
        if (song == null) return;
        Yinli.onSong(song);
        if (!Yinli.enabled("covers") || sPutCache == null) return;
        try {
            Object helper = helperInstance();
            if (helper == null) return;
            // 已经有真实封面缓存就不重复解码
            if (sBitmapCacheField != null) {
                Object cache = sBitmapCacheField.get(null);
                if (cache instanceof LruCache) {
                    @SuppressWarnings("rawtypes")
                    Object cached = ((LruCache) cache).get(song);
                    if (cached != null) return;
                }
            }
            String url = CoverInjector.coverUrlFor(song);
            if (url == null || !url.startsWith("file://")) {
                return; // 在线歌/网易云 http 封面走原逻辑
            }
            File file = new File(url.substring("file://".length()));
            if (!file.isFile() || file.length() <= 0) return;
            Bitmap bm = Yinli.INSTANCE.decode(file);
            if (bm == null) {
                Utils.log("minibar preload: decode failed: " + file.getName());
                return;
            }
            if (sNullCacheField != null) {
                try {
                    Object c = sNullCacheField.get(null);
                    if (c instanceof Collection<?>) ((Collection<?>) c).clear();
                } catch (Throwable ignored) {
                }
            }
            sPutCache.invoke(helper, song, bm, url);
            Utils.log("minibar cover preload OK: " + Songs.title(song) + " " + bm.getWidth()
                    + "x" + bm.getHeight() + " (" + file.getName() + ")");
        } catch (Throwable t) {
            Utils.logE("minibar preload failed", t);
        }
    }

    /** 如果当前正在播放的歌已经加载过失败缓存，主动触发一次刷新（安装/热重载后立刻生效）。 */
    static void refreshCurrent() {
        if (sRefreshEntry == null || sCurrentSongField == null) return;
        try {
            Object helper = helperInstance();
            if (helper == null) return;
            Object song = sCurrentSongField.get(null);
            if (song == null) return;
            Yinli.onSong(song);
            sRefreshEntry.invoke(helper, song);
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Bitmap rawBitmap(Object song) {
        try {
            if (song == null || sBitmapCacheField == null) return null;
            Object value = ((LruCache)sBitmapCacheField.get(null)).get(song);
            if (value == null) return null;
            Bitmap b = (Bitmap)value.getClass().getMethod("getSecond").invoke(value);
            return b != null && !b.isRecycled() ? b.copy(Bitmap.Config.ARGB_8888, false) : null;
        } catch (Throwable ignored) { return null; }
    }

    static Object currentSong() {
        try { return sCurrentSongField == null ? null : sCurrentSongField.get(null); }
        catch (Throwable ignored) { return null; }
    }

    static void reloadCurrent() {
        try {
            Object song = sCurrentSongField == null ? null : sCurrentSongField.get(null);
            Object cache = sBitmapCacheField == null ? null : sBitmapCacheField.get(null);
            if (song != null && cache instanceof LruCache) ((LruCache) cache).remove(song);
        } catch (Throwable ignored) {}
        refreshCurrent();
    }
}
