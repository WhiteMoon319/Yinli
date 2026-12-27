package io.github.whitemoon319.yinli

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import io.github.whitemoon319.yinli.glass.HostNavigation
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Main thread only. Do not replay a desktop into a glass bitmap while it owns the home panel. */
internal object HomeRendering {
    private val windows=WeakHashMap<View,Boolean>()
    fun active(view:View)=windows.isNotEmpty() && windows.containsKey(view.rootView)
    fun begin(root:View) { windows[root.rootView]=true }
    fun end(root:View) { windows.remove(root.rootView) }
}

/** One owner per desktop. Relinquish the original frame before allowing QQ to lay out a new feed. */
internal class HomeFeed(private val root:View,private val nav:()->ViewGroup?):
    ViewTreeObserver.OnGlobalLayoutListener,ViewTreeObserver.OnScrollChangedListener {
    private val main=Handler(Looper.getMainLooper())
    private val panel=HomePanel(root.context,::select,::showOriginal)
    private var active=false
    private var closed=false
    private var owned:ListeningSlot.Slot?=null
    private var browsing:ListeningSlot.Slot?=null
    private var savedFeed=WeakReference<View>(null)
    private var savedY=0
    private var nextClick=0L
    private val update=Runnable {
        if (active) runCatching { reconcile() }.onFailure {
            runCatching { pause() };GlassLog.e("home panel",it)
        }
    }
    private val refreshArt=Runnable { if (owned!=null) panel.refreshArt() }
    private val restorePosition=Runnable { if (owned!=null) panel.scrollTo(0,savedY) }
    private val guard=ViewTreeObserver.OnPreDrawListener {
        val slot=owned
        // A host visibility change must never result in two feeds drawn in the same frame.
        if (slot!=null && (slot.feed.visibility!=View.GONE || slot.feed.parent!==slot.frame ||
                panel.parent!==slot.frame || slot.frame.measureAllChildren || slot.frame.layoutTransition!=null)) {
            panel.visibility=View.GONE
            if (slot.feed.visibility!=View.GONE) browsing=slot
            schedule(0)
        }
        true
    }
    private fun schedule(delay:Long=55L) {
        if (!active) return
        if (delay==0L) main.removeCallbacks(update)
        if (!main.hasCallbacks(update)) main.postDelayed(update,delay)
    }
    override fun onGlobalLayout() { schedule() }
    override fun onScrollChanged() {
        // No tree traversal or rebind on vertical home scrolling or horizontal shelf gestures.
        val slot=owned ?: browsing
        if (slot==null || slot.moved()) schedule()
    }
    fun navigationChanged() { schedule(0) }
    fun start() {
        if (active || closed) return
        active=true
        root.viewTreeObserver.apply {
            addOnGlobalLayoutListener(this@HomeFeed);addOnScrollChangedListener(this@HomeFeed)
            addOnPreDrawListener(guard)
        }
        schedule()
    }
    fun pause() {
        active=false;browsing=null
        main.removeCallbacks(update)
        root.viewTreeObserver.takeIf { it.isAlive }?.apply {
            removeOnGlobalLayoutListener(this@HomeFeed);removeOnScrollChangedListener(this@HomeFeed)
            removeOnPreDrawListener(guard)
        }
        release()
    }
    fun close() { closed=true;pause();savedFeed.clear() }

    private fun release() {
        val slot=owned ?: return
        owned=null
        main.removeCallbacks(refreshArt);main.removeCallbacks(restorePosition)
        savedFeed=WeakReference(slot.feed);savedY=panel.scrollY
        try {
            panel.visibility=View.GONE
            (panel.parent as? ViewGroup)?.removeView(panel)
            panel.clear()
        } finally {
            HomeRendering.end(root)
            // Claim only VISIBLE lists. Preserve any subsequent host choice of INVISIBLE.
            if (slot.feed.visibility==View.GONE) slot.feed.visibility=View.VISIBLE
        }
    }
    private fun showOriginal() {
        val slot=owned ?: return
        browsing=slot
        release();savedFeed.clear()
    }
    private fun reconcile() {
        val n=if (root.windowVisibility==View.VISIBLE) nav() else null
        val page=n?.let { ListeningSlot.page(it) }
        if (n==null || page==null || !page.isShown) {
            browsing=null;release();return
        }
        browsing?.let {
            if (!it.moved() && it.feed.isInside(page)) { release();return }
            browsing=null
        }
        val old=owned
        if (old==null && HomeRendering.active(root)) return
        if (old!=null && (old.feed.visibility!=View.GONE || panel.visibility!=View.VISIBLE || panel.parent!==old.frame ||
                old.frame.width!=old.feed.width || old.frame.height!=old.feed.height || old.pending())) {
            release();return
        }
        val slot=ListeningSlot.find(page,old?.feed)
        if (slot==null || (old==null && slot.pending()) || (old!=null && (slot.feed!==old.feed || slot.frame!==old.frame))) {
            release();return
        }
        val frame=slot.frame
        for (i in 0 until frame.childCount) {
            val child=frame.getChildAt(i)
            if (child is HomePanel && child!==panel) { release();return }
        }
        // QQ lays the category bar over a spacer at the start of the list. The bottom bar can
        // also overlap the frame. Use the untransformed parent, even with glass navigation.
        val top=slot.header.bottom.coerceAtLeast(0)
        val bottom=overlap(frame,n)
        if (frame.height-top-bottom<frame.dp(100)) { release();return }
        val data=HomeSource.read(slot,Yinli.config)
        if (!data.populated() || (HomeSource.SONGS in data.order && data.songs.isEmpty())) {
            release();return
        }
        val dark=HostNavigation.dark(HostNavigation.read(n),n.background) ?: root.dark()
        panel.bind(data,dark,frame.width)
        if (old==null) {
            val lp=FrameLayout.LayoutParams(-1,-1).apply { topMargin=top;bottomMargin=bottom }
            owned=slot
            HomeRendering.begin(root)
            slot.feed.visibility=View.GONE
            panel.visibility=View.VISIBLE
            frame.addView(panel,frame.indexOfChild(slot.feed)+1,lp)
            if (savedFeed.get()===slot.feed && savedY>0) main.postDelayed(restorePosition,48)
            // Image loaders can fill an existing ImageView without requesting a layout.
            main.postDelayed(refreshArt,380);main.postDelayed(refreshArt,1600);main.postDelayed(refreshArt,4500)
        } else {
            val lp=panel.layoutParams as FrameLayout.LayoutParams
            if (lp.topMargin!=top || lp.bottomMargin!=bottom) {
                lp.topMargin=top;lp.bottomMargin=bottom;panel.layoutParams=lp
            }
        }
    }
    private fun overlap(frame:FrameLayout,nav:ViewGroup):Int {
        val clip=nav.parent as? View ?: return 0
        val bar=clip.parent as? View ?: return 0
        if (bar.height<=0 || bar.height>frame.height*.5f) return 0
        val coords=IntArray(2)
        frame.getLocationInWindow(coords);val end=coords[1]+frame.height
        bar.getLocationInWindow(coords)
        return (end-coords[1]).coerceIn(0,frame.height)
    }
    private fun select(entry:HomeSource.Entry) {
        val slot=owned ?: return
        val now=SystemClock.uptimeMillis()
        if (!active || now<nextClick || !panel.isShown || root.windowVisibility!=View.VISIBLE) return
        runCatching {
            val page=nav()?.let { ListeningSlot.page(it) }
            val current=page?.let { ListeningSlot.find(it,slot.feed) }
            if (current==null || current.feed!==slot.feed || slot.feed.visibility!=View.GONE || slot.pending() ||
                !HomeSource.read(current,Yinli.config).contains(entry)) {
                schedule(0);return
            }
            nextClick=now+350
            // Dispatch the original QQ row once. No synthetic touch, route, fallback playback or queue read.
            if (!entry.target.performClick()) showOriginal()
            schedule()
        }.onFailure { showOriginal();GlassLog.e("home target",it) }
    }
}
