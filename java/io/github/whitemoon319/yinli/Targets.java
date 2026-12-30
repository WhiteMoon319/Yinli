package io.github.whitemoon319.yinli;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/**
 * QQ 音乐运行时发现（或回退到 20.7.5.8 硬编码）的目标清单。
 */
final class Targets {

    static final String SONG_INFO_CLASS = "com.tencent.qqmusicplayerprocess.songinfo.SongInfo";

    // 类名（Java 点分名）
    String loaderBase;
    String taskClass;
    String helperClass;
    String managerClass;
    String playerLoaderClass;
    String songInfoClass;

    // load.model.a 成员
    String loaderCallbackMethod; // listener 回调 a()V
    String setStateMethod;       // G(I)V
    String notifyMethod;         // C()V
    String loaderTaskField;      // d
    String loaderSongField;      // c
    String loaderMainField;      // g
    String loaderStateField;     // f

    // load.model.d 成员
    String taskSongField;        // s
    String taskStateMethod;      // z()I

    // load.helper.c 成员
    String helperBMethod;        // b(task,int,boolean)k
    String helperDMethod;        // d(String,boolean,boolean)k
    String helperGMethod;        // g(String,boolean,boolean,boolean,boolean)k
    String lyricClass;           // com.lyricengine.base.k

    // 播放器 loader（manager.h$n）的微云占位词方法
    String placeholderMethod;    // N()V

    // 首页底部导航容器（MainDeskNavigateContainer）
    String deskNavClass;
    String deskNavSelectMethod; // setSelectedItem(I)V
    String bottomPlayClass;     // BottomPlayController (结构发现，不写死类名)
    String bottomPlayMainMethod; // (Z)V setter: records whether top page is MainDesktopFragment
    String bottomPlayMainField;  // boolean field written by the setter

    // 进度环只使用同一份 DEX 中成组发现的字段和方法。
    String ringClass;
    String ringRadiusField;
    String ringWidthField;
    String ringPaintField;
    String ringCornerMethod;

    // 首页 minibar 封面（Bitmap 缓存单例）
    String minibarHelperClass;      // com.tencent.qqmusic.ui.minibar.n1
    String minibarSongPicMethod;    // x(SongInfo)V —— 检查缓存/通知监听者

    // 播放环境、收藏、播放服务及写入操作仅在运行时发现，缺失时保留原生入口。
    String playEnvClass;
    String playEnvMethod;
    String playApiClass;
    String playSongMethod;
    String playModeMethod;
    String queueListMethod;
    String queueFocusMethod;
    String repeatCountMethod;
    String repeatRemainingMethod;
    String repeatSetMethod;
    String repeatResetMethod;
    String playSeekMethod;
    String seekSourceClass;
    String seekSourceField;
    String seekValueField;
    String likeInteractorClass;
    String likeInteractorMethod;
    String serviceHolderClass;
    String serviceHolderField;
    String serviceApiClass;
    String serviceTimeMethod;
    String serviceDurationMethod;
    String serviceSpeedMethod;
    String modeActionClass;
    String modeActionMethod;
    String autoCloseClass;
    String autoCloseCancelMethod;
    String autoCloseSetMethod;
    String autoCloseInitMethod;
    String autoCloseSingletonField;
    String queueDialogClass;        // PlayerPopupPlayListNormal
    String queueShowMethod;         // show()V

    // 封面入口
    String coverOuterClass;                // albumpic.b
    String coverInnerClass;                // albumpic.b$e
    List<String> coverOuterMethods = new ArrayList<>();   // e, i, o
    String coverStaticClass;               // albumpic.c
    List<String> coverStaticMethods = new ArrayList<>();  // a, c
    String imageLoaderClass;               // business.image.b
    List<String> imageLoaderMethods = new ArrayList<>();  // l

    // SongInfo getters
    String songPathMethod;   // l2
    String songTitleMethod;  // j3
    String songArtistMethod; // V3
    String songAlbumMethod;  // x1
    String songDurMethod;    // a2
    String songIdMethod;     // H2

    /** 缓存元信息（不参与合并） */
    long cacheKey;
    boolean scanIncomplete;

    // Each optional capability is committed, cached and restored as one complete group.
    enum Part {
        SETTINGS("settingsOwner settingsBase settingsContext settingsList"),
        MODERN("modernFragment modernLoad modernClear modernList modernController modernInstance modernQuery"),
        CLASSIC("classicFragment classicLoad classicClear classicController classicInstance classicQuery"),
        LIST("listBase listField"), ROW_NEW("modernRow modernData"), ROW_OLD("classicRow classicData"),
        LABELS("rowTitle rowDetail"), HEADER("headerType headerField headerAdd"),
        FAVORITE("favoriteManager favoriteGet"), STREAM("fileFactory filePath"),
        STREAM_SUB("subFactory"), STREAM_INNER("innerFactory1 innerPath1 innerFactory2 innerPath2"),
        EXT_FILE("extFileSource"), EXT_STREAM("extStreamSource extStreamArg"),
        SONG("localKey localCheck localPathSet id3Get titleSet durationSet"),
        FILE_CHECK("fileCheck"),
        ID3("albumSet artistSet"), LIST_ORDER("listType actualRows specialFirst specialSecond"),
        QUEUE("queueApi queueExtra");
        final String[] keys;
        Part(String names) { keys=names.split(" "); }
    }
    private final HashMap<String,String> catalog = new HashMap<>();
    String catalog(String key) { return catalog.get(key); }
    boolean has(Part part) { return catalog.containsKey(part.keys[0]); }
    boolean putGroup(Part part, String... values) {
        if (values.length!=part.keys.length) return false;
        for (String value:values) if (value==null || value.isEmpty() || value.length()>320 || !value.matches("[a-zA-Z0-9_$.]+")) return false;
        for(int i=0;i<values.length;i++) catalog.put(part.keys[i],values[i]);
        return true;
    }
    /** Drops an optional discovered group without invalidating the rest of the discovery result. */
    void dropGroup(Part part) {
        for (String key:part.keys) catalog.remove(key);
    }
    boolean searchReady(boolean modern) {
        return has(Part.LABELS) && (modern ? has(Part.MODERN) && has(Part.ROW_NEW)
                : has(Part.CLASSIC) && has(Part.ROW_OLD) && has(Part.LIST));
    }
    boolean queueReady() {
        return has(Part.QUEUE) && has(Part.SONG) && has(Part.ID3) && has(Part.LIST_ORDER)
                && playApiClass!=null && playApiClass.equals(catalog("queueApi")) && queueListMethod!=null
                && songPathMethod!=null && seekSourceClass!=null && seekValueField!=null;
    }
    Targets() {}

    /** 20.7.5.8 硬编码兜底。 */
    static Targets legacy() {
        Targets t = new Targets();
        t.loaderBase = "com.tencent.qqmusic.business.lyricnew.load.model.a";
        t.taskClass = "com.tencent.qqmusic.business.lyricnew.load.model.d";
        t.helperClass = "com.tencent.qqmusic.business.lyricnew.load.helper.c";
        t.managerClass = "com.tencent.qqmusic.business.lyricnew.load.manager.h";
        t.playerLoaderClass = "com.tencent.qqmusic.business.lyricnew.load.manager.h$n";
        t.songInfoClass = SONG_INFO_CLASS;

        t.loaderCallbackMethod = "a";
        t.setStateMethod = "G";
        t.notifyMethod = "C";
        t.loaderTaskField = "d";
        t.loaderSongField = "c";
        t.loaderMainField = "g";
        t.loaderStateField = "f";

        t.taskSongField = "s";
        t.taskStateMethod = "z";

        t.helperBMethod = "b";
        t.helperDMethod = "d";
        t.helperGMethod = "g";
        t.lyricClass = "com.lyricengine.base.k";

        t.placeholderMethod = "N";

        t.minibarHelperClass = "com.tencent.qqmusic.ui.minibar.n1";
        t.minibarSongPicMethod = "x";

        t.coverOuterClass = "com.tencent.qqmusiccommon.appconfig.albumpic.b";
        t.coverInnerClass = "com.tencent.qqmusiccommon.appconfig.albumpic.b$e";
        t.coverOuterMethods = new ArrayList<>(Arrays.asList("e", "i"));
        t.coverStaticClass = "com.tencent.qqmusiccommon.appconfig.albumpic.c";
        t.coverStaticMethods = new ArrayList<>(Arrays.asList("a"));
        t.imageLoaderClass = "com.tencent.qqmusic.business.image.b";
        t.imageLoaderMethods = new ArrayList<>(Arrays.asList("l"));

        t.songPathMethod = "l2";
        t.songTitleMethod = "j3";
        t.songArtistMethod = "V3";
        t.songAlbumMethod = "x1";
        t.songDurMethod = "a2";
        t.songIdMethod = "H2";
        return t;
    }

    /** 以 legacy 为底，覆盖 scanned 中非空的部分。 */
    static Targets merge(Targets legacy, Targets scanned) {
        if (scanned == null) return legacy;
        if (!scanned.scanIncomplete) legacy.catalog.putAll(scanned.catalog);
        if (notEmpty(scanned.loaderBase)) legacy.loaderBase = scanned.loaderBase;
        if (notEmpty(scanned.taskClass)) legacy.taskClass = scanned.taskClass;
        if (notEmpty(scanned.helperClass)) legacy.helperClass = scanned.helperClass;
        if (notEmpty(scanned.managerClass)) legacy.managerClass = scanned.managerClass;
        if (notEmpty(scanned.playerLoaderClass)) legacy.playerLoaderClass = scanned.playerLoaderClass;
        if (notEmpty(scanned.songInfoClass)) legacy.songInfoClass = scanned.songInfoClass;

        if (notEmpty(scanned.loaderCallbackMethod)) legacy.loaderCallbackMethod = scanned.loaderCallbackMethod;
        if (notEmpty(scanned.setStateMethod)) legacy.setStateMethod = scanned.setStateMethod;
        if (notEmpty(scanned.notifyMethod)) legacy.notifyMethod = scanned.notifyMethod;
        if (notEmpty(scanned.loaderTaskField)) legacy.loaderTaskField = scanned.loaderTaskField;
        if (notEmpty(scanned.loaderSongField)) legacy.loaderSongField = scanned.loaderSongField;
        if (notEmpty(scanned.loaderMainField)) legacy.loaderMainField = scanned.loaderMainField;
        if (notEmpty(scanned.loaderStateField)) legacy.loaderStateField = scanned.loaderStateField;

        if (notEmpty(scanned.taskSongField)) legacy.taskSongField = scanned.taskSongField;
        if (notEmpty(scanned.taskStateMethod)) legacy.taskStateMethod = scanned.taskStateMethod;

        if (notEmpty(scanned.helperBMethod)) legacy.helperBMethod = scanned.helperBMethod;
        if (notEmpty(scanned.helperDMethod)) legacy.helperDMethod = scanned.helperDMethod;
        if (notEmpty(scanned.helperGMethod)) legacy.helperGMethod = scanned.helperGMethod;
        if (notEmpty(scanned.lyricClass)) legacy.lyricClass = scanned.lyricClass;
        if (notEmpty(scanned.placeholderMethod)) legacy.placeholderMethod = scanned.placeholderMethod;

        if (!scanned.scanIncomplete && notEmpty(scanned.deskNavClass) && notEmpty(scanned.deskNavSelectMethod)) {
            legacy.deskNavClass = scanned.deskNavClass;
            legacy.deskNavSelectMethod = scanned.deskNavSelectMethod;
        }
        if (!scanned.scanIncomplete && notEmpty(scanned.bottomPlayClass) && notEmpty(scanned.bottomPlayMainMethod)
                && notEmpty(scanned.bottomPlayMainField)) {
            legacy.bottomPlayClass = scanned.bottomPlayClass;
            legacy.bottomPlayMainMethod = scanned.bottomPlayMainMethod;
            legacy.bottomPlayMainField = scanned.bottomPlayMainField;
        }
        if (!scanned.scanIncomplete && scanned.completeRing()) {
            legacy.ringClass = scanned.ringClass;
            legacy.ringRadiusField = scanned.ringRadiusField;
            legacy.ringWidthField = scanned.ringWidthField;
            legacy.ringPaintField = scanned.ringPaintField;
            legacy.ringCornerMethod = scanned.ringCornerMethod;
        }
        if (notEmpty(scanned.minibarHelperClass)) legacy.minibarHelperClass = scanned.minibarHelperClass;
        if (notEmpty(scanned.minibarSongPicMethod)) legacy.minibarSongPicMethod = scanned.minibarSongPicMethod;

        // Keep class and member names from the same complete discovery result.
        if (notEmpty(scanned.playEnvClass) && notEmpty(scanned.playEnvMethod) && notEmpty(scanned.playApiClass)
                && notEmpty(scanned.playSongMethod) && notEmpty(scanned.playModeMethod)) {
            legacy.playEnvClass = scanned.playEnvClass;
            legacy.playEnvMethod = scanned.playEnvMethod;
            legacy.playApiClass = scanned.playApiClass;
            legacy.playSongMethod = scanned.playSongMethod;
            legacy.playModeMethod = scanned.playModeMethod;
            if (!scanned.scanIncomplete && notEmpty(scanned.playSeekMethod) && notEmpty(scanned.seekSourceClass)
                    && notEmpty(scanned.seekSourceField) && notEmpty(scanned.seekValueField)) {
                legacy.playSeekMethod = scanned.playSeekMethod;
                legacy.seekSourceClass = scanned.seekSourceClass;
                legacy.seekSourceField = scanned.seekSourceField;
                legacy.seekValueField = scanned.seekValueField;
            }
            if (notEmpty(scanned.queueListMethod) && notEmpty(scanned.queueFocusMethod)) {
                legacy.queueListMethod = scanned.queueListMethod;
                legacy.queueFocusMethod = scanned.queueFocusMethod;
            }
            if (notEmpty(scanned.repeatCountMethod) && notEmpty(scanned.repeatRemainingMethod)) {
                legacy.repeatCountMethod = scanned.repeatCountMethod;
                legacy.repeatRemainingMethod = scanned.repeatRemainingMethod;
                if (scanned.completeRepeatControl()) {
                    legacy.repeatSetMethod = scanned.repeatSetMethod;
                    legacy.repeatResetMethod = scanned.repeatResetMethod;
                }
            }
        }
        if (notEmpty(scanned.serviceApiClass) && notEmpty(scanned.serviceHolderClass) && notEmpty(scanned.serviceHolderField)
                && notEmpty(scanned.serviceTimeMethod) && notEmpty(scanned.serviceDurationMethod) && notEmpty(scanned.serviceSpeedMethod)) {
            legacy.serviceApiClass = scanned.serviceApiClass;
            legacy.serviceHolderClass = scanned.serviceHolderClass;
            legacy.serviceHolderField = scanned.serviceHolderField;
            legacy.serviceTimeMethod = scanned.serviceTimeMethod;
            legacy.serviceDurationMethod = scanned.serviceDurationMethod;
            legacy.serviceSpeedMethod = scanned.serviceSpeedMethod;
        }
        if (!scanned.scanIncomplete && notEmpty(scanned.modeActionClass) && notEmpty(scanned.modeActionMethod)) {
            legacy.modeActionClass = scanned.modeActionClass;
            legacy.modeActionMethod = scanned.modeActionMethod;
        }
        if (notEmpty(scanned.likeInteractorClass) && notEmpty(scanned.likeInteractorMethod)) {
            legacy.likeInteractorClass = scanned.likeInteractorClass;
            legacy.likeInteractorMethod = scanned.likeInteractorMethod;
        }
        if (!scanned.scanIncomplete && notEmpty(scanned.autoCloseClass) && notEmpty(scanned.autoCloseCancelMethod)
                && notEmpty(scanned.autoCloseSetMethod) && notEmpty(scanned.autoCloseInitMethod)
                && notEmpty(scanned.autoCloseSingletonField)) {
            legacy.autoCloseClass = scanned.autoCloseClass;
            legacy.autoCloseCancelMethod = scanned.autoCloseCancelMethod;
            legacy.autoCloseSetMethod = scanned.autoCloseSetMethod;
            legacy.autoCloseInitMethod = scanned.autoCloseInitMethod;
            legacy.autoCloseSingletonField = scanned.autoCloseSingletonField;
        }
        if (notEmpty(scanned.queueDialogClass) && notEmpty(scanned.queueShowMethod)) {
            legacy.queueDialogClass = scanned.queueDialogClass;
            legacy.queueShowMethod = scanned.queueShowMethod;
        }

        if (notEmpty(scanned.coverOuterClass)) legacy.coverOuterClass = scanned.coverOuterClass;
        if (notEmpty(scanned.coverInnerClass)) legacy.coverInnerClass = scanned.coverInnerClass;
        if (!scanned.coverOuterMethods.isEmpty()) legacy.coverOuterMethods = new ArrayList<>(scanned.coverOuterMethods);
        if (notEmpty(scanned.coverStaticClass)) legacy.coverStaticClass = scanned.coverStaticClass;
        if (!scanned.coverStaticMethods.isEmpty()) legacy.coverStaticMethods = new ArrayList<>(scanned.coverStaticMethods);
        if (notEmpty(scanned.imageLoaderClass)) legacy.imageLoaderClass = scanned.imageLoaderClass;
        if (!scanned.imageLoaderMethods.isEmpty()) legacy.imageLoaderMethods = new ArrayList<>(scanned.imageLoaderMethods);

        if (notEmpty(scanned.songPathMethod)) legacy.songPathMethod = scanned.songPathMethod;
        if (notEmpty(scanned.songTitleMethod)) legacy.songTitleMethod = scanned.songTitleMethod;
        if (notEmpty(scanned.songArtistMethod)) legacy.songArtistMethod = scanned.songArtistMethod;
        if (notEmpty(scanned.songAlbumMethod)) legacy.songAlbumMethod = scanned.songAlbumMethod;
        if (notEmpty(scanned.songDurMethod)) legacy.songDurMethod = scanned.songDurMethod;
        if (notEmpty(scanned.songIdMethod)) legacy.songIdMethod = scanned.songIdMethod;
        return legacy;
    }

    boolean completeRepeatControl() {
        return !scanIncomplete && notEmpty(playEnvClass) && notEmpty(playEnvMethod) && notEmpty(playApiClass)
                && notEmpty(playSongMethod) && notEmpty(playModeMethod) && notEmpty(modeActionClass) && notEmpty(modeActionMethod)
                && notEmpty(repeatCountMethod) && notEmpty(repeatRemainingMethod)
                && notEmpty(repeatSetMethod) && notEmpty(repeatResetMethod);
    }

    boolean completeRing() {
        return notEmpty(ringClass) && notEmpty(ringCornerMethod) && notEmpty(ringPaintField)
                && notEmpty(ringRadiusField) && notEmpty(ringWidthField);
    }

    // Reject partial IPC entries even when the lyric portion of a cache is intact.
    private boolean completeReaders() {
        boolean hasEnv = playEnvClass != null || playEnvMethod != null || playApiClass != null
                || playSongMethod != null || playModeMethod != null || queueListMethod != null
                || queueFocusMethod != null || repeatCountMethod != null || repeatRemainingMethod != null;
        boolean hasClock = serviceApiClass != null || serviceHolderClass != null || serviceHolderField != null
                || serviceTimeMethod != null || serviceDurationMethod != null || serviceSpeedMethod != null;
        boolean hasSeek = playSeekMethod != null || seekSourceClass != null || seekSourceField != null || seekValueField != null;
        boolean hasRing = ringClass != null || ringRadiusField != null || ringWidthField != null
                || ringPaintField != null || ringCornerMethod != null;
        return ((repeatSetMethod == null && repeatResetMethod == null) || completeRepeatControl())
                && (modeActionClass == null) == (modeActionMethod == null)
                && (!hasRing || completeRing()) && (!hasSeek || (hasEnv && playSeekMethod != null && seekSourceClass != null
                && seekSourceField != null && seekValueField != null))
                && (!hasEnv || (playEnvClass != null && playEnvMethod != null && playApiClass != null
                && playSongMethod != null && playModeMethod != null
                && (queueListMethod == null) == (queueFocusMethod == null)
                && (repeatCountMethod == null) == (repeatRemainingMethod == null)))
                && (!hasClock || (serviceApiClass != null && serviceHolderClass != null && serviceHolderField != null
                && serviceTimeMethod != null && serviceDurationMethod != null && serviceSpeedMethod != null));
    }

    /** 是否是完整发现（核心字段都被覆盖）。 */
    boolean isCoreDiscovered() {
        return notEmpty(loaderBase) && notEmpty(taskClass) && notEmpty(helperClass)
                && notEmpty(playerLoaderClass) && notEmpty(loaderCallbackMethod)
                && notEmpty(setStateMethod) && notEmpty(loaderStateField) && notEmpty(loaderMainField)
                && notEmpty(notifyMethod) && notEmpty(taskSongField) && notEmpty(taskStateMethod)
                && notEmpty(helperBMethod) && notEmpty(helperDMethod) && notEmpty(helperGMethod)
                && notEmpty(placeholderMethod);
    }

    private static boolean notEmpty(String s) {
        return s != null && !s.isEmpty();
    }

    // ------------------------------------------------------------------ persistence

    void save(File file) {
        File tmp = null;
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory()) dir.mkdirs();
            tmp = File.createTempFile("yinli-targets-", ".tmp", dir);
            try (FileOutputStream fo = new FileOutputStream(tmp);
                 OutputStreamWriter w = new OutputStreamWriter(fo, StandardCharsets.UTF_8)) {
                w.write("cacheKey=" + cacheKey + "\n");
                put(w, "loaderBase", loaderBase);
                put(w, "taskClass", taskClass);
                put(w, "helperClass", helperClass);
                put(w, "managerClass", managerClass);
                put(w, "playerLoaderClass", playerLoaderClass);
                put(w, "songInfoClass", songInfoClass);
                put(w, "loaderCallbackMethod", loaderCallbackMethod);
                put(w, "setStateMethod", setStateMethod);
                put(w, "notifyMethod", notifyMethod);
                put(w, "loaderTaskField", loaderTaskField);
                put(w, "loaderSongField", loaderSongField);
                put(w, "loaderMainField", loaderMainField);
                put(w, "loaderStateField", loaderStateField);
                put(w, "taskSongField", taskSongField);
                put(w, "taskStateMethod", taskStateMethod);
                put(w, "helperBMethod", helperBMethod);
                put(w, "helperDMethod", helperDMethod);
                put(w, "helperGMethod", helperGMethod);
                put(w, "lyricClass", lyricClass);
                put(w, "placeholderMethod", placeholderMethod);
                put(w, "ringClass", ringClass);
                put(w, "ringRadiusField", ringRadiusField);
                put(w, "ringWidthField", ringWidthField);
                put(w, "ringPaintField", ringPaintField);
                put(w, "ringCornerMethod", ringCornerMethod);
                put(w, "deskNavClass", deskNavClass);
                put(w, "deskNavSelectMethod", deskNavSelectMethod);
                put(w, "bottomPlayClass", bottomPlayClass);
                put(w, "bottomPlayMainMethod", bottomPlayMainMethod);
                put(w, "bottomPlayMainField", bottomPlayMainField);
                put(w, "minibarHelperClass", minibarHelperClass);
                put(w, "minibarSongPicMethod", minibarSongPicMethod);
                put(w, "playEnvClass", playEnvClass);
                put(w, "playEnvMethod", playEnvMethod);
                put(w, "playApiClass", playApiClass);
                put(w, "playSongMethod", playSongMethod);
                put(w, "playModeMethod", playModeMethod);
                put(w, "queueListMethod", queueListMethod);
                put(w, "queueFocusMethod", queueFocusMethod);
                put(w, "repeatCountMethod", repeatCountMethod);
                put(w, "repeatRemainingMethod", repeatRemainingMethod);
                put(w, "repeatSetMethod", repeatSetMethod);
                put(w, "repeatResetMethod", repeatResetMethod);
                put(w, "playSeekMethod", playSeekMethod);
                put(w, "seekSourceClass", seekSourceClass);
                put(w, "seekSourceField", seekSourceField);
                put(w, "seekValueField", seekValueField);
                put(w, "likeInteractorClass", likeInteractorClass);
                put(w, "likeInteractorMethod", likeInteractorMethod);
                put(w, "serviceHolderClass", serviceHolderClass);
                put(w, "serviceHolderField", serviceHolderField);
                put(w, "modeActionClass", modeActionClass);
                put(w, "modeActionMethod", modeActionMethod);
                put(w, "serviceApiClass", serviceApiClass);
                put(w, "serviceTimeMethod", serviceTimeMethod);
                put(w, "serviceDurationMethod", serviceDurationMethod);
                put(w, "serviceSpeedMethod", serviceSpeedMethod);
                put(w, "autoCloseClass", autoCloseClass);
                put(w, "autoCloseCancelMethod", autoCloseCancelMethod);
                put(w, "autoCloseSetMethod", autoCloseSetMethod);
                put(w, "autoCloseInitMethod", autoCloseInitMethod);
                put(w, "autoCloseSingletonField", autoCloseSingletonField);
                put(w, "queueDialogClass", queueDialogClass);
                put(w, "queueShowMethod", queueShowMethod);
                put(w, "coverOuterClass", coverOuterClass);
                put(w, "coverInnerClass", coverInnerClass);
                put(w, "coverOuterMethods", join(coverOuterMethods));
                put(w, "coverStaticClass", coverStaticClass);
                put(w, "coverStaticMethods", join(coverStaticMethods));
                put(w, "imageLoaderClass", imageLoaderClass);
                put(w, "imageLoaderMethods", join(imageLoaderMethods));
                put(w, "songPathMethod", songPathMethod);
                put(w, "songTitleMethod", songTitleMethod);
                put(w, "songArtistMethod", songArtistMethod);
                put(w, "songAlbumMethod", songAlbumMethod);
                put(w, "songDurMethod", songDurMethod);
                put(w, "songIdMethod", songIdMethod);
                for (Part group:Part.values()) if (has(group)) {
                    ArrayList<String> values=new ArrayList<>();
                    for(String key:group.keys) values.add(catalog.get(key));
                    put(w,"catalog."+group.name(),join(values));
                }
                w.flush();
            }
            // Atomic replace so the other QQ Music process never reads a half-written cache.
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            tmp = null;
        } catch (Throwable ignored) {
        } finally {
            if (tmp != null) tmp.delete();
        }
    }

    static Targets load(File file) {
        if (file == null || !file.isFile()) return null;
        try (FileInputStream fi = new FileInputStream(file);
             BufferedReader r = new BufferedReader(new InputStreamReader(fi, StandardCharsets.UTF_8))) {
            HashMap<String, String> m = new HashMap<>();
            String line;
            while ((line = r.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                m.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
            }
            if (m.isEmpty()) return null;
            Targets t = new Targets();
            try {
                t.cacheKey = Long.parseLong(m.getOrDefault("cacheKey", "0"));
            } catch (Throwable ignored) {
            }
            t.loaderBase = emptyToNull(m.get("loaderBase"));
            t.taskClass = emptyToNull(m.get("taskClass"));
            t.helperClass = emptyToNull(m.get("helperClass"));
            t.managerClass = emptyToNull(m.get("managerClass"));
            t.playerLoaderClass = emptyToNull(m.get("playerLoaderClass"));
            t.songInfoClass = emptyToNull(m.get("songInfoClass"));
            t.loaderCallbackMethod = emptyToNull(m.get("loaderCallbackMethod"));
            t.setStateMethod = emptyToNull(m.get("setStateMethod"));
            t.notifyMethod = emptyToNull(m.get("notifyMethod"));
            t.loaderTaskField = emptyToNull(m.get("loaderTaskField"));
            t.loaderSongField = emptyToNull(m.get("loaderSongField"));
            t.loaderMainField = emptyToNull(m.get("loaderMainField"));
            t.loaderStateField = emptyToNull(m.get("loaderStateField"));
            t.taskSongField = emptyToNull(m.get("taskSongField"));
            t.taskStateMethod = emptyToNull(m.get("taskStateMethod"));
            t.helperBMethod = emptyToNull(m.get("helperBMethod"));
            t.helperDMethod = emptyToNull(m.get("helperDMethod"));
            t.helperGMethod = emptyToNull(m.get("helperGMethod"));
            t.lyricClass = emptyToNull(m.get("lyricClass"));
            t.placeholderMethod = emptyToNull(m.get("placeholderMethod"));
            t.ringClass = emptyToNull(m.get("ringClass"));
            t.ringRadiusField = emptyToNull(m.get("ringRadiusField"));
            t.ringWidthField = emptyToNull(m.get("ringWidthField"));
            t.ringPaintField = emptyToNull(m.get("ringPaintField"));
            t.ringCornerMethod = emptyToNull(m.get("ringCornerMethod"));
            t.deskNavClass = emptyToNull(m.get("deskNavClass"));
            t.deskNavSelectMethod = emptyToNull(m.get("deskNavSelectMethod"));
            t.bottomPlayClass = emptyToNull(m.get("bottomPlayClass"));
            t.bottomPlayMainMethod = emptyToNull(m.get("bottomPlayMainMethod"));
            t.bottomPlayMainField = emptyToNull(m.get("bottomPlayMainField"));
            t.minibarHelperClass = emptyToNull(m.get("minibarHelperClass"));
            t.minibarSongPicMethod = emptyToNull(m.get("minibarSongPicMethod"));
            t.playEnvClass = emptyToNull(m.get("playEnvClass"));
            t.playEnvMethod = emptyToNull(m.get("playEnvMethod"));
            t.playApiClass = emptyToNull(m.get("playApiClass"));
            t.playSongMethod = emptyToNull(m.get("playSongMethod"));
            t.playModeMethod = emptyToNull(m.get("playModeMethod"));
            t.queueListMethod = emptyToNull(m.get("queueListMethod"));
            t.queueFocusMethod = emptyToNull(m.get("queueFocusMethod"));
            t.repeatCountMethod = emptyToNull(m.get("repeatCountMethod"));
            t.repeatRemainingMethod = emptyToNull(m.get("repeatRemainingMethod"));
            t.repeatSetMethod = emptyToNull(m.get("repeatSetMethod"));
            t.repeatResetMethod = emptyToNull(m.get("repeatResetMethod"));
            t.playSeekMethod = emptyToNull(m.get("playSeekMethod"));
            t.seekSourceClass = emptyToNull(m.get("seekSourceClass"));
            t.seekSourceField = emptyToNull(m.get("seekSourceField"));
            t.seekValueField = emptyToNull(m.get("seekValueField"));
            t.likeInteractorClass = emptyToNull(m.get("likeInteractorClass"));
            t.likeInteractorMethod = emptyToNull(m.get("likeInteractorMethod"));
            t.serviceHolderClass = emptyToNull(m.get("serviceHolderClass"));
            t.serviceHolderField = emptyToNull(m.get("serviceHolderField"));
            t.modeActionClass = emptyToNull(m.get("modeActionClass"));
            t.modeActionMethod = emptyToNull(m.get("modeActionMethod"));
            t.serviceApiClass = emptyToNull(m.get("serviceApiClass"));
            t.serviceTimeMethod = emptyToNull(m.get("serviceTimeMethod"));
            t.serviceDurationMethod = emptyToNull(m.get("serviceDurationMethod"));
            t.serviceSpeedMethod = emptyToNull(m.get("serviceSpeedMethod"));
            t.autoCloseClass = emptyToNull(m.get("autoCloseClass"));
            t.autoCloseCancelMethod = emptyToNull(m.get("autoCloseCancelMethod"));
            t.autoCloseSetMethod = emptyToNull(m.get("autoCloseSetMethod"));
            t.autoCloseInitMethod = emptyToNull(m.get("autoCloseInitMethod"));
            t.autoCloseSingletonField = emptyToNull(m.get("autoCloseSingletonField"));
            t.queueDialogClass = emptyToNull(m.get("queueDialogClass"));
            t.queueShowMethod = emptyToNull(m.get("queueShowMethod"));
            t.coverOuterClass = emptyToNull(m.get("coverOuterClass"));
            t.coverInnerClass = emptyToNull(m.get("coverInnerClass"));
            t.coverOuterMethods = split(m.get("coverOuterMethods"));
            t.coverStaticClass = emptyToNull(m.get("coverStaticClass"));
            t.coverStaticMethods = split(m.get("coverStaticMethods"));
            t.imageLoaderClass = emptyToNull(m.get("imageLoaderClass"));
            t.imageLoaderMethods = split(m.get("imageLoaderMethods"));
            t.songPathMethod = emptyToNull(m.get("songPathMethod"));
            t.songTitleMethod = emptyToNull(m.get("songTitleMethod"));
            t.songArtistMethod = emptyToNull(m.get("songArtistMethod"));
            t.songAlbumMethod = emptyToNull(m.get("songAlbumMethod"));
            t.songDurMethod = emptyToNull(m.get("songDurMethod"));
            t.songIdMethod = emptyToNull(m.get("songIdMethod"));
            for (Part group:Part.values()) {
                String entry=m.get("catalog."+group.name());
                if (entry!=null && !t.putGroup(group,entry.split(",",-1))) return null;
            }
            return t.completeReaders() ? t : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void put(OutputStreamWriter w, String k, String v) throws java.io.IOException {
        if (v != null) w.write(k + "=" + v + "\n");
    }

    private static String join(List<String> list) {
        if (list == null || list.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (s == null || s.isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static List<String> split(String s) {
        ArrayList<String> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String p : s.split(",")) {
            if (!p.trim().isEmpty()) out.add(p.trim());
        }
        return out;
    }

    private static String emptyToNull(String s) {
        return (s == null || s.isEmpty()) ? null : s;
    }
}
