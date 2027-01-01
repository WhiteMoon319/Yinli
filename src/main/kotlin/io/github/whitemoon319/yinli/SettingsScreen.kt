package io.github.whitemoon319.yinli

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.*
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
internal fun SettingsTheme(content:@Composable ()->Unit) {
    val dark=isSystemInDarkTheme()
    val colors=remember(dark) {
        val base=if (dark) darkColorScheme() else lightColorScheme()
        base.copy(primary=Color(YinliUi.accent(dark)),onPrimary=Color(YinliUi.surface(dark)),
            background=Color(YinliUi.page(dark)),surface=Color(YinliUi.page(dark)),
            surfaceContainer=Color(YinliUi.surface(dark)),onSurface=Color(YinliUi.text(dark)),
            onSurfaceVariantSummary=Color(YinliUi.detail(dark)))
    }
    MiuixTheme(colors=colors,content=content)
}

@Composable
internal fun SettingsActivity.SettingsScreen() {
    val holder=rememberSaveableStateHolder()
    val route=page
    val version=remember { appVersion() }
    val main=remember(revision) { json(prefs().getString("main",null)) }
    val status=if (main.has("time")) "上次连接 ${DateFormat.format("MM-dd HH:mm",main.optLong("time"))} · QQ 音乐 ${main.txt("version")}" else "等待 QQ 音乐连接"
    holder.SaveableStateProvider(route.name) {
        val behavior=MiuixScrollBehavior()
        Scaffold(modifier=Modifier.fillMaxSize().nestedScroll(behavior.nestedScrollConnection),topBar={
            TopAppBar(title=route.title,scrollBehavior=behavior,navigationIcon={
                if (route!=SettingsPage.ROOT) IconButton(onClick={back()},modifier=Modifier.padding(start=10.dp)) {
                    Symbol(MiuixIcons.Symbol.Back,"返回",Modifier.size(25.dp),tint=MiuixTheme.colorScheme.onSurface)
                }
            },actions={
                if (busy.isNotBlank() || route==SettingsPage.ROOT && version.isNotBlank()) {
                    Text(busy.ifBlank { "v$version" },Modifier.padding(end=20.dp).widthIn(max=128.dp),
                        maxLines=1,overflow=TextOverflow.Ellipsis,color=MiuixTheme.colorScheme.primary,fontSize=14.sp)
                }
            })
        }) { insets ->
            Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets),contentAlignment=Alignment.TopCenter) {
                Column(Modifier.widthIn(max=680.dp).fillMaxSize().overScrollVertical()
                    .verticalScroll(rememberScrollState(),overscrollEffect=null).padding(horizontal=YinliUi.margin.dp)) {
                    when(route) {
                        SettingsPage.ROOT -> SettingsIndex(remember(revision) { json(prefs().getString("song",null)) },status)
                        SettingsPage.SONG -> {
                            val song=remember(revision) { json(prefs().getString("song",null)) }
                            val state=remember(revision) { json(prefs().getString("lyricState",null)) }
                            key(song.txt("key")) { songPanel(song,state) }
                        }
                        SettingsPage.HOME -> homeSettings()
                        SettingsPage.GLASS -> glassSettings()
                        SettingsPage.NAV -> navSettings(main)
                        SettingsPage.PLAYER -> playerSettings()
                        SettingsPage.LYRICS -> lyricsSettings()
                        SettingsPage.GESTURES -> gesturesSettings()
                        SettingsPage.SOURCE -> sourceSettings()
                        SettingsPage.EXT -> extSettings()
                        SettingsPage.BACKUP -> backupSettings()
                        SettingsPage.DIAGNOSTICS -> diagnosticSettings(main,status)
                    }
                    Spacer(Modifier.height(34.dp))
                }
            }
        }
    }
    overlay?.invoke()
}

@Composable
private fun SettingsActivity.SettingsIndex(song:JSONObject,status:String) {
    val id=song.bindingKey(settings)
    val title=settings.txt("title.$id",song.txt("title")).ifBlank { "当前歌曲" }
    val singer=settings.txt("artist.$id",song.txt("artist")).ifBlank { "播放音乐后查看歌词与封面" }
    val dark=isSystemInDarkTheme()
    Spacer(Modifier.height(10.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(YinliUi.cardRadius.dp))
        .clickable(role=Role.Button,onClickLabel="编辑当前歌曲") { open(SettingsPage.SONG) }
        .drawWithCache {
            val scene=HomePanelArt(size.width.toInt(),size.height.toInt(),27,true,dark)
            onDrawBehind { drawIntoCanvas { scene.draw(it.nativeCanvas) } }
        }.padding(horizontal=18.dp,vertical=16.dp)) {
        val ink=Color(YinliUi.bannerTitle(dark))
        val sub=Color(YinliUi.bannerDetail(dark))
        Row(verticalAlignment=Alignment.CenterVertically) {
            Symbol(MiuixIcons.Symbol.Music,null,Modifier.size(16.dp),tint=ink)
            Text(if (validKey.matches(id)) "当前歌曲  ›" else "歌曲与歌词  ›",Modifier.padding(start=5.dp),color=ink,fontSize=13.sp)
        }
        Text(title,Modifier.padding(top=6.dp).fillMaxWidth(.64f),fontWeight=FontWeight.SemiBold,
            fontSize=21.sp,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text(singer,Modifier.padding(top=2.dp).fillMaxWidth(.64f),fontSize=13.sp,color=sub,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
    group("界面与导航") {
        category(SettingsPage.HOME,MiuixIcons.Symbol.Home,if (settings.enabled("homePanel")) "已开启 · 分区与推荐数量" else "未开启 · 快捷入口与推荐内容")
        category(SettingsPage.GLASS,MiuixIcons.Symbol.Layers,"底栏、迷你播放器与材质")
        category(SettingsPage.NAV,MiuixIcons.Symbol.ListView,"标签排序、启动页面与隐藏项")
    }
    group("播放与操作") {
        category(SettingsPage.PLAYER,MiuixIcons.Symbol.Play,if(settings.enabled("player")) "已开启 · 方向与控制按钮" else "未开启 · 横屏与直达播放页")
        category(SettingsPage.LYRICS,MiuixIcons.Symbol.Album,"${LyricStyle.from(settings.txt("lyricStyle")).title} · 排版与动效")
        category(SettingsPage.GESTURES,MiuixIcons.Symbol.Tune,"上滑、双击与长按")
    }
    group("数据与维护") {
        category(SettingsPage.SOURCE,MiuixIcons.Symbol.Folder,"歌词匹配、封面与缓存")
        category(SettingsPage.BACKUP,MiuixIcons.Symbol.Backup,"导入或导出本地备份")
        category(SettingsPage.DIAGNOSTICS,MiuixIcons.Symbol.Settings,status)
    }
}

@Composable
private fun SettingsActivity.category(route:SettingsPage,icon:VariableSymbol,hint:String) {
    val accent=MiuixTheme.colorScheme.primary
    BasicComponent(title=route.title,summary=hint,onClick={open(route)},startAction={
        Box(Modifier.padding(end=14.dp).size(40.dp).background(accent.copy(alpha=.11f),
            RoundedCornerShape(YinliUi.tileRadius.dp)),contentAlignment=Alignment.Center) {
            Symbol(icon,null,Modifier.size(23.dp),tint=accent)
        }
    },endActions={arrow()})
}
