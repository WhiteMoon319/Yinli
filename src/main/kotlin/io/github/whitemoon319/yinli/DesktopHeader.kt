package io.github.whitemoon319.yinli

import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.widget.ImageView

/** The search field keeps QQ Music's own input target. Only its background is replaced. */
private class SearchField(private val view: View, private val placeholder: Boolean) : Drawable() {
    private val dark = view.dark()
    private val density = view.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (dark) 0x18ffffff else 0x0e000000 }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = if (dark) 0x20ffffff else 0x12000000
        strokeWidth = (density * .5f).coerceAtLeast(1f)
    }
    private val icon = Paint(stroke).apply {
        color = if (dark) 0xc8ffffff.toInt() else 0x980e1116.toInt()
        strokeWidth = density * 1.65f
        strokeCap = Paint.Cap.ROUND
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 14f * density
        color = if (dark) 0xa6ffffff.toInt() else 0x960e1116.toInt()
        typeface = Typeface.create(Typeface.DEFAULT,450,false)
    }
    private val textY = -(label.descent()+label.ascent())*.5f
    private val textWidth = label.measureText("搜索音乐")
    private val box = RectF()
    private var visibility = 255
    fun reveal(amount:Int) {
        if (visibility==amount) return
        visibility=amount
        invalidateSelf()
    }
    override fun draw(c: Canvas) {
        if (visibility==0) return
        if (visibility==255) { render(c);return }
        val save=c.saveLayerAlpha(0f,0f,bounds.right.toFloat(),bounds.bottom.toFloat(),visibility)
        render(c)
        c.restoreToCount(save)
    }
    private fun render(c:Canvas) {
        box.set(bounds)
        box.inset(stroke.strokeWidth*.5f,stroke.strokeWidth*.5f)
        val center = box.centerY()
        val r = box.height()*.5f
        c.drawRoundRect(box,r,r,fill)
        c.drawRoundRect(box,r,r,stroke)
        if (!placeholder || box.width()<density*36f) return
        val x = box.left + 18f*density
        val y = center - density
        c.drawCircle(x,y,5.85f*density,icon)
        c.drawLine(x+4.4f*density,y+4.4f*density,x+8.5f*density,y+8.5f*density,icon)
        if (box.width()>textWidth+48f*density) c.drawText("搜索音乐",box.left+36f*density,center+textY,label)
    }
    override fun setAlpha(value: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Android") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/**
 * Full-width scroll surface for the home header. Everything is discovered from
 * the header's own hierarchy, never from obfuscated resource ids:
 *  - the search field is the clickable ancestor of the *SearchInputAnimationView;
 *  - full-width ImageViews along the path to the header are its bitmap backgrounds;
 *  - a plain full-width View at the top is the status-bar spacer.
 */
internal class DesktopHeader(private val header: View, private val glass: Boolean, private val quiet: Boolean) {
    private val original = header.background
    private val surface = if (glass) Frost(header,0f,headerMode=true) else null
    private var field: View? = null
    private var oldBackground: Drawable? = null
    private var oldDescription: CharSequence? = null
    private var skin: SearchField? = null
    private val rect = Rect()
    private var lastList: ViewGroup? = null
    private var frame: View? = null
    private val location = IntArray(2)
    private var statusBottom=0
    private val watch = ViewTreeObserver.OnPreDrawListener {
        val search=field
        if (glass && search!=null && statusBottom>0 && search.height>0) {
            search.getLocationInWindow(location)
            val visible=(location[1]+search.height-statusBottom).toFloat()/search.height
            skin?.reveal(((visible-.15f)*300).toInt().coerceIn(0,255))
        }
        true
    }
    private val tree=header.viewTreeObserver
    init { if (glass) tree.addOnPreDrawListener(watch) }

    private fun allNodes(v: View): Sequence<View> = sequence {
        yield(v)
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            val c = v.getChildAt(i) ?: continue
            yieldAll(allNodes(c))
        }
    }

    /** Find the clickable search pill around *SearchInputAnimationView. */
    private fun findSearchField(): View? {
        val anim = allNodes(header).firstOrNull {
            it.javaClass.simpleName.contains("SearchInputAnimationView")
        } ?: return null
        var cur: View? = anim
        while (cur != null && cur !== header) {
            val parent = cur.parent as? View ?: break
            if (parent.isClickable && parent.width >= header.width * 0.30f && parent.height >= header.dp(30)) {
                return parent
            }
            cur = parent
        }
        return null
    }

    private fun hideBitmapBackgrounds(search: View, hide:(View?, Boolean)->Unit) {
        // Full-width artwork sibling of the header itself.
        val outer = header.parent as? ViewGroup
        if (outer != null) {
            for (i in 0 until outer.childCount) {
                val c = outer.getChildAt(i) ?: continue
                if (c === header) continue
                if (c is ImageView && c.isShown && c.width >= header.width * 0.80f && c.height >= header.height * 0.50f) {
                    hide(c, false)
                }
            }
        }
        // Background ImageViews between the search field and the header.
        var cur: View = search
        while (cur !== header) {
            val parent = cur.parent as? ViewGroup ?: break
            for (i in 0 until parent.childCount) {
                val c = parent.getChildAt(i) ?: continue
                if (c === cur) continue
                if (c is ImageView && c.isShown && c.width >= parent.width * 0.72f && c.height >= parent.height * 0.45f) {
                    hide(c, false)
                }
            }
            cur = parent
        }
    }

    private fun restoreSearch() {
        field?.let { old ->
            if (old.background===skin) old.background=oldBackground
            if (quiet && old.contentDescription=="搜索音乐") old.contentDescription=oldDescription
        }
        field=null;skin=null
    }

    fun apply(hide:(View?, Boolean)->Unit, size:(View, Int)->Unit) {
        if (surface!=null) {
            if (header.background!==surface) header.background=surface
            val searchForPath = findSearchField()
            if (searchForPath != null) hideBitmapBackgrounds(searchForPath, hide)
            // Status-bar spacer: a plain full-width child at the very top.
            val hg = header as? ViewGroup
            val spacer = if (hg != null) (0 until hg.childCount).asSequence().mapNotNull { hg.getChildAt(it) }
                .firstOrNull {
                    it.javaClass.name == "android.view.View" && it.isShown &&
                    it.width >= header.width * 0.80f && it.height in 1..(header.height * 0.50f).toInt()
                } else null
            val top=header.rootWindowInsets?.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout())?.top ?: 0
            statusBottom=top
            if (spacer!=null && spacer.height>0 && top-spacer.height in 1..header.dp(14)) size(spacer,top)
        }
        val search=findSearchField() ?: return
        if (!search.isClickable) return
        if (field!==search) {
            restoreSearch()
            field=search;oldBackground=search.background;oldDescription=search.contentDescription
            skin=SearchField(search,quiet)
        }
        if (search.background!==skin) search.background=skin
        // Hide the plate sibling inside the search pill.
        for (n in allNodes(search)) {
            if (n === search) continue
            if (n.javaClass.name == "android.view.View" && !n.isClickable &&
                n.width >= search.width * 0.70f && n.height >= search.height * 0.50f) {
                hide(n, false)
            }
        }
        if (quiet) {
            // No overlay view, no competing click handler and no rotating keyword.
            for (n in allNodes(search)) {
                if (n === search || !n.isShown) continue
                val k = n.javaClass.simpleName
                if (k.contains("SearchInputAnimationView") || k.contains("PAGImageView") || k == "ImageView") {
                    hide(n, false)
                }
            }
            if (search.contentDescription!="搜索音乐") search.contentDescription="搜索音乐"
        }
        if (glass && search.height in 1 until header.dp(36)) size(search, header.dp(36))
    }

    fun sync() {
        val background=surface ?: return
        if (!header.getGlobalVisibleRect(rect)) return
        val wrapper=(header.parent as? View)?.parent as? View ?: return
        val parent=wrapper.parent as? ViewGroup ?: return
        val source=frame?.takeIf { it.parent===parent && it.isShown } ?: (0 until parent.childCount)
            .map { parent.getChildAt(it) }.firstOrNull { it!==wrapper && it.height>header.height && it.isShown && it is ViewGroup }
        frame=source
        val list=lastList?.takeIf { it.isAttachedToWindow && it.isShown && it.getGlobalVisibleRect(rect) } ?: (source?.nodes(12)
            ?.firstOrNull { (it is HomePanel || it.kind=="MusicHallCellRecyclerView") && it.getGlobalVisibleRect(rect) } as? ViewGroup)
        lastList=list
        val scrolled=list?.canScrollVertically(-1)==true
        background.update(source,scrolled)
    }

    fun close() {
        if (glass && tree.isAlive) tree.removeOnPreDrawListener(watch)
        restoreSearch()
        if (surface!=null && header.background===surface) header.background=original
        lastList=null;frame=null
    }
}
