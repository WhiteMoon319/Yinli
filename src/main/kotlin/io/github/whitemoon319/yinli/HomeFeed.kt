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
    private var warming=WeakReference<View>(null)
    private var artDeadline=0L
    private var savedPosition:HomePanel.Position?=null
    private var covered=false
    private var waiting:ListeningSlot.Slot?=null
    private var nextClick=0L
    private var pendingShortcut:Runnable?=null
    fun cancelShortcut() {
        pendingShortcut?.let { main.removeCallbacks(it) };pendingShortcut=null
    }
    // A cold desktop contains only a placeholder for 我的. A shortcut opens that visible tab first.
    // Stop on another tap, focus loss, navigation away, or timeout. Never open or scroll a hidden page.
    private fun openLibrary(slot:ListeningSlot.Slot,entry:HomeSource.Entry) {
        val row=entry.target.parent as? ViewGroup ?: return
        val key=entry.target.tag as? Int ?: return
        cancelShortcut()
        val until=SystemClock.uptimeMillis()+1450
        val task=object:Runnable {
            private var arrived=false
            override fun run() {
                if (pendingShortcut!==this) return
                pendingShortcut=null
                if (!active || !root.hasWindowFocus() || !row.isShown || row.rootView!==root.rootView ||
                    !slot.desktop.isShown || SystemClock.uptimeMillis()>until || entry.target.parent!==row ||
                    !entry.target.isShown || !entry.target.isEnabled || entry.target.tag!=key) return
                runCatching {
                    if (HostNavigation.selected(row)==key) {
                        if (HostNavigation.read(row).singleOrNull { it.key==key && it.title=="我的" }?.button!==entry.target) return
                        arrived=true
                        val target=HomeSource.libraryTarget(slot.desktop,entry.title)
                        if (target!=null && target.getGlobalVisibleRect(android.graphics.Rect())) {
                            target.performClick();return
                        }
                    } else if (arrived) return
                    pendingShortcut=this;main.postDelayed(this,115)
                }.onFailure { GlassLog.w("home library ${it.javaClass.simpleName}") }
            }
        }
        if (entry.target.performClick() && active) {
            pendingShortcut=task;main.postDelayed(task,160);navigationChanged()
        }
    }
    // NativeBottom aligns QQ's controls with a separate, taller glass plate.
    var glassTop:(()->Int?)?=null
    private val location=IntArray(2)
    private var settling=0
    private val checks=longArrayOf(85L,125L,240L,480L,850L)
    private val settled=object:Runnable {
        override fun run() {
            if (!active) return
            if (owned==null || settling==1) schedule(0)
            if (settling<checks.size && owned==null && browsing==null) main.postDelayed(this,checks[settling++])
        }
    }
    // Selection, translations and adapter readiness can change without a layout or scroll event.
    // Bounded checks only follow a transition. A settled home never polls the hierarchy.
    private fun afterTransition() {
        if (!active) return
        main.removeCallbacks(settled)
        settling=1
        main.postDelayed(settled,checks[0])
    }
    private val update=Runnable {
        if (active) runCatching { reconcile() }.onFailure {
            runCatching { pause() };GlassLog.e("home panel",it)
        }
    }
    private val refreshArt=Runnable { if (owned!=null && !covered) panel.refreshArt(redraw=true) }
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
                    // A host visibility reset is not the user's request to browse full recommendations.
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
        if (slot==null || slot.moved()) { schedule();if (slot?.moved()==true) afterTransition() }
    }
    fun navigationChanged() {
        if (!active) return
        schedule(0);afterTransition()
    }
    /** Reselecting the current Home tab exits the explicit full-feed mode. */
    fun returnToHome():Boolean {
        val slot=browsing ?: return false
        if (!active || slot.moved() || !slot.feed.isShown || slot.feed.parent!==slot.frame) return false
        val page=nav()?.let(ListeningSlot::page) ?: return false
        if (!slot.feed.isInside(page) || slot.covered(panel)) return false
        // Only a direct user action on the visible original list may bring it back to the top.
        if (slot.feed.canScrollVertically(-1)) {
            runCatching { slot.feed.javaClass.getMethod("scrollToPosition",Int::class.javaPrimitiveType).invoke(slot.feed,0) }
                .getOrElse { return false }
        }
        browsing=null;navigationChanged();return true
    }
    fun start() {
        if (active || closed) return
        active=true
        root.viewTreeObserver.apply {
            addOnGlobalLayoutListener(this@HomeFeed);addOnScrollChangedListener(this@HomeFeed)
            addOnPreDrawListener(guard)
        }
        schedule();afterTransition()
    }
    fun pause() {
        active=false;browsing=null;waiting=null;cancelShortcut()
        main.removeCallbacks(settled);main.removeCallbacks(update)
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
        if (active && browsing==null) afterTransition()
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
        val data=HomeSource.read(slot,Yinli.config,n)
        if (!data.populated() || (HomeSource.SONGS in data.order && data.songs.isEmpty())) {
            release();return
        }
        // QQ defers image requests until the first visible layout. Let that one native list load
        // briefly before hiding it, without ever showing a second list during this wait.
        if (old==null && root.isAttachedToWindow && data.songs.isNotEmpty()) {
            val now=SystemClock.uptimeMillis()
            if (warming.get()!==slot.feed) { warming=WeakReference(slot.feed);artDeadline=now+750 }
            if (now<artDeadline && data.songs.take(3).none { HomePanel.hasArt(it.image) }) {
                schedule(100);return
            }
        }
        val dark=HostNavigation.dark(HostNavigation.read(n),n.background) ?: root.dark()
        panel.bind(data,dark,frame.width)
        // Continue the same opaque surface behind the rounded corners. Clip only the scroll content.
        if (panel.paddingBottom!=bottom) panel.setPadding(0,0,0,bottom)
        if (old==null) {
            val lp=FrameLayout.LayoutParams(-1,-1).apply { topMargin=top }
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
            if (lp.topMargin!=top) { lp.topMargin=top;panel.layoutParams=lp }
        }
    }
    private fun overlap(frame:FrameLayout,nav:ViewGroup):Int {
        val clip=nav.parent as? View ?: return 0
        val bar=clip.parent as? View ?: return 0
        if (bar.height<=0 || bar.height>frame.height*.5f) return 0
        frame.getLocationInWindow(location);val end=location[1]+frame.height
        bar.getLocationInWindow(location)
        val nativeTop=location[1]
        val top=glassTop?.invoke()?.let { minOf(nativeTop,it) } ?: nativeTop
        return (end-top).coerceIn(0,frame.height)
    }
    private fun select(entry:HomeSource.Entry) {
        val slot=owned ?: return
        val now=SystemClock.uptimeMillis()
        if (now<nextClick || !canAct(slot)) return
        runCatching {
            val row=nav()
            val page=row?.let { ListeningSlot.page(it) }
            val current=page?.let { ListeningSlot.find(it,slot.feed) }
            if (current==null || current.feed!==slot.feed || slot.feed.visibility!=View.GONE || slot.pending() ||
                !HomeSource.read(current,Yinli.config,row).contains(entry)) {
                schedule(0);return
            }
            nextClick=now+350
            if (entry.viaLibrary) { openLibrary(slot,entry);return }
            // Dispatch the original QQ row once. No synthetic touch, route, fallback playback or queue read.
            if (!entry.target.performClick()) showOriginal()
            schedule()
        }.onFailure { showOriginal();GlassLog.e("home target",it) }
    }
}
