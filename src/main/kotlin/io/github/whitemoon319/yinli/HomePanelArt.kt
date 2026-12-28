package io.github.whitemoon319.yinli

import android.graphics.*
import java.util.Random

/** A small, static landscape. Build the paths at view size, never sample a QQ view or cache an image. */
internal class HomePanelArt(width:Int,height:Int,seed:Int,private val banner:Boolean,night:Boolean) {
    // 100 units high. Keep the sun and the boats circular on narrow screens.
    private val scale=height/100f
    private val w=width/scale
    private val random=Random(seed.toLong()*1000003L)
    private val palette=if (banner) palettes[if (night) 1 else 0] else palettes[Math.floorMod(seed,palettes.size)]
    private val x=if (banner) w*.756f else 31f+random.nextFloat()*38f
    private val y=if (banner) 36f else 24f+random.nextFloat()*14f
    private val sun=if (banner) 14f else 10f+random.nextFloat()*8f
    private val dark=Color.luminance(palette[0])<.16f
    private val horizon=61f
    private val pen=Paint(Paint.ANTI_ALIAS_FLAG)
    private val sky=gradient(0f,horizon,palette[0],palette[1])
    private val lake=gradient(horizon,100f,palette[2],palette[3])
    private val glow=RadialGradient(x,y,sun*3.1f,0x85fff1c3.toInt(),0x00fff4c5,Shader.TileMode.CLAMP)
    private val shore=Array(3) { ridge(it) }
    private val stars=Path()
    private val ripples=Path()
    private val boat=Path()
    private val haze=if (banner) {
        val tint=if (night) 0xff18343c.toInt() else 0xffdef4f0.toInt()
        val stop=if (w<300f) .42f else .26f
        LinearGradient(w*stop,0f,w*.69f,0f,tint,alpha(tint,0),Shader.TileMode.CLAMP)
    } else null

    private fun gradient(top:Float,bottom:Float,a:Int,b:Int)=LinearGradient(0f,top,0f,bottom,a,b,Shader.TileMode.CLAMP)
    private fun ridge(layer:Int):Path {
        val path=Path()
        val bottom=if (layer==2) 102f else horizon+layer*5
        path.moveTo(-2f,bottom)
        var p=-2f
        var noise=0f
        while (p<w+2f) {
            val dx=p-x
            val d=kotlin.math.abs(dx)
            noise=noise*.91f+(random.nextFloat()-.5f)*1.7f
            val rise=minOf(29f,d*(if (banner) .32f else .58f))
            val wave=(kotlin.math.sin(dx*.079+layer*2.1)*5 + kotlin.math.cos(dx*.163-layer)*2).toFloat()
            val edge=when (layer) {
                0 -> 56f-rise*.93f+wave+noise
                1 -> 67f-rise+wave+noise
                else -> 105f-rise*1.31f+wave+noise
            }
            path.lineTo(p,minOf(bottom,edge));p+=.86f
        }
        path.lineTo(w+2f,bottom);path.close()
        return path
    }
    init {
        if (dark) repeat(if (banner) 65 else 22) {
            val sx=w*random.nextFloat();val sy=random.nextFloat()*44f
            stars.addCircle(sx,sy,if (it%8==0) .91f else .42f,Path.Direction.CW)
        }
        for (i in 0..25) {
            val cx=x+(random.nextFloat()-.5f)*(12+i*.81f)
            val cy=horizon+i*1.38f
            val r=1f+random.nextFloat()*(13f-i*.34f)
            ripples.addRoundRect(cx-r,cy,cx+r,cy+.42f+random.nextFloat()*.8f,.5f,.5f,Path.Direction.CW)
        }
        // A tiny sail in the negative space to the left of the reflection.
        if (banner) {
            val bx=x-32f
            boat.moveTo(bx,60f);boat.lineTo(bx,75f);boat.lineTo(bx-8f,75f);boat.close()
            boat.moveTo(bx+1.5f,64f);boat.lineTo(bx+7f,75f);boat.lineTo(bx+1.5f,75f);boat.close()
            boat.moveTo(bx-10f,76.5f);boat.lineTo(bx+10f,76.5f);boat.lineTo(bx+6f,79.5f);boat.lineTo(bx-7f,79.5f);boat.close()
        }
    }
    fun draw(c:Canvas) {
        val save=c.save();c.scale(scale,scale)
        pen.color=Color.WHITE;pen.shader=sky;c.drawRect(0f,0f,w,horizon+1f,pen)
        pen.shader=glow;c.drawRect(0f,0f,w,horizon,pen);pen.shader=null
        pen.color=0xbffffdef.toInt();c.drawPath(stars,pen)
        pen.color=0xfffff7d9.toInt();c.drawCircle(x,y,sun,pen)
        pen.color=palette[4];c.drawPath(shore[0],pen)
        pen.shader=lake;c.drawRect(0f,horizon,w,100f,pen);pen.shader=null
        pen.color=0xadfff6ce.toInt();c.drawPath(ripples,pen)
        pen.color=palette[5];c.drawPath(shore[1],pen)
        if (banner) {
            pen.color=0xfffdf3d8.toInt();c.drawPath(boat,pen)
            pen.color=if (dark) 0xaaf7fbff.toInt() else 0x99416b72.toInt()
            pen.strokeWidth=1.1f;pen.strokeCap=Paint.Cap.ROUND
            for (i in 0..2) {
                val a=x-55-i*13;val b=if (i==1) 17f else 24f+i*2f
                c.drawLine(a-4,b-2,a,b,pen);c.drawLine(a,b,a+4,b-2.5f,pen)
            }
        }
        pen.color=palette[6];c.drawPath(shore[2],pen)
        if (haze!=null) { pen.color=Color.WHITE;pen.shader=haze;c.drawRect(0f,0f,w,100f,pen);pen.shader=null }
        c.restoreToCount(save)
    }
    companion object {
        // Sky, horizon, lake, deep water, three layers of mountain silhouettes.
        private val palettes=arrayOf(
            intArrayOf(0x8dd7dc,0xffedc2,0x9fdcd3,0x48a7a9,0x8ebfba,0x478d91,0x1e6068),
            intArrayOf(0x21365e,0xe1a99f,0x8db4cc,0x335e89,0x706f94,0x344d73,0x172c4a),
            intArrayOf(0xf09476,0xffdc9e,0xffbe83,0xb06666,0xd48368,0xa35862,0x67384f),
            intArrayOf(0x3e386f,0xf0adc8,0xc39ac8,0x504884,0x926c9b,0x604e7e,0x322e55),
            intArrayOf(0x335e58,0xe3dd97,0xc4cd93,0x588477,0x91a979,0x497667,0x16434a),
            intArrayOf(0x6499cc,0xfbe6d5,0xb4d5ed,0x699fce,0x90abcd,0x506f9b,0x2f456d)
        ).onEach { colors -> for (i in colors.indices) colors[i]=colors[i] or Color.BLACK }
    }
}
