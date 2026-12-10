package io.github.abdurazaaqmohammed.util.diff;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import io.github.abdurazaaqmohammed.util.text.TextDiffEngine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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
