package io.github.abdu.util.diff;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import io.github.abdu.util.text.TextDiffEngine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import io.github.abdu.util.diff.DiffDelta;
import io.github.abdu.util.diff.DiffKind;
import io.github.abdu.util.diff.LineDeltas;

public class LineDeltasTest {

    @Test
    public void changedAndInsertedLinesBecomeDeltas() {
        List<TextDiffEngine.DiffLine> rows = diff(
                lines("a", "b", "c", "d"),
                lines("a", "x", "c", "d", "e"));
        List<DiffDelta> deltas = LineDeltas.fromRows(rows);
        assertEquals(2, deltas.size());
        assertEquals(new DiffDelta(DiffKind.CHANGE, 1, 2, 1, 2), deltas.get(0));
        assertEquals(new DiffDelta(DiffKind.INSERT, 4, 4, 4, 5), deltas.get(1));
    }

    @Test
    public void deletedLineKeepsBothPositions() {
        List<DiffDelta> deltas = LineDeltas.fromRows(
                diff(lines("a", "b", "c"), lines("a", "c")));
        assertEquals(1, deltas.size());
        assertEquals(new DiffDelta(DiffKind.DELETE, 1, 2, 1, 1), deltas.get(0));
    }

    @Test
    public void equalInputHasNoDeltas() {
        assertTrue(LineDeltas.fromRows(
                diff(lines("a", "b", "c"), lines("a", "b", "c"))).isEmpty());
    }

    @Test
    public void whitespaceModeCollapsesIgnoredChanges() {
        List<TextDiffEngine.DiffLine> rows = TextDiffEngine.buildDiff(
                lines("a", "  b"), true,
                lines("a", "b"), true,
                TextDiffEngine.IgnoreMode.TRIM, true);
        assertTrue(LineDeltas.fromRows(rows).isEmpty());
    }

    @Test
    public void whitespaceEmptyChangeAfterDroppedBlankKeepsOwnRange() {
        // WHITESPACE_EMPTY drops the blank lines, so the engine never emits
        // rows for them. A delta after a dropped blank must start at its own
        // row's index, not bridge back over the blank at index 1.
        //
        // With a trailing equal "b" the engine reports an INSERT of "x" at
        // new index 2; starting from the previous row's cursor would have
        // reported new[1,3), swallowing the dropped blank.
        List<TextDiffEngine.DiffLine> rows = TextDiffEngine.buildDiff(
                lines("a", "", "b"), true,
                lines("a", "", "x", "b"), true,
                TextDiffEngine.IgnoreMode.WHITESPACE_EMPTY, true);
        List<DiffDelta> deltas = LineDeltas.fromRows(rows);
        assertEquals(1, deltas.size());
        assertEquals(new DiffDelta(DiffKind.INSERT, 1, 1, 2, 3), deltas.get(0));

        // Without the trailing equal line the same shape is a CHANGE of the
        // line at index 2 on both sides; the cursor-based start would have
        // reported old[1,3) new[1,3) instead of [2,3) on both sides.
        List<TextDiffEngine.DiffLine> changeRows = TextDiffEngine.buildDiff(
                lines("a", "", "b"), true,
                lines("a", "", "x"), true,
                TextDiffEngine.IgnoreMode.WHITESPACE_EMPTY, true);
        List<DiffDelta> changeDeltas = LineDeltas.fromRows(changeRows);
        assertEquals(1, changeDeltas.size());
        assertEquals(new DiffDelta(DiffKind.CHANGE, 2, 3, 2, 3), changeDeltas.get(0));
    }

    @Test
    public void adjacentChangesShareOneHunk() {
        List<TextDiffEngine.DiffLine> rows = diff(
                lines("a", "b", "c", "d"),
                lines("a", "x", "c", "y"));
        List<DiffHunk> hunks = LineDeltas.toHunks(rows, 3);
        assertEquals(1, hunks.size());
        assertEquals(DiffKind.CHANGE, hunks.get(0).kind);
    }

    @Test
    public void distantChangesSplit() {
        String[] left = new String[20];
        String[] right = new String[20];
        for (int i = 0; i < left.length; i++) {
            left[i] = "line" + i;
            right[i] = i == 0 || i == 19 ? "changed" + i : "line" + i;
        }
        List<DiffHunk> hunks = LineDeltas.toHunks(diff(lines(left), lines(right)), 3);
        assertEquals(2, hunks.size());
    }

    private static List<TextDiffEngine.DiffLine> diff(List<String> left, List<String> right) {
        return TextDiffEngine.buildDiff(left, true, right, true,
                TextDiffEngine.IgnoreMode.NONE, true);
    }

    private static List<String> lines(String... values) {
        return Arrays.asList(values);
    }
}
