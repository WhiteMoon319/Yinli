package io.github.whitemoon319.yinli

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.lang.ref.WeakReference
import android.widget.*
import org.json.JSONObject
import java.util.concurrent.Executors

/** Only explicit UI choices cross the settings provider. Never accept account data here. */
internal object HostOptions {
    val quality=linkedMapOf("standard" to "标准","high" to "高品质","lossless" to "无损","hires" to "Hi-Res")
    val orientation=listOf("跟随 QQ 音乐","自动旋转","横屏","竖屏")
    val flags=mapOf(
        SettingsPage.SOURCE to linkedMapOf(CatalogSearch.OPT to "网易云单曲混排",CatalogPlayer.ALLOW to "QQ 内播放","network" to "联网补全歌词","local" to "读取本地歌词","covers" to "封面增强","offline" to "缓存歌词、封面与音频"),
        SettingsPage.HOME to mapOf("homePanel" to "音璃首页"),
        SettingsPage.PLAYER to linkedMapOf("player" to "音璃播放页","directPlayer" to "从迷你播放器直达","breathing" to "封面呼吸","audio" to "显示音频参数"),
        SettingsPage.LYRICS to linkedMapOf("glow" to "逐字发光","spring" to "弹簧滚动","trans" to "翻译歌词","roma" to "音译歌词"),
        SettingsPage.GLASS to linkedMapOf("glass" to "玻璃底栏","playerGlass" to "迷你播放器玻璃","topGlass" to "滚动玻璃顶栏","queue" to "悬浮播放队列","round" to "统一圆角","dynamic" to "封面动态取色","motion" to "重力高光"),
        SettingsPage.NAV to linkedMapOf("edge" to "适配手势小白条","immersive" to "沉浸式底部","mine" to "精简我的页面","live" to "隐藏直播入口","shop" to "隐藏商城入口","hint" to "隐藏搜索推荐词","tips" to "隐藏悬浮挂件","dots" to "隐藏红点"),
        SettingsPage.GESTURES to linkedMapOf("doubleTop" to "双击标签回到顶部","swipeUp" to "上滑打开播放页","timer" to "长按播放设置定时关闭","doubleLike" to "双击封面收藏","seek" to "拖动封面调节进度","lyricActions" to "长按歌词操作"),
        SettingsPage.DIAGNOSTICS to mapOf("eco" to "省电模式"))
    val lists=mapOf("homeSections" to HomeSource.sections,"homeShortcuts" to HomeSource.shortcuts,"actions" to listOf("循环","收藏","上一首","播放","下一首","队列","更多"))
    // Whitelist lightweight updates. A mixed import or any unknown field follows the full path.
    enum class Refresh { SOURCE, APPEARANCE, FULL }
    // 扩展音源元数据变化只更新配置（SOURCE），不重建播放器界面。
    private val sourceKeys=setOf(CloudTransfer.BOOKMARKS,CatalogSearch.OPT,CatalogPlayer.ALLOW,"cloudQuality",
        ExtKeys.ON,ExtKeys.REPLACE,ExtKeys.QUALITY,ExtKeys.SOURCES,ExtKeys.REV,
        ExtKeys.AUTO_UPDATE,ExtKeys.UPDATE_AT)
    private val appearanceKeys=flags.filterKeys { it in setOf(SettingsPage.GESTURES,SettingsPage.NAV,SettingsPage.GLASS) }
        .values.flatMap { it.keys }.toSet() - "dynamic" + setOf("glassStyle","glassColor","blur","lens","opacity","lyricSize","lyricGap","stageBackground","stageTone","lyricStyle","glow","spring","trans","roma","actions","playerOrientation","breathing")
    fun refresh(before:JSONObject,after:JSONObject):Refresh {
        var result:Refresh?=null
        for(k in before.keys().asSequence()+after.keys().asSequence()) {
            if(sameOption(before.opt(k),after.opt(k))) continue
            val kind=when(k) {
                in sourceKeys -> Refresh.SOURCE
                in appearanceKeys -> Refresh.APPEARANCE
                else -> return Refresh.FULL
            }
            if(result!=null && result!=kind) return Refresh.FULL
            result=kind
        }
        return result ?: Refresh.FULL
    }
    fun value(key:String,raw:String):Any? {
        if(raw.length>160) return null
        if(key==ExtKeys.ON || key==ExtKeys.REPLACE) return raw.toBooleanStrictOrNull()
        if(flags.values.any { key in it }) return raw.toBooleanStrictOrNull()
        lists[key]?.let { choices ->
            val parts=raw.split(',')
            return raw.takeIf { parts.distinct()==parts && parts.all { it in choices } && (key!="actions" || "播放" in parts) }
        }
        return when(key) {
            "glassStyle" -> raw.takeIf { it in GlassStyle.choices }
            "playerOrientation" -> raw.toIntOrNull()?.takeIf { it in orientation.indices }
            "homeShelfCount" -> raw.toIntOrNull()?.takeIf { it in 1..10 }
            "homeSongCount" -> raw.toIntOrNull()?.takeIf { it in 1..12 }
            "lyricSize" -> raw.toIntOrNull()?.takeIf { it in 16..38 }
            "lyricGap" -> raw.toIntOrNull()?.takeIf { it in 10..44 }
            "stageBackground" -> raw.takeIf { it in FoliaInput.backgrounds }
            "stageTone" -> raw.takeIf { it in FoliaInput.tones }
            "lyricStyle" -> raw.takeIf { it==LyricStyle.from(it).id }
            "cloudQuality" -> raw.takeIf { it in quality }
            ExtKeys.QUALITY -> raw.takeIf { id -> ExtQuality.entries.any { it.id == id } }
            else -> null
        }
    }
}

internal object HostSettings {
    private const val TITLE="音璃设置"
    private const val TAG="io.github.whitemoon319.yinli.entry"
    private val io=Executors.newSingleThreadExecutor { Thread(it,"YinliSettings").apply { isDaemon=true } }
    private fun activity(context:Context):Activity? {
        var c=context
        while(c is ContextWrapper && c !is Activity && c.baseContext!==c) c=c.baseContext
        return c as? Activity
    }
    @JvmStatic fun insert(cl:ClassLoader,context:Context,items:MutableList<Any>) {
        val name="com.tencent.qqmusic.fragment.morefeatures.settings.base.Setting"
        val model=cl.loadClass(name)
        val tag=model.getMethod("getTag")
        if(items.any { tag.invoke(it)==TAG }) return
        val builder=cl.loadClass(name+"\$Builder")
        val b=builder.getConstructor(Context::class.java).newInstance(context)
        builder.getMethod("type",Int::class.javaPrimitiveType).invoke(b,2)
        builder.getMethod("title",String::class.java).invoke(b,TITLE)
        builder.getMethod("tag",Any::class.java).invoke(b,TAG)
        builder.getMethod("click",View.OnClickListener::class.java).invoke(b,View.OnClickListener { v ->
            val host=activity(v.context) ?: activity(context) ?: return@OnClickListener
            if(!host.isFinishing && !host.isDestroyed) runCatching { Panel(host).show() }.onFailure { GlassLog.w("settings open ${it.javaClass.simpleName}") }
        })
        val row=requireNotNull(builder.getMethod("build").invoke(b))
        val type=model.getMethod("getType")
        val index=items.indexOfFirst { type.invoke(it) in listOf(0,1,2) }
        items.add(index.coerceAtLeast(0),row)
        GlassLog.i("settings row inserted")
    }
    private var current=WeakReference<Panel>(null)
    fun close() { current.get()?.close() }
    private class Panel(val host:Activity) {
        private val ui=HostScreen(host)
        private val parent=host.window.decorView as ViewGroup
        private val native=host.findViewById<View>(android.R.id.content)
        private val access=native.importantForAccessibility
        private val focus=host.currentFocus
        private var data=json(Yinli.config.toString())
        private var page=SettingsPage.ROOT
        private var savedY=0
        private var rootY=0
        private var sourceY=0
        private var status:CloudSession.Status?=null
        private var accountHint:TextView?=null
        private val callback=OnBackInvokedCallback { ui.goBack() }
        private fun toast(s:String)=Toast.makeText(host,s,Toast.LENGTH_SHORT).show()
        private fun active()=ui.parent===parent && !host.isDestroyed && !host.isFinishing
        fun show() {
            current.get()?.let { if(it.active() && it.host===host) return else it.close() }
            current=WeakReference(this)
            ui.dispose={
                runCatching { host.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback) }
                if(native.importantForAccessibility==View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS)
                    native.importantForAccessibility=access
                if(current.get()===this) current.clear()
                if(focus?.isAttachedToWindow==true) focus.requestFocus()
            }
            try {
                parent.addView(ui,ViewGroup.LayoutParams(-1,-1))
                if(native!==parent) native.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                runCatching { host.onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY,callback) }
                ui.requestApplyInsets();render(SettingsPage.ROOT);refreshAccount()
            } catch(t:Throwable) { close();throw t }
        }
        fun close() { if(ui.parent===parent) parent.removeView(ui) }
        private fun refreshAccount() {
            val ctx=host.applicationContext
            io.execute {
                val value=CloudSession.status { CloudSession.get(ctx) }
                host.runOnUiThread { if(active()) { status=value;updateAccount() } }
            }
        }
        private fun updateAccount() {
            val s=status ?: return
            val quality=HostOptions.quality[data.txt("cloudQuality","high")] ?: "高品质"
            val large=host.resources.configuration.fontScale>1.2f
            accountHint?.text=if(page==SettingsPage.ROOT) "网易云音乐${s.label}"+if(large) "" else " · $quality" else when {
                s==CloudSession.Status.ERROR -> "无法读取登录状态 · 点按管理"
                s==CloudSession.Status.INVALID -> "登录已失效 · 点按管理"
                !data.enabled(CatalogSearch.OPT) -> "${s.label} · 请先开启单曲混排"
                !data.enabled(CatalogPlayer.ALLOW) -> "${s.label} · 请开启 QQ 内播放"
                s==CloudSession.Status.SAVED -> if(large) "已登录 · 管理账号" else "已登录 · 验证登录或退出"
                else -> "未登录 · 点按扫码登录"
            }
        }
        private fun save(key:String,value:Any,update:((Boolean)->Unit)?=null) {
            if(ui.busy || !active()) return
            val previous=data.txt(key);val visit=ui.epoch
            ui.busy=true
            io.execute {
                val out=runCatching { host.contentResolver.call(configUri,"panelOption",key,Bundle().apply {
                    putString("value",value.toString());putString("expected",previous)
                }) }.getOrNull()
                val fresh=out?.getString("data")?.let { json(it) }
                host.runOnUiThread {
                    ui.busy=false
                    if(!active()) return@runOnUiThread
                    if(fresh!=null) data=fresh
                    if(out?.getBoolean("saved")!=true || fresh==null) {
                        toast("设置未保存，请检查音璃连接后重试")
                        if(fresh!=null) render(page,ui.scroll.scrollY)
                    } else if(update!=null && ui.epoch==visit) {
                        update(data.enabled(key));updateAccount()
                    } else if(ui.epoch==visit) returnPage() else render(page,ui.scroll.scrollY)
                }
            }
        }
        private fun returnPage() { if(active()) render(page,savedY) }
        private fun sub(title:String) {
            savedY=ui.scroll.scrollY;accountHint=null;ui.begin(title,::returnPage)
        }
        private fun choose(k:String,label:String,map:Map<String,String>,default:String) {
            val key=data.txt(k,default)
            ui.row(label,map[key] ?: map[default].orEmpty()) {
                sub(label)
                if(k=="cloudQuality") ui.note("播放时优先使用所选音质。实际音质取决于歌曲版本和账号权限，较高音质会消耗更多流量。")
                ui.section("点按选择")
                for((id,text) in map) {
                    val hint=ui.row(text,chosen=id==key) { if(id==key) returnPage() else save(k,id) }
                    if(id==key && map.size>8) {
                        val visit=ui.epoch
                        ui.post { if(ui.epoch==visit && hint.isAttachedToWindow) {
                            val v=hint.parent.parent as View
                            val r=android.graphics.Rect(0,0,v.width,v.height)
                            ui.body.offsetDescendantRectToMyCoords(v,r)
                            ui.scroll.scrollTo(0,(r.centerY()-ui.scroll.height/2).coerceAtLeast(0))
                        } }
                    }
                }
            }
        }
        private fun order(k:String,name:String) {
            val all=HostOptions.lists.getValue(k)
            val chosen=data.order(k,all.joinToString(",")).filter { it in all }.ifEmpty { all }.toMutableList()
            val required=if(k=="actions") "播放" else null
            if(required!=null && required !in chosen) chosen.add(required)
            ui.row(name,chosen.joinToString(" · ")) {
                savedY=ui.scroll.scrollY
                ui.begin(name,::returnPage,"保存") { save(k,chosen.joinToString(",")) }
                ui.arrange(chosen,all,required)
            }
        }
        private fun pack() {
            StagePack.prepare(host)
            if(StagePack.busy()) { toast("正在处理资源包，请稍后再试");return }
            sub("Folia 舞台资源包")
            fun job(state:StagePack.State) { StagePack.runJob(host,state);returnPage() }
            if(StagePack.state==StagePack.State.READY) {
                ui.section("已就绪")
                ui.note("资源包已保存在 QQ 音乐中。删除后，静止样式和原生歌词仍可使用。")
                ui.button("删除本地包",false,true) { job(StagePack.State.DELETING) }
            } else {
                ui.section("19 种歌词样式")
                ui.note("从 GitHub 下载配套资源包，或将 ZIP 原文件放入以下位置后导入。")
                ui.note("Android/data/$QQ/files/${FoliaPackSpec.NAME}").setTextIsSelectable(true)
                ui.button("下载资源包 · 6.41 MiB") { job(StagePack.State.FETCHING) }
                ui.button("校验并导入",false) { job(StagePack.State.IMPORTING) }
            }
        }
        private fun extHint():String {
            val list=ExtStore.sources(host,data)
            return ExtUi.summary(list,data.enabled(ExtKeys.ON),data.enabled(ExtKeys.REPLACE))
        }
        private fun extPage()=HostExtSettings.Page(host,ui,data,::toast,
            { key,value,update -> save(key,value,update) },
            { title -> sub(title) },
            { id,enabled -> toggleSource(id,enabled) },
            { render(SettingsPage.EXT,ui.scroll.scrollY) },
            { route -> launch(route) },
            ::returnPage)
        /** 仅允许逐源启停；元数据与脚本仍在音璃应用维护。 */
        private fun toggleSource(id:String,enabled:Boolean) {
            if(ui.busy || !active()) return
            ui.busy=true
            io.execute {
                val out=runCatching { host.contentResolver.call(configUri,"extToggle",id,Bundle().apply { putBoolean("enabled",enabled) }) }.getOrNull()
                val fresh=out?.getString("data")?.let { json(it) }
                host.runOnUiThread {
                    ui.busy=false
                    if(!active()) return@runOnUiThread
                    if(fresh!=null) data=fresh
                    if(out?.getBoolean("saved")!=true) {
                        toast("设置未保存，请检查音璃连接后重试")
                        render(page,ui.scroll.scrollY)
                    } else if(page==SettingsPage.EXT) render(SettingsPage.EXT,ui.scroll.scrollY)
                }
            }
        }
        private fun toggle(k:String,label:String) {
            val hint=when(k) {
                CatalogSearch.OPT -> "在单曲搜索结果中显示网易云版本"
                CatalogPlayer.ALLOW -> "点按播放，长按选版本或加入我喜欢"
                "network" -> "按音源优先级查询缺失的歌词"
                "offline" -> "缓存听过的歌曲分段，重听时直接读取本地缓存"
                "eco" -> "降低采样和刷新频率，减少动态效果"
                else -> ""
            }
            ui.toggle(label,hint,data.enabled(k)) { on,update ->
                if(on && (k==CatalogSearch.OPT || k==CatalogPlayer.ALLOW)) {
                    sub(label)
                    if(k==CatalogSearch.OPT) {
                        ui.section("搜索词的使用")
                        ui.note("开启后，音璃会把 QQ 音乐的单曲搜索词发送给网易云音乐。结果会标注来源，关闭后停止查询。")
                    } else {
                        ui.section("QQ 音乐 21.0.7.8")
                        ui.note("开启后请在音源页登录网易云音乐。只播放账号有权使用的完整音频，必要时匹配授权媒体库或本机歌曲。音璃不提供会员权益。")
                        ui.note("播放会消耗流量，可能产生缓存、队列和历史记录。关闭此开关会保留登录，退出账号请点音源页的账号卡片。")
                    }
                    ui.button("同意并开启") { save(k,true) }
                    ui.button("暂不开启",false,action=::returnPage)
                } else save(k,on,update)
            }
        }
        private fun render(next:SettingsPage,y:Int=0) {
            if(!active()) return
            page=next;accountHint=null
            if(page==SettingsPage.ROOT) {
                accountHint=ui.home(data,::close,{ rootY=ui.scroll.scrollY;render(it) },::launch)
            } else {
                val parent=if(page==SettingsPage.EXT) SettingsPage.SOURCE else SettingsPage.ROOT
                ui.begin(page.title,{ render(parent,if(parent==SettingsPage.SOURCE) sourceY else rootY) })
                if(page==SettingsPage.SOURCE) {
                    accountHint=ui.banner("网易云音乐账号","正在读取登录状态…") {
                        savedY=ui.scroll.scrollY;accountHint=null
                        CloudLogin.open(host,ui) { if(active()) { returnPage();refreshAccount() } }
                    }
                    ui.section("搜索与播放")
                    toggle(CatalogSearch.OPT,"网易云单曲混排");toggle(CatalogPlayer.ALLOW,"QQ 内播放")
                    choose("cloudQuality","首选音质",HostOptions.quality,"high")
                    ui.row("网易云跨设备", "接续播放、迁移收藏与检查设备兼容性") {
                        savedY = ui.scroll.scrollY
                        accountHint = null
                        TransferScreen(host, ui, ::returnPage).show()
                    }
                    ui.row("扩展音源",extHint()) {
                        sourceY=ui.scroll.scrollY
                        render(SettingsPage.EXT)
                    }
                    ui.section("歌词与封面")
                }
                if(page==SettingsPage.LYRICS) {
                    StagePack.prepare(host)
                    ui.section("舞台")
                    choose("lyricStyle","默认样式",LyricStyle.entries.associate { it.id to it.title },"classic")
                    choose("stageBackground","舞台背景",FoliaInput.backgrounds,"auto")
                    choose("stageTone","舞台配色",FoliaInput.tones,"auto")
                    ui.row("Folia 舞台资源包",if(StagePack.state==StagePack.State.READY) "已就绪" else "下载或导入") { pack() }
                    ui.section("文字与动效")
                    choose("lyricSize","歌词字号",(16..38).associate { "$it" to "${it}sp" },"24")
                    choose("lyricGap","歌词行距",(10..44).associate { "$it" to "$it" },"23")
                }
                if (page == SettingsPage.GLASS) {
                    choose("glassStyle", "玻璃材质", GlassStyle.choices, GlassStyle.LIQUID.id)
                }
                HostOptions.flags[page]?.forEach { (k,label) ->
                    if (k == "motion" && data.glassStyle() != GlassStyle.LIQUID) return@forEach
                    if(k!=CatalogSearch.OPT && k!=CatalogPlayer.ALLOW) toggle(k,label)
                }
                when(page) {
                    SettingsPage.HOME -> {
                        ui.section("内容与排列")
                        order("homeSections","首页分区");order("homeShortcuts","快捷入口")
                        choose("homeShelfCount","歌单数量",(1..10).associate { "$it" to "$it 个" },"5")
                        choose("homeSongCount","推荐歌曲数量",(1..12).associate { "$it" to "$it 首" },"6")
                    }
                    SettingsPage.PLAYER -> {
                        ui.section("布局")
                        choose("playerOrientation","播放页方向",HostOptions.orientation.withIndex().associate { it.index.toString() to it.value },"0")
                        order("actions","播放按钮")
                    }
                    SettingsPage.EXT -> HostExtSettings.render(extPage())
                    else -> Unit
                }
                if(page!=SettingsPage.EXT) {
                    ui.section("音璃应用")
                    ui.row("更多${page.title}选项",icon="out") { launch(page) }
                }
            }
            updateAccount();ui.restore(y)
        }
        private fun launch(route:SettingsPage) {
            host.startActivity(Intent().setClassName("io.github.whitemoon319.yinli","io.github.whitemoon319.yinli.SettingsActivity").putExtra("section",route.name))
            close()
        }
    }
}
