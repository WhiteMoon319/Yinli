package io.github.whitemoon319.yinli

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import org.json.JSONObject
import kotlin.math.abs

/** Only attached QQ cells provide data and actions. Never inflate a second adapter or scroll another tab. */
internal object HomeSource {
    const val SHORTCUTS="快捷入口"
    const val SHELF="歌单"
    const val SONGS="推荐歌曲"
    val sections=listOf(SHORTCUTS,SHELF,SONGS)
    val shortcuts=listOf("每日推荐","我喜欢","收藏","最近播放","本地音乐")
    private val dailyNames=setOf("每日推荐","每日30首歌","每日30首","每日推荐歌曲","daily30","今日推荐")
    private val likes=setOf("我喜欢","我喜欢的歌曲","喜欢","喜欢的歌曲")
    private val recent=setOf("最近播放","最近听过","播放历史","最近")
    private val local=setOf("本地","本地音乐","本地歌曲","本地和下载","本地与下载")

    data class Entry(val title:String,val detail:String,val target:View,val image:ImageView?=null)
    data class Model(val order:List<String>,val quick:List<Entry>,val shelf:List<Entry>,val songs:List<Entry>,val shelfTitle:String) {
        fun contains(item:Entry)=item in quick || item in shelf || item in songs
        fun populated()=order.any { when (it) { SHORTCUTS -> quick.isNotEmpty(); SHELF -> shelf.isNotEmpty(); else -> songs.isNotEmpty() } }
    }
    private fun JSONObject.selected(key:String,options:List<String>)=order(key).filter { it in options }.ifEmpty { options }
    private fun TextView.title()=text?.toString()?.trim().orEmpty().take(160)
    private fun View.ready()=isEnabled && alpha>.5f && visibility==View.VISIBLE && width>0 && height>0
    private fun ViewGroup.children():List<View> = (0 until minOf(64,childCount)).map { getChildAt(it) }.filter { it.ready() }
    private fun View.labels()=nodes(4).filterIsInstance<TextView>().filter { it.ready() && it.title().isNotEmpty() }
    private fun View.action(until:ViewGroup):View? {
        var v=this
        var action:View?=null
        while (v!==until) {
            if (!v.ready()) return null
            if (action==null && v.isClickable) action=v
            v=v.parent as? View ?: return null
        }
        return action
    }
    private fun ViewGroup.daily():Entry? {
        val matches=children().mapNotNull { cell ->
            // On 21.0.7.8 “Daily” and “30” can be two separate labels above the song title.
            val names=cell.nodes(3).take(48).filter { it.ready() }.mapNotNull { v ->
                if (v!==cell && (v.parent!==cell || v.top>=cell.height*.5f)) return@mapNotNull null
                val name=if (v is TextView) v.title() else v.contentDescription?.toString().orEmpty()
                name.replace(" ","").lowercase().takeIf { it.isNotBlank() }
            }.toList()
            val named=names.any { it in dailyNames } || ("daily" in names && "30" in names)
            if (!named || !cell.isClickable) null else Entry("每日推荐","",cell)
        }
        return matches.singleOrNull()
    }
    /** QQ's song cells have two left-aligned lines beside a square cover. The trailing icon is a separate action. */
    private fun song(row:View):Entry? {
        if (row !is ViewGroup || !row.isClickable || row.width<row.height*2 || row.height !in row.dp(32)..row.dp(112)) return null
        val children=row.children()
        val cover=children.filterIsInstance<ImageView>().singleOrNull {
            it.left<row.width*.2f && it.width>=row.height*.58f && abs(it.width-it.height)<=row.dp(6)
        } ?: return null
        val labels=children.filterIsInstance<TextView>().filter {
            it.left>=cover.right && it.left<row.width*.62f && it.title().isNotEmpty()
        }.sortedWith(compareBy<TextView> { it.left }.thenBy { it.top })
        val title=labels.firstOrNull() ?: return null
        val sub=labels.firstOrNull { it.top>title.top+title.height*.48f && abs(it.left-title.left)<=row.dp(10) } ?: return null
        return Entry(title.title(),sub.title(),row,cover)
    }
    private fun View.cover():ImageView? = nodes(3).filterIsInstance<ImageView>().filter {
        it.ready() && it.width>=dp(32) && abs(it.width-it.height)<dp(9)
    }.maxByOrNull { it.width }
    private fun album(cell:View,mine:Boolean):Entry? {
        if (!cell.isClickable || cell.height<cell.width || cell.height<cell.dp(78)) return null
        val image=cell.cover() ?: return null
        val labels=cell.labels().filter { it.parent===cell && it.top>=cell.width*.95f && it.left<cell.width*.25f }.sortedBy { it.top }.toList()
        val name=labels.firstOrNull()?.title() ?: return null
        val type=labels.getOrNull(1)?.title().orEmpty()
        if (mine && !type.contains("歌单") && name !in likes) return null
        return Entry(name,type,cell,image)
    }
    /** The profile pager can be offscreen. Scope discovery to its own entrance strip, not arbitrary song titles. */
    private fun library(slot:ListeningSlot.Slot):ViewGroup? {
        val pager=slot.desktop
        var match:ViewGroup?=null
        var budget=140
        fun visit(v:ViewGroup,level:Int) {
            if (level>9 || budget--<=0 || !v.ready() || v===slot.feed || v is HomePanel || v.kind.contains("ChildViewPager")) return
            if (v.kind=="MusicHallCellRecyclerView") {
                if (v.children().any { row -> row.nodes(2).any { it.kind=="EntranceScrollView" } }) {
                    if (match!=null) budget=0 else match=v
                }
                return
            }
            if (v.kind.endsWith("RecyclerView") || v.width<pager.width*.6f || v.height<pager.height*.36f) return
            for (i in 0 until v.childCount) {
                if (budget<=0) break
                (v.getChildAt(i) as? ViewGroup)?.let { visit(it,level+1) }
            }
        }
        for (i in 0 until pager.childCount) {
            val page=pager.getChildAt(i) as? ViewGroup ?: continue
            if (!slot.feed.isInside(page)) visit(page,0)
        }
        return match?.takeIf { budget>0 }
    }
    fun read(slot:ListeningSlot.Slot,config:JSONObject):Model {
        val order=config.selected("homeSections",sections)
        val songs=ArrayList<Entry>()
        val albums=ArrayList<Entry>()
        val entries=linkedMapOf<String,Entry>()
        val first=slot.feed.indexOfChild(slot.header)+1
        val rows=(first until minOf(slot.feed.childCount,first+24)).map { slot.feed.getChildAt(it) }.filter { it.ready() }
        val limit=config.optInt("homeSongCount",6).coerceIn(1,12)
        val covers=config.optInt("homeShelfCount",5).coerceIn(1,10)
        for (block in rows.filterIsInstance<ViewGroup>()) {
            when (block.kind) {
                "BlockGridRecyclerView" -> if (SONGS in order && songs.size<limit) {
                    for (row in block.children().sortedWith(compareBy<View> { it.left }.thenBy { it.top })) {
                        val item=song(row) ?: continue
                        if (songs.none { it.title==item.title && it.detail==item.detail }) songs.add(item)
                        if (songs.size==limit) break
                    }
                }
                "BlockRoomRecyclerView" -> if (block===rows.firstOrNull()) {
                    block.daily()?.let { entries["每日推荐"]=it }
                } else if (SHELF in order) {
                    val previous=slot.feed.getChildAt(slot.feed.indexOfChild(block)-1)
                    val title=previous?.labels()?.firstOrNull()?.title().orEmpty()
                    if (title.contains("歌单") && !title.contains("广告")) {
                        albums.addAll(block.children().mapNotNull { album(it,false) })
                    }
                }
            }
        }
        val personal=ArrayList<Entry>()
        val recentLists=ArrayList<Entry>()
        val mine=if (SHELF in order || SHORTCUTS in order) library(slot) else null
        if (mine!=null) {
            val mineRows=mine.children()
            val strip=mineRows.flatMap { it.nodes(2).filterIsInstance<ViewGroup>().filter { box -> box.kind=="EntranceScrollView" }.toList() }.singleOrNull()
            if (strip!=null) {
                val targets=strip.labels().mapNotNull { label ->
                    val name=label.title()
                    val key=when (name) { in likes -> "我喜欢"; in recent -> "最近播放"; in local -> "本地音乐"; "收藏","我的收藏" -> "收藏"; else -> return@mapNotNull null }
                    label.action(strip)?.let { key to Entry(key,"",it) }
                }.groupBy({it.first},{it.second})
                for ((key,items) in targets) items.distinct().singleOrNull()?.let { entries[key]=it }
            }
            var lists=false
            var history=false
            for (row in mineRows) {
                if (row.kind=="BlockRoomRecyclerView" && row is ViewGroup) {
                    if (history && !lists) for (card in row.children()) album(card,true)?.let { recentLists.add(it) }
                    history=false
                    continue
                }
                if (row !is ViewGroup || row.kind=="BlockGridRecyclerView") continue
                val labels=row.labels().toList()
                if (labels.any { it.title()=="自建歌单" || it.title()=="收藏歌单" }) { lists=true;continue }
                if (row.height<=row.dp(90)) {
                    val heading=labels.singleOrNull { it.title() in recent }
                    history=heading!=null && !lists
                    if (history) heading?.action(mine)?.let { entries.putIfAbsent("最近播放",Entry("最近播放","",it)) }
                    if (lists && row.isClickable && row.width>row.height*2) {
                        val image=row.cover() ?: continue
                        val title=labels.firstOrNull()?.title() ?: continue
                        val detail=labels.drop(1).lastOrNull()?.title().orEmpty()
                        if (title in likes || detail.contains("首")) personal.add(Entry(title,detail,row,image))
                    }
                }
            }
        }
        (personal+recentLists).firstOrNull { it.title in likes }?.let { entries.putIfAbsent("我喜欢",Entry("我喜欢","",it.target)) }
        val quick=if (SHORTCUTS in order) config.selected("homeShortcuts",shortcuts).mapNotNull { entries[it] } else emptyList()
        val shelf=if (SHELF in order) (recentLists+personal).ifEmpty { albums }.distinctBy { it.title }.take(covers) else emptyList()
        val title=when {
            personal.isNotEmpty() -> "我的歌单"
            recentLists.isNotEmpty() -> "最近听的歌单"
            else -> "推荐歌单"
        }
        return Model(order,quick,shelf,songs,title)
    }
}
