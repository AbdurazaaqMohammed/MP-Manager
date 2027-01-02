package io.github.abdurazaaqmohammed.domain.reader.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import io.github.abdu.domain.reader.rules.QuoteMarkupRules;

/** Pure-JVM unit tests for {@link QuoteMarkupRules}; no Android or mocking framework. */
public class QuoteMarkupRulesTest {

    private static final String MARK_OPEN = "<mark class=\"reader-quote\">";
    private static final String MARK_CLOSE = "</mark>";

    private final QuoteMarkupRules rules = QuoteMarkupRules.defaultInstance();

    @Test
    public void defaultInstanceReturnsUsableInterfaceImplementation() {
        QuoteMarkupRules a = QuoteMarkupRules.defaultInstance();
        QuoteMarkupRules b = QuoteMarkupRules.defaultInstance();
        assertNotNull(a);
        assertNotNull(b);
        assertEquals("&lt;x&gt; &amp;amp;", a.escapeHtml("<x> &amp;"));
        assertEquals("x & y", b.decodeJsString("\"x & y\""));
    }

    @Test
    public void wrapQuoteTextsEmptyQuoteListLeavesHtmlUnchanged() {
        String html = "<p>Hello &amp; world</p>";
        assertEquals(html, rules.wrapQuoteTexts(html, Collections.<String>emptyList()));
        assertEquals("", rules.wrapQuoteTexts("", Collections.<String>emptyList()));
        // Empty quote strings are skipped by the variant.isEmpty() guard.
        assertEquals("<p>abc</p>", rules.wrapQuoteTexts("<p>abc</p>", Arrays.asList("", "")));
    }

    @Test
    public void wrapQuoteTextsSingleQuoteWrapsInReaderQuoteMark() {
        assertEquals("<p>" + MARK_OPEN + "Hello world" + MARK_CLOSE + "</p>",
                rules.wrapQuoteTexts("<p>Hello world</p>", List.of("Hello world")));
    }

    @Test
    public void wrapQuoteTextsMatchesEscapedVariantWhenRawTextAbsent() {
        String html = "<p>Tom &amp; Jerry &lt;3</p>";
        String expected = "<p>" + MARK_OPEN + "Tom &amp; Jerry &lt;3" + MARK_CLOSE + "</p>";
        assertEquals(expected, rules.wrapQuoteTexts(html, List.of("Tom & Jerry <3")));
    }

    @Test
    public void wrapQuoteTextsRawVariantWinsAndStopsEscapedVariant() {
        String html = "<p>Tom & Jerry | Tom &amp; Jerry</p>";
        String expected = "<p>" + MARK_OPEN + "Tom & Jerry" + MARK_CLOSE + " | Tom &amp; Jerry</p>";
        assertEquals(expected, rules.wrapQuoteTexts(html, List.of("Tom & Jerry")));
    }

    @Test
    public void wrapQuoteTextsRawInsideMarkFallsBackToEscapedOutside() {
        String html = "<p>Tom &amp; Jerry</p><mark>Tom & Jerry</mark>";
        String expected = "<p>" + MARK_OPEN + "Tom &amp; Jerry" + MARK_CLOSE
                + "</p><mark>Tom & Jerry</mark>";
        assertEquals(expected, rules.wrapQuoteTexts(html, List.of("Tom & Jerry")));
    }

    @Test
    public void wrapQuoteTextsDoesNotWrapInsideExistingMarks() {
        String html = "<p><mark class=\"reader-quote\">hello</mark> hello</p>";
        String expected = "<p><mark class=\"reader-quote\">hello</mark> "
                + MARK_OPEN + "hello" + MARK_CLOSE + "</p>";
        assertEquals(expected, rules.wrapQuoteTexts(html, List.of("hello")));

        String alreadyMarked = "<mark>hello</mark>";
        assertEquals(alreadyMarked, rules.wrapQuoteTexts(alreadyMarked, List.of("hello")));

        // Plain <mark> without class attributes also counts as an existing mark.
        String mixed = "<p><mark>quote</mark></p><p>quote</p>";
        String mixedExpected = "<p><mark>quote</mark></p><p>" + MARK_OPEN + "quote" + MARK_CLOSE + "</p>";
        assertEquals(mixedExpected, rules.wrapQuoteTexts(mixed, List.of("quote")));
    }

    @Test
    public void wrapQuoteTextsLongerQuotesTakePrecedenceRegardlessOfInputOrder() {
        String html = "<p>cat and dog</p>";
        String expected = "<p>" + MARK_OPEN + "cat and dog" + MARK_CLOSE + "</p>";

        List<String> shortFirst = new ArrayList<>(Arrays.asList("cat", "cat and dog"));
        assertEquals(expected, rules.wrapQuoteTexts(html, shortFirst));
        // Caller's list order must not be mutated by sorting a copy.
        assertEquals(Arrays.asList("cat", "cat and dog"), shortFirst);

        assertEquals(expected, rules.wrapQuoteTexts(html, List.of("cat and dog", "cat")));

        // When the long quote is absent, the short one still wraps.
        assertEquals("<p>" + MARK_OPEN + "cat" + MARK_CLOSE + "</p>",
                rules.wrapQuoteTexts("<p>cat</p>", List.of("cat and dog", "cat")));
    }

    @Test
    public void wrapQuoteTextsLongQuoteProtectsItsInnerTextFromLaterQuotes() {
        String html = "<p>abc bc</p>";
        String expected = "<p>" + MARK_OPEN + "abc" + MARK_CLOSE + " "
                + MARK_OPEN + "bc" + MARK_CLOSE + "</p>";
        assertEquals(expected, rules.wrapQuoteTexts(html, List.of("bc", "abc")));
    }

    @Test
    public void wrapQuoteTextsCapsEachVariantAtTenWraps() {
        List<String> tokens = new ArrayList<>(Collections.nCopies(13, "q"));
        String html = String.join(" ", tokens);
        String expected = String.join(" ", Collections.nCopies(10, MARK_OPEN + "q" + MARK_CLOSE))
                + " q q q";
        String out = rules.wrapQuoteTexts(html, List.of("q"));
        assertEquals(expected, out);
        assertEquals(10, countOccurrences(out, MARK_OPEN));
    }

    @Test
    public void wrapQuoteTextsSkippedExistingMarksDoNotConsumeTenWrapBudget() {
        String html = String.join(" ", Collections.nCopies(5, "<mark>q</mark>"))
                + " " + String.join(" ", Collections.nCopies(12, "q"));
        String expected = String.join(" ", Collections.nCopies(5, "<mark>q</mark>"))
                + " " + String.join(" ", Collections.nCopies(10, MARK_OPEN + "q" + MARK_CLOSE))
                + " q q";
        String out = rules.wrapQuoteTexts(html, List.of("q"));
        assertEquals(expected, out);
        assertEquals(15, countOccurrences(out, "<mark"));
    }

    @Test
    public void wrapQuoteTextsTenWrapCapAppliesPerQuote() {
        String html = String.join(" ", Collections.nCopies(12, "a"))
                + " " + String.join(" ", Collections.nCopies(12, "b"));
        String expected = String.join(" ", Collections.nCopies(10, MARK_OPEN + "a" + MARK_CLOSE))
                + " a a "
                + String.join(" ", Collections.nCopies(10, MARK_OPEN + "b" + MARK_CLOSE))
                + " b b";
        String out = rules.wrapQuoteTexts(html, List.of("a", "b"));
        assertEquals(expected, out);
        assertEquals(20, countOccurrences(out, MARK_OPEN));
    }

    @Test
    public void escapeHtmlBoundaries() {
        assertEquals("", rules.escapeHtml(null));
        assertEquals("", rules.escapeHtml(""));
        assertEquals("&amp;&lt;&gt;&quot;'", rules.escapeHtml("&<>\"'"));
        assertEquals("&amp;amp;", rules.escapeHtml("&amp;"));
        assertEquals("&lt;a href=&quot;x?a=1&amp;b=2&quot;&gt;link&lt;/a&gt;",
                rules.escapeHtml("<a href=\"x?a=1&b=2\">link</a>"));
        assertEquals("plain text", rules.escapeHtml("plain text"));
    }

    @Test
    public void decodeJsStringNullEmptyAndNullLiteralReturnEmpty() {
        assertEquals("", rules.decodeJsString(null));
        assertEquals("", rules.decodeJsString(""));
        assertEquals("", rules.decodeJsString("null"));
        assertEquals("", rules.decodeJsString("\"\""));
        assertEquals("", rules.decodeJsString("   "));
    }

    @Test
    public void decodeJsStringDecodesPlainAndEscapedJsonStrings() {
        assertEquals("hello world", rules.decodeJsString("\"hello world\""));
        assertEquals("  keep inner spaces  ", rules.decodeJsString("  \n\t\"  keep inner spaces  \" \r\n "));
        // Unicode BMP, surrogate pair, control escapes, backslash, quote, forward slash.
        String input = "\"\\u0041\\u4E2D\\n\\t\\r\\b\\f\\\\\\\"\\/\\uD83D\\uDE00\"";
        String expected = "A\u4E2D\n\t\r\b\f\\\"/\uD83D\uDE00";
        assertEquals(expected, rules.decodeJsString(input));

        // Platform JSON tokenizer allows raw newline characters inside quoted strings.
        assertEquals("line1\nline2", rules.decodeJsString("\"line1\nline2\""));
        // Lenient escape handling keeps unknown escaped characters verbatim.
        assertEquals("q", rules.decodeJsString("\"\\q\""));
    }

    @Test
    public void decodeJsStringUnquotedLiteralsAndFirstArrayElement() {
        assertEquals("42", rules.decodeJsString("42"));
        assertEquals("true", rules.decodeJsString("true"));
        assertEquals("bareword", rules.decodeJsString("bareword"));
        // Wrapped in a JSON array, element 0 is the value before the comma.
        assertEquals("alpha", rules.decodeJsString("alpha, beta"));
        // An omitted leading array slot yields Java null -> optString fallback "".
        assertEquals("", rules.decodeJsString(",\"x\""));
    }

    @Test
    public void decodeJsStringMalformedInputsFollowOriginalFallbackBranches() {
        // Unterminated string -> parse fails -> trimmed value does not end with quote -> "".
        assertEquals("", rules.decodeJsString("\"abc"));
        // Single double quote -> length < 2 in fallback -> "".
        assertEquals("", rules.decodeJsString("\""));
        // Trailing junk after string breaks array -> trimmed ends with 'k' -> "".
        assertEquals("", rules.decodeJsString("\"ok\" junk"));
        // Two quoted strings without comma break array -> fallback strips outer quotes.
        assertEquals("a\" \"b", rules.decodeJsString("\"a\" \"b\""));
        // Invalid hex unicode escape -> parse fails -> fallback strips outer quotes verbatim.
        assertEquals("\\uZZZZ", rules.decodeJsString("\"\\uZZZZ\""));
    }

    @Test
    public void wrapQuoteTextsDoesNotEscapeHtmlItselfOnlyVariants() {
        // Quote text containing characters already escaped once must wrap the escaped HTML form
        // when the raw form is absent, and leave HTML structure outside matches untouched.
        String html = "<p><b>bold</b> &amp; \"x\"</p>";
        String out = rules.wrapQuoteTexts(html, List.of("<b>bold</b>"));
        // Raw "<b>bold</b>" appears in markup and matches variant 0 verbatim (original behavior).
        assertEquals("<p>" + MARK_OPEN + "<b>bold</b>" + MARK_CLOSE + " &amp; \"x\"</p>", out);
        assertTrue(out.contains("&amp; \"x\""));
    }

    private static int countOccurrences(String text, String needle) {
        int count = 0;
        int from = 0;
        while (true) {
            int at = text.indexOf(needle, from);
            if (at < 0) return count;
            count++;
            from = at + needle.length();
        }
    }
}
