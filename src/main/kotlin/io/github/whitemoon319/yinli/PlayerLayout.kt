package io.github.whitemoon319.yinli

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/** Keep the same views and playback clock while the host resizes. In landscape the
 * left pane gets the full safe height, the right pane contains information and transport. */
internal class PlayerLayout(context: Context) : LinearLayout(context) {
    lateinit var header: View
    lateinit var stage: View
    lateinit var details: View
    lateinit var controls: View
    private var wide = false
    private var leftWidth = 0
    private var gap = 0
    init { orientation=VERTICAL; gravity=Gravity.CENTER_HORIZONTAL }
    fun twoColumns(w: Int,h: Int) = w>h && w-paddingLeft-paddingRight>=dp(300)
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val width=(w-paddingLeft-paddingRight).coerceAtLeast(0)
        val height=(h-paddingTop-paddingBottom).coerceAtLeast(0)
        wide=twoColumns(w,h)
        if (!wide) { super.onMeasure(widthMeasureSpec,heightMeasureSpec); return }
        gap=dp(14)
        leftWidth=minOf((width*.49f).toInt(),width-minOf(dp(268),(width*.61f).toInt())-gap)
        val rightWidth=width-leftWidth-gap
        fun exact(n: Int)=MeasureSpec.makeMeasureSpec(n.coerceAtLeast(0),MeasureSpec.EXACTLY)
        stage.measure(exact(leftWidth),exact(height))
        header.measure(exact(rightWidth),exact(minOf(dp(52),height/5)))
        controls.measure(exact(rightWidth),MeasureSpec.makeMeasureSpec((height-header.measuredHeight).coerceAtLeast(0),MeasureSpec.AT_MOST))
        details.measure(exact(rightWidth),exact(minOf(dp(110),height-header.measuredHeight-controls.measuredHeight)))
        setMeasuredDimension(w,h)
    }
    override fun onLayout(changed: Boolean,l: Int,t: Int,r: Int,b: Int) {
        if (!wide) { super.onLayout(changed,l,t,r,b); return }
        val x=paddingLeft+leftWidth+gap
        val bottom=height-paddingBottom
        val top=paddingTop+header.measuredHeight
        val cardTop=bottom-controls.measuredHeight
        fun place(v: View,left: Int,y: Int) = v.layout(left,y,left+v.measuredWidth,y+v.measuredHeight)
        place(stage,paddingLeft,paddingTop)
        place(header,x,paddingTop)
        if (details.visibility==VISIBLE) place(details,x,top+(cardTop-top-details.measuredHeight)/2)
        place(controls,x,cardTop)
    }
}
