package io.github.whitemoon319.yinli

import java.io.File
import kotlin.math.abs

/** Submit a single local song. Select a position only after validating the service's returned list. */
internal object CatalogQueue {
    data class Row(val key:Long,val id:Long,val target:Boolean)
    data class State(val rows:List<Row>,val focus:Int,val mode:Int,val type:Int) {
        fun usable()=rows.size in 1..500 && focus in rows.indices && mode in 102..103
        fun position():Int=rows.indexOfFirst { it.target }
    }
    // QQ Music 21.0.7.8. getActionFrom changes on transport commands, including pause.
    data class Playback(val state:Int,val from:Int,val interrupted:Boolean,val ms:Long) {
        fun paused()=state==5 || state==501
    }
    interface Port {
        fun snapshot():State
        fun append():Int
        fun select(position:Int):Int
        fun playback():Playback
        fun normalSource():Int
        fun resume():Int
    }
    fun nextIndex(before:State,after:State):Int {
        if(!before.usable() || !after.usable() || before.mode!=after.mode || before.type!=after.type) return -1
        val pos=after.position()
        if(pos<0 || after.rows.count { it.target }!=1) return -1
        if(before==after) return pos
        if(before.position()>=0 || pos<=before.focus || before.focus!=after.focus || before.rows.size+1!=after.rows.size) return -1
        return if(after.rows.filterIndexed { index,_ -> index!=pos }==before.rows) pos else -1
    }
    private class QueueIssue(val reason:String,val hint:String,val transient:Boolean=false):Exception()
    private fun unstable(reason:String):Nothing = throw QueueIssue(reason,"QQ 队列正在更新，请稍后再点一次",true)
    // Retry only the first read, before any append, switch or resume.
    private fun initial(port:Port,valid:()->Boolean):State? {
        for(attempt in 0..2) {
            if(!valid()) return null
            try { return port.snapshot() } catch(e:QueueIssue) {
                if(!e.transient || attempt==2) throw e
                Thread.sleep(100)
            }
        }
        return null
    }
    private const val SENT="已向 QQ 音乐发送播放请求"
    private const val UNCONFIRMED="QQ 尚未确认起播，请查看播放栏"

    // switchPos sets PREPARE_WAIT_FOR_PLAY. Only a fresh selection waiting at zero
    // may need a resume. A new tap on the current paused song can resume in place.
    private fun start(port:Port,queue:State,index:Int,valid:()->Boolean):String {
        val expected=queue.copy(focus=index)
        val current=if(index==queue.focus) port.playback() else null
        if(current?.interrupted==true || !valid()) return SENT
        if(current?.state==4) return SENT
        val inPlace=current?.paused()==true
        if(!inPlace && port.select(index)!=0) return "QQ 未确认播放，请检查队列"
        val since=android.os.SystemClock.elapsedRealtime()
        fun fresh()=valid() && android.os.SystemClock.elapsedRealtime()-since<3500L
        // Give the service one turn to publish the new song and discard the previous state.
        if(!inPlace) Thread.sleep(75L)
        var resumed=false
        var last=-1
        while(fresh()) {
            val sample=port.playback()
            if(sample.state!=last) {
                GlassLog.i("catalog autoplay state=${sample.state} resumed=$resumed")
                last=sample.state
            }
            if(sample.interrupted || !fresh()) {
                GlassLog.i("catalog autoplay interrupted")
                return SENT
            }
            if(sample.state==4) {
                if(port.snapshot()==expected) GlassLog.i("catalog autoplay target playing resumed=$resumed")
                return SENT
            }
            if(!resumed && sample.paused()) {
                if(inPlace) {
                    if(sample!=current) return SENT
                } else if(sample.from!=port.normalSource() || sample.ms<0L) {
                    GlassLog.i("catalog autoplay skipped sourceChanged=${sample.from!=port.normalSource()} knownTime=${sample.ms>=0L}")
                    return SENT
                }
                // Re-read both playlist views, active SongInfo and QPlay routing before the only write.
                if(port.snapshot()!=expected || port.playback()!=sample || !fresh()) {
                    GlassLog.i("catalog autoplay selection changed")
                    return SENT
                }
                val code=port.resume()
                GlassLog.i("catalog autoplay resume result=$code inPlace=$inPlace")
                if(code!=0) return UNCONFIRMED
                resumed=true
                continue
            }
            if(!resumed && (inPlace || sample.from!=port.normalSource())) return SENT
            if(!sample.paused() && sample.state !in 0..3 && sample.state!=1003) return SENT
            Thread.sleep(if(resumed) 140L else 90L)
        }
        return if(valid()) UNCONFIRMED else SENT
    }
    fun submit(port:Port,valid:()->Boolean):String {
        var submitted=false
        try {
            val before=initial(port,valid) ?: return SENT
            if(!before.usable()) return "请先在 QQ 打开普通队列，使用顺序播放或列表循环"
            val present=before.position()>=0
            if(!present && before.rows.size>=500) return "当前队列过长，请换一个普通队列"
            // Reuse the initial view for an existing row. Recheck immediately before each write.
            if(!present) {
                if(!valid() || before!=port.snapshot() || !valid()) return "队列已变化，未切歌"
                submitted=true
                if(port.append()!=0) return "QQ 未确认加入队列，请检查队列"
            }
            var after=if(present) before else port.snapshot()
            if(!present) for(attempt in 1..5) {
                if(after!=before || !valid()) break
                Thread.sleep(120);after=port.snapshot()
            }
            val index=nextIndex(before,after)
            if(index<0 || !valid() || port.snapshot()!=after || !valid()) return "未确认目标歌曲，请检查 QQ 队列"
            submitted=true
            return start(port,after,index,valid)
        } catch(e:QueueIssue) {
            GlassLog.i("catalog queue blocked=${e.reason} sent=$submitted")
            return if(submitted) "已发送请求，QQ 队列状态已变化，请查看播放栏" else e.hint
        } catch(e:Throwable) {
            GlassLog.w("catalog submit sent=$submitted ${e.javaClass.simpleName}")
            return if(submitted) "结果待确认，请检查 QQ 队列" else "暂时无法读取 QQ 播放队列，请稍后再试"
        }
    }
    fun play(loader:ClassLoader,location:String,item:CatalogSong,mark:(String)->Unit,valid:()->Boolean):String =
        play(loader, location, item, mark, null, valid)

    fun play(loader:ClassLoader, location:String, item:CatalogSong, mark:(String)->Unit,
             afterStart: ((() -> Boolean) -> String)?, valid:()->Boolean):String {
        val t=requireNotNull(Yinli.targets())
        if(!t.queueReady()) return "未能核实 QQ 音乐的队列接口"
        val type=loader.loadClass(requireNotNull(t.playApiClass))
        val song=loader.loadClass(requireNotNull(t.songInfoClass))
        val extra=loader.loadClass(t.catalog("queueExtra"))
        val source=loader.loadClass(t.seekSourceClass)
        val normal=source.getField(t.seekValueField).getInt(source.getField("FROM_NORMAL").get(null))
        val api=loader.loadClass(requireNotNull(t.playEnvClass)).getMethod(requireNotNull(t.playEnvMethod)).invoke(null)
        require(type.isInstance(api))
        val host = Host(t,type,song,extra,requireNotNull(api),location,item,normal,mark)
        val message = submit(host, valid)
        if (message != SENT || afterStart == null || !valid()) return message
        return runCatching {
            val state = host.snapshot()
            if (!state.usable() || state.position() != state.focus || host.playback().let { it.state != 4 || it.interrupted })
                return "未确认目标歌曲起播，请检查 QQ 播放栏"
            afterStart {
                valid() && host.snapshot() == state && host.playback().let { it.state == 4 && !it.interrupted } && valid()
            }
        }.getOrDefault("播放状态已变化，未确认定位")
    }

    // NetEase identities stay byte-identical; extension entries use their own namespace.
    fun localId(item:CatalogSong,path:String)=0x5100000000000L+keyFor(
        if(item.ext!=null) "local:ext:${item.ext.id}:$path" else "local:netease:${item.id}:$path").take(11).toLong(16)
    fun localSong(song:Class<*>,item:CatalogSong,path:String):Any {
        val id=localId(item,path)
        val obj=song.getConstructor(Long::class.javaPrimitiveType,Int::class.javaPrimitiveType).newInstance(id,0)
        val t=requireNotNull(Yinli.targets())
        require(t.has(Targets.Part.SONG) && t.has(Targets.Part.ID3) && t.songInfoClass==song.name)
        song.getMethod(t.catalog("titleSet"),String::class.java).invoke(obj,item.title)
        val id3=song.getMethod(t.catalog("id3Get")).invoke(obj)!!
        id3.javaClass.getMethod(t.catalog("albumSet"),String::class.java).invoke(id3,item.album)
        id3.javaClass.getMethod(t.catalog("artistSet"),String::class.java).invoke(id3,item.artists.joinToString(" / "))
        song.getMethod(t.catalog("durationSet"),Long::class.javaPrimitiveType).invoke(obj,item.ms)
        song.getMethod(t.catalog("localPathSet"),String::class.java).invoke(obj,path)
        require(Songs.id(obj)==id && Songs.path(obj)==path && Songs.title(obj)==item.title && abs(Songs.duration(obj)-item.ms)<=1000)
        return obj
    }
    class Host(private val t:Targets,private val type:Class<*>,private val song:Class<*>,
               private val extra:Class<*>,private val api:Any,private val location:String,
               private val item:CatalogSong,private val normal:Int,private val mark:(String)->Unit):Port {
        private val content=location.startsWith("content://")
        private val path=if(content) location else File(location).canonicalPath
        private val id=localId(item,path)
        private val identity=song.getMethod(t.catalog("localKey"))
        private val append=type.getMethod("addNextPlaySong",song,extra)
        private val switch=type.getMethod("switchPos",Int::class.javaPrimitiveType,Int::class.javaPrimitiveType,Long::class.javaPrimitiveType)
        private val byPos=type.getMethod("getNormalSongByPos",Int::class.javaPrimitiveType)
        private val local=song.getMethod(t.catalog("localCheck"))
        private val pathGetter=song.getMethod(t.songPathMethod)
        private val marker=if(!content && (path.contains("/yinli-library/ne-stream-") || path.contains("/yinli-library/ext-stream-"))) {
            File(path).parentFile?.parentFile?.let { CloudStream.markerAny(it,path) }
        } else null
        private fun get(n:String?):Any {
            if(n==null) throw QueueIssue("api","QQ 队列接口尚未就绪")
            return type.getMethod(n).invoke(api) ?: unstable("missing-$n")
        }
        // QQ may report the same app-owned ticket through another directory alias or
        // with a file:// prefix after a restore. Match the exact ticket file instead.
        private fun ticket(obj:Any):Boolean {
            val m=marker ?: return false
            if(local.invoke(obj)!=true) return false
            val text=pathGetter.invoke(obj) as? String ?: return false
            val f=runCatching { File(text.removePrefix("file://")).canonicalFile }.getOrNull() ?: return false
            if(f.name!=m.name) return false
            val root=m.parentFile?.parentFile ?: return false
            return CloudStream.markerAny(root,f.path)==m
        }
        private var marked=false
        private fun matched(obj:Any):Row {
            if(!marked) { mark(Yinli.identify(obj));marked=true }
            return Row(id,id,true)
        }
        private fun row(obj:Any?):Row {
            if(!song.isInstance(obj)) unstable("song")
            val key=identity.invoke(obj) as Long
            val raw=Songs.id(obj)
            val matchesId=key==id || raw==id
            // The app's own ticket file identifies our entry even when QQ relabels the
            // restored local item or reports its path through another directory alias.
            if(marker!=null && !content && obj!=null && ticket(obj)) return matched(obj)
            if(!matchesId) return Row(key,raw,false)
            if(key!=id || raw!=id) throw QueueIssue("id","QQ 队列中的歌曲标识冲突，已停止切歌")
            val actual=Songs.path(obj)?.let { if(content) it else File(it.removePrefix("file://")).canonicalPath }
            if(actual!=path) throw QueueIssue("path","QQ 队列中的旧条目路径不匹配，请移除该条目再点播")
            if(Songs.title(obj)!=item.title || abs(Songs.duration(obj)-item.ms)>1000)
                throw QueueIssue("metadata","QQ 队列中的歌曲信息不匹配，已停止切歌")
            return matched(requireNotNull(obj))
        }
        override fun snapshot():State {
            if(!content && !File(path).let { it.isFile && it.canRead() && it.length()>0 })
                throw QueueIssue("file","播放标记已失效，请重新点播")
            val size=get("getPlaylistSize") as Int
            if(size<=0) throw QueueIssue("empty","QQ 播放队列为空，请先播放一首 QQ 歌曲",true)
            if(size>500) throw QueueIssue("size","QQ 播放队列超过 500 首，请换一个较短的队列")
            if(get("isQPlayWifiDeviceConnected")!=false || get("isConnectedQPlayAuto")!=false)
                throw QueueIssue("remote","请先退出 QQ 音乐投放或车机播放")
            val mode=get(t.playModeMethod) as Int
            if(mode !in 102..103) throw QueueIssue("mode","请切换到顺序播放或列表循环后再点播")
            val original=get("getPlaylist")
            if(original.javaClass.name!=t.catalog("listType")) throw QueueIssue("api","QQ 队列类型未通过校验")
            if(original.javaClass.getMethod(t.catalog("specialFirst")).invoke(original)!=false ||
                original.javaClass.getMethod(t.catalog("specialSecond")).invoke(original)!=false)
                throw QueueIssue("special","请退出推荐或离线专用队列，再从普通歌单点播")
            // Use the guarded backing list selected by QQ, independently of the display order.
            val all=original.javaClass.getMethod(t.catalog("actualRows")).invoke(original) as List<*>
            if(size!=all.size) unstable("size-mismatch")
            val rows=all.map(::row)
            val actual=(get(t.queueListMethod) as List<*>).map(::row)
            if(actual!=rows && (actual.size!=size || actual.groupingBy { it }.eachCount()!=rows.groupingBy { it }.eachCount()))
                unstable("entries")
            val focus=get("getPlayPosition") as Int
            if(focus !in rows.indices || rows[focus]!=row(byPos.invoke(api,focus))) unstable("position")
            if(rows[focus]!=row(get(t.playSongMethod))) unstable("current")
            val index=rows.indexOfFirst { it.target }
            if(index>=0) {
                if(rows.count { it.target }!=1) throw QueueIssue("duplicate","QQ 队列中有多个相同条目，请保留一个后再点播")
                if(index!=focus && rows[index]!=row(byPos.invoke(api,index))) unstable("target")
            }
            return State(rows,focus,mode,get("getPlaylistType") as Int)
        }
        override fun append():Int {
            val obj=localSong(song,item,path)
            require(row(obj).target)
            return append.invoke(api,obj,extra.getConstructor().newInstance()) as Int
        }
        // The service's isPauseForFocusLoss is not exported on the IPC interface.
        // X6 records the interruption source in the same field read by getActionFrom.
        private val interruptions=run {
            val source=type.classLoader!!.loadClass(t.seekSourceClass)
            val value=source.getField(t.seekValueField)
            listOf("FROM_AUDIOFOCUS","FROM_BECOMING_NOISY","FROM_RING").map { value.getInt(source.getField(it).get(null)) }
        }
        override fun normalSource()=normal
        override fun playback():Playback {
            val state=get("getPlayState") as Int
            val ms=if(state==5 || state==501) get("getCurrTime") as Long else -1L
            val from=get("getActionFrom") as Int
            return Playback(state,from,from in interruptions,ms)
        }
        override fun resume()=type.getMethod("resumeMusic",Int::class.javaPrimitiveType).invoke(api,normal) as Int
        override fun select(position:Int):Int = switch.invoke(api,position,normal,System.currentTimeMillis()) as Int
    }
}
