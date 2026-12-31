package io.github.whitemoon319.yinli.glass

import io.github.whitemoon319.yinli.Yinli
import io.github.whitemoon319.yinli.YinliUi
import io.github.whitemoon319.yinli.LiquidOptics
import io.github.whitemoon319.yinli.liquidOptics
import io.github.whitemoon319.yinli.glassColor
import io.github.whitemoon319.yinli.enabled
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.theme.LocalContentColor

@Composable
internal fun liquidAngle(effects: Boolean): State<Float> {
    val options = Yinli.style
    return if (effects && options.enabled("motion") && !options.enabled("eco")) rememberQuantizedGravityAngle()
    else remember { mutableFloatStateOf(0f) }
}

@Composable
internal fun LiquidBars(
    backdrop: Backdrop, effects: Boolean, hostDark: Boolean, accent: Int?,
    player: Modifier?, expanded: Boolean, nav: Modifier?, tabs: List<GlassTab>,
    selected: Int, select: (Int) -> Unit,
) {
    val options = Yinli.style
    val optics = remember(options) { options.liquidOptics() }
    val custom = options.glassColor()
    val base = Color(custom ?: checkNotNull(HostNavigation.surface(hostDark)))
    val dark = base.luminance() < .18f
    val selectedColor = accent?.let {
        lerp(Color(it), if (dark) Color.White else Color.Black, if (dark) .32f else .44f)
    } ?: Color(YinliUi.accent(dark))
    val surface = if (custom == null && accent != null) lerp(base, selectedColor, .085f) else base
    // The two panes and the moving lens share one lifecycle-bound sensor.
    val angle = liquidAngle(effects)
    val rim = rememberGravityRotatedHighlight(angle, extraDegrees = -45f)
    if (player != null) {
        val corner = BarSize.playerCorner
        val shape = remember(corner) { RoundedCornerShape(corner) }
        val shadow = Shadow(radius = 10.dp, color = Color.Black, alpha = if (dark) .22f else .1f)
        LiquidPanel(player.dropShadow(shape, shadow), backdrop, effects, corner, optics, rim,
            surface, solidBar(surface, custom != null, dark), expanded)
    }
    if (nav != null) key(tabs) {
        FloatingBottomBar(
            modifier = nav, selectedIndex = selected, onSelected = select,
            backdrop = backdrop, tabsCount = tabs.size, isBlurEnabled = effects,
            baseHighlight = rim, pillHighlight = rememberGravityRotatedHighlight(angle, extraDegrees = 90f),
            optics = optics, isInDark = dark, accentColor = selectedColor, surface = surface, custom = custom != null,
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

/** The player and queue retain their native controls, bounds and hit targets. */
@Composable
internal fun LiquidPanel(
    modifier: Modifier, backdrop: Backdrop, effects: Boolean, corner: Dp, optics: LiquidOptics,
    rim: State<EdgeStroke>, surface: Color, fallback: Color, expanded: Boolean,
) {
    // The lens reads CornerBasedShape radii. A GlassShape would skip the shader.
    val shape = remember(corner) { RoundedCornerShape(corner) }
    if (!effects) {
        Box(modifier.background(fallback, shape))
        return
    }
    val alpha = if (expanded) (optics.alpha + .16f).coerceAtMost(.98f) else optics.alpha
    Box(modifier.drawBackdrop(
        backdrop = backdrop, shape = { shape },
        effects = {
            padding = maxOf(padding, 30.dp.toPx())
            vibrancy()
            val radius = (optics.blurDp * 2).dp.toPx()
            if (radius > 0f) blur(radius, radius)
            lens(refractionHeight = 17.dp.toPx(), refractionAmount = optics.lensDp.dp.toPx() / 2f, depthEffect = true)
        },
        onDrawSurface = { drawRect(surface.copy(alpha = alpha)) },
        onDrawFront = { drawEdgeStroke(shape, rim.value, .86f) },
    ))
}

/** Keep custom colors and dynamic tints. Lift the unsampled player and navigation off the page. */
internal fun solidBar(surface:Color,custom:Boolean,dark:Boolean):Color {
    if (custom) return surface
    return lerp(surface,if (dark) Color(0xff253136) else Color.White,if (dark) .47f else .6f)
}
