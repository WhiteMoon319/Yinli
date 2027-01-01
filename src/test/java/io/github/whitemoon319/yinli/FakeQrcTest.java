package io.github.whitemoon319.yinli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class FakeQrcTest {
    private static void assertSpan(FakeQrc.Ln line, long start, long end) {
        assertEquals(start, line.start);
        assertEquals(end, line.end);
        long cursor = start;
        StringBuilder text = new StringBuilder();
        for (FakeQrc.Wt word : line.words) {
            assertEquals(cursor, word.start);
            assertTrue(word.dur > 0);
            cursor += word.dur;
            text.append(word.text);
        }
        assertEquals(end, cursor);
        assertEquals(line.text, text.toString());
    }

    @Test public void sixCharactersShareAllFiveSeconds() {
        String lrc = "[00:10]风吹过的山谷\n[00:15]下一行";
        List<FakeQrc.Ln> lines = FakeQrc.fromLrc(lrc, 30000);
        FakeQrc.Ln line = lines.get(0);
        assertSpan(line, 10000, 15000);
        assertEquals(6, line.words.size());
        assertTrue(line.words.get(3).dur < line.words.get(2).dur);
        assertTrue(line.words.get(5).dur > line.words.get(4).dur);
        assertTrue(FakeQrc.toQrcContent(lines).startsWith("[10000,5000]风(10000,"));
    }

    @Test public void lineEndingsPreserveEachTimestampAndItsText() {
        for (String newline : new String[]{"\n", "\r\n", "\r"}) {
            String lrc = String.join(newline, "[00:01]甲", "[00:02]乙", "[00:03]丙");
            List<FakeQrc.Ln> lines = FakeQrc.fromLrc(lrc, 4000);
            assertEquals(3, lines.size());
            for (int i = 0; i < lines.size(); i++) {
                assertEquals("甲乙丙".substring(i, i + 1), lines.get(i).text);
                assertSpan(lines.get(i), (i + 1) * 1000L, (i + 2) * 1000L);
            }
        }
    }

    @Test public void simultaneousLinesUseSameBoundaryRegardlessOfWeight() {
        String lrc = "[offset:+123]\n[00:01]风\n[00:01]strength beautiful\n[00:21]尾句";
        List<FakeQrc.Ln> lines = FakeQrc.fromLrc(lrc, 0);
        assertSpan(lines.get(0), 1123, 21123);
        assertSpan(lines.get(1), 1123, 21123);
        assertTrue(lines.get(1).words.get(2).dur > lines.get(1).words.get(0).dur * 2);
    }

    @Test public void emptyTimestampEndsSingingWithoutAddingALyric() {
        String lrc = "[00:01]甲\n[00:06]\n[00:23]乙\n[00:28]  ";
        List<FakeQrc.Ln> lines = FakeQrc.fromLrc(lrc, 60000);
        assertEquals(2, lines.size());
        assertSpan(lines.get(0), 1000, 6000);
        assertSpan(lines.get(1), 23000, 28000);
        assertEquals(2, FakeQrc.timedText(lrc).size());
    }

    @Test public void millisecondRoundingNeverOverlapsOrDropsText() {
        for (int ms = 1; ms <= 150; ms++) {
            String lrc = "[00:01]山 川，风的方向！\n[00:01." + Integer.toString(1000 + ms).substring(1) + "]尾句";
            assertSpan(FakeQrc.fromLrc(lrc, 0).get(0), 1000, 1000 + ms);
        }
    }

    @Test public void lastLineUsesNearbySongEndAndEstimatesWhenUnknown() {
        String lrc = "[00:05]风吹过的山谷";
        assertSpan(FakeQrc.fromLrc(lrc, 10000).get(0), 5000, 10000);
        assertSpan(FakeQrc.fromLrc(lrc, 5040).get(0), 5000, 5040);
        FakeQrc.Ln last = FakeQrc.fromLrc(lrc, 0).get(0);
        assertTrue(last.end > 5000 && last.end <= 13000);
        assertSpan(last, 5000, last.end);
    }
}
