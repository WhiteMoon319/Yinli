package io.github.whitemoon319.yinli

import org.junit.Assert.assertEquals
import org.junit.Test

/** Shared source-chip copy: fallback for blank metadata and trimmed current source names. */
class SourceChipStyleTest {
    @Test
    fun labelTrimsAndFallsBackForBlankSource() {
        assertEquals("换源", SourceChipStyle.label(""))
        assertEquals("换源", SourceChipStyle.label("   "))
        assertEquals("星海音乐源", SourceChipStyle.label("  星海音乐源  "))
    }

    @Test
    fun descriptionAlwaysDescribesTheCurrentSource() {
        assertEquals("更换音源", SourceChipStyle.description(""))
        assertEquals("更换音源", SourceChipStyle.description("  "))
        assertEquals(
            "当前音源：星海音乐源，点按更换音源",
            SourceChipStyle.description(" 星海音乐源 "),
        )
    }
}
