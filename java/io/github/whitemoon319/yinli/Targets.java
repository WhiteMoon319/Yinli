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

    // 首页 minibar 封面（Bitmap 缓存单例）
    String minibarHelperClass;      // com.tencent.qqmusic.ui.minibar.n1
    String minibarSongPicMethod;    // x(SongInfo)V —— 检查缓存/通知监听者

    // 播放页相关（按接口/结构发现，失败回退 20.7.5.8 硬编码）
    String playEnvClass;            // com.tencent.qqmusic.common.ipc.MusicProcess
    String playEnvMethod;           // playEnv()IPlayProcessMethods
    String playApiClass;            // IPlayProcessMethods
    String likeInteractorClass;     // business.playernew.interactor.p0
    String likeInteractorMethod;    // g(SongInfo)Boolean
    String serviceHolderClass;      // com.tencent.qqmusicplayerprocess.servicenew.k
    String serviceHolderField;      // a (IQQPlayerServiceNew)
    String serviceApiClass;         // IQQPlayerServiceNew
    String autoCloseClass;          // business.autoclose.c
    String autoCloseCancelMethod;   // l()V
    String autoCloseSetMethod;      // y(Context,I)V
    String autoCloseInitMethod;     // getInstance()V
    String autoCloseSingletonField; // i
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

        t.deskNavClass = "com.tencent.qqmusic.ui.minibar.navigation.MainDeskNavigateContainer";
        t.deskNavSelectMethod = "setSelectedItem";
        t.bottomPlayClass = "com.tencent.qqmusic.ui.minibar.t";
        t.bottomPlayMainMethod = "k0";
        t.bottomPlayMainField = "o";

        t.minibarHelperClass = "com.tencent.qqmusic.ui.minibar.n1";
        t.minibarSongPicMethod = "x";

        t.playEnvClass = "com.tencent.qqmusic.common.ipc.MusicProcess";
        t.playEnvMethod = "playEnv";
        t.playApiClass = "com.tencent.qqmusic.common.ipc.IPlayProcessMethods";
        t.likeInteractorClass = "com.tencent.qqmusic.business.playernew.interactor.p0";
        t.likeInteractorMethod = "g";
        t.serviceHolderClass = "com.tencent.qqmusicplayerprocess.servicenew.k";
        t.serviceHolderField = "a";
        t.serviceApiClass = "com.tencent.qqmusicplayerprocess.servicenew.IQQPlayerServiceNew";
        t.autoCloseClass = "com.tencent.qqmusic.business.autoclose.c";
        t.autoCloseCancelMethod = "l";
        t.autoCloseSetMethod = "y";
        t.autoCloseInitMethod = "getInstance";
        t.autoCloseSingletonField = "i";
        t.queueDialogClass = "com.tencent.qqmusic.business.playercommon.normalplayer.playlist.PlayerPopupPlayListNormal";
        t.queueShowMethod = "show";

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

        if (notEmpty(scanned.deskNavClass)) legacy.deskNavClass = scanned.deskNavClass;
        if (notEmpty(scanned.deskNavSelectMethod)) legacy.deskNavSelectMethod = scanned.deskNavSelectMethod;
        if (notEmpty(scanned.bottomPlayClass)) legacy.bottomPlayClass = scanned.bottomPlayClass;
        if (notEmpty(scanned.bottomPlayMainMethod)) legacy.bottomPlayMainMethod = scanned.bottomPlayMainMethod;
        if (notEmpty(scanned.bottomPlayMainField)) legacy.bottomPlayMainField = scanned.bottomPlayMainField;
        if (notEmpty(scanned.minibarHelperClass)) legacy.minibarHelperClass = scanned.minibarHelperClass;
        if (notEmpty(scanned.minibarSongPicMethod)) legacy.minibarSongPicMethod = scanned.minibarSongPicMethod;

        if (notEmpty(scanned.playEnvClass)) legacy.playEnvClass = scanned.playEnvClass;
        if (notEmpty(scanned.playEnvMethod)) legacy.playEnvMethod = scanned.playEnvMethod;
        if (notEmpty(scanned.playApiClass)) legacy.playApiClass = scanned.playApiClass;
        if (notEmpty(scanned.likeInteractorClass)) legacy.likeInteractorClass = scanned.likeInteractorClass;
        if (notEmpty(scanned.likeInteractorMethod)) legacy.likeInteractorMethod = scanned.likeInteractorMethod;
        if (notEmpty(scanned.serviceHolderClass)) legacy.serviceHolderClass = scanned.serviceHolderClass;
        if (notEmpty(scanned.serviceHolderField)) legacy.serviceHolderField = scanned.serviceHolderField;
        if (notEmpty(scanned.serviceApiClass)) legacy.serviceApiClass = scanned.serviceApiClass;
        if (notEmpty(scanned.autoCloseClass)) legacy.autoCloseClass = scanned.autoCloseClass;
        if (notEmpty(scanned.autoCloseCancelMethod)) legacy.autoCloseCancelMethod = scanned.autoCloseCancelMethod;
        if (notEmpty(scanned.autoCloseSetMethod)) legacy.autoCloseSetMethod = scanned.autoCloseSetMethod;
        if (notEmpty(scanned.autoCloseInitMethod)) legacy.autoCloseInitMethod = scanned.autoCloseInitMethod;
        if (notEmpty(scanned.autoCloseSingletonField)) legacy.autoCloseSingletonField = scanned.autoCloseSingletonField;
        if (notEmpty(scanned.queueDialogClass)) legacy.queueDialogClass = scanned.queueDialogClass;
        if (notEmpty(scanned.queueShowMethod)) legacy.queueShowMethod = scanned.queueShowMethod;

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
        File tmp = new File(file.getPath() + ".tmp." + android.os.Process.myPid());
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory()) dir.mkdirs();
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
                put(w, "likeInteractorClass", likeInteractorClass);
                put(w, "likeInteractorMethod", likeInteractorMethod);
                put(w, "serviceHolderClass", serviceHolderClass);
                put(w, "serviceHolderField", serviceHolderField);
                put(w, "serviceApiClass", serviceApiClass);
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
                w.flush();
            }
            // Atomic replace so the other QQ Music process never reads a half-written cache.
            if (!tmp.renameTo(file)) {
                if (!file.delete() || !tmp.renameTo(file)) return;
            }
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
            t.likeInteractorClass = emptyToNull(m.get("likeInteractorClass"));
            t.likeInteractorMethod = emptyToNull(m.get("likeInteractorMethod"));
            t.serviceHolderClass = emptyToNull(m.get("serviceHolderClass"));
            t.serviceHolderField = emptyToNull(m.get("serviceHolderField"));
            t.serviceApiClass = emptyToNull(m.get("serviceApiClass"));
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
            return t;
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
