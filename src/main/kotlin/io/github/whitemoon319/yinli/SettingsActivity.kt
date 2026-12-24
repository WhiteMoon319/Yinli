package io.github.whitemoon319.yinli

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Layers
import top.yukonga.miuix.kmp.icon.extended.Play
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class SettingsActivity : ComponentActivity() {
    private var page by mutableStateOf("")
    private var settings by mutableStateOf(JSONObject())
    private var revision by mutableIntStateOf(0)
    private var busy by mutableStateOf("")
    private val io = Executors.newSingleThreadExecutor()
    // Provider and Activity share the same process. The in-memory preference callback
    // arrives before a cross-process content notification can be batched in the background.
    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, name ->
        if (name == "song" || name == "lyricState" || name == "main" || name == "service") revision++
    }
    private val refreshHandler = Handler(Looper.getMainLooper())
    private var visible = false
    private var requestedPage: String? = null
    private val checkSong = object : Runnable {
        override fun run() {
            if (!visible || (page.isNotEmpty() && page != "当前歌曲")) return
            contentResolver.notifyChange(currentUri, null, 0)
            refreshHandler.postDelayed(this, 1250L)
        }
    }
    private fun requestSong() {
        refreshHandler.removeCallbacks(checkSong)
        if (!visible || (page.isNotEmpty() && page != "当前歌曲")) { requestedPage=null; return }
        if (requestedPage!=page) contentResolver.notifyChange(currentUri.buildUpon().appendPath("open").build(),null,0)
        requestedPage=page
        refreshHandler.postDelayed(checkSong, 1250L)
    }
    private var overlay by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var coverId = ""
    private var importId = ""
    private var pending: ByteArray? = null
    private val save = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val bytes = pending
        pending = null
        if (uri != null && bytes != null) work("正在写入") {
            requireNotNull(contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
            toast("导出成功")
        }
    }
    private var backupData: ByteArray? = null
    private val backupSave = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val bytes = backupData
        backupData = null
        if (uri != null && bytes != null) work("正在写入备份") {
            requireNotNull(contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
            toast("备份已导出")
        }
    }
    private val backupOpen = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work("正在恢复备份") {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("无法读取备份")
            restoreBackup(bytes)
        }
    }
    private val photo = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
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
    private val lyricsFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = importId
        if (uri != null && validKey.matches(id)) work("正在导入歌词") {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("无法读取文件")
            require(bytes.size in 1..420000) { "歌词文件过大" }
            importBytes(id, bytes, json(prefs().getString("song", null)).optLong("duration"))
        }
    }
    private fun importBytes(id: String, bytes: ByteArray, duration: Long) {
        val krc = Krc.decode(bytes)
        if (krc != null) {
            val parsed = Krc.parse(krc)
            if (parsed != null) { importDoc(id, parsed.first, parsed.second, duration); return }
        }
        importText(id, Utils.decodeText(bytes)?.trim().orEmpty(), duration)
    }
    private fun importText(id: String, text: String, duration: Long) {
        require(text.length in 5..420000) { "歌词文本为空或过大" }
        val isYrc = Regex("(?m)^\\[\\d+,\\d+]").containsMatchIn(text)
        importDoc(id, if (isYrc) text else "", if (isYrc) "" else text, duration)
    }
    private fun importDoc(id: String, yrc: String, lrc: String, duration: Long) {
        val doc = JSONObject().put("source", "手动导入").put("cover", "").put("yrc", yrc).put("lrc", lrc)
        val lines = Timing.lines(doc, duration)
        require(lines.isNotEmpty()) { "没有识别到时间轴，请确认是 LRC、YRC 或 KRC 歌词" }
        record("manual", id).store(doc.toString().toByteArray())
        runOnUiThread { change("manual.$id", System.currentTimeMillis()); toast("已绑定，下次加载该曲时替换原生歌词") }
    }
    private fun pasteLyrics(id: String, duration: Long) {
        val text = runCatching {
            val clipboard = getSystemService(android.content.ClipboardManager::class.java)
            clipboard?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty().trim()
        }.getOrDefault("")
        if (text.length !in 5..420000) { toast("剪贴板没有可用的 LRC 或 YRC 歌词"); return }
        work("正在导入歌词") { importText(id, text, duration) }
    }
    private fun exportBackup() {
        work("正在打包备份") {
            val out=ByteArrayOutputStream()
            ZipOutputStream(out).use { zip ->
                fun put(name:String, bytes:ByteArray) {
                    zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
                }
                put("options.json", settings.toString().toByteArray())
                for (kind in listOf("manual","cover")) {
                    val dir=java.io.File(filesDir,"yinli/$kind")
                    dir.listFiles()?.filter { it.isFile && validKey.matches(it.name) }?.forEach { f ->
                        if (f.length() in 1..8_500_000L) put("$kind/${f.name}", f.readBytes())
                    }
                }
            }
            backupData=out.toByteArray()
            val stamp=java.text.SimpleDateFormat("yyyyMMdd-HHmm",java.util.Locale.US).format(java.util.Date())
            runOnUiThread { backupSave.launch("Yinli-backup-$stamp.zip") }
        }
    }
    private fun readEntry(input: ZipInputStream, max: Int): ByteArray? {
        val out=ByteArrayOutputStream()
        val buf=ByteArray(16384)
        while (true) {
            val n=input.read(buf); if (n<0) break
            if (out.size()+n>max) return null
            out.write(buf,0,n)
        }
        return out.toByteArray()
    }
    private fun restoreBackup(bytes: ByteArray) {
        require(bytes.size in 1..24_000_000) { "备份文件过大" }
        var restored: JSONObject? = null
        var files = 0
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    when {
                        entry.name == "options.json" -> readEntry(zip, 260_000)?.let { restored = json(String(it, Charsets.UTF_8)) }
                        entry.name.startsWith("manual/") || entry.name.startsWith("cover/") -> {
                            val parts = entry.name.split('/')
                            if (parts.size == 2 && validKey.matches(parts[1])) {
                                val data = readEntry(zip, 8_500_000)
                                if (data != null && data.isNotEmpty()) { record(parts[0], parts[1]).store(data); files++ }
                            }
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        val opts = restored ?: error("备份缺少配置文件")
        val merged = json(settings.toString())
        val keys = opts.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k == "clear" || k == "retry") continue
            merged.put(k, opts.opt(k))
        }
        require(merged.toString().toByteArray().size <= 250_000) { "备份配置过大" }
        runOnUiThread { settings = merged; commitOptions(merged); toast("已恢复备份（$files 个文件）") }
    }
    private fun compareVersion(a: String, b: String): Int {
        val pa = a.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        val pb = b.split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }; val y = pb.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }
    private fun checkUpdate() {
        work("正在检查更新") {
            val body = String(web("https://api.github.com/repos/WhiteMoon319/Yinli/releases/latest"), Charsets.UTF_8)
            val release = JSONObject(body)
            val latest = release.txt("tag_name").removePrefix("v").ifBlank { error("发布信息缺少版本号") }
            val url = release.txt("html_url").ifBlank { "https://github.com/WhiteMoon319/Yinli/releases" }
            val notes = release.txt("body").lines().filter { it.isNotBlank() }.take(14).joinToString("\n")
            val current = appVersion()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (compareVersion(latest, current) <= 0) { toast("当前已是最新版本 v$current"); return@runOnUiThread }
                overlay = {
                    WindowDialog(show=true,title="发现新版本 v$latest",summary=notes.takeIf { it.isNotBlank() },onDismissRequest={overlay=null}) {
                        Column(Modifier.fillMaxWidth()) {
                            TextButton("打开发布页", {
                                overlay=null
                                runCatching { startActivity(Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url))) }.onFailure { toast("无法打开浏览器") }
                            }, Modifier.fillMaxWidth())
                            TextButton("稍后", { overlay=null }, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        settings = options()
        page = state?.getString("page").orEmpty()
        coverId = state?.getString("cover").orEmpty()
        importId = state?.getString("import").orEmpty()
        if (page.isBlank() && intent.getStringExtra("section") == "song") page = "当前歌曲"
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (overlay != null) overlay = null else if (page.isNotEmpty()) page = "" else finish() }
        })
        prefs().registerOnSharedPreferenceChangeListener(changes)
        setContentView(ComposeView(this).apply { setContent { MiuixTheme(controller = remember { ThemeController() }) { Screen() } } })
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getStringExtra("section") == "song") page = "当前歌曲"
    }
    override fun onSaveInstanceState(out: Bundle) {
        out.putString("page", page); out.putString("cover", coverId); out.putString("import", importId); super.onSaveInstanceState(out)
    }
    override fun onDestroy() { prefs().unregisterOnSharedPreferenceChangeListener(changes); io.shutdownNow(); super.onDestroy() }
    override fun onPause() {
        visible = false
        requestedPage = null
        refreshHandler.removeCallbacks(checkSong)
        super.onPause()
    }
    override fun onResume() {
        super.onResume(); visible = true; revision++; requestSong()
        // The first launch also makes the provider available after installing an update.
        contentResolver.notifyChange(configUri, null)
    }
    private fun toast(s: String) = runOnUiThread { if (!isDestroyed) Toast.makeText(this, s, Toast.LENGTH_SHORT).show() }
    private fun work(label: String, action: () -> Unit) {
        if (busy.isNotEmpty()) return
        busy = label
        io.execute {
            try { action() } catch (t: Throwable) { toast("操作未完成 · ${t.message.orEmpty().take(60)}") }
            finally { runOnUiThread { busy = "" } }
        }
    }
    private fun change(k: String, v: Any?) {
        val copy = json(settings.toString()).put(k, v ?: JSONObject.NULL)
        if (v == null) copy.remove(k)
        if (copy.toString().toByteArray().size > 250000) { toast("配置过大，请清理歌曲覆盖记录"); return }
        settings = copy
        commitOptions(copy)
    }
    @Composable private fun buttons(confirm: String = "确定", accept: () -> Unit) {
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton("取消", { overlay=null }, Modifier.weight(1f))
            TextButton(confirm, { overlay=null; accept() }, Modifier.weight(1f), colors=ButtonDefaults.textButtonColorsPrimary())
        }
    }
    private fun dialog(title: String, content: String, action: (String) -> Unit) {
        overlay = {
            var field by remember { mutableStateOf(content) }
            WindowDialog(show=true, title=title, onDismissRequest={ overlay=null }) {
                Column {
                    TextField(value=field,onValueChange={ field=it.take(200) },modifier=Modifier.fillMaxWidth(),singleLine=true)
                    buttons { action(field.trim()) }
                }
            }
        }
    }
    private fun choice(label: String, labels: List<String>, action: (Int) -> Unit) {
        overlay = {
            WindowDialog(show=true,title=label,onDismissRequest={ overlay=null }) {
                Column(Modifier.fillMaxWidth()) {
                    Column(Modifier.heightIn(max=380.dp).overScrollVertical().verticalScroll(rememberScrollState())) {
                        labels.forEachIndexed { i,name ->
                            BasicComponent(title=name, insideMargin=PaddingValues(8.dp,14.dp), onClick={ overlay=null; action(i) })
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    TextButton("取消",{ overlay=null },Modifier.fillMaxWidth())
                }
            }
        }
    }
    private fun confirmClear() {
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
    private fun search(id: String, song: JSONObject) {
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
    private fun export(id: String, song: JSONObject, type: String) {
        val offset = settings.optLong("shift.$id")
        work("整理时间轴") {
            val doc = record("manual", id).takeIf { it.isFile }?.asJson() ?: record("lyrics", id).asJson()
            val lines = Timing.lines(doc, song.optLong("duration"), offset)
            require(lines.isNotEmpty()) { "还未读取到歌词，请重新播放或手动匹配" }
            val bytes = Timing.render(lines, type).toByteArray()
            runOnUiThread { pending = bytes; save.launch(song.txt("title").replace('/', '_') + ".$type") }
        }
    }
    private fun diagnostics() {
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
        pending = text.toByteArray(); save.launch("Yinli-log-${java.text.SimpleDateFormat("MMdd-HHmm", java.util.Locale.US).format(java.util.Date())}.txt")
    }

    private fun appVersion(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
    }.getOrNull() ?: ""

    private fun qqVersion(): String = runCatching {
        packageManager.getPackageInfo(QQ, 0).versionName.orEmpty()
    }.getOrNull() ?: "未知"

    private fun fmtTime(ms: Long): String = if (ms <= 0) "?"
        else java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date(ms))

    /** 读取落盘的日志文件尾部。 */
    private fun readLogFile(name: String, maxBytes: Int): String {
        val f = java.io.File(filesDir, "yinli/logs/$name")
        if (!f.isFile) return "暂无记录"
        return runCatching {
            val bytes = f.readBytes()
            val tail = if (bytes.size > maxBytes) bytes.copyOfRange(bytes.size - maxBytes, bytes.size) else bytes
            val s = String(tail, Charsets.UTF_8)
            (if (bytes.size > maxBytes) "…（仅保留末尾 ${maxBytes / 1024}KB）\n" else "") + s
        }.getOrElse { "读取失败: $it" }
    }

    @Composable private fun group(title: String, body: @Composable ColumnScope.() -> Unit) {
        if (title.isNotBlank()) SmallTitle(title, insideMargin=PaddingValues(start=16.dp,top=20.dp,bottom=8.dp))
        else Spacer(Modifier.height(12.dp))
        Card(modifier=Modifier.fillMaxWidth(), content=body)
    }
    @Composable private fun row(label:String, hint:String="", action:(()->Unit)?=null, end:(@Composable ()->Unit)?=null) {
        BasicComponent(title=label,summary=hint.ifBlank { null },onClick=action,endActions={
            if (end != null) end() else if (action!=null) arrow()
        })
    }
    @Composable private fun arrow() {
        Icon(MiuixIcons.Basic.ArrowRight,null,tint=MiuixTheme.colorScheme.onSurfaceVariantActions)
    }
    @Composable private fun category(name:String,icon:ImageVector,color:Color,summary:String?=null) {
        BasicComponent(title=name,summary=summary,onClick={ page=name },startAction={
            Box(Modifier.padding(end=14.dp).size(34.dp).background(color,RoundedCornerShape(11.dp)),contentAlignment=Alignment.Center) {
                Icon(icon,null,Modifier.size(21.dp),tint=Color.White)
            }
        },endActions={ arrow() })
    }
    @Composable private fun toggle(k: String, name: String, hint: String = "") {
        val on = settings.enabled(k)
        row(name,hint,{change(k,!on)}) { Switch(checked=on,onCheckedChange={change(k,it)}) }
    }
    @Composable private fun number(k:String,name:String,initial:Int,range:IntRange,step:Int,unit:String="dp") {
        val n=settings.optInt(k,initial).coerceIn(range)
        var draft by remember(n) { mutableFloatStateOf(n.toFloat()) }
        BasicComponent(title=name,summary=if (k.startsWith("shift.")) "正数延后，负数提前" else null,
            onClick={dialog("$name  ${range.first} ~ ${range.last}","$n") { value -> value.toIntOrNull()?.let { change(k,it.coerceIn(range)) } }},
            endActions={
                if (k.startsWith("shift.")) IconButton(onClick={change(k,(n-step).coerceIn(range))}) { Text("−",fontSize=22.sp) }
                Text("${draft.toInt()} ${unit.substringBefore(' ')}", color=MiuixTheme.colorScheme.primary,fontWeight=FontWeight.Medium)
                if (k.startsWith("shift.")) IconButton(onClick={change(k,(n+step).coerceIn(range))}) { Text("+",fontSize=22.sp) }
            }, bottomAction={
                Slider(value=draft,onValueChange={ value ->
                    draft=(range.first + kotlin.math.round((value-range.first)/step).toInt()*step).coerceIn(range).toFloat()
                }, valueRange=range.first.toFloat()..range.last.toFloat(),onValueChangeFinished={ if (draft.toInt()!=n) change(k,draft.toInt()) },modifier=Modifier.fillMaxWidth().padding(top=8.dp))
            })
    }
    @Composable private fun order(k:String,name:String,choices:List<String>,initial:String="") {
        val current=settings.order(k,initial)
        row(name,current.joinToString(" · ").ifBlank { "跟随 QQ 音乐" },{
            val all=(current+choices).distinct()
            overlay={
                val chosen=remember { mutableStateListOf<String>().also { it.addAll(current) } }
                WindowDialog(show=true,title=name,summary="按勾选顺序排列，清空后跟随默认设置",onDismissRequest={overlay=null}) {
                    Column(Modifier.fillMaxWidth()) {
                        Column(Modifier.heightIn(max=360.dp).overScrollVertical().verticalScroll(rememberScrollState())) {
                            all.forEach { option ->
                                val n=chosen.indexOf(option)
                                BasicComponent(title=option,insideMargin=PaddingValues(6.dp,10.dp),onClick={ if(n>=0) chosen.remove(option) else chosen.add(option) },endActions={
                                    if(n>=0) Text("${n+1}  ",color=MiuixTheme.colorScheme.primary)
                                    Checkbox(state=if(n>=0) ToggleableState.On else ToggleableState.Off,onClick=null)
                                })
                            }
                        }
                        TextButton("恢复默认",{ overlay=null;change(k,null) },Modifier.fillMaxWidth().padding(top=10.dp))
                        buttons("保存") { change(k,chosen.joinToString(",").ifBlank { null }) }
                    }
                }
            }
        })
    }
    @Composable private fun songPanel(song: JSONObject, status: JSONObject) {
        val id = song.txt("key")
        if (!validKey.matches(id)) { group("") { row("尚未识别当前歌曲", "打开 QQ 音乐播放一首歌后再回来") }; return }
        group("歌曲信息 · 只覆盖模块内显示") {
            for ((k, label) in listOf("title" to "歌名", "artist" to "歌手", "album" to "专辑")) {
                val v = settings.txt("$k.$id", song.txt(k))
                row(label, v.ifEmpty { "未填写" }, { dialog("$label · 留空还原", v) { change("$k.$id", it.ifBlank { null }) } })
            }
            row("自定义封面", if (settings.has("cover.$id")) "已设置" else "从系统图库选择", { coverId = id; photo.launch("image/*") })
            if (settings.has("cover.$id")) row("还原封面", action = { record("cover", id).delete(); change("cover.$id", null) })
            row("音频参数", song.txt("audio").ifBlank { "暂无可读音频文件" } + "  ·  " + clock(song.optLong("duration")))
        }
        group("歌词 · 仅作用于这首歌") {
            number("shift.$id", "时间偏移", 0, -30000..30000, 100, "ms · 正数延后")
            val current = if (status.txt("key")==id) status.txt("text") else "等待 QQ 音乐同步"
            row("歌词来源", if (settings.has("manual.$id")) "手动指定" else current)
            if (!settings.has("manual.$id")) row("重新自动匹配", "先读取本地和当前播放的歌词，再尝试所选音源", { change("retry",System.currentTimeMillis()) })
            row("手动匹配", "自动匹配不准确时可指定其他版本", { search(id,song) })
            row("导入歌词文件", "支持 LRC / YRC / KRC，自动识别编码与格式", { importId = id; lyricsFile.launch(arrayOf("*/*")) })
            row("粘贴剪贴板歌词", "从剪贴板读取 LRC / YRC 并绑定当前歌曲", { pasteLyrics(id, song.optLong("duration")) })
            if (settings.has("manual.$id")) row("恢复自动匹配", action = { record("manual", id).delete(); change("manual.$id", null) })
            row("导出歌词", "支持 LRC、YRC、明文 QRC。缺少逐字数据时按字估算。", { choice("导出格式", listOf("LRC", "YRC", "QRC")) { export(id, song, listOf("lrc", "yrc", "qrc")[it]) } })
        }
    }
    @Composable private fun Screen() {
        DisposableEffect(page) {
            requestSong()
            onDispose { refreshHandler.removeCallbacks(checkSong) }
        }
        val song = remember(revision) { json(prefs().getString("song", null)) }
        val state = remember(revision) { json(prefs().getString("lyricState", null)) }
        val main = remember(revision) { json(prefs().getString("main", null)) }
        val status = if (main.has("time")) "上次连接  ${DateFormat.format("MM-dd HH:mm", main.optLong("time"))}  ·  QQ 音乐 ${main.txt("version")}" else "等待 QQ 音乐连接"
        val navs = main.order("tabs").ifEmpty { listOf("首页", "视频", "刷歌", "星光", "我的") }
        val artTitle = song.txt("title").ifBlank { "当前歌曲" }
        val songName = settings.txt("title.${song.txt("key")}",artTitle)
        val singer = settings.txt("artist.${song.txt("key")}",song.txt("artist"))
        key(page) {
            val behavior = MiuixScrollBehavior()
            Scaffold(modifier=Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection), topBar={
                TopAppBar(title=page.ifBlank { "音璃" },scrollBehavior=behavior,navigationIcon={
                    if (page.isNotEmpty()) IconButton(onClick={page=""},modifier=Modifier.padding(start=10.dp)) {
                        Icon(MiuixIcons.Back,"返回",Modifier.size(25.dp),tint=MiuixTheme.colorScheme.onSurface)
                    }
                },actions={
                    if (busy.isNotBlank() || page.isEmpty()) Text(busy.ifBlank { appVersion().let { if (it.isBlank()) "音璃" else "v$it" } },Modifier.padding(end=20.dp),color=MiuixTheme.colorScheme.primary,fontSize=14.sp)
                })
            }) { insets ->
                Column(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).overScrollVertical()
                    .verticalScroll(rememberScrollState(),overscrollEffect=null).padding(horizontal=16.dp)) {
                when (page) {
                    "" -> {
                        group("") {
                            BasicComponent(onClick={page="当前歌曲"},startAction={
                                Box(Modifier.padding(end=16.dp).size(56.dp).background(MiuixTheme.colorScheme.primary.copy(alpha=.13f),RoundedCornerShape(18.dp)),contentAlignment=Alignment.Center) {
                                    Icon(MiuixIcons.Music,null,Modifier.size(30.dp),tint=MiuixTheme.colorScheme.primary)
                                }
                            },endActions={ arrow() }) {
                                Text(songName,fontWeight=FontWeight.SemiBold,fontSize=20.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text(singer.ifBlank { "播放一首歌后在这里查看" },color=MiuixTheme.colorScheme.onSurfaceVariantSummary,fontSize=14.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                            }
                        }
                        group("外观与操作") {
                            category("液态玻璃",MiuixIcons.Layers,Color(0xff4688f5))
                            category("导航与精简",MiuixIcons.Home,Color(0xff16ae93))
                            category("播放页与歌词",MiuixIcons.Play,Color(0xffef647d))
                            category("手势",MiuixIcons.Tune,Color(0xff9470eb))
                        }
                        group("音乐与维护") {
                            category("当前歌曲",MiuixIcons.Music,Color(0xffef9551),"歌曲信息、歌词匹配与导出")
                            category("音源与缓存",MiuixIcons.Folder,Color(0xff469ddd))
                            category("性能与诊断",MiuixIcons.Settings,Color(0xff7b879a),status)
                        }
                    }
                    "当前歌曲" -> key(song.txt("key")) { songPanel(song, state) }
                    "液态玻璃" -> {
                        group("外观") { toggle("glass", "玻璃底栏"); toggle("playerGlass", "迷你播放器玻璃"); toggle("dynamic", "封面动态取色"); toggle("motion", "重力高光"); toggle("topGlass", "滚动玻璃顶栏", "顶部融入页面，滚动后显示磨砂背景"); toggle("queue", "悬浮播放队列"); toggle("round", "统一专辑与歌单圆角"); toggle("edge", "适配手势小白条", "页面延伸至屏幕底部，保留系统手势指示条"); toggle("immersive", "沉浸式底部", "隐藏系统导航，上滑可临时唤回") }
                        group("尺寸和材质") { number("blur", "模糊半径", 4, 0..20, 1); number("lens", "折射强度", 24, 0..36, 2); number("opacity", "底板不透明度", 62, 20..98, 4, "%"); number("corner", "播放器圆角", 25, 12..32, 1); number("width", "单项宽度", 76, 54..104, 2); number("side", "水平边距", 18, 8..36, 2); number("bottom", "底部间距", 8, 0..20, 2) }
                    }
                    "导航与精简" -> {
                        group("显示与排序") { order("tabs", "底部标签", navs); order("top", "首页分类", main.order("top").ifEmpty { listOf("推荐", "乐馆", "听书", "刷歌", "AI作歌", "会评") }); row("启动页面", settings.txt("start", "跟随应用"), { choice("下一次冷启动", listOf("跟随应用") + navs) { change("start", navs.getOrNull(it - 1)) } }) }
                        group("按需隐藏") { toggle("vip", "会员推广和签到", "同时去掉账号卡的等级背景和装饰"); toggle("live", "直播入口"); toggle("shop", "商城入口"); toggle("hint", "搜索推荐词"); toggle("dots", "红点和角标"); toggle("tips", "气泡与悬浮挂件"); toggle("mine", "精简我的页面", "保留收藏、本地、最近播放和歌单") }
                    }
                    "播放页与歌词" -> {
                        group("播放器") { toggle("player", "音璃播放页", "长按歌名编辑歌曲，右上角更多可切回原生界面。"); toggle("breathing", "封面呼吸"); toggle("audio", "显示音频参数"); order("actions", "播放按钮", actionNames, actionNames.joinToString(",")) }
                        group("点封面或左滑看歌词，右滑返回") { toggle("glow", "逐字发光"); toggle("spring", "弹簧滚动"); number("lineBlur", "远处歌词模糊", 1, 0..10, 1); number("lyricSize", "歌词字号", 24, 16..38, 2); number("lyricGap", "歌词行距", 23, 10..44, 1); toggle("trans", "显示翻译歌词"); toggle("roma", "显示音译歌词") }
                    }
                    "手势" -> {
                        group("底栏") { toggle("doubleTop", "双击当前标签回到顶部"); toggle("swipeUp", "上滑迷你播放器打开播放页") }
                        group("音璃播放页") { toggle("timer", "长按播放设置定时关闭"); toggle("doubleLike", "双击封面收藏", "会调用 QQ 音乐收藏按钮"); toggle("seek", "按住封面后左右拖动调节进度"); toggle("lyricActions", "长按歌词复制、翻译或分享") }
                    }
                    "音源与缓存" -> {
                        group("歌词") { toggle("local", "同名文件和内嵌歌词"); toggle("network", "联网补全歌词", "缺词时会向所选来源发送歌名与歌手"); order("sources", "音源优先级", sources, SOURCE_ORDER); toggle("word", "优先逐字歌词"); toggle("fake", "逐行歌词估算逐字"); toggle("super", "SuperLyric 同步") }
                        group("封面与本地数据") { toggle("covers", "封面增强"); toggle("offline", "持久缓存歌词与封面", "关闭后只可导出之前缓存或手动匹配的歌词"); row("清理自动缓存", "保留手动匹配和自定义封面", ::confirmClear) }
                        group("备份与恢复") { row("导出备份", "导出功能开关、手动匹配歌词与自定义封面", { exportBackup() }); row("导入备份", "从备份 ZIP 合并恢复配置、手动歌词与封面", { backupOpen.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }) }
                    }
                    "性能与诊断" -> {
                        group("渲染") { toggle("eco", "省电模式", "降低采样频率，关闭姿态监听和封面呼吸") }
                        group("版本与更新") { row("检查更新", "当前 v${appVersion()} · 从 GitHub Releases 获取最新版本", { checkUpdate() }) }
                        group("适配记录") { row("主进程", status); row("歌词和界面", main.txt("cap", "暂无记录")); val service = json(prefs().getString("service",null)); row("播放服务", service.txt("cap", "暂无记录")); row("导出完整日志", "版本、适配记录、功能开关与主进程/播放服务运行日志，不含文件路径", { diagnostics() }); row("重置界面与功能开关", "保留每首歌的设置", { val data = JSONObject(); settings.keys().forEach { if ('.' in it) data.put(it, settings.get(it)) }; settings = data; commitOptions(data) }) }
                    }
                }
                Spacer(Modifier.height(34.dp))
                }
            }
        }
        overlay?.invoke()
    }
}
internal val actionNames = listOf("循环", "收藏", "上一首", "播放", "下一首", "队列", "更多")
