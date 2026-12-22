package io.github.whitemoon319.yinli;

import android.content.Context;
import android.util.Log;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface.HookHandle;
import io.github.libxposed.api.XposedModule;
import io.github.whitemoon319.yinli.glass.GlassNavOverlay;

/**
 * LSPosed 模块入口（libxposed API 102），支持热重载（module.prop autoHotReload=true）。
 *
 * <p>API 102 热重载：模块 APK 更新时，框架让旧代调 onHotReloading（返回 true 才继续），
 * 然后加载新代并调 onHotReloaded。默认 onHotReloaded 只把旧 HookHandle 全部 unhook，
 * 不会重放 onPackageReady，所以新代要自己重新安装 hook。
 */
public class ModuleMain extends XposedModule {

    private static final String TAG = "QQMusicLrc";

    private static void record(String msg) { Utils.record("I", msg); }
    private static void record(String msg, Throwable t) { Utils.recordError(msg, t); }
    private static final String TARGET_PACKAGE = "com.tencent.qqmusic";

    static volatile XposedModule sInstance;

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        sInstance = this;
        String msg = "module loaded, process=" + param.getProcessName() + ", api=" + getApiVersion();
        log(Log.INFO, TAG, msg);
        record(msg);
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        sInstance = this;
        String pkg = param.getPackageName();
        log(Log.INFO, TAG, "onPackageReady: " + pkg);
        record("onPackageReady: " + pkg);
        if (!TARGET_PACKAGE.equals(pkg)) return;
        install(param.getClassLoader());
    }

    // ------------------------------------------------------------------ hot reload (API 102)

    @Override
    public boolean onHotReloading(HotReloadingParam param) {
        String proc = "";
        try {
            proc = android.app.Application.getProcessName();
        } catch (Throwable ignored) {
        }
        log(Log.INFO, TAG, "onHotReloading: accept hot reload, process=" + proc
                + ", extras=" + param.getExtras());
        try { Yinli.close(); } catch (Throwable ignored) {}
        if (TARGET_PACKAGE.equals(proc)) {
            try {
                GlassNavOverlay.shutdown();
            } catch (Throwable t) {
                log(Log.WARN, TAG, "could not detach glass overlay", t);
            }
        }
        return true;
    }

    @Override
    public void onHotReloaded(HotReloadedParam param) {
        sInstance = this;
        try {
            int oldCount = param.getOldHookHandles().size();
            for (HookHandle h : param.getOldHookHandles()) {
                try {
                    h.unhook();
                } catch (Throwable ignored) {
                }
            }
            log(Log.INFO, TAG, "onHotReloaded: unhooked " + oldCount + " old handles, process="
                    + param.getProcessName() + ", saved=" + param.getSavedInstanceState());
            record("onHotReloaded: unhooked " + oldCount + " old handles, process=" + param.getProcessName());

            Context app = currentApp();
            if (app == null) {
                log(Log.WARN, TAG, "onHotReloaded: no Application context, skip reinstall");
                return;
            }
            String pkg = app.getPackageName();
            log(Log.INFO, TAG, "onHotReloaded: pkg=" + pkg);
            if (!TARGET_PACKAGE.equals(pkg)) return;

            LyricInjector.resetForHotReload();
            QqDiscovery.reset();
            install(app.getClassLoader());
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "onHotReloaded failed", t);
        }
    }

    private void install(ClassLoader cl) {
        try {
            HookInstaller.install(this, cl);
            log(Log.INFO, TAG, "hooks installed");
            record("hooks installed");
        } catch (Throwable t) {
            log(Log.ERROR, TAG, "install hooks failed", t);
            record("install hooks failed: " + t, t);
        }
    }

    /** 通过 ActivityThread 拿当前进程的 Application 上下文（主进程与服务进程都有）。 */
    private static Context currentApp() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            try {
                Method curApp = at.getMethod("currentApplication");
                Object app = curApp.invoke(null);
                if (app instanceof Context) return (Context) app;
            } catch (NoSuchMethodException ignored) {
            }
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread != null) {
                Method getApp = at.getMethod("getApplication");
                Object app = getApp.invoke(thread);
                if (app instanceof Context) return (Context) app;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
