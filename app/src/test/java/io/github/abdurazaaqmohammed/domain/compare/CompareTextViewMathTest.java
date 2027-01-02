package io.github.abdurazaaqmohammed.domain.compare;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.github.difflib.text.DiffRow;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.abdu.domain.compare.core.LineDiff;
import io.github.abdu.domain.compare.CompareTextViewMath;

/** Unit tests for the pure text-comparison view calculations. */
public class CompareTextViewMathTest {

    private final CompareTextViewMath math = CompareTextViewMath.defaultInstance;

    private static LineDiff row(DiffRow.Tag tag, String oldLine, String newLine) {
        return new LineDiff(tag, oldLine, newLine, 1, 1);
    }

    @Test
    public void defaultInstanceIsPresentAndShared() {
        assertNotNull(CompareTextViewMath.defaultInstance);
    }

    @Test
    public void findNextMatchForwardWrapsFromLastIndex() {
        List<LineDiff> rows = Arrays.asList(
                row(DiffRow.Tag.EQUAL, "alpha", "alpha"),
                row(DiffRow.Tag.CHANGE, "beta", "BETA-two"),
                row(DiffRow.Tag.EQUAL, "gamma", "gamma"),
                row(DiffRow.Tag.INSERT, null, "beta-end"));
        assertEquals(1, math.findNextMatch(rows, "beta", true, -1, 1));
        assertEquals(3, math.findNextMatch(rows, "beta", true, 1, 1));
        assertEquals(1, math.findNextMatch(rows, "beta", true, 3, 1));
    }

    @Test
    public void findNextMatchBackwardWrapsFromFirstIndex() {
        List<LineDiff> rows = Arrays.asList(
                row(DiffRow.Tag.EQUAL, "beta", "beta"),
                row(DiffRow.Tag.EQUAL, "mid", "mid"),
                row(DiffRow.Tag.CHANGE, "old", "beta"),
                row(DiffRow.Tag.EQUAL, "tail", "tail"));
        assertEquals(2, math.findNextMatch(rows, "beta", true, 0, -1));
        assertEquals(0, math.findNextMatch(rows, "beta", true, 1, -1));
        assertEquals(0, math.findNextMatch(rows, "beta", true, 2, -1));
        // Non-positive direction follows the backward branch, matching the screen.
        assertEquals(2, math.findNextMatch(rows, "beta", true, 3, 0));
    }

    @Test
    public void findNextMatchHonoursCaseFlagAndLowercasedNeedle() {
        List<LineDiff> rows = Arrays.asList(
                row(DiffRow.Tag.EQUAL, "Header", "Header"),
                row(DiffRow.Tag.EQUAL, "header", "HEADER"));
        assertEquals(0, math.findNextMatch(rows, "Header", true, -1, 1));
        assertEquals(0, math.findNextMatch(rows, "header", false, -1, 1));
        assertEquals(1, math.findNextMatch(rows, "header", false, 0, 1));
        assertEquals(0, math.findNextMatch(rows, "header", false, 1, -1));
        List<LineDiff> mixed = Arrays.asList(
                row(DiffRow.Tag.EQUAL, "Alpha", "Alpha"),
                row(DiffRow.Tag.EQUAL, "Beta", "BETA"));
        assertEquals(-1, math.findNextMatch(mixed, "beta", true, -1, 1));
        assertEquals(1, math.findNextMatch(mixed, "beta", false, -1, 1));
    }

    @Test
    public void findNextMatchReturnsMinusOneWhenMissingOrEmpty() {
        assertEquals(-1, math.findNextMatch(Collections.emptyList(), "x", true, -1, 1));
        List<LineDiff> rows = Collections.singletonList(row(DiffRow.Tag.EQUAL, null, null));
        assertEquals(-1, math.findNextMatch(rows, "x", true, 0, 1));
        assertEquals(-1, math.findNextMatch(rows, "x", true, 0, -1));
    }

    @Test
    public void parseJumpLineIndexParsesValidRangeAndWhitespace() {
        assertEquals(0, math.parseJumpLineIndex("1", 10));
        assertEquals(2, math.parseJumpLineIndex(" 3 ", 10));
        assertEquals(9, math.parseJumpLineIndex(new StringBuilder("10"), 10));
    }

    @Test
    public void parseJumpLineIndexRejectsInvalidAndOutOfRangeValues() {
        String[] bad = {"0", "-1", "11", "abc", "", "   ", "1.5", "999999999999999999999"};
        for (String raw : bad) {
            assertThrowsNumberFormat(raw, 10);
        }
        assertThrowsNumberFormat(null, 10);
        assertThrowsNumberFormat("1", 0);
    }

    private void assertThrowsNumberFormat(CharSequence raw, int rowCount) {
        try {
            math.parseJumpLineIndex(raw, rowCount);
            throw new AssertionError("Expected NumberFormatException for " + raw);
        } catch (NumberFormatException expected) {
            // Expected outcome.
        }
    }

    @Test
    public void isUnifiedSubLineAvailableMatchesTagVisibility() {
        assertTrue(math.isUnifiedSubLineAvailable(DiffRow.Tag.EQUAL, 0));
        assertFalse(math.isUnifiedSubLineAvailable(DiffRow.Tag.EQUAL, 1));
        assertTrue(math.isUnifiedSubLineAvailable(DiffRow.Tag.DELETE, 0));
        assertFalse(math.isUnifiedSubLineAvailable(DiffRow.Tag.DELETE, 1));
        assertFalse(math.isUnifiedSubLineAvailable(DiffRow.Tag.INSERT, 0));
        assertTrue(math.isUnifiedSubLineAvailable(DiffRow.Tag.INSERT, 1));
        assertTrue(math.isUnifiedSubLineAvailable(DiffRow.Tag.CHANGE, 0));
        assertTrue(math.isUnifiedSubLineAvailable(DiffRow.Tag.CHANGE, 1));
        assertFalse(math.isUnifiedSubLineAvailable(DiffRow.Tag.CHANGE, 2));
        assertFalse(math.isUnifiedSubLineAvailable(DiffRow.Tag.EQUAL, -1));
        assertFalse(math.isUnifiedSubLineAvailable(null, 0));
    }

    @Test
    public void detectUnifiedSubLinePicksVisibleHalfAtBoundary() {
        assertEquals(0, math.detectUnifiedSubLine(500f, 10f, 40f, false, true));
        assertEquals(1, math.detectUnifiedSubLine(-10f, 10f, 40f, true, false));
        assertEquals(0, math.detectUnifiedSubLine(49.9f, 10f, 40f, true, true));
        assertEquals(0, math.detectUnifiedSubLine(50f, 10f, 40f, true, true));
        assertEquals(1, math.detectUnifiedSubLine(50.1f, 10f, 40f, true, true));
        assertEquals(0, math.detectUnifiedSubLine(0f, 0f, 0f, false, false));
    }

    @Test
    public void blockTextSliceClampsBoundsAndJoinsLines() {
        List<String> lines = Arrays.asList("a", "b", "c", "d");
        assertEquals("b\nc", math.blockTextSlice(lines, 1, 3));
        assertEquals("a\nb", math.blockTextSlice(lines, -5, 2));
        assertEquals("c\nd", math.blockTextSlice(lines, 2, 99));
        assertEquals("a\nb\nc\nd", math.blockTextSlice(lines, -1, 99));
    }

    @Test
    public void blockTextSliceReturnsNullForEmptyClampedRange() {
        List<String> lines = Arrays.asList("a", "b");
        assertNull(math.blockTextSlice(lines, 1, 1));
        assertNull(math.blockTextSlice(lines, 2, 1));
        assertNull(math.blockTextSlice(lines, 5, 10));
        assertNull(math.blockTextSlice(Collections.emptyList(), 0, 1));
        assertEquals("x", math.blockTextSlice(Collections.singletonList("x"), 0, 1));
    }
}
