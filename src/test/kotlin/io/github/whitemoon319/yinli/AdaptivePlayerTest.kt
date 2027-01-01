package io.github.whitemoon319.yinli

import org.junit.Assert.*
import org.junit.Test

class AdaptivePlayerTest {
    @Test fun onlySupportedActivitiesAreAccepted() {
        val pkg = "com.tencent.qqmusic.business.playernew.view."
        for (simple in listOf("NewPlayerActivity", "PadNewPlayerActivity", "FoldScreenNewPlayerActivity")) {
            assertTrue(AdaptivePlayer.nativeHost(pkg + simple))
        }
        assertFalse(AdaptivePlayer.nativeHost(pkg + "HalfFoldedPlayerActivity"))
        assertFalse(AdaptivePlayer.nativeHost("example.PadNewPlayerActivity"))
    }
    @Test fun splitAndSquareUseAvailableSpace() {
        assertTrue(AdaptivePlayer.dualPane(804f, false))
        assertTrue(AdaptivePlayer.dualPane(764f, false))
        assertFalse(AdaptivePlayer.dualPane(504f, false))
        assertTrue(AdaptivePlayer.dualPane(564f, true))
        assertFalse(AdaptivePlayer.dualPane(299f, true))
    }
    @Test fun insetCentersNativeAndGlassTogether() {
        assertEquals(0, AdaptivePlayer.inset(1200,1122,3f,54f))
        assertEquals(303, AdaptivePlayer.inset(1280,632,1f,18f))
        for (width in 840..2400 step 40) {
            val root = width - 26
            val extra = AdaptivePlayer.inset(width,root,1f,18f)
            assertTrue(extra >= 0 && width - 42 - 2 * extra >= root * .9f)
        }
    }
}
