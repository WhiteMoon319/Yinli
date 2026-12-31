package io.github.whitemoon319.yinli

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.media.MediaMetadata
import android.media.Rating
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlin.math.abs

/** Only the current host's own MediaStyle notifications. No listener permission or global session scan. */
internal class HostTransport(ctx: Context, private val changed: (Boolean) -> Unit) {
    private val app = ctx.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var nextScan = 0L
    private var generation = 0L
    @Volatile private var active = false
    @Volatile private var current: MediaController? = null
    @Volatile private var metadata:MediaMetadata?=null
    @Volatile private var lastState:PlaybackState?=null
    private var observer: MediaController.Callback? = null

    @Synchronized fun start() { active = true; nextScan = 0 }
    @Synchronized fun stop() { active = false; generation++; bind(null) }

    // Discovery and binder reads run on the player's serial worker. Never hold the lifecycle
    // lock during a notification query. A delayed result cannot resurrect a detached panel.
    fun discover(now: Long) {
        val epoch = synchronized(this) {
            if (!active || now < nextScan) return
            nextScan = now + if (current == null) 2200 else 15000
            generation
        }
        val found = runCatching {
            val manager = app.getSystemService(NotificationManager::class.java) ?: return@runCatching null
            manager.activeNotifications.asSequence().filter { it.packageName == QQ }
                .mapNotNull { it.notification.extras?.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java) }
                .distinct().map { MediaController(app,it) }.filter { it.packageName == QQ && it.playbackState != null }
                .singleOrNull()
        }.getOrNull()
        synchronized(this) { if (active && epoch == generation) bind(found) }
    }

    private fun bind(next: MediaController?) {
        val previous = current
        if (previous?.sessionToken == next?.sessionToken) return
        current = null;metadata=null;lastState=null
        observer?.let { runCatching { previous?.unregisterCallback(it) } }
        observer = null
        if (next == null) return
        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                if (active && current === next) { lastState=state; changed(false) }
            }
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                if (active && current === next) { this@HostTransport.metadata=metadata;changed(true) }
            }
            override fun onSessionDestroyed() {
                synchronized(this@HostTransport) {
                    if (current !== next) return
                    bind(null); nextScan = 0
                }
                if (active) changed(true)
            }
        }
        if (runCatching { next.registerCallback(callback,main) }.isSuccess) {
            current = next; observer = callback
            metadata=runCatching { next.metadata }.getOrNull()
            lastState=runCatching { next.playbackState }.getOrNull()
            Log.i("YinliPlayer","QQ session connected")
        }
    }

    // An unchanged placeholder must not trigger image copies on every playback sample.
    private var checkedArtwork=java.lang.ref.WeakReference<MediaMetadata>(null)
    fun supplyCover(song:Track, retry:Boolean) {
        val c=current ?: return
        val source=metadata ?: return
        if (!song.acceptsArtwork(ArtworkSource.SESSION) || !matches(c,song) || source!==metadata) return
        if (!retry && checkedArtwork.get()===source) return
        checkedArtwork=java.lang.ref.WeakReference(source)
        val image=source.artworkCandidate() ?: return
        main.post {
            if (active && c===current && source===metadata && Yinli.track.key==song.key && Yinli.track.acceptsArtwork(ArtworkSource.SESSION) && !image.isRecycled)
                Yinli.nativeCover(image,ArtworkSource.SESSION)
        }
    }
    private fun matches(c: MediaController, song: Track, fresh:Boolean=false): Boolean {
        if (!active || song.key.isEmpty() || song.key != Yinli.track.key) return false
        if (current!==c) return false
        val m = (if (fresh) c.metadata else metadata) ?: return false
        val title = m.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        // Local display overrides must not break the identity check against QQ's own metadata.
        val artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST)
        val length = m.getLong(MediaMetadata.METADATA_KEY_DURATION)
        // Extension/NetEase streams may replace the audio with a different length;
        // QQ then reports the replacement's duration. Identity is already anchored
        // by title/artist, so do not reject those sessions on duration.
        val durationOk = length<=0 || song.duration<=0 || abs(length-song.duration)<=2000 ||
            song.sourceName.isNotBlank()
        return !title.isNullOrBlank() && title.trim() == song.hostTitle.trim() &&
            (artist.isNullOrBlank() || song.hostArtist.isBlank() || artist.trim()==song.hostArtist.trim()) &&
            durationOk
    }
    // A remembered playback flag cannot authorize a queue edit.
    fun pausedForProbe(song:Track):Boolean = runCatching {
        val c=current ?: return false
        // The framework getter can be null before the controller is connected.
        val info: MediaController.PlaybackInfo? = c.playbackInfo
        if (info == null) return false
        info.playbackType==MediaController.PlaybackInfo.PLAYBACK_TYPE_LOCAL &&
            matches(c,song,true) && c.playbackState?.state==PlaybackState.STATE_PAUSED && current===c && active
    }.getOrDefault(false)
    data class Reading(val ms: Long?, val duration: Long, val playing: Boolean, val speed: Float, val liked: Boolean?)
    fun sample(song: Track): Reading? = runCatching {
        val c = current ?: return null
        if (!matches(c,song)) return null
        val state = lastState ?: return null
        val playing = state.state == PlaybackState.STATE_PLAYING
        val speed = state.playbackSpeed.takeIf { it in .25f..4f } ?: 1f
        val elapsed = if (playing && state.lastPositionUpdateTime>0)
            (SystemClock.elapsedRealtime()-state.lastPositionUpdateTime).coerceAtLeast(0) else 0L
        val length = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val pos = state.position.takeIf { it>=0 }?.let { it+(elapsed*speed).toLong() }
        val liked = when (favorite(state)?.name?.toString()) {
            "已收藏", "取消收藏", "取消喜欢", "已喜欢" -> true
            "收藏", "喜欢", "未收藏", "添加收藏" -> false
            else -> null
        }
        Reading(pos,length,playing,speed,liked)
    }.getOrNull()

    private fun favorite(s: PlaybackState) = s.customActions.singleOrNull {
        it.name.toString() in listOf("收藏","未收藏","已收藏","添加收藏","取消收藏","喜欢","已喜欢","取消喜欢")
    }

    // Only expose an unambiguous action supplied by the current QQ session. Use its own
    // action token and extras, and re-check the direction when the menu item is selected.
    private fun desktop(s:PlaybackState) = s.customActions.singleOrNull {
        it.name.toString() in listOf("显示桌面歌词","隐藏桌面歌词","关闭桌面歌词")
    }
    fun desktopLyrics(song:Track):String? = runCatching {
        val c=current ?: return null
        if (!matches(c,song)) return null
        lastState?.let(::desktop)?.name?.toString()
    }.getOrNull()

    enum class Result { SENT, UNAVAILABLE, STALE, UNCERTAIN, NEED_NATIVE_SEEK }
    fun interface PausedSeek {
        fun seekWhilePaused(song:Track, ms:Long, stillPaused:()->Boolean):Result
    }
    /** The IPC list index is not a MediaSession queue ID. Use the session's own unique ID
     * after checking both rows. A single skip is safe only in a verified linear order. */
    fun select(song:Track, item:Playback.Item, linear:Boolean):Result {
        val c=current ?: return Result.UNAVAILABLE
        var submitted=false
        return try {
            if (!matches(c,song,true) || item.offset==0) return Result.STALE
            val state=c.playbackState ?: return Result.UNAVAILABLE
            if (state.state!=PlaybackState.STATE_PLAYING && state.state!=PlaybackState.STATE_PAUSED) return Result.UNAVAILABLE
            val supportsId=state.actions and PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM!=0L
            val rows=if (supportsId) c.queue else null
            if (rows.isNullOrEmpty()) {
                if (!linear || item.offset !in listOf(-1,1)) return Result.UNAVAILABLE
                return send(if (item.offset<0) "上一首" else "下一首",song)
            }
            val focus=state.activeQueueItemId
            if (focus==MediaSession.QueueItem.UNKNOWN_ID.toLong()) return Result.UNAVAILABLE
            val index=rows.indices.singleOrNull { rows[it].queueId==focus } ?: return Result.STALE
            fun MediaSession.QueueItem.matchesRow(title:String, artist:String):Boolean =
                title.isNotBlank() && artist.isNotBlank() && description.title?.toString()?.trim()==title.trim() &&
                    description.subtitle?.toString()?.trim()==artist.trim()
            if (!rows[index].matchesRow(song.hostTitle,song.hostArtist)) return Result.STALE
            val target=rows.getOrNull(index+item.offset) ?: return Result.UNAVAILABLE
            if (!target.matchesRow(item.title,item.artist) || rows.count { it.matchesRow(item.title,item.artist) }!=1 ||
                target.queueId==MediaSession.QueueItem.UNKNOWN_ID.toLong() || rows.count { it.queueId==target.queueId }!=1) return Result.STALE
            val live=c.playbackState ?: return Result.STALE
            if (live.activeQueueItemId!=focus || live.actions and PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM==0L ||
                live.state!=state.state || !matches(c,song,true)) return Result.STALE
            val controls=c.transportControls
            if (!active || c!==current || song.key!=Yinli.track.key) return Result.STALE
            submitted=true
            controls.skipToQueueItem(target.queueId)
            Result.SENT
        } catch (_:Exception) { if (submitted) Result.UNCERTAIN else Result.UNAVAILABLE }
    }

    // Only a missing capability allows fallback to the host UI. Never repeat a command
    // after IPC might have reached QQ, including an exception during dispatch.
    @JvmOverloads fun send(name: String, song: Track, seekMs: Long? = null, liked: Boolean? = null,
                           pausedSeek: PausedSeek? = null): Result {
        val c = current ?: return Result.UNAVAILABLE
        if (!active || song.key != Yinli.track.key) return Result.STALE
        var submitted = false
        return try {
            if (!matches(c,song,true)) return Result.STALE
            val s = c.playbackState ?: return Result.UNAVAILABLE
            fun has(flag: Long) = (s.actions and flag) != 0L
            if (name=="定位") {
                if (seekMs==null || seekMs<0 || song.duration>0 && seekMs>song.duration) return Result.NEED_NATIVE_SEEK
                if (!has(PlaybackState.ACTION_SEEK_TO)) return Result.NEED_NATIVE_SEEK
                // QQ's session callback can explicitly resume after seeking. Even a queued
                // pause leaves a short PLAYING interval. Use only the isolated IPC seek here.
                if (s.state==PlaybackState.STATE_PAUSED) {
                    if (pausedSeek==null) return Result.NEED_NATIVE_SEEK
                    submitted=true
                    return pausedSeek.seekWhilePaused(song,seekMs) {
                        val live=c.playbackState
                        live?.state==PlaybackState.STATE_PAUSED && (live.actions and PlaybackState.ACTION_SEEK_TO)!=0L &&
                            live.lastPositionUpdateTime==s.lastPositionUpdateTime && matches(c,song,true)
                    }
                }
                if (s.state!=PlaybackState.STATE_PLAYING) return Result.NEED_NATIVE_SEEK
            }
            val command = c.transportControls
            val operation: () -> Unit = when {
                name=="上一首" && has(PlaybackState.ACTION_SKIP_TO_PREVIOUS) -> command::skipToPrevious
                name=="下一首" && has(PlaybackState.ACTION_SKIP_TO_NEXT) -> command::skipToNext
                name=="播放" && s.state==PlaybackState.STATE_PLAYING && has(PlaybackState.ACTION_PAUSE) -> command::pause
                name=="播放" && s.state in listOf(PlaybackState.STATE_PAUSED,PlaybackState.STATE_STOPPED) && has(PlaybackState.ACTION_PLAY) -> command::play
                name=="定位" && seekMs!=null -> ({ command.seekTo(seekMs) })
                name.endsWith("桌面歌词") -> {
                    val action=desktop(s) ?: return Result.UNAVAILABLE
                    if (name!=action.name.toString()) return Result.STALE
                    ({ command.sendCustomAction(action,action.extras) })
                }
                name=="收藏" && liked!=null && has(PlaybackState.ACTION_SET_RATING) && c.ratingType==Rating.RATING_HEART ->
                    ({ command.setRating(Rating.newHeartRating(!liked)) })
                name=="收藏" || name=="循环" -> {
                    val action = if (name=="收藏") favorite(s) else s.customActions.singleOrNull {
                        it.name.toString() in listOf("切换播放模式","播放模式","切换循环模式")
                    }
                    if (action == null) return Result.UNAVAILABLE
                    ({ command.sendCustomAction(action,action.extras) })
                }
                else -> return Result.UNAVAILABLE
            }
            if (!active || c !== current || song.key != Yinli.track.key) return Result.STALE
            submitted=true
            operation()
            Log.i("YinliPlayer","session command=$name")
            Result.SENT
        } catch (_: Exception) { if (submitted) Result.UNCERTAIN else Result.UNAVAILABLE }
    }
}
