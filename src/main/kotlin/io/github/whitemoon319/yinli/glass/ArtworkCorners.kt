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
    private class Clip(val view: View, radius: Float) {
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
    private var outerRadius = 0f
    private var failed = false

    fun apply(scale: Float, layoutChanged: Boolean) {
        if (failed) return
        try {
            if (ring?.view?.isAttachedToWindow == false) restore()
            if (ring == null) {
                ring = ArtworkRing.bind(root) ?: return
            }
            val progress = ring ?: return
            val v = progress.view
            val parent = v.parent as? ViewGroup ?: return
            if (v.width <= 0 || v.height <= 0) return
            if (lastWidth != v.width || (layoutChanged && images.isEmpty())) {
                images.forEach { it.restore() }
                images.clear()
                val d = v.resources.displayMetrics.density
                // Concentric radii: subtract the vertical glass inset, then the width of the ring.
                val inset = (BarSize.playerHeight.value * d / scale - v.height) / 2f
                outerRadius = (BarSize.playerCorner.value * d / scale - inset).coerceIn(0f, v.width / 2f)
                for (i in 0 until parent.childCount) {
                    val image = parent.getChildAt(i)
                    if (image !is ImageView || image === v || image.width < v.width * 0.75f ||
                        image.width > v.width || image.width != image.height) continue
                    if (abs(image.left + image.right - v.left - v.right) > 2 * d ||
                        abs(image.top + image.bottom - v.top - v.bottom) > 2 * d) continue
                    images.add(Clip(image, (outerRadius - (v.width - image.width) / 2f).coerceAtLeast(0f)))
                }
                lastWidth = v.width
                GlassLog.i("cover layers=${images.size} ring=${v.width}px radius=${outerRadius.toInt()}px")
            }
            progress.ensure(outerRadius, if (Yinli.enabled("dynamic") && Yinli.track.cover != null) Yinli.track.accent else null)
            for (i in images.indices) images[i].apply()
        } catch (t: Throwable) {
            restore()
            failed = true
            GlassLog.w("using native artwork corners: $t")
        }
    }

    fun restore() {
        images.forEach { it.restore() }
        images.clear()
        runCatching { ring?.restore() }
        ring = null
        lastWidth = -1
    }
}
