package io.github.whitemoon319.yinli

import android.content.Intent
import androidx.compose.runtime.Composable
import top.yukonga.miuix.kmp.basic.Switch

@Composable
internal fun SettingsActivity.playerSettings() {
    group("播放器") {
        toggle("player", "音璃播放页", "长按歌名编辑。横屏自动隐藏系统栏，从屏幕边缘滑动可唤回。")
        toggle("directPlayer","从迷你播放器直接打开", "轻点歌名或上滑进入音璃，保留 QQ 音乐原生播放页入口。")
        row("播放页方向", orientationNames.getOrElse(settings.optInt("playerOrientation")) { orientationNames[0] }, {
            choice("播放页方向", orientationNames) { change("playerOrientation",it) }
        })
    }
    group("显示与操作") {
        toggle("breathing", "封面呼吸")
        toggle("audio", "显示音频参数")
        order("actions", "播放按钮", actionNames, actionNames.joinToString(","))
    }
}

@Composable
internal fun SettingsActivity.lyricsSettings() {
    group("样式与舞台") {
        val style=LyricStyle.from(settings.txt("lyricStyle"))
        row("默认样式 · ${style.title}", "${style.detail}。歌词页右上角可临时切换。", {
            choice("默认歌词样式", LyricStyle.entries.map { "${it.title}   ·   ${it.detail}" }) { i ->
                change("lyricStyle",LyricStyle.entries[i].id)
            }
        })
        val backgrounds=FoliaInput.backgrounds
        row("舞台背景 · ${backgrounds[settings.txt("stageBackground")] ?: "自动"}", "自动跟随封面。自带场景的样式保留原背景。", {
            choice("舞台背景",backgrounds.values.toList()) { change("stageBackground",backgrounds.keys.elementAt(it)) }
        })
        val tones=FoliaInput.tones
        row("舞台配色 · ${tones[settings.txt("stageTone")] ?: "跟随封面"}", "跟随封面会调整底色、歌词和高亮。可在「液态玻璃」关闭封面动态取色。", {
            choice("舞台配色",tones.values.toList()) { change("stageTone",tones.keys.elementAt(it)) }
        })
        row("预览 Folia 舞台", "点「换封面」对照冷暖色和缺图效果。预览和 QQ 音乐分别导入资源包，静止无需导入。", {
            startActivity(Intent(this@lyricsSettings,FoliaPreview::class.java).putExtra("mode",style.id))
        })
        row("查看 Folia 舞台上游源码 ↗", "© 2026 chthollyphile 及贡献者 · AGPL-3.0。音璃改动见随包源码。", {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW,android.net.Uri.parse(foliaSource))) }
                .onFailure { toast("请访问 GitHub 的 chthollyphile/folia-major") }
        })
    }
    group("动效") {
        number("lyricMotion", "原生样式动效强度", 75, 0..100, 5, "%")
        val lift=settings.optBoolean("lyricLift",true)
        row("逐字上浮", "聚光、雨窗和海报支持。省电模式会关闭舞台动效。", {change("lyricLift",!lift)}) {
            Switch(checked=lift,onCheckedChange={change("lyricLift",it)})
        }
        toggle("glow", "逐字发光")
        toggle("spring", "弹簧滚动")
        number("lineBlur", "远处歌词模糊", 1, 0..10, 1)
    }
    group("歌词排版") {
        number("lyricSize", "歌词字号", 24, 16..38, 2,"sp")
        number("lyricGap", "歌词行距", 23, 10..44, 1)
        toggle("trans", "显示翻译歌词")
        toggle("roma", "显示音译歌词")
    }
}

internal val orientationNames = listOf("跟随 QQ 音乐", "自动旋转", "横屏", "竖屏")
internal val actionNames = listOf("循环", "收藏", "上一首", "播放", "下一首", "队列", "更多")
