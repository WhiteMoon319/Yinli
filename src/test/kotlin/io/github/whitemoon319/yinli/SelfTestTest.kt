package io.github.whitemoon319.yinli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** JVM regression checks for pure rules shared by the extension runtime. */
class SelfTestTest {
    @Test
    fun searchRulesPassBuiltInCases() {
        assertEquals("", ExtSearchSelfTest.run())
    }

    @Test
    fun libraryPathsNeedTheirNamespace() {
        assertTrue(ExtPaths.isLibrary("/data/user/0/com.tencent.qqmusic/cache/yinli-library/ext-stream-aaa.mp3"))
        assertTrue(ExtPaths.isExtStream("/cache/yinli-library/ext-stream-aaa.mp3"))
        assertTrue(ExtPaths.isNeStream("/cache/yinli-library/ne-stream-aaa.mp3"))
        assertFalse(ExtPaths.isExtStream("/cache/yinli-library/ne-stream-aaa.mp3"))
        assertFalse(ExtPaths.isLibrary("/storage/emulated/0/Music/yinli-library/song.mp3"))
    }
}
