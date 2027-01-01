package io.github.whitemoon319.yinli

import android.app.Activity
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.browse.MediaBrowser
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.widget.Toast
import io.github.huleixin.tingyu.resolver.SourceResolution
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/** The catalog identifier is never submitted as a QQ song identifier. */
internal object CatalogPlayer {
    const val ALLOW="cloudLibraryPlayback"
    const val PROVIDER="com.netease.cloudmusic"
    private val main=Handler(Looper.getMainLooper())
    private val worker=Executors.newSingleThreadExecutor { Thread(it,"YinliSource").apply {isDaemon=true} }
    private val ticket=AtomicLong()
    private var cancel:(()->Unit)?=null
    private var lookup:CloudApi.Lookup?=null
    private const val ROOT="yinli-library"
    private val warming=java.util.concurrent.atomic.AtomicBoolean()
    fun warm(ctx:Context) {
        if(worker.isShutdown || !warming.compareAndSet(false,true)) return
        worker.execute { try { runCatching { ServiceProbe.supported(ctx) } } finally { warming.set(false) } }
    }
    fun stop(shutdown:Boolean=false) {
        ticket.incrementAndGet()
        lookup?.cancel();lookup=null
        cancel?.invoke();cancel=null
        if(shutdown) worker.shutdownNow()
    }
    private val selected=android.util.LruCache<String,Boolean>(500)
    fun isCurrent(song:Track)=selected.get(song.key)==true
    fun owned(path:String?)=path?.contains("/$ROOT/")==true && File(path).name.startsWith("ne-")
    fun open(activity:Activity,song:CatalogSong,active:()->Boolean,likeOnly:Boolean=false, transfer:CloudTransfer?=null,
             favorite: SyncedFavorite.Binding? = null) {
        if (transfer != null && !transfer.matches(song.id.toLongOrNull(), song.ms)) return
        if(!active() || song.id.toLongOrNull()?.let { it>0 }!=true) return
        if(!Yinli.enabled(ALLOW)) {
            Toast.makeText(activity,"请先到音璃「音源与缓存」开启 QQ 内播放",Toast.LENGTH_LONG).show();return
        }
        stop()
        val request=ticket.get()
        val pending=CloudApi.Lookup()
        lookup=pending
        val ctx=activity.applicationContext
        val started=SystemClock.elapsedRealtime()
        fun current()=(transfer == null || active() && activity.hasWindowFocus()) && request==ticket.get() && !Yinli.stopped && Yinli.enabled(ALLOW) && Yinli.enabled(CatalogSearch.OPT) &&
            !activity.isFinishing && !activity.isDestroyed && SystemClock.elapsedRealtime()-started<50000L
        fun show(message:String) { if(current()) Toast.makeText(activity,message,Toast.LENGTH_LONG).show() }
        val path=File(ctx.cacheDir,ROOT)
        val stem="ne-local-"+keyFor("netease:${song.id}")
        fun play(location:String) {
            if(!current() || !active()) return
            if(likeOnly) {
                worker.execute {
                    val result=runCatching {
                        val model=ctx.classLoader.loadClass(requireNotNull(Yinli.targets()?.songInfoClass))
                        val obj=CatalogQueue.localSong(model,song,location)
                        CatalogFavorite.submit(ctx,obj,null,true,::current)
                    }.getOrDefault(CatalogFavorite.Result.UNKNOWN)
                    main.post { show(result.message) }
                }
                return
            }
            worker.execute {
                val msg=runCatching {
                    if(!ServiceProbe.supported(ctx)) "当前 QQ 音乐版本不支持队列接入"
                    else {
                        CatalogQueue.play(ctx.classLoader, location, song, { key -> selected.put(key, true) },
                            transfer?.takeIf { it.position > 0 }?.let { entry ->
                                { guard: () -> Boolean -> TransferPlayback.seek(ctx, entry, guard) }
                            }) { current() && activity.hasWindowFocus() }
                    }
                }.getOrElse { GlassLog.w("catalog queue ${it.javaClass.simpleName}");"无法确认播放结果，请检查 QQ 队列" }
                GlassLog.i("catalog queue totalMs=${SystemClock.elapsedRealtime()-started}")
                main.post { if(msg!="已向 QQ 音乐发送播放请求") show(msg) }
            }
        }
        fun source(result:SourceResolution,hint:String) {
            if(!current() || !active()) return
            worker.execute {
                // Provider grants are rechecked on each tap. Pass an authorized content URI
                // directly to QQ; never turn an online entitlement into a persistent download.
                val content=if(result.ok()) runCatching {
                    val uri=Uri.parse(result.url)
                    if(uri.scheme!="content") return@runCatching null
                    val meta=MediaMetadataRetriever()
                    try {
                        meta.setDataSource(ctx,uri)
                        val ms=meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        result.url.takeIf { song.ms>0 && ms!=null && abs(ms-song.ms)<=1000L &&
                            meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)=="yes" }
                    } finally { meta.release() }
                }.getOrNull() else null
                val location=content ?: runCatching {
                    val local=local(ctx,song) ?: return@runCatching null
                    if(!current()) return@runCatching null
                    val name=stem+"-"+keyFor(local.toString()).take(10)
                    val cached=path.listFiles()?.singleOrNull { it.nameWithoutExtension==name && it.isFile && it.length()>0 }
                    (cached ?: materialize(ctx,local,path,name,song,::current))?.canonicalPath
                }.getOrElse { GlassLog.w("catalog read ${it.javaClass.simpleName}");null }
                main.post {
                    if(!current() || !active()) return@post
                    if(location!=null) {
                        GlassLog.i("catalog source="+if(content!=null) "library" else "local")
                        play(location)
                    } else show(hint.ifEmpty { "未找到完整音频或本机同版歌曲" })
                }
            }
        }
        val resolved=java.util.concurrent.atomic.AtomicBoolean()
        main.postDelayed({ if(!resolved.get() && current()) show("正在获取播放地址…") },900)
        worker.execute {
            if(!current()) return@execute
            var hint=""
            val location=try {
                val a=CloudSession.get(ctx)
                if(a==null) {
                    hint="请到 QQ 音乐设置 → 音璃设置 → 音源与缓存，登录网易云音乐";null
                } else if(current() && ServiceProbe.supported(ctx)) {
                    val quality=Yinli.config.txt("cloudQuality","high")
                    val existing=CloudSession.reusable(ctx,a,song,quality)
                    if(existing!=null) {
                        GlassLog.i("catalog ticket reused")
                        existing
                    } else {
                    val link=try { CloudApi.source(ctx,a.token,song.id,song.ms,quality,pending,::current) }
                    catch(_:CloudApi.LoginRequired) {
                        if(current() && CloudApi.verify(ctx,a.token)==0L && current() && CloudSession.get(ctx)?.tag==a.tag) {
                            CloudSession.clear(ctx);hint="登录已失效，请到音璃设置重新扫码"
                        } else hint="暂时无法确认登录状态，请稍后重试"
                        null
                    }
                    if(link!=null && current()) CloudSession.prepare(ctx,a,song,link,quality)
                    else { if(hint.isEmpty()) hint="当前账号未取得完整音频，可能仅限试听或需要会员";null }
                    }
                } else {
                    hint = ServiceProbe.compatibility(ctx).label
                    null
                }
            } catch(e:Exception) {
                if(!current()) return@execute
                GlassLog.w("catalog resolve ${e.javaClass.simpleName}");hint="无法连接曲库或读取会话，请在音璃设置检查登录";null }
            val linked = if (favorite != null && transfer != null && location != null && current()) {
                runCatching { FavoriteLinks.connect(ctx, favorite.keys, transfer, location, ::current) }
                    .onFailure { GlassLog.w("favorite link failed ${it.javaClass.simpleName}") }.getOrDefault(false)
            } else false
            main.post {
                if(lookup===pending) lookup=null
                resolved.set(true)
                if(!current() || !active()) return@post
                if (location != null) {
                    GlassLog.i("catalog source=stream readyMs=${SystemClock.elapsedRealtime()-started}")
                    // Resume the original list click once the actual row has a local stream.
                    // Do not append a second SongInfo after QQ has accepted its own click.
                    if (linked && favorite != null && favorite.resume(location)) return@post
                    play(location)
                }
                else if(transfer != null) show(hint.ifEmpty { "无法确认该版本的播放权限" })
                else if(likeOnly) show(hint.ifEmpty { "当前版本无法加入我喜欢" })
                else connect(ctx,song) { result -> source(result,hint) }
            }
        }
    }
    /** Android library API only. No external activity, copied session or remote audio URL. */
    private fun connect(ctx:Context,song:CatalogSong,done:(SourceResolution)->Unit) {
        var client:MediaBrowser?=null
        var finished=false
        lateinit var timer:Runnable
        fun finish(result:SourceResolution?) {
            if(finished) return
            finished=true;main.removeCallbacks(timer);cancel=null
            runCatching { client?.disconnect() }
            if(result!=null) {
                GlassLog.i("catalog library ${result.status} ${result.reason}")
                done(result)
            }
        }
        timer=Runnable { finish(SourceResolution.failure("timeout")) }
        cancel={finish(null)}
        main.postDelayed(timer,3000)
        val connection=object:MediaBrowser.ConnectionCallback() {
            override fun onConnectionFailed()=finish(SourceResolution.unsupported("unavailable"))
            override fun onConnectionSuspended()=finish(SourceResolution.failure("disconnected"))
            override fun onConnected() {
                if(finished) return
                runCatching {
                    client?.getItem(song.id,object:MediaBrowser.ItemCallback() {
                        override fun onError(mediaId:String)=finish(SourceResolution.unsupported("item"))
                        override fun onItemLoaded(item:MediaBrowser.MediaItem?) {
                            if(finished) return
                            val uri=item?.description?.mediaUri
                            val allowed=runCatching {
                                item!=null && item.isPlayable && item.mediaId==song.id && uri?.scheme=="content" &&
                                    ctx.packageManager.resolveContentProvider(requireNotNull(uri.authority),0)?.packageName==PROVIDER
                            }.getOrDefault(false)
                            finish(if(allowed) SourceResolution.okDirect(uri.toString(),"library",System.currentTimeMillis())
                                else SourceResolution.unsupported("no-readable-item"))
                        }
                    })
                }.onFailure { finish(SourceResolution.unsupported("item")) }
            }
        }
        runCatching {
            client=MediaBrowser(ctx,ComponentName(PROVIDER,"$PROVIDER.module.ucar.UCarService"),connection,null)
            client.connect()
        }.onFailure { finish(SourceResolution.unsupported("service")) }
    }
    fun agrees(song:CatalogSong,title:String,artists:String,album:String,duration:Long):Boolean {
        if(song.ms<=0 || duration<=0 || abs(duration-song.ms)>1000L || artists.isBlank() || album.isBlank()) return false
        fun clean(v:String)=java.text.Normalizer.normalize(v,java.text.Normalizer.Form.NFKC).trim().lowercase().replace(Regex("\\s+")," ")
        if(clean(song.title)!=clean(title) || clean(song.album)!=clean(album) || song.artists.isEmpty()) return false
        return song.artists.map(::clean).sorted()==artists.split(Regex("[/、;&；,，]" )).map(::clean).sorted()
    }
    private fun local(ctx:Context,song:CatalogSong):Uri? {
        val base=MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection=arrayOf("_id","title","artist","album","duration")
        var found:Uri?=null
        ctx.contentResolver.query(base,projection,"title = ? AND is_music != 0 AND is_pending = 0",arrayOf(song.title),null)?.use { cursor ->
            while(cursor.moveToNext()) {
                if(!agrees(song,cursor.getString(1).orEmpty(),cursor.getString(2).orEmpty(),cursor.getString(3).orEmpty(),cursor.getLong(4))) continue
                if(found!=null) return null
                found=ContentUris.withAppendedId(base,cursor.getLong(0))
            }
        }
        return found
    }
    private fun materialize(ctx:Context,uri:Uri,root:File,stem:String,song:CatalogSong,current:()->Boolean):File? {
        if(uri.scheme!="content") return null
        val type=ctx.contentResolver.getType(uri)
        val ext=when(type) { "audio/mpeg","audio/mp3"->"mp3";"audio/flac","audio/x-flac"->"flac";"audio/mp4","audio/x-m4a"->"m4a";"audio/wav","audio/x-wav"->"wav";else->return null }
        if(!root.isDirectory && !root.mkdirs()) return null
        val limit=150L*1024*1024
        val room=minOf(limit,root.usableSpace-limit,512L*1024*1024-(root.listFiles()?.sumOf { it.length() } ?: 0L))
        if(room<=0) return null
        val temp=File.createTempFile("in-",".part",root)
        try {
            var size=0L
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val bytes=ByteArray(65536)
                    while(current()) {
                        val n=input.read(bytes);if(n<0) break
                        size+=n;if(n==0 || size>room) return null
                        output.write(bytes,0,n)
                    }
                }
            } ?: return null
            if(!current() || size==0L) return null
            val media=MediaMetadataRetriever()
            try {
                media.setDataSource(temp.absolutePath)
                val duration=media.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null
                if(song.ms<=0 || abs(duration-song.ms)>1000L || media.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)!="yes") return null
            } finally { media.release() }
            val file=File(root,"$stem.$ext")
            if(!current()) return null
            if(file.exists() && stem.startsWith("ne-local-")) return null
            if(!temp.renameTo(file)) return null
            return file
        } finally { temp.delete() }
    }
}
