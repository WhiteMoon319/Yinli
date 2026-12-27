package io.github.whitemoon319.yinli;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;

import java.io.File;

/**
 * 运行时自动发现（带缓存）：QQ 音乐升级后首次启动时扫描 APK 里的 dex，
 * 用锚点重新定位 hook 目标；结果按 versionCode + lastUpdateTime 缓存在
 * 宿主应用的 files/yinli_targets.txt。歌词等历史功能保留旧版兜底，播放控制仅使用本次发现结果。
 */
final class QqDiscovery {

    static final String TARGET_PACKAGE = "com.tencent.qqmusic";
    /** 发现算法版本：逻辑有变时 +1，强制丢弃旧缓存。 */
    private static final int ALGO_VERSION = 12;

    private static volatile Targets sTargets;

    private QqDiscovery() {}

    static Targets resolve(ClassLoader cl) {
        Targets t = sTargets;
        if (t != null) return t;
        synchronized (QqDiscovery.class) {
            if (sTargets != null) return sTargets;
            Targets r = doResolve(cl);
            sTargets = r;
            return r;
        }
    }

    static void reset() {
        synchronized (QqDiscovery.class) {
            sTargets = null;
        }
    }

    private static Targets doResolve(ClassLoader cl) {
        Targets legacy = Targets.legacy();
        try {
            PackageInfo pi = hostPackageInfo();
            if (pi == null) {
                Utils.logW("discovery: no PackageInfo, use legacy names");
                return legacy;
            }
            long key = cacheKey(pi);
            File cache = cacheFile(pi);
            Targets cached = Targets.load(cache);
            if (cached != null && cached.cacheKey == key && cached.isCoreDiscovered()
                    && validate(cached, cl)) {
                Utils.log("discovery: cache hit (" + (cache == null ? "?" : cache.getAbsolutePath()) + ")");
                return cached;
            }

            File[] apks = apkFiles(pi);
            Utils.log("discovery: scanning " + apks.length + " apk(s), version=" + key);
            long t0 = System.currentTimeMillis();
            StringBuilder logBuf = new StringBuilder();
            Targets scanned = TargetDiscovery.scanApks(apks, logBuf);
            long dt = System.currentTimeMillis() - t0;
            String[] lines = logBuf.toString().split("\n");
            for (String line : lines) {
                if (!line.isEmpty()) Utils.log("disc: " + line);
            }
            Targets merged = Targets.merge(legacy, scanned);
            boolean ok = !scanned.scanIncomplete && scanned.isCoreDiscovered() && validate(merged, cl);
            if (ok) {
                merged.cacheKey = key;
                if (cache != null) merged.save(cache);
                Utils.log("discovery OK in " + dt + "ms: loader=" + merged.loaderBase
                        + " player=" + merged.playerLoaderClass
                        + " cover=" + merged.coverOuterClass
                        + " songs=" + merged.songTitleMethod + "/" + merged.songPathMethod);
            } else {
                Utils.logW("discovery incomplete (" + dt + "ms), keeping legacy for missing parts");
            }
            return merged;
        } catch (Throwable t) {
            Utils.logE("discovery failed, use legacy names", t);
            return legacy;
        }
    }

    private static boolean validate(Targets t, ClassLoader cl) {
        String[] classes = {t.loaderBase, t.taskClass, t.helperClass, t.playerLoaderClass,
                t.songInfoClass, t.coverOuterClass, t.coverStaticClass, t.imageLoaderClass};
        for (String name : classes) {
            if (name == null || name.isEmpty()) continue;
            try {
                Class.forName(name, false, cl);
            } catch (Throwable e) {
                Utils.logW("discovery validate failed: " + name + ": " + e);
                return false;
            }
        }
        return true;
    }

    private static long cacheKey(PackageInfo pi) {
        long vc = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : (pi.versionCode & 0xffffffffL);
        return (vc * 131L + pi.lastUpdateTime) * 100L + ALGO_VERSION;
    }

    private static File cacheFile(PackageInfo pi) {
        try {
            ApplicationInfo ai = pi.applicationInfo;
            if (ai == null || ai.dataDir == null) return null;
            File dir = new File(ai.dataDir, "files");
            if (!dir.isDirectory()) dir.mkdirs();
            return new File(dir, "yinli_targets.txt");
        } catch (Throwable t) {
            return null;
        }
    }

    private static File[] apkFiles(PackageInfo pi) {
        java.util.ArrayList<File> out = new java.util.ArrayList<>();
        try {
            ApplicationInfo ai = pi.applicationInfo;
            out.add(ai == null || ai.sourceDir == null ? null : new File(ai.sourceDir));
            if (ai != null && ai.splitSourceDirs != null) {
                for (String s : ai.splitSourceDirs) out.add(s == null ? null : new File(s));
            }
        } catch (Throwable ignored) {
            out.add(null);
        }
        return out.toArray(new File[0]);
    }

    private static PackageInfo hostPackageInfo() {
        try {
            Context ctx = hostContext();
            if (ctx == null) return null;
            PackageManager pm = ctx.getPackageManager();
            return pm.getPackageInfo(TARGET_PACKAGE, 0);
        } catch (Throwable t) {
            Utils.logW("hostPackageInfo failed: " + t);
            return null;
        }
    }

    private static Context hostContext() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) return (Context) app;
        } catch (Throwable ignored) {
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread != null) {
                Object sys = at.getMethod("getSystemContext").invoke(thread);
                if (sys instanceof Context) {
                    Context sc = (Context) sys;
                    try {
                        return sc.createPackageContext(TARGET_PACKAGE, 0);
                    } catch (Throwable ignored) {
                        return sc;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
