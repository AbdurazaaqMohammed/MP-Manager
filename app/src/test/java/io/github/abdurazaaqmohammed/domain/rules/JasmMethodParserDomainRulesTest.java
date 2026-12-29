package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class JasmMethodParserDomainRulesTest {
    private final JasmMethodParserDomainRules r = JasmMethodParserDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals("", r.withoutComment(""));
        assertEquals("a", r.withoutComment("a"));
        assertEquals("abc", r.withoutComment("abc"));
        assertEquals("a,b", r.withoutComment("a,b"));
        assertEquals("/x/y/", r.withoutComment("/x/y/"));
        assertEquals(" 42 ", r.withoutComment(" 42 "));
        assertEquals("0x1F", r.withoutComment("0x1F"));
        assertEquals("true", r.withoutComment("true"));
        assertEquals("zh-CN", r.withoutComment("zh-CN"));
        assertEquals("  ", r.withoutComment("  "));
        assertFalse(r.isLabelName(""));
        assertTrue(r.isLabelName("a"));
        assertTrue(r.isLabelName("abc"));
        assertFalse(r.isLabelName("a,b"));
        assertFalse(r.isLabelName("/x/y/"));
        assertFalse(r.isLabelName(" 42 "));
        assertTrue(r.isLabelName("0x1F"));
        assertTrue(r.isLabelName("true"));
        assertFalse(r.isLabelName("zh-CN"));
        assertFalse(r.isLabelName("  "));
    }
}
