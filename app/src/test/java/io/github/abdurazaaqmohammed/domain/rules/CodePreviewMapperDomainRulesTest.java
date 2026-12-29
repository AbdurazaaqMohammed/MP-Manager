package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CodePreviewMapperDomainRulesTest {
    private final CodePreviewMapperDomainRules r = CodePreviewMapperDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals(1, r.skipQuoted("a", 0));
        assertEquals(3, r.skipQuoted("abc", 0));
        assertEquals(3, r.skipQuoted("abc", 1));
        assertEquals(3, r.skipQuoted("a,b", 0));
        assertEquals(3, r.skipQuoted("a,b", 1));
        assertEquals(-1, r.findTagEnd("", 0));
        assertEquals(-1, r.findTagEnd("", 1));
        assertEquals(-1, r.findTagEnd("", -1));
        assertEquals(-1, r.findTagEnd("", 10));
        assertEquals(-1, r.findTagEnd("", 255));
        assertEquals(-1, r.findTagEnd("a", 0));
        assertEquals(-1, r.findTagEnd("a", 1));
        assertEquals(-1, r.findTagEnd("a", -1));
        assertEquals(-1, r.findTagEnd("a", 10));
        assertEquals(-1, r.findTagEnd("a", 255));
        assertEquals(-1, r.findTagEnd("abc", 0));
        assertEquals(-1, r.findTagEnd("abc", 1));
        assertEquals("", r.extractLineAtOffset("", 0));
        assertEquals("", r.extractLineAtOffset("", 1));
        assertEquals("", r.extractLineAtOffset("", -1));
        assertEquals("", r.extractLineAtOffset("", 10));
        assertEquals("", r.extractLineAtOffset("", 255));
        assertEquals("", r.extractLineAtOffset("", -16));
        assertEquals("a", r.extractLineAtOffset("a", 0));
    }

    @Test
    public void cases1() {
        assertEquals("a", r.extractLineAtOffset("a", 1));
        assertEquals("a", r.extractLineAtOffset("a", -1));
        assertEquals("a", r.extractLineAtOffset("a", 10));
        assertEquals("a", r.extractLineAtOffset("a", 255));
        assertEquals("a", r.extractLineAtOffset("a", -16));
        assertEquals(1, r.offsetToLine1Based("", 0));
        assertEquals(1, r.offsetToLine1Based("", 1));
        assertEquals(1, r.offsetToLine1Based("", -1));
        assertEquals(1, r.offsetToLine1Based("", 10));
        assertEquals(1, r.offsetToLine1Based("", 255));
        assertEquals(1, r.offsetToLine1Based("", -16));
        assertEquals(1, r.offsetToLine1Based("a", 0));
        assertEquals(1, r.offsetToLine1Based("a", 1));
        assertEquals(1, r.offsetToLine1Based("a", -1));
        assertEquals(1, r.offsetToLine1Based("a", 10));
        assertEquals(1, r.offsetToLine1Based("a", 255));
        assertEquals(1, r.offsetToLine1Based("a", -16));
    }
}
