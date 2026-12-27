package io.github.whitemoon319.yinli

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs

/** Both pagers retain their offscreen children. Never use a tab index or a resource id. */
internal object ListeningSlot {
    private fun ViewGroup.only(name:String):ViewGroup? {
        var found:ViewGroup?=null
        for (i in 0 until childCount) {
            val child=getChildAt(i) as? ViewGroup ?: continue
            if (child.kind!=name || child.visibility!=View.VISIBLE) continue
            if (found!=null) return null
            found=child
        }
        return found
    }
    fun page(nav:ViewGroup):ViewGroup? {
        val clip=nav.parent as? ViewGroup ?: return null
        if (clip.kind!="ClipBottomConstraintLayout") return null
        val frame=clip.parent as? FrameLayout ?: return null
        return (frame.parent as? FrameLayout)?.only("StackLayout")
    }
    fun minibar(nav:ViewGroup):ViewGroup? {
        val clip=nav.parent as? ViewGroup ?: return null
        if (clip.kind!="ClipBottomConstraintLayout") return null
        var match:ViewGroup?=null
        for (i in 0 until clip.childCount) {
            val box=clip.getChildAt(i) as? FrameLayout ?: continue
            if (box.visibility!=View.VISIBLE || box.alpha<.5f) continue
            val bar=box.only("MinibarRootLayout") ?: continue
            if (bar.width<clip.width*.5f || bar.height !in 1..bar.dp(76) || bar.alpha<.5f) continue
            if (match!=null) return null
            match=bar
        }
        return match
    }
    private fun header(list:ViewGroup,attached:LinearLayout?):LinearLayout? {
        var found:LinearLayout?=null
        for (i in 0 until list.childCount) {
            val row=list.getChildAt(i) as? LinearLayout ?: continue
            if (row.visibility!=View.VISIBLE || row.orientation!=LinearLayout.VERTICAL ||
                row.layoutParams?.height!=ViewGroup.LayoutParams.WRAP_CONTENT || row.width<list.width*.7f) continue
            // The refresh item can be recycled before the rest of this header scrolls offscreen.
            if ((i==0 || list.getChildAt(i-1).kind!="RefreshHeaderLayout") && !(i==0 && row===attached)) continue
            var markers=0
            for (n in 0 until row.childCount) {
                val inner=row.getChildAt(n) as? LinearLayout ?: continue
                if (inner is ListeningCard) continue
                // The native multi-device bar is normally GONE, with a zero-height wrapper.
                for (j in 0 until inner.childCount) if (inner.getChildAt(j).kind=="MusicHallPersonalMultiPlatBar") markers++
            }
            if (markers==0) continue
            if (found!=null || markers!=1) return null
            found=row
        }
        return found
    }
    fun find(page:ViewGroup, attached:LinearLayout?):LinearLayout? {
        if (page.width<=0 || page.height<=0) return null
        var found:LinearLayout?=null
        var budget=160
        var feeds=0
        fun visit(v:ViewGroup,depth:Int,level:Int) {
            if (depth>14 || budget<=0 || v.visibility!=View.VISIBLE || v.alpha<.5f ||
                v.width<page.width*.7f || v.height<page.height*.28f) return
            budget--
            val name=v.kind
            if (name=="MusicHallCellRecyclerView" && level==2) {
                feeds++;found=header(v,attached);return
            }
            if (name.endsWith("RecyclerView") || name.endsWith("ListView")) return
            val pager=when (name) {
                "MainDeskViewPager" -> if (level==0) 1 else return
                "MainDesckChildViewPager", "MainDeskChildViewPager" -> if (level==1) 2 else return
                else -> 0
            }
            for (i in 0 until v.childCount) {
                val child=v.getChildAt(i) as? ViewGroup ?: continue
                if (pager!=0 && abs(child.x-v.scrollX)>v.dp(2)) continue
                visit(child,depth+1,if (pager==0) level else pager)
            }
        }
        visit(page,0,0)
        return found?.takeIf { feeds==1 && budget>0 }
    }
}
