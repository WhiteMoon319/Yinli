package io.github.whitemoon319.yinli

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Method
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Replaces a QQ track that cannot play with a playable audio from an extension source.
 *
 * Only runs in the QQ main process, and only when extOn + extReplace + at least one
 * enabled source are configured. Replacement swaps the audio data source in place
 * (see [ExtOverride]); no queue entry is added. The trigger is deliberately conservative:
 * a user pause (state 5/501, or an interruption source) cancels the current track for
 * good, and a track that ever reached PLAYING (state 4) is never replaced. State
 * transitions are logged (state/from/pos only) so the thresholds can be tuned on a device.
 */
// Process-lifetime controller; [app] is always the application context.
@SuppressLint("StaticFieldLeak")
internal object ExtAuto {
    // ---- tunables, in milliseconds ----
    /** Sampling period; doubled in QQ's battery saver mode. */
    private const val SAMPLE_MS = 400L
    private const val SAMPLE_ECO_MS = 800L
    /** A new track gets this long to start before a non-preparing state counts as stuck. */
    private const val STUCK_AT_MS = 3500L
    /** Ignore the first moments after onSong: QQ may still report the previous track's state. */
    private const val SETTLE_MS = 600L
    /** A track still "preparing" with zero progress after this long is considered stalled. */
    private const val PREPARE_STUCK_MS = 10_000L
    /** Playback progress (getCurrTime) must still be below this to count as "never started". */
    private const val MAX_POS_MS = 1200L
    /** Minimum gap between two automatic triggers. */
    private const val MIN_GAP_MS = 1500L
    /** Tracks this short are prompt tones, not songs. */
    private const val MIN_TRACK_MS = 3000L
    /** QQ state values. 4 = playing, 5/501 = paused, 0..3 and 1003 = preparing/transition. */
    private const val PLAYING = 4
    private const val PAUSED = 5
    private const val PAUSED_ALT = 501
    private const val PREPARED = 1003
    /** Known error codes that may trigger earlier than STUCK_AT_MS; empty until observed on a device. */
    private val EARLY_ERROR_STATES = emptySet<Int>()
    private const val EARLY_ERROR_MS = 1200L
    /** Opt-in: also replace a track that reported PLAYING but never advanced past MAX_POS_MS. */
    private const val REPLACE_AFTER_BRIEF_PLAY = false

    private val main = Handler(Looper.getMainLooper())
    private val stateLock = Any()
    private val samplerLock = Any()

    @Volatile private var app: Context? = null
    @Volatile private var stopped = true
    /** extOn && extReplace && at least one enabled source. */
    @Volatile private var auto = false
    @Volatile private var quality = ExtQuality.HIGH
    @Volatile private var scheduler: ScheduledExecutorService? = null
    @Volatile private var autoWorker: java.util.concurrent.ExecutorService? = null
    @Volatile private var lastSong: Any? = null
    @Volatile private var bridge: Bridge? = null

    // ---- state of the current QQ track (guarded by stateLock) ----
    private var key = ""
    private var title = ""
    private var artist = ""
    private var album = ""
    private var ms = 0L
    private var startedAt = 0L
    private var sampling = false
    private var sawPlaying = false
    private var sawPaused = false
    private var interrupted = false
    private var attempted = false
    private var probed = false
    private var lastState = -1
    private var lastFrom = -1
    private var lastTriggerAt = 0L
    private val attemptedKeys = LinkedHashSet<String>()

    /** Reflective handles on QQ's playback API. */
    private class Bridge(
        val api: Any,
        val state: Method,
        val from: Method,
        val time: Method,
        val song: Method,
        val interruptions: Set<Int>,
    )

    /** Pure trigger rule; kept separate so it is easy to reason about and tune. */
    internal data class Sample(
        val state: Int,
        val from: Int,
        val pos: Long,
        val elapsed: Long,
        val sawPlaying: Boolean,
        val sawPaused: Boolean,
        val interrupted: Boolean,
    )

    internal fun decision(s: Sample): String? {
        // A pause or an audio-focus/noisy/ring interruption is a user/phone action, never a failure.
        if (s.interrupted || s.sawPaused) return null
        if (s.state == PAUSED || s.state == PAUSED_ALT) return null
        // Only replace when playback never advanced. A negative position means "unknown".
        val progress = if (s.pos < 0L) 0L else s.pos
        if (progress >= MAX_POS_MS) return null
        if (s.sawPlaying || s.state == PLAYING) {
            // The track actually played; whatever QQ does afterwards is not ours to replace
            // unless the lead explicitly opts into the brief-play heuristic after device testing.
            if (!REPLACE_AFTER_BRIEF_PLAY || s.state == PLAYING) return null
            return if (s.elapsed >= STUCK_AT_MS) "brief-play" else null
        }
        if (s.state in EARLY_ERROR_STATES && s.elapsed >= EARLY_ERROR_MS) return "error=${s.state}"
        val preparing = s.state in 0..3 || s.state == PREPARED
        if (!preparing) {
            // Idle/stopped/error/unknown while no audio came out: the 3.5s rule.
            return if (s.elapsed >= STUCK_AT_MS) "state=${s.state}" else null
        }
        return if (s.elapsed >= PREPARE_STUCK_MS) "preparing" else null
    }

    // ---- lifecycle ----

    /** Called once from Yinli.attach (main process) after the first config load. */
    fun start(ctx: Context) {
        app = ctx.applicationContext
        stopped = false
        if (auto) startSampler()
    }

    /** Called from Yinli.close: stop sampling, cancel searches, release the JS runtime. */
    fun stop() {
        stopped = true
        auto = false
        stopSampler()
        synchronized(samplerLock) {
            autoWorker?.shutdownNow(); autoWorker = null
        }
        synchronized(stateLock) {
            sampling = false
            key = ""
            title = ""; artist = ""; album = ""; ms = 0L
            attemptedKeys.clear()
            lastTriggerAt = 0L
        }
        bridge = null
        lastSong = null
        runCatching { ExtCatalog.cancel() }
        runCatching { ExtRuntimeApi.close() }
    }

    /** Called from Yinli.reload on every config change, regardless of the refresh mode. */
    fun onConfig(config: JSONObject) {
        val on = config.enabled(ExtKeys.ON)
        val replace = config.enabled(ExtKeys.REPLACE)
        val source = extSourcesFrom(config).any { it.enabled }
        quality = ExtQuality.of(config.txt(ExtKeys.QUALITY))
        auto = on && replace && source
        if (auto && !stopped) startSampler() else stopSampler()
        if (!on && !stopped) {
            val ctx = app ?: Yinli.streamContext()
            if (ctx != null) runCatching { ExtOverride.onConfig(ctx, false) }
        }
    }

    private fun startSampler() {
        synchronized(samplerLock) {
            if (stopped || !auto) return
            val existing = scheduler
            if (existing != null && !existing.isShutdown) return
            val executor = Executors.newSingleThreadScheduledExecutor { r ->
                Thread(r, "YinliExtAuto").apply { isDaemon = true }
            }
            scheduler = executor
            lastSong = null
            val interval = if (Yinli.enabled("eco")) SAMPLE_ECO_MS else SAMPLE_MS
            executor.scheduleWithFixedDelay(
                { runCatching { tick() }.onFailure { GlassLog.w("ext auto tick ${it.javaClass.simpleName}") } },
                interval, interval, TimeUnit.MILLISECONDS,
            )
        }
    }

    private fun stopSampler() {
        synchronized(samplerLock) {
            scheduler?.shutdownNow()
            scheduler = null
        }
    }

    // ---- current track ----

    /** Called from Yinli.onSong (main process) and as a fallback from the sampler. */
    fun onSong(song: Any?) {
        if (song == null || stopped) return
        lastSong = song
        adopt(song)
    }

    private fun adopt(song: Any?) {
        if (song == null || stopped) return
        val id = runCatching { Yinli.identify(song) }.getOrNull().orEmpty()
        if (id.isEmpty()) return
        val path = runCatching { Songs.path(song) }.getOrNull()
        val own = ExtPaths.isLibrary(path) ||
            (path?.isNotEmpty() == true && runCatching { File(path).isFile }.getOrDefault(false))
        val t = runCatching { Songs.title(song) }.getOrNull().orEmpty()
        val a = runCatching { Songs.artist(song) }.getOrNull().orEmpty()
        val al = runCatching { Songs.album(song) }.getOrNull().orEmpty()
        val d = runCatching { Songs.duration(song) }.getOrNull() ?: 0L
        val now = SystemClock.elapsedRealtime()
        synchronized(stateLock) {
            if (id == key && sampling) {
                // QQ refreshes minibar artwork for the same track several times; keep the window.
                return
            }
            key = id
            title = t; artist = a; album = al; ms = d
            startedAt = now
            sawPlaying = false; sawPaused = false; interrupted = false
            attempted = attemptedKeys.contains(id)
            probed = false
            lastState = -1; lastFrom = -1
            sampling = !own && t.isNotBlank() && (d == 0L || d > MIN_TRACK_MS)
            if (!sampling) GlassLog.i("ext auto skip own=$own short=${d in 1..MIN_TRACK_MS} blank=${t.isBlank()}")
        }
    }

    private fun bridge(ctx: Context, t: Targets): Bridge? {
        bridge?.let { return it }
        return synchronized(stateLock) {
            bridge ?: runCatching {
                val loader = ctx.classLoader
                val api = loader.loadClass(requireNotNull(t.playEnvClass))
                    .getMethod(requireNotNull(t.playEnvMethod)).invoke(null) ?: return@runCatching null
                val type = loader.loadClass(requireNotNull(t.playApiClass))
                if (!type.isInstance(api)) return@runCatching null
                val source = loader.loadClass(requireNotNull(t.seekSourceClass))
                val value = source.getField(requireNotNull(t.seekValueField))
                val interruptions = listOf("FROM_AUDIOFOCUS", "FROM_BECOMING_NOISY", "FROM_RING").mapNotNull { name ->
                    runCatching { value.getInt(source.getField(name).get(null)) }.getOrNull()
                }.toSet()
                Bridge(
                    api, type.getMethod("getPlayState"), type.getMethod("getActionFrom"),
                    type.getMethod("getCurrTime"), type.getMethod(requireNotNull(t.playSongMethod)), interruptions,
                )
            }.getOrNull()?.also { bridge = it }
        }
    }

    // ---- sampling ----

    private fun tick() {
        if (stopped || !auto || Yinli.stopped) return
        val ctx = app ?: return
        if (!runCatching { ExtCatalog.enabled() }.getOrDefault(false)) return
        val t = Yinli.targets() ?: return
        val b = bridge(ctx, t) ?: return
        val state = runCatching { b.state.invoke(b.api) as? Int }.getOrNull() ?: return
        val from = runCatching { b.from.invoke(b.api) as? Int }.getOrNull() ?: -1
        val pos = runCatching { b.time.invoke(b.api) as? Long }.getOrNull() ?: -1L
        val playing = runCatching { b.song.invoke(b.api) }.getOrNull()
        if (playing != null && playing !== lastSong) {
            lastSong = playing
            adopt(playing)
        }
        val now = SystemClock.elapsedRealtime()
        var trigger: String? = null
        var triggerKey = ""
        var query: ExtQuery? = null
        var triggerElapsed = 0L
        var triggerGeneration = 0L
        synchronized(stateLock) {
            if (!sampling) return
            val elapsed = now - startedAt
            if (from in b.interruptions) interrupted = true
            if (elapsed < SETTLE_MS) return
            if (state == PLAYING) sawPlaying = true
            if (state == PAUSED || state == PAUSED_ALT) sawPaused = true
            if (state != lastState || from != lastFrom) {
                // Log state transitions only: no URL, no query text.
                GlassLog.i("ext auto sample state=$state from=$from pos=$pos elapsed=$elapsed")
                lastState = state; lastFrom = from
            }
            val sample = Sample(state, from, pos, elapsed, sawPlaying, sawPaused, interrupted)
            if (!probed && elapsed >= STUCK_AT_MS) {
                probed = true
                GlassLog.i("ext auto sample state=$state from=$from pos=$pos elapsed=$elapsed playing=$sawPlaying paused=$sawPaused")
            }
            // The user is choosing a source manually; do not race the picker or consume
            // this track's single automatic attempt while the panel is open.
            if (ExtPicker.isOpen()) return
            if (attempted) return
            val reason = decision(sample) ?: return
            if (now - lastTriggerAt < MIN_GAP_MS) return
            val k = key
            if (k.isEmpty() || k in attemptedKeys) {
                attempted = true
                return
            }
            attempted = true
            attemptedKeys.add(k)
            while (attemptedKeys.size > 64) attemptedKeys.remove(attemptedKeys.first())
            lastTriggerAt = now
            trigger = reason
            triggerKey = k
            query = ExtQuery(title, artist, album, ms)
            triggerElapsed = elapsed
            triggerGeneration = ExtOverride.generation()
        }
        val reason = trigger ?: return
        val k = triggerKey
        val q = query ?: return
        val worker = synchronized(samplerLock) {
            if (stopped) return
            autoWorker ?: runCatching {
                Executors.newSingleThreadExecutor { r -> Thread(r, "YinliExtAutoRun").apply { isDaemon = true } }
            }.getOrNull()?.also { autoWorker = it }
        } ?: return
        if (worker.isShutdown) return
        GlassLog.i("ext auto trigger reason=$reason ms=$triggerElapsed")
        worker.execute { runAuto(ctx, k, q, quality, reason, triggerGeneration) }
    }

    /** True while the user is still on the same track and has not paused it. */
    private fun current(key: String): Boolean {
        val same = synchronized(stateLock) { this.key == key && !sawPaused && !interrupted }
        return same && auto && !stopped && !Yinli.stopped &&
            Yinli.enabled(ExtKeys.ON) && Yinli.enabled(ExtKeys.REPLACE) && !ExtPicker.isOpen()
    }

    private fun runAuto(
        ctx: Context,
        key: String,
        query: ExtQuery,
        quality: ExtQuality,
        reason: String,
        generation: Long,
    ) {
        val started = SystemClock.elapsedRealtime()
        val valid = { current(key) && ExtOverride.generation() == generation }
        val result = try {
            ExtCatalog.searchAndResolve(query, quality, 12000, valid) { message -> if (valid()) toast(message) }
        } catch (e: Throwable) {
            GlassLog.w("ext auto search ${e.javaClass.simpleName}")
            ExtPlayResult(error = "扩展音源搜索失败")
        }
        if (!valid()) {
            GlassLog.i("ext auto cancelled ms=${SystemClock.elapsedRealtime() - started}")
            return
        }
        val candidate = result.candidate
        val resolved = result.resolved
        if (candidate == null || resolved == null) {
            GlassLog.i("ext auto result=none reason=$reason error=${result.error.take(60)} ms=${SystemClock.elapsedRealtime() - started}")
            // QQ could not play this track and no extension source produced a usable version.
            toast("QQ 音乐无法播放此歌曲，扩展音源也未找到可用版本", true)
            return
        }
        when (val played = ExtPlayer.play(ctx, candidate, quality, valid, { message -> if (valid()) toast(message) })) {
            is ExtPlayer.Result.Playing -> {
                GlassLog.i("ext auto result=playing source=${candidate.sourceId} ms=${SystemClock.elapsedRealtime() - started}")
                main.post { runCatching { ExtPicker.dismissActive() } }
                toast("已用「${played.sourceName.ifBlank { candidate.sourceName }}」替换播放", true)
            }
            is ExtPlayer.Result.Failed -> {
                GlassLog.i("ext auto result=failed ms=${SystemClock.elapsedRealtime() - started}")
                toast("自动替换失败：${played.message}", true)
            }
        }
    }

    private fun toast(message: String, long: Boolean = false) {
        if (message.isBlank()) return
        val ctx = app?.applicationContext ?: return
        main.post { runCatching { Toast.makeText(ctx, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show() } }
    }
}
