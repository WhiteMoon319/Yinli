// SPDX-License-Identifier: AGPL-3.0-only
// Android port (2026-12-25) of Folia VisualizerStill.tsx, © 2026 chthollyphile and contributors.
package io.github.whitemoon319.yinli

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.hchen.superlyricapi.model.Line

/** Folia Still in portrait. Layout only changes on a line boundary or resize. */
internal class FoliaStill(ctx:Context, source:List<Line>, private val translations:Boolean, private val phonetics:Boolean):LinearLayout(ctx) {
    private val lines=LyricProjection.rows(source)
    private var index=-1
    private val slots=List(3) { slot ->
        val row=LinearLayout(ctx).apply { orientation=VERTICAL;gravity=Gravity.CENTER }
        val current=slot==1
        fun label(sub:Boolean)=TextView(ctx).apply {
            typeface=Typeface.create(Typeface.SERIF,(if (sub) 400 else 600)+(if (current) 100 else 0),false)
            gravity=Gravity.CENTER;includeFontPadding=true;ellipsize=TextUtils.TruncateAt.END
            maxLines=if (!sub && current || sub && translations && phonetics) 2 else 1
            letterSpacing=if(sub) .05f else .02f
            alpha=if (!current) .3f else if(sub) .8f else 1f
            setTextColor(if(sub) 0xffb9c6f5.toInt() else 0xfffff0d6.toInt())
            setShadowLayer(dp(3).toFloat(),0f,dp(2).toFloat(),0x66000000)
            row.addView(this,-1,-2)
        }
        val pair=label(false) to label(true)
        addView(row,LayoutParams(-1,0,if(current) 1.7f else 1f))
        pair
    }
    init {
        orientation=VERTICAL;gravity=Gravity.CENTER
        setBackgroundColor(0xff101523.toInt())
        foreground=GradientDrawable().apply {
            gradientType=GradientDrawable.RADIAL_GRADIENT
            colors=intArrayOf(Color.TRANSPARENT,0xa6000000.toInt())
        }
    }
    fun colors(palette:FoliaInput.Palette) {
        setBackgroundColor(palette.base)
        slots.forEach { (main,sub) -> main.setTextColor(palette.text);sub.setTextColor(palette.sub) }
    }
    private var measuredForWidth=0
    private var measuredForHeight=0
    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int) {
        val w=MeasureSpec.getSize(widthMeasureSpec)
        val h=MeasureSpec.getSize(heightMeasureSpec)
        if (w>0 && h>0 && (measuredForWidth!=w || measuredForHeight!=h)) {
            measuredForWidth=w;measuredForHeight=h
            fit(w,h)
        }
        super.onMeasure(widthMeasureSpec,heightMeasureSpec)
    }
    private fun fit(w:Int,h:Int) {
        (foreground as GradientDrawable).gradientRadius=kotlin.math.hypot(w.toFloat(),h.toFloat())*.5f
        val unit=minOf(resources.displayMetrics.density,w/450f,h/(if(translations && phonetics) 458f else if(translations || phonetics) 380f else 310f))
        setPadding((32*unit).toInt(),0,(32*unit).toInt(),(42*unit).toInt())
        slots.forEachIndexed { n,(main,sub) ->
            main.setTextSize(TypedValue.COMPLEX_UNIT_PX,unit*(if (n==1) 40 else 30))
            sub.setTextSize(TypedValue.COMPLEX_UNIT_PX,unit*(if (n==1) 24 else 20))
        }
    }
    fun showAt(time:Long) {
        val next=LyricProjection.index(lines.size,time) { lines[it].start }.coerceAtLeast(0)
        if(next==index)return
        index=next
        slots.forEachIndexed { n,(main,sub) ->
            val line=lines.getOrNull(index+n-1)
            main.text=line?.text.orEmpty()
            val translation=line?.let { LyricProjection.secondary(it,translations,phonetics) }.orEmpty()
            sub.text=translation
            sub.visibility=if (translation.isNotBlank()) VISIBLE else GONE
        }
    }
}
