package io.github.whitemoon319.yinli

import android.view.WindowInsets
import android.view.WindowInsetsController

/** Temporary landscape policy for the window that actually hosts PlayerPanel. */
internal class PlayerBars {
    private val status=WindowInsets.Type.statusBars()
    private val navigation=WindowInsets.Type.navigationBars()
    private val swipe=WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    private var owner:WindowInsetsController?=null
    private var restore=0
    private var behavior=0

    fun update(controller:WindowInsetsController?,insets:WindowInsets?,landscape:Boolean,keepNavHidden:Boolean,refocus:Boolean) {
        if (!landscape || controller!==owner) close()
        if (!landscape || controller==null || insets==null) return
        if (owner==null) {
            behavior=controller.systemBarsBehavior
            restore=if (insets.isVisible(status)) status else 0
            if (!keepNavHidden && insets.isVisible(navigation)) restore=restore or navigation
            owner=controller
        } else if (!refocus) return // A swipe is allowed to show the bars temporarily.
        controller.systemBarsBehavior=swipe
        controller.hide(status or navigation)
    }

    fun close() {
        val controller=owner ?: return
        owner=null
        if (controller.systemBarsBehavior==swipe) controller.systemBarsBehavior=behavior
        if (restore!=0) controller.show(restore)
        restore=0
    }
}
