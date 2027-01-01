package io.github.whitemoon319.yinli;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;

import io.github.whitemoon319.yinli.glass.GlassNavOverlay;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * 安装针对 QQ 音乐的 Hook（目标类/方法名来自 QqDiscovery 运行时发现）。
 */
final class HookInstaller {

    private HookInstaller() {}

    static void install(XposedModule xp, ClassLoader cl) {
        Targets targets = QqDiscovery.resolve(cl);
        boolean ok = LyricInjector.init(cl, targets);
        if (!ok) {
            Utils.logW("HookInstaller: LyricInjector.init returned false, hooks still attempted");
        }

        try { Yinli.start(targets, isMainProcess()); } catch (Throwable error) { Utils.logE("settings init failed", error); }
        if (isMainProcess()) {
            hookSettings(xp,cl,targets);
            hookFavoriteClick(xp,cl,targets);
            hookQueue(xp, cl, targets);
            hookSongSearch(xp,cl,targets,true);
            hookSongSearch(xp,cl,targets,false);
        }
        hookStream(xp,cl);
        hookFavoritePath(xp,cl,targets);
        hookFileCheck(xp,cl,targets);
        hookLoaderCallback(xp, targets);
        hookParseHelper(xp, targets);
        hookMusicDiskPlaceholder(xp, cl, targets);
        hookCover(xp, cl, targets);
        hookMinibarCover(xp, cl, targets);
        hookGlassNav(xp, cl, targets);
    }

    // Both processes can hold their own copies of the original local song. Resolve
    // the path before QQ determines row availability or filters a queue candidate.
    private static void hookFavoritePath(XposedModule xp, ClassLoader cl, Targets t) {
        if (!t.has(Targets.Part.FILE_CHECK) || t.songPathMethod == null) return;
        try {
            Class<?> song = Class.forName(t.songInfoClass, false, cl);
            Method getter = song.getMethod(t.songPathMethod);
            Method kind = song.getMethod("b5");
            if (getter.getReturnType() != String.class || kind.getReturnType() != int.class) return;
            xp.hook(getter).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                String raw = (String) chain.proceed();
                if (raw != null && !raw.isEmpty() && !raw.contains("ne-stream-")) return raw;
                try {
                    Object item = chain.getThisObject();
                    if (item != null && FavoriteLinks.active()) {
                        String local = FavoriteLinks.path(item, (Integer) kind.invoke(item), raw);
                        if (local != null) return local;
                    }
                } catch (Throwable ignored) { }
                return raw;
            });
            Utils.log("catalog favorite path ready");
        } catch (Throwable e) { Utils.logW("favorite path unavailable " + e.getClass().getSimpleName()); }
    }

    // MyFavorSongListFragment.touchAtSong reads getAllSongInfo() BEFORE the native file
    // check. Missing files never reach beforePlaySong. Leave other lists and play-all alone.
    private static void hookFavoriteClick(XposedModule xp, ClassLoader cl, Targets t) {
        if (!t.queueReady() || !t.has(Targets.Part.FILE_CHECK)) return;
        try {
            Class<?> page = Class.forName("com.tencent.qqmusic.fragment.mymusic.myfavor.MyFavorSongListFragment", false, cl);
            Class<?> song = Class.forName(t.songInfoClass, false, cl);
            Method touch = page.getDeclaredMethod("touchAtSong", int.class, View.class);
            Method rows = page.getMethod("getAllSongInfo");
            Method path = song.getMethod(t.songPathMethod);
            Method kind = song.getMethod("b5"); // local 0 / synced local 21 in the verified 21.0.7.8 build
            if (touch.getReturnType() != void.class || !java.util.List.class.isAssignableFrom(rows.getReturnType())
                    || path.getReturnType() != String.class || kind.getReturnType() != int.class) return;
            ThreadLocal<Boolean> replay = new ThreadLocal<>();
            xp.hook(touch).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                Object owner = chain.getThisObject();
                if (owner == null || owner.getClass() != page || replay.get() != null) return chain.proceed();
                try {
                    long request = SyncedFavorite.nextClick();
                    int index = (Integer) chain.getArg(0);
                    View row = (View) chain.getArg(1);
                    if (row != null && index >= 0 && CloudStream.INSTANCE.enabled() && !Yinli.INSTANCE.getStopped()) {
                        java.util.List<?> list = (java.util.List<?>) rows.invoke(owner);
                        Object item = index < list.size() ? list.get(index) : null;
                        if (song.isInstance(item)) {
                            int type = (Integer) kind.invoke(item);
                            if (type == 0 || type == 21) {
                                Activity host = ContextsKt.activityOf(row.getContext());
                                if (host == null) host = (Activity) page.getMethod("getActivity").invoke(owner);
                                if (host != null && SyncedFavorite.onClick(request, host, row, item, type,
                                        (String) path.invoke(item), () -> {
                                            try { return (String) path.invoke(item); }
                                            catch (Exception ignored) { return null; }
                                        }, () -> {
                                            try { return ((java.util.List<?>) rows.invoke(owner)).get(index) == item; }
                                            catch (Exception ignored) { return false; }
                                        }, () -> {
                                            replay.set(true);
                                            try { touch.invoke(owner, index, row); }
                                            catch (Exception ignored) { Utils.logW("favorite native click unavailable"); }
                                            finally { replay.remove(); }
                                        })) return null;
                            }
                        }
                    }
                } catch (Throwable error) { Utils.logW("favorite row " + error.getClass().getSimpleName()); }
                return chain.proceed();
            });
            Utils.log("catalog favorite click ready");
        } catch (Throwable error) { Utils.logW("favorite click unavailable " + error.getClass().getSimpleName()); }
    }

    private static void hookStream(XposedModule xp,ClassLoader cl) {
        try {
            String pkg="com.tencent.qqmusic.mediaplayer.";
            Class<?> player=cl.loadClass(pkg+"CommonPlayer");
            Method factory=player.getMethod("setDataSource",cl.loadClass(pkg+"upstream.IDataSourceFactory"));
            // PASSTHROUGH: a host exception must reach the caller. PROTECTIVE
            // would swallow it and retry the original method, double-calling it.
            xp.hook(factory).setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH).intercept(chain->{
                Object input=chain.getArg(0);
                if(CloudStream.isOverrideFactory(input)) return chain.proceed();
                android.content.Context ctx=Yinli.streamContext();
                ExtAttachRules.Selection selection=ExtAttachRules.original();
                try {
                    if(ctx!=null) selection=ExtOverride.prepare(ctx,cl,CloudStream.INSTANCE.localPath(input),chain.getThisObject());
                } catch(Throwable t) { Utils.logW("ext override stream "+t.getClass().getSimpleName()); }
                if(!selection.isOverride()) {
                    try {
                        Object replacement=CloudStream.replaceLocal(ctx,cl,input);
                        if(replacement!=null) selection=ExtAttachRules.catalog(replacement);
                    } catch(Throwable t) { Utils.logW("catalog factory unavailable "+t.getClass().getSimpleName()); }
                }
                // Proceed exactly once. ExtAttachRules acknowledges only after a
                // normal return; a host exception propagates without a retry.
                ExtAttachRules.Selection selected=selection;
                Object result=ExtAttachRules.run(selected, (has,replacement) ->
                        has?chain.proceed(new Object[]{replacement}):chain.proceed(),
                        b -> ExtOverride.markApplied(ctx,b));
                if(selected.isOverride()) Utils.log("ext override data source attached");
                else if(selected.replacement!=null) Utils.log("catalog native stream attached");
                return result;
            });
            for(Method method:player.getDeclaredMethods()) {
                if(!method.getName().equals("setDataSource")) continue;
                Class<?>[] args=method.getParameterTypes();
                boolean path=args.length==1 && args[0]==String.class;
                boolean track=args.length==1 && args[0].getName().equals(pkg+"audioplaylist.TrackInfo");
                boolean uri=args.length>=2 && args[0]==android.content.Context.class && args[1]==android.net.Uri.class;
                if(!path && !track && !uri) continue;
                xp.hook(method).setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH).intercept(chain->{
                    final Object self=chain.getThisObject();
                    final android.content.Context ctx=Yinli.streamContext();
                    Object arg=null;
                    String raw="";
                    ExtAttachRules.Selection selection=ExtAttachRules.original();
                    try {
                        arg=chain.getArg(uri?1:0);
                        if(track && arg!=null) arg=arg.getClass().getMethod("e").invoke(arg);
                        raw=String.valueOf(arg);
                        if(ctx!=null) selection=ExtOverride.prepare(ctx,cl,raw,self);
                    } catch(Throwable overrideError) { Utils.logW("ext override stream "+overrideError.getClass().getSimpleName()); }
                    if(selection.isOverride()) {
                        ExtAttachRules.run(selection, (has,replacement) -> bindHostFactory(self,cl,pkg,replacement),
                                b -> ExtOverride.markApplied(ctx,b));
                        Utils.log("ext override data source attached");
                        return null;
                    }
                    if(CloudStream.handles(raw)) {
                        try {
                            if(CloudStream.bind(ctx,cl,self,raw)) return null;
                        } catch(Throwable t) {
                            if(t instanceof java.lang.reflect.InvocationTargetException) {
                                // attach already called the host; never retry it here
                                Throwable cause=t.getCause();
                                throw cause==null?t:cause;
                            }
                            Utils.logW("catalog stream unavailable");
                        }
                    }
                    return chain.proceed();
                });
            }
        } catch(Throwable ignored) { Utils.logW("catalog stream hook unavailable"); }
    }

    private static Object bindHostFactory(Object player,ClassLoader cl,String pkg,Object factory) throws Throwable {
        try {
            return player.getClass().getMethod("setDataSource",cl.loadClass(pkg+"upstream.IDataSourceFactory"))
                    .invoke(player,factory);
        } catch(java.lang.reflect.InvocationTargetException e) {
            Throwable cause=e.getCause();
            throw cause==null?e:cause;
        }
    }

    private static void hookFileCheck(XposedModule xp,ClassLoader cl,Targets t) {
        if(!t.has(Targets.Part.FILE_CHECK)) { Utils.logW("song file check targets unavailable"); return; }
        try {
            Class<?> song=cl.loadClass(t.songInfoClass);
            Method check=song.getMethod(t.catalog("fileCheck"));
            xp.hook(check).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                Object result=chain.proceed();
                if(Boolean.TRUE.equals(result)) return result;
                try {
                    Object self=chain.getThisObject();
                    String path=self==null?null:Songs.path(self);
                    android.content.Context ctx=Yinli.streamContext();
                    if(ctx!=null && CloudStream.handles(path)) {
                        java.io.File f=CloudStream.INSTANCE.markerAny(ctx.getCacheDir(),path);
                        if(f!=null && f.isFile() && f.length()>0) {
                            Utils.log("catalog ticket accepted by song file check");
                            return Boolean.TRUE;
                        }
                    }
                } catch(Throwable ignored) {}
                return result;
            });
            Utils.log("song file check hooked "+t.catalog("fileCheck"));
        } catch(Throwable e) { Utils.logW("song file check unavailable "+e.getClass().getSimpleName()); }
    }

    private static void hookSettings(XposedModule xp,ClassLoader cl,Targets t) {
        if(!t.has(Targets.Part.SETTINGS)) { Utils.logW("settings targets unavailable"); return; }
        try {
            Class<?> type=cl.loadClass(t.catalog("settingsOwner"));
            Class<?> base=cl.loadClass(t.catalog("settingsBase"));
            if(type.getSuperclass()!=base) return;
            Field context=base.getDeclaredField(t.catalog("settingsContext")), list=base.getDeclaredField(t.catalog("settingsList"));
            if(context.getType()!=android.content.Context.class || list.getType()!=java.util.List.class) return;
            context.setAccessible(true);list.setAccessible(true);
            for(String name:new String[]{"onCreate","rebuildSetting"}) {
                xp.hook(base.getDeclaredMethod(name)).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                    Object result=chain.proceed();
                    Object owner=chain.getThisObject();
                    if(owner!=null && owner.getClass()==type) try {
                        HostSettings.insert(cl,(android.content.Context)context.get(owner),(java.util.List)list.get(owner));
                    } catch(Throwable error) { Utils.logW("settings row unavailable "+error.getClass().getSimpleName()); }
                    return result;
                });
            }
        } catch(Throwable ignored) { Utils.logW("settings unavailable"); }
    }

    // Limit the callbacks to actual song tabs, excluding ringtones and other subclasses.
    private static void hookSongSearch(XposedModule xp,ClassLoader cl,Targets t,boolean modern) {
        if(!t.searchReady(modern)) return;
        String suffix=modern?"New":"";
        String key=modern?"modern":"classic";
        String gson="com.tencent.qqmusic.business.online.response.gson.";
        try {
            Class<?> fragment=Class.forName(t.catalog(key+"Fragment"),false,cl);
            Class<?> view=Class.forName(t.catalog(key+"Row"),false,cl);
            Class<?> item=Class.forName(gson+"SearchResultItemSongGson",false,cl);
            Method load=fragment.getDeclaredMethod(t.catalog(key+"Load"),Class.forName(gson+"SearchResultRespGson",false,cl),int.class);
            Method bind=modern?view.getDeclaredMethod("setData",item,int.class):view.getDeclaredMethod("setData",item,
                Class.forName("com.tencent.qqmusicplayerprocess.songinfo.SongInfo",false,cl),int.class);
            Method clear=fragment.getDeclaredMethod(t.catalog(key+"Clear"));
            Method destroy=fragment.getDeclaredMethod("onDestroy");
            SearchAccess access=new SearchAccess(t,cl,modern,fragment,view,item);
            for (Method end:new Method[]{clear,destroy}) {
                xp.hook(end).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                    Object owner=chain.getThisObject();
                    if(owner!=null && owner.getClass()==fragment) CloudSearch.reset(owner);
                    return chain.proceed();
                });
            }
            xp.hook(bind).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                Object result=chain.proceed();
                Object row=chain.getThisObject();
                if(row instanceof android.widget.LinearLayout && row.getClass()==view) {
                    try { CloudSearch.bind((android.widget.LinearLayout)row,chain.getArg(0)); }
                    catch(Throwable e){Utils.logW("search row "+e.getClass().getSimpleName());}
                }
                return result;
            });
            xp.hook(load).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain->{
                Object result=chain.proceed();
                Object owner=chain.getThisObject();
                if(owner!=null && owner.getClass()==fragment && chain.getArg(0)!=null) {
                    try { CloudSearch.response(owner,chain.getArg(0),(Integer)chain.getArg(1),access); }
                    catch(Throwable e){Utils.logW("search response "+e.getClass().getSimpleName());}
                }
                return result;
            });
            Utils.log("search tab ready "+fragment.getSimpleName());
        } catch(Throwable e) {Utils.logW("search tab unavailable "+suffix+" "+e.getClass().getSimpleName());}
    }

    /**
     * 首页底部导航 MainDeskNavigateContainer.setSelectedItem(int)：
     * 让原生底栏隐藏，并在同一 Activity 上叠加 Miuix 液态玻璃 Compose 底栏。
     */
    private static void hookGlassNav(XposedModule xp, ClassLoader cl, Targets t) {
        try {
            if (!isMainProcess()) {
                Utils.log("skip glass nav hook in non-main process");
                return;
            }
            if (t.deskNavClass == null || t.deskNavSelectMethod == null) {
                Utils.logW("deskNav class unknown, skip glass nav hook");
                return;
            }
            Class<?> navCls = Class.forName(t.deskNavClass, false, cl);
            String methodName = t.deskNavSelectMethod;
            Method m = Utils.method(navCls, methodName, int.class);
            if (m == null) {
                Utils.logW("glass nav select method not found: " + t.deskNavClass + "#" + methodName);
                return;
            }
            xp.hook(m)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object res = chain.proceed();
                        try {
                            Object self = chain.getThisObject();
                            Object arg = chain.getArg(0);
                            if (self instanceof android.view.ViewGroup && arg instanceof Integer) {
                                GlassNavOverlay.onNavChanged((android.view.ViewGroup) self, (Integer) arg);
                            }
                        } catch (Throwable th) {
                            Utils.log("glass nav notify error: " + th);
                        }
                        return res;
                    });
            if (t.bottomPlayClass != null && t.bottomPlayMainMethod != null) {
                try {
                    Class<?> ctrl = Class.forName(t.bottomPlayClass, false, cl);
                    Method k0 = Utils.method(ctrl, t.bottomPlayMainMethod, boolean.class);
                    if (k0 != null) {
                        xp.hook(k0)
                                .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                                .intercept(chain -> {
                                    Object res = chain.proceed();
                                    try {
                                        Object arg = chain.getArg(0);
                                        if (arg instanceof Boolean) {
                                            GlassNavOverlay.onMainFragmentChanged(chain.getThisObject(), (Boolean) arg);
                                        }
                                    } catch (Throwable ignored) {
                                    }
                                    return res;
                                });
                        Utils.log("hooked " + t.bottomPlayClass + "#" + t.bottomPlayMainMethod + "(Z)");
                    } else {
                        Utils.logW("bottom controller main method not found: " + t.bottomPlayClass);
                    }
                } catch (Throwable th2) {
                    Utils.logE("hook bottom controller failed", th2);
                }
            }
            // 热重载不会重新触发页面创建，需主动定位已经挂载的底栏。
            try {
                new Handler(Looper.getMainLooper()).postDelayed(() -> probeExistingNav(t), 900);
            } catch (Throwable ignored) {
            }
            Utils.log("hooked glass nav " + t.deskNavClass + "#" + methodName);
        } catch (Throwable th) {
            Utils.logE("hook glass nav failed", th);
        }
    }

    private static void hookQueue(XposedModule xp, ClassLoader cl, Targets t) {
        try {
            if (t == null || t.queueDialogClass == null || t.queueShowMethod == null) return;
            String cls = t.queueDialogClass;
            String showName = t.queueShowMethod;
            Class<?> c = Class.forName(cls, false, cl);
            Method show = c.getDeclaredMethod(showName);
            xp.hook(show).setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE).intercept(chain -> {
                Object out = chain.proceed();
                try { HostUi.onQueue(chain.getThisObject()); } catch (Throwable ignored) { }
                return out;
            });
            Utils.log("hooked native playback queue");
        } catch (Throwable e) { Utils.logW("queue unavailable " + e); }
    }

    static void probeExistingNav(Targets t) {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object thread = at.getMethod("currentActivityThread").invoke(null);
            if (thread == null) return;
            Field mf = at.getDeclaredField("mActivities");
            mf.setAccessible(true);
            Object m = mf.get(thread);
            if (!(m instanceof Map)) return;
            for (Object rec : ((Map<?, ?>) m).values()) {
                if (rec == null) continue;
                Field af = rec.getClass().getDeclaredField("activity");
                af.setAccessible(true);
                Object ao = af.get(rec);
                if (!(ao instanceof Activity)) continue;
                Activity act = (Activity) ao;
                if (act.getWindow() != null && act.getWindow().getDecorView().getWindowVisibility() == View.VISIBLE) HostUi.bind(act);
                if (t.deskNavClass == null || act.isFinishing() || !"com.tencent.qqmusic.activity.AppStarterActivity".equals(act.getClass().getName())) continue;
                if (android.os.Build.VERSION.SDK_INT >= 17 && act.isDestroyed()) continue;
                View content = act.findViewById(android.R.id.content);
                if (!(content instanceof ViewGroup)) continue;
                View nav = findViewByClassName((ViewGroup) content, t.deskNavClass);
                if (nav == null) continue;
                // Unknown selection is left unresolved until the native row is laid out.
                int key = -1;
                if (t.bottomPlayClass != null && t.bottomPlayMainField != null) {
                    Object ctrl = findFieldValueByType(act, t.bottomPlayClass);
                    if (ctrl != null) {
                        String fld = t.bottomPlayMainField;
                        Object ov = Utils.getField(Utils.field(ctrl.getClass(), fld), ctrl);
                        if (ov instanceof Boolean) {
                            GlassNavOverlay.onMainFragmentChanged(ctrl, (Boolean) ov);
                        }
                    }
                }
                Utils.log("probe nav: act=" + act.getClass().getSimpleName()
                        + " nav=" + nav.getClass().getName() + " key=" + key);
                GlassNavOverlay.onNavChanged((ViewGroup) nav, key);
            }
        } catch (Throwable th) {
            Utils.logW("probeExistingNav: " + th);
        }
    }

    private static View findViewByClassName(ViewGroup root, String className) {
        if (root.getClass().getName().equals(className)) return root;
        for (int i = 0; i < root.getChildCount(); i++) {
            View ch = root.getChildAt(i);
            if (ch.getClass().getName().equals(className)) return ch;
            if (ch instanceof ViewGroup) {
                View r = findViewByClassName((ViewGroup) ch, className);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static Object findFieldValueByType(Object obj, String typeName) {
        if (obj == null || typeName == null) return null;
        for (Class<?> c = obj.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                if (!f.getType().getName().equals(typeName)) continue;
                try {
                    f.setAccessible(true);
                    return f.get(obj);
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    /**
     * 首页 minibar 小封面：hook MinibarImageLoaderHelper 的 getSongPic(SongInfo) 入口，
     * 在它查缓存前把我们的本地内嵌封面 Bitmap 塞进它的 LRU 缓存（file:// 它加载不了）。
     */
    private static void hookMinibarCover(XposedModule xp, ClassLoader cl, Targets t) {
        try {
            if (!isMainProcess()) {
                Utils.log("skip minibar cover hook in non-main process");
                return;
            }
            if (t.minibarHelperClass == null || t.minibarSongPicMethod == null) {
                Utils.logW("minibar helper unknown, skip minibar cover hook");
                return;
            }
            Class<?> helper = Class.forName(t.minibarHelperClass, false, cl);
            Class<?> songCls = Class.forName(t.songInfoClass, false, cl);
            Method m = Utils.method(helper, t.minibarSongPicMethod, songCls);
            if (m == null) {
                Utils.logW("minibar method not found: " + t.minibarHelperClass + "#" + t.minibarSongPicMethod);
                return;
            }
            MinibarCoverInjector.init(helper, songCls);
            xp.hook(m)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        try {
                            MinibarCoverInjector.beforeSongPic(chain.getArg(0));
                        } catch (Throwable ignored) {
                        }
                        return chain.proceed();
                    });
            // 延迟到 UI 就绪后刷新当前 minibar 封面（不在这里直接碰宿主静态字段，避免提前初始化）
            try {
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                    try {
                        MinibarCoverInjector.refreshCurrent();
                    } catch (Throwable ignored) {
                    }
                }, 1500);
            } catch (Throwable ignored) {
            }
            Utils.log("hooked minibar " + t.minibarHelperClass + "#" + t.minibarSongPicMethod);
        } catch (Throwable th) {
            Utils.logE("hook minibar cover failed", th);
        }
    }

    /**
     * 封面 URL 注入：由发现得到的封面入口方法（albumpic.b#e/i/o、albumpic.c#a、image.b#l 等）。
     * 原结果为空（本地/微云歌没有专辑 mid）时换成我们的（内嵌封面 file:// 或网易云封面 http）。
     */
    private static void hookCover(XposedModule xp, ClassLoader cl, Targets t) {
        Class<?> songCls;
        try {
            songCls = Class.forName(t.songInfoClass, false, cl);
        } catch (Throwable th) {
            Utils.logE("hookCover: SongInfo class not found", th);
            return;
        }
        hookCoverGroup(xp, cl, t.coverOuterClass, t.coverOuterMethods, songCls, "albumpic.b");
        hookCoverGroup(xp, cl, t.coverStaticClass, t.coverStaticMethods, songCls, "albumpic.c");
        hookCoverGroup(xp, cl, t.imageLoaderClass, t.imageLoaderMethods, songCls, "image.b");
    }

    private static void hookCoverGroup(XposedModule xp, ClassLoader cl, String clsName,
                                       java.util.List<String> methods, Class<?> songCls, String tag) {
        if (clsName == null || methods == null || methods.isEmpty()) return;
        for (String method : methods) {
            hookCoverMethod(xp, cl, clsName, method, songCls, tag + "#" + method);
        }
    }

    private static void hookCoverMethod(XposedModule xp, ClassLoader cl, String clsName,
                                        String method, Class<?> songCls, String tag) {
        try {
            Class<?> c = Class.forName(clsName, false, cl);
            Method m = Utils.method(c, method, songCls, int.class);
            if (m == null) {
                Utils.logW("cover method not found: " + tag);
                return;
            }
            xp.hook(m)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object orig = chain.proceed();
                        return CoverInjector.after(chain.getArg(0), orig, tag);
                    });
            Utils.log("hooked cover " + tag);
        } catch (Throwable t) {
            Utils.logE("hook cover " + tag + " failed", t);
        }
    }

    /**
     * playerLoader#N() —— 微云音乐网盘歌曲的写死占位词（“音乐来自微云音乐网盘”）。
     * 拦截替换成我们的歌词。
     */
    private static void hookMusicDiskPlaceholder(XposedModule xp, ClassLoader cl, Targets t) {
        try {
            if (t.playerLoaderClass == null || t.placeholderMethod == null) {
                Utils.logW("playerLoader/placeholder unknown, skip cloud placeholder hook");
                return;
            }
            Class<?> nCls = Class.forName(t.playerLoaderClass, false, cl);
            Method m = Utils.method(nCls, t.placeholderMethod);
            if (m == null) {
                Utils.logW("placeholder method not found: " + t.playerLoaderClass + "#" + t.placeholderMethod);
                return;
            }
            xp.hook(m)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object loader = chain.getThisObject();
                        if (LyricInjector.onMusicDiskPlaceholder(loader)) {
                            return null; // 已替换，跳过占位词
                        }
                        return chain.proceed();
                    });
            Utils.log("hooked " + t.playerLoaderClass + "#" + t.placeholderMethod + " (微云网盘占位词)");
        } catch (Throwable th) {
            Utils.logE("hook cloud placeholder failed", th);
        }
    }

    /**
     * loaderBase#a() —— 歌词任务回调（内部调用 x() 做状态分发）。
     * 在「加载失败/无歌词」状态下尝试注入自己的歌词。
     */
    private static void hookLoaderCallback(XposedModule xp, Targets t) {
        try {
            Class<?> loaderBase = LyricInjector.loaderBaseClass();
            if (loaderBase == null) {
                Utils.logW("loaderBase class null, skip hook callback");
                return;
            }
            String cbName = t.loaderCallbackMethod != null ? t.loaderCallbackMethod : "a";
            Method m = Utils.method(loaderBase, cbName);
            if (m == null) {
                Utils.logW("loader callback method not found: " + cbName);
                return;
            }
            xp.hook(m)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object loader = chain.getThisObject();
                        if (LyricInjector.onLoaderCallback(loader)) {
                            return null;
                        }
                        return chain.proceed();
                    });
            Utils.log("hooked " + t.loaderBase + "#" + cbName + "()");
        } catch (Throwable th) {
            Utils.logE("hook loader callback failed", th);
        }
    }

    /**
     * helper.c#b(task, int index, boolean z)
     * index 0 = 主歌词：优先替换成本地歌词；原结果为空时网易云兜底。
     */
    private static void hookParseHelper(XposedModule xp, Targets t) {
        try {
            Class<?> helperC = LyricInjector.helperCClass();
            Class<?> taskClass = LyricInjector.taskClass();
            if (helperC == null || taskClass == null) {
                Utils.logW("helper/task class null, skip hook helper.b");
                return;
            }
            Method m = LyricInjector.helperBMethod();
            if (m == null) {
                String name = t.helperBMethod != null ? t.helperBMethod : "b";
                m = Utils.method(helperC, name, taskClass, int.class, boolean.class);
            }
            if (m == null) {
                Utils.logW("helper parse method not found, skip");
                return;
            }
            xp.hook(m)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        int index = (Integer) chain.getArg(1);
                        if (index != 0) {
                            return chain.proceed();
                        }
                        Object task = chain.getArg(0);

                        // 本地歌词优先（.lrc / 内嵌）
                        Object localK = LyricInjector.localKForTask(task);
                        if (localK != null) {
                            LyricInjector.publishForTask(localK, task);
                            return localK;
                        }

                        Object res = chain.proceed();
                        if (res != null) return LyricInjector.captureOriginal(res, task);

                        // QQ 音乐没有主歌词时按用户选择的音源补全。
                        if (res == null) {
                            Object netK = LyricInjector.neteaseKForTask(task);
                            if (netK != null) {
                                LyricInjector.publishForTask(netK, task);
                                return netK;
                            }
                        }
                        return res;
                    });
            Utils.log("hooked " + t.helperClass + "#" + m.getName() + "");
        } catch (Throwable th) {
            Utils.logE("hook helper parse failed", th);
        }
    }

    /** 当前进程是否为主进程（minibar 相关类只允许主进程使用，服务进程加载会 AssertionError）。 */
    private static boolean isMainProcess() {
        try {
            String pn = android.app.Application.getProcessName();
            if (pn != null) return !pn.contains(":");
        } catch (Throwable ignored) {
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object pn = at.getMethod("currentProcessName").invoke(null);
            if (pn instanceof String) return !((String) pn).contains(":");
        } catch (Throwable ignored) {
        }
        // 无法确认进程名时按非主进程处理，避免在 :QQPlayerService 中执行仅限主进程的 hook。
        return false;
    }
}
