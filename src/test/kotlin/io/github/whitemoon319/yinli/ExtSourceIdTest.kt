package io.github.whitemoon319.yinli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtSourceIdTest {
    // Fixtures from the original keyFor(...).take(20) format used in stored filenames.
    @Test fun lxIdRemainsReadable() = verify(ExtKind.LX, "dcda4ddb8a367d991997")
    @Test fun musicFreeIdRemainsReadable() = verify(ExtKind.MUSICFREE, "a2e0467b30a7bde86d30")

    private fun verify(kind: ExtKind, legacy: String) {
        val id = extSourceId(kind, " Example ", "FIXTURE")
        assertTrue("Generated $kind id rejected by storage (length ${id.length})", validExtId(id))
        assertEquals(legacy, id)
    }
}
