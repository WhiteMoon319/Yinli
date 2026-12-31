package io.github.whitemoon319.yinli.glass

import io.github.whitemoon319.yinli.Yinli
import io.github.whitemoon319.yinli.enabled

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.RelativeLayout
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import io.github.whitemoon319.yinli.FrostCanvas
import io.github.whitemoon319.yinli.GestureNavigation
import io.github.whitemoon319.yinli.HostUi
import io.github.whitemoon319.yinli.HomeRendering
import io.github.whitemoon319.yinli.order
import io.github.whitemoon319.yinli.GlassLog
import io.github.whitemoon319.yinli.activityOf
import io.github.whitemoon319.yinli.hasArtwork
import java.lang.ref.WeakReference

object GlassNavOverlay {
    private const val TAG = "QQMusicLrc_GlassControls"
    private const val LEGACY_TAG = "QQMusicLrc_GlassNavBar"
    internal const val DETAIL_ACTIVITY = "com.tencent.qqmusic.activity.base.FragmentActivityWithMinibar"
    private const val HOST_ACTIVITY = "com.tencent.qqmusic.activity.AppStarterActivity"
    private val main = Handler(Looper.getMainLooper())
    private var current: Session? = null
    private var lastController = WeakReference<Any>(null)
    private var lastMain = false
    @Volatile private var retired = false

    private fun ui(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) action() else main.post { action() }
    }

    private var lastNav = WeakReference<ViewGroup>(null)
    private var layoutKey = ""
    private var started = false
    fun reconfigure() = ui {
        val options = Yinli.config
        val key = listOf("glass", "glassStyle", "glassColor", "playerGlass", "edge", "immersive", "bottom", "corner", "width", "side", "tabs").joinToString { options.optString(it) }
        if (key != layoutKey) {
            layoutKey = key
            current?.close()
            lastNav.get()?.let { onNavChanged(it, selected(it) ?: -1) }
        }
    }

    @JvmStatic fun shutdown() {
        retired = true
        ui {
            current?.close()
            lastController.clear()
        }
    }

    @JvmStatic fun onMainFragmentChanged(controller: Any, active: Boolean) = ui {
        if (retired) return@ui
        lastController = WeakReference(controller)
        lastMain = active
        HostUi.navigationChanged()
        current?.takeIf { it.controller === controller }?.let {
            it.onDesktop = active
            it.layoutChanged = true
            if (!active) it.gate.acceptNav = false
            it.gate.invalidate()
        }
    }

    @JvmStatic fun onNavChanged(container: ViewGroup, selectedKey: Int) {
        if (retired) return
        // The first traversal can precede View.post. Remember only the candidate here.
        // homeNav still verifies its window, desktop, selected model and label at pre-draw.
        if (Looper.myLooper()==Looper.getMainLooper()) lastNav=WeakReference(container)
        // Some selection callbacks run inside a layout pass or before the items are attached.
        container.post {
            if (retired || !container.isAttachedToWindow) return@post
            val act = activityOf(container.context) ?: return@post
            if (act.javaClass.name != HOST_ACTIVITY ||
                act.isFinishing || act.isDestroyed) return@post
            try {
                lastNav = WeakReference(container)
                HostUi.navigationChanged()
                val all = readTabs(container)
                if (all.isEmpty()) { current?.close(); return@post }
                Yinli.reportTabs(all.joinToString(",") { it.title })
                val tabs = Yinli.config.order("tabs").mapNotNull { name -> all.find { it.title == name } }
                val items = tabs.ifEmpty { all }
                if (!started && Yinli.configReady()) {
                    started = true
                    val target = items.firstOrNull { it.title == Yinli.config.optString("start") }
                    if (target != null && target.key != selected(container)) container.postDelayed({
                        if (!retired && container.isAttachedToWindow && container.isShown) {
                            (0 until container.childCount).map { container.getChildAt(it) }.firstOrNull { it.tag == target.key }?.performClick()
                        }
                    }, 350)
                }
                if (!Yinli.enabled("glass") && !Yinli.enabled("playerGlass")) { current?.close(); return@post }
                if (items.isEmpty()) return@post
                val actual = selected(container) ?: selectedKey
                if (Yinli.enabled("glass") && items.none { it.key == actual } && all.any { it.key == actual }) {
                    if (current?.redirect != actual) container.post {
                        if (!retired && container.isAttachedToWindow && selected(container) == actual) {
                            current?.redirect = actual
                            (0 until container.childCount).map { container.getChildAt(it) }.firstOrNull { it.tag == items.first().key }?.performClick()
                        }
                    }
                } else current?.redirect = null
                val old = current
                if (old?.bottom?.nav === container && old.gate.isAttachedToWindow) {
                    old.layoutChanged = true
                    old.tabs = items
                    old.observedCount = container.childCount
                    old.selectedKey = actual
                    return@post
                }
                old?.close()
                val bottom = NativeBottom.find(container) ?: run {
                    GlassLog.w("unsupported native bottom layout, keeping QQ Music controls")
                    return@post
                }
                removeLegacy(act, container)
                val session = Session(act, bottom, items, actual)
                current = session
                session.attach()
            } catch (t: Throwable) {
                current?.close()
                GlassLog.e("attach failed, native controls restored", t)
            }
        }
    }

    // Called independently of the two glass switches. A translated native row is still authoritative.
    internal fun homeNav(activity:Activity):ViewGroup? {
        val nav=lastNav.get() ?: return null
        if (retired || activity.isFinishing || activity.isDestroyed || !nav.isAttachedToWindow ||
            !nav.isShown || nav.width<=0 || nav.height<=0 || nav.rootView!==activity.window.decorView ||
            activityOf(nav.context)!==activity || onDesktop(activity,controller(activity))!=true) return null
        // A QQ selection can settle after the callback. Keep the glass indicator in sync
        // on the same bounded checks that re-evaluate ownership of the page.
        val key=selected(nav) ?: return null
        current?.takeIf { it.bottom.nav===nav && it.selectedKey!=key }?.selectedKey=key
        return nav.takeIf { HostNavigation.homeSelected(it,key) }
    }

    internal fun glassTop(activity:Activity):Int?=current?.takeIf { it.act===activity }?.topInWindow()

    private fun controller(act:Activity)=runCatching { act.javaClass.getMethod("getBottomPlayController").invoke(act) }.getOrNull()
    private fun onDesktop(act:Activity, controller:Any?):Boolean? {
        if (controller!=null && controller===lastController.get()) return lastMain
        return runCatching {
            val top=act.javaClass.getMethod("getTopInAnimation").invoke(act)
            top?.javaClass?.simpleName?.let { it=="MainDesktopFragment" }
        }.getOrNull()
    }

    // One-time migration from the proof of concept. Its listener belongs to the old loader.
    private fun removeLegacy(act: Activity, nav: ViewGroup) {
        val stale = act.window.decorView.findViewWithTag<View>(LEGACY_TAG) ?: return
        val oldLoader = stale.javaClass.classLoader
        if (oldLoader != javaClass.classLoader) runCatching {
            Class.forName(javaClass.name, false, oldLoader).getMethod("reset").invoke(null)
        }
        (stale.parent as? ViewGroup)?.removeView(stale)
        if (nav.alpha == 0f) nav.alpha = 1f
        GlassLog.i("removed legacy overlay")
    }

    private fun readTabs(nav:ViewGroup)=HostNavigation.read(nav).map { GlassTab(it.key,it.title) }
    private fun selected(nav:ViewGroup)=HostNavigation.selected(nav)

    /** A playlist can own its own delayed ViewStub. Its native navigation model is empty.
     * Never replace the desktop session or redirect the selected tab from this window. */
    internal class Detail(private val act:Activity):ViewTreeObserver.OnGlobalLayoutListener {
        private val decor=act.window.decorView
        private var session:Session?=null
        private var active=false
        private var pending=false
        private var failed=false
        private val bind=Runnable {
            pending=false
            if (!active || failed || retired || act.isFinishing || act.isDestroyed || !decor.isAttachedToWindow) return@Runnable
            try {
                if (session?.attached()==true) return@Runnable
                session?.close();session=null
                val content=act.findViewById<ViewGroup>(android.R.id.content) ?: return@Runnable
                val bottom=NativeBottom.findDetail(content) ?: return@Runnable
                val next=Session(act,bottom,emptyList(),-1)
                session=next;next.attach()
            } catch (t:Throwable) {
                failed=true
                session?.close();session=null
                GlassLog.e("detail minibar attach failed",t)
            }
        }
        override fun onGlobalLayout() {
            if (active && !pending && !failed && session?.attached()!=true) pending=decor.post(bind)
        }
        fun start() {
            if (active || retired || !Yinli.enabled("playerGlass") || act.javaClass.name!=DETAIL_ACTIVITY) return
            active=true;failed=false
            decor.viewTreeObserver.addOnGlobalLayoutListener(this)
            onGlobalLayout()
        }
        fun pause() {
            active=false
            decor.removeCallbacks(bind);pending=false
            if (decor.viewTreeObserver.isAlive) decor.viewTreeObserver.removeOnGlobalLayoutListener(this)
        }
        fun close() { pause();session?.close();session=null }
    }

    private class Session(val act: Activity, val bottom: NativeBottom, initial: List<GlassTab>, key: Int) :
        ViewTreeObserver.OnPreDrawListener,
        ViewTreeObserver.OnGlobalLayoutListener, View.OnAttachStateChangeListener {
        val controller = if (bottom.detail) null else GlassNavOverlay.controller(act)
        var onDesktop = !bottom.detail && (GlassNavOverlay.onDesktop(act,controller) ?: true)
        val gate = TouchGate(act)
        var tabs by mutableStateOf(initial)
        var observedCount = bottom.nav.childCount
        var selectedKey by mutableStateOf(key)
        private var accent by mutableStateOf(
            if (Yinli.enabled("dynamic") && Yinli.track.hasArtwork) Yinli.track.accent else null,
        )
        private var bars by mutableStateOf(Bars(false, false))
        private var homeLayer by mutableStateOf<HomeLayer?>(null)
        private val panelLocation=IntArray(2)
        private var suspended=false
        private val sampler = PageSampler(main, bottom.page, gate)
        private val owner = GlassLifecycleOwner()
        private val cv = ComposeView(act)
        private var closed = false
        private var sampling = false
        var layoutChanged = true
        private val compactHeight = (BarSize.sampleHeight.value * bottom.host.resources.displayMetrics.density + 0.5f).toInt()

        /** Low-frequency fallback for a stationary page; real frames sample from onPreDraw. */
        private val sampleTick = object : Runnable {
            override fun run() {
                sampling = false
                if (closed || gate.visibility != View.VISIBLE || homeLayer != null || !gate.isShown) return
                sampler.request(SystemClock.uptimeMillis())
                startSampling()
            }
        }

        private fun startSampling() {
            if (sampling || closed || gate.visibility != View.VISIBLE || homeLayer != null || !gate.isShown) return
            sampling = true
            main.postDelayed(sampleTick, if (Yinli.enabled("eco")) 2000L else 1000L)
        }

        fun attached()=!closed && gate.isAttachedToWindow && bottom.frame.parent===bottom.host && bottom.nav.isAttachedToWindow

        fun attach() {
            val host = bottom.host
            host.findViewWithTag<View>(TAG)?.let { (it.parent as? ViewGroup)?.removeView(it) }
            gate.tag = TAG
            gate.windowChanged = { visible ->
                if (!closed) {
                    owner.running(visible && (bars.nav || bars.player))
                    if (visible) {
                        layoutChanged = true
                        startSampling()
                    } else {
                        sampler.stop(release = true)
                        main.removeCallbacks(sampleTick)
                        sampling = false
                    }
                }
            }
            gate.visibility = View.INVISIBLE
            gate.setViewTreeLifecycleOwner(owner)
            gate.setViewTreeSavedStateRegistryOwner(owner)
            // Never write composition, lifecycle or saved state tags on the host window.
            // The private owner and recomposer make hot reload independent of the previous loader.
            cv.setParentCompositionContext(cv.createLifecycleAwareWindowRecomposer(lifecycle = owner.lifecycle))
            cv.setContent {
                GlassBarScreen(tabs, selectedKey, bars, sampler.frame, homeLayer, accent, ::select) { r ->
                    gate.rect.set(r.left, r.top, r.right, r.bottom)
                }
            }
            gate.addView(cv, FrameLayout.LayoutParams(-1, -1))
            // Behind the native controls, immediately above the page. Dialogs and sheets stay above both.
            val params=if (bottom.detail) RelativeLayout.LayoutParams(-1,compactHeight).apply {
                addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
            } else FrameLayout.LayoutParams(-1,compactHeight,Gravity.BOTTOM)
            params.bottomMargin=GestureNavigation.overlap(host)
            host.addView(gate, host.indexOfChild(bottom.frame), params)
            bottom.nav.addOnAttachStateChangeListener(this)
            gate.addOnAttachStateChangeListener(this)
            with(host.viewTreeObserver) {
                addOnPreDrawListener(this@Session)
                addOnGlobalLayoutListener(this@Session)
            }
            GlassLog.i("attached isolated glass, tabs=$tabs selected=$selectedKey desktop=$onDesktop")
        }

        var redirect: Int? = null
        private val screen=IntArray(2)
        fun topInWindow():Int? {
            if (closed || !gate.isShown || gate.height<=0) return null
            val height=when {
                bars.player && Yinli.enabled("playerGlass") -> BarSize.playerBottom(bars.nav)+BarSize.playerHeight
                bars.nav && Yinli.enabled("glass") -> BarSize.bottom+BarSize.navHeight
                else -> return null
            }
            gate.getLocationInWindow(screen)
            return screen[1]+gate.height-(height.value*gate.resources.displayMetrics.density+0.5f).toInt()-bars.expandedPx
        }
        // Native pages use PageSampler. On Home the node belongs only to this window's
        // visible panel. Never sample the page behind a native replacement or a hidden tab.
        private fun syncHomeLayer() {
            val panel=if (gate.isShown && onDesktop) HomeRendering.panel(bottom.page) else null
            val source=panel?.glass
            val prior=homeLayer
            if (panel==null || source==null || !panel.isHardwareAccelerated && !source.node.hasDisplayList()) {
                if (prior!=null) homeLayer=null
                return
            }
            panel.getLocationInWindow(panelLocation);gate.getLocationInWindow(screen)
            val dx=panelLocation[0]-screen[0];val dy=panelLocation[1]-screen[1]
            if (prior?.source!==source || prior.dx!=dx || prior.dy!=dy) {
                sampler.stop(release=true)
                main.removeCallbacks(sampleTick)
                sampling=false
                homeLayer=HomeLayer(source,dx,dy)
            }
        }
        private var lastTap = 0L
        private var lastKey: Int? = null
        private fun select(key: Int) {
            if (closed || !gate.acceptNav || !onDesktop) return
            val now = SystemClock.uptimeMillis()
            if (key==selected(bottom.nav) && HostUi.returnToHome(act)) { lastTap=0L;return }
            if (Yinli.enabled("doubleTop") && key == selectedKey && key == lastKey && now - lastTap <= 350L) {
                lastTap = 0L
                HostUi.scrollUp(bottom.page)
                return
            }
            lastTap = now
            lastKey = key
            val nav = bottom.nav
            val index = (0 until nav.childCount).firstOrNull { nav.getChildAt(it).tag == key } ?: return
            val target = nav.getChildAt(index)
            try {
                val ok = target.performClick()
                // A page can reject or redirect a click. The host is the source of truth.
                selected(nav)?.let { selectedKey = it }
                HostUi.navigationChanged()
                GlassLog.i("click key=$key handled=$ok confirmed=$selectedKey")
            } catch (t: Throwable) {
                GlassLog.e("native tab click failed", t)
            }
        }

        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            gate.acceptNav = false
            main.post { if (!v.isAttachedToWindow) close() }
        }
        override fun onGlobalLayout() {
            val lp=gate.layoutParams as? ViewGroup.MarginLayoutParams
            val guard=GestureNavigation.overlap(bottom.host)
            if (lp!=null && lp.bottomMargin!=guard) {
                lp.bottomMargin=guard; gate.layoutParams=lp
            }
            layoutChanged = true
            // The user can add or remove tabs without changing the current selection.
            val count = bottom.nav.childCount
            if (!bottom.detail && count > 0 && count != observedCount) {
                observedCount = count
                onNavChanged(bottom.nav, selectedKey)
            }
        }

        override fun onPreDraw(): Boolean {
            if (closed) return true
            val nextAccent = if (Yinli.enabled("dynamic") && Yinli.track.hasArtwork) Yinli.track.accent else null
            if (accent != nextAccent) accent = nextAccent
            if (retired || act.isDestroyed || act.isFinishing || !gate.isAttachedToWindow) {
                main.post { close() }
                return true
            }
            // A PopupWindow can steal focus while every native control stays visible.
            // Let the window itself hide the whole subtree, never hide just its backing glass.
            if (!bottom.host.isShown) {
                if (!suspended) { suspended=true;sampler.stop(release=true);owner.running(false) }
                return true
            }
            if (suspended) {
                suspended=false;layoutChanged=true;owner.running(bars.nav || bars.player)
            }
            if (gate.windowVisibility != View.VISIBLE) return true
            try {
                val now = SystemClock.uptimeMillis()
                val next = bottom.update(onDesktop, now, layoutChanged, bars, gate.bottom)
                layoutChanged = false
                gate.acceptNav = next.nav && Yinli.enabled("glass")
                if (bars != next) {
                    if (next.expandedPx != bars.expandedPx) {
                        val lp = gate.layoutParams
                        lp.height = (compactHeight + next.expandedPx).coerceAtMost(bottom.host.height)
                        gate.layoutParams = lp
                    }
                    val report = next.nav != bars.nav || next.player != bars.player || (next.expandedPx > 0) != (bars.expandedPx > 0)
                    val resized=next.expandedPx!=bars.expandedPx
                    bars = next
                    if (!bottom.detail && (report || resized)) HostUi.navigationChanged()
                    val visible = (next.nav && Yinli.enabled("glass")) || (next.player && Yinli.enabled("playerGlass"))
                    gate.visibility = if (visible) View.VISIBLE else View.INVISIBLE
                    owner.running(visible)
                    if (report && next.nav) selected(bottom.nav)?.let { selectedKey = it }
                    if (!next.nav && !next.player) {
                        sampler.stop()
                        main.removeCallbacks(sampleTick)
                        sampling = false
                    }
                    if (report) GlassLog.i("nav=${next.nav} player=${next.player} desktop=$onDesktop selected=$selectedKey expanded=${next.expandedPx}")
                }
                syncHomeLayer()
                // Real scroll/animation frames refresh through onPreDraw. sampleTick
                // is only a low-frequency fallback for a stationary page, so idle
                // windows are not woken every 60ms just to redraw an unchanged page.
                if (gate.visibility == View.VISIBLE && homeLayer == null) {
                    sampler.request(now)
                    startSampling()
                }
            } catch (t: Throwable) {
                GlassLog.e("glass draw failed, restoring native controls", t)
                gate.visibility = View.INVISIBLE
                main.post { close() }
            }
            return true
        }

        fun close() {
            if (closed) return
            closed = true
            if (current === this) current = null
            gate.acceptNav = false
            gate.windowChanged = null
            main.removeCallbacks(sampleTick)
            sampling = false
            bottom.nav.removeOnAttachStateChangeListener(this)
            gate.removeOnAttachStateChangeListener(this)
            with(bottom.host.viewTreeObserver) {
                if (isAlive) {
                    removeOnPreDrawListener(this@Session)
                    removeOnGlobalLayoutListener(this@Session)
                }
            }
            runCatching { bottom.restore() }
            homeLayer=null
            runCatching { cv.disposeComposition() }
            runCatching { (gate.parent as? ViewGroup)?.removeView(gate) }
            runCatching { owner.destroy() }
            sampler.stop(release = true)
            GlassLog.i("detached, native controls restored")
        }
    }

    private class TouchGate(context: Context) : FrameLayout(context) {
        // RuntimeShader cannot draw into Frost's bitmap. Hiding this View to skip
        // the pass would invalidate the source window and request another sample.
        override fun dispatchDraw(canvas: Canvas) {
            if (canvas !is FrostCanvas) super.dispatchDraw(canvas)
        }

        val rect = RectF()
        var acceptNav = false
        var windowChanged: ((Boolean) -> Unit)? = null
        override fun onWindowVisibilityChanged(visibility: Int) {
            super.onWindowVisibilityChanged(visibility)
            windowChanged?.invoke(visibility == View.VISIBLE)
        }
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                if (!acceptNav || !rect.contains(ev.x, ev.y)) return false
                val r = rect.height() * 0.5f
                if (rect.width() < rect.height()) return false
                val dx = ev.x - ev.x.coerceIn(rect.left + r, rect.right - r)
                val dy = ev.y - rect.centerY()
                if (dx * dx + dy * dy > r * r) return false
            }
            return super.dispatchTouchEvent(ev)
        }
    }

}
