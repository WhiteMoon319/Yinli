package io.github.whitemoon319.yinli.glass

import io.github.whitemoon319.yinli.GlassStyle
import io.github.whitemoon319.yinli.glassStyle
import io.github.whitemoon319.yinli.Yinli
import io.github.whitemoon319.yinli.liquidOptics
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDialogDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** Queue sheet corner radius shared by the native outline and the Compose glass surface. */
internal const val QUEUE_RADIUS_DP = 26

/** Glass surface used behind the native QQ queue content. */
internal class QueueGlassOverlay(context: Context, private val dark: Boolean) {
    private val owner = GlassLifecycleOwner()
    private val frame = mutableStateOf<Bitmap?>(null)
    private val panelScaleX = mutableFloatStateOf(1f)
    private val panelScaleY = mutableFloatStateOf(1f)
    private val cv = ComposeView(context)
    private var closed = false

    val view: ComposeView get() = cv

    init {
        cv.setViewTreeLifecycleOwner(owner)
        cv.setViewTreeSavedStateRegistryOwner(owner)
        owner.running(true)
        cv.setParentCompositionContext(cv.createLifecycleAwareWindowRecomposer(lifecycle = owner.lifecycle))
        cv.setContent { QueueGlassPanel(frame, dark, panelScaleX, panelScaleY) }
    }

    fun update(image: Bitmap?) {
        if (closed) return
        frame.value = image
    }

    /** Keep the sampled page screen-aligned while the native panel scales. */
    fun updateScale(x: Float, y: Float) {
        if (closed) return
        val safeX = x.safePanelScale()
        val safeY = y.safePanelScale()
        if (panelScaleX.floatValue != safeX) panelScaleX.floatValue = safeX
        if (panelScaleY.floatValue != safeY) panelScaleY.floatValue = safeY
    }

    private fun Float.safePanelScale(): Float = if (isFinite() && this != 0f) this else 1f

    fun close() {
        if (closed) return
        closed = true
        runCatching { cv.disposeComposition() }
        frame.value = null
        owner.destroy()
    }

}

/**
 * Miuix's [GlassDialog] applies the panel scale to the glass surface but
 * inverse-scales backdrop sampling so the page behind stays screen-aligned:
 * `LayerBackdrop.drawBackdrop` feeds this block through `InverseLayerScope`,
 * which applies `scale(1 / scaleX, 1 / scaleY)`. Passing the host panel scale
 * here therefore produces the reciprocal sampling transform. The native queue
 * panel is a View, so its scale is mirrored onto the ComposeView and
 * compensated here the same way.
 */
@Stable
private class ScaledBackdrop(
    private val base: Backdrop,
    private val scaleX: FloatState,
    private val scaleY: FloatState,
) : Backdrop by base {
    private val hostScaleBlock: GraphicsLayerScope.() -> Unit = {
        this.scaleX *= this@ScaledBackdrop.scaleX.floatValue
        this.scaleY *= this@ScaledBackdrop.scaleY.floatValue
    }

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        with(base) {
            drawBackdrop(
                density = density,
                coordinates = coordinates,
                layerBlock = when {
                    layerBlock == null -> hostScaleBlock
                    else -> {
                        {
                            layerBlock.invoke(this)
                            hostScaleBlock.invoke(this)
                        }
                    }
                },
                downscaleFactor = downscaleFactor,
            )
        }
    }
}

@Composable
private fun QueueGlassPanel(
    frame: State<Bitmap?>,
    dark: Boolean,
    panelScaleX: FloatState,
    panelScaleY: FloatState,
) {
    val bitmap = frame.value
    val backdrop = rememberLayerBackdrop()
    val glassBackdrop = remember(backdrop) { ScaledBackdrop(backdrop, panelScaleX, panelScaleY) }
    val paint = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG) }
    val shape = remember { GlassShape(cornerRadius = QUEUE_RADIUS_DP.dp) }
    MiuixTheme(colors = remember(dark) { if (dark) darkColorScheme() else lightColorScheme() }) {
        val options = Yinli.style
        val liquid = options.glassStyle() == GlassStyle.LIQUID
        // Mirror Miuix GlassDialog's HyperOS4 surface recipe, including its
        // dynamic-color adaptation when a color scheme mode is present.
        val material = GlassDialogDefaults.material()
        val stroke = GlassDialogDefaults.stroke()
        Box(Modifier.fillMaxSize()) {
            if (bitmap != null) {
                Box(
                    Modifier.matchParentSize().alpha(0f).layerBackdrop(backdrop).drawBehind {
                        // Reading the state in the draw phase invalidates only
                        // this layer when a new snapshot arrives.
                        val snapshot = frame.value ?: return@drawBehind
                        drawIntoCanvas {
                            it.nativeCanvas.drawBitmap(
                                snapshot,
                                null,
                                android.graphics.Rect(0, 0, size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
                                paint,
                            )
                        }
                        // Miuix dialog/sheet surfaces scrim the backdrop before blur.
                        if (!liquid) drawRect(GlassDialogDefaults.ScrimColor)
                    },
                )
            }
            if (liquid) {
                val effects = bitmap != null && isRuntimeShaderSupported()
                val rim = rememberGravityRotatedHighlight(liquidAngle(effects), extraDegrees = -45f)
                // Match the native queue's text contrast independently of the bar color.
                val surface = GlassDialogDefaults.containerColor()
                LiquidPanel(Modifier.matchParentSize(), glassBackdrop, effects, QUEUE_RADIUS_DP.dp,
                    remember(options) { options.liquidOptics() }, rim, surface, surface, expanded = true)
            } else Box(
                Modifier.matchParentSize().glassPanel(
                    backdrop = if (bitmap != null) glassBackdrop else null,
                    shape = shape,
                    material = material,
                    stroke = stroke,
                    shadow = null,
                    shading = false,
                    fallback = Modifier.background(GlassDialogDefaults.containerColor()),
                ),
            )
        }
    }
}
