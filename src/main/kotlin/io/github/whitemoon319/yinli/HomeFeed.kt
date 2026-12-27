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
    private var savedPosition:HomePanel.Position?=null
    private var covered=false
    private var waiting:ListeningSlot.Slot?=null
    private var nextClick=0L
    private val update=Runnable {
        if (active) runCatching { reconcile() }.onFailure {
            runCatching { pause() };GlassLog.e("home panel",it)
        }
    }
    private val refreshArt=Runnable { if (owned!=null && !covered) panel.refreshArt() }
    private fun validOwner(slot:ListeningSlot.Slot)=slot.safeParent() && slot.feed.visibility==View.GONE && panel.parent===slot.frame
    private fun canAct(slot:ListeningSlot.Slot)=active && !covered && validOwner(slot) && !slot.moved() &&
        panel.isShown && root.windowVisibility==View.VISIBLE && !slot.covered(panel)

    private fun yieldToSibling() {
        covered=true
        panel.visibility=View.GONE
    }
    private val guard=ViewTreeObserver.OnPreDrawListener {
        val slot=owned
        // Visibility or an animation can change after layout. Do not wait for a delayed tree scan.
        if (slot!=null) {
            when {
                !validOwner(slot) -> {
                    panel.visibility=View.GONE
                    if (slot.feed.visibility!=View.GONE) browsing=slot
                    schedule(0)
                }
                slot.covered(panel) -> if (!covered) yieldToSibling()
                covered -> schedule(0)
            }
        } else {
            // VISIBLE -> INVISIBLE does not require layout. A temporary QQ page can vanish this way.
            waiting?.let { if (!it.covered(panel) || it.feed.parent!==it.frame) schedule(0) }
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
        active=false;browsing=null;waiting=null
        main.removeCallbacks(update)
        root.viewTreeObserver.takeIf { it.isAlive }?.apply {
            removeOnGlobalLayoutListener(this@HomeFeed);removeOnScrollChangedListener(this@HomeFeed)
            removeOnPreDrawListener(guard)
        }
        release()
    }
    fun close() { closed=true;pause();savedFeed.clear();savedPosition=null }

    private fun release() {
        val slot=owned ?: return
        owned=null;covered=false
        main.removeCallbacks(refreshArt)
        savedFeed=WeakReference(slot.feed);savedPosition=panel.position()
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
        if (!canAct(slot)) { schedule(0);return }
        browsing=slot
        release();savedFeed.clear();savedPosition=null
    }
    private fun reconcile() {
        waiting=null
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
        if (old!=null) {
            if (!validOwner(old) || (!covered && panel.visibility!=View.VISIBLE)) { release();return }
            // During a full-size native replacement keep both music surfaces hidden. Never change the sibling.
            if (old.covered(panel) && !old.moved() && old.feed.isInside(page)) { yieldToSibling();return }
            if (old.frame.width!=old.feed.width || old.frame.height!=old.feed.height || old.pending()) { release();return }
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
        if (old==null && slot.covered(panel)) { waiting=slot;return }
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
            if (savedFeed.get()===slot.feed) savedPosition?.let(panel::restore)
            savedPosition=null;savedFeed.clear()
            frame.addView(panel,frame.indexOfChild(slot.feed)+1,lp)
            // Image loaders can fill an existing ImageView without requesting a layout.
            main.postDelayed(refreshArt,380);main.postDelayed(refreshArt,1600);main.postDelayed(refreshArt,4500)
        } else {
            if (covered) { covered=false;panel.visibility=View.VISIBLE }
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
        if (now<nextClick || !canAct(slot)) return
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
