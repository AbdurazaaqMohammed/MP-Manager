package io.github.abdurazaaqmohammed.domain.crypto;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;
import io.github.abdu.domain.crypto.FileCryptoRules;

public class FileCryptoRulesTest {
    private final FileCryptoRules r = FileCryptoRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals(0, r.scoreEnglish(""));
        assertEquals(0, r.scoreEnglish("a"));
        assertEquals(0, r.scoreEnglish("abc"));
        assertEquals(0, r.scoreEnglish("a,b"));
        assertEquals(0, r.scoreEnglish("/x/y/"));
        assertEquals(2, r.scoreEnglish(" 42 "));
        assertEquals(0, r.scoreEnglish("0x1F"));
        assertEquals(0, r.scoreEnglish("true"));
        assertEquals(0, r.scoreEnglish("zh-CN"));
        assertEquals(2, r.scoreEnglish("  "));
        assertFalse(r.isKnownBinaryType(""));
        assertFalse(r.isKnownBinaryType("a"));
        assertFalse(r.isKnownBinaryType("abc"));
        assertFalse(r.isKnownBinaryType("a,b"));
        assertFalse(r.isKnownBinaryType("/x/y/"));
        assertFalse(r.isKnownBinaryType(" 42 "));
        assertFalse(r.isKnownBinaryType("0x1F"));
        assertFalse(r.isKnownBinaryType("true"));
        assertFalse(r.isKnownBinaryType("zh-CN"));
        assertFalse(r.isKnownBinaryType("  "));
    }
}