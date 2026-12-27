package io.github.whitemoon319.yinli

import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.LinearLayout
import android.widget.Toast
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** One owner per desktop Activity. No private window, adapter changes or media session polling. */
internal class HomeFeed(private val root:View,private val nav:()->ViewGroup?,private val launch:(View)->Unit):
    ListeningCard.Actions, ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnScrollChangedListener {
    private val main=Handler(Looper.getMainLooper())
    private val card=ListeningCard(root.context,this)
    private var active=false
    private var key=""
    private val requests=HomeRequests()
    private var nextPlaybackClick=0L
    private val playback by lazy { Playback(root.context.classLoader) }
    private val transport=HostTransport(root.context) {}
    // Only the queue needs a worker. Let the thread expire while the host stays open.
    private val worker=ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,LinkedBlockingQueue()) { task ->
        Thread(task,"YinliHomeQueue").apply { isDaemon=true }
    }
    private val attach=Runnable {
        if (active) runCatching { reconcile() }.onFailure {
            runCatching { pause() };GlassLog.e("home card",it)
        }
    }
    private val settle=Runnable { schedule() }
    private var buttons:MinibarPlayback?=null
    private val watchButtons=ViewTreeObserver.OnPreDrawListener {
        // Native play/pause changes can redraw the minibar without changing the song or layout.
        if (runCatching { buttons?.changed()==true }.getOrDefault(true)) { buttons=null;schedule() }
        true
    }
    private fun schedule() {
        if (active && !main.hasCallbacks(attach)) main.postDelayed(attach,48)
    }
    override fun onGlobalLayout() { schedule() }
    override fun onScrollChanged() {
        // Pagers may finish a swipe without another layout. Inspect once after scrolling settles.
        if (!active) return
        // A category swipe can leave the old holder attached without a navigation callback.
        if (requests.pending && runCatching { currentBar()==null }.getOrDefault(true)) {
            invalidateRequest();schedule()
        }
        main.removeCallbacks(settle);main.postDelayed(settle,100)
    }
    fun start() {
        if (active || worker.isShutdown) return
        active=true
        root.viewTreeObserver.addOnGlobalLayoutListener(this)
        root.viewTreeObserver.addOnPreDrawListener(watchButtons)
        root.viewTreeObserver.addOnScrollChangedListener(this)
        schedule()
    }
    fun pause() {
        if (!active) return
        active=false
        main.removeCallbacks(attach);main.removeCallbacks(settle)
        root.viewTreeObserver.takeIf { it.isAlive }?.let {
            it.removeOnGlobalLayoutListener(this);it.removeOnScrollChangedListener(this)
            it.removeOnPreDrawListener(watchButtons)
        }
        unmount()
    }
    private fun unmount() {
        buttons=null
        cancel();key="";card.mount(null)
    }
    fun close() { pause();worker.shutdownNow() }
    fun navigationChanged() { if (active) { invalidateRequest();schedule() } }
    fun songChanged() {
        if (!active) return
        if (key!=Yinli.track.key) invalidateRequest()
        if (card.parent!=null || Yinli.track.key.isNotBlank()) schedule()
    }
    private fun slot(nav:ViewGroup):LinearLayout? {
        val page=ListeningSlot.page(nav) ?: return null
        if (!page.isShown) return null
        return ListeningSlot.find(page,card.parent as? LinearLayout)
    }
    private fun reconcile() {
        val song=Yinli.track
        val n=if (song.key.isBlank() || root.windowVisibility!=View.VISIBLE) null else nav()
        val row=n?.let(::slot)
        val bar=if (row==null) null else ListeningSlot.minibar(n)
        if (row==null || bar==null || findMinibarOpen(bar)==null) {
            if (card.parent!=null || key.isNotEmpty()) unmount()
            return
        }
        if (row!==card.parent || song.key!=key || requests.cancelled) cancel()
        key=song.key
        val color=Yinli.config.glassColor() ?: if (Yinli.enabled("dynamic")) song.accent else 0xff377b80.toInt()
        card.render(song,color)
        // Leave room for the song title on narrow windows and at larger font scales.
        val extra=((row.resources.configuration.fontScale-1f).coerceAtLeast(0f)*90).toInt()
        buttons=if (row.width>=row.dp(324+extra)) MinibarPlayback(bar) else null
        card.playbackState(buttons?.current()?.playing)
        card.mount(row)
    }
    private fun currentBar():ViewGroup? {
        if (!active || requests.cancelled || key.isEmpty() || key!=Yinli.track.key || !card.isShown || !card.getGlobalVisibleRect(Rect())) return null
        val n=nav() ?: return null
        if (slot(n)!==card.parent) return null
        return ListeningSlot.minibar(n)
    }
    private fun guarded(action:(ViewGroup)->Unit) {
        runCatching {
            val bar=currentBar()
            if (bar!=null) action(bar) else {
                // The row may remain in the prefetch area. Never leave a finished read spinning.
                invalidateRequest();schedule()
            }
        }.onFailure { GlassLog.e("home action",it) }
    }
    override fun open() = guarded { bar ->
        findMinibarOpen(bar)?.let { target -> cancel();launch(target) } ?: schedule()
    }
    override fun playback(playing:Boolean) = guarded { bar ->
        val target=findMinibarPlayback(bar)
        val now=SystemClock.uptimeMillis()
        // Re-read immediately before dispatch. A replaced button can now mean the opposite action.
        if (target==null || target.playing!=playing || now<nextPlaybackClick || findMinibarOpen(bar)==null) {
            schedule();return@guarded
        }
        nextPlaybackClick=now+450
        target.button.performClick()
        schedule()
    }
    override fun fullQueue() = guarded { bar ->
        cancel()
        if (findMinibarQueue(bar)?.performClick()!=true)
            Toast.makeText(root.context,"请点迷你播放器右侧的队列按钮",Toast.LENGTH_SHORT).show()
    }
    private fun invalidateRequest() {
        requests.invalidate();transport.stop()
    }
    private fun cancel() {
        invalidateRequest();requests.reset()
        if (card.expanded) card.collapse()
    }
    override fun detached() {
        // Do not change children during a RecyclerView detach. A post on the card could be
        // retained indefinitely by a recycled holder, so completions always use the main handler.
        invalidateRequest();schedule()
    }
    override fun toggle() { if (card.expanded) cancel() else refresh() }
    override fun refresh() = guarded {
        val song=Yinli.track
        val token=requests.begin() ?: return@guarded
        card.loading()
        worker.execute {
            if (!requests.valid(token)) return@execute
            val rows=requests.nearby(playback.queue(song.key),song.key)
            main.post {
                if (requests.finish(token)) guarded {
                    card.preview(rows,if (rows.isEmpty()) "请从完整队列查看歌曲" else "")
                }
            }
        }
    }
    override fun select(item:Playback.Item) = guarded {
        val song=Yinli.track
        if (!card.expanded || item.offset==0) return@guarded
        val token=requests.begin() ?: return@guarded
        worker.execute {
            if (!requests.valid(token)) return@execute
            val result=try {
                transport.start()
                if (!requests.valid(token)) return@execute
                transport.discover(SystemClock.uptimeMillis())
                if (!requests.valid(token)) return@execute
                playback.select(transport,song,item)
            } catch (_:Exception) { HostTransport.Result.UNCERTAIN }
            finally { transport.stop() }
            main.post {
                if (!requests.finish(token)) return@post
                guarded {
                    when (result) {
                        HostTransport.Result.SENT -> { cancel();Yinli.requestCurrent() }
                        HostTransport.Result.STALE -> card.preview(emptyList(),"队列有变化，请刷新")
                        HostTransport.Result.UNAVAILABLE -> card.preview(emptyList(),"请在完整队列选歌")
                        else -> card.preview(emptyList(),"未收到播放服务确认")
                    }
                }
            }
        }
    }
}

/** Reject delayed completions across row reuse, navigation, refresh and song changes. */
internal class HomeRequests {
    @Volatile private var generation=0L
    var pending=false
        private set
    var cancelled=false
        private set
    fun begin():Long? {
        if (pending || cancelled) return null
        pending=true;return ++generation
    }
    fun valid(token:Long)=generation==token
    fun finish(token:Long):Boolean {
        if (!pending || !valid(token)) return false
        pending=false;return true
    }
    fun invalidate() { generation++;pending=false;cancelled=true }
    fun reset() { cancelled=false }
    fun nearby(rows:List<Playback.Item>,key:String):List<Playback.Item> {
        val focus=rows.singleOrNull { it.offset==0 && it.key==key } ?: return emptyList()
        return rows.filter { it.offset!=0 && it.index==focus.index+it.offset && it.key.isNotBlank() }
            .sortedWith(compareBy<Playback.Item> { it.offset<0 }.thenBy { kotlin.math.abs(it.offset) })
            .take(3).sortedBy { it.index }
    }
}
