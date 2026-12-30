package io.github.whitemoon319.yinli

import kotlin.math.abs

/**
 * ExtSearch 的纯 Kotlin 自检，不依赖 Android / 网络 / 时钟。
 *
 * 返回 "" 表示全部通过，否则返回以 "; " 分隔的失败项。ExtCatalog 首次加载配置时
 * 运行并写入 `ext selftest` 日志；本地测试也可直接调用。
 */
internal object ExtSearchSelfTest {
    fun run(): String {
        val fails = ArrayList<String>()
        fun check(name: String, ok: Boolean, detail: String = "") {
            if (!ok) fails += if (detail.isEmpty()) name else "$name($detail)"
        }
        fun near(a: Double?, b: Double, eps: Double = 1e-9): Boolean = a != null && abs(a - b) <= eps
        fun q(title: String, artist: String = "", album: String = "", ms: Long = 0L) =
            ExtQuery(title = title, artist = artist, album = album, ms = ms)
        fun c(
            title: String,
            artists: List<String> = emptyList(),
            album: String = "",
            ms: Long = 0L,
            key: String = title,
            sourceId: String = "s1",
            sourceName: String = "S1",
            platform: String = "tx",
        ) = ExtCandidate(
            sourceId = sourceId, sourceName = sourceName, kind = ExtKind.MUSICFREE, key = key,
            title = title, artists = artists, album = album, ms = ms, platform = platform,
        )

        // ── 归一化：NFKC、大小写、空白、首尾标点、全角半角 ───────────────────────
        check("norm.case", ExtSearch.norm("  Hello   WORLD ") == "hello world")
        check("norm.fullwidth", ExtSearch.norm("Ｈｅｌｌｏ　Ｗｏｒｌｄ") == "hello world")
        check("norm.alnum", ExtSearch.norm("ＡＢＣ１２３") == "abc123")
        check("norm.punct", ExtSearch.norm("《晴天》") == "晴天")
        check("norm.idempotent", ExtSearch.norm(ExtSearch.norm("晴天（Live）")) == ExtSearch.norm("晴天（Live）"))
        check("norm.empty", ExtSearch.norm("   ") == "")

        // ── 版本标签：英文词边界、中文变体、规范名合并 ───────────────────────────
        check("tag.live", ExtSearch.versionTags("晴天 (Live)", "") == setOf("live"))
        check("tag.live.zh", ExtSearch.versionTags("晴天 现场版", "") == setOf("live"))
        check("tag.remaster", ExtSearch.versionTags("晴天", "叶惠美 (Remastered)") == setOf("remaster"))
        check("tag.remaster.zh", ExtSearch.versionTags("晴天 (重制版)", "") == setOf("remaster"))
        check("tag.instrumental", ExtSearch.versionTags("晴天 (伴奏)", "") == setOf("instrumental"))
        check("tag.pure", ExtSearch.versionTags("晴天 (纯音乐)", "") == setOf("instrumental"))
        check("tag.remix", ExtSearch.versionTags("晴天 (Remix)", "") == setOf("remix"))
        check("tag.acoustic", ExtSearch.versionTags("晴天 (不插电)", "") == setOf("acoustic"))
        check("tag.boundary", ExtSearch.versionTags("Alive in the Mix", "") == setOf("mix"))
        check("tag.none", ExtSearch.versionTags("晴天", "叶惠美").isEmpty())

        // ── 标题：相等 / 大小写 / 全半角 / 包含 / Dice / 空 ──────────────────────
        check("title.equal", near(ExtSearch.titleScore("晴天", "晴天"), 1.0))
        check("title.case", near(ExtSearch.titleScore("Hello World", "hello world"), 1.0))
        check("title.fullwidth", near(ExtSearch.titleScore("Ｈｅｌｌｏ　Ｗｏｒｌｄ", "Hello World"), 1.0))
        check("title.empty", ExtSearch.titleScore("", "晴天") == 0.0 && ExtSearch.titleScore("晴天", "   ") == 0.0)
        check("title.contain", near(ExtSearch.titleScore("abcdefghij", "abcdefghijX"), 18.0 / 19.0))
        check("title.dice", near(ExtSearch.titleScore("abc", "abcdef"), 4.0 / 7.0))
        check("title.low", ExtSearch.titleScore("abcd", "abce") < 0.75)

        // ── 比较用标题：摘掉版本标签片段（括号/分隔符/中文变体），原文与标签判定保留 ──
        check("core.live", ExtSearch.titleCore("晴天 (Live)") == "晴天")
        check("core.live.zh", ExtSearch.titleCore("晴天（现场版）") == "晴天")
        check("core.instrumental", ExtSearch.titleCore("晴天 (伴奏)") == "晴天")
        check("core.pure", ExtSearch.titleCore("晴天 (纯音乐)") == "晴天")
        check("core.remaster", ExtSearch.titleCore("晴天 - Remaster") == "晴天")
        check("core.remaster.zh", ExtSearch.titleCore("晴天 - 重制版") == "晴天")
        check("core.remix", ExtSearch.titleCore("晴天 / Remix") == "晴天")
        check("core.bracketLiveVersion", ExtSearch.titleCore("晴天 (Live Version)") == "晴天")
        check("core.remasterYear", ExtSearch.titleCore("晴天 (Remastered 2011)") == "晴天")
        check("core.yearRemaster", ExtSearch.titleCore("晴天 (2011 Remaster)") == "晴天")
        check("core.liveYearVersion", ExtSearch.titleCore("晴天 (Live 2011 Version)") == "晴天")
        check("core.plain", ExtSearch.titleCore("晴天") == "晴天")
        check("core.tagOnlyTitle", ExtSearch.titleCore("Live") == "live")
        check("title.tagStrippedEqual", near(ExtSearch.titleScore("晴天 (Live)", "晴天"), 1.0))
        check("title.tagStrippedEqualZh", near(ExtSearch.titleScore("晴天（伴奏）", "晴天"), 1.0))
        check("tags.keepOriginal", ExtSearch.versionTags("晴天 (Live)", "") == setOf("live"))

        // ── 完全一致 ─────────────────────────────────────────────────────────────
        val exactQuery = q("晴天", "周杰伦", "叶惠美", 269000)
        val exactCand = c("晴天", listOf("周杰伦"), "叶惠美", 269000)
        check("score.exact", near(ExtSearch.score(exactQuery, exactCand), 1.0))
        check("score.accept", ExtSearch.accept(exactQuery, exactCand))
        val fullwidth = ExtSearch.evaluate(
            q("Ｈｅｌｌｏ", "Ａｄｅｌｅ", "２５", 295000),
            c("hello", listOf("adele"), "25", 295000),
        )
        check("score.fullwidth", fullwidth != null && near(fullwidth.score, 1.0))

        // ── 歌手：顺序、分隔符、多歌手、缺失、未知 ───────────────────────────────
        val multiQuery = q("晴天", "周杰伦/费玉清", "", 269000)
        check("artist.order", near(ExtSearch.score(multiQuery, c("晴天", listOf("费玉清", "周杰伦"), "", 269000)), 0.975))
        check("artist.sep.zh", near(ExtSearch.score(q("晴天", "周杰伦、费玉清", "", 269000), c("晴天", listOf("周杰伦", "费玉清"), "", 269000)), 0.975))
        check("artist.sep.amp", near(ExtSearch.score(q("晴天", "周杰伦 & 费玉清", "", 269000), c("晴天", listOf("周杰伦", "费玉清"), "", 269000)), 0.975))
        check("artist.sep.semi", near(ExtSearch.score(q("晴天", "周杰伦;费玉清", "", 269000), c("晴天", listOf("费玉清", "周杰伦"), "", 269000)), 0.975))
        check("artist.inlineSplit", near(ExtSearch.score(q("晴天", "周杰伦/费玉清", "", 269000), c("晴天", listOf("周杰伦/费玉清"), "", 269000)), 0.975))
        val partial = ExtSearch.evaluate(multiQuery, c("晴天", listOf("周杰伦"), "", 269000))
        check("artist.partial", partial != null && near(partial.artist, 2.0 / 3.0) && partial.score >= 0.78)
        check("artist.wrong", ExtSearch.score(multiQuery, c("晴天", listOf("张三"), "", 269000)) == 0.0)
        check("artist.missing", ExtSearch.score(q("晴天", "周杰伦", "", 269000), c("晴天", emptyList(), "", 269000)) == 0.0)
        val unknownArtist = ExtSearch.evaluate(q("晴天", "", "叶惠美", 269000), c("晴天", listOf("某人"), "叶惠美", 269000))
        check("artist.targetUnknown", unknownArtist != null && near(unknownArtist.artist, 0.5) && near(unknownArtist.score, 0.85))

        // ── 时长：未知中性、2s/8s 通过、15s 拒绝、各档边界 ───────────────────────
        val unknownDuration = ExtSearch.evaluate(q("晴天", "周杰伦"), c("晴天", listOf("周杰伦")))
        check("duration.unknown", unknownDuration != null && near(unknownDuration.duration, 0.45) && near(unknownDuration.score, 0.9035))
        check("duration.1.5s", near(ExtSearch.durationScore(240000, 241500), 1.0))
        check("duration.1.501s", near(ExtSearch.durationScore(240000, 241501), 0.8))
        check("duration.2s", near(ExtSearch.durationScore(240000, 242000), 0.8))
        check("duration.3s", near(ExtSearch.durationScore(240000, 243000), 0.8))
        check("duration.3.001s", near(ExtSearch.durationScore(240000, 243001), 0.45))
        check("duration.6s", near(ExtSearch.durationScore(240000, 246000), 0.45))
        check("duration.6.001s", near(ExtSearch.durationScore(240000, 246001), 0.15))
        check("duration.8s", near(ExtSearch.durationScore(240000, 248000), 0.15))
        check("duration.10s", near(ExtSearch.durationScore(240000, 250000), 0.15))
        check("duration.10.001s", ExtSearch.durationScore(240000, 250001) == null)
        check("duration.2s.ok", near(ExtSearch.score(q("晴天", "周杰伦", "叶惠美", 240000), c("晴天", listOf("周杰伦"), "叶惠美", 242000)), 0.974))
        check("duration.8s.ok", near(ExtSearch.score(q("晴天", "周杰伦", "叶惠美", 240000), c("晴天", listOf("周杰伦"), "叶惠美", 248000)), 0.8895))
        check("duration.15s.reject", ExtSearch.score(q("晴天", "周杰伦", "叶惠美", 240000), c("晴天", listOf("周杰伦"), "叶惠美", 255000)) == 0.0)

        // ── 专辑：相等/包含/不同/未知 ────────────────────────────────────────────
        check("album.equal", near(ExtSearch.albumScore("叶惠美", "叶惠美"), 1.0))
        check("album.contains", near(ExtSearch.albumScore("叶惠美", "叶惠美 (Live)"), 0.6))
        check("album.diff", ExtSearch.albumScore("叶惠美", "七里香") == 0.0)
        check("album.unknown", near(ExtSearch.albumScore("叶惠美", ""), 0.5) && near(ExtSearch.albumScore("", "七里香"), 0.5))
        val albumNeutral = ExtSearch.evaluate(q("晴天", "周杰伦", "叶惠美", 269000), c("晴天", listOf("周杰伦"), "", 269000))
        check("album.neutral", albumNeutral != null && near(albumNeutral.album, 0.5) && near(albumNeutral.score, 0.975))

        // ── 版本系数与版本干扰项 ────────────────────────────────────────────────
        check("version.sameEmpty", near(ExtSearch.versionFactor(emptySet(), emptySet()), 1.0))
        check("version.extra", near(ExtSearch.versionFactor(emptySet(), setOf("live")), 0.3))
        check("version.missing", near(ExtSearch.versionFactor(setOf("live"), emptySet()), 0.8))
        check("version.diff", near(ExtSearch.versionFactor(setOf("live"), setOf("remix")), 0.4))
        check("version.partial", near(ExtSearch.versionFactor(setOf("live", "remix"), setOf("live")), 0.4))
        val liveCandidate = c("晴天 (Live)", listOf("周杰伦"), "", 269000)
        check("reject.live", near(ExtSearch.score(q("晴天", "周杰伦", "", 269000), liveCandidate), 0.2925) && !ExtSearch.accept(q("晴天", "周杰伦", "", 269000), liveCandidate))
        val instrumentalCandidate = c("晴天 (伴奏)", listOf("周杰伦"), "", 269000)
        check("reject.instrumental", near(ExtSearch.score(q("晴天", "周杰伦", "", 269000), instrumentalCandidate), 0.2925) && !ExtSearch.accept(q("晴天", "周杰伦", "", 269000), instrumentalCandidate))
        val pureCandidate = c("晴天 (纯音乐)", listOf("周杰伦"), "", 269000)
        check("reject.pure", near(ExtSearch.score(q("晴天", "周杰伦", "", 269000), pureCandidate), 0.2925) && !ExtSearch.accept(q("晴天", "周杰伦", "", 269000), pureCandidate))
        val remixCandidate = c("晴天 (Remix)", listOf("周杰伦"), "", 269000)
        check("reject.remix", near(ExtSearch.score(q("晴天", "周杰伦", "", 269000), remixCandidate), 0.2925) && !ExtSearch.accept(q("晴天", "周杰伦", "", 269000), remixCandidate))
        val albumLiveCandidate = c("晴天", listOf("周杰伦"), "叶惠美 (Live)", 269000)
        check("reject.albumLive", near(ExtSearch.score(q("晴天", "周杰伦", "叶惠美", 269000), albumLiveCandidate), 0.294) && !ExtSearch.accept(q("晴天", "周杰伦", "叶惠美", 269000), albumLiveCandidate))
        check("accept.liveExact", near(ExtSearch.score(q("晴天 (Live)", "周杰伦", "", 269000), c("晴天 (Live)", listOf("周杰伦"), "", 269000)), 0.975))
        // 目标带 Live、候选是原版：版本系数 0.8；时长一致时恰好 0.78 达到阈值。
        val liveQuery = q("晴天 (Live)", "周杰伦", "", 269000)
        val studioCandidate = c("晴天", listOf("周杰伦"), "", 269000)
        check("version.targetLive", near(ExtSearch.score(liveQuery, studioCandidate), 0.78) && ExtSearch.accept(liveQuery, studioCandidate))
        check("version.targetLiveNoDuration", !ExtSearch.accept(q("晴天 (Live)", "周杰伦"), c("晴天", listOf("周杰伦"))))
        check("dedupe.versionDistinct", ExtSearch.recordingKey(liveCandidate) != ExtSearch.recordingKey(studioCandidate))

        // ── 空字段与标题阈值 ─────────────────────────────────────────────────────
        check("reject.emptyCandidateTitle", ExtSearch.score(q("晴天", "周杰伦"), c("", listOf("周杰伦"))) == 0.0)
        check("reject.emptyQueryTitle", ExtSearch.score(q("", "周杰伦"), c("晴天", listOf("周杰伦"))) == 0.0)
        check("title.belowMin", ExtSearch.evaluate(q("abcd", "Artist", "", 200000), c("abce", listOf("Artist"), "", 200000)) == null)
        val containPass = ExtSearch.evaluate(q("abcdef", "Artist", "", 200000), c("abcdefg", listOf("Artist"), "", 200000))
        check(
            "title.containPass",
            containPass != null && near(containPass.title, 10.0 / 11.0) &&
                near(containPass.score, 0.52 * 10.0 / 11.0 + 0.30 + 0.13 + 0.025),
        )

        // ── 阈值 0.78：中性字段不足与恰好达到阈值 ───────────────────────────────
        val neutralQuery = q("晴天", "", "叶惠美", 0)
        val neutralCand = c("晴天", emptyList(), "叶惠美", 0)
        val neutral = ExtSearch.evaluate(neutralQuery, neutralCand)
        check("threshold.neutralScore", neutral != null && near(neutral.score, 0.7785))
        check("threshold.neutralRejected", ExtSearch.rank(neutralQuery, listOf(neutralCand)).isEmpty())
        check("threshold.neutralPlusDuration", ExtSearch.rank(q("晴天", "", "叶惠美", 269000), listOf(c("晴天", emptyList(), "叶惠美", 269000))).size == 1)
        val edgeQuery = q("Boundary", "Artist", "Album", 200000)
        val edgeCand = c("Boundary", listOf("Artist"), "Other", 200000)
        val edgeScore = ExtSearch.score(edgeQuery, edgeCand)
        check("threshold.exact", edgeScore > 0.0 && ExtSearch.rank(edgeQuery, listOf(edgeCand), threshold = edgeScore).size == 1)
        check("threshold.above", ExtSearch.rank(edgeQuery, listOf(edgeCand), threshold = edgeScore + 1e-9).isEmpty())

        // ── 排序：分数 → 来源优先级 → 平台 → 时长差 ──────────────────────────────
        val sortQuery = q("Song", "Artist", "", 200000)
        val txSame = c("Song", listOf("Artist"), "", 200000, key = "tx0", sourceId = "s1", platform = "tx")
        val txOneSec = c("Song", listOf("Artist"), "", 201000, key = "tx1", sourceId = "s1", platform = "tx")
        val kgSame = c("Song", listOf("Artist"), "", 200000, key = "kg", sourceId = "s1", platform = "kg")
        val secondSource = c("Song", listOf("Artist"), "", 200000, key = "s2tx", sourceId = "s2", platform = "tx")
        val slower = c("Song", listOf("Artist"), "", 203000, key = "slow", sourceId = "s1", platform = "tx")
        val order = ExtSearch.rank(
            sortQuery, listOf(slower, secondSource, kgSame, txOneSec, txSame),
            sourceOrder = mapOf("s1" to 0, "s2" to 1),
        ).map { it.candidate.key }
        check("sort.order", order == listOf("tx0", "tx1", "kg", "s2tx", "slow"), order.toString())

        // ── 去重：同标题+歌手且时长相近只留最优；时长差 >3s 视为不同录音 ─────────
        val dedupeA = c("Song", listOf("Artist"), "", 200000, key = "a")
        val dedupeB = c("Song", listOf("Artist"), "", 201500, key = "b", sourceId = "s2", platform = "wy")
        val dedupeC = c("Song", listOf("Artist"), "", 204000, key = "c", sourceId = "s2", platform = "wy")
        val deduped = ExtSearch.distinct(
            ExtSearch.rank(sortQuery, listOf(dedupeA, dedupeB, dedupeC), mapOf("s1" to 0, "s2" to 1)),
        ).map { it.candidate.key }
        check("dedupe.recording", deduped == listOf("a", "c"), deduped.toString())

        return fails.joinToString("; ")
    }
}
