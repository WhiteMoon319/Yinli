package io.github.whitemoon319.yinli

import org.junit.Assert.*
import org.junit.Test

class FavoriteRecordingTest {
    private val suffix = "a".repeat(40)
    private val path = "/data/user/0/com.tencent.qqmusic/cache/yinli-library/"
    private val names = FavoriteRecording.names("789", 180000, suffix, "flac")

    @Test fun newDeviceReadsOnlyTheRecordingReference() {
        val other = FavoriteRecording.names("789", 180000, "b".repeat(40), "mp3")
        assertNotEquals(names.first(), other.first())
        val expected = CloudTransfer(789, 180000)
        for (raw in listOf(names.first(), path + names.first(), "file://" + path + names.first())) {
            assertEquals(expected, FavoriteRecording.hint(21, raw, false)?.recording)
        }
        assertEquals(expected, FavoriteRecording.reference(other.first()))
        assertNull(FavoriteRecording.hint(21, path + names.first(), true))
    }

    @Test fun oldFavoriteAndMissingPathRequireUserChoice() {
        assertEquals("ne-stream-$suffix.flac", names.last())
        val old = requireNotNull(FavoriteRecording.hint(21, path + names.last(), false))
        assertNull(old.recording)
        assertNull(requireNotNull(FavoriteRecording.hint(21, "", false)).recording)
        assertNull(FavoriteRecording.hint(0, "", false))
        assertEquals(1, FavoriteRecording.names("789", 0, suffix, "mp3").size)
    }

    @Test fun neverAdoptRemoteUrlsForeignFilesOrRegularQqSongs() {
        assertNull(FavoriteRecording.hint(1, path + names.first(), false))
        for (raw in listOf("/sdcard/Music/demo.mp3", "https://host/yinli-library/" + names.first(),
            "content://host/song", "/other/" + names.first(), path + "../yinli-library/" + names.first(),
            path + "ext-stream-$suffix.mp3", path + names.first() + ".bak", path + "ne-stream-v2-0-234-$suffix.mp3")) {
            assertNull(raw, FavoriteRecording.hint(21, raw, false))
        }
    }

    @Test fun rejectDifferentVersionsAndAmbiguousMetadata() {
        fun accepts(title:String="样本", album:String="专辑", ms:Long=180000, artist:String="甲 / 乙") =
            FavoriteRecording.matches(title, artist, album, ms, "样本", listOf("乙", "甲"), "专辑", 180000)
        assertTrue(accepts())
        assertTrue(accepts(ms=0))
        assertFalse(accepts(title="样本 (Live)"))
        assertFalse(accepts(album="重录"))
        assertFalse(accepts(artist=""))
        assertFalse(accepts(ms=182000))
    }
}
