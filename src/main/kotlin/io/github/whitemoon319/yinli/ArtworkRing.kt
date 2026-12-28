package io.github.whitemoon319.yinli

import android.view.View

/** Holds a single verified progress view. Restore only values still owned by this instance. */
internal class ArtworkRing private constructor(val view: View, targets:Targets) {
    companion object {
        fun typeName():String? = Yinli.targets()?.ringClass
        fun bind(root:View):ArtworkRing? {
            val targets=Yinli.targets()?.takeIf { it.completeRing() && !it.scanIncomplete } ?: return null
            val view=root.visibleNodes().singleOrNull { it.javaClass.name==targets.ringClass } ?: return null
            if (view.width<=0) return null
            return ArtworkRing(view,targets)
        }
    }
    private fun field(name:String?, type:Class<*>) = view.javaClass.getDeclaredField(requireNotNull(name)).apply {
        check(this.type==type && !java.lang.reflect.Modifier.isStatic(modifiers))
        isAccessible=true
    }
    private val radius = field(targets.ringRadiusField,java.lang.Float.TYPE)
    private val thickness = field(targets.ringWidthField,Integer.TYPE)
    private val setter = view.javaClass.getDeclaredMethod(requireNotNull(targets.ringCornerMethod),
        java.lang.Float.TYPE,Integer.TYPE).apply {
        check(returnType==Void.TYPE && !java.lang.reflect.Modifier.isStatic(modifiers))
    }
    private var original = radius.getFloat(view)
    private var applied = Float.NaN
    private val paint = field(targets.ringPaintField,android.graphics.Paint::class.java).get(view) as? android.graphics.Paint
    private var savedColor = paint?.color
    private var painted: Int? = null
    private fun updateColor(value: Int?) {
        val brush = paint ?: return
        if (brush.color != painted) savedColor = brush.color
        val color = value ?: savedColor ?: return
        if (brush.color != color) { brush.color = color; view.invalidate() }
        painted = value
    }
    fun ensure(value: Float, color:Int?) {
        val current = radius.getFloat(view)
        if (current != applied) original = current
        if (current != value) setter.invoke(view, value, thickness.getInt(view))
        applied = value
        updateColor(color)
    }
    fun restore() {
        updateColor(null)
        if (radius.getFloat(view) == applied) setter.invoke(view, original, thickness.getInt(view))
    }
}
