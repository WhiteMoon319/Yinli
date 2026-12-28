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
    // A retained recommendation outside the viewport still owns its frame, but
    // the neighbouring page must be free to supply the glass background.
    private class Window(panel:HomePanel,slot:ListeningSlot.Slot) {
        val panel=WeakReference(panel)
        private val slot=WeakReference(slot)
        fun visible()=slot.get()?.offscreen()==false
    }
    private val windows=WeakHashMap<View,Window>()
    fun owns(view:View)=windows.containsKey(view.rootView)
    fun active(view:View)=windows.isNotEmpty() && windows[view.rootView]?.visible()==true
    fun begin(root:View,panel:HomePanel,slot:ListeningSlot.Slot) { windows[root.rootView]=Window(panel,slot) }
    fun panel(view:View):HomePanel?=windows[view.rootView]?.takeIf { it.visible() }?.panel?.get()?.takeIf {
        it.isShown && it.rootView===view.rootView && it.width>0 && it.height>0
    }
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
    // Only the first confirmed recommendation page may wait for rows. Never hold a draw
    // while QQ populates its adapter, and never claim an unknown page or hide a refresh.
    private var firstHome=true
    private var checkFirstFrame=true
    private var loadingUntil=0L
    private val loading get()=loadingUntil!=0L
    // Rotating the player or updating the adapter can invalidate a GONE list. Let QQ
    // lay out the new cells while the existing panel remains the only visible surface.
    private var refreshingUntil=0L
    private val refreshing get()=refreshingUntil!=0L
    private val nativeVisibility get()=if (loading || refreshing) View.INVISIBLE else View.GONE
    private var held=false
    private var categoryAway=false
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
    private val sources=HomeUpdates()
    // Image replacement and notifyItemChanged on a hidden adapter need not schedule
    // a window traversal. Only inspect already-bound sources, never walk the desktop here.
    private var warmup=0
    private val probe=object:Runnable {
        override fun run() {
            val slot=owned ?: return
            if (!active) return
            if (!categoryAway && !slot.shifted() && !covered && !loading && !refreshing && panel.isShown && root.windowVisibility==View.VISIBLE) {
                runCatching {
                    if (slot.pending() || sources.pending() || sources.changedRows() || sources.textChanged()) schedule(0)
                    else panel.refreshArt(redraw=warmup>0)
                }.onFailure { schedule() }
            }
            val delay=when {
                warmup>0 -> { warmup--;260L }
                Yinli.enabled("eco") -> 1800L
                else -> 850L
            }
            main.postDelayed(this,delay)
        }
    }
    private fun watch() {
        main.removeCallbacks(probe)
        warmup=3
        main.postDelayed(probe,150L)
    }
    private fun validOwner(slot:ListeningSlot.Slot)=slot.safeParent() && slot.feed.visibility==nativeVisibility && panel.parent===slot.frame
    private fun canAct(slot:ListeningSlot.Slot)=active && !categoryAway && !refreshing && !covered && validOwner(slot) && !slot.moved() &&
        panel.isShown && root.windowVisibility==View.VISIBLE && !slot.covered(panel)

    private fun yieldToSibling() {
        covered=true
        panel.visibility=View.GONE
    }
    private val guard=ViewTreeObserver.OnPreDrawListener {
        // Some skins set VISIBLE during Activity transitions. Keep suppressing exactly
        // our original list, never an animation, replacement, or newly selected page.
        val slot=owned
        if (slot!=null && slot.feed.visibility==View.VISIBLE && panel.parent===slot.frame &&
            slot.safeParent() && slot.sameCategory() && !slot.covered(panel) &&
            (held || nav()?.let(ListeningSlot::page)?.let { slot.feed.isInside(it) }==true)) {
            slot.feed.visibility=nativeVisibility
            schedule(0)
        }
        if (held) {
            // A paused desktop may still be visible in the outgoing Activity animation.
            // Do not scan it, or expose QQ by tearing down its replacement mid-frame.
            if (slot==null) return@OnPreDrawListener true
            if (slot.frame.isShown) {
                if (!validOwner(slot) || slot.covered(panel)) yieldToSibling()
                else if (covered) { covered=false;panel.visibility=View.VISIBLE }
            }
            return@OnPreDrawListener true
        }
        if (active && checkFirstFrame && owned==null && browsing==null && root.isAttachedToWindow) {
            checkFirstFrame=false
            // Global layout has finished. A successful insertion needs exactly one new layout
            // before the window can draw. A failed match never cancels the host frame.
            update.run()
            if (owned!=null) return@OnPreDrawListener false
        }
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
                // A page transformer may only set translationX, without scroll or layout.
                categoryAway!=slot.shifted() -> schedule(0)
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
    override fun onGlobalLayout() {
        if (firstHome) checkFirstFrame=true
        schedule()
    }
    override fun onScrollChanged() {
        // No tree traversal or rebind on vertical home scrolling or horizontal shelf gestures.
        val slot=owned ?: browsing
        if (slot!=null && slot===owned && slot.shifted() && slot.sameCategory()) {
            if (!categoryAway) schedule(0)
            return
        }
        if (categoryAway || slot==null || slot.moved()) { schedule();if (slot?.moved()==true) afterTransition() }
    }
    fun navigationChanged() {
        if (!active) return
        if (firstHome) checkFirstFrame=true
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
        active=true;checkFirstFrame=owned==null
        if (held) {
            held=false
            if (loading) loadingUntil=SystemClock.uptimeMillis()+1200
            if (refreshing) refreshingUntil=SystemClock.uptimeMillis()+1200
            watch()
        }
        root.viewTreeObserver.apply {
            removeOnPreDrawListener(guard)
            addOnGlobalLayoutListener(this@HomeFeed);addOnScrollChangedListener(this@HomeFeed)
            addOnPreDrawListener(guard)
        }
        schedule();afterTransition()
    }
    // Keep the same panel, scroll offsets and sampling guard across both player paths.
    // HostShell hides the entire desktop when inline. A separate Activity can leave it
    // visible briefly. Neither transition grants ownership to the underlying feed.
    fun hold() {
        if (!active) return
        active=false;held=owned!=null;waiting=null;cancelShortcut()
        main.removeCallbacks(settled);main.removeCallbacks(update);main.removeCallbacks(probe);sources.clear()
        root.viewTreeObserver.takeIf { it.isAlive }?.apply {
            removeOnGlobalLayoutListener(this@HomeFeed);removeOnScrollChangedListener(this@HomeFeed)
            if (!held) removeOnPreDrawListener(guard)
        }
    }
    fun pause() {
        hold()
        held=false;browsing=null
        root.viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(guard)
        release()
    }
    fun close() { closed=true;pause();savedFeed.clear();savedPosition=null }

    private fun release() {
        val slot=owned ?: return
        owned=null;covered=false;categoryAway=false
        if (active && browsing==null) afterTransition()
        main.removeCallbacks(probe);sources.clear()
        val hidden=nativeVisibility
        if (!loading) { savedFeed=WeakReference(slot.feed);savedPosition=panel.position() }
        loadingUntil=0L;refreshingUntil=0L
        try {
            panel.visibility=View.GONE
            (panel.parent as? ViewGroup)?.removeView(panel)
            panel.clear()
        } finally {
            HomeRendering.end(root)
            // Restore only the state we set. QQ may have hidden or removed its own list.
            if (slot.feed.visibility==hidden) slot.feed.visibility=View.VISIBLE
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
        if (root.windowVisibility!=View.VISIBLE && owned!=null) return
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
        if (old==null && HomeRendering.owns(root)) return
        if (old!=null) {
            if (!validOwner(old) || (!covered && panel.visibility!=View.VISIBLE)) { release();return }
            // Never use the centred-page discovery rule to tear down an already
            // identified child. Its parent clips and moves the panel with the page.
            if (old.shifted() && old.sameCategory() && old.feed.isInside(page)) {
                if (!categoryAway) {
                    categoryAway=true
                    main.removeCallbacks(probe)
                    cancelShortcut()
                }
                if (old.covered(panel)) yieldToSibling()
                else if (covered) { covered=false;panel.visibility=View.VISIBLE }
                return
            }
            if (categoryAway) {
                categoryAway=false
                val now=SystemClock.uptimeMillis()
                if (loading) loadingUntil=now+1200
                if (refreshing) refreshingUntil=now+1200
            }
            // During a full-size native replacement keep both music surfaces hidden. Never change the sibling.
            if (old.covered(panel) && !old.moved() && old.feed.isInside(page)) { yieldToSibling();return }
            if (!loading && !old.moved() && old.feed.isInside(page) &&
                (old.frame.width!=old.feed.width || old.frame.height!=old.feed.height || old.pending() || sources.pending() || (!refreshing && sources.changedRows()))) {
                val now=SystemClock.uptimeMillis()
                if (!refreshing) {
                    refreshingUntil=now+1200
                    old.feed.visibility=View.INVISIBLE
                    sources.requestLayout()
                    old.feed.requestLayout()
                }
                if (now>=refreshingUntil) release() else schedule(minOf(70L,refreshingUntil-now))
                return
            }
        }
        val slot=ListeningSlot.find(page,old?.feed)
        if (slot==null || (old!=null && (slot.feed!==old.feed || slot.frame!==old.frame))) {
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
        val topOfGlass=glassTop?.invoke()
        val bottom=overlap(frame,n,topOfGlass)
        if (frame.height-top-bottom<frame.dp(100)) { release();return }
        val now=SystemClock.uptimeMillis()
        val canWait=(firstHome && root.isAttachedToWindow) || (loading && now<loadingUntil)
        val pending=(old==null || loading) && slot.pending()
        if (pending && !canWait) { release();return }
        val data=HomeSource.read(slot,Yinli.config,n,sources)
        val incomplete=pending || !data.populated() || (HomeSource.SONGS in data.order && data.songs.isEmpty())
        if (incomplete && !canWait) {
            // A replacement adapter often sends clear and fill separately. Retain the
            // last frame but lock its actions until the same page has rebound.
            if (old!=null && !loading) {
                if (!refreshing) {
                    refreshingUntil=now+1200L
                    old.feed.visibility=View.INVISIBLE
                    old.feed.requestLayout()
                }
                if (now<refreshingUntil) { schedule(minOf(100L,refreshingUntil-now));return }
            }
            sources.clear();release();return
        }
        val dark=HostNavigation.dark(HostNavigation.read(n),n.background) ?: root.dark()
        if (refreshing) {
            slot.feed.visibility=View.GONE
            refreshingUntil=0L
        }
        panel.bind(data,dark,frame.width,incomplete)
        if (incomplete) {
            // INVISIBLE still measures and lays out incoming RecyclerView rows, without
            // painting them or exposing their touch targets. The header stays usable.
            if (!loading) loadingUntil=now+1200L
            schedule(minOf(100L,loadingUntil-now))
        } else {
            if (old==null || loading || !main.hasCallbacks(probe)) watch()
            loadingUntil=0L
        }
        // The last row can scroll fully clear of the controls even when painting under glass.
        panel.setInsets(bottom,topOfGlass!=null)
        if (old==null) {
            val lp=FrameLayout.LayoutParams(-1,-1).apply { topMargin=top }
            firstHome=false;checkFirstFrame=false;owned=slot
            HomeRendering.begin(root,panel,slot)
            slot.feed.visibility=nativeVisibility
            panel.visibility=View.VISIBLE
            if (savedFeed.get()===slot.feed) savedPosition?.let(panel::restore)
            savedPosition=null;savedFeed.clear()
            frame.addView(panel,frame.indexOfChild(slot.feed)+1,lp)
        } else {
            if (slot.feed.visibility!=nativeVisibility) slot.feed.visibility=nativeVisibility
            if (covered) { covered=false;panel.visibility=View.VISIBLE }
            val lp=panel.layoutParams as FrameLayout.LayoutParams
            if (lp.topMargin!=top) { lp.topMargin=top;panel.layoutParams=lp }
        }
    }
    private fun overlap(frame:FrameLayout,nav:ViewGroup,topOfGlass:Int?):Int {
        val clip=nav.parent as? View ?: return 0
        val bar=clip.parent as? View ?: return 0
        if (bar.height<=0 || bar.height>frame.height*.5f) return 0
        frame.getLocationInWindow(location);val end=location[1]+frame.height
        bar.getLocationInWindow(location)
        val nativeTop=location[1]
        val top=topOfGlass?.let { minOf(nativeTop,it) } ?: nativeTop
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
            if (current==null || current.feed!==slot.feed || slot.feed.visibility!=View.GONE || slot.pending() || sources.pending() || sources.changedRows() ||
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
