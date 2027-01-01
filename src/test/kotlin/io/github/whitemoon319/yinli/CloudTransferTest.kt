package io.github.whitemoon319.yinli

import org.junit.Assert.*
import org.junit.Test

class CloudTransferTest {
    @Test fun roundTripIncludesOnlyRecordingAndTiming() {
        val entry = CloudTransfer(7654321L, 301000L, 65309L)
        assertEquals("YL1-7654321-301000-65309", entry.code)
        assertEquals(entry, CloudTransfer.parse(entry.code))
    }
    @Test fun malformedCodesFailClosed() {
        listOf("", "YL1-0-1-0", "YL1-1-40-40", "YL1-99-0-0", "YL1-1-86400001-3",
            "YL1-9999999999999999999-45-2", "YL1-1-22-3|", "YL1-1-22-3?url=https://example.org",
            "file:///path", "1".repeat(5000)).forEach { assertNull(it, CloudTransfer.parse(it)) }
    }
    @Test fun rejectWrongRecordingDurationAndPastEnd() {
        val entry = CloudTransfer(7, 122000, 121900)
        assertTrue(entry.matches(7, 122002))
        assertFalse(entry.matches(7, 121899))
        assertFalse(entry.matches(7, 123001))
        assertFalse(entry.matches(8, 122000))
        assertFalse(entry.matches(null, 122000))
    }
    @Test fun mergePreservesLocalAndRejectsMalformedIndex() {
        val a = CloudTransfer(1, 100).code
        val b = CloudTransfer(2, 300).code
        assertEquals("$a|$b", CloudTransfer.merge(a, "YL1-1-101-0|$b"))
        for (bad in listOf("$a|$a", "YL1-2-300-1", "https://example.org", "$a|")) {
            assertThrows(IllegalArgumentException::class.java) { CloudTransfer.merge(a,bad) }
        }
        val full = (1..500).joinToString("|") { CloudTransfer(it.toLong(),100).code }
        assertEquals(500, CloudTransfer.bookmarks(full).size)
        assertThrows(IllegalArgumentException::class.java) { CloudTransfer.merge(full, "YL1-501-2-0") }
    }
}
