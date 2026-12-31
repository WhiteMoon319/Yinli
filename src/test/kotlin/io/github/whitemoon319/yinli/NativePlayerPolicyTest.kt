package io.github.whitemoon319.yinli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativePlayerPolicyTest {
    @Test
    fun transientWindowCountsDownAndExpires() {
        var now = 0L
        val policy = NativePlayerPolicy({ now }, windowMs = 1500L)
        policy.consume(true)
        assertTrue(policy.bypassing())
        assertTrue(policy.isTransient())
        assertEquals(1500L, policy.remaining())
        now = 1499L
        assertFalse(policy.clearIfExpired())
        assertEquals(1L, policy.remaining())
        now = 1500L
        assertTrue(policy.clearIfExpired())
        assertFalse(policy.bypassing())
        assertEquals(0L, policy.remaining())
    }

    @Test
    fun explicitNativePreferenceWinsOverTransientWindow() {
        var now = 0L
        var preferred = false
        val policy = NativePlayerPolicy({ now }, 1500L) { preferred }
        policy.consume(true)
        preferred = true
        assertTrue(policy.bypassing())
        assertFalse(policy.isTransient())
        now = 10_000L
        assertFalse(policy.clearIfExpired())
        assertTrue(policy.bypassing())
        policy.clearTransient()
        preferred = false
        assertFalse(policy.bypassing())
        assertFalse(policy.isTransient())
        assertEquals(0L, policy.remaining())
    }

    @Test
    fun tokenIsIgnoredWhenAlreadyPreferredOrMissing() {
        var preferred = false
        val policy = NativePlayerPolicy({ 0L }, 1500L) { preferred }
        policy.consume(false)
        assertFalse(policy.bypassing())
        preferred = true
        policy.consume(true)
        assertTrue(policy.bypassing())
        assertFalse(policy.isTransient())
        preferred = false
        assertFalse(policy.bypassing())
        assertFalse(policy.isTransient())
        assertEquals(0L, policy.remaining())
    }
}
