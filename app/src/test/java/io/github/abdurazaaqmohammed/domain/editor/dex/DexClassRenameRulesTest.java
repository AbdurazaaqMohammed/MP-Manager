package io.github.abdurazaaqmohammed.domain.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.dex.DexClassRenameRules;

public class DexClassRenameRulesTest {
    private final DexClassRenameRules r = DexClassRenameRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals(-1, r.findClosingQuote("", 0));
        assertEquals(-1, r.findClosingQuote("", 1));
        assertEquals(-1, r.findClosingQuote("", -1));
        assertEquals(-1, r.findClosingQuote("", 10));
        assertEquals(-1, r.findClosingQuote("", 255));
        assertEquals(-1, r.findClosingQuote("a", 0));
        assertEquals(-1, r.findClosingQuote("a", 1));
        assertEquals(-1, r.findClosingQuote("a", -1));
        assertEquals(-1, r.findClosingQuote("a", 10));
        assertEquals(-1, r.findClosingQuote("a", 255));
        assertEquals(-1, r.findClosingQuote("abc", 0));
        assertEquals(-1, r.findClosingQuote("abc", 1));
        assertEquals(-1, r.scanTypeVarEnd("", 0));
        assertEquals(-1, r.scanTypeVarEnd("", 1));
        assertEquals(-1, r.scanTypeVarEnd("", -1));
        assertEquals(-1, r.scanTypeVarEnd("", 10));
        assertEquals(-1, r.scanTypeVarEnd("", 255));
        assertEquals(-1, r.scanTypeVarEnd("a", 0));
        assertEquals(-1, r.scanTypeVarEnd("a", 1));
        assertEquals(-1, r.scanTypeVarEnd("a", -1));
        assertEquals(-1, r.scanTypeVarEnd("a", 10));
        assertEquals(-1, r.scanTypeVarEnd("a", 255));
        assertEquals(-1, r.scanTypeVarEnd("abc", 0));
        assertEquals(-1, r.scanTypeVarEnd("abc", 1));
    }

    @Test
    public void cases1() {
        assertTrue(r.canStartDescriptor("", 0));
        assertTrue(r.canStartDescriptor("a", 0));
        assertFalse(r.canStartDescriptor("a", 1));
        assertTrue(r.canStartDescriptor("abc", 0));
        assertFalse(r.canStartDescriptor("abc", 1));
        assertTrue(r.canStartDescriptor("a,b", 0));
        assertFalse(r.canStartDescriptor("a,b", 1));
        assertTrue(r.canStartSignatureType("", 0));
        assertTrue(r.canStartSignatureType("a", 0));
        assertFalse(r.canStartSignatureType("a", 1));
        assertTrue(r.canStartSignatureType("abc", 0));
        assertFalse(r.canStartSignatureType("abc", 1));
        assertTrue(r.canStartSignatureType("a,b", 0));
        assertFalse(r.canStartSignatureType("a,b", 1));
        assertTrue(r.isDescriptorNameChar('a'));
        assertTrue(r.isDescriptorNameChar('0'));
        assertFalse(r.isDescriptorNameChar(','));
        assertTrue(r.isDescriptorNameChar('/'));
    }
}
