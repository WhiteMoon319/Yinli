package io.github.whitemoon319.yinli

import android.app.Activity
import android.content.*
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.*
import android.widget.*
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Mounted inside NewPlayerActivity only when the regular music player is present. */
internal class PlayerPanel(private val act:Activity, private val nativePage:()->Unit) : FrameLayout(act) {
    private val options = Yinli.config
    private val host = act.window.decorView
    private val remote = Playback(act.classLoader)
    // 控件位置完全由运行时结构发现决定（类型 + 屏幕几何），不依赖混淆资源 ID。
    // 页面根是宿主自己的 TouchEventAwareFrameLayout，和我们的 PlayerPanel 是兄弟节点。
    private val pageRoot:View? by lazy { host.playerPageRoot() }
    private val nativeControls:PlayerControls? by lazy { (pageRoot ?: host).playerControls() }
    private fun control(name:String):View? = nativeControls?.named(name) ?: when(name) {
        "收藏" -> (pageRoot ?: host).playerFavoriteButton()
        "更多" -> (pageRoot ?: host).playerMoreButton()
        else -> null
    }
    private val nativeSeek:SeekBar? by lazy { (pageRoot ?: host).playerSeekBar() }
    private val backdrop = ImageView(act).apply { scaleType=ImageView.ScaleType.CENTER_CROP; setRenderEffect(RenderEffect.createBlurEffect(dp(48).toFloat(),dp(48).toFloat(),Shader.TileMode.CLAMP)) }
    private val wash = View(act)
    private val body = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL; gravity=Gravity.CENTER_HORIZONTAL }
    private val header = LinearLayout(act).apply { gravity=Gravity.CENTER_VERTICAL }
    private val stage = FrameLayout(act).apply { clipChildren=false;clipToPadding=false }
    private val details=LinearLayout(act).apply { gravity=Gravity.CENTER_VERTICAL;setPadding(dp(10),0,dp(3),0) }
    private val mini = LinearLayout(act).apply { gravity=Gravity.CENTER_VERTICAL;visibility=GONE }
    private val miniCover=ImageView(act).apply { scaleType=ImageView.ScaleType.CENTER_CROP;outlineProvider=rounded(dp(11).toFloat());clipToOutline=true;contentDescription="返回封面" }
    private val miniTitle=label("",16,255,true)
    private val miniArtist=label("",13,175)
    private val miniLike=Glyph(act,"收藏")
    private val selectedActions=options.order("actions",actionNames.joinToString(",")).filter { it in actionNames }.ifEmpty { actionNames }
    private var likedNow:Boolean?=null
    private var readLikeAt=0L
    private var startX=0f
    private var startY=0f
    private var canPage=false
    private var paging=false
    private var held=false
    private var holdStart=0L
    private val holdSeek=Runnable {
        if (canPage && !paging && !lyrics && options.enabled("seek") && duration>0) {
            held=true;holdStart=current;artwork.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);tip.text=clock(current)
        }
    }
    private val artwork = ImageView(act).apply {
        scaleType=ImageView.ScaleType.CENTER_CROP; elevation=dp(12).toFloat(); outlineProvider=rounded(dp(21).toFloat()); clipToOutline=true
        setBackgroundColor(0x26ffffff); contentDescription="封面，轻点查看歌词"; isClickable=true
    }
    private val info = LinearLayout(act).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL;setPadding(0,0,dp(4),0) }
    private val title = label("",24,255,true)
    private val artist = label("",16,184)
    private val hint = label("",12,165)
    private val leading = label("00:00",12,185)
    private val trailing = label("00:00",12,185)
    private val tip = label("",12,194,true)
    private val card = LinearLayout(act).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(13),dp(10),dp(13),dp(10)) }
    private val row = LinearLayout(act).apply { gravity=Gravity.CENTER }
    private val seek = SeekBar(act).apply { max=10000; splitTrack=false; setPadding(dp(8),0,dp(8),0); thumbTintList=ColorStateList.valueOf(Color.WHITE); progressBackgroundTintList=ColorStateList.valueOf(0x48ffffff) }
    private var sheet:PlayerSheet?=null
    private val nativeMode:View? by lazy { control("循环") }
    private val modeButton=Glyph(act,"循环")
    private var currentMode:PlaybackMode?=null
    private var modeCheck=0L
    private var modePending=false
    private val playingButton = Glyph(act,"播放")
    private val favorite = Glyph(act,"收藏")
    private val mode = label("正在播放",14,212,true).apply { gravity=Gravity.CENTER; letterSpacing=.06f }
    private val words = LyricsCanvas(act,::jump,::actions)
    private val lyricPane = FoliaPane(act,words,options).apply { visibility=GONE }
    private var song = Track()
    private var duration = 0L
    private var current = 0L
    private var moving = false
    private var thumbDown = false
    private var preview: Long? = null
    private var lyrics = false
    private var active=false
    private var first = true
    private var lastPos = -1L
    private var lastTick = 0L
    private var readAt = 0L
    private var playing = false
    private var rate = 1f
    private var correction=0f
    private var lastClock=0L
    private var samples=0
    private var waitSeek = 0L
    private var previousSecond = -1L
    private val worker = Executors.newSingleThreadExecutor { Thread(it,"YinliClock").apply { isDaemon = true } }
    private var inFlight=false
    private var oldAccessibility:Int? = null
    private val nativeRoot:View? by lazy { pageRoot ?: host.visibleNodes().firstOrNull { it.javaClass.name.contains("TouchEventAwareFrameLayout") } }
    private fun label(s:String, size:Int, a:Int, heavy:Boolean=false) = TextView(act).apply {
        text = s; textSize = size.toFloat(); setTextColor(alpha(Color.WHITE,a)); setSingleLine(true); ellipsize=TextUtils.TruncateAt.END
        typeface = Typeface.create(Typeface.DEFAULT, if (heavy) 650 else 450,false); includeFontPadding=false
    }
    private fun LinearLayout.item(v:View, w:Int, h:Int, weight:Float=0f) = addView(v,LinearLayout.LayoutParams(w,h,weight))
    private fun glass(radius:Int, fill:Int, edge:Int):GradientDrawable = GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(fill,alpha(fill,(Color.alpha(fill)*.55f).toInt()))).apply {
        cornerRadius=dp(radius).toFloat(); setStroke(maxOf(1,dp(1)/2),edge)
    }
    private fun toast(text:String) = Toast.makeText(act,text,Toast.LENGTH_SHORT).show()
    private fun action(block:()->Unit) { runCatching(block).onFailure { GlassLog.w("player action $it"); toast("当前版本暂不支持该操作") } }
    init {
        isClickable=true; setBackgroundColor(0xff0f141a.toInt())
        addView(backdrop,-1,-1); addView(wash,-1,-1); addView(body,-1,-1)
        body.item(header,-1,dp(62))
        header.item(Glyph(act,"收起").apply { setOnClickListener { if (lyrics) displayLyrics(false) else if ((pageRoot ?: host).playerCollapseButton()?.performClick() != true) act.finish() } },dp(43),dp(46))
        header.item(mode,0,-1,1f)
        header.item(mini,0,-1,1f)
        mini.item(miniCover,dp(43),dp(43))
        val caption=LinearLayout(act).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(12),0,dp(4),0) }
        caption.item(miniTitle,-1,-2);caption.item(miniArtist,-1,-2);mini.item(caption,0,-1,1f)
        miniCover.setOnClickListener { displayLyrics(false) }
        caption.setOnLongClickListener { action { editSong() };true }
        if ("收藏" in selectedActions) { mini.item(miniLike,dp(41),dp(46)); miniLike.setOnClickListener { invoke("收藏") } }
        header.item(Glyph(act,"更多").apply {
            contentDescription="播放选项"
            setOnClickListener {
                val names=buildList {
                    if (lyrics) {
                        add("歌词样式 · ${words.style.title}")
                        if (song.lines.isNotEmpty()) add(if (words.reading) "回到当前歌词" else "浏览全部歌词")
                    }
                    if ("更多" in selectedActions) add("更多操作")
                    add("切回原生播放页")
                }
                menu(song.title.ifBlank { "播放选项" },names) { i ->
                    when(names[i]) {
                        "浏览全部歌词", "回到当前歌词" -> words.toggleReading()
                        "更多操作" -> invoke("更多")
                        "切回原生播放页" -> nativePage()
                        else -> menu("本次播放页的歌词样式",LyricStyle.entries.map {
                            (if (it==words.style) "✓  " else "")+it.title+"   ·   "+it.detail
                        }) { words.switchStyle(LyricStyle.entries[it]) }
                    }
                }
            }
        },dp(43),dp(46))
        body.item(stage,-1,0,1f)
        stage.addView(label("♫",72,120,true).apply { gravity=Gravity.CENTER },-1,-1)
        stage.addView(artwork,LayoutParams(0,0,Gravity.CENTER))
        stage.addView(lyricPane,-1,-1)
        stage.addOnLayoutChangeListener { v,_,_,_,_,_,_,_,_ ->
            val side = (minOf(v.width-dp(26),v.height-dp(34))).coerceAtLeast(0)
            if (side != artwork.layoutParams.width) artwork.layoutParams = LayoutParams(side,side,Gravity.CENTER)
        }
        body.item(details,-1,dp(103)); details.item(info,0,-1,1f)
        info.item(title,-1,-2);artist.setPadding(0,dp(6),0,0);info.item(artist,-1,-2)
        hint.setPadding(0,dp(6),0,0);info.item(hint,-1,-2)
        info.setOnLongClickListener { action { editSong() };true }
        if ("收藏" in selectedActions) { details.item(favorite,dp(51),dp(56));favorite.setOnClickListener { invoke("收藏") } }
        body.item(card,-1,-2); card.background=glass(32,0x2effffff,0x46ffffff)
        card.item(seek,-1,dp(32))
        val times = LinearLayout(act).apply { setPadding(dp(8),0,dp(8),0); gravity=Gravity.CENTER_VERTICAL }
        times.item(leading,dp(62),-2); times.item(tip,0,-1,1f); tip.gravity=Gravity.CENTER
        trailing.gravity=Gravity.END; times.item(trailing,dp(62),-2); card.item(times,-1,dp(19))
        card.item(row,-1,dp(78))
        val actions=selectedActions.filterNot { it=="收藏" || it=="更多" }.ifEmpty { listOf("上一首","播放","下一首") }
        for (name in actions) {
            val btn = when(name) { "播放" -> playingButton; "循环" -> modeButton; else -> Glyph(act,name) }
            row.item(btn,0,-1,if (name=="播放") 1.35f else 1f)
            btn.setOnClickListener { invoke(name) }
            if (name == "循环") {
                tip.setOnClickListener { invoke("循环") }
                val setCount = OnLongClickListener { showRepeatSettings(); true }
                btn.setOnLongClickListener(setCount)
                tip.setOnLongClickListener(setCount)
            }
            if (name == "播放" && options.enabled("timer")) btn.setOnLongClickListener { timer(); true }
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(v:SeekBar) { thumbDown=true }
            override fun onProgressChanged(v:SeekBar,value:Int,fromUser:Boolean) { if (fromUser) { preview = value * duration / v.max; tip.text=clock(preview ?: 0) } }
            override fun onStopTrackingTouch(v:SeekBar) { thumbDown=false; preview?.let(::jump); clearPreview() }
        })
        artwork.setOnClickListener { displayLyrics(true) }
        val gestures = GestureDetector(act,object:GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e:MotionEvent)=true
            override fun onSingleTapUp(e:MotionEvent):Boolean { if (!options.enabled("doubleLike") && !held) artwork.performClick(); return true }
            override fun onSingleTapConfirmed(e:MotionEvent):Boolean { if (options.enabled("doubleLike") && !held && !lyrics) artwork.performClick(); return true }
            override fun onDoubleTap(e:MotionEvent):Boolean {
                if (options.enabled("doubleLike")) {
                    val key=song.key
                    worker.execute {
                        val value=Yinli.wasLiked(key)
                        post { if (active && song.key==key) when(value) {
                            true -> { updateLike(true); toast("已收藏") }
                            false -> invoke("收藏")
                            null -> toast("无法确认收藏状态，请使用收藏按钮")
                        } }
                    }
                }
                return true
            }
        })
        artwork.setOnTouchListener { _,e -> gestures.onTouchEvent(e);true }
        setOnApplyWindowInsetsListener { _,insets ->
            val pad=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            body.setPadding(dp(19)+pad.left,pad.top+dp(2),dp(19)+pad.right,pad.bottom+dp(23)); insets
        }
        body.setPadding(dp(19),dp(42),dp(19),dp(38)); refresh()
    }
    override fun dispatchTouchEvent(e:MotionEvent):Boolean {
        val action=e.actionMasked
        if (action==MotionEvent.ACTION_DOWN) {
            startX=e.x;startY=e.y;held=false;moving=false;paging=false
            val y=e.y-body.top-stage.top
            canPage=y>=0 && y<stage.height
            if (canPage && !lyrics && y>=artwork.top && y<artwork.bottom && options.enabled("seek")) postDelayed(holdSeek,380)
        }
        if (canPage) {
            val dx=e.x-startX; val dy=e.y-startY
            if (action==MotionEvent.ACTION_MOVE) {
                if (!held && (abs(dx)>dp(9)||abs(dy)>dp(9))) removeCallbacks(holdSeek)
                if (!held && !paging && abs(dy)>dp(14) && abs(dy)>abs(dx)) canPage=false
                val enter=if (lyrics) dx else -dx
                if (!paging && (held || (enter>dp(15) && abs(dx)>abs(dy)*1.35f))) {
                    val cancel=MotionEvent.obtain(e);cancel.action=MotionEvent.ACTION_CANCEL
                    try { super.dispatchTouchEvent(cancel) } finally { cancel.recycle() }
                    paging=true
                }
                if (paging) {
                    if (held) {
                        moving=true
                        val value=(holdStart + dx * minOf(duration,120000L)/width.coerceAtLeast(1)).toLong().coerceIn(0,duration)
                        preview=value;tip.text=clock(value);seek.progress=(value*seek.max/duration.coerceAtLeast(1L)).toInt()
                    } else {
                        stage.translationX=dx*.32f; stage.alpha=(1f-abs(dx)/width*.8f).coerceAtLeast(.46f)
                    }
                    return true
                }
            }
            if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
                canPage=false;removeCallbacks(holdSeek)
                if (paging || held) {
                    if (held) {
                        if (action==MotionEvent.ACTION_UP && moving) preview?.let(::jump)
                        clearPreview(); moving=false
                        if (!paging) {
                            val cancel=MotionEvent.obtain(e);cancel.action=MotionEvent.ACTION_CANCEL
                            try { super.dispatchTouchEvent(cancel) } finally { cancel.recycle() }
                        }
                    } else if (action==MotionEvent.ACTION_UP && (if (lyrics) dx else -dx)>dp(46)) displayLyrics(!lyrics)
                    else stage.animate().translationX(0f).alpha(1f).setDuration(160).start()
                    paging=false;return true
                }
            }
        }
        return super.dispatchTouchEvent(e)
    }
    private fun updateLike(on:Boolean?) {
        if (likedNow!=on) GlassLog.i("player favorite=$on")
        likedNow=on
        for (view in listOf(favorite,miniLike)) {
            view.setStatus(on==true);view.alpha=if (on==null) .42f else 1f
            view.contentDescription=when(on) { true -> "已收藏，点按取消收藏";false -> "未收藏，点按收藏";null -> "正在读取收藏状态" }
        }
    }
    private fun checkLike(now:Long) {
        val key=song.key
        if (key.isEmpty() || now < readLikeAt || worker.isShutdown) return
        readLikeAt=now+if (likedNow==null) 650 else 2000
        worker.execute {
            val value=Yinli.wasLiked(key)
            post { if (active && key==song.key && value!=null && value!=likedNow) updateLike(value) }
        }
    }
    private fun menu(title:String,names:List<String>,select:(Int)->Unit) {
        if (!active || act.isFinishing || act.isDestroyed) return
        sheet?.dismiss()
        sheet=PlayerSheet(act,title,names) { index -> action { select(index) } }.also { dialog ->
            dialog.setOnDismissListener { if (sheet===dialog) sheet=null };dialog.show()
        }
    }
    private fun setMode(value:PlaybackMode) {
        if (currentMode==value) return
        currentMode=value
        modeButton.setPlaybackMode(value)
        if (preview==null && !held && !thumbDown) tip.text=value.text
        GlassLog.i("play mode=${value.text} total=${value.limit} remaining=${value.remaining}")
    }
    private fun checkMode(now:Long) {
        if (modePending || now<modeCheck || worker.isShutdown) return
        val description=nativeMode?.contentDescription?.toString().orEmpty()
        val key=song.key
        modePending=true
        modeCheck=now+if (options.enabled("eco")) 1200 else 750
        worker.execute {
            val value=runCatching { remote.playMode(description) }.getOrElse {
                PlaybackMode.resolve(description,null,null,null)
            }
            if (worker.isShutdown) return@execute
            post {
                modePending=false
                if (!active || modeCheck==0L || key!=song.key) return@post
                if (description!=nativeMode?.contentDescription?.toString().orEmpty()) {
                    modeCheck=0L
                    return@post
                }
                setMode(value)
            }
        }
    }
    override fun onWindowFocusChanged(hasWindowFocus:Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) modeCheck=0L
    }
    private fun showRepeatSettings() = action {
        val target=nativeMode
        if (target==null || !target.isShown || !target.isEnabled || !target.isLongClickable || !target.performLongClick()) {
            toast("当前播放模式不支持设置循环次数")
        }
        modeCheck=0L
    }
    private fun invoke(name:String) = action {
        val target=control(name)
        if (target == null || !target.isShown || !target.isEnabled || !target.performClick()) toast("该操作在当前播放模式下不可用")
        else if (name=="循环") { modeCheck=0;postDelayed({ modeCheck=0 },350) }
        else if (name=="收藏") {
            readLikeAt=SystemClock.uptimeMillis()+320
            postDelayed({ readLikeAt=0L },1050)
        }
        else if (name=="播放") { playing=!playing; playingButton.setStatus(playing); readAt=0L }
    }
    private fun clearPreview() { preview=null; tip.text=currentMode?.text.orEmpty() }
    private fun editSong() {
        act.startActivity(Intent().setClassName("io.github.whitemoon319.yinli","io.github.whitemoon319.yinli.SettingsActivity").putExtra("section","song"))
    }
    private fun timer() {
        val items=listOf("15 分钟","30 分钟","60 分钟","90 分钟","自定义时长","取消定时")
        menu("定时关闭",items) { idx ->
            val t=Yinli.targets()
            val clazz=act.classLoader.loadClass(t?.autoCloseClass ?: "com.tencent.qqmusic.business.autoclose.c")
            clazz.getMethod(t?.autoCloseInitMethod ?: "getInstance").invoke(null)
            val manager=clazz.getDeclaredField(t?.autoCloseSingletonField ?: "i").apply { isAccessible=true }.get(null) ?: error("timer")
            if (idx==5) clazz.getMethod(t?.autoCloseCancelMethod ?: "l").invoke(manager)
            else clazz.getMethod(t?.autoCloseSetMethod ?: "y",Context::class.java,Int::class.javaPrimitiveType).invoke(manager,act,idx)
            if (idx!=4) toast(if (idx==5) "已取消定时" else "已交给 QQ 音乐，${items[idx]}后关闭")
        }
    }
    private fun actions(text:String) {
        if (!options.enabled("lyricActions") || text.isBlank()) return
        menu(text,listOf("复制歌词","翻译此行","分享此行","生成歌词卡片")) { idx ->
            when(idx) {
                0 -> { act.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("歌词",text)); toast("已复制") }
                1 -> {
                    val translation=Intent("android.intent.action.TRANSLATE").putExtra(Intent.EXTRA_TEXT,text)
                    try { act.startActivity(translation) } catch (_:ActivityNotFoundException) {
                        menu("系统没有翻译应用。继续会将此行发送给在线翻译服务。",listOf("用浏览器翻译")) {
                            act.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://translate.google.com/?sl=auto&tl=zh-CN&text=${Uri.encode(text)}&op=translate")))
                        }
                    }
                }
                2 -> act.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"$text\n《${song.title}》 ${song.artist}"),"分享歌词"))
                else -> shareCard(text)
            }
        }
    }
    private fun shareCard(text:String) {
        val title=song.title.ifBlank { "正在播放" }
        val artist=song.artist
        val accent=song.accent
        val source=song.cover
        toast("正在生成歌词卡片…")
        Thread {
            try {
                val w=1080; val h=1440
                val bmp=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                val canvas=Canvas(bmp)
                val backdrop=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader=LinearGradient(0f,0f,0f,h.toFloat(),intArrayOf(mix(accent,0xff141821.toInt(),.45f),0xff0b0f14.toInt(),0xff080b10.toInt()),floatArrayOf(0f,.55f,1f),Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f,0f,w.toFloat(),h.toFloat(),backdrop)
                val halo=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader=RadialGradient(w*.5f,h*.17f,w*.58f,alpha(accent,95),alpha(accent,0),Shader.TileMode.CLAMP)
                }
                canvas.drawRect(0f,0f,w.toFloat(),h*.7f,halo)
                val side=430f; val left=(w-side)*.5f; val top=110f
                val coverRect=RectF(left,top,left+side,top+side)
                val cover=source?.takeIf { !it.isRecycled }?.let { b ->
                    runCatching { if (b.config==Bitmap.Config.HARDWARE) b.copy(Bitmap.Config.ARGB_8888,false) else b }.getOrNull()
                }
                if (cover!=null) {
                    val clip=Path().apply { addRoundRect(coverRect,48f,48f,Path.Direction.CW) }
                    val saved=canvas.save(); canvas.clipPath(clip)
                    canvas.drawBitmap(cover,null,coverRect,Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap=true })
                    canvas.restoreToCount(saved)
                } else {
                    canvas.drawRoundRect(coverRect,48f,48f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=alpha(accent,200) })
                }
                canvas.drawRoundRect(coverRect,48f,48f,Paint(Paint.ANTI_ALIAS_FLAG).apply { style=Paint.Style.STROKE; strokeWidth=2f; color=0x40ffffff })
                val titlePaint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE; textSize=54f; typeface=Typeface.create(Typeface.DEFAULT,700,false); textAlign=Paint.Align.CENTER }
                canvas.drawText(TextUtils.ellipsize(title,titlePaint,w-140f,TextUtils.TruncateAt.END).toString(),w*.5f,top+side+88f,titlePaint)
                val artistPaint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color=0xb8ffffff.toInt(); textSize=34f; typeface=Typeface.create(Typeface.DEFAULT,400,false); textAlign=Paint.Align.CENTER }
                canvas.drawText(TextUtils.ellipsize(artist,artistPaint,w-140f,TextUtils.TruncateAt.END).toString(),w*.5f,top+side+142f,artistPaint)
                val content=text.trim().take(240)
                val lyricPaint=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color=Color.WHITE; textSize=58f; typeface=Typeface.create(Typeface.DEFAULT,700,false) }
                val layout=StaticLayout.Builder.obtain(content,0,content.length,lyricPaint,w-180)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).setLineSpacing(18f,1f)
                    .setMaxLines(6).setEllipsize(TextUtils.TruncateAt.END).build()
                canvas.save(); canvas.translate(90f,770f); layout.draw(canvas); canvas.restore()
                val footer=TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color=0x80ffffff.toInt(); textSize=28f; textAlign=Paint.Align.CENTER }
                canvas.drawText("音璃 · QQ音乐增强",w*.5f,h-72f,footer)
                val values=ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME,"yinli-lyric-${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE,"image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Yinli")
                    put(MediaStore.Images.Media.IS_PENDING,1)
                }
                val resolver=act.contentResolver
                val uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values) ?: error("无法创建图片")
                try {
                    val out=resolver.openOutputStream(uri) ?: error("无法写入图片")
                    out.use { if (!bmp.compress(Bitmap.CompressFormat.PNG,100,it)) error("图片编码失败") }
                    values.clear(); values.put(MediaStore.Images.Media.IS_PENDING,0)
                    check(resolver.update(uri,values,null,null)>0) { "无法保存图片" }
                } catch (t:Throwable) { resolver.delete(uri,null,null); throw t }
                finally { bmp.recycle() }
                act.runOnUiThread {
                    if (act.isFinishing || act.isDestroyed) { toast("歌词卡片已保存到相册"); return@runOnUiThread }
                    val send=Intent(Intent.ACTION_SEND).apply {
                        type="image/png"; putExtra(Intent.EXTRA_STREAM,uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { act.startActivity(Intent.createChooser(send,"分享歌词卡片")) }.onFailure { toast("歌词卡片已保存到相册") }
                }
            } catch (t:Throwable) {
                act.runOnUiThread { toast("生成歌词卡片失败：${t.message?.take(30).orEmpty()}") }
            }
        }.start()
    }
    private fun displayLyrics(show:Boolean) {
        if (lyrics==show) return
        lyrics=show
        stage.animate().cancel()
        artwork.visibility=if (show) INVISIBLE else VISIBLE;stage.getChildAt(0).visibility=artwork.visibility
        lyricPane.visibility=if (show) VISIBLE else GONE; details.visibility=if (show) GONE else VISIBLE
        mini.visibility=if (show) VISIBLE else GONE;mode.visibility=if (show) GONE else VISIBLE
        card.background=if (show) null else glass(32,0x2effffff,0x46ffffff)
        card.setPadding(dp(if (show) 4 else 13),dp(if (show) 0 else 10),dp(if (show) 4 else 13),dp(if (show) 0 else 10))
        row.layoutParams=row.layoutParams.apply { height=dp(if (show) 62 else 78) }
        for (i in 0 until row.childCount) {
            val button=row.getChildAt(i) as? Glyph ?: continue
            button.compact=show;button.invalidate()
        }
        if (show) { Yinli.requestCurrent(); words.stop();words.post { words.update(song.lines,current,playing);words.invalidate() } }
        else { words.stop();lyricPane.reset() }
        stage.alpha=.12f;stage.translationX=dp(if(show) 36 else -36).toFloat()
        stage.animate().translationX(0f).alpha(1f).setDuration(255).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
    }
    private fun jump(time:Long) {
        if (duration <= 0 || !nativeSeek.let { it != null && it.isEnabled }) { toast("此歌曲暂不支持定位"); return }
        val value=time.coerceIn(0,duration)
        val bar=nativeSeek ?: return
        val w=bar.width-bar.paddingLeft-bar.paddingRight
        if (w<=0) return
        // Let QQ Music's seek bar enforce the actual seekable range and handle its own feedback.
        val x=bar.paddingLeft + w*(value.toFloat()/duration)
        val now=SystemClock.uptimeMillis()
        action {
            for (step in 0..2) {
                val event=MotionEvent.obtain(now,now+step*8L,when(step) { 0->MotionEvent.ACTION_DOWN;1->MotionEvent.ACTION_MOVE;else->MotionEvent.ACTION_UP },x,bar.height*.5f,0)
                try { bar.dispatchTouchEvent(event) } finally { event.recycle() }
            }
            current=value; lastPos=value; lastTick=now; lastClock=now;correction=0f; waitSeek=now+380; previousSecond=-1
            words.update(song.lines,value,playing)
        }
    }
    fun refresh() {
        val latest = Yinli.track
        if (!first && latest === song) return
        val changed = latest.key != song.key || first
        val changedArt = latest.cover !== song.cover || changed
        song=latest;first=false
        if (changed) {
            duration=song.duration; current=0; lastPos=-1;lastClock=0;rate=1f;correction=0f; samples=0; readAt=0; previousSecond=-1; waitSeek=0
            readLikeAt=0L;updateLike(null)
            modeCheck=0L
            if ((currentMode?.limit ?: 0)>0) setMode(PlaybackMode.resolve("",null,null,null))
        }
        if (changedArt) {
            val bmp=song.cover?.takeUnless { it.isRecycled }
            artwork.setImageBitmap(bmp); backdrop.setImageBitmap(bmp); miniCover.setImageBitmap(bmp)
            if (bmp!=null) GlassLog.i("player artwork ${bmp.width}×${bmp.height}")
            val accent=if (options.enabled("dynamic")) song.accent else 0xff41c7aa.toInt()
            words.setAccent(accent)
            val dark=mix(accent,0xff0c0e16.toInt(),.68f)
            wash.background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(alpha(dark,157),alpha(dark,185),0xf90d111a.toInt()))
            seek.progressTintList=ColorStateList.valueOf(mix(accent,Color.WHITE,.4f))
        }
        title.text=song.title.ifBlank { "正在播放" }
        artist.text=song.artist
        miniTitle.text=title.text;miniArtist.text=artist.text
        mode.text=song.album.ifBlank { "正在播放" }
        hint.text=song.audio;hint.visibility=if (hint.text.isNullOrBlank()) GONE else VISIBLE
        words.status=song.lyricsStatus
        if (lyrics) words.update(song.lines,current,playing)
    }
    private fun sync(now:Long) {
        if (inFlight || now < readAt || now < waitSeek) return
        inFlight=true; readAt=now+if (options.enabled("eco")) 850 else 480
        val key=song.key
        val bar=nativeSeek
        val approximate=if (bar!=null && bar.max>0) duration * bar.progress/bar.max else 0L
        worker.execute {
            val reading=runCatching { remote.position(duration<=0) }.getOrNull()
            val speed=if (samples++ % 6==0) runCatching { remote.speed() }.getOrNull() else null
            val stamp=SystemClock.uptimeMillis()
            if (worker.isShutdown) return@execute
            post {
                inFlight=false
                if (!active || key!=song.key || stamp < waitSeek) return@post
                if (duration<=0) duration=reading?.second ?: 0
                val value=reading?.first?.takeIf { it>=0 && (duration<=0 || it<=duration+1000) } ?: approximate
                if (speed!=null && speed in .25f..4f) rate=speed
                val wasPlaying=playing
                if (lastPos>=0) playing=value!=lastPos
                if (playing!=wasPlaying || lastPos<0) playingButton.setStatus(playing)
                if (lastPos<0 || !playing || !wasPlaying || abs(value-current)>530L) {
                    current=value;correction=0f;lastClock=stamp
                } else {
                    val predicted=current+(stamp-lastClock).coerceIn(0L,120L)*rate
                    correction=(value-predicted).coerceIn(-360f,360f)
                }
                lastPos=value; lastTick=stamp
            }
        }
    }
    private val tick=object:Runnable {
        override fun run() {
            if (!active || !isAttachedToWindow || Yinli.stopped) return
            try {
                val now=SystemClock.uptimeMillis()
                refresh(); sync(now); checkLike(now); checkMode(now)
                if (playing && lastPos>=0 && now-lastTick<1700 && lastClock>0) {
                    val elapsed=(now-lastClock).coerceIn(0L,240L)
                    val adjust=(correction*(elapsed/310f)).coerceIn(-.22f*elapsed,.22f*elapsed)
                    correction-=adjust
                    current=(current+(elapsed*rate+adjust).roundToInt().coerceAtLeast(0)).coerceIn(0,duration.coerceAtLeast(0))
                }
                lastClock=now
                if (preview==null && !thumbDown && duration>0) seek.progress=(current*seek.max/duration).toInt()
                if (current/1000!=previousSecond) { previousSecond=current/1000; leading.text=clock(current);trailing.text=clock(duration) }
                if (lyrics) {
                    words.update(song.lines,current,playing)
                    lyricPane.sync(song,current,if (playing && now-lastTick<1700) rate else 0f)
                } else if (options.enabled("breathing") && !options.enabled("eco")) {
                    val scale=if (playing) 1f+.014f*sin(now/1450f) else 1f
                    artwork.scaleX=scale;artwork.scaleY=scale
                }
                when {
                    !playing -> postDelayed(this,160L)
                    options.enabled("eco") -> postDelayed(this,95L)
                    !lyrics -> postDelayed(this,48L)
                    words.reading -> postDelayed(this,100L)
                    words.style.renderer!=null -> postDelayed(this,32L)
                    else -> postOnAnimation(this)
                }
            } catch (e:Throwable) { GlassLog.e("player fallback",e); nativePage() }
        }
    }
    fun resumePanel() {
        if (active || worker.isShutdown) return
        active=true;readLikeAt=0;modeCheck=0;Yinli.requestCurrent()
        nativeRoot?.let { v -> if (oldAccessibility==null) oldAccessibility=v.importantForAccessibility;v.importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        requestApplyInsets(); post(tick)
    }
    fun pausePanel() { active=false; removeCallbacks(holdSeek); removeCallbacks(tick);words.stop();lyricPane.reset() }
    override fun onDetachedFromWindow() {
        pausePanel();lyricPane.dispose();sheet?.dismiss();sheet=null;worker.shutdownNow();oldAccessibility?.let { nativeRoot?.importantForAccessibility=it }; super.onDetachedFromWindow()
    }
}

private class Playback(private val loader:ClassLoader) {
    private val targets get() = Yinli.targets()
    private val env by lazy { loader.loadClass(targets?.playEnvClass ?: "com.tencent.qqmusic.common.ipc.MusicProcess").getMethod(targets?.playEnvMethod ?: "playEnv") }
    private val process by lazy { loader.loadClass(targets?.playApiClass ?: "com.tencent.qqmusic.common.ipc.IPlayProcessMethods") }
    private fun method(name:String) = runCatching { process.getMethod(name) }.getOrNull()
    private val getMode by lazy { method("getPlayMode") }
    private val totalRepeats by lazy { method("getOneShotMultiRepeatCount") }
    private val repeatsLeft by lazy { method("getOneShotMultiRepeatRemainCount") }
    fun playMode(description:String):PlaybackMode {
        val target=env.invoke(null)
        // These getters share the host's IPC cache. The button label alone misses finite repeats.
        val remaining=runCatching { repeatsLeft?.invoke(target) as? Int }.getOrNull()
        val total=if (remaining!=null && remaining>=0) runCatching { totalRepeats?.invoke(target) as? Int }.getOrNull() else null
        val code=runCatching { getMode?.invoke(target) as? Int }.getOrNull()
        return PlaybackMode.resolve(description,code,total,remaining)
    }
    private val service by lazy { loader.loadClass(targets?.serviceHolderClass ?: "com.tencent.qqmusicplayerprocess.servicenew.k").getDeclaredField(targets?.serviceHolderField ?: "a").apply { isAccessible=true } }
    private val api by lazy { loader.loadClass(targets?.serviceApiClass ?: "com.tencent.qqmusicplayerprocess.servicenew.IQQPlayerServiceNew") }
    private val clock by lazy { api.getMethod("getCurrTime") }
    private val playbackRate by lazy { api.getMethod("getPlaySpeed") }
    fun speed() = playbackRate.invoke(service.get(null)) as Float
    private val length by lazy { api.getMethod("getDuration") }
    fun position(needDuration:Boolean):Pair<Long,Long>? {
        val binder=service.get(null) ?: return null
        return (clock.invoke(binder) as Long) to if (needDuration) (length.invoke(binder) as Long) else 0L
    }
}
