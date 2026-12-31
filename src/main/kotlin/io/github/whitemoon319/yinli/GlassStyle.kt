package io.github.whitemoon319.yinli

internal enum class GlassStyle(val id: String, val title: String) {
    LIQUID("liquid", "Liquid Glass"),
    HYPER_OS("hyperos4", "HyperOS 4");

    companion object {
        val choices = entries.associate { it.id to it.title }
        fun from(id: String) = entries.firstOrNull { it.id == id } ?: LIQUID
    }
}

internal class LiquidOptics(blur: Int, lens: Int, opacity: Int) {
    val blurDp = blur.coerceIn(0, 20)
    val lensDp = lens.coerceIn(0, 36)
    val alpha = opacity.coerceIn(20, 98) / 100f
    val indicatorLensDp = lensDp * (14f / 24f)
}
