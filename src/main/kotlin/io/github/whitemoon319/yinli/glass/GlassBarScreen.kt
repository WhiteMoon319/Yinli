package io.github.whitemoon319.yinli.glass

import io.github.whitemoon319.yinli.Yinli
import io.github.whitemoon319.yinli.HomePanel
import io.github.whitemoon319.yinli.glassColor
import io.github.whitemoon319.yinli.enabled

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.highlight.Highlight
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

internal data class HomeLayer(val source:HomePanel.Glass,val dx:Int,val dy:Int)
internal data class GlassTab(val key: Int, val title: String)
internal data class Bars(val nav: Boolean, val player: Boolean, val expandedPx: Int = 0, val hostDark:Boolean? = null)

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
    tabs: List<GlassTab>, selectedKey: Int, bars: Bars, capture: State<Bitmap?>,
    home: HomeLayer?, onSelect: (Int) -> Unit, onBarBounds: (Rect) -> Unit,
) {
    val controller = remember { ThemeController() }
    // A live home display list replaces the quarter-size bitmap. Keep the opaque fallback
    // for windows without either source, including the interval during a page swap.
    val available = remember(capture) { derivedStateOf { capture.value != null } }
    val effects = remember { isRuntimeShaderSupported() } && (home!=null || available.value)
    MiuixTheme(controller = controller) {
        if (!bars.nav && !bars.player) return@MiuixTheme
        val backdrop = rememberLayerBackdrop()
        // One lifecycle-bound tilt sensor drives both pane edges and the selection lens.
        val options = Yinli.style
        val angle = if (options.enabled("motion") && !options.enabled("eco")) rememberQuantizedGravityAngle()
            else remember { mutableFloatStateOf(0f) }
        val rim = rememberGravityRotatedHighlight(angle, iosIndicatorSpecular, extraDegrees = -45f)
        val lensRim = rememberGravityRotatedHighlight(angle, iosIndicatorSpecular, extraDegrees = 90f)
        val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
        val dst = remember { android.graphics.Rect() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // Only this layer reads the changing bitmap. The original controls are siblings above us.
            if (effects) Box(Modifier.matchParentSize().alpha(0f).layerBackdrop(backdrop).drawBehind {
                if (home!=null) {
                    // Include a fully opaque page color even beyond the viewport. Transparent
                    // texels would let the lower edge of the page shine through the MiniBar.
                    drawRect(Color(home.source.paper))
                    drawIntoCanvas {
                        val canvas=it.nativeCanvas
                        val node=home.source.node
                        if (canvas.isHardwareAccelerated && node.hasDisplayList()) {
                            val save=canvas.save();canvas.translate(home.dx.toFloat(),home.dy.toFloat())
                            canvas.drawRenderNode(node);canvas.restoreToCount(save)
                        }
                    }
                    return@drawBehind
                }
                val bmp = capture.value ?: return@drawBehind
                dst.set(0, 0, size.width.toInt(), size.height.toInt())
                drawIntoCanvas { it.nativeCanvas.drawBitmap(bmp, null, dst, paint) }
            })
            if (bars.player && options.enabled("playerGlass")) {
                val extra = with(LocalDensity.current) { bars.expandedPx.toDp() }
                PlayerGlass(backdrop, effects, bars.expandedPx > 0, bars.hostDark, rim, Modifier
                    .padding(start = BarSize.side, end = BarSize.side, bottom = BarSize.playerBottom(bars.nav))
                    .fillMaxWidth().height(BarSize.playerHeight + extra))
            }
            if (bars.nav && options.enabled("glass") && tabs.isNotEmpty()) key(tabs) {
                val selected = tabs.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
                FloatingBottomBar(
                    modifier = Modifier.padding(start = BarSize.side, end = BarSize.side, bottom = BarSize.bottom)
                        .width(BarSize.navWidth(tabs.size))
                        .onGloballyPositioned { onBarBounds(it.boundsInRoot()) },
                    selectedIndex = selected,
                    onSelected = { index -> tabs.getOrNull(index)?.let { onSelect(it.key) } },
                    backdrop = backdrop, tabsCount = tabs.size, isBlurEnabled = effects,
                    baseHighlight = rim, pillHighlight = lensRim, hostDark = bars.hostDark,
                ) { activate ->
                    tabs.forEachIndexed { index, tab ->
                        FloatingBottomBarItem(selected = index == selected, onClick = { activate(index) }) {
                            val color = LocalContentColor.current
                            Image(rememberVectorPainter(tab.icon()), contentDescription = null,
                                modifier = Modifier.size(23.dp), colorFilter = ColorFilter.tint(color))
                            BasicText(tab.title, maxLines = 1, style = TextStyle(
                                color = color, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium))
                        }
                    }
                }
            }
        }
    }
}

/** 仅提供播放器底板，封面、歌词、进度与按钮仍由 QQ 音乐绘制和响应。 */
@Composable
private fun PlayerGlass(backdrop: Backdrop, enabled: Boolean, expanded: Boolean, hostDark:Boolean?, rim: State<Highlight>, modifier: Modifier) {
    val options = Yinli.style
    val shape = remember(BarSize.playerCorner) { RoundedCornerShape(BarSize.playerCorner) }
    val radius = (options.optInt("blur",4).coerceIn(0,20) * 2).dp
    val strength = (options.optInt("lens",24).coerceIn(0,36) / 2f).dp
    val custom = options.glassColor()
    val tint = HostNavigation.surface(custom,hostDark)?.let { Color(it) } ?: MiuixTheme.colorScheme.surfaceContainer
    val dark = tint.luminance() < .18f
    val surface = if (custom == null && options.enabled("dynamic") && Yinli.track.cover != null) lerp(tint, Color(Yinli.track.accent), .125f) else tint
    val opacity = options.optInt("opacity",62).coerceIn(20,98) / 100f
    val shadow = Shadow(radius = 10.dp, color = Color.Black, alpha = if (dark) 0.22f else 0.1f)
    val base = modifier.dropShadow(shape, shadow)
    if (!enabled) {
        Box(base.background(solidBar(surface,custom!=null,dark), shape))
        return
    }
    val wash = remember(dark) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) 0.085f else 0.28f),
            Color.Transparent, Color.Black.copy(alpha = 0.035f)))
    }
    Box(base.drawBackdrop(
        backdrop = backdrop, shape = { shape },
        effects = {
            padding = maxOf(padding, 30.dp.toPx())
            vibrancy()
            if (radius.value > 0) blur(radius.toPx(), radius.toPx())
            if (strength.value > 0) lens(refractionHeight = 17.dp.toPx(), refractionAmount = strength.toPx(), depthEffect = true)
        },
        highlight = { rim.value.copy(alpha = 0.86f) },
        onDrawSurface = {
            drawRect(surface.copy(alpha = (opacity + if (expanded) .16f else if (dark) -.02f else .02f).coerceAtMost(1f)))
            drawRect(wash)
        },
    ))
}

/** Keep custom colors and dynamic tints. Lift the unsampled player and navigation off the page. */
internal fun solidBar(surface:Color,custom:Boolean,dark:Boolean):Color {
    if (custom) return surface
    return lerp(surface,if (dark) Color(0xff253136) else Color.White,if (dark) .47f else .6f)
}
