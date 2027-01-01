package io.github.whitemoon319.yinli

/** Portable metadata only. Never accept a file name, playback URL or account identifier. */
internal data class CloudTransfer(val id: Long, val duration: Long, val position: Long = 0) {
    init {
        require(id > 0 && duration in 1..86_400_000L && position in 0 until duration)
    }
    val code get() = "YL1-$id-$duration-$position"
    fun matches(recording: Long?, ms: Long) = recording == id && ms in 1..86_400_000L &&
        kotlin.math.abs(ms - duration) <= 1000L && position < ms

    companion object {
        const val BOOKMARKS = "neBookmarks"
        const val LIMIT = 500
        private val format = Regex("YL1-([1-9][0-9]{0,18})-([1-9][0-9]{0,7})-(0|[1-9][0-9]{0,7})")
        fun parse(raw: String): CloudTransfer? {
            if (raw.length > 64) return null
            val parts = format.matchEntire(raw.trim())?.groupValues ?: return null
            return runCatching { CloudTransfer(parts[1].toLong(), parts[2].toLong(), parts[3].toLong()) }.getOrNull()
        }
        fun bookmarks(raw: String): List<CloudTransfer> {
            if (raw.isEmpty()) return emptyList()
            require(raw.length <= LIMIT * 48)
            return raw.split('|', limit = LIMIT + 1).map {
                requireNotNull(parse(it)).also { entry -> require(entry.position == 0L) }
            }.also { list -> require(list.size <= LIMIT && list.distinctBy { it.id }.size == list.size) }
        }
        fun merge(existing: String, incoming: String): String {
            val merged = (bookmarks(existing) + bookmarks(incoming)).distinctBy { it.id }
            require(merged.size <= LIMIT) { "收藏索引超过 500 首，请先精简" }
            return merged.joinToString("|") { it.code }
        }
    }
}
