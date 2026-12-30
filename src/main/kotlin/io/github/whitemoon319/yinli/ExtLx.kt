package io.github.whitemoon319.yinli

import org.json.JSONArray
import org.json.JSONObject

/**
 * LX Music adapter. Search uses the bundled official LX search SDK
 * (assets/ext/lxsearch.js); playback URLs come from the plugin's own
 * EVENT_NAMES.request handler registered through globalThis.lx.on().
 */
internal class LxAdapter(
    session: ExtSession,
    source: ExtSource,
    meta: ExtMeta,
    private val platforms: Map<String, LxSourceInfo>,
) : ExtJsAdapter(session, source, meta) {

    override fun search(query: ExtQuery, page: Int, limit: Int, timeoutMs: Int): ExtSearchPage {
        val started = System.currentTimeMillis()
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 30)
        val payload = buildSearchPayload(query, safePage, safeLimit, timeoutMs)
            .put("platforms", JSONArray(platforms.keys.toList()))
        val result = invoke(
            "search", payload, timeoutMs,
            listOf(query.title, query.artist, query.keyword),
        )
        val pageResult = candidatePageFrom(result, source, safeLimit)
        GlassLog.i(
            "ext search kind=lx source=${source.id} n=${pageResult.items.size} " +
                "ok=${result.ok} ms=${System.currentTimeMillis() - started}",
        )
        return pageResult
    }

    override fun resolve(candidate: ExtCandidate, quality: ExtQuality, timeoutMs: Int): ExtResolved? {
        val platform = candidate.platform
        val info = platforms[platform]
        if (info == null) {
            GlassLog.i("ext resolve kind=lx ok=false err=platform")
            return null
        }
        val available = if (candidate.qualitys.isNotEmpty()) candidate.qualitys else info.qualities
        val preferred = if (available.isEmpty()) quality.lx() else quality.lx().filter { it in available }
        // Preferred qualities first, then the candidate's other declared qualities as
        // a fallback for runtime failures or a disjoint quality chain.
        val order = (preferred + available).distinct().take(4)
        if (order.isEmpty()) {
            GlassLog.i("ext resolve kind=lx ok=false err=no_quality")
            return null
        }
        val payload = JSONObject()
            .put("platform", platform)
            .put("raw", candidate.raw)
            .put("qualityOrder", JSONArray(order))
        val result = invoke("resolve", payload, timeoutMs, listOf(candidate.title))
        // Some LX sources require Referer/User-Agent (or cookies) to fetch the audio URL.
        return resolvedFrom(result, "lx", allowHeaders = true)
    }
}
