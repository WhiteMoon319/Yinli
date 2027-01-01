package io.github.whitemoon319.yinli

import java.text.Normalizer
import java.util.Locale

/** A synced filename is a catalogue hint only. It never grants access to any file. */
internal object FavoriteRecording {
    private val legacy = Regex("ne-stream-[0-9a-f]{40}[.](mp3|flac|m4a)")
    private val versioned = Regex("ne-stream-v2-([1-9][0-9]{0,18})-([1-9][0-9]{0,7})-[0-9a-f]{40}[.](mp3|flac|m4a)")
    private val spaces = Regex("\\s+")
    fun reference(name: String): CloudTransfer? {
        val fields = versioned.matchEntire(name)?.groupValues ?: return null
        return CloudTransfer.parse("YL1-${fields[1]}-${fields[2]}-0")
    }
    fun accepts(name: String) = legacy.matches(name) || reference(name) != null
    fun names(id: String, ms: Long, suffix: String, ext: String): List<String> {
        val old = "ne-stream-$suffix.$ext"
        if (CloudTransfer.parse("YL1-$id-$ms-0") == null) return listOf(old)
        return listOf("ne-stream-v2-$id-$ms-$suffix.$ext", old)
    }

    // Type 21 is QQ's unmatched cloud copy of a local song. QQ may drop the old
    // path altogether. In that case require an explicit choice before searching.
    data class Hint(val name: String?, val recording: CloudTransfer?)
    fun hint(type: Int, path: String?, available: Boolean): Hint? {
        if (available || type != 0 && type != 21) return null
        val raw = path.orEmpty().removePrefix("file://")
        if (raw.isBlank()) return if (type == 21) Hint(null, null) else null
        if (raw.length > 1024 || raw.contains("..") || raw.contains("://")) return null
        val name = raw.substringAfterLast('/')
        if (!accepts(name)) return null
        if (name != raw && !raw.endsWith("/yinli-library/$name")) return null
        return Hint(name, reference(name))
    }
    fun choice(qqId: Long, name: String?, title: String, artist: String, album: String, ms: Long) =
        listOf(qqId, name.orEmpty(), title, artist, album, ms).joinToString("\u0000")

    fun identity(hint: Hint, qqId: Long, title: String, artist: String): String? {
        val name = hint.name
        if (name != null) return if (accepts(name)) "favorite:file:$name" else null
        if (qqId <= 0 || title.isBlank() || artist.isBlank() || title.length > 240 || artist.length > 512) return null
        return "favorite:qq:$qqId\u0000${normalized(title)}\u0000${normalized(artist)}"
    }
    private fun normalized(value: String) = Normalizer.normalize(value.trim(), Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(spaces, " ")
    private fun credits(value: String) = normalized(value).split(" / ").map { it.trim() }.sorted()
    fun matches(title: String, artist: String, album: String, duration: Long,
                candidateTitle: String, candidateArtists: List<String>, candidateAlbum: String, candidateMs: Long): Boolean {
        return title.isNotBlank() && artist.isNotBlank() && candidateMs in 1..86_400_000L &&
            normalized(title) == normalized(candidateTitle) && credits(artist) == credits(candidateArtists.joinToString(" / ")) &&
            (album.isBlank() || normalized(album) == normalized(candidateAlbum)) &&
            (duration <= 0L || kotlin.math.abs(duration - candidateMs) <= 1000L)
    }
}
