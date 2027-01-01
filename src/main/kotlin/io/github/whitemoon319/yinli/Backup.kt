package io.github.whitemoon319.yinli

import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Only metadata and explicit per-song overrides belong in a backup. */
internal object Backup {
    private const val ARCHIVE = 24_000_000L
    private const val EXPANDED = 64_000_000L
    private const val MAX_FILES = 2048
    private const val OPTIONS = "options.json"
    private val path = Regex("(manual|cover)/[0-9a-f]{40}")
    // Extension source metadata references scripts that are not part of a backup.
    private val excluded = setOf(ExtKeys.SOURCES, ExtKeys.REV)
    private fun limit(name: String) = when {
        name == OPTIONS -> 250_000
        name.startsWith("manual/") -> 420_000
        else -> 8_500_000
    }

    private fun records(options: JSONObject): Set<String> = buildSet {
        for (key in options.keys()) {
            if (key in excluded) continue
            require(options.get(key).let { it is String || it is Number || it is Boolean }) { "配置值无效" }
            if (key.startsWith("cover.") || key.startsWith("manual.")) {
                val name = key.replaceFirst('.', '/')
                require(path.matches(name)) { "歌曲标识无效" }
                add(name)
            }
        }
        require(size <= MAX_FILES) { "备份文件数量过多" }
    }

    fun export(root: File, options: JSONObject, open: () -> OutputStream) {
        val exported = JSONObject(options.toString())
        for (key in excluded) exported.remove(key)
        val names = records(exported)
        val archive = File.createTempFile("export-", ".zip", root)
        try {
            ZipOutputStream(archive.outputStream().buffered()).use { zip ->
                var total = 0L
                fun put(name: String, bytes: ByteArray) {
                    total += bytes.size
                    require(bytes.size in 1..limit(name) && total <= EXPANDED) { "备份内容过大" }
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                    zip.closeEntry()
                    require(archive.length() <= ARCHIVE) { "备份超过 24 MB" }
                }
                put(OPTIONS, exported.toString().toByteArray())
                for (name in names) put(name, File(root, name).inputStream().use { it.readLimited(limit(name)) })
            }
            require(archive.length() <= ARCHIVE) { "备份超过 24 MB" }
            open().use { out -> archive.inputStream().use { it.copyTo(out) } }
        } finally { archive.delete() }
    }

    private fun validate(name: String, data: ByteArray) {
        if (name.startsWith("manual/")) {
            val doc = JSONObject(String(data, Charsets.UTF_8))
            require(Timing.lines(doc, 0).any { !it.text.isNullOrBlank() }) { "手动歌词无效" }
        } else {
            val header = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, header)
            require(header.outWidth in 1..1400 && header.outHeight in 1..1400) { "封面尺寸无效" }
            requireNotNull(BitmapFactory.decodeByteArray(data, 0, data.size)) { "封面无效" }.recycle()
        }
    }

    fun restore(root: File, input: InputStream, current: JSONObject, commit: (JSONObject) -> Unit): Int =
        restore(root, input, current, false, commit)

    fun restore(root: File, input: InputStream, current: JSONObject, keepBindings: Boolean, commit: (JSONObject) -> Unit): Int {
        val stage = java.nio.file.Files.createTempDirectory(root.toPath(), "restore-").toFile()
        var cleanup = true
        try {
            val archive = File(stage, "backup.zip")
            archive.outputStream().use { out ->
                val buffer = ByteArray(16384)
                var size = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    size += n
                    require(n > 0 && size <= ARCHIVE) { "备份超过 24 MB 或读取失败" }
                    out.write(buffer, 0, n)
                }
            }
            val seen = mutableSetOf<String>()
            val restored = ZipFile(archive).use { zip ->
                require(zip.size() in 1..MAX_FILES+1) { "备份文件数量无效" }
                var total = 0L
                var options: JSONObject? = null
                for (entry in zip.entries()) {
                    val name = entry.name
                    require((name == OPTIONS || path.matches(name)) && seen.add(name)) { "未知或重复的备份项" }
                    require(entry.size in 1..limit(name).toLong()) { "备份项大小无效" }
                    total += entry.size
                    require(total <= EXPANDED) { "备份解压后过大" }
                    val bytes = zip.getInputStream(entry).use { it.readLimited(entry.size.toInt()) }
                    require(bytes.size.toLong() == entry.size && CRC32().apply { update(bytes) }.value == entry.crc) { "备份校验失败" }
                    if (name == OPTIONS) options = JSONObject(String(bytes, Charsets.UTF_8)) else {
                        validate(name, bytes)
                        File(stage, name).apply { parentFile!!.mkdirs(); writeBytes(bytes) }
                    }
                }
                requireNotNull(options) { "备份缺少配置文件" }
            }
            val archived = records(restored)
            require(seen.containsAll(archived)) { "备份缺少绑定的歌词或封面" }
            if (keepBindings) {
                for (key in restored.keys().asSequence().toList()) {
                    if (key.substringBefore('.') in RecordingBindings.fields &&
                        validKey.matches(key.substringAfter('.')) && current.has(key)) restored.remove(key)
                }
            }
            val names = records(restored)
            val merged = JSONObject(current.toString())
            for (key in restored.keys()) if (key != "clear" && key != "retry" && key !in excluded) {
                if (key == CloudTransfer.BOOKMARKS) {
                    val incoming = restored.get(key) as? String ?: error("收藏索引格式无效")
                    merged.put(key, CloudTransfer.merge(current.txt(key), incoming))
                } else merged.put(key, restored.get(key))
            }
            // Force both host processes to refresh their copies even for a restored old revision.
            val now = System.currentTimeMillis()
            for (name in names) {
                val key = name.replace('/', '.')
                merged.put(key, if (current.optLong(key) == now) now+1 else now)
            }
            require(merged.toString().toByteArray().size <= limit(OPTIONS)) { "合并后配置过大" }
            val undo = mutableListOf<Pair<File,File?>>()
            try {
                for (name in names) {
                    val dest = File(root, name)
                    dest.parentFile!!.mkdirs()
                    val old = if (dest.exists()) File(stage, "old-${undo.size}").also {
                        check(dest.isFile && dest.renameTo(it)) { "无法暂存原文件" }
                    } else null
                    undo.add(dest to old)
                    check(File(stage, name).renameTo(dest)) { "无法恢复文件" }
                }
                commit(merged)
            } catch (t: Throwable) {
                for ((dest, old) in undo.asReversed()) {
                    if (old != null) { if (!old.renameTo(dest)) cleanup = false }
                    else if (dest.exists() && !dest.delete()) cleanup = false
                }
                check(cleanup) { "回滚未完成，原文件保存在 ${stage.name}" }
                throw t
            }
            return names.size
        } finally { if (cleanup) stage.deleteRecursively() }
    }
}
