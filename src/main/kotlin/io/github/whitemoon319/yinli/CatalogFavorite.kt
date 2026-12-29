package io.github.whitemoon319.yinli

import android.content.Context

/** Use the same local SongInfo as the queue. QQ owns the folder and decides eligibility. */
internal object CatalogFavorite {
    const val MANAGER="com.tencent.qqmusic.business.userdata.UserDataManager"
    const val SONG="com.tencent.qqmusicplayerprocess.songinfo.SongInfo"
    interface Port {
        fun liked():Boolean
        fun write(add:Boolean):Boolean
    }
    class Native(private val type:Class<*>,private val manager:Any,private val model:Class<*>,private val song:Any):Port {
        override fun liked()=type.getMethod("isILike",model).invoke(manager,song) as Boolean
        override fun write(add:Boolean)=if(add) type.getMethod("addToILike",model).invoke(manager,song)==0
            else type.getMethod("deleteFromILike",model).invoke(manager,song)==true
    }
    fun port(loader:ClassLoader,song:Any):Port {
        val type=loader.loadClass(MANAGER)
        val model=loader.loadClass(SONG)
        require(model.isInstance(song))
        return Native(type,requireNotNull(type.getMethod("get").invoke(null)),model,song)
    }
    enum class Result(val message:String) {
        ADDED("已加入 QQ 音乐「我喜欢」"), REMOVED("已从 QQ 音乐「我喜欢」移除"),
        PRESENT("已在 QQ 音乐「我喜欢」中"), STALE("歌曲或收藏状态已变化，请重试"),
        REFUSED("QQ 音乐未接受本机歌曲收藏操作"), UNKNOWN("未确认结果，请在 QQ 音乐「我喜欢」中查看")
    }
    fun change(port:Port,shown:Boolean?,addOnly:Boolean,valid:()->Boolean):Result {
        if(!valid()) return Result.STALE
        val was=port.liked()
        if(addOnly && was) return Result.PRESENT
        if(!addOnly && (shown==null || shown!=was)) return Result.STALE
        if(!valid() || port.liked()!=was || !valid()) return Result.STALE
        val accepted=port.write(!was)
        for(i in 0..3) {
            if(i>0) Thread.sleep(100)
            if(port.liked()!=was) return if(was) Result.REMOVED else Result.ADDED
            if(!accepted) return Result.REFUSED
        }
        return Result.UNKNOWN
    }
    @Synchronized fun submit(ctx:Context,song:Any,shown:Boolean?,addOnly:Boolean,valid:()->Boolean):Result {
        if(!valid() || !ServiceProbe.supported(ctx)) return Result.STALE
        val path=Songs.path(song) ?: return Result.STALE
        val f=CloudStream.marker(ctx.cacheDir,path) ?: return Result.STALE
        if(CloudSession.recording(ctx,path)==null) return Result.STALE
        val result=change(port(ctx.classLoader,song),shown,addOnly,valid)
        if(result==Result.ADDED || result==Result.PRESENT || result==Result.REMOVED) {
            runCatching { CloudSession.pin(ctx,f,result!=Result.REMOVED) }.onFailure { GlassLog.w("catalog favorite reference unavailable") }
        }
        GlassLog.i("catalog favorite result=$result")
        return result
    }
}
