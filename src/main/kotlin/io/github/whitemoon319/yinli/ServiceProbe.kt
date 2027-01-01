package io.github.whitemoon319.yinli

import android.content.Context
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream

/** Development-only, one generated silent local item. No service restart or playlist replacement. */
internal object ServiceProbe {
    const val MENU="外部音频测试"
    const val TITLE="音璃静音测试 · 30 秒"
    const val ARTIST="音璃实验室"
    const val FILE="yinli-probe-25-v1.mp3"
    const val ID=1870432521L
    const val DURATION=30093L
    const val VERSION="21.0.7.8"
    private const val HOST_SHA="65885a1184d894255da3a5dc150d2b8764dbcf3197f4c6521f9175b890733e23"
    private const val CLIP_SHA="c9de1507d0b3b5919a5113e67d9cccb2f250dd5303c3e91aabff52480a779e25"
    // Gzip of the silent.mp3 fixture produced by tests/external-audio/fixtures.py, no music or tags.
    private const val SILENCE="H4sIAAAAAAACA+3asQ2CUBSG0WtiYWNYwQkMRgeQwk5LNngNW7CBxBkc0J4C3wR2DxM4NxRQkpO/+6ZxSFF9IrqI2EXsDxGb/LzzZ3699BHbe/O4nY+num7Xd3//92l8pevzN1C75iNEiBAhQoQIESJEiBAhQoQIESJEiBAhQoQIESJEiBAhQoQIESJEiBAhQksAykJDaipCJkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIkSIECFCSwaSy5kQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiJGgkZEKECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBECNIuQXM6ECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiRIiQXE7QSMiECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiBKi8kFzOhAgRIkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIkSIkFxO0EjIhAgRIkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIgSovJBczoQIESJEiBAhQoQIESJEiBAhQoQIESJEiBAhQoQIESJEiBAhQoQIESJEiJBcTtBIyIQIESJEiBAhQoQIESJEiBAhQoQIESJEiBAhQoQIESJEiBAhQoQIESIEqLyQXM6ECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiRIiQXE7QSMiECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiRIgQIUKECBEiBKi8kFzOhAgRIkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIkSIkFxO0EjIhAgRIkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIkSIECFChAgRIgSovJBczoQIESJEiBAhQoQIESJEiBAhQoQIESJEiBAhQoQIESJEiBAhQoQIESJEiJBcTtBIyIQIESJEiBAhQoQIESJEiBAhQoQIESJEiBAhN999Afw9kxHwcgIA"
    private val busy=AtomicBoolean()
    data class Bookmark(val key:String,val ms:Long)
    @Volatile var bookmark:Bookmark?=null
    fun isTrack(track:Track)=track.hostTitle==TITLE && track.hostArtist==ARTIST
    @Volatile private var verifiedApk:String?=null
    private fun sha(bytes:ByteArray)=bytes.joinToString(""){(it.toInt() and 255).toString(16).padStart(2,'0')}
    private fun digest(f:File):String {
        val md=MessageDigest.getInstance("SHA-256")
        f.inputStream().buffered(65536).use { stream ->
            val buffer=ByteArray(65536)
            while (true) {
                val size=stream.read(buffer)
                if (size<0) break
                md.update(buffer,0,size)
            }
        }
        return sha(md.digest())
    }
    enum class Compatibility(val label: String) {
        VERIFIED("安装包已核验"), PACKAGE("不是 QQ 音乐主应用"), VERSION_MISMATCH("当前版本未适配，请核对 QQ 音乐版本"),
        CHANNEL("版本相同，安装包与已核验渠道不同"), UNREADABLE("暂时无法核验安装包")
    }
    fun compatibility(context: Context): Compatibility = runCatching {
        if (context.packageName != QQ) return Compatibility.PACKAGE
        if (context.packageManager.getPackageInfo(QQ, 0).versionName != VERSION) return Compatibility.VERSION_MISMATCH
        val path = context.applicationInfo.sourceDir
        if (verifiedApk != path) {
            if (digest(File(path)) != HOST_SHA) return Compatibility.CHANNEL
            verifiedApk = path
        }
        Compatibility.VERIFIED
    }.getOrDefault(Compatibility.UNREADABLE)
    fun supported(context: Context) = compatibility(context) == Compatibility.VERIFIED
    @JvmStatic fun isTestSong(song:Any?):Boolean = song!=null && Songs.id(song)==ID &&
        Songs.title(song)==TITLE && Songs.path(song)?.endsWith("/$FILE")==true

    // In Android's app mount namespace /data/user/0 can point at /data/data.
    // Resolve only the trusted cache directory. Never follow a linked leaf.
    private fun target(path:File):File {
        require(path.name==FILE) { "clip-path" }
        val parent=requireNotNull(path.absoluteFile.parentFile) { "clip-path" }.canonicalFile
        require(parent.isDirectory) { "clip-dir" }
        return File(parent,FILE)
    }
    private fun verified(file:File):Boolean {
        require(!Files.isSymbolicLink(file.toPath())) { "clip-link" }
        if (Files.notExists(file.toPath(),NOFOLLOW_LINKS)) return false
        require(Files.isRegularFile(file.toPath(),NOFOLLOW_LINKS) && file.length()==481488L && digest(file)==CLIP_SHA) { "clip-data" }
        return true
    }
    fun writeClip(path:File) {
        val file=target(path)
        if (verified(file)) return
        val clip=GZIPInputStream(Base64.decode(SILENCE,Base64.DEFAULT).inputStream()).use { it.readBytes() }
        require(clip.size==160496) { "clip-asset" }
        val tmp=File.createTempFile("lab-",".part",file.parentFile)
        try {
            FileOutputStream(tmp).use { out -> repeat(3) { out.write(clip) };out.fd.sync() }
            require(digest(tmp)==CLIP_SHA) { "clip-asset" }
            if (!verified(file)) Files.move(tmp.toPath(),file.toPath())
            require(verified(file)) { "clip-data" }
        } finally { tmp.delete() }
    }

    enum class Op { CHECK, INSERT, REMOVE }
    data class Result(val text:String,val next:Op=Op.CHECK,val stamp:String="",val inserted:Boolean=false)
    data class Entry(val key:Long,val id:Long,val ours:Boolean) {
        fun matches()=id==ID && key==ID && ours
        fun collision()=id==ID || key==ID || ours
    }
    data class Queue(val rows:List<Entry>,val focus:Int,val mode:Int,val type:Int) {
        fun stamp()=keyFor("$mode/$type/$focus/"+rows.joinToString(","){"${it.key}:${it.id}:${it.ours}"})
        fun index():Int=rows.indexOfFirst { it.matches() }
        fun validate() {
            require(rows.isNotEmpty() && focus in rows.indices)
            val candidates=rows.filter { it.collision() }
            require(candidates.isEmpty() || candidates.size==1 && candidates.first().matches()) { "collision" }
        }
        fun matchesChange(after:Queue,op:Op):Boolean {
            if (mode!=after.mode || type!=after.type || after.focus !in after.rows.indices) return false
            val beforeIndex=index();val afterIndex=after.index()
            val original=if (op==Op.INSERT) this else after
            val expanded=if (op==Op.INSERT) after else this
            val pos=expanded.index()
            if (op==Op.CHECK || pos<0 || original.index()!=-1 || expanded.focus==pos) return false
            if (op==Op.INSERT && beforeIndex!=-1 || op==Op.REMOVE && afterIndex!=-1) return false
            return expanded.rows.filterIndexed { i,_ -> i!=pos }==original.rows &&
                expanded.focus==original.focus+(if(pos<=original.focus) 1 else 0)
        }
    }
    /** Only these two mutation methods exist on the test port. No play, skip or clear operation. */
    interface Port {
        fun stage():String="queue"
        fun snapshot():Queue
        fun paused():Boolean
        fun prepare()
        fun insert():Int
        fun remove()
    }
    fun run(port:Port,op:Op,expected:String,valid:()->Boolean):Result {
        if (!busy.compareAndSet(false,true)) return Result("正在核对测试曲，请稍后再试")
        var submitted=false
        try {
            val q=port.snapshot();q.validate()
            val pos=q.index()
            if (pos==q.focus) return Result("当前是测试曲。请先切回原曲并暂停，再移除")
            if (pos<0 && q.rows.size>=500) return Result("请换用少于 500 首的小队列")
            if (pos<0 && q.mode !in 102..103) return Result("请使用顺序播放或列表循环")
            if (!port.paused()) return Result(if(pos<0) "请先暂停普通歌曲，再检查队列" else "测试曲在第 ${pos+1} 首，请暂停后移除")
            val action=if(pos<0) Op.INSERT else Op.REMOVE
            if (op==Op.CHECK) return Result(if(pos<0) "已暂停 · 队列 ${q.rows.size} 首 · 当前第 ${q.focus+1} 首" else "测试曲在第 ${pos+1} 首 · 当前第 ${q.focus+1} 首",action,q.stamp())
            if (op!=action || expected!=q.stamp() || !valid()) return Result("队列已变，请重新检查")
            if (op==Op.INSERT) port.prepare()
            if (q!=port.snapshot() || !port.paused() || !valid()) return Result("播放或队列已变，未执行")
            submitted=true
            val rc=if(op==Op.INSERT) port.insert() else { port.remove();0 }
            // Queue notifications can arrive after the mutating call. An uncertain IPC result must never cause a second submission.
            repeat(6) { attempt ->
                if(attempt>0) Thread.sleep(150)
                val after=port.snapshot();after.validate()
                if(q.matchesChange(after,op)) {
                    if (op==Op.REMOVE) return Result("测试曲已移除，其余顺序和当前曲目未变")
                    return Result(if(after.index()==after.focus+1) "插入已核实 · 点下一首播放测试曲" else "插入已核实 · 测试曲在第 ${after.index()+1} 首，请从队列选择",inserted=true)
                }
                if (q!=after) return Result("队列发生其他变化，请打开完整队列核对")
            }
            return Result("未确认队列变化（$rc），请检查完整队列")
        } catch (e:Throwable) {
            val detail=when(e.message) { "size","order","focus","collision","radio","identity","current",
                    "clip-path","clip-dir","clip-link","clip-data","clip-asset","model-id","model-path","model-title","model-artist","model-length" -> e.message;else -> "unknown" }
            val step=port.stage()
            val cause=(e as? java.lang.reflect.InvocationTargetException)?.targetException ?: e
            GlassLog.w("probe ${op.name} submitted=$submitted stage=$step reason=$detail ${cause.javaClass.simpleName}")
            return Result(when {
                submitted -> "操作结果待确认，请检查完整队列"
                detail=="clip-link" || detail=="clip-data" -> "测试文件异常，已保留原文件，未插入"
                detail?.startsWith("clip-")==true || step=="clip" -> "静音文件准备失败（$detail），未插入"
                detail?.startsWith("model-")==true || step=="model" -> "测试曲信息校验失败（$detail），未插入"
                detail=="size" -> "请选择非空、小于 500 首的普通播放队列"
                detail=="order" || detail=="radio" -> "请退出电台或随机播放，改用普通列表"
                detail=="focus" -> "播放焦点正在变化，请稍后重试"
                detail=="collision" -> "曲目标识不唯一，保留原队列"
                else -> "队列检查未通过（$step），请查看诊断日志"
            })
        } finally { busy.set(false) }
    }

    fun connect(ctx:Context,loader:ClassLoader,track:Track,transport:HostTransport):Host {
        val t=requireNotNull(Yinli.targets())
        val type=loader.loadClass(requireNotNull(t.playApiClass))
        val song=loader.loadClass(requireNotNull(t.songInfoClass))
        val extra=loader.loadClass("com.tencent.qqmusiccommon.util.music.ExtraInfo")
        val api=loader.loadClass(requireNotNull(t.playEnvClass)).getMethod(requireNotNull(t.playEnvMethod)).invoke(null)
        require(type.isInstance(api))
        return Host(t,type,song,extra,requireNotNull(api),File(ctx.cacheDir,FILE),
            { Yinli.identify(it)==track.key },{ transport.pausedForProbe(track) })
    }
    class Host(private val t:Targets,private val type:Class<*>,private val song:Class<*>,
               private val extra:Class<*>,private val api:Any,private val file:File,
               private val current:(Any)->Boolean,private val canEdit:()->Boolean):Port {
        private var phase="queue"
        override fun stage()=phase
        private val local=target(file)
        private var queued:Any?=null
        private val identity=song.getMethod("K2")
        private val append=type.getMethod("addNextPlaySong",song,extra)
        // eraseSong(long,...) compares L3(), which is -1 for unmatched local tracks.
        // Pass only the exact object read from the current list, never a guessed numeric key.
        private val erase=type.getMethod("eraseMultiSongs",ArrayList::class.java,Boolean::class.javaPrimitiveType,Boolean::class.javaPrimitiveType)
        private lateinit var candidate:Any
        private lateinit var details:Any
        private fun get(name:String?)=requireNotNull(type.getMethod(requireNotNull(name)).invoke(api))
        private fun row(obj:Any?):Entry {
            require(song.isInstance(obj))
            val id=Songs.id(obj)
            val own=id==ID && validPath(Songs.path(obj)) && Songs.title(obj)==TITLE && Songs.artist(obj)==ARTIST
            return Entry(identity.invoke(obj) as Long,id,own)
        }
        private fun validPath(path:String?)=path==file.absolutePath || path==local.absolutePath
        override fun snapshot():Queue {
            phase="queue"
            val size=get("getPlaylistSize") as Int
            require(size in 1..500) { "size" }
            val mode=get(t.playModeMethod) as Int
            require(mode==102 || mode==103) { "order" }
            val list=get(t.queueListMethod) as List<*>
            require(list.size==size) { "size" }
            val rows=list.map(::row)
            val original=get("getPlaylist")
            require(original.javaClass.getMethod("o0").invoke(original)==false) { "radio" }
            val all=original.javaClass.getMethod("H").invoke(original) as List<*>
            require(all.map(::row)==rows) { "order" }
            val focus=get(t.queueFocusMethod) as Int
            val active=get(t.playSongMethod)
            require(focus in rows.indices && rows[focus]==row(active) && current(active)) { "focus" }
            queued=list.getOrNull(rows.indexOfFirst { it.matches() })
            return Queue(rows,focus,mode,get("getPlaylistType") as Int)
        }
        override fun paused():Boolean = get("isQPlayWifiDeviceConnected")==false &&
            get("isConnectedQPlayAuto")==false && canEdit()
        override fun prepare() {
            phase="clip"
            writeClip(local)
            phase="model"
            details=extra.getConstructor().newInstance()
            candidate=song.getConstructor(Long::class.javaPrimitiveType,Int::class.javaPrimitiveType).newInstance(ID,0)
            fun text(method:String,value:String) { song.getMethod(method,String::class.java).invoke(candidate,value) }
            text("f9",TITLE);text("O9",ARTIST);text("w7","外部音频实验")
            val id3=song.getMethod("H2").invoke(candidate)!!
            id3.javaClass.getMethod("k",String::class.java).invoke(id3,"外部音频实验")
            id3.javaClass.getMethod("l",String::class.java).invoke(id3,ARTIST)
            song.getMethod("Y7",Long::class.javaPrimitiveType).invoke(candidate,DURATION)
            text("h8",local.absolutePath)
            require(Songs.id(candidate)==ID && identity.invoke(candidate)==ID) { "model-id" }
            require(validPath(Songs.path(candidate))) { "model-path" }
            require(Songs.title(candidate)==TITLE) { "model-title" }
            require(Songs.artist(candidate)==ARTIST) { "model-artist" }
            require(Songs.duration(candidate)==DURATION) { "model-length" }
        }
        override fun insert():Int {
            phase="insert"
            require(row(candidate).matches() && current(get(t.playSongMethod)) && canEdit()) { "current" }
            return append.invoke(api,candidate,details) as Int
        }
        override fun remove() {
            phase="remove"
            val target=requireNotNull(queued)
            require(row(target).matches()) { "identity" }
            val active=get(t.playSongMethod)
            require(current(active) && !row(active).collision() && canEdit()) { "current" }
            erase.invoke(api,arrayListOf(target),false,false)
        }
    }
}
