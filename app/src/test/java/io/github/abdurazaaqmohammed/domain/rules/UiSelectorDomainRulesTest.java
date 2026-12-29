package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UiSelectorDomainRulesTest {
    private final UiSelectorDomainRules r = UiSelectorDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals("", r.normalizeAttr(""));
        assertEquals("a", r.normalizeAttr("a"));
        assertEquals("abc", r.normalizeAttr("abc"));
        assertEquals("a,b", r.normalizeAttr("a,b"));
        assertEquals("/x/y/", r.normalizeAttr("/x/y/"));
        assertEquals("42", r.normalizeAttr(" 42 "));
        assertEquals("0x1f", r.normalizeAttr("0x1F"));
        assertEquals("true", r.normalizeAttr("true"));
        assertEquals("zhcn", r.normalizeAttr("zh-CN"));
        assertEquals("", r.normalizeAttr("  "));
        assertFalse(r.isBooleanAttr(""));
        assertFalse(r.isBooleanAttr("a"));
        assertFalse(r.isBooleanAttr("abc"));
        assertFalse(r.isBooleanAttr("a,b"));
        assertFalse(r.isBooleanAttr("/x/y/"));
        assertFalse(r.isBooleanAttr(" 42 "));
        assertFalse(r.isBooleanAttr("0x1F"));
        assertFalse(r.isBooleanAttr("true"));
        assertFalse(r.isBooleanAttr("zh-CN"));
        assertFalse(r.isBooleanAttr("  "));
        assertFalse(r.isNumericAttr(""));
        assertFalse(r.isNumericAttr("a"));
        assertFalse(r.isNumericAttr("abc"));
        assertFalse(r.isNumericAttr("a,b"));
    }

    @Test
    public void cases1() {
        assertFalse(r.isNumericAttr("/x/y/"));
        assertFalse(r.isNumericAttr(" 42 "));
        assertFalse(r.isNumericAttr("0x1F"));
        assertFalse(r.isNumericAttr("true"));
        assertFalse(r.isNumericAttr("zh-CN"));
        assertFalse(r.isNumericAttr("  "));
        assertEquals(-9223372036854775808L, r.parseLong(""));
        assertEquals(-9223372036854775808L, r.parseLong("a"));
        assertEquals(-9223372036854775808L, r.parseLong("abc"));
        assertEquals(-9223372036854775808L, r.parseLong("a,b"));
        assertEquals(-9223372036854775808L, r.parseLong("/x/y/"));
        assertEquals(42L, r.parseLong(" 42 "));
        assertEquals(-9223372036854775808L, r.parseLong("0x1F"));
        assertEquals(-9223372036854775808L, r.parseLong("true"));
        assertEquals(-9223372036854775808L, r.parseLong("zh-CN"));
        assertEquals(-9223372036854775808L, r.parseLong("  "));
    }
}
