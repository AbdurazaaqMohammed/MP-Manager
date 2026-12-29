package io.github.abdurazaaqmohammed.domain.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SmaliIndentFormatterDomainRulesTest {
    private final SmaliIndentFormatterDomainRules r = SmaliIndentFormatterDomainRules.defaultInstance;

    @Test
    public void cases0() {
        assertEquals(-1, r.indexOutsideQuotesAndComment("", ""));
        assertEquals(-1, r.indexOutsideQuotesAndComment("", "a"));
        assertEquals(-1, r.indexOutsideQuotesAndComment("", "abc"));
        assertEquals(-1, r.indexOutsideQuotesAndComment("", "a,b"));
        assertEquals(-1, r.indexOutsideQuotesAndComment("", "/x/y/"));
        assertEquals(-1, r.indexOutsideQuotesAndComment("", " 42 "));
        assertEquals(-1, r.indexOutsideQuotesAndComment("", "0x1F"));
        assertEquals(-1, r.indexOutsideQuotesAndComment("", "true"));
        assertEquals(-1, r.indexOutsideQuotesAndComment("", "zh-CN"));
        assertEquals(-1, r.indexOutsideQuotesAndComment("", "  "));
        assertEquals(0, r.indexOutsideQuotesAndComment("a", ""));
        assertEquals(0, r.indexOutsideQuotesAndComment("a", "a"));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes(""));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes("a"));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes("abc"));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes("a,b"));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes("/x/y/"));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes(" 42 "));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes("0x1F"));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes("true"));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes("zh-CN"));
        assertEquals(0, r.countNetOpenBracesOutsideQuotes("  "));
        assertFalse(r.isEndDirective("", ""));
        assertFalse(r.isEndDirective("", "a"));
    }

    @Test
    public void cases1() {
        assertFalse(r.isEndDirective("", "abc"));
        assertFalse(r.isEndDirective("", "a,b"));
        assertFalse(r.isEndDirective("", "/x/y/"));
        assertFalse(r.isEndDirective("", " 42 "));
        assertFalse(r.isEndDirective("", "0x1F"));
        assertFalse(r.isEndDirective("", "true"));
        assertFalse(r.isEndDirective("", "zh-CN"));
        assertFalse(r.isEndDirective("", "  "));
        assertFalse(r.isEndDirective("a", ""));
        assertFalse(r.isEndDirective("a", "a"));
        assertNull(r.extractLabelName(""));
        assertNull(r.extractLabelName("a"));
        assertNull(r.extractLabelName("abc"));
        assertNull(r.extractLabelName("a,b"));
        assertNull(r.extractLabelName("/x/y/"));
        assertNull(r.extractLabelName(" 42 "));
        assertNull(r.extractLabelName("0x1F"));
        assertNull(r.extractLabelName("true"));
        assertNull(r.extractLabelName("zh-CN"));
        assertNull(r.extractLabelName("  "));
        assertEquals(0, r.countLeadingClosingBraces(""));
        assertEquals(0, r.countLeadingClosingBraces("a"));
        assertEquals(0, r.countLeadingClosingBraces("abc"));
        assertEquals(0, r.countLeadingClosingBraces("a,b"));
    }

    @Test
    public void cases2() {
        assertEquals(0, r.countLeadingClosingBraces("/x/y/"));
        assertEquals(0, r.countLeadingClosingBraces(" 42 "));
        assertEquals(0, r.countLeadingClosingBraces("0x1F"));
        assertEquals(0, r.countLeadingClosingBraces("true"));
        assertEquals(0, r.countLeadingClosingBraces("zh-CN"));
        assertEquals(0, r.countLeadingClosingBraces("  "));
    }
}
