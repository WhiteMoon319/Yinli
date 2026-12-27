package io.github.whitemoon319.yinli.glass

import io.github.whitemoon319.yinli.Yinli
import io.github.whitemoon319.yinli.HomeRendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.SystemClock
import android.view.View
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import io.github.whitemoon319.yinli.GlassLog

/** Draw only the page strip behind the two panes. All View work stays on the main looper,
 * outside OnPreDraw. At most one sample is pending, including the trailing scroll update. */
internal class PageSampler(private val main: Handler, private val page: View, private val gate: View) : Runnable {
    private class Buffer(w: Int, h: Int) {
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
    }

    private val image = mutableStateOf<Bitmap?>(null)
    val frame: State<Bitmap?> get() = image
    private var front: Buffer? = null
    private var spare: Buffer? = null
    private var queued = false
    private var nextAt = 0L
    private var failed = false

    fun request(now: Long) {
        if (HomeRendering.active(page)) { stop(release=true);return }
        if (queued) return
        queued = main.postAtTime(this, maxOf(now, nextAt))
    }

    override fun run() {
        queued = false
        // A pending sample may predate the page swap.
        if (HomeRendering.active(page)) { stop(release=true);return }
        if (!gate.isAttachedToWindow || !gate.isShown || gate.windowVisibility != View.VISIBLE ||
            !page.isShown || gate.width <= 0 || gate.height <= 0) return
        val started = SystemClock.uptimeMillis()
        try {
            // Alternate two buffers. Never overwrite the bitmap currently displayed by Compose.
            val w = (gate.width + 3) / 4
            val h = (gate.height + 3) / 4
            val write = spare?.takeIf { it.bitmap.width == w && it.bitmap.height == h } ?: Buffer(w, h)
            val canvas = write.canvas
            write.bitmap.eraseColor(Color.TRANSPARENT)
            val save = canvas.save()
            try {
                canvas.scale(w.toFloat() / gate.width, h.toFloat() / gate.height)
                canvas.translate(page.x - gate.x, page.y - gate.y)
                page.draw(canvas)
            } finally {
                canvas.restoreToCount(save)
            }
            val old = front
            if (old != null && write.bitmap.sameAs(old.bitmap)) {
                // The page can relayout or scroll a marquee outside our strip. Skip the GPU upload.
                spare = write
            } else {
                front = write
                spare = old
                image.value = write.bitmap
            }
            val elapsed = SystemClock.uptimeMillis() - started
            nextAt = started + when {
                Yinli.enabled("eco") -> 260L
                elapsed >= 8L -> 160L
                elapsed >= 4L -> 110L
                else -> 80L
            }
            failed = false
        } catch (t: Throwable) {
            if (!failed) GlassLog.w("backdrop unavailable, using tint: $t")
            failed = true
            nextAt = started + 3000L
            clearBuffers()
        }
    }

    fun stop(release: Boolean = false) {
        if (queued) main.removeCallbacks(this)
        queued = false
        nextAt = 0L
        if (release) clearBuffers()
    }

    private fun clearBuffers() {
        image.value = null
        front = null
        spare = null
    }
}
