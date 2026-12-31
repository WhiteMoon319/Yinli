package io.github.whitemoon319.yinli

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.window.WindowDialog
import android.net.Uri

/**
 * 独立应用内的“扩展音源”页面（Compose / Miuix）。
 *
 * 页面只负责交互与展示：校验、抓取与安装由 [ExtImport] 在 SettingsActivity.work
 * 的后台线程完成；源元数据与脚本由 [ExtStore] 保存在音璃应用私有目录，并通过
 * options 同步给 QQ 音乐进程。
 */
@Composable
internal fun SettingsActivity.extSettings() {
    val ctx = applicationContext
    // 读取 settings 状态以便 options 变化（导入/启停/排序/删除）时重组。
    val list = settings.let { ExtStore.sources(ctx) }
    val on = settings.enabled(ExtKeys.ON)
    val replace = settings.enabled(ExtKeys.REPLACE)
    val quality = ExtQuality.of(settings.txt(ExtKeys.QUALITY))

    group("扩展音源 · LX Music / MusicFree") {
        row(
            "启用扩展音源",
            if (on) "已开启 · 搜索词与音频请求会发送给所选音源" else "未开启 · 开启前请阅读来源与隐私说明",
            action = { if (on) disableExtOn() else askExtOn() },
        ) {
            Switch(checked = on, onCheckedChange = { checked -> if (checked) askExtOn() else disableExtOn() })
        }
        row(
            "自动替换无法播放的歌曲",
            when {
                replace && on -> "已开启 · 播放失败时并发搜索已启用音源"
                replace -> "已开启但暂不生效 · 请先开启扩展音源"
                on -> "未开启 · 仅手动替换；开启后自动尝试可播放版本"
                else -> "需先开启扩展音源；播放失败时自动尝试替换"
            },
            action = { askExtReplace(on, replace) },
        ) {
            Switch(checked = replace, onCheckedChange = { checked -> askExtReplace(on, !checked) })
        }
        row(
            "首选音质",
            "${quality.label} · ${ExtUi.qualityHint(quality)} · 不可用时按音源能力自动回退",
            action = {
                choice(
                    "首选音质",
                    ExtQuality.entries.map { (if (it == quality) "✓  " else "") + it.label + "  ·  " + ExtUi.qualityHint(it) },
                ) { index -> change(ExtKeys.QUALITY, ExtQuality.entries[index].id) }
            },
        )
    }

    group("已添加音源 · ${list.size}") {
        if (list.isEmpty()) {
            Text(
                "还没有添加音源。请在下方选择「从文件导入」「从链接导入」或「粘贴脚本导入」。单个脚本不超过 1 MiB，最多 ${ExtKeys.MAX_SOURCES} 个。",
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 13.sp,
            )
        }
        list.forEach { source ->
            row(source.name, ExtUi.subtitle(source), action = { openExtSource(source.id) }) {
                Switch(checked = source.enabled, onCheckedChange = { checked -> setExtEnabled(source.id, checked) })
            }
        }
    }

    group("添加音源") {
        row("从文件导入", "选择 .js 脚本或订阅 .json，文件不超过 2 MiB", action = {
            if (extReady()) documents.pickExt()
        })
        row("从链接导入", "单脚本链接，或 MusicFree / LX 订阅 JSON（最多 30 项）", action = {
            if (extReady()) {
                extPrompt(
                    title = "从链接导入",
                    hint = "仅支持 HTTPS（脚本/订阅下载必须加密）。链接指向订阅 JSON 时会逐个抓取并校验其中的脚本；单个失败不影响其它项。",
                    confirm = "导入",
                    maxLength = 2048,
                ) { text ->
                    val url = text.trim()
                    if (!httpsLink(url)) toast("请输入 https:// 链接") else startExtUrlImport(url)
                }
            }
        })
        row("粘贴脚本导入", "粘贴 LX Music 或 MusicFree 脚本全文，或订阅 JSON", action = {
            if (extReady()) {
                extPrompt(
                    title = "粘贴脚本导入",
                    hint = "脚本只在本地校验后保存，不会上传。若粘贴的是订阅 JSON，会抓取其中列出的脚本。",
                    confirm = "导入",
                    multiline = true,
                    maxLength = 1_048_576,
                ) { text ->
                    if (text.isBlank()) toast("请先粘贴脚本") else startExtTextImport(text)
                }
            }
        })
    }

    group("更新") {
        toggle(
            ExtKeys.AUTO_UPDATE,
            "自动更新订阅源",
            "每次启动 QQ 音乐（冷启动宿主）时检查一次；仅更新带链接/订阅的源",
        )
        val updateable = list.count { it.url.isNotBlank() || it.subscription.isNotBlank() }
        val lastCheck = settings.optLong(ExtKeys.UPDATE_AT, 0L)
        row(
            "立即检查更新",
            if (updateable == 0) {
                "没有带链接或订阅的源 · 本地导入/粘贴的源不会自动更新"
            } else {
                "$updateable 个源可更新 · 上次检查 ${ExtUi.time(lastCheck)}"
            },
            action = { startExtUpdate() },
        )
    }

    group("使用说明与限制") {
        row("运行方式", "脚本在受限 QuickJS 沙箱中运行，可访问网络；不支持任意原生扩展。")
        row("匹配与替换", "自动替换要求标题、歌手与时长匹配，只采用通过音频探测的候选；失败时保留原曲。")
        row("隐私与合规", "搜索词和音频请求会发送给第三方音源；不提供会员权益或版权解除，仅播放你有权使用的内容。")
    }
    Text(
        "LX Music 与 MusicFree 为各自项目；音璃仅提供兼容运行环境，不内置、不推荐第三方音源；请自行确认来源与合法性。测试音源不会播放或下载音频。",
        Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        fontSize = 12.sp,
    )
}

// ---------- 全局开关 ----------

private fun SettingsActivity.askExtOn() {
    if (!extReady()) return
    overlay = {
        WindowDialog(
            show = true,
            title = "启用扩展音源",
            summary = "扩展音源是第三方脚本，运行在受限沙箱中，但仍可访问网络。启用后，音璃会把你的搜索词和音频请求发送给所选音源；脚本的行为和内容不由音璃控制，请只导入你信任的来源。\n\n音璃不内置、不推荐任何第三方音源，不提供会员权益或版权解除。请仅播放你有权使用的内容。",
            onDismissRequest = { overlay = null },
        ) {
            Column { buttons("同意并开启") { change(ExtKeys.ON, true); toast("扩展音源已开启") } }
        }
    }
}

private fun SettingsActivity.disableExtOn() {
    if (!extReady()) return
    change(ExtKeys.ON, false)
    toast(if (settings.enabled(ExtKeys.REPLACE)) "已关闭扩展音源 · 自动替换暂停，设置已保留" else "已关闭扩展音源")
}

/** [turnOn] 为 true 时走“开启”分支；为 false 时关闭自动替换。 */
private fun SettingsActivity.askExtReplace(on: Boolean, turnOn: Boolean) {
    if (!extReady()) return
    if (!turnOn) {
        change(ExtKeys.REPLACE, false)
        return
    }
    if (on) {
        change(ExtKeys.REPLACE, true)
        toast("自动替换已开启")
        return
    }
    overlay = {
        WindowDialog(
            show = true,
            title = "自动替换需要扩展音源",
            summary = "扩展音源尚未开启。开启后，QQ 音乐播放失败的歌曲会并发搜索已启用音源，采用最先返回且通过匹配校验的版本。搜索词与音频请求会发送给所选音源；音璃不提供会员权益，请仅播放你有权使用的内容。",
            onDismissRequest = { overlay = null },
        ) {
            Column {
                buttons("同意并开启") {
                    change(ExtKeys.ON, true)
                    change(ExtKeys.REPLACE, true)
                    toast("已开启扩展音源与自动替换")
                }
            }
        }
    }
}

// ---------- 导入 ----------

private fun SettingsActivity.extReady(): Boolean {
    if (busy.isBlank()) return true
    toast("正在处理，请稍候")
    return false
}

private fun SettingsActivity.httpsLink(text: String): Boolean =
    text.startsWith("https://", ignoreCase = true)

private fun SettingsActivity.startExtUrlImport(url: String) {
    if (!extReady()) return
    work("正在导入音源") {
        val result = ExtImport.importUrl(applicationContext, url)
        deliverExtResult(result)
    }
}

private fun SettingsActivity.startExtTextImport(text: String) {
    if (!extReady()) return
    work("正在导入音源") {
        val result = ExtImport.importText(applicationContext, text)
        deliverExtResult(result)
    }
}

internal fun SettingsActivity.importExtFile(uri: Uri) {
    if (!extReady()) return
    work("正在校验音源") {
        val result = try {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readLimited(ExtImport.LOCAL_FILE_LIMIT) }
                ?: error("无法读取所选文件")
            ExtImport.importFile(applicationContext, bytes)
        } catch (e: Exception) {
            ExtImport.failure(e)
        }
        deliverExtResult(result)
    }
}

/** 后台任务完成后回到主线程展示；离开扩展音源页时只提示，不弹出覆盖层。 */
private fun SettingsActivity.deliverExtResult(result: ExtImport.Result) {
    runOnUiThread {
        if (isFinishing || isDestroyed) return@runOnUiThread
        if (page == SettingsPage.EXT) showExtResult(result) else toast(result.message)
    }
}

internal fun SettingsActivity.showExtResult(result: ExtImport.Result) {
    if (result.ok && result.failed == 0) {
        toast(result.message)
        return
    }
    overlay = {
        WindowDialog(
            show = true,
            title = if (result.ok) "部分音源未导入" else "导入失败",
            summary = result.message,
            onDismissRequest = { overlay = null },
        ) {
            Column(Modifier.fillMaxWidth()) {
                TextButton("关闭", { overlay = null }, Modifier.fillMaxWidth())
            }
        }
    }
}

// ---------- 更新 ----------

private fun SettingsActivity.startExtUpdate() {
    if (!extReady()) return
    work("正在检查更新") {
        val results = ExtUpdater.updateAll(applicationContext, true)
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            if (page == SettingsPage.EXT) showExtUpdateResult(results) else toast(ExtUpdater.summary(results))
        }
    }
}

private fun SettingsActivity.startExtSingleUpdate(id: String) {
    if (!extReady()) return
    work("正在更新音源") {
        val results = ExtUpdater.updateOne(applicationContext, id)
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            toast(ExtUpdater.summary(results))
        }
    }
}

internal fun SettingsActivity.showExtUpdateResult(results: List<ExtUpdater.Result>) {
    val summary = ExtUpdater.summary(results)
    overlay = {
        WindowDialog(show = true, title = "检查更新", summary = summary, onDismissRequest = { overlay = null }) {
            Column(Modifier.fillMaxWidth()) {
                if (results.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 280.dp).overScrollVertical()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        results.forEach { result ->
                            Text(
                                ExtUpdater.line(result),
                                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
                                color = if (result.status == ExtUpdater.Status.FAILED) Color(0xFFE5484D) else MiuixTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                TextButton("关闭", { overlay = null }, Modifier.fillMaxWidth())
            }
        }
    }
}

// ---------- 源详情 ----------

private fun SettingsActivity.openExtSource(id: String) {
    if (!extReady()) return
    overlay = { ExtSourceDialog(id) }
}

private fun SettingsActivity.setExtEnabled(id: String, enabled: Boolean) {
    if (!extReady()) return
    runCatching { ExtStore.setEnabled(applicationContext, id, enabled) }
        .onFailure { toast("设置未保存：${ExtImport.explain(it)}") }
}

private fun SettingsActivity.moveExtSource(id: String, target: Int) {
    if (!extReady()) return
    val ids = ExtStore.sources(applicationContext).map { it.id }.toMutableList()
    val from = ids.indexOf(id)
    if (from < 0) return
    val to = target.coerceIn(0, ids.lastIndex)
    if (from == to) return
    ids.removeAt(from)
    ids.add(to, id)
    runCatching { ExtStore.reorder(applicationContext, ids) }
        .onFailure { toast("排序未保存：${ExtImport.explain(it)}") }
}

private fun SettingsActivity.extReimport(name: String) {
    if (!extReady()) return
    extPrompt(
        title = "重新导入 · $name",
        hint = "输入单脚本或订阅链接。导入名称与作者相同的脚本会更新现有音源（保留启用状态与顺序）。",
        confirm = "导入",
        maxLength = 2048,
    ) { text ->
        val url = text.trim()
        if (!httpsLink(url)) toast("请输入 https:// 链接") else startExtUrlImport(url)
    }
}

@Composable
private fun SettingsActivity.ExtSourceDialog(id: String) {
    val ctx = applicationContext
    val list = settings.let { ExtStore.sources(ctx) }
    val index = list.indexOfFirst { it.id == id }
    val source = list.getOrNull(index)
    if (source == null) {
        LaunchedEffect(id) { overlay = null }
        return
    }
    WindowDialog(
        show = true,
        title = source.name,
        summary = source.description.takeIf { it.isNotBlank() },
        onDismissRequest = { overlay = null },
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 280.dp).overScrollVertical()
                    .verticalScroll(rememberScrollState()),
            ) {
                extInfo("类型", source.kind.label)
                extInfo("版本", source.version.ifBlank { "未声明" })
                extInfo("作者", source.author.ifBlank { "未声明" })
                extInfo("能力", ExtUi.capability(source))
                extInfo("平台", source.platforms.joinToString(" / ").ifBlank { "未声明" })
                if (source.homepage.isNotBlank()) extInfo("主页", source.homepage)
                extInfo("脚本", "${(source.size + 1023) / 1024} KiB · 顺序 ${index + 1}/${list.size}")
                if (source.url.isNotBlank() || source.subscription.isNotBlank()) {
                    if (source.url.isNotBlank()) extInfo("更新来源", source.url)
                    if (source.subscription.isNotBlank()) extInfo("订阅", source.subscription)
                } else {
                    extInfo("更新", "本地导入，无法自动更新")
                }
                extInfo("上次检查", ExtUi.time(source.checkedAt, "尚未检查"))
                if (source.error.isNotBlank()) extInfo("上次失败", source.error)
            }
            Spacer(Modifier.height(6.dp))
            BasicComponent(
                title = if (source.enabled) "已启用" else "已停用",
                summary = "顺序 ${index + 1}/${list.size} · 越靠前优先级越高",
                onClick = { setExtEnabled(id, !source.enabled) },
                endActions = { Switch(checked = source.enabled, onCheckedChange = { checked -> setExtEnabled(id, checked) }) },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (index > 0) TextButton("上移", { moveExtSource(id, index - 1) }, Modifier.weight(1f))
                if (index < list.lastIndex) TextButton("下移", { moveExtSource(id, index + 1) }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TextButton("测试搜索", {
                    if (extReady()) overlay = { ExtTestDialog(id) }
                }, Modifier.weight(1f))
                TextButton("重新导入", {
                    if (extReady()) extReimport(source.name)
                }, Modifier.weight(1f))
            }
            if (source.url.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                TextButton("更新此源", {
                    if (extReady()) startExtSingleUpdate(id)
                }, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TextButton("删除音源", {
                    if (extReady()) overlay = { ExtDeleteDialog(source) }
                }, Modifier.weight(1f))
                TextButton("关闭", { overlay = null }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SettingsActivity.ExtDeleteDialog(source: ExtSource) {
    WindowDialog(
        show = true,
        title = "删除音源？",
        summary = "将移除「${source.name}」及其本地脚本。QQ 音乐内的脚本副本会在下次同步后清理。",
        onDismissRequest = { overlay = null },
    ) {
        Column {
            buttons("删除") {
                runCatching { ExtStore.remove(applicationContext, source.id) }
                    .onSuccess { toast("已删除「${source.name}」") }
                    .onFailure { toast("删除失败：${ExtImport.explain(it)}") }
            }
        }
    }
}

// ---------- 测试 ----------

@Composable
private fun SettingsActivity.ExtTestDialog(id: String) {
    val source = settings.let { ExtStore.sources(applicationContext) }.firstOrNull { it.id == id }
    if (source == null) {
        LaunchedEffect(id) { overlay = null }
        return
    }
    val title = rememberTextFieldState()
    val artist = rememberTextFieldState()
    WindowDialog(
        show = true,
        title = "测试音源",
        summary = "在「${source.name}」上搜索并尝试取回首条候选的地址。不会播放或下载音频。",
        onDismissRequest = { overlay = null },
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                "歌名",
                Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 13.sp,
            )
            TextField(
                state = title,
                modifier = Modifier.fillMaxWidth(),
                inputTransformation = InputTransformation.maxLengthTrim(80),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Text(
                "歌手（可选）",
                Modifier.padding(start = 4.dp, top = 12.dp, bottom = 6.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 13.sp,
            )
            TextField(
                state = artist,
                modifier = Modifier.fillMaxWidth(),
                inputTransformation = InputTransformation.maxLengthTrim(80),
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            extDialogButtons("开始测试") {
                val q = title.text.toString().trim()
                if (q.isEmpty()) {
                    toast("请输入歌名")
                    false
                } else {
                    startExtTest(id, q, artist.text.toString().trim())
                    true
                }
            }
        }
    }
}

private fun SettingsActivity.startExtTest(id: String, title: String, artist: String) {
    if (!extReady()) return
    val query = ExtQuery(title, artist)
    val quality = ExtQuality.of(settings.txt(ExtKeys.QUALITY))
    work("正在测试音源") {
        val result = try {
            // 目录需要当前配置才能读取脚本；重复 configure 是安全的。
            ExtCatalog.configure(applicationContext, options())
            ExtCatalog.test(id, query, quality, 12000)
        } catch (e: Exception) {
            ExtTestResult(message = ExtImport.explain(e))
        }
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            if (page == SettingsPage.EXT) overlay = { ExtTestResultDialog(id, query, result) }
            else toast(result.message.ifBlank { "测试完成" })
        }
    }
}

@Composable
private fun SettingsActivity.ExtTestResultDialog(id: String, query: ExtQuery, result: ExtTestResult) {
    val name = settings.let { ExtStore.sources(applicationContext) }.firstOrNull { it.id == id }?.name ?: "音源"
    WindowDialog(show = true, title = "测试结果 · $name", onDismissRequest = { overlay = null }) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                "搜索：${query.keyword}",
                Modifier.padding(start = 4.dp, bottom = 8.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 13.sp,
            )
            extInfo("候选", "${result.candidates} 首")
            extInfo("首条", result.first.ifBlank { "—" })
            extInfo(
                "取址",
                when {
                    result.resolved -> "成功取得可播放地址"
                    result.candidates > 0 -> "未取得可播放地址"
                    else -> "未执行"
                },
            )
            if (result.message.isNotBlank()) extInfo("说明", result.message)
            Text(
                "测试只执行搜索与首条取址，不会播放或下载音频。",
                Modifier.padding(start = 4.dp, top = 8.dp, bottom = 4.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton("再测一次", { if (extReady()) overlay = { ExtTestDialog(id) } }, Modifier.weight(1f))
                TextButton("关闭", { overlay = null }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun extInfo(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(label, Modifier.width(56.dp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 13.sp)
        Text(value, Modifier.weight(1f), color = MiuixTheme.colorScheme.onSurface, fontSize = 13.sp)
    }
}
