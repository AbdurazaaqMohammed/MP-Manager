package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TextBookEngineDomainRulesTest {
    private final TextBookEngineDomainRules r = TextBookEngineDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals(0, r.classifyNumericEntity(""));
        assertEquals(0, r.classifyNumericEntity("a"));
        assertEquals(0, r.classifyNumericEntity("abc"));
        assertEquals(0, r.classifyNumericEntity("a,b"));
        assertEquals(0, r.classifyNumericEntity("/x/y/"));
        assertEquals(0, r.classifyNumericEntity(" 42 "));
        assertEquals(0, r.classifyNumericEntity("0x1F"));
        assertEquals(0, r.classifyNumericEntity("true"));
        assertEquals(0, r.classifyNumericEntity("zh-CN"));
        assertEquals(0, r.classifyNumericEntity("  "));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 0, 0));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 0, 1));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 0, -1));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 0, 10));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 0, 255));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 0, -16));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 1, 0));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 1, 1));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 1, -1));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 1, 10));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 1, 255));
        assertEquals(-1, r.findBinaryCloseTagEnd("", 1, -16));
        assertEquals("", r.normalizeCharsetName(""));
        assertEquals("a", r.normalizeCharsetName("a"));
    }

    @Test
    public void cases1() {
        assertEquals("abc", r.normalizeCharsetName("abc"));
        assertEquals("a,b", r.normalizeCharsetName("a,b"));
        assertEquals("/x/y/", r.normalizeCharsetName("/x/y/"));
        assertEquals("42", r.normalizeCharsetName(" 42 "));
        assertEquals("0x1F", r.normalizeCharsetName("0x1F"));
        assertEquals("true", r.normalizeCharsetName("true"));
        assertEquals("zh-CN", r.normalizeCharsetName("zh-CN"));
        assertEquals("", r.normalizeCharsetName("  "));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", 0, 0));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", 0, 1));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", 0, -1));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", 0, -16));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", 1, 0));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", 1, 1));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", 1, -1));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", 1, -16));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", -1, 0));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", -1, -1));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", -1, -16));
        assertEquals(-1, r.matchBinaryOpenTagEnd("", 10, 0));
        assertEquals("Chapter 1", r.firstLineTitle("", 0));
        assertEquals("Chapter 2", r.firstLineTitle("", 1));
        assertEquals("Chapter 0", r.firstLineTitle("", -1));
        assertEquals("Chapter 11", r.firstLineTitle("", 10));
    }

    @Test
    public void cases2() {
        assertEquals("Chapter 256", r.firstLineTitle("", 255));
        assertEquals("Chapter -15", r.firstLineTitle("", -16));
        assertEquals("a", r.firstLineTitle("a", 0));
        assertEquals("a", r.firstLineTitle("a", 1));
        assertEquals("a", r.firstLineTitle("a", -1));
        assertEquals("a", r.firstLineTitle("a", 10));
        assertEquals("a", r.firstLineTitle("a", 255));
        assertEquals("a", r.firstLineTitle("a", -16));
    }
}
