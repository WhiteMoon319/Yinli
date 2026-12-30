package io.github.whitemoon319.yinli

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.method.LinkMovementMethod
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

/** Only the middle child can shrink. Keep both actions visible even in landscape. */
internal class UpdatePanel(
    context: Context, dark: Boolean, title: String, notes: CharSequence,
    download: Boolean, dismiss: () -> Unit, accept: () -> Unit,
) : LinearLayout(context) {
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    init {
        orientation = VERTICAL
        layoutParams = LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        background = rounded(YinliUi.surface(dark), YinliUi.cardRadius)
        setPadding(dp(18), dp(14), dp(18), dp(14))
        addView(TextView(context).apply {
            text = title
            textSize = 19f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(YinliUi.text(dark))
            isAccessibilityHeading = true
        }, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val body = TextView(context).apply {
            textSize = 15f
            setTextColor(YinliUi.text(dark))
            setLinkTextColor(YinliUi.accent(dark))
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(0, 0, dp(6), 0)
            movementMethod = LinkMovementMethod.getInstance()
            text = notes
        }
        addView(ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = false
            addView(body, MATCH_PARENT, WRAP_CONTENT)
        }, LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1f).apply {
            topMargin = dp(12)
            bottomMargin = dp(14)
        })
        fun action(label: String, primary: Boolean, handle: () -> Unit) = Button(context).apply {
            isAllCaps = false
            text = label
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(6), dp(6), dp(6))
            minimumHeight = dp(48)
            val color = if (primary) YinliUi.accent(dark) else YinliUi.page(dark)
            background = RippleDrawable(ColorStateList.valueOf(0x22000000), rounded(color, YinliUi.tileRadius), null)
            setTextColor(if (primary) YinliUi.surface(dark) else YinliUi.text(dark))
            setOnClickListener { handle() }
        }
        addView(LinearLayout(context).apply {
            orientation = HORIZONTAL
            addView(action(if (download) "稍后" else "关闭", false, dismiss), LayoutParams(0, MATCH_PARENT, 1f))
            addView(action(if (download) "下载更新" else "发布页", true, accept),
                LayoutParams(0, WRAP_CONTENT, 1.55f).apply { marginStart = dp(10) })
        }, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
}
