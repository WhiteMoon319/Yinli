package io.github.whitemoon319.yinli.glass

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import io.github.whitemoon319.yinli.visibleNodes
import java.util.WeakHashMap

/** Colour only the two small trailing controls. QQ skins may draw the symbol in
 * the background, the ImageView drawable or both. Colour their combined alpha
 * without changing the host's drawables, tint lists, state or click handlers. */
internal class MinibarInk {
    private class Label(val original:ColorStateList,val installed:ColorStateList)
    private val labels = WeakHashMap<TextView,Label>()
    private val layers = WeakHashMap<ImageView,Int>()
    private val selected = ArrayList<ImageView>(2)
    private val rect = Rect()
    private var colour = 0
    private var paint = Paint()

    fun apply(root:ViewGroup, rgb:Int) {
        if (root.width<=0 || root.height<=0) return
        val ink = if (Color.luminance(rgb)<.18f) Color.WHITE else 0xff101317.toInt()
        if (colour!=ink) {
            colour=ink
            paint=Paint().apply { colorFilter=PorterDuffColorFilter(ink,PorterDuff.Mode.SRC_IN) }
        }
        selected.clear()
        for (v in root.visibleNodes()) {
            if (v is TextView) {
                val last=labels[v]
                // A new ColorStateList belongs to QQ, even if the resolved colour is unchanged.
                if (last!=null && v.textColors!==last.installed) labels.remove(v)
                if (v.currentTextColor!=ink) {
                    val original=labels[v]?.original ?: v.textColors
                    v.setTextColor(ink)
                    labels[v]=Label(original,v.textColors)
                }
            }
            if (v !is ImageView || !v.isClickable || v.alpha<=0f || v.width<=0 || v.height<=0 ||
                v.width>=root.width*.15f || v.height>=root.width*.15f) continue
            rect.set(0,0,v.width,v.height)
            root.offsetDescendantRectToMyCoords(v,rect)
            if (rect.centerX()>root.width*.78f && rect.centerX()<root.width && rect.centerY() in 0 until root.height)
                selected.add(v)
        }
        // A skin transition may temporarily show both play and pause. Wait until
        // the visible controls are unambiguous. Leave pre-existing layers alone.
        if (selected.size>2) selected.clear()
        val iterator=layers.entries.iterator()
        while (iterator.hasNext()) {
            val icon=iterator.next().key
            if (icon !in selected || icon.layerType!=View.LAYER_TYPE_HARDWARE) {
                if (icon.layerType==View.LAYER_TYPE_HARDWARE) icon.setLayerType(View.LAYER_TYPE_NONE,null)
                iterator.remove()
            }
        }
        for (icon in selected) {
            if (icon.layerType==View.LAYER_TYPE_NONE) {
                icon.setLayerType(View.LAYER_TYPE_HARDWARE,paint)
                layers[icon]=ink
            } else if (layers.containsKey(icon) && layers[icon]!=ink) {
                icon.setLayerPaint(paint)
                layers[icon]=ink
            }
        }
        selected.clear()
    }

    fun restore() {
        labels.forEach { (view,label) -> if (view.textColors===label.installed) view.setTextColor(label.original) }
        labels.clear()
        layers.keys.forEach { if (it.layerType==View.LAYER_TYPE_HARDWARE) it.setLayerType(View.LAYER_TYPE_NONE,null) }
        layers.clear()
        selected.clear()
    }
}
