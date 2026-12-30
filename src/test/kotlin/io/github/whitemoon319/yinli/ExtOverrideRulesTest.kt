package io.github.whitemoon319.yinli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Pure JVM rules for transaction media/ack names, path normalization and attempt tokens. */
class ExtOverrideRulesTest {
    @Test
    fun localPathsNormalizeFileSchemeAndBlanks() {
        val dir = Files.createTempDirectory("yinli-path").toFile()
        try {
            val file = File(dir, "track.mp3").apply { writeText("x") }
            assertEquals(file.canonicalPath, ExtOverrideRules.normalizeLocalPath(file.canonicalPath))
            assertEquals(file.canonicalPath, ExtOverrideRules.normalizeLocalPath("file://${file.canonicalPath}"))
            assertEquals(file.canonicalPath, ExtOverrideRules.normalizeLocalPath("  file://${file.canonicalPath}  "))
            val spaced = File(dir, "My Song 中文.mp3").apply { writeText("x") }
            val encoded = "file://${spaced.canonicalPath.replace(" ", "%20").replace("中文", "%E4%B8%AD%E6%96%87")}"
            assertEquals(spaced.canonicalPath, ExtOverrideRules.normalizeLocalPath(encoded))
            assertEquals(spaced.canonicalPath, ExtOverrideRules.normalizeLocalPath("FILE://${spaced.canonicalPath}"))
            assertNull(ExtOverrideRules.normalizeLocalPath(null))
            assertNull(ExtOverrideRules.normalizeLocalPath(""))
            assertNull(ExtOverrideRules.normalizeLocalPath("file://"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun mediaAttemptsAreUniqueAndConfinedToTheirDirectory() {
        val cache = Files.createTempDirectory("yinli-media").toFile()
        try {
            val first = ExtOverrideRules.newMediaFile(cache, "mp3")
            val second = ExtOverrideRules.newMediaFile(cache, "mp3")
            assertFalse(first == second)
            val dir = ExtOverrideRules.mediaDir(cache)
            assertTrue(dir.mkdirs())
            assertTrue(first.name.matches(Regex("media-[a-f0-9]{32}\\.mp3")))
            assertEquals(first.name + ".part", ExtOverrideRules.partFile(first).name)
            assertFalse("not written yet", ExtOverrideRules.isOwnedMedia(dir, first))
            first.writeText("x")
            assertTrue(ExtOverrideRules.isOwnedMedia(dir, first))

            val outside = File(cache, first.name).apply { writeText("x") }
            assertFalse(ExtOverrideRules.isOwnedMedia(dir, outside))
            assertFalse(ExtOverrideRules.isOwnedMedia(dir, File(dir, "media-not-a-token.mp3")))
            assertFalse(ExtOverrideRules.isOwnedMedia(dir, File(dir, "media-${"a".repeat(32)}.wav")))
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun appliedMarkerMatchesTheExactAttemptToken() {
        val token = "media-" + "a".repeat(32) + ".flac"
        assertTrue(ExtOverrideRules.matchesApplied(token, token))
        assertTrue(ExtOverrideRules.matchesApplied("$token\n", token))
        assertFalse(ExtOverrideRules.matchesApplied("media-" + "b".repeat(32) + ".flac", token))
        assertFalse(ExtOverrideRules.matchesApplied(null, token))
    }

    @Test
    fun ackFilesAreKeyedByTheAttemptTokenForBothModes() {
        val cache = Files.createTempDirectory("yinli-ack").toFile()
        try {
            val dir = ExtOverrideRules.mediaDir(cache)
            val fileToken = ExtOverrideRules.newMediaFile(cache, "mp3").name
            val streamToken = "stream-" + "0123456789abcdef".repeat(2)
            assertEquals("ack-$fileToken", ExtOverrideRules.ackFile(dir, fileToken).name)
            assertEquals("ack-$streamToken", ExtOverrideRules.ackFile(dir, streamToken).name)
            assertFalse(ExtOverrideRules.ackFile(dir, fileToken) == ExtOverrideRules.ackFile(dir, streamToken))
            assertTrue(ExtOverrideRules.matchesApplied("$streamToken\n", streamToken))
            assertFalse(ExtOverrideRules.matchesApplied(fileToken, streamToken))
        } finally {
            cache.deleteRecursively()
        }
    }

    @Test
    fun switchingTrackWhileWaitingForAckMakesTheOldAttemptStale() {
        // A is waiting for confirmation when the user switches to B. onSong clears
        // state and bumps generation, so A must not restore or reload B.
        val current = ExtOverrideRules.attemptCurrent(
            expectedGeneration = 10L, currentGeneration = 11L,
            enabled = true, valid = false, sameTrack = false, samePath = false,
            pendingMatches = false,
        )
        assertFalse(current)
        assertEquals(
            ExtOverrideRules.RollbackAction.NONE,
            ExtOverrideRules.rollbackAction(current = false, previousUsable = true),
        )
    }

    @Test
    fun pendingReplacedOrSwitchDisabledMakesTheOldAttemptStale() {
        val replaced = ExtOverrideRules.attemptCurrent(
            expectedGeneration = 4L, currentGeneration = 4L,
            enabled = true, valid = true, sameTrack = true, samePath = true,
            pendingMatches = false,
        )
        assertFalse(replaced)
        val disabled = ExtOverrideRules.attemptCurrent(
            expectedGeneration = 4L, currentGeneration = 4L,
            enabled = false, valid = true, sameTrack = true, samePath = true,
            pendingMatches = true,
        )
        assertFalse(disabled)
    }

    @Test
    fun rollbackRestoresPreviousOnlyWhileTheAttemptIsStillCurrent() {
        val current = ExtOverrideRules.attemptCurrent(
            expectedGeneration = 7L, currentGeneration = 7L,
            enabled = true, valid = true, sameTrack = true, samePath = true,
            pendingMatches = true,
        )
        assertTrue(current)
        assertEquals(
            ExtOverrideRules.RollbackAction.RESTORE_PREVIOUS,
            ExtOverrideRules.rollbackAction(current = true, previousUsable = true),
        )
        assertEquals(
            ExtOverrideRules.RollbackAction.CLEAR_AND_RELOAD,
            ExtOverrideRules.rollbackAction(current = true, previousUsable = false),
        )
    }

    @Test
    fun targetCheckAfterPendingRemovalStillRequiresSameTrackPathAndGeneration() {
        assertTrue(
            ExtOverrideRules.targetCurrent(
                expectedGeneration = 3L, currentGeneration = 3L,
                enabled = true, valid = true, sameTrack = true, samePath = true,
            ),
        )
        assertFalse(
            ExtOverrideRules.targetCurrent(
                expectedGeneration = 3L, currentGeneration = 4L,
                enabled = true, valid = true, sameTrack = true, samePath = true,
            ),
        )
        assertFalse(
            ExtOverrideRules.targetCurrent(
                expectedGeneration = 3L, currentGeneration = 3L,
                enabled = true, valid = true, sameTrack = true, samePath = false,
            ),
        )
    }
}
