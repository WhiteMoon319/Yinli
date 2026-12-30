package io.github.whitemoon319.yinli

/**
 * Pure ownership rules for subscription updates.
 *
 * A subscription may only refresh entries that are still bound to that exact
 * manifest URL. Name/kind fallback is deliberately absent: two different
 * authors can ship scripts with the same display name, and a local import must
 * never be replaced by a subscription entry that merely looks similar.
 */
internal sealed class ExtUpdateResolution {
    /** Update this subscription-bound entry in place. */
    data class Existing(val source: ExtSource) : ExtUpdateResolution()

    /** No installed entry owns this script id; it may be added. */
    object New : ExtUpdateResolution()

    /**
     * Ownership is unclear or the id already belongs to something else. The
     * caller must skip the entry and must not touch the existing source.
     * [keepIds] are bound entries that were part of this manifest attempt and
     * must not also be reported as "not listed".
     */
    data class Conflict(
        val reason: String,
        val keepIds: List<String> = emptyList(),
    ) : ExtUpdateResolution()
}

internal object ExtUpdateRules {
    // A single script import explicitly replaces its previous origin. A batch must
    // never claim an existing local script or one belonging to another manifest.
    fun canImportBatch(previous: ExtSource?, manifest: String, url: String): Boolean =
        previous == null || if (manifest.isNotBlank()) previous.subscription == manifest
        else previous.subscription.isBlank() && url.isNotBlank() && previous.url == url

    fun stillCurrent(expected: ExtSource, current: ExtSource): Boolean =
        expected.id == current.id && expected.kind == current.kind &&
            expected.url == current.url && expected.subscription == current.subscription &&
            expected.updatedAt == current.updatedAt && expected.installedAt == current.installedAt

    fun withOrigin(source: ExtSource, url: String, manifest: String): ExtSource =
        source.copy(url = safeUrl(url), subscription = safeUrl(manifest), checkedAt = 0L)

    fun resolve(
        all: List<ExtSource>,
        manifestUrl: String,
        resolvedUrl: String,
        kind: ExtKind,
        meta: ExtMeta,
    ): ExtUpdateResolution {
        if (manifestUrl.isBlank() || resolvedUrl.isBlank()) {
            return ExtUpdateResolution.Conflict("订阅或脚本链接无效，已跳过")
        }
        val id = extSourceId(kind, meta.name, meta.author)
        val bound = all.filter { it.subscription == manifestUrl }
        val byUrl = bound.filter { it.url == resolvedUrl }
        val byId = bound.filter { it.id == id }
        if (byUrl.size > 1 || byId.size > 1) {
            return ExtUpdateResolution.Conflict(
                "订阅内存在多个匹配条目，归属不明确，已跳过",
                (byUrl + byId).map { it.id }.distinct(),
            )
        }
        val urlOwner = byUrl.singleOrNull()
        val idOwner = byId.singleOrNull()
        if (urlOwner != null && idOwner != null && urlOwner.id != idOwner.id) {
            return ExtUpdateResolution.Conflict(
                "脚本链接与音源 ID 指向不同条目，归属不明确，已跳过",
                listOf(urlOwner.id, idOwner.id),
            )
        }
        val target = urlOwner ?: idOwner
        if (target != null) {
            if (target.kind != kind) {
                return ExtUpdateResolution.Conflict(
                    "脚本类型已变化（${target.kind.label} → ${kind.label}），未更新",
                    listOf(target.id),
                )
            }
            return ExtUpdateResolution.Existing(target)
        }
        val other = all.firstOrNull { it.id == id }
        if (other != null) {
            val owner = if (other.subscription.isBlank()) "本地导入" else "其他订阅"
            return ExtUpdateResolution.Conflict("音源 ID 已属于$owner 的同名音源，已跳过")
        }
        return ExtUpdateResolution.New
    }
}
