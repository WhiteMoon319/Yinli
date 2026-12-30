package io.github.whitemoon319.yinli

import android.content.Context

/**
 * Shared by the manual "用扩展音源替换" action and automatic replacement.
 * Blocking: callers run it on a background thread. Does not require a NetEase login
 * or the NetEase "QQ 内播放" switch; only extOn and at least one enabled source.
 */
internal object ExtPlayer {
    sealed class Result {
        data class Playing(val sourceName: String, val candidate: ExtCandidate) : Result()
        data class Failed(val message: String) : Result()
    }

    /** Total time a manual pick may spend trying platforms of the selected source. */
    private const val PICK_BUDGET_MS = 25_000L

    fun play(
        ctx: Context,
        candidate: ExtCandidate,
        quality: ExtQuality,
        valid: () -> Boolean,
        onMessage: (String) -> Unit = {},
    ): Result = playAny(ctx, listOf(candidate), quality, valid, onMessage)

    /**
     * Resolve candidates in order and play the first one that works. The picker
     * passes the selected candidate followed by the same recording on other
     * platforms of the same source, so an aggregate LX source that starts with
     * an unreachable platform can still use a working one.
     */
    fun playAny(
        ctx: Context,
        candidates: List<ExtCandidate>,
        quality: ExtQuality,
        valid: () -> Boolean,
        onMessage: (String) -> Unit = {},
    ): Result {
        if (!Yinli.enabled(ExtKeys.ON)) return Result.Failed("请先在音璃设置 → 扩展音源开启")
        if (!runCatching { ExtCatalog.enabled() }.getOrDefault(false)) {
            return Result.Failed("未找到可用的扩展音源，请先在音璃设置导入并启用")
        }
        val canStream = ExtOverride.streamCapabilityError(ctx.classLoader) == null
        if (!canStream) {
            ExtOverride.fileCapabilityError(ctx.classLoader)?.let { return Result.Failed(it) }
        }
        if (!valid() || Yinli.stopped) return Result.Failed("播放状态已变化")
        val attempts = candidates.distinctBy { it.key }
        if (attempts.isEmpty()) return Result.Failed("未找到可试听的版本")
        val deadline = System.currentTimeMillis() + PICK_BUDGET_MS
        var chosen: ExtCandidate? = null
        var raw: ExtResolved? = null
        var tried = 0
        for (candidate in attempts) {
            if (!valid() || Yinli.stopped) return Result.Failed("播放状态已变化")
            val remaining = deadline - System.currentTimeMillis()
            if (remaining < 1_500L) break
            if (tried > 0) onMessage("当前平台不可用，正在尝试同一音源的其他平台…")
            tried++
            GlassLog.i("ext attempt source=${candidate.sourceId} platform=${candidate.platform}")
            val resolved = try {
                ExtCatalog.resolve(candidate, quality, remaining.coerceAtMost(PICK_BUDGET_MS).toInt()) {
                    valid() && Yinli.enabled(ExtKeys.ON) && !Yinli.stopped
                }
            } catch (e: Throwable) {
                GlassLog.w("ext resolve ${e.javaClass.simpleName}")
                null
            }
            if (resolved != null) {
                chosen = candidate
                raw = resolved
                break
            }
        }
        if (chosen == null || raw == null) {
            val suffix = if (tried > 1) "（已尝试 $tried 个平台）" else ""
            return Result.Failed("未能获取可播放的音频地址$suffix")
        }
        // The catalog normally probes; this only covers an unprobed URL, never re-probes a validated one.
        val resolved = (if (valid() && !Yinli.stopped) ExtProbe.ensure(raw, 6000) else null)
            ?: return Result.Failed("未能获取可播放的音频地址（探测未通过）")
        if (!valid() || Yinli.stopped) return Result.Failed("播放状态已变化")
        val ticket = try {
            val reused = ExtTicket.reuseInfo(ctx, chosen, quality)
            // Reuse only when the freshly resolved address matches; a new URL gets a rewritten ticket.
            if (reused != null && reused.size == resolved.size && reused.format == resolved.format &&
                reused.url == resolved.url) reused.file
            else ExtTicket.prepare(ctx, chosen, resolved, quality)
        } catch (e: Throwable) {
            GlassLog.w("ext ticket ${e.javaClass.simpleName}")
            return Result.Failed("无法准备播放票据")
        }
        if (canStream) {
            onMessage("正在缓冲音源音频…")
            val streamed = try {
                ExtOverride.activateStream(ctx, ticket.path, chosen.sourceName, valid)
            } catch (e: Throwable) {
                GlassLog.w("ext stream ${e.javaClass.simpleName}")
                false
            }
            if (streamed) {
                GlassLog.i("ext player override=true stream=true")
                return Result.Playing(chosen.sourceName, chosen)
            }
            GlassLog.w("ext stream fallback to file")
            if (!valid() || Yinli.stopped) return Result.Failed("播放状态已变化")
        }
        ExtOverride.fileCapabilityError(ctx.classLoader)?.let { return Result.Failed(it) }
        onMessage("正在下载音源音频…")
        val downloaded = try {
            ExtDownload.download(ctx, ticket, { valid() && Yinli.enabled(ExtKeys.ON) && !Yinli.stopped })
        } catch (e: Throwable) {
            GlassLog.w("ext media ${e.javaClass.simpleName}")
            ExtDownload.Result.Failed("无法下载音源音频，请检查网络后重试")
        }
        val media = when (downloaded) {
            is ExtDownload.Result.Ready -> downloaded.file
            is ExtDownload.Result.Failed -> return Result.Failed(downloaded.message)
            ExtDownload.Result.Cancelled -> return Result.Failed("播放状态已变化")
        }
        if (!valid() || Yinli.stopped) {
            ExtDownload.discard(ctx, media)
            return Result.Failed("播放状态已变化")
        }
        val applied = try {
            ExtOverride.activate(ctx, ticket.path, media.absolutePath, chosen.sourceName, valid)
        } catch (e: Throwable) {
            GlassLog.w("ext override ${e.javaClass.simpleName}")
            false
        }
        GlassLog.i("ext player override=$applied")
        return if (applied) Result.Playing(chosen.sourceName, chosen)
        else Result.Failed("无法切换当前歌曲的音源；请确认正在播放可切换的歌曲")
    }
}
