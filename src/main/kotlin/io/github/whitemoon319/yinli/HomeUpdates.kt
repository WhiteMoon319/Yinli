package io.github.whitemoon319.yinli

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.json.JSONObject

/** Only changes to this desktop's display options may bypass a full host reconfiguration. */
internal fun homeOptionsOnly(before:JSONObject,after:JSONObject):Boolean {
    val keys=setOf("homePanel","homeSections","homeShortcuts","homeSongCount","homeShelfCount")
    val changed=(before.keys().asSequence()+after.keys().asSequence()).filter { !sameOption(before.opt(it),after.opt(it)) }.toSet()
    return changed.isNotEmpty() && keys.containsAll(changed)
}

/** The outer RecyclerView can be GONE while QQ reuses cells or notifies an inner adapter.
 * Watch only the bound text and lists. No dependency on QQ's copy of AndroidX. */
internal class HomeUpdates {
    private class Block(val view:ViewGroup) {
        private val pending=runCatching { view.javaClass.getMethod("hasPendingAdapterUpdates") }.getOrNull()
        private val rows=Array(minOf(view.childCount,64)) { view.getChildAt(it) }
        private val visible=view.visibility
        fun needsLayout()=view.visibility==View.VISIBLE && pending!=null &&
            runCatching { pending?.invoke(view)==true }.getOrDefault(false)
        fun changed()=view.visibility!=visible || rows.size!=minOf(64,view.childCount) ||
            rows.indices.any { rows[it]!==view.getChildAt(it) }
    }
    private val labels=LinkedHashMap<TextView,String>()
    private val blocks=ArrayList<Block>()
    private var feed:ViewGroup?=null
    private var count=0
    fun begin(source:ViewGroup) {
        clear();feed=source;count=source.childCount
    }
    fun block(view:ViewGroup) { blocks.add(Block(view)) }
    fun label(view:TextView?) {
        if (view!=null && labels.size<128) labels[view]=view.text.toString()
    }
    fun clear() { labels.clear();blocks.clear();feed=null }
    fun textChanged()=labels.any { (view,old) -> !old.contentEquals(view.text) }
    fun pending()=blocks.any { it.view.parent===feed && it.needsLayout() }
    fun changedRows()=feed!=null && (feed?.childCount!=count || blocks.any { it.view.parent!==feed || it.changed() })
    fun requestLayout() {
        // Requests made under a GONE ancestor can stop propagating. Reissue after INVISIBLE.
        for (block in blocks) if (block.view.parent===feed && (block.needsLayout() || block.changed())) block.view.requestLayout()
    }
}
