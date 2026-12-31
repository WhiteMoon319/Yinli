package io.github.whitemoon319.yinli.glass

import io.github.whitemoon319.yinli.Yinli
import io.github.whitemoon319.yinli.enabled
import io.github.whitemoon319.yinli.ArtworkRing

import android.graphics.Outline
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.ImageView
import io.github.whitemoon319.yinli.GlassLog
import kotlin.math.abs
import kotlin.math.min

/** The cover, placeholder and progress indicator are separate siblings of the small player. */
internal class ArtworkCorners(private val root: View) {
    private class Clip(val view: View, radius: Float, val width: Int, val height: Int) {
        private val original = view.outlineProvider
        private val clipped = view.clipToOutline
        private val outline = object : ViewOutlineProvider() {
            override fun getOutline(v: View, out: Outline) {
                out.setRoundRect(0, 0, v.width, v.height, min(radius, min(v.width, v.height) / 2f))
            }
        }
        fun apply() {
            if (view.outlineProvider !== outline) view.outlineProvider = outline
            if (!view.clipToOutline) view.clipToOutline = true
        }
        fun restore() {
            if (view.outlineProvider === outline) {
                view.outlineProvider = original
                view.clipToOutline = clipped
            }
        }
    }

    private var ring: ArtworkRing? = null
    private val images = ArrayList<Clip>()
    private var lastWidth = -1
    private var lastHeight = -1
    private var lastScale = Float.NaN
    private var lastCorner = Float.NaN
    private var outerRadius = 0f
    private var failed = false

    fun apply(scale: Float) {
        if (failed) return
        try {
            if (ring?.view?.let { !it.isAttachedToWindow || !it.isShown } == true) restore()
            if (ring == null) {
                ring = ArtworkRing.bind(root) ?: return
            }
            val progress = ring ?: return
            val v = progress.view
            val parent = v.parent as? ViewGroup ?: return
            if (v.width <= 0 || v.height <= 0) return
            val corner = BarSize.playerCorner.value
            val d = v.resources.displayMetrics.density
            val geometryChanged = lastWidth != v.width || lastHeight != v.height ||
                lastScale != scale || lastCorner != corner
            // A page transition may replace the cover ImageView without changing
            // the ring size or firing a layout change. Compare the matching
            // sibling instances on every apply before keeping the old providers.
            val candidates = imageCandidates(v, parent, d)
            val viewsChanged = candidates.size != images.size || candidates.indices.any {
                images[it].view !== candidates[it] ||
                    images[it].width != candidates[it].width ||
                    images[it].height != candidates[it].height
            }
            // The concentric radius depends on the ring size, the fitted scale
            // and the configured corner. A page transition can change any of
            // them while v.width stays the same; a stale radius then shows up
            // as an oversized artwork corner.
            if (geometryChanged || viewsChanged) {
                images.forEach { it.restore() }
                images.clear()
                // Concentric radii: subtract the vertical glass inset, then the width of the ring.
                outerRadius = concentricCornerRadius(
                    widthPx = v.width.toFloat(),
                    heightPx = v.height.toFloat(),
                    cornerPx = corner * d,
                    playerHeightPx = BarSize.playerHeight.value * d,
                    scale = scale,
                )
                for (image in candidates) {
                    images.add(Clip(
                        image,
                        (outerRadius - (v.width - image.width) / 2f).coerceAtLeast(0f),
                        image.width,
                        image.height,
                    ))
                }
                lastWidth = v.width
                lastHeight = v.height
                lastScale = scale
                lastCorner = corner
                GlassLog.i(
                    "cover layers=${images.size} ring=${v.width}x${v.height}px " +
                        "radius=${outerRadius.toInt()}px scale=$scale corner=${corner}dp " +
                        "reason=${if (geometryChanged) "geometry" else "views"}",
                )
            }
            progress.ensure(outerRadius, if (Yinli.enabled("dynamic") && Yinli.track.cover != null) Yinli.track.accent else null)
            for (i in images.indices) images[i].apply()
        } catch (t: Throwable) {
            restore()
            failed = true
            GlassLog.w("using native artwork corners: $t")
        }
    }

    private fun imageCandidates(v: View, parent: ViewGroup, d: Float): List<ImageView> {
        val result = ArrayList<ImageView>()
        for (i in 0 until parent.childCount) {
            val image = parent.getChildAt(i)
            if (image !is ImageView || image === v || image.width < v.width * 0.75f ||
                image.width > v.width || image.width != image.height) continue
            if (abs(image.left + image.right - v.left - v.right) > 2 * d ||
                abs(image.top + image.bottom - v.top - v.bottom) > 2 * d) continue
            result.add(image)
        }
        return result
    }

    fun restore() {
        images.forEach { it.restore() }
        images.clear()
        runCatching { ring?.restore() }
        ring = null
        lastWidth = -1
        lastHeight = -1
        lastScale = Float.NaN
        lastCorner = Float.NaN
    }
}
