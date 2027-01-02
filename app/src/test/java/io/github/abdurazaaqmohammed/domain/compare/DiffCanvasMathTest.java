package io.github.abdurazaaqmohammed.domain.compare;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;
import io.github.abdu.domain.compare.DiffCanvasMath;

public class DiffCanvasMathTest {

    private static final float EPS = 1e-4f;

    @Test
    public void sanitizeHandlesNullEmptyAndCleanText() {
        assertEquals("", DiffCanvasMath.sanitizeDisplayText(null, 4096));
        assertEquals("", DiffCanvasMath.sanitizeDisplayText("", 4096));
        String clean = "plain ASCII 123";
        assertSame(clean, DiffCanvasMath.sanitizeDisplayText(clean, 4096));
    }

    @Test
    public void sanitizeReplacesTabsAndControlChars() {
        assertEquals("a  b", DiffCanvasMath.sanitizeDisplayText("a\tb", 4096));
        assertEquals("\uFFFD\uFFFD\uFFFD\uFFFD",
                DiffCanvasMath.sanitizeDisplayText("\n\r\u0001\u007F", 4096));
    }

    @Test
    public void sanitizeCollapsesLongNulRunsOnlyAtSixteen() {
        String fifteen = "x" + repeat('\0', 15) + "y";
        assertEquals("x" + repeat('\uFFFD', 15) + "y", DiffCanvasMath.sanitizeDisplayText(fifteen, 4096));
        String sixteen = "x" + repeat('\0', 16) + "y";
        assertEquals("x[00×16]y", DiffCanvasMath.sanitizeDisplayText(sixteen, 4096));
    }

    @Test
    public void sanitizeTruncatesAtMaxCharsBeforeExpanding() {
        assertEquals("abcd", DiffCanvasMath.sanitizeDisplayText("abcdefgh", 4));
        String nulRunPastLimit = repeat('\0', 16);
        assertEquals(repeat('\uFFFD', 10), DiffCanvasMath.sanitizeDisplayText(nulRunPastLimit, 10));
    }

    @Test
    public void inlineRangesEqualStringsHaveNoHighlights() {
        DiffCanvasMath.InlineRanges r = DiffCanvasMath.computeInlineRanges("hello", "hello", 4096, 256);
        assertEquals(0, r.leftRanges.length);
        assertEquals(0, r.rightRanges.length);
    }

    @Test
    public void inlineRangesHandlePureInsertAndDelete() {
        DiffCanvasMath.InlineRanges ins = DiffCanvasMath.computeInlineRanges("abcd", "abXcd", 4096, 256);
        assertArrayEquals(new int[0], ins.leftRanges);
        assertArrayEquals(new int[]{2, 3}, ins.rightRanges);

        DiffCanvasMath.InlineRanges del = DiffCanvasMath.computeInlineRanges("abXcd", "abcd", 4096, 256);
        assertArrayEquals(new int[]{2, 3}, del.leftRanges);
        assertArrayEquals(new int[0], del.rightRanges);
    }

    @Test
    public void inlineRangesTrackLcsMatchesInsideMiddle() {
        DiffCanvasMath.InlineRanges r = DiffCanvasMath.computeInlineRanges("aXcYe", "aBcYd", 4096, 256);
        assertArrayEquals(new int[]{1, 2, 4, 5}, r.leftRanges);
        assertArrayEquals(new int[]{1, 2, 4, 5}, r.rightRanges);

        DiffCanvasMath.InlineRanges single = DiffCanvasMath.computeInlineRanges("abXcd", "abYcd", 4096, 256);
        assertArrayEquals(new int[]{2, 3}, single.leftRanges);
        assertArrayEquals(new int[]{2, 3}, single.rightRanges);
    }

    @Test
    public void inlineRangesFallBackPastDpLimitAndCapLength() {
        DiffCanvasMath.InlineRanges fallback = DiffCanvasMath.computeInlineRanges("ab12345cd", "abXYZWcd", 4096, 3);
        assertArrayEquals(new int[]{2, 7}, fallback.leftRanges);
        assertArrayEquals(new int[]{2, 6}, fallback.rightRanges);

        DiffCanvasMath.InlineRanges capped = DiffCanvasMath.computeInlineRanges("abcXYZdef", "abcUVWdef", 5, 256);
        assertArrayEquals(new int[]{3, 5}, capped.leftRanges);
        assertArrayEquals(new int[]{3, 5}, capped.rightRanges);
    }

    @Test
    public void findLineForVisualRowMapsRowsAndSkipsEmptyLines() {
        assertEquals(0, DiffCanvasMath.findLineForVisualRow(new int[]{0, 2, 5}, 0));
        assertEquals(0, DiffCanvasMath.findLineForVisualRow(new int[]{0, 2, 5}, 1));
        assertEquals(1, DiffCanvasMath.findLineForVisualRow(new int[]{0, 2, 5}, 2));
        assertEquals(1, DiffCanvasMath.findLineForVisualRow(new int[]{0, 2, 5}, 4));
        assertEquals(2, DiffCanvasMath.findLineForVisualRow(new int[]{0, 2, 2, 5}, 2));
        assertEquals(0, DiffCanvasMath.findLineForVisualRow(new int[]{0, 2, 5}, -5));
        assertEquals(1, DiffCanvasMath.findLineForVisualRow(new int[]{0, 2, 5}, 99));
    }

    @Test
    public void findHunkForTrackRowBinarySearchesAndClamps() {
        int[] starts = {0, 3, 10};
        assertEquals(0, DiffCanvasMath.findHunkForTrackRow(starts, 0, 1f));
        assertEquals(0, DiffCanvasMath.findHunkForTrackRow(starts, 2, -5f));
        assertEquals(0, DiffCanvasMath.findHunkForTrackRow(starts, 2, 2.9f));
        assertEquals(1, DiffCanvasMath.findHunkForTrackRow(starts, 2, 3f));
        assertEquals(1, DiffCanvasMath.findHunkForTrackRow(starts, 2, 9.5f));
        assertEquals(1, DiffCanvasMath.findHunkForTrackRow(starts, 2, 50f));
    }

    @Test
    public void findHunkForLeftRowMatchesOriginalBoundaryRules() {
        int[] starts = {0, 5, 10};
        int[] ends = {3, 8, 12};
        assertEquals(0, DiffCanvasMath.findHunkForLeftRow(starts, ends, 0, 1));
        assertEquals(0, DiffCanvasMath.findHunkForLeftRow(starts, ends, 2, 1));
        assertEquals(1, DiffCanvasMath.findHunkForLeftRow(starts, ends, 2, 3));
        assertEquals(1, DiffCanvasMath.findHunkForLeftRow(starts, ends, 2, 6));
        assertEquals(1, DiffCanvasMath.findHunkForLeftRow(starts, ends, 2, 99));
    }

    @Test
    public void mapPaneScrollYInterpolatesAndClamps() {
        int[] trackStarts = {0, 10, 20};
        int[] paneStarts = {0, 2, 12};
        int[] paneEnds = {2, 6, 22};
        assertEquals(0f, DiffCanvasMath.mapPaneScrollY(0, 0f, 2, trackStarts, paneStarts, paneEnds, 20f), EPS);
        assertEquals(20f, DiffCanvasMath.mapPaneScrollY(0, 5f, 2, trackStarts, paneStarts, paneEnds, 20f), EPS);
        assertEquals(80f, DiffCanvasMath.mapPaneScrollY(1, 15f, 2, trackStarts, paneStarts, paneEnds, 20f), EPS);
        assertEquals(0f, DiffCanvasMath.mapPaneScrollY(0, -5f, 2, trackStarts, paneStarts, paneEnds, 20f), EPS);
        assertEquals(40f, DiffCanvasMath.mapPaneScrollY(0, 50f, 2, trackStarts, paneStarts, paneEnds, 20f), EPS);
        assertEquals(0f, DiffCanvasMath.mapPaneScrollY(-1, 5f, 2, trackStarts, paneStarts, paneEnds, 20f), EPS);
        assertEquals(0f, DiffCanvasMath.mapPaneScrollY(2, 5f, 2, trackStarts, paneStarts, paneEnds, 20f), EPS);
        assertEquals(40f, DiffCanvasMath.mapPaneScrollY(0, 4f, 1, new int[]{4, 4},
                new int[]{2, 4}, new int[]{4, 4}, 20f), EPS);
    }

    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }
}
