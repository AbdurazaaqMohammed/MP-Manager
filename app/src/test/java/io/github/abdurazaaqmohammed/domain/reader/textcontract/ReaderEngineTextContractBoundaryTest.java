package io.github.abdurazaaqmohammed.domain.reader.textcontract;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.Test;

import io.github.abdurazaaqmohammed.domain.reader.core.ReaderEngine;

/**
 * Boundary and cross-method contract tests for the pure text/HTML static helpers on
 * {@link ReaderEngine}. Expected values follow the exact source algorithms (no Android runtime).
 */
public class ReaderEngineTextContractBoundaryTest {

    private static final String CHAPTER_PREFIX =
            "<html><head><meta charset=\"utf-8\"><!--READER_STYLE--></head><body>";
    private static final String CHAPTER_SUFFIX = "</body></html>";

    // ---------------------------------------------------------------------
    // escapeHtml
    // ---------------------------------------------------------------------

    @Test
    public void escapeHtml_nullAndEmpty_returnEmptyString() {
        assertEquals("", ReaderEngine.escapeHtml(null));
        assertEquals("", ReaderEngine.escapeHtml(""));
    }

    @Test
    public void escapeHtml_escapesFourCharsButLeavesSingleQuoteUnescaped() {
        assertEquals("&amp;&lt;&gt;&quot;'", ReaderEngine.escapeHtml("&<>\"'"));
        assertEquals("&lt;tag a=&quot;1&quot; b='2'&gt;&amp;amp;&lt;/tag&gt;",
                ReaderEngine.escapeHtml("<tag a=\"1\" b='2'>&amp;</tag>"));
    }

    @Test
    public void escapeHtml_replacesAmpersandFirstSoGeneratedEntitiesAreNotReescaped() {
        // Input '&amp;' becomes '&amp;amp;' because '&' runs before '<'/'>'/'"'.
        assertEquals("&lt;a&gt;&amp;&lt;/a&gt;", ReaderEngine.escapeHtml("<a>&</a>"));
        assertEquals("中'文'&amp;&lt;", ReaderEngine.escapeHtml("中'文'&<"));
    }

    // ---------------------------------------------------------------------
    // chapterHtml
    // ---------------------------------------------------------------------

    @Test
    public void chapterHtml_wrapsBodyVerbatimWithoutEscapingOrStrippingNewlines() {
        assertEquals(CHAPTER_PREFIX + CHAPTER_SUFFIX, ReaderEngine.chapterHtml(""));
        String body = "<p>a &amp; b</p>\n";
        assertEquals(CHAPTER_PREFIX + body + CHAPTER_SUFFIX, ReaderEngine.chapterHtml(body));
    }

    @Test
    public void chapterHtml_composesWithTextToHtmlParagraphsKeepingSingleStylePlaceholder() {
        String paragraphs = ReaderEngine.textToHtmlParagraphs("  1 < 2 & 'three' \r\n four  ");
        assertEquals("<p>1 &lt; 2 &amp; 'three' four</p>\n", paragraphs);

        String page = ReaderEngine.chapterHtml(paragraphs);
        assertEquals(CHAPTER_PREFIX + "<p>1 &lt; 2 &amp; 'three' four</p>\n" + CHAPTER_SUFFIX, page);
        int firstPlaceholder = page.indexOf("<!--READER_STYLE-->");
        assertTrue(firstPlaceholder >= 0 && firstPlaceholder < page.indexOf("<body>"));
        assertEquals(firstPlaceholder, page.lastIndexOf("<!--READER_STYLE-->"));
    }

    // ---------------------------------------------------------------------
    // textToHtmlParagraphs
    // ---------------------------------------------------------------------

    @Test
    public void textToHtmlParagraphs_nullEmptyAndWhitespaceOnly_returnEmptyString() {
        assertEquals("", ReaderEngine.textToHtmlParagraphs(null));
        assertEquals("", ReaderEngine.textToHtmlParagraphs(""));
        assertEquals("", ReaderEngine.textToHtmlParagraphs("   \r\n\t \r  "));
        assertEquals("", ReaderEngine.textToHtmlParagraphs("\n\r\n\r  \n\n"));
    }

    @Test
    public void textToHtmlParagraphs_mixedLineBreaksCollapseBlankRunsAndJoinNonBlankLines() {
        // "\r\r\n" becomes "\r\n" after the "\r\n" pass, then "\n\n" after the lone-'\r' pass,
        // which creates an empty line (paragraph break) between "qux" and "quux".
        String input = " \tfoo & bar \r\n baz \rqux\r\r\nquux\n\n\n  corge  ";
        assertEquals("<p>foo &amp; bar baz qux</p>\n<p>quux</p>\n<p>corge</p>\n",
                ReaderEngine.textToHtmlParagraphs(input));
    }

    @Test
    public void textToHtmlParagraphs_trimsEachLineJoinsWithSingleSpaceAndEscapesOutput() {
        String input = "  <b>alpha</b>  \n  \"beta\" & 'gamma'  \n\n   <delta>  \n";
        assertEquals("<p>&lt;b&gt;alpha&lt;/b&gt; &quot;beta&quot; &amp; 'gamma'</p>\n"
                        + "<p>&lt;delta&gt;</p>\n",
                ReaderEngine.textToHtmlParagraphs(input));
    }

    @Test
    public void textToHtmlParagraphs_leadingAndRepeatedBlankLinesNeverEmitEmptyParagraphs() {
        String input = "\n\r\n\r  \nfirst\n\n\nsecond\n\n";
        assertEquals("<p>first</p>\n<p>second</p>\n", ReaderEngine.textToHtmlParagraphs(input));
    }

    // ---------------------------------------------------------------------
    // splitText
    // ---------------------------------------------------------------------

    @Test
    public void splitText_nullEmptyAndBreakOnlyReturnSingletonListWithEmptyString() {
        List<String> fromNull = ReaderEngine.splitText(null, 10);
        assertEquals(Collections.singletonList(""), fromNull);

        List<String> fromEmpty = ReaderEngine.splitText("", 10);
        assertEquals(Collections.singletonList(""), fromEmpty);
        assertEquals(1, fromEmpty.size());

        // "\n".split("\n") yields zero paragraphs, so chunks.isEmpty() appends "" at the end.
        assertEquals(Collections.singletonList(""), ReaderEngine.splitText("\n", 5));
    }

    @Test
    public void splitText_exactLimitNotSplitOneCharOverHardCuts() {
        assertEquals(Collections.singletonList("abcdef"), ReaderEngine.splitText("abcdef", 6));
        assertEquals(Arrays.asList("abcdef", "g"), ReaderEngine.splitText("abcdefg", 6));
    }

    @Test
    public void splitText_paragraphPackingIgnoresSeparatorNewlineInLengthCheck() {
        // 3 + 2 == maxChars(5): not flushed even though joined chunk "abc\nde" has length 6.
        assertEquals(Collections.singletonList("abc\nde"), ReaderEngine.splitText("abc\nde", 5));
        // 3 + 3 > 5: flushed before "def", and no leading '\n' is added to the fresh current buffer.
        assertEquals(Arrays.asList("abc", "def"), ReaderEngine.splitText("abc\ndef", 5));
        assertEquals(Arrays.asList("aaa\nbbbb", "cc"), ReaderEngine.splitText("aaa\nbbbb\ncc", 7));
    }

    @Test
    public void splitText_lastIndexOfIncludesOffsetPlusMaxCharsPositionAndSkipsFollowingSpaces() {
        // Space sits exactly at index offset + maxChars (5): lastIndexOf(' ', 5) finds it at 5,
        // chunk is substring(0, 5), then space-skip advances offset past index 5.
        assertEquals(Arrays.asList("abcde", "fghij"),
                ReaderEngine.splitText("abcde fghij", 5));

        // Four spaces at indices 4..7: lastIndexOf(' ', 6) returns 6, so two spaces (indices 4,5)
        // stay inside chunk 0 while spaces at 6,7 are skipped after the cut.
        assertEquals(Arrays.asList("abcd  ", "efghij", "k"),
                ReaderEngine.splitText("abcd    efghijk", 6));

        // Space only at offset (index 0): cut == offset fails cut > offset, forcing hard cut at maxChars.
        assertEquals(Arrays.asList(" abcd", "efg"),
                ReaderEngine.splitText(" abcdefg", 5));
    }

    @Test
    public void splitText_partialRemainderMergesWithNextParagraphAndInternalBlankLinesKept() {
        assertEquals(Arrays.asList("abcd", "efgh", "ij\nxy"),
                ReaderEngine.splitText("abcdefghij\nxy", 4));
        // Unlike textToHtmlParagraphs, splitText keeps internal blank lines as '\n' in the chunk.
        assertEquals(Collections.singletonList("a\n\nb"), ReaderEngine.splitText("a\n\nb", 20));
        assertEquals(Collections.singletonList("a\nb\nc"), ReaderEngine.splitText("a\r\nb\rc", 20));
    }

    // ---------------------------------------------------------------------
    // splitSpeechChunks
    // ---------------------------------------------------------------------

    @Test
    public void splitSpeechChunks_nullEmptyAndBlankReturnEmptyListUnlikeSplitText() {
        assertEquals(Collections.emptyList(), ReaderEngine.splitSpeechChunks(null, 10));
        assertEquals(Collections.emptyList(), ReaderEngine.splitSpeechChunks("", 10));
        assertEquals(Collections.emptyList(), ReaderEngine.splitSpeechChunks("  \n\t ", 10));
    }

    @Test
    public void splitSpeechChunks_periodRequiresFollowingWhitespaceAndChinesePeriodNeverSplits() {
        // '.' at index 6 in sentence window [5, 9] followed by space at 7 -> cut = 7, then space skipped.
        assertEquals(Arrays.asList("abcdef.", "ghijkl"),
                ReaderEngine.splitSpeechChunks("abcdef. ghijkl", 10));

        // Same '.' without following whitespace is NOT a boundary -> hard cut at end = 10.
        assertEquals(Arrays.asList("abcdef.ghi", "jkl"),
                ReaderEngine.splitSpeechChunks("abcdef.ghijkl", 10));

        // Chinese full stop U+3002 is not in {'.', '!', '?', '\u2026'}: no whitespace -> hard cut at 10.
        assertEquals(Arrays.asList("abcdef。ghi", "jkl"),
                ReaderEngine.splitSpeechChunks("abcdef。ghijkl", 10));

        // With a space after '。', whitespace fallback cuts at i = 8 (charAt(7) == ' '), not at '。'.
        assertEquals(Arrays.asList("abcdef。", "ghijkl"),
                ReaderEngine.splitSpeechChunks("abcdef。 ghijkl", 10));
    }

    @Test
    public void splitSpeechChunks_supportedSentenceTerminatorsAllCutAfterPunctuation() {
        assertEquals(Arrays.asList("abcdef!", "ghijkl"),
                ReaderEngine.splitSpeechChunks("abcdef! ghijkl", 10));
        assertEquals(Arrays.asList("abcdef?", "ghijkl"),
                ReaderEngine.splitSpeechChunks("abcdef? ghijkl", 10));
        assertEquals(Arrays.asList("abcdef\u2026", "ghijkl"),
                ReaderEngine.splitSpeechChunks("abcdef\u2026 ghijkl", 10));
    }

    @Test
    public void splitSpeechChunks_sentenceScanOnlyCoversSecondHalfOfWindow() {
        // '.' at index 2 is before minSentence = 0 + max(1, 6/2) = 3, so sentence scan skips it;
        // whitespace fallback then cuts at space index 3 (cut = 4), trimmed to "ab.".
        assertEquals(Arrays.asList("ab.", "cd", "efgh"),
                ReaderEngine.splitSpeechChunks("ab. cd efgh", 6));

        // minSentence = 6: '.' after "Mr" (index 2) is outside [6, 11], so space at 9 wins.
        assertEquals(Arrays.asList("Mr. Smith", "went. Home"),
                ReaderEngine.splitSpeechChunks("Mr. Smith went. Home", 12));
    }

    @Test
    public void splitSpeechChunks_newlineBeatsPlainWhitespaceInWindowAndRightmostBoundaryWins() {
        // Space at index 10 is in [minSentence=5, end-1=10], but plain spaces are ignored during
        // the sentence scan, so '\n' at index 6 wins (cut = 7), then trim removes '\n'.
        assertEquals(Arrays.asList("abcdef", "ghi jklm", "nopq"),
                ReaderEngine.splitSpeechChunks("abcdef\nghi jklm nopq", 11));

        // Scanning backward from end-1 finds '\n' at index 8 before '.' at index 4; cut = 9,
        // substring(0, 9) includes '\n' which is stripped by trim().
        assertEquals(Arrays.asList("abcd. ef", "ghijkl mno"),
                ReaderEngine.splitSpeechChunks("abcd. ef\nghijkl mno", 11));
    }

    @Test
    public void splitSpeechChunks_nonPositiveMaxCharsClampedToOneCharacterPerChunk() {
        assertEquals(Arrays.asList("a", "b", "c", "d"),
                ReaderEngine.splitSpeechChunks("ab cd", 0));
        assertEquals(Arrays.asList("a", "b", "c", "d"),
                ReaderEngine.splitSpeechChunks("ab cd", -7));
        assertEquals(Collections.singletonList("z"), ReaderEngine.splitSpeechChunks("z", 0));
    }

    @Test
    public void splitSpeechChunks_whitespaceFallbackThenHardCutWhenWindowHasNoWhitespace() {
        assertEquals(Arrays.asList("alpha", "beta", "gamma"),
                ReaderEngine.splitSpeechChunks("alpha beta gamma", 9));
        assertEquals(Arrays.asList("abcd", "efgh", "ijk"),
                ReaderEngine.splitSpeechChunks("abcdefghijk", 4));
    }

    // ---------------------------------------------------------------------
    // sanitizeSpeechText
    // ---------------------------------------------------------------------

    @Test
    public void sanitizeSpeechText_validSurrogatePairsKeptIntactEvenAdjacentToLetters() {
        assertEquals("a\uD83D\uDE00b\uD83D\uDE80c",
                ReaderEngine.sanitizeSpeechText("a\uD83D\uDE00b\uD83D\uDE80c"));
        assertEquals("\uD83D\uDE00", ReaderEngine.sanitizeSpeechText("\u0000\uD83D\uDE00\u0000"));
    }

    @Test
    public void sanitizeSpeechText_loneSurrogatesBecomeSpacesThenCollapseAndTrim() {
        assertEquals("x y", ReaderEngine.sanitizeSpeechText("x\uDC00y"));
        assertEquals("end", ReaderEngine.sanitizeSpeechText("end\uD83D"));
        assertEquals("start", ReaderEngine.sanitizeSpeechText("\uDC00start"));
        assertEquals("a b", ReaderEngine.sanitizeSpeechText("a\uD83D\uD83Db"));
        assertEquals("m n", ReaderEngine.sanitizeSpeechText("m\uDE00\uD83Dn"));
        // First high surrogate is lone -> space; second high + low form a valid pair kept next to 'r'.
        assertEquals("q \uD83D\uDE00r", ReaderEngine.sanitizeSpeechText("q\uD83D\uD83D\uDE00r"));
    }

    @Test
    public void sanitizeSpeechText_isoControlsIncludingDelAndC1BecomeSingleCollapsedSpace() {
        assertEquals("a b", ReaderEngine.sanitizeSpeechText("a\u0000\u001F\u007F\u0085\u009F\t\r\nb"));
        assertEquals("mid", ReaderEngine.sanitizeSpeechText("\u007F\u0001  mid \u009F\u0002"));
        assertEquals("", ReaderEngine.sanitizeSpeechText("\u0000\u0001\uD83D"));
        assertEquals("", ReaderEngine.sanitizeSpeechText(null));
    }

    @Test
    public void crossPipeline_splitSpeechChunksSlicesUtf16SoSanitizeAfterChunkingDropsSplitEmoji() {
        String text = "abcd\uD83D\uDE00efghij";

        // splitSpeechChunks works on raw UTF-16 indices and is not surrogate-aware:
        // maxChars=5 cuts between high (index 4) and low (index 5) surrogates.
        List<String> pieces = ReaderEngine.splitSpeechChunks(text, 5);
        assertEquals(Arrays.asList("abcd\uD83D", "\uDE00efgh", "ij"), pieces);
        assertEquals("abcd", ReaderEngine.sanitizeSpeechText(pieces.get(0)));
        assertEquals("efgh", ReaderEngine.sanitizeSpeechText(pieces.get(1)));
        assertEquals("ij", ReaderEngine.sanitizeSpeechText(pieces.get(2)));

        // With limit=6 the cut lands after the low surrogate, so the pair stays intact.
        assertEquals(Arrays.asList("abcd\uD83D\uDE00", "efghij"),
                ReaderEngine.splitSpeechChunks(text, 6));
    }

    // ---------------------------------------------------------------------
    // stripExtension
    // ---------------------------------------------------------------------

    @Test
    public void stripExtension_noDotOrDotAtIndexZeroReturnedUnchanged() {
        assertEquals("README", ReaderEngine.stripExtension("README"));
        assertEquals("", ReaderEngine.stripExtension(""));
        assertEquals(".hidden", ReaderEngine.stripExtension(".hidden"));
        assertEquals(".", ReaderEngine.stripExtension("."));
    }

    @Test
    public void stripExtension_multipleSuffixesStripOnlyLastDotSegment() {
        assertEquals("archive.tar", ReaderEngine.stripExtension("archive.tar.gz"));
        assertEquals("archive.tar.gz", ReaderEngine.stripExtension("archive.tar.gz.bak"));
        // Second dot is at index 7 (> 0), so lastIndexOf rule wins over leading-dot protection.
        assertEquals(".hidden", ReaderEngine.stripExtension(".hidden.txt"));
        assertEquals("dir/file", ReaderEngine.stripExtension("dir/file.txt"));
    }

    @Test
    public void stripExtension_trailingDotAndDirectoryDotFollowPureLastIndexOfRule() {
        assertEquals("file", ReaderEngine.stripExtension("file."));
        assertEquals(".", ReaderEngine.stripExtension(".."));
        // Algorithm is pure lastIndexOf('.') with no path separator check: dot inside dir name wins.
        assertEquals("dir", ReaderEngine.stripExtension("dir.name/file"));
    }
}
