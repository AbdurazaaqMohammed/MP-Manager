package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MarkdownHtmlRendererDomainRulesTest {
    private final MarkdownHtmlRendererDomainRules r = MarkdownHtmlRendererDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals(-1, r.findMatchingBracket("", 0));
        assertEquals(-1, r.findMatchingBracket("", 1));
        assertEquals(-1, r.findMatchingBracket("", 10));
        assertEquals(-1, r.findMatchingBracket("", 255));
        assertEquals(-1, r.findMatchingBracket("a", 0));
        assertEquals(-1, r.findMatchingBracket("a", 1));
        assertEquals(-1, r.findMatchingBracket("a", 10));
        assertEquals(-1, r.findMatchingBracket("a", 255));
        assertEquals(-1, r.findMatchingBracket("abc", 0));
        assertEquals(-1, r.findMatchingBracket("abc", 1));
        assertEquals(-1, r.findMatchingBracket("abc", 10));
        assertEquals(-1, r.findMatchingBracket("abc", 255));
        assertEquals("", r.stripLinkTitle(""));
        assertEquals("a", r.stripLinkTitle("a"));
        assertEquals("abc", r.stripLinkTitle("abc"));
        assertEquals("a,b", r.stripLinkTitle("a,b"));
        assertEquals("/x/y/", r.stripLinkTitle("/x/y/"));
        assertEquals(" 42 ", r.stripLinkTitle(" 42 "));
        assertEquals("0x1F", r.stripLinkTitle("0x1F"));
        assertEquals("true", r.stripLinkTitle("true"));
        assertEquals("zh-CN", r.stripLinkTitle("zh-CN"));
        assertEquals("  ", r.stripLinkTitle("  "));
        assertFalse(r.isSetextUnderline(""));
        assertFalse(r.isSetextUnderline("a"));
    }

    @Test
    public void cases1() {
        assertFalse(r.isSetextUnderline("abc"));
        assertFalse(r.isSetextUnderline("a,b"));
        assertFalse(r.isSetextUnderline("/x/y/"));
        assertFalse(r.isSetextUnderline(" 42 "));
        assertFalse(r.isSetextUnderline("0x1F"));
        assertFalse(r.isSetextUnderline("true"));
        assertFalse(r.isSetextUnderline("zh-CN"));
        assertFalse(r.isSetextUnderline("  "));
        assertEquals("", r.stripBlockquotePrefix(""));
        assertEquals("a", r.stripBlockquotePrefix("a"));
        assertEquals("abc", r.stripBlockquotePrefix("abc"));
        assertEquals("a,b", r.stripBlockquotePrefix("a,b"));
        assertEquals("/x/y/", r.stripBlockquotePrefix("/x/y/"));
        assertEquals("42 ", r.stripBlockquotePrefix(" 42 "));
        assertEquals("0x1F", r.stripBlockquotePrefix("0x1F"));
        assertEquals("true", r.stripBlockquotePrefix("true"));
        assertEquals("zh-CN", r.stripBlockquotePrefix("zh-CN"));
        assertEquals("", r.stripBlockquotePrefix("  "));
        assertFalse(r.hasScheme(""));
        assertFalse(r.hasScheme("a"));
        assertFalse(r.hasScheme("abc"));
        assertFalse(r.hasScheme("a,b"));
        assertFalse(r.hasScheme("/x/y/"));
        assertFalse(r.hasScheme(" 42 "));
    }

    @Test
    public void cases2() {
        assertFalse(r.hasScheme("0x1F"));
        assertFalse(r.hasScheme("true"));
        assertFalse(r.hasScheme("zh-CN"));
        assertFalse(r.hasScheme("  "));
        assertEquals("a", r.escapeHtmlChar('a'));
        assertEquals("0", r.escapeHtmlChar('0'));
        assertEquals(",", r.escapeHtmlChar(','));
        assertEquals("/", r.escapeHtmlChar('/'));
        assertTrue(r.isBlank(""));
        assertFalse(r.isBlank("a"));
        assertFalse(r.isBlank("abc"));
        assertFalse(r.isBlank("a,b"));
        assertFalse(r.isBlank("/x/y/"));
        assertFalse(r.isBlank(" 42 "));
        assertFalse(r.isBlank("0x1F"));
        assertFalse(r.isBlank("true"));
        assertFalse(r.isBlank("zh-CN"));
        assertTrue(r.isBlank("  "));
        assertEquals(0, r.leadingWidth(""));
        assertEquals(1, r.leadingWidth("a"));
        assertEquals(3, r.leadingWidth("abc"));
        assertEquals(3, r.leadingWidth("a,b"));
        assertEquals(5, r.leadingWidth("/x/y/"));
        assertEquals(4, r.leadingWidth(" 42 "));
    }

    @Test
    public void cases3() {
        assertEquals(4, r.leadingWidth("0x1F"));
        assertEquals(4, r.leadingWidth("true"));
        assertEquals(5, r.leadingWidth("zh-CN"));
        assertEquals(2, r.leadingWidth("  "));
    }
}
