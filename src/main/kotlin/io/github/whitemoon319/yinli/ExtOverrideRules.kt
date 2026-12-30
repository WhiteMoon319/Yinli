package io.github.whitemoon319.yinli

import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.util.UUID

/**
 * Pure, JVM-testable rules for in-place extension overrides.
 *
 * The media file of every activation attempt is unique. That keeps the old
 * attempt intact until the new one is confirmed and makes rollback possible
 * without guessing which file belongs to the current state.
 */
internal object ExtOverrideRules {
    const val MEDIA_DIR = "yinli-override"
    const val MEDIA_PREFIX = "media-"
    const val ACK_PREFIX = "ack-"
    const val LEGACY_MEDIA_PREFIX = "yinli-override-media."
    const val PART_SUFFIX = ".part"
    val FORMATS = setOf("mp3", "flac", "m4a")
    private val MEDIA_NAME = Regex("media-[a-f0-9]{32}\\.(mp3|flac|m4a)")

    fun mediaDir(cacheDir: File): File = File(cacheDir, MEDIA_DIR)

    /** Creates a fresh target name; the file itself is created by the downloader. */
    fun newMediaFile(cacheDir: File, ext: String): File {
        require(ext in FORMATS)
        val id = UUID.randomUUID().toString().replace("-", "")
        return File(mediaDir(cacheDir), "$MEDIA_PREFIX$id.$ext")
    }

    fun partFile(media: File): File = File(media.parentFile, media.name + PART_SUFFIX)
    fun ackFile(mediaDir: File, token: String): File = File(mediaDir, "$ACK_PREFIX$token")

    fun isOwnedMedia(dir: File, media: File): Boolean = runCatching {
        val base = dir.canonicalFile
        val canonical = media.canonicalFile
        canonical.parentFile == base && MEDIA_NAME.matches(canonical.name) && canonical.isFile
    }.getOrDefault(false)

    /**
     * Normalizes QQ's local path forms (`path` and `file://path`). Returns null
     * for blank/invalid input instead of inventing a path relative to cwd.
     */
    fun normalizeLocalPath(raw: String?): String? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val path = if (text.startsWith("file:", ignoreCase = true)) {
            val stripped = stripFileScheme(text)
            val fromUri = runCatching { URI(text).path }.getOrNull()
            when {
                !fromUri.isNullOrEmpty() -> fromUri
                stripped.isNotEmpty() -> decodePercent(stripped)
                else -> null
            }
        } else {
            text
        } ?: return null
        return runCatching { File(path).canonicalPath }.getOrNull()
    }

    private fun stripFileScheme(text: String): String = when {
        text.startsWith("file://", ignoreCase = true) -> text.substring(7)
        text.startsWith("file:/", ignoreCase = true) -> text.substring(5)
        else -> text
    }

    private fun decodePercent(text: String): String {
        if ('%' !in text) return text
        // URLDecoder treats '+' as space; file paths treat it literally.
        return runCatching { URLDecoder.decode(text.replace("+", "%2B"), Charsets.UTF_8.name()) }
            .getOrDefault(text)
    }

    fun matchesApplied(text: String?, token: String): Boolean = text?.trim() == token

    enum class RollbackAction { NONE, RESTORE_PREVIOUS, CLEAR_AND_RELOAD }

    /**
     * A pending attempt may only act while its generation, extension switch,
     * caller validity, target track/path and unique pending token all still
     * match. A late task must clean its own files only; it must never reload
     * whatever song happens to be current.
     */
    fun attemptCurrent(
        expectedGeneration: Long,
        currentGeneration: Long,
        enabled: Boolean,
        valid: Boolean,
        sameTrack: Boolean,
        samePath: Boolean,
        pendingMatches: Boolean,
    ): Boolean = enabled && valid && sameTrack && samePath && pendingMatches &&
        expectedGeneration == currentGeneration

    /** Post-rollback fallback after this attempt's pending file was removed. */
    fun targetCurrent(
        expectedGeneration: Long,
        currentGeneration: Long,
        enabled: Boolean,
        valid: Boolean,
        sameTrack: Boolean,
        samePath: Boolean,
    ): Boolean = enabled && valid && sameTrack && samePath &&
        expectedGeneration == currentGeneration

    fun rollbackAction(current: Boolean, previousUsable: Boolean): RollbackAction = when {
        !current -> RollbackAction.NONE
        previousUsable -> RollbackAction.RESTORE_PREVIOUS
        else -> RollbackAction.CLEAR_AND_RELOAD
    }
}
