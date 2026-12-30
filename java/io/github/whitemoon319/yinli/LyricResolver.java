package io.github.whitemoon319.yinli;

import java.io.File;

/**
 * 歌词来源解析：
 *   1. 本地歌曲 -> 同名 .lrc 文件
 *   2. 本地歌曲 -> 音频内嵌歌词（FLAC / ID3 USLT / MP4 ©lyr / Ogg）
 *   3. 以上都没有，或者是在线歌曲但 QQ 音乐取不到词 -> 网易云搜词
 *      （返回 Result：lrc 行级 + 可能存在的 yrc 逐字）
 */
final class LyricResolver {

    private LyricResolver() {}

    /** 只查本地（不联网）：同目录 lrc + 内嵌歌词。没有返回 null。 */
    static NeteaseClient.Result localOnly(Object song) {
        try {
            if (!Yinli.enabled("local")) return null;
            String path = Songs.path(song);
            if (path == null || path.isEmpty()) return null;
            File audio = new File(path);
            if (!audio.isFile()) return null;

            String side = readSidecar(audio);
            if (side != null) {
                Utils.log("local lrc found: " + audio.getName());
                return EnhancedLrc.parse(side, Songs.duration(song));
            }
            String embedded = EmbeddedLyrics.read(audio);
            if (embedded != null && !embedded.trim().isEmpty()) {
                Utils.log("embedded lyric found: " + audio.getName());
                return EnhancedLrc.parse(embedded, Songs.duration(song));
            }
        } catch (Throwable t) {
            Utils.log("localOnly error: " + t);
        }
        return null;
    }

    /** 网易云搜词（联网，阻塞）。返回 null 或 Result(lrc, 可能有 yrc)。 */
    static NeteaseClient.Result netease(Object song) {
        try {
            String title = Songs.title(song);
            String artist = Songs.artist(song);
            long dur = Songs.duration(song);
            if (title == null || title.trim().isEmpty()) return null;
            return Yinli.resolve(song);
        } catch (Throwable t) {
            Utils.log("netease resolve error: " + t);
            return null;
        }
    }

    // ------------------------------------------------------------------

    private static String readSidecar(File audio) {
        File dir = audio.getParentFile();
        if (dir == null) return null;
        String name = audio.getName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;

        String[] names = {base + ".lrc", base + ".LRC", name + ".lrc", name + ".LRC"};
        for (String n : names) {
            File f = new File(dir, n);
            if (!f.isFile() || f.length() <= 0) continue;
            byte[] bytes = Utils.readFileBytes(f);
            if (bytes == null) continue;
            String text = Utils.decodeText(bytes);
            if (text != null && !text.trim().isEmpty()) return text;
        }
        return null;
    }
}
