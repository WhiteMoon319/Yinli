package io.github.whitemoon319.yinli

import android.app.Activity
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.WindowInsetsController
import kotlin.math.min

/** Let the page paint behind Android's gesture indicator, keeping real controls above it. */
@Suppress("DEPRECATION")
internal class GestureNavigation(private val activity:Activity) : ViewTreeObserver.OnGlobalLayoutListener {
    private val window=activity.window
    private val root=window.decorView
    private val originalColor=window.navigationBarColor
    private val originalDivider=window.navigationBarDividerColor
    private val originalContrast=window.isNavigationBarContrastEnforced
    private val layoutFlag=View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    private var addedFlag=false
    private var changed=false
    private var originalAppearance=0
    private val light=WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
    private var bar:View?=null
    private var savedMargin=0
    private var appliedMargin=0
    private var reported=-1
    fun start() {
        root.viewTreeObserver.addOnGlobalLayoutListener(this)
        onGlobalLayout()
    }
    override fun onGlobalLayout() {
        runCatching { update() }.onFailure { GlassLog.w("gesture bar $it");close() }
    }
    private fun update() {
        val insets=root.rootWindowInsets ?: return
        val nav=insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
        val keys=insets.getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement())
        // Three-button navigation and side navigation stay entirely host-managed.
        if (nav.bottom !in 1..root.dp(36) || keys.bottom>0 || nav.left>0 || nav.right>0 || activity.isInMultiWindowMode) {
            reset();return
        }
        if (!changed) {
            originalAppearance=window.insetsController?.systemBarsAppearance ?: 0
            addedFlag=root.systemUiVisibility and layoutFlag == 0
            changed=true
        }
        if (window.isNavigationBarContrastEnforced) window.isNavigationBarContrastEnforced=false
        if (window.navigationBarColor!=Color.TRANSPARENT) window.navigationBarColor=Color.TRANSPARENT
        if (window.navigationBarDividerColor!=Color.TRANSPARENT) window.navigationBarDividerColor=Color.TRANSPARENT
        val desktop=activity.javaClass.name.endsWith(".AppStarterActivity")
        if (desktop && root.systemUiVisibility and layoutFlag==0) root.systemUiVisibility=root.systemUiVisibility or layoutFlag
        val ctl=window.insetsController
        val mode=if (desktop && !root.dark()) light else 0
        if (ctl!=null && ctl.systemBarsAppearance and light != mode) ctl.setSystemBarsAppearance(mode,light)
        if (!desktop) return
        val host=root.nodes(8).firstOrNull { it.javaClass.simpleName == "TouchEventAwareFrameLayout" && it.isShown } ?: return
        val clip=host.nodes(8).firstOrNull { it.javaClass.simpleName == "ClipBottomConstraintLayout" } ?: return
        var up:View=clip
        while (up.parent !== host) { up = up.parent as? View ?: return }
        val frame=up
        if (frame.parent!==host) return
        if (frame!==bar) {
            restoreBar()
            bar=frame
            savedMargin=(frame.layoutParams as? ViewGroup.MarginLayoutParams)?.bottomMargin ?: 0
            appliedMargin=savedMargin
        }
        val guard=overlap(host)
        val lp=frame.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (lp.bottomMargin!=appliedMargin) savedMargin=lp.bottomMargin
        appliedMargin=savedMargin+guard
        if (lp.bottomMargin!=appliedMargin) { lp.bottomMargin=appliedMargin;frame.layoutParams=lp }
        if (guard!=reported) {
            reported=guard
            GlassLog.i("gesture bar ${nav.bottom}px · inset ${guard}px · page ${host.height}/${root.height}")
        }
    }
    private fun restoreBar() {
        val v=bar ?: return
        bar=null
        val lp=v.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        if (lp.bottomMargin==appliedMargin && lp.bottomMargin!=savedMargin) { lp.bottomMargin=savedMargin;v.layoutParams=lp }
    }
    private fun reset() {
        if (!changed) return
        changed=false;restoreBar()
        if (addedFlag) root.systemUiVisibility=root.systemUiVisibility and layoutFlag.inv()
        window.navigationBarColor=originalColor
        window.navigationBarDividerColor=originalDivider
        window.isNavigationBarContrastEnforced=originalContrast
        window.insetsController?.setSystemBarsAppearance(originalAppearance and light,light)
    }
    fun close() {
        val tree=root.viewTreeObserver
        if (tree.isAlive) tree.removeOnGlobalLayoutListener(this)
        reset()
    }
    companion object {
        fun overlap(host:View):Int {
            if (!Yinli.enabled("edge") || Yinli.enabled("immersive") || host.height<=0) return 0
            val wi=host.rootWindowInsets ?: return 0
            val bottom=wi.getInsets(WindowInsets.Type.navigationBars()).bottom
            if (bottom !in 1..host.dp(36) || wi.getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement()).bottom>0) return 0
            // Subtract any space the platform already set aside. The desktop starts at y=0.
            return (bottom - (host.rootView.height-host.height)).coerceIn(0,min(bottom,host.height))
        }
    }
}
