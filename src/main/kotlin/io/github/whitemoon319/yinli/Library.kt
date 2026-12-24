package io.github.whitemoon319.yinli

import android.util.Base64
import com.hchen.superlyricapi.model.Line
import com.hchen.superlyricapi.model.Word
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

internal const val SOURCE_ORDER = "网易云,酷狗,酷我,LRCLIB"
internal val sources = SOURCE_ORDER.split(',')
internal data class Match(val source: String, val id: String, val title: String, val artist: String, val duration: Long,
                          val access: String = "", val lyric: String = "")
internal fun encoded(text: String) = URLEncoder.encode(text, "UTF-8")
internal fun web(url: String, limit: Int = 1100000): ByteArray {
    val conn = URL(url).openConnection() as HttpURLConnection
    try {
        require(conn.url.protocol == "https")
        conn.connectTimeout = 4000
        conn.readTimeout = 5200
        conn.setRequestProperty("User-Agent", if (url.contains("lrclib.net/")) "Yinli/2.0 (Android music client)" else "Mozilla/5.0")
        if (url.contains("kuwo.cn/")) conn.setRequestProperty("Referer", "https://www.kuwo.cn/")
        if (url.contains("music.163.com/")) conn.setRequestProperty("Referer", "https://music.163.com/")
        require(conn.responseCode in 200..299)
        return conn.inputStream.use { it.readLimited(limit) }
    } finally { conn.disconnect() }
}
internal fun java.io.InputStream.readLimited(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(16384)
    while (true) {
        val n = read(buffer)
        if (n < 0) return out.toByteArray()
        require(n > 0 && n <= limit - out.size()) { "文件过大或读取失败" }
        out.write(buffer, 0, n)
    }
}
internal fun stamp(ms: Long): String {
    val n = ms.coerceAtLeast(0)
    return String.format(Locale.ROOT, "[%02d:%02d.%03d]", n / 60000, n / 1000 % 60, n % 1000)
}
internal fun clock(ms: Long) = stamp(ms).substringBefore('.').drop(1)
internal fun JSONArray.items() = (0 until length()).mapNotNull { optJSONObject(it) }

/** KuGou KRC: 4 字节 krc1 头 + 16 字节循环 XOR，正文为行/字时间轴文本。 */
internal object Krc {
    private val key = byteArrayOf(0x40, 0x47, 0x61, 0x77, 0x5e, 0x32, 0x74, 0x47, 0x51, 0x36, 0x31, 0x2d, 0xce.toByte(), 0xd2.toByte(), 0x6e, 0x69)
    private val lineTag = Regex("^\\[(\\d+),(\\d+)](.*)$")
    private val wordTag = Regex("<(\\d+),(\\d+)(?:,[^>]*)?>")

    fun decode(bytes: ByteArray): String? {
        if (bytes.size < 8 || bytes[0] != 'k'.code.toByte() || bytes[1] != 'r'.code.toByte() || bytes[2] != 'c'.code.toByte() || bytes[3] != '1'.code.toByte()) return null
        val raw = ByteArray(bytes.size - 4)
        for (i in raw.indices) raw[i] = (bytes[i + 4].toInt() xor key[i % key.size].toInt()).toByte()
        val data = if (raw.size > 2 && (raw[0].toInt() and 255) == 0x78) (runCatching { inflate(raw) }.getOrNull() ?: return null) else raw
        return runCatching { String(data, Charsets.UTF_8) }.getOrNull()
    }
    private fun inflate(src: ByteArray): ByteArray {
        val inflater = java.util.zip.Inflater()
        try {
            inflater.setInput(src)
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16384)
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                require(n > 0 || inflater.finished()) { "KRC 数据不完整" }
                require(out.size() + n <= 420_000) { "KRC 解压后过大" }
                out.write(buf, 0, n)
            }
            return out.toByteArray()
        } finally { inflater.end() }
    }
    /** 返回 (YRC 文本, LRC 文本)。 */
    fun parse(text: String): Pair<String, String>? {
        val yrc = StringBuilder(); val lrc = StringBuilder(); var count = 0
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            val m = lineTag.matchEntire(line) ?: continue
            val start = m.groupValues[1].toLongOrNull() ?: continue
            val dur = m.groupValues[2].toLongOrNull() ?: continue
            val rest = m.groupValues[3]
            val tags = wordTag.findAll(rest).toList()
            if (tags.isEmpty()) continue
            val words = StringBuilder(); val plain = StringBuilder()
            for (i in tags.indices) {
                val tag = tags[i]
                val from = tag.range.last + 1
                val to = if (i + 1 < tags.size) tags[i + 1].range.first else rest.length
                if (from > rest.length || to < from) continue
                val word = rest.substring(from, to).replace("\n", " ")
                val off = tag.groupValues[1].toLongOrNull() ?: 0L
                val wd = tag.groupValues[2].toLongOrNull() ?: 0L
                words.append('(').append(start + off).append(',').append(wd).append(",0)").append(word)
                plain.append(word)
            }
            if (plain.isBlank()) continue
            yrc.append('[').append(start).append(',').append(dur).append(']').append(words).append('\n')
            lrc.append(stamp(start)).append(plain).append('\n')
            count++
        }
        return if (count > 0) yrc.toString() to lrc.toString() else null
    }
}

internal object Library {
    fun search(source: String, query: String): List<Match> {
        val q = encoded(query.trim().take(150))
        if (q.isEmpty()) return emptyList()
        fun get(url: String) = String(web(url), Charsets.UTF_8)
        return when (source) {
            "网易云" -> JSONObject(get("https://music.163.com/api/v1/search/get?s=$q&type=1&limit=12&offset=0"))
                .getJSONObject("result").optJSONArray("songs")?.items().orEmpty().map {
                    Match(source, it.txt("id"), it.txt("name"), NeteaseClient.readArtists(it), it.optLong("duration", it.optLong("dt")))
                }
            "酷狗" -> JSONObject(get("https://krcs.kugou.com/search?ver=1&man=yes&client=pc&keyword=$q&duration=0"))
                .optJSONArray("candidates")?.items().orEmpty().map {
                    Match(source, it.txt("id"), it.txt("song"), it.txt("singer"), it.optLong("duration"), it.txt("accesskey"))
                }
            "酷我" -> JSONObject(get("https://search.kuwo.cn/r.s?all=$q&ft=music&rn=12&pn=0&client=kt&encoding=utf8&rformat=json"))
                .optJSONArray("abslist")?.items().orEmpty().map {
                    Match(source, it.txt("MUSICRID").removePrefix("MUSIC_"), it.txt("NAME"), it.txt("ARTIST"), it.optLong("DURATION") * 1000L)
                }
            "LRCLIB" -> JSONArray(get("https://lrclib.net/api/search?q=$q")).items().filter { it.txt("syncedLyrics").isNotBlank() }.map {
                Match(source, it.txt("id"), it.txt("trackName"), it.txt("artistName"), (it.optDouble("duration", 0.0) * 1000).toLong(), lyric = it.txt("syncedLyrics"))
            }
            else -> emptyList()
        }.filter { it.id.toLongOrNull() != null && it.title.isNotBlank() }.take(12)
    }

    fun download(hit: Match): NeteaseClient.Result? {
        if (hit.source == "网易云") return NeteaseClient.fetchById(hit.id.toLong())
        if (hit.source == "酷狗") runCatching { kugouKrc(hit) }.getOrNull()?.let { return it }
        val text = when (hit.source) {
            "酷狗" -> {
                val obj = JSONObject(String(web("https://krcs.kugou.com/download?ver=1&client=pc&fmt=lrc&charset=utf8&id=${hit.id}&accesskey=${encoded(hit.access)}")))
                String(Base64.decode(obj.getString("content"), Base64.DEFAULT), Charsets.UTF_8)
            }
            "酷我" -> {
                val obj = JSONObject(String(web("https://kuwo.cn/openapi/v1/www/lyric/getlyric?musicId=${hit.id}")))
                obj.optJSONObject("data")?.optJSONArray("lrclist")?.items().orEmpty().joinToString("\n") {
                    stamp((it.optDouble("time", 0.0) * 1000).toLong()) + it.txt("lineLyric")
                }
            }
            else -> hit.lyric
        }
        if (text.length !in 5..250000 || !Regex("\\[\\d+:\\d+").containsMatchIn(text)) return null
        return NeteaseClient.Result(text, null, null)
    }

    fun auto(source: String, title: String, artist: String, duration: Long): NeteaseClient.Result? {
        if (source == "网易云") return NeteaseClient.fetch(title, artist, duration)
        val hit = search(source, "$title $artist").map { it to NeteaseClient.score(title, artist, duration, it.title, it.artist, it.duration) }
            .filter { it.second >= 65 }.maxByOrNull { it.second } ?: return null
        return download(hit.first)
    }

    /** 酷狗 KRC 真逐字：下载加密内容并转成 YRC/LRC，失败时回退普通 LRC。 */
    private fun kugouKrc(hit: Match): NeteaseClient.Result? {
        val url = "https://krcs.kugou.com/download?ver=1&client=pc&fmt=krc&charset=utf8&id=${hit.id}&accesskey=${encoded(hit.access)}"
        val obj = JSONObject(String(web(url)))
        val content = obj.optString("content", "")
        if (content.length < 16) return null
        val bytes = Base64.decode(content, Base64.DEFAULT)
        val text = Krc.decode(bytes) ?: return null
        val parsed = Krc.parse(text) ?: return null
        if (parsed.first.isBlank() || parsed.second.isBlank()) return null
        return NeteaseClient.Result(parsed.second, parsed.first, null)
    }
}

internal fun NeteaseClient.Result.document(source: String) = JSONObject().put("source", source)
    .put("lrc", lrc.orEmpty()).put("yrc", yrc.orEmpty()).put("cover", coverUrl.orEmpty())
    .put("tlyric", tlyric.orEmpty()).put("romalrc", romalrc.orEmpty())
internal fun JSONObject.result(): NeteaseClient.Result? {
    val yrc = txt("yrc").ifBlank { null }
    val lrc = txt("lrc").ifBlank {
        if (yrc == null) return null
        // Previously imported YRC files may have no line-level fallback.
        Timing.render(SuperLyricBridge.linesFromYrc(yrc), "lrc")
    }
    return NeteaseClient.Result(lrc, yrc, txt("cover").ifBlank { null },
        txt("tlyric").ifBlank { null }, txt("romalrc").ifBlank { null })
}

internal object Timing {
    fun lines(doc: JSONObject, duration: Long, shift: Long = 0): List<Line> {
        val original = doc.txt("yrc").takeIf { it.isNotBlank() }?.let { SuperLyricBridge.linesFromYrc(it) }
        val base = original?.takeIf { it.isNotEmpty() } ?: FakeQrc.fromLrc(doc.txt("lrc"), duration).map { l ->
            Line(l.text, l.start, l.end, l.words.map { w -> Word(w.text, w.start, w.start + w.dur) }, null, null)
        }
        val raw = attachTag(attachTag(base, doc.txt("tlyric"), false), doc.txt("romalrc"), true)
        if (shift == 0L) return raw
        return raw.map { l ->
            val start = (l.start + shift).coerceAtLeast(0)
            Line(l.text, start, (l.end + shift).coerceAtLeast(start + 1), l.words?.map { w ->
                val a = (w.start + shift).coerceAtLeast(0)
                Word(w.text, a, (w.end + shift).coerceAtLeast(a + 1))
            }, l.translation, l.phonetic)
        }
    }

    /** 把翻译/音译 LRC 按行起点就近匹配到主歌词行（容差 ±1.2s）。 */
    private fun attachTag(lines: List<Line>, tagged: String?, phonetic: Boolean): List<Line> {
        if (tagged.isNullOrBlank() || lines.isEmpty()) return lines
        val tags = FakeQrc.timedText(tagged)
        if (tags.isEmpty()) return lines
        // Match from the subtitle side so a fast preceding line cannot take an exact match.
        val ordered = lines.sortedBy { it.start }
        val distance = LongArray(ordered.size) { 1201L }
        val labels = arrayOfNulls<String>(ordered.size)
        var i = 0
        for (tag in tags) {
            while (i < ordered.lastIndex && kotlin.math.abs(ordered[i+1].start-tag.start) <=
                kotlin.math.abs(ordered[i].start-tag.start)) i++
            val delta = kotlin.math.abs(ordered[i].start-tag.start)
            if (delta in 0 until distance[i]) {
                distance[i] = delta
                labels[i] = tag.text.trim().take(200)
            }
        }
        return ordered.mapIndexed { index, l ->
            val tag = labels[index] ?: return@mapIndexed l
            val existing = if (phonetic) l.phonetic else l.translation
            if (!existing.isNullOrBlank()) l
            else if (phonetic) Line(l.text, l.start, l.end, l.words, l.translation, tag)
            else Line(l.text, l.start, l.end, l.words, tag, l.phonetic)
        }
    }

    fun shiftText(text: String?, shift: Long): String? {
        if (text.isNullOrBlank() || shift == 0L) return text
        val lines = FakeQrc.timedText(text)
        if (lines.isEmpty()) return text
        return buildString {
            lines.forEach { append(stamp((it.start + shift).coerceAtLeast(0))).append(it.text).append('\n') }
        }
    }
    fun render(lines: List<Line>, type: String): String = buildString {
        for (line in lines) {
            val text = line.text.orEmpty().replace('\n', ' ')
            val span = (line.end - line.start).coerceAtLeast(1)
            if (type == "lrc") append(stamp(line.start)).append(text) else {
                append("[${line.start},$span]")
                val words = line.words?.takeIf { it.isNotEmpty() } ?: listOf(Word(text, line.start, line.end))
                for (w in words) {
                    val len = (w.end - w.start).coerceAtLeast(1)
                    if (type == "yrc") append("(${w.start},$len,0)").append(w.text)
                    else append(w.text).append("(${w.start},$len)")
                }
            }
            append('\n')
        }
    }
    fun fromNative(lines: List<Line>) = JSONObject().put("lrc", render(lines, "lrc"))
        .put("yrc", if (lines.any { !it.words.isNullOrEmpty() }) render(lines, "yrc") else "").put("source", "QQ音乐")
}
