package io.github.whitemoon319.yinli;

import static org.junit.Assert.*;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** Mirrors the document, row and word fields in the two supported QQ lyric engines. */
public class NativeLyricsTest {
    static final class Document {
        int a, f;
        String b, c, d;
        List<Row> e;
        Document(int type, Row... rows) {
            a = type;
            e = new ArrayList<>(List.of(rows));
        }
    }

    static final class Row {
        String a;
        long b, c;
        List<Token> g;
        Row(String text, long start, long duration) { a = text; b = start; c = duration; }
    }

    static final class Token {
        long a, b;
        String e;
        Token(long start, long duration, String text) { a = start; b = duration; e = text; }
    }

    private static int calls;
    private static boolean truncate, wrongTime;
    private Field helper;
    private Object originalHelper;

    @Before public void setup() throws Exception {
        calls = 0;
        truncate = wrongTime = false;
        helper = LyricInjector.class.getDeclaredField("mHelperG");
        helper.setAccessible(true);
        originalHelper = helper.get(null);
        helper.set(null, NativeLyricsTest.class.getMethod("parse", String.class, boolean.class,
                boolean.class, boolean.class, boolean.class));
    }

    @After public void restore() throws Exception { helper.set(null, originalHelper); }

    public static Document parse(String xml, boolean qrc, boolean decrypt, boolean unused, boolean adjust) {
        calls++;
        if (!qrc || decrypt || adjust) return null;
        Document parsed = new Document(20);
        Matcher rows = Pattern.compile("(?m)^\\[(\\d+),(\\d+)\\](.+)$").matcher(xml);
        while (rows.find()) {
            Row row = new Row("", Long.parseLong(rows.group(1)), Long.parseLong(rows.group(2)));
            row.g = new ArrayList<>();
            Matcher words = Pattern.compile("(.+?)\\((\\d+),(\\d+)\\)").matcher(rows.group(3));
            while (words.find()) {
                row.a += words.group(1);
                row.g.add(new Token(Long.parseLong(words.group(2)), Long.parseLong(words.group(3)), words.group(1)));
            }
            parsed.e.add(row);
            if (truncate) break;
        }
        if (wrongTime) parsed.e.get(0).g.get(0).b++;
        return parsed;
    }

    private Document source(int type) {
        Document doc = new Document(type, new Row("风吹过的山谷", 10000, 5000), new Row("尾句", 15000, 999999));
        doc.b = "标题"; doc.c = "歌手"; doc.d = "专辑"; doc.f = 50;
        return doc;
    }

    @Test public void preciseTimingMetadataAndOriginalSurvive() {
        Document input = source(10);
        Document output = (Document) LyricInjector.estimateNative(input, 19000, 200);
        assertNotNull(output);
        assertEquals(20, output.a);
        assertEquals(10, input.a);
        assertNull(input.e.get(0).g);
        assertEquals(input.b, output.b);
        assertEquals(input.c, output.c);
        assertEquals(input.d, output.d);
        assertEquals(input.f, output.f);
        assertSame(input, LyricInjector.originalDocument(output));
        assertSame(input, LyricInjector.originalDocument(input));
        Row row = output.e.get(0);
        assertEquals(10200, row.b);
        assertEquals(5000, row.c);
        assertEquals(6, row.g.size());
        long cursor = row.b;
        for (Token word : row.g) {
            assertEquals(cursor, word.a);
            cursor += word.b;
        }
        assertEquals(15200, cursor);
        assertTrue(row.g.get(3).b < row.g.get(2).b);
        assertEquals(4000, output.e.get(1).c);
    }

    @Test public void alternateLrcAndEmptyMarker() {
        Document input = source(11);
        input.e.add(1, new Row("", 12000, 3000));
        Document output = (Document) LyricInjector.estimateNative(input, 0, -100);
        assertNotNull(output);
        assertEquals(2, output.e.size());
        assertEquals(9900, output.e.get(0).b);
        assertEquals(2000, output.e.get(0).c);
        assertTrue(output.e.get(1).c <= 8000);
    }

    @Test public void leavesTrueWordsPlainTextAndPlaceholdersAlone() {
        for (int code : new int[]{20, 30, 40, 99}) assertNull(LyricInjector.estimateNative(source(code), 0, 0));
        Document mixed = source(10);
        mixed.e.get(1).g = List.of(new Token(15000, 800, "尾句"));
        assertNull(LyricInjector.estimateNative(mixed, 0, 0));
        assertNull(LyricInjector.estimateNative(new Document(10, new Row("音乐来自微云音乐网盘", 0, 999999)), 0, 0));
        assertNull(LyricInjector.estimateNative(new Document(10), 0, 0));
        assertEquals(0, calls);
    }

    @Test public void rejectsWordTimingDriftAndUnorderedRows() {
        wrongTime = true;
        assertNull(LyricInjector.estimateNative(source(10), 19000, 0));
        assertEquals(1, calls);
        wrongTime = false;
        Document input = source(10);
        input.e.get(1).b = 2000;
        assertNull(LyricInjector.estimateNative(input, 19000, 0));
        assertEquals(1, calls);
    }

    @Test public void rejectsPartialOrUnavailableParser() throws Exception {
        truncate = true;
        assertNull(LyricInjector.estimateNative(source(10), 0, 0));
        assertEquals(1, calls);
        helper.set(null, null);
        assertNull(LyricInjector.estimateNative(source(10), 0, 0));
    }
}
