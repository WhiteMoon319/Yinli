package io.github.whitemoon319.yinli.glass

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.github.whitemoon319.yinli.visibleNodes

/** Read the native row even when there is no Compose overlay. The row is translated
 * offscreen while glass is active, so screen coordinates cannot identify its items. */
internal object HostNavigation {
    data class Entry(val key:Int, val title:String, val button:View, val label:TextView)

    fun read(nav:ViewGroup):List<Entry> {
        val result=ArrayList<Entry>(nav.childCount)
        for (i in 0 until nav.childCount) {
            val button=nav.getChildAt(i)
            if (button.visibility!=View.VISIBLE || !button.isClickable) continue
            val key=button.tag as? Int ?: return emptyList()
            val label=button.visibleNodes().filterIsInstance<TextView>().singleOrNull {
                it.alpha>0f && it.text.isNotBlank() && it.text.any(Char::isLetter)
            } ?: return emptyList()
            val title=label.text.toString().trim()
            if (result.any { it.key==key || it.title==title }) return emptyList()
            result.add(Entry(key,title,button,label))
        }
        return result
    }

    fun selected(nav:ViewGroup):Int? {
        var result:Int?=null
        for (i in 0 until nav.childCount) {
            val button=nav.getChildAt(i)
            if (button.visibility!=View.VISIBLE || !button.isSelected || !button.isClickable) continue
            if (result!=null) return null
            result=button.tag as? Int ?: return null
        }
        if (result!=null) return result
        // A few skins expose the selected item before setting View.isSelected.
        return runCatching {
            val current=nav.javaClass.getMethod("getSelectedItem").invoke(nav) ?: return@runCatching null
            val getItem=nav.javaClass.getMethod("getItem",Integer.TYPE)
            read(nav).singleOrNull { getItem.invoke(nav,it.key)===current }?.key
        }.getOrNull()
    }

    fun routes(nav:ViewGroup, order:List<String>):List<Pair<String,View>> {
        val entries=read(nav)
        if (entries.isEmpty() || entries.any { !it.button.isEnabled }) return emptyList()
        val ranked=order.distinct().mapNotNull { name -> entries.find { it.title==name } }
        return ranked.ifEmpty { entries }.map { it.title to it.button }
    }

    // Prefer the host's neutral, unselected captions. The active accent, artwork,
    // badges and our own recoloured minibar text never vote on the skin.
    fun dark(entries:List<Entry>, plate:android.graphics.drawable.Drawable?):Boolean? {
        val background=when (val drawable=plate) {
            is ColorDrawable -> drawable.color
            is GradientDrawable -> drawable.color?.takeUnless { it.isStateful }?.defaultColor
            else -> null
        }
        if (background!=null && Color.alpha(background)>=224) {
            val l=Color.luminance(background)
            if (l<=.12f || l>=.65f) return l<=.12f
        }
        var dark=false
        var light=false
        for (entry in entries) {
            if (!entry.button.isEnabled || entry.button.isSelected || entry.button.alpha<.5f ||
                entry.label.alpha<.5f || entry.label.visibility!=View.VISIBLE) continue
            val c=entry.label.currentTextColor
            val r=Color.red(c); val g=Color.green(c); val b=Color.blue(c)
            if (Color.alpha(c)<80 || maxOf(r,g,b)-minOf(r,g,b)>36) continue
            val l=Color.luminance(c)
            if (l>=.50f) dark=true else if (l<=.16f) light=true
        }
        return if (dark==light) null else dark
    }

    fun surface(custom:Int?, dark:Boolean?):Int? = custom ?: when (dark) {
        true -> 0xff191b20.toInt()
        false -> 0xfff6f7fa.toInt()
        null -> null
    }
}
