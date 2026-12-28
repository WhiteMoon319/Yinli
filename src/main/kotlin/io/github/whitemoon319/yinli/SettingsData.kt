package io.github.whitemoon319.yinli

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.window.WindowDialog
import org.json.JSONObject

@Composable
internal fun SettingsActivity.sourceSettings() {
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
        toggle("offline", "持久缓存歌词与封面", "关闭后只可导出之前缓存或手动匹配的歌词")
        row("清理自动缓存", "保留手动匹配和自定义封面", ::confirmClear)
    }
}

@Composable
internal fun SettingsActivity.backupSettings() {
    group("备份与恢复") {
        row("导出备份", "导出功能开关、手动匹配歌词与自定义封面", { documents.exportBackup() })
        row("导入备份", "从 ZIP 合并恢复，同名配置、手动歌词与封面会被覆盖", { documents.importBackup() })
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
