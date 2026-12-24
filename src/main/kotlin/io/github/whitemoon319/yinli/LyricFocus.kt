package io.github.whitemoon319.yinli

import android.graphics.*
import android.text.StaticLayout
import kotlin.math.*

/** A temporary composition for the active phrase. The full scroll layout always owns the text. */
internal class LyricFocus(private val d: Float) {
    private val text=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface=Typeface.create(Typeface.SERIF,600,false);textAlign=Paint.Align.CENTER
    }
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND }
    private val trail=Path()
    private val lens=RadialGradient(0f,0f,1f,intArrayOf(0xfffffbdb.toInt(),0x70ffc674,0x00ffb050),
        floatArrayOf(0f,.28f,1f),Shader.TileMode.CLAMP)
    private val matrix=Matrix()
    private val warm=0xffffefd2.toInt()
    private val snow=0xfff4f7ff.toInt()
    private val dark=0xff151921.toInt()
    private var source: StaticLayout?=null
    private var glyphs=emptyList<String>()
    private var lines=1
    private var lead=0f
    private var cell=0f
    private var area=0f
    private var style=LyricStyle.CLASSIC
    private var lastHeight=0
    private val centers=FloatArray(24)
    private val levels=FloatArray(24)
    private val sizes=FloatArray(24)
    private val angles=FloatArray(24)
    private val ends=FloatArray(24)

    /** Return half the extra space. Dense text, complex shaping and short windows use StaticLayout. */
    fun prepare(layout: StaticLayout, mode: LyricStyle, index: Int, available: Int, base: Float):Float {
        if (layout===source && mode==style && available==lastHeight) return lead
        source=layout;style=mode;lastHeight=available;lead=0f
        val raw=layout.text.toString()
        if (mode==LyricStyle.CLASSIC || raw.length !in 2..42 || available<base*2.15f || layout.lineCount>2) return 0f
        // Keep Latin words, combining marks, emoji and bidirectional runs in the system shaper.
        if (raw.any { it !in '\u3400'..'\u9fff' && it !in '\u3041'..'\u3096' && it !in '\u30a1'..'\u30ff' && it !in '\uac00'..'\ud7a3' && it !in " ，。？！、…·：；「」《》" }) return 0f
        val count=raw.count { !it.isWhitespace() }
        if (count !in 2..20) return 0f
        glyphs=raw.filterNot { it.isWhitespace() }.map { it.toString() }
        val w=layout.width.toFloat()
        val poster=mode==LyricStyle.POSTER
        val hero=poster && count in 3..11
        val regular=if (hero) count-1 else count
        val span=if (hero) w*.61f else w*.96f
        val maxRows=if (hero) 3 else 2
        lines=if (hero) min(maxRows,regular) else if (count>=7 || span/count<base*1.36f) 2 else 1
        val cols=(regular+lines-1)/lines
        lines=(regular+cols-1)/cols
        cell=min(span/cols, min(base*2.25f,available/(lines+.28f)))
        if (cell<base*1.16f) return 0f
        area=min(available.toFloat(),cell*(lines+.28f))
        lead=((area-layout.height)*.5f).coerceAtLeast(0f)
        if (lead<d*3) { lead=0f;return 0f }
        // Preserve left-to-right reading order, including the enlarged first glyph.
        val left=if (hero) w-span else (w-span)*.5f
        var at=0;var advance=0f
        for (ch in raw) {
            advance+=layout.paint.measureText(ch.toString())
            if (!ch.isWhitespace()) ends[at++]=advance
        }
        for (i in 0 until count) {
            ends[i]/=advance.coerceAtLeast(1f)
            if (i==0 && hero) {
                centers[i]=w*.195f;levels[i]=0f
                sizes[i]=min(w*.34f,area*.77f);angles[i]=if (index%2==0) -4f else 4f
                continue
            }
            val k=if (hero) i-1 else i
            val r=k/cols;val n=min(cols,regular-r*cols)
            val phase=(i*1.91f+index*.82f)
            val stagger=if (n<cols) sin(phase)*cell*.15f else 0f
            centers[i]=left+span*.5f+(k%cols-(n-1)*.5f)*cell+stagger
            levels[i]=(r-(lines-1)*.5f)*cell+sin(phase)*cell*(if (poster) .055f else .105f)
            sizes[i]=cell*(.68f+.11f*cos(phase*1.7f))
            angles[i]=sin(phase*.79f)*when(mode) { LyricStyle.RAIN -> 8f; LyricStyle.POSTER -> 2f; else -> 5f }
        }
        return lead
    }
    private fun star(c: Canvas,x:Float,y:Float,r:Float,a:Int) {
        pen.style=Paint.Style.FILL;pen.color=alpha(warm,a)
        trail.rewind();trail.moveTo(x,y-r);trail.quadTo(x,y,x+r,y);trail.quadTo(x,y,x,y+r)
        trail.quadTo(x,y,x-r,y);trail.quadTo(x,y,x,y-r);c.drawPath(trail,pen)
    }
    fun draw(c: Canvas, clock:WordTimeline, position:Long, total:Float, motion:Float,
             amount:Float, lift:Boolean, glow:Boolean) {
        val width=source!!.width.toFloat()
        val fraction=clock.distance(position)?.let { (it/total.coerceAtLeast(1f)).coerceIn(0f,1f) } ?: 1f
        val rain=style==LyricStyle.RAIN
        val poster=style==LyricStyle.POSTER
        val t=position*.001f
        val power=motion*amount
        val center=source!!.height*.5f
        pen.style=Paint.Style.FILL;pen.shader=null
        c.save();c.translate(0f,center)
        c.clipRect(-4*d,-area*.5f,width+4*d,area*.5f)
        if (poster) {
            c.save();c.rotate(-4f+3f*sin(t)*power,width*.5f,0f)
            pen.style=Paint.Style.STROKE;pen.strokeWidth=d*.65f;pen.color=0x60bbd5ff
            c.drawRect(width*.18f,-area*.35f,width*.84f,area*.35f,pen)
            c.drawRect(width*.2f,-area*.32f,width*.86f,area*.38f,pen);c.restore()
            star(c,width*.13f,-area*.37f,7*d,218);star(c,width*.91f,area*.33f,5*d,206)
        }
        var start=0f
        for (i in glyphs.indices) {
            val end=ends[i]
            val f=((fraction-start)/(end-start).coerceAtLeast(.0001f)).coerceIn(0f,1f)
            start=end
            val pulse=sin(f*PI).toFloat().coerceAtLeast(0f)*power
            val size=sizes[i]
            val x=centers[i];val y=levels[i]-(if (lift) pulse*size*.085f else 0f)
            c.save();c.translate(x,y)
            c.rotate(angles[i]*(1f-.68f*pulse))
            val scale=1f+pulse*(if (poster) .13f else .09f)
            c.scale(scale,scale)
            text.textSize=size
            val baseline=-(text.ascent()+text.descent())*.5f
            val glyph=glyphs[i]
            if (poster && (i==0 || pulse>0f)) {
                val drift=d*(1.2f+pulse*2.1f)
                text.color=0x997ad7ff.toInt();c.drawText(glyph,-drift,baseline,text)
                text.color=0x91f07697.toInt();c.drawText(glyph,drift,baseline,text)
            }
            if (!rain && !poster && pulse>0f && glow) {
                val r=size*(1.18f+.28f*pulse)
                matrix.setScale(r,r);lens.setLocalMatrix(matrix);pen.shader=lens;pen.color=Color.WHITE;pen.alpha=(168*pulse).toInt()
                c.drawRect(-r,-r,r,r,pen);pen.shader=null
                star(c,size*.39f,-size*.36f,size*.48f,(255*pulse).toInt())
                pen.color=alpha(warm,(222*pulse).toInt());pen.strokeWidth=d*.68f;pen.style=Paint.Style.STROKE
                trail.rewind();trail.moveTo(0f,0f);trail.cubicTo(-size,size,-size*1.6f,-size*.42f,-size*2.4f,size*.33f);c.drawPath(trail,pen)
            }
            val fg=when {rain -> dark;poster -> snow;else -> warm}
            val a=if (rain) 140 else 145
            text.color=alpha(fg,(a+(255-a)*f).toInt())
            if (glow && !rain && f>0f) text.setShadowLayer(size*(.12f+.16f*pulse),0f,0f,alpha(warm,(95+145*pulse).toInt()))
            if (rain) {
                text.color=0x99fff5df.toInt();c.drawText(glyph,0f,baseline+d,text)
                text.color=alpha(dark,181);c.drawText(glyph,0f,baseline,text)
                c.save();c.clipRect(-size*.62f,-size,size*.62f,(f-.5f)*size*1.24f)
                text.color=dark;c.drawText(glyph,0f,baseline,text);c.restore()
                if (pulse>.05f) {
                    pen.style=Paint.Style.FILL;pen.color=alpha(dark,(240*pulse).toInt())
                    c.drawCircle(size*.22f,(f-.5f)*size*.75f,d*2.8f,pen)
                }
            } else c.drawText(glyph,0f,baseline,text)
            text.clearShadowLayer();c.restore()
        }
        c.restore()
    }
}
