package io.github.whitemoon319.yinli

import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/** Some QQ layouts cache the controller separately from its visible content. Use the
 * actual child under the scrolling list as the owner for additions and recycling. */
internal class SearchLane(private val model:SearchModel,private val choose:(View,CatalogSong)->Unit) {
    private class Mounted(val key:String,val slot:SearchSlot,box:LinearLayout,val additions:SearchRows.Added) {
        val parent=WeakReference(box)
    }
    private val mounted=WeakHashMap<View,Mounted>()
    private val spaces=Regex("[\\s\\u200b]+")
    private fun clean(text:CharSequence?)=text?.toString()?.replace(spaces,"").orEmpty().lowercase()
    private var songs=emptyMap<String,CatalogSong>()
    private var groups=emptyMap<String,List<CatalogSong>>()
    fun index(original:List<CatalogSong>) {
        songs=original.associateBy { it.id };groups=songs.values.groupBy { clean(it.title) }
    }
    data class Seen(val children:Int,var rows:Int=0,var ids:Int=0,var layout:Int=0,var slots:Int=0,var mounted:Int=0,var failures:Int=0)
    private fun match(labels:List<TextView>):Pair<String,TextView>? {
        val by=labels.joinToString(" "){clean(it.text)}
        for(title in labels) {
            val choices=groups[clean(title.text)] ?: continue
            val song=choices.singleOrNull() ?: choices.singleOrNull { s ->
                s.artists.isNotEmpty() && s.artists.all { it.isNotBlank() && by.contains(clean(it)) }
            } ?: continue
            return song.id to title
        }
        return null
    }
    private fun container(root:ViewGroup,title:TextView,sub:TextView):LinearLayout? {
        var child:View=title
        var best:LinearLayout?=null
        var compact:LinearLayout?=null
        while(child!==root) {
            val p=child.parent as? ViewGroup ?: return null
            if(p is LinearLayout && p.orientation==LinearLayout.VERTICAL && sub.isInside(p)) {
                compact=p
                if(p.width>=root.width*.70f || p.layoutParams?.width==ViewGroup.LayoutParams.MATCH_PARENT) best=p
            }
            child=p
        }
        return best ?: compact
    }
    private fun pair(view:LinearLayout):Pair<TextView,TextView>? = runCatching {
        val h=view.javaClass.getMethod("getViewHolder").invoke(view) ?: return null
        val t=Yinli.targets() ?: return null
        (h.javaClass.getMethod(t.catalog("rowTitle")).invoke(h) as TextView) to (h.javaClass.getMethod(t.catalog("rowDetail")).invoke(h) as TextView)
    }.getOrNull()
    private fun rowKey(view:LinearLayout):String? = runCatching {
        val value=view.javaClass.getMethod("getResultInfoGson").invoke(view)
        if(value!=null) model.key(value)?.let { if(it in songs) return it }
        val song=view.javaClass.getMethod("getMSongInfo").invoke(view) ?: return null
        "qq:${Songs.id(song)}".takeIf { it in songs }
    }.getOrNull()
    private fun controller(list:ViewGroup,root:ViewGroup):LinearLayout? {
        val holder=runCatching { list.javaClass.getMethod("getChildViewHolder",View::class.java).invoke(list,root) }.getOrNull() ?: return null
        val t=Yinli.targets() ?: return null
        // Only invoke a unique public no-arg accessor returning a verified song row.
        return runCatching {
            holder.javaClass.declaredMethods.single { m ->
                m.parameterTypes.isEmpty() && java.lang.reflect.Modifier.isPublic(m.modifiers) &&
                    !java.lang.reflect.Modifier.isStatic(m.modifiers) && !m.isBridge && !m.isSynthetic &&
                    (m.returnType.name==t.catalog("modernRow") || m.returnType.name==t.catalog("classicRow"))
            }.invoke(holder) as? LinearLayout
        }.getOrNull()
    }
    private fun walk(v:View,level:Int,labels:MutableList<TextView>,views:MutableList<LinearLayout>) {
        if(level>12 || v.visibility!=View.VISIBLE || SearchRows.ours(v)) return
        if(v is TextView && v.text.isNotBlank()) labels.add(v)
        if(v is LinearLayout) Yinli.targets()?.let { t ->
            if(v.javaClass.name==t.catalog("modernRow") || v.javaClass.name==t.catalog("classicRow")) views.add(v)
        }
        if(v is ViewGroup) for(i in 0 until v.childCount) walk(v.getChildAt(i),level+1,labels,views)
    }
    fun render(list:ViewGroup,plan:Map<String,SearchSlot>,hint:(LinearLayout)->String?):Seen =
        reconcile(list,plan,emptyMap(),hint)
    fun reconcile(list:ViewGroup,plan:Map<String,SearchSlot>,bindings:Map<LinearLayout,String>,hint:(LinearLayout)->String?):Seen {
        val seen=Seen(list.childCount)
        val occupied=HashSet<String>();val keep=HashSet<View>()
        val links=HashMap<View,LinearLayout>()
        for((view,key) in bindings) {
            if(key !in songs) continue
            var node:View=if(view.isInside(list)) view else pair(view)?.first ?: continue
            while(node.parent!==list && node.parent is View) node=node.parent as View
            if(node.parent===list) links[node]=view
        }
        for(i in 0 until list.childCount) {
            val root=list.getChildAt(i) as? ViewGroup ?: continue
            if(root.width<=0 || root.visibility!=View.VISIBLE || SearchRows.ours(root)) continue
            try {
                val labels=ArrayList<TextView>(6);val views=ArrayList<LinearLayout>(2)
                walk(root,0,labels,views)
                val template=links[root] ?: views.firstOrNull() ?: controller(list,root)
                val byText=match(labels)
                if(template==null && byText==null) continue
                seen.rows++
                val pair=template?.let(::pair)?.takeIf { it.first.isInside(root) && it.second.isInside(root) }
                val title=pair?.first ?: byText?.second ?: continue
                val sub=pair?.second ?: labels.filter { it!==title && it.textSize<=title.textSize }.maxByOrNull { it.text.length } ?: continue
                val id=template?.let(::rowKey) ?: byText?.first ?: template?.let(hint)?.takeIf { it in songs } ?: continue
                seen.ids++
                val box=container(root,title,sub) ?: continue
                seen.layout++
                val slot=plan[id] ?: continue
                if(!occupied.add(id)) continue
                seen.slots++
                val old=mounted[root]
                if(old?.key==id && old.slot==slot && old.parent.get()===box && old.additions.present()) {
                    keep.add(root);seen.mounted++;continue
                }
                unbind(root)
                val added=SearchRows.mount(box,title,sub,slot,{ it.title to listOf(it.artists.joinToString(" / "),it.album).filter(String::isNotBlank).joinToString(" - ") },template,model) { song ->
                    val current=mounted[root]
                    if(current?.key==id && current.slot==slot && root.isInside(list)) choose(root,song)
                }
                if(added.present()) {mounted[root]=Mounted(id,slot,box,added);keep.add(root);seen.mounted++}
            } catch(_:Exception) { seen.failures++ }
        }
        for(root in mounted.keys.toList()) if(root !in keep) unbind(root)
        return seen
    }
    fun unbind(row:View) { mounted.remove(row)?.additions?.remove() }
    fun clear() { mounted.keys.toList().forEach(::unbind) }
}
