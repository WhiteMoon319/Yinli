package io.github.whitemoon319.yinli

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import kotlin.math.abs

/** Lives in the player window. Only the handle owns a drag, other buttons remain normal clicks. */
internal class FloatingTransport(ctx:Context,command:(String)->Unit,exit:()->Unit):LinearLayout(ctx) {
    val play=Glyph(ctx,"播放").apply { compact=true }
    private val grip=Glyph(ctx,"移动").apply { contentDescription="拖动移位，点按折叠播放控制" }
    private var fractionX=1f
    private var fractionY=1f
    private var startX=0f
    private var startY=0f
    private var touchX=0f
    private var touchY=0f
    private var dragged=false
    private val slop=ViewConfiguration.get(ctx).scaledTouchSlop
    private var rangeX=0
    private var rangeY=0
    init {
        visibility=GONE;gravity=Gravity.CENTER_VERTICAL;isClickable=true
        setPadding(dp(3),dp(3),dp(3),dp(3))
        background=GradientDrawable().apply {
            setColor(0xe11a1e29.toInt());cornerRadius=dp(32).toFloat();setStroke(maxOf(1,dp(1)/2),0x56ffffff)
        }
        elevation=dp(6).toFloat()
        addView(grip,dp(44),dp(48))
        grip.setOnClickListener {
            val fold=getChildAt(1).visibility==VISIBLE
            for (i in 1 until childCount) getChildAt(i).visibility=if (fold) GONE else VISIBLE
            grip.contentDescription=if (fold) "展开播放控制" else "拖动移位，点按折叠播放控制"
        }
        grip.setOnTouchListener { v,e ->
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchX=e.rawX;touchY=e.rawY;startX=translationX;startY=translationY;dragged=false
                    v.isPressed=true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx=e.rawX-touchX;val dy=e.rawY-touchY
                    if (abs(dx)>slop || abs(dy)>slop) dragged=true
                    if (dragged) {
                        if (rangeX>0) fractionX=((startX+dx)/rangeX).coerceIn(0f,1f)
                        if (rangeY>0) fractionY=((startY+dy)/rangeY).coerceIn(0f,1f)
                        position()
                    }
                }
                MotionEvent.ACTION_UP -> { v.isPressed=false;if (!dragged) v.performClick() }
                MotionEvent.ACTION_CANCEL -> v.isPressed=false
            }
            true
        }
        for (name in listOf("上一首","播放","下一首","队列","分栏")) {
            val button=if (name=="播放") play else Glyph(ctx,name)
            addView(button,dp(48),dp(48))
            button.setOnClickListener { if (name=="分栏") exit() else command(name) }
            if (name=="分栏") button.contentDescription="退出全屏，返回分栏"
        }
    }
    fun fit(availableWidth:Int,availableHeight:Int) {
        rangeX=(availableWidth-width).coerceAtLeast(0);rangeY=(availableHeight-height).coerceAtLeast(0)
        position()
    }
    var onPosition:(()->Unit)?=null
    private fun position() {
        translationX=rangeX*fractionX;translationY=rangeY*fractionY
        onPosition?.invoke()
    }
}
