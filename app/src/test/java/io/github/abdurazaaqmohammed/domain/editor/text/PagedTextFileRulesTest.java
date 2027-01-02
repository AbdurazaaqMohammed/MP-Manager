package io.github.abdurazaaqmohammed.domain.editor.text;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.editor.text.PagedTextFileRules;

public class PagedTextFileRulesTest {
    private final PagedTextFileRules r = PagedTextFileRules.defaultInstance;

    @Test
    public void parseIntCases0() {
        assertEquals(0, r.parseInt("", 0));
        assertEquals(1, r.parseInt("", 1));
        assertEquals(-1, r.parseInt("", -1));
        assertEquals(10, r.parseInt("", 10));
        assertEquals(255, r.parseInt("", 255));
        assertEquals(-16, r.parseInt("", -16));
        assertEquals(0, r.parseInt("a", 0));
        assertEquals(1, r.parseInt("a", 1));
        assertEquals(-1, r.parseInt("a", -1));
        assertEquals(10, r.parseInt("a", 10));
        assertEquals(255, r.parseInt("a", 255));
        assertEquals(-16, r.parseInt("a", -16));
        assertEquals(0L, r.parseLong("", 0L));
        assertEquals(1L, r.parseLong("", 1L));
        assertEquals(-1L, r.parseLong("", -1L));
        assertEquals(100L, r.parseLong("", 100L));
        assertEquals(1024L, r.parseLong("", 1024L));
        assertEquals(0L, r.parseLong("a", 0L));
        assertEquals(1L, r.parseLong("a", 1L));
        assertEquals(-1L, r.parseLong("a", -1L));
        assertEquals(100L, r.parseLong("a", 100L));
        assertEquals(1024L, r.parseLong("a", 1024L));
        assertEquals(0L, r.parseLong("abc", 0L));
        assertEquals(1L, r.parseLong("abc", 1L));
    }
}