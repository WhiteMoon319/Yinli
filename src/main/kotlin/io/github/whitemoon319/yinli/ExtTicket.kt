package io.github.whitemoon319.yinli

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypted ticket for an extension source.
 *
 * The ticket only carries a short-lived media URL plus the metadata needed to refresh it.
 * [ExtDownload] reads the real audio from it; the ticket file itself is not audio and is
 * no longer handed to QQ's player as a data source.
 * Layout (AES-GCM, AAD = file name) matches CloudSession: 12-byte IV + padded JSON + 16-byte tag,
 * padded to exactly 24 KiB so QQ's local-file gate (>20 KiB) accepts it.
 *
 * The Keystore alias is independent from the NetEase session: extension playback never needs
 * a NetEase login, and logging out of NetEase must not invalidate extension tickets.
 */
internal object ExtTicket {
    private const val ALIAS = "io.github.whitemoon319.yinli.ext.1"
    private const val PREFIX = "ext-stream-"
    private const val VERSION = 1
    private const val LIFETIME = 10 * 60 * 1000L
    private const val MIN_LEFT = 30_000L
    private const val TICKET_SIZE = CloudSession.TICKET_SIZE
    private const val MAX_PLAIN = TICKET_SIZE - 12 - 16
    private const val MAX_TITLE = 240
    private const val MAX_ALBUM = 160
    private const val MAX_RAW = 22_000
    private const val MAX_KEY = 512
    private const val MAX_HEADERS = 24
    private const val MAX_HEADER_VALUE = 4096
    private val NAME = Regex("ext-stream-[0-9a-f]{40}\\.(mp3|flac|m4a)")
    private val SUPPORTED = setOf("mp3", "flac", "m4a")

    /** Striped locks: prepare/refresh for one ticket name are serialised without blocking other songs. */
    private val locks = Array(16) { Any() }
    private fun lockFor(name: String): Any = locks[(name.hashCode() and 0x7fffffff) % locks.size]

    private val keyLock = Any()
    @Volatile private var handle: SecretKey? = null

    class Info(
        val file: File,
        val size: Long,
        val format: String,
        /** Candidate key (sourceId + key + quality), not the file name hash. */
        val key: String,
        val url: String,
        val headers: Map<String, String>,
        val until: Long,
        val candidate: ExtCandidate,
        val quality: ExtQuality,
    )

    private fun dir(ctx: Context): File = File(ctx.cacheDir, "yinli-library").canonicalFile

    /** True only for a canonical ext ticket inside `<cacheDir>/yinli-library`. */
    private fun owned(ctx: Context, file: File): Boolean {
        if (!NAME.matches(file.name)) return false
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return false
        if (canonical != file.absoluteFile) return false
        return canonical.parentFile == dir(ctx)
    }

    /** Strict marker lookup, same rules as CloudStream.marker. Accepts `file://` and directory aliases. */
    fun marker(ctx: Context, raw: String): File? = marker(ctx.cacheDir, raw)

    /** Same as [marker] but takes the cache directory, matching CloudStream.markerAny(cache, raw). */
    fun marker(cache: File, raw: String): File? {
        val f = File(raw.removePrefix("file://"))
        if (!f.isAbsolute || !NAME.matches(f.name)) return null
        val dir = File(cache, "yinli-library").canonicalFile
        if (f.parentFile?.canonicalFile != dir) return null
        val exact = File(dir, f.name)
        return exact.takeIf { it.canonicalFile == it && it.isFile }
    }

    private fun key(create: Boolean): SecretKey {
        if (!create) handle?.let { return it }
        synchronized(keyLock) {
            handle?.let { if (!create) return it }
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey)?.let { handle = it; return it }
            check(create) { "扩展音源密钥不可用" }
            return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
                init(
                    KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .build(),
                )
            }.generateKey().also { handle = it }
        }
    }

    private fun seal(name: String, json: JSONObject, secret: SecretKey): ByteArray {
        val raw = json.toString().toByteArray(Charsets.UTF_8)
        require(raw.size <= MAX_PLAIN) { "扩展音源票据过大" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        cipher.updateAAD(name.toByteArray(Charsets.UTF_8))
        // Same trick as CloudSession: whitespace padding lives inside the authenticated envelope.
        val plain = ByteArray(MAX_PLAIN) { 32 }.also { raw.copyInto(it) }
        val sealed = cipher.iv + cipher.doFinal(plain)
        require(cipher.iv.size == 12 && sealed.size == TICKET_SIZE)
        return sealed
    }

    private fun unseal(name: String, bytes: ByteArray, secret: SecretKey): JSONObject {
        require(bytes.size == TICKET_SIZE)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, bytes, 0, 12))
        cipher.updateAAD(name.toByteArray(Charsets.UTF_8))
        // JSONObject stops at the closing brace and ignores the trailing padding.
        return JSONObject(String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8))
    }

    private fun read(file: File): JSONObject {
        val bytes = file.readBytes()
        val current = key(false)
        return try {
            unseal(file.name, bytes, current)
        } catch (e: GeneralSecurityException) {
            handle = null
            unseal(file.name, bytes, key(false))
        }
    }

    private fun write(file: File, json: JSONObject) {
        file.store(seal(file.name, json, key(true)))
    }

    /** Decrypts and validates a ticket. Corrupt or stale-key tickets are deleted. */
    fun info(ctx: Context, file: File): Info? = if (owned(ctx, file)) info(file) else null

    /** Same as [info] without a Context: the file must be canonical and live in a `yinli-library` directory. */
    fun info(file: File): Info? {
        if (!NAME.matches(file.name)) return null
        val canonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        if (canonical != file.absoluteFile || canonical.parentFile?.name != "yinli-library") return null
        if (!file.isFile || file.length() != TICKET_SIZE.toLong()) return null
        val json = try {
            read(file)
        } catch (e: Throwable) {
            GlassLog.w("ext ticket unreadable ${e.javaClass.simpleName}")
            runCatching { if (file.isFile) file.delete() }
            return null
        }
        val parsed = runCatching { parse(file, json) }.getOrNull()
        if (parsed == null) {
            GlassLog.w("ext ticket invalid")
            runCatching { if (file.isFile) file.delete() }
        }
        return parsed
    }

    private fun parse(file: File, json: JSONObject): Info? {
        if (json.optInt("v") != VERSION) return null
        val sourceId = json.txt("sourceId")
        if (!validExtId(sourceId)) return null
        val kind = ExtKind.of(json.txt("kind")) ?: return null
        val key = json.txt("candidateKey")
        if (key.isEmpty() || key.length > MAX_KEY) return null
        val quality = ExtQuality.entries.firstOrNull { it.id == json.txt("quality") } ?: return null
        val format = json.txt("format").lowercase(Locale.ROOT)
        if (format !in SUPPORTED || format != file.extension) return null
        // Bind the name to the content so a ticket copied/renamed under another candidate is rejected.
        val expected = PREFIX + keyFor("ext-ticket:" + sourceId + ":" + key + ":" + quality.id) + "." + format
        if (file.name != expected) return null
        val size = json.optLong("size")
        if (size !in 1L..ExtProbe.MAX_SIZE) return null
        // Never truncate the opaque candidate: refresh must hand the adapter the exact same JSON.
        val raw = json.optString("raw", "{}")
        if (raw.length > MAX_RAW) return null
        val url = json.txt("url")
        if (ExtProbe.httpUrl(url) == null) return null
        val artists = buildList {
            val array = json.optJSONArray("artists")
            if (array != null) for (i in 0 until minOf(array.length(), 12)) {
                val name = array.optString(i).trim()
                if (name.isNotEmpty()) add(name.take(120))
            }
        }
        val qualitys = buildList {
            val array = json.optJSONArray("qualitys")
            if (array != null) for (i in 0 until minOf(array.length(), 12)) {
                val name = array.optString(i).trim()
                if (name.isNotEmpty()) add(name.take(40))
            }
        }
        val candidate = ExtCandidate(
            sourceId = sourceId,
            sourceName = json.txt("sourceName").take(80),
            kind = kind,
            key = key,
            title = json.txt("title").take(MAX_TITLE),
            artists = artists,
            album = json.txt("album").take(MAX_ALBUM),
            ms = json.optLong("ms").coerceAtLeast(0L),
            platform = json.txt("platform").take(16),
            raw = raw,
            qualitys = qualitys,
        )
        return Info(file, size, format, key, url, headers(json.optJSONObject("headers")), json.optLong("until"), candidate, quality)
    }

    private fun headers(json: JSONObject?): Map<String, String> {
        if (json == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        val names = json.keys()
        while (names.hasNext() && out.size < MAX_HEADERS) {
            val name = names.next()
            val value = json.optString(name).trim()
            if (name.length in 1..64 && value.length <= MAX_HEADER_VALUE && value.none { it == '\r' || it == '\n' || it == '\u0000' }) {
                out[name] = value
            }
        }
        return out
    }

    private fun headerJson(raw: Map<String, String>): JSONObject {
        val out = JSONObject()
        for ((name, value) in ExtProbe.safeHeaders(raw)) out.put(name, value)
        return out
    }

    private fun until(now: Long, expiresAt: Long): Long =
        minOf(now + LIFETIME, expiresAt.takeIf { it > 0L } ?: Long.MAX_VALUE)

    private fun stem(candidate: ExtCandidate, quality: ExtQuality) =
        PREFIX + keyFor("ext-ticket:" + candidate.sourceId + ":" + candidate.key + ":" + quality.id) + "."

    /** Reuses a complete, still-fresh ticket for the same source/candidate/quality. */
    fun reuseInfo(ctx: Context, candidate: ExtCandidate, quality: ExtQuality): Info? {
        if (!validExtId(candidate.sourceId) || candidate.key.isEmpty()) return null
        val dir = dir(ctx)
        if (!dir.isDirectory) return null
        val stem = stem(candidate, quality)
        val now = System.currentTimeMillis()
        for (ext in listOf("mp3", "flac", "m4a")) {
            val file = File(dir, stem + ext)
            if (!file.isFile || file.length() != TICKET_SIZE.toLong() || file.canonicalFile != file) continue
            val info = info(ctx, file) ?: continue
            if (info.candidate.sourceId != candidate.sourceId || info.candidate.key != candidate.key || info.quality != quality) continue
            val left = info.until - now
            if (left <= MIN_LEFT || left > LIFETIME) continue
            return info
        }
        return null
    }

    /** Writes a fresh ticket. [resolved] must already be validated by ExtProbe (size/format filled). */
    fun prepare(ctx: Context, candidate: ExtCandidate, resolved: ExtResolved, quality: ExtQuality): File {
        require(validExtId(candidate.sourceId) && candidate.key.isNotEmpty() && candidate.key.length <= MAX_KEY)
        require(candidate.raw.length <= MAX_RAW) { "扩展音源候选信息过大" }
        val format = resolved.format.lowercase(Locale.ROOT)
        require(format in SUPPORTED)
        require(resolved.size in 1L..ExtProbe.MAX_SIZE)
        require(ExtProbe.httpUrl(resolved.url) != null)
        val name = stem(candidate, quality) + format
        val dir = dir(ctx)
        require(dir.isDirectory || dir.mkdirs()) { "无法创建音源目录" }
        val file = File(dir, name)
        require(file.canonicalFile == file && file.parentFile == dir)
        synchronized(lockFor(name)) {
            val now = System.currentTimeMillis()
            val json = JSONObject()
                .put("v", VERSION)
                .put("sourceId", candidate.sourceId)
                .put("kind", candidate.kind.id)
                .put("sourceName", candidate.sourceName.take(80))
                .put("platform", candidate.platform.take(16))
                .put("candidateKey", candidate.key)
                .put("raw", candidate.raw)
                .put("title", candidate.title.take(MAX_TITLE))
                .put("artists", JSONArray(candidate.artists.take(12).map { it.take(120) }))
                .put("album", candidate.album.take(MAX_ALBUM))
                .put("ms", candidate.ms.coerceAtLeast(0L))
                .put("qualitys", JSONArray(candidate.qualitys.take(12).map { it.take(40) }))
                .put("quality", quality.id)
                .put("url", resolved.url)
                .put("headers", headerJson(resolved.headers))
                .put("format", format)
                .put("size", resolved.size)
                .put("until", until(now, resolved.expiresAt))
            val plain = json.toString().toByteArray(Charsets.UTF_8).size
            require(plain <= MAX_PLAIN) { "扩展音源票据过大" }
            write(file, json)
            check(file.length() == TICKET_SIZE.toLong())
            GlassLog.i("ext ticket ready type=$format bytes=$TICKET_SIZE")
            return file
        }
    }

    /**
     * Re-resolves an expired or rejected URL and rewrites the same ticket in place.
     * Returns null when the source cannot produce the same audio (size/format changed),
     * so callers keep a consistent block layout and simply fail this playback.
     */
    fun refresh(ctx: Context, file: File, candidate: ExtCandidate, quality: ExtQuality, timeoutMs: Int = 8000): Info? {
        if (!owned(ctx, file)) return null
        val lock = lockFor(file.name)
        synchronized(lock) {
            val old = info(ctx, file) ?: return null
            val ready = runCatching { ExtCatalog.enabled() }.getOrDefault(false)
            if (!ready) return null
            val raw = runCatching {
                ExtCatalog.resolve(candidate, quality, timeoutMs) { !Yinli.stopped && file.isFile }
            }.getOrNull() ?: return null
            // The catalog normally probes; cover an unprobed URL without re-probing a validated one.
            val resolved = ExtProbe.ensure(raw, 6000) ?: return null
            if (resolved.size <= 0L || resolved.size != old.size) return null
            if (!resolved.format.equals(old.format, ignoreCase = true)) return null
            if (ExtProbe.httpUrl(resolved.url) == null) return null
            // The catalog's short resolve cache can hand back the very URL that just got 403/410.
            if (resolved.url == old.url) return null
            if (!file.isFile || !owned(ctx, file)) return null
            val json = runCatching { read(file) }.getOrNull() ?: return null
            val now = System.currentTimeMillis()
            json.put("url", resolved.url).put("headers", headerJson(resolved.headers))
                .put("until", until(now, resolved.expiresAt))
            runCatching { write(file, json) }.getOrNull() ?: return null
            if (file.length() != TICKET_SIZE.toLong()) return null
            GlassLog.i("ext ticket refreshed type=${old.format}")
            return info(ctx, file)
        }
    }
}
