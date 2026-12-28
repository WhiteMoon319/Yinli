package io.github.whitemoon319.yinli

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import java.io.ByteArrayOutputStream
import android.net.Uri
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.Gravity
import android.widget.TextView
import android.webkit.*
import android.widget.FrameLayout
import android.widget.Toast
import com.hchen.superlyricapi.model.Line
import org.json.JSONStringer
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs
import kotlin.math.min

/** Convert the same already shifted lines used by the native list. The renderer accepts seconds. */
internal object FoliaInput {
    val tones=linkedMapOf("auto" to "跟随封面", "amber" to "琥珀", "ice" to "冰蓝", "violet" to "暮紫")
    val backgrounds=linkedMapOf("auto" to "自动", "fluid" to "封面流光", "geometric" to "几何",
        "monet" to "莫奈", "nomand" to "诺曼 · 网点", "ascii" to "诺曼 · 字符画",
        "latent" to "潜流", "sora" to "空 · 粒子", "solid" to "纯色")
    data class Palette(val base:Int,val text:Int,val sub:Int,val light:Int)
    private val amber=Palette(0xff101523.toInt(),0xfffff0d6.toInt(),0xffb9c6f5.toInt(),0xffffc768.toInt())
    private val ice=Palette(0xff0c1626.toInt(),0xffeefaff.toInt(),0xffc5def9.toInt(),0xff8beaff.toInt())
    private val violet=Palette(0xff1a1129.toInt(),0xfffcf2ff.toInt(),0xffeccbfc.toInt(),0xffffb5db.toInt())
    private fun hex(color:Int)="#"+(color and 0xffffff).toString(16).padStart(6,'0')
    fun followsCover(options:JSONObject)=options.enabled("dynamic") && options.txt("stageTone") !in listOf("amber","ice","violet")

    // Score hue families by area. A saturated logo or bright border should not recolour an entire song.
    // Called on the stage worker, never from a frame or layout callback.
    private fun dominant(cover:Bitmap):Int? {
        val sample=Bitmap.createScaledBitmap(cover,24,24,true)
        val pixels=IntArray(24*24)
        try {
            val readable=if (sample.config==Bitmap.Config.HARDWARE) sample.copy(Bitmap.Config.ARGB_8888,false) ?: return null else sample
            try { readable.getPixels(pixels,0,24,0,0,24,24) }
            finally { if(readable!==sample)readable.recycle() }
        } finally { if(sample!==cover)sample.recycle() }
        val weights=IntArray(12);val red=IntArray(12);val green=IntArray(12);val blue=IntArray(12)
        val hsv=FloatArray(3)
        var opaque=0;var gray=0;var chromatic=0
        for (pixel in pixels) {
            if (Color.alpha(pixel)<160) continue
            opaque++
            val r=Color.red(pixel);val g=Color.green(pixel);val b=Color.blue(pixel)
            gray+=(r*3+g*6+b)/10
            Color.colorToHSV(pixel,hsv)
            if (hsv[1]<.12f || hsv[2]<.10f) continue
            chromatic++
            val bin=((hsv[0]+15f)/30f).toInt()%12
            val weight=12+(8*hsv[1]+4*hsv[2]).toInt()
            weights[bin]+=weight;red[bin]+=r*weight;green[bin]+=g*weight;blue[bin]+=b*weight
        }
        if (opaque==0) return null
        if (chromatic*12<opaque) {
            val v=gray/opaque
            return Color.rgb(v,v,v)
        }
        val i=weights.indices.maxBy { weights[it] };val weight=weights[i]
        return Color.rgb(red[i]/weight,green[i]/weight,blue[i]/weight)
    }
    fun palette(options:JSONObject,cover:Bitmap?,accent:Int):Palette {
        when(options.txt("stageTone")) { "ice"->return ice;"violet"->return violet;"amber"->return amber }
        if (!options.enabled("dynamic") || cover==null || cover.isRecycled) return amber
        val color=runCatching { dominant(cover) }.getOrElse { if (cover.isRecycled) null else accent } ?: return amber
        val hsv=FloatArray(3);Color.colorToHSV(color,hsv)
        if (hsv[1]<.12f) {
            val v=19+(hsv[2]*28).toInt()
            return Palette(Color.rgb(v,v,v),0xfffafafa.toInt(),0xffdadada.toInt(),0xffe7e7e7.toInt())
        }
        // Keep text light and bound the maximum background channel, even on white or neon art.
        fun tint(s:Float,v:Float)=Color.HSVToColor(floatArrayOf(hsv[0],s,v))
        val saturation=hsv[1].coerceIn(.36f,.88f)
        return Palette(tint(saturation,.17f+.105f*hsv[2]),tint(saturation*.11f,1f),
            tint(saturation*.28f,.98f),tint(saturation*.66f,1f))
    }
    private fun picture(cover:Bitmap):String?=runCatching {
        val ratio=min(1f,384f/maxOf(cover.width,cover.height))
        val small=Bitmap.createScaledBitmap(cover,(cover.width*ratio).toInt().coerceAtLeast(1),
            (cover.height*ratio).toInt().coerceAtLeast(1),true)
        try {
            val bytes=ByteArrayOutputStream()
            check(small.compress(Bitmap.CompressFormat.JPEG,82,bytes) && bytes.size() in 1..196608)
            "data:image/jpeg;base64,"+Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP)
        } finally { if(small!==cover)small.recycle() }
    }.getOrNull()
    @JvmOverloads fun encode(mode:String, lines:List<Line>, duration:Long, seed:String, title:String, artist:String,
                            options:JSONObject=JSONObject(), cover:Bitmap?=null, accent:Int=0xffffc768.toInt(),album:String=""): String {
        require(lines.size in 1..1200)
        // Stream fields directly. A per-word JSONObject tree would live alongside the
        // original lines and the complete JSON string during large track changes.
        val out=JSONStringer().`object`().key("style").value(mode).key("seed").value(seed)
            .key("duration").value(duration/1000.0).key("title").value(title).key("artist").value(artist)
            .key("tone").value(options.txt("stageTone").takeIf { it in tones } ?: "auto")
            .key("album").value(album).key("background").value(options.txt("stageBackground").takeIf { it in backgrounds } ?: "auto")
        val colors=palette(options,cover,accent)
        out.key("palette").`object`().key("base").value(hex(colors.base)).key("text").value(hex(colors.text))
            .key("sub").value(hex(colors.sub)).key("light").value(hex(colors.light)).endObject()
        if (options.enabled("dynamic") && cover!=null && !cover.isRecycled) out.key("accent").value(hex(accent))
        if (cover!=null && !cover.isRecycled) picture(cover)?.let { out.key("coverUrl").value(it) }
        val trans=options.enabled("trans");val roma=options.enabled("roma")
        out.key("lines").array()
        fun word(text:String,start:Long,end:Long) {
            out.`object`().key("text").value(text).key("startTime").value(start/1000.0)
                .key("endTime").value(end/1000.0).endObject()
        }
        var total=0
        var wordChars=0
        var subtitleChars=0
        var count=0
        for (l in LyricProjection.rows(lines)) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val text=l.text.orEmpty()
            val (translation,romanization)=LyricProjection.subtitles(l,trans,roma)
            require(translation.length<=600 && romanization.length<=600)
            total+=text.length
            subtitleChars+=translation.length+romanization.length
            require(subtitleChars<=120000)
            val words=l.words.orEmpty()
            require(total<=60000 && text.length<=600 && words.size<=600)
            val from=l.start.coerceAtLeast(0L)
            val to=l.end.coerceAtLeast(from+1)
            out.`object`().key("id").value((count++).toString()).key("fullText").value(text)
            if(translation.isNotEmpty())out.key("translation").value(translation)
            if(romanization.isNotEmpty())out.key("romanization").value(romanization)
            out.key("startTime").value(from/1000.0).key("endTime").value(to/1000.0).key("words").array()
            val clock=WordTimeline(l,FloatArray(0))
            var sentence=true
            for ((i,w) in words.withIndex()) {
                val token=w.text.orEmpty()
                if (token.isEmpty()) continue
                require(token.length<=600)
                wordChars+=token.length
                require(wordChars<=60000)
                val start=clock.start(i).coerceIn(from,to-1)
                word(token,start,clock.end(i).coerceIn(start+1,to))
                sentence=false
            }
            if (sentence) word(text,from,to)
            out.endArray().key("sentenceTimed").value(sentence).endObject()
        }
        require(count>0)
        return out.endArray().endObject().toString()
    }
}

/** Offline-only origin. The host's WebView has no file access, external navigation or JS interfaces. */
private const val ORIGIN="https://yinli-stage.invalid/"
private val stageChunk=Regex("chunk-[A-Z0-9]{8}\\.js")
private val stageMedia=Regex("media-[A-Z0-9]{8}\\.(png|fpx)")
internal fun stageAsset(name:String)=name=="index.html" || name=="stage.js" || name=="nebbia-strokes.bin" ||
    stageChunk.matches(name) || stageMedia.matches(name)
private class StageClient(private val ready:()->Unit, private val lost:()->Unit): WebViewClient() {
    override fun shouldOverrideUrlLoading(view:WebView, request:WebResourceRequest)=true
    override fun shouldInterceptRequest(view:WebView, request:WebResourceRequest):WebResourceResponse {
        val url=request.url.toString()
        val name=url.removePrefix(ORIGIN)
        if (url.startsWith(ORIGIN) && request.method=="GET") {
            val stream=StagePack.open(name)
            if (stream!=null) {
                val mime=when(name.substringAfterLast('.')) {
                    "html" -> "text/html"
                    "js" -> "application/javascript"
                    "png" -> "image/png"
                    else -> "application/octet-stream"
                }
                val encoding=if (name.endsWith(".html") || name.endsWith(".js")) "UTF-8" else null
                return WebResourceResponse(mime,encoding,200,"OK",mapOf("Cache-Control" to "no-store"),stream)
            }
        }
        return WebResourceResponse("text/plain","UTF-8",404,"Not Found",emptyMap(),ByteArrayInputStream(byteArrayOf()))
    }
    override fun onPageFinished(view:WebView,url:String) { if (url==ORIGIN+"index.html") ready() }
    override fun onRenderProcessGone(view:WebView,detail:RenderProcessGoneDetail):Boolean { lost();return true }
}

/** Portrait can show a list below the stage. Landscape hands the entire pane to one renderer. */
internal class FoliaPane(ctx:Context, val words:LyricsCanvas, private val options:JSONObject, private val webStill:Boolean=false): FrameLayout(ctx) {
    private var web:WebView?=null
    private var still:FoliaStill?=null
    private var lines:List<Line>?=null
    private var cover:Bitmap?=null
    private var inset=12
    private var engine=""
    private var songKey=""
    private val modules=mutableSetOf<String>()
    private var retired=0
    private var nextThermalCheck=0L
    private var frameLimit=60
    private var polling=false
    private val power=ctx.getSystemService(PowerManager::class.java)
    private val releaseHidden=Runnable {
        if (hidden && words.reading) {
            reset()
            if (preview) Log.i("YinliStage","released during full lyrics")
        }
    }
    private var loaded=false
    private var ready=false
    private var pendingTimeline:String?=null
    private var pendingSelect=false
    private var launched=false
    private var position=0L
    private var rate=0f
    private var generation=0L
    private var lastPosition=0L
    private var lastRate=-1f
    private var lastSend=0L
    private var lastCheck=0L
    private var since=0L
    private var task:Future<*>?=null
    private var hidden=false
    private val preview=ctx.packageName!="com.tencent.qqmusic"
    private val worker=Executors.newSingleThreadExecutor { r->Thread(r,"YinliStage").apply {isDaemon=true} }
    private var lastPack:StagePack.State?=null
    private var packDialog:android.app.AlertDialog?=null
    private val loading=TextView(ctx).apply {
        textSize=12f;setTextColor(0xfff5dfb8.toInt());setBackgroundColor(0xdc101523.toInt())
        setPadding(dp(10),dp(5),dp(10),dp(5));visibility=GONE
    }
    init {
        addView(words,LayoutParams(-1,-1))
        addView(loading,LayoutParams(-2,-2,Gravity.TOP or Gravity.END))
    }

    private val packageSize=String.format(java.util.Locale.ROOT,"%.2f MiB",FoliaPackSpec.SIZE/1048576.0)
    fun managePack() {
        if (!isAttachedToWindow) return
        StagePack.prepare(context)
        val ready=StagePack.state==StagePack.State.READY
        val place=if (preview) "音璃预览" else "QQ 音乐"
        if (StagePack.busy()) {
            Toast.makeText(context,"正在处理 Folia 资源包…",Toast.LENGTH_SHORT).show();return
        }
        packDialog?.dismiss()
        if (!ready && stageTag.isEmpty()) { confirmImport();return }
        val message=if (ready) "已校验并保存在$place 的私有目录。删除后仍可使用静止和原生歌词。"
            else "从 GitHub 下载约 $packageSize，或从本机导入。校验后仅保存在$place 的私有目录。静止和原生歌词无需资源包。"
        packDialog=android.app.AlertDialog.Builder(context).setTitle("Folia 舞台资源包").setMessage(message)
            .setPositiveButton(if (ready) "删除本地包" else "下载") { _,_->
                if (ready) reset()
                StagePack.runJob(context,if (ready) StagePack.State.DELETING else StagePack.State.FETCHING)
            }.apply {
                if (!ready) setNeutralButton("本机导入") { _,_-> confirmImport() }
            }.setNegativeButton("取消",null).show()
    }
    private fun confirmImport() {
        if (!isAttachedToWindow || StagePack.busy()) return
        val path="Android/data/${context.packageName}/files/${FoliaPackSpec.NAME}"
        packDialog=android.app.AlertDialog.Builder(context).setTitle("导入 Folia 资源包")
            .setMessage("请将配套的舞台 ZIP（$packageSize）原样放到以下位置。校验后仅缓存到当前应用，保留原件。\n\n$path")
            .setPositiveButton("校验并导入") { _,_ -> StagePack.runJob(context,StagePack.State.IMPORTING) }
            .setNegativeButton("取消",null).show()
    }
    private fun packReady():Boolean {
        StagePack.prepare(context)
        val status=StagePack.state
        if (status==StagePack.State.READY) {
            if (lastPack!=null) { loading.setOnClickListener(null);loading.isClickable=false;lastPack=null }
            return true
        }
        if (web!=null || still!=null || lines!=null) reset()
        if (lastPack!=status || loading.visibility!=VISIBLE) {
            lastPack=status
            loading.text=when (status) {
                StagePack.State.MISSING -> if (stageTag.isEmpty()) "导入 Folia 舞台 · $packageSize" else "下载 Folia 舞台 · $packageSize"
                StagePack.State.FETCHING -> "正在下载 Folia 舞台…"
                StagePack.State.IMPORTING -> "正在校验本机资源包…"
                StagePack.State.FAILED -> "舞台不可用 · 重试或导入"
                else -> "正在检查资源包…"
            }
            loading.setOnClickListener { managePack() }
            loading.visibility=VISIBLE
        }
        return false
    }
    fun reset() {
        removeCallbacks(releaseHidden)
        modules.clear();cover=null;retired=0;songKey="";polling=false
        loading.visibility=GONE;loading.setOnClickListener(null);lastPack=null
        generation++; task?.cancel(true);task=null
        loaded=false;launched=false;ready=false;pendingTimeline=null;pendingSelect=false;lines=null;engine=""
        lastSend=0L;lastRate=-1f;lastCheck=0L;hidden=false
        still?.let { removeView(it) };still=null
        val old=web;web=null
        if (old!=null) {
            removeView(old)
            runCatching { old.destroy() }
        }
        split(false)
    }
    var stageOnly=false
        private set
    var onStageChanged:(()->Unit)?=null
    private var landscape=false
    private var allowStage=true
    fun presentation(wide:Boolean,allow:Boolean) {
        if (wide==landscape && allowStage==allow) return
        landscape=wide;allowStage=allow
        if (!allow) reset() else split(ready && !words.reading)
    }
    private fun split(show:Boolean) {
        val pane:View?=still ?: web
        val exclusive=landscape && show && pane!=null
        val compact=height<dp(350)
        val stageHeight=if (landscape) LayoutParams.MATCH_PARENT else
            min((height*(if (compact) .46f else .56f)).toInt(),height-dp(if(compact) 120 else 185)).coerceAtLeast(0)
        if (pane!=null) {
            val params=pane.layoutParams as LayoutParams
            if (params.height!=stageHeight && stageHeight!=0) { params.height=stageHeight;pane.layoutParams=params }
            pane.alpha=if (show) 1f else 0f
        }
        val top=if (show && !landscape) stageHeight+dp(4) else 0
        val p=words.layoutParams as LayoutParams
        if (p.topMargin!=top) { p.topMargin=top;words.layoutParams=p }
        if (stageOnly!=exclusive) {
            stageOnly=exclusive
            if (exclusive) words.suspendDrawing()
            words.visibility=if (exclusive) GONE else VISIBLE
            onStageChanged?.invoke()
        }
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
        super.onSizeChanged(w,h,oldw,oldh)
        split(ready && !words.reading)
    }
    private fun fallback(reason:String) {
        val current=engine
        val oldLines=lines
        val key=songKey
        val savedCover=cover
        reset();cover=savedCover;lines=oldLines;engine=current;songKey=key
        Log.w("YinliStage","$current fallback $reason")
        Toast.makeText(context,"舞台暂不可用，已保留完整歌词",Toast.LENGTH_SHORT).show()
    }
    @SuppressLint("SetJavaScriptEnabled")
    private fun createPage() {
        val v=WebView(context);web=v
        v.alpha=0f;v.setBackgroundColor(Color.rgb(16,21,35))
        v.isVerticalScrollBarEnabled=false;v.isHorizontalScrollBarEnabled=false
        v.isFocusable=false;v.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        v.settings.apply {
            javaScriptEnabled=true;allowFileAccess=false;allowContentAccess=false
            blockNetworkLoads=true;domStorageEnabled=false
            mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture=true;setSupportZoom(false)
        }
        v.webViewClient=StageClient({
            if (web===v) { loaded=true;startWhenReady() }
        },{ if (web===v) fallback("renderer lost") })
        addView(v,0,LayoutParams(-1,dp(160)))
        split(false)
        v.loadUrl(ORIGIN+"index.html")
    }

    private fun limit(now:Long):Int {
        nextThermalCheck=now+5000L
        val status=runCatching { power?.currentThermalStatus }.getOrNull() ?: 0
        return if (status>=PowerManager.THERMAL_STATUS_SEVERE) 30 else 60
    }

    private fun colorStill(view:FoliaStill,track:Track) {
        cover=track.cover
        task?.cancel(true);task=null
        if (track.cover==null || !FoliaInput.followsCover(options)) {
            view.colors(FoliaInput.palette(options,null,track.accent));return
        }
        val id=generation
        task=worker.submit {
            val palette=FoliaInput.palette(options,track.cover,track.accent)
            post {
                if (generation==id && still===view && songKey==track.key && cover===track.cover) view.colors(palette)
            }
        }
    }
    private fun begin(mode:String,track:Track) {
        val useNative=mode=="still" && !webStill
        // Never overlap an async renderer construction with the next one. Limit accumulated
        // JS modules and GPU contexts, and release the whole page on every native transition.
        val reuse=!useNative && ready && web!=null && retired<12 && (mode in modules || modules.size<5)
        val sameSong=reuse && lines===track.lines && songKey==track.key && cover===track.cover
        if (reuse) {
            retired++;generation++;polling=false
            ready=false;launched=false;lastRate=-1f;lastCheck=0L
            if (!sameSong) web?.evaluateJavascript("window.YinliStage.stop()",null)
        } else reset()
        lines=track.lines;engine=mode;songKey=track.key;cover=track.cover
        if (useNative) {
            val view=FoliaStill(context,track.lines,options.enabled("trans"),options.enabled("roma"))
            still=view;addView(view,0,LayoutParams(-1,dp(160)))
            colorStill(view,track)
            ready=true;split(true)
            view.post { if (still===view) Log.i("YinliStage","native still ${view.width}x${view.height}") }
            return
        }
        val id=generation
        since=SystemClock.uptimeMillis()
        if (since>=nextThermalCheck) frameLimit=limit(since)
        modules.add(mode)
        loading.text="正在加载 ${words.style.title.substringAfter("· ")}…"
        loading.visibility=VISIBLE
        if (!reuse) createPage() else split(false)
        if (sameSong) {
            // The page owns a parsed timeline. Only send an enum value when the style changes.
            pendingSelect=true
            startWhenReady()
            return
        }
        task=worker.submit {
            val data=runCatching {
                FoliaInput.encode(mode,track.lines,track.duration,track.key,track.title,track.artist,options,track.cover,track.accent,track.album)
            }.getOrNull()
            post {
                if (generation==id) {
                    if (data==null) fallback("timeline") else { pendingTimeline=data;startWhenReady() }
                }
            }
        }
    }
    private fun startWhenReady() {
        val v=web ?: return
        val timeline=pendingTimeline
        if (!loaded || launched || (timeline==null && !pendingSelect)) return
        launched=true;pendingTimeline=null;pendingSelect=false
        val id=generation
        lastPosition=position;lastRate=rate;lastSend=SystemClock.uptimeMillis()
        // Only clock values and a style enum go through the script compiler. Send a full
        // timeline once as data, addressed to our exact local origin, after clock setup.
        val select=if (timeline==null) "a.select(${JSONObject.quote(engine)})" else ""
        v.evaluateJavascript("(()=>{const a=window.YinliStage;if(!a)return false;a.inset($inset);a.limit($frameLimit);a.clock($position,$rate);$select;return true})()") {
            if (id!=generation || web!==v) return@evaluateJavascript
            if (it!="true") fallback("bootstrap")
            else if (timeline!=null) runCatching {
                v.postWebMessage(WebMessage(timeline), Uri.parse(ORIGIN))
            }.onFailure { fallback("timeline message") }
        }
    }
    fun subtitleInset(pixels:Int) {
        val value=(pixels/resources.displayMetrics.density).toInt().coerceAtLeast(12)
        if (value==inset) return
        inset=value
        if (launched && !hidden) web?.evaluateJavascript("window.YinliStage?.inset($value)",null)
    }
    fun sync(track:Track,ms:Long,playRate:Float) {
        val mode=words.style.renderer
        if (!allowStage || mode==null || track.lines.isEmpty() || height<dp(if (landscape) 150 else 245) || (!preview && options.enabled("eco"))) {
            if (web!=null || still!=null || lines!=null || lastPack!=null) reset()
            return
        }
        if (mode!="still" || webStill) {
            if (!words.reading && !packReady()) return
            if (words.reading && lastPack!=null) loading.visibility=GONE
        }
        position=ms.coerceAtLeast(0)
        rate=playRate
        val changed=lines!==track.lines || engine!=mode || songKey!=track.key || (mode!="still" || webStill) && cover!==track.cover
        if (words.reading) {
            if (changed || !ready) {
                if (lines!=null && (changed || web!=null)) reset()
            } else if (!hidden) {
                hidden=true;split(false)
                web?.let {
                    it.evaluateJavascript("window.YinliStage.clock($position,0)",null)
                    it.visibility=INVISIBLE;it.onPause()
                    postDelayed(releaseHidden,12_000L)
                }
            }
            return
        }
        if (hidden) {
            removeCallbacks(releaseHidden);hidden=false
            web?.let { it.onResume();it.visibility=VISIBLE;it.evaluateJavascript("window.YinliStage?.inset($inset)",null) }
            lastRate=-1f;lastCheck=0L
            if (!changed) split(ready)
        }
        if (changed) runCatching { begin(mode,track) }.onFailure { fallback(it.javaClass.simpleName) }
        still?.let { view ->
            if(cover!==track.cover)colorStill(view,track)
            view.showAt(position)
        }
        val v=web ?: return
        val now=SystemClock.uptimeMillis()
        if (!ready && now-since>30000L) { fallback("timeout");return }
        if (!launched || polling) return
        val expected=lastPosition+((now-lastSend)*lastRate).toLong()
        val send=lastRate!=rate || abs(position-expected)>(if (rate==0f) 0L else 100L) ||
            (rate>0f && now-lastSend>=1000L)
        // No steady-state bridge traffic while paused. Check for errors on a clock message.
        val check=if (ready) send && now-lastCheck>=2000L else now-lastCheck>=75L
        if (!send && !check) return
        var code=""
        if (send) {
            if (now>=nextThermalCheck) {
                val cap=limit(now)
                if (cap!=frameLimit) { frameLimit=cap;code="window.YinliStage.limit($cap);" }
            }
            code+="window.YinliStage.clock($position,$rate);"
            lastPosition=position;lastRate=rate;lastSend=now
        }
        if (check) {
            lastCheck=now;polling=true
            val id=generation
            v.evaluateJavascript(code+"window.YinliStage.state") { state ->
                if (generation!=id) return@evaluateJavascript
                polling=false
                when(state) {
                    "\"ready\"" -> if (!ready) {
                        polling=true
                        v.postVisualStateCallback(id,object:WebView.VisualStateCallback() {
                            override fun onComplete(requestId:Long) {
                                if (requestId!=generation || web!==v || engine!=mode || songKey!=track.key || lines!==track.lines) return
                                polling=false;ready=true;loading.visibility=GONE;split(!words.reading)
                                Log.i("YinliStage","ready $mode ${v.width}x${v.height} in ${SystemClock.uptimeMillis()-since}ms reuse=$retired cap=$frameLimit")
                            }
                        })
                    }
                    "\"failed\"", "null" -> fallback("renderer")
                }
            }
        } else v.evaluateJavascript(code,null)
    }
    fun dispose() { packDialog?.dismiss();packDialog=null;reset();worker.shutdownNow() }
}
