package io.github.whitemoon319.yinli

import android.content.Context
import android.os.SystemClock
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Range-backed InputStream session for QQ's official InputStreamDataSource (`upstream.p`).
 *
 * The native decoder reads the official QQ `p` object; `p` in turn calls this InputStream
 * through normal Java dispatch. No dynamic proxy is on the native callback path, while
 * playback remains online and seekable (blocks are fetched on demand and cached in memory).
 */
internal class ExtRemoteSession(private val ctx: Context, private val marker: File) {
    private class Stale : IOException("ext remote stale")
    private class Closed : IOException("ext remote closed")

    private val initial: ExtTicket.Info = ExtTicket.info(ctx, marker)
        ?: throw IOException("ext remote ticket unavailable")
    private val format = initial.format.lowercase(Locale.ROOT)
    val size: Long = initial.size
    private var info: ExtTicket.Info = initial
    private var preflightDeadline = Long.MAX_VALUE
    private val blocks: CloudStream.Blocks

    init {
        require(size > 0L && format in ExtOverrideRules.FORMATS) { "ext remote ticket invalid" }
        blocks = CloudStream.Blocks(size) { offset, count -> fetch(offset, count) }
    }

    fun open(): InputStream = RemoteStream()

    /**
     * Reads the complete first 64 KiB window and keeps it in the block cache.
     * Called before handing a factory to the host so a failed first range
     * cannot be acknowledged as a successful override.
     */
    fun preflight(deadlineMs: Long = Long.MAX_VALUE) {
        preflightDeadline = deadlineMs
        val stream = open()
        try {
            val want = minOf(PREFLIGHT_BYTES, size).toInt()
            require(want > 0) { "ext remote empty" }
            val data = ByteArray(want)
            var read = 0
            while (read < want) {
                val n = stream.read(data, read, want - read)
                if (n <= 0) break
                read += n
            }
            if (read != want) throw IOException("ext remote preflight short")
        } finally {
            preflightDeadline = Long.MAX_VALUE
            stream.close()
        }
    }

    private fun fetch(offset: Long, count: Int): ByteArray {
        val snapshot = info
        return try {
            range(snapshot, offset, count)
        } catch (e: Stale) {
            // A pending hook cannot wait for a second resolve. The download fallback
            // can refresh stale tickets off the player thread. Normal reads still retry.
            if (preflightDeadline != Long.MAX_VALUE) throw e
            val renewed = ExtTicket.refresh(ctx, marker, snapshot.candidate, snapshot.quality)
                ?: run {
                    val now = ExtTicket.info(ctx, marker)
                    if (now != null && now.url != snapshot.url &&
                        now.size == size && now.format.equals(initial.format, true)
                    ) {
                        GlassLog.i("ext remote refresh adopted")
                        now
                    } else null
                }
                ?: throw IOException("ext remote refresh failed")
            if (renewed.size != size || !renewed.format.equals(initial.format, true)) {
                throw IOException("ext remote changed")
            }
            info = renewed
            GlassLog.i("ext remote refresh retry")
            range(renewed, offset, count)
        }
    }

    private fun range(info: ExtTicket.Info, start: Long, count: Int): ByteArray {
        require(start >= 0L && count in 1..MAX_RANGE && start + count <= info.size)
        val url = ExtProbe.httpUrl(info.url) ?: throw IOException("ext remote url")
        val end = start + count - 1
        val request = Request.Builder().url(url)
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=$start-$end")
        for ((name, value) in ExtProbe.safeHeaders(info.headers)) request.addHeader(name, value)
        val call = client.newCall(request.build())
        if (preflightDeadline != Long.MAX_VALUE) {
            val remaining = preflightDeadline - SystemClock.elapsedRealtime()
            if (remaining <= 0L) throw IOException("ext preflight expired")
            call.timeout().timeout(remaining, TimeUnit.MILLISECONDS)
        }
        call.execute().use { response ->
            val code = response.code
            if (code == 403 || code == 410) throw Stale()
            if (code != 206 && code != 200) throw IOException("ext remote status=$code")
            val type = response.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
            if (type in DOCUMENT_TYPES) throw IOException("ext remote content type")
            val body = response.body ?: throw IOException("ext remote body")
            if (code == 206) {
                val span = CONTENT_RANGE.matchEntire(response.header("Content-Range").orEmpty().trim())
                    ?: throw IOException("ext remote content-range")
                if (span.groupValues[1].toLongOrNull() != start || span.groupValues[2].toLongOrNull() != end) {
                    throw IOException("ext remote range mismatch")
                }
                val total = span.groupValues[3].toLongOrNull()
                if (total != null && total != info.size) throw IOException("ext remote size")
            } else {
                val length = body.contentLength()
                if (length >= 0L && length != info.size) throw IOException("ext remote length")
                if (start > MAX_SKIP) throw IOException("ext remote skip")
            }
            val source = body.source()
            if (code == 200 && start > 0L) source.skip(start)
            val data = ByteArray(count)
            var read = 0
            while (read < count) {
                val n = source.read(data, read, count - read)
                if (n < 0) break
                read += n
            }
            if (read != count) throw IOException("ext remote short")
            if (start == 0L) {
                val head = String(data, 0, minOf(64, data.size), Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
                if (head.startsWith("<html") || head.startsWith("<!doctype") || head.startsWith("<?xml") ||
                    head.startsWith("{") || head.startsWith("[")
                ) throw IOException("ext remote document")
            }
            return data
        }
    }

    private inner class RemoteStream : InputStream() {
        private var pos = 0L
        private var closed = false

        override fun read(): Int {
            val one = ByteArray(1)
            val n = read(one, 0, 1)
            return if (n <= 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (closed) throw Closed()
            if (off < 0 || len < 0 || off > b.size - len) throw IndexOutOfBoundsException()
            if (len == 0) return 0
            if (pos >= size) return -1
            var total = 0
            while (total < len && pos < size) {
                val n = blocks.read(pos, b, off + total, len - total)
                if (n <= 0) break
                pos += n
                total += n
            }
            return if (total > 0) total else -1
        }

        override fun skip(n: Long): Long {
            if (closed) throw Closed()
            if (n <= 0L) return 0L
            pos = if (n > Long.MAX_VALUE - pos) Long.MAX_VALUE else pos + n
            return n
        }

        override fun available(): Int {
            if (closed) return 0
            return (size - pos).coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }

        override fun close() {
            closed = true
        }

        override fun markSupported(): Boolean = false
    }

    private companion object {
        private const val PREFLIGHT_BYTES = 64L * 1024
        private const val MAX_RANGE = 262144
        private const val MAX_SKIP = 16L * 1024 * 1024
        private val DOCUMENT_TYPES = setOf(
            "text/html", "application/xhtml+xml", "application/json", "text/xml", "application/xml",
        )
        private val CONTENT_RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)")

        val client: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .followRedirects(true).followSslRedirects(true)
                .cookieJar(CookieJar.NO_COOKIES)
                .retryOnConnectionFailure(true)
                .connectTimeout(5000L, TimeUnit.MILLISECONDS)
                .readTimeout(15000L, TimeUnit.MILLISECONDS)
                .callTimeout(30000L, TimeUnit.MILLISECONDS)
                .build()
        }
    }
}
