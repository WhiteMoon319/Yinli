package io.github.whitemoon319.yinli

import org.json.JSONArray
import org.json.JSONObject

/**
 * MusicFree plugin adapter. The JS harness owns the plugin object and the
 * search/resolve normalization; this class only builds requests and maps the
 * JSON replies back to the runtime's data classes.
 */
internal class MusicFreeAdapter(
    session: ExtSession,
    source: ExtSource,
    meta: ExtMeta,
) : ExtJsAdapter(session, source, meta) {

    override fun search(query: ExtQuery, page: Int, limit: Int, timeoutMs: Int): ExtSearchPage {
        val started = System.currentTimeMillis()
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        val payload = buildSearchPayload(query, safePage, safeLimit, timeoutMs)
        val result = invoke(
            "search", payload, timeoutMs,
            listOf(query.title, query.artist, query.keyword),
        )
        val pageResult = candidatePageFrom(result, source, safeLimit)
        GlassLog.i(
            "ext search kind=mf source=${source.id} n=${pageResult.items.size} " +
                "ok=${result.ok} ms=${System.currentTimeMillis() - started}",
        )
        return pageResult
    }

    override fun resolve(candidate: ExtCandidate, quality: ExtQuality, timeoutMs: Int): ExtResolved? {
        val declared = candidate.qualitys
        val preferred = if (declared.isEmpty()) quality.musicFree() else quality.musicFree().filter { it in declared }
        val order = (preferred + declared).distinct()
        // MusicFree sources commonly expose 2-4 qualities; never loop more than 4.
        val limited = order.take(4)
        if (limited.isEmpty()) {
            GlassLog.i("ext resolve kind=mf ok=false err=no_quality")
            return null
        }
        val payload = JSONObject()
            .put("raw", candidate.raw)
            .put("qualityOrder", JSONArray(limited))
        val result = invoke("resolve", payload, timeoutMs, listOf(candidate.title))
        return resolvedFrom(result, "mf", allowHeaders = true)
    }
}
