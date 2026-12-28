package io.github.whitemoon319.yinli

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.*
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.zip.ZipFile
import javax.net.ssl.HttpsURLConnection

// Set the tag only when matching assets have been published. Dev builds import the signed spec's ZIP.
internal const val stageTag = "v2.4"
internal const val stageRelease = "https://github.com/WhiteMoon319/Yinli/releases/download/$stageTag/"
internal const val foliaSource = "https://github.com/chthollyphile/folia-major/tree/54040f9426840de18c9a64cc859864bccc552a27/src/components/visualizer"

/** A single content-addressed zip per release. Nothing from the network is extracted or
 * passed to the WebView until the entire archive matches the digest built into this module. */
internal class StageArchive(private val root: File) : Closeable {
    private val target=File(root,FoliaPackSpec.NAME)
    private var zip: ZipFile?=null
    private fun verify(file:File): ZipFile {
        require(file.length()==FoliaPackSpec.SIZE)
        val hash=MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer=ByteArray(64*1024)
            while (true) {
                val count=input.read(buffer)
                if (count<0) break
                hash.update(buffer,0,count)
            }
        }
        require(hash.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2,'0') }==FoliaPackSpec.SHA256)
        val checked=ZipFile(file)
        try {
            require(checked.size()==FoliaPackSpec.COUNT && checked.size()<=256)
            var total=0L
            val names=HashSet<String>()
            for (e in checked.entries().asSequence()) {
                require(!e.isDirectory && stageAsset(e.name) && names.add(e.name))
                require(e.size in 1..4_194_304L)
                total+=e.size
                require(total<=16_777_216L)
            }
            require(names.containsAll(listOf("index.html","stage.js","nebbia-strokes.bin")))
            return checked
        } catch (e:Throwable) { checked.close();throw e }
    }
    @Synchronized fun prepare():Boolean {
        if (zip!=null) return true
        if (!target.isFile) return false
        zip=verify(target)
        return true
    }
    @Synchronized fun install(input: InputStream) {
        check(root.isDirectory || root.mkdirs())
        val tmp=File(root,".${FoliaPackSpec.NAME}.part")
        try {
            FileOutputStream(tmp).use { out ->
                var total=0L
                val buffer=ByteArray(64*1024)
                while (true) {
                    val count=input.read(buffer)
                    if (count<0) break
                    total+=count
                    require(total<=FoliaPackSpec.SIZE)
                    out.write(buffer,0,count)
                }
                require(total==FoliaPackSpec.SIZE)
                out.fd.sync()
            }
            verify(tmp).close()
            Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
            val previous=zip
            zip=ZipFile(target)
            previous?.close()
        } finally { tmp.delete() }
    }
    // Only on explicit request. Import one fixed file, never extract it or serve it in place.
    fun importLocal(directory:File) {
        val path=File(directory,FoliaPackSpec.NAME).toPath()
        if (!Files.isRegularFile(path,java.nio.file.LinkOption.NOFOLLOW_LINKS)) throw FileNotFoundException()
        require(Files.size(path)==FoliaPackSpec.SIZE)
        Files.newInputStream(path,java.nio.file.LinkOption.NOFOLLOW_LINKS).use(::install)
    }
    @Synchronized fun open(name:String): InputStream? {
        if (!stageAsset(name)) return null
        val z=zip ?: return null
        return z.getEntry(name)?.let { z.getInputStream(it) }
    }
    @Synchronized override fun close() { zip?.close();zip=null }
    @Synchronized fun delete() {
        close()
        if (target.exists()) check(target.delete())
    }
}

/** Each process has its own cache. Never read a pack via the module's ContentProvider. */
internal object StagePack {
    enum class State { UNKNOWN, CHECKING, MISSING, FETCHING, IMPORTING, READY, FAILED, DELETING }
    private val worker=Executors.newSingleThreadExecutor { Thread(it,"YinliPack").apply { isDaemon=true } }
    private val main=Handler(Looper.getMainLooper())
    @Volatile private var files:StageArchive?=null
    @Volatile var state=State.UNKNOWN
        private set
    fun open(name:String):InputStream? = if (state==State.READY) runCatching { files?.open(name) }.getOrNull() else null
    fun busy()=state==State.CHECKING || state==State.FETCHING || state==State.IMPORTING || state==State.DELETING
    @Synchronized fun prepare(ctx:Context) {
        if (state==State.UNKNOWN) runJob(ctx,State.CHECKING)
    }
    @Synchronized fun runJob(ctx:Context,job:State) {
        if (busy()) return
        val app=ctx.applicationContext
        if (app.packageName !in setOf(QQ,BuildConfig.APPLICATION_ID) || Application.getProcessName()!=app.packageName) return
        state=job
        worker.execute {
            var failure="资源包操作失败，已保留原生歌词"
            val result=try {
                val archive=files ?: StageArchive(File(app.filesDir,"yinli/folia")).also { files=it }
                when(job) {
                    State.FETCHING -> download(archive)
                    State.IMPORTING -> archive.importLocal(app.getExternalFilesDir(null) ?: throw FileNotFoundException())
                    State.DELETING -> archive.delete()
                    else -> Unit
                }
                if (archive.prepare()) State.READY else State.MISSING
            } catch(e:Exception) {
                if (job==State.FETCHING && e is FileNotFoundException) failure="GitHub 暂无此版本的资源包，可从本机导入"
                if (job==State.IMPORTING) failure=if (e is FileNotFoundException) "没有找到指定的 Folia 资源包" else "导入失败，请核对包版本和文件完整性"
                Log.w("YinliStage","pack $job ${e.javaClass.simpleName}")
                State.FAILED
            }
            state=result
            Log.i("YinliStage","pack $job -> $result (${app.packageName})")
            if (job!=State.CHECKING) main.post {
                val message=when (result) {
                    State.READY -> "Folia 资源包已就绪"
                    State.MISSING -> "已删除本应用的 Folia 资源包"
                    else -> failure
                }
                android.widget.Toast.makeText(app,message,android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    private fun download(archive:StageArchive) {
        var url=URL(stageRelease+FoliaPackSpec.NAME)
        repeat(5) {
            require(url.protocol=="https" && url.port in listOf(-1,443) && url.userInfo==null &&
                url.host in setOf("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com"))
            val conn=url.openConnection() as HttpsURLConnection
            try {
                conn.instanceFollowRedirects=false;conn.useCaches=false
                conn.connectTimeout=12000;conn.readTimeout=20000
                conn.setRequestProperty("Accept-Encoding","identity")
                when(val status=conn.responseCode) {
                    301,302,303,307,308 -> url=URL(url,requireNotNull(conn.getHeaderField("Location")))
                    200 -> {
                        require(conn.contentLengthLong in listOf(-1L,FoliaPackSpec.SIZE))
                        conn.inputStream.use(archive::install)
                        return
                    }
                    404 -> throw FileNotFoundException("HTTP 404")
                    else -> throw IOException("HTTP $status")
                }
            } finally { conn.disconnect() }
        }
        throw IOException("redirect limit")
    }
}
