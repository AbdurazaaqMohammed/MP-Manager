package io.github.abdurazaaqmohammed.domain.reader.quoteedge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.reader.rules.QuoteMarkupRules;

/** Pure-JVM boundary tests for {@link QuoteMarkupRules} not duplicated by the base suite. */
public class QuoteMarkupRulesEdgeTest {

    private static final String MARK_OPEN = "<mark class=\"reader-quote\">";
    private static final String MARK_CLOSE = "</mark>";
    private static final String BS = "\\";

    private final QuoteMarkupRules rules = QuoteMarkupRules.defaultInstance();

    private static String jsonString(String inner) {
        return "\"" + inner + "\"";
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

    @Test
    public void decodeJsStringTopBranchNullEmptyAndExactNullOnly() {
        assertEquals("", rules.decodeJsString(null));
        assertEquals("", rules.decodeJsString(""));
        assertEquals("", rules.decodeJsString("null"));

        // Variants that miss the exact top-branch check parse as literal/string "null" instead.
        assertEquals("null", rules.decodeJsString(" null "));
        assertEquals("null", rules.decodeJsString("NULL"));
        assertEquals("null", rules.decodeJsString(jsonString("null")));
    }

    @Test
    public void decodeJsStringEachJsonEscapeIndividuallyInArrayPath() {
        assertEquals("\"", rules.decodeJsString(jsonString(BS + "\"")));
        assertEquals(BS, rules.decodeJsString(jsonString(BS + BS)));
        assertEquals("/", rules.decodeJsString(jsonString(BS + "/")));
        assertEquals("\n", rules.decodeJsString(jsonString(BS + "n")));
        assertEquals("\r", rules.decodeJsString(jsonString(BS + "r")));
        assertEquals("\t", rules.decodeJsString(jsonString(BS + "t")));
        assertEquals("\b", rules.decodeJsString(jsonString(BS + "b")));
        assertEquals("\f", rules.decodeJsString(jsonString(BS + "f")));

        // Mixed escaped and unescaped forward slashes decode identically.
        assertEquals("a/b/c", rules.decodeJsString(jsonString("a" + BS + "/b/c")));

        // Double backslash followed by 'n' is a literal backslash plus 'n', not a newline.
        String backslashThenN = rules.decodeJsString(jsonString(BS + BS + "n"));
        assertEquals(BS + "n", backslashThenN);
        assertEquals(2, backslashThenN.length());

        // A unicode-escaped quote decodes to '"' inside the value without closing the string.
        assertEquals("a\"b", rules.decodeJsString(jsonString("a" + BS + "u0022" + "b")));
    }

    @Test
    public void decodeJsStringLowercaseUnicodeAndSurrogatePairBoundaries() {
        assertEquals("\u4e2d", rules.decodeJsString(jsonString(BS + "u4e2d")));
        assertEquals("\u0000\uFFFF", rules.decodeJsString(jsonString(BS + "u0000" + BS + "uffff")));

        String emoji = rules.decodeJsString(jsonString(BS + "ud83d" + BS + "ude00"));
        assertEquals("\uD83D\uDE00", emoji);
        assertEquals(2, emoji.length());
        assertEquals(1, emoji.codePointCount(0, emoji.length()));
        assertEquals(0x1F600, emoji.codePointAt(0));

        String mixed = rules.decodeJsString(
                jsonString(BS + "u4e2d" + BS + "ud83d" + BS + "ude00" + "abc"));
        assertEquals("\u4e2d\uD83D\uDE00abc", mixed);
        assertEquals(6, mixed.length());
        assertEquals(5, mixed.codePointCount(0, mixed.length()));
    }

    @Test
    public void decodeJsStringSingleQuotedJsStringEscapePath() {
        // JsArrayElementReader accepts single-quoted strings and decodes escapes via default branch.
        String singleQuoted = "'" + "it" + BS + "'" + "s " + "\"" + "ok" + "\"" + "'";
        assertEquals("it's \"ok\"", rules.decodeJsString(singleQuoted));
    }

    @Test
    public void decodeJsStringRawUnescapedNewlinesAndControlCharsInsideQuotes() {
        // Raw CR, LF, CRLF and tab inside quotes are kept verbatim (not normalized or rejected).
        assertEquals("a\r\nb\rc\td", rules.decodeJsString(jsonString("a\r\nb\rc\td")));
        assertEquals("x\fy\bz", rules.decodeJsString(jsonString("x\fy\bz")));

        // Newlines between tokens act as whitespace separators in the wrapped array.
        String twoElementsAcrossLines = jsonString("first") + "\r\n,\n" + jsonString("second");
        assertEquals("first", rules.decodeJsString(twoElementsAcrossLines));
    }

    @Test
    public void decodeJsStringRawNewlineBreaksUnquotedLiteralThenFailsFallback() {
        assertEquals("foo", rules.decodeJsString("foo"));
        // Without surrounding quotes, 'foo\nbar' parses literal 'foo' then fails on separator 'b'.
        assertEquals("", rules.decodeJsString("foo\nbar"));
    }

    @Test
    public void decodeJsStringFallbackOuterQuoteAndTrimConditions() {
        // Both succeed through normal array element decoding rather than fallback stripping.
        assertEquals("abc", rules.decodeJsString(jsonString("abc")));
        assertEquals("abc", rules.decodeJsString("abc"));

        // Barewords with inner spaces or adjacent tokens fail array parsing; not quote-wrapped -> "".
        assertEquals("", rules.decodeJsString("abc def"));
        assertEquals("", rules.decodeJsString("abc " + jsonString("def")));

        // Multiline mixed text that trims to start AND end with '"' -> substring(1, len - 1).
        String wrappedMixed = " \t" + jsonString("first") + "\n" + jsonString("second") + " \r\n";
        assertEquals("first\"\n\"second", rules.decodeJsString(wrappedMixed));

        // Multiline mixed text failing either boundary check returns "".
        assertEquals("", rules.decodeJsString("\n" + jsonString("line1") + "\nplain line2\n"));
        assertEquals("", rules.decodeJsString("plain \"quoted\"\ntext\""));

        // trim() shrinking the value to a lone quote fails trimmed.length() >= 2.
        assertEquals("", rules.decodeJsString("  \n \" \t "));
    }

    @Test
    public void decodeJsStringFallbackDoesNotUnescapeInnerBackslashes() {
        String first = "a" + BS + "n" + "b";
        String second = "c" + BS + "t" + "d";
        String value = jsonString(first) + " " + jsonString(second);

        String decoded = rules.decodeJsString(value);
        assertEquals(first + "\" \"" + second, decoded);
        assertFalse(decoded.contains("\n"));
        assertFalse(decoded.contains("\t"));

        // Input is quote + backslash + quote: backslash escapes the inner quote in array parsing,
        // leaving an unterminated string; fallback strips outer quotes and returns lone backslash.
        assertEquals(BS, rules.decodeJsString("\"" + BS + "\""));

        // Four consecutive quotes fail array parsing and strip only the outermost pair.
        assertEquals("\"\"", rules.decodeJsString("\"\"\"\""));
    }

    @Test
    public void decodeJsStringLiteralNumberConversionsAndRejectedContainers() {
        assertEquals("-42", rules.decodeJsString("-42"));
        assertEquals("16", rules.decodeJsString("0x10"));
        assertEquals("8", rules.decodeJsString("010"));
        assertEquals("3.5", rules.decodeJsString("3.50"));
        assertEquals("false", rules.decodeJsString("FALSE"));

        // Object or array literals as first element throw inside readValue; fallback is not quoted.
        assertEquals("", rules.decodeJsString("{\"a\":1}"));
        assertEquals("", rules.decodeJsString("[\"a\",\"b\"]"));
    }

    @Test
    public void decodeJsStringLenientSeparatorsAndLineCommentNewlineBoundary() {
        assertEquals("ok", rules.decodeJsString(jsonString("ok") + ","));
        assertEquals("a", rules.decodeJsString(jsonString("a") + ";" + jsonString("b")));
        assertEquals("ok", rules.decodeJsString("/*lead*/ " + jsonString("ok") + " /*tail*/ "));

        // A trailing '//' comment without a newline swallows the appended ']' and fails parsing.
        assertEquals("", rules.decodeJsString(jsonString("ok") + " // tail"));
        // With a newline, the comment ends before ']' so the wrapped array closes cleanly.
        assertEquals("ok", rules.decodeJsString(jsonString("ok") + " // tail\n"));
    }

    @Test
    public void wrapQuoteTextsTwelveRepeatedSameLengthWordWrapsTenMarksExactly() {
        String html = "<div>" + String.join(" | ", Collections.nCopies(12, "echo")) + "</div>";
        String expected = "<div>"
                + String.join(" | ", Collections.nCopies(10, MARK_OPEN + "echo" + MARK_CLOSE))
                + " | echo | echo</div>";

        String out = rules.wrapQuoteTexts(html, Collections.singletonList("echo"));
        assertEquals(expected, out);
        assertEquals(10, countOccurrences(out, "<mark"));
        assertEquals(10, countOccurrences(out, MARK_OPEN));
    }

    @Test
    public void wrapQuoteTextsSameLengthDistinctQuotesEachGetTenWrapBudget() {
        List<String> tokens = new ArrayList<>();
        List<String> expectedTokens = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            tokens.add("alpha");
            tokens.add("bravo");
        }
        // First 10 occurrences of each equal-length word sit in the first 20 interleaved slots.
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            expectedTokens.add(i < 20 ? MARK_OPEN + token + MARK_CLOSE : token);
        }

        List<String> quotes = new ArrayList<>(Arrays.asList("bravo", "alpha"));
        String out = rules.wrapQuoteTexts(String.join(" ", tokens), quotes);

        assertEquals(String.join(" ", expectedTokens), out);
        assertEquals(20, countOccurrences(out, "<mark"));
        assertEquals(20, countOccurrences(out, MARK_OPEN));
        assertEquals(Arrays.asList("bravo", "alpha"), quotes);
    }

    @Test
    public void wrapQuoteTextsDuplicateEntriesInQuoteListHaveSeparateTenCaps() {
        // Two identical entries in quoteTexts: pass 1 wraps 10, pass 2 skips marked occurrences
        // via insideMark and wraps the remaining 2 (so 12 marks total, not 10).
        String html12 = "<div>" + String.join(" ", Collections.nCopies(12, "zebra")) + "</div>";
        List<String> marked12 = new ArrayList<>(Collections.nCopies(12, MARK_OPEN + "zebra" + MARK_CLOSE));
        String expected12 = "<div>" + String.join(" ", marked12) + "</div>";

        String out12 = rules.wrapQuoteTexts(html12, Arrays.asList("zebra", "zebra"));
        assertEquals(expected12, out12);
        assertEquals(12, countOccurrences(out12, "<mark"));
        assertEquals(12, countOccurrences(out12, MARK_OPEN));

        // With 25 occurrences, pass 1 caps at 10 and pass 2 caps at its own 10 -> 20 wrapped, 5 left.
        String html25 = String.join(" ", Collections.nCopies(25, "zebra"));
        List<String> expectedTokens = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            expectedTokens.add(i < 20 ? MARK_OPEN + "zebra" + MARK_CLOSE : "zebra");
        }
        String out25 = rules.wrapQuoteTexts(html25, Arrays.asList("zebra", "zebra"));
        assertEquals(String.join(" ", expectedTokens), out25);
        assertEquals(20, countOccurrences(out25, "<mark"));
    }

    @Test
    public void wrapQuoteTextsAllHtmlSpecialCharsRawVariantPath() {
        String quote = "a & b < c > d \"e\"";
        String html = "<p>" + quote + "</p><p>unchanged &amp; text</p>";
        String expected = "<p>" + MARK_OPEN + quote + MARK_CLOSE + "</p><p>unchanged &amp; text</p>";

        String out = rules.wrapQuoteTexts(html, List.of(quote));
        assertEquals(expected, out);
        assertEquals(1, countOccurrences(out, "<mark"));
    }

    @Test
    public void wrapQuoteTextsAllHtmlSpecialCharsEscapedVariantPaths() {
        String quote = "a & b < c > d \"e\"";
        String escaped = "a &amp; b &lt; c &gt; d &quot;e&quot;";
        assertEquals(escaped, rules.escapeHtml(quote));

        // Escaped-only HTML matches variant 1 and wraps the escaped text verbatim.
        String html = "<p>" + escaped + "</p>";
        String expected = "<p>" + MARK_OPEN + escaped + MARK_CLOSE + "</p>";
        String out = rules.wrapQuoteTexts(html, List.of(quote));
        assertEquals(expected, out);
        assertEquals(1, countOccurrences(out, "<mark"));

        // Escaped match already inside <mark> is skipped; second outside match wraps.
        // Note "<mark" count includes the pre-existing plain <mark> element.
        String withExisting = "<p><mark>" + escaped + "</mark> " + escaped + "</p>";
        String expectedWithExisting = "<p><mark>" + escaped + "</mark> "
                + MARK_OPEN + escaped + MARK_CLOSE + "</p>";
        String outExisting = rules.wrapQuoteTexts(withExisting, List.of(quote));
        assertEquals(expectedWithExisting, outExisting);
        assertEquals(2, countOccurrences(outExisting, "<mark"));
        assertEquals(1, countOccurrences(outExisting, MARK_OPEN));
    }

    @Test
    public void wrapQuoteTextsEscapedVariantTenCapWhenRawVariantAbsent() {
        String quote = "<&>\"";
        String escaped = "&lt;&amp;&gt;&quot;";
        assertEquals(escaped, rules.escapeHtml(quote));

        String html = String.join("|", Collections.nCopies(12, escaped));
        List<String> expectedTokens = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            expectedTokens.add(i < 10 ? MARK_OPEN + escaped + MARK_CLOSE : escaped);
        }

        String out = rules.wrapQuoteTexts(html, List.of(quote));
        assertEquals(String.join("|", expectedTokens), out);
        assertEquals(10, countOccurrences(out, "<mark"));
        assertEquals(10, countOccurrences(out, MARK_OPEN));
    }

    @Test
    public void wrapQuoteTextsRawPriorityBeatsDocumentOrderAndPartialRawSuppressesEscaped() {
        // Escaped occurrence is earlier in the HTML, but variant 0 (raw) runs first and wins.
        String htmlOrder = "<p>A &amp; B | A & B</p>";
        String expectedOrder = "<p>A &amp; B | " + MARK_OPEN + "A & B" + MARK_CLOSE + "</p>";
        assertEquals(expectedOrder, rules.wrapQuoteTexts(htmlOrder, List.of("A & B")));

        // Even fewer than 10 raw hits set wrappedCount > 0 and stop the escaped variant completely.
        String escapedToken = "A &amp; B";
        String htmlPartial = "<p>A & B / A & B</p><div>"
                + String.join("|", Collections.nCopies(12, escapedToken)) + "</div>";
        String expectedPartial = "<p>" + MARK_OPEN + "A & B" + MARK_CLOSE + " / "
                + MARK_OPEN + "A & B" + MARK_CLOSE + "</p><div>"
                + String.join("|", Collections.nCopies(12, escapedToken)) + "</div>";

        String outPartial = rules.wrapQuoteTexts(htmlPartial, List.of("A & B"));
        assertEquals(expectedPartial, outPartial);
        assertEquals(2, countOccurrences(outPartial, "<mark"));
    }

    @Test
    public void wrapQuoteTextsEmptyQuoteElementsSkippedButWhitespaceOnlyWraps() {
        // null elements are not guarded by the implementation, so only non-null entries are passed.
        List<String> input = new ArrayList<>(Arrays.asList("", "cat", "", "dog", ""));
        String html = "<p>cat and dog</p>";
        String expected = "<p>" + MARK_OPEN + "cat" + MARK_CLOSE + " and "
                + MARK_OPEN + "dog" + MARK_CLOSE + "</p>";

        assertEquals(expected, rules.wrapQuoteTexts(html, input));
        assertEquals(Arrays.asList("", "cat", "", "dog", ""), input);

        // A single space is not empty, so variant.isEmpty() does not skip it.
        assertEquals("<p>a" + MARK_OPEN + " " + MARK_CLOSE + "b</p>",
                rules.wrapQuoteTexts("<p>a b</p>", Arrays.asList("", " ")));
    }
}
