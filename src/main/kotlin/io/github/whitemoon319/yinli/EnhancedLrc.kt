package io.github.whitemoon319.yinli

import com.hchen.superlyricapi.model.Line
import com.hchen.superlyricapi.model.Word
import java.util.regex.Pattern

/** Enhanced LRC uses absolute <mm:ss.xxx> boundaries, including an optional end marker. */
internal object EnhancedLrc {
    private val boundary = Pattern.compile("""<(\d{1,3}):([0-5]?\d)(?:[.:](\d{1,3}))?>""")

    @JvmStatic fun parse(text: String, duration: Long): NeteaseClient.Result {
        if ('<' !in text || !boundary.matcher(text).find()) return NeteaseClient.Result(text, null, null)
        val rows = FakeQrc.timedText(text)
        if (rows.isEmpty()) return NeteaseClient.Result(boundary.matcher(text).replaceAll(""), null, null)
        val lines = ArrayList<Line>()
        var next = 0
        for ((index, row) in rows.withIndex()) {
            if (next <= index) {
                next = index + 1
                while (next < rows.size && rows[next].start == row.start) next++
            }
            val limit = rows.getOrNull(next)?.start ?: duration
            val clean = boundary.matcher(row.text).replaceAll("").trim()
            if (clean.isEmpty()) continue
            val words = words(row, limit)
            // A centisecond line header may round up past the first millisecond word stamp.
            val start = minOf(row.start.coerceAtLeast(0), words.firstOrNull()?.start ?: Long.MAX_VALUE)
            val end = words.lastOrNull()?.end ?: if (limit > start) limit else start + 1000
            lines.add(Line(clean, start, end, words.ifEmpty { null }, null, null))
        }
        val lrc = Timing.render(lines, "lrc")
        // In mixed files keep plain lines intact without inventing individual word timings.
        val yrc = if (lines.any { !it.words.isNullOrEmpty() }) Timing.render(lines, "yrc") else null
        return NeteaseClient.Result(lrc, yrc, null)
    }

    private fun words(row: FakeQrc.Raw, limit: Long): List<Word> {
        val match = boundary.matcher(row.text)
        if (!match.find()) return emptyList()
        val words = ArrayList<Word>()
        var cursor = 0
        var start = row.start
        do {
            val end = (FakeQrc.parseTime(match) ?: return emptyList()) + row.wordOffset
            val part = row.text.substring(cursor, match.start())
            val firstMarker = cursor == 0 && part.isEmpty()
            if (!firstMarker && (end < start || (part.isNotEmpty() && end == start))) return emptyList()
            if (part.isNotEmpty()) {
                val from = start.coerceAtLeast(0)
                words.add(Word(part, from, end.coerceAtLeast(from + 1)))
            }
            start = end
            cursor = match.end()
        } while (match.find())
        if (cursor < row.text.length) {
            val end = if (limit > start) limit else start + 500
            words.add(Word(row.text.substring(cursor), start.coerceAtLeast(0), end.coerceAtLeast(1)))
        }
        return words
    }
}
