package io.github.whitemoon319.yinli

import android.graphics.drawable.GradientDrawable

/** One visual source-chip definition for Yinli's player panel and QQ's native player page. */
internal object SourceChipStyle {
    const val TEXT_SIZE = 12
    const val TEXT_ALPHA = 220
    const val RADIUS_DP = 99
    const val MAX_WIDTH_DP = 150
    const val PAD_H_DP = 9
    const val PAD_V_DP = 3
    const val GAP_DP = 8
    const val FILL = 0x2effffff
    const val EDGE = 0x46ffffff
    const val FALLBACK_LABEL = "换源"
    const val FALLBACK_DESCRIPTION = "更换音源"

    fun label(sourceName: String): String = sourceName.trim().ifBlank { FALLBACK_LABEL }

    fun description(sourceName: String): String {
        val source = sourceName.trim()
        return if (source.isNotBlank()) "当前音源：$source，点按更换音源" else FALLBACK_DESCRIPTION
    }

    fun background(density: Float): GradientDrawable = glassDrawable(density, RADIUS_DP, FILL, EDGE)
}
