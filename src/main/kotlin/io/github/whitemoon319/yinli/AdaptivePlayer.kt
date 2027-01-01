package io.github.whitemoon319.yinli

/** Window dimensions are measured in dp after horizontal system insets. */
internal object AdaptivePlayer {
    private const val PREFIX = "com.tencent.qqmusic.business.playernew.view."
    fun largeHost(name: String?) = name == PREFIX + "PadNewPlayerActivity" ||
        name == PREFIX + "FoldScreenNewPlayerActivity"
    fun nativeHost(name: String) = name == PREFIX + "NewPlayerActivity" || largeHost(name)

    fun dualPane(usable: Float, landscape: Boolean) = usable >= 720f || (landscape && usable >= 300f)

    // Native controls and the glass use the same measured inset. Never squeeze a full-width
    // native row below 90% to meet the preferred width. Some hosts already center a narrow row.
    fun inset(width: Int, nativeWidth: Int, density: Float, margin: Float): Int {
        if (width < 840 * density || nativeWidth <= 0) return 0
        val available = width - 2 * margin
        val desired = minOf(960 * density, nativeWidth + 6 * density)
        val panel = maxOf(desired, nativeWidth * .90f + 6 * density)
        return ((available - panel) / 2f).toInt().coerceAtLeast(0)
    }
}
