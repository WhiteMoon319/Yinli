package io.github.whitemoon319.yinli

import android.app.Activity
import android.content.*
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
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

/** The same view works on the QQ desktop and inside its existing player window. */
internal class PlayerPanel(private val act:Activity, private val native: NativePlayer?,
                           private val fullQueue:()->Unit, private val collapse:()->Unit, private val nativePage:()->Unit) : FrameLayout(act) {
    private val options = Yinli.config
    private val remote = Playback(act.classLoader)
    private val transport = HostTransport(act) { metadata ->
        if (active) {
            readAt=0; readLikeAt=0; modeCheck=0
            if (metadata) Yinli.requestCurrent()
        }
    }
    private val nativeSeek get() = native?.seek
    private var commandPending=false
    @Volatile private var uiSession=0
    private var wide=false
    private val bars=PlayerBars()
    private fun syncBars(refocus:Boolean=false) {
        if (!active || !isAttachedToWindow || width<=0 || height<=0) return
        val fullscreen=wide && width>height && !act.isInMultiWindowMode && !act.isInPictureInPictureMode
        bars.update(act.window.insetsController,rootWindowInsets,fullscreen,options.enabled("immersive"),refocus)
    }
    private var fullLyrics=false
    private var allowStage=true
    private val fullButton=Glyph(act,"全屏").apply { visibility=GONE;contentDescription="全屏歌词" }
    private val floating=FloatingTransport(act,::invoke,::leaveFull)
    private val showingWords get()=wide || lyrics
    private var priorOrientation:Int?=null
    private var lastOrientation:Int?=null
    private val backdrop = ImageView(act).apply { scaleType=ImageView.ScaleType.CENTER_CROP; setRenderEffect(RenderEffect.createBlurEffect(dp(48).toFloat(),dp(48).toFloat(),Shader.TileMode.CLAMP)) }
    private val wash = View(act)
    private val body = PlayerLayout(act)
    private val header = LinearLayout(act).apply { gravity=Gravity.CENTER_VERTICAL }
    private val artworkRetry=ArtworkRetry()
    private val details=LinearLayout(act).apply { gravity=Gravity.CENTER_VERTICAL;setPadding(dp(10),0,dp(3),0) }
    private val mini = LinearLayout(act).apply { gravity=Gravity.CENTER_VERTICAL;visibility=GONE }
    private val miniCover=ImageView(act).apply { scaleType=ImageView.ScaleType.CENTER_CROP;outlineProvider=rounded(dp(11).toFloat());clipToOutline=true;contentDescription="返回封面" }
    private val miniTitle=label("",16,255,true)
    private val miniArtist=label("",13,175)
    private val miniLike=Glyph(act,"收藏")
    private val selectedActions=options.order("actions",actionNames.joinToString(",")).filter { it in actionNames }.ifEmpty { actionNames }
    private val favoriteState=FavoriteState()
    private var likedNow:Boolean?=null
    private var readLikeAt=0L
    private var startX=0f
    private var startY=0f
    private var canPage=false
    private var paging=false
    private var held=false
    private var holdStart=0L
    private val holdSeek=Runnable {
        if (canPage && !paging && (wide || !lyrics) && options.enabled("seek") && duration>0) {
            held=true;holdStart=current;artwork.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);tip.text=clock(current)
        }
    }
    private val artwork = ImageView(act).apply {
        scaleType=ImageView.ScaleType.CENTER_CROP; elevation=dp(12).toFloat(); outlineProvider=rounded(dp(21).toFloat()); clipToOutline=true
        setBackgroundColor(0x26ffffff); contentDescription="封面，轻点查看歌词"; isClickable=true
    }
    private val stage=PlayerCoverFrame(act,artwork)
    private val info = LinearLayout(act).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL;setPadding(0,0,dp(4),0) }
    private val title = label("",24,255,true)
    private val artist = label("",16,184)
    // "换源" chip beside the song title: opens the extension-source picker (ui owns ExtPicker).
    private val sourceChip = label(
        SourceChipStyle.FALLBACK_LABEL,
        SourceChipStyle.TEXT_SIZE,
        SourceChipStyle.TEXT_ALPHA,
        true,
    ).apply {
        contentDescription=SourceChipStyle.FALLBACK_DESCRIPTION; gravity=Gravity.CENTER
        setPadding(
            dp(SourceChipStyle.PAD_H_DP),dp(SourceChipStyle.PAD_V_DP),
            dp(SourceChipStyle.PAD_H_DP),dp(SourceChipStyle.PAD_V_DP),
        )
        maxWidth=dp(SourceChipStyle.MAX_WIDTH_DP)
        background=SourceChipStyle.background(resources.displayMetrics.density)
    }
    private val titleRow=LinearLayout(act).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
    private val hint = label("",12,165)
    private val leading = label("00:00",12,185)
    private val trailing = label("00:00",12,185)
    private val tip = label("",12,194,true)
    private val card = LinearLayout(act).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(13),dp(10),dp(13),dp(10)) }
    private val row = LinearLayout(act).apply { gravity=Gravity.CENTER }
    private val seek = SeekBar(act).apply { max=10000; splitTrack=false; setPadding(dp(8),0,dp(8),0); thumbTintList=ColorStateList.valueOf(Color.WHITE); progressBackgroundTintList=ColorStateList.valueOf(0x48ffffff) }
    private var sheet:android.app.Dialog?=null
    private val nativeMode get() = native?.controls?.loop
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
    @Volatile private var active=false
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
    private fun orient(mode: Int) {
        val target=when(mode) {
            1 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR
            2 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            3 -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            else -> return
        }
        if (act.isInMultiWindowMode || act.isInPictureInPictureMode) {
            toast("当前窗口按可用宽度自动布局"); return
        }
        runCatching {
            if (priorOrientation==null) priorOrientation=act.requestedOrientation
            act.requestedOrientation=target
            lastOrientation=target
        }.onFailure { GlassLog.w("orientation ${it.javaClass.simpleName}") }
    }
    private fun scene() {
        val stageOnly=wide && lyricPane.stageOnly
        val full=wide && (stageOnly || fullLyrics)
        stage.landscape=wide
        body.display(wide,lyrics,fullLyrics,stageOnly)
        floating.visibility=if (full) VISIBLE else GONE
        // Both Folia renderers paint an opaque scene. Stop the full-size blur behind it.
        backdrop.visibility=if (stageOnly) GONE else VISIBLE
        wash.visibility=backdrop.visibility
        if (!stageOnly && showingWords && active) words.update(song.lines,current,playing)
    }
    private fun updateLayout() {
        val pad=rootWindowInsets?.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val left=dp(YinliUi.margin)+(pad?.left ?: 0)
        val right=dp(YinliUi.margin)+(pad?.right ?: 0)
        val wasWide=wide
        wide=AdaptivePlayer.dualPane((width-left-right)/resources.displayMetrics.density, width>height)
        syncBars()
        if (wasWide!=wide) {
            allowStage=true;fullLyrics=false
            stage.animate().cancel();stage.alpha=1f;stage.translationX=0f
            lyricPane.animate().cancel();lyricPane.alpha=1f;lyricPane.translationX=0f
            removeCallbacks(holdSeek);canPage=false;paging=false;held=false
            words.stop()
            if (wide) Yinli.requestCurrent()
        }
        val top=(pad?.top ?: dp(40))+dp(2)
        val bottom=(pad?.bottom ?: dp(15))+dp(if (wide) 5 else 23)
        body.setPadding(left,top,right,bottom)
        val lp=floating.layoutParams as LayoutParams
        lp.setMargins(left,top+dp(6),right,bottom+dp(8));floating.layoutParams=lp
        val compact=showingWords
        mini.visibility=if (lyrics && !wide) VISIBLE else GONE
        mode.visibility=if (mini.visibility==VISIBLE) GONE else VISIBLE
        fullButton.visibility=if (wide) VISIBLE else GONE
        card.background=if (lyrics && !wide) null else glassDrawable(resources.displayMetrics.density,YinliUi.playerRadius,0x2effffff,0x46ffffff)
        val x=dp(if (compact) 5 else 13);val y=dp(if (compact) 1 else 10)
        card.setPadding(x,y,x,y)
        row.layoutParams=row.layoutParams.apply { height=dp(if (wide) 54 else if (lyrics) 62 else 78) }
        title.textSize=if (wide) 20f else 24f
        hint.visibility=if (hint.text.isNullOrBlank() || (wide && height<dp(450))) GONE else VISIBLE
        artwork.contentDescription=if (wide) "封面，轻点全屏歌词" else "封面，轻点查看歌词"
        for (i in 0 until row.childCount) {
            val button=row.getChildAt(i) as? Glyph ?: continue
            button.compact=compact;button.invalidate()
        }
        lyricPane.presentation(wide,showingWords && (!wide || allowStage))
        scene()
    }
    override fun onLayout(changed:Boolean,left:Int,top:Int,right:Int,bottom:Int) {
        super.onLayout(changed,left,top,right,bottom)
        if (!lyricPane.stageOnly) lyricPane.subtitleInset(0)
        if (floating.visibility==VISIBLE) {
            val lp=floating.layoutParams as LayoutParams
            floating.fit(width-lp.leftMargin-lp.rightMargin,height-lp.topMargin-lp.bottomMargin)
        }
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        post { if (isAttachedToWindow) updateLayout() }
    }
    private fun focusLyrics() {
        if (!wide) return
        fullLyrics=true;allowStage=false
        lyricPane.presentation(true,false);scene()
    }
    private fun leaveFull() {
        fullLyrics=false;allowStage=false
        lyricPane.presentation(true,false);scene()
    }
    private fun tryStage() {
        words.stop();fullLyrics=false;allowStage=true
        lyricPane.reset();lyricPane.presentation(wide,true);scene()
    }
    fun back() {
        when {
            wide && (fullLyrics || lyricPane.stageOnly) -> leaveFull()
            !wide && lyrics -> displayLyrics(false)
            else -> collapse()
        }
    }
    private fun label(s:String, size:Int, a:Int, heavy:Boolean=false) = TextView(act).apply {
        text = s; textSize = size.toFloat(); setTextColor(alpha(Color.WHITE,a)); setSingleLine(true); ellipsize=TextUtils.TruncateAt.END
        typeface = Typeface.create(Typeface.DEFAULT, if (heavy) 650 else 450,false); includeFontPadding=false
    }
    private fun fitTitle() {
        val main=titleRow.width
        if (main<=0) return
        val padding=titleRow.paddingLeft+titleRow.paddingRight
        val available=if (sourceChip.visibility==View.VISIBLE) {
            val spec=View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED)
            sourceChip.measure(spec,spec)
            main-padding-sourceChip.measuredWidth-dp(SourceChipStyle.GAP_DP)
        } else main-padding
        if (available>0 && title.maxWidth!=available) {
            title.maxWidth=available
            title.requestLayout()
        }
    }
    private fun LinearLayout.item(v:View, w:Int, h:Int, weight:Float=0f) = addView(v,LinearLayout.LayoutParams(w,h,weight))
    private fun toast(text:String) = Toast.makeText(act,text,Toast.LENGTH_SHORT).show()
    private fun action(block:()->Unit) { runCatching(block).onFailure { GlassLog.w("player action $it"); toast("当前版本暂不支持该操作") } }
    init {
        isClickable=true; setBackgroundColor(YinliUi.page(true))
        addView(backdrop,-1,-1); addView(wash,-1,-1); addView(body,-1,-1)
        addView(floating,LayoutParams(-2,-2,Gravity.LEFT or Gravity.TOP))
        body.header=header;body.stage=stage;body.lyrics=lyricPane;body.details=details;body.controls=card
        lyricPane.onStageChanged=::scene
        floating.onPosition={
            val safe=body.paddingBottom+dp(4)
            val gap=height-floating.y.toInt()+dp(4)
            lyricPane.subtitleInset(if (lyricPane.stageOnly && gap in 1..height/2) maxOf(safe,gap) else safe)
        }
        body.item(header,-1,dp(62))
        header.item(Glyph(act,"收起").apply { setOnClickListener { back() } },dp(43),dp(46))
        header.item(mode,0,-1,1f)
        header.item(mini,0,-1,1f)
        mini.item(miniCover,dp(43),dp(43))
        val caption=LinearLayout(act).apply { orientation=LinearLayout.VERTICAL; gravity=Gravity.CENTER_VERTICAL; setPadding(dp(12),0,dp(4),0) }
        caption.item(miniTitle,-1,-2);caption.item(miniArtist,-1,-2);mini.item(caption,0,-1,1f)
        miniCover.setOnClickListener { displayLyrics(false) }
        caption.setOnLongClickListener { action { editSong() };true }
        if ("收藏" in selectedActions) { mini.item(miniLike,dp(41),dp(46)); miniLike.setOnClickListener { invoke("收藏") } }
        fullButton.setOnClickListener { focusLyrics() }
        header.item(fullButton,dp(43),dp(46))
        header.item(Glyph(act,"更多").apply {
            contentDescription="播放选项"
            setOnClickListener {
                val names=buildList {
                    if (showingWords) {
                        if (wide) {
                            add("全屏歌词")
                            if (words.style.renderer!=null) add("全屏舞台")
                        }
                        add("歌词样式 · ${words.style.title}")
                        if (song.lines.isNotEmpty()) add(if (words.reading) "回到当前歌词" else "浏览全部歌词")
                    }
                    add(if (this@PlayerPanel.width > this@PlayerPanel.height) "切换竖屏" else "切换横屏")
                    add("编辑歌曲信息")
                    add("Folia 资源包")
                    if ("更多" in selectedActions) add("更多操作")
                    add("切回原生播放页")
                }
                menu(song.title.ifBlank { "播放选项" },names) { i ->
                    when(names[i]) {
                        "浏览全部歌词", "回到当前歌词" -> words.toggleReading()
                        "全屏歌词" -> focusLyrics()
                        "全屏舞台" -> tryStage()
                        "切换横屏" -> orient(2)
                        "切换竖屏" -> orient(3)
                        "编辑歌曲信息" -> editSong()
                        "Folia 资源包" -> lyricPane.managePack()
                        "更多操作" -> invoke("更多")
                        "切回原生播放页" -> nativePage()
                        else -> menu("本次播放页的歌词样式",LyricStyle.entries.map {
                            (if (it==words.style) "✓  " else "")+it.title+"   ·   "+it.detail
                        }) {
                            words.switchStyle(LyricStyle.entries[it])
                            if (wide) { words.stop();allowStage=true;lyricPane.presentation(true,true) }
                        }
                    }
                }
            }
        },dp(43),dp(46))
        body.item(stage,-1,0,1f)
        stage.addView(label("♫",72,120,true).apply { gravity=Gravity.CENTER },0,LayoutParams(-1,-1))
        body.item(lyricPane,-1,0,1f)
        body.item(details,-1,dp(103)); details.item(info,0,-1,1f)
        // 换源 button sits right after the song title with an 8dp gap. The title is
        // wrap_content (not weighted) so the chip hugs the visible title text instead of
        // being pushed to the far right; a layout-time maxWidth still lets long titles
        // ellipsize so the chip always stays on screen.
        titleRow.item(title,-2,-2)
        titleRow.addView(sourceChip,LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            marginStart=dp(SourceChipStyle.GAP_DP)
        })
        titleRow.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> fitTitle() }
        sourceChip.addOnLayoutChangeListener { _,_,_,_,_,_,_,_,_ -> fitTitle() }
        info.item(titleRow,-1,-2)
        artist.setPadding(0,dp(6),0,0)
        info.item(artist,-1,-2)
        artist.setOnLongClickListener {
            if (sourceEntryAvailable() && song.title.isNotBlank()) ExtPicker.open(act,song)
            true
        }
        sourceChip.setOnClickListener { if (sourceEntryAvailable() && song.title.isNotBlank()) ExtPicker.open(act,song) }
        hint.setPadding(0,dp(6),0,0);info.item(hint,-1,-2)
        info.setOnLongClickListener { action { editSong() };true }
        if ("收藏" in selectedActions) { details.item(favorite,dp(51),dp(56));favorite.setOnClickListener { invoke("收藏") } }
        body.item(card,-1,-2); card.background=glassDrawable(resources.displayMetrics.density,YinliUi.playerRadius,0x2effffff,0x46ffffff)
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
        artwork.setOnClickListener { if (wide) focusLyrics() else displayLyrics(true) }
        val gestures = GestureDetector(act,object:GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e:MotionEvent)=true
            override fun onSingleTapUp(e:MotionEvent):Boolean { if (!options.enabled("doubleLike") && !held) artwork.performClick(); return true }
            override fun onSingleTapConfirmed(e:MotionEvent):Boolean { if (options.enabled("doubleLike") && !held && (!lyrics || wide)) artwork.performClick(); return true }
            override fun onDoubleTap(e:MotionEvent):Boolean {
                if (options.enabled("doubleLike") && Yinli.streamTrack(song.key)) { favoriteStream(true);return true }
                if (ServiceProbe.isTrack(song) || CatalogPlayer.isCurrent(song)) return true
                if (options.enabled("doubleLike") && Yinli.extStream(song.key)) { toast("扩展音源曲目不修改 QQ 收藏");return true }
                if (options.enabled("doubleLike")) {
                    val key=song.key
                    val epoch=uiSession
                    if (key.isEmpty() || !active || worker.isShutdown || commandPending) return true
                    worker.execute {
                        val value=Yinli.wasLiked(key)
                        post { if (active && epoch==uiSession && song.key==key && Yinli.track.key==key) when(value) {
                            true -> { updateLike(favoriteState.resolve(key,true,null)); toast("已收藏") }
                            false -> {
                                updateLike(favoriteState.resolve(key,false,null))
                                invoke("收藏")
                            }
                            null -> toast("无法确认收藏状态，请使用收藏按钮")
                        } }
                    }
                }
                return true
            }
        })
        artwork.setOnTouchListener { _,e -> gestures.onTouchEvent(e);true }
        setOnApplyWindowInsetsListener { _,insets -> post { if (isAttachedToWindow) updateLayout() }; insets }
        body.setPadding(dp(19),dp(42),dp(19),dp(38)); refresh()
    }
    override fun dispatchTouchEvent(e:MotionEvent):Boolean {
        val action=e.actionMasked
        if (action==MotionEvent.ACTION_DOWN) {
            startX=e.x;startY=e.y;held=false;moving=false;paging=false
            val y=e.y-body.top-stage.top
            val area=if (!wide && lyrics) lyricPane else stage
            canPage=area.visibility==VISIBLE && e.y-body.top in area.top.toFloat()..area.bottom.toFloat() &&
                e.x-body.left in area.left.toFloat()..area.right.toFloat()
            if (canPage && (wide || !lyrics) && y>=artwork.top && y<artwork.bottom && e.x-stage.left in artwork.left.toFloat()..artwork.right.toFloat() && options.enabled("seek")) postDelayed(holdSeek,380)
        }
        if (canPage) {
            val dx=e.x-startX; val dy=e.y-startY
            if (action==MotionEvent.ACTION_MOVE) {
                if (!held && (abs(dx)>dp(9)||abs(dy)>dp(9))) removeCallbacks(holdSeek)
                if (!held && !paging && abs(dy)>dp(14) && abs(dy)>abs(dx)) canPage=false
                val enter=if (lyrics) dx else -dx
                if (!paging && (held || (!wide && enter>dp(15) && abs(dx)>abs(dy)*1.35f))) {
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
                        val area=if (lyrics) lyricPane else stage
                        area.translationX=dx*.32f;area.alpha=(1f-abs(dx)/width*.8f).coerceAtLeast(.46f)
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
                    else (if (lyrics) lyricPane else stage).animate().translationX(0f).alpha(1f).setDuration(160).start()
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
        if (hasWindowFocus) { modeCheck=0L;syncBars(refocus=true) }
    }
    private fun nativeRepeat() {
        menu("在 QQ 音乐播放页长按循环按钮设置次数",listOf("打开原生播放页")) { nativePage() }
    }
    private fun showRepeatSettings() = action {
        if (!active || commandPending || worker.isShutdown) return@action
        modeCheck=0L
        val target=nativeMode
        if (target!=null && native?.available(target)==true && target.isLongClickable && target.performLongClick()) return@action
        val key=song.key
        val epoch=uiSession
        commandPending=true
        worker.execute {
            val state=remote.repeatState(key)
            post {
                if (epoch!=uiSession) return@post
                commandPending=false
                if (!active || key!=song.key || key!=Yinli.track.key || sheet?.isShowing==true) return@post
                if (state==null) { nativeRepeat();return@post }
                val choices=buildList {
                    if (state.total>0) add(0)
                    addAll(2..20)
                }
                val labels=choices.map { n -> when(n) {
                    0 -> "结束本次限次循环"
                    state.total -> "重新循环 $n 次"
                    else -> "循环 $n 次"
                } }
                menu("单曲限次 · ${song.title}",labels) { i ->
                    if (epoch==uiSession && state.key==song.key) dispatch("单曲限次",null,repeat=state to choices[i])
                }
            }
        }
    }
    private fun more() {
        val track=song
        val desktop=transport.desktopLyrics(track)
        val optionsList=buildList {
            if (desktop!=null) add(desktop)
            if ("循环" in selectedActions) add("单曲限次")
            if (options.enabled("timer")) add("定时关闭")
            if ("队列" in selectedActions) add("完整队列")
            if (track.title.isNotBlank()) add("复制歌曲信息")
            // Own tickets (NetEase or extension) may be re-sourced again while a usable source is enabled.
            if (track.title.isNotBlank() && sourceEntryAvailable()) add("更换音源…")
            add("QQ 音乐更多操作")
        }
        menu(track.title.ifBlank { "更多操作" },optionsList) { i ->
            if (track.key!=Yinli.track.key || track.key!=song.key) return@menu
            when (val name=optionsList[i]) {
                "单曲限次" -> showRepeatSettings()
                "定时关闭" -> timer()
                "完整队列" -> fullQueue()
                "更换音源…" -> if (track.key==Yinli.track.key && track.key==song.key) ExtPicker.open(act,track)
                "复制歌曲信息" -> {
                    val text=listOf(song.title,song.artist,song.album).filter { it.isNotBlank() }.joinToString(" · ")
                    act.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("歌曲信息",text))
                }
                "QQ 音乐更多操作" -> if (native!=null) nativeCommand("更多") else nativePage()
                else -> if (desktop!=null && name==desktop) dispatch(name,null)
            }
        }
    }
    private fun favoriteStream(onlyAdd:Boolean) {
        if(!active || commandPending || worker.isShutdown) return
        val key=song.key;val epoch=uiSession;val shown=likedNow
        commandPending=true
        worker.execute {
            val result=Yinli.favoriteStream(key,shown,onlyAdd) { active && uiSession==epoch }
            val confirmed=Yinli.wasLiked(key)
            post {
                if(epoch!=uiSession) return@post
                commandPending=false
                if(!active || key!=song.key || key!=Yinli.track.key) return@post
                readLikeAt=0;readAt=0
                updateLike(favoriteState.resolve(key,confirmed,null));toast(result.message)
            }
        }
    }
    private fun invoke(name:String) = action {
        if(name=="收藏" && Yinli.streamTrack(song.key)) { favoriteStream(false);return@action }
        if (name=="收藏" && Yinli.extStream(song.key)) { toast("扩展音源曲目不修改 QQ 收藏");return@action }
        if (name=="收藏" && CatalogPlayer.isCurrent(song)) { toast("外部来源歌曲不修改 QQ 收藏");return@action }
        if (name=="收藏" && ServiceProbe.isTrack(song)) { toast("测试曲不支持收藏");return@action }
        if (name=="队列") { if (native!=null) nativeCommand(name) else queue();return@action }
        if (name=="更多") { more();return@action }
        dispatch(name,null)
    }
    private fun nativeCommand(name:String) {
        val target=native?.button(name)
        if (target==null || !native.available(target)) {
            if (native==null) menu("QQ 音乐当前未提供此操作",listOf("打开原生播放页")) { nativePage() }
            else toast("当前播放模式下不可用")
            return
        }
        if (!target.performClick()) toast("该操作在当前播放模式下不可用")
    }
    private fun dispatch(name:String, value:Long?, item:Playback.Item?=null,
                         repeat:Pair<Playback.RepeatState,Int>?=null) {
        if (!active || commandPending || worker.isShutdown) return
        val track=song
        val liked=likedNow
        val epoch=uiSession
        commandPending=true
        worker.execute {
            transport.discover(SystemClock.uptimeMillis())
            if (epoch!=uiSession || !active) return@execute
            // A stale heart must never invert the requested action, including double-tap to like.
            val freshLike=if (name=="收藏") Yinli.wasLiked(track.key) else null
            val result=if (name=="收藏" && !FavoriteState.canToggle(liked,freshLike)) HostTransport.Result.STALE
            else if (repeat!=null) remote.setRepeats(repeat.first,repeat.second) { active && epoch==uiSession }
            else if (item!=null) remote.select(transport,track,item)
            else if (name=="循环") remote.changeMode(track.key).let {
                if (it==HostTransport.Result.UNAVAILABLE) transport.send(name,track) else it
            } else transport.send(name,track,value,liked,remote)
            post {
                if (epoch!=uiSession) return@post
                commandPending=false
                if (!active || track.key!=song.key || song.key!=Yinli.track.key) return@post
                action {
                    when(result) {
                        HostTransport.Result.STALE -> { readLikeAt=0L;readAt=0L;modeCheck=0L;Yinli.requestCurrent();toast("播放状态已变，请刷新后重试");return@action }
                        HostTransport.Result.UNCERTAIN -> { readAt=0;toast("未收到播放服务确认");return@action }
                        HostTransport.Result.NEED_NATIVE_SEEK -> { offerNativeSeek();return@action }
                        HostTransport.Result.UNAVAILABLE -> if (repeat!=null) { nativeRepeat();return@action }
                        else if (item!=null) {
                            menu("当前无法直接切换到这首歌",listOf("完整队列")) { fullQueue() }
                            return@action
                        } else if (value!=null) {
                            if (!playing) { offerNativeSeek();return@action }
                            if (!nativeJump(value)) return@action
                        } else nativeCommand(name)
                        HostTransport.Result.SENT -> Unit
                    }
                    if (value!=null) {
                        val now=SystemClock.uptimeMillis()
                        current=value;lastPos=value;lastTick=now;lastClock=now;correction=0f;waitSeek=now+380;previousSecond=-1
                        words.update(song.lines,value,playing)
                    }
                    readAt=0L;modeCheck=0L;readLikeAt=0L
                    postDelayed({ if (active) { readLikeAt=0;modeCheck=0;readAt=0 } },450)
                }
            }
        }
    }
    private fun queue() {
        if (!active || worker.isShutdown) return
        val key=song.key
        val epoch=uiSession
        worker.execute {
            val items=remote.queue(key)
            post {
                if (!active || epoch!=uiSession || key!=song.key || key!=Yinli.track.key) return@post
                if (items.isEmpty()) fullQueue()
                else menu("当前队列 · 附近歌曲",listOf("刷新队列","完整队列")+items.map { it.label }) { i ->
                    if (epoch!=uiSession || key!=song.key || key!=Yinli.track.key) return@menu
                    when (i) {
                        0 -> queue()
                        1 -> fullQueue()
                        else -> items[i-2].takeIf { it.offset!=0 }?.let { dispatch("队列",null,it) }
                    }
                }
            }
        }
    }
    private fun clearPreview() { preview=null; tip.text=currentMode?.text.orEmpty() }
    private fun editSong() {
        val track=song
        val id=track.key
        if (!validKey.matches(id)) { toast("请等待 QQ 音乐同步当前歌曲");return }
        val config=Yinli.config
        val binding = Yinli.bindingKey(id, config)
        val fields=listOf("title","artist","album","shift")
        val titles=listOf("歌名","歌手","专辑","歌词偏移（毫秒）")
        val values=listOf(track.title,track.artist,track.album,config.optInt("shift.$binding").toString())
        menu("仅修改音璃显示 · 留空还原",titles.indices.map { "${titles[it]}    ${values[it].ifEmpty { "未填写" }}" }) { index ->
            if (!active || Yinli.track.key!=id) return@menu
            val field=fields[index]
            val key="$field.$binding"
            val expected=config.txt(key).takeIf { config.has(key) }
            val number=field=="shift"
            val input=EditText(act).apply {
                setSingleLine()
                if (number) inputType=android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_SIGNED
                setText(values[index]);selectAll()
            }
            val dialog=android.app.AlertDialog.Builder(act).setTitle(titles[index])
                .setMessage(if (number) "−30000 到 30000，正数延后，留空还原" else "仅在音璃中显示，留空还原")
                .setView(input).setNegativeButton("取消",null).setPositiveButton("保存",null).create()
            sheet=dialog
            dialog.setOnDismissListener { if (sheet===dialog) sheet=null }
            dialog.show()
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val text=input.text.toString()
                if (!active || id!=Yinli.track.key || worker.isShutdown) { dialog.dismiss();return@setOnClickListener }
                if (SongOverrides.update(config,binding,binding,field,expected,text)==null) {
                    input.error=if (number) "请输入范围内的整数" else "请填写 160 字以内的单行文字，或清理歌曲覆盖记录"
                    return@setOnClickListener
                }
                dialog.dismiss()
                val epoch=uiSession
                worker.execute {
                    if (!active || epoch!=uiSession || Yinli.track.key!=id) return@execute
                    val saved=runCatching {
                        val data=android.os.Bundle().apply {
                            putString("binding",binding);putString("field",field);putString("value",text);putString("expected",expected)
                        }
                        act.contentResolver.call(configUri,"songOverride",id,data)?.getBoolean("saved")==true
                    }.getOrDefault(false)
                    post { if (active && epoch==uiSession && Yinli.track.key==id)
                        toast(if (saved) "已保存到音璃" else "保存未确认，请检查当前歌曲和设置") }
                }
            }
        }
    }
    private fun timer() {
        val items=listOf("15 分钟","30 分钟","60 分钟","90 分钟","自定义时长","取消定时")
        menu("定时关闭",items) { idx ->
            val t=requireNotNull(Yinli.targets())
            val clazz=act.classLoader.loadClass(requireNotNull(t.autoCloseClass))
            val field=clazz.getDeclaredField(requireNotNull(t.autoCloseSingletonField)).apply { isAccessible=true }
            val command=if (idx==5) clazz.getMethod(requireNotNull(t.autoCloseCancelMethod))
                else clazz.getMethod(requireNotNull(t.autoCloseSetMethod),Context::class.java,Int::class.javaPrimitiveType)
            clazz.getMethod(requireNotNull(t.autoCloseInitMethod)).invoke(null)
            val manager=field.get(null) ?: error("timer")
            if (idx==5) command.invoke(manager) else command.invoke(manager,act,idx)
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
        if (wide || lyrics==show) return
        lyrics=show
        stage.animate().cancel()
        lyricPane.animate().cancel();lyricPane.alpha=1f;lyricPane.translationX=0f
        stage.alpha=1f;stage.translationX=0f
        words.stop();updateLayout()
        if (show) {
            Yinli.requestCurrent()
            words.post { if (showingWords && active) { words.update(song.lines,current,playing);words.invalidate() } }
        }
        val arriving=if (show) lyricPane else stage
        arriving.alpha=.12f;arriving.translationX=dp(if(show) 36 else -36).toFloat()
        arriving.animate().translationX(0f).alpha(1f).setDuration(255).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
    }
    private fun jump(time:Long) {
        if (duration<=0 || nativeSeek?.isEnabled==false) { toast("此歌曲暂不支持定位");return }
        dispatch("定位",time.coerceIn(0,duration))
    }
    private fun offerNativeSeek() {
        menu("当前无法确认定位后的播放状态",listOf("打开原生播放页")) { nativePage() }
    }
    private fun nativeJump(value:Long):Boolean {
        val bar=nativeSeek
        if (bar==null || native?.available(bar)!=true || duration<=0) { toast("此歌曲暂不支持定位");return false }
        val w=bar.width-bar.paddingLeft-bar.paddingRight
        if (w<=0) return false
        val x=bar.paddingLeft + w*(value.toFloat()/duration)
        val now=SystemClock.uptimeMillis()
        for (step in 0..2) {
            val event=MotionEvent.obtain(now,now+step*8L,when(step) { 0->MotionEvent.ACTION_DOWN;1->MotionEvent.ACTION_MOVE;else->MotionEvent.ACTION_UP },x,bar.height*.5f,0)
            try { bar.dispatchTouchEvent(event) } finally { event.recycle() }
        }
        return true
    }
    fun refresh() {
        val latest = Yinli.track
        if (!first && latest === song) return
        val changed = latest.key != song.key || first
        val changedArt = latest.cover !== song.cover || changed
        song=latest;first=false
        if (changed) {
            sheet?.dismiss()
            duration=song.duration; current=0; lastPos=-1;lastClock=0;rate=1f;correction=0f; samples=0; readAt=0; previousSecond=-1; waitSeek=0
            favoriteState.reset();readLikeAt=0L;updateLike(null)
            modeCheck=0L
            if ((currentMode?.limit ?: 0)>0) setMode(PlaybackMode.resolve("",null,null,null))
        }
        if (changedArt) {
            val bmp=song.cover?.takeUnless { it.isRecycled }
            artwork.setImageBitmap(bmp); backdrop.setImageBitmap(bmp); miniCover.setImageBitmap(bmp)
            if (bmp!=null) GlassLog.i("player artwork ${bmp.width}×${bmp.height} source=${song.artSource}")
            val accent=if (options.enabled("dynamic")) song.accent else YinliUi.accent(true)
            words.setAccent(accent)
            val dark=mix(accent,0xff0c0e16.toInt(),.68f)
            wash.background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(alpha(dark,157),alpha(dark,185),0xf90d111a.toInt()))
            seek.progressTintList=ColorStateList.valueOf(mix(accent,Color.WHITE,.4f))
        }
        title.text=song.title.ifBlank { "正在播放" }
        artist.text=song.artist
        syncSourceChip()
        miniTitle.text=title.text;miniArtist.text=artist.text
        mode.text=song.album.ifBlank { "正在播放" }
        hint.text=song.audio;hint.visibility=if (hint.text.isNullOrBlank() || (wide && height<dp(450))) GONE else VISIBLE
        words.status=song.lyricsStatus
        if (showingWords && !lyricPane.stageOnly) words.update(song.lines,current,playing)
    }

    /** Refresh only the source entry; extension switches or usable sources can change without replacing Track. */
    fun refreshSourceEntry() {
        syncSourceChip()
    }

    /** The entry is useful only when extensions are on and at least one enabled source can search and resolve. */
    private fun sourceEntryAvailable(): Boolean =
        Yinli.enabled(ExtKeys.ON) && runCatching { ExtCatalog.enabled() }.getOrDefault(false)

    private fun syncSourceChip() {
        val available=sourceEntryAvailable()
        if (available) {
            val sourceLabel=SourceChipStyle.label(song.sourceName)
            val sourceDescription=SourceChipStyle.description(song.sourceName)
            if (sourceChip.text.toString()!=sourceLabel) sourceChip.text=sourceLabel
            if (sourceChip.contentDescription?.toString()!=sourceDescription) {
                sourceChip.contentDescription=sourceDescription
            }
        } else if (sourceChip.text.toString()!=SourceChipStyle.FALLBACK_LABEL ||
            sourceChip.contentDescription?.toString()!=SourceChipStyle.FALLBACK_DESCRIPTION) {
            sourceChip.text=SourceChipStyle.FALLBACK_LABEL
            sourceChip.contentDescription=SourceChipStyle.FALLBACK_DESCRIPTION
        }
        val chipVisibility=if (available) View.VISIBLE else View.GONE
        if (sourceChip.visibility!=chipVisibility) {
            sourceChip.visibility=chipVisibility
            fitTitle()
        }
    }
    private fun sync(now:Long) {
        if (inFlight || now < readAt || now < waitSeek) return
        inFlight=true; readAt=now+if (options.enabled("eco")) 850 else 480
        val key=song.key
        val snapshot=song
        val queryLike=key.isNotEmpty() && now>=readLikeAt
        if (queryLike) readLikeAt=now+if (likedNow==null) 650L else 2000L
        val retryArtwork=artworkRetry.due(snapshot,now)
        if (retryArtwork) Yinli.requestArtwork(key)
        val epoch=uiSession
        val needDuration=duration<=0
        val bar=nativeSeek
        val approximate=if (bar!=null && bar.max>0) duration * bar.progress/bar.max else 0L
        worker.execute {
            transport.discover(now)
            val session=transport.sample(snapshot)
            // Resolve the heart once per sample. The session action can lag after a paused restore.
            val directLike=if (queryLike) Yinli.wasLiked(key) else null
            if (snapshot.acceptsArtwork(ArtworkSource.SESSION)) runCatching { transport.supplyCover(snapshot,retryArtwork) }
            val reading=runCatching { remote.position(needDuration) }.getOrNull()
            val speed=if (samples++ % 6==0) runCatching { remote.speed() }.getOrNull() else null
            val stamp=SystemClock.uptimeMillis()
            if (worker.isShutdown) return@execute
            post {
                inFlight=false
                if (!active || epoch!=uiSession || key!=song.key || key!=Yinli.track.key || stamp < waitSeek) return@post
                if (duration<=0) duration=reading?.second?.takeIf { it>0 } ?: session?.duration ?: 0
                val value=reading?.first?.takeIf { it>=0 && (duration<=0 || it<=duration+1000) } ?: session?.ms?.coerceIn(0,duration.coerceAtLeast(0)) ?: approximate
                if (speed!=null && speed in .25f..4f) rate=speed else if (reading==null && session!=null) rate=session.speed
                val wasPlaying=playing
                playing=session?.playing ?: (lastPos>=0 && value!=lastPos)
                val liked=favoriteState.resolve(key,directLike,if(Yinli.streamTrack(key)) null else session?.liked)
                if (liked!=likedNow) updateLike(liked)
                if (playing!=wasPlaying || lastPos<0) {
                    playingButton.setStatus(playing);floating.play.setStatus(playing)
                }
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
                refresh(); sync(now); checkMode(now)
                if (playing && lastPos>=0 && now-lastTick<1700 && lastClock>0) {
                    val elapsed=(now-lastClock).coerceIn(0L,240L)
                    val adjust=(correction*(elapsed/310f)).coerceIn(-.22f*elapsed,.22f*elapsed)
                    correction-=adjust
                    current=(current+(elapsed*rate+adjust).roundToInt().coerceAtLeast(0)).coerceIn(0,duration.coerceAtLeast(0))
                }
                lastClock=now
                if (preview==null && !thumbDown && duration>0) seek.progress=(current*seek.max/duration).toInt()
                if (current/1000!=previousSecond) { previousSecond=current/1000; leading.text=clock(current);trailing.text=clock(duration) }
                if (showingWords) {
                    if (!lyricPane.stageOnly) words.update(song.lines,current,playing && lastPos>=0)
                    lyricPane.sync(song,current,if (playing && lastPos>=0 && now-lastTick<1700) rate else 0f)
                } else if (options.enabled("breathing") && !options.enabled("eco")) {
                    val scale=if (playing) 1f+.014f*sin(now/1450f) else 1f
                    artwork.scaleX=scale;artwork.scaleY=scale
                }
                when {
                    !playing -> postDelayed(this,160L)
                    options.enabled("eco") -> postDelayed(this,95L)
                    lyricPane.stageOnly -> postDelayed(this,80L)
                    !showingWords -> postDelayed(this,48L)
                    words.reading -> postDelayed(this,100L)
                    words.style.renderer!=null -> postDelayed(this,32L)
                    else -> postOnAnimation(this)
                }
            } catch (e:Throwable) { GlassLog.e("player fallback",e); nativePage() }
        }
    }
    fun resumePanel() {
        if (active || worker.isShutdown) return
        // A resumed panel may have missed a track change or a seek. Never project the old clock.
        active=true;readAt=0;readLikeAt=0;modeCheck=0;lastClock=0;lastPos=-1;correction=0f
        artworkRetry.reset()
        Yinli.requestCurrent()
        transport.start()
        if (lastOrientation==null) orient(options.optInt("playerOrientation"))
        syncBars(refocus=true)
        requestApplyInsets(); post(tick)
    }
    fun pausePanel() { uiSession++;commandPending=false;active=false;bars.close();transport.stop(); removeCallbacks(holdSeek); removeCallbacks(tick);words.stop();lyricPane.reset() }
    override fun onDetachedFromWindow() {
        lyricPane.onStageChanged=null;pausePanel();lyricPane.dispose();sheet?.dismiss();sheet=null;worker.shutdownNow()
        priorOrientation?.let { old -> runCatching {
            if (!act.isDestroyed && !act.isFinishing && act.requestedOrientation==lastOrientation) act.requestedOrientation=old
        } }
        super.onDetachedFromWindow()
    }
}
