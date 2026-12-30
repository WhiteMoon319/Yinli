package io.github.whitemoon319.yinli

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.os.SystemClock
import org.json.JSONObject
import java.io.File
import java.lang.ref.WeakReference
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * In-place audio source override for the current QQ track.
 *
 * The queue entry stays the official SongInfo. Only the data source used to decode
 * that one track is replaced, so the queue keeps its original order, count and
 * identity; no synthetic queue row is added.
 *
 * Two source modes share one commit protocol:
 *  - `stream` (default): QQ's official `upstream.p` InputStreamDataSource wraps a
 *    range-backed InputStream owned by the module. Playback is online and seekable;
 *    native code only calls QQ's official class.
 *  - `file` (fallback): a downloaded private cache file is played through QQ's
 *    official FileDataSource when the streaming data source is unavailable/fails.
 *
 * Commit protocol:
 *  - `yinli-override.pending` is an in-progress attempt owned by this process. It
 *    is visible to the player service only while the owner is alive and within a
 *    short TTL.
 *  - `yinli-override.json` is the committed state. It is replaced atomically only
 *    after the player service acknowledged the exact attempt token.
 *  - Each attempt has a unique token and ack file. A late hook from an old attempt
 *    cannot acknowledge a newer attempt or overwrite its state.
 */
internal object ExtOverride {
    private const val FILE = "yinli-override.json"
    private const val PENDING = "yinli-override.pending"
    private const val LEGACY_APPLIED = "yinli-override.applied"
    private const val VERSION = 5
    private const val MAX_BYTES = 4096
    private const val APPLY_TIMEOUT_MS = 3000L
    private const val PENDING_TTL_MS = 10_000L
    private const val HEARTBEAT_MS = 1500L
    private const val EXTRA_CLASS = "com.tencent.qqmusicplayerprocess.audio.playlist.PlaySongExtraInfo"
    private const val MODE_FILE = "file"
    private const val MODE_STREAM = "stream"

    /** A verified target for one hook invocation. */
    class Binding @JvmOverloads constructor(
        val stream: Boolean,
        val media: File?,
        val ticket: File,
        val token: String,
        val deadlineMs: Long = Long.MAX_VALUE,
    )

    private data class State(
        val track: String,
        val title: String,
        val artist: String,
        val album: String,
        val ms: Long,
        val ticket: String,
        val mode: String,
        val token: String,
        val media: String,
        val mediaSize: Long,
        val raw: String,
        val sourceName: String,
        /** Monotonic since boot; used only to bound pending-state validity. */
        val startedAt: Long,
        /** Process that wrote this state; player service must not adopt a dead owner's pending attempt. */
        val ownerPid: Int,
    )

    private val generation = AtomicLong(0L)
    private val playerLock = Any()
    private val activationLock = Any()
    /** Serializes state-file mutations so a commit cannot race a track-change clear. */
    private val stateLock = Any()
    private var boundPlayer: WeakReference<Any>? = null
    private var boundToken = ""

    private fun stateFile(ctx: Context): File = File(ctx.cacheDir, FILE)
    private fun pendingFile(ctx: Context): File = File(ctx.cacheDir, PENDING)
    private fun legacyAppliedFile(ctx: Context): File = File(ctx.cacheDir, LEGACY_APPLIED)
    private fun ackFile(ctx: Context, token: String): File =
        ExtOverrideRules.ackFile(ExtOverrideRules.mediaDir(ctx.cacheDir), token)

    /** Monotonic change counter: invalidates automatic attempts once a manual override wins. */
    fun generation(): Long = generation.get()

    /** Full startup reset: clears committed/pending state and every leftover attempt/media file. */
    @JvmStatic fun reset(ctx: Context) {
        clearState(ctx)
        runCatching { ExtDownload.cleanupAll(ctx) }
        clearBinding()
    }

    /** Runtime clear: removes committed/pending state and only the resources those states reference. */
    private fun clearState(ctx: Context) {
        synchronized(stateLock) {
            generation.incrementAndGet()
            val states = listOfNotNull(read(stateFile(ctx)), read(pendingFile(ctx)))
            runCatching { stateFile(ctx).delete() }
            runCatching { pendingFile(ctx).delete() }
            runCatching { legacyAppliedFile(ctx).delete() }
            for (state in states) {
                if (state.mode == MODE_STREAM) {
                    deleteAck(ctx, state.token)
                } else {
                    ExtDownload.discard(ctx, File(state.media))
                    deleteAck(ctx, state.token)
                }
            }
            clearBinding()
        }
    }

    private fun deleteAck(ctx: Context, token: String) {
        if (token.isNotEmpty()) runCatching { ackFile(ctx, token).delete() }
    }

    private fun owned(ctx: Context, media: File): Boolean =
        ExtOverrideRules.isOwnedMedia(ExtOverrideRules.mediaDir(ctx.cacheDir), media)

    private fun clearBinding() {
        synchronized(playerLock) {
            boundPlayer = null
            boundToken = ""
        }
    }

    fun activeSourceName(ctx: Context, song: Any?): String {
        if (song == null) return ""
        val state = read(stateFile(ctx)) ?: return ""
        if (!matches(state, song)) return ""
        return if (usableResources(ctx, state)) state.sourceName else ""
    }

    /** Drops provenance when the active track changes; called before loadTrack. */
    fun onSong(ctx: Context, song: Any?) {
        val committed = read(stateFile(ctx))
        val pending = read(pendingFile(ctx))
        if (committed == null && pending == null) return
        if (song != null && ((committed != null && matches(committed, song)) ||
                (pending != null && matches(pending, song)))
        ) return
        clearState(ctx)
        GlassLog.i("ext override released track changed")
    }

    /** The extension master switch was turned off: drop the override and reload official audio. */
    fun onConfig(ctx: Context, enabled: Boolean) {
        if (enabled) return
        val existed = read(stateFile(ctx)) != null || read(pendingFile(ctx)) != null
        reset(ctx)
        if (!existed) return
        val reloaded = reloadCurrent(ctx)
        GlassLog.i("ext override cleared reload=$reloaded")
        Yinli.refreshTrack()
    }

    /** Shared QQ playback prerequisites. */
    private fun commonCapabilityError(cl: ClassLoader?): String? {
        if (cl == null) return "当前 QQ 音乐版本不支持换源"
        val targets = Yinli.targets() ?: return "当前 QQ 音乐版本不支持换源"
        val extra = runCatching { cl.loadClass(EXTRA_CLASS) }.getOrNull()
            ?: return "当前 QQ 音乐版本不支持换源（缺少播放信息类）"
        if (!runCatching { extra.getConstructor() }.isSuccess) {
            return "当前 QQ 音乐版本不支持换源（播放信息类已变化）"
        }
        val api = runCatching { cl.loadClass(requireNotNull(targets.playApiClass)) }.getOrNull()
            ?: return "当前 QQ 音乐版本不支持换源（缺少播放接口）"
        val okApi = runCatching {
            api.getMethod("getPlayPosition")
            api.getMethod("playMusic", Int::class.javaPrimitiveType, extra)
            api.getMethod(requireNotNull(targets.playSongMethod))
        }.isSuccess
        if (!okApi) return "当前 QQ 音乐版本不支持换源（播放接口已变化）"
        return null
    }

    /** Prerequisites for the default online streaming mode. */
    @JvmStatic fun streamCapabilityError(cl: ClassLoader?): String? =
        commonCapabilityError(cl) ?: if (cl != null && CloudStream.remoteSourceAvailable(cl)) null
        else "当前 QQ 音乐版本不支持在线换源（缺少流式数据源）"

    /** Prerequisites for the file-download fallback mode. */
    @JvmStatic fun fileCapabilityError(cl: ClassLoader?): String? =
        commonCapabilityError(cl) ?: if (cl != null && CloudStream.localFileSourceAvailable(cl)) null
        else "当前 QQ 音乐版本不支持换源（缺少本地文件数据源）"

    @JvmStatic fun activate(
        ctx: Context,
        ticketPath: String,
        mediaPath: String,
        sourceName: String,
        valid: () -> Boolean,
    ): Boolean = activateGuarded(ctx, ticketPath, File(mediaPath), sourceName, valid, MODE_FILE)

    @JvmStatic fun activateStream(
        ctx: Context,
        ticketPath: String,
        sourceName: String,
        valid: () -> Boolean,
    ): Boolean = activateGuarded(ctx, ticketPath, null, sourceName, valid, MODE_STREAM)

    private fun activateGuarded(
        ctx: Context,
        ticketPath: String,
        media: File?,
        sourceName: String,
        valid: () -> Boolean,
        mode: String,
    ): Boolean = synchronized(activationLock) {
        val applied = try {
            activateLocked(ctx, ticketPath, media, sourceName, valid, mode)
        } catch (e: InterruptedException) {
            GlassLog.w("ext override interrupted")
            Thread.currentThread().interrupt()
            false
        } catch (e: Throwable) {
            GlassLog.w("ext override activate ${e.javaClass.simpleName}")
            false
        }
        if (!applied && media != null) discardUnused(ctx, media)
        applied
    }

    /** Never remove a file-mode media that committed state still references. */
    private fun discardUnused(ctx: Context, media: File) {
        if (read(stateFile(ctx))?.media != media.absolutePath) ExtDownload.discard(ctx, media)
    }

    private fun activateLocked(
        ctx: Context,
        ticketPath: String,
        media: File?,
        sourceName: String,
        valid: () -> Boolean,
        mode: String,
    ): Boolean {
        if (!valid() || Yinli.stopped || !Yinli.enabled(ExtKeys.ON)) return false
        if (mode == MODE_FILE && (media == null || !owned(ctx, media) || media.length() <= 0L)) return false
        if (mode == MODE_STREAM && media != null) return false
        val cl = ctx.classLoader
        val capability = if (mode == MODE_STREAM) streamCapabilityError(cl) else fileCapabilityError(cl)
        capability?.let {
            GlassLog.w("ext override capability $it")
            if (media != null) ExtDownload.discard(ctx, media)
            return false
        }
        val song = currentSong(cl) ?: run {
            if (media != null) ExtDownload.discard(ctx, media)
            return false
        }
        val ticket = ExtTicket.marker(ctx.cacheDir, ticketPath) ?: run {
            if (media != null) ExtDownload.discard(ctx, media)
            return false
        }
        // A local path (including file:// with percent-encoding) is identity-bearing;
        // never silently drop it and fall back to title matching.
        val path = Songs.path(song).orEmpty()
        val local = path.isNotBlank() && !ExtPaths.isLibrary(path)
        val raw = if (local) ExtOverrideRules.normalizeLocalPath(path).orEmpty() else ""
        if (local && raw.isEmpty()) {
            GlassLog.w("ext override unresolved local path")
            if (media != null) ExtDownload.discard(ctx, media)
            return false
        }
        val token = if (mode == MODE_STREAM) {
            "stream-" + UUID.randomUUID().toString().replace("-", "")
        } else {
            requireNotNull(media).name
        }
        val state = State(
            track = runCatching { Yinli.identify(song) }.getOrDefault(""),
            title = Songs.title(song).orEmpty().take(240),
            artist = Songs.artist(song).orEmpty().take(240),
            album = Songs.album(song).orEmpty().take(240),
            ms = Songs.duration(song),
            ticket = ticket.path,
            mode = mode,
            token = token,
            media = media?.absolutePath.orEmpty(),
            mediaSize = media?.length() ?: 0L,
            raw = raw,
            sourceName = sourceName.trim().take(80),
            startedAt = SystemClock.elapsedRealtime(),
            ownerPid = Process.myPid(),
        )
        if (state.track.isEmpty() && state.title.isEmpty()) {
            if (media != null) ExtDownload.discard(ctx, media)
            return false
        }
        val attemptGeneration = generation.get()
        val previous = read(stateFile(ctx))?.takeIf { usablePrevious(ctx, it, song) }
        clearBinding()
        val pendingWritten = synchronized(stateLock) {
            if (generation.get() != attemptGeneration || !Yinli.enabled(ExtKeys.ON) || !safeValid(valid)) {
                false
            } else {
                write(pendingFile(ctx), state)
            }
        }
        if (!pendingWritten) {
            if (media != null) ExtDownload.discard(ctx, media)
            return false
        }
        var interrupted = false
        val confirmed = try {
            reloadCurrent(ctx) && waitAck(ctx, state.token) {
                attemptCurrent(ctx, state, attemptGeneration, valid)
            }
        } catch (e: InterruptedException) {
            interrupted = true
            false
        } catch (e: Throwable) {
            GlassLog.w("ext override wait ${e.javaClass.simpleName}")
            false
        }
        if (!confirmed) {
            GlassLog.i("ext override not confirmed")
            rollback(ctx, previous, media, token, state, attemptGeneration, valid)
            if (interrupted) Thread.currentThread().interrupt()
            return false
        }
        // Re-check and write atomically with respect to onSong/onConfig clears.
        val committed = synchronized(stateLock) {
            if (!attemptCurrent(ctx, state, attemptGeneration, valid)) false
            else write(stateFile(ctx), state)
        }
        if (!committed) {
            GlassLog.w("ext override commit skipped")
            rollback(ctx, previous, media, token, state, attemptGeneration, valid)
            if (interrupted) Thread.currentThread().interrupt()
            return false
        }
        runCatching { pendingFile(ctx).delete() }
        runCatching { legacyAppliedFile(ctx).delete() }
        generation.incrementAndGet()
        previous?.let { old ->
            if (old.token != state.token) {
                if (old.mode == MODE_STREAM) deleteAck(ctx, old.token)
                else if (old.media.isNotEmpty()) runCatching { ExtDownload.discard(ctx, File(old.media)) }
            }
        }
        deleteAck(ctx, state.token)
        // A track change may have cleared the freshly committed state before
        // this attempt finished its cleanup. Never report success for a new song.
        if (read(stateFile(ctx))?.token != state.token) {
            GlassLog.i("ext override commit superseded")
            if (interrupted) Thread.currentThread().interrupt()
            return false
        }
        GlassLog.i("ext override armed mode=$mode token=${state.token}")
        runCatching { Yinli.refreshTrack() }
        if (interrupted) Thread.currentThread().interrupt()
        return true
    }

    private fun usableResources(ctx: Context, state: State): Boolean {
        if (ExtTicket.marker(ctx.cacheDir, state.ticket) == null) return false
        if (state.mode == MODE_STREAM) return state.token.isNotEmpty()
        if (state.token.isEmpty() || state.media.isEmpty()) return false
        val media = File(state.media)
        return owned(ctx, media) && media.length() == state.mediaSize
    }

    private fun usablePrevious(ctx: Context, state: State, song: Any): Boolean {
        if (!matches(state, song)) return false
        if (!pathMatches(state, song, null)) return false
        return usableResources(ctx, state)
    }

    /**
     * Restore the previous committed source when a new switch fails after its
     * download. Committed state was never replaced by the pending attempt.
     */
    private fun rollback(
        ctx: Context,
        previous: State?,
        newMedia: File?,
        newToken: String,
        state: State,
        attemptGeneration: Long,
        valid: () -> Boolean,
    ) {
        // A late attempt (track changed, switch off, generation moved, pending
        // replaced, validity lost) must only remove its own resources. In
        // particular it must never reload whatever song is current now.
        if (!attemptCurrent(ctx, state, attemptGeneration, valid)) {
            releaseAttempt(ctx, newMedia, newToken)
            GlassLog.i("ext override stale rollback skipped")
            return
        }
        dropAttemptResources(ctx, newMedia, newToken)
        if (!targetCurrent(ctx, state, attemptGeneration, valid)) {
            releaseAttempt(ctx, newMedia, newToken)
            GlassLog.i("ext override rollback abandoned")
            return
        }
        val song = runCatching { currentSong(ctx.classLoader) }.getOrNull()
        val action = ExtOverrideRules.rollbackAction(
            current = true,
            previousUsable = previous != null && song != null && usablePrevious(ctx, previous, song),
        )
        if (action == ExtOverrideRules.RollbackAction.RESTORE_PREVIOUS && previous != null) {
            clearBinding()
            val restored = try {
                reloadCurrent(ctx) && waitAck(ctx, previous.token) {
                    restoreCurrent(ctx, previous, attemptGeneration, valid)
                }
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                false
            } catch (e: Throwable) {
                GlassLog.w("ext override rollback ${e.javaClass.simpleName}")
                false
            }
            if (restored) {
                generation.incrementAndGet()
                GlassLog.i("ext override rolled back")
                runCatching { Yinli.refreshTrack() }
                return
            }
        }
        // No usable previous state, or restoring it failed. Re-check the track
        // and switch once more before clearing committed state and reloading
        // QQ's official source for this same song.
        if (!targetCurrent(ctx, state, attemptGeneration, valid)) {
            releaseAttempt(ctx, newMedia, newToken)
            GlassLog.i("ext override rollback abandoned")
            return
        }
        val cleared = synchronized(stateLock) {
            if (!songStillTarget(ctx, state)) {
                false
            } else {
                clearState(ctx)
                true
            }
        }
        if (!cleared) {
            releaseAttempt(ctx, newMedia, newToken)
            return
        }
        clearBinding()
        if (songStillTarget(ctx, state)) reloadCurrent(ctx)
        runCatching { Yinli.refreshTrack() }
    }

    private fun safeValid(valid: () -> Boolean): Boolean = runCatching { valid() }.getOrDefault(false)

    /** Full guard for a pending attempt before commit / during its acknowledgement wait. */
    private fun attemptCurrent(
        ctx: Context,
        state: State,
        attemptGeneration: Long,
        valid: () -> Boolean,
    ): Boolean {
        val song = runCatching { currentSong(ctx.classLoader) }.getOrNull() ?: return false
        return ExtOverrideRules.attemptCurrent(
            expectedGeneration = attemptGeneration,
            currentGeneration = generation.get(),
            enabled = Yinli.enabled(ExtKeys.ON),
            valid = safeValid(valid),
            sameTrack = matches(state, song),
            samePath = pathMatches(state, song, null),
            pendingMatches = read(pendingFile(ctx))?.token == state.token,
        )
    }

    /** Guard after this attempt's pending file was removed, before restoring/clearing. */
    private fun targetCurrent(
        ctx: Context,
        state: State,
        attemptGeneration: Long,
        valid: () -> Boolean,
    ): Boolean {
        val song = runCatching { currentSong(ctx.classLoader) }.getOrNull() ?: return false
        return ExtOverrideRules.targetCurrent(
            expectedGeneration = attemptGeneration,
            currentGeneration = generation.get(),
            enabled = Yinli.enabled(ExtKeys.ON),
            valid = safeValid(valid),
            sameTrack = matches(state, song),
            samePath = pathMatches(state, song, null),
        )
    }

    /** Guard while waiting for a previous committed state to be acknowledged. */
    private fun restoreCurrent(
        ctx: Context,
        previous: State,
        attemptGeneration: Long,
        valid: () -> Boolean,
    ): Boolean {
        if (!Yinli.enabled(ExtKeys.ON) || !safeValid(valid)) return false
        if (generation.get() != attemptGeneration) return false
        val song = runCatching { currentSong(ctx.classLoader) }.getOrNull() ?: return false
        return matches(previous, song) && pathMatches(previous, song, null)
    }

    /** Used after clearState bumped generation, when caller validity is expected to be false. */
    private fun songStillTarget(ctx: Context, state: State): Boolean {
        if (!Yinli.enabled(ExtKeys.ON)) return false
        val song = runCatching { currentSong(ctx.classLoader) }.getOrNull() ?: return false
        return matches(state, song) && pathMatches(state, song, null)
    }

    /** Removes only resources owned by this attempt; never deletes a newer pending/committed state. */
    private fun releaseAttempt(ctx: Context, media: File?, token: String) {
        if (token.isNotEmpty()) deleteAck(ctx, token)
        if (media != null && read(stateFile(ctx))?.media != media.absolutePath) {
            ExtDownload.discard(ctx, media)
        }
        synchronized(stateLock) {
            if (read(pendingFile(ctx))?.token == token) runCatching { pendingFile(ctx).delete() }
        }
    }

    /** Removes this still-current attempt's pending file and unused new resources. */
    private fun dropAttemptResources(ctx: Context, media: File?, token: String) {
        if (token.isNotEmpty()) deleteAck(ctx, token)
        if (media != null && read(stateFile(ctx))?.media != media.absolutePath) {
            ExtDownload.discard(ctx, media)
        }
        synchronized(stateLock) {
            val pending = read(pendingFile(ctx))
            if (pending == null || pending.token == token) runCatching { pendingFile(ctx).delete() }
            runCatching { legacyAppliedFile(ctx).delete() }
        }
    }

    /**
     * Called from the player service for a data-source request. Returns a verified
     * binding when this request belongs to the current committed state or to a
     * live pending activation; otherwise the caller keeps QQ's original source.
     */
    @JvmStatic fun prepare(ctx: Context?, cl: ClassLoader, raw: String?, player: Any?): ExtAttachRules.Selection {
        return runCatching {
            val binding = match(ctx, cl, raw, player) ?: return ExtAttachRules.original()
            ExtAttachRules.prepare(binding,
                { CloudStream.overrideFactory(ctx, cl, binding) },
                { match(ctx, cl, raw, player, binding.token) },
                { SystemClock.elapsedRealtime() })
        }.onFailure { GlassLog.w("ext override prepare ${it.javaClass.simpleName}") }
            .getOrElse { ExtAttachRules.original() }
    }

    private fun match(ctx: Context?, cl: ClassLoader, raw: String?, player: Any?, expected: String? = null): Binding? {
        if (ctx == null) return null
        if (!Yinli.enabled(ExtKeys.ON)) {
            if (read(stateFile(ctx)) != null || read(pendingFile(ctx)) != null) {
                GlassLog.w("ext override match off")
            }
            return null
        }
        val pendingRaw = read(pendingFile(ctx))
        val pending = pendingRaw?.takeIf { pendingActive(ctx, it) }
        if (pendingRaw != null && pending == null) {
            GlassLog.w(
                "ext override pending ignored owner=${pendingRaw.ownerPid} " +
                    "age=${SystemClock.elapsedRealtime() - pendingRaw.startedAt}",
            )
        }
        val state = pending ?: read(stateFile(ctx)) ?: run {
            if (expected == null) clearBinding()
            return null
        }
        if (expected != null && expected != state.token) return null
        val song = currentSong(cl) ?: run {
            GlassLog.w("ext override match song unavailable")
            return null
        }
        if (!matches(state, song)) {
            GlassLog.w("ext override match track state=${state.title} current=${Songs.title(song).orEmpty()}")
            return null
        }
        if (!pathMatches(state, song, raw)) {
            GlassLog.w("ext override match path")
            return null
        }
        val marker = ExtTicket.marker(ctx.cacheDir, state.ticket) ?: run {
            GlassLog.w("ext override match marker")
            return null
        }
        if (!marker.isFile) return null
        val media = if (state.mode == MODE_STREAM) {
            if (!CloudStream.remoteSourceAvailable(cl)) {
                GlassLog.w("ext override match stream unavailable")
                return null
            }
            null
        } else {
            val file = File(state.media)
            if (!owned(ctx, file) || file.length() != state.mediaSize) {
                GlassLog.w("ext override match media len=${file.length()} expect=${state.mediaSize}")
                return null
            }
            file
        }
        if (player != null) {
            synchronized(playerLock) {
                if (expected != null && (boundToken != expected || boundPlayer?.get() !== player)) return null
                if (boundToken != state.token) {
                    boundPlayer = WeakReference(player)
                    boundToken = state.token
                } else {
                    val bound = boundPlayer?.get()
                    if (bound == null) boundPlayer = WeakReference(player)
                    else if (bound !== player) {
                        GlassLog.w("ext override match player")
                        return null
                    }
                }
            }
        }
        val deadline = if (pending != null) pending.startedAt + APPLY_TIMEOUT_MS else Long.MAX_VALUE
        return Binding(state.mode == MODE_STREAM, media, marker, state.token, deadline)
    }

    private fun pathMatches(state: State, song: Any, raw: String?): Boolean {
        if (state.raw.isEmpty()) return true
        val current = ExtOverrideRules.normalizeLocalPath(Songs.path(song)) ?: return false
        if (current != state.raw) return false
        if (raw != null && ExtOverrideRules.normalizeLocalPath(raw) != state.raw) return false
        return true
    }

    private fun pendingActive(ctx: Context, state: State): Boolean {
        if (state.startedAt <= 0L || state.ownerPid <= 0) return false
        val age = SystemClock.elapsedRealtime() - state.startedAt
        if (age !in 0..PENDING_TTL_MS) return false
        if (state.ownerPid == Process.myPid()) return true
        // getRunningAppProcesses only exposes this app's own processes; the player
        // service and QQ main process therefore see each other here.
        val running = runCatching {
            ctx.getSystemService(ActivityManager::class.java)
                ?.runningAppProcesses
                ?.any { it.pid == state.ownerPid } == true
        }.getOrDefault(false)
        if (running) return true
        // Some ROMs restrict process enumeration; accept only a freshly heartbeated
        // pending file as a narrow fallback (the owner touches it during waitApplied).
        val ageMs = runCatching { System.currentTimeMillis() - pendingFile(ctx).lastModified() }.getOrDefault(Long.MAX_VALUE)
        return ageMs in 0..HEARTBEAT_MS
    }

    /**
     * Acknowledge that the hook actually attached an override factory to the player.
     * The ack file is unique to the attempt, and only the current pending/committed
     * attempt may create it. A late hook from an old attempt cannot touch it.
     */
    @JvmStatic fun markApplied(ctx: Context?, binding: Binding?) {
        if (ctx == null || binding == null) return
        // Acknowledging is best-effort after the host has already succeeded; a
        // filesystem error here must not turn success into a host retry.
        runCatching {
            val pending = read(pendingFile(ctx))?.takeIf { pendingActive(ctx, it) }
            val current = pending ?: read(stateFile(ctx)) ?: return@runCatching
            if (current.token != binding.token) return@runCatching
            ackFile(ctx, binding.token).store(binding.token.toByteArray(Charsets.UTF_8))
        }
    }

    private fun waitAck(ctx: Context, token: String, guard: () -> Boolean): Boolean {
        val file = ackFile(ctx, token)
        val deadline = SystemClock.elapsedRealtime() + APPLY_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            if (!guard()) return false
            // Heartbeat for ROMs where cross-process liveness enumeration is restricted.
            runCatching {
                val pending = pendingFile(ctx)
                if (pending.isFile) pending.setLastModified(System.currentTimeMillis())
            }
            val text = runCatching { if (file.isFile) file.readText() else null }.getOrNull()
            if (ExtOverrideRules.matchesApplied(text, token) && guard()) return true
            Thread.sleep(60L)
        }
        return false
    }

    private fun matches(state: State, song: Any): Boolean {
        val id = runCatching { Yinli.identify(song) }.getOrDefault("")
        if (state.track.isNotEmpty() && id == state.track) return true
        if (state.title.isBlank() || Songs.title(song) != state.title || Songs.artist(song) != state.artist) {
            return false
        }
        val album = Songs.album(song).orEmpty()
        if (state.album.isNotBlank() && album.isNotBlank() && album != state.album) return false
        val ms = Songs.duration(song)
        if (state.ms > 0L && ms > 0L && kotlin.math.abs(ms - state.ms) > 3000L) return false
        return true
    }

    private fun currentSong(cl: ClassLoader): Any? {
        val t = Yinli.targets() ?: return null
        return runCatching {
            val api = cl.loadClass(requireNotNull(t.playEnvClass))
                .getMethod(requireNotNull(t.playEnvMethod)).invoke(null) ?: return null
            val type = cl.loadClass(requireNotNull(t.playApiClass))
            if (!type.isInstance(api)) return null
            type.getMethod(requireNotNull(t.playSongMethod)).invoke(api)
        }.getOrNull()
    }

    /** Re-prepares the current queue position without changing the queue. */
    private fun reloadCurrent(ctx: Context): Boolean {
        val t = Yinli.targets() ?: return false
        return runCatching {
            val cl = ctx.classLoader
            val api = cl.loadClass(requireNotNull(t.playEnvClass))
                .getMethod(requireNotNull(t.playEnvMethod)).invoke(null) ?: return false
            val type = cl.loadClass(requireNotNull(t.playApiClass))
            if (!type.isInstance(api)) return false
            val position = type.getMethod("getPlayPosition").invoke(api) as? Int ?: return false
            if (position < 0) return false
            val extraType = cl.loadClass(EXTRA_CLASS)
            val extra = extraType.getConstructor().newInstance()
            val code = type.getMethod("playMusic", Int::class.javaPrimitiveType, extraType)
                .invoke(api, position, extra) as? Int
            code == 0
        }.getOrDefault(false)
    }

    private fun read(file: File): State? {
        if (!file.isFile || file.length() !in 1..MAX_BYTES.toLong()) return null
        val json = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return null
        if (json.optInt("v") != VERSION) return null
        val state = State(
            track = json.txt("track").take(160),
            title = json.txt("title").take(240),
            artist = json.txt("artist").take(240),
            album = json.txt("album").take(240),
            ms = json.optLong("ms"),
            ticket = json.txt("ticket"),
            mode = json.txt("mode"),
            token = json.txt("token").take(64),
            media = json.txt("media"),
            mediaSize = json.optLong("mediaSize"),
            raw = json.txt("raw"),
            sourceName = json.txt("sourceName").take(80),
            startedAt = json.optLong("startedAt"),
            ownerPid = json.optInt("ownerPid"),
        )
        val valid = state.ticket.isNotEmpty() && state.token.isNotEmpty() &&
            (state.mode == MODE_STREAM || (state.mode == MODE_FILE && state.media.isNotEmpty() && state.mediaSize > 0L)) &&
            (state.track.isNotEmpty() || state.title.isNotEmpty())
        return state.takeIf { valid }
    }

    private fun write(file: File, state: State): Boolean = runCatching {
        val json = JSONObject()
            .put("v", VERSION)
            .put("track", state.track)
            .put("title", state.title)
            .put("artist", state.artist)
            .put("album", state.album)
            .put("ms", state.ms)
            .put("ticket", state.ticket)
            .put("mode", state.mode)
            .put("token", state.token)
            .put("media", state.media)
            .put("mediaSize", state.mediaSize)
            .put("raw", state.raw)
            .put("sourceName", state.sourceName)
            .put("startedAt", state.startedAt)
            .put("ownerPid", state.ownerPid)
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_BYTES)
        file.store(bytes)
        true
    }.getOrDefault(false)
}
