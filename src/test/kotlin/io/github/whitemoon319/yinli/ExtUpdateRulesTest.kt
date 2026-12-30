package io.github.whitemoon319.yinli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Subscription ownership rules: local imports and other subscriptions are never overwritten. */
class ExtUpdateRulesTest {
    private val manifest = "https://example.test/sub.json"
    private val otherManifest = "https://example.test/other.json"
    private val scriptUrl = "https://example.test/script-a.js"

    private fun source(
        name: String,
        author: String,
        url: String = "",
        subscription: String = "",
        kind: ExtKind = ExtKind.LX,
    ): ExtSource {
        val id = extSourceId(kind, name, author)
        return ExtSource(
            id = id, name = name, kind = kind, author = author,
            url = url, subscription = subscription,
        )
    }

    private fun meta(name: String, author: String, kind: ExtKind = ExtKind.LX) =
        ExtMeta(name = name, author = author)

    @Test
    fun localScriptWithSameIdIsNeverTakenOverBySubscription() {
        val local = source("同名源", "同一作者", url = scriptUrl, subscription = "")
        val result = ExtUpdateRules.resolve(
            listOf(local), manifest, scriptUrl, ExtKind.LX, meta("同名源", "同一作者"),
        )
        assertTrue(result is ExtUpdateResolution.Conflict)
        assertTrue((result as ExtUpdateResolution.Conflict).reason.contains("本地导入"))
    }

    @Test
    fun localScriptWithSameNameButDifferentAuthorDoesNotBlockNewEntry() {
        val local = source("同名源", "本地作者", subscription = "")
        val result = ExtUpdateRules.resolve(
            listOf(local), manifest, scriptUrl, ExtKind.LX, meta("同名源", "订阅作者"),
        )
        assertEquals(ExtUpdateResolution.New, result)
    }

    @Test
    fun localScriptWithSameUrlButDifferentIdIsNotMatchedByUrl() {
        val local = source("本地源", "本地作者", url = scriptUrl, subscription = "")
        val result = ExtUpdateRules.resolve(
            listOf(local), manifest, scriptUrl, ExtKind.LX, meta("订阅源", "订阅作者"),
        )
        assertEquals(ExtUpdateResolution.New, result)
    }

    @Test
    fun boundEntryMatchesByExactUrlEvenWhenNameChanged() {
        val bound = source("旧名称", "旧作者", url = scriptUrl, subscription = manifest)
        val result = ExtUpdateRules.resolve(
            listOf(bound), manifest, scriptUrl, ExtKind.LX, meta("新名称", "新作者"),
        )
        assertEquals(ExtUpdateResolution.Existing(bound), result)
    }

    @Test
    fun boundEntryMatchesByExactIdWhenUrlChanged() {
        val bound = source("同名源", "同一作者", url = "https://example.test/old.js", subscription = manifest)
        val result = ExtUpdateRules.resolve(
            listOf(bound), manifest, scriptUrl, ExtKind.LX, meta("同名源", "同一作者"),
        )
        assertEquals(ExtUpdateResolution.Existing(bound), result)
    }

    @Test
    fun entryBoundToAnotherSubscriptionIsNeverUpdated() {
        val foreign = source("同名源", "同一作者", url = scriptUrl, subscription = otherManifest)
        val result = ExtUpdateRules.resolve(
            listOf(foreign), manifest, scriptUrl, ExtKind.LX, meta("同名源", "同一作者"),
        )
        assertTrue(result is ExtUpdateResolution.Conflict)
        assertTrue((result as ExtUpdateResolution.Conflict).reason.contains("其他订阅"))
    }

    @Test
    fun ambiguousUrlAndIdOwnersAreSkippedAndKeptListed() {
        val byUrl = source("链接源", "作者甲", url = scriptUrl, subscription = manifest)
        val byId = source("同名源", "同一作者", url = "https://example.test/other.js", subscription = manifest)
        val result = ExtUpdateRules.resolve(
            listOf(byUrl, byId), manifest, scriptUrl, ExtKind.LX, meta("同名源", "同一作者"),
        )
        assertTrue(result is ExtUpdateResolution.Conflict)
        val conflict = result as ExtUpdateResolution.Conflict
        assertEquals(setOf(byUrl.id, byId.id), conflict.keepIds.toSet())
        assertTrue(conflict.reason.contains("归属不明确"))
    }

    @Test
    fun kindChangeIsSkippedInsteadOfReplacingTheEntry() {
        val bound = source("同名源", "同一作者", url = scriptUrl, subscription = manifest, kind = ExtKind.LX)
        val result = ExtUpdateRules.resolve(
            listOf(bound), manifest, scriptUrl, ExtKind.MUSICFREE, meta("同名源", "同一作者", ExtKind.MUSICFREE),
        )
        assertTrue(result is ExtUpdateResolution.Conflict)
        assertTrue((result as ExtUpdateResolution.Conflict).reason.contains("类型已变化"))
        assertEquals(listOf(bound.id), result.keepIds)
    }

    @Test
    fun blankManifestOrUrlIsRejected() {
        val bound = source("源", "作者", url = scriptUrl, subscription = manifest)
        assertTrue(ExtUpdateRules.resolve(listOf(bound), "", scriptUrl, ExtKind.LX, meta("源", "作者"))
            is ExtUpdateResolution.Conflict)
        assertTrue(ExtUpdateRules.resolve(listOf(bound), manifest, "", ExtKind.LX, meta("源", "作者"))
            is ExtUpdateResolution.Conflict)
    }
}
