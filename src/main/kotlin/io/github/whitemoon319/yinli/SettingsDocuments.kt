package io.github.whitemoon319.yinli

import android.os.Bundle
import android.graphics.Bitmap
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayOutputStream

/** Register the six document contracts in a stable order across recreation. */
internal class SettingsDocuments(private val host:SettingsActivity) {
    private var keepBindings = true
    private var coverId = ""
    private var importId = ""
    private var importDuration = 0L
    private var pending: ByteArray? = null
    fun restore(state:Bundle?) {
        keepBindings = state?.getBoolean("keepBindings", true) ?: true
        coverId = state?.getString("cover").orEmpty()
        importId = state?.getString("import").orEmpty()
        importDuration = state?.getLong("importDuration") ?: 0L
    }
    fun saveState(out:Bundle) {
        out.putBoolean("keepBindings", keepBindings)
        out.putString("cover",coverId);out.putString("import",importId)
        out.putLong("importDuration",importDuration)
    }
    fun selectCover(id:String) { coverId=id;photo.launch("image/*") }
    fun selectLyrics(id:String,duration:Long) {
        importId=id;importDuration=duration
        lyricsFile.launch(arrayOf("*/*"))
    }
    fun saveText(name:String,bytes:ByteArray) { pending=bytes;save.launch(name) }
    fun importBackup(keep: Boolean = true) {
        keepBindings = keep
        backupOpen.launch(arrayOf("application/zip","application/octet-stream","*/*"))
    }
    fun exportBackup() {
        val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(java.util.Date())
        backupSave.launch("Yinli-backup-$stamp.zip")
    }
    private fun backupRoot()=java.io.File(host.filesDir,"yinli").apply { mkdirs() }
    private val save = host.registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        with(host) {
            val bytes = pending
            pending = null
            if (uri != null && bytes != null) work("正在写入") {
                requireNotNull(contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
                toast("导出成功")
            }
        }
    }
    private val backupSave = host.registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        with(host) {
            if (uri != null) work("正在写入备份") {
                Backup.export(backupRoot(), options()) { requireNotNull(contentResolver.openOutputStream(uri, "wt")) }
                toast("备份已导出")
            }
        }
    }
    private val backupOpen = host.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        with(host) {
            if (uri != null) work("正在恢复备份") {
                val before = options()
                val files = requireNotNull(contentResolver.openInputStream(uri)).use { input ->
                    Backup.restore(backupRoot(), input, before, keepBindings) { merged ->
                        check(options().toString() == before.toString()) { "配置发生变化，请重新导入" }
                        if (!prefs().edit().putString("options", merged.toString()).commit()) {
                            prefs().edit().putString("options", before.toString()).commit()
                            error("无法保存配置")
                        }
                    }
                }
                runOnUiThread { settings = options(); toast("已恢复备份（$files 个文件）") }
                contentResolver.notifyChange(configUri, null)
            }
        }
    }
    private val photo = host.registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        with(host) {
            val id = coverId
            if (uri != null && validKey.matches(id)) work("正在处理封面") {
                val src = android.graphics.ImageDecoder.createSource(contentResolver, uri)
                val bitmap = android.graphics.ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val scale = (maxOf(info.size.width, info.size.height) / 1400f).coerceAtLeast(1f)
                    decoder.setTargetSize((info.size.width / scale).toInt().coerceAtLeast(1), (info.size.height / scale).toInt().coerceAtLeast(1))
                }
                val data = ByteArrayOutputStream()
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, data))
                record("cover", id).store(data.toByteArray())
                runOnUiThread { change("cover.$id", System.currentTimeMillis()); toast("已替换模块封面") }
            }
        }
    }
    private val lyricsFile = host.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        with(host) {
            val id = importId
            val duration = importDuration
            if (uri != null && validKey.matches(id)) work("正在导入歌词") {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readLimited(420_000) } ?: error("无法读取文件")
                require(bytes.size in 1..420000) { "歌词文件过大" }
                importBytes(id, bytes, duration)
            }
        }
    }
    // 扩展音源导入（第六个 contract，保持注册顺序稳定）。失败与超限由 ExtImport 给出简短原因。
    fun pickExt() { extOpen.launch(arrayOf("*/*")) }
    private val extOpen = host.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) host.importExtFile(uri)
    }
}
