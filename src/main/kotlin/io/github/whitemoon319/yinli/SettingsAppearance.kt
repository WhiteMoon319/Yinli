package io.github.whitemoon319.yinli

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.*
import org.json.JSONObject
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SettingsActivity.glassSettings() {
    val style = settings.glassStyle()
    group("玻璃效果") {
        row("玻璃材质", style.title + "  ·  底栏、迷你播放器与队列", {
            choice("玻璃材质", GlassStyle.entries.map { if (it == style) "✓  ${it.title}" else it.title }) {
                change("glassStyle", GlassStyle.entries[it].id)
            }
        }) { arrow() }
        toggle("glass", "玻璃底栏")
        toggle("playerGlass", "迷你播放器玻璃")
        toggle("topGlass", "滚动玻璃顶栏", "顶部融入页面，滚动后显示磨砂背景")
        toggle("queue", "悬浮播放队列")
        toggle("round", "统一专辑与歌单圆角")
    }
    group("颜色") {
        toggle("dynamic", "封面动态取色")
        if (style == GlassStyle.LIQUID) glassPicker()
    }
    if (style == GlassStyle.LIQUID) group("Liquid Glass") {
        toggle("motion", "重力高光", "倾斜手机时移动边缘高光，省电模式下暂停")
        number("blur", "模糊半径", 4, 0..20, 1)
        number("lens", "折射强度", 24, 0..36, 2)
        number("opacity", "底板不透明度", 62, 20..98, 4, "%")
    }
    group("尺寸与位置") {
        number("corner", "播放器圆角", 25, 12..32, 1)
        number("width", "单项宽度", 76, 54..104, 2)
        number("side", "水平边距", 18, 8..36, 2)
        number("bottom", "底部间距", 8, 0..20, 2)
    }
    group("系统导航") {
        toggle("edge", "适配手势小白条", "页面延伸至屏幕底部，保留系统手势指示条")
        toggle("immersive", "沉浸式底部", "隐藏系统导航，上滑可临时唤回")
    }
}

@Composable
internal fun SettingsActivity.homeSettings() {
    group("首页内容") {
        toggle("homePanel", "音璃首页（实验）", "在 QQ 音乐的推荐页显示快捷入口、歌单和歌曲。点「完整推荐」可返回原列表。")
    }
    if (!settings.enabled("homePanel")) return
    group("显示与排序") {
        val sections=HomeSource.sections
        val shortcuts=HomeSource.shortcuts
        order("homeSections","首页分区",sections,sections.joinToString(","))
        order("homeShortcuts","快捷入口",shortcuts,shortcuts.joinToString(","))
    }
    group("推荐数量") {
        number("homeShelfCount","最多显示歌单",5,1..10,1,"个")
        number("homeSongCount","最多显示推荐歌曲",6,1..12,1,"首")
    }
    Text("内容跟随 QQ 已加载的列表更新。优先显示我的歌单，其次是推荐歌单和最近听的歌单。",Modifier.padding(horizontal=8.dp,vertical=12.dp),color=MiuixTheme.colorScheme.onSurfaceVariantSummary,fontSize=13.sp)
}

@Composable
internal fun SettingsActivity.navSettings(main:JSONObject) {
    val navs = main.order("tabs").ifEmpty { listOf("首页", "视频", "刷歌", "星光", "我的") }
    group("首页") {
        row("音璃首页",if (settings.enabled("homePanel")) "已开启" else "未开启",{ open(SettingsPage.HOME) })
    }
    group("显示与排序") {
        order("tabs", "底部标签", navs)
        order("top", "首页分类", main.order("top").ifEmpty { listOf("推荐", "乐馆", "听书", "刷歌", "AI作歌", "会评") })
        row("启动页面", settings.txt("start", "跟随应用"), { choice("下一次冷启动", listOf("跟随应用") + navs) { change("start", navs.getOrNull(it - 1)) } })
    }
    group("按需隐藏") {
        toggle("vip", "会员推广和签到", "同时去掉账号卡的等级背景和装饰")
        toggle("live", "直播入口")
        toggle("shop", "商城入口")
        toggle("hint", "搜索推荐词")
        toggle("dots", "红点和角标")
        toggle("tips", "气泡与悬浮挂件")
        toggle("mine", "精简我的页面", "保留收藏、本地、最近播放和歌单")
    }
}

@Composable
internal fun SettingsActivity.gesturesSettings() {
    group("底栏") {
        toggle("doubleTop", "双击当前标签回到顶部")
        toggle("swipeUp", "上滑迷你播放器打开播放页")
    }
    group("音璃播放页") {
        toggle("timer", "长按播放设置定时关闭")
        toggle("doubleLike", "双击封面收藏", "会调用 QQ 音乐收藏按钮")
        toggle("seek", "按住封面后左右拖动调节进度")
        toggle("lyricActions", "长按歌词复制、翻译或分享")
    }
}
