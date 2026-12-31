package io.github.whitemoon319.yinli

import android.graphics.*
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.*
import android.widget.*
import io.github.whitemoon319.yinli.glass.GlassNavOverlay
import io.github.whitemoon319.yinli.glass.QUEUE_RADIUS_DP
import io.github.whitemoon319.yinli.glass.QueueGlassOverlay
import java.util.WeakHashMap
import kotlin.math.abs

/** Sample a small strip of a sibling subtree. Never include the view drawing this surface. */
internal class Frost @JvmOverloads constructor(
    private val target: View,
    private val radius: Float,
    private val headerMode: Boolean = false,
    private val rawSample: Boolean = false,
    private val tintFallback: Boolean = false,
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = target.density * .55f }
    private val frame = RectF()
    private val clip = Path()
    private val a = IntArray(2); private val b = IntArray(2)
    private var image: Bitmap? = null
    private var spare: Bitmap? = null
    private var next = 0L
    private var active = false
    val dark = target.dark()
    private var tint = if (dark) 0xff0d0d0d.toInt() else 0xfffafafa.toInt()
    private val backdrop = Paint(Paint.FILTER_BITMAP_FLAG)
    private var progress=0f
    private var lastDraw=0L
    /** Kept as a void entry point for source/binary compatibility with smoke callers. */
    fun update(source: View?, scrolled: Boolean) {
        update(source, scrolled, false)
    }

    fun update(source: View?, scrolled: Boolean, force: Boolean): Boolean {
        val sampleSource=source?.takeUnless { HomeRendering.active(it) }
        if (sampleSource==null && (image!=null || spare!=null)) { image=null;spare=null;invalidateSelf() }
        val now = SystemClock.uptimeMillis()
        if (!force && active == scrolled && (now < next || headerMode && !scrolled)) return false
        active = scrolled
        next = now + if (Yinli.enabled("eco")) 330 else 120
        val bg = if (dark) 0xff19191c.toInt() else 0xfffafafa.toInt()
        if (!headerMode) tint = if (Yinli.enabled("dynamic")) mix(bg, Yinli.track.accent, if (dark) .125f else .07f) else bg
        var sampled = false
        if (sampleSource != null && scrolled && target.width > 0 && target.height > 0 && sampleSource !== target) runCatching {
            val scale = when {
                rawSample -> 2f
                headerMode -> 24f
                tintFallback -> 8f
                else -> 3f
            }
            val w = (target.width/scale).toInt().coerceAtLeast(2)
            val h = (target.height/scale).toInt().coerceAtLeast(2)
            // The queue snapshot is read by Compose while a new sample may be
            // written; alternate two buffers instead of overwriting the bitmap
            // that may still be on screen.
            val sample = if (rawSample) {
                spare?.takeIf { it.width == w && it.height == h }
                    ?: Bitmap.createBitmap(w,h, Bitmap.Config.ARGB_8888)
            } else {
                image?.takeIf { it.width == w && it.height == h }
                    ?: Bitmap.createBitmap(w,h, Bitmap.Config.ARGB_8888)
            }
            target.getLocationOnScreen(a); sampleSource.getLocationOnScreen(b)
            val c = Canvas(sample); sample.eraseColor(tint)
            c.scale(w.toFloat()/target.width, h.toFloat()/target.height)
            c.translate((b[0]-a[0]).toFloat(),(b[1]-a[1]).toFloat())
            // A software Canvas cannot replay the RuntimeShader backdrop used by
            // the custom glass bars. Skip that overlay while sampling so the
            // queue still gets the page pixels behind it.
            val overlay = sampleSource.findViewWithTag<View>(GlassNavOverlay.TAG)
            val overlayVisibility = overlay?.visibility
            try {
                if (overlay != null && overlay.visibility == View.VISIBLE) overlay.visibility = View.INVISIBLE
                sampleSource.draw(c)
            } finally {
                if (overlay != null && overlayVisibility != null) overlay.visibility = overlayVisibility
            }
            if (rawSample) {
                val old = image
                image = sample
                spare = old?.takeIf { it !== sample && it.width == w && it.height == h }
            } else {
                image = sample
            }
            sampled = true
        }.onFailure { image = null; spare = null; GlassLog.w("frost sample failed: $it") }
        invalidateSelf()
        return sampled
    }
    fun snapshot(): Bitmap? = image
    fun clear() {
        if (image != null) {
            image = null
            invalidateSelf()
        }
        spare = null
    }
    override fun draw(c:Canvas) {
        if (bounds.isEmpty) return
        if (headerMode) {
            val now=SystemClock.uptimeMillis()
            val step=(now-lastDraw).coerceIn(1,35)/170f
            lastDraw=now
            progress=if (active) minOf(1f,progress+step) else maxOf(0f,progress-step)
            val blend=progress*progress*(3f-2f*progress)
            if (blend>0f) {
                // Mask text under the tabs. Sampling only the sibling content keeps icons crisp.
                paint.color=alpha(tint,(blend*255f).toInt())
                c.drawRect(bounds,paint)
                image?.let {
                    backdrop.alpha=(blend*62f).toInt()
                    c.drawBitmap(it,null,bounds,backdrop)
                }
                paint.color=alpha(if (dark) Color.WHITE else Color.BLACK,(blend*7f).toInt())
                c.drawRect(bounds,paint)
            }
            if (progress>0f && progress<1f) target.postInvalidateOnAnimation()
            return
        }
        frame.set(bounds); frame.inset(edge.strokeWidth/2,edge.strokeWidth/2)
        clip.rewind(); clip.addRoundRect(frame,radius,radius,Path.Direction.CW)
        val save = c.save(); c.clipPath(clip)
        val bitmap = if (active) image else null
        if (bitmap != null) {
            c.drawBitmap(bitmap,null,frame,backdrop)
            if (tintFallback) {
                // Fallback (no Compose backdrop): soften the low-resolution page
                // snapshot with a translucent theme tint instead of drawing it sharp.
                paint.color = alpha(tint, 160)
                c.drawRect(frame, paint)
            }
        } else {
            // Opaque fallback only when no snapshot is available.
            paint.color = alpha(tint, 224)
            c.drawRect(frame,paint)
        }
        edge.color = alpha(if (dark) Color.WHITE else Color.GRAY,if (active) 88 else 40)
        c.drawPath(clip,edge); c.restoreToCount(save)
    }

    override fun setAlpha(value:Int) = Unit
    override fun setColorFilter(filter:ColorFilter?) = Unit
    @Deprecated("Deprecated in Android") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

internal class QueueStyle(private val panel: View, private val source: View?, private val dismissed: (QueueStyle)->Unit) : View.OnAttachStateChangeListener {
    private val container = panel.parent as? ViewGroup
    private val main = Handler(Looper.getMainLooper())
    private val overlap = container is FrameLayout ||
        container?.javaClass?.name?.contains("CoordinatorLayout") == true
    private val original = panel.background
    private val outline = panel.outlineProvider
    private val clipped = panel.clipToOutline
    private val elevation = panel.elevation
    private val lp = panel.layoutParams as? ViewGroup.MarginLayoutParams
    private val margins = intArrayOf(lp?.leftMargin ?: 0,lp?.rightMargin ?: 0,lp?.bottomMargin ?: 0)
    private val radius = panel.dp(QUEUE_RADIUS_DP).toFloat()
    private val surface = Frost(panel,radius,rawSample = overlap,tintFallback = !overlap)
    private val glass = container?.takeIf { overlap }?.let { QueueGlassOverlay(panel.context, surface.dark) }
    private val saved = HashMap<View, Drawable?>()
    private val hiddenSep = HashMap<View, Int>()
    private val watched = WeakHashMap<View, Pair<Class<*>, Any>>()
    private var lastSweep = 0L
    private var lastSourceRequest = 0L
    private var sourcePending = false
    private var closed = false
    private var backgroundOwned = false
    private var sampleRetries = 0
    private var geometryPending = false
    private var watching = false
    private var sourceWatching = false
    private var sourceObserver: ViewTreeObserver? = null
    private var sourceWarned = false
    private val sampleLocation = IntArray(2)
    private var sampledWidth = -1
    private var sampledHeight = -1
    private var sampledX = Int.MIN_VALUE
    private var sampledY = Int.MIN_VALUE
    private val update: Runnable = Runnable {
        if (!closed && panel.isAttachedToWindow) sampleNow(force = false)
    }
    private val trailingSourceSample: Runnable = Runnable {
        sourcePending = false
        if (closed || !panel.isAttachedToWindow || !panel.isShown) return@Runnable
        lastSourceRequest = SystemClock.uptimeMillis()
        panel.removeCallbacks(update)
        // This is the coalesced final redraw; bypass Frost's own 120ms
        // throttle so a delayed UI thread cannot drop it again.
        sampleNow(force = true)
    }
    private val geometrySample: Runnable = Runnable {
        geometryPending = false
        sourcePending = false
        panel.removeCallbacks(trailingSourceSample)
        if (!closed && panel.isAttachedToWindow) sampleNow(force = true)
    }
    private val sourceDraw = ViewTreeObserver.OnDrawListener {
        if (closed || !panel.isAttachedToWindow || !panel.isShown) return@OnDrawListener
        val now = SystemClock.uptimeMillis()
        val interval = if (Yinli.enabled("eco")) 400L else 200L
        val elapsed = now - lastSourceRequest
        if (elapsed >= interval) {
            sourcePending = false
            panel.removeCallbacks(trailingSourceSample)
            lastSourceRequest = now
            panel.removeCallbacks(update)
            panel.postDelayed(update, 0)
        } else if (!sourcePending) {
            // Coalesce the last redraw inside the throttle window instead of
            // dropping it and leaving the snapshot one frame behind.
            sourcePending = true
            panel.postDelayed(trailingSourceSample, interval - elapsed)
        }
    }
    /**
     * The glass layer is a sibling directly below the native panel in its parent,
     * never a child of the panel. The native dialog therefore owns the height
     * completely; the overlay only follows the panel's bounds each pre-draw.
     */
    private val watch = ViewTreeObserver.OnPreDrawListener {
        if (panel.isAttachedToWindow) {
            syncGlass()
            checkGeometrySample()
        }
        val now = SystemClock.uptimeMillis()
        if (panel.isAttachedToWindow && now - lastSweep >= 60L) {
            lastSweep = now
            runCatching { sweep() }
        }
        true
    }

    private fun sampleNow(force: Boolean) {
        if (force) sampleRetries = 0
        val sampled = surface.update(source, true, force)
        val snapshot = surface.snapshot()
        glass?.update(snapshot)
        if (sampled || force) {
            panel.getLocationOnScreen(sampleLocation)
            val geometryChanged = panel.width != sampledWidth || panel.height != sampledHeight ||
                sampleLocation[0] != sampledX || sampleLocation[1] != sampledY
            sampledWidth = panel.width
            sampledHeight = panel.height
            sampledX = sampleLocation[0]
            sampledY = sampleLocation[1]
            if (sampled) {
                sampleRetries = 0
                if (geometryChanged) {
                    GlassLog.i("queue sample ${panel.width}x${panel.height}@${sampleLocation[0]},${sampleLocation[1]}")
                }
            }
        }
        if (!sampled && snapshot == null && sampleRetries < 2) {
            sampleRetries++
            panel.postDelayed(this@QueueStyle.update, 220L)
        }
    }

    private fun checkGeometrySample() {
        if (closed || geometryPending) return
        if (source == null) {
            if (!sourceWarned) {
                sourceWarned = true
                GlassLog.w("queue sample source unavailable")
            }
            return
        }
        val width = panel.width
        val height = panel.height
        if (width <= 0 || height <= 0) return
        panel.getLocationOnScreen(sampleLocation)
        if (width == sampledWidth && height == sampledHeight &&
            sampleLocation[0] == sampledX && sampleLocation[1] == sampledY) return
        geometryPending = true
        val delay = if (sampledWidth < 0 || sampledHeight < 0) 0L
        else if (Yinli.enabled("eco")) 200L else 80L
        panel.postDelayed(geometrySample, delay)
    }

    private fun syncGlass() {
        val view = glass?.view ?: return
        if (view.parent == null) return
        val width = panel.width
        val height = panel.height
        if (width <= 0 || height <= 0) return
        val params = view.layoutParams ?: return
        if (params.width != width || params.height != height) {
            params.width = width
            params.height = height
            view.layoutParams = params
        }
        if (view.x != panel.x) view.x = panel.x
        if (view.y != panel.y) view.y = panel.y
        if (view.scaleX != panel.scaleX) view.scaleX = panel.scaleX
        if (view.scaleY != panel.scaleY) view.scaleY = panel.scaleY
        glass.updateScale(panel.scaleX, panel.scaleY)
        if (view.rotation != panel.rotation) view.rotation = panel.rotation
        if (view.pivotX != panel.pivotX) view.pivotX = panel.pivotX
        if (view.pivotY != panel.pivotY) view.pivotY = panel.pivotY
        if (view.alpha != panel.alpha) view.alpha = panel.alpha
        val visible = panel.visibility == View.VISIBLE
        val glassVisible = view.visibility == View.VISIBLE
        if (visible != glassVisible) view.visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }

    /**
     * Runtime structural clean-up of the dialog's own chrome (no resource ids):
     *  - full-width containers carrying a background plate become transparent so
     *    the glass surface is visible through the whole sheet;
     *  - full-width childless thin Views (native divider/shadow strips) are hidden
     *    without changing layout;
     *  - every RecyclerView child is cleaned synchronously when attached/bound so
     *    fling/scroll never shows a native row plate for a frame.
     */
    private fun sweep() {
        if (!panel.isAttachedToWindow || panel.width <= 0) return
        for (v in panel.nodes(20)) {
            if (v === panel) continue
            if (v.javaClass.name.contains("RecyclerView")) attachRecycler(v)
            val full = v.width >= panel.width * .78f
            if (!full || v is ImageView || v is TextView) continue
            val children = (v as? ViewGroup)?.childCount ?: 0
            if (v.width >= panel.width * .90f && v.height in 1..panel.dp(24) && children == 0) {
                if (v.visibility == View.VISIBLE) {
                    hiddenSep.putIfAbsent(v, v.visibility)
                    v.visibility = View.INVISIBLE
                }
                continue
            }
            val bg = v.background ?: continue
            if (v.height >= panel.height * .45f || v.height >= panel.dp(40)) {
                if (!saved.containsKey(v)) saved[v] = bg
                v.background = null
            }
        }
    }

    private fun dropBackground(v: View) {
        if (v is ImageView || v is TextView) return
        val bg = v.background ?: return
        if (!saved.containsKey(v)) saved[v] = bg
        v.background = null
    }

    /** Called as a RecyclerView row is attached (after binding, before it is drawn). */
    private fun clearItemPlates(item: View) {
        dropBackground(item)
        val group = item as? ViewGroup ?: return
        for (i in 0 until group.childCount) {
            val c = group.getChildAt(i) ?: continue
            if (c is ViewGroup) dropBackground(c)
        }
    }

    private fun attachRecycler(rv: View) {
        if (watched.containsKey(rv)) return
        try {
            val iface = Class.forName("androidx.recyclerview.widget.RecyclerView\$OnChildAttachStateChangeListener",
                false, rv.javaClass.classLoader)
            val proxy = java.lang.reflect.Proxy.newProxyInstance(rv.javaClass.classLoader, arrayOf(iface)) { _, method, args ->
                if (method.name == "onChildViewAttachedToWindow" && args != null && args.isNotEmpty()) {
                    (args[0] as? View)?.let { runCatching { clearItemPlates(it) } }
                }
                null
            }
            rv.javaClass.getMethod("addOnChildAttachStateChangeListener", iface).invoke(rv, proxy)
            watched[rv] = iface to proxy
        } catch (_: Throwable) {
        }
    }

    fun apply() {
        panel.addOnAttachStateChangeListener(this)
        if (lp != null) {
            lp.leftMargin += panel.dp(10); lp.rightMargin += panel.dp(10); lp.bottomMargin += panel.dp(8)
            panel.layoutParams = lp
        }
        panel.outlineProvider = panel.rounded(radius); panel.clipToOutline = true
        val container = container
        val glass = glass
        if (container != null && glass != null) {
            panel.background = null
            panel.elevation = 0f
            backgroundOwned = true
            val index = container.indexOfChild(panel).coerceAtLeast(0)
            container.addView(
                glass.view,
                index,
                ViewGroup.LayoutParams(panel.width.coerceAtLeast(0), panel.height.coerceAtLeast(0)),
            )
            glass.view.outlineProvider = panel.rounded(radius)
            glass.view.clipToOutline = true
            glass.view.x = panel.x
            glass.view.y = panel.y
            glass.update(null)
        } else {
            // Keep the previous sampled surface if the panel has no parent container.
            panel.background = surface
            backgroundOwned = true
        }
        if (panel.isAttachedToWindow) startWatching()
        sweep(); lastSweep = SystemClock.uptimeMillis()
        GlassLog.i(
            "queue glass ${panel.kind} ${panel.width}x${panel.height} parent=${container?.javaClass?.name} " +
                "layer=${glass?.let { container?.indexOfChild(it.view) }} panel=${container?.indexOfChild(panel)} " +
                "source=${source != null}",
        )
    }
    fun close(deferGlassRemoval: Boolean = false) {
        if (closed) return
        closed = true
        panel.removeCallbacks(update); panel.removeCallbacks(geometrySample); panel.removeCallbacks(trailingSourceSample)
        sourcePending = false
        geometryPending = false
        panel.removeOnAttachStateChangeListener(this)
        if (watching) runCatching { panel.viewTreeObserver.removeOnPreDrawListener(watch) }
        watching = false
        if (sourceWatching) runCatching { sourceObserver?.removeOnDrawListener(sourceDraw) }
        sourceWatching = false
        sourceObserver = null
        val glassView = glass?.view
        glass?.close()
        if (glassView != null) {
            val parent = glassView.parent as? ViewGroup
            if (parent != null) {
                if (deferGlassRemoval || !panel.isAttachedToWindow) {
                    // Removing a child while the parent is dispatching detach
                    // shifts its recorded child range; defer until that walk ends.
                    main.post { if (glassView.parent === parent) parent.removeView(glassView) }
                } else {
                    parent.removeView(glassView)
                }
            }
        }
        surface.clear()
        watched.forEach { (rv, p) -> runCatching { rv.javaClass.getMethod("removeOnChildAttachStateChangeListener", p.first).invoke(rv, p.second) } }
        watched.clear()
        if (backgroundOwned && (panel.background == null || panel.background === surface)) {
            panel.background = original
        }
        panel.elevation = elevation
        panel.outlineProvider=outline; panel.clipToOutline=clipped
        hiddenSep.forEach { (v, vis) -> if (v.visibility == View.INVISIBLE) v.visibility = vis }; hiddenSep.clear()
        saved.forEach { (v,d) -> if (v.background == null) v.background = d }; saved.clear()
        if (lp != null) { lp.leftMargin=margins[0];lp.rightMargin=margins[1];lp.bottomMargin=margins[2];panel.layoutParams=lp }
    }
    private fun startWatching() {
        if (closed || watching) return
        panel.viewTreeObserver.addOnPreDrawListener(watch)
        watching = true
        val source = source ?: return
        if (!sourceWatching) {
            runCatching {
                val observer = source.viewTreeObserver
                observer.addOnDrawListener(sourceDraw)
                sourceObserver = observer
                sourceWatching = true
            }
        }
    }
    override fun onViewAttachedToWindow(v:View) = startWatching()
    override fun onViewDetachedFromWindow(v:View) { close(deferGlassRemoval = true); dismissed(this) }
}

/** A rebuilt account row. Native account containers are never drawn; the four kept
 * native views (avatar, badge, nickname, arrow) keep their own data binding and clicks. */
internal class AccountPanel(context:Context) : FrameLayout(context) {
    var avatar:View?=null
    var badge:View?=null
    var label:View?=null
    var action:View?=null
    var onBlank:(()->Boolean)?=null
    init {
        clipChildren=false
        clipToPadding=false
        isClickable=true
        setOnClickListener { onBlank?.invoke() }
    }
    private fun px(dp:Float)=(dp*resources.displayMetrics.density+.5f).toInt()
    override fun onLayout(changed:Boolean,left:Int,top:Int,right:Int,bottom:Int) {
        val av=avatar
        val avLeft=px(20f); val avTop=px(18f); val avSize=av?.measuredWidth ?: px(50f)
        av?.layout(avLeft,avTop,avLeft+avSize,avTop+avSize)
        val centerY=avTop+avSize/2
        badge?.let {
            val size=it.measuredWidth
            val left=px(56f); val top=px(54f)
            it.layout(left,top,left+size,top+size)
        }
        label?.let {
            val h=it.measuredHeight; val left=px(78f)
            it.layout(left,centerY-h/2,left+it.measuredWidth,centerY-h/2+h)
        }
        action?.let {
            val size=it.measuredWidth; val left=px(142f)
            it.layout(left,centerY-size/2,left+size,centerY-size/2+size)
        }
    }
}

internal class Decorations(private val root:View) : ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnScrollChangedListener, ViewTreeObserver.OnPreDrawListener {
    private val opts = Yinli.config
    private val order = opts.order("top")
    private val needed = listOf("live","vip","shop","tips","dots","hint","round","topGlass","mine").any(opts::enabled) || order.isNotEmpty()
    private val hidden = WeakHashMap<View, Int>()
    private val targets = WeakHashMap<View, Int>()
    private data class Detached(val parent: ViewGroup, val index: Int, val params: ViewGroup.LayoutParams? = null)
    private val detached = HashMap<View, Detached>()
    private val panels = WeakHashMap<View, AccountPanel>()
    private val panelNames = WeakHashMap<View, TextView>()
    private val relocated = HashMap<View, Detached>()
    private val moved = WeakHashMap<View, Float>()
    private class Shape(val provider: ViewOutlineProvider?, val clip: Boolean, val mine: ViewOutlineProvider)
    private val shapes = WeakHashMap<View, Shape>()
    private val headers = HashMap<View, DesktopHeader>()
    private val worthRounding = Regex("(Album|PlayList|SongList|Cover).*(ImageView|CoverView|ImageLayout)", RegexOption.IGNORE_CASE)
    private var running = false
    private var folded = false
    private val collect = Runnable { applyNow() }
    private val resample = Runnable { if (running) runCatching { headers.values.forEach { it.sync() } } }

    private fun allNodes(v: View): Sequence<View> = sequence {
        yield(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            val c = v.getChildAt(i) ?: continue
            yieldAll(allNodes(c))
        }
    }

    private fun mainPager(): View? {
        for (v in allNodes(root)) {
            if (v.javaClass.simpleName.contains("MainDeskViewPager") && v.isShown) return v
        }
        return null
    }

    private fun pageOf(v: View): View? {
        var cur: View = v
        while (true) {
            val p = cur.parent as? View ?: return null
            if (p.javaClass.simpleName.contains("ViewPager")) return cur
            cur = p
        }
    }

    private fun applyNow() {
        if (!running || root.windowVisibility != View.VISIBLE) return
        folded = false
        runCatching { applyViews() }.onFailure { GlassLog.w("cleanup scan $it") }
        if (folded && running) {
            root.removeCallbacks(collect); root.postDelayed(collect, 68L)
        }
    }

    private fun enforce() {
        for (v in detached.keys) if (v.parent != null) detach(v)
        for ((v, target) in targets) {
            if (v.visibility == View.VISIBLE && target != View.VISIBLE) v.visibility = target
        }
    }

    fun start() {
        if (running) return
        running = true
        if (needed) {
            val tree = root.viewTreeObserver
            tree.addOnGlobalLayoutListener(this)
            tree.addOnPreDrawListener(this)
            if (opts.enabled("topGlass")) tree.addOnScrollChangedListener(this)
        }
        applyNow()
    }

    override fun onGlobalLayout() { if (running) applyNow() }
    override fun onPreDraw(): Boolean {
        if (running && root.windowVisibility == View.VISIBLE) enforce()
        return true
    }
    override fun onScrollChanged() {
        if (headers.isNotEmpty() && root.handler?.hasCallbacks(resample) != true) {
            root.postDelayed(resample, if (opts.enabled("eco")) 280L else 95L)
        }
    }

    private fun hide(v: View?, collapse: Boolean = true) {
        v ?: return
        val state = if (collapse) View.GONE else View.INVISIBLE
        targets[v] = state
        if (v.visibility != View.VISIBLE) return
        hidden.putIfAbsent(v, v.visibility)
        v.visibility = state
    }

    private fun detach(v: View?) {
        v ?: return
        val parent = v.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(v)
        if (index < 0) return
        detached.putIfAbsent(v, Detached(parent, index, v.layoutParams))
        parent.removeViewAt(index)
    }

    private data class Height(val before: Int, var applied: Int)
    private val heights = WeakHashMap<View, Height>()
    private val shrinking = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) { restoreHeight(v) }
    }

    private fun size(v: View, height: Int) {
        val lp = v.layoutParams ?: return
        if (lp.height == height) return
        val state = heights.getOrPut(v) {
            v.addOnAttachStateChangeListener(shrinking)
            Height(lp.height, height)
        }
        state.applied = height
        lp.height = height
        v.layoutParams = lp
    }

    private fun restoreHeight(v: View) {
        val state = heights.remove(v) ?: return
        v.removeOnAttachStateChangeListener(shrinking)
        val lp = v.layoutParams ?: return
        if (lp.height == state.applied) {
            lp.height = state.before
            if (v.isAttachedToWindow) v.layoutParams = lp
        }
        if (state.applied == 0 && v.visibility == View.GONE) hidden.remove(v)?.let { v.visibility = it }
        targets.remove(v)
    }

    private fun fold(row: View?) {
        row ?: return
        if (row.layoutParams?.height != 0) folded = true
        size(row, 0)
        hide(row)
    }

    private fun translate(v: View, delta: Float) {
        moved.putIfAbsent(v, v.translationX)
        if (v.translationX != delta) v.translationX = delta
    }

    private data class Paint(val background: Drawable?, val foreground: Drawable?)
    private val cleared = WeakHashMap<View, Paint>()
    private fun clearPaint(v: View) {
        if (!cleared.containsKey(v)) cleared.put(v, Paint(v.background, v.foreground))
        if (v.background != null) v.background = null
        if (v.foreground != null) v.foreground = null
    }

    private fun tabItems(view: View): List<Pair<String, View>> {
        var best: List<Pair<String, View>> = emptyList()
        for (g in allNodes(view).filterIsInstance<ViewGroup>()) {
            if (g.childCount < 2) continue
            val items = ArrayList<Pair<String, View>>()
            for (i in 0 until g.childCount) {
                val c = g.getChildAt(i) ?: continue
                if (c.visibility == View.GONE) continue
                val text = allNodes(c).filterIsInstance<TextView>()
                    .firstOrNull { !it.text.isNullOrBlank() && it.text.length in 1..12 }
                    ?.text?.toString()?.trim() ?: continue
                items.add(text to c)
            }
            if (items.size > best.size) best = items
        }
        return best
    }

    private fun tabs(view: View) {
        val titles = tabItems(view)
        if (titles.isEmpty()) return
        if (titles.size > 1) Yinli.reportTabs(titles.joinToString(",") { it.first }, true)
        if (!needed) return
        val sorted = order.mapNotNull { s -> titles.firstOrNull { it.first == s } }.ifEmpty { titles }.filterNot {
            (it.first in listOf("直播", "看直播") && opts.enabled("live")) ||
                (it.first in listOf("商城", "音乐商城") && opts.enabled("shop"))
        }
        if (sorted.isEmpty()) return
        val removed = titles.filter { it !in sorted }
        if (removed.isNotEmpty()) {
            if (removed.any { it.second.isSelected || allNodes(it.second).any { v -> v.isSelected } }) {
                sorted.first().second.performClick()
            }
            // INVISIBLE keeps the LinearLayout slot stable so translation math below stays exact.
            removed.forEach { hide(it.second, false) }
            root.removeCallbacks(collect); root.postDelayed(collect, 450L)
        }
        if (order.isEmpty()) return
        var x = 0f
        for ((_, v) in sorted) {
            translate(v, x - v.left)
            x += v.width
        }
    }

    private fun tabsFix(view: View) = tabs(view)

    private val usernameClass = "LightTextView"

    private fun isUsername(v: View): Boolean =
        v is TextView && v.javaClass.simpleName == usernameClass && !v.text.isNullOrBlank() && v.isShown

    private fun accountCardOf(name: View): View? {
        var cur: View = name
        while (true) {
            val p = cur.parent as? View ?: return null
            if (p.javaClass.simpleName.contains("RecyclerView")) return cur
            cur = p
        }
    }

    private fun rectIn(v: View, ancestor: View): Rect {
        val a = IntArray(2); val b = IntArray(2)
        v.getLocationInWindow(a); ancestor.getLocationInWindow(b)
        return Rect(a[0] - b[0], a[1] - b[1], a[0] - b[0] + v.width, a[1] - b[1] + v.height)
    }

    private fun account(card: View, initialName: TextView? = null) {
        val holder = card as? ViewGroup ?: return
        val h = card.dp(84)
        val row = card.parent as? ViewGroup
        val built = panels[card]
        if (built != null) {
            if (built.parent !== card) {
                val w = built.measuredWidth.takeIf { it > 0 } ?: (root.resources.displayMetrics.widthPixels - card.dp(29))
                holder.addView(built, ViewGroup.LayoutParams(w, h))
            }
            // Keep every native child attached (the host ViewHolder lazy-finds them by id),
            // but hidden. Their visibility is enforced again before each frame.
            for (i in 0 until holder.childCount) {
                val child = holder.getChildAt(i)
                if (child !== built) hide(child)
            }
            clearPaint(card)
            size(card, h)
            if (row != null && row.childCount == 1) size(row, h)
            applyNameColor(card)
            return
        }

        val nodes = card.nodes(14).filter { it.isShown && it.width > 0 && it.height > 0 }.toList()
        val name = (nodes.filterIsInstance<TextView>().firstOrNull {
            it.javaClass.simpleName == usernameClass && !it.text.isNullOrBlank()
        } ?: initialName) ?: return

        // Avatar: QQ uses AsyncEffectImageView in the top-left of the account row.
        val avatar = nodes.filterIsInstance<ImageView>().filter {
            it.javaClass.simpleName.contains("AsyncEffectImageView") &&
                it.width >= card.width * 0.10f && it.width <= card.width * 0.45f &&
                it.height >= card.height * 0.20f && it.height <= card.height * 0.95f &&
                abs(it.width - it.height) <= minOf(it.width, it.height) * 0.25f &&
                rectIn(it, card).left <= card.width * 0.45f
        }.maxByOrNull { it.width.toLong() * it.height }
            ?: nodes.filterIsInstance<ImageView>().filter {
                it.width >= card.width * 0.10f &&
                    abs(it.width - it.height) <= minOf(it.width, it.height) * 0.25f &&
                    rectIn(it, card).left <= card.width * 0.30f && rectIn(it, card).top < card.height * 0.45f
            }.maxByOrNull { it.width.toLong() * it.height }
            ?: run {
                clearPaint(card)
                return
            }

        val avRect = rectIn(avatar, card)
        val badge = nodes.filterIsInstance<ImageView>().filter {
            it !== avatar &&
                it.javaClass.simpleName == "ImageView" &&
                it.width in 1..(avatar.width * 0.5f).toInt() &&
                it.height in 1..(avatar.height * 0.5f).toInt() &&
                rectIn(it, card).centerX() >= avRect.left + avRect.width() / 2 &&
                rectIn(it, card).centerY() >= avRect.top + avRect.height() / 2
        }.minByOrNull {
            val r = rectIn(it, card)
            abs(r.right - avRect.right) + abs(r.bottom - avRect.bottom)
        }

        val nr = rectIn(name, card)
        val arrow = nodes.filterIsInstance<ImageView>().filter {
            it !== avatar && it !== badge &&
                it.width in 1..(card.width * 0.14f).toInt() && it.height in 1..(card.height * 0.35f).toInt() &&
                rectIn(it, card).left >= nr.right - name.width * 0.15f &&
                rectIn(it, card).left <= nr.right + card.width * 0.18f &&
                rectIn(it, card).centerY() in nr.top - name.height / 2..nr.bottom + name.height / 2
        }.minByOrNull {
            val r = rectIn(it, card)
            abs(r.left - nr.right) + abs(r.centerY() - nr.centerY())
        }

        var info: View? = null
        var climb = name.parent as? View
        while (climb != null && climb !== card) {
            if (climb.isClickable) { info = climb; break }
            climb = climb.parent as? View
        }

        val kept = listOfNotNull(avatar, badge, name, arrow)
        val origins = HashMap<View, Detached>()
        for (v in kept) {
            val parent = v.parent as? ViewGroup ?: continue
            origins[v] = Detached(parent, parent.indexOfChild(v), v.layoutParams)
        }
        for (v in kept) (v.parent as? ViewGroup)?.removeView(v)

        val children = (0 until holder.childCount).map { holder.getChildAt(it) }
        for (child in children) {
            if (child !== holder && child.parent === holder) hide(child)
        }
        relocated.putAll(origins)

        val panel = AccountPanel(card.context)
        for (v in kept) {
            v.translationX = 0f; v.translationY = 0f
            v.visibility = View.VISIBLE
        }
        panel.avatar = avatar
        panel.badge = badge
        panel.label = name
        panel.action = arrow
        panel.onBlank = {
            var handled = false
            for (c in listOfNotNull(info, card)) if (c.performClick()) { handled = true; break }
            handled
        }
        panel.addView(avatar, FrameLayout.LayoutParams(card.dp(50), card.dp(50)))
        badge?.let { panel.addView(it, FrameLayout.LayoutParams(card.dp(14), card.dp(14))) }
        name.maxLines = 1
        panel.addView(name, FrameLayout.LayoutParams(card.dp(64), ViewGroup.LayoutParams.WRAP_CONTENT))
        arrow?.let { panel.addView(it, FrameLayout.LayoutParams(card.dp(20), card.dp(20))) }

        val width = card.width.takeIf { it > 0 } ?: (root.resources.displayMetrics.widthPixels - card.dp(29))
        holder.addView(panel, ViewGroup.LayoutParams(width, h))
        panels[card] = panel
        panelNames[card] = name
        clearPaint(card)
        info?.let(::clearPaint)
        size(card, h)
        if (row != null) {
            clearPaint(row)
            if (row.childCount == 1) size(row, h)
        }
        applyNameColor(card)
        GlassLog.i("account rebuilt ${card.width}x${card.height} panel=${width}x${h}")
    }

    private fun applyNameColor(card: View) {
        val name = panelNames[card] ?: card.nodes(12).filterIsInstance<TextView>().firstOrNull {
            it.javaClass.simpleName == usernameClass && !it.text.isNullOrBlank()
        } ?: return
        colors.putIfAbsent(name, name.textColors)
        val fg = if (root.dark()) 0xfff2f3f7.toInt() else 0xff202127.toInt()
        if (name.currentTextColor != fg) name.setTextColor(fg)
    }

    private val colors = WeakHashMap<TextView, ColorStateList>()
    private val logged = WeakHashMap<View, Boolean>()

    private fun directChildOfRecycler(v: View): View? {
        var cur: View = v
        while (true) {
            val p = cur.parent as? View ?: return null
            if (p.javaClass.simpleName.contains("RecyclerView")) return cur
            cur = p
        }
    }

    private fun isVipPromoTitle(text: String?): Boolean {
        val t = text?.trim()?.replace(" ", "") ?: return false
        if (t.isEmpty() || t.length > 24) return false
        return t == "VIP专属歌曲推荐" || t == "VIP专属歌曲" || t == "VIP专属推荐" ||
            t == "VIP专属歌单推荐" || t == "会员专属歌曲推荐" ||
            t.contains("VIP专属") || t.contains("会员专属")
    }

    private fun foldPromoSection(tv: TextView) {
        val header = directChildOfRecycler(tv) ?: return
        val list = header.parent as? ViewGroup ?: return
        val index = list.indexOfChild(header)
        if (index < 0) return
        fold(header)
        for (j in index + 1 until minOf(list.childCount, index + 3)) {
            val next = list.getChildAt(j) ?: continue
            val n = next.kind
            if (n.contains("BlockGrid") || n.contains("BlockRoom") || n.contains("RecyclerView")) {
                fold(next)
                break
            }
            if (next is ViewGroup && next.height > root.dp(80)) break
        }
    }

    private fun foldMineSection(tv: TextView) {
        if (tv.text?.toString()?.trim() != "大家都爱听") return
        val header = directChildOfRecycler(tv) ?: return
        val list = header.parent as? ViewGroup ?: return
        val index = list.indexOfChild(header)
        if (index < 0) return
        fold(header)
        for (j in index + 1 until minOf(list.childCount, index + 4)) {
            val next = list.getChildAt(j) ?: continue
            if (next is ViewGroup && (next.kind.contains("BlockGrid") || next.kind.contains("BlockRoom") || next.kind.contains("RecyclerView"))) {
                fold(next)
                break
            }
            if (next is ViewGroup && next.height > root.dp(120)) break
        }
    }

    private fun insideTabView(v: View): Boolean {
        var p = v.parent as? View
        var hops = 0
        while (p != null && hops++ < 8) {
            val n = p.javaClass.simpleName
            if (n.contains("TabView") || n.contains("TabItem") || n.contains("TitleTab")) return true
            p = p.parent as? View
        }
        return false
    }

    private fun mineRule(v: View) {
        val name = v.kind
        if (v is HorizontalScrollView && !name.contains("Entrance")) {
            fold(v.parent as? View)
            return
        }
        if (name == "HippyWormholeImplView") {
            fold(v.parent as? View)
            return
        }
        if (v is TextView && v.text?.toString()?.trim() == "大家都爱听") {
            foldMineSection(v)
        }
    }

    private fun hideMessageBadges(v: View) {
        for (c in allNodes(v)) {
            if (c === v) continue
            val n = c.kind
            if (n.contains("Badge") || (n == "ImageView" && c.width in 1..root.dp(24))) hide(c)
        }
    }

    private fun roundImage(v: ImageView) {
        if (v.width < root.dp(38) || abs(v.width - v.height) >= v.width * 0.15f) return
        var p = v.parent
        while (p is View) {
            if (p is AccountPanel) return
            p = p.parent
        }
        val name = v.kind
        val async = name.startsWith("Async") || name == "AsyncEffectImageView"
        if (!(worthRounding.containsMatchIn(name) || (async && v.width > root.dp(44)))) return
        if (v.contentDescription?.contains("头像") == true) return
        if (!shapes.containsKey(v)) {
            val provider = v.rounded(minOf(v.width * .21f, root.dp(22).toFloat()))
            shapes[v] = Shape(v.outlineProvider, v.clipToOutline, provider)
            v.outlineProvider = provider; v.clipToOutline = true
        }
    }

    private fun applyViews() {
        val pager = mainPager() ?: return
        val current = pager.nodes(60).toList()
        val mine = opts.enabled("mine"); val promo = opts.enabled("vip") || mine
        val top = opts.enabled("topGlass"); val hint = opts.enabled("hint")
        for (v in current) {
            if (v is ViewGroup && (v.kind.contains("RadarTopTab") || v.kind.contains("MainDeskTitleTab"))) {
                tabsFix(v)
            }
        }
        if (!needed) return
        val myPage = current.firstOrNull { isUsername(it) }?.let(::pageOf)

        // Rebuild the account card structurally whenever a LightTextView is present.
        if (promo) {
            val seen = HashSet<View>()
            for (v in current) {
                if (!isUsername(v)) continue
                val card = accountCardOf(v) ?: continue
                if (!seen.add(card)) continue
                account(card, v as TextView)
            }
        }

        val myPageRef = myPage
        for (v in current) {
            if (!v.isAttachedToWindow) continue
            val name = v.kind
            if ((top || hint) && name == "TranslationListenableRelativeLayout") {
                headers.getOrPut(v) { DesktopHeader(v, top, hint) }.apply(::hide, ::size)
            }
            if (hint && name.contains("SearchInputAnimationView")) hide(v, false)
            if (dotsEnabled() && name == "MessageCenterView") hideMessageBadges(v)
            if (dotsEnabled() && (name.contains("RedDot") || name.contains("Badge") || name.contains("RedPoint"))) hide(v)
            if (opts.enabled("tips") && (name.contains("GuideBubble") || name.contains("FloatPendant") ||
                    name.contains("FloatingAd") || name.contains("BubbleTip") || name.contains("GuideView"))) hide(v)
            if (opts.enabled("live") && (name.contains("LiveEntrance") || name.contains("LiveTabView"))) hide(v)
            if (opts.enabled("shop") && (name.contains("MallEntrance") || name.contains("ShopEntrance"))) hide(v)
            if (promo && (name.contains("VipEarningModeEntrance") || name == "AdVipView" ||
                    name.contains("VipGiftView") || name.contains("VipBannerView"))) hide(v)
            if (promo && v is TextView && isVipPromoTitle(v.text?.toString())) foldPromoSection(v)
            if (mine && myPageRef != null && pageOf(v) === myPageRef) mineRule(v)
            if (opts.enabled("round") && v is ImageView) roundImage(v)
            if (v is TextView && v.isShown && v.width < root.dp(165) && v.text?.length in 2..6) {
                val text = v.text.toString().trim()
                val match = (opts.enabled("live") && text in listOf("直播", "看直播", "直播广场")) ||
                    (opts.enabled("shop") && text in listOf("商城", "音乐商城", "积分商城", "周边商城")) ||
                    (promo && text in listOf("签到", "每日签到", "开通会员", "会员中心", "升级会员", "开通绿钻"))
                if (match && !insideTabView(v)) {
                    val box = v.parent as? View
                    if (box is ViewGroup && box.isClickable && box.width <= root.width * .41f && box.height <= root.dp(110)) hide(box)
                    else if (v.isClickable) hide(v)
                }
            }
        }

        headers.entries.removeAll { (v, header) ->
            if (v.isAttachedToWindow) false else { header.close(); true }
        }
        if (top) resample.run()
    }

    private fun dotsEnabled() = opts.enabled("dots")

    fun stop() {
        running = false
        root.removeCallbacks(collect); root.removeCallbacks(resample)
        val tree = root.viewTreeObserver
        if (tree.isAlive) {
            tree.removeOnGlobalLayoutListener(this)
            tree.removeOnPreDrawListener(this)
            tree.removeOnScrollChangedListener(this)
        }
    }

    fun close() {
        stop()
        val stalePanels = panels.values.toList(); panels.clear()
        panelNames.clear()
        val originals = HashMap<View, Detached>()
        originals.putAll(detached); detached.clear()
        for ((v, d) in relocated) originals.putIfAbsent(v, d)
        relocated.clear()
        for (v in originals.keys) {
            val parent = v.parent as? ViewGroup
            if (parent is AccountPanel) parent.removeView(v)
        }
        for (pane in stalePanels) (pane.parent as? ViewGroup)?.removeView(pane)
        val restore = originals.entries.groupBy({ it.value.parent }, { it.key to it.value })
        for ((parent, items) in restore) {
            for ((v, d) in items.sortedBy { it.second.index }) {
                if (v.parent == null) {
                    d.params?.let { v.layoutParams = it }
                    parent.addView(v, d.index.coerceIn(0, parent.childCount))
                }
            }
        }
        heights.keys.toList().forEach(::restoreHeight)
        colors.forEach { (v, c) -> v.setTextColor(c) }; colors.clear()
        hidden.forEach { (v, state) -> v.visibility = state }; hidden.clear()
        cleared.forEach { (v, p) ->
            if (v.background == null) v.background = p.background
            if (v.foreground == null) v.foreground = p.foreground
        }; cleared.clear()
        logged.clear()
        targets.clear()
        moved.forEach { (v, x) -> v.translationX = x }; moved.clear()
        shapes.forEach { (v, s) ->
            if (v.outlineProvider === s.mine) { v.outlineProvider = s.provider; v.clipToOutline = s.clip }
        }; shapes.clear()
        headers.values.forEach { it.close() }; headers.clear()
    }
}
