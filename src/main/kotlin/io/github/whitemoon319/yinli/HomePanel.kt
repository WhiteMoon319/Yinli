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
import android.view.MotionEvent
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
    private val primary get()=YinliUi.text(night)
    private val secondary get()=YinliUi.detail(night)
    private val mint get()=YinliUi.accent(night)
    private val side=dp(YinliUi.margin)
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
        val mask=GradientDrawable().apply { setColor(Color.WHITE);cornerRadius=dp(YinliUi.tileRadius).toFloat() }
        foreground=RippleDrawable(ColorStateList.valueOf(alpha(primary,28)),null,mask)
        setOnClickListener { if (this.isInside(this@HomePanel)) action() }
    }
    init {
        isVerticalScrollBarEnabled=false;isSaveEnabled=false;clipToPadding=true
        addView(body,FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT))
    }
    private var loading=false
    private val surface get()=YinliUi.surface(night)
    private val paper get()=YinliUi.page(night)
    // Record the viewport once. The forward pass and both glass lenses reference the
    // same hardware display list. Never ask QQ to draw a second copy of the page.
    class Glass(val paper:Int) {
        val node=RenderNode("Yinli home viewport")
    }
    var glass:Glass?=null
        private set
    private var glassFailed=false
    fun setInsets(bottom:Int,underGlass:Boolean) {
        val extend=underGlass && !glassFailed && bottom>0
        if (extend && glass?.paper!=paper) {
            glass?.node?.discardDisplayList()
            glass=Glass(paper)
        } else if (!extend) dropGlass()
        if (clipToPadding==extend) clipToPadding=!extend
        if (paddingBottom!=bottom) setPadding(0,0,0,bottom)
    }
    private fun dropGlass() {
        glass?.node?.discardDisplayList();glass=null
    }
    override fun dispatchTouchEvent(event:MotionEvent):Boolean {
        // A visible row behind a lens must not receive a new tap through either bar.
        if (event.actionMasked==MotionEvent.ACTION_DOWN && event.y>=height-paddingBottom) return false
        return super.dispatchTouchEvent(event)
    }
    private fun card(fill:Int=surface,top:Int=YinliUi.cardRadius,bottom:Int=YinliUi.cardRadius)=GradientDrawable().apply {
        setColor(fill)
        val a=dp(top).toFloat();val b=dp(bottom).toFloat()
        cornerRadii=floatArrayOf(a,a,a,a,b,b,b,b)
    }
    private fun inset(margin:Int=0)=box().apply { leftMargin=side;rightMargin=side;topMargin=dp(margin) }
    override fun dispatchDraw(canvas:Canvas) {
        val node=glass?.node
        if (node==null || !canvas.isHardwareAccelerated || width<=0 || height<=0) {
            super.dispatchDraw(canvas);return
        }
        node.setPosition(0,0,width,height)
        val recording=try { node.beginRecording() } catch (_:RuntimeException) {
            glassFailed=true;dropGlass();clipToPadding=true
            super.dispatchDraw(canvas);return
        }
        // ScrollView's incoming canvas already includes -scrollY. Store viewport
        // coordinates in the node so the glass can position it using window locations.
        try {
            recording.translate(-scrollX.toFloat(),-scrollY.toFloat())
            super.dispatchDraw(recording)
        } finally { node.endRecording() }
        val save=canvas.save()
        canvas.translate(scrollX.toFloat(),scrollY.toFloat())
        canvas.drawRenderNode(node);canvas.restoreToCount(save)
    }
    // Keep controls and listeners of unchanged sections attached. The flat child layout
    // also lets ScrollView keep its focus and scroll position during a partial change.
    private val lengths=HashMap<String,Int>()
    private var insertAt=0
    private fun append(view:View,params:LinearLayout.LayoutParams) {
        body.addView(view,insertAt++,params)
    }
    @JvmOverloads fun bind(model:HomeSource.Model,dark:Boolean,width:Int,waiting:Boolean=false) {
        val hello=when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..10 -> "早上好"
            in 11..13 -> "中午好"
            in 14..17 -> "下午好"
            else -> "晚上好"
        }
        val font=resources.configuration.fontScale
        if (last==model && loading==waiting && night==dark && span==width && scale==font && hello==greeting) {
            refreshArt();return
        }
        val old=last
        if (old!=null && !loading) pending=position()
        val partial=old!=null && !waiting && !loading && night==dark && span==width && scale==font &&
            hello==greeting && old.order==model.order && old.quick==model.quick
        if (!partial) { body.removeAllViews();covers.clear();lengths.clear();shelf=null }
        last=model;night=dark;span=width;scale=font;greeting=hello;loading=waiting
        val grouped=model.order.firstOrNull()==HomeSource.SHORTCUTS && (waiting || model.quick.isNotEmpty())
        if (!partial) {
            setBackgroundColor(paper)
            body.setPadding(0,dp(10),0,dp(24))
            banner(grouped)
        }
        insertAt=1 // banner
        for (section in model.order) {
            val length=lengths[section] ?: 0
            if (partial && when(section) {
                HomeSource.SONGS -> old.songs==model.songs
                HomeSource.SHELF -> old.shelf==model.shelf && old.shelfTitle==model.shelfTitle
                else -> true
            }) { insertAt+=length;continue }
            if (length>0) body.removeViews(insertAt,length)
            if (section==HomeSource.SHELF) shelf=null
            val start=insertAt
            if (waiting) { placeholder(section,grouped);continue }
            when (section) {
                HomeSource.SHORTCUTS -> if (model.quick.isNotEmpty()) shortcuts(model.quick,grouped)
                HomeSource.SHELF -> if (model.shelf.isNotEmpty()) albums(model.shelfTitle,model.shelf)
                HomeSource.SONGS -> if (model.songs.isNotEmpty()) {
                    heading(HomeSource.SONGS)
                    for ((index,song) in model.songs.withIndex()) songRow(song,index==0,index==model.songs.lastIndex)
                }
            }
            lengths[section]=insertAt-start
        }
        if (partial) { covers.removeAll { !it.isInside(body) };refreshArt() }
    }
    @JvmOverloads fun refreshArt(redraw:Boolean=false) { for (cover in covers) cover.refresh(redraw) }
    fun clear() {
        dropGlass();glassFailed=false;clipToPadding=true
        body.removeAllViews();covers.clear();lengths.clear();shelf=null;last=null;pending=null
        scrollTo(0,0)
    }
    private fun banner(grouped:Boolean) {
        val hero=FrameLayout(context)
        val scene=object:View(context) {
            private var art:HomePanelArt?=null
            private val clip=Path()
            override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
                if (w<=0 || h<=0) return
                art=HomePanelArt(w,h,27,true,night)
                val r=dp(YinliUi.cardRadius).toFloat();val b=if (grouped) 0f else r
                clip.rewind();clip.addRoundRect(RectF(0f,0f,w.toFloat(),h.toFloat()),floatArrayOf(r,r,r,r,b,b,b,b),Path.Direction.CW)
            }
            override fun onDraw(c:Canvas) { val save=c.save();c.clipPath(clip);art?.draw(c);c.restoreToCount(save) }
        }
        hero.addView(scene,FrameLayout.LayoutParams(MATCH_PARENT,MATCH_PARENT))
        val info=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_VERTICAL
            setPadding(dp(18),dp(12),0,dp(12));minimumHeight=dp(82)
        }
        val title=row()
        title.addView(text(greeting,24,YinliUi.bannerTitle(night),720).apply {
            isAccessibilityHeading=true
        },box(WRAP_CONTENT))
        title.addView(Mark(context,"greeting",mint),box(dp(19),dp(19)).apply { leftMargin=dp(9) })
        info.addView(title,box())
        info.addView(text("完整推荐  ›",13,YinliUi.bannerDetail(night),540),box().apply { topMargin=dp(5) })
        hero.addView(info,FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT))
        hero.button("完整推荐",original)
        body.addView(hero,inset())
    }
    private fun heading(name:String)=text(name,19,primary,700).apply {
        isAccessibilityHeading=true
        append(this,inset(18).apply { bottomMargin=dp(10) })
    }
    private fun shortcuts(items:List<HomeSource.Entry>,grouped:Boolean) {
        val available=span-side*2-dp(8)
        val needed=maxOf(dp(56),text("每日推荐",13,primary,540).paint.measureText("每日推荐").toInt()+dp(6))
        val count=(available/needed).coerceAtLeast(1)
        val lines=(items.size+count-1)/count
        val columns=(items.size+lines-1)/lines
        val grid=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL;setPadding(dp(4),dp(4),dp(4),dp(4))
            background=card(top=if (grouped) 0 else YinliUi.cardRadius)
        }
        for (line in items.chunked(columns)) {
            val strip=row()
            for (item in line) {
                val color=when (item.title) {
                    "我喜欢","收藏" -> if (night) 0xffff92aa.toInt() else 0xffdb4d70.toInt()
                    "最近播放" -> if (night) 0xff9fbaff.toInt() else 0xff5473d8.toInt()
                    "本地音乐" -> if (night) 0xffffbf75.toInt() else 0xffcf7b24.toInt()
                    else -> if (night) mint else 0xff009b78.toInt()
                }
                val tile=LinearLayout(context).apply {
                    orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_HORIZONTAL
                    setPadding(0,dp(6),0,dp(7));button(item.title) { select(item) }
                }
                tile.addView(Mark(context,item.title,color),box(dp(32),dp(32)))
                tile.addView(text(item.title,13,primary,540),box(WRAP_CONTENT).apply { topMargin=dp(3) })
                strip.addView(tile,box(0).apply { weight=1f })
            }
            grid.addView(strip,box())
        }
        append(grid,inset(if (grouped) 0 else 16))
    }
    private fun cover(entry:HomeSource.Entry,corner:Int)=Cover(context,entry,corner).also { covers.add(it);it.refresh() }
    private fun albumSize()=((span-side)*.36f).toInt().coerceIn(dp(108),dp(162))
    private fun albums(label:String,entries:List<HomeSource.Entry>) {
        val title=heading(label)
        if (entries.size==1) {
            val item=entries.first()
            val tile=row().apply {
                background=card();setPadding(dp(9),dp(9),dp(14),dp(9));button(item.title) { select(item) }
                addView(cover(item,14),box(dp(74),dp(74)))
                addView(text(item.title,16,primary,600).apply { maxLines=2 },box(0).apply { leftMargin=dp(13);weight=1f })
                addView(text("›",22,secondary),box(WRAP_CONTENT).apply { leftMargin=dp(10) })
            }
            append(tile,inset());return
        }
        val scroll=HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled=false;isSaveEnabled=false }
        val strip=row().apply { gravity=Gravity.TOP;setPadding(side,0,side,0) }
        val gap=dp(12)
        val size=if (entries.size==2) ((span-2*side-gap)/2).coerceAtMost(dp(192)) else albumSize()
        for ((i,item) in entries.withIndex()) {
            val tile=FrameLayout(context).apply {
                button(item.title) { select(item) }
                addView(cover(item,17),FrameLayout.LayoutParams(size,size))
                // Keep lettering clear of bright art. At large font scales give it its own line below.
                val caption=text(item.title,14,Color.WHITE,630).apply { maxLines=2 }
                val pad=dp(11)
                if (caption.lineHeight*2+dp(16)<=size/2) {
                    val shadow=card(0,0,17).apply {
                        orientation=GradientDrawable.Orientation.TOP_BOTTOM
                        colors=intArrayOf(0x00071522,0x9e071522.toInt(),0xc4071522.toInt(),0xe6071522.toInt())
                    }
                    val shade=View(context).also { it.background=shadow }
                    addView(shade,FrameLayout.LayoutParams(size,size/2,Gravity.BOTTOM))
                    caption.setPadding(pad,0,pad,dp(10));caption.setShadowLayer(dp(3).toFloat(),0f,1f,0xcc071522.toInt())
                    addView(caption,FrameLayout.LayoutParams(size,WRAP_CONTENT,Gravity.BOTTOM))
                } else {
                    caption.setTextColor(primary);addView(caption,FrameLayout.LayoutParams(size,WRAP_CONTENT).apply { topMargin=size+dp(7) })
                }
            }
            strip.addView(tile,box(size).apply { if (i>0) leftMargin=gap })
        }
        scroll.addView(strip,FrameLayout.LayoutParams(WRAP_CONTENT,WRAP_CONTENT))
        shelf=scroll;append(scroll,box())
        val range=size*entries.size+gap*(entries.size-1)+side*2-span
        if (range>0) {
            val rail=dp(34);val thumb=(rail.toFloat()*span/(range+span)).toInt().coerceIn(dp(8),rail)
            val indicator=object:Drawable() {
                val ink=Paint(Paint.ANTI_ALIAS_FLAG)
                override fun draw(canvas:Canvas) {
                    val y=bounds.exactCenterY();val r=dp(3)*.5f
                    val x=bounds.left+(rail-thumb)*(scroll.scrollX.toFloat()/range).coerceIn(0f,1f)
                    ink.color=alpha(secondary,48);canvas.drawRoundRect(bounds.left.toFloat(),y-r,bounds.right.toFloat(),y+r,r,r,ink)
                    ink.color=mint;canvas.drawRoundRect(x,y-r,x+thumb,y+r,r,r,ink)
                }
                override fun setAlpha(value:Int) {}
                override fun setColorFilter(filter:ColorFilter?) {}
                @Deprecated("Deprecated by Android") override fun getOpacity()=PixelFormat.TRANSLUCENT
            }
            indicator.setBounds(0,0,rail,dp(6));title.setCompoundDrawables(null,null,indicator,null)
            scroll.setOnScrollChangeListener { _,_,_,_,_ -> title.invalidate() }
        }
    }
    private fun songRow(song:HomeSource.Entry,first:Boolean,last:Boolean) {
        val line=row().apply {
            background=card(top=if (first) YinliUi.cardRadius else 0,bottom=if (last) YinliUi.cardRadius else 0)
            setPadding(dp(11),dp(if (first) 11 else 7),dp(14),dp(if (last) 11 else 7))
            button("${song.title}，${song.detail}") { select(song) }
        }
        line.addView(cover(song,11),box(dp(48),dp(48)))
        val info=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL
            addView(text(song.title,16,primary,590),box())
            addView(text(song.detail,13,secondary),box().apply { topMargin=dp(4) })
        }
        line.addView(info,box(0).apply { weight=1f;leftMargin=dp(13);rightMargin=dp(12) })
        line.addView(Mark(context,"song",mint).apply { background=card(alpha(mint,if (night) 32 else 20),16,16) },box(dp(31),dp(31)))
        append(line,inset())
    }

    // No fake titles, cover requests or clickable rows before the adapter has real content.
    private fun placeholder(section:String,grouped:Boolean) {
        val fill=mix(surface,secondary,if (night) .16f else .105f)
        fun block(r:Int)=View(context).apply { background=card(fill,r,r) }
        if (section==HomeSource.SHORTCUTS) {
            val strip=row().apply { background=card(top=if (grouped) 0 else YinliUi.cardRadius) }
            repeat(4) { strip.addView(FrameLayout(context).apply {
                addView(block(14),FrameLayout.LayoutParams(dp(30),dp(30),Gravity.CENTER))
            },box(0,dp(73)).apply { weight=1f }) }
            body.addView(strip,inset(if (grouped) 0 else 16));return
        }
        body.addView(block(7),inset(23).apply { width=dp(87);height=dp(14);bottomMargin=dp(14) })
        if (section==HomeSource.SHELF) {
            val strip=row();val size=albumSize()
            repeat(3) { strip.addView(block(17),box(size,size).apply { rightMargin=dp(12) }) }
            body.addView(strip,box(WRAP_CONTENT).apply { leftMargin=side })
        } else repeat(3) { i ->
            val strip=row().apply { setPadding(dp(11),dp(7),0,dp(7)) }
            strip.addView(block(11),box(dp(48),dp(48)))
            strip.addView(block(6),box(dp(116-i*18),dp(12)).apply { leftMargin=dp(13) })
            body.addView(strip,inset())
        }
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
        private val radius=dp(corner).toFloat()
        private val photo=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val transform=Matrix()
        private var bitmap:Bitmap?=null
        private var generation=0
        private val seed=entry.title.hashCode()
        private var fallback:HomePanelArt?=null
        private val crop=Path()
        private var artwork:Drawable?=null
        fun refresh(redraw:Boolean=false) {
            val drawable=image(source?.drawable)
            val next=(drawable as? BitmapDrawable)?.bitmap?.takeUnless { it.isRecycled }
            val picture=drawable?.takeUnless { it is BitmapDrawable || it.bounds.isEmpty }
            val version=next?.generationId ?: 0
            if (bitmap!==next || artwork!==picture || generation!=version) {
                generation=version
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
            fallback=null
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
            if (width<=0 || height<=0) return
            val scene=fallback ?: HomePanelArt(width,height,seed,false,false).also { fallback=it }
            val save=canvas.save();canvas.clipPath(crop);scene.draw(canvas);canvas.restoreToCount(save)
        }
    }
    private class Mark(ctx:Context,private val name:String,color:Int):View(ctx) {
        private val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color=color;strokeWidth=1.85f;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND
        }
        private val path=Path()
        override fun onDraw(c:Canvas) {
            val factor=minOf(width,height)/(if (name=="song" || name=="greeting") 24f else 26f)
            c.translate(width*.5f,height*.5f);c.scale(factor,factor);pen.style=Paint.Style.STROKE;path.rewind()
            val tint=pen.color
            when (name) {
                "greeting" -> {
                    pen.strokeWidth=3f
                    for (i in -2..2) {
                        val h=when(i) { -2 -> 3f; -1 -> 7f; 0 -> 4.5f; 1 -> 9.5f; else -> 3.5f }
                        c.drawLine(i*5f,-h,i*5f,h,pen)
                    }
                }
                "每日推荐" -> {
                    pen.style=Paint.Style.FILL;pen.color=alpha(tint,42)
                    c.drawRoundRect(-9f,-8f,9f,10f,4f,4f,pen)
                    pen.color=tint;pen.style=Paint.Style.STROKE
                    c.drawRoundRect(-9f,-8f,9f,10f,4f,4f,pen)
                    c.drawLine(-4f,-10f,-4f,-6f,pen);c.drawLine(4f,-10f,4f,-6f,pen)
                    c.drawLine(-9f,-3f,9f,-3f,pen);c.drawLine(-3f,3f,-1f,5f,pen);c.drawLine(-1f,5f,4f,1f,pen)
                }
                "我喜欢" -> {
                    path.moveTo(0f,9f);path.cubicTo(-19f,-3f,-6f,-14f,0f,-6f);path.cubicTo(6f,-14f,19f,-3f,0f,9f)
                    pen.style=Paint.Style.FILL;c.drawPath(path,pen)
                }
                "收藏" -> {
                    path.moveTo(-7f,9f);path.lineTo(-7f,-6f);path.quadTo(-7f,-9f,-4f,-9f)
                    path.lineTo(4f,-9f);path.quadTo(7f,-9f,7f,-6f);path.lineTo(7f,9f)
                    path.lineTo(0f,5f);path.close()
                    pen.color=alpha(tint,48);pen.style=Paint.Style.FILL;c.drawPath(path,pen)
                    pen.color=tint;pen.style=Paint.Style.STROKE;c.drawPath(path,pen);c.drawLine(-2f,-4f,2f,-4f,pen)
                }
                "最近播放" -> {
                    pen.color=alpha(tint,38);pen.style=Paint.Style.FILL;c.drawCircle(0f,0f,9f,pen)
                    pen.color=tint;pen.style=Paint.Style.STROKE
                    c.drawCircle(0f,0f,9f,pen);c.drawLine(0f,-5f,0f,0f,pen);c.drawLine(0f,0f,4f,2f,pen)
                }
                "本地音乐" -> {
                    c.drawLine(0f,-9f,0f,4f,pen);c.drawLine(-5f,-1f,0f,4f,pen);c.drawLine(5f,-1f,0f,4f,pen)
                    path.moveTo(-9f,4f);path.lineTo(-9f,6f);path.quadTo(-9f,9f,-6f,9f)
                    path.lineTo(6f,9f);path.quadTo(9f,9f,9f,6f);path.lineTo(9f,4f)
                    c.drawPath(path,pen)
                }
                else -> {
                    path.moveTo(-3f,-3.8f);path.quadTo(-3f,-5.1f,-1.7f,-4.4f)
                    path.lineTo(4.3f,-.8f);path.quadTo(5.5f,0f,4.3f,.8f);path.lineTo(-1.7f,4.4f)
                    path.quadTo(-3f,5.2f,-3f,3.8f);path.close()
                    pen.style=Paint.Style.FILL;c.drawPath(path,pen)
                }
            }
        }
    }
}
