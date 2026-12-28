package io.github.whitemoon319.yinli.glass

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import io.github.whitemoon319.yinli.GlassLog
import io.github.whitemoon319.yinli.HomePanel
import io.github.whitemoon319.yinli.GestureNavigation
import java.util.WeakHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

/** Extend the main pager and music feeds, keeping a scrollable end inset on each list. */
internal class DesktopInsets(private val page: View, private val nav: View) {
    private val d = nav.resources.displayMetrics.density
    private val margins = WeakHashMap<View, Int>()
    private data class Padding(val bottom: Int, val clipped: Boolean, var applied: Int)
    private val paddings = WeakHashMap<ViewGroup, Padding>()
    private val masks = WeakHashMap<View, Rect?>()
    private val empty = Rect()
    private var pager: ViewGroup? = null
    private var reported = false
    private var nextWalk = 0L
    private var lastHeight = -1
    private var lastChildren = -1
    private var disabled = false

    private fun findPager(): ViewGroup? {
        val stack = page as? ViewGroup ?: return null
        for (i in 0 until stack.childCount) {
            val layout = stack.getChildAt(i) as? ViewGroup ?: continue
            for (j in 0 until layout.childCount) {
                val child = layout.getChildAt(j)
                if (child is ViewGroup && child.javaClass.simpleName == "MainDeskViewPager") return child
            }
        }
        return null
    }

    private fun clearMargin(view: View, max: Int) {
        val lp = view.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (lp.bottomMargin !in 1..max) return // e.g. the radar page deliberately sets a negative margin
        margins[view] = lp.bottomMargin
        lp.bottomMargin = 0
        view.layoutParams = lp
    }

    private fun inset(view: ViewGroup, target: Int) {
        val state = paddings.getOrPut(view) { Padding(view.paddingBottom, view.clipToPadding, view.paddingBottom) }
        if (target > 0 && view.clipToPadding) view.clipToPadding = false
        val bottom = if (target > 0) maxOf(state.bottom, target) else 0
        if (view.paddingBottom != bottom) {
            view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, bottom)
        }
        state.applied = bottom
    }

    private fun extendList(list: ViewGroup, pager: ViewGroup) {
        val extra = (40 * d).roundToInt()
        var child: View = list
        while (child !== pager) {
            val parent = child.parent as? ViewGroup ?: return
            // The intermediate pager / frame reserves another 27.5dp on 20.7.5.8.
            val gap = parent.height - child.bottom
            if (gap in 1..extra && child.width >= pager.width * 0.85f) {
                clearMargin(child, extra)
                if (parent.paddingBottom in 1..extra && abs(parent.paddingBottom - gap) <= 2) inset(parent, 0)
            }
            child = parent
        }
        // HomeFeed knows the actual glass bounds and owns HomePanel's end inset.
        if (list is HomePanel) return
        // clipToPadding=false lets the feed continue under both panes while scrolling.
        val clearance = (BarSize.playerBottom(true) + BarSize.playerHeight + BarSize.bottom).value
        inset(list, (clearance * d).roundToInt() + GestureNavigation.overlap(page))
    }

    private fun walk(node: ViewGroup, pager: ViewGroup, depth: Int) {
        if (depth > 10 || node.visibility == View.GONE || node.width < pager.width * 0.8f) return
        val name = node.javaClass.simpleName
        if (node is HomePanel || name == "MusicHallCellRecyclerView" && node.height >= pager.height * 0.55f) {
            extendList(node, pager)
            return
        }
        if (name.endsWith("RecyclerView") || name.endsWith("ListView") || name == "ViewPager2" ||
            name == "RecyclerViewImpl" || node.height < pager.height / 2) return
        for (i in 0 until node.childCount) {
            val child = node.getChildAt(i) as? ViewGroup ?: continue
            walk(child, pager, depth + 1)
        }
    }

    fun apply(now: Long) {
        if (disabled || nav.height <= 0) return
        try {
            val p = pager?.takeIf { it.isAttachedToWindow } ?: findPager()?.also { pager = it } ?: return
            if (p.width == 0 || p.height == 0) return
            val layout = p.parent as? ViewGroup ?: return
            val lp = p.layoutParams as? ViewGroup.MarginLayoutParams
            val reserve = layout.height - p.bottom - (lp?.bottomMargin ?: 0)
            // After a system-inset change QQ can restore its 27.5dp padding in the
            // same traversal that changes the pager margin. The measured gap can be
            // one layout behind. Limit the adjustment to the pager's direct desktop parent.
            val knownParent = layout.parent === page && p.parent === layout
            if (layout.paddingBottom in 1..(40f * d).roundToInt() &&
                (abs(reserve-layout.paddingBottom)<=2 || (knownParent && lp?.height==ViewGroup.LayoutParams.MATCH_PARENT))) {
                inset(layout, 0)
            }
            clearMargin(p, nav.height + (12 * d).roundToInt())
            // MainDesktopFragment can inflate a separate bottomBlackBg sibling after tab switches.
            for (i in 0 until layout.childCount) {
                val v = layout.getChildAt(i)
                if (v === p || v.width != layout.width ||
                    abs(v.height - nav.height) > 2 * d || abs(v.bottom - layout.height) > 2 * d) continue
                if (!masks.containsKey(v)) masks[v] = v.clipBounds
                if (v.clipBounds?.isEmpty != true) v.clipBounds = empty
            }
            // A bottomBlackBg can be added between two expensive pager walks.
            if (p.height == lastHeight && p.childCount == lastChildren && now < nextWalk) return
            lastHeight = p.height
            lastChildren = p.childCount
            nextWalk = now + 300L
            walk(p, p, 0)
            if (!reported && paddings.isNotEmpty()) {
                reported = true
                GlassLog.i("desktop margins=${margins.values.toList()} list insets=${paddings.size}")
            }
        } catch (t: Throwable) {
            disabled = true
            restore()
            GlassLog.w("keeping native desktop insets: $t")
        }
    }

    fun restore() {
        for ((view, margin) in margins) {
            val lp = view.layoutParams as? ViewGroup.MarginLayoutParams ?: continue
            if (lp.bottomMargin == 0) {
                lp.bottomMargin = margin
                view.layoutParams = lp
            }
        }
        for ((view, state) in paddings) {
            if (view.paddingBottom == state.applied) {
                view.setPadding(view.paddingLeft, view.paddingTop, view.paddingRight, state.bottom)
            }
            view.clipToPadding = state.clipped
        }
        for ((view, old) in masks) view.clipBounds = old
        margins.clear()
        paddings.clear()
        masks.clear()
        pager = null
    }
}
