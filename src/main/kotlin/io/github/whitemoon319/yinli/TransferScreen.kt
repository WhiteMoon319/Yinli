package io.github.whitemoon319.yinli

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.text.InputFilter
import android.view.View
import android.widget.EditText
import android.widget.Toast
import kotlin.concurrent.thread

/** Entry points are explicit. No polling of the clipboard or playback on import. */
internal class TransferScreen(private val host: Activity, private val ui: HostScreen, private val back: () -> Unit) {
    private val ctx = host.applicationContext
    private fun live(visit: Long) = !Yinli.stopped && ui.epoch == visit && ui.isAttachedToWindow &&
        !host.isDestroyed && !host.isFinishing
    private fun toast(text: String) = Toast.makeText(host, text, Toast.LENGTH_LONG).show()
    private fun <T> runJob(work: () -> T, done: (T) -> Unit) {
        val visit = ui.epoch
        thread(name = "YinliTransfer", isDaemon = true) {
            val result = runCatching(work)
            ui.post {
                if (live(visit)) result.fold(done) {
                    toast(if (it is IllegalArgumentException) "数据无效或收藏超过 500 首" else "操作未完成，请检查网络和音璃设置连接")
                }
            }
        }
    }
    fun show() {
        ui.begin("网易云跨设备", back)
        val status = ui.note("正在检查 QQ 音乐安装包与播放接口…")
        ui.section("QQ 我喜欢")
        ui.note("在 QQ 我喜欢中直接点按同步过来的网易云单曲。旧条目缺少歌曲 ID 时，可选择版本并记住匹配。")
        ui.row("清除本机版本选择", "不影响 QQ 收藏和播放队列") {
            SyncedFavorite.clear(ctx)
            toast("已清除本机版本选择")
        }
        ui.section("接续播放")
        ui.row("生成接续码", "仅含网易云歌曲 ID、时长和当前进度") { share() }
        ui.row("输入接续码", "核对歌曲版本后再播放，不会暂停另一台设备") { enter() }
        ui.section("跨设备收藏")
        ui.row("收集本机收藏索引", "仅收集通过音璃关联的网易云收藏，最多 500 首") { collect() }
        ui.row("查看与恢复收藏", "从音璃备份导入后，逐首确认播放或加入 QQ 我喜欢") { list(0) }
        ui.row("清空已收集的索引", "保留两端原有的 QQ 收藏") {
            ui.begin("清空索引", ::show)
            ui.note("将删除本机音璃备份中的收藏索引，不影响已经导出的文件。")
            ui.button("确认清空", danger = true) { save("") }
        }
        ui.note("两台设备分别登录。收藏索引保存在音璃设置中，退出账号后仍保留，可手动清空。备份不含登录信息、播放地址或音频。")
        runJob({
            val version = ctx.packageManager.getPackageInfo(QQ, 0).versionName
            val check = ServiceProbe.compatibility(ctx)
            val targets = Yinli.targets()
            val searches = listOf(false, true).count { targets?.searchReady(it) == true }
            val queue = if (targets?.queueReady() == true) "已识别" else "未识别"
            val account = CloudSession.status { CloudSession.get(ctx) }.label
            "QQ 音乐 $version · ${check.label}\n搜索 $searches/2 · 队列$queue · $account"
        }) { status.text = it }
    }
    private fun share() {
        ui.begin("生成接续码", ::show)
        val label = ui.note("正在核对当前曲目…")
        runJob({ TransferPlayback.current(ctx) }) { entry ->
            if (entry == null) {
                label.text = "请先用音璃在 QQ 内播放一首网易云单曲，等待进度可用后重试。"
            } else {
                label.text = "网易云 ${entry.id} · ${clock(entry.position)} / ${clock(entry.duration)}"
                val (qr, note) = ui.qrArea()
                qr.contentDescription = "歌曲接续码"
                qr.setImageBitmap(CloudLogin.renderQr(entry.code))
                qr.visibility = View.VISIBLE
                note.text = entry.code
                note.setTextIsSelectable(true)
                ui.button("复制接续码") {
                    host.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("音璃接续", entry.code))
                }
                ui.note("在另一台设备用系统扫码工具复制文字，或手动输入。接续码只记录生成时的进度。")
            }
        }
    }
    private fun enter() {
        val visit = ui.epoch
        val field = EditText(host).apply { setSingleLine(); hint = "YL1-…"; filters = arrayOf(InputFilter.LengthFilter(80)) }
        val dialog = AlertDialog.Builder(host).setTitle("输入接续码").setView(field)
            .setMessage("确认后会向网易云查询这首歌的资料。")
            .setNegativeButton("取消", null).setPositiveButton("核对歌曲", null).show()
        ui.leave = { dialog.dismiss() }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val entry = CloudTransfer.parse(field.text.toString())
            if (entry == null) field.error = "接续码或进度无效"
            else if (live(visit)) { dialog.dismiss(); review(entry, ::show) }
        }
    }
    private fun review(entry: CloudTransfer, goBack: () -> Unit) {
        ui.begin("核对网易云歌曲", goBack)
        if (!CloudStream.enabled()) {
            ui.note("请先在音源与缓存中启用网易云单曲混排和 QQ 内播放。")
            return
        }
        val status = ui.note("正在按歌曲 ID 核对版本…")
        runJob({ CatalogSearch.lookup(entry) }) { song ->
            if (song == null) {
                status.text = "无法确认歌曲 ID 或时长，已保留原队列。"
            } else {
                status.text = "${song.title} · ${song.artists.joinToString(" / ")}\n${song.album} · ${clock(song.ms)} · ID ${entry.id}"
                val visit = ui.epoch
                fun start(like: Boolean) {
                    if (!live(visit)) return
                    CatalogPlayer.open(host, song, { live(visit) }, likeOnly = like, transfer = entry)
                }
                ui.note("使用本机账号与音质设置。需要普通队列和完整播放权限。")
                ui.button(if (entry.position > 0) "从 ${clock(entry.position)} 接续" else "在本机播放") { start(false) }
                ui.button("确认加入 QQ 音乐「我喜欢」", primary = false) { start(true) }
            }
        }
    }
    private fun save(entries: String) {
        val extra = Bundle().apply { putString("entries", entries) }
        runJob({
            val reply = ctx.contentResolver.call(configUri, "recordingBookmarks", null, extra)
            if (reply?.getBoolean("saved") == true) CloudTransfer.bookmarks(reply.getString("entries").orEmpty()).size else null
        }) { size ->
            if (size == null) toast("未保存，请检查音璃连接或配置容量")
            else { show(); toast("索引共 $size 首") }
        }
    }
    private fun collect() {
        ui.begin("收集收藏索引", ::show)
        val note = ui.note("正在读取本机收藏关联…")
        runJob({ CloudSession.pinnedRecordings(ctx) }) { entries ->
            if (entries.isEmpty()) note.text = "当前登录没有可迁移的本机收藏关联。"
            else {
                note.text = "已找到 ${entries.size} 首。仅保存歌曲 ID 和时长，与已有索引合并。请在音璃应用导出备份，再到另一台设备导入。"
                ui.button("保存到音璃备份") { save(entries.joinToString("|") { it.code }) }
            }
        }
    }
    private fun list(page: Int) {
        ui.begin("恢复收藏", ::show)
        val note = ui.note("正在读取收藏索引…")
        runJob({
            val options = requireNotNull(ctx.contentResolver.call(configUri, "options", null, Bundle()))
            CloudTransfer.bookmarks(json(options.getString("data")).txt(CloudTransfer.BOOKMARKS))
        }) { entries ->
            note.text = if (entries.isEmpty()) "暂无索引。请先在原设备收集收藏索引并导出备份。"
                else "共 ${entries.size} 首。点击后向网易云查询歌曲资料，确认前不会修改队列或收藏。"
            val start = page * 20
            if (page > 0) ui.row("上一页") { list(page - 1) }
            entries.drop(start).take(20).forEach { entry ->
                ui.row("网易云 ${entry.id}", clock(entry.duration)) { review(entry) { list(page) } }
            }
            if (start + 20 < entries.size) ui.row("下一页") { list(page + 1) }
        }
    }
}
