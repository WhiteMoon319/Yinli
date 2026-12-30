package io.github.whitemoon319.yinli

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Extension music sources (LX Music scripts and MusicFree plugins).
 *
 * This subsystem is additive: it never changes the built-in NetEase catalogue.
 * Only metadata crosses process boundaries; scripts and playback tickets stay
 * inside the private directories of the process that uses them.
 */
internal enum class ExtKind(val id: String, val label: String) {
    LX("lx", "LX Music"),
    MUSICFREE("mf", "MusicFree");

    companion object {
        fun of(raw: String?): ExtKind? = entries.firstOrNull { it.id == raw }
    }
}

/** Metadata reported by a source when it is inspected or initialized. */
internal data class ExtMeta(
    val name: String,
    val version: String = "",
    val author: String = "",
    val description: String = "",
    val homepage: String = "",
    val platforms: List<String> = emptyList(),
    val qualities: List<String> = emptyList(),
    val actions: List<String> = emptyList(),
    val userVariables: String = "[]",
)

/** One installed source. Array order in the preferences is the priority order. */
internal data class ExtSource(
    val id: String,
    val name: String,
    val kind: ExtKind,
    val version: String = "",
    val author: String = "",
    val description: String = "",
    val homepage: String = "",
    val enabled: Boolean = true,
    val fileName: String = "$id.js",
    val size: Int = 0,
    val updatedAt: Long = 0L,
    val installedAt: Long = 0L,
    val platforms: List<String> = emptyList(),
    val qualities: List<String> = emptyList(),
    val actions: List<String> = emptyList(),
    val userVariables: String = "[]",
    /** Original script URL for update checks (empty for pasted/local scripts). */
    val url: String = "",
    /** Subscription manifest URL when this source was imported from a subscription. */
    val subscription: String = "",
    /** Last time this source was checked for an update (epoch millis, 0 = never). */
    val checkedAt: Long = 0L,
    /** Last initialization failure. Never a stack trace or script content. */
    val error: String = "",
) {
    val supportsSearch: Boolean
        get() = if (kind == ExtKind.LX) platforms.isNotEmpty() else "search" in actions
    val supportsPlay: Boolean
        get() = if (kind == ExtKind.LX) platforms.isNotEmpty() else "musicUrl" in actions || actions.isEmpty()
}

internal fun ExtSource.toJson(): JSONObject = JSONObject()
    .put("id", id).put("name", name).put("kind", kind.id).put("version", version)
    .put("author", author).put("description", description).put("homepage", homepage)
    .put("enabled", enabled).put("file", fileName).put("size", size)
    .put("updated", updatedAt).put("installed", installedAt)
    .put("platforms", JSONArray(platforms)).put("qualities", JSONArray(qualities))
    .put("actions", JSONArray(actions)).put("userVariables", userVariables)
    .put("url", url).put("subscription", subscription).put("checkedAt", checkedAt).put("error", error)

internal fun extSource(json: JSONObject?): ExtSource? {
    if (json == null) return null
    val id = json.txt("id")
    val name = json.txt("name")
    val kind = ExtKind.of(json.txt("kind")) ?: return null
    if (!validExtId(id) || name.isBlank()) return null
    fun list(key: String): List<String> {
        val array = json.optJSONArray(key) ?: return emptyList()
        return (0 until minOf(array.length(), 12)).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
    }
    return ExtSource(
        id = id, name = name.take(80), kind = kind, version = json.txt("version").take(40),
        author = json.txt("author").take(80), description = json.txt("description").take(400),
        homepage = json.txt("homepage").take(300), enabled = json.optBoolean("enabled", true),
        fileName = json.txt("file", "$id.js").takeIf { it == "$id.js" } ?: "$id.js",
        size = json.optInt("size"), updatedAt = json.optLong("updated"), installedAt = json.optLong("installed"),
        platforms = list("platforms"), qualities = list("qualities"), actions = list("actions"),
        userVariables = json.optString("userVariables", "[]").take(8192),
        url = safeUrl(json.txt("url")), subscription = safeUrl(json.txt("subscription")),
        checkedAt = json.optLong("checkedAt"),
        error = json.txt("error").take(160),
    )
}

/** Only HTTPS URLs are kept as update metadata; credentials/fragments are rejected. */
internal fun safeUrl(raw: String): String {
    val text = raw.trim()
    if (text.length !in 1..2048 || text.any { it.code < 0x20 || it.code == 0x7f }) return ""
    return runCatching {
        val uri = java.net.URI(text)
        if (uri.scheme?.lowercase() != "https" || uri.rawUserInfo != null || uri.rawFragment != null) "" else text
    }.getOrDefault("")
}

internal val extIdPattern = Regex("[a-f0-9]{20}")
internal fun validExtId(id: String) = extIdPattern.matches(id)

/** Canonical paths for app-owned streaming tickets. */
internal object ExtPaths {
    private const val EXT = "/yinli-library/ext-stream-"
    private const val NE = "/yinli-library/ne-stream-"
    fun isExtStream(raw:String?):Boolean = raw?.contains(EXT)==true
    fun isNeStream(raw:String?):Boolean = raw?.contains(NE)==true
    fun isLibrary(raw:String?):Boolean = isExtStream(raw) || isNeStream(raw)
}

internal fun extSourceId(kind: ExtKind, name: String, author: String): String {
    // Keep id derivation independent of Records.kt's Android-only Uri statics
    // so pure ownership rules can be exercised by JVM unit tests.
    val digest = MessageDigest.getInstance("SHA-256")
        .digest("ext:${kind.id}:${name.trim().lowercase()}:${author.trim().lowercase()}".toByteArray())
    return digest.take(20).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}

internal fun extSourcesFrom(config: JSONObject): List<ExtSource> {
    val array = config.optJSONArray(ExtKeys.SOURCES) ?: return emptyList()
    return buildList {
        for (i in 0 until minOf(array.length(), ExtKeys.MAX_SOURCES)) {
            extSource(array.optJSONObject(i))?.let { add(it) }
        }
    }.distinctBy { it.id }
}

/**
 * A searchable recording. [raw] is the opaque JSON object the source plugin
 * expects when it is asked for a playable URL.
 */
internal data class ExtCandidate(
    val sourceId: String,
    val sourceName: String,
    val kind: ExtKind,
    val key: String,
    val title: String,
    val artists: List<String>,
    val album: String = "",
    val ms: Long = 0L,
    val platform: String = "",
    val raw: String = "{}",
    val qualitys: List<String> = emptyList(),
) {
    val id: String get() = "ext:$sourceId:$key"
}

/** A resolved media URL. [size] is filled in after the probe. */
internal data class ExtResolved(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val format: String = "",
    val size: Long = 0L,
    val mime: String = "",
    val quality: String = "",
    val expiresAt: Long = 0L,
)

/** Result of statically (in a sandbox) inspecting an imported script. */
internal data class ExtInspect(
    val kind: ExtKind?,
    val meta: ExtMeta? = null,
    val error: String = "",
) {
    val ok: Boolean get() = meta != null && kind != null
}

internal object ExtKeys {
    const val SOURCES = "extSources"
    const val REV = "extRev"
    const val ON = "extOn"
    const val REPLACE = "extReplace"
    const val QUALITY = "extQuality"
    const val AUTO_UPDATE = "extAutoUpdate"
    const val UPDATE_AT = "extUpdateAt"
    const val MAX_SOURCES = 32
    const val MAX_SCRIPT_BYTES = 1024 * 1024
    const val DEFAULT_QUALITY = "high"
}

/** Token used by the settings UI; mapped to per-ecosystem quality names. */
internal enum class ExtQuality(val id: String, val label: String) {
    STANDARD("standard", "标准"),
    HIGH("high", "高品质"),
    LOSSLESS("lossless", "无损"),
    HIRES("hires", "Hi-Res");

    fun musicFree(): List<String> = when (this) {
        STANDARD -> listOf("128k", "192k")
        HIGH -> listOf("320k", "192k", "128k")
        LOSSLESS -> listOf("flac", "320k", "128k")
        HIRES -> listOf("hires", "flac", "320k", "128k")
    }

    fun lx(): List<String> = when (this) {
        STANDARD -> listOf("128k")
        HIGH -> listOf("320k", "128k")
        LOSSLESS -> listOf("flac", "320k", "128k")
        HIRES -> listOf("flac24bit", "flac", "320k", "128k")
    }

    companion object {
        fun of(raw: String?) = entries.firstOrNull { it.id == raw } ?: HIGH
    }
}
