package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.apk.ArscCompareEngineRules;

public class ArscCompareEngineRulesTest {
    private final ArscCompareEngineRules r = ArscCompareEngineRules.defaultInstance;

    @Test
    public void isValidXmlTagNameCases0() {
        assertFalse(r.isValidXmlTagName(""));
        assertTrue(r.isValidXmlTagName("a"));
        assertTrue(r.isValidXmlTagName("abc"));
        assertFalse(r.isValidXmlTagName("a,b"));
        assertFalse(r.isValidXmlTagName("/x/y/"));
        assertFalse(r.isValidXmlTagName(" 42 "));
        assertFalse(r.isValidXmlTagName("0x1F"));
        assertTrue(r.isValidXmlTagName("true"));
        assertTrue(r.isValidXmlTagName("zh-CN"));
        assertFalse(r.isValidXmlTagName("  "));
        assertEquals(" (0x00000000)", r.appendHexIdIfMissing("", 0));
        assertEquals(" (0x00000001)", r.appendHexIdIfMissing("", 1));
        assertEquals(" (0xffffffff)", r.appendHexIdIfMissing("", -1));
        assertEquals(" (0x0000000a)", r.appendHexIdIfMissing("", 10));
        assertEquals(" (0x000000ff)", r.appendHexIdIfMissing("", 255));
        assertEquals(" (0xfffffff0)", r.appendHexIdIfMissing("", -16));
        assertEquals("a (0x00000000)", r.appendHexIdIfMissing("a", 0));
        assertEquals("a (0x00000001)", r.appendHexIdIfMissing("a", 1));
        assertEquals("a (0xffffffff)", r.appendHexIdIfMissing("a", -1));
        assertEquals("a (0x0000000a)", r.appendHexIdIfMissing("a", 10));
        assertEquals("a (0x000000ff)", r.appendHexIdIfMissing("a", 255));
        assertEquals("a (0xfffffff0)", r.appendHexIdIfMissing("a", -16));
    }
}
