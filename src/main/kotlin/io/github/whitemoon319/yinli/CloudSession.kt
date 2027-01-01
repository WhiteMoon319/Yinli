package io.github.whitemoon319.yinli

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stored only inside the QQ sandbox. No login material in settings IPC or the queue. */
internal object CloudSession {
    private const val ALIAS="io.github.whitemoon319.yinli.netease.1"
    class Account(val token:String,val uid:Long,val tag:String)
    enum class Status(val label:String) {
        SAVED("已登录"), EMPTY("未登录"), INVALID("登录已失效"), ERROR("无法读取登录状态")
    }
    @Volatile private var invalidTag:String?=null
    fun verified(a:Account,uid:Long?) {
        if(uid!=null) invalidTag=if(uid==a.uid) null else a.tag
    }
    fun status(load:()->Account?):Status = try {
        val a=load()
        when {
            a==null -> Status.EMPTY
            a.uid<=0 || a.token.isBlank() || a.tag.isBlank() -> Status.ERROR
            a.tag==invalidTag -> Status.INVALID
            else -> Status.SAVED
        }
    } catch(_:Exception) { Status.ERROR }
    private fun file(c:Context)=File(c.noBackupFilesDir,"yinli-ne-session")
    private fun dir(c:Context)=File(c.cacheDir,"yinli-library").canonicalFile
    // Cache the Android Keystore handle, never export key material. A deleted key
    // can no longer decrypt a new session, even in a surviving playback process.
    @Volatile private var handle:SecretKey?=null
    private fun key(create:Boolean):SecretKey {
        if(!create) handle?.let { return it }
        val ks=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS,null) as? SecretKey)?.let { handle=it;return it }
        check(create)
        return KeyGenerator.getInstance("AES","AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey().also { handle=it }
    }
    // QQ 21.0.7.8 checks for at least 20 KiB before opening a local factory.
    // Keep the existing IV + encrypted JSON + tag layout and the same queue identity.
    // Only tickets get JSON whitespace, inside the authenticated envelope.
    const val TICKET_SIZE=24*1024
    fun seal(name:String,j:JSONObject,secret:SecretKey):ByteArray {
        val enc=Cipher.getInstance("AES/GCM/NoPadding")
        enc.init(Cipher.ENCRYPT_MODE,secret);enc.updateAAD(name.toByteArray())
        val raw=j.toString().toByteArray()
        val ticket=name.startsWith("ne-stream-")
        val plain=if(ticket) {
            val capacity=TICKET_SIZE-12-16
            require(raw.size<=capacity)
            ByteArray(capacity) { 32 }.also { raw.copyInto(it) }
        } else raw
        val result=enc.iv+enc.doFinal(plain)
        require(enc.iv.size==12 && result.size in 29..32768 && (!ticket || result.size==TICKET_SIZE))
        return result
    }
    fun unseal(name:String,bytes:ByteArray,secret:SecretKey):JSONObject {
        require(bytes.size in 29..32768)
        val dec=Cipher.getInstance("AES/GCM/NoPadding")
        dec.init(Cipher.DECRYPT_MODE,secret,GCMParameterSpec(128,bytes,0,12));dec.updateAAD(name.toByteArray())
        return JSONObject(String(dec.doFinal(bytes,12,bytes.size-12),Charsets.UTF_8))
    }
    private fun write(f:File,j:JSONObject,create:Boolean=false) = f.store(seal(f.name,j,key(create)))
    private fun read(f:File):JSONObject {
        require(f.length() in 29L..32768L && f.canonicalFile==f.absoluteFile)
        val bytes=f.readBytes()
        val old=key(false)
        return try { unseal(f.name,bytes,old) } catch(e:java.security.GeneralSecurityException) {
            handle=null
            unseal(f.name,bytes,key(false))
        }
    }
    @Synchronized fun get(c:Context):Account? {
        val f=file(c).canonicalFile
        if(!f.isFile) return null
        val j=read(f)
        return Account(j.getString("token"),j.getLong("uid"),j.getString("tag"))
    }
    @Synchronized fun save(c:Context,cookie:String,uid:Long,valid:()->Boolean) {
        require(uid>0 && cookie.isNotBlank() && valid())
        val tag=UUID.randomUUID().toString()
        write(file(c),JSONObject().put("uid",uid).put("token",cookie).put("tag",tag),true)
        if(!valid()) clear(c)
    }
    @Synchronized fun clear(c:Context) {
        val session=file(c)
        check(!session.exists() || session.delete())
        handle=null
        pinned(c).listFiles()?.filter { it.name.startsWith("ne-stream-") }?.forEach { it.delete() }
        dir(c).listFiles()?.filter { it.name.startsWith("ne-stream-") }?.forEach { it.delete() }
        CloudStream.clearCache(c)
        SyncedFavorite.clear(c)
        KeyStore.getInstance("AndroidKeyStore").apply { load(null);deleteEntry(ALIAS) }
    }
    private fun names(tag: String, id: String, ms: Long, ext: String) =
        FavoriteRecording.names(id, ms, keyFor("$tag:$id"), ext)
    private fun pinned(c:Context)=File(c.noBackupFilesDir,"yinli-liked")
    @Synchronized fun pin(c:Context,marker:File,save:Boolean) {
        require(marker.parentFile==dir(c) && marker.canonicalFile==marker)
        val folder=pinned(c);val dest=File(folder,marker.name)
        if(!save) { dest.delete();return }
        val j=read(marker)
        check(j.getString("tag")==get(c)?.tag)
        check(folder.isDirectory || folder.mkdirs())
        // Preserve only the encrypted recording reference. Refresh the URL on demand.
        j.remove("url");j.put("until",0L);write(dest,j)
    }
    /** Explicit export of pinned recording IDs. No playback material leaves the QQ process. */
    @Synchronized fun pinnedRecordings(c: Context): List<CloudTransfer> {
        val active = get(c)?.tag ?: return emptyList()
        val folder = pinned(c)
        val songs = linkedMapOf<Long, CloudTransfer>()
        for (file in folder.listFiles().orEmpty()) {
            if (!file.name.startsWith("ne-stream-") || file.canonicalFile != file || file.length() != TICKET_SIZE.toLong()) continue
            val entry = runCatching {
                val record = read(file)
                val id = record.getLong("id")
                require(record.getString("tag") == active && file.name in names(active, id.toString(), record.getLong("ms"), file.extension))
                CloudTransfer(id, record.getLong("ms"))
            }.getOrNull() ?: continue
            songs[entry.id] = entry
            require(songs.size <= CloudTransfer.LIMIT) { "本机收藏超过 500 首" }
        }
        return songs.values.toList()
    }
    @Synchronized fun restore(c:Context) {
        val files=pinned(c).listFiles() ?: return
        val root=dir(c);if(!root.isDirectory && !root.mkdirs()) return
        for(src in files) {
            if(!FavoriteRecording.accepts(src.name)) continue
            val dest=File(root,src.name)
            if(!dest.exists() && src.length()==TICKET_SIZE.toLong() && src.canonicalFile==File(src.parentFile!!.canonicalFile,src.name) && dest.canonicalFile==dest)
                runCatching { dest.store(src.readBytes()) }
        }
    }
    fun reusableTicket(j:JSONObject,tag:String,id:String,ms:Long,quality:String,now:Long):Boolean =
        j.txt("tag")==tag && j.txt("id")==id && j.optLong("ms")==ms && j.txt("quality")==quality &&
            j.optLong("until")-now in 30000L..1200000L && j.optLong("size")>0 && CloudApi.cdn(j.txt("url"))!=null
    /** Find an already authorized local recording when migrating a saved favorite choice.
     * This does not request audio or refresh an expired address. */
    @Synchronized fun existingFavorite(c: Context, entry: CloudTransfer): File? {
        val tag = get(c)?.tag ?: return null
        val root = dir(c)
        for (format in listOf("flac", "mp3", "m4a")) {
            for (name in names(tag, entry.id.toString(), entry.duration, format)) {
                val file = File(root, name)
                if (file.length() != TICKET_SIZE.toLong() || file.canonicalFile != file) continue
                val record = runCatching { read(file) }.getOrNull() ?: continue
                if (record.txt("tag") == tag && record.txt("id") == entry.id.toString() &&
                    record.optLong("ms") == entry.duration && record.optLong("size") > 0) return file
            }
        }
        return null
    }
    @Synchronized fun reusable(c:Context,a:Account,song:CatalogSong,quality:String):String? {
        val root=dir(c)
        for(ext in listOf("flac","mp3","m4a")) for(name in names(a.tag, song.id, song.ms, ext)) {
            val f=File(root,name)
            if(f.length()!=TICKET_SIZE.toLong() || f.canonicalFile!=f) continue
            val j=runCatching { read(f) }.getOrNull() ?: continue
            if(reusableTicket(j,a.tag,song.id,song.ms,quality,System.currentTimeMillis())) return f.path
        }
        return null
    }
    fun recording(c:Context,raw:String?):Long? {
        if(raw==null || !ExtPaths.isNeStream(raw)) return null
        return runCatching {
            val f=CloudStream.marker(c.cacheDir,raw) ?: return null
            val j=read(f);val id=j.getString("id");val tag=j.getString("tag")
            check(f.name in names(tag, id, j.getLong("ms"), f.extension))
            id.toLong().takeIf { it>0 }
        }.getOrNull()
    }
    @Synchronized fun prepare(c:Context,a:Account,song:CatalogSong,link:CloudApi.Link,quality:String):String {
        check(a.tag==get(c)?.tag)
        val root=dir(c);check(root.isDirectory || root.mkdirs())
        // Keep an existing local path so native queues and old bindings retain their identity.
        val candidates = names(a.tag, song.id, song.ms, link.format).map { File(root, it) }
        val marker = candidates.firstOrNull { it.isFile } ?: candidates.first()
        require(marker.canonicalFile==marker)
        // Stable name for native queue identity. The marker contains only an authenticated ticket.
        write(marker,JSONObject().put("tag",a.tag).put("id",song.id).put("ms",song.ms).put("url",link.url)
            .put("quality",quality).put("size",link.size).put("until",System.currentTimeMillis()+link.lifetime-5000))
        check(marker.length()==TICKET_SIZE.toLong())
        GlassLog.i("catalog ticket ready bytes=$TICKET_SIZE type=${link.format}")
        return marker.path
    }
    class StreamInfo(val size:Long,val key:String)
    /** Read size and cache identity from the local ticket; no network refresh. */
    fun streamInfo(c:Context,f:File):StreamInfo {
        require(f.parentFile==dir(c))
        val j=read(f)
        val a=requireNotNull(get(c));check(a.tag==j.getString("tag"))
        val id=j.getString("id");val ext=f.extension
        require(f.name in names(a.tag, id, j.getLong("ms"), ext))
        val size=j.getLong("size");require(size>0)
        val quality=j.txt("quality","high")
        return StreamInfo(size,keyFor("stream:"+a.tag+":"+id+":"+quality+":"+size+":"+ext))
    }
    fun ticket(c:Context,f:File):CloudApi.Link {
        require(f.parentFile==dir(c))
        val j=read(f)
        val a=requireNotNull(get(c));check(a.tag==j.getString("tag"))
        val id=j.getString("id");val ext=f.extension
        require(f.name in names(a.tag, id, j.getLong("ms"), ext))
        val left=j.getLong("until")-System.currentTimeMillis()
        if(left in 1L..1200000L) return CloudApi.Link(requireNotNull(CloudApi.cdn(j.getString("url"))),j.getLong("size"),ext,left)
        val quality=j.txt("quality",Yinli.config.txt("cloudQuality","high"))
        return requireNotNull(CloudApi.source(c,a.token,id,j.getLong("ms"),quality) { f.isFile && CloudStream.enabled() }).also {
            check(it.format==ext && f.isFile && get(c)?.tag==a.tag)
            j.put("url",it.url).put("size",it.size).put("until",System.currentTimeMillis()+it.lifetime-5000)
            if(f.isFile) runCatching { write(f,j) }
        }
    }
}
