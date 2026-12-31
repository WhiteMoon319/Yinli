package io.github.whitemoon319.yinli

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/** Unwraps the Activity behind a ContextThemeWrapper without risking a wrapper cycle. */
internal fun activityOf(context: Context?): Activity? {
    var current = context
    var guard = 0
    while (current != null && guard++ < 8) {
        if (current is Activity) return current
        current = (current as? ContextWrapper)?.baseContext
    }
    return null
}
