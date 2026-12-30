package io.github.whitemoon319.yinli

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import top.yukonga.miuix.kmp.window.WindowDialog
import android.content.Intent
import org.json.JSONObject

private fun compareVersion(a: String, b: String): Int {
    val pa = a.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
    val pb = b.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(pa.size, pb.size)) {
        val x = pa.getOrElse(i) { 0 }; val y = pb.getOrElse(i) { 0 }
        if (x != y) return x.compareTo(y)
    }
    return 0
}
internal fun SettingsActivity.checkUpdate() {
    val stillHere = currentAction()
    work("正在检查更新") {
        val body = String(web("https://api.github.com/repos/WhiteMoon319/Yinli/releases/latest"), Charsets.UTF_8)
        val release = AppRelease.parse(JSONObject(body))
        val current = appVersion()
        val order = compareVersion(release.version, current)
        val apk = release.apk?.takeIf { order > 0 }
        val notes = UpdateNotes { openReleaseUrl(it) }.render(release, apk != null)
        runOnUiThread {
            if (!stillHere()) return@runOnUiThread
            if (order < 0) { toast("当前已是最新版本 v$current"); return@runOnUiThread }
            val title = if (order == 0) "已是最新版 v$current" else "发现新版本 v${release.version}"
            overlay = {
                val dark = isSystemInDarkTheme()
                Dialog(onDismissRequest = { overlay = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
                    key(dark) {
                        AndroidView(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                .widthIn(max = 520.dp).fillMaxWidth().heightIn(max = 640.dp),
                            factory = { context ->
                                UpdatePanel(context, dark, title, notes, apk != null, { overlay = null }) {
                                    openReleaseUrl(apk ?: release.page)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun SettingsActivity.openReleaseUrl(url: String) {
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
        .onFailure { toast("无法打开链接，请检查浏览器设置") }
}

internal fun SettingsActivity.confirmClear() {
    overlay = {
        WindowDialog(show=true,title="清理自动缓存",summary="保留手动匹配、单曲编辑和自定义封面。",onDismissRequest={ overlay=null }) {
            Column { buttons("清理") {
                work("清理中") {
                    java.io.File(filesDir,"yinli/lyrics").deleteRecursively()
                    runOnUiThread { change("clear",System.currentTimeMillis());toast("已清理自动缓存") }
                }
            } }
        }
    }
}

internal fun SettingsActivity.diagnostics() {
    val pref = prefs()
    val now = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())
    val text = buildString {
        appendLine("===== 音璃完整日志 =====")
        appendLine("导出时间: $now")
        appendLine("音璃: ${appVersion()} · 包名 ${packageName}")
        appendLine("Android: ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT}) · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        appendLine("QQ音乐: ${qqVersion()}")
        appendLine("LSPosed 作用域: com.tencent.qqmusic")
        appendLine()
        appendLine("===== 适配记录 =====")
        for (k in listOf("main", "service")) {
            val j = json(pref.getString(k, null))
            if (j.length() == 0) { appendLine("$k: 暂无记录"); continue }
            appendLine("[$k]")
            appendLine(" 版本=${j.txt("version")} 时间=${fmtTime(j.optLong("time"))}")
            appendLine(" 能力=${j.txt("cap")}")
            if (j.txt("tabs").isNotEmpty()) appendLine(" 标签=${j.txt("tabs")}")
            if (j.txt("top").isNotEmpty()) appendLine(" 首页分类=${j.txt("top")}")
        }
        appendLine()
        appendLine("===== 功能开关 =====")
        settings.keys().forEach { if ('.' !in it) appendLine("$it=${settings.opt(it)}") }
        appendLine()
        appendLine("===== 事件日志 =====")
        appendLine(pref.getString("log", "暂无记录"))
        appendLine()
        appendLine("===== 歌词/匹配事件 =====")
        appendLine(readLogFile("lyrics.log", 80_000))
        appendLine()
        appendLine("===== 模块运行日志 =====")
        appendLine(readLogFile("main.log", 180_000))
        appendLine()
        appendLine("===== 播放服务日志 =====")
        appendLine(readLogFile("service.log", 120_000))
        appendLine()
        appendLine("===== 当前歌曲状态 =====")
        val song = json(pref.getString("song", null))
        if (song.length() == 0) appendLine("暂无")
        else appendLine("歌名=${song.txt("title")} 歌手=${song.txt("artist")} 时长=${song.optLong("duration")} 音频=${song.txt("audio")}")
        val state = json(pref.getString("lyricState", null))
        appendLine("歌词状态=${state.txt("text", "暂无")}")
    }
    documents.saveText("Yinli-log-${java.text.SimpleDateFormat("MMdd-HHmm", java.util.Locale.US).format(java.util.Date())}.txt",text.toByteArray())
}

internal fun SettingsActivity.appVersion(): String = runCatching {
    packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
}.getOrNull() ?: ""

private fun SettingsActivity.qqVersion(): String = runCatching {
    packageManager.getPackageInfo(QQ, 0).versionName.orEmpty()
}.getOrNull() ?: "未知"

private fun fmtTime(ms: Long): String = if (ms <= 0) "?"
    else java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(ms))

/** 读取落盘的日志文件尾部。 */
private fun SettingsActivity.readLogFile(name: String, maxBytes: Int): String {
    val f = java.io.File(filesDir, "yinli/logs/$name")
    if (!f.isFile) return "暂无记录"
    return runCatching {
        val bytes = f.readBytes()
        val tail = if (bytes.size > maxBytes) bytes.copyOfRange(bytes.size - maxBytes, bytes.size) else bytes
        val s = String(tail, Charsets.UTF_8)
        (if (bytes.size > maxBytes) "…（仅保留末尾 ${maxBytes / 1024}KB）\n" else "") + s
    }.getOrElse { "读取失败: $it" }
}
