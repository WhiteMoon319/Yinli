package io.github.whitemoon319.yinli

import android.graphics.Bitmap
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.SeekBar
import kotlin.math.abs

/**
 * Runtime view discovery for QQ Music's player page.
 *
 * The player layout is obfuscated again on every QQ Music release: resource id
 * names (aec/acj/...) move to unrelated widgets, so they must not be used to
 * find controls. Instead, discover the native widgets from their public type
 * and on-screen geometry:
 *   - the transport bar is the bottom row of five clickable controls whose
 *     middle (play/pause) button is clearly larger than the four side buttons;
 *   - the seek bar is the widest visible SeekBar on the page;
 *   - the native page itself is the full-screen TouchEventAwareFrameLayout
 *     that hosts everything (and is a sibling of our own overlay).
 */
internal class PlayerControls(private val buttons: List<View>) {
    val all: List<View> get() = buttons
    val loop: View get() = buttons[0]
    val previous: View get() = buttons[1]
    val play: View get() = buttons[2]
    val next: View get() = buttons[3]
    val queue: View get() = buttons[4]

    fun named(name: String?): View? = when (name) {
        "循环" -> loop
        "上一首" -> previous
        "播放" -> play
        "下一首" -> next
        "队列" -> queue
        else -> null
    }
}

/** True when this view is [ancestor] or lies inside it. */
internal fun View.isInside(ancestor: View?): Boolean {
    if (ancestor == null) return false
    var v: View? = this
    while (v != null) {
        if (v === ancestor) return true
        v = v.parent as? View
    }
    return false
}

private fun View.rectIn(root: View): Rect? {
    if (width <= 0 || height <= 0 || !isShown) return null
    val r = Rect()
    if (!getGlobalVisibleRect(r)) return null
    val base = Rect()
    if (!root.getGlobalVisibleRect(base)) return null
    if (!r.intersect(base)) return null
    r.offset(-base.left, -base.top)
    return if (r.width() > 0 && r.height() > 0) r else null
}

/**
 * The native NewPlayerActivity content wrapper. Our PlayerPanel is added to
 * android.R.id.content as a sibling, so starting here never sees our own
 * Glyph/SeekBar widgets when rediscovering controls later.
 */
internal fun View.playerPageRoot(): View? {
    if (width <= 0 || height <= 0) return null
    val self = this
    var best: View? = null
    for (v in self.nodes(40)) {
        if (v === self || !v.isShown) continue
        if (!v.javaClass.name.contains("TouchEventAwareFrameLayout")) continue
        val r = Rect()
        if (!v.getGlobalVisibleRect(r)) continue
        if (r.width() >= self.width * 0.88f && r.height() >= self.height * 0.85f) {
            best = v
            break
        }
    }
    return best
}

/** All clickable leaves inside [group], dropping outer clickable wrappers. */
private fun clickableLeaves(group: ViewGroup): List<View> {
    val all = ArrayList<View>()
    fun collect(v: ViewGroup) {
        for (i in 0 until v.childCount) {
            val c = v.getChildAt(i) ?: continue
            if (c.visibility != View.VISIBLE || !c.isShown) continue
            if (c.isClickable) all.add(c)
            if (c is ViewGroup) collect(c)
        }
    }
    collect(group)
    if (all.size <= 1) return all
    val set = HashSet(all)
    val nested = HashSet<View>()
    for (c in all) {
        var p = c.parent
        while (p is View && p !== group) {
            if (set.contains(p)) nested.add(p)
            p = p.parent
        }
    }
    return all.filter { !nested.contains(it) }
}

/**
 * Discover the transport bar from structure:
 * five clickable controls in one horizontal band in the lower half of the
 * page, ordered left-to-right as loop / previous / play / next / queue, with
 * a clearly larger middle button. The row of page-action buttons above it has
 * five equally-sized buttons, so it is rejected by the middle-size test.
 */
internal fun View.playerControls(): PlayerControls? {
    val page = playerPageRoot() ?: this
    val base = Rect()
    if (!page.getGlobalVisibleRect(base)) return null
    val rw = base.width()
    val rh = base.height()
    if (rw <= 0 || rh <= 0) return null
    val minH = (rh * 0.032f).toInt().coerceAtLeast(1)
    val maxH = (rh * 0.145f).toInt().coerceAtLeast(minH + 1)

    var best: List<View>? = null
    var bestScore = Float.NEGATIVE_INFINITY
    var bestDepth = -1

    fun inspect(group: ViewGroup, depth: Int) {
        if (group.width < rw * 0.72f || group.height !in minH..maxH) return
        val targets = clickableLeaves(group)
        if (targets.size != 5) return
        val entries = ArrayList<Pair<View, Rect>>(5)
        for (t in targets) {
            val r = t.rectIn(page) ?: return
            entries.add(t to r)
        }
        entries.sortBy { it.second.centerX() }
        val cx = entries.map { it.second.centerX().toFloat() }
        val cy = entries.map { it.second.centerY().toFloat() }
        if (cy.maxOrNull()!! - cy.minOrNull()!! > rh * 0.055f) return
        if (cx[0] > rw * 0.36f || cx[4] < rw * 0.64f) return
        if (abs(cx[2] - rw * 0.5f) > rw * 0.14f) return
        for (i in 0..3) if (cx[i + 1] - cx[i] < rw * 0.075f) return
        if (cy[2] < rh * 0.45f) return
        val sideWidth = (entries[0].second.width() + entries[1].second.width() +
                entries[3].second.width() + entries[4].second.width()) / 4f
        if (sideWidth <= 0f) return
        val middle = entries[2].second
        val ratio = middle.width() / sideWidth
        if (ratio < 1.12f) return
        // Prefer the lowest valid row (the transport row sits below page actions).
        val score = cy[2] / rh + ratio * 0.02f
        if (score > bestScore + 1e-4f || (abs(score - bestScore) <= 1e-4f && depth > bestDepth)) {
            bestScore = score
            bestDepth = depth
            best = entries.map { it.first }
        }
    }

    fun walk(v: View, depth: Int) {
        if (v !== page && !v.isShown) return
        if (v is ViewGroup) {
            if (v !== page && v.visibility == View.VISIBLE) inspect(v, depth)
            for (i in 0 until v.childCount) {
                val c = v.getChildAt(i) ?: continue
                if (c.visibility == View.VISIBLE) walk(c, depth + 1)
            }
        }
    }
    walk(page, 0)
    return best?.let { PlayerControls(it) }
}

/**
 * Small square icon buttons inside the player page (page actions, favorite,
 * transport). Hosts wrap them in different containers each release, so match
 * by type/size/shape/position instead of resource ids.
 */
private fun View.pageIconLeaves(): List<Pair<View, Rect>> {
    if (this !is ViewGroup) return emptyList()
    val base = Rect()
    if (!getGlobalVisibleRect(base)) return emptyList()
    val rw = base.width().toFloat()
    val rh = base.height().toFloat()
    if (rw <= 0f || rh <= 0f) return emptyList()
    val out = ArrayList<Pair<View, Rect>>()
    for (v in clickableLeaves(this)) {
        if (!v.isShown || !v.isEnabled) continue
        val r = v.rectIn(this) ?: continue
        val w = r.width().toFloat()
        val h = r.height().toFloat()
        if (w < rw * 0.06f || w > rw * 0.16f) continue
        if (h < rh * 0.02f || h > rh * 0.09f) continue
        val aspect = w / h
        if (aspect < 0.72f || aspect > 1.35f) continue
        out.add(v to r)
    }
    return out
}

/**
 * Native "more" action and favorite (heart) button discovered from the same
 * page scan: more is the rightmost icon in the row of evenly spaced page
 * actions directly above the transport bar; favorite is the right-middle icon
 * above that row.
 */
private fun View.playerPageActions(): Pair<View?, View?> {
    val page = playerPageRoot() ?: this
    val base = Rect()
    if (!page.getGlobalVisibleRect(base)) return null to null
    val rw = base.width()
    val rh = base.height().toFloat()
    if (rw <= 0 || rh <= 0f) return null to null
    val icons = page.pageIconLeaves()
    var more: View? = null
    var moreTop = Int.MAX_VALUE
    val transport = page.playerControls()
    if (transport != null) {
        var transportTop = Int.MAX_VALUE
        for (v in transport.all) {
            val r = v.rectIn(page) ?: continue
            if (r.top < transportTop) transportTop = r.top
        }
        if (transportTop != Int.MAX_VALUE) {
            val above = icons.filter {
                val cy = it.second.centerY()
                cy < transportTop - rh * 0.01f && cy > rh * 0.35f
            }
            val rows = ArrayList<MutableList<Pair<View, Rect>>>()
            for (item in above.sortedBy { it.second.centerY() }) {
                val row = rows.lastOrNull()
                if (row != null && abs(item.second.centerY() - row[0].second.centerY()) <= rh * 0.02f) row.add(item)
                else rows.add(mutableListOf(item))
            }
            val row = rows.filter {
                it.size >= 3 && it.maxOf { p -> p.second.centerX() } - it.minOf { p -> p.second.centerX() } > rw * 0.15f
            }.maxByOrNull { it[0].second.centerY() }
            more = row?.maxByOrNull { it.second.centerX() }?.first
            if (more != null) moreTop = more.rectIn(page)?.top ?: Int.MAX_VALUE
        }
    }
    var favorite: View? = null
    var bestX = -1f
    for ((v, r) in icons) {
        val cx = r.centerX().toFloat()
        val cy = r.centerY().toFloat()
        if (cx < rw * 0.72f || cx > rw * 0.99f) continue
        if (cy < rh * 0.3f || cy > rh * 0.75f) continue
        if (cy > moreTop - rh * 0.04f) continue
        if (cx > bestX) {
            bestX = cx
            favorite = v
        }
    }
    return more to favorite
}

/** Native "more" action (opens QQ Music's own more-options sheet). */
internal fun View.playerMoreButton(): View? = playerPageActions().first

/** Native favorite (heart) button on the right side of the song info. */
internal fun View.playerFavoriteButton(): View? = playerPageActions().second

/** The widest visible native SeekBar on the player page. */
internal fun View.playerSeekBar(): SeekBar? {
    val page = playerPageRoot() ?: this
    val base = Rect()
    if (!page.getGlobalVisibleRect(base)) return null
    val rw = base.width()
    var best: SeekBar? = null
    var bestScore = 0L
    for (v in page.visibleNodes()) {
        if (v !is SeekBar || !v.isShown) continue
        val r = v.rectIn(page) ?: continue
        if (r.width() < rw * 0.35f) continue
        val score = r.width().toLong() * r.height()
        if (score > bestScore) {
            bestScore = score
            best = v
        }
    }
    return best
}

/**
 * The native top-left collapse/back target. Prefer the small clickable view in
 * the top-left corner; falls back to finishing the activity if the host no
 * longer has one.
 */
internal fun View.playerCollapseButton(): View? {
    val page = playerPageRoot() ?: this
    val base = Rect()
    if (!page.getGlobalVisibleRect(base)) return null
    val rw = base.width()
    val rh = base.height()
    var best: View? = null
    var bestScore = Float.MAX_VALUE
    for (v in page.visibleNodes()) {
        if (v === page || !v.isClickable || !v.isShown || !v.isEnabled) continue
        val r = v.rectIn(page) ?: continue
        val cx = r.centerX().toFloat()
        val cy = r.centerY().toFloat()
        if (cx > rw * 0.28f || cy > rh * 0.22f || cy < rh * 0.005f) continue
        if (r.width() < rw * 0.025f || r.width() > rw * 0.22f) continue
        if (r.height() > rh * 0.16f) continue
        val score = cx / rw + cy / rh
        if (score < bestScore) {
            bestScore = score
            best = v
        }
    }
    return best
}

/**
 * Best-effort native album cover bitmap. Only used to fill a missing cover;
 * never let it replace a cover we already resolved ourselves.
 */
internal fun View.playerCoverBitmap(exclude: View? = null): Bitmap? {
    val page = playerPageRoot() ?: return null
    val base = Rect()
    if (!page.getGlobalVisibleRect(base)) return null
    val minSide = base.width() * 0.18f
    var best: Bitmap? = null
    var bestArea = 0
    for (v in page.visibleNodes()) {
        if (exclude != null && v.isInside(exclude)) continue
        if (v !is ImageView || !v.isShown) continue
        val r = v.rectIn(page) ?: continue
        if (r.width() < minSide || r.height() < minSide) continue
        val aspect = r.width().toFloat() / r.height().coerceAtLeast(1)
        if (aspect < 0.75f || aspect > 1.33f) continue
        val bmp = runCatching { v.bitmapFromImage() }.getOrNull() ?: continue
        if (bmp.width < 64 || bmp.height < 64) continue
        val area = r.width() * r.height()
        if (area > bestArea) {
            bestArea = area
            best = bmp
        }
    }
    return best
}

/** Only the square inside the progress ring is artwork. A larger sibling behind
 * the ring is QQ's vinyl decoration and another clickable sibling handles taps. */
internal fun minibarArtLayer(ring: View): ImageView? {
    val box = ring.parent as? ViewGroup ?: return null
    val side = minOf(ring.width,ring.height)
    if (side <= 0) return null
    val tolerance = maxOf(1,side/20)
    return (0 until box.childCount).asSequence().map { box.getChildAt(it) }
        .filterIsInstance<ImageView>().singleOrNull { image ->
            image!==ring && image.visibility==View.VISIBLE && image.alpha>0f && !image.isClickable && image.drawable!=null &&
                image.width in (side*3/4)..ring.width && image.height in (side*3/4)..ring.height &&
                abs(image.left+image.right-ring.left-ring.right)<=tolerance*2 &&
                abs(image.top+image.bottom-ring.top-ring.bottom)<=tolerance*2
        }
}

internal fun View.minibarCoverBitmap(): Bitmap? {
    val bar = visibleNodes().singleOrNull { it.kind=="MinibarRootLayout" && it.isShown } ?: return null
    val ringType=Yinli.targets()?.ringClass ?: return null
    val ring = bar.visibleNodes().singleOrNull { it.javaClass.name==ringType && it.rectIn(bar)!=null } ?: return null
    val image = minibarArtLayer(ring) ?: return null
    return runCatching { image.bitmapFromImage() }.getOrNull()?.takeIf { it.width>=48 && it.height>=48 }
}

private val minibarQueueNames=setOf("歌曲队列","播放队列","播放列表","当前播放列表","打开播放队列","打开播放列表")

private fun View.usableIn(bar:ViewGroup):Boolean {
    if (!isClickable || !isShown) return false
    var node=this
    while (true) {
        if (!node.isEnabled || node.alpha<=.5f) return false
        if (node===bar) return true
        node=node.parent as? View ?: return false
    }
}

internal fun findMinibarQueue(bar:View):View? {
    if (bar !is ViewGroup) return null
    return bar.visibleNodes().singleOrNull { v ->
        v!==bar && v.contentDescription?.toString()?.trim() in minibarQueueNames &&
            v.usableIn(bar) && v.rectIn(bar)!=null
    }
}

private fun ImageView.playbackAction():Boolean? = when (contentDescription?.toString()?.trim()) {
    "暂停", "暂停播放" -> true
    "播放" -> false
    else -> null
}

/** QQ swaps the two children of one FrameLayout using INVISIBLE, often without a layout pass.
 * Retain only these candidates between draws. A click always uses a fresh snapshot. */
internal class MinibarPlayback(private val bar:ViewGroup) {
    class Action(val button:ImageView,val playing:Boolean,bar:ViewGroup) {
        val visible=button.visibility==View.VISIBLE
        val usable=visible && button.usableIn(bar)
    }
    private val actions=ArrayList<Action>(2)
    init {
        for (box in bar.visibleNodes()) {
            if (box !is FrameLayout) continue
            for (i in 0 until box.childCount) {
                val icon=box.getChildAt(i) as? ImageView ?: continue
                val playing=icon.playbackAction() ?: continue
                actions.add(Action(icon,playing,bar))
            }
        }
    }
    fun changed():Boolean {
        for (i in actions.indices) {
            val action=actions[i]
            val icon=action.button
            if ((icon.visibility==View.VISIBLE)!=action.visible) return true
            if (action.visible && (icon.usableIn(bar)!=action.usable || icon.playbackAction()!=action.playing)) return true
        }
        return false
    }
    fun current():Action? {
        val bounds=Rect()
        if (!bar.getGlobalVisibleRect(bounds)) return null
        var found:Action?=null
        for (action in actions) {
            if (!action.visible) continue
            val area=action.button.rectIn(bar) ?: continue
            if (area.centerX()<bounds.width()*.67f || area.width()>bounds.width()*.16f ||
                area.width()<bar.dp(14) || area.height()<bar.dp(14)) continue
            // A skin transition can leave both icons visible, including a disabled old one.
            if (found!=null || !action.usable) return null
            found=action
        }
        return found
    }
}

internal fun findMinibarPlayback(bar:ViewGroup)=MinibarPlayback(bar).current()

/** 点击 minibar 里覆盖整条歌曲区域的可点击子控件（避开小图标按钮）。 */
internal fun findMinibarOpen(bar: View): View? {
    val base = Rect()
    if (!bar.getGlobalVisibleRect(base)) return null
    // Prefer the active song cell. Its clickable ancestors only expand the minibar.
    val pages=bar.visibleNodes().filter { it.kind.contains("ViewPager") }.filterIsInstance<ViewGroup>()
    val cells=pages.flatMap { pager -> (0 until pager.childCount).asSequence().map { pager.getChildAt(it) } }
        .filter { cell ->
            val rect=Rect()
            cell.isClickable && cell.isEnabled && cell.isShown && cell.getGlobalVisibleRect(rect) &&
                rect.width()>=base.width()*.40f && rect.height()>=base.height()*.35f
        }.toList()
    if (cells.isNotEmpty()) return cells.singleOrNull()
    var best: View? = null
    var bestArea = 0L
    for (v in bar.visibleNodes()) {
        if (v === bar || !v.isClickable || !v.isShown || !v.isEnabled) continue
        val r = Rect()
        if (!v.getGlobalVisibleRect(r)) continue
        if (r.width() < base.width() * 0.45f || r.height() < base.height() * 0.35f) continue
        val area = r.width().toLong() * r.height()
        if (area > bestArea) {
            bestArea = area
            best = v
        }
    }
    return best
}
