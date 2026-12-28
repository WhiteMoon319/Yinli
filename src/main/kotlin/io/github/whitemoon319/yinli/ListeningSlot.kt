package io.github.whitemoon319.yinli

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.abs

/** Identify one recommendation page. Both pagers keep offscreen pages alive. */
internal object ListeningSlot {
    class Slot(val desktop:ViewGroup,private val category:ViewGroup,private val recommendation:ViewGroup,
               val feed:ViewGroup,val frame:FrameLayout,val header:LinearLayout) {
        private val tab=desktop.scrollX
        private val page=category.scrollX
        // ViewPager can move a child by either scrolling or translating it. Ownership
        // follows the confirmed child, while actions still require a settled page.
        private val offset get()=recommendation.x-category.scrollX
        fun offscreen()=recommendation.visibility!=View.VISIBLE || offset>=category.width || offset<=-recommendation.width
        fun shifted()=abs(offset)>category.dp(2) || recommendation.visibility!=View.VISIBLE
        fun moved()=desktop.scrollX!=tab || category.scrollX!=page || shifted()
        fun sameCategory()=desktop.scrollX==tab && recommendation.parent===category &&
            category.isInside(desktop) && frame.isInside(recommendation) && header.parent===feed

        // A GONE view with a legacy Animation can still be drawn by ViewGroup.dispatchDraw.
        fun safeParent()=feed.parent===frame && feed.animation==null && !frame.measureAllChildren &&
            frame.layoutTransition==null && frame.layoutAnimation==null

        /** Only inspect the immediate frame. QQ keeps a replacement layout and a ViewStub here. */
        fun covered(panel:View):Boolean {
            for (i in 0 until frame.childCount) {
                val sibling=frame.getChildAt(i)
                if (sibling===feed || sibling===panel) continue
                if (sibling.visibility!=View.VISIBLE && sibling.animation==null) continue
                val lp=sibling.layoutParams
                if ((lp.width==ViewGroup.LayoutParams.MATCH_PARENT && lp.height==ViewGroup.LayoutParams.MATCH_PARENT) ||
                    (sibling.width>=frame.width*.8f && sibling.height>=frame.height*.65f)) return true
            }
            return false
        }
        // QQ owns its RecyclerView implementation and class loader. Never bundle a copy in the module.
        fun pending()=runCatching { feed.javaClass.getMethod("hasPendingAdapterUpdates").invoke(feed)==true }.getOrDefault(false)
    }

    fun page(nav:ViewGroup):ViewGroup? {
        val clip=nav.parent as? ViewGroup ?: return null
        if (clip.kind!="ClipBottomConstraintLayout") return null
        val frame=clip.parent as? FrameLayout ?: return null
        val root=frame.parent as? FrameLayout ?: return null
        var result:ViewGroup?=null
        for (i in 0 until root.childCount) {
            val child=root.getChildAt(i) as? ViewGroup ?: continue
            if (child.kind!="StackLayout" || child.visibility!=View.VISIBLE) continue
            if (result!=null) return null
            result=child
        }
        return result
    }

    private fun header(feed:ViewGroup):LinearLayout? {
        var match:LinearLayout?=null
        for (i in 1 until feed.childCount) {
            val row=feed.getChildAt(i) as? LinearLayout ?: continue
            if (feed.getChildAt(i-1).kind!="RefreshHeaderLayout" || row.visibility!=View.VISIBLE ||
                row.orientation!=LinearLayout.VERTICAL || row.layoutParams?.height!=ViewGroup.LayoutParams.WRAP_CONTENT ||
                row.width<feed.width*.7f) continue
            var count=0
            for (n in 0 until row.childCount) {
                val box=row.getChildAt(n) as? LinearLayout ?: continue
                for (j in 0 until box.childCount) if (box.getChildAt(j).kind=="MusicHallPersonalMultiPlatBar") count++
            }
            if (count==0) continue
            if (count!=1 || match!=null || row.height>0 || feed.getChildAt(i-1).height>0 ||
                row.top<0 || row.top>feed.height*.45f) return null
            match=row
        }
        return match
    }

    /** Only our own feed can be GONE. Never claim a list hidden by QQ, even at startup. */
    fun find(page:ViewGroup,owned:ViewGroup?):Slot? {
        if (page.width<=0 || page.height<=0) return null
        var budget=160
        var feeds=0
        var result:Slot?=null
        fun visit(v:ViewGroup,depth:Int,desktop:ViewGroup?,category:ViewGroup?,recommendation:ViewGroup?) {
            if (depth>14 || budget<=0 || v is HomePanel || (v!==owned && v.visibility!=View.VISIBLE) ||
                v.alpha<.5f || v.width<page.width*.7f || v.height<page.height*.28f) return
            budget--
            val name=v.kind
            if (name=="MusicHallCellRecyclerView" && category!=null && desktop!=null && recommendation!=null) {
                feeds++
                val frame=v.parent as? FrameLayout ?: return
                // A FrameLayout with measureAllChildren would keep measuring a hidden feed.
                if (frame.javaClass!=FrameLayout::class.java ||
                    v.layoutParams !is FrameLayout.LayoutParams || v.left!=0 || v.top!=0 ||
                    v!==owned && (v.width!=frame.width || v.height!=frame.height ||
                    v.canScrollVertically(-1))) return
                val row=header(v) ?: return
                result=Slot(desktop,category,recommendation,v,frame,row).takeIf { it.safeParent() }
                return
            }
            if (name.endsWith("RecyclerView") || name.endsWith("ListView")) return
            val main=name=="MainDeskViewPager"
            val childPager=name=="MainDesckChildViewPager" || name=="MainDeskChildViewPager"
            if (main && desktop!=null || childPager && (desktop==null || category!=null)) return
            for (i in 0 until v.childCount) {
                val child=v.getChildAt(i) as? ViewGroup ?: continue
                if ((main || childPager) && abs(child.x-v.scrollX)>v.dp(2)) continue
                visit(child,depth+1,if (main) v else desktop,if (childPager) v else category,if (childPager) child else recommendation)
            }
        }
        visit(page,0,null,null,null)
        return result?.takeIf { feeds==1 && budget>0 }
    }
}
