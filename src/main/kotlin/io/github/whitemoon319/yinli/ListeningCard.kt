package io.github.whitemoon319.yinli

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** The artwork placeholder is drawn only until a verified image becomes available. */
private class RecordCover(ctx:Context):ImageView(ctx) {
    private val ink=Paint(Paint.ANTI_ALIAS_FLAG)
    var tint=0xff52d9b0.toInt()
    override fun onDraw(canvas:Canvas) {
        val image=(drawable as? BitmapDrawable)?.bitmap
        if (image!=null && !image.isRecycled) { super.onDraw(canvas);return }
        val r=minOf(width,height)*.5f
        canvas.translate(width*.5f,height*.5f)
        ink.style=Paint.Style.FILL;ink.color=mix(tint,0xff11141e.toInt(),.45f);canvas.drawColor(ink.color)
        ink.color=0xff121621.toInt();canvas.drawCircle(0f,0f,r*.87f,ink)
        ink.style=Paint.Style.STROKE;ink.strokeWidth=r*.022f;ink.color=0x31ffffff
        for (i in 5..8) canvas.drawCircle(0f,0f,r*i*.10f,ink)
        ink.style=Paint.Style.FILL;ink.color=mix(tint,Color.WHITE,.42f);canvas.drawCircle(0f,0f,r*.34f,ink)
        ink.color=0xff19202b.toInt();canvas.drawCircle(0f,0f,r*.075f,ink)
    }
}

/** Part of a QQ header. The expanded rows deliberately share the feed's scrolling and focus order. */
internal class ListeningCard(ctx:Context, private val actions:Actions):LinearLayout(ctx) {
    interface Actions {
        fun open()
        fun playback(playing:Boolean)
        fun toggle()
        fun refresh()
        fun fullQueue()
        fun select(item:Playback.Item)
        fun detached()
    }
    private val cover=RecordCover(ctx).apply {
        scaleType=ImageView.ScaleType.CENTER_CROP
        outlineProvider=rounded(dp(13).toFloat());clipToOutline=true
        importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private fun label(size:Int,weight:Int,opacity:Int)=TextView(context).apply {
        textSize=size.toFloat();includeFontPadding=false;setSingleLine();ellipsize=TextUtils.TruncateAt.END
        gravity=Gravity.CENTER_VERTICAL;setTextColor(alpha(Color.WHITE,opacity))
        typeface=Typeface.create(Typeface.DEFAULT,weight,false)
    }
    private fun View.button(action:()->Unit) {
        isFocusable=true;setOnClickListener { action() }
        background=RippleDrawable(ColorStateList.valueOf(0x2bffffff),null,GradientDrawable().apply {
            cornerRadius=dp(14).toFloat();setColor(Color.WHITE)
        })
    }
    private val title=label(18,660,255)
    private val artist=label(13,450,207)
    private val caption=label(11,580,230).apply { text="当前歌曲";letterSpacing=.08f }
    private val song=LinearLayout(ctx)
    private var playing:Boolean?=null
    private val play=Glyph(ctx,"播放").apply {
        compact=true;visibility=GONE
        button { playing?.let(actions::playback) }
    }
    private val toggle=LinearLayout(ctx)
    private val toggleText=label(12,530,235)
    private val details=LinearLayout(ctx).apply { orientation=VERTICAL;visibility=GONE }
    private var refreshButton:TextView?=null
    private var bound:Bitmap?=null
    private var tint:Int?=null
    val expanded get()=details.visibility==VISIBLE
    init {
        orientation=VERTICAL;setPadding(dp(10),dp(10),dp(8),dp(10))
        val row=LinearLayout(ctx).apply { gravity=Gravity.CENTER_VERTICAL }
        song.gravity=Gravity.CENTER_VERTICAL;song.button(actions::open)
        val info=LinearLayout(ctx).apply { orientation=VERTICAL;setPadding(dp(12),0,dp(6),0) }
        info.addView(caption,-1,-2)
        info.addView(title,LayoutParams(-1,-2).apply { topMargin=dp(3);bottomMargin=dp(3) })
        info.addView(artist,-1,-2)
        song.addView(cover,dp(60),dp(60));song.addView(info,LayoutParams(0,-2,1f))
        row.addView(song,LayoutParams(0,-2,1f))
        row.addView(play,LayoutParams(dp(50),dp(58)).apply { marginEnd=dp(6) })
        row.addView(View(ctx).apply { setBackgroundColor(0x36ffffff) },1,dp(34))
        toggle.orientation=VERTICAL;toggle.gravity=Gravity.CENTER;toggle.minimumHeight=dp(58)
        toggle.button(actions::toggle)
        toggle.addView(Glyph(ctx,"队列").apply {
            isFocusable=false;isClickable=false;importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO
        },dp(27),dp(27))
        toggle.addView(toggleText,-2,-2);row.addView(toggle,dp(58),-2)
        addView(row,-1,-2);addView(details,-1,-2);collapse()
    }
    fun mount(slot:LinearLayout?) {
        if (slot==null) {
            playbackState(null)
            if (bound!=null) { bound=null;cover.setImageDrawable(null) }
        }
        if (parent===slot) return
        (parent as? ViewGroup)?.removeView(this)
        slot?.addView(this,LayoutParams(-1,-2).apply { setMargins(dp(16),dp(5),dp(16),dp(12)) })
    }
    fun playbackState(value:Boolean?) {
        if (value==playing) return
        playing=value
        play.visibility=if (value==null) GONE else VISIBLE
        if (value!=null) play.setStatus(value)
        caption.text=if (value==true) "正在播放" else "当前歌曲"
    }
    fun render(track:Track,color:Int) {
        val name=track.title.ifBlank { "打开播放器" }
        val sub=track.artist.ifBlank { track.album }
        if (title.text.toString()!=name || artist.text.toString()!=sub) {
            title.text=name;artist.text=sub;artist.visibility=if (sub.isEmpty()) GONE else VISIBLE
            song.contentDescription=listOf("打开播放页",name,sub).filter { it.isNotEmpty() }.joinToString("，")
        }
        val image=track.cover?.takeUnless { it.isRecycled }
        if (bound!==image) {
            // setImageBitmap(null) can retain a non-null, empty BitmapDrawable.
            bound=image;cover.setImageDrawable(image?.let { BitmapDrawable(resources,it) })
        }
        if (tint==color) return
        tint=color;cover.tint=color;cover.invalidate()
        val dark=0xff0c1420.toInt()
        caption.setTextColor(mix(color,Color.WHITE,.79f))
        background=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(mix(color,dark,.69f),mix(color,dark,.92f))).apply {
            cornerRadius=dp(20).toFloat();setStroke(maxOf(1,dp(1)/2),0x30ffffff)
        }
    }
    fun collapse() {
        refreshButton=null;details.visibility=GONE;details.removeAllViews()
        toggle.contentDescription="展开附近歌曲";toggleText.text="队列"
    }
    fun loading() {
        if (!expanded) preview(emptyList(),"正在读取附近歌曲…")
        // Keep the previous rows in place so the rest of the feed does not jump twice.
        for (i in 1 until details.childCount-1) {
            val row=details.getChildAt(i)
            if (row.isClickable) { row.isEnabled=false;row.alpha=.55f }
        }
        refreshButton?.apply { isEnabled=false;text="刷新中…" }
    }
    fun preview(items:List<Playback.Item>,message:String="") {
        details.removeAllViews();details.visibility=VISIBLE
        toggle.contentDescription="收起附近歌曲";toggleText.text="收起"
        val divider=View(context).apply { setBackgroundColor(0x30ffffff) }
        details.addView(divider,LayoutParams(-1,1).apply { setMargins(dp(5),dp(11),dp(5),dp(3)) })
        if (message.isNotEmpty()) details.addView(label(13,500,210).apply {
            text=message;setPadding(dp(6),0,dp(6),0)
        },-1,dp(42))
        for (item in items) {
            val line=LinearLayout(context).apply {
                gravity=Gravity.CENTER_VERTICAL;minimumHeight=dp(48);setPadding(dp(6),dp(5),dp(6),dp(5))
                contentDescription="播放第${item.index+1}首，${item.title}，${item.artist}"
                button { if (isEnabled && parent===details) actions.select(item) }
            }
            line.addView(label(12,550,180).apply { text=(item.index+1).toString() },dp(39),-2)
            line.addView(label(15,550,252).apply { text=item.title },LayoutParams(0,-2,1.55f))
            line.addView(label(12,450,185).apply {
                text=item.artist;gravity=Gravity.CENTER_VERTICAL or Gravity.END;setPadding(dp(8),0,dp(6),0)
            },LayoutParams(0,-2,1f))
            details.addView(line,-1,-2)
        }
        val footer=LinearLayout(context)
        fun link(name:String,action:()->Unit)=label(13,550,230).apply {
            text=name;gravity=Gravity.CENTER;minimumHeight=dp(48)
            button { if (isEnabled && footer.parent===details) action() }
            footer.addView(this,LayoutParams(0,-2,1f))
        }
        refreshButton=link("刷新队列",actions::refresh);link("完整队列",actions::fullQueue)
        details.addView(footer,-1,-2)
    }
    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow();actions.detached()
    }
}
