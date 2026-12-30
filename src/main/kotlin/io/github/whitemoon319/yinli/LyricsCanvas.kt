package io.github.whitemoon319.yinli

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.RippleDrawable
import android.os.SystemClock
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.*
import com.hchen.superlyricapi.model.Line
import kotlin.math.*

internal class Glyph(ctx:Context,private val idName:String) : View(ctx) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND;strokeWidth=1.9f }
    private val path=Path()
    var compact=false
    private var playbackMode:PlaybackMode?=null
    private var repeatNumber=""
    private val numberPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color=Color.WHITE; textAlign=Paint.Align.CENTER
            typeface=Typeface.create("sans-serif-condensed",Typeface.BOLD)
        }
    }
    fun setPlaybackMode(mode:PlaybackMode) {
        playbackMode=mode
        repeatNumber=if (mode.limit>0) mode.limit.toString() else ""
        contentDescription=mode.text
        invalidate()
    }
    private var selectedState=false
    init { contentDescription=idName; background=RippleDrawable(ColorStateList.valueOf(0x24ffffff),null,null);isFocusable=true }
    fun setStatus(on:Boolean) {
        selectedState=on;contentDescription=when { !on -> idName; idName=="收藏" -> "取消收藏"; else -> "暂停" }; invalidate()
    }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        val box=min(width*.84f, dp(if (idName=="播放") { if(compact) 44 else 55 } else if (idName=="收藏") 29 else 25).toFloat())
        c.save(); c.translate((width-box)/2,(height-box)/2); c.scale(box/24,box/24)
        paint.color=Color.WHITE; paint.style=Paint.Style.STROKE; path.rewind()
        when(idName) {
            "移动" -> {
                paint.style=Paint.Style.FILL
                for (x in listOf(9f,15f)) for (y in 6..18 step 6) c.drawCircle(x,y.toFloat(),1.5f,paint)
            }
            "分栏" -> { c.drawRoundRect(2.5f,4f,21.5f,20f,3f,3f,paint);c.drawLine(10f,5f,10f,19f,paint) }
            "全屏" -> {
                path.moveTo(4f,9f);path.lineTo(4f,4f);path.lineTo(9f,4f)
                path.moveTo(15f,4f);path.lineTo(20f,4f);path.lineTo(20f,9f)
                path.moveTo(4f,15f);path.lineTo(4f,20f);path.lineTo(9f,20f)
                path.moveTo(15f,20f);path.lineTo(20f,20f);path.lineTo(20f,15f)
            }
            "收起" -> { path.moveTo(4f,9f);path.lineTo(12f,16f);path.lineTo(20f,9f) }
            "播放" -> {
                paint.style=Paint.Style.FILL;c.drawCircle(12f,12f,11.75f,paint);paint.color=0xff20232a.toInt()
                if (selectedState) { c.drawRoundRect(8.3f,7.5f,10.8f,16.5f,.55f,.55f,paint); c.drawRoundRect(13.2f,7.5f,15.7f,16.5f,.55f,.55f,paint) }
                else { path.moveTo(9f,6.9f);path.lineTo(17.2f,12f);path.lineTo(9f,17.1f);path.close() }
            }
            "上一首","下一首" -> {
                if (idName=="上一首") c.scale(-1f,1f,12f,12f)
                paint.style=Paint.Style.FILL;path.moveTo(4f,5f);path.lineTo(16f,12f);path.lineTo(4f,19f);path.close();c.drawRoundRect(17f,5f,19.5f,19f,1f,1f,paint)
            }
            "更多" -> { paint.style=Paint.Style.FILL; for (x in 5..19 step 7) c.drawCircle(x.toFloat(),12f,1.6f,paint) }
            "队列" -> {
                c.drawLine(3f,5f,21f,5f,paint);c.drawLine(3f,12f,21f,12f,paint);c.drawLine(3f,19f,13f,19f,paint)
                paint.style=Paint.Style.FILL;path.moveTo(16f,15.6f);path.lineTo(22f,19f);path.lineTo(16f,22.4f);path.close()
            }
            "循环" -> when(playbackMode?.name) {
                "随机播放" -> {
                    path.moveTo(3f,6f);path.cubicTo(12f,6f,12f,18f,21f,18f)
                    path.moveTo(18f,15f);path.lineTo(21f,18f);path.lineTo(18f,21f)
                    path.moveTo(3f,18f);path.quadTo(7f,18f,10f,14.5f)
                    path.moveTo(14f,9.5f);path.quadTo(17f,6f,21f,6f)
                    path.moveTo(18f,3f);path.lineTo(21f,6f);path.lineTo(18f,9f)
                }
                "顺序播放" -> {
                    path.moveTo(3f,5f);path.lineTo(16f,5f);path.moveTo(3f,11f);path.lineTo(16f,11f)
                    path.moveTo(3f,17f);path.lineTo(21f,17f);path.moveTo(18f,14f);path.lineTo(21f,17f);path.lineTo(18f,20f)
                }
                "单曲循环","列表循环" -> {
                    path.moveTo(16f,2f);path.lineTo(19f,5f);path.lineTo(16f,8f);path.moveTo(19f,5f);path.lineTo(8f,5f);path.quadTo(3f,5f,3f,10f);path.lineTo(3f,14f)
                    c.drawPath(path,paint);c.rotate(180f,12f,12f);c.drawPath(path,paint);c.rotate(-180f,12f,12f);path.rewind()
                    if (repeatNumber.isNotEmpty()) {
                        val digits=numberPaint
                        digits.textSize=if (repeatNumber.length>1) 9.4f else 10.5f
                        c.drawText(repeatNumber,12f,12f-(digits.ascent()+digits.descent())*.5f,digits)
                    } else if (playbackMode?.name=="单曲循环") { path.moveTo(10.6f,10.4f);path.lineTo(12.6f,9f);path.lineTo(12.6f,15.4f) }
                }
                else -> { path.moveTo(4f,6f);path.lineTo(19f,6f);path.moveTo(4f,12f);path.lineTo(19f,12f);path.moveTo(4f,18f);path.lineTo(15f,18f) }
            }
            "收藏" -> {
                if (selectedState) { paint.color=0xffff5267.toInt();paint.style=Paint.Style.FILL }
                path.moveTo(12f,20.5f); path.cubicTo(-7f,9f,6f,0f,12f,7f);path.cubicTo(18f,0f,31f,9f,12f,20.5f);path.close()
            }
        }
        c.drawPath(path,paint);c.restore()
    }
}

/** Text layout is rebuilt only when the lyrics or available width changes. Only nearby lines are drawn. */
internal class LyricsCanvas @JvmOverloads constructor(ctx:Context,private val seek:(Long)->Unit,private val menu:(String)->Unit,private val options:org.json.JSONObject=Yinli.config):View(ctx) {
    var status="正在读取歌词…"
        set(value) { if (field!=value) { field=value;invalidate() } }
    private val size = options.optInt("lyricSize",24).coerceIn(16,38)
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize=dp(size).toFloat(); typeface=Typeface.create(Typeface.DEFAULT,700,false);color=Color.WHITE
    }
    private val paintSub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize=dp((size*.65f).roundToInt().coerceAtLeast(12)).toFloat()
        typeface=Typeface.create(Typeface.DEFAULT,450,false);color=Color.WHITE
    }
    private val subGap = dp((size*.23f).roundToInt())
    private val gap = dp(options.optInt("lyricGap",23).coerceIn(10,44))
    private val inset = dp(14).toFloat()
    private val empty = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize=dp(16).toFloat(); color=0xbdffffff.toInt();textAlign=Paint.Align.CENTER }
    // Each line owns a distance axis. A word split by wrapping is measured once, in pixels.
    private class Row(val line:Line,val layout:StaticLayout,val sub:StaticLayout?,val y:Float,val offsets:IntArray,val height:Int) {
        val distances=FloatArray(layout.lineCount+1).also { d ->
            for (i in 0 until layout.lineCount) d[i+1]=d[i]+(layout.getLineRight(i)-layout.getLineLeft(i)).coerceAtLeast(0f)
        }
        private fun distance(index:Int):Float {
            if (index>=layout.text.length) return distances.last()
            val n=layout.getLineForOffset(index)
            val x=layout.getPrimaryHorizontal(index)
            val delta=if (layout.getParagraphDirection(n)<0) layout.getLineRight(n)-x else x-layout.getLineLeft(n)
            return (distances[n]+delta).coerceIn(distances[n],distances[n+1])
        }
        val edge=FloatArray(offsets.size).also { points ->
            for (i in points.indices) points[i]=max(if (i==0) 0f else points[i-1],distance(offsets[i]))
        }
        var hitTop=0f
        var hitBottom=0f
        val clock=WordTimeline(line,edge)
        // Only an active line needs glyph metrics. Never shape a whole song during a frame.
        private val glyphs by lazy(LazyThreadSafetyMode.NONE) {
            val boundaries=LyricProjection.clusters(layout.text.toString())
            val widths=FloatArray(boundaries.size)
            for(i in boundaries.indices) widths[i]=max(if(i>0) widths[i-1] else 0f,distance(boundaries[i]))
            boundaries to widths
        }
        fun progress(ms:Long,estimate:Boolean):Float? {
            val plain=clock.distance(ms)
            if(layout.text.length !in 1..600)return plain
            if (plain==null) {
                if (!estimate || line.end<=line.start) return null
                val points=glyphs.second
                return LyricProjection.sweep(points,0,points.lastIndex,(ms-line.start).toFloat()/(line.end-line.start))
            }
            val i=clock.sounding(ms)
            if(i<0 || offsets[i+1]-offsets[i]<=1)return plain
            val (clusters,widths)=glyphs
            val start=clusters.binarySearch(offsets[i]);val end=clusters.binarySearch(offsets[i+1])
            if(start<0 || end<=start)return plain
            return LyricProjection.sweep(widths,start,end,(ms-clock.start(i)).toFloat()/(clock.end(i)-clock.start(i)))
        }
        private fun margin(block:StaticLayout,left:Boolean):Float {
            var space=block.width.toFloat()
            for (n in 0 until block.lineCount) {
                space=min(space,if (left) block.getLineLeft(n) else block.width-block.getLineRight(n))
            }
            return space
        }
        fun posterSpace(left:Boolean):Float = min(margin(layout,left),sub?.let { margin(it,left) } ?: Float.MAX_VALUE)

        // Translation and pronunciation must not move the lead line between verses.
        val anchor get()=y+layout.height*.5f
    }
    private var original:List<Line> = emptyList()
    private var rows: List<Row> = emptyList()
    private var pos=0L
    private var active = -1
    private var previous = -1
    private var changedAt=0L
    private var transitionMs=340f
    private var stiffness=155f
    var style = LyricStyle.from(options.txt("lyricStyle"))
        private set
    private val scene = LyricScene(density)
    private val phrase=LyricFocus(density)
    private var extra=0f
    private var oldExtra=0f
    private var firstDrawn=0
    private var lastDrawn=-1
    private val motion = if (options.enabled("eco") || !android.animation.ValueAnimator.areAnimatorsEnabled()) 0f
        else options.optInt("lyricMotion",75).coerceIn(0,100)*.01f
    private val lift = options.optBoolean("lyricLift",true)
    private var highlight = scene.highlight(style)
    private fun gradient() = LinearGradient(0f,0f,1f,0f,
        intArrayOf(highlight,0xfaffffff.toInt(),0x9bffffff.toInt(),0x86ffffff.toInt()),
        floatArrayOf(0f,.32f,.77f,1f),Shader.TileMode.CLAMP)
    private var ramp=gradient()
    fun setAccent(color:Int) {
        scene.palette(color)
        highlight=scene.highlight(style);ramp=gradient();invalidate()
    }
    fun switchStyle(next:LyricStyle) {
        if (style==next) return
        val sameLayout=style.renderer!=null && next.renderer!=null
        style=next
        // Only the upper stage changes. Preserve the list, its scroll position and cached glyphs.
        if (sameLayout) return
        highlight=scene.highlight(style);ramp=gradient()
        lastWidth=0
        update(original,pos,false)
        invalidate()
    }
    private fun alignment(index:Int) = when {
        style==LyricStyle.SPOT -> Layout.Alignment.ALIGN_CENTER
        style==LyricStyle.POSTER && index%2==1 -> Layout.Alignment.ALIGN_OPPOSITE
        else -> Layout.Alignment.ALIGN_NORMAL
    }
    private val transform=Matrix()
    private val glow=Paint(Paint.ANTI_ALIAS_FLAG).apply { shader=RadialGradient(0f,0f,1f,0x49ffffff,0x00ffffff,Shader.TileMode.CLAMP) }
    private val glowMatrix=Matrix()
    private var previousPos=0L
    private var offset=0f
    private var velocity=0f
    private var time=0L
    private var dragUntil=0L
    private var dragging=false
    private var initialized=false
    private var lastWidth=0
    private val radius=options.optInt("lineBlur",1).coerceIn(0,10)*density*.62f
    private val blur=if (radius>0 && !options.enabled("eco")) RenderEffect.createBlurEffect(radius,radius,Shader.TileMode.CLAMP) else null
    private val nodes=object:android.util.LruCache<Int,RenderNode>(14) {
        override fun entryRemoved(evicted:Boolean,key:Int,old:RenderNode,new:RenderNode?) { old.discardDisplayList() }
    }
    private var browsing=false
    var reading=false
        private set
    private var scrubbing=false
    fun toggleReading() {
        if (reading) { stop();invalidate();return }
        if (rows.isEmpty()) return
        removeCallbacks(release)
        reading=true;browsing=true;dragUntil=Long.MAX_VALUE;velocity=0f
        invalidate()
    }
    private fun scrollLimit():Float {
        val last=rows.last()
        return max(last.anchor,last.y+last.height+focusY-height+dp(56))
    }
    private fun scrub(y:Float) {
        val range=(height-dp(92)).coerceAtLeast(1)
        val f=((y-dp(30))/range).coerceIn(0f,1f)
        offset=rows.first().anchor+(scrollLimit()-rows.first().anchor)*f
        velocity=0f;invalidate()
    }
    private fun rail(c:Canvas) {
        if (height<dp(132)) return
        val top=dp(30).toFloat();val bottom=height-dp(62).toFloat()
        val fraction=((offset-rows.first().anchor)/(scrollLimit()-rows.first().anchor).coerceAtLeast(1f)).coerceIn(0f,1f)
        val x=width-density*6
        cueFill.color=0x52ffffff
        c.drawRoundRect(x-density,top,x+density,bottom,density,density,cueFill)
        val y=top+fraction*(bottom-top)
        cueFill.color=Color.WHITE
        c.drawCircle(x,y,if (scrubbing) 5*density else 3*density,cueFill)
    }
    private val release = Runnable { stop();invalidate() }
    private val cueBounds = RectF()
    private val cueFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cueText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color=Color.WHITE; textSize=dp(14).toFloat(); textAlign=Paint.Align.CENTER
        typeface=Typeface.create(Typeface.DEFAULT,600,false)
    }
    private var cueTime=Long.MIN_VALUE
    private var cueLabel=""
    private val focusY get()=height*when(style) { LyricStyle.SPOT -> .44f; LyricStyle.POSTER -> .43f; else -> .38f }
    private fun indexAt(y:Float, nearest:Boolean=false):Int {
        if (!nearest && !browsing && lastDrawn<rows.size) {
            for (n in firstDrawn..lastDrawn) if (y>=rows[n].hitTop && y<=rows[n].hitBottom) return n
            return -1
        }
        val target=y+offset-focusY
        val found=rows.binarySearchBy(target) { it.y }
        val i=if (found>=0) found else -found-2
        val row=rows.getOrNull(i) ?: return if (nearest && rows.isNotEmpty()) 0 else -1
        val bottom=row.y+row.height
        if (target<=bottom) return i
        val next=rows.getOrNull(i+1)
        if (nearest) return if (next!=null && target>bottom+gap*.5f) i+1 else i
        val pad=min(dp(6).toFloat(),gap*.5f)
        return when {
            target<=bottom+pad -> i
            next!=null && target>=next.y-pad -> i+1
            else -> -1
        }
    }
    private fun drawCue(c:Canvas,row:Row) {
        if (height<dp(132)) { cueBounds.setEmpty();return }
        if (reading) { cueLabel="回到当前";cueTime=Long.MIN_VALUE } else if (cueTime!=row.line.start) {
            cueTime=row.line.start
            cueLabel="跳至  ${clock(cueTime)}"
        }
        val half=cueText.measureText(cueLabel)*.5f+dp(18)
        val cy=height-dp(26).toFloat();val r=dp(18).toFloat()
        cueBounds.set(width*.5f-half,cy-r,width*.5f+half,cy+r)
        cueFill.color=0xee21242c.toInt()
        c.drawRoundRect(cueBounds,r,r,cueFill)
        cueFill.style=Paint.Style.STROKE;cueFill.strokeWidth=density;cueFill.color=0x3dffffff
        c.drawRoundRect(cueBounds,r,r,cueFill);cueFill.style=Paint.Style.FILL
        c.drawText(cueLabel,width*.5f,cy-(cueText.ascent()+cueText.descent())*.5f,cueText)
    }
    private val detector=GestureDetector(ctx,object:GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e:MotionEvent):Boolean { removeCallbacks(release); dragging=true;return true }
        override fun onScroll(e1:MotionEvent?,e2:MotionEvent,distanceX:Float,distanceY:Float):Boolean {
            if (rows.isEmpty()) return false
            browsing=true
            offset=(offset+distanceY).coerceIn(min(rows.first().anchor,focusY-dp(20)),scrollLimit())
            velocity=0f;invalidate();return true
        }
        override fun onSingleTapUp(e:MotionEvent):Boolean {
            if (reading && cueBounds.contains(e.x,e.y)) { stop();invalidate();return true }
            val index=if (browsing && cueBounds.contains(e.x,e.y)) indexAt(focusY,true) else indexAt(e.y)
            val row=rows.getOrNull(index) ?: return false
            stop();seek(row.line.start);return true
        }
        override fun onLongPress(e:MotionEvent) {
            if (browsing && cueBounds.contains(e.x,e.y)) return
            val row=rows.getOrNull(indexAt(e.y)) ?: return
            if (options.enabled("lyricActions")) { performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);menu(row.line.text.orEmpty()) }
        }
    })
    override fun onTouchEvent(event:MotionEvent):Boolean {
        if (event.actionMasked==MotionEvent.ACTION_DOWN) {
            scrubbing=reading && rows.isNotEmpty() && height>=dp(132) && event.x>width-dp(21)
        }
        if (scrubbing && rows.isNotEmpty()) {
            if (event.actionMasked!=MotionEvent.ACTION_CANCEL) scrub(event.y)
            if (event.actionMasked==MotionEvent.ACTION_UP || event.actionMasked==MotionEvent.ACTION_CANCEL) scrubbing=false
            return true
        }
        detector.onTouchEvent(event)
        if (event.actionMasked==MotionEvent.ACTION_UP || event.actionMasked==MotionEvent.ACTION_CANCEL) {
            dragging=false
            if (reading) { invalidate();return true }
            if (browsing && event.actionMasked==MotionEvent.ACTION_UP) {
                dragUntil=SystemClock.uptimeMillis()+2400;postDelayed(release,2400)
            } else stop()
            invalidate()
        }
        return true
    }
    fun stop() { removeCallbacks(release); dragging=false; browsing=false; reading=false; scrubbing=false; dragUntil=0L; cueBounds.setEmpty() }
    fun suspendDrawing() { stop();nodes.evictAll() }
    override fun onDetachedFromWindow() { suspendDrawing();super.onDetachedFromWindow() }
    private fun subText(line:Line)=LyricProjection.secondary(line,options.enabled("trans"),options.enabled("roma"))
    private fun drawSub(c:Canvas,row:Row,a:Int,shift:Float=0f) {
        val sub=row.sub ?: return
        if (a<=0) return
        paintSub.color=alpha(Color.WHITE,a)
        c.save();c.translate(0f,row.layout.height+subGap+shift);sub.draw(c);c.restore()
    }
    private fun layoutRows() {
        lastWidth=width
        if (width<=dp(32)) { rows=emptyList();active=-1;return }
        var y=0f
        stop()
        nodes.evictAll();initialized=false;extra=0f;oldExtra=0f;lastDrawn=-1
        val poster = style==LyricStyle.POSTER
        paint.typeface=when(style) {
            LyricStyle.POSTER -> Typeface.create(Typeface.create("sans-serif-condensed",Typeface.BOLD),900,false)
            LyricStyle.RAIN -> Typeface.create(Typeface.SERIF,600,false)
            else -> Typeface.create(Typeface.DEFAULT,700,false)
        }
        paint.letterSpacing=if (poster) .035f else 0f
        rows=LyricProjection.rows(original).mapIndexed { index,line ->
            val text=line.text.orEmpty().trimEnd()
            val layout=StaticLayout.Builder.obtain(text,0,text.length,paint,width-dp(28)).setAlignment(alignment(index)).setIncludePad(false).setLineSpacing(dp(4).toFloat(),1f).setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE).build()
            val secondary=subText(line)
            val sub=if (secondary.isEmpty()) null else StaticLayout.Builder.obtain(secondary,0,secondary.length,paintSub,width-dp(28)).setAlignment(alignment(index)).setIncludePad(false).setLineSpacing(dp(3).toFloat(),1f).setBreakStrategy(android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE).build()
            val total=layout.height+(sub?.let { subGap+it.height } ?: 0)
            var at=0
            val tokens=line.words.orEmpty()
            val indices=IntArray(tokens.size+1)
            for (i in tokens.indices) {
                val token=tokens[i].text.orEmpty()
                val start=text.indexOf(token,at).takeIf { it>=0 } ?: at
                indices[i]=start;at=(start+token.length).coerceAtMost(text.length)
            }
            indices[tokens.size]=text.length
            val row=Row(line,layout,sub,y,indices,total);y+=total+gap;row
        }
        active=-1;previous=-1
    }
    fun update(lines:List<Line>,ms:Long,playing:Boolean) {
        pos=ms
        if (visibility!=VISIBLE || width<=0) return
        if (lines !== original || width!=lastWidth) { original=lines;layoutRows() }
        val index=LyricProjection.index(rows.size,pos) { rows[it].line.start }.coerceAtLeast(0)
        if (active!=index) {
            previous=if (!browsing && initialized && abs(index-active)==1 && abs(ms-previousPos)<900) active else -1
            oldExtra=if (previous>=0) extra else 0f
            changedAt=SystemClock.uptimeMillis()
            val interval=(rows.getOrNull(index+1)?.line?.start ?: (ms+2800))- (rows.getOrNull(index)?.line?.start ?: ms)
            transitionMs=(interval*.32f).coerceIn(155f,375f)
            stiffness=when { interval<720 -> 430f;interval<1350 -> 274f;else->168f }
            if (previous<0 && initialized && !browsing && abs(index-active)>3) { initialized=false;velocity=0f }
            active=index;contentDescription=rows.getOrNull(index)?.line?.text ?: status;invalidate()
        } else if (!initialized || (!browsing && (previousPos!=ms || playing && style.renderer==null))) invalidate()
        previousPos=ms
    }
    private fun renderRow(c:Canvas,index:Int,row:Row,falloff:Float) {
        if (blur==null || !c.isHardwareAccelerated || dragging || dragUntil>0 || abs(index-active)<=1 || (previous>=0 && abs(index-previous)<=1)) {
            paint.color=alpha(Color.WHITE,(falloff*154).toInt());row.layout.draw(c);drawSub(c,row,(falloff*128).toInt());return
        }
        val margin=dp(12)
        val node=nodes.get(index) ?: RenderNode("Yinli lyric").apply {
            setPosition(-margin,-margin,row.layout.width+margin,row.height+margin);setRenderEffect(blur)
            nodes.put(index,this)
        }
        if (!node.hasDisplayList()) {
            paint.color=Color.WHITE
            val draw=node.beginRecording()
            try { draw.translate(margin.toFloat(),margin.toFloat());row.layout.draw(draw);drawSub(draw,row,205) } finally { node.endRecording() }
        }
        node.alpha=falloff*.60f;c.drawRenderNode(node)
    }
    private val fade=Paint().apply { blendMode=BlendMode.DST_IN }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
        if (h>0) fade.shader=LinearGradient(0f,0f,0f,h.toFloat(),intArrayOf(0,Color.BLACK,Color.BLACK,0),floatArrayOf(0f,.11f,.82f,1f),Shader.TileMode.CLAMP)
        if (w!=oldw) post { update(original,pos,false) }
    }
    private fun current(c:Canvas,row:Row,amount:Float) {
        val layout=row.layout
        val position=if(options.enabled("word")) row.progress(pos,motion>0f && options.enabled("fake")) else null
        if (position==null) {
            paint.color=alpha(highlight,(170f+85f*amount).toInt());layout.draw(c);drawSub(c,row,(160f+52f*amount).toInt());return
        }
        val softness=(paint.textSize*.88f).coerceAtLeast(4f)
        val hold=row.clock.sustain(pos)
        val word=if (motion>0f && style.renderer==null && style!=LyricStyle.CLASSIC) row.clock.sounding(pos) else -1
        val pulse=row.clock.pulse(pos,word)*motion*amount
        paint.color=Color.WHITE
        val normalAlpha=(238+17*amount).toInt()
        for (n in 0 until layout.lineCount) {
            val from=row.distances[n];val to=row.distances[n+1]
            val top=layout.getLineTop(n).toFloat();val bottom=layout.getLineBottom(n).toFloat()
            val save=c.save()
            if (layout.lineCount>1) c.clipRect(-2f,if(n==0) -paint.textSize else top,width.toFloat(),if(n==layout.lineCount-1) bottom+paint.textSize else bottom)
            val dir=if (layout.getParagraphDirection(n)<0) -1f else 1f
            val edge=(if (dir>0) layout.getLineLeft(n) else layout.getLineRight(n)) + (position-from)*dir
            val distance=position-from
            when {
                position>to+softness*.5f -> paint.color=alpha(highlight,normalAlpha)
                position<from-softness*.5f -> paint.color=alpha(Color.WHITE,(normalAlpha*.525f).toInt())
                else -> {
                    paint.color=alpha(Color.WHITE,normalAlpha)
                    transform.setScale(dir*softness,1f);transform.postTranslate(edge-dir*softness*.5f,0f)
                    ramp.setLocalMatrix(transform);paint.shader=ramp
                    if (options.enabled("glow") && !options.enabled("eco") && distance>0f && position<=to) {
                        val span=paint.textSize*(.72f+hold*.45f)
                        glowMatrix.setScale(span,span*.82f);glowMatrix.postTranslate(edge-dir*.24f*span,(top+bottom)*.5f)
                        glow.shader?.setLocalMatrix(glowMatrix);glow.alpha=((90+hold*90)*amount).toInt()
                        c.drawRect(edge-span*1.4f,top,edge+span*1.4f,bottom,glow)
                        paint.setShadowLayer(dp(3).toFloat()+hold*dp(2),0f,0f,alpha(Color.WHITE,65+(hold*55).toInt()))
                    }
                }
            }
            // Lift a complete timed word only when its measured segment fits this visual line.
            // Wrapped or bidirectional runs keep the continuous sweep without splitting glyphs.
            if (lift && pulse>.01f && dir>0 && word>=0 && row.edge[word]>=from && row.edge[word+1]<=to &&
                row.edge[word+1]>row.edge[word] && row.offsets[word] in layout.getLineStart(n) until layout.getLineEnd(n) &&
                !layout.isRtlCharAt(row.offsets[word])) {
                val left=layout.getLineLeft(n)+row.edge[word]-from
                val right=layout.getLineLeft(n)+row.edge[word+1]-from
                val rise=min(density*3.5f,paint.textSize*.12f)*pulse
                c.save();c.clipOutRect(left,top-paint.textSize,right,bottom+paint.textSize);layout.draw(c);c.restore()
                c.save();c.clipRect(left,top-paint.textSize,right,bottom+paint.textSize);c.translate(0f,-rise);layout.draw(c);c.restore()
            } else layout.draw(c)
            paint.clearShadowLayer();paint.shader=null
            if (style==LyricStyle.RAIN && motion>0 && distance>0 && position<=to) {
                scene.trace(c,edge,bottom-2.5f*density,dir,distance,highlight,motion*amount)
            }
            c.restoreToCount(save)
        }
        drawSub(c,row,(160f+52f*amount).toInt())
    }
    override fun onDraw(c:Canvas) {
        super.onDraw(c)
        val focus=rows.getOrNull(active)
        if (focus==null) { c.drawText(status,width*.5f,height*.46f,empty);return }
        val now=SystemClock.uptimeMillis();val dt=((now-time)/1000f).coerceIn(.001f,.034f);time=now
        if (!initialized) { initialized=true;offset=focus.anchor;velocity=0f }
        val fraction=if (previous<0) 1f else ((now-changedAt)/transitionMs).coerceIn(0f,1f)
        val blend=fraction*fraction*(3f-2f*fraction)
        if (fraction<1f) postInvalidateOnAnimation() else previous=-1
        if (!dragging && now>=dragUntil) {
            val delta=focus.anchor-offset
            if (!options.enabled("spring") || abs(delta)>height*1.8f) { offset=focus.anchor;velocity=0f }
            else if (abs(delta)>.5f || abs(velocity)>3f) {
                // Integrate a damped spring in bounded steps to avoid overshoot on a slow frame.
                val steps=ceil(dt/.008f).toInt().coerceIn(1,5)
                val h=dt/steps
                repeat(steps) {
                    velocity+=((focus.anchor-offset)*stiffness-velocity*1.83f*sqrt(stiffness))*h
                    offset+=velocity*h
                }
                postInvalidateOnAnimation()
            } else { offset=focus.anchor; velocity=0f }
        }
        val layer=c.saveLayer(0f,0f,width.toFloat(),height.toFloat(),null)
        val baseline=focusY-offset
        val selected=if (browsing) indexAt(focusY,true) else -1
        if (style.renderer==null && style!=LyricStyle.CLASSIC && !browsing) {
            val energy=if (motion>0f) focus.clock.pulse(pos,focus.clock.sounding(pos))*motion else 0f
            scene.backdrop(c,style,width.toFloat(),height.toFloat(),focusY,pos,motion,energy)
        }
        // Expand only the singing phrase. All surrounding rows retain their order and hit areas.
        val room=min(height*.28f, height*.45f-(focus.height-focus.layout.height))
        extra=if (browsing || style.renderer!=null || style==LyricStyle.CLASSIC || motion==0f) 0f else
            phrase.prepare(focus.layout,style,active,room.toInt(),paint.textSize)
        val opening=extra*blend
        val closing=if (previous>=0 && !browsing) oldExtra*(1f-blend) else 0f
        firstDrawn=rows.size;lastDrawn=-1
        val start=rows.binarySearchBy(-baseline-dp(80)-opening-closing) { it.y }.let { (if (it>=0) it else -it-2).coerceAtLeast(0) }
        for (i in start until rows.size) {
            val row=rows[i]
            val top=baseline+row.y+(i-active).sign*opening+(i-previous).sign*closing
            val space=if (i==active) opening else 0f
            if (top-space>height+dp(12)) break
            if (top+row.height+space < -dp(12)) continue
            val lag=if (dragging || browsing || !options.enabled("spring")) 0f else (velocity*.010f*(i-active).coerceIn(0,3)).coerceIn(-dp(11).toFloat(),dp(11).toFloat())
            firstDrawn=min(firstDrawn,i);lastDrawn=i
            val pad=min(gap*.4f,6*density)
            row.hitTop=top+lag-space-pad;row.hitBottom=top+lag+row.height+space+pad
            val save=c.save();c.translate(inset,top+lag)
            val fractionActive=if (browsing) { if (i==selected) 1f else 0f } else when(i) {active -> blend;previous -> 1f-blend;else -> 0f}
            val dist=abs(row.anchor-offset)/height.coerceAtLeast(1)
            val opacity=when {
                browsing -> 1f
                style!=LyricStyle.CLASSIC -> (1.07f-dist*.86f).coerceIn(.55f,.98f)
                else -> (1f-dist*.85f).coerceIn(.42f,.94f)
            }
            val poster=style==LyricStyle.POSTER
            val right=poster && i%2==1
            val depth=if (browsing) .06f else when(style) {
                LyricStyle.SPOT, LyricStyle.POSTER -> .06f+.048f*motion
                else -> .06f
            }
            val scale=1f-depth*(1f-fractionActive)
            val pivot=when { style==LyricStyle.SPOT -> row.layout.width*.5f;right -> row.layout.width.toFloat();else -> 0f }
            if (poster && !browsing && i==active) {
                c.translate((if (right) -1 else 1)*row.layout.width*.14f*(1f-blend)*motion,0f)
            }
            c.scale(scale,scale,pivot,row.layout.height*.5f)
            if (poster && !browsing && fractionActive>0f && space<=0f && closing<=0f) {
                scene.brackets(c,row.layout.width.toFloat(),row.height.toFloat(),fractionActive,gap)
                scene.number(c,i,row.layout.width.toFloat(),row.height.toFloat(),row.posterSpace(right),fractionActive)
            }
            if (i==selected) {
                val cy=row.layout.height*.5f
                cueFill.color=Color.WHITE
                c.drawRoundRect(-density*10,cy-dp(8),-density*7,cy+dp(8),density*2,density*2,cueFill)
                paint.color=Color.WHITE;row.layout.draw(c);drawSub(c,row,212)
            } else if (browsing) {
                paint.color=alpha(Color.WHITE,if (i==active) 250 else 201);row.layout.draw(c);drawSub(c,row,162)
            } else if (i==active && extra>0f) {
                val cy=row.layout.height*.5f
                if (style==LyricStyle.RAIN) scene.condensation(c,row.layout.width.toFloat(),cy,cy+opening,.75f+.25f*blend)
                val fit=(cy+opening)/(cy+extra)
                c.save();c.scale(fit,fit,row.layout.width*.5f,cy)
                phrase.draw(c,row.clock,pos,row.distances.last(),motion,blend,lift,options.enabled("glow"))
                c.restore();drawSub(c,row,(170+62*blend).toInt(),opening)
            } else if (i==active) current(c,row,blend)
            else if (i==previous) {
                paint.color=alpha(Color.WHITE,(opacity*154f*blend+255f*(1f-blend)).toInt());row.layout.draw(c)
                drawSub(c,row,(opacity*130f*blend+225f*(1f-blend)).toInt())
            } else renderRow(c,i,row,opacity)
            c.restoreToCount(save)
        }
        c.drawRect(0f,0f,width.toFloat(),height.toFloat(),fade);c.restoreToCount(layer)
        if (selected>=0) drawCue(c,rows[selected])
        if (reading) rail(c)
    }
}
