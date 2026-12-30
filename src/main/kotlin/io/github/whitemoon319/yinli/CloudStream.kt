package io.github.whitemoon319.yinli

import android.content.Context
import android.os.Looper
import okhttp3.Request
import java.io.File
import java.lang.reflect.Proxy

/** In-process readAt adapter for QQ's native decoder with a bounded private block cache. */
internal object CloudStream {
    private const val MP="com.tencent.qqmusic.mediaplayer.upstream."
    private const val STREAM_CACHE="yinli-stream"
    private const val CACHE_LIMIT=512L*1024*1024
    private val cacheLock=Any()
    private var cachedBytes=-1L
    private val overrideFactories=java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any,Boolean>())

    @JvmStatic fun isOverrideFactory(value:Any?):Boolean = value!=null && overrideFactories.containsKey(value)

    /** Whether this QQ build exposes the official local-file IDataSource used by in-place overrides. */
    @JvmStatic fun localFileSourceAvailable(cl:ClassLoader):Boolean = runCatching {
        val source=cl.loadClass(MP+"IDataSource")
        val file=cl.loadClass(MP+"l")
        source.isAssignableFrom(file) && runCatching { file.getConstructor(String::class.java) }.isSuccess
    }.getOrDefault(false)

    /** Whether this QQ build exposes the official InputStreamDataSource used by streaming overrides. */
    @JvmStatic fun remoteSourceAvailable(cl:ClassLoader):Boolean = runCatching {
        val source=cl.loadClass(MP+"IDataSource")
        val p=cl.loadClass(MP+"p")
        val a=cl.loadClass(MP+"p\$a")
        val create=a.getMethod("create")
        source.isAssignableFrom(p) &&
            java.io.InputStream::class.java.isAssignableFrom(create.returnType) &&
            runCatching { p.getConstructor(a) }.isSuccess &&
            runCatching { cl.loadClass("com.tencent.qqmusic.mediaplayer.formatdetector.FormatDetector") }.isSuccess
    }.getOrDefault(false)

    /** Builds a decoder factory for an in-place override, tagged so nested setDataSource hooks do not replace it again. */
    @JvmStatic fun overrideFactory(ctx:Context?,cl:ClassLoader,binding:ExtOverride.Binding?):Any? {
        if(ctx==null || binding==null) return null
        val factory=runCatching {
            if(binding.stream) remoteFactory(ctx,cl,binding.ticket)
            else {
                val media=binding.media ?: return null
                if(!ExtOverrideRules.isOwnedMedia(ExtOverrideRules.mediaDir(ctx.cacheDir),media)) {
                    GlassLog.w("ext override media unavailable")
                    return null
                }
                fileFactory(cl,media.absolutePath)
            }
        }
            .onFailure { GlassLog.w("ext override factory ${it.javaClass.simpleName}") }.getOrNull() ?: return null
        overrideFactories[factory]=true
        return factory
    }

    /**
     * Returns QQ's own FileDataSource for the downloaded extension audio. The native
     * decoder therefore only ever calls back into QQ classes, never module bytecode.
     */
    private fun fileFactory(cl:ClassLoader,path:String):Any {
        val factory=cl.loadClass(MP+"IDataSourceFactory")
        val fileSource=cl.loadClass(MP+"l")
        return Proxy.newProxyInstance(cl,arrayOf(factory)) { self,m,args ->
            when(m.name) {
                "hashCode" -> System.identityHashCode(self)
                "equals" -> self===args?.getOrNull(0)
                "toString" -> "YinliOverrideFile"
                "createDataSource" -> fileSource.getConstructor(String::class.java).newInstance(path)
                "createNativeDataSource" -> null
                else -> throw UnsupportedOperationException(m.name)
            }
        }
    }

    /**
     * Returns QQ's official InputStreamDataSource (`upstream.p`) for a streaming
     * override. The native decoder calls QQ's class; only QQ's Java code calls our
     * range-backed InputStream, so no module proxy is on the native JNI callback path.
     */
    private fun remoteFactory(ctx:Context,cl:ClassLoader,ticket:File):Any {
        val factory=cl.loadClass(MP+"IDataSourceFactory")
        return Proxy.newProxyInstance(cl,arrayOf(factory)) { self,m,args ->
            when(m.name) {
                "hashCode" -> System.identityHashCode(self)
                "equals" -> self===args?.getOrNull(0)
                "toString" -> "YinliOverrideStream"
                "createDataSource" -> remoteSource(ctx,cl,ticket)
                "createNativeDataSource" -> null
                else -> throw UnsupportedOperationException(m.name)
            }
        }
    }

    private fun remoteSource(ctx:Context,cl:ClassLoader,ticket:File):Any {
        val session=ExtRemoteSession(ctx,ticket)
        val a=cl.loadClass(MP+"p\$a")
        val aImpl=Proxy.newProxyInstance(cl,arrayOf(a)) { self,m,args ->
            when(m.name) {
                "hashCode" -> System.identityHashCode(self)
                "equals" -> self===args?.getOrNull(0)
                "toString" -> "YinliRemoteInputStream"
                "create" -> session.open()
                else -> throw UnsupportedOperationException(m.name)
            }
        }
        return cl.loadClass(MP+"p").getConstructor(a).newInstance(aImpl)
    }

    /** Attaches an override factory when QQ calls a setDataSource overload that cannot take a factory directly. */
    @JvmStatic fun bindOverride(ctx:Context?,cl:ClassLoader,player:Any?,binding:ExtOverride.Binding?):Boolean {
        val factory=overrideFactory(ctx,cl,binding) ?: return false
        return runCatching {
            player!!.javaClass.getMethod("setDataSource",cl.loadClass(MP+"IDataSourceFactory")).invoke(player,factory)
            true
        }.getOrDefault(false)
    }

    fun cacheDir(ctx:Context)=File(ctx.cacheDir,STREAM_CACHE)
    private fun block(ctx:Context,key:String,start:Long,size:Int)=File(File(cacheDir(ctx),key),"$start-$size.bin")
    fun cachedBlock(ctx:Context,key:String,start:Long,size:Int):ByteArray? {
        if(!Yinli.enabled("offline")) return null
        synchronized(cacheLock) {
            val f=block(ctx,key,start,size)
            if(!f.isFile || f.length()!=size.toLong()) { if(f.exists()) f.delete(); return null }
            val data=runCatching { f.readBytes() }.getOrNull()
            if(data==null || data.size!=size) { f.delete(); return null }
            f.setLastModified(System.currentTimeMillis())
            return data
        }
    }
    fun storeBlock(ctx:Context,key:String,start:Long,size:Int,data:ByteArray) {
        if(!Yinli.enabled("offline") || data.size!=size || size !in 1..262144) return
        synchronized(cacheLock) {
            try {
                val dir=cacheDir(ctx)
                if(!dir.isDirectory && !dir.mkdirs()) return
                val folder=File(dir,key)
                if(!folder.isDirectory && !folder.mkdirs()) return
                val f=File(folder,"$start-$size.bin")
                val existed=f.isFile && f.length()==size.toLong()
                val tmp=File.createTempFile("block-",".part",folder)
                try {
                    tmp.writeBytes(data)
                    if(!tmp.renameTo(f)) { f.delete(); if(!tmp.renameTo(f)) return }
                } finally { tmp.delete() }
                trimCache(ctx,if(existed) 0L else size.toLong())
            } catch(_:Throwable) { }
        }
    }
    private fun trimCache(ctx:Context,added:Long) {
        val dir=cacheDir(ctx)
        if(cachedBytes<0) cachedBytes=dir.walkTopDown().filter { it.isFile && it.name.endsWith(".bin") }.sumOf { it.length() }
        else cachedBytes+=added
        if(cachedBytes<=CACHE_LIMIT) return
        var total=cachedBytes
        val files=dir.walkTopDown().filter { it.isFile }.sortedBy { it.lastModified() }.toList()
        for(f in files) {
            if(total<=CACHE_LIMIT) break
            val len=f.length()
            if(f.delete()) total-=len
        }
        cachedBytes=total
    }
    fun clearCache(ctx:Context) {
        synchronized(cacheLock) {
            cacheDir(ctx).deleteRecursively()
            cachedBytes=-1L
        }
    }
    fun enabled()=Yinli.enabled(CatalogSearch.OPT) && Yinli.enabled(CatalogPlayer.ALLOW)
    class Blocks(private val length:Long,private val fetch:(Long,Int)->ByteArray) {
        private val cache=LinkedHashMap<Long,ByteArray>(3,0.75f,true)
        private var cachedBytes=0
        @Synchronized fun read(pos:Long,out:ByteArray,offset:Int,wanted:Int):Int {
            require(pos>=0 && offset>=0 && wanted>=0 && offset<=out.size-wanted)
            if(wanted==0) return 0
            if(pos>=length) return -1
            // Keep seeks aligned to 256 KiB. Split just the first window so playback
            // can start after 64 KiB without downloading any overlapping bytes.
            val block=262144L
            val start=when { pos<65536L -> 0L;pos<block -> 65536L;else -> pos-pos%block }
            val bytes=cache[start] ?: run {
                val span=when(start) { 0L -> 65536L;65536L -> block-start;else -> block }
                val size=minOf(span,length-start).toInt()
                val data=fetch(start,size);require(data.size==size)
                // The two startup ranges together only occupy one normal window.
                while(cachedBytes+size>512*1024) {
                    cachedBytes-=cache.remove(cache.keys.first())!!.size
                }
                cache[start]=data
                cachedBytes+=size
                data
            }
            val from=(pos-start).toInt()
            val count=minOf(wanted,bytes.size-from)
            bytes.copyInto(out,offset,from,from+count)
            return count
        }
    }
    fun range(link:CloudApi.Link,start:Long,size:Int,http:okhttp3.Call.Factory=CloudApi.client):ByteArray {
        require(start>=0 && size in 1..262144 && start<=link.size-size)
        val end=start+size-1
        val req=Request.Builder().url(requireNotNull(CloudApi.cdn(link.url))).header("Range","bytes=$start-$end")
            .header("Accept-Encoding","identity").build()
        http.newCall(req).execute().use { r ->
            if(r.code!=206 && r.code!=200) GlassLog.w("catalog range status=${r.code}")
            require((r.code==206 && r.header("Content-Range")=="bytes $start-$end/${link.size}") ||
                (r.code==200 && start==0L && size.toLong()==link.size))
            val body=requireNotNull(r.body)
            require(body.contentLength()==-1L || body.contentLength()==size.toLong())
            return body.source().readByteArray(size.toLong())
        }
    }
    fun factory(cl:ClassLoader,path:String,open:()->Pair<Long,Blocks>):Any {
        val source=cl.loadClass(MP+"IDataSource")
        val factory=cl.loadClass(MP+"IDataSourceFactory")
        // The file holds an encrypted ticket. Sniffing its bytes cannot identify the stream.
        val ext=File(path).extension.uppercase(java.util.Locale.ROOT)
        require(ext in setOf("MP3","FLAC","M4A"))
        val format=cl.loadClass("com.tencent.qqmusic.mediaplayer.AudioFormat\$AudioType").getField(ext).get(null)
        fun adapter(type:Class<*>):Any {
            var state:Pair<Long,Blocks>?=null
            var closed=false
            fun current():Pair<Long,Blocks> {
                check(!closed)
                return state ?: open().also { state=it }
            }
            return Proxy.newProxyInstance(cl,arrayOf(type)) { self,m,args ->
                when(m.name) {
                    "hashCode" -> System.identityHashCode(self)
                    "equals" -> self===args[0]
                    "toString" -> "YinliStream"
                    "getAudioType" -> format
                    "createDataSource" -> adapter(source)
                    "createNativeDataSource","open" -> null
                    "close" -> synchronized(self) { state=null;closed=true;null }
                    "getSize" -> synchronized(self) {
                        try { current().first } catch(e:Exception) {
                            if(!closed) GlassLog.w("catalog stream size ${e.javaClass.simpleName}")
                            -1L
                        }
                    }
                    "readAt" -> synchronized(self) {
                        try { current().second.read(args[0] as Long,args[1] as ByteArray,args[2] as Int,args[3] as Int) }
                        catch(e:Exception) { if(!closed) GlassLog.w("catalog stream ${e.javaClass.simpleName}");closed=true;-1 }
                    }
                    else -> throw UnsupportedOperationException(m.name)
                }
            }
        }
        return adapter(factory)
    }
    // Accept only verified local-file adapters. Do not enumerate arbitrary factory fields.
    fun localPath(input:Any?):String? {
        val type=input?.javaClass ?: return null
        val t=Yinli.targets() ?: return null
        if(!t.has(Targets.Part.STREAM)) return null
        val owner=if(type.name==t.catalog("subFactory")) {
            type.superclass?.takeIf { it.name==t.catalog("fileFactory") } ?: return null
        } else type
        val path=when(owner.name) {
            t.catalog("fileFactory") -> t.catalog("filePath")
            t.catalog("innerFactory1") -> t.catalog("innerPath1")
            t.catalog("innerFactory2") -> t.catalog("innerPath2")
            else -> return null
        }
        val field=owner.getDeclaredField(path)
        if(field.type!=String::class.java || java.lang.reflect.Modifier.isStatic(field.modifiers)) return null
        field.isAccessible=true
        return field.get(input) as? String
    }
    private val markerName=Regex("ne-stream-[0-9a-f]{40}\\.(mp3|flac|m4a)")
    fun marker(cache:File,raw:String):File? {
        val f=File(raw.removePrefix("file://"))
        if(!markerName.matches(f.name) || !f.isAbsolute) return null
        val dir=File(cache,"yinli-library").canonicalFile
        if(f.parentFile?.canonicalFile!=dir) return null
        val exact=File(dir,f.name)
        return exact.takeIf { it.canonicalFile==it && it.isFile }
    }
    // ne tickets keep their original validation; ext tickets are validated by ExtTicket.
    fun markerAny(cache:File,raw:String):File? = marker(cache,raw) ?: ExtTicket.marker(cache,raw)
    @JvmStatic fun handles(raw:String?):Boolean = ExtPaths.isNeStream(raw) || ExtPaths.isExtStream(raw)
    private fun stream(ctx:Context,cl:ClassLoader,raw:String):Any? {
        if(!ExtPaths.isNeStream(raw)) return null
        val f=marker(ctx.cacheDir,raw) ?: run { GlassLog.w("catalog marker unavailable");return null }
        return factory(cl,f.path) {
            if(!enabled()) { GlassLog.w("catalog stream options disabled");error("disabled") }
            check(f.isFile)
            val info=CloudSession.streamInfo(ctx,f)
            var link:CloudApi.Link?=null
            var first=true
            info.size to Blocks(info.size) { offset,count ->
                check(Looper.myLooper()!=Looper.getMainLooper() && enabled() && f.isFile)
                val started=android.os.SystemClock.elapsedRealtime()
                val cached=cachedBlock(ctx,info.key,offset,count)
                if(cached!=null) cached else {
                    val l=link ?: CloudSession.ticket(ctx,f).also { link=it; GlassLog.i("catalog ticket opened") }
                    require(l.size==info.size)
                    range(l,offset,count).also {
                        storeBlock(ctx,info.key,offset,count,it)
                        if(first) { first=false;GlassLog.i("catalog range first bytes=${it.size} ms=${android.os.SystemClock.elapsedRealtime()-started}") }
                    }
                }
            }
        }
    }
    @JvmStatic fun replaceLocal(ctx:Context?,cl:ClassLoader,input:Any?):Any? {
        if(ctx==null) return null
        val raw=localPath(input) ?: return null
        return stream(ctx,cl,raw)?.also { GlassLog.i("catalog native stream factory") }
    }
    @JvmStatic fun bind(ctx:Context?,cl:ClassLoader,player:Any?,raw:String?):Boolean {
        if(ctx==null || player==null || raw==null) return false
        val proxy=stream(ctx,cl,raw) ?: return false
        player.javaClass.getMethod("setDataSource",cl.loadClass(MP+"IDataSourceFactory")).invoke(player,proxy)
        GlassLog.i("catalog native stream attached")
        return true
    }
}
