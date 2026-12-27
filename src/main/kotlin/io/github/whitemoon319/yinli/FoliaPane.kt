package io.github.whitemoon319.yinli

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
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
    fun encode(mode:String, lines:List<Line>, duration:Long, seed:String, title:String, artist:String): String {
        require(lines.size in 1..1200)
        // Stream fields directly. A per-word JSONObject tree would live alongside the
        // original lines and the complete JSON string during large track changes.
        val out=JSONStringer().`object`().key("style").value(mode).key("seed").value(seed)
            .key("duration").value(duration/1000.0).key("title").value(title).key("artist").value(artist)
            .key("lines").array()
        fun word(text:String,start:Long,end:Long) {
            out.`object`().key("text").value(text).key("startTime").value(start/1000.0)
                .key("endTime").value(end/1000.0).endObject()
        }
        var total=0
        var count=0
        for (l in lines.sortedBy { it.start }) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            val text=l.text.orEmpty()
            if (text.isBlank()) continue
            total+=text.length
            val words=l.words.orEmpty()
            require(total<=60000 && text.length<=600 && words.size<=600)
            val from=l.start.coerceAtLeast(0L)
            val to=l.end.coerceAtLeast(from+1)
            out.`object`().key("id").value((count++).toString()).key("fullText").value(text)
                .key("startTime").value(from/1000.0).key("endTime").value(to/1000.0).key("words").array()
            val relative=words.isNotEmpty() && words.first().start<from && words.first().start<250 && words.last().end<=to-from+100
            val base=if (relative) from else 0L
            var cursor=from
            var sentence=true
            for (w in words) {
                val token=w.text.orEmpty()
                if (token.isEmpty()) continue
                val start=(w.start+base).coerceIn(cursor,to-1)
                val end=(w.end+base).coerceIn(start+1,to)
                word(token,start,end)
                sentence=false
                cursor=start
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

    fun managePack() {
        if (!isAttachedToWindow) return
        StagePack.prepare(context)
        val ready=StagePack.state==StagePack.State.READY
        val place=if (preview) "音璃预览" else "QQ 音乐"
        if (StagePack.busy()) {
            Toast.makeText(context,"正在处理 Folia 资源包…",Toast.LENGTH_SHORT).show();return
        }
        packDialog?.dismiss()
        val message=if (ready) "已校验并保存在$place 的私有目录。删除后仍可使用静止和原生歌词。"
            else "从 GitHub 下载约 6.33 MiB，或从本机导入。校验后仅保存在$place 的私有目录。静止和原生歌词无需资源包。"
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
            .setMessage("请将原始 ZIP 放在内部共享存储的以下位置。只读取这个文件，导入后保留原件。\n\n$path")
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
                StagePack.State.MISSING -> "下载 Folia 舞台 · 6.33 MiB"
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
        modules.clear();retired=0;songKey="";polling=false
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
        reset();lines=oldLines;engine=current;songKey=key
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

    private fun begin(mode:String,track:Track) {
        val useNative=mode=="still" && !webStill
        // Never overlap an async renderer construction with the next one. Limit accumulated
        // JS modules and GPU contexts, and release the whole page on every native transition.
        val reuse=!useNative && ready && web!=null && retired<12 && (mode in modules || modules.size<5)
        val sameSong=reuse && lines===track.lines && songKey==track.key
        if (reuse) {
            retired++;generation++;polling=false
            ready=false;launched=false;lastRate=-1f;lastCheck=0L
            if (!sameSong) web?.evaluateJavascript("window.YinliStage.stop()",null)
        } else reset()
        lines=track.lines;engine=mode;songKey=track.key
        if (useNative) {
            val view=FoliaStill(context,track.lines,options.enabled("trans"))
            still=view;addView(view,0,LayoutParams(-1,dp(160)))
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
                FoliaInput.encode(mode,track.lines,track.duration,track.key,track.title,track.artist)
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
        v.evaluateJavascript("(()=>{const a=window.YinliStage;if(!a)return false;a.limit($frameLimit);a.clock($position,$rate);$select;return true})()") {
            if (id!=generation || web!==v) return@evaluateJavascript
            if (it!="true") fallback("bootstrap")
            else if (timeline!=null) runCatching {
                v.postWebMessage(WebMessage(timeline), Uri.parse(ORIGIN))
            }.onFailure { fallback("timeline message") }
        }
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
        val changed=lines!==track.lines || engine!=mode || songKey!=track.key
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
            web?.let { it.onResume();it.visibility=VISIBLE }
            lastRate=-1f;lastCheck=0L
            if (!changed) split(ready)
        }
        if (changed) runCatching { begin(mode,track) }.onFailure { fallback(it.javaClass.simpleName) }
        still?.showAt(position)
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
                        ready=true;loading.visibility=GONE;split(!words.reading)
                        Log.i("YinliStage","ready $mode ${v.width}x${v.height} in ${SystemClock.uptimeMillis()-since}ms reuse=$retired cap=$frameLimit")
                    }
                    "\"failed\"", "null" -> fallback("renderer")
                }
            }
        } else v.evaluateJavascript(code,null)
    }
    fun dispose() { packDialog?.dismiss();packDialog=null;reset();worker.shutdownNow() }
}
