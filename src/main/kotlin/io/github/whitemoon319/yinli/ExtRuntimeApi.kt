package io.github.whitemoon319.yinli

import android.content.Context

/** Query derived from a QQ Music recording. Used for both matching and source search. */
internal data class ExtQuery(
    val title: String,
    val artist: String = "",
    val album: String = "",
    val ms: Long = 0L,
    val qqMid: String = "",
) {
    /** Most sources work best with `title + main artist`; never include the album here. */
    val keyword: String get() = listOf(title.trim(), artist.trim().split('/', '、', ';', '&').firstOrNull()?.trim().orEmpty())
        .filter { it.isNotEmpty() }.joinToString(" ")
}

/** One page of candidates returned by one source. */
internal data class ExtSearchPage(
    val items: List<ExtCandidate> = emptyList(),
    val end: Boolean = false,
    val error: String = "",
)

/**
 * A live, single-thread-confined adapter for one source plugin. Implemented in
 * ExtRuntime.kt (QuickJS). Every call blocks the caller until the plugin's
 * promise settles or [timeoutMs] elapses; calls must not arrive concurrently.
 */
internal interface ExtAdapter {
    val source: ExtSource
    val meta: ExtMeta
    fun search(query: ExtQuery, page: Int, limit: Int, timeoutMs: Int = 6000): ExtSearchPage
    fun resolve(candidate: ExtCandidate, quality: ExtQuality, timeoutMs: Int = 8000): ExtResolved?
    fun close()
}

/** Result of creating an adapter. [error] is short, user-safe text (no stack traces). */
internal data class ExtOpened(val adapter: ExtAdapter? = null, val meta: ExtMeta? = null, val error: String = "")

/**
 * QuickJS sandbox. Owns the bundled runtime assets and one worker per source.
 * Available in both the settings app and the QQ Music process.
 */
internal object ExtRuntimeApi {
    // The concrete implementation lives in ExtRuntime.kt. Keeping the contract
    // separate lets the search and playback layers compile against it.
    fun inspect(script: String, kind: ExtKind? = null): ExtInspect = ExtRuntime.inspect(script, kind)
    fun open(ctx: Context, source: ExtSource, script: String): ExtOpened = ExtRuntime.open(ctx, source, script)
    fun close() = ExtRuntime.close()
}

/** Result of concurrent search + URL resolution. */
internal data class ExtPlayResult(
    val candidate: ExtCandidate? = null,
    val resolved: ExtResolved? = null,
    val sourceName: String = "",
    val error: String = "",
    val elapsedMs: Long = 0L,
)

internal data class ExtTestResult(
    val candidates: Int = 0,
    val first: String = "",
    val resolved: Boolean = false,
    val message: String = "",
)

internal data class ExtSearchResult(
    val candidates: List<ExtCandidate> = emptyList(),
    val error: String = "",
    // All matched candidates before cross-platform de-duplication. The picker uses
    // this to retry the same recording on another platform of the same source
    // (e.g. an aggregate LX script whose first platform is unreachable).
    val pool: List<ExtCandidate> = emptyList(),
)
