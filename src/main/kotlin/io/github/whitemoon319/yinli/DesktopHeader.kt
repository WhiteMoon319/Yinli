package io.github.whitemoon319.yinli

import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets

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

/** A full-width scroll surface without the queue's outline, corner mask or album tint. */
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
    private val watch = android.view.ViewTreeObserver.OnPreDrawListener {
        // The host translates the whole row, but clips at its old status spacer. The
        // final few pixels would otherwise stay drawn below the system clock.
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
            hide((header.parent as? View)?.child("fzy"),false)
            hide(header.child("jmp"),false)
            val spacer=header.child("b7b")
            val top=header.rootWindowInsets?.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout())?.top ?: 0
            statusBottom=top
            if (spacer!=null && spacer.height>0 && top-spacer.height in 1..header.dp(14)) size(spacer,top)
        }
        val search=header.child("g0f") ?: return
        if (!search.isClickable || search.child("c0v")==null) return
        if (field!==search) {
            restoreSearch()
            field=search;oldBackground=search.background;oldDescription=search.contentDescription
            skin=SearchField(search,quiet)
        }
        if (search.background!==skin) search.background=skin
        val plate=search.child("g0g")
        if (plate!=null) hide(plate,false)
        if (quiet) {
            // No overlay view, no competing click handler and no rotating keyword.
            hide(search.child("c0v"),false)
            for (key in listOf("jje","jjd","jkr")) search.child(key)?.takeIf { it !is android.view.ViewStub }?.let { hide(it,false) }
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
        val list=lastList?.takeIf { it.isAttachedToWindow && it.getGlobalVisibleRect(rect) } ?: (source?.nodes(10)
            ?.firstOrNull { it.kind=="MusicHallCellRecyclerView" && it.getGlobalVisibleRect(rect) } as? ViewGroup)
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
