package io.github.abdurazaaqmohammed.domain.re;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;
import io.github.abdu.domain.re.CfgGraphRules;

public class CfgGraphRulesTest {
    private final CfgGraphRules r = CfgGraphRules.defaultInstance;

    @Test
    public void isReturnCases0() {
        assertFalse(r.isReturn("", ""));
        assertFalse(r.isReturn("", "a"));
        assertFalse(r.isReturn("", "abc"));
        assertFalse(r.isReturn("", "a,b"));
        assertFalse(r.isReturn("", "/x/y/"));
        assertFalse(r.isReturn("", " 42 "));
        assertFalse(r.isReturn("", "0x1F"));
        assertFalse(r.isReturn("", "true"));
        assertFalse(r.isReturn("", "zh-CN"));
        assertFalse(r.isReturn("", "  "));
        assertFalse(r.isReturn("a", ""));
        assertFalse(r.isReturn("a", "a"));
        assertEquals("", r.normalizeReg(""));
        assertEquals("a", r.normalizeReg("a"));
        assertEquals("abc", r.normalizeReg("abc"));
        assertEquals("a,b", r.normalizeReg("a,b"));
        assertEquals("/x/y/", r.normalizeReg("/x/y/"));
        assertEquals(" 42 ", r.normalizeReg(" 42 "));
        assertEquals("0x1f", r.normalizeReg("0x1F"));
        assertEquals("true", r.normalizeReg("true"));
        assertEquals("zh-cn", r.normalizeReg("zh-CN"));
        assertEquals("  ", r.normalizeReg("  "));
    }
}