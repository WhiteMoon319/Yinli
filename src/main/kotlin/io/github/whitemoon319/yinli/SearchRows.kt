package io.github.whitemoon319.yinli

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.widget.ListView
import java.lang.ref.WeakReference

/** Extras live inside the vertical content slot of a QQ result. Adapter indexes are unchanged. */
internal object SearchRows {
    private val extras=java.util.WeakHashMap<View,Boolean>()
    fun ours(v:View)=extras.containsKey(v)
    private fun TextView.copyLabel(value:String):TextView {
        val source=this
        return TextView(context).apply {
            text=value; typeface=source.typeface
            setTextSize(TypedValue.COMPLEX_UNIT_PX,source.textSize)
            setTextColor(source.textColors);includeFontPadding=source.includeFontPadding
            gravity=Gravity.CENTER_VERTICAL;setSingleLine();ellipsize=TextUtils.TruncateAt.END
        }
    }
    private fun badge(parent:View,onSelect:()->Unit)=TextView(parent.context).apply {
        text="网易云";textSize=10.5f;gravity=Gravity.CENTER;isClickable=true
        val ink=if(parent.dark()) 0xffff8589.toInt() else 0xffd6424d.toInt()
        setTextColor(ink);setPadding(dp(4),0,dp(4),0)
        background=GradientDrawable().apply { cornerRadius=dp(4).toFloat();setStroke(1,ink);setColor(alpha(ink,12)) }
        contentDescription="网易云音乐来源";setOnClickListener { onSelect() };setOnLongClickListener { menu(onSelect) }
    }
    /** Use a fresh QQ single-song view, scoped to the current display tree. QQ's full
     * setData also builds queue entries and binds account actions. Only bind its metadata slot. */
    fun hostLine(template:LinearLayout,model:SearchModel,item:CatalogSong,refTitle:TextView,
                 refSub:TextView,select:()->Unit):View {
        val type=template.javaClass
        val native=type.getConstructor(Context::class.java).newInstance(template.context) as LinearLayout
        val t=requireNotNull(Yinli.targets())
        val key=when(type.name) {
            t.catalog("modernRow") -> "modernData"
            t.catalog("classicRow") -> "classicData"
            else -> error("unverified song row")
        }
        val data=type.getDeclaredField(t.catalog(key)).apply { isAccessible=true }
        val value=model.local(item)
        require(data.type==value.javaClass && data.get(native)==null)
        data.set(native,value)
        val labels=model.labels(requireNotNull(data.get(native)))
        val holder=type.getMethod("getViewHolder").invoke(native) ?: error("missing holder")
        val name=holder.javaClass.getMethod(t.catalog("rowTitle")).invoke(holder) as TextView
        val sub=holder.javaClass.getMethod(t.catalog("rowDetail")).invoke(holder) as TextView
        val line=name.parent as LinearLayout
        require(line.orientation==LinearLayout.HORIZONTAL && name.isInside(native) && sub.isInside(native))
        // Do not expose an unbound QQ favourite, MV or more button. Retain the host text layout.
        fun trim(group:ViewGroup) {
            for (i in 0 until group.childCount) {
                val child=group.getChildAt(i)
                if (child===name || child===sub || name.isInside(child) || sub.isInside(child)) {
                    child.visibility=View.VISIBLE
                    child.isClickable=false;child.isLongClickable=false;child.isFocusable=false
                    if (child is ViewGroup) trim(child)
                } else child.visibility=View.GONE
            }
        }
        trim(native)
        name.text=labels.first;name.setTextColor(refTitle.textColors)
        sub.text=labels.second;sub.setTextColor(refSub.textColors)
        line.addView(badge(name,select),LinearLayout.LayoutParams(-2,name.dp(18)).apply {
            leftMargin=name.dp(5);gravity=Gravity.CENTER_VERTICAL
        })
        native.contentDescription="${labels.first}，${labels.second}，网易云音乐，长按查看版本"
        native.setOnClickListener { select() }
        native.setOnLongClickListener { menu(select) }
        return native
    }

    private fun line(anchor:View,title:TextView,sub:TextView,display:Pair<String,String>,
                     inset:Int,select:()->Unit):View {
        val context=anchor.context
        return LinearLayout(context).apply {
            orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL
            minimumHeight=anchor.height.coerceIn(dp(54),dp(74))
            setPadding(inset,dp(7),dp(14),dp(7))
            val body=LinearLayout(context).apply {
                orientation=LinearLayout.VERTICAL
                addView(title.copyLabel(display.first),-1,-2)
                addView(sub.copyLabel(display.second),LinearLayout.LayoutParams(-1,-2).apply { topMargin=anchor.dp(3) })
            }
            addView(body,LinearLayout.LayoutParams(0,-2,1f))
            addView(badge(anchor,select),LinearLayout.LayoutParams(-2,dp(18)).apply { leftMargin=anchor.dp(8) })
            addView(TextView(context).apply {
                text="⋯";textSize=21f;gravity=Gravity.CENTER;setTextColor(sub.textColors);setOnClickListener { menu(select) }
            },dp(38),dp(40))
            contentDescription="${display.first}，${display.second}，网易云音乐，长按查看版本"
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setOnClickListener { select() };setOnLongClickListener { menu(select) }
        }
    }
    class Added {
        private val children=ArrayList<WeakReference<View>>()
        fun add(parent:LinearLayout,view:View,lp:LinearLayout.LayoutParams) {
            parent.addView(view,lp);extras[view]=true;children.add(WeakReference(view))
        }
        fun present()=children.isNotEmpty() && children.all { it.get()?.parent!=null }
        fun remove() {
            for(ref in children) ref.get()?.let { extras.remove(it);(it.parent as? ViewGroup)?.removeView(it) }
            children.clear()
        }
    }
    fun mount(box:LinearLayout,title:TextView,sub:TextView,slot:SearchSlot,
              labels:(CatalogSong)->Pair<String,String>,template:LinearLayout?,model:SearchModel?,choose:(CatalogSong)->Unit):Added {
        require(box.orientation==LinearLayout.VERTICAL && title.isInside(box) && sub.isInside(box))
        val added=Added()
        try {
            val x=IntArray(2);val y=IntArray(2);title.getLocationInWindow(x);box.getLocationInWindow(y)
            val inset=(x[0]-y[0]-box.paddingLeft).takeIf { it in 0..box.dp(110) } ?: box.dp(16)
            slot.alternative?.let { song ->
                val group=title.parent as? LinearLayout
                if (group!=null && group.orientation==LinearLayout.HORIZONTAL) {
                    val flag=badge(title){choose(song)}
                    flag.contentDescription="同一录音也在网易云，查看来源"
                    added.add(group,flag,LinearLayout.LayoutParams(-2,title.dp(18)).apply {
                        leftMargin=title.dp(5);gravity=Gravity.CENTER_VERTICAL
                    })
                } else {
                    added.add(box,badge(title){choose(song)},LinearLayout.LayoutParams(-2,title.dp(20)).apply { leftMargin=inset })
                }
            }
            for(song in slot.following) {
                val native=if(template!=null && model!=null) runCatching {
                    hostLine(template,model,song,title,sub){choose(song)}
                }.getOrNull() else null
                val item=native ?: line(box,title,sub,labels(song),inset){choose(song)}
                added.add(box,item,LinearLayout.LayoutParams(-1,-2))
            }
            return added
        } catch(t:Throwable) { added.remove();throw t }
    }
    /** Use a scrolling content header only when no song cell can be expanded. Never pin a result. */
    class Scrolling(val group:LinearLayout,val remove:()->Unit)
    fun fallback(host:ViewGroup,items:List<CatalogSong>,select:(View,CatalogSong)->Unit):Scrolling? {
        if(items.isEmpty() || host.childCount==0 || host.canScrollVertically(-1)) return null
        val ctx=host.context
        val labels=host.visibleNodes().filterIsInstance<TextView>().filter { it.text.isNotBlank() && it.isShown }.take(30).toList()
        val title=labels.maxByOrNull { it.textSize } ?: TextView(ctx).apply { textSize=16f }
        val sub=labels.firstOrNull { it.textSize<title.textSize && it.text.length>3 } ?: TextView(ctx).apply { textSize=13f }
        val group=LinearLayout(ctx).apply { orientation=LinearLayout.VERTICAL }
        extras[group]=true
        fun fill(limit:Int) {
            group.removeAllViews()
            for(song in items.take(limit)) {
                val detail=listOf(song.artists.joinToString(" / "),song.album).filter(String::isNotBlank).joinToString(" - ")
                val view=line(host,title,sub,song.title to detail,host.dp(16)) { select(group,song) }
                group.addView(view,-1,-2)
            }
            if(items.size>4) {
                val button=sub.copyLabel(if(limit>=items.size) "收起网易云结果" else "查看更多网易云歌曲 · ${items.size} 首")
                button.gravity=Gravity.CENTER;button.setOnClickListener { fill(if(limit>=items.size) 4 else minOf(limit+8,items.size)) }
                group.addView(button,-1,host.dp(44))
            }
        }
        fill(4)
        if(host is ListView) {
            host.addHeaderView(group,null,false)
            return Scrolling(group) { host.removeHeaderView(group) }
        }
        val t=Yinli.targets() ?: return null
        if(host.javaClass.name!=t.catalog("headerType")) return null
        val header=runCatching { host.javaClass.getDeclaredField(t.catalog("headerField")).apply { isAccessible=true }.get(host) as? LinearLayout }.getOrNull()
        if(header!=null && header.orientation==LinearLayout.VERTICAL) {
            header.addView(group,-1,-2)
        } else {
            if(header!=null) return null
            host.javaClass.getMethod(t.catalog("headerAdd"),View::class.java).invoke(host,group)
        }
        return Scrolling(group) { (group.parent as? ViewGroup)?.removeView(group) }
    }
    private fun activity(anchor:View):Activity? {
        var c:Context=anchor.context
        while(c is ContextWrapper && c !is Activity && c.baseContext!==c) c=c.baseContext
        return (c as? Activity)?.takeUnless { it.isFinishing || it.isDestroyed }
    }
    fun options(anchor:View,song:CatalogSong,items:List<CatalogSong>,fallback:Activity?,valid:()->Boolean) {
        if(!valid() || !anchor.isShown || song.id.toLongOrNull()?.let { it>0 }!=true) return
        val host=activity(anchor) ?: fallback ?: return
        if(host.isFinishing || host.isDestroyed) return
        fun play(pick:CatalogSong) {
            if(valid()) CatalogPlayer.open(host,pick,valid)
        }
        val choices=items.distinctBy { it.id }
        val oneTap=Yinli.enabled(CatalogPlayer.ALLOW)
        if(oneTap && !menuRequested) { play(song);return }
        val summary=listOf(song.title,song.artists.joinToString(" / "),clock(song.ms.coerceAtLeast(0))).joinToString(" · ")
        runCatching {
            PlayerSheet(host,summary,listOf("用 QQ 音乐播放","全部网易云结果 · ${choices.size} 首","复制歌曲链接","加入 QQ 音乐「我喜欢」")) { index ->
                if (!valid()) return@PlayerSheet
                when(index) {
                    0 -> play(song)
                    1 -> PlayerSheet(host,"网易云音乐 · 选择版本",choices.map {
                        it.title+" · "+it.artists.joinToString(" / ")+" · "+it.album+" · "+clock(it.ms.coerceAtLeast(0))
                    }) { i -> if(valid()) play(choices[i]) }.show()
                    2 -> host.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                        ClipData.newPlainText("网易云音乐","https://music.163.com/song?id=${song.id}"))
                    3 -> CatalogPlayer.open(host,song,valid,likeOnly=true)
                }
            }.show()
        }.onFailure { Toast.makeText(host,"无法打开选项",Toast.LENGTH_SHORT).show() }
    }
    private var menuRequested=false
    private fun menu(select:()->Unit):Boolean {
        menuRequested=true
        try { select() } finally { menuRequested=false }
        return true
    }
}
