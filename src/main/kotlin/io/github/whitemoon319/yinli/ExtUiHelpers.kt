package io.github.whitemoon319.yinli

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.window.WindowDialog

/** 扩展音源在各个入口（独立应用页面、音源页入口、QQ 内页面）共用的展示文案。 */
internal object ExtUi {
    fun capability(source: ExtSource): String {
        val parts = ArrayList<String>(3)
        if (source.platforms.isNotEmpty()) parts.add("${source.platforms.size} 个平台")
        if (source.supportsSearch) parts.add("可搜索")
        if (source.supportsPlay) parts.add("可播放")
        return parts.joinToString(" · ").ifBlank { "能力未声明" }
    }

    /** 类型 · 版本/作者 · 能力；有上次失败时优先提示错误。 */
    fun subtitle(source: ExtSource): String {
        if (source.error.isNotBlank()) {
            return "${source.kind.label} · 上次失败：${source.error.take(60)}"
        }
        val head = buildString {
            append(source.kind.label)
            source.version.trim().takeIf { it.isNotEmpty() }?.let { append(" ").append(it.take(20)) }
            source.author.trim().takeIf { it.isNotEmpty() }?.let { append(" · ").append(it.take(20)) }
        }
        return "$head · ${capability(source)}"
    }

    /** 入口摘要。 */
    fun summary(sources: List<ExtSource>, on: Boolean, replace: Boolean): String {
        if (sources.isEmpty()) return "未添加 · LX Music / MusicFree"
        if (!on) return "已添加 ${sources.size} 个 · 总开关未开启"
        val enabled = sources.count { it.enabled }
        return "已启用 $enabled 个 / 共 ${sources.size} 个" + if (replace) " · 自动替换已开启" else ""
    }

    fun qualityHint(quality: ExtQuality): String = when (quality) {
        ExtQuality.STANDARD -> "128k · 更省流量"
        ExtQuality.HIGH -> "320k · 推荐"
        ExtQuality.LOSSLESS -> "无损 · 需要更多流量"
        ExtQuality.HIRES -> "Hi-Res · 取决于音源"
    }

    /** 检查时间的简短展示；0 或负数显示 [never]。 */
    fun time(ms: Long, never: String = "从未检查"): String {
        if (ms <= 0L) return never
        return java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ms))
    }
}

/** 通用文本输入弹窗：确定后先关闭弹窗再回调（回调里可以安全地启动后台任务）。 */
internal fun SettingsActivity.extPrompt(
    title: String,
    hint: String,
    confirm: String = "确定",
    initial: String = "",
    multiline: Boolean = false,
    maxLength: Int = 2048,
    onConfirm: (String) -> Unit,
) {
    overlay = {
        val field = rememberTextFieldState(initialText = initial)
        WindowDialog(show = true, title = title, summary = hint.takeIf { it.isNotBlank() }, onDismissRequest = { overlay = null }) {
            Column(Modifier.fillMaxWidth()) {
                TextField(
                    state = field,
                    modifier = Modifier.fillMaxWidth().then(if (multiline) Modifier.heightIn(min = 140.dp, max = 260.dp) else Modifier),
                    inputTransformation = InputTransformation.maxLengthTrim(maxLength),
                    lineLimits = if (multiline) TextFieldLineLimits.Default else TextFieldLineLimits.SingleLine,
                )
                buttons(confirm) { onConfirm(field.text.toString().trim()) }
            }
        }
    }
}

/**
 * 带校验的确认/取消按钮。accept 返回 false 表示输入不合法，弹窗保持打开并保留用户输入。
 */
@Composable
internal fun SettingsActivity.extDialogButtons(confirm: String, accept: () -> Boolean) {
    val current = remember(overlay) { currentAction() }
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton("取消", { overlay = null }, Modifier.weight(1f))
        TextButton(confirm, { if (current() && accept()) overlay = null }, Modifier.weight(1f), colors = ButtonDefaults.textButtonColorsPrimary())
    }
}
