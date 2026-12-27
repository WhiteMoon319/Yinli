package io.github.whitemoon319.yinli

import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

/** One tree for every size. Resizing a live renderer must not detach its WebView. */
internal class PlayerLayout(context:Context):LinearLayout(context) {
    lateinit var header:View
    lateinit var stage:View
    lateinit var lyrics:View
    lateinit var details:View
    lateinit var controls:View
    private var wide=false
    private var full=false
    private var edgeToEdge=false
    private var leftWidth=0
    private var gap=0
    init { orientation=VERTICAL;gravity=Gravity.CENTER_HORIZONTAL }
    fun display(landscape:Boolean,portraitLyrics:Boolean,focus:Boolean,stageReady:Boolean) {
        wide=landscape
        full=wide && (focus || stageReady)
        edgeToEdge=wide && stageReady
        clipToPadding=!edgeToEdge
        header.visibility=if (full) GONE else VISIBLE
        controls.visibility=header.visibility
        stage.visibility=if (full || !wide && portraitLyrics) GONE else VISIBLE
        details.visibility=stage.visibility
        lyrics.visibility=if (wide || portraitLyrics) VISIBLE else GONE
        requestLayout()
    }
    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int) {
        if (!wide) { super.onMeasure(widthMeasureSpec,heightMeasureSpec);return }
        val w=MeasureSpec.getSize(widthMeasureSpec)
        val h=MeasureSpec.getSize(heightMeasureSpec)
        val width=(w-paddingLeft-paddingRight).coerceAtLeast(0)
        val height=(h-paddingTop-paddingBottom).coerceAtLeast(0)
        fun exact(n:Int)=MeasureSpec.makeMeasureSpec(n.coerceAtLeast(0),MeasureSpec.EXACTLY)
        if (full) {
            lyrics.measure(exact(if (edgeToEdge) w else width),exact(if (edgeToEdge) h else height))
        } else {
            gap=dp(14)
            leftWidth=maxOf((width*.43f).toInt(),minOf(dp(274),(width*.51f).toInt()))
            lyrics.measure(exact(width-leftWidth-gap),exact(height))
            header.measure(exact(leftWidth),exact(minOf(dp(50),height/5)))
            val room=height-header.measuredHeight
            controls.measure(exact(leftWidth),MeasureSpec.makeMeasureSpec(room.coerceAtLeast(0),MeasureSpec.AT_MOST))
            val middle=(room-controls.measuredHeight).coerceAtLeast(0)
            details.measure(exact(leftWidth),exact(minOf(middle,dp(84),maxOf(dp(54),middle/3))))
            stage.measure(exact(leftWidth),exact(middle-details.measuredHeight))
        }
        setMeasuredDimension(w,h)
    }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int) {
        if (!wide) { super.onLayout(changed,l,t,r,b);return }
        fun place(v:View,x:Int,y:Int)=v.layout(x,y,x+v.measuredWidth,y+v.measuredHeight)
        if (full) {
            place(lyrics,if (edgeToEdge) 0 else paddingLeft,if (edgeToEdge) 0 else paddingTop)
            return
        }
        place(header,paddingLeft,paddingTop)
        place(stage,paddingLeft,header.bottom)
        place(details,paddingLeft,stage.bottom)
        place(controls,paddingLeft,details.bottom)
        place(lyrics,paddingLeft+leftWidth+gap,paddingTop)
    }
}
