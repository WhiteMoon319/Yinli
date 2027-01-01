package io.github.whitemoon319.yinli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class EmbeddedLyricsTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void lyricistIsNotLyricText() throws Exception {
        assertNull(readComments("LYRICIST=甲"));
        assertEquals("[00:01]乙", readComments("lyricist=甲", "SYNCEDLYRICS=[00:01]乙"));
        assertEquals("[00:01]乙", readComments("SYNCEDLYRICS=[00:01]乙", "LYRICIST=甲"));
    }

    @Test public void lyricsStillTakePriorityOverOtherLyricTags() throws Exception {
        assertEquals("乙", readComments("UNSYNCEDLYRICS=甲", "LYRICS=乙"));
        assertEquals("甲", readComments("UNSYNCEDLYRICS=甲"));
        assertEquals("乙", readComments("LYRICS:eng=乙"));
    }

    // Minimal FLAC metadata with a final Vorbis comment block, no audio.
    private String readComments(String... comments) throws Exception {
        File file = temp.newFile();
        int size = 8;
        for (String comment : comments) size += 4 + comment.getBytes(StandardCharsets.UTF_8).length;
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(file))) {
            out.writeBytes("fLaC");
            out.writeInt(0x84000000 | size);
            out.writeInt(0); // Empty vendor string.
            out.writeInt(Integer.reverseBytes(comments.length));
            for (String comment : comments) {
                byte[] bytes = comment.getBytes(StandardCharsets.UTF_8);
                out.writeInt(Integer.reverseBytes(bytes.length));
                out.write(bytes);
            }
        }
        return EmbeddedLyrics.read(file);
    }
}
