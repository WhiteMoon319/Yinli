package io.github.whitemoon319.yinli

import android.content.Context
import android.os.Looper
import android.os.StatFs
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Downloads a resolved extension ticket into a private cache file.
 *
 * QQ's native decoder is only given its own FileDataSource for that file. A custom
 * IDataSource proxy works in pure Java, but the ARM translation layer on x86_64
 * emulators crashes when its native decoder calls readAt on a dynamic proxy. File
 * based replacement avoids callbacks from native code into module bytecode
 * entirely and keeps streaming/decoding on QQ's normal local-file path.
 *
 * Every attempt writes a fresh file in `cacheDir/yinli-override/`. The caller
 * commits the state pointer only after activation is confirmed, so a cancelled or
 * failed switch can discard its own file without touching the previous attempt.
 */
internal object ExtDownload {
    sealed class Result {
        data class Ready(val file: File) : Result()
        data class Failed(val message: String) : Result()
        data object Cancelled : Result()
    }

    private const val MAX_BYTES = 128L * 1024 * 1024
    private const val MIN_FREE_BYTES = 16L * 1024 * 1024
    private const val CONNECT_MS = 5000L
    private const val READ_MS = 15000L
    private const val CALL_MS = 180_000L
    private const val COPY_BUFFER = 64 * 1024
    private val DOCUMENT_TYPES = setOf(
        "text/html", "application/xhtml+xml", "application/json", "text/xml", "application/xml",
    )
    private val CONTENT_RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+|\\*)")

    private class Stale : IOException("ext media stale")
    private class Cancelled : IOException("ext media cancelled")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true).followSslRedirects(true)
            .cookieJar(CookieJar.NO_COOKIES)
            .retryOnConnectionFailure(true)
            .connectTimeout(CONNECT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(READ_MS, TimeUnit.MILLISECONDS)
            .callTimeout(CALL_MS, TimeUnit.MILLISECONDS)
            .build()
    }
    private val watchdog = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "YinliExtDownloadWatch").apply { isDaemon = true }
    }

    /**
     * Downloads the audio described by [marker]. A failure or cancellation only
     * removes this attempt's temporary/final file; existing playback is untouched.
     */
    fun download(ctx: Context, marker: File, valid: () -> Boolean): Result {
        if (!valid()) return Result.Cancelled
        val initial = ExtTicket.info(ctx, marker) ?: run {
            GlassLog.w("ext media ticket unavailable")
            return Result.Failed("播放票据已失效，请重试")
        }
        val ext = initial.format.lowercase(Locale.ROOT)
        if (ext !in ExtOverrideRules.FORMATS) {
            GlassLog.w("ext media unsupported type=$ext")
            return Result.Failed("不支持的音源格式")
        }
        if (initial.size <= 0L) return Result.Failed("音源文件大小无效")
        if (initial.size > MAX_BYTES) {
            GlassLog.w("ext media too large type=$ext size=${initial.size}")
            return Result.Failed("音源文件超过 128 MiB，无法换源")
        }
        check(Looper.myLooper() != Looper.getMainLooper())
        val dir = ExtOverrideRules.mediaDir(ctx.cacheDir)
        if (!dir.isDirectory && !dir.mkdirs()) {
            GlassLog.w("ext media directory unavailable")
            return Result.Failed("无法创建媒体缓存目录")
        }
        val free = runCatching { StatFs(dir.absolutePath).availableBytes }.getOrNull()
        if (free != null && free < initial.size + MIN_FREE_BYTES) {
            GlassLog.w("ext media low space free=$free need=${initial.size + MIN_FREE_BYTES}")
            return Result.Failed("设备存储空间不足，无法下载音源音频")
        }
        val target = ExtOverrideRules.newMediaFile(ctx.cacheDir, ext)
        val part = ExtOverrideRules.partFile(target)
        var info = initial
        var refreshed = false
        try {
            while (true) {
                part.delete()
                try {
                    fetch(info, part, valid)
                    break
                } catch (e: Stale) {
                    if (!valid()) throw Cancelled()
                    if (refreshed) throw e
                    val renewed = ExtTicket.refresh(ctx, marker, info.candidate, info.quality)
                        ?: run {
                            // Another in-flight attempt may have refreshed the shared ticket
                            // first; adopt its newer URL instead of failing on a stale cache.
                            val now = ExtTicket.info(ctx, marker)
                            if (now != null && now.url != info.url &&
                                now.size == initial.size && now.format.equals(initial.format, true)
                            ) {
                                GlassLog.i("ext media refresh adopted")
                                now
                            } else null
                        }
                        ?: throw IOException("ext media refresh failed")
                    if (renewed.size != initial.size || !renewed.format.equals(initial.format, true)) {
                        throw IOException("ext media changed")
                    }
                    info = renewed
                    refreshed = true
                    GlassLog.i("ext media refresh retry")
                }
            }
            if (!valid()) throw Cancelled()
            if (part.length() != initial.size) throw IOException("ext media length")
            moveAtomically(part, target)
            GlassLog.i("ext media ready type=$ext bytes=${target.length()}")
            return Result.Ready(target)
        } catch (e: Cancelled) {
            discard(ctx, target)
            return Result.Cancelled
        } catch (e: Stale) {
            discard(ctx, target)
            GlassLog.w("ext media expired")
            return Result.Failed("音源地址已过期，请重新选择")
        } catch (e: InterruptedIOException) {
            discard(ctx, target)
            GlassLog.w("ext media timeout")
            return Result.Failed("下载超时，请检查网络后重试")
        } catch (e: Throwable) {
            discard(ctx, target)
            GlassLog.w("ext media download ${e.javaClass.simpleName}")
            return Result.Failed("无法下载音源音频，请检查网络后重试")
        }
    }

    private fun moveAtomically(part: File, target: File) {
        try {
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(part.toPath(), target.toPath())
        }
    }

    private fun fetch(info: ExtTicket.Info, dest: File, valid: () -> Boolean) {
        val url = ExtProbe.httpUrl(info.url) ?: throw IOException("ext media url")
        val request = Request.Builder().url(url)
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=0-${info.size - 1}")
        for ((name, value) in ExtProbe.safeHeaders(info.headers)) request.addHeader(name, value)
        val call = client.newCall(request.build())
        val watcher = watchdog.scheduleWithFixedDelay(
            { if (!valid()) runCatching { call.cancel() } },
            150L, 150L, TimeUnit.MILLISECONDS,
        )
        try {
            call.execute().use { response ->
                val code = response.code
                if (code == 403 || code == 410) throw Stale()
                if (code != 206 && code != 200) throw IOException("ext media status=$code")
                val type = response.header("Content-Type").orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
                if (type in DOCUMENT_TYPES) throw IOException("ext media content type")
                val body = response.body ?: throw IOException("ext media body")
                if (code == 206) {
                    val span = CONTENT_RANGE.matchEntire(response.header("Content-Range").orEmpty().trim())
                        ?: throw IOException("ext media content-range")
                    if (span.groupValues[1].toLongOrNull() != 0L || span.groupValues[2].toLongOrNull() != info.size - 1) {
                        throw IOException("ext media range mismatch")
                    }
                    val total = span.groupValues[3].toLongOrNull()
                    if (total != null && total != info.size) throw IOException("ext media size")
                } else {
                    val length = body.contentLength()
                    if (length >= 0L && length != info.size) throw IOException("ext media length")
                }
                val source = body.source()
                FileOutputStream(dest).use { out ->
                    val buffer = ByteArray(COPY_BUFFER)
                    var total = 0L
                    var first = true
                    while (true) {
                        if (!valid()) throw Cancelled()
                        val n = source.read(buffer, 0, buffer.size)
                        if (n < 0) break
                        if (n == 0) continue
                        if (first) {
                            first = false
                            // An HTML/JSON error page served with 200 must not be mistaken for audio.
                            val head = String(buffer, 0, minOf(64, n), Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
                            if (head.startsWith("<html") || head.startsWith("<!doctype") || head.startsWith("<?xml") ||
                                head.startsWith("{") || head.startsWith("[")
                            ) throw IOException("ext media document")
                        }
                        if (total + n > info.size) throw IOException("ext media oversized")
                        out.write(buffer, 0, n)
                        total += n
                    }
                    out.flush()
                    if (total != info.size) throw IOException("ext media short")
                }
            }
        } catch (e: IOException) {
            if (!valid()) throw Cancelled()
            throw e
        } finally {
            watcher.cancel(false)
        }
    }

    /** Removes all override media and legacy 2.6.10 files. Used only when no attempt is active. */
    fun cleanupAll(ctx: Context) {
        val dir = ExtOverrideRules.mediaDir(ctx.cacheDir)
        val files = runCatching { dir.listFiles() }.getOrNull()
        if (files != null) {
            for (file in files) {
                if (!file.isFile) continue
                runCatching { file.delete() }
            }
        }
        // Clean files left by 2.6.10 and earlier cache layouts.
        for (ext in ExtOverrideRules.FORMATS + "part") {
            runCatching { File(ctx.cacheDir, ExtOverrideRules.LEGACY_MEDIA_PREFIX + ext).delete() }
        }
        runCatching { if (dir.isDirectory && dir.listFiles().isNullOrEmpty()) dir.delete() }
    }

    /** Deletes one staged/downloaded file after a cancelled or failed activation. */
    fun discard(ctx: Context, media: File?) {
        if (media == null) return
        val dir = runCatching { ExtOverrideRules.mediaDir(ctx.cacheDir).canonicalFile }.getOrNull() ?: return
        val file = runCatching { media.canonicalFile }.getOrNull() ?: return
        if (file.parentFile != dir) return
        runCatching { file.delete() }
        runCatching { ExtOverrideRules.partFile(file).delete() }
        runCatching { ExtOverrideRules.ackFile(dir, file.name).delete() }
    }
}
