package io.github.whitemoon319.yinli

import android.app.Application
import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hchen.superlyricapi.model.Line
import io.github.whitemoon319.yinli.glass.GlassNavOverlay
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max

internal data class Track(val key: String = "", val title: String = "", val artist: String = "", val album: String = "",
                          val duration: Long = 0, val audio: String = "", val cover: Bitmap? = null,
                          val accent: Int = 0xff36c69b.toInt(), val lines: List<Line> = emptyList(), val lyricsStatus: String = "正在读取歌词…",
                          val hostTitle: String = title, val hostArtist: String = artist,
                          val artSource: ArtworkSource = ArtworkSource.SONG, val sourceName: String = "")

/** One instance per QQ Music process. The settings app owns edits, QQ Music owns its own cache. */
internal object Yinli {
    @Volatile private var context: Application? = null
    @Volatile var config = JSONObject()
        private set
    var style by mutableStateOf(JSONObject())
        private set
    var track by mutableStateOf(Track())
        private set
    @Volatile var stopped = false
        private set
    private var primary = false
    private var capabilities = ""
    private var tabNames = ""
    private var topNames = ""
    private var version = ""
    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "YinliStore").apply { isDaemon = true } }
    private val downloads = Executors.newSingleThreadExecutor { r -> Thread(r, "YinliCover").apply { isDaemon = true } }
    @Volatile private var activeId = ""
    @Volatile private var songRef: Any? = null
    @Volatile private var ready = false
    @Volatile private var connected = false
    @Volatile private var currentJob: java.util.concurrent.Future<*>? = null
    private val matches = Executors.newSingleThreadExecutor { r -> Thread(r,"YinliAutoMatch").apply { isDaemon=true } }
    private val matching = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val checkCurrent = Runnable { async { songRef?.let { completeLyrics(it) } } }
    private var recentReport = ""
    // Extension streams have no embedded artwork and QQ cannot look up a cover for the
    // synthetic local track. Remember covers by title/artist so a manual or automatic
    // source switch can keep showing the original QQ song's artwork.
    private val inheritedCovers = object : LinkedHashMap<String, Bitmap>(8, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?) = size > 4
    }
    private fun coverKey(title: String, artist: String) =
        title.trim().lowercase(java.util.Locale.ROOT) + "\u0000" + artist.trim().lowercase(java.util.Locale.ROOT)
    private fun rememberCover(title: String, artist: String, cover: Bitmap?) {
        if (title.isBlank() || cover == null || cover.isRecycled || !cover.hasArtPixels()) return
        synchronized(inheritedCovers) { inheritedCovers[coverKey(title, artist)] = cover }
    }
    private fun inheritedCover(title: String, artist: String): Bitmap? {
        if (title.isBlank()) return null
        return synchronized(inheritedCovers) {
            inheritedCovers[coverKey(title, artist)]?.takeIf { !it.isRecycled && it.hasArtPixels() }
        }
    }
    private var reloadRetryDelay = 0L
    @Volatile private var targets: Targets? = null
    @JvmStatic fun targets(): Targets? = targets
    private val likeQuery by lazy {
        val loader = requireNotNull(context).classLoader
        val t = requireNotNull(targets)
        val type = loader.loadClass(requireNotNull(t.likeInteractorClass))
        val name = requireNotNull(t.likeInteractorMethod)
        type.getDeclaredConstructor().newInstance() to type.getDeclaredMethod(name,loader.loadClass(requireNotNull(t.songInfoClass))).apply { isAccessible=true }
    }
    fun streamTrack(id:String)=id.isNotEmpty() && activeId==id && songRef?.let { ExtPaths.isNeStream(Songs.path(it)) }==true
    fun extStream(id:String)=id.isNotEmpty() && activeId==id && songRef?.let { ExtPaths.isExtStream(Songs.path(it)) }==true
    /** Reloads only the current track metadata after an in-place audio-source change. */
    @JvmStatic fun refreshTrack() {
        if (!primary || stopped) return
        main.post { if (!stopped) songRef?.let { loadTrack(it, true) } }
    }
    fun favoriteStream(id:String,shown:Boolean?,onlyAdd:Boolean,active:()->Boolean):CatalogFavorite.Result {
        val ctx=context ?: return CatalogFavorite.Result.STALE
        val ref=songRef ?: return CatalogFavorite.Result.STALE
        fun current()=!stopped && active() && streamTrack(id) && identify(ref)==id && playingSong()?.let { identify(it)==id }==true
        return runCatching { CatalogFavorite.submit(ctx,ref,shown,onlyAdd,::current) }
            .getOrElse { GlassLog.w("catalog favorite ${it.javaClass.simpleName}");CatalogFavorite.Result.UNKNOWN }
    }
    fun wasLiked(id:String):Boolean? = runCatching {
        val song=songRef ?: return null
        if (id!=activeId || id.isEmpty() || identify(song)!=id) return null
        // Extension streams are synthetic local entries and have no QQ/NetEase like record.
        if (extStream(id)) return@runCatching false
        if(streamTrack(id)) return@runCatching CatalogFavorite.port(requireNotNull(context).classLoader,song).liked()
        if (targets?.likeInteractorClass==null || ServiceProbe.isTestSong(song) || CatalogPlayer.isCurrent(track) || CatalogPlayer.owned(Songs.path(song))) return null
        val (instance,method)=likeQuery
        val value=method.invoke(instance,song) as Boolean
        if (songRef===song && activeId==id) value else null
    }.getOrNull()
    private val playEnvironment by lazy {
        val t = requireNotNull(targets)
        requireNotNull(context).classLoader.loadClass(requireNotNull(t.playEnvClass)).getMethod(requireNotNull(t.playEnvMethod))
    }
    private val getSong by lazy {
        val t = requireNotNull(targets)
        requireNotNull(context).classLoader.loadClass(requireNotNull(t.playApiClass)).getMethod(requireNotNull(t.playSongMethod))
    }
    private fun playingSong(): Any? = if (targets?.playApiClass == null) null else runCatching {
        getSong.invoke(playEnvironment.invoke(null))
    }.getOrNull()
    private var pendingPublish: Runnable? = null
    @JvmStatic fun retryPublish(song:Any, lyric:com.hchen.superlyricapi.model.Lyric) {
        if (stopped || !primary || !enabled("super")) return
        val id=identify(song)
        main.post {
            if (stopped) return@post
            pendingPublish?.let { main.removeCallbacks(it) }
            pendingPublish=Runnable {
                async {
                    val actual=playingSong() ?: return@async
                    if (!stopped && enabled("super") && id==activeId && id==identify(actual)) {
                        val result=com.hchen.superlyricapi.SuperLyric.publisher().publish(lyric)
                        GlassLog.i("SuperLyric retry · $result")
                    }
                }
            }.also { main.postDelayed(it,950L) }
        }
    }
    private var lastInfo = ""
    private val checking = java.util.concurrent.atomic.AtomicBoolean(false)
    private val replay = java.util.concurrent.atomic.AtomicBoolean(false)
    private val songObserver = object : ContentObserver(main) {
        override fun onChange(selfChange:Boolean, uri:Uri?) {
            if(uri?.pathSegments?.getOrNull(1)=="account") {
                val id=uri.lastPathSegment?.takeIf { it.length==36 } ?: return
                val ctx=context ?: return
                async {
                    val state=CloudSession.status { CloudSession.get(ctx) }
                    send("accountIndicator",id,Bundle().apply { putString("state",state.name) })
                }
            } else syncSong(uri?.lastPathSegment == "open")
        }
    }
    private fun syncSong(forceReport:Boolean) {
        if (stopped || !primary) return
        if (forceReport) replay.set(true)
        if (!checking.compareAndSet(false,true)) return
        async {
            try {
                val resend = replay.getAndSet(false)
                val before = songRef
                val actual = playingSong()?.takeIf { !Songs.title(it).isNullOrBlank() } ?: before ?: return@async
                if (songRef !== before || stopped) return@async
                val id = identify(actual)
                if (id != activeId || lastInfo.isEmpty() || json(lastInfo).txt("title")!=Songs.title(actual)) {
                    songRef = actual
                    loadTrack(actual,false)
                    GlassLog.i("playback sync · song changed")
                } else if (resend && track.key == id) {
                    report("song", lastInfo)
                    report("lyricState",JSONObject().put("key",id).put("text",track.lyricsStatus).toString())
                    GlassLog.i("playback sync · current song")
                }
            } finally {
                checking.set(false)
                if (replay.get()) syncSong(false)
            }
        }
    }
    fun requestCurrent() {
        if (stopped || !primary) return
        syncSong(false)
        main.removeCallbacks(checkCurrent); main.postDelayed(checkCurrent,450L)
    }
    private val cache = android.util.LruCache<String, String>(30)
    private val misses = android.util.LruCache<String, Long>(40)
    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            main.removeCallbacks(refresh)
            main.postDelayed(refresh, 100)
        }
    }
    private val refresh = Runnable { async { reload() } }
    @JvmStatic fun streamContext(): Context? = context
    @JvmStatic fun enabled(key: String) = config.enabled(key)
    @JvmStatic fun start(targets: Targets, mainProcess: Boolean) {
        this.targets = targets
        primary = mainProcess
        installLogSink(targets)
        capabilities = "歌词定位 ${if (targets.isCoreDiscovered) "完成" else "回退"} · 封面 ${targets.coverOuterMethods.size} 个入口" +
            " · 播放页 ${if (targets.playEnvClass != null && targets.likeInteractorClass != null && targets.serviceHolderClass != null) "发现" else "回退"}" +
            " · 设置 ${if(targets.has(Targets.Part.SETTINGS)) "发现" else "缺失"}" +
            " · 搜索 ${listOf(true,false).count { targets.searchReady(it) }}/2" +
            " · 队列 ${if(targets.queueReady()) "发现" else "缺失"}" +
            " · 文件源 ${if(targets.has(Targets.Part.STREAM)) "发现" else "缺失"}" +
            " · 收藏 ${if(targets.has(Targets.Part.FAVORITE)) "发现" else "缺失"}" +
            if (primary) " · 导航 ${targets.deskNavSelectMethod ?: "未找到"} · 控制器 ${targets.bottomPlayMainMethod ?: "未找到"}" else ""
        main.post { attach(0) }
    }
    private var sink: Utils.LogSink? = null
    private val pendingLogs = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private var logFlusher: java.util.Timer? = null
    private var logHeaderSent = false

    /** 把模块进程日志（含启动早期缓存）持续写入设置应用私有目录。 */
    private fun installLogSink(targets: Targets) {
        if (sink != null) return
        val tag = if (primary) "main" else "service"
        val header = buildString {
            appendLine("===== 音璃 ${BuildConfig.VERSION_NAME} · ${if (primary) "主进程" else "播放服务"} · " +
                java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date()))
            appendLine("发现: 歌词=${if (targets.isCoreDiscovered) "完成" else "回退"} 播放页=${targets.playEnvClass} " +
                "${targets.likeInteractorClass} ${targets.autoCloseClass} ${targets.queueDialogClass}")
        }
        val s = object : Utils.LogSink {
            override fun onLog(line: String) {
                // 设置进程不可达时（如 MIUI 自启动拦截）日志会暂存内存，限制上限避免堆积。
                while (pendingLogs.size >= 20_000) pendingLogs.poll()
                pendingLogs.add(line)
            }
        }
        sink = s
        val early = Utils.installSink(s)
        if (early.isNotBlank()) pendingLogs.add(early.trimEnd())
        logFlusher = java.util.Timer("YinliLog", true).also { timer ->
            timer.schedule(object : java.util.TimerTask() {
                override fun run() {
                    if (stopped || sink == null) return
                    // context 尚未就绪时不要消耗队列，等下一轮再写（保留启动早期的发现日志）。
                    val ctx = context ?: return
                    if (pendingLogs.isEmpty() && logHeaderSent) return
                    val sb = StringBuilder()
                    val taken = ArrayList<String>()
                    while (true) {
                        val line = pendingLogs.poll() ?: break
                        taken.add(line)
                        sb.append(line).append('\n')
                        if (sb.length > 120_000) break
                    }
                    val body = if (!logHeaderSent) header + sb else sb.toString()
                    val ok = runCatching {
                        ctx.contentResolver.call(configUri, "log", tag,
                            Bundle().apply { putByteArray("lines", body.toByteArray()) })
                        true
                    }.getOrDefault(false)
                    if (ok) logHeaderSent = true
                    else for (i in taken.indices.reversed()) pendingLogs.add(taken[i])
                }
            }, 1200L, 1500L)
        }
    }

    private fun attach(attempt: Int) {
        if (stopped) return
        val app = runCatching { Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? Application }.getOrNull()
        if (app == null) {
            if (attempt < 15) main.postDelayed({ attach(attempt + 1) }, 300)
            return
        }
        context = app
        if (primary) runCatching { ExtOverride.reset(app) }.onFailure { GlassLog.w("ext override reset $it") }
        if (primary) runCatching { HostUi.register(app) }.onFailure { GlassLog.w("UI init $it") }
        async {
            version = runCatching { app.packageManager.getPackageInfo(QQ, 0).versionName }.getOrNull().orEmpty()
            runCatching { app.contentResolver.registerContentObserver(configUri, false, observer) }.onFailure { GlassLog.w("settings observer $it") }
            if (primary) runCatching { app.contentResolver.registerContentObserver(currentUri,true,songObserver) }
                .onFailure { GlassLog.w("song observer $it") }
            reload()
            // Each QQ Music main-process cold start asks the settings app to refresh
            // URL/subscription sources once. The provider may still be starting after
            // an install/force-stop, so retry briefly; it only enqueues work.
            if (primary) {
                val token = "pid:${android.os.Process.myPid()}:${System.currentTimeMillis()}"
                var attempt = 0
                val notify = object : Runnable {
                    override fun run() {
                        if (stopped) return
                        val ok = runCatching {
                            app.contentResolver.call(configUri, "extHostStart", token, Bundle())
                        }.onFailure { if (attempt == 0) GlassLog.w("ext host start ${it.javaClass.simpleName}") }.isSuccess
                        if (!ok && ++attempt < 5 && !stopped) main.postDelayed(this, 1200L)
                    }
                }
                main.post(notify)
            }
            if (primary) runCatching { ExtAuto.start(app) }.onFailure { GlassLog.w("ext auto start ${it.javaClass.simpleName}") }
            if(primary) runCatching { CloudSession.restore(app) }
            runCatching { FavoriteLinks.start(app, primary) }.onFailure { GlassLog.w("favorite links startup ${it.javaClass.simpleName}") }
            if (primary) syncSong(true)
            repeatReport()
        }
    }
    private fun async(task: () -> Unit) {
        if (stopped) return
        runCatching { io.execute { if (!stopped) runCatching(task).onFailure { GlassLog.w("storage ${it.javaClass.simpleName}: ${it.message?.take(100)}") } } }
    }
    private fun send(method: String, key: String?, bundle: Bundle): Bundle? = context?.contentResolver?.call(configUri, method, key, bundle)
    private fun report(kind: String, data: String) {
        if (stopped) return
        runCatching { send("report", kind, Bundle().apply { putString("data", data) }) }
    }
    private fun repeatReport() {
        if (stopped) return
        report(if (primary) "main" else "service", JSONObject().put("time", System.currentTimeMillis()).put("version", version)
            .put("cap", capabilities).put("tabs", tabNames).put("top", topNames).toString())
    }
    fun reportTabs(names: String, top: Boolean = false) {
        if (names.isEmpty() || names == (if (top) topNames else tabNames)) return
        if (top) topNames = names else tabNames = names
        async { repeatReport() }
    }
    fun event(message: String) = async { report("event", "${android.text.format.DateFormat.format("MM-dd HH:mm", System.currentTimeMillis())}  $message") }
    private fun reload() {
        val c = context ?: return
        val raw = runCatching { send("options", null, Bundle())?.getString("data") }.onFailure { GlassLog.w("options read $it") }.getOrNull()
        if (raw == null) {
            if (!ready) {
                // Some ROMs suspend cross-app providers in the background. Keep the last
                // confirmed preferences, including an explicitly disabled network switch.
                val mirror = c.getSharedPreferences(if (primary) "yinli_main" else "yinli_service", Context.MODE_PRIVATE)
                config = json(mirror.getString("last",null))
                syncExt(c,config)
                ready=true;finishConfig()
                if (primary) songRef?.let { loadTrack(it,true) }
            }
            if (!stopped) {
                val wait = if (reloadRetryDelay == 0L) 4000L else minOf(30_000L, reloadRetryDelay * 2)
                reloadRetryDelay = wait
                if(!main.hasCallbacks(refresh)) main.postDelayed(refresh, wait)
            }
            return
        }
        reloadRetryDelay = 0L
        val newer = json(raw)
        val old = config
        if (connected && old.toString() == newer.toString()) return
        val refreshMode=if(connected) HostOptions.refresh(old,newer) else HostOptions.Refresh.FULL
        val homeOnly=connected && homeOptionsOnly(old,newer)
        val displayOnly=connected && SongOverrides.onlyDisplayChanged(old,newer)
        if (!connected) recentReport=""
        connected = true
        val mirror=c.getSharedPreferences(if (primary) "yinli_main" else "yinli_service", Context.MODE_PRIVATE)
        mirror.edit().putString("last",raw).apply()
        if(refreshMode!=HostOptions.Refresh.FULL) {
            config=newer
            syncExt(c,newer)
            if(refreshMode==HostOptions.Refresh.SOURCE) {
                if(primary) main.post {
                    if(!stopped) {
                        style=config
                        HostUi.refreshSourceEntry()
                        if(!newer.enabled(CatalogSearch.OPT) || !newer.enabled(CatalogPlayer.ALLOW)) {
                            CloudLogin.cancel()
                            if(!newer.enabled(CatalogSearch.OPT)) CloudSearch.clear() else CatalogPlayer.stop()
                        }
                    }
                }
            } else finishConfig()
            return
        }
        if (newer.optLong("retry")!=old.optLong("retry") || old.txt("sources")!=newer.txt("sources")) {
            misses.evictAll(); NeteaseClient.clearCache()
        }
        val pref = c.getSharedPreferences("yinli_storage", Context.MODE_PRIVATE)
        val clear = newer.optLong("clear")
        val cleared=clear > pref.getLong("cleared", 0)
        if (cleared) {
            for (dir in listOf("lyrics", "art")) File(c.filesDir, "yinli/$dir").deleteRecursively()
            File(c.cacheDir, "yinli_cover").deleteRecursively()
            pref.edit().putLong("cleared", clear).apply()
            cache.evictAll(); misses.evictAll(); NeteaseClient.clearCache()
        }
        val changes = (newer.keys().asSequence() + old.keys().asSequence()).filter { it.startsWith("cover.") || it.startsWith("manual.") }.toSet()
        for (field in changes) {
            val kind = field.substringBefore('.')
            val key = field.substringAfter('.')
            if (!validKey.matches(key)) continue
            val f = c.record(kind, key)
            if (!newer.has(field)) { f.delete(); continue }
            if (old.optLong(field) == newer.optLong(field) && f.isFile) continue
            runCatching {
                val bytes = c.contentResolver.openInputStream(Uri.parse("content://$AUTH/$kind/$key"))!!.use { it.readBytes() }
                if (bytes.size in 1..8500000) f.store(bytes)
            }.onFailure { GlassLog.w("$kind import failed ${it.javaClass.simpleName}") }
        }
        config = newer
        syncExt(c,newer)
        if(primary && (!newer.enabled(CatalogPlayer.ALLOW) || !newer.enabled(CatalogSearch.OPT))) main.post { CloudLogin.cancel();CatalogPlayer.stop() }
        if (primary && old.enabled(CatalogSearch.OPT) && !newer.enabled(CatalogSearch.OPT)) main.post { CloudSearch.clear() }
        ready = true
        if (homeOnly) {
            if (primary) main.post { if (!stopped) { style=config;HostUi.applyHomeOptions() } }
            return
        }
        CoverInjector.reset()
        val oldBinding = bindingKey(activeId, old)
        val newBinding = bindingKey(activeId, newer)
        val coverChanged = oldBinding != newBinding || newer.optLong("cover.$newBinding") != old.optLong("cover.$oldBinding") ||
            newer.enabled("covers") != old.enabled("covers")
        // A title, artist, album or offset edit refreshes the track in place. Rebuilding
        // HostShell here would close the inline player and lose the lyric position.
        if (displayOnly) {
            if (primary) main.post { if (!stopped) style=config }
        } else finishConfig()
        if (!enabled("network")) currentJob?.cancel(true)
        if (primary) {
            if (coverChanged) main.post { MinibarCoverInjector.reloadCurrent() }
            songRef?.let { loadTrack(it, true,coverChanged || cleared || newer.enabled("offline")!=old.enabled("offline")) }
        }
        GlassLog.i("settings connected main=$primary entries=${newer.length()}")
        repeatReport()
    }
    private fun finishConfig() {
        if (primary) main.post {
            if (!stopped) {
                style = config
                runCatching { GlassNavOverlay.reconfigure(); HostUi.applyOptions() }.onFailure { GlassLog.w("style $it") }
            }
        }
    }
    /** Extension sources follow every config snapshot in every QQ process; the player process refreshes tickets. */
    private fun syncExt(c:Context,config:JSONObject) {
        runCatching { ExtCatalog.configure(c,config) }.onFailure { GlassLog.w("ext configure ${it.javaClass.simpleName}") }
        if (primary) runCatching { ExtAuto.onConfig(config) }.onFailure { GlassLog.w("ext auto config ${it.javaClass.simpleName}") }
    }
    fun configReady() = ready
    fun retry() { if (!stopped && !main.hasCallbacks(refresh)) main.postDelayed(refresh, 250) }
    @JvmStatic fun close() {
        stopped = true
        logFlusher?.cancel(); logFlusher = null
        sink?.let { Utils.clearSink(it) }; sink = null
        main.removeCallbacksAndMessages(null)
        runCatching { context?.contentResolver?.unregisterContentObserver(observer) }
        if (primary) runCatching { context?.contentResolver?.unregisterContentObserver(songObserver) }
        if (primary) main.post { runCatching { CloudSearch.clear(true) };runCatching { HostSettings.close() };runCatching { HostUi.close() }; track = Track() }
        FavoriteLinks.close()
        runCatching { ExtAuto.stop() }.onFailure { GlassLog.w("ext stop ${it.javaClass.simpleName}") }
        synchronized(inheritedCovers) { inheritedCovers.clear() }
        io.shutdownNow(); downloads.shutdownNow(); matches.shutdownNow()
    }
    private val recordingKeys = android.util.LruCache<String, String>(512)
    private fun resolveRecording(song: Any, id: String): String? {
        val path = Songs.path(song)
        if (!ExtPaths.isNeStream(path)) return null
        recordingKeys.get(id)?.let { return it }
        val ctx = context ?: return null
        val recording = CloudSession.recording(ctx, path) ?: return null
        return RecordingBindings.portable(recording).also { recordingKeys.put(id, it) }
    }
    fun bindingKey(id: String, options: JSONObject = config): String =
        RecordingBindings.resolve(options, id, recordingKeys.get(id))
    private fun bindingFor(song: Any): String {
        val id = identify(song)
        if (!Utils.isMainThread()) resolveRecording(song, id)
        return bindingKey(id)
    }
    fun currentHostSong(): Any? = playingSong()
    fun identify(song: Any): String = keyFor(Songs.key(song) ?: "${Songs.title(song)}-${Songs.duration(song)}")
    @JvmStatic fun onSong(song: Any?) {
        if (song == null || !primary || stopped) return
        val last = songRef
        songRef = song
        context?.let { runCatching { ExtOverride.onSong(it, song) }.onFailure { error -> GlassLog.w("ext override song ${error.javaClass.simpleName}") } }
        if (last !== song || activeId.isBlank()) async {
            if (songRef === song) {
                loadTrack(song, false)
                main.postDelayed({ syncSong(false) },360L)
            }
        }
        runCatching { ExtAuto.onSong(song) }.onFailure { GlassLog.w("ext auto song ${it.javaClass.simpleName}") }
    }
    private fun loadTrack(song: Any, force: Boolean, invalidateArt:Boolean=false) {
        val c = context ?: return
        val id = identify(song)
        val portable = if (Utils.isMainThread()) recordingKeys.get(id) else resolveRecording(song, id)
        if (!force && id == activeId && track.key == id && track.title.isNotBlank() && json(lastInfo).txt("title")==Songs.title(song)) return
        val info = JSONObject().put("key", id).put("portable", portable).put("title", Songs.title(song).orEmpty()).put("artist", Songs.artist(song).orEmpty())
            .put("album", Songs.album(song).orEmpty()).put("duration", Songs.duration(song))
        if (songRef !== song || stopped) return
        if (activeId!=id) { currentJob?.cancel(true); currentJob=null; recentReport="" }
        activeId = id
        // Do not wait for file probing, image decoding or lyric lookup to update the settings card.
        lastInfo = info.toString()
        report("song",lastInfo)
        val path=Songs.path(song)
        val cloud=ExtPaths.isNeStream(path) || ExtPaths.isExtStream(path)
        val extStream=ExtPaths.isExtStream(path)
        val sourceName=when {
            extStream -> path?.let { p ->
                runCatching { ExtTicket.info(c, File(p))?.candidate?.sourceName }.getOrNull()
            }.orEmpty().ifBlank { "扩展音源" }
            cloud -> "网易云"
            else -> runCatching { ExtOverride.activeSourceName(c, song) }.getOrDefault("")
        }
        val file = path?.takeUnless { cloud }?.let { File(it) }?.takeIf { it.isFile }
        val audio = if (!enabled("audio")) "" else if(cloud) path.substringAfterLast('.').uppercase() else if(file!=null) audioInfo(file) else ""
        if (songRef !== song || stopped) return
        if (audio.isNotEmpty()) {
            lastInfo = info.put("audio",audio).toString()
            report("song",lastInfo)
        }
        val art = (overrideFile(id) ?: c.record("art", id).takeIf { enabled("covers") && enabled("offline") && it.isFile })?.let { decode(it) }
            ?: if (file != null && enabled("covers")) CoverInjector.coverUrlFor(song)?.takeIf { it.startsWith("file://") }?.let { decode(File(it.removePrefix("file://"))) } else null
        val previous=track
        val direct=art?.takeIf { it.hasArtPixels() } ?: cachedArtwork(song,id)
        val inherited=if (direct==null && extStream) {
            inheritedCover(info.txt("title"),info.txt("artist"))
                ?: previous.cover?.takeIf {
                    previous.hasArtwork &&
                        coverKey(previous.title,previous.artist)==coverKey(info.txt("title"),info.txt("artist"))
                }
        } else null
        val raw=direct ?: inherited
        if (direct==null && inherited!=null) GlassLog.i("artwork inherited for extension stream")
        if (raw!=null && !extStream) rememberCover(info.txt("title"),info.txt("artist"),raw)
        var doc = document(id)?.takeUnless { it.txt("source") == "本地" && !enabled("local") }
        if (!config.has("manual.${bindingKey(id)}") && enabled("local") && file != null) {
            LyricResolver.localOnly(song)?.let { result ->
                val local = result.document("本地")
                if (Timing.lines(local,info.optLong("duration")).isNotEmpty()) { doc=local; remember(id,local) }
            }
        }
        if (doc==null && ready) doc = readLoaded(song,id)
        if (connected && enabled("offline") && !config.has("manual.${bindingKey(id)}") && doc!=null && recentReport.isEmpty()) {
            val bytes=doc.toString().toByteArray()
            if (bytes.size<=420000) runCatching { send("lyrics",id,Bundle().apply { putByteArray("doc",bytes) }) }
        }
        val lines = doc?.let { displayLines(it, info.optLong("duration"), id) } ?: emptyList()
        val state = if (ServiceProbe.isTestSong(song)) "音璃外部音频实验 · 静音" else if (lines.isEmpty()) "正在读取歌词…" else sourceText(id,doc!!,lines.size)
        reportState(id,state)
        val binding = bindingKey(id)
        val updated = Track(id, config.txt("title.$binding", info.txt("title")), config.txt("artist.$binding", info.txt("artist")),
            config.txt("album.$binding", info.txt("album")), info.optLong("duration"), audio, raw,
            raw?.let(::color) ?: 0xff36c69b.toInt(), lines,state,info.txt("title"),info.txt("artist"))
            .copy(sourceName = sourceName)
        main.post {
            if (!stopped && activeId == id) {
                // A late image may have arrived after this store read started.
                track=updated.keepArtwork(track,invalidateArt)
                HostUi.trackChanged()
            }
        }
        if(cloud && ready && overrideFile(id)==null && (!enabled("offline") || !c.record("art",id).isFile)) exactArtwork(c,id,path)
        if (lines.isEmpty() && ready) {
            main.removeCallbacks(checkCurrent)
            main.postDelayed(checkCurrent,if(cloud) 80L else 1250L)
        }
    }
    private val loadingArt=java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private fun exactArtwork(c:Context,id:String,path:String) {
        fun live()=!stopped && id==activeId && enabled("covers") && enabled("network") && !customArt(id)
        if(!live() || !loadingArt.add(id)) return
        downloads.execute {
            try {
                if(!live()) return@execute
                val recording=CloudSession.recording(c,path) ?: return@execute
                val url=CloudApi.cdn(NeteaseClient.fetchCoverUrl(recording) ?: return@execute) ?: return@execute
                if(!live()) return@execute
                val bytes=web(url+if('?' in url) "&param=900y900" else "?param=900y900",6000000)
                val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
                BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
                if(!live() || opts.outWidth !in 1..5000 || opts.outHeight !in 1..5000) return@execute
                opts.inJustDecodeBounds=false;opts.inSampleSize=1
                while(max(opts.outWidth,opts.outHeight)/opts.inSampleSize>1600) opts.inSampleSize*=2
                val cover=BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)?.takeIf { it.hasArtPixels() } ?: return@execute
                if(!live()) return@execute
                if(enabled("offline")) runCatching { val dest=c.record("art",id);dest.store(bytes);dest.parentFile?.trimCache(64L*1024*1024) }
                val accent=color(cover)
                main.post { if(live() && track.key==id) {
                    track=track.copy(cover=cover,accent=accent,artSource=ArtworkSource.SONG)
                    HostUi.trackChanged();MinibarCoverInjector.reloadCurrent();GlassLog.i("catalog exact cover ready")
                } }
            } catch(e:Exception) { GlassLog.w("catalog cover ${e.javaClass.simpleName}") }
            finally { loadingArt.remove(id) }
        }
    }
    private fun reportState(id:String,text:String) {
        if (!primary || id!=activeId || recentReport=="$id$text") return
        recentReport="$id$text"
        report("lyricState",JSONObject().put("key",id).put("text",text).toString())
        GlassLog.i("lyrics · $text")
    }
    private fun sourceText(id:String,doc:JSONObject,count:Int):String {
        val source=if (config.has("manual.${bindingKey(id)}")) "手动指定" else doc.txt("source","自动匹配")
        return "$source · $count 行"
    }
    private fun state(id:String,text:String) {
        reportState(id,text)
        main.post { if (!stopped && track.key==id && track.lines.isEmpty()) track=track.copy(lyricsStatus=text) }
    }
    private fun readLoaded(song:Any,id:String):JSONObject? {
        if (config.has("manual.${bindingKey(id)}")) return null
        val parsed=LyricInjector.loadedDocument(song) ?: return null
        val lines=SuperLyricBridge.toLines(parsed,Songs.duration(song)).filter { !it.text.isNullOrBlank() }
        if (lines.isEmpty() || lines.size==1 && lines[0].text.orEmpty().contains("微云音乐网盘")) return null
        val doc=Timing.fromNative(lines)
        remember(id,doc)
        return doc
    }
    private fun completeLyrics(song:Any) {
        if (ServiceProbe.isTestSong(song)) return
        val id=activeId
        if (stopped || !ready || songRef!==song || track.key!=id || id.isEmpty() || track.lines.isNotEmpty()) return
        val doc = document(id)?.takeUnless { it.txt("source")=="本地" && !enabled("local") } ?: readLoaded(song,id)
        val lines = doc?.let { displayLines(it,track.duration,id) }.orEmpty()
        if (doc!=null && lines.isNotEmpty()) {
            val message=sourceText(id,doc,lines.size)
            reportState(id,message)
            main.post { if (!stopped && track.key==id) track=track.copy(lines=lines,lyricsStatus=message) }
            if (enabled("offline")) runCatching { send("lyrics",id,Bundle().apply { putByteArray("doc",doc.toString().toByteArray()) }) }
            return
        }
        if (!enabled("network")) { state(id,"暂未读取到歌词，联网补全已关闭"); return }
        if (config.has("manual.${bindingKey(id)}")) { state(id,"手动版本不可用，可恢复自动匹配");return }
        if (currentJob?.isDone==false) return
        state(id,"正在自动匹配歌词…")
        currentJob=matches.submit {
            runCatching { resolve(song) }.onFailure { GlassLog.w("automatic match ${it.javaClass.simpleName}") }
            async {
                if (activeId==id && track.lines.isEmpty() && !matching.contains(id)) {
                    val saved=document(id)
                    if (saved!=null && (enabled("local") || saved.txt("source")!="本地") && displayLines(saved,track.duration,id).isNotEmpty()) completeLyrics(song)
                    else state(id,"暂未找到匹配的歌词")
                }
            }
        }
    }
    private fun audioInfo(file: File): String {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.path)
            val f = (0 until extractor.trackCount).map { extractor.getTrackFormat(it) }.firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return file.extension.uppercase()
            fun num(k: String) = runCatching { f.getInteger(k) }.getOrDefault(0)
            val hz = num(MediaFormat.KEY_SAMPLE_RATE)
            var bits = num("bits-per-sample")
            if (bits == 0 && file.extension.equals("flac", true)) runCatching {
                val buf = ByteArray(26)
                file.inputStream().use { if (it.read(buf) == buf.size && String(buf,0,4) == "fLaC") bits = ((buf[20].toInt() and 1) shl 4) + ((buf[21].toInt() and 240) shr 4) + 1 }
            }
            val rate = num(MediaFormat.KEY_BIT_RATE).toLong().takeIf { it > 0 } ?: runCatching { file.length() * 8000000L / f.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)
            listOfNotNull(file.extension.uppercase(), bits.takeIf { it > 0 }?.let { "${it}bit" }, hz.takeIf { it > 0 }?.let { "${it/1000f}kHz" }, rate.takeIf { it > 0 }?.let { "${it/1000}kbps" }).joinToString(" · ")
        } catch (_: Throwable) { file.extension.uppercase() } finally { extractor.release() }
    }
    fun color(b: Bitmap): Int = runCatching {
        val small = Bitmap.createScaledBitmap(b, 12, 12, true)
        val hsv = FloatArray(3)
        var best = -1f
        var value = 0xff37ba97.toInt()
        for (x in 0..11) for (y in 0..11) {
            val p = small.getPixel(x, y)
            if (Color.alpha(p) < 190) continue
            Color.colorToHSV(p, hsv)
            val score = hsv[1] * .7f + (1f - abs(.68f - hsv[2])) * .3f
            if (score > best && hsv[1] > .12f) {
                best = score; hsv[1] = hsv[1].coerceIn(.45f, .85f); hsv[2] = .86f
                value = Color.HSVToColor(hsv)
            }
        }
        value
    }.getOrDefault(0xff37ba97.toInt())
    fun decode(f: File): Bitmap? {
        val opt = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, opt)
        while (max(opt.outWidth, opt.outHeight) / opt.inSampleSize.coerceAtLeast(1) > 1600) opt.inSampleSize = opt.inSampleSize.coerceAtLeast(1) * 2
        opt.inJustDecodeBounds = false
        return BitmapFactory.decodeFile(f.path, opt)
    }
    private fun overrideFile(id: String) = if (enabled("covers") && config.has("cover.${bindingKey(id)}")) context?.record("cover", bindingKey(id))?.takeIf { it.isFile } else null
    @JvmStatic fun cover(song: Any?, onlyOverride: Boolean): String? {
        if (song == null || !enabled("covers")) return null
        if (onlyOverride && !hasOverrides()) return null
        val id = identify(song)
        if (Looper.myLooper() != Looper.getMainLooper()) resolveRecording(song, id)
        val file = overrideFile(id) ?: if (!onlyOverride && enabled("offline")) context?.record("art", id)?.takeIf { it.isFile } else null
        return file?.let { "file://${it.path}" }
    }
    private fun hasOverrides() = config.keys().asSequence().any { it.startsWith("cover.") }
    private fun wantsArt(id:String,source:ArtworkSource):Boolean {
        val current=track
        return !stopped && id.isNotEmpty() && id==activeId && id==current.key && current.acceptsArtwork(source)
    }
    private fun customArt(id:String)=enabled("covers") && config.has("cover.${bindingKey(id)}")

    // The playback service and MiniBar sometimes hold distinct SongInfo objects for one key.
    // Read-only fallback, with the same identity check as the playback observer.
    private fun cachedArtwork(song:Any,id:String):Bitmap? {
        fun read(key:Any)=MinibarCoverInjector.rawBitmap(key)?.takeIf { it.isHostArtwork() }
        read(song)?.let { return it }
        val bar=MinibarCoverInjector.currentSong() ?: return null
        return if (bar!==song && identify(bar)==id) read(bar) else null
    }
    fun requestArtwork(id:String) {
        if (!primary || !wantsArt(id,ArtworkSource.SONG)) return
        async {
            if (!wantsArt(id,ArtworkSource.SONG)) return@async
            val song=songRef ?: return@async
            if (identify(song)!=id) return@async
            val custom=customArt(id)
            val owned=if (custom) overrideFile(id)?.let(::decode)?.takeIf { it.hasArtPixels() } else cachedArtwork(song,id)
            if (owned!=null) publishArtwork(id,song,owned,custom,ArtworkSource.SONG)
        }
    }
    private fun publishArtwork(id:String,song:Any,owned:Bitmap,custom:Boolean,source:ArtworkSource) {
        if (!wantsArt(id,source)) return
        val accent=color(owned)
        main.post {
            if (wantsArt(id,source) && songRef===song && customArt(id)==custom && !owned.isRecycled) {
                if (!ExtPaths.isExtStream(runCatching { Songs.path(song) }.getOrNull())) {
                    rememberCover(track.title,track.artist,owned)
                }
                track=track.copy(cover=owned,accent=accent,artSource=source)
                HostUi.trackChanged()
            }
        }
    }
    fun nativeCover(b: Bitmap, source:ArtworkSource=ArtworkSource.VIEW) {
        val id=track.key
        val song=songRef ?: return
        if (!wantsArt(id,source) || b.isRecycled || customArt(id) || !enabled("dynamic") && !enabled("player")) return
        async {
            if (b.isRecycled || !wantsArt(id,source) || songRef!==song || identify(song)!=id) return@async
            val raw=cachedArtwork(song,id)
            if (raw!=null) {
                publishArtwork(id,song,raw,false,ArtworkSource.SONG)
                return@async
            }
            val owned=runCatching { b.copy(Bitmap.Config.ARGB_8888,false) }.getOrNull() ?: return@async
            if (owned.isHostArtwork()) publishArtwork(id,song,owned,false,source)
        }
    }
    private fun displayLines(doc: JSONObject, duration: Long, id: String): List<Line> {
        val lines = Timing.lines(doc, duration, config.optLong("shift.${bindingKey(id)}"))
        if (enabled("word") && (enabled("fake") || doc.txt("yrc").isNotBlank())) return lines
        return lines.map { Line(it.text, it.start, it.end, null, it.translation, it.phonetic) }
    }
    private fun document(id: String): JSONObject? {
        val c = context ?: return null
        if (config.has("manual.${bindingKey(id)}")) c.record("manual", bindingKey(id)).asJson().takeIf { it.result() != null }?.let { return it }
        cache.get(id)?.let { return json(it) }
        if (enabled("offline")) return c.record("lyrics", id).asJson().takeIf { it.result() != null }
        return null
    }
    private fun remember(id: String, doc: JSONObject) {
        if (doc.txt("source")!="本地" && doc.txt("source")!="QQ音乐" && config.has("manual.${bindingKey(id)}")) return
        val text = doc.toString()
        val bytes = text.toByteArray()
        if (bytes.size > 420000 || cache.get(id) == text) return
        cache.put(id, text)
        async {
            val c = context ?: return@async
            if (enabled("offline")) {
                val f = c.record("lyrics",id)
                f.store(bytes); f.parentFile?.trimCache(12L * 1024 * 1024)
            }
            if (primary && id == activeId && !config.has("manual.${bindingKey(id)}")) {
                val lines = displayLines(doc, track.duration, id)
                if (lines.isNotEmpty()) {
                    val status=sourceText(id,doc,lines.size); reportState(id,status)
                    main.post { if (!stopped && track.key == id) track = track.copy(lines = lines, lyricsStatus=status) }
                }
            }
            runCatching { send("lyrics", id, Bundle().apply { putByteArray("doc",bytes) }) }
        }
    }
    @JvmStatic fun captureNative(k: Any?, song: Any?) {
        if (k == null || song == null) return
        if (primary) syncSong(false)
        async {
            val id = identify(song)
            if (config.has("manual.${bindingKey(id)}")) return@async
            val lines = SuperLyricBridge.toLines(k, Songs.duration(song))
            if (lines.any { !it.text.isNullOrBlank() } && !(lines.size==1 && lines[0].text.orEmpty().contains("微云音乐网盘"))) remember(id, Timing.fromNative(lines))
        }
    }
    @JvmStatic fun shiftOriginal(k: Any, song: Any): Any? {
        val doc = Timing.fromNative(SuperLyricBridge.toLines(k, Songs.duration(song)))
        val shifted = Timing.lines(doc, Songs.duration(song), timeShift(song))
        if (shifted.isEmpty()) return null
        return if (enabled("word") && doc.txt("yrc").isNotBlank()) LyricInjector.parseYrcAsQrc(Timing.render(shifted,"yrc"))
            else LyricInjector.parseLrc(Timing.render(shifted,"lrc"))
    }
    @JvmStatic fun timeShift(song: Any?): Long = if (song != null && config.length() > 0) config.optLong("shift.${bindingFor(song)}").coerceIn(-30000,30000) else 0
    @JvmStatic fun manual(song: Any?): NeteaseClient.Result? {
        if (song == null || config.length() == 0) return null
        val id = bindingFor(song)
        return if (config.has("manual.$id")) context?.record("manual", id)?.asJson()?.result() else null
    }
    @JvmStatic fun adjusted(input: NeteaseClient.Result, song: Any, source: String): NeteaseClient.Result {
        val doc = input.document(source)
        val id = identify(song)
        if (!config.has("manual.${bindingKey(id)}") && source == "本地") remember(id, doc)
        val shift = config.optLong("shift.${bindingKey(id)}")
        if (shift == 0L) return input
        val lines = Timing.lines(doc, Songs.duration(song), shift)
        if (lines.isEmpty()) return input
        return NeteaseClient.Result(
            Timing.render(lines,"lrc"),
            if (input.yrc.isNullOrBlank()) null else Timing.render(lines,"yrc"),
            input.coverUrl,
            Timing.shiftText(input.tlyric, shift),
            Timing.shiftText(input.romalrc, shift)
        )
    }
    @JvmStatic fun resolve(song: Any): NeteaseClient.Result? {
        if (ServiceProbe.isTestSong(song)) return null
        val id = identify(song)
        if (!Utils.isMainThread()) resolveRecording(song, id)
        val fromDisk = document(id)
        if (fromDisk != null && (enabled("local") || fromDisk.txt("source") != "本地") && Timing.lines(fromDisk,Songs.duration(song)).isNotEmpty()) return fromDisk.result()
        if (!enabled("network") || Utils.isMainThread() || stopped) return null
        val title = config.txt("title.${bindingKey(id)}", Songs.title(song).orEmpty())
        val artist = config.txt("artist.${bindingKey(id)}", Songs.artist(song).orEmpty())
        if (title.isBlank()) return null
        val now = SystemClock.elapsedRealtime()
        if (now - (misses.get(id) ?: -600000L) < 60000) return null
        if (enabled("local").not() && fromDisk?.txt("source")=="本地") cache.remove(id)
        if (!matching.add(id)) return null
        try {
        val order=config.order("sources", SOURCE_ORDER)
        val recording=if("网易云" in order) context?.let { CloudSession.recording(it,Songs.path(song)) } else null
        if(recording!=null && !config.has("manual.${bindingKey(id)}")) {
            val exact=NeteaseClient.exactLyrics(recording)
            if(stopped || Thread.currentThread().isInterrupted || !enabled("network")) return null
            if(exact!=null && Timing.lines(exact.document("网易云"),Songs.duration(song)).isNotEmpty()) {
                val winner=document(id)
                if(config.has("manual.${bindingKey(id)}") || winner?.txt("source") in setOf("本地","QQ音乐")) return winner?.result()
                remember(id,exact.document("网易云"));GlassLog.i("catalog exact lyrics ready");return exact
            }
        }
        for (source in order) {
            if (stopped || !enabled("network") || Thread.currentThread().isInterrupted) return null
            val result = runCatching { Library.auto(source, title, artist, Songs.duration(song)) }.getOrNull() ?: continue
            if (stopped || !enabled("network") || Thread.currentThread().isInterrupted) return null
            if (Timing.lines(result.document(source),Songs.duration(song)).isEmpty()) continue
            val winner=document(id)
            if (winner!=null && (config.has("manual.${bindingKey(id)}") || winner.txt("source")=="QQ音乐" || (enabled("local") && winner.txt("source")=="本地")) && Timing.lines(winner,Songs.duration(song)).isNotEmpty()) return winner.result()
            remember(id, result.document(source)); event("歌词命中 · $source")
            val url = result.coverUrl.orEmpty().replaceFirst("http://", "https://")
            if (enabled("covers") && enabled("offline") && url.startsWith("https://") && Uri.parse(url).host?.endsWith(".music.126.net") == true) {
                downloads.execute { runCatching {
                    val file = context?.record("art", id) ?: return@runCatching
                    if (!file.exists()) {
                        val bytes = web(url, 6000000)
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        if (opts.outWidth in 1..5000 && opts.outHeight in 1..5000) {
                            file.store(bytes); file.parentFile?.trimCache(64L * 1024 * 1024)
                            if (primary && id == activeId) { main.post { MinibarCoverInjector.reloadCurrent() }; async { songRef?.let { loadTrack(it,true) } } }
                        }
                    }
                } }
            }
            return result
        }
        misses.put(id, now)
        return null
        } finally { matching.remove(id) }
    }
}
