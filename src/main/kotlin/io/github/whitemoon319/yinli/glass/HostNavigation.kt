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

    // On 21.0.7.8 the home and library buttons can BOTH stay selected after a round trip.
    // Use the container's actual model, matched by identity to one visible, tagged button.
    fun selected(nav:ViewGroup):Int? {
        val selection=runCatching { nav.javaClass.getMethod("getSelectedItem") }.getOrNull()
        val lookup=if (selection==null) null else runCatching { nav.javaClass.getMethod("getItem",Integer.TYPE) }.getOrNull()
        // A model-aware container can temporarily have no selection. Stale view flags must
        // never turn that transition into a confirmed tab or a shortcut click.
        val current=if (lookup==null) null else runCatching { selection?.invoke(nav) }.getOrNull() ?: return null
        var result:Int?=null
        for (i in 0 until nav.childCount) {
            val button=nav.getChildAt(i)
            if (button.visibility!=View.VISIBLE || !button.isClickable) continue
            val key=button.tag as? Int ?: return null
            val match=if (lookup!=null) runCatching { lookup.invoke(nav,key)===current }.getOrDefault(false)
                else button.isSelected
            if (!match) continue
            if (result!=null) return null
            result=key
        }
        return result
    }

    /** QQ can keep its recommendation pager attached while a different tab is selected. */
    @JvmOverloads fun homeSelected(nav:ViewGroup,key:Int?=selected(nav)):Boolean {
        if (key==null) return false
        val entry=read(nav).singleOrNull { it.key==key } ?: return false
        return entry.button.isEnabled && entry.title=="首页"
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
        val active=(entries.firstOrNull()?.button?.parent as? ViewGroup)?.let(::selected)
        for (entry in entries) {
            val selected=if (active!=null) active==entry.key else entry.button.isSelected
            if (!entry.button.isEnabled || selected || entry.button.alpha<.5f ||
                entry.label.alpha<.5f || entry.label.visibility!=View.VISIBLE) continue
            val c=entry.label.currentTextColor
            val r=Color.red(c); val g=Color.green(c); val b=Color.blue(c)
            if (Color.alpha(c)<80 || maxOf(r,g,b)-minOf(r,g,b)>36) continue
            val l=Color.luminance(c)
            if (l>=.50f) dark=true else if (l<=.16f) light=true
        }
        return if (dark==light) null else dark
    }

    fun surface(dark:Boolean?):Int? = when (dark) {
        true -> 0xff191b20.toInt()
        false -> 0xfff6f7fa.toInt()
        null -> null
    }

    /** Legacy two-argument entry point for precompiled smoke callers. */
    @Deprecated("Use surface(dark)")
    fun surface(custom:Int?, dark:Boolean?):Int? = custom ?: surface(dark)
}
