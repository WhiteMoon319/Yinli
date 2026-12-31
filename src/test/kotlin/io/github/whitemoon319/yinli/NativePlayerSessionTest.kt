package io.github.whitemoon319.yinli

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativePlayerSessionTest {
    private class Launch {
        var preference = false
        var transient = false
    }

    private fun session(now: () -> Long, launch: Launch) = NativePlayerSession(
        now = now,
        consumePreference = {
            val value = launch.preference
            launch.preference = false
            value
        },
        consumeTransient = {
            val value = launch.transient
            launch.transient = false
            value
        },
        windowMs = 1500L,
    )

    @Test
    fun newPlayerPageKeepsExplicitNativeChoiceAfterTwoSecondsAndResume() {
        var now = 0L
        val launch = Launch().apply { preference = true }
        val session = session({ now }, launch)

        assertTrue(session.userNative)
        assertTrue(session.bypassing())
        assertFalse(session.isTransient())

        now = 2000L
        assertFalse(session.clearIfExpired())
        assertTrue(session.bypassing())

        session.resume()
        assertTrue(session.userNative)
        assertTrue(session.bypassing())
        assertFalse(session.isTransient())
    }

    @Test
    fun reusedPlayerPageAdoptsExplicitNativeChoiceOnResume() {
        var now = 0L
        val launch = Launch()
        val session = session({ now }, launch)

        assertFalse(session.userNative)
        assertFalse(session.bypassing())

        launch.preference = true
        session.resume()
        assertTrue(session.userNative)
        assertTrue(session.bypassing())
        assertFalse(session.isTransient())

        now = 2000L
        assertFalse(session.clearIfExpired())
        assertTrue(session.bypassing())

        session.resume()
        assertTrue(session.userNative)
        assertTrue(session.bypassing())
        assertFalse(session.isTransient())
    }

    @Test
    fun reusedPageDropsRetainedPanelBeforeResumeAndConsumesChoiceOnce() {
        val launch = Launch()
        val session = session({ 0L }, launch)
        var retained = true
        session.resume { error("ordinary resume must retain the panel") }
        launch.preference = true
        session.resume {
            assertTrue(session.userNative)
            retained = false
        }
        assertFalse(retained)
        session.resume { error("duplicate bind must not close a second panel") }
        assertTrue(session.bypassing())
    }

    @Test
    fun explicitNativeChoiceWinsOverTransientLaunch() {
        var now = 0L
        val launch = Launch().apply {
            transient = true
            preference = true
        }
        val session = session({ now }, launch)

        assertTrue(session.userNative)
        assertTrue(session.bypassing())
        assertFalse(session.isTransient())

        now = 10_000L
        assertFalse(session.clearIfExpired())
        assertTrue(session.bypassing())
    }

    @Test
    fun plainNativeLaunchStillExpires() {
        var now = 0L
        val launch = Launch().apply { transient = true }
        val session = session({ now }, launch)

        assertFalse(session.userNative)
        assertTrue(session.bypassing())
        assertTrue(session.isTransient())

        now = 1500L
        assertTrue(session.clearIfExpired())
        assertFalse(session.bypassing())
    }

    @Test
    fun choosingYinliClearsTransientBypass() {
        var now = 0L
        val launch = Launch().apply { transient = true }
        val session = session({ now }, launch)

        assertTrue(session.bypassing())
        session.chooseYinli()
        assertFalse(session.userNative)
        assertFalse(session.bypassing())
        assertFalse(session.isTransient())
    }
}
