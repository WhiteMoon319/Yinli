package io.github.whitemoon319.yinli

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.window.WindowDialog
import org.json.JSONObject

internal object AccountIndicator {
    private var pending:String?=null
    var text by mutableStateOf("等待 QQ 音乐响应")
        private set
    fun stop() { pending=null;text="等待 QQ 音乐响应" }
    fun request(ctx:SettingsActivity) {
        stop()
        val id=java.util.UUID.randomUUID().toString()
        pending=id
        val uri=currentUri.buildUpon().appendPath("account").appendPath(id).build()
        runCatching { ctx.contentResolver.notifyChange(uri,null,0) }
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if(pending==id) text="暂未连接 QQ 音乐，点按刷新"
        },3000)
    }
    fun receive(id:String?,value:String?) {
        if(id==null) return
        val state=CloudSession.Status.entries.firstOrNull { it.name==value } ?: return
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            if(id==pending) { pending=null;text=state.label }
        }
    }
}

@Composable
internal fun SettingsActivity.sourceSettings() {
    group("网易云音乐 · QQ 音乐 21.0.7.8") {
        row("网易云音乐账号", "${AccountIndicator.text} · 在 QQ 音乐的「音璃设置」中管理", { AccountIndicator.request(this@sourceSettings) })
        toggle(CatalogSearch.OPT, "网易云单曲混排", "将 QQ 音乐搜索词发给网易云查询，结果带来源标识。长按查看其他版本。")
        val linked=settings.enabled(CatalogPlayer.ALLOW)
        val note="音璃与 QQ 音乐、网易云音乐无隶属关系。在 QQ 音乐的「设置 → 音璃设置 → 音源与缓存」扫码登录。点歌时在 QQ 内请求当前账号可播放的完整音频，必要时匹配授权媒体库或本机音乐。可读的完整音频由 QQ 播放，可能产生缓存、队列和历史记录。仅使用你有权播放的内容，不提供会员权益或解除限制。随时可以关闭。"
        row("QQ 内播放与使用声明",if(linked) "已开启 · 点按播放，长按选版本或加入我喜欢" else "未开启 · 扫码登录在 QQ 音乐的音璃设置内",{
            overlay={
                WindowDialog(show=true,title="QQ 内播放",summary=note,onDismissRequest={overlay=null}) {
                    Column { buttons(if(linked) "关闭播放接入" else "同意并开启") { change(CatalogPlayer.ALLOW,!linked) } }
                }
            }
        })
    }
    group("扩展音源 · LX Music / MusicFree") {
        val sources=settings.let { ExtStore.sources(applicationContext) }
        row("扩展音源", ExtUi.summary(sources, settings.enabled(ExtKeys.ON), settings.enabled(ExtKeys.REPLACE)), action = {
            open(SettingsPage.EXT)
        })
    }
    group("歌词") {
        toggle("local", "同名文件和内嵌歌词")
        toggle("network", "联网补全歌词", "缺词时会向所选来源发送歌名与歌手")
        order("sources", "音源优先级", sources, SOURCE_ORDER)
        toggle("word", "优先逐字歌词")
        toggle("fake", "逐行歌词估算逐字")
        toggle("super", "SuperLyric 同步")
    }
    group("封面与本地数据") {
        toggle("covers", "封面增强")
        toggle("offline", "持久缓存歌词、封面与音频", "关闭后不再写入或读取已缓存的歌曲分段")
        row("清理自动缓存", "保留手动匹配和自定义封面", ::confirmClear)
    }
}

@Composable
internal fun SettingsActivity.backupSettings() {
    group("备份与恢复") {
        row("导出备份", "含功能开关、手动歌词、封面和已收集的网易云收藏索引，不含登录信息", { documents.exportBackup() })
        row("导入备份", "同名通用设置会覆盖，收藏索引按歌曲 ID 合并。歌曲绑定冲突时可选保留本机设置。", {
            choice("手动歌词、封面与歌曲设置冲突时", listOf("保留本机已有设置", "使用备份中的设置")) {
                documents.importBackup(keep = it == 0)
            }
        })
    }
}

@Composable
internal fun SettingsActivity.diagnosticSettings(main:JSONObject,status:String) {
    group("渲染") {
        toggle("eco", "省电模式", "降低采样频率，关闭姿态监听和封面呼吸")
    }
    group("版本与更新") {
        row("检查更新", "当前 v${appVersion()} · 从 GitHub Releases 获取最新版本", { checkUpdate() })
    }
    group("适配记录") {
        row("主进程", status)
        row("歌词和界面", main.txt("cap", "暂无记录"))
        val service = json(prefs().getString("service",null))
        row("播放服务", service.txt("cap", "暂无记录"))
        row("导出完整日志", "版本、适配记录、功能开关与主进程/播放服务运行日志，不含文件路径", { diagnostics() })
    }
    group("重置") {
        row("重置界面与功能开关", "保留每首歌的设置", {
            overlay={
                WindowDialog(show=true,title="恢复默认设置？",summary="保留单曲编辑、手动歌词和封面。",onDismissRequest={overlay=null}) {
                    Column { buttons("恢复默认") { resetOptions() } }
                }
            }
        })
    }
}
