package io.github.whitemoon319.yinli

import androidx.compose.runtime.Composable
import org.json.JSONObject

@Composable
internal fun SettingsActivity.songPanel(song: JSONObject, status: JSONObject) {
    val id = song.bindingKey(settings)
    if (!validKey.matches(id)) { group("") { row("尚未识别当前歌曲", "打开 QQ 音乐播放一首歌后再回来") }; return }
    val portable = song.txt("portable")
    if (validKey.matches(portable)) group("网易云跨设备绑定") {
        if (id == portable) {
            row("已按网易云歌曲 ID 关联", "手动歌词、封面和偏移可随音璃备份迁移")
        } else {
            val conflict = RecordingBindings.has(settings, portable)
            row("迁移旧绑定", "将当前设备的旧记录关联到同一首网易云歌曲，导出备份前请先迁移", {
                val choices = if (conflict) listOf("冲突时保留已有跨设备设置", "冲突时采用本机设置") else listOf("确认迁移当前歌曲")
                choice("合并当前歌曲的绑定", choices) { index ->
                    work("迁移歌曲绑定") {
                        RecordingBindings.migrate(this@songPanel, id, portable, index == 1)
                        runOnUiThread { settings = options(); toast("已迁移，请重新导出备份") }
                    }
                }
            })
        }
    }
    group("歌曲信息 · 只覆盖模块内显示") {
        for ((k, label) in listOf("title" to "歌名", "artist" to "歌手", "album" to "专辑")) {
            val v = settings.txt("$k.$id", song.txt(k))
            row(label, v.ifEmpty { "未填写" }, { dialog("$label · 留空还原", v) { change("$k.$id", it.ifBlank { null }) } })
        }
        row("自定义封面", if (settings.has("cover.$id")) "已设置" else "从系统图库选择", { documents.selectCover(id) })
        if (settings.has("cover.$id")) row("还原封面", action = { record("cover", id).delete(); change("cover.$id", null) })
        row("音频参数", song.txt("audio").ifBlank { "暂无可读音频文件" } + "  ·  " + clock(song.optLong("duration")))
    }
    group("歌词 · 仅作用于这首歌") {
        number("shift.$id", "时间偏移", 0, -30000..30000, 100, "ms · 正数延后")
        val current = if (status.txt("key")==song.txt("key")) status.txt("text") else "等待 QQ 音乐同步"
        row("歌词来源", if (settings.has("manual.$id")) "手动指定" else current)
        if (!settings.has("manual.$id")) row("重新自动匹配", "先读取本地和当前播放的歌词，再尝试所选音源", { change("retry",System.currentTimeMillis()) })
        row("手动匹配", "自动匹配不准确时可指定其他版本", { search(id,song) })
        row("导入歌词文件", "支持 LRC / YRC / KRC，自动识别编码与格式", { documents.selectLyrics(id,song.optLong("duration")) })
        row("粘贴剪贴板歌词", "从剪贴板读取 LRC / YRC 并绑定当前歌曲", { pasteLyrics(id, song.optLong("duration")) })
        if (settings.has("manual.$id")) row("恢复自动匹配", action = { record("manual", id).delete(); change("manual.$id", null) })
        row("导出歌词", "支持 LRC、YRC、明文 QRC。缺少逐字数据时按字估算。", { choice("导出格式", listOf("LRC", "YRC", "QRC")) { export(id, song, listOf("lrc", "yrc", "qrc")[it]) } })
    }
}

internal fun SettingsActivity.importBytes(id: String, bytes: ByteArray, duration: Long) {
    val krc = Krc.decode(bytes)
    if (krc != null) {
        val parsed = Krc.parse(krc)
        if (parsed != null) { importDoc(id, parsed.first, parsed.second, duration); return }
    }
    importText(id, Utils.decodeText(bytes)?.trim().orEmpty(), duration)
}
internal fun SettingsActivity.importText(id: String, text: String, duration: Long) {
    require(text.length in 5..420000) { "歌词文本为空或过大" }
    val isYrc = Regex("(?m)^\\[\\d+,\\d+]").containsMatchIn(text)
    if (isYrc) return importDoc(id, text, "", duration)
    val parsed = EnhancedLrc.parse(text, duration)
    importDoc(id, parsed.yrc.orEmpty(), parsed.lrc, duration)
}
internal fun SettingsActivity.importDoc(id: String, yrc: String, lrc: String, duration: Long) {
    val doc = JSONObject().put("source", "手动导入").put("cover", "").put("yrc", yrc).put("lrc", lrc)
    val lines = Timing.lines(doc, duration)
    require(lines.isNotEmpty()) { "没有识别到时间轴，请确认是 LRC、YRC 或 KRC 歌词" }
    if (lrc.isBlank()) doc.put("lrc", Timing.render(lines, "lrc"))
    val data = doc.toString().toByteArray()
    require(data.size <= 420_000) { "转换后的歌词文件过大" }
    record("manual", id).store(data)
    runOnUiThread { change("manual.$id", System.currentTimeMillis()); toast("已绑定，下次加载该曲时替换原生歌词") }
}
internal fun SettingsActivity.pasteLyrics(id: String, duration: Long) {
    val text = runCatching {
        val clipboard = getSystemService(android.content.ClipboardManager::class.java)
        clipboard?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty().trim()
    }.getOrDefault("")
    if (text.length !in 5..420000) { toast("剪贴板没有可用的 LRC 或 YRC 歌词"); return }
    work("正在导入歌词") { importText(id, text, duration) }
}

internal fun SettingsActivity.search(id: String, song: JSONObject) {
    dialog("输入歌名或歌手", song.txt("title") + " " + song.txt("artist")) { q ->
        if (q.isBlank()) return@dialog
        choice("选择歌词来源", sources) { i ->
            work("正在搜索 ${sources[i]}") {
                val hits = Library.search(sources[i], q)
                if (hits.isEmpty()) toast("没有匹配结果，可换一个来源")
                else runOnUiThread {
                    if (!isFinishing && !isDestroyed) choice("为「${song.txt("title")}」匹配", hits.map { "${it.title} · ${it.artist}  ${clock(it.duration)}" }) { n ->
                        work("获取歌词") {
                            val hit = hits[n]
                            val doc = Library.download(hit)?.document(hit.source) ?: error("该版本没有可用歌词")
                            val bytes = doc.toString().toByteArray()
                            require(bytes.size <= 420000 && Timing.lines(doc, song.optLong("duration")).isNotEmpty()) { "没有可用时间轴" }
                            record("manual", id).store(bytes)
                            runOnUiThread { change("manual.$id", System.currentTimeMillis()); toast("已绑定，下次加载该曲时替换原生歌词") }
                        }
                    }
                }
            }
        }
    }
}
internal fun SettingsActivity.export(id: String, song: JSONObject, type: String) {
    val offset = settings.optLong("shift.$id")
    work("整理时间轴") {
        val doc = record("manual", id).takeIf { it.isFile }?.asJson() ?: record("lyrics", song.txt("key")).asJson()
        val lines = Timing.lines(doc, song.optLong("duration"), offset)
        require(lines.isNotEmpty()) { "还未读取到歌词，请重新播放或手动匹配" }
        val bytes = Timing.render(lines, type).toByteArray()
        runOnUiThread { documents.saveText(song.txt("title").replace('/', '_') + ".$type",bytes) }
    }
}
