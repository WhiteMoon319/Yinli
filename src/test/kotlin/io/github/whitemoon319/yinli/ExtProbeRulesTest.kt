package io.github.whitemoon319.yinli

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The no-Range cap must also apply after HEAD fills a chunked 200 response's size. */
class ExtProbeRulesTest {
    @Test
    fun nonRangedResponseAboveLimitIsRejectedAfterHeadSizeFallback() {
        assertTrue(ExtProbe.tooLargeForUnranged(ExtProbe.MAX_UNRANGED + 1L, ranged = false))
        assertFalse(ExtProbe.tooLargeForUnranged(ExtProbe.MAX_UNRANGED, ranged = false))
    }

    @Test
    fun rangedResponseMayExceedTheUnrangedLimit() {
        assertFalse(ExtProbe.tooLargeForUnranged(ExtProbe.MAX_UNRANGED + 1L, ranged = true))
        assertFalse(ExtProbe.tooLargeForUnranged(64L * 1024 * 1024, ranged = true))
    }
}
