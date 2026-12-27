package io.github.whitemoon319.yinli

internal class Playback(private val loader:ClassLoader) : HostTransport.PausedSeek {
    private val targets get() = Yinli.targets()
    private val env by lazy { loader.loadClass(requireNotNull(targets?.playEnvClass)).getMethod(requireNotNull(targets?.playEnvMethod)) }
    private val process by lazy { loader.loadClass(requireNotNull(targets?.playApiClass)) }
    private fun method(name:String?) = name?.let { runCatching { process.getMethod(it) }.getOrNull() }
    private val currentSong by lazy { method(targets?.playSongMethod) }
    private val list by lazy { method(targets?.queueListMethod) }
    private val focus by lazy { method(targets?.queueFocusMethod) }
    data class Item(val offset:Int,val index:Int,val key:String,val title:String,val artist:String) {
        val label get()=(if (offset==0) "▶  " else "${index+1}   ")+title+if (artist.isBlank()) "" else "   ·   $artist"
    }
    fun queue(key:String):List<Item> = runCatching {
        val target=env.invoke(null)
        val index=focus?.invoke(target) as? Int ?: return emptyList()
        val songs=list?.invoke(target) as? List<*> ?: return emptyList()
        if (key.isEmpty() || songs.getOrNull(index)?.let(Yinli::identify)!=key) return emptyList()
        (maxOf(0,index-3)..minOf(index+12,songs.lastIndex)).mapNotNull { i ->
            val song=songs[i] ?: return@mapNotNull null
            val title=Songs.title(song)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Item(i-index,i,Yinli.identify(song),title,Songs.artist(song).orEmpty())
        }
    }.getOrDefault(emptyList())
    fun select(transport:HostTransport, song:Track, item:Item):HostTransport.Result {
        if (item.offset==0 || item.key.isBlank() || song.key!=Yinli.track.key) return HostTransport.Result.STALE
        val order=runCatching { getMode?.invoke(env.invoke(null)) as? Int }.getOrNull()
        // A reorder can leave the same song playing. Check focus, target index and song identity again.
        if (item !in queue(song.key)) return HostTransport.Result.STALE
        return transport.select(song,item,order==102 || order==103)
    }
    private val pausedTarget by lazy {
        val t = requireNotNull(targets)
        val source = loader.loadClass(requireNotNull(t.seekSourceClass))
        val page = source.getField(requireNotNull(t.seekSourceField))
        val code = source.getField(requireNotNull(t.seekValueField))
        check(source.isEnum && page.isEnumConstant && page.type == source && code.type == Integer.TYPE)
        val action = process.getMethod(requireNotNull(t.playSeekMethod), java.lang.Long.TYPE, Integer.TYPE)
        check(action.returnType == java.lang.Long.TYPE && !java.lang.reflect.Modifier.isStatic(action.modifiers))
        action to code.getInt(page.get(null))
    }
    override fun seekWhilePaused(song:Track, ms:Long, stillPaused:()->Boolean):HostTransport.Result {
        val unavailable = HostTransport.Result.NEED_NATIVE_SEEK
        if (targets?.playSeekMethod==null || song.key.isEmpty() || song.duration<=0 || ms !in 0..song.duration) return unavailable
        var submitted=false
        return try {
            val (action,reason) = pausedTarget
            val host = env.invoke(null) ?: return unavailable
            val current = currentSong?.invoke(host) ?: return unavailable
            if (song.key!=Yinli.identify(current) || song.key!=Yinli.track.key || !stillPaused()) return HostTransport.Result.STALE
            submitted=true
            val result=action.invoke(host,ms,reason) as Long
            if (result<0) HostTransport.Result.UNCERTAIN else HostTransport.Result.SENT
        } catch (_:Exception) { if (submitted) HostTransport.Result.UNCERTAIN else unavailable }
        catch (_:LinkageError) { if (submitted) HostTransport.Result.UNCERTAIN else unavailable }
    }
    fun changeMode(key:String): HostTransport.Result {
        val unavailable=HostTransport.Result.UNAVAILABLE
        if (key.isEmpty() || key!=Yinli.track.key) return HostTransport.Result.STALE
        val t=targets ?: return unavailable
        val type=t.modeActionClass ?: return unavailable
        val method=t.modeActionMethod ?: return unavailable
        var sent=false
        return try {
            val unit=loader.loadClass("kotlin.Unit")
            val target=loader.loadClass(type)
            val action=target.getDeclaredMethod(method,unit)
            val value=unit.getField("INSTANCE").get(null)
            val instance=target.getDeclaredConstructor().newInstance()
            val current=currentSong?.invoke(env.invoke(null)) ?: return unavailable
            if (key!=Yinli.track.key || key!=Yinli.identify(current)) return HostTransport.Result.STALE
            sent=true
            action.invoke(instance,value)
            HostTransport.Result.SENT
        } catch (_:Exception) { if (sent) HostTransport.Result.UNCERTAIN else unavailable }
        catch (_:LinkageError) { if (sent) HostTransport.Result.UNCERTAIN else unavailable }
    }
    private val getMode by lazy { method(targets?.playModeMethod) }
    private val totalRepeats by lazy { method(targets?.repeatCountMethod) }
    private val repeatsLeft by lazy { method(targets?.repeatRemainingMethod) }
    fun playMode(description:String):PlaybackMode {
        if (targets?.playApiClass==null) return PlaybackMode.resolve(description,null,null,null)
        val target=env.invoke(null)
        // These getters share the host's IPC cache. The button label alone misses finite repeats.
        val remaining=runCatching { repeatsLeft?.invoke(target) as? Int }.getOrNull()
        val total=if (remaining!=null && remaining>=0) runCatching { totalRepeats?.invoke(target) as? Int }.getOrNull() else null
        val code=runCatching { getMode?.invoke(target) as? Int }.getOrNull()
        return PlaybackMode.resolve(description,code,total,remaining)
    }
    private val service by lazy { loader.loadClass(requireNotNull(targets?.serviceHolderClass)).getDeclaredField(requireNotNull(targets?.serviceHolderField)).apply { isAccessible=true } }
    private val api by lazy { loader.loadClass(requireNotNull(targets?.serviceApiClass)) }
    private val clock by lazy { api.getMethod(requireNotNull(targets?.serviceTimeMethod)) }
    private val playbackRate by lazy { api.getMethod(requireNotNull(targets?.serviceSpeedMethod)) }
    fun speed() = playbackRate.invoke(service.get(null)) as Float
    private val length by lazy { api.getMethod(requireNotNull(targets?.serviceDurationMethod)) }
    fun position(needDuration:Boolean):Pair<Long,Long>? {
        if (targets?.serviceApiClass==null) return null
        val binder=service.get(null) ?: return null
        return (clock.invoke(binder) as Long) to if (needDuration) (length.invoke(binder) as Long) else 0L
    }
}
