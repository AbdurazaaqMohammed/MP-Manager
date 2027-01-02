package io.github.abdurazaaqmohammed.domain.editor.dex;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;
import io.github.abdu.domain.editor.dex.SearchQueryParseRules;

public class SearchQueryParseRulesTest {

    // --- stripHexPrefix (original lines 1665-1667) ---

    @Test
    public void stripHexPrefixTrimsAndStripsPrefix() {
        assertEquals("FF", SearchQueryParseRules.defaultInstance.stripHexPrefix("  0xFF  "));
    }

    @Test
    public void stripHexPrefixKeepsPlainText() {
        assertEquals("ff", SearchQueryParseRules.defaultInstance.stripHexPrefix("ff"));
    }

    @Test
    public void stripHexPrefixHandlesDecimalText() {
        assertEquals("12", SearchQueryParseRules.defaultInstance.stripHexPrefix(" 12 "));
    }

    @Test
    public void stripHexPrefixHandlesEmptyAndBarePrefix() {
        assertEquals("", SearchQueryParseRules.defaultInstance.stripHexPrefix(""));
        assertEquals("", SearchQueryParseRules.defaultInstance.stripHexPrefix("0x"));
    }

    // --- normalizeHexHighlight (original line 1669) ---

    @Test
    public void normalizeHexHighlightLowercases() {
        assertEquals("0xff", SearchQueryParseRules.defaultInstance.normalizeHexHighlight("FF"));
    }

    @Test
    public void normalizeHexHighlightMixedCase() {
        assertEquals("0xab", SearchQueryParseRules.defaultInstance.normalizeHexHighlight("aB"));
    }

    @Test
    public void normalizeHexHighlightEmpty() {
        assertEquals("0x", SearchQueryParseRules.defaultInstance.normalizeHexHighlight(""));
    }

    @Test
    public void normalizeHexHighlightDoesNotRecheckPrefix() {
        assertEquals("0x0x10", SearchQueryParseRules.defaultInstance.normalizeHexHighlight("0x10"));
    }

    // --- queryCouldMatchHeader (original lines 1702-1704) ---

    @Test
    public void queryCouldMatchHeaderFalseForEmpty() {
        assertFalse(SearchQueryParseRules.defaultInstance.queryCouldMatchHeader(""));
    }

    @Test
    public void queryCouldMatchHeaderTrueForHashAndKeywords() {
        assertTrue(SearchQueryParseRules.defaultInstance.queryCouldMatchHeader("#"));
        assertTrue(SearchQueryParseRules.defaultInstance.queryCouldMatchHeader("Classes.dex"));
        assertTrue(SearchQueryParseRules.defaultInstance.queryCouldMatchHeader("DEX"));
    }

    @Test
    public void queryCouldMatchHeaderFalseForPlainWords() {
        assertFalse(SearchQueryParseRules.defaultInstance.queryCouldMatchHeader("foo"));
        assertFalse(SearchQueryParseRules.defaultInstance.queryCouldMatchHeader("abc#"));
    }

    // --- splitExcludeList (original lines 1685-1688) ---

    @Test
    public void splitExcludeListEmptyString() {
        assertArrayEquals(new String[0], SearchQueryParseRules.defaultInstance.splitExcludeList(""));
    }

    @Test
    public void splitExcludeListDropsEmptyLines() {
        assertArrayEquals(new String[] {"a", "b"}, SearchQueryParseRules.defaultInstance.splitExcludeList("a\n\nb\n"));
    }

    @Test
    public void splitExcludeListTrimsTokens() {
        assertArrayEquals(new String[] {"x", "y"}, SearchQueryParseRules.defaultInstance.splitExcludeList(" x \t\n y "));
    }

    // --- hasCommonWordShape (original lines 2530, 2534-2535) ---

    @Test
    public void hasCommonWordShapeTrueForSeparators() {
        assertTrue(SearchQueryParseRules.defaultInstance.hasCommonWordShape("foo bar"));
        assertTrue(SearchQueryParseRules.defaultInstance.hasCommonWordShape("a,b"));
        assertTrue(SearchQueryParseRules.defaultInstance.hasCommonWordShape("{x}"));
    }

    @Test
    public void hasCommonWordShapeTrueForDigitStart() {
        assertTrue(SearchQueryParseRules.defaultInstance.hasCommonWordShape("1x"));
    }

    @Test
    public void hasCommonWordShapeFalseForLetterStart() {
        assertFalse(SearchQueryParseRules.defaultInstance.hasCommonWordShape("foo"));
    }

    @Test
    public void hasCommonWordShapeFalseForLStart() {
        assertFalse(SearchQueryParseRules.defaultInstance.hasCommonWordShape("Lcom/Foo;"));
    }

    // --- containsNonPoolContextChar (original lines 2548-2553) ---

    @Test
    public void containsNonPoolContextCharEmptyFalse() {
        assertFalse(SearchQueryParseRules.containsNonPoolContextChar(""));
    }

    @Test
    public void containsNonPoolContextCharTrueForBracket() {
        assertTrue(SearchQueryParseRules.containsNonPoolContextChar("()"));
    }

    @Test
    public void containsNonPoolContextCharTrueForDot() {
        assertTrue(SearchQueryParseRules.containsNonPoolContextChar("a.b"));
    }

    @Test
    public void containsNonPoolContextCharFalseForPlainWord() {
        assertFalse(SearchQueryParseRules.containsNonPoolContextChar("abc"));
    }

    // --- flattenLineBreaks (original lines 2779, 2790) ---

    @Test
    public void flattenLineBreaksReplacesNewline() {
        assertEquals("a b", SearchQueryParseRules.defaultInstance.flattenLineBreaks("a\nb"));
    }

    @Test
    public void flattenLineBreaksReplacesCarriageReturn() {
        assertEquals("a b", SearchQueryParseRules.defaultInstance.flattenLineBreaks("a\rb"));
    }

    @Test
    public void flattenLineBreaksReplacesBothInCrlf() {
        assertEquals("a  b", SearchQueryParseRules.defaultInstance.flattenLineBreaks("a\r\nb"));
    }

    @Test
    public void flattenLineBreaksEmptyString() {
        assertEquals("", SearchQueryParseRules.defaultInstance.flattenLineBreaks(""));
    }
}
