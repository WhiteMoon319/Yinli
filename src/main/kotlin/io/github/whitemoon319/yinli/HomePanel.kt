package io.github.whitemoon319.yinli

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import java.util.Calendar

/** One vertical scroll surface in the host's original frame. No player, overlays or adapter. */
internal class HomePanel(ctx:Context, private val select:(HomeSource.Entry)->Unit, private val original:()->Unit):ScrollView(ctx) {
    private val body=LinearLayout(ctx).apply { orientation=LinearLayout.VERTICAL }
    private val covers=ArrayList<Cover>()
    private var shelf:HorizontalScrollView?=null
    private var last:HomeSource.Model?=null
    // Store coordinates and titles only. Never keep QQ rows or artwork alive across a page change.
    data class Position(val y:Int,val x:Int,val albums:List<String>)
    private var pending:Position?=null
    private fun albumNames()=last?.shelf?.map { it.title }.orEmpty()
    fun position()=pending ?: Position(scrollY,shelf?.scrollX ?: 0,albumNames())
    fun restore(position:Position) { pending=position }
    override fun onLayout(changed:Boolean,l:Int,t:Int,r:Int,b:Int) {
        super.onLayout(changed,l,t,r,b)
        val saved=pending ?: return
        pending=null
        scrollTo(0,saved.y)
        if (saved.x>0 && saved.albums==albumNames()) shelf?.scrollTo(saved.x,0)
    }
    private var night=false
    private var span=0
    private var scale=0f
    private var greeting=""
    private val primary get()=if (night) 0xfff5f7fa.toInt() else 0xff15202a.toInt()
    private val secondary get()=if (night) 0xffacb5bf.toInt() else 0xff586675.toInt()
    private val mint get()=if (night) 0xff63e5b5.toInt() else 0xff007c5a.toInt()
    private val side=dp(18)
    private fun box(w:Int=MATCH_PARENT,h:Int=WRAP_CONTENT)=LinearLayout.LayoutParams(w,h)
    private fun text(value:String,size:Int,color:Int,weight:Int=450)=TextView(context).apply {
        text=value;textSize=size.toFloat();setTextColor(color)
        typeface=Typeface.create(Typeface.DEFAULT,weight,false)
        includeFontPadding=false;maxLines=1;ellipsize=TextUtils.TruncateAt.END
        gravity=Gravity.CENTER_VERTICAL
    }
    private fun row()=LinearLayout(context).apply { gravity=Gravity.CENTER_VERTICAL }
    private fun View.button(label:String,action:()->Unit) {
        contentDescription=label;isFocusable=true
        val mask=GradientDrawable().apply { setColor(Color.WHITE);cornerRadius=dp(14).toFloat() }
        foreground=RippleDrawable(ColorStateList.valueOf(alpha(primary,28)),null,mask)
        setOnClickListener { if (this.isInside(this@HomePanel)) action() }
    }
    init {
        isVerticalScrollBarEnabled=false;isSaveEnabled=false;clipToPadding=true
        addView(body,FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT))
    }
    fun bind(model:HomeSource.Model,dark:Boolean,width:Int) {
        val hello=when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "早上好"
            in 11..13 -> "中午好"
            in 14..17 -> "下午好"
            else -> "晚上好"
        }
        val font=resources.configuration.fontScale
        if (last==model && night==dark && span==width && scale==font && hello==greeting) {
            refreshArt();return
        }
        if (last!=null) pending=position()
        body.removeAllViews();covers.clear();shelf=null
        last=model;night=dark;span=width;scale=font;greeting=hello
        setBackgroundColor(if (night) 0xff101316.toInt() else 0xfff6f8fa.toInt())
        body.setPadding(0,dp(6),0,dp(20))
        val top=row().apply { setPadding(side,0,dp(8),0) }
        top.addView(Mark(context,"greeting",mint),box(dp(26),dp(26)).apply { rightMargin=dp(9) })
        top.addView(text(hello,25,primary,720).apply { isAccessibilityHeading=true },box(0).apply { weight=1f })
        top.addView(text("完整推荐  ›",13,secondary,510).apply {
            minimumHeight=dp(48);setPadding(dp(10),0,dp(10),0);button("完整推荐",original)
        },box(WRAP_CONTENT))
        body.addView(top,box())
        for (section in model.order) when (section) {
            HomeSource.SHORTCUTS -> if (model.quick.isNotEmpty()) shortcuts(model.quick)
            HomeSource.SHELF -> if (model.shelf.isNotEmpty()) {
                heading(model.shelfTitle);albums(model.shelf)
            }
            HomeSource.SONGS -> if (model.songs.isNotEmpty()) {
                heading(HomeSource.SONGS)
                for (song in model.songs) songRow(song)
            }
        }
    }
    @JvmOverloads fun refreshArt(redraw:Boolean=false) { for (cover in covers) cover.refresh(redraw) }
    fun clear() {
        body.removeAllViews();covers.clear();shelf=null;last=null;pending=null
        scrollTo(0,0)
    }
    private fun heading(name:String) {
        body.addView(text(name,19,primary,690).apply {
            isAccessibilityHeading=true;setPadding(side,dp(19),side,dp(8))
        },box())
    }
    private fun shortcuts(items:List<HomeSource.Entry>) {
        val count=((span-dp(18))/(dp(66)*scale.coerceAtLeast(1f))).toInt().coerceAtLeast(1)
        val lines=(items.size+count-1)/count
        val columns=(items.size+lines-1)/lines
        for (line in items.chunked(columns)) {
            val strip=row().apply { setPadding(dp(9),dp(7),dp(9),0) }
            for (item in line) {
                val color=when (item.title) {
                    "我喜欢","收藏" -> if (night) 0xffff90a4.toInt() else 0xffc53e60.toInt()
                    "最近播放" -> if (night) 0xff9fbaff.toInt() else 0xff4264c4.toInt()
                    "本地音乐" -> if (night) 0xffffc47d.toInt() else 0xffa96314.toInt()
                    else -> mint
                }
                val tile=LinearLayout(context).apply {
                    orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_HORIZONTAL
                    setPadding(0,dp(4),0,dp(5));button(item.title) { select(item) }
                }
                val icon=Mark(context,item.title,color).apply {
                    background=GradientDrawable().apply { setColor(alpha(color,if (night) 37 else 23));cornerRadius=dp(16).toFloat() }
                }
                tile.addView(icon,box(dp(46),dp(46)))
                tile.addView(text(item.title,13,primary,520),box(WRAP_CONTENT).apply { topMargin=dp(7) })
                strip.addView(tile,box(0).apply { weight=1f })
            }
            body.addView(strip,box())
        }
    }
    private fun cover(entry:HomeSource.Entry,corner:Int)=Cover(context,entry,corner).also { covers.add(it);it.refresh() }
    private fun albums(entries:List<HomeSource.Entry>) {
        val scroll=HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled=false;isSaveEnabled=false }
        val strip=row().apply { gravity=Gravity.TOP;setPadding(side,dp(4),dp(6),0) }
        val size=((span-side)*.355f).toInt().coerceIn(dp(102),dp(162))
        for (item in entries) {
            val album=LinearLayout(context).apply {
                orientation=LinearLayout.VERTICAL;button(item.title) { select(item) }
                addView(cover(item,15),box(size,size))
                addView(text(item.title,14,primary,550).apply { maxLines=2 },box().apply { topMargin=dp(8) })
            }
            strip.addView(album,box(size).apply { rightMargin=dp(12) })
        }
        scroll.addView(strip,FrameLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT))
        shelf=scroll;body.addView(scroll,box())
    }
    private fun songRow(song:HomeSource.Entry) {
        val line=row().apply {
            setPadding(dp(6),dp(8),dp(6),dp(8));button("${song.title}，${song.detail}") { select(song) }
        }
        line.addView(cover(song,10),box(dp(48),dp(48)))
        val info=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL
            addView(text(song.title,16,primary,570),box())
            addView(text(song.detail,13,secondary),box().apply { topMargin=dp(4) })
        }
        line.addView(info,box(0).apply { weight=1f;leftMargin=dp(13);rightMargin=dp(12) })
        line.addView(Mark(context,"song",secondary),box(dp(28),dp(28)))
        body.addView(line,box().apply { leftMargin=dp(12);rightMargin=dp(12) })
    }

    companion object {
        private fun image(drawable:Drawable?,depth:Int=0):Drawable? {
            if (drawable==null || depth>4) return null
            if (drawable is LayerDrawable) {
                for (i in drawable.numberOfLayers-1 downTo 0) image(drawable.getDrawable(i),depth+1)?.let { return it }
                return null
            }
            val current=drawable.current
            if (current!==drawable) return image(current,depth+1)
            if (drawable is android.graphics.drawable.Animatable) return null
            if (drawable is BitmapDrawable && drawable.bitmap?.isRecycled!=false) return null
            if (drawable.intrinsicWidth>=32 && drawable.intrinsicHeight>=32) return drawable
            // QQ can supply an image wrapper with bounds but no intrinsic size. Do not
            // mistake a flat placeholder or a layer mask for a loaded picture.
            if (drawable is android.graphics.drawable.ColorDrawable || drawable is GradientDrawable ||
                drawable is BitmapDrawable || drawable is android.graphics.drawable.ShapeDrawable) return null
            return drawable.takeIf { it.bounds.width()>=32 && it.bounds.height()>=32 }
        }
        fun hasArt(source:ImageView?):Boolean {
            val d=image(source?.drawable) ?: return false
            return d is BitmapDrawable || !d.bounds.isEmpty
        }
    }

    /** Draw the existing image once, without replaying a host view or changing a drawable's callback or bounds. */
    private class Cover(ctx:Context,entry:HomeSource.Entry,corner:Int):View(ctx) {
        private val source=entry.image
        private val ink=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val radius=dp(corner).toFloat()
        private val photo=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val transform=Matrix()
        private var bitmap:Bitmap?=null
        private val hue=(entry.title.hashCode() and 0xffff)%360
        private val crop=Path()
        private var artwork:Drawable?=null
        fun refresh(redraw:Boolean=false) {
            val drawable=image(source?.drawable)
            val next=(drawable as? BitmapDrawable)?.bitmap?.takeUnless { it.isRecycled }
            val picture=drawable?.takeUnless { it is BitmapDrawable || it.bounds.isEmpty }
            if (bitmap!==next || artwork!==picture) {
                artwork=picture;bitmap=next;resize();invalidate()
            } else if (redraw && picture!=null) invalidate()
        }
        private fun resize() {
            val b=bitmap
            if (b==null || b.isRecycled || width<=0 || height<=0) { photo.shader=null;return }
            val scale=maxOf(width.toFloat()/b.width,height.toFloat()/b.height)
            transform.setScale(scale,scale)
            transform.postTranslate((width-b.width*scale)*.5f,(height-b.height*scale)*.5f)
            photo.shader=BitmapShader(b,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP).apply { setLocalMatrix(transform) }
        }
        override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
            resize()
            crop.rewind();crop.addRoundRect(0f,0f,w.toFloat(),h.toFloat(),radius,radius,Path.Direction.CW)
            ink.shader=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),Color.HSVToColor(floatArrayOf(hue.toFloat(),.44f,.88f)),
                Color.HSVToColor(floatArrayOf((hue+48)%360f,.62f,.55f)),Shader.TileMode.CLAMP)
        }
        override fun onDraw(canvas:Canvas) {
            val b=bitmap
            if (b!=null && !b.isRecycled && photo.shader!=null && (canvas.isHardwareAccelerated || b.config!=Bitmap.Config.HARDWARE)) {
                canvas.drawRoundRect(0f,0f,width.toFloat(),height.toFloat(),radius,radius,photo);return
            }
            val d=artwork
            if (d!=null && !d.bounds.isEmpty) {
                val save=canvas.save()
                try {
                    val bounds=d.bounds
                    val scale=maxOf(width.toFloat()/bounds.width(),height.toFloat()/bounds.height())
                    canvas.clipPath(crop);canvas.translate(width*.5f,height*.5f);canvas.scale(scale,scale)
                    canvas.translate(-bounds.exactCenterX(),-bounds.exactCenterY())
                    d.draw(canvas);return
                } catch (_:RuntimeException) { artwork=null } finally { canvas.restoreToCount(save) }
            }
            canvas.drawRoundRect(0f,0f,width.toFloat(),height.toFloat(),radius,radius,ink)
            val shader=ink.shader;ink.shader=null;ink.color=0x30ffffff;ink.style=Paint.Style.STROKE
            val r=width*.5f;ink.strokeWidth=r*.045f
            for (i in 1..4) canvas.drawCircle(r,r,r*(.29f+i*.12f),ink)
            ink.style=Paint.Style.FILL;ink.color=0xeaffffff.toInt();canvas.drawCircle(r,r,r*.21f,ink)
            ink.color=Color.WHITE;ink.shader=shader
        }
    }
    private class Mark(ctx:Context,private val name:String,color:Int):View(ctx) {
        private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color=color;strokeWidth=1.85f;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND
        }
        private val path=Path()
        override fun onDraw(c:Canvas) {
            val factor=minOf(width,height)/(if (name=="song" || name=="greeting") 27f else 44f)
            c.translate(width*.5f,height*.5f);c.scale(factor,factor);pen.style=Paint.Style.STROKE;path.rewind()
            when (name) {
                "greeting" -> {
                    pen.strokeWidth=3.4f
                    for (i in -2..2) {
                        val h=when(i) { -2 -> 3f; -1 -> 7f; 0 -> 4.5f; 1 -> 9.5f; else -> 3.5f }
                        c.drawLine(i*5f,-h,i*5f,h,pen)
                    }
                }
                "每日推荐" -> {
                    c.drawRoundRect(-9f,-8f,9f,10f,3f,3f,pen);c.drawLine(-4f,-10f,-4f,-6f,pen);c.drawLine(4f,-10f,4f,-6f,pen)
                    c.drawLine(-9f,-3f,9f,-3f,pen);c.drawLine(-3f,3f,-1f,5f,pen);c.drawLine(-1f,5f,4f,1f,pen)
                }
                "我喜欢" -> {
                    path.moveTo(0f,9f);path.cubicTo(-19f,-3f,-6f,-14f,0f,-6f);path.cubicTo(6f,-14f,19f,-3f,0f,9f)
                    pen.style=Paint.Style.FILL;c.drawPath(path,pen)
                }
                "收藏" -> {
                    path.moveTo(-7f,-9f);path.lineTo(7f,-9f);path.lineTo(7f,10f);path.lineTo(0f,5f);path.lineTo(-7f,10f)
                    path.close();c.drawPath(path,pen)
                }
                "最近播放" -> {
                    c.drawCircle(0f,0f,9f,pen);c.drawLine(0f,-5f,0f,0f,pen);c.drawLine(0f,0f,4f,2f,pen)
                }
                "本地音乐" -> {
                    c.drawLine(0f,-9f,0f,4f,pen);c.drawLine(-5f,-1f,0f,4f,pen);c.drawLine(5f,-1f,0f,4f,pen)
                    c.drawRoundRect(-9f,8f,9f,9f,.5f,.5f,pen)
                }
                else -> {
                    pen.strokeWidth=1.4f;c.drawCircle(0f,0f,10f,pen)
                    path.moveTo(-2.5f,-4f);path.lineTo(4f,0f);path.lineTo(-2.5f,4f);path.close()
                    pen.style=Paint.Style.FILL;c.drawPath(path,pen)
                }
            }
        }
    }
}
