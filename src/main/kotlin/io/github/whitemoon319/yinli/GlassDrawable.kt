package io.github.whitemoon319.yinli

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import kotlin.math.roundToInt

/** Shared translucent glass fill + hairline edge for player cards and source chips. */
internal fun glassDrawable(density: Float, radiusDp: Int, fill: Int, edge: Int): GradientDrawable =
    GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(fill, alpha(fill, (Color.alpha(fill) * .55f).toInt())),
    ).apply {
        cornerRadius = radiusDp * density
        setStroke(maxOf(1, density.roundToInt() / 2), edge)
    }
