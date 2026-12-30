package io.github.whitemoon319.yinli;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

/** Host-call sequencing for the setDataSource hooks. */
public class ExtAttachRulesTest {

    private static ExtOverride.Binding binding(String token) {
        return new ExtOverride.Binding(true, null, new File("ticket"), token);
    }

    @Test
    public void delayedFirstBlockCannotAttachAfterTimeout() throws Throwable {
        ExtOverride.Binding pending = new ExtOverride.Binding(true, null, new File("ticket"), "a", 3000L);
        AtomicInteger clock = new AtomicInteger(50);
        ExtAttachRules.Selection result = ExtAttachRules.prepare(pending, () -> {
            clock.set(3001);
            return new Object();
        }, () -> pending, clock::get);
        assertOriginalOnly(result);
        assertOriginalOnly(ExtAttachRules.prepare(pending, () -> {
            throw new AssertionError("expired attempt started preflight");
        }, () -> pending, clock::get));
    }

    @Test
    public void rechecksTrackAndTokenAfterPreflight() throws Throwable {
        ExtOverride.Binding first = binding("song-a");
        java.util.concurrent.atomic.AtomicReference<ExtOverride.Binding> current =
                new java.util.concurrent.atomic.AtomicReference<>(first);
        ExtAttachRules.Selection changed = ExtAttachRules.prepare(first, () -> {
            current.set(binding("song-b"));
            return new Object();
        }, current::get, () -> 10L);
        assertOriginalOnly(changed);
        assertOriginalOnly(ExtAttachRules.prepare(first, Object::new, () -> null, () -> 10L));
        assertOriginalOnly(ExtAttachRules.prepare(first, () -> null, () -> first, () -> 10L));
    }

    @Test
    public void freshReadOfSameTokenAllowsPreparedFactory() {
        Object factory = new Object();
        ExtAttachRules.Selection ready = ExtAttachRules.prepare(binding("a"), () -> factory,
                () -> binding("a"), () -> 10L);
        assertTrue(ready.isOverride());
        assertSame(factory, ready.replacement);
    }

    private static void assertOriginalOnly(ExtAttachRules.Selection selection) throws Throwable {
        AtomicInteger calls = new AtomicInteger();
        ExtAttachRules.run(selection, (has, replacement) -> {
            calls.incrementAndGet();
            assertFalse(has);
            return null;
        }, b -> fail("stale request acknowledged"));
        assertEquals(1, calls.get());
    }

    @Test
    public void overrideIsAcknowledgedOnlyAfterTheHostReturnsNormally() throws Throwable {
        Object factory = new Object();
        ExtOverride.Binding b = binding("tok-ok");
        ExtAttachRules.Selection selection = ExtAttachRules.override(factory, b);
        AtomicInteger calls = new AtomicInteger();
        List<ExtOverride.Binding> acks = new ArrayList<>();

        Object result = ExtAttachRules.run(selection, (has, replacement) -> {
            calls.incrementAndGet();
            assertTrue(has);
            assertSame(factory, replacement);
            return "host-ok";
        }, acks::add);

        assertEquals(1, calls.get());
        assertEquals("host-ok", result);
        assertEquals(1, acks.size());
        assertSame(b, acks.get(0));
    }

    @Test
    public void hostRejectingTheNewFactoryIsNotAcknowledgedAndIsNotRetried() {
        Object factory = new Object();
        ExtAttachRules.Selection selection = ExtAttachRules.override(factory, binding("tok-rejected"));
        AtomicInteger calls = new AtomicInteger();
        List<ExtOverride.Binding> acks = new ArrayList<>();

        try {
            ExtAttachRules.run(selection, (has, replacement) -> {
                calls.incrementAndGet();
                assertTrue(has);
                assertSame(factory, replacement);
                throw new IllegalStateException("host rejected factory");
            }, acks::add);
            fail("host rejection must propagate");
        } catch (IllegalStateException expected) {
            assertEquals("host rejected factory", expected.getMessage());
        } catch (Throwable unexpected) {
            fail("unexpected exception: " + unexpected);
        }

        assertEquals("host method must be called exactly once", 1, calls.get());
        assertTrue("no ack after a rejected factory", acks.isEmpty());
    }

    @Test
    public void originalAndCatalogSelectionsCallTheHostOnceWithoutAck() throws Throwable {
        List<ExtOverride.Binding> acks = new ArrayList<>();
        AtomicInteger originalCalls = new AtomicInteger();
        Object original = ExtAttachRules.run(ExtAttachRules.original(), (has, replacement) -> {
            originalCalls.incrementAndGet();
            assertFalse(has);
            return "original";
        }, acks::add);
        assertEquals("original", original);
        assertEquals(1, originalCalls.get());

        Object fallback = new Object();
        AtomicInteger catalogCalls = new AtomicInteger();
        Object catalog = ExtAttachRules.run(ExtAttachRules.catalog(fallback), (has, replacement) -> {
            catalogCalls.incrementAndGet();
            assertTrue(has);
            assertSame(fallback, replacement);
            return "catalog";
        }, acks::add);
        assertEquals("catalog", catalog);
        assertEquals(1, catalogCalls.get());
        assertTrue(acks.isEmpty());
    }
}
