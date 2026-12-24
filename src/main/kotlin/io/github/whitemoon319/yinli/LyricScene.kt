package io.github.whitemoon319.yinli

import android.graphics.*
import kotlin.math.*

internal enum class LyricStyle(val id: String, val title: String, val detail: String, val renderer:String?=null) {
    CLASSIC("classic", "经典", "左对齐 · 逐字渐亮"),
    SPOT("spot", "聚光", "金色聚光 · 错落排字"),
    RAIN("rain", "雨窗", "雾面玻璃 · 雨滴与墨迹"),
    POSTER("poster", "海报", "大小字交错 · 几何线框"),
    LUMIERE("lumiere", "Folia · 绘光", "光场与字阵", "lumiere"),
    NEBBIA("nebbia", "Folia · 雾笺", "雨窗书写", "nebbia"),
    SONNET("sonnet", "Folia · 商籁", "海报与运镜", "sonnet"),
    FOLIA_CLASSIC("folia-classic", "Folia · 流光", "居中逐字点亮", "classic"),
    CADENZA("cadenza", "Folia · 心象", "笔触与光晕", "cadenza"),
    PARTITA("partita", "Folia · 云阶", "阶梯错落", "partita"),
    FUME("fume", "Folia · 浮名", "大字与余影", "fume"),
    TILT("tilt", "Folia · 倾诉", "斜向排版", "tilt"),
    CLADDAGH("claddagh", "Folia · 回环", "环形排字", "claddagh"),
    PENDOLO("pendolo", "Folia · 擒纵", "摆轮与文字", "pendolo"),
    DIORAMA("diorama", "Folia · 镜台", "立体字景", "diorama"),
    MONET("monet", "Folia · 莫奈", "画幅与歌词", "monet"),
    TEMPERA("tempera", "Folia · 凝彩", "色块与镜头", "tempera"),
    HANABI("hanabi", "Folia · 花火", "烟花与字阵", "hanabi"),
    METAPHOR("metaphor", "Folia · 隐喻", "油墨与半调", "metaphor"),
    MACHI("machi", "Folia · 町景", "三维街角", "machi"),
    TUNE("tune", "Folia · 调谐", "像素与字符画", "tune"),
    CAPPELLA("cappella", "Folia · 群唱", "对话气泡", "cappella"),
    STILL("still", "Folia · 静止", "轻量静态排版", "still");

    companion object {
        fun from(id: String) = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/** Decorations use the same media clock as the text. No extra animator or frame timer. */
internal class LyricScene(private val d: Float) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val matrix = Matrix()
    private val rays = Path()
    private val beam = ComposeShader(
        LinearGradient(0f,0f,1f,0f,intArrayOf(0x00ffffff,0x61ffffff,0x00ffffff),null,Shader.TileMode.CLAMP),
        LinearGradient(0f,.45f,0f,1f,Color.WHITE,Color.TRANSPARENT,Shader.TileMode.CLAMP),
        PorterDuff.Mode.DST_IN
    )
    private val counter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.create(Typeface.create("sans-serif-condensed",Typeface.BOLD),900,false)
    }
    private var lastNumber = -1
    private var label = ""
    private var tint = 0xff45c5ac.toInt()
    private fun light(color: Int) = RadialGradient(0f,0f,1f,intArrayOf(color,alpha(color,108),alpha(color,0)),
        floatArrayOf(0f,.4f,1f),Shader.TileMode.CLAMP)
    private var wash = light(tint)
    private val blue = light(0xff6eadff.toInt())
    private val gold = light(0xffffbd86.toInt())
    private val mist = RadialGradient(0f,0f,1f,intArrayOf(0xffffefc6.toInt(),0xffe6d2ac.toInt(),0x00ffe5bc),
        floatArrayOf(0f,.52f,1f),Shader.TileMode.CLAMP)
    fun condensation(c:Canvas,w:Float,y:Float,extent:Float,a:Float) {
        // Fade continuously across the window, without a rectangular boundary around the phrase.
        pool(c,mist,w*.49f,y,w*1.13f,extent*1.62f,(215*a).toInt())
    }
    fun palette(color: Int) {
        if (tint == color) return
        tint = color
        wash = light(color)
    }
    fun highlight(style: LyricStyle) = when (style) {
        LyricStyle.SPOT -> mix(tint,Color.WHITE,.68f)
        LyricStyle.RAIN -> 0xffb7edff.toInt()
        LyricStyle.POSTER -> 0xffffbf91.toInt()
        else -> Color.WHITE
    }
    private fun pool(c: Canvas, shader: Shader, x: Float, y: Float, rx: Float, ry: Float, a: Int) {
        matrix.setScale(rx,ry);matrix.postTranslate(x,y);shader.setLocalMatrix(matrix)
        ink.color=Color.WHITE;ink.shader=shader;ink.alpha=a
        c.drawRect(x-rx,y-ry,x+rx,y+ry,ink)
        ink.shader=null
    }
    private fun shaft(c: Canvas, x: Float, end: Float, w: Float, h: Float) {
        // Map a narrow beam to a wider footprint at the lyric baseline.
        val r=w*.21f
        matrix.setValues(beamMatrix.apply {
            this[0]=2*r;this[1]=end-x;this[2]=x-r;this[4]=h
        })
        beam.setLocalMatrix(matrix)
        rays.rewind();rays.moveTo(x-r*.37f,0f);rays.lineTo(x+r*.37f,0f)
        rays.lineTo(end+r,h);rays.lineTo(end-r,h);rays.close()
        ink.color=Color.WHITE;ink.shader=beam;ink.alpha=105;c.drawPath(rays,ink);ink.shader=null
    }
    private val beamMatrix = floatArrayOf(1f,0f,0f,0f,1f,0f,0f,0f,1f)
    fun backdrop(c: Canvas, style: LyricStyle, w: Float, h: Float, focus: Float,
                 position: Long, motion: Float, energy: Float) {
        if (w<=0f || h<=0f) return
        val t = if (motion>0f) position*.001f else 0f
        when (style) {
            LyricStyle.SPOT -> {
                val aim=w*(.50f+.20f*sin(t*.82f)*motion)
                c.drawColor(0xaa100c09.toInt())
                shaft(c,w*.38f,aim,w,focus*1.62f)
                shaft(c,w*.62f,w-aim,w,focus*1.68f)
                pool(c,gold,aim,focus,w*.72f,h*.41f,66+(energy*48).toInt())
                pool(c,wash,w*.56f,h*.76f,w*.56f,h*.24f,24)
                pool(c,gold,w*.50f,h*.79f,w*.4f,h*.038f,42)
                if (motion>0f) for (i in 0 until 26) {
                    val x=w*((i*.618034f)%1f)+d*7f*sin(t*.73f+i)*motion
                    val y=h*(1f-((i*.371f+t*(.021f+.005f*(i%5)))%1f))
                    ink.color=alpha(Color.WHITE,((88+59*sin(t*1.6f+i))*motion).toInt())
                    c.drawCircle(x,y,d*(.55f+(i%4)*.24f),ink)
                }
            }
            LyricStyle.RAIN -> {
                c.drawColor(0x50203858)
                pool(c,blue,w*.16f,h*.27f,w*.67f,h*.46f,77)
                pool(c,wash,w*.83f,h*.68f,w*.65f,h*.39f,70)
                pool(c,gold,w*.64f,focus,w*.72f,h*.38f,156)
                pool(c,gold,w*.19f,focus,w*.45f,h*.24f,128)
                if (motion>0f) {
                    for (i in 0 until 12) {
                        val r=d*(5f+(i*13%21))
                        val x=w*((i*.618034f)%1f)+sin(t*.3f+i)*d*13f*motion
                        val y=h*(.27f+.47f*((i*.369f)%1f))
                        pool(c,if (i%3==0) gold else blue,x,y,r,r,(62*motion).toInt())
                    }
                    for (i in 0 until 42) {
                        val phase=(i*.378f+t*(.045f+.019f*(i%7)))%1f
                        val x=w*((i*.618034f)%1f)-phase*d*8f
                        val y=phase*h
                        val r=d*(.48f+.25f*(i%5))
                        ink.strokeWidth=r*1.32f
                        ink.color=alpha(0xff08111d.toInt(),(123*motion).toInt())
                        c.drawLine(x,y,x+d*1.3f,y-d*(4+i%13),ink)
                        ink.color=alpha(0xff07111a.toInt(),(180*motion).toInt())
                        c.drawCircle(x,y,r*1.45f,ink)
                        ink.color=alpha(Color.WHITE,(140*motion).toInt())
                        c.drawCircle(x,y,r,ink)
                    }
                }
            }
            else -> return
        }
    }
    // Only print the counter in actual negative space beside the text, including its subtitles.
    fun number(c: Canvas, index: Int, width: Float, height: Float, free: Float, amount: Float) {
        if (free < 42*d || amount<=0) return
        if (lastNumber!=index) { label=(index+1).toString().padStart(2,'0');lastNumber=index }
        counter.textSize=min(84*d,min(height*.94f,(free-10*d)/(label.length*.65f)))
        if (counter.textSize<16*d) return
        counter.color=alpha(0xffffcfaa.toInt(),(89*amount).toInt())
        val left=if (index%2==1) 0f else width-free
        val right=left+free
        val x=if (index%2==1) left+counter.measureText(label) else right
        if (counter.measureText(label)>free-6*d) return
        c.drawText(label,x,(height-counter.ascent()-counter.descent())*.5f,counter)
    }
    fun brackets(c: Canvas, width: Float, height: Float, amount: Float, gap: Int) {
        val pad=min(5*d,gap*.35f)
        val length=13*d*amount
        ink.color=alpha(0xffffad72.toInt(),(226*amount).toInt());ink.strokeWidth=1.7f*d
        val left=-7*d; val right=width+7*d
        c.drawLine(left,-pad,left+length,-pad,ink);c.drawLine(left,-pad,left,length-pad,ink)
        c.drawLine(right,height+pad,right-length,height+pad,ink);c.drawLine(right,height+pad,right,height+pad-length,ink)
    }
    fun trace(c: Canvas, edge: Float, bottom: Float, dir: Float, sung: Float, color: Int, strength: Float) {
        val length=min(sung,44*d)
        for (i in 0 until 6) {
            ink.strokeWidth=(1.7f-i*.21f)*d
            ink.color=alpha(color,((190-i*29)*strength).toInt())
            c.drawLine(edge-dir*length*i/6,bottom,edge-dir*length*(i+1)/6,bottom,ink)
        }
        ink.color=alpha(color,(245*strength).toInt());c.drawCircle(edge,bottom,2.2f*d,ink)
    }
}
