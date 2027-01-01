package io.github.whitemoon319.yinli.glass

import io.github.whitemoon319.yinli.GlassStyle
import io.github.whitemoon319.yinli.glassStyle
import io.github.whitemoon319.yinli.HomePanel
import io.github.whitemoon319.yinli.Yinli
import io.github.whitemoon319.yinli.enabled
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterials
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

internal data class HomeLayer(val source:HomePanel.Glass,val dx:Int,val dy:Int)
internal data class GlassTab(val key: Int, val title: String)
internal data class Bars(val nav: Boolean, val player: Boolean, val expandedPx: Int = 0, val hostDark:Boolean? = null, val extraInsetPx:Int = 0)

/** 玻璃层、原生播放控件及触摸判定共用同一份尺寸。 */
internal object BarSize {
    val navHeight = 58.dp
    val navInset = 4.dp
    private val itemWidth get() = Yinli.config.optInt("width",76).coerceIn(54,104).dp
    // Modifier.width is capped by the screen constraints after the two outer margins.
    fun navWidth(count: Int) = itemWidth * count + navInset * 2
    val playerHeight = 64.dp
    val playerCorner get() = Yinli.config.optInt("corner",25).coerceIn(12,32).dp
    val side get() = Yinli.config.optInt("side",18).coerceIn(8,36).dp
    val bottom get() = Yinli.config.optInt("bottom",8).coerceIn(0,20).dp
    val gap = 7.dp
    val sampleHeight get() = playerHeight + gap + navHeight + bottom + 30.dp
    fun playerBottom(nav: Boolean) = if (nav) bottom + navHeight + gap else bottom
}

@Composable
internal fun GlassBarScreen(
    tabs: List<GlassTab>, selectedKey: Int, bars: Bars, capture: State<android.graphics.Bitmap?>,
    home: HomeLayer?, accent: Int?, onSelect: (Int) -> Unit, onBarBounds: (Rect) -> Unit,
) {
    // A live home display list replaces the quarter-size bitmap. Keep the opaque fallback
    // for windows without either source, including the interval during a page swap.
    val available = remember(capture) { derivedStateOf { capture.value != null } }
    val effects = remember { isRuntimeShaderSupported() } && (home != null || available.value)
    val dark = bars.hostDark ?: isSystemInDarkTheme()
    MiuixTheme(colors = remember(dark) { if (dark) darkColorScheme() else lightColorScheme() }) {
        if (!bars.nav && !bars.player) return@MiuixTheme
        val backdrop = rememberLayerBackdrop()
        val options = Yinli.style
        val paint = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG) }
        val dst = remember { android.graphics.Rect() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // Only this layer reads the changing bitmap. The original controls are siblings above us.
            if (effects) Box(Modifier.matchParentSize().alpha(0f).layerBackdrop(backdrop).drawBehind {
                if (home != null) {
                    // Include a fully opaque page color even beyond the viewport. Transparent
                    // texels would let the lower edge of the page shine through the MiniBar.
                    drawRect(Color(home.source.paper))
                    drawIntoCanvas {
                        val canvas = it.nativeCanvas
                        val node = home.source.node
                        if (canvas.isHardwareAccelerated && node.hasDisplayList()) {
                            val save = canvas.save(); canvas.translate(home.dx.toFloat(), home.dy.toFloat())
                            canvas.drawRenderNode(node); canvas.restoreToCount(save)
                        }
                    }
                    return@drawBehind
                }
                val bmp = capture.value ?: return@drawBehind
                dst.set(0, 0, size.width.toInt(), size.height.toInt())
                drawIntoCanvas { it.nativeCanvas.drawBitmap(bmp, null, dst, paint) }
            })
            val player = if (bars.player && options.enabled("playerGlass")) {
                val extra = with(LocalDensity.current) { bars.expandedPx.toDp() }
                val inset = BarSize.side + with(LocalDensity.current) { bars.extraInsetPx.toDp() }
                Modifier.padding(start = inset, end = inset, bottom = BarSize.playerBottom(bars.nav))
                    .fillMaxWidth().height(BarSize.playerHeight + extra)
            } else null
            val nav = if (bars.nav && options.enabled("glass") && tabs.isNotEmpty()) {
                Modifier.padding(start = BarSize.side, end = BarSize.side, bottom = BarSize.bottom)
                    .width(BarSize.navWidth(tabs.size))
                    .onGloballyPositioned { onBarBounds(it.boundsInRoot()) }
            } else null
            val selected = tabs.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
            val select: (Int) -> Unit = { index -> tabs.getOrNull(index)?.let { onSelect(it.key) } }
            if (options.glassStyle() == GlassStyle.LIQUID) {
                LiquidBars(backdrop, effects, dark, accent, player, bars.expandedPx > 0, nav, tabs, selected, select)
            } else {
                if (player != null) PlayerGlass(backdrop, effects, dark, player)
                if (nav != null) key(tabs) { HyperNavigation(nav, tabs, selected, select, backdrop, effects, dark, accent) }
            }
        }
    }
}

/** 仅提供播放器底板，封面、歌词、进度与按钮仍由 QQ 音乐绘制和响应。 */
@Composable
private fun PlayerGlass(backdrop: Backdrop, enabled: Boolean, dark: Boolean, modifier: Modifier) {
    val shape = remember(BarSize.playerCorner) { GlassShape(cornerRadius = BarSize.playerCorner) }
    val style = remember(dark) { GlassDefaults.style(dark) }
    val material = remember(dark) { GlassMaterials.puredThinGlass(dark) }
    val stroke = remember(dark) { GlassEdgeStrokes.forTheme(dark) }
    Box(modifier.glassPanel(
        backdrop = if (enabled) backdrop else null,
        shape = shape,
        style = style,
        material = material,
        stroke = stroke,
        shadow = GlassShadows.Float,
        shading = false,
        fallback = Modifier.background(MiuixTheme.colorScheme.surfaceContainer, shape),
    ))
}

@Composable
private fun HyperNavigation(
    modifier: Modifier, tabs: List<GlassTab>, selected: Int, select: (Int) -> Unit,
    backdrop: Backdrop, effects: Boolean, dark: Boolean, accent: Int?,
) {
    val accentColor = accent?.let {
        lerp(Color(it), if (dark) Color.White else Color.Black, if (dark) 0.32f else 0.44f)
    }
    val selectedColor = accentColor ?: if (MiuixTheme.isDynamicColor) {
        MiuixTheme.colorScheme.primary
    } else {
        MiuixTheme.colorScheme.onBackground
    }
    val indicatorColor = accentColor?.copy(alpha = if (dark) 0.18f else 0.12f)
        ?: GlassNavigationBarDefaults.indicatorColor()
    val indicatorPressedColor = accentColor?.copy(alpha = if (dark) 0.30f else 0.20f)
        ?: GlassNavigationBarDefaults.indicatorPressedColor()
    val items = remember(tabs) {
        tabs.map { GlassNavigationItem(icon = it.icon(), label = it.title, contentDescription = it.title) }
    }
    Box(modifier) {
        GlassNavigationBar(
            items = items,
            selectedIndex = selected,
            onSelect = select,
            backdrop = if (effects) backdrop else null,
            modifier = Modifier.fillMaxWidth(),
            defaultWindowInsetsPadding = false,
            style = GlassDefaults.style(dark),
            material = GlassMaterials.puredThinGlass(dark),
            stroke = GlassEdgeStrokes.forTheme(dark),
            shadow = GlassShadows.Float,
            height = BarSize.navHeight,
            indicatorColor = indicatorColor,
            indicatorPressedColor = indicatorPressedColor,
            selectedColor = selectedColor,
        )
    }
}
