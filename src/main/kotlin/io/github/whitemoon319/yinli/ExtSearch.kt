package io.github.whitemoon319.yinli

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 扩展音源的纯匹配规则（DESIGN-ext.md §4）。
 *
 * 这里只做归一化、评分与排序，不碰网络、Android 或任何全局状态，便于在 JVM 上单测。
 * 打分为 0 表示拒绝；自动替换要求总分 ≥ [THRESHOLD]。
 *
 * 权重：0.52*标题 + 0.30*歌手 + 0.13*时长 + 0.05*专辑，再乘版本系数。
 * 未知字段给中性分（歌手 0.5、时长 0.45、专辑 0.5），不会因为字段缺失而被重罚；
 * 但目标有歌手而候选完全没有歌手时歌手分为 0，按规则拒绝，避免误配。
 */
internal object ExtSearch {
    /** 自动替换阈值；手动列表也用它决定候选是否进入“可替换”集合。 */
    const val THRESHOLD = 0.78

    /** 标题低于该值直接拒绝。 */
    const val TITLE_MIN = 0.75

    /** 歌手 F1 低于该值（且目标歌手非空）直接拒绝。 */
    const val ARTIST_MIN = 0.5

    /** 时长差超过该值（双方都已知时）直接拒绝。 */
    const val DURATION_MAX_MS = 10_000L

    private const val CONTAIN_MIN_RATIO = 0.6
    private const val UNKNOWN_ARTIST = 0.5
    private const val UNKNOWN_DURATION = 0.45
    private const val UNKNOWN_ALBUM = 0.5

    /** 平台优先顺序：宿主平台在前；未知平台排在最后。 */
    private val PLATFORMS = listOf("tx", "wy", "kw", "kg", "mg")

    private val whitespace = Regex("\\s+")
    private val edgePunctuation = Regex("^[\\p{P}\\p{S}\\s]+|[\\p{P}\\p{S}\\s]+$")
    private val artistSeparator = Regex("[/、,;&；]")

    /**
     * 版本标签。英文标签必须处于词边界（避免 "alive"/"remix" 误命中），
     * 中文标签为子串匹配。结果统一映射到规范名，方便“Live”与“现场”互相识别。
     */
    private val versionPattern = Regex(
        "\\b(?:live|remaster(?:ed)?|remix|instrumental|acoustic|cover|demo|edit|version|karaoke|mix)\\b" +
            "|伴奏|翻唱|重制|重录|现场|不插电|纯音乐|加速|降调|升调|粤语|国语|日语|英文版"
    )

    /** 版本标签片段（用于从“比较用标题”中摘掉标签，不用于标签集合判定）。 */
    private const val VERSION_ATOM =
        "(?:live|remaster(?:ed)?|remix|instrumental|acoustic|cover|demo|edit|version|karaoke|mix" +
            "|伴奏|翻唱|重制|重录|现场|不插电|纯音乐|加速|降调|升调|粤语|国语|日语|英文版)"

    /** 整个括号组只是版本标签，例如 "(Live)"、"(Live版)"、"(伴奏)"、"(Remastered)"、"(现场版)"。 */
    private val bracketVersion = Regex(
        "[\\[(\\(【]\\s*(?:(?:19|20)\\d{2}\\s*)?" + VERSION_ATOM +
            "(?:(?:\\s*[-_/·|&+]\\s*|\\s+)(?:(?:19|20)\\d{2}|" + VERSION_ATOM + "))*" +
            "\\s*(?:版|version|ver\\.?)?(?:\\s*(?:19|20)\\d{2})?\\s*[\\])）】]"
    )

    /** 末尾以分隔符或空白引出的版本标签，例如 " - Remaster"、" 伴奏"、" / Live"。 */
    private val trailingVersion = Regex(
        "(?:\\s*[-–—/|·~]\\s*|\\s+)" + VERSION_ATOM +
            "(?:(?:\\s*[-–—/|·~]\\s*|\\s+)(?:(?:19|20)\\d{2}|" + VERSION_ATOM + "))*" +
            "\\s*(?:版|version|ver\\.?)?(?:\\s*(?:19|20)\\d{2})?\\s*$"
    )

    /** 评分明细，仅用于诊断与自检；[score] 为 0 时 [evaluate] 直接返回 null。 */
    data class Match(
        val score: Double,
        val title: Double,
        val artist: Double,
        val duration: Double,
        val album: Double,
        val version: Double,
    )

    /** 带分数的候选，用于排序与去重。 */
    data class Scored(val candidate: ExtCandidate, val score: Double)

    /**
     * 比较用归一化：NFKC → 小写 → 压缩空白 → 去首尾空白与标点。
     * 仅用于比较；展示始终保留原文。
     */
    fun norm(raw: String): String {
        val text = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(whitespace, " ")
            .trim()
        return text.replace(edgePunctuation, "").trim()
    }

    /** 按 `/、,;&；` 拆分歌手并归一化；空项丢弃，保持出现顺序。 */
    fun splitArtists(raw: String): List<String> =
        raw.split(artistSeparator).map(::norm).filter { it.isNotEmpty() }

    /** 目标歌手集合（字符串形式，支持任意分隔符）。 */
    fun artistSet(raw: String): Set<String> = splitArtists(raw).toSet()

    /** 候选歌手集合（列表形式；单个元素里带分隔符也会被拆开）。 */
    fun artistSet(raw: List<String>): Set<String> = raw.flatMap(::splitArtists).toSet()

    /** 从标题与专辑提取规范版本标签，例如 "Live"/"现场" → "live"、"伴奏"/"纯音乐"/"Instrumental" → "instrumental"。 */
    fun versionTags(title: String, album: String): Set<String> {
        val text = norm(title) + " " + norm(album)
        return versionPattern.findAll(text).map { canonicalVersion(it.value) }.toSet()
    }

    /**
     * “比较用标题”：NFKC/小写/压缩空白后，把已识别的版本标签片段（括号组或末尾分隔片段）
     * 摘掉，再做首尾标点清理。仅用于标题相似度，绝不用于展示或 [versionTags]。
     * 整首标题本身就是标签（如歌名 "Live"）时回退到未摘除的归一化串，避免变成空串。
     */
    fun titleCore(raw: String): String {
        val base = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(whitespace, " ")
            .trim()
        if (base.isEmpty()) return ""
        var core = bracketVersion.replace(base, " ")
        repeat(4) {
            val next = trailingVersion.replace(core, "")
            if (next != core) core = next
        }
        core = core.replace(whitespace, " ").trim().replace(edgePunctuation, "").trim()
        return core.ifEmpty { base.replace(edgePunctuation, "").trim() }
    }

    private fun canonicalVersion(tag: String): String = when (tag) {
        "live", "现场" -> "live"
        "remaster", "remastered", "重制", "重录" -> "remaster"
        "remix" -> "remix"
        "instrumental", "伴奏", "纯音乐" -> "instrumental"
        "acoustic", "不插电" -> "acoustic"
        "cover", "翻唱" -> "cover"
        "加速" -> "speedup"
        "降调" -> "pitch-down"
        "升调" -> "pitch-up"
        "粤语" -> "cantonese"
        "国语" -> "mandarin"
        "日语" -> "japanese"
        "英文版" -> "english"
        else -> tag
    }

    /**
     * 标题相似度（先摘掉版本标签片段，由版本系数决定版本差异）：
     * - 比较用标题完全相等 = 1.0；
     * - 否则取字符二元组 Dice 系数（按码点切分，CJK 友好）；
     * - 若一方包含另一方且长度比（短/长）≥ 0.6，再与 0.9 × 长度比 取较大值。
     * 任一方为空返回 0。
     */
    fun titleScore(target: String, candidate: String): Double {
        val a = titleCore(target)
        val b = titleCore(candidate)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        val diceScore = dice(a, b)
        if (a.contains(b) || b.contains(a)) {
            val ratio = min(a.length, b.length).toDouble() / max(a.length, b.length).toDouble()
            if (ratio >= CONTAIN_MIN_RATIO) return max(diceScore, 0.9 * ratio)
        }
        return diceScore
    }

    /** 字符二元组 Dice 系数：2×交集 / (A 的二元组数 + B 的二元组数)。 */
    private fun dice(a: String, b: String): Double {
        val x = a.codePoints().toArray()
        val y = b.codePoints().toArray()
        if (x.size < 2 || y.size < 2) return 0.0
        val counts = HashMap<Long, Int>()
        for (i in 0 until x.size - 1) {
            val key = bigram(x[i], x[i + 1])
            counts[key] = (counts[key] ?: 0) + 1
        }
        var overlap = 0
        for (i in 0 until y.size - 1) {
            val key = bigram(y[i], y[i + 1])
            val left = counts[key] ?: continue
            if (left > 0) {
                overlap++
                counts[key] = left - 1
            }
        }
        return 2.0 * overlap / ((x.size - 1) + (y.size - 1))
    }

    private fun bigram(a: Int, b: Int): Long = (a.toLong() shl 32) or (b.toLong() and 0xffffffffL)

    /**
     * 歌手双向 F1：2×交集 / (目标集合大小 + 候选集合大小)。
     * 目标为空 = 0.5（中性）；候选为空而目标非空 = 0（会被拒绝）。
     */
    fun artistScore(target: Set<String>, candidate: Set<String>): Double {
        if (target.isEmpty()) return UNKNOWN_ARTIST
        if (candidate.isEmpty()) return 0.0
        val overlap = target.count { it in candidate }
        if (overlap == 0) return 0.0
        return 2.0 * overlap / (target.size + candidate.size)
    }

    /**
     * 时长档位（毫秒）：≤1.5s = 1.0；≤3s = 0.8；≤6s = 0.45；≤10s = 0.15；>10s 拒绝（返回 null）。
     * 任一方未知（≤0）= 0.45 中性。
     */
    fun durationScore(targetMs: Long, candidateMs: Long): Double? {
        if (targetMs <= 0L || candidateMs <= 0L) return UNKNOWN_DURATION
        val delta = abs(targetMs - candidateMs)
        return when {
            delta <= 1_500L -> 1.0
            delta <= 3_000L -> 0.8
            delta <= 6_000L -> 0.45
            delta <= DURATION_MAX_MS -> 0.15
            else -> null
        }
    }

    /**
     * 专辑相似度：任一方为空 = 0.5 中性；相等 = 1.0；包含 = 0.6；否则 0。
     */
    fun albumScore(target: String, candidate: String): Double {
        val a = norm(target)
        val b = norm(candidate)
        if (a.isEmpty() || b.isEmpty()) return UNKNOWN_ALBUM
        if (a == b) return 1.0
        return if (a.contains(b) || b.contains(a)) 0.6 else 0.0
    }

    /**
     * 版本系数：
     * - 标签集合相同（含都为空）= 1.0；
     * - 候选有标签而目标没有 = 0.3（避免把 Live/伴奏/Remix 当作原版）；
     * - 目标有标签而候选没有 = 0.8；
     * - 双方都有但集合不同 = 0.4。
     */
    fun versionFactor(target: Set<String>, candidate: Set<String>): Double = when {
        target == candidate -> 1.0
        candidate.isNotEmpty() && target.isEmpty() -> 0.3
        target.isNotEmpty() && candidate.isEmpty() -> 0.8
        else -> 0.4
    }

    /**
     * 完整评分。返回 null 表示拒绝：
     * 标题为空/低于 0.75、目标有歌手但歌手分 < 0.5、双方时长已知且差 > 10s。
     */
    fun evaluate(query: ExtQuery, candidate: ExtCandidate): Match? {
        val title = titleScore(query.title, candidate.title)
        if (title < TITLE_MIN) return null
        val artist = artistScore(artistSet(query.artist), artistSet(candidate.artists))
        if (artist < ARTIST_MIN) return null
        val duration = durationScore(query.ms, candidate.ms) ?: return null
        val album = albumScore(query.album, candidate.album)
        val version = versionFactor(
            versionTags(query.title, query.album),
            versionTags(candidate.title, candidate.album),
        )
        val score = (0.52 * title + 0.30 * artist + 0.13 * duration + 0.05 * album) * version
        return Match(score, title, artist, duration, album, version)
    }

    /** 总分；被拒绝时为 0.0。 */
    fun score(query: ExtQuery, candidate: ExtCandidate): Double = evaluate(query, candidate)?.score ?: 0.0

    /** 是否达到自动替换阈值（0 分永不算命中）。 */
    fun accept(query: ExtQuery, candidate: ExtCandidate, threshold: Double = THRESHOLD): Boolean {
        val value = score(query, candidate)
        return value > 0.0 && value >= threshold
    }

    /** 平台优先级序号：tx,wy,kw,kg,mg → 0..4，其它 → 5。 */
    fun platformRank(platform: String): Int {
        val index = PLATFORMS.indexOf(platform.trim().lowercase(Locale.ROOT))
        return if (index >= 0) index else PLATFORMS.size
    }

    /** 时长差；任一方未知时视为无穷大（排在已知之后）。 */
    fun durationDiff(queryMs: Long, candidateMs: Long): Long =
        if (queryMs > 0L && candidateMs > 0L) abs(queryMs - candidateMs) else Long.MAX_VALUE

    /**
     * 为全部候选打分并排序：分数降序 → 来源优先级（extSources 顺序）→ 平台优先
     * tx,wy,kw,kg,mg → 时长差小者。未被接受的候选保留（分数 0 或低于阈值），
     * 方便“手动列表显示全部”；需要命中集合时用 [rank]。
     */
    fun scored(
        query: ExtQuery,
        candidates: List<ExtCandidate>,
        sourceOrder: Map<String, Int> = emptyMap(),
    ): List<Scored> {
        val comparator = Comparator<Scored> { left, right ->
            var result = right.score.compareTo(left.score)
            if (result != 0) return@Comparator result
            result = sourcePriority(sourceOrder, left.candidate.sourceId)
                .compareTo(sourcePriority(sourceOrder, right.candidate.sourceId))
            if (result != 0) return@Comparator result
            result = platformRank(left.candidate.platform).compareTo(platformRank(right.candidate.platform))
            if (result != 0) return@Comparator result
            result = durationDiff(query.ms, left.candidate.ms).compareTo(durationDiff(query.ms, right.candidate.ms))
            if (result != 0) return@Comparator result
            result = left.candidate.platform.compareTo(right.candidate.platform)
            if (result != 0) return@Comparator result
            left.candidate.key.compareTo(right.candidate.key)
        }
        return candidates.map { Scored(it, score(query, it)) }.sortedWith(comparator)
    }

    /** 只保留通过阈值（且非 0）的候选，按 [scored] 的顺序返回。 */
    fun rank(
        query: ExtQuery,
        candidates: List<ExtCandidate>,
        sourceOrder: Map<String, Int> = emptyMap(),
        threshold: Double = THRESHOLD,
    ): List<Scored> = scored(query, candidates, sourceOrder).filter { it.score > 0.0 && it.score >= threshold }

    private fun sourcePriority(order: Map<String, Int>, sourceId: String): Int =
        order[sourceId] ?: Int.MAX_VALUE

    /**
     * 跨源去重用身份：比较用标题 + 版本标签 + 排序后的歌手集合。时长另判（±3s 内视为同一条）。
     * 同一身份下只保留排序最靠前（分数最高/来源最优先）的候选。
     */
    fun recordingKey(candidate: ExtCandidate): String =
        titleCore(candidate.title) + "\u0000" +
            versionTags(candidate.title, candidate.album).sorted().joinToString(",") + "\u0000" +
            artistSet(candidate.artists).sorted().joinToString("\u0001")

    /**
     * 对已按优先级排好序的候选去重：同一录音（标题+歌手相同，且时长未知或相差 ≤3s）
     * 只保留第一个。`scored` 为空时原样返回。
     */
    fun distinct(ranked: List<Scored>): List<Scored> {
        if (ranked.size <= 1) return ranked
        val kept = ArrayList<Scored>(ranked.size)
        val byKey = HashMap<String, MutableList<ExtCandidate>>()
        for (item in ranked) {
            val key = recordingKey(item.candidate)
            val same = byKey[key]
            if (same != null && same.any { closeDuration(it.ms, item.candidate.ms) }) continue
            kept += item
            byKey.getOrPut(key) { ArrayList() } += item.candidate
        }
        return kept
    }

    /** Same recording (title/version/artists) with a matching duration, on any platform. */
    fun sameRecording(a: ExtCandidate, b: ExtCandidate): Boolean =
        recordingKey(a) == recordingKey(b) && closeDuration(a.ms, b.ms)

    private fun closeDuration(a: Long, b: Long): Boolean = a <= 0L || b <= 0L || abs(a - b) <= 3_000L
}
