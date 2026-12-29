package io.github.whitemoon319.yinli;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * 纯 Java 的运行时目标发现：扫描 QQ 音乐 APK 里的 dex，
 * 用稳定锚点字符串 + 签名 / 访问标志 / 字段结构重新定位混淆类与成员。
 *
 * <p>不依赖 Android API，可在普通 JVM 上离线测试。</p>
 */
final class TargetDiscovery {

    static final String SONGINFO_DESC = "Lcom/tencent/qqmusicplayerprocess/songinfo/SongInfo;";
    static final String STRING_DESC = "Ljava/lang/String;";
    static final String SETSTATE_ANCHOR = "[setState] state=";

    private static final String A_LOADER = "LyricLoad#Loader";
    private static final String A_TASK = "LyricLoad#LoadObject";
    private static final String A_HELPER = "LyricLoad#ParseHelper";
    private static final String A_MANAGER = "LyricLoad#CurrentLoadManager";
    private static final String A_IMAGE_LOADER = "AlbumImageLoader";
    private static final String A_PHOTO = "*music/photo_new";
    private static final String A_UCAR_TITLE = "ucar.media.metadata.UCAR_TITLE";
    private static final String A_UCAR_ARTIST = "ucar.media.metadata.UCAR_ARTIST";
    private static final String A_TOTAL_DURATION = "ucar.media.bundle.TOTAL_DURATION";
    private static final String A_MEDIA_ID = "android.media.metadata.MEDIA_ID";
    private static final String A_ALBUM = "android.media.metadata.ALBUM";
    private static final String A_MINIBAR = "MinibarImageLoaderHelper";
    private static final String A_DESK_NAV = "MainDeskNavigateContainer";
    private static final String A_BOTTOM_PLAY = "BottomPlayController";
    private static final String A_IS_LIKE = "isILike";
    private static final String A_PLAYER_PAGE = "FROM_PLAYER_PAGE";
    private static final String A_MEDIA_BUTTON = "FROM_MEDIA_BUTTON";
    private static final String SET_REPEAT = "setOneShotMultiRepeatCount";
    private static final String RESET_REPEAT = "resetOneShotMultiRepeatCount";
    private static final String A_MODE = "SwitchPlayModeUseCase";
    private static final String A_AUTO_CLOSE = "AutoClose#Manager4MainProcess";
    private static final String A_QUEUE = "PlayerPopupPlayListNormal";

    private static final String[] ALL_ANCHORS = {
            A_LOADER, A_TASK, A_HELPER, A_MANAGER, A_IMAGE_LOADER, A_PHOTO,
            A_UCAR_TITLE, A_UCAR_ARTIST, A_TOTAL_DURATION, A_MEDIA_ID, A_ALBUM, A_MINIBAR, A_DESK_NAV,
            A_BOTTOM_PLAY, A_QUEUE
    };

    private final CatalogDiscovery catalog = new CatalogDiscovery();
    private final Targets out = new Targets();
    private final StringBuilder log = new StringBuilder();
    private final Found st = new Found();

    private static final class Found {
        DexScan loaderDex;
        DexScan.ClassInfo loader;
        DexScan.ClassInfo task;
        DexScan.ClassInfo helper;
        DexScan.ClassInfo manager;
        String playerDesc;
        DexScan.ClassInfo player;
        DexScan.ClassInfo imageLoader;
        boolean coverDone;
        boolean metaDone;
        int dexScanned;
    }

    private TargetDiscovery() {}

    static Targets scanApks(File[] apks, StringBuilder logOut) {
        TargetDiscovery td = new TargetDiscovery();
        try {
            td.run(apks);
        } catch (Throwable t) {
            td.incompletePlayback = true;
            td.log("scan error: " + t);
        }
        if (td.incompletePlayback) {
            // A transient failure must not get cached across host restarts.
            td.out.scanIncomplete = true;
            // A missing split may contain a second candidate. Do not guess a write target.
            td.out.modeActionClass = td.out.modeActionMethod = null;
            td.out.autoCloseClass = null;
            td.log("incomplete playback scan, disabling direct writes");
        }
        if (td.incompletePlayback || td.out.playSeekMethod == null || td.out.seekSourceClass == null) {
            td.out.playSeekMethod = td.out.seekSourceClass = td.out.seekSourceField = td.out.seekValueField = null;
        }
        // The environment and the mode use case can be found in either order, in different dex files.
        if (!td.out.completeRepeatControl() || !td.out.playApiClass.equals(td.repeatOwner)) {
            td.out.repeatSetMethod = td.out.repeatResetMethod = null;
        }
        if (td.incompletePlayback || td.ringAmbiguous) {
            td.out.ringClass = td.out.ringCornerMethod = td.out.ringPaintField = null;
            td.out.ringRadiusField = td.out.ringWidthField = null;
        }
        if (!td.incompletePlayback) td.catalog.finish(td.out, td.log);
        if (logOut != null) logOut.append(td.log);
        return td.out;
    }

    private void log(String s) {
        log.append(s).append('\n');
    }

    private static final class DexEntry {
        ZipFile zip;
        ZipEntry entry;
        int num;
    }

    private static final Pattern DEX_NAME = Pattern.compile("classes(\\d*)\\.dex");

    private void run(File[] apks) throws IOException {
        if (apks == null || apks.length == 0) { incompletePlayback = true; return; }
        ArrayList<ZipFile> zips = new ArrayList<>();
        ArrayList<DexEntry> entries = new ArrayList<>();
        try {
            for (File apk : apks) {
                if (apk == null || !apk.isFile()) { incompletePlayback = true; continue; }
                ZipFile zf = new ZipFile(apk);
                zips.add(zf);
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    String name = e.getName();
                    if (name.contains("/")) continue;
                    Matcher m = DEX_NAME.matcher(name);
                    if (!m.matches()) continue;
                    DexEntry de = new DexEntry();
                    de.zip = zf;
                    de.entry = e;
                    String n = m.group(1);
                    de.num = n.isEmpty() ? 1 : Integer.parseInt(n);
                    entries.add(de);
                }
            }
            if (entries.isEmpty()) incompletePlayback = true;
            Collections.sort(entries, new Comparator<DexEntry>() {
                @Override
                public int compare(DexEntry a, DexEntry b) {
                    int pa = priority(a.num), pb = priority(b.num);
                    if (pa != pb) return pa - pb;
                    return a.num - b.num;
                }
            });

            for (DexEntry de : entries) {
                DexScan d;
                try {
                    byte[] bytes = readEntry(de.zip, de.entry);
                    if (bytes.length < 112) throw new IOException("short dex");
                    d = new DexScan(bytes);
                    if (d.u4(0) != 0x0a786564 || d.u4(32) != bytes.length || d.u4(36) != 112
                            || d.u4(40) != 0x12345678) throw new IOException("unsupported or truncated dex");
                } catch (Throwable t) {
                    incompletePlayback = true;
                    log("read dex " + de.entry.getName() + " failed: " + t);
                    continue;
                }
                // Check subsequent dex files and split APKs even if the core is complete.
                // Only exact strings are needed to rule out duplicate playback targets.
                try {
                    if (!modeAmbiguous && d.containsString(A_MODE)) extractModeAction(d);
                    if (!timerAmbiguous && d.containsString(A_AUTO_CLOSE)) extractAutoClose(d);
                    if (!likeAmbiguous && d.containsString(A_IS_LIKE)) extractLike(d);
                    if (!sourceAmbiguous && d.containsString(A_PLAYER_PAGE) && d.containsString(A_MEDIA_BUTTON))
                        extractSeekSource(d);
                    boolean env = d.containsString("getPlaySong") && d.containsString("getPlayMode");
                    boolean service = d.containsString("getCurrTime") && d.containsString("getDuration") && d.containsString("getPlaySpeed");
                    if (env || service) extractPlayback(d, env, service);
                } catch (Throwable t) {
                    incompletePlayback = true;
                    log("playback scan " + de.entry.getName() + " failed: " + t);
                }
                if (!ringAmbiguous) try {
                    extractRing(d);
                } catch (Throwable ignored) {
                    ringAmbiguous = true;
                    log("cannot verify progress ring");
                }
                try { catalog.visit(d); }
                catch (RuntimeException ex) {
                    catalog.failed=true;
                    log("catalog scan failed in " + de.entry.getName() + ": " + ex.getClass().getSimpleName());
                }
                if (done()) continue;
                Map<String, List<Integer>> anchors;
                try {
                    anchors = d.findAnchorStrings(ALL_ANCHORS);
                } catch (Throwable t) {
                    log("anchor scan " + de.entry.getName() + " failed: " + t);
                    continue;
                }
                if (anchors.isEmpty()) continue;
                st.dexScanned++;
                log("dex " + de.entry.getName() + " anchors=" + anchors.keySet());

                boolean lyricAnchor = anchors.containsKey(A_LOADER) || anchors.containsKey(A_TASK)
                        || anchors.containsKey(A_HELPER) || anchors.containsKey(A_MANAGER)
                        || anchors.containsKey(A_IMAGE_LOADER);
                if (lyricAnchor) {
                    try {
                        extractLyric(d, anchors);
                    } catch (Throwable t) {
                        log("extractLyric error: " + t);
                    }
                    try {
                        fillLyricMembers();
                    } catch (Throwable t) {
                        log("fillLyricMembers error: " + t);
                    }
                }
                if (anchors.containsKey(A_PHOTO) && !st.coverDone) {
                    try {
                        extractCover(d, anchors.get(A_PHOTO));
                    } catch (Throwable t) {
                        log("extractCover error: " + t);
                    }
                }
                if (anchors.containsKey(A_MINIBAR) && out.minibarHelperClass == null) {
                    try {
                        extractMinibar(d, anchors.get(A_MINIBAR));
                    } catch (Throwable t) {
                        log("extractMinibar error: " + t);
                    }
                }
                if (anchors.containsKey(A_DESK_NAV) && out.deskNavClass == null) {
                    try {
                        extractDeskNav(d, anchors.get(A_DESK_NAV));
                    } catch (Throwable t) {
                        log("extractDeskNav error: " + t);
                    }
                }
                if (anchors.containsKey(A_BOTTOM_PLAY) && out.bottomPlayClass == null) {
                    try {
                        extractBottomPlay(d, anchors.get(A_BOTTOM_PLAY));
                    } catch (Throwable t) {
                        log("extractBottomPlay error: " + t);
                    }
                }
                if (anchors.containsKey(A_QUEUE) && out.queueDialogClass == null) {
                    try {
                        extractQueue(d);
                    } catch (Throwable t) {
                        log("extractQueue error: " + t);
                    }
                }
                if (!st.metaDone && anchors.containsKey(A_UCAR_TITLE)) {
                    // 任务构造器已经给出 getter 时不用再扫媒体会话锚点；否则用它们补齐
                    if (out.songTitleMethod == null || out.songArtistMethod == null
                            || out.songDurMethod == null || out.songIdMethod == null) {
                        try {
                            extractMetadata(d, anchors);
                        } catch (Throwable t) {
                            log("extractMetadata error: " + t);
                        }
                    } else {
                        st.metaDone = true;
                    }
                }
            }
        } finally {
            for (ZipFile z : zips) {
                try {
                    z.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static int priority(int n) {
        if (n == 19) return 0;
        if (n == 20) return 1;
        if (n == 21) return 2;
        int d = Math.abs(n - 20);
        return 3 + d * 2 + (n > 20 ? 1 : 0);
    }

    private boolean done() {
        return st.loader != null && out.loaderCallbackMethod != null && out.setStateMethod != null
                && out.loaderStateField != null && out.loaderMainField != null && out.notifyMethod != null
                && st.task != null && out.taskSongField != null && out.taskStateMethod != null
                && st.helper != null && out.helperBMethod != null && out.helperDMethod != null
                && out.helperGMethod != null && st.coverDone
                && (out.coverOuterMethods != null && !out.coverOuterMethods.isEmpty())
                && out.coverStaticClass != null
                && out.imageLoaderClass != null
                && out.minibarHelperClass != null && out.minibarSongPicMethod != null
                && out.deskNavClass != null && out.bottomPlayClass != null
                && out.bottomPlayMainField != null
                && out.queueDialogClass != null
                && out.songPathMethod != null && out.songTitleMethod != null
                && out.songArtistMethod != null && out.songAlbumMethod != null
                && out.songDurMethod != null && out.songIdMethod != null
                && (st.player != null || out.placeholderMethod != null);
    }

    private static byte[] readEntry(ZipFile zip, ZipEntry e) throws IOException {
        try (InputStream in = zip.getInputStream(e)) {
            if (e.getSize() >= 0 && e.getSize() <= 32 * 1024 * 1024) {
                byte[] data = new byte[(int)e.getSize()];
                new java.io.DataInputStream(in).readFully(data);
                return data;
            }
            ByteArrayOutputStream bo = new ByteArrayOutputStream(Math.max(8192, (int) Math.min(e.getSize(), 32 * 1024 * 1024)));
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        }
    }

    // ------------------------------------------------------------------ lyric

    private void extractLyric(DexScan d, Map<String, List<Integer>> anchors) {
        if (st.loader == null && anchors.containsKey(A_LOADER)) {
            st.loader = pickLoader(d, anchors.get(A_LOADER));
            if (st.loader != null) {
                st.loaderDex = d;
                out.loaderBase = st.loader.dotted();
                log("loaderBase=" + out.loaderBase);
            }
        }
        if (st.task == null && anchors.containsKey(A_TASK)) {
            st.task = pickTask(d, anchors.get(A_TASK));
            if (st.task != null) {
                out.taskClass = st.task.dotted();
                log("taskClass=" + out.taskClass);
            }
        }
        if (st.helper == null && anchors.containsKey(A_HELPER)) {
            st.helper = pickHelper(d, anchors.get(A_HELPER));
            if (st.helper != null) {
                out.helperClass = st.helper.dotted();
                log("helperClass=" + out.helperClass);
            }
        }
        if (st.imageLoader == null && anchors.containsKey(A_IMAGE_LOADER)) {
            st.imageLoader = pickImageLoader(d, anchors.get(A_IMAGE_LOADER));
            if (st.imageLoader != null) {
                List<String> ms = methodNames(st.imageLoader, SONGINFO_DESC, "I", STRING_DESC);
                if (!ms.isEmpty()) {
                    out.imageLoaderClass = st.imageLoader.dotted();
                    out.imageLoaderMethods = ms;
                    log("imageLoader=" + out.imageLoaderClass + " methods=" + ms);
                }
            }
        }
        if (st.manager == null && anchors.containsKey(A_MANAGER) && st.loader != null) {
            st.manager = pickManager(d, anchors.get(A_MANAGER), st.loader.desc);
            if (st.manager != null) {
                out.managerClass = st.manager.dotted();
                log("manager=" + out.managerClass + " playerDesc=" + st.playerDesc);
                if (st.playerDesc != null) {
                    st.player = d.findClass(st.playerDesc);
                    if (st.player != null) {
                        out.playerLoaderClass = st.player.dotted();
                        out.placeholderMethod = pickPlaceholder(st.player);
                        log("playerLoader=" + out.playerLoaderClass + " placeholder=" + out.placeholderMethod);
                    }
                }
            }
        }
    }

    private DexScan.ClassInfo pickLoader(DexScan d, List<Integer> idxs) {
        HashSet<Integer> ids = hash(idxs);
        for (DexScan.ClassInfo ci : d.findClassesReferencing(ids)) {
            String dn = ci.dotted();
            if (dn == null || dn.contains("$")) continue;
            if (!ci.isAbstract()) continue;
            if (hasFieldType(ci, SONGINFO_DESC)) return ci;
        }
        // 放宽：抽象类 + 单方法 ()V 接口
        for (DexScan.ClassInfo ci : d.findClassesReferencing(ids)) {
            if (ci.dotted().contains("$") || !ci.isAbstract()) continue;
            if (singleVoidInterfaceMethod(ci) != null) return ci;
        }
        return null;
    }

    private DexScan.ClassInfo pickTask(DexScan d, List<Integer> idxs) {
        for (DexScan.ClassInfo ci : d.findClassesReferencing(hash(idxs))) {
            if (ci.dotted().contains("$")) continue;
            boolean songField = false, stateMethod = false;
            for (DexScan.FieldInfo f : ci.fields()) {
                if (!f.isStatic && SONGINFO_DESC.equals(f.type)) songField = true;
            }
            for (DexScan.MethodInfo m : ci.methods()) {
                if (m.params.length == 0 && "I".equals(m.ret) && !m.isStatic()) stateMethod = true;
            }
            if (songField && stateMethod) return ci;
        }
        return null;
    }

    private DexScan.ClassInfo pickHelper(DexScan d, List<Integer> idxs) {
        for (DexScan.ClassInfo ci : d.findClassesReferencing(hash(idxs))) {
            if (ci.dotted().contains("$")) continue;
            boolean dMethod = false, gMethod = false;
            for (DexScan.MethodInfo m : ci.methods()) {
                if (!m.isStatic()) continue;
                if (m.params.length == 3 && STRING_DESC.equals(m.params[0])
                        && "Z".equals(m.params[1]) && "Z".equals(m.params[2])) dMethod = true;
                if (m.params.length == 5 && STRING_DESC.equals(m.params[0])
                        && "Z".equals(m.params[1]) && "Z".equals(m.params[2])
                        && "Z".equals(m.params[3]) && "Z".equals(m.params[4])) gMethod = true;
            }
            if (dMethod && gMethod) return ci;
        }
        return null;
    }

    private DexScan.ClassInfo pickImageLoader(DexScan d, List<Integer> idxs) {
        for (DexScan.ClassInfo ci : d.findClassesReferencing(hash(idxs))) {
            if (!methodNames(ci, SONGINFO_DESC, "I", STRING_DESC).isEmpty()) return ci;
        }
        return null;
    }

    private DexScan.ClassInfo pickManager(DexScan d, List<Integer> idxs, String loaderDesc) {
        for (DexScan.ClassInfo ci : d.findClassesReferencing(hash(idxs))) {
            if (ci.dotted().contains("$")) continue;
            for (DexScan.FieldInfo f : ci.fields()) {
                if (f.isStatic) continue;
                DexScan.ClassInfo fc = d.findClass(f.type);
                if (fc != null && loaderDesc.equals(fc.superDesc)) {
                    st.playerDesc = f.type;
                    return ci;
                }
            }
            // 字段类型不在本 dex 时按名字兜底（manager$xxx）
            String mPrefix = "L" + ci.dotted().replace('.', '/') + "$";
            for (DexScan.FieldInfo f : ci.fields()) {
                if (!f.isStatic && f.type != null && f.type.startsWith(mPrefix)) {
                    st.playerDesc = f.type;
                    return ci;
                }
            }
        }
        return null;
    }

    private void fillLyricMembers() {
        if (st.loader == null) return;
        DexScan.ClassInfo loader = st.loader;

        // callback = loader 实现的单方法 ()V 接口的方法名
        if (out.loaderCallbackMethod == null) {
            String cb = singleVoidInterfaceMethod(loader);
            if (cb != null) {
                out.loaderCallbackMethod = cb;
                log("callback=" + cb);
            }
        }

        // loader 字段
        if (out.loaderSongField == null) {
            for (DexScan.FieldInfo f : loader.fields()) {
                if (!f.isStatic && SONGINFO_DESC.equals(f.type)) {
                    out.loaderSongField = f.name;
                    break;
                }
            }
        }
        if (out.loaderTaskField == null && st.task != null) {
            for (DexScan.FieldInfo f : loader.fields()) {
                if (!f.isStatic && st.task.desc.equals(f.type)) {
                    out.loaderTaskField = f.name;
                    break;
                }
            }
        }

        // setStateMethod（含 [setState] 日志）与 state 字段（int 字段写入）
        if (out.setStateMethod == null || out.loaderStateField == null) {
            for (DexScan.MethodInfo m : loader.methods()) {
                if (m.codeOff == 0) continue;
                List<DexScan.Event> ev = loader.dex.events(m);
                boolean hit = false;
                for (DexScan.Event e : ev) {
                    if (e.kind == DexScan.EV_STR && SETSTATE_ANCHOR.equals(e.str)) {
                        hit = true;
                        break;
                    }
                }
                if (!hit) continue;
                out.setStateMethod = m.name;
                if (out.loaderStateField == null) {
                    for (DexScan.Event e : ev) {
                        if (e.kind == DexScan.EV_FIELD && e.field != null
                                && loader.desc.equals(e.field.cls) && "I".equals(e.field.type)
                                && e.op >= 0x59 && e.op <= 0x5f) {
                            out.loaderStateField = e.field.name;
                            break;
                        }
                    }
                }
                log("setState=" + out.setStateMethod + " stateField=" + out.loaderStateField);
                break;
            }
        }

        // notifyMethod（C）：读 state 字段并调用抽象 I(I)V
        if (out.notifyMethod == null && out.loaderStateField != null) {
            ArrayList<String> abstractI = new ArrayList<>();
            for (DexScan.MethodInfo m : loader.methods()) {
                if (m.isAbstract() && m.params.length == 1 && "I".equals(m.params[0])
                        && "V".equals(m.ret)) {
                    abstractI.add(m.name);
                }
            }
            for (DexScan.MethodInfo m : loader.methods()) {
                if (m.isAbstract() || m.isStatic() || m.params.length != 0 || !"V".equals(m.ret)) continue;
                if (m.codeOff == 0) continue;
                List<DexScan.Event> ev = loader.dex.events(m);
                boolean readState = false, callAbstract = false;
                for (DexScan.Event e : ev) {
                    if (e.kind == DexScan.EV_FIELD && e.field != null && e.op >= 0x52 && e.op <= 0x58
                            && loader.desc.equals(e.field.cls)
                            && out.loaderStateField.equals(e.field.name)) readState = true;
                    if (e.kind == DexScan.EV_INVOKE && e.method != null
                            && loader.desc.equals(e.method.cls)
                            && abstractI.contains(e.method.name)) callAbstract = true;
                }
                if (readState && callAbstract) {
                    out.notifyMethod = m.name;
                    log("notify=" + out.notifyMethod);
                    break;
                }
            }
        }

        // helper 方法与 lyric 类
        if (st.helper != null) {
            for (DexScan.MethodInfo m : st.helper.methods()) {
                if (!m.isStatic()) continue;
                if (m.params.length == 3 && STRING_DESC.equals(m.params[0])
                        && "Z".equals(m.params[1]) && "Z".equals(m.params[2])
                        && m.ret != null && !"V".equals(m.ret)) {
                    out.helperDMethod = m.name;
                    if (out.lyricClass == null) out.lyricClass = DexScan.dot(m.ret);
                } else if (m.params.length == 5 && STRING_DESC.equals(m.params[0])
                        && "Z".equals(m.params[1]) && "Z".equals(m.params[2])
                        && "Z".equals(m.params[3]) && "Z".equals(m.params[4])) {
                    out.helperGMethod = m.name;
                } else if (m.params.length == 3 && "I".equals(m.params[1])
                        && "Z".equals(m.params[2]) && m.ret != null
                        && !"V".equals(m.ret) && m.isPublic()) {
                    String p0 = m.params[0];
                    if (st.task == null || st.task.desc.equals(p0) || (p0 != null && p0.startsWith("L"))) {
                        if (out.helperBMethod == null) {
                            out.helperBMethod = m.name;
                            if (out.lyricClass == null) out.lyricClass = DexScan.dot(m.ret);
                        }
                    }
                }
            }
            if (out.helperDMethod != null) log("helper d=" + out.helperDMethod + " g=" + out.helperGMethod + " b=" + out.helperBMethod + " k=" + out.lyricClass);
        }

        // task 成员
        if (st.task != null) {
            for (DexScan.FieldInfo f : st.task.fields()) {
                if (!f.isStatic && SONGINFO_DESC.equals(f.type) && out.taskSongField == null) {
                    out.taskSongField = f.name;
                }
            }
            for (DexScan.MethodInfo m : st.task.methods()) {
                if (m.params.length == 0 && "I".equals(m.ret) && !m.isStatic()) {
                    out.taskStateMethod = m.name;
                    break;
                }
            }
        }

        // main 字段：loader 中调用 helper.b 最多的方法里，首个 helper.b 调用后 iput-object 的 k 字段
        if (out.loaderMainField == null && out.helperBMethod != null && st.helper != null
                && out.lyricClass != null) {
            String kDesc = "L" + out.lyricClass.replace('.', '/') + ";";
            DexScan.MethodInfo best = null;
            List<DexScan.Event> bestEv = null;
            int bestCnt = 0;
            for (DexScan.MethodInfo m : loader.methods()) {
                if (m.codeOff == 0) continue;
                List<DexScan.Event> ev = loader.dex.events(m);
                int cnt = 0;
                for (DexScan.Event e : ev) {
                    if (e.kind == DexScan.EV_INVOKE && e.method != null
                            && st.helper.desc.equals(e.method.cls)
                            && out.helperBMethod.equals(e.method.name)) cnt++;
                }
                if (cnt > bestCnt) {
                    bestCnt = cnt;
                    best = m;
                    bestEv = ev;
                }
            }
            if (best != null) {
                boolean seen = false;
                for (DexScan.Event e : bestEv) {
                    if (e.kind == DexScan.EV_INVOKE && e.method != null
                            && st.helper.desc.equals(e.method.cls)
                            && out.helperBMethod.equals(e.method.name)) {
                        seen = true;
                    } else if (seen && e.kind == DexScan.EV_FIELD && e.op == 0x5b
                            && e.field != null && loader.desc.equals(e.field.cls)
                            && kDesc.equals(e.field.type)) {
                        out.loaderMainField = e.field.name;
                        log("mainField=" + out.loaderMainField + " (" + best.name + ")");
                        break;
                    }
                }
            }
        }

        // SongInfo getters：task 构造函数 (SongInfo) 里的调用顺序
        if (st.task != null && (out.songTitleMethod == null || out.songPathMethod == null)) {
            DexScan.MethodInfo ctor = null;
            for (DexScan.MethodInfo m : st.task.methods()) {
                if ("<init>".equals(m.name) && m.params.length == 1
                        && SONGINFO_DESC.equals(m.params[0])) {
                    ctor = m;
                    break;
                }
            }
            if (ctor != null) {
                ArrayList<String> strCalls = new ArrayList<>();
                ArrayList<String> longCalls = new ArrayList<>();
                for (DexScan.Event e : st.task.dex.events(ctor)) {
                    if (e.kind != DexScan.EV_INVOKE || e.method == null) continue;
                    DexScan.MethodRef mr = e.method;
                    if (!SONGINFO_DESC.equals(mr.cls)) continue;
                    if (STRING_DESC.equals(mr.ret)) strCalls.add(mr.name);
                    else if ("J".equals(mr.ret)) longCalls.add(mr.name);
                }
                if (strCalls.size() >= 3) {
                    out.songTitleMethod = strCalls.get(0);
                    out.songArtistMethod = strCalls.get(1);
                    out.songAlbumMethod = strCalls.get(2);
                    if (strCalls.size() >= 4) out.songPathMethod = strCalls.get(strCalls.size() - 1);
                }
                if (longCalls.size() >= 2) {
                    out.songIdMethod = longCalls.get(0);
                    out.songDurMethod = longCalls.get(1);
                }
                log("ctor strings=" + strCalls + " longs=" + longCalls
                        + " => title=" + out.songTitleMethod + " artist=" + out.songArtistMethod
                        + " album=" + out.songAlbumMethod + " path=" + out.songPathMethod
                        + " id=" + out.songIdMethod + " dur=" + out.songDurMethod);
            }
        }

        // 封面静态入口只需要一次：看 cover 提取逻辑
    }

    /** loader 实现的接口里，是否恰好只有一个抽象 ()V 方法。 */
    private static String singleVoidInterfaceMethod(DexScan.ClassInfo loader) {
        for (String id : loader.ifaces) {
            DexScan.ClassInfo ic = loader.dex.findClass(id);
            if (ic == null || !ic.isInterface()) continue;
            String found = null;
            int cnt = 0;
            for (DexScan.MethodInfo m : ic.methods()) {
                if (m.isAbstract() && !m.isStatic() && m.params.length == 0 && "V".equals(m.ret)) {
                    cnt++;
                    found = m.name;
                }
            }
            if (cnt == 1 && found != null) {
                for (DexScan.MethodInfo m : loader.methods()) {
                    if (!m.isAbstract() && found.equals(m.name) && m.params.length == 0
                            && "V".equals(m.ret)) return found;
                }
            }
        }
        return null;
    }

    private static boolean hasFieldType(DexScan.ClassInfo ci, String typeDesc) {
        for (DexScan.FieldInfo f : ci.fields()) {
            if (!f.isStatic && typeDesc.equals(f.type)) return true;
        }
        return false;
    }

    private static String pickPlaceholder(DexScan.ClassInfo player) {
        ArrayList<DexScan.MethodInfo> cands = new ArrayList<>();
        for (DexScan.MethodInfo m : player.methods()) {
            if ("<init>".equals(m.name) || m.isStatic() || m.isAbstract()) continue;
            if (m.params.length == 0 && "V".equals(m.ret)) cands.add(m);
        }
        if (cands.isEmpty()) return null;
        if (cands.size() == 1) return cands.get(0).name;
        for (DexScan.MethodInfo m : cands) {
            for (DexScan.Event e : player.dex.events(m)) {
                if (e.kind == DexScan.EV_INVOKE && e.method != null) {
                    String cls = e.method.cls == null ? "" : e.method.cls;
                    if (cls.contains("LrcParser") || cls.contains("QRCDesDecrypt") || cls.contains("Resource")) {
                        return m.name;
                    }
                }
            }
        }
        return cands.get(0).name;
    }

    // ------------------------------------------------------------------ cover

    private void extractCover(DexScan d, List<Integer> photoIdx) {
        if (photoIdx == null || photoIdx.isEmpty()) return;
        HashSet<Integer> ids = hash(photoIdx);
        List<DexScan.ClassInfo> cands = d.findClassesReferencing(ids);
        for (DexScan.ClassInfo ci : cands) {
            String dn = ci.dotted();
            if (dn == null) continue;
            int dollar = dn.lastIndexOf('$');
            if (dollar <= 0) continue;
            String outerName = dn.substring(0, dollar);
            DexScan.ClassInfo outer = d.findClass("L" + outerName.replace('.', '/') + ";");
            if (outer == null) continue;
            List<String> ms = methodNames(outer, SONGINFO_DESC, "I", STRING_DESC);
            if (ms.isEmpty()) continue;
            out.coverInnerClass = dn;
            out.coverOuterClass = outerName;
            out.coverOuterMethods = ms;
            log("cover outer=" + outerName + " inner=" + dn + " methods=" + ms);

            // 哪些类的 (SongInfo,int)String 方法会调用 outer/inner 的方法
            for (DexScan.ClassInfo c2 : d.classes()) {
                if (c2 == outer) continue;
                ArrayList<String> hitNames = new ArrayList<>();
                for (DexScan.MethodInfo m : c2.methods()) {
                    if (m.codeOff == 0) continue;
                    if (!(m.params.length == 2 && SONGINFO_DESC.equals(m.params[0])
                            && "I".equals(m.params[1]) && STRING_DESC.equals(m.ret))) continue;
                    boolean calls = false;
                    for (DexScan.Event e : d.events(m)) {
                        if (e.kind == DexScan.EV_INVOKE && e.method != null
                                && (outer.desc.equals(e.method.cls) || ci.desc.equals(e.method.cls))) {
                            calls = true;
                            break;
                        }
                    }
                    if (calls) hitNames.add(m.name);
                }
                if (!hitNames.isEmpty()) {
                    out.coverStaticClass = c2.dotted();
                    out.coverStaticMethods = hitNames;
                    log("cover static entry=" + out.coverStaticClass + " methods=" + hitNames);
                    break;
                }
            }
            st.coverDone = true;
            return;
        }
    }

    private boolean ringAmbiguous;

    // Look up the colour anchor's declaring classes, then pair the two writes of the
    // corner setter with the reads in the drawing path. Ignore obfuscated member names.
    private void extractRing(DexScan d) {
        int anchor = d.stringIndex("setMagicColor");
        if (anchor < 0 || !d.containsString("setProgress")) return;
        HashSet<String> seen = new HashSet<>();
        for (int i = 0; i < d.methodIdsSize; i++) {
            if (d.u4(d.methodIdsOff + i * 8 + 4) != anchor) continue;
            String owner = d.methodRef(i).cls;
            if (!seen.add(owner)) continue;
            DexScan.ClassInfo ci = d.findClass(owner);
            if (ci == null || ci.isAbstract() || ci.isInterface()) continue;
            String setter = null, radius = null, width = null;
            HashSet<String> paints = new HashSet<>(), drawn = new HashSet<>();
            boolean progress = false, conflict = false;
            for (DexScan.MethodInfo m : ci.methods()) {
                if (m.codeOff == 0 || m.isStatic() || !"V".equals(m.ret)) continue;
                if (m.isPublic() && m.params.length == 2 && "F".equals(m.params[0]) && "I".equals(m.params[1])) {
                    if (setter != null) conflict = true;
                    setter = m.name;
                    for (DexScan.Event e : d.events(m)) {
                        if (e.field == null || e.op != 0x59 || !owner.equals(e.field.cls)) continue;
                        if ("F".equals(e.field.type) && radius == null) radius = e.field.name;
                        else if ("I".equals(e.field.type) && width == null) width = e.field.name;
                        else conflict = true;
                    }
                } else if (m.params.length == 1) {
                    if ("setProgress".equals(m.name) && "F".equals(m.params[0])) progress = true;
                    if ("setMagicColor".equals(m.name) && "Ljava/lang/Integer;".equals(m.params[0])) {
                        for (DexScan.Event e : d.events(m)) if (e.op == 0x54 && e.field != null
                                && owner.equals(e.field.cls) && "Landroid/graphics/Paint;".equals(e.field.type))
                            paints.add(e.field.name);
                    }
                    if ("Landroid/graphics/Canvas;".equals(m.params[0])) {
                        for (DexScan.Event e : d.events(m)) if ((e.op == 0x52 || e.op == 0x54)
                                && e.field != null && owner.equals(e.field.cls)) drawn.add(e.field.name);
                    }
                }
            }
            if (!progress || setter == null || radius == null || width == null || !drawn.contains(radius)
                    || !drawn.contains(width) || paints.isEmpty()) continue;
            if (conflict || paints.size() != 1 || !drawn.containsAll(paints) || out.ringClass != null) {
                ringAmbiguous = true;
                log("ambiguous progress ring");
                return;
            }
            out.ringClass = ci.dotted();
            out.ringCornerMethod = setter;
            out.ringRadiusField = radius;
            out.ringWidthField = width;
            out.ringPaintField = paints.iterator().next();
            log("progress ring=" + out.ringClass);
        }
    }

    // ------------------------------------------------------------------ desk bottom nav

    private void extractDeskNav(DexScan d, List<Integer> idxs) {
        if (idxs == null || idxs.isEmpty()) return;
        for (DexScan.ClassInfo ci : d.findClassesReferencing(hash(idxs))) {
            String dn = ci.dotted();
            if (dn == null || dn.contains("$")) continue;
            if (!"Landroid/widget/LinearLayout;".equals(ci.superDesc)) continue;
            boolean hasGetItem = false, hasSelect = false;
            for (DexScan.MethodInfo m : ci.methods()) {
                if ("getItem".equals(m.name) && m.params.length == 1 && "I".equals(m.params[0])
                        && !"V".equals(m.ret)) hasGetItem = true;
                if ("setSelectedItem".equals(m.name) && m.params.length == 1
                        && "I".equals(m.params[0]) && "V".equals(m.ret)) hasSelect = true;
            }
            if (hasGetItem && hasSelect) {
                out.deskNavClass = dn;
                out.deskNavSelectMethod = "setSelectedItem";
                log("deskNav=" + dn);
                return;
            }
        }
    }

    private static final String CLIP_BOTTOM_LAYOUT_DESC = "Lcom/tencent/qqmusic/ui/minibar/ClipBottomConstraintLayout;";

    private void extractBottomPlay(DexScan d, List<Integer> idxs) {
        if (idxs == null || idxs.isEmpty()) return;
        for (DexScan.ClassInfo ci : d.findClassesReferencing(hash(idxs))) {
            String dn = ci.dotted();
            if (dn == null || dn.contains("$")) continue;
            boolean clipField = false, styleField = false;
            for (DexScan.FieldInfo f : ci.fields()) {
                if (CLIP_BOTTOM_LAYOUT_DESC.equals(f.type)) clipField = true;
                if ("Lcom/tencent/qqmusic/ui/minibar/BottomPlayControllerStyle;".equals(f.type)) styleField = true;
            }
            if (!clipField || !styleField) continue;
            // The MainDesktopFragment flag is the instance Z field on this controller
            // with both a direct (Z)V setter (iput-boolean) and a ()Z getter
            // (iget-boolean). Obfuscated names change per release, so match structure only.
            for (DexScan.FieldInfo f : ci.fields()) {
                if (f.isStatic || !"Z".equals(f.type)) continue;
                String setter = null, getter = null;
                int setters = 0;
                for (DexScan.MethodInfo m : ci.methods()) {
                    if (m.codeOff == 0 || m.isStatic()) continue;
                    if (m.params.length == 1 && "Z".equals(m.params[0]) && "V".equals(m.ret)) {
                        boolean writes = false;
                        for (DexScan.Event e : d.events(m)) {
                            if (e.kind == DexScan.EV_FIELD && e.field != null
                                    && ci.desc.equals(e.field.cls) && f.name.equals(e.field.name)
                                    && e.op == 0x5c) {
                                writes = true;
                                break;
                            }
                        }
                        if (writes) {
                            setter = m.name;
                            setters++;
                        }
                    } else if (m.params.length == 0 && "Z".equals(m.ret)) {
                        boolean reads = false;
                        for (DexScan.Event e : d.events(m)) {
                            if (e.kind == DexScan.EV_FIELD && e.field != null
                                    && ci.desc.equals(e.field.cls) && f.name.equals(e.field.name)
                                    && e.op == 0x55) {
                                reads = true;
                                break;
                            }
                        }
                        if (reads) getter = m.name;
                    }
                }
                if (setter == null || getter == null || setters != 1) continue;
                out.bottomPlayClass = dn;
                out.bottomPlayMainMethod = setter;
                out.bottomPlayMainField = f.name;
                log("bottomPlay=" + dn + "#" + setter + " field=" + f.name + " getter=" + getter);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ minibar cover helper

    private void extractMinibar(DexScan d, List<Integer> tagIdxs) {
        if (tagIdxs == null || tagIdxs.isEmpty()) return;
        for (DexScan.ClassInfo ci : d.findClassesReferencing(hash(tagIdxs))) {
            String dn = ci.dotted();
            if (dn == null || dn.contains("$")) continue;
            DexScan.MethodInfo fallback = null;
            for (DexScan.MethodInfo m : ci.methods()) {
                if (m.codeOff == 0 || m.isAbstract()) continue;
                if (m.params.length != 1 || !SONGINFO_DESC.equals(m.params[0]) || !"V".equals(m.ret)) continue;
                boolean hit = false;
                for (DexScan.Event e : d.events(m)) {
                    if (e.kind == DexScan.EV_STR && e.str != null && e.str.contains("getSongPic")) {
                        hit = true;
                        break;
                    }
                }
                if (!hit) continue;
                if (m.isStatic()) {
                    out.minibarHelperClass = dn;
                    out.minibarSongPicMethod = m.name;
                    log("minibar helper=" + dn + " method=" + m.name);
                    return;
                }
                if (fallback == null) fallback = m;
            }
            if (fallback != null) {
                out.minibarHelperClass = dn;
                out.minibarSongPicMethod = fallback.name;
                log("minibar helper=" + dn + " method=" + fallback.name + " (instance)");
                return;
            }
        }
    }

    // ------------------------------------------------------------------ player page

    private boolean incompletePlayback, modeAmbiguous, timerAmbiguous, likeAmbiguous, serviceAmbiguous;
    private boolean sourceAmbiguous;
    private int bestEnvScore = Integer.MIN_VALUE;

    private String repeatOwner;

    // The semantic API name alone is insufficient. Also require the same IPC interface in the
    // finite-repeat branch of the uniquely discovered mode action and a matching reset command.
    static String repeatWriter(List<DexScan.MethodInfo> members, boolean reset) {
        String found = null;
        for (DexScan.MethodInfo m : members) {
            if (!(reset ? RESET_REPEAT : SET_REPEAT).equals(m.name)) continue;
            if (found != null || !m.isPublic() || m.isStatic()) return null;
            if (reset ? !(m.params.length == 0 && "V".equals(m.ret))
                    : !(m.params.length == 1 && "I".equals(m.params[0]) && "Z".equals(m.ret))) return null;
            found = m.name;
        }
        return found;
    }

    // Discover the complete host use case so the current shuffle policy and finite
    // repeats are handled by QQ. Never infer a write target from an (int,int) shape.
    private void extractModeAction(DexScan d) {
        for (DexScan.ClassInfo c : d.classes()) {
            if (!c.desc.startsWith("Lcom/tencent/qqmusic/") || c.isInterface()) continue;
            boolean constructible = false;
            DexScan.MethodInfo action = null;
            for (DexScan.MethodInfo m : c.methods()) {
                if (!m.isPublic() || m.isStatic() || m.codeOff == 0) continue;
                if ("<init>".equals(m.name) && m.params.length == 0) constructible = true;
                if (m.params.length != 1 || !"Lkotlin/Unit;".equals(m.params[0]) || !m.ret.startsWith("L")) continue;
                boolean anchor = false, delegates = false;
                for (DexScan.Event e : d.events(m)) {
                    if (e.kind == DexScan.EV_STR && A_MODE.equals(e.str)) anchor = true;
                    if (e.kind == DexScan.EV_INVOKE && e.method != null && c.desc.equals(e.method.cls)
                            && m.ret.equals(e.method.ret) && e.method.params.length == 0) delegates = true;
                }
                if (anchor && delegates) {
                    if (action != null) {
                        modeAmbiguous = true;
                        out.modeActionClass = out.modeActionMethod = null;
                        log("ambiguous play mode methods");
                        return;
                    }
                    action = m;
                }
            }
            if (!constructible || action == null) continue;
            boolean writesMode = false;
            int repeatCalls = 0;
            String owner = null;
            for (DexScan.MethodInfo m : c.methods()) {
                if (m.codeOff == 0) continue;
                boolean modeWrite = false, finite = false;
                String setter = null;
                for (DexScan.Event e : d.events(m)) {
                    if (e.str != null && e.str.startsWith("checkAndSetOneShotMultiRepeatCount ")) finite = true;
                    if (e.kind != DexScan.EV_INVOKE || e.method == null) continue;
                    DexScan.MethodRef ref = e.method;
                    if ("setPlayMode".equals(ref.name) && "Z".equals(ref.ret) && ref.params.length==2
                            && "I".equals(ref.params[0]) && "I".equals(ref.params[1])) modeWrite = true;
                    if (SET_REPEAT.equals(ref.name)) {
                        repeatCalls++;
                        if ("Z".equals(ref.ret) && ref.params.length == 1 && "I".equals(ref.params[0]))
                            setter = DexScan.dot(ref.cls);
                    }
                }
                writesMode |= modeWrite;
                if (modeWrite && finite && setter != null) owner = setter;
            }
            if (!writesMode) continue;
            if (out.modeActionClass != null) {
                modeAmbiguous = true;
                out.modeActionClass = out.modeActionMethod = null;
                log("ambiguous play mode action");
                return;
            }
            repeatOwner = repeatCalls == 1 ? owner : null;
            out.modeActionClass = c.dotted();
            out.modeActionMethod = action.name;
            log("mode action=" + c.dotted() + "#" + action.name);
        }
    }

    /** 收藏状态：SongInfo -> Boolean 且调用 UserDataManager.isILike（排除电台/播客收藏）。 */
    private void extractLike(DexScan d) {
        for (DexScan.ClassInfo ci : d.classes()) {
            String dn = ci.dotted();
            if (dn == null || dn.contains("$")) continue;
            for (DexScan.MethodInfo m : ci.methods()) {
                if (m.codeOff == 0 || m.isAbstract()) continue;
                if (m.params.length != 1 || !SONGINFO_DESC.equals(m.params[0])
                        || !"Ljava/lang/Boolean;".equals(m.ret)) continue;
                boolean like = false, other = false;
                for (DexScan.Event e : d.events(m)) {
                    if (e.kind != DexScan.EV_INVOKE || e.method == null) continue;
                    String name = e.method.name;
                    if ("isILike".equals(name)) like = true;
                    else if (name.contains("RadioCollected") || name.contains("PodcastCollected")
                            || name.startsWith("collect")) other = true;
                }
                if (like && !other) {
                    if (out.likeInteractorClass != null) {
                        likeAmbiguous = true;
                        out.likeInteractorClass = out.likeInteractorMethod = null;
                        log("ambiguous like interactor");
                        return;
                    }
                    out.likeInteractorClass = dn;
                    out.likeInteractorMethod = m.name;
                    log("like=" + dn + "#" + m.name);
                }
            }
        }
    }

    // Use the host's own player-page reason, never an ordinal or a sample-specific int.
    private void extractSeekSource(DexScan d) {
        for (DexScan.ClassInfo c : d.classes()) {
            if (!"Ljava/lang/Enum;".equals(c.superDesc) || !c.desc.startsWith("Lcom/tencent/")) continue;
            String source = null, value = null;
            boolean media = false;
            int numbers = 0;
            for (DexScan.FieldInfo field : c.fields()) {
                if ((field.access & 0x11) != 0x11) continue; // public final
                if (field.isStatic && c.desc.equals(field.type) && (field.access & 0x4000) != 0) {
                    if (A_PLAYER_PAGE.equals(field.name)) source = field.name;
                    if (A_MEDIA_BUTTON.equals(field.name)) media = true;
                } else if (!field.isStatic && "I".equals(field.type)) {
                    numbers++;
                    value = field.name;
                }
            }
            if (!media || source == null || numbers != 1) continue;
            if (out.seekSourceClass != null) {
                sourceAmbiguous = true;
                out.seekSourceClass = out.seekSourceField = out.seekValueField = null;
                log("ambiguous seek source");
                return;
            }
            out.seekSourceClass = c.dotted();
            out.seekSourceField = source;
            out.seekValueField = value;
        }
    }

    static String seekMethod(List<DexScan.MethodInfo> members) {
        String found = null;
        for (DexScan.MethodInfo m : members) {
            if (!m.isPublic() || m.isStatic() || !"seek".equals(m.name) || m.params.length != 2
                    || !"J".equals(m.params[0]) || !"I".equals(m.params[1])) continue;
            if (found != null || !"J".equals(m.ret)) return null;
            found = m.name;
        }
        return found;
    }

    // Stable IPC labels are discovery anchors. Bind only a public instance member of
    // this exact interface. Reflection by name alone cannot distinguish return types.
    static String getter(List<DexScan.MethodInfo> methods, String anchor, String result) {
        String found = null;
        for (DexScan.MethodInfo m : methods) {
            if (!m.isPublic() || m.isStatic() || m.params.length != 0 || !anchor.equals(m.name)) continue;
            if (found != null || !result.equals(m.ret)) return null;
            found = m.name;
        }
        return found;
    }

    /** 播放进程接口与后台服务接口。只保留本次实际选中接口上的读取方法。 */
    private void extractPlayback(DexScan d, boolean env, boolean service) {
        Map<String,List<DexScan.MethodInfo>> playApis = new HashMap<>(), serviceApis = new HashMap<>();
        for (DexScan.ClassInfo ci : d.classes()) {
            if (!ci.isInterface() || !ci.desc.startsWith("Lcom/tencent/")) continue;
            List<DexScan.MethodInfo> members = ci.methods();
            if (env && getter(members,"getPlaySong",SONGINFO_DESC) != null && getter(members,"getPlayMode","I") != null)
                playApis.put(ci.desc, members);
            if (service && getter(members,"getCurrTime","J") != null && getter(members,"getDuration","J") != null
                    && getter(members,"getPlaySpeed","F") != null) serviceApis.put(ci.desc, members);
        }
        if (playApis.isEmpty() && serviceApis.isEmpty()) return;
        for (DexScan.ClassInfo ci : d.classes()) {
            if (!ci.desc.startsWith("Lcom/tencent/")) continue;
            if (!playApis.isEmpty()) for (DexScan.MethodInfo m : ci.methods()) {
                if (!m.isPublic() || !m.isStatic() || m.params.length != 0 || !playApis.containsKey(m.ret)) continue;
                int score = m.name.equals("playEnv") ? 2 : 0;
                for (DexScan.Event e : d.events(m)) {
                    if (e.kind != DexScan.EV_STR || e.str == null) continue;
                    if (e.str.contains("playEnv()")) score += 4;
                    if (e.str.contains("IfConnected")) score -= 5;
                }
                if (score < 0 || score < bestEnvScore) continue;
                if (score == bestEnvScore) {
                    out.playEnvClass = out.playEnvMethod = out.playApiClass = null;
                    out.playSongMethod = out.playModeMethod = out.queueListMethod = out.queueFocusMethod = null;
                    out.repeatCountMethod = out.repeatRemainingMethod = out.playSeekMethod = null;
                    out.repeatSetMethod = out.repeatResetMethod = null;
                    log("ambiguous play environment at score " + score);
                    continue;
                }
                bestEnvScore = score;
                out.playEnvClass = ci.dotted();
                out.playEnvMethod = m.name;
                out.playApiClass = DexScan.dot(m.ret);
                List<DexScan.MethodInfo> api = playApis.get(m.ret);
                out.playSeekMethod = seekMethod(api);
                out.playSongMethod = getter(api,"getPlaySong",SONGINFO_DESC);
                out.playModeMethod = getter(api,"getPlayMode","I");
                out.queueListMethod = getter(api,"getPlayListInActualPlay","Ljava/util/List;");
                out.queueFocusMethod = getter(api,"getPlayFocusInActualPlay","I");
                out.repeatCountMethod = getter(api,"getOneShotMultiRepeatCount","I");
                out.repeatRemainingMethod = getter(api,"getOneShotMultiRepeatRemainCount","I");
                out.repeatSetMethod = repeatWriter(api, false);
                out.repeatResetMethod = repeatWriter(api, true);
                log("playEnv=" + ci.dotted() + "#" + m.name + " api=" + out.playApiClass);
            }
            // AIDL proxy classes also hold a static default implementation. Only
            // the live connection owner has a ServiceConnection alongside the binder.
            if (serviceAmbiguous || serviceApis.isEmpty()) continue;
            boolean ownsConnection = false;
            for (DexScan.FieldInfo f : ci.fields()) {
                if (f.isStatic && "Landroid/content/ServiceConnection;".equals(f.type)) ownsConnection = true;
            }
            if (!ownsConnection) continue;
            for (DexScan.FieldInfo f : ci.fields()) {
                if (!f.isStatic || !serviceApis.containsKey(f.type)) continue;
                if (out.serviceHolderClass != null) {
                    serviceAmbiguous = true;
                    out.serviceHolderClass = out.serviceHolderField = out.serviceApiClass = null;
                    out.serviceTimeMethod = out.serviceDurationMethod = out.serviceSpeedMethod = null;
                    log("ambiguous playback service");
                    break;
                }
                out.serviceHolderClass = ci.dotted();
                out.serviceHolderField = f.name;
                out.serviceApiClass = DexScan.dot(f.type);
                List<DexScan.MethodInfo> api = serviceApis.get(f.type);
                out.serviceTimeMethod = getter(api,"getCurrTime","J");
                out.serviceDurationMethod = getter(api,"getDuration","J");
                out.serviceSpeedMethod = getter(api,"getPlaySpeed","F");
                log("service=" + ci.dotted() + "#" + f.name + " api=" + out.serviceApiClass);
            }
        }
    }

    /** 定时关闭：带自身静态单例、且日志锚点指向 AutoClose 管理器的类。 */
    private void extractAutoClose(DexScan d) {
        for (DexScan.ClassInfo ci : d.classes()) {
            String dn = ci.dotted();
            if (dn == null || dn.contains("$")) continue;
            boolean self = false;
            for (DexScan.FieldInfo f : ci.fields()) {
                if (f.isStatic && ci.desc.equals(f.type)) { self = true; break; }
            }
            if (!self) continue;
            boolean anchor = false;
            String cancel = null, set = null, init = null;
            for (DexScan.MethodInfo m : ci.methods()) {
                if (m.codeOff == 0) continue;
                boolean dismiss = false, install = false;
                for (DexScan.Event e : d.events(m)) {
                    if (e.kind == DexScan.EV_STR && A_AUTO_CLOSE.equals(e.str)) anchor = true;
                    if (e.kind == DexScan.EV_INVOKE && e.method != null) {
                        if ("dismiss".equals(e.method.name)) dismiss = true;
                        if ("setInstance".equals(e.method.name)) install = true;
                    }
                }
                if (m.params.length == 0 && "V".equals(m.ret) && !m.isStatic() && dismiss) cancel = m.name;
                if (m.params.length == 2 && "Landroid/content/Context;".equals(m.params[0])
                        && "I".equals(m.params[1]) && "V".equals(m.ret) && !m.isStatic()) set = m.name;
                if (m.isStatic() && m.params.length == 0 && "V".equals(m.ret) && install) init = m.name;
            }
            if (!anchor || cancel == null || set == null || init == null) continue;
            if (out.autoCloseClass != null) {
                timerAmbiguous = true;
                out.autoCloseClass = null;
                log("ambiguous auto-close action");
                return;
            }
            out.autoCloseClass = dn;
            if (cancel != null) out.autoCloseCancelMethod = cancel;
            if (set != null) out.autoCloseSetMethod = set;
            if (init != null) out.autoCloseInitMethod = init;
            for (DexScan.FieldInfo f : ci.fields()) {
                if (f.isStatic && ci.desc.equals(f.type)) out.autoCloseSingletonField = f.name;
            }
            log("autoClose=" + dn + " cancel=" + cancel + " set=" + set
                    + " init=" + init + " instance=" + out.autoCloseSingletonField);
        }
    }

    /** 播放队列弹窗：含 show()V 且带 mContentView / mRootView 字段。 */
    private void extractQueue(DexScan d) {
        for (DexScan.ClassInfo ci : d.classes()) {
            String dn = ci.dotted();
            if (dn == null || dn.contains("$")) continue;
            boolean show = false, content = false, root = false;
            for (DexScan.MethodInfo m : ci.methods()) {
                if ("show".equals(m.name) && m.params.length == 0 && "V".equals(m.ret)) show = true;
            }
            for (DexScan.FieldInfo f : ci.fields()) {
                if ("mContentView".equals(f.name)) content = true;
                if ("mRootView".equals(f.name)) root = true;
            }
            if (show && content && root) {
                out.queueDialogClass = dn;
                out.queueShowMethod = "show";
                log("queue=" + dn);
                return;
            }
        }
    }

    // ------------------------------------------------------------------ metadata (fallback)

    private void extractMetadata(DexScan d, Map<String, List<Integer>> anchors) {
        String title = nearestSongGetter(d, anchors.get(A_UCAR_TITLE), STRING_DESC);
        String artist = nearestSongGetter(d, anchors.get(A_UCAR_ARTIST), STRING_DESC);
        String dur = nearestSongGetter(d, anchors.get(A_TOTAL_DURATION), "J");
        String id = nearestSongGetter(d, anchors.get(A_MEDIA_ID), "J");
        String album = nearestSongGetter(d, anchors.get(A_ALBUM), STRING_DESC);
        if (title != null) out.songTitleMethod = title;
        if (artist != null) out.songArtistMethod = artist;
        if (dur != null) out.songDurMethod = dur;
        if (id != null) out.songIdMethod = id;
        if (album != null) out.songAlbumMethod = album;
        log("metadata anchors: title=" + title + " artist=" + artist + " dur=" + dur
                + " id=" + id + " album=" + album);
        st.metaDone = true;
    }

    private static String nearestSongGetter(DexScan d, List<Integer> anchorIdx, String wantRet) {
        if (anchorIdx == null || anchorIdx.isEmpty()) return null;
        for (DexScan.ClassInfo ci : d.findClassesReferencing(hash(anchorIdx))) {
            for (DexScan.MethodInfo m : ci.methods()) {
                if (m.codeOff == 0) continue;
                List<DexScan.Event> ev = d.events(m);
                int anchorPos = -1;
                for (int i = 0; i < ev.size(); i++) {
                    DexScan.Event e = ev.get(i);
                    if (e.kind == DexScan.EV_STR && e.str != null) {
                        // 只要这个方法里出现了锚点字符串即可（值就是最近一次 SongInfo 调用）
                        anchorPos = i;
                        break;
                    }
                }
                if (anchorPos < 0) continue;
                for (int i = anchorPos - 1; i >= 0; i--) {
                    DexScan.Event e = ev.get(i);
                    if (e.kind == DexScan.EV_INVOKE && e.method != null
                            && SONGINFO_DESC.equals(e.method.cls)
                            && wantRet.equals(e.method.ret)) {
                        return e.method.name;
                    }
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ util

    private static HashSet<Integer> hash(List<Integer> idxs) {
        HashSet<Integer> s = new HashSet<>();
        if (idxs != null) s.addAll(idxs);
        return s;
    }

    private static List<String> methodNames(DexScan.ClassInfo ci, String p0, String p1, String ret) {
        ArrayList<String> out = new ArrayList<>();
        for (DexScan.MethodInfo m : ci.methods()) {
            if (m.params.length == 2 && p0.equals(m.params[0]) && p1.equals(m.params[1])
                    && ret.equals(m.ret)) {
                if (!out.contains(m.name)) out.add(m.name);
            }
        }
        return out;
    }
}
