package io.github.whitemoon319.yinli.glass

/**
 * Concentric inner radius for the mini-player cover/ring inside the glass pane.
 *
 * Pane geometry, fitted scale and the configured corner all affect the radius;
 * callers must recompute when any of them changes.
 */
internal fun concentricCornerRadius(
    widthPx: Float,
    heightPx: Float,
    cornerPx: Float,
    playerHeightPx: Float,
    scale: Float,
): Float {
    if (!widthPx.isFinite() || !heightPx.isFinite() || !cornerPx.isFinite() ||
        !playerHeightPx.isFinite() || !scale.isFinite() ||
        widthPx <= 0f || heightPx <= 0f || cornerPx <= 0f ||
        playerHeightPx <= 0f || scale <= 0f
    ) return 0f
    val inset = (playerHeightPx / scale - heightPx) / 2f
    val maxRadius = minOf(widthPx / 2f, heightPx / 2f, cornerPx / scale)
    return (cornerPx / scale - inset).coerceIn(0f, maxRadius)
}
