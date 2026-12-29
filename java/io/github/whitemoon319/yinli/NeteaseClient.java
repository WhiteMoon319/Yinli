package io.github.whitemoon319.yinli;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 网易云音乐搜词接口客户端（无需登录）。
 *
 * 搜索：GET  https://music.163.com/api/v1/search/get?s=...&type=1&limit=10&offset=0
 * 行级：GET  https://music.163.com/api/song/lyric?id=...&lv=1&kv=1&tv=-1&rv=1   → lrc.lyric（普通 LRC）
 * 逐字：POST https://interface3.music.163.com/api/song/lyric/v1  (id=...&...&yv=0...) → yrc.lyric
 *        yrc 是 `[行起点ms,行时长ms](字起点ms,字时长ms,flag)字...` 的逐字格式（不一定每首歌都有）
 *
 * 说明：`/api/search/get` 与 `/api/cloudsearch/pc` 现在会触发风控（code -462），
 * 而 v1 版本的搜索接口仍然可用。
 */
final class NeteaseClient {

    private static final String UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    /** 一次取词的结果：lrc 一定有（否则不缓存），yrc/tlyric/romalrc/coverUrl 可能为 null */
    static final class Result {
        final String lrc;
        final String yrc;
        final String coverUrl;
        final String tlyric;
        final String romalrc;

        Result(String lrc, String yrc, String coverUrl) {
            this(lrc, yrc, coverUrl, null, null);
        }

        Result(String lrc, String yrc, String coverUrl, String tlyric, String romalrc) {
            this.lrc = lrc;
            this.yrc = yrc;
            this.coverUrl = coverUrl;
            this.tlyric = tlyric;
            this.romalrc = romalrc;
        }
    }

    private static final Map<String, Result> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Long> MISS_CACHE = new ConcurrentHashMap<>();

    private NeteaseClient() {}
    static void clearCache() { CACHE.clear(); MISS_CACHE.clear(); }

    static final class Candidate {
        long id;
        String name;
        String artists;
        long duration;
        int score;

        Candidate(long id, String name, String artists, long duration, int score) {
            this.id = id;
            this.name = name;
            this.artists = artists;
            this.duration = duration;
            this.score = score;
        }
    }

    private static String key(String title, String artist, long durationMs) {
        return title + "|" + artist + "|" + durationMs;
    }

    /**
     * 按歌名/歌手/时长搜索并取回歌词（含可能的逐字 yrc）；找不到返回 null。
     * 线程安全，可任意线程调用（内部为阻塞网络请求）。
     */
    static Result fetch(String title, String artist, long durationMs) {
        if (title == null || title.trim().isEmpty()) return null;
        title = title.trim();
        artist = artist == null ? "" : artist.trim();

        String cacheKey = key(title, artist, durationMs);
        Result cached = CACHE.get(cacheKey);
        if (cached != null) return cached;
        Long missAt = MISS_CACHE.get(cacheKey);
        if (missAt != null && System.currentTimeMillis() - missAt < 10 * 60_000L) return null;

        try {
            Result res = searchAndFetch(title, artist, durationMs);
            if (res != null && res.lrc != null && !res.lrc.trim().isEmpty()) {
                CACHE.put(cacheKey, res);
                return res;
            }
        } catch (Throwable t) {
            Utils.log("netease fetch failed: " + t);
        }
        MISS_CACHE.put(cacheKey, System.currentTimeMillis());
        return null;
    }

    /** 取某个歌曲当前缓存的逐字 yrc（由 fetch 填充），没有返回 null。 */
    static String cachedYrc(String title, String artist, long durationMs) {
        if (title == null || title.trim().isEmpty()) return null;
        Result r = CACHE.get(key(title.trim(), artist == null ? "" : artist.trim(), durationMs));
        return r == null ? null : r.yrc;
    }

    /** 取某个歌曲当前缓存的网易云封面 URL（由 fetch 填充），没有返回 null。 */
    static String cachedCoverUrl(String title, String artist, long durationMs) {
        if (title == null || title.trim().isEmpty()) return null;
        Result r = CACHE.get(key(title.trim(), artist == null ? "" : artist.trim(), durationMs));
        return r == null ? null : r.coverUrl;
    }

    private static Result searchAndFetch(String title, String artist, long durationMs) throws Exception {
        String keyword = artist.isEmpty() ? title : (title + " " + artist);
        String url = "https://music.163.com/api/v1/search/get?s="
                + URLEncoder.encode(keyword, "UTF-8") + "&type=1&limit=10&offset=0";
        String body = httpGet(url);
        if (body == null || body.isEmpty()) return null;

        JSONObject root = new JSONObject(body);
        JSONObject result = root.optJSONObject("result");
        if (result == null) return null;
        JSONArray songs = result.optJSONArray("songs");
        if (songs == null || songs.length() == 0) {
            Utils.log("netease search: no songs for \"" + keyword + "\"");
            return null;
        }

        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < songs.length(); i++) {
            JSONObject song = songs.optJSONObject(i);
            if (song == null) continue;
            long id = song.optLong("id", 0L);
            if (id <= 0) continue;
            String name = song.optString("name", "");
            long dur = song.optLong("duration", song.optLong("dt", 0L));
            String artists = readArtists(song);
            int score = score(title, artist, durationMs, name, artists, dur);
            if (score > 0) candidates.add(new Candidate(id, name, artists, dur, score));
        }
        candidates.sort((a, b) -> Integer.compare(b.score, a.score));
        if (candidates.isEmpty()) {
            Utils.log("netease search: no acceptable candidate for \"" + keyword + "\"");
            return null;
        }

        int tries = Math.min(candidates.size(), 3);
        for (int i = 0; i < tries; i++) {
            Candidate c = candidates.get(i);
            Result res = fetchById(c.id);
            if (res != null) {
                Utils.log("netease hit: id=" + c.id + " name=" + c.name + " artists=" + c.artists
                        + " score=" + c.score + " yrc=" + (res.yrc != null ? res.yrc.length() : 0));
                return res;
            }
        }
        return null;
    }

    static String readArtists(JSONObject song) {
        JSONArray artists = song.optJSONArray("artists");
        if (artists == null) artists = song.optJSONArray("ar");
        if (artists == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < artists.length(); i++) {
            JSONObject a = artists.optJSONObject(i);
            if (a == null) continue;
            String n = a.optString("name", "");
            if (n.isEmpty()) continue;
            if (sb.length() > 0) sb.append('/');
            sb.append(n);
        }
        return sb.toString();
    }

    static Result fetchById(long id) {
        try {
            String[] bundle = fetchLegacyLrcBundle(id);
            if (bundle == null || bundle[0].trim().isEmpty()) return null;
            return new Result(bundle[0], fetchV1Yrc(id), fetchCoverUrl(id), bundle[1], bundle[2]);
        } catch (Throwable t) {
            Utils.log("netease fetchById " + id + " failed: " + t);
            return null;
        }
    }

    /** 网易云专辑封面：/api/song/detail?ids=[id] → songs[0].album.picUrl */
    static Result exactLyrics(long id) {
        if (id <= 0) return null;
        try {
            String body = httpPost("https://interface3.music.163.com/api/song/lyric/v1",
                    "id=" + id + "&cp=false&tv=0&lv=0&rv=0&kv=0&yv=0&ytv=0&yrv=0");
            Result exact = parseExact(new JSONObject(body));
            if (exact != null) return exact;
        } catch (Exception ignored) {}
        try {
            String[] lines = fetchLegacyLrcBundle(id);
            if (lines != null) return new Result(lines[0], null, null, lines[1], lines[2]);
        } catch (Exception ignored) {}
        return null;
    }

    static Result parseExact(JSONObject root) {
        if (root.optInt("code") != 200) return null;
        String lrc = optLyric(root, "lrc"), yrc = optLyric(root, "yrc");
        if (lrc == null && yrc == null) return null;
        return new Result(lrc == null ? "" : lrc, yrc, null, optLyric(root,"tlyric"), optLyric(root,"romalrc"));
    }

    static String parseCover(JSONObject root, long id) {
        JSONArray songs = root.optJSONArray("songs");
        if (id <= 0 || songs == null || songs.length() != 1) return null;
        JSONObject song = songs.optJSONObject(0);
        if (song == null || song.optLong("id") != id) return null;
        JSONObject album = song.optJSONObject("album");
        if (album == null) album = song.optJSONObject("al");
        String url = album == null ? "" : album.optString("picUrl", "");
        return url.trim().isEmpty() ? null : url;
    }

    static String fetchCoverUrl(long id) {
        try {
            String body = httpGet("https://music.163.com/api/song/detail?ids=[" + id + "]");
            if (body == null || body.isEmpty()) return null;
            JSONObject root = new JSONObject(body);
            return parseCover(root, id);
        } catch (Throwable t) {
            Utils.log("netease cover fetch failed for " + id + ": " + t);
            return null;
        }
    }

    /** 一次请求取回 lrc + 翻译(tlyric) + 音译(romalrc)，后两项可能为 null。 */
    private static String[] fetchLegacyLrcBundle(long id) throws Exception {
        String url = "https://music.163.com/api/song/lyric?id=" + id + "&lv=1&kv=1&tv=-1&rv=1";
        String body = httpGet(url);
        if (body == null || body.isEmpty()) return null;
        JSONObject root = new JSONObject(body);
        JSONObject lrc = root.optJSONObject("lrc");
        if (lrc == null) return null;
        String text = lrc.optString("lyric", "");
        if (text.trim().isEmpty()) return null;
        String trans = optLyric(root, "tlyric");
        String roma = optLyric(root, "romalrc");
        return new String[]{text, trans, roma};
    }

    private static String optLyric(JSONObject root, String key) {
        JSONObject obj = root.optJSONObject(key);
        if (obj == null) return null;
        String text = obj.optString("lyric", "");
        return text.trim().isEmpty() ? null : text;
    }

    /** 逐字（yrc）：老接口没有，必须走 interface3 的 v1。没有逐字时返回 null。 */
    private static String fetchV1Yrc(long id) {
        try {
            String body = httpPost("https://interface3.music.163.com/api/song/lyric/v1",
                    "id=" + id + "&cp=false&tv=0&lv=0&rv=0&kv=0&yv=0&ytv=0&yrv=0");
            if (body == null || body.isEmpty()) return null;
            JSONObject root = new JSONObject(body);
            JSONObject yrc = root.optJSONObject("yrc");
            if (yrc == null) return null;
            String text = yrc.optString("lyric", "");
            return text.trim().isEmpty() ? null : text;
        } catch (Throwable t) {
            Utils.log("netease v1 yrc failed for " + id + ": " + t);
            return null;
        }
    }

    // ------------------------------------------------------------------ 匹配打分

    static int score(String tTitle, String tArtist, long tDur,
                     String cName, String cArtist, long cDur) {
        String nt = norm(tTitle);
        String nc = norm(cName);
        if (nt.isEmpty() || nc.isEmpty()) return 0;

        boolean titleExact = nt.equals(nc);
        boolean titleLike = titleExact || nt.contains(nc) || nc.contains(nt);
        if (!titleLike) return 0;

        boolean tArtistBlank = tArtist == null || tArtist.trim().isEmpty();
        boolean artistMatch = !tArtistBlank && artistCompatible(tArtist, cArtist);
        boolean durKnown = tDur > 0 && cDur > 0;
        long diff = durKnown ? Math.abs(tDur - cDur) : Long.MAX_VALUE;
        boolean durClose = durKnown && diff <= 3000;
        boolean durNear = durKnown && diff <= 6000;

        if (titleExact) {
            if (durKnown) {
                // 有时长信息时以时长兜底：同名不同曲（翻唱/重制）只能靠它区分，
                // 对不上直接拒绝，宁可没词也不能配错歌
                if (durClose) return 100;
                if (durNear && artistMatch) return 80;
                return 0;
            }
            // 没时长信息：歌手对得上最可信；歌手为空时仅凭歌名兜底
            return tArtistBlank ? 60 : (artistMatch ? 90 : 0);
        }

        // 歌名只是包含关系：必须同时满足时长接近 + 歌手匹配/未知
        if (titleLike && durClose && (artistMatch || tArtistBlank)) return 50;
        return 0;
    }

    static boolean artistCompatible(String a, String b) {
        if (a == null || b == null) return false;
        String[] as = a.split("[/、,&;；|]");
        String[] bs = b.split("[/、,&;；|]");
        for (String x : as) {
            String nx = norm(x);
            if (nx.isEmpty()) continue;
            for (String y : bs) {
                String ny = norm(y);
                if (ny.isEmpty()) continue;
                if (nx.equals(ny) || nx.contains(ny) || ny.contains(nx)) return true;
            }
        }
        return false;
    }

    static String norm(String s) {
        if (s == null) return "";
        String t = s.trim().toLowerCase(Locale.ROOT);
        // 去掉括号中的附注，如 (Live) (现场版) [伴奏]
        t = t.replaceAll("[\\(（\\[【《].*?[\\)）\\]】》]", "");
        t = t.replaceAll("\\s+", "");
        return t;
    }

    // ------------------------------------------------------------------ HTTP

    private static String httpGet(String url) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Referer", "https://music.163.com/");
            conn.setRequestProperty("Accept", "*/*");
            return readBody(conn);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String httpPost(String url, String form) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Referer", "https://music.163.com/");
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            byte[] data = form.getBytes(StandardCharsets.UTF_8);
            conn.setFixedLengthStreamingMode(data.length);
            conn.getOutputStream().write(data);
            return readBody(conn);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readBody(HttpURLConnection conn) throws Exception {
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (is == null) return null;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
        is.close();
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
}
