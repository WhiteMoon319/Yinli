package io.github.whitemoon319.yinli

import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Validates a resolved extension media URL and fills size/format/mime.
 *
 * No Android Context or Keystore is used, so the settings app can probe URLs too.
 * Only the first few KiB are fetched; the body is never cached here.
 */
internal object ExtProbe {
    /** A complete track is never this small; prompt tones never use this path. */
    const val MIN_SIZE = 64L * 1024
    const val MAX_SIZE = 512L * 1024 * 1024
    /** A server that ignores Range sends the whole file for every block. Refuse big ones. */
    const val MAX_UNRANGED = 8L * 1024 * 1024
    const val MAX_URL = 4096
    private const val MAX_HEADERS = 24
    private const val MAX_HEADER_BYTES = 8192
    private const val MAX_HEADER_VALUE = 4096
    private const val PROBE_BYTES = 2048
    private const val MAX_PREFIX = 4096
    private const val DEFAULT_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val SUPPORTED = setOf("mp3", "flac", "m4a")
    private val DOCUMENT_TYPES = setOf(
        "text/html", "application/xhtml+xml", "application/json", "text/xml", "application/xml",
    )
    // Headers that would change the meaning of our Range request or the connection itself.
    private val FORBIDDEN = setOf(
        "host", "content-length", "connection", "upgrade", "transfer-encoding", "expect", "te", "trailer",
        "proxy-authorization", "proxy-connection", "keep-alive", "range", "accept-encoding",
    )
    private val HEADER_NAME = Regex("[A-Za-z0-9!#$%&'*+.^_`|~-]{1,64}")
    private val CONTENT_RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true).followSslRedirects(true)
            .cookieJar(CookieJar.NO_COOKIES)
            .retryOnConnectionFailure(true)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    fun validate(resolved: ExtResolved, timeoutMs: Int): ExtResolved? {
        val budget = timeoutMs.coerceIn(300, 15000)
        val url = httpUrl(resolved.url) ?: return reject("url")
        val deadline = System.nanoTime() + budget.toLong() * 1_000_000L
        val http = client.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(budget.toLong() + 1000L, TimeUnit.MILLISECONDS)
            .build()
        var ranged = false
        var total = -1L
        var mime = ""
        var prefix = ByteArray(0)
        try {
            http.newCall(request(url, resolved.headers, "bytes=0-${PROBE_BYTES - 1}")).execute().use { response ->
                val code = response.code
                if (code != 206 && code != 200) return reject("status=$code")
                mime = response.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
                if (mime in DOCUMENT_TYPES) return reject("mime=$mime")
                val payload = response.body ?: return reject("body")
                if (code == 206) {
                    val range = CONTENT_RANGE.matchEntire(response.header("Content-Range").orEmpty().trim())
                        ?: return reject("content-range")
                    if (range.groupValues[1].toLongOrNull() != 0L) return reject("range-start")
                    total = range.groupValues[3].toLongOrNull() ?: -1L
                    ranged = true
                } else {
                    total = payload.contentLength().takeIf { it >= 0L } ?: -1L
                }
                if (total >= 0L && total !in MIN_SIZE..MAX_SIZE) return reject("size")
                if (tooLargeForUnranged(total, ranged)) return reject("no-range")
                prefix = readPrefix(payload, MAX_PREFIX)
            }
            // Some CDNs answer `Content-Range: bytes 0-2047/*`; a one-byte request may reveal the size.
            if (total < 0L && System.nanoTime() < deadline - 1_200_000_000L) {
                val left = ((deadline - System.nanoTime()) / 1_000_000L).coerceIn(300L, budget + 1000L)
                http.newBuilder().callTimeout(left, TimeUnit.MILLISECONDS).build()
                    .newCall(request(url, resolved.headers, "bytes=0-0")).execute().use { response ->
                    if (response.code == 206) {
                        total = CONTENT_RANGE.matchEntire(response.header("Content-Range").orEmpty().trim())
                            ?.groupValues?.get(3)?.toLongOrNull() ?: -1L
                        ranged = true
                    } else if (response.code == 200) {
                        total = response.body?.contentLength()?.takeIf { it >= 0L } ?: -1L
                    }
                }
            }
            // A chunked 200 or a `Content-Range: .../*` response has no length;
            // HEAD is cheap and often knows it. The no-Range cap is applied
            // again below once the real size is known.
            if (total < 0L && System.nanoTime() < deadline - 800_000_000L) {
                val left = ((deadline - System.nanoTime()) / 1_000_000L).coerceIn(300L, budget + 1000L)
                val head = Request.Builder().url(url).head()
                for ((name, value) in safeHeaders(resolved.headers)) head.addHeader(name, value)
                http.newBuilder().callTimeout(left, TimeUnit.MILLISECONDS).build()
                    .newCall(head.build()).execute().use { response ->
                    total = response.body?.contentLength()?.takeIf { it >= 0L }
                        ?: response.header("Content-Length")?.toLongOrNull() ?: -1L
                }
            }
        } catch (e: IOException) {
            return reject("io=${e.javaClass.simpleName}")
        } catch (e: RuntimeException) {
            return reject("runtime=${e.javaClass.simpleName}")
        }
        if (total !in MIN_SIZE..MAX_SIZE) return reject("size")
        // A chunked 200 may only reveal its size through HEAD. Apply the
        // no-Range cap again after that fallback so a large non-Range server
        // cannot bypass the limit from the first response.
        if (tooLargeForUnranged(total, ranged)) return reject("no-range")
        if (prefix.isEmpty()) return reject("empty")
        val sniffed = sniffFormat(prefix, prefix.size)
        if (sniffed == null && looksLikeDocument(prefix)) return reject("document")
        val format = sniffed ?: extensionFormat(url) ?: mimeFormat(mime) ?: return reject("format")
        if (format !in SUPPORTED) return reject("format=$format")
        GlassLog.i("ext probe ok format=$format size=$total ranged=$ranged")
        return resolved.copy(format = format, size = total, mime = mime)
    }

    /** Probes only when the catalog did not already fill a usable size/format. */
    internal fun ensure(resolved: ExtResolved, timeoutMs: Int): ExtResolved? =
        if (resolved.size > 0L && resolved.format.lowercase(Locale.ROOT) in SUPPORTED) resolved
        else validate(resolved, timeoutMs)

    // ---- shared helpers for ExtTicket / ExtDownload ----

    /** http/https only, no userinfo, no fragment, bounded length, no control characters. */
    internal fun httpUrl(raw: String): HttpUrl? {
        if (raw.length !in 1..MAX_URL) return null
        if (raw.any { it.code < 0x20 || it.code == 0x7f }) return null
        val url = raw.toHttpUrlOrNull() ?: return null
        if (url.scheme != "http" && url.scheme != "https") return null
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) return null
        if (url.fragment != null) return null
        return url
    }

    /** Sanitised, bounded request headers with a sane default User-Agent. */
    internal fun safeHeaders(raw: Map<String, String>): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>(minOf(raw.size + 1, MAX_HEADERS + 1))
        var bytes = 0
        var agent = false
        for ((key, value) in raw) {
            if (out.size >= MAX_HEADERS) break
            val name = key.trim()
            if (!HEADER_NAME.matches(name) || name.lowercase(Locale.ROOT) in FORBIDDEN) continue
            if (value.length > MAX_HEADER_VALUE || value.any { it == '\r' || it == '\n' || it == '\u0000' }) continue
            val text = value.trim()
            if (name.equals("user-agent", true)) {
                if (text.isEmpty()) continue
                agent = true
            }
            bytes += name.length + text.length + 4
            if (bytes > MAX_HEADER_BYTES) break
            out += name to text
        }
        if (!agent) out.add(0, "User-Agent" to DEFAULT_UA)
        return out
    }

    /** Magic-number format detection. Returns null when the prefix is not a known audio container. */
    internal fun sniffFormat(bytes: ByteArray, length: Int): String? {
        fun at(i: Int) = if (i < length) bytes[i].toInt() and 0xff else -1
        if (at(0) == 'I'.code && at(1) == 'D'.code && at(2) == '3'.code) return "mp3"
        if (at(0) == 'f'.code && at(1) == 'L'.code && at(2) == 'a'.code && at(3) == 'C'.code) return "flac"
        if (at(4) == 'f'.code && at(5) == 't'.code && at(6) == 'y'.code && at(7) == 'p'.code) return "m4a"
        if (at(0) == 'O'.code && at(1) == 'g'.code && at(2) == 'g'.code && at(3) == 'S'.code) return "ogg"
        if (at(0) == 'R'.code && at(1) == 'I'.code && at(2) == 'F'.code && at(3) == 'F'.code) return "wav"
        if (at(0) == 0xff) {
            val second = at(1)
            // MPEG audio frame sync is 11 bits; ADTS uses the same prefix with layer bits 00.
            if (second >= 0 && (second and 0xe0) == 0xe0) return if ((second and 0x06) == 0) "aac" else "mp3"
        }
        return null
    }

    internal fun mimeFormat(mime: String): String? = when (mime) {
        "audio/mpeg", "audio/mp3" -> "mp3"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
        else -> null
    }

    /** A non-Range response larger than [MAX_UNRANGED] is unsafe for block reads. */
    internal fun tooLargeForUnranged(total: Long, ranged: Boolean): Boolean =
        !ranged && total > MAX_UNRANGED

    private fun extensionFormat(url: HttpUrl): String? {
        val name = url.pathSegments.lastOrNull() ?: return null
        return when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "mp3" -> "mp3"
            "flac" -> "flac"
            "m4a" -> "m4a"
            else -> null
        }
    }

    private fun looksLikeDocument(bytes: ByteArray): Boolean {
        val head = String(bytes, 0, minOf(bytes.size, 64), Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
        return head.startsWith("<html") || head.startsWith("<!doctype") || head.startsWith("<?xml") ||
            head.startsWith("{") || head.startsWith("[")
    }

    private fun request(url: HttpUrl, headers: Map<String, String>, range: String?): Request {
        val builder = Request.Builder().url(url).header("Accept-Encoding", "identity")
        for ((name, value) in safeHeaders(headers)) builder.addHeader(name, value)
        if (range != null) builder.addHeader("Range", range)
        return builder.build()
    }

    private fun readPrefix(payload: ResponseBody, limit: Int): ByteArray {
        val source = payload.source()
        val buffer = ByteArray(limit)
        var read = 0
        while (read < limit) {
            val n = source.read(buffer, read, limit - read)
            if (n < 0) break
            read += n
        }
        return if (read == limit) buffer else buffer.copyOf(read)
    }

    private fun reject(reason: String): ExtResolved? {
        GlassLog.w("ext probe reject $reason")
        return null
    }
}
