package io.github.whitemoon319.yinli

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

/** Own just the recognized content child. QQ keeps the window, dialogs and lifecycle.
 * INVISIBLE preserves layout for compatibility actions but the renderer skips the subtree. */
internal class HostShell(private val activity: Activity, private val original: View, private val panel: View,
                         private val detach: () -> Unit, private val back: () -> Unit) : ViewTreeObserver.OnPreDrawListener {
    private val parent=activity.findViewById<ViewGroup>(android.R.id.content)
    private val visibility=original.visibility
    private val access=original.importantForAccessibility
    private val callback=OnBackInvokedCallback { back() }
    private var attached=false
    fun show() {
        check(original.parent===parent && visibility==View.VISIBLE && panel.parent==null)
        try {
            parent.addView(panel,ViewGroup.LayoutParams(-1,-1))
            attached=true
            original.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            original.visibility=View.INVISIBLE
            parent.viewTreeObserver.addOnPreDrawListener(this)
            runCatching {
                activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_OVERLAY,callback)
            }
        } catch (failure: Throwable) { close(); throw failure }
    }
    override fun onPreDraw():Boolean {
        if (attached) {
            if (original.parent!==parent || panel.parent!==parent) parent.post { if (attached) detach() }
            else if (original.visibility==View.VISIBLE) original.visibility=View.INVISIBLE
        }
        return true
    }
    fun close() {
        if (!attached) return
        attached=false
        runCatching { activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback) }
        if (parent.viewTreeObserver.isAlive) parent.viewTreeObserver.removeOnPreDrawListener(this)
        if (original.visibility==View.INVISIBLE) original.visibility=visibility
        if (original.importantForAccessibility==View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS)
            original.importantForAccessibility=access
        if (panel.parent===parent) parent.removeView(panel)
    }
}

/** Snapshot only a verified regular player, before detaching it from the draw pass. */
internal class NativePlayer(val root:View,val controls:PlayerControls) {
    val seek=root.playerSeekBar()
    private val more=root.playerMoreButton()
    private val favorite=root.playerFavoriteButton()
    val collapse=root.playerCollapseButton()
    fun button(name:String)=when(name) {
        "收藏" -> favorite
        "更多" -> more
        else -> controls.named(name)
    }
    fun available(v:View):Boolean {
        if (!v.isAttachedToWindow || !v.isEnabled || !root.isAttachedToWindow) return false
        var current=v
        while (current!==root) {
            if (current.visibility!=View.VISIBLE) return false
            current=current.parent as? View ?: return false
        }
        return true
    }
}
