package io.github.whitemoon319.yinli.glass

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import io.github.whitemoon319.yinli.ArtworkRing
import io.github.whitemoon319.yinli.visibleNodes
import kotlin.math.abs

/** In QQ's compact scene, the artwork and song row are positioned in a much taller,
 * partly clipped child. Their centres differ even before the host moves the bottom bar. */
internal class MinibarAlignment(private val root:ViewGroup) {
    private class Shift(val view:View) {
        var saved=view.translationY
        var applied=saved
        fun move(delta:Float) {
            if (view.translationY!=applied) saved=view.translationY
            applied=saved+delta
            if (view.translationY!=applied) view.translationY=applied
        }
        fun restore() { if (view.translationY==applied && applied!=saved) view.translationY=saved }
    }
    private val layers=ArrayList<Shift>(3)
    private var ring:View?=null
    private var row:View?=null
    private var dirty=true

    // Coordinates inside the unscaled root, including negative scene offsets and host translations.
    private fun middle(view:View):Float? {
        if (view.width<=0 || view.height<=0) return null
        var child=view
        var y=view.height*.5f
        while (child!==root) {
            if (child.visibility!=View.VISIBLE || child.alpha<=.01f) return null
            val parent=child.parent as? ViewGroup ?: return null
            y=child.y+child.pivotY*(1f-child.scaleY)+y*child.scaleY-parent.scrollY
            child=parent
        }
        return y.takeIf { it in 0f..root.height.toFloat() }
    }
    fun centre(layout:Boolean):Float? {
        if (layout || dirty || ring?.parent==null || row?.parent==null) {
            restore();dirty=false
            val type=ArtworkRing.typeName()
            val progress=root.visibleNodes().singleOrNull {
                (if (type!=null) it.javaClass.name==type else it.javaClass.simpleName=="MinibarRectProgressView") && middle(it)!=null
            } ?: return null
            ring=progress
            val parent=progress.parent as? ViewGroup ?: return null
            val pager=parent.visibleNodes().singleOrNull {
                it.javaClass.simpleName=="MinibarViewPager" && it.width>root.width*.25f && middle(it)!=null
            } ?: return middle(progress)
            row=pager
            val side=progress.width
            if (side<=0 || abs(side-progress.height)>2) return middle(progress)
            // Move the image, progress frame and transparent touch target together. The larger vinyl shadow stays native.
            for (i in 0 until parent.childCount) {
                val v=parent.getChildAt(i)
                if (v===progress || v is ImageView && v.width in side*3/4..side && v.height==v.width &&
                    abs(v.left+v.right-progress.left-progress.right)<=side/10 &&
                    abs(v.top+v.bottom-progress.top-progress.bottom)<=side/10) layers.add(Shift(v))
            }
        }
        val progress=ring ?: return null
        val baseline=middle(progress) ?: run { restore();return null }
        val target=row?.let(::middle) ?: return baseline
        val ringLayer=layers.firstOrNull { it.view===progress } ?: return baseline
        // translationY is expressed in the parent's units, while both centres are in root units.
        var parent=progress.parent as? View ?: return baseline
        var scale=1f
        while (parent!==root) {
            scale*=parent.scaleY
            parent=parent.parent as? View ?: return baseline
        }
        if (!scale.isFinite() || scale<=.01f) { restore();return middle(progress) }
        val delta=(target-baseline)/scale+if (progress.translationY==ringLayer.applied) ringLayer.applied-ringLayer.saved else 0f
        if (layers.size<2 || abs(delta)>progress.height*.25f) { restore();return middle(progress) }
        for (i in layers.indices) layers[i].move(delta)
        return target
    }
    fun restore() {
        for (i in layers.indices) layers[i].restore()
        layers.clear();ring=null;row=null;dirty=true
    }
}
