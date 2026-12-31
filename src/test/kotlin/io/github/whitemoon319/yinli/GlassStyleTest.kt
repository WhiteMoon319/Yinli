package io.github.whitemoon319.yinli

import org.junit.Assert.assertEquals
import org.junit.Test

class GlassStyleTest {
    @Test fun legacyAndUnknownSettingsUseLiquid() {
        assertEquals(GlassStyle.LIQUID, GlassStyle.from(""))
        assertEquals(GlassStyle.LIQUID, GlassStyle.from("unknown"))
    }

    @Test fun bothChoicesRoundTrip() {
        assertEquals(GlassStyle.HYPER_OS, GlassStyle.from("hyperos4"))
        for (style in GlassStyle.entries) assertEquals(style, GlassStyle.from(style.id))
        assertEquals(2, GlassStyle.choices.size)
    }

    @Test fun novaRefractionAndExplicitZero() {
        assertEquals(14f, LiquidOptics(4, 24, 62).indicatorLensDp, .001f)
        val flat = LiquidOptics(0, 0, 62)
        assertEquals(0, flat.blurDp)
        assertEquals(0, flat.lensDp)
        assertEquals(0f, flat.indicatorLensDp, 0f)
    }

    @Test fun importedSettingsStayWithinSliderBounds() {
        val low = LiquidOptics(-1, -2, -1)
        val high = LiquidOptics(100, Int.MAX_VALUE, 100)
        assertEquals(0, low.blurDp)
        assertEquals(0, low.lensDp)
        assertEquals(.2f, low.alpha, 0f)
        assertEquals(20, high.blurDp)
        assertEquals(36, high.lensDp)
        assertEquals(.98f, high.alpha, 0f)
    }
}
