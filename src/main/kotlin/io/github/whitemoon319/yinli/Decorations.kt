package io.github.whitemoon319.yinli

import android.graphics.*
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.*
import android.widget.*
import java.util.WeakHashMap
import kotlin.math.abs

/** Sample a small strip of a sibling subtree. Never include the view drawing this surface. */
internal class Frost(val target: View, private val radius: Float, private val headerMode: Boolean = false) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = target.density * .55f }
    private val frame = RectF()
    private val clip = Path()
    private val a = IntArray(2); private val b = IntArray(2)
    private var image: Bitmap? = null
    private var next = 0L
    private var active = false
    private val dark = target.dark()
    private var tint = if (dark) 0xff0d0d0d.toInt() else 0xfffafafa.toInt()
    private val backdrop = Paint(Paint.FILTER_BITMAP_FLAG)
    private var progress=0f
    private var lastDraw=0L
    private val blur = Yinli.config.optInt("blur",4).coerceIn(0,20)
    fun update(source: View?, scrolled: Boolean) {
        val now = SystemClock.uptimeMillis()
        if (active == scrolled && (now < next || headerMode && !scrolled)) return
        active = scrolled
        next = now + if (Yinli.enabled("eco")) 330 else 120
        val bg = if (dark) 0xff19191c.toInt() else 0xfffafafa.toInt()
        if (!headerMode) tint = if (Yinli.enabled("dynamic")) mix(bg, Yinli.track.accent, if (dark) .125f else .07f) else bg
        if (source != null && scrolled && target.width > 0 && target.height > 0 && source !== target) runCatching {
            val scale = (6 + blur * 2).coerceIn(if (headerMode) 24 else 6,38)
            val w = (target.width/scale).coerceAtLeast(2); val h = (target.height/scale).coerceAtLeast(2)
            val sample = image?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w,h, Bitmap.Config.ARGB_8888)
            target.getLocationOnScreen(a); source.getLocationOnScreen(b)
            val c = Canvas(sample); sample.eraseColor(tint)
            c.scale(w.toFloat()/target.width, h.toFloat()/target.height)
            c.translate((b[0]-a[0]).toFloat(),(b[1]-a[1]).toFloat())
            source.draw(c); image = sample
        }.onFailure { image = null }
        invalidateSelf()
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
        if (active) image?.let { c.drawBitmap(it,null,frame,backdrop) }
        paint.color = alpha(tint, if (active && image != null) (Yinli.config.optInt("opacity",62)*2.55f).toInt().coerceIn(126,244) else 224)
        c.drawRect(frame,paint)
        edge.color = alpha(if (dark) Color.WHITE else Color.GRAY,if (active) 88 else 40)
        c.drawPath(clip,edge); c.restoreToCount(save)
    }
    override fun setAlpha(value:Int) = Unit
    override fun setColorFilter(filter:ColorFilter?) = Unit
    @Deprecated("Deprecated in Android") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

internal class QueueStyle(private val panel: View, private val source: View?, private val dismissed: ()->Unit) : View.OnAttachStateChangeListener {
    private val original = panel.background
    private val outline = panel.outlineProvider
    private val clipped = panel.clipToOutline
    private val lp = panel.layoutParams as? ViewGroup.MarginLayoutParams
    private val margins = intArrayOf(lp?.leftMargin ?: 0,lp?.rightMargin ?: 0,lp?.bottomMargin ?: 0)
    private val radius = panel.dp(26).toFloat()
    private val surface = Frost(panel,radius)
    private val saved = HashMap<View, Drawable?>()
    private val update = Runnable { if (panel.isAttachedToWindow && panel.background === surface) surface.update(source,true) }
    fun apply() {
        panel.addOnAttachStateChangeListener(this)
        if (lp != null) {
            lp.leftMargin += panel.dp(10); lp.rightMargin += panel.dp(10); lp.bottomMargin += panel.dp(8)
            panel.layoutParams = lp
        }
        for (v in panel.nodes(4)) if (v !== panel && v.width >= panel.width*.9f && v.height >= panel.height*.45f && v.background != null) {
            saved[v]=v.background; v.background=null
        }
        panel.outlineProvider = panel.rounded(radius); panel.clipToOutline = true
        panel.background = surface; surface.update(null,false); panel.postDelayed(update,260)
        GlassLog.i("queue glass ${panel.kind} ${panel.width}x${panel.height}")
    }
    fun close() {
        panel.removeCallbacks(update); panel.removeOnAttachStateChangeListener(this)
        if (panel.background === surface) panel.background = original
        panel.outlineProvider=outline; panel.clipToOutline=clipped
        saved.forEach { (v,d) -> if (v.background == null) v.background = d }; saved.clear()
        if (lp != null) { lp.leftMargin=margins[0];lp.rightMargin=margins[1];lp.bottomMargin=margins[2];panel.layoutParams=lp }
    }
    override fun onViewAttachedToWindow(v:View) = Unit
    override fun onViewDetachedFromWindow(v:View) { close(); dismissed() }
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
    private val relocated = HashMap<View, Detached>()
    private val moved = WeakHashMap<View, Float>()
    private class Shape(val provider: ViewOutlineProvider?, val clip: Boolean, val mine: ViewOutlineProvider)
    private val shapes = WeakHashMap<View,Shape>()
    private val headers = HashMap<View,DesktopHeader>()
    private val vip = setOf("VipEarningModeEntranceView","AdVipView","VipEarningModeEntrancePagView","VipGiftView","VipBannerView")
    private val vipIds = listOf("jls","mye","myr","myu","myv","h_x","myh").map(root::hostId).filter { it > 0 }.toSet()
    private val imageIds = listOf("bdp","bdv","bdw","bcx","bdl","bdm","bdn","bdo").map(root::hostId).filter { it > 0 }.toSet()
    private val worthRounding = Regex("(Album|PlayList|SongList|Cover).*(ImageView|CoverView|ImageLayout)",RegexOption.IGNORE_CASE)
    private var running = false
    private var folded=false
    private val collect = Runnable { applyNow() }
    private fun applyNow() {
        if (!running || root.windowVisibility != View.VISIBLE) return
        folded=false
        if (opts.enabled("mine") || opts.enabled("vip")) runCatching { discover() }.onFailure { GlassLog.w("pane scan $it") }
        runCatching { applyViews() }.onFailure { GlassLog.w("layout skipped $it") }
        // A collapsed holder can bring another recommendation into the viewport.
        if (folded && running) {
            root.removeCallbacks(collect); root.postDelayed(collect,68L)
        }
    }
    // A ViewPager can re-show an INVISIBLE child while switching tabs without a new
    // layout pass. Re-assert our requested visibility before that frame is drawn.
    private fun enforce() {
        for (v in detached.keys) if (v.parent != null) detach(v)
        for ((v,target) in targets) {
            if (v.visibility == View.VISIBLE && target != View.VISIBLE) v.visibility = target
        }
        if (opts.enabled("mine") || opts.enabled("vip")) sweep()
    }
    // Pages can be rebound while offscreen: visibility-filtered traversal misses
    // freshly inflated VIP ornaments until the frame has already been composed.
    private val minePanes = WeakHashMap<View, Boolean>()
    // h03 also exists on the Home page; only the pane with h_v/haw is My Music.
    private fun discover() {
        val pager = root.child("main_desk_fragment_pager") ?: return
        val heading = root.hostId("h03")
        val stack = ArrayDeque<View>()
        stack.add(pager)
        while (stack.isNotEmpty()) {
            val v = stack.removeLast()
            if (v.id == heading && v.child("h_v")?.child("haw") != null) { minePanes[v] = true; continue }
            if (v is ViewGroup) for (i in 0 until v.childCount) stack.add(v.getChildAt(i))
        }
    }
    private fun sweep() {
        val card = root.hostId("mxo")
        for (round in 0..2) {
            if (minePanes.isEmpty()) discover()
            if (minePanes.isEmpty()) return
            var dropped = false
            for (pane in minePanes.keys.toList()) {
                if (!pane.isAttachedToWindow) { minePanes.remove(pane); dropped = true; continue }
                val stack = ArrayDeque<View>()
                stack.add(pane)
                while (stack.isNotEmpty()) {
                    val v = stack.removeLast()
                    if (v.id == card) { account(v); continue }
                    if (v is ViewGroup) for (i in 0 until v.childCount) stack.add(v.getChildAt(i))
                }
            }
            if (!dropped) return
        }
    }
    private val resample = Runnable { if (running) runCatching { updateHeader() } }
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
    override fun onGlobalLayout() {
        if (running) applyNow()
    }
    override fun onPreDraw(): Boolean {
        if (running && root.windowVisibility == View.VISIBLE) enforce()
        return true
    }
    override fun onScrollChanged() {
        if (headers.isNotEmpty() && root.handler?.hasCallbacks(resample) != true) root.postDelayed(resample, if (opts.enabled("eco")) 280L else 95L)
    }
    private fun updateHeader() {
        headers.values.forEach { it.sync() }
    }
    private fun hide(v: View?, collapse:Boolean = true) {
        v ?: return
        val state = if (collapse) View.GONE else View.INVISIBLE
        targets[v]=state
        if (v.visibility != View.VISIBLE) return
        hidden.putIfAbsent(v,v.visibility); v.visibility = state
    }
    // A ViewPager resume can re-show the VIP ornaments after pre-draw. Detach them so
    // a host rebind or animation cannot make them visible for a frame. Keep the
    // original parent/index to restore on hot reload or when the feature is disabled.
    private fun detach(v: View?) {
        v ?: return
        val parent = v.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(v)
        if (index < 0) return
        detached.putIfAbsent(v, Detached(parent, index, v.layoutParams))
        parent.removeViewAt(index)
    }
    // RecyclerView's LayoutManager can continue measuring even a GONE child at its
    // adapter height. Return that space, and undo our changes when a holder leaves.
    private data class Height(val before:Int,var applied:Int)
    private val heights = WeakHashMap<View,Height>()
    private val offsets = WeakHashMap<View,Float>()
    private val colors = WeakHashMap<TextView,ColorStateList>()
    private data class Paint(val background: Drawable?, val foreground: Drawable?)
    private val cleared = WeakHashMap<View,Paint>()
    private val logged = WeakHashMap<View,Boolean>()
    private fun clearPaint(v:View) {
        if (!cleared.containsKey(v)) cleared.put(v, Paint(v.background, v.foreground))
        if (v.background != null) v.background = null
        if (v.foreground != null) v.foreground = null
    }
    private val shrinking = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v:View) = Unit
        override fun onViewDetachedFromWindow(v:View) { restoreHeight(v) }
    }
    private fun size(v:View, height:Int) {
        val lp = v.layoutParams ?: return
        if (lp.height == height) return
        val state = heights.getOrPut(v) {
            v.addOnAttachStateChangeListener(shrinking)
            Height(lp.height,height)
        }
        state.applied = height
        lp.height = height
        v.layoutParams = lp
    }
    private fun restoreHeight(v:View) {
        val state = heights.remove(v) ?: return
        v.removeOnAttachStateChangeListener(shrinking)
        val lp=v.layoutParams ?: return
        if (lp.height==state.applied) {
            lp.height=state.before
            if (v.isAttachedToWindow) v.layoutParams=lp
        }
        if (state.applied==0 && v.visibility==View.GONE) hidden.remove(v)?.let { v.visibility=it }
        targets.remove(v)
    }
    private fun fold(row:View?) {
        if (row == null || (row.parent as? View)?.id != root.hostId("gf7")) return
        // h03 also exists on the Home page. Only the My Music pane has h_v/haw.
        var page = row.parent as? View
        while (page!=null && page.id!=root.hostId("h03") && page.id!=root.hostId("main_desk_fragment_pager")) page=page.parent as? View
        val pane=page ?: return
        if (pane.id!=root.hostId("h03") || pane.child("h_v")?.child("haw")==null) return
        collapse(row)
    }
    private fun collapse(row:View) {
        if (row.layoutParams.height!=0) folded=true
        size(row,0)
        hide(row)
    }
    private fun promoSection(row:View) {
        val list=row.parent as? ViewGroup ?: return
        if (list.kind!="MusicHallCellRecyclerView" || list.id!=root.hostId("gf7")) return
        val index=list.indexOfChild(row)
        val heading=if (row is RelativeLayout) row else list.getChildAt(index-1) ?: return
        if (heading !is RelativeLayout || heading.child("gki")==null) return
        val title=(heading.child("gkb") as? TextView)?.text?.toString()?.trim()?.replace(" ","") ?: return
        if (title !in setOf("VIP专属歌曲推荐","VIP专属歌曲","VIP专属推荐","VIP专属歌单推荐","会员专属歌曲推荐")) return
        val grid=if (heading===row) list.getChildAt(index+1) else row
        if (grid!=null && grid.kind=="BlockGridRecyclerView" && grid.child("gds")!=null) collapse(grid)
        collapse(heading)
    }
    private fun account(card:View) {
        val holder = card as? ViewGroup ?: return
        // Register the pane (h03 also exists on Home; only one has h_v/haw).
        var pane: View? = card
        while (pane != null && !(pane.id == root.hostId("h03") && pane.child("h_v")?.child("haw") != null)) pane = pane.parent as? View
        if (pane != null) minePanes[pane] = true

        val h = card.dp(84)
        val row = card.parent as? ViewGroup
        val built = panels[card]
        if (built != null) {
            // The whole native account card is gone; keep only our rebuilt panel.
            if (built.parent !== card) {
                for (i in holder.childCount - 1 downTo 0) detach(holder.getChildAt(i))
                val w = built.measuredWidth.takeIf { it > 0 } ?: (root.resources.displayMetrics.widthPixels - card.dp(29))
                holder.addView(built, ViewGroup.LayoutParams(w, h))
            } else if (holder.childCount > 1) {
                for (i in holder.childCount - 1 downTo 0) {
                    val child = holder.getChildAt(i)
                    if (child !== built) detach(child)
                }
            }
            clearPaint(card)
            size(card, h)
            if (row != null && row.childCount == 1) size(row, h)
            applyNameColor(card)
            return
        }

        val avatar = card.child("ha_")
        val name = card.child("my_music_username") as? TextView
        if (avatar == null || name == null) {
            // Mid-inflation: keep any native decoration out of the frame until we can rebuild.
            detach(card.child("mxr"))
            for (item in listOf("mxs","mxv","mxu","hab","h_x","mye","myh","myr","myu","myv")) detach(card.child(item))
            clearPaint(card)
            return
        }
        val badge = card.child("haa")
        val arrow = card.child("fmx")
        val info = card.child("b2s")

        // The native account children are data carriers and click targets only now.
        // Move the four kept pieces into our own panel and detach every native layer.
        val kept = listOfNotNull(avatar, badge, name, arrow)
        val origins = HashMap<View, Detached>()
        for (v in kept) {
            val parent = v.parent as? ViewGroup ?: continue
            origins[v] = Detached(parent, parent.indexOfChild(v), v.layoutParams)
        }
        for (v in kept) (v.parent as? ViewGroup)?.removeView(v)

        val children = (0 until holder.childCount).map { holder.getChildAt(it) }
        for ((index, child) in children.withIndex()) {
            if (child.parent !== holder) continue
            detached.putIfAbsent(child, Detached(holder, index, child.layoutParams))
            holder.removeView(child)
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
        clearPaint(card)
        info?.let(::clearPaint)
        size(card, h)
        if (row != null) {
            clearPaint(row)
            if (row.childCount == 1) size(row, h)
        }
        applyNameColor(card)
        if (!logged.containsKey(card)) {
            logged[card] = true
            GlassLog.i("account rebuilt ${card.width}x${card.height} panel=${width}x${h}")
        }
    }

    private fun applyNameColor(card: View) {
        val name = card.child("my_music_username") as? TextView ?: return
        colors.putIfAbsent(name, name.textColors)
        val fg = if (root.dark()) 0xfff2f3f7.toInt() else 0xff202127.toInt()
        if (name.currentTextColor != fg) name.setTextColor(fg)
    }
    private fun translate(v:View,delta:Float) {
        moved.putIfAbsent(v,v.translationX)
        if (v.translationX != delta) v.translationX = delta
    }
    private fun tabs(view:View) {
        val titles = view.nodes(5).filter { it.id == root.hostId("tab_item") }.mapNotNull { v ->
            (v.child("ldr") as? TextView)?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { it to v }
        }.toList()
        if (titles.isEmpty()) return
        if (titles.size > 1 && hidden.keys.none { it.id == root.hostId("tab_item") }) Yinli.reportTabs(titles.joinToString(",") { it.first },true)
        if (!needed) return
        val sorted = order.mapNotNull { s -> titles.firstOrNull { it.first == s } }.ifEmpty { titles }.filterNot {
            (it.first in listOf("直播","看直播") && opts.enabled("live")) || (it.first == "商城" && opts.enabled("shop"))
        }
        if (sorted.isEmpty()) return
        val removed = titles.filter { it !in sorted }
        if (removed.isNotEmpty()) {
            if (removed.any { it.second.isSelected || it.second.child("ldr")?.isSelected == true }) sorted.first().second.performClick()
            removed.forEach { hide(it.second) }
            root.removeCallbacks(collect);root.postDelayed(collect,450L)
        }
        if (order.isEmpty()) return
        var x=0f
        val selection = view.child("l49")
        for ((_,v) in sorted) {
            val delta=x-v.left; translate(v,delta)
            if (selection != null && (v.isSelected || v.child("ldr")?.isSelected == true)) {
                val now = selection.x
                if (abs(now-x)>1) translate(selection, x-selection.left)
            }
            x+=v.width
        }
    }
    private fun applyViews() {
        val pager = root.child("main_desk_fragment_pager") ?: return
        val mine = opts.enabled("mine"); val promo = opts.enabled("vip") || mine
        val top = opts.enabled("topGlass")
        for (v in pager.nodes()) {
            val name = v.kind
            if (name == "MainDeskTitleTabViewNew") { tabs(v); continue }
            if (!needed) continue
            if ((top || opts.enabled("hint")) && v.id == root.hostId("dw6") && name == "TranslationListenableRelativeLayout") {
                headers.getOrPut(v) { DesktopHeader(v,top,opts.enabled("hint")) }.apply(::hide,::size)
            }
            when {
                opts.enabled("vip") && v is RelativeLayout && (v.parent as? View)?.id==root.hostId("gf7") && v.child("gki")!=null -> promoSection(v)
                opts.enabled("vip") && name=="BlockGridRecyclerView" && v.child("gds")!=null -> promoSection(v)
                promo && v.id == root.hostId("mxo") -> account(v)
                promo && (name in vip || v.id in vipIds) -> hide(v)
                opts.enabled("dots") && name == "MessageCenterView" -> {
                    hide(v.child("e1u"));hide(v.child("naj"))
                }
                opts.enabled("hint") && name == "SearchInputAnimationView" -> hide(v,false)
                opts.enabled("dots") && (name.contains("RedDot") || name.startsWith("BadgeView") || name.contains("RedPoint")) -> hide(v)
                opts.enabled("tips") && (name.contains("GuideBubble") || name.contains("FloatPendant") || name.contains("FloatingAd") || name.contains("BubbleTip")) -> hide(v)
                opts.enabled("live") && (name.contains("LiveEntrance") || name.contains("LiveTabView")) -> hide(v)
                opts.enabled("shop") && (name.contains("MallEntrance") || name.contains("ShopEntrance")) -> hide(v)
                mine && v.id == root.hostId("lfr") && v is HorizontalScrollView -> {
                    val row = v.parent as? View
                    fold(row)
                }
                mine && name == "HippyWormholeImplView" && v.id == root.hostId("b_d") -> fold(v.parent as? View)
                mine && name == "BlockGridRecyclerView" && v.child("h9s")!=null -> fold(v)
                mine && v.id == root.hostId("exc") && (v.child("gkh") as? TextView)?.text?.toString()?.trim() == "大家都爱听" -> {
                    // The header shares its layout with 最近播放. Match the header text and
                    // the adjacent recommendations, even when they arrive on separate passes.
                    val list = v.parent as? ViewGroup ?: continue
                    val next = list.getChildAt(list.indexOfChild(v)+1)
                    fold(v)
                    if (next?.kind == "BlockGridRecyclerView" && next.child("gf9")!=null) fold(next)
                }
                mine && name == "BlockGridRecyclerView" && v.child("gf9")!=null && v.child("gkb")!=null -> {
                    val list=v.parent as? ViewGroup ?: continue
                    val previous=list.getChildAt(list.indexOfChild(v)-1)
                    if (previous?.id==root.hostId("exc") && (previous.child("gkh") as? TextView)?.text?.toString()?.trim()=="大家都爱听") fold(v)
                }
                v is TextView && v.width < root.dp(165) && v.text.length in 2..6 -> {
                    val text = v.text.toString().trim()
                    val match = (opts.enabled("live") && text in listOf("直播","看直播","直播广场")) ||
                        (opts.enabled("shop") && text in listOf("商城","音乐商城","积分商城","周边商城")) ||
                        (promo && text in listOf("签到","每日签到","开通会员","会员中心","升级会员","开通绿钻"))
                    if (match && (v.parent as? View)?.id != root.hostId("tab_item")) {
                        val box = v.parent as? View
                        if (box != null && box.isClickable && box.width <= root.width*.41f && box.height <= root.dp(110)) hide(box)
                        else if (v.isClickable) hide(v)
                    }
                }
                opts.enabled("round") && v.width >= root.dp(38) && abs(v.width-v.height) < v.width*.15f && (v.id in imageIds || v is ImageView && (worthRounding.containsMatchIn(name) || (name.startsWith("Async") && v.width > root.dp(52) && v.contentDescription?.contains("头像") != true))) -> {
                    if (!shapes.containsKey(v)) {
                        val provider = v.rounded(minOf(v.width*.21f, root.dp(22).toFloat()))
                        shapes[v]=Shape(v.outlineProvider,v.clipToOutline,provider); v.outlineProvider=provider; v.clipToOutline=true
                    }
                }
            }
        }
        headers.entries.removeAll { (v,header) ->
            if (v.isAttachedToWindow) false else { header.close();true }
        }
        if (top) updateHeader()
    }
    fun stop() {
        running=false
        root.removeCallbacks(collect); root.removeCallbacks(resample)
        val tree = root.viewTreeObserver
        if (tree.isAlive) { tree.removeOnGlobalLayoutListener(this); tree.removeOnPreDrawListener(this); tree.removeOnScrollChangedListener(this) }
    }
    fun close() {
        stop()
        val stalePanels = panels.values.toList(); panels.clear()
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
            for ((v,d) in items.sortedBy { it.second.index }) {
                if (v.parent == null) {
                    d.params?.let { v.layoutParams = it }
                    parent.addView(v, d.index.coerceIn(0, parent.childCount))
                }
            }
        }
        heights.keys.toList().forEach(::restoreHeight)
        colors.forEach { (v,c) -> v.setTextColor(c) };colors.clear()
        offsets.forEach { (v,y) -> v.translationY=y };offsets.clear()
        hidden.forEach { (v,state) -> v.visibility = state }; hidden.clear()
        cleared.forEach { (v,p) -> if (v.background == null) v.background = p.background; if (v.foreground == null) v.foreground = p.foreground }; cleared.clear()
        logged.clear()
        targets.clear()
        moved.forEach { (v,x) -> v.translationX = x }; moved.clear()
        shapes.forEach { (v,s) -> if (v.outlineProvider === s.mine) { v.outlineProvider = s.provider; v.clipToOutline = s.clip } }; shapes.clear()
        headers.values.forEach { it.close() }; headers.clear()
    }
}
