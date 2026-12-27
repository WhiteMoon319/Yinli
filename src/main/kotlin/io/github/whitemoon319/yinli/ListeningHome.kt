package io.github.whitemoon319.yinli

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.*
import java.util.concurrent.Executors

/** Optional host landing page. All routes belong to the current QQ navigation instance. */
internal class ListeningHome(private val act: Activity, private val close:()->Unit, private val open:()->Unit,
                             private val originalQueue:()->Unit, routes:List<Pair<String,View>>) : LinearLayout(act) {
    private val remote=Playback(act.classLoader)
    private val transport=HostTransport(act) { if (it && resumed) Yinli.requestCurrent() }
    private val worker=Executors.newSingleThreadExecutor { Thread(it,"YinliQueue").apply { isDaemon=true } }
    private val cover=ImageView(act).apply {
        scaleType=ImageView.ScaleType.CENTER_CROP;outlineProvider=rounded(dp(17).toFloat());clipToOutline=true
        setBackgroundColor(0x18ffffff);contentDescription="打开播放页"
    }
    private val name=label("",23,true)
    private val subtitle=label("",15)
    private val queue=LinearLayout(act).apply { orientation=VERTICAL }
    @Volatile private var resumed=false
    @Volatile private var session=0
    private var loading=0
    private var pending=false
    private var sheet:PlayerSheet?=null
    private var requested:String?=null
    private fun label(s:String,size:Int,bold:Boolean=false) = TextView(context).apply {
        text=s;textSize=size.toFloat();includeFontPadding=false;setSingleLine();ellipsize=TextUtils.TruncateAt.END
        gravity=Gravity.CENTER_VERTICAL;setTextColor(if (bold) Color.WHITE else 0xcaffffff.toInt())
        typeface=Typeface.create(Typeface.DEFAULT,if (bold) 650 else 440,false)
    }
    private fun tile(radius:Int,fill:Int=0x16ffffff)=GradientDrawable().apply {
        setColor(fill);cornerRadius=dp(radius).toFloat();setStroke(1,0x1fffffff)
    }
    init {
        orientation=VERTICAL;isClickable=true
        setOnApplyWindowInsetsListener { _,insets ->
            val i=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            setPadding(dp(20)+i.left,i.top+dp(8),dp(20)+i.right,i.bottom+dp(16));insets
        }
        val head=LinearLayout(act).apply { gravity=Gravity.CENTER_VERTICAL }
        head.addView(label("听歌",30,true),LayoutParams(0,-1,1f))
        head.addView(label("原首页  ›",15).apply { setOnClickListener { close() };gravity=Gravity.CENTER },dp(90),-1)
        addView(head,-1,dp(68))
        val inner=LinearLayout(act).apply { orientation=VERTICAL }
        val hero=LinearLayout(act).apply {
            background=tile(25);setPadding(dp(14),dp(16),dp(12),dp(16));gravity=Gravity.CENTER_VERTICAL
            setOnClickListener { open() }
        }
        hero.addView(cover,dp(104),dp(104))
        val info=LinearLayout(act).apply { orientation=VERTICAL;setPadding(dp(16),0,0,0) }
        info.addView(label("正在播放    ›",12),-1,dp(28))
        info.addView(name,-1,dp(39));info.addView(subtitle,-1,dp(32))
        hero.addView(info,LayoutParams(0,-2,1f));inner.addView(hero,-1,-2)
        val heading=LinearLayout(act).apply { gravity=Gravity.CENTER_VERTICAL }
        heading.addView(label("播放队列",19,true),LayoutParams(0,-1,1f))
        heading.addView(label("刷新",14).apply {
            gravity=Gravity.CENTER;setOnClickListener { requested=null;refresh() }
        },dp(58),-1)
        heading.addView(label("完整队列  ›",14).apply {
            gravity=Gravity.CENTER;setOnClickListener { originalQueue() }
        },dp(90),-1)
        inner.addView(heading,-1,dp(62));inner.addView(queue,-1,-2)
        addView(ScrollView(act).apply { isVerticalScrollBarEnabled=false;addView(inner,-1,-2) },LayoutParams(-1,0,1f))
        val nav=LinearLayout(act).apply { gravity=Gravity.CENTER;background=tile(28) }
        routes.forEach { (title,button) ->
            nav.addView(label(title,15,true).apply {
                gravity=Gravity.CENTER
                val routeKey=button.tag
                setOnClickListener {
                    close()
                    runCatching {
                        if (button.tag==routeKey && button.isAttachedToWindow && button.isEnabled && button.isShown &&
                            button.isClickable && button.rootView===act.window.decorView) button.performClick()
                    }.onFailure { GlassLog.w("native route unavailable") }
                }
            },LayoutParams(0,dp(56),1f))
        }
        addView(nav,LayoutParams(-1,-2).apply { topMargin=dp(12) })
    }
    fun refresh() {
        if (!resumed) return
        val song=Yinli.track
        name.text=song.title.ifBlank { "进入播放器" };subtitle.text=song.artist
        cover.setImageBitmap(song.cover?.takeUnless { it.isRecycled })
        val color=Yinli.config.glassColor() ?: if (Yinli.enabled("dynamic")) song.accent else 0xff284448.toInt()
        background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(mix(color,0xff0e131d.toInt(),.62f),0xff0c111a.toInt()))
        if (requested==song.key) return
        requested=song.key;queue.removeAllViews()
        val ticket=++loading
        val epoch=session
        worker.execute {
            if (!resumed || epoch!=session) return@execute
            transport.discover(android.os.SystemClock.uptimeMillis())
            runCatching { transport.supplyCover(song) }
            val list=remote.queue(song.key)
            post {
                if (!resumed || epoch!=session || ticket!=loading || song.key!=Yinli.track.key) return@post
                queue.removeAllViews()
                if (list.isEmpty()) queue.addView(label("暂无队列，返回原首页选歌",15).apply { setOnClickListener { close() } },-1,dp(50))
                list.forEach { item ->
                    val current=item.offset==0
                    queue.addView(label(item.label,16,current).apply {
                        setPadding(dp(12),0,dp(12),0)
                        if (current) { background=tile(15);setOnClickListener { open() } }
                        else setOnClickListener { select(song,item) }
                    },-1,dp(49))
                }
            }
        }
    }
    private fun select(song:Track, item:Playback.Item) {
        if (!resumed || pending || worker.isShutdown || Yinli.track.key!=song.key) return
        val epoch=session
        pending=true
        worker.execute {
            if (!resumed || epoch!=session) return@execute
            transport.discover(android.os.SystemClock.uptimeMillis())
            val result=remote.select(transport,song,item)
            post {
                if (!resumed || epoch!=session) return@post
                pending=false
                if (song.key!=Yinli.track.key) return@post
                when(result) {
                    HostTransport.Result.SENT -> {
                        pending=true
                        postDelayed({
                            if (epoch==session && resumed) { pending=false;Yinli.requestCurrent() }
                        },650)
                    }
                    HostTransport.Result.UNAVAILABLE -> {
                        sheet?.dismiss()
                        sheet=PlayerSheet(act,"QQ 音乐未提供这首歌的直达入口",listOf("打开完整队列")) {
                            if (resumed && session==epoch) originalQueue()
                        }.also { if (!act.isFinishing && !act.isDestroyed) it.show() }
                    }
                    HostTransport.Result.STALE -> {
                        Toast.makeText(context,"队列已变化，正在刷新",Toast.LENGTH_SHORT).show()
                        Yinli.requestCurrent();requested=null;refresh()
                    }
                    else -> Toast.makeText(context,"未收到播放服务确认",Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    fun resumeHome() { transport.start();resumed=true;requested=null;refresh();requestApplyInsets() }
    fun pauseHome() { resumed=false;session++;pending=false;sheet?.dismiss();sheet=null;transport.stop() }
    override fun onDetachedFromWindow() { pauseHome();worker.shutdownNow();super.onDetachedFromWindow() }
}
