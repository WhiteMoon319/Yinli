package io.github.whitemoon319.yinli.glass

import org.junit.Assert.assertEquals
import org.junit.Test

/** Regression rules for the mini-player cover corner radius during transitions. */
class ArtworkCornerMathTest {
    @Test
    fun radiusTracksHeightAndScaleWithoutGoingStale() {
        assertEquals(56f, concentricCornerRadius(240f, 150f, 65f, 168f, 1f), 0.01f)
        assertEquals(51.25f, concentricCornerRadius(240f, 150f, 65f, 168f, 0.8f), 0.01f)
        assertEquals(
            "a transiently taller ring must not exceed the glass outer corner",
            65f,
            concentricCornerRadius(240f, 170f, 65f, 168f, 1f),
            0.01f,
        )
    }

    @Test
    fun radiusNeverExceedsHalfOfEitherSideOrTheOuterCorner() {
        // Each input must actually hit the corresponding clamp.
        assertEquals(40f, concentricCornerRadius(80f, 200f, 65f, 168f, 1f), 0.01f)
        assertEquals(40f, concentricCornerRadius(240f, 80f, 100f, 168f, 1f), 0.01f)
        assertEquals(81.25f, concentricCornerRadius(240f, 400f, 65f, 168f, 0.8f), 0.01f)
        assertEquals(0f, concentricCornerRadius(0f, 150f, 65f, 168f, 1f), 0f)
        assertEquals(0f, concentricCornerRadius(240f, 150f, 65f, 168f, 0f), 0f)
        assertEquals(0f, concentricCornerRadius(Float.NaN, 150f, 65f, 168f, 1f), 0f)
        assertEquals(0f, concentricCornerRadius(240f, 150f, 65f, 168f, Float.POSITIVE_INFINITY), 0f)
        assertEquals(0f, concentricCornerRadius(240f, 150f, 65f, 0f, 1f), 0f)
    }
}
