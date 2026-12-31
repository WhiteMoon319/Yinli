package io.github.whitemoon319.yinli

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Native source entry visibility: off/on player page, bypass, fallback, and empty states. */
class NativeSourceRulesTest {
    private fun visible(
        active: Boolean = true,
        withMinibar: Boolean = false,
        nativePage: Boolean = true,
        stopped: Boolean = false,
        extOn: Boolean = true,
        sourcesAvailable: Boolean = true,
        hasTitle: Boolean = true,
        player: Boolean = false,
        shell: Boolean = false,
        playerEnabled: Boolean = false,
        bypass: Boolean = false,
        attachFailed: Boolean = false,
    ) = NativeSourceRules.visible(
        active, withMinibar, nativePage, stopped, extOn, sourcesAvailable, hasTitle,
        player, shell, playerEnabled, bypass, attachFailed,
    )

    @Test
    fun nativePageShowsEntryWhenYinliPlayerIsOffOrBypassed() {
        assertTrue(visible(playerEnabled = false))
        assertTrue(visible(playerEnabled = true, bypass = true))
        assertTrue(visible(playerEnabled = true, attachFailed = true))
    }

    @Test
    fun yinliPlayerPanelOrHiddenPageDoesNotShowNativeEntry() {
        assertFalse(visible(playerEnabled = true))
        assertFalse(visible(player = true))
        assertFalse(visible(shell = true))
        assertFalse(visible(withMinibar = true))
        assertFalse(visible(nativePage = false))
        assertFalse(visible(active = false))
    }

    @Test
    fun extensionSwitchAndMissingTitleHideTheEntry() {
        assertFalse(visible(extOn = false))
        assertFalse(visible(sourcesAvailable = false))
        assertFalse(visible(hasTitle = false))
        assertFalse(visible(stopped = true))
    }
}
