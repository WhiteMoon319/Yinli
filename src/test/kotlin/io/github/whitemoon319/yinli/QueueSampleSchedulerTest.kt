package io.github.whitemoon319.yinli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueSampleSchedulerTest {
    private class Clock {
        var now = 1000L
        var pending: Pair<Runnable, Long>? = null
        val captures = mutableListOf<Long>()
        var success = true
        val samples = QueueSampleScheduler(
            now = { now },
            postAt = { task, time ->
                check(pending == null) { "duplicate callback" }
                pending = task to time
            },
            cancel = { if (pending?.first === it) pending = null },
            capture = { captures.add(now); success },
        )

        fun advance(to: Long) {
            while (true) {
                val (task, time) = pending ?: break
                if (time > to) break
                pending = null
                now = time
                check(captures.size < 20) { "unexpected polling" }
                task.run()
            }
            now = to
        }
    }

    @Test fun lastDrawAfterGeometryIsCapturedEvenInEcoMode() {
        for (eco in listOf(false, true)) {
            val c = Clock()
            c.samples.geometryChanged(eco)
            c.advance(1050)
            c.samples.sourceDraw(eco)
            c.advance(5000)
            assertEquals(listOf(1000L, if (eco) 1400L else 1200L), c.captures)
            assertNull(c.pending)
        }
    }

    @Test fun repeatedDrawsDoNotPostponeCaptureOrStartPolling() {
        val c = Clock()
        for (t in 1000L..1350L step 10) {
            c.advance(t)
            c.samples.sourceDraw(false)
        }
        c.advance(10_000)
        assertEquals(listOf(1000L, 1200L, 1400L), c.captures)
    }

    @Test fun geometryCanAdvanceThePendingFrameWithoutDuplicatingIt() {
        val c = Clock()
        c.samples.sourceDraw(false)
        c.advance(1010)
        c.samples.sourceDraw(false)
        c.samples.geometryChanged(false)
        c.advance(1020)
        c.samples.geometryChanged(false)
        c.advance(2000)
        assertEquals(listOf(1000L, 1090L), c.captures)
    }

    @Test fun closeCancelsOutstandingAndLateRequests() {
        val c = Clock()
        c.samples.sourceDraw(false)
        c.advance(1050)
        c.samples.sourceDraw(false)
        val stale = checkNotNull(c.pending).first
        c.samples.close()
        c.samples.geometryChanged(false)
        c.samples.sourceDraw(false)
        stale.run()
        assertNull(c.pending)
        assertEquals(listOf(1000L), c.captures)
    }

    @Test fun failureRetriesAreBoundedAndNewFramesCanRecover() {
        val c = Clock()
        c.success = false
        c.samples.geometryChanged(false)
        c.advance(4000)
        assertEquals(listOf(1000L, 1220L, 1440L), c.captures)
        assertNull(c.pending)
        c.success = true
        c.samples.sourceDraw(false)
        c.advance(5000)
        assertEquals(4000L, c.captures.last())
        assertNull(c.pending)
    }
}
