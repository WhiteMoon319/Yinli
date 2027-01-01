package io.github.whitemoon319.yinli

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

internal const val QQ = "com.tencent.qqmusic"
internal const val AUTH = "io.github.whitemoon319.yinli.settings"
internal val configUri = Uri.parse("content://$AUTH/config")
internal val currentUri = Uri.parse("content://$AUTH/current")
internal val reportUri = Uri.parse("content://$AUTH/report")
internal val validKey = Regex("[0-9a-f]{40}")
internal fun keyFor(text: String): String = MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(20)
    .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
internal fun json(s: String?) = runCatching { JSONObject(s.orEmpty()) }.getOrElse { JSONObject() }
internal fun JSONObject.txt(k: String, default: String = "") = optString(k, default).takeUnless { it == "null" } ?: default
internal fun JSONObject.enabled(k: String) = optBoolean(k, k in defaultOn)
/** JSONArray/JSONObject equality is identity-based; compare recursively by value. */
internal fun sameOption(a:Any?, b:Any?):Boolean {
    val left=if (a===JSONObject.NULL) null else a
    val right=if (b===JSONObject.NULL) null else b
    fun integral(n:Number)=n is Byte || n is Short || n is Int || n is Long
    return when {
        left===right -> true
        left==null || right==null -> false
        left is Number && right is Number ->
            if (integral(left) && integral(right)) left.toLong()==right.toLong() else left.toDouble()==right.toDouble()
        left is JSONArray && right is JSONArray ->
            left.length()==right.length() && (0 until left.length()).all { sameOption(left.opt(it),right.opt(it)) }
        left is JSONObject && right is JSONObject ->
            left.length()==right.length() && left.keys().asSequence().all { right.has(it) && sameOption(left.opt(it),right.opt(it)) }
        else -> left==right
    }
}
private val defaultOn = setOf("directPlayer", "edge", "glass", "playerGlass", "motion", "local", "network", "word", "fake", "super", "covers", "offline", "doubleTop", "audio", "glow", "spring", "breathing", "lyricActions", "seek", "swipeUp", "timer", "dynamic", "trans", "roma", "extAutoUpdate")
// Keep opaque RGB separate from the user's existing material opacity setting.
internal fun normalizeGlassColor(text: String): String? {
    val hex = text.trim().removePrefix("#")
    if (hex.length != 6 || hex.any { it !in "0123456789abcdefABCDEF" }) return null
    return "#" + hex.uppercase(java.util.Locale.ROOT)
}
internal fun JSONObject.glassColor(): Int? = normalizeGlassColor(txt("glassColor"))?.let {
    it.substring(1).toInt(16) or 0xff000000.toInt()
}
internal fun JSONObject.glassStyle() = GlassStyle.from(txt("glassStyle"))
internal fun JSONObject.liquidOptics() = LiquidOptics(optInt("blur", 4), optInt("lens", 24), optInt("opacity", 62))
internal fun JSONObject.order(k: String, default: String = "") = txt(k, default).split(',', '，', '、', ' ', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
internal fun Context.prefs() = getSharedPreferences("yinli2", Context.MODE_PRIVATE)
internal fun Context.options() = json(prefs().getString("options", null))
internal fun Context.commitOptions(data: JSONObject) {
    prefs().edit().putString("options", data.toString()).apply()
    contentResolver.notifyChange(configUri, null)
}
internal fun Context.record(kind: String, id: String): File {
    require(validKey.matches(id) && kind in setOf("cover", "manual", "lyrics", "art"))
    val dir = File(filesDir, "yinli/$kind")
    dir.mkdirs()
    return File(dir, id)
}
internal fun File.store(bytes: ByteArray) {
    val file = AtomicFile(this)
    val out = file.startWrite()
    try { out.write(bytes); file.finishWrite(out) } catch (e: Throwable) { file.failWrite(out); throw e }
}
internal fun File.asJson() = if (isFile && length() <= 900000) runCatching { json(readText()) }.getOrElse { JSONObject() } else JSONObject()
internal fun File.trimCache(maxBytes: Long) {
    val files = listFiles()?.filter { it.isFile && validKey.matches(it.name) } ?: return
    var bytes = files.sumOf { it.length() }
    if (bytes <= maxBytes) return
    for (file in files.sortedBy { it.lastModified() }) {
        val size = file.length()
        if (file.delete()) bytes -= size
        if (bytes <= maxBytes * 9 / 10) break
    }
}

/** Apply a single display override against the current song and current preferences.
 * A stale dialog must not replace the settings saved by another window. */
internal object SongOverrides {
    private val fields=setOf("title","artist","album","shift")
    fun update(options:JSONObject, current:String, id:String, field:String, expected:String?, value:String):JSONObject? {
        if (!validKey.matches(id) || current!=id || field !in fields) return null
        val key="$field.$id"
        if (options.txt(key).takeIf { options.has(key) }!=expected) return null
        val text=value.trim()
        if (text.length>160 || text.any(Char::isISOControl)) return null
        val next=json(options.toString())
        when {
            text.isEmpty() -> next.remove(key)
            field=="shift" -> {
                val ms=text.toIntOrNull()?.takeIf { it in -30000..30000 } ?: return null
                if (ms==0) next.remove(key) else next.put(key,ms)
            }
            else -> next.put(key,text)
        }
        return next.takeIf { it.toString().toByteArray().size<=250000 }
    }

    fun onlyDisplayChanged(old:JSONObject, next:JSONObject):Boolean =
        (old.keys().asSequence()+next.keys().asSequence()).all { name ->
            sameOption(old.opt(name),next.opt(name)) || name.substringBefore('.') in fields && validKey.matches(name.substringAfter('.'))
        }
}

/** Only this app and the process in the configured LSPosed scope can communicate here. */
class SettingsProvider : ContentProvider() {
    override fun onCreate() = true
    private fun trusted(): Context {
        val ctx = requireNotNull(context)
        val uid = Binder.getCallingUid()
        if (uid != Process.myUid() && (callingPackage != QQ || ctx.packageManager.getPackageUid(QQ, 0) != uid)) {
            throw SecurityException("仅限音璃和 QQ 音乐")
        }
        return ctx
    }
    @Synchronized override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = trusted()
        val pref = ctx.prefs()
        val reply = Bundle()
        when (method) {
            "options" -> {
                reply.putString("data", pref.getString("options", "{}"))
            }
            // Extension source scripts stay out of options; QQ Music pulls them by id.
            "extScript" -> {
                reply.putAll(extScriptPayload(ctx, arg))
            }
            // QQ 音乐主进程每次冷启动调用一次；自动更新在音璃应用进程后台执行。
            "extHostStart" -> { ExtUpdater.autoOnHostStart(ctx, arg); return reply }
            // QQ 内只允许逐源启停；导入、删除与排序仍由音璃应用完成。
            "extToggle" -> {
                val id=arg ?: return reply
                val input=extras ?: return reply
                if(!validExtId(id) || !input.containsKey("enabled")) return reply
                val enabled=input.getBoolean("enabled",false)
                val copy=ctx.options()
                val array=copy.optJSONArray(ExtKeys.SOURCES) ?: return reply
                var found=false
                for(i in 0 until array.length()) {
                    val item=array.optJSONObject(i) ?: continue
                    if(item.optString("id")!=id) continue
                    item.put("enabled",enabled);found=true;break
                }
                if(!found) return reply
                copy.put(ExtKeys.SOURCES,array)
                copy.put(ExtKeys.REV,copy.optLong(ExtKeys.REV)+1)
                val text=copy.toString()
                if(text.toByteArray().size>250000) return reply
                ctx.commitOptions(copy)
                reply.putBoolean("saved",true);reply.putString("data",text)
            }
            // Only the transient status enum for a pending UI request. Never persist it.
            "accountIndicator" -> AccountIndicator.receive(arg,extras?.getString("state"))
            "recordingBookmarks" -> {
                val options = ctx.options()
                val key = CloudTransfer.BOOKMARKS
                val incoming = extras?.getString("entries") ?: return reply
                val merged = if (incoming.isEmpty()) "" else CloudTransfer.merge(options.txt(key), incoming)
                if (merged.isEmpty()) options.remove(key) else options.put(key, merged)
                if (options.toString().toByteArray().size > 250000) return reply
                ctx.commitOptions(options)
                reply.putBoolean("saved", true)
                reply.putString("entries", merged)
            }
            "panelOption" -> {
                val key=arg ?: return reply
                val input=extras ?: return reply
                val value=HostOptions.value(key,input.getString("value") ?: return reply) ?: return reply
                val copy=ctx.options()
                if(copy.txt(key)==input.getString("expected")) {
                    copy.put(key,value)
                    if(copy.toString().toByteArray().size>250000) return reply
                    ctx.commitOptions(copy);reply.putBoolean("saved",true)
                }
                reply.putString("data",copy.toString())
            }
            "songOverride" -> {
                val song=json(pref.getString("song",null))
                val change=extras ?: return reply
                if (arg == null || arg != song.txt("key")) return reply
                val options = ctx.options()
                val binding = song.bindingKey(options)
                if (binding != (change.getString("binding") ?: arg)) return reply
                val next=SongOverrides.update(options,binding,binding,
                    change.getString("field") ?: return reply,change.getString("expected"),
                    change.getString("value") ?: return reply) ?: return reply
                ctx.commitOptions(next)
                reply.putBoolean("saved",true)
            }
            "report" -> {
                require(arg == "main" || arg == "service" || arg == "song" || arg == "event" || arg == "lyricState")
                val text = extras?.getString("data")?.takeIf { it.length < 4096 } ?: return reply
                if (arg == "song" || arg == "lyricState") {
                    if (arg == "lyricState" && json(text).txt("key") != json(pref.getString("song",null)).txt("key")) return reply
                    if (pref.getString(arg,null) == text) return reply
                }
                val edit = pref.edit()
                if (arg == "event") {
                    val lines = pref.getString("log", "").orEmpty().lines().takeLast(29)
                    edit.putString("log", (lines + text.take(200)).joinToString("\n"))
                } else edit.putString(arg, text)
                edit.apply()
                ctx.contentResolver.notifyChange(reportUri, null)
            }
            "log" -> {
                // 模块进程（主进程/播放服务）的运行日志，落盘到设置应用私有目录，供完整日志导出。
                val tag = arg ?: return reply
                require(tag == "main" || tag == "service")
                val bytes = extras?.getByteArray("lines")?.takeIf { it.isNotEmpty() && it.size <= 512_000 } ?: return reply
                val file = File(ctx.filesDir, "yinli/logs/" + tag + ".log")
                file.parentFile?.let { if (!it.isDirectory) it.mkdirs() }
                try {
                    if (file.length() > 900_000) {
                        val tail = file.readBytes().let { if (it.size > 300_000) it.copyOfRange(it.size - 300_000, it.size) else it }
                        file.writeBytes(tail)
                    }
                    FileOutputStream(file, true).use { it.write(bytes) }
                } catch (_: Throwable) { }
            }
            "lyriclog" -> {
                // 歌词注入/匹配事件（来自 QQ 进程）。
                val text = arg.orEmpty()
                val file = File(ctx.filesDir, "yinli/logs/lyrics.log")
                file.parentFile?.let { if (!it.isDirectory) it.mkdirs() }
                try {
                    if (file.length() > 600_000) {
                        val tail = file.readBytes().let { if (it.size > 200_000) it.copyOfRange(it.size - 200_000, it.size) else it }
                        file.writeBytes(tail)
                    }
                    FileOutputStream(file, true).use { it.write((text.take(4000) + "\n").toByteArray()) }
                } catch (_: Throwable) { }
            }
            "lyrics" -> {
                require(arg != null && validKey.matches(arg))
                val bytes = extras?.getByteArray("doc")?.takeIf { it.size <= 420000 } ?: return reply
                if (!ctx.options().enabled("offline")) return reply
                val f = ctx.record("lyrics", arg)
                f.store(bytes)
                f.parentFile?.trimCache(12L * 1024 * 1024)
                ctx.contentResolver.notifyChange(reportUri, null)
            }
            else -> throw IllegalArgumentException("未知操作")
        }
        return reply
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = trusted()
        val parts = uri.pathSegments
        require(uri.authority == AUTH && parts.size == 2 && parts[0] in setOf("manual", "cover") && mode == "r")
        return ParcelFileDescriptor.open(ctx.record(parts[0], parts[1]), ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(u: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun update(u: Uri, values: ContentValues?, s: String?, a: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun delete(u: Uri, s: String?, a: Array<out String>?): Int = throw UnsupportedOperationException()
}
