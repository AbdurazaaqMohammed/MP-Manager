package io.github.abdu.util.diff;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import io.github.abdu.util.diff.DiffDelta;
import io.github.abdu.util.diff.DiffKind;

public class DiffHunkTest {

    @Test
    public void adjacentDeltasMergeIntoOneHunk() {
        List<DiffDelta> deltas = Arrays.asList(
                new DiffDelta(DiffKind.CHANGE, 0, 1, 0, 1),
                new DiffDelta(DiffKind.INSERT, 1, 1, 1, 2));
        List<DiffHunk> hunks = DiffHunk.group(deltas, 3);
        assertEquals(1, hunks.size());
        DiffHunk hunk = hunks.get(0);
        assertEquals(DiffKind.CHANGE, hunk.kind);
        assertEquals(0, hunk.oldStart);
        assertEquals(1, hunk.oldEnd);
        assertEquals(0, hunk.newStart);
        assertEquals(2, hunk.newEnd);
        assertEquals(0, hunk.firstDelta);
    }

    @Test
    public void distantDeltasSplitWithContext() {
        List<DiffDelta> deltas = Arrays.asList(
                new DiffDelta(DiffKind.CHANGE, 0, 1, 0, 1),
                new DiffDelta(DiffKind.CHANGE, 20, 21, 20, 21));
        assertEquals(2, DiffHunk.group(deltas, 3).size());
        // 2 * context = 14 elements; the gap is 19, so still split.
        assertEquals(2, DiffHunk.group(deltas, 9).size());
        // context 10 fills the gap.
        assertEquals(1, DiffHunk.group(deltas, 10).size());
    }

    @Test
    public void equalGapAtThresholdMerges() {
        List<DiffDelta> deltas = Arrays.asList(
                new DiffDelta(DiffKind.CHANGE, 0, 1, 0, 1),
                new DiffDelta(DiffKind.CHANGE, 7, 8, 7, 8));
        assertEquals(1, DiffHunk.group(deltas, 3).size());
    }

    @Test
    public void insertsAndDeletesMergeIntoChange() {
        List<DiffDelta> deltas = Arrays.asList(
                new DiffDelta(DiffKind.DELETE, 2, 5, 2, 2),
                new DiffDelta(DiffKind.INSERT, 5, 5, 2, 4));
        List<DiffHunk> hunks = DiffHunk.group(deltas, 3);
        assertEquals(1, hunks.size());
        assertEquals(DiffKind.CHANGE, hunks.get(0).kind);
        assertEquals(3, hunks.get(0).oldCount());
        assertEquals(2, hunks.get(0).newCount());
    }

    @Test
    public void pureInsertStaysInsert() {
        List<DiffDelta> deltas = Arrays.asList(
                new DiffDelta(DiffKind.INSERT, 4, 4, 4, 5),
                new DiffDelta(DiffKind.INSERT, 4, 4, 5, 7));
        List<DiffHunk> hunks = DiffHunk.group(deltas, 3);
        assertEquals(1, hunks.size());
        assertEquals(DiffKind.INSERT, hunks.get(0).kind);
        assertEquals(0, hunks.get(0).oldCount());
        assertEquals(3, hunks.get(0).newCount());
    }

    @Test
    public void emptyAndNullProduceNoHunks() {
        assertTrue(DiffHunk.group(null, 3).isEmpty());
        assertTrue(DiffHunk.group(java.util.Collections.emptyList(), 3).isEmpty());
    }

    @Test
    public void constructorValidatesKindAndRanges() {
        DiffHunk hunk = new DiffHunk(DiffKind.CHANGE, 1, 3, 1, 4, 0);
        assertEquals(DiffKind.CHANGE, hunk.kind);
        assertEquals(2, hunk.oldCount());
        assertEquals(3, hunk.newCount());

        try {
            new DiffHunk(null, 0, 1, 0, 1, 0);
            fail("expected rejection");
        } catch (NullPointerException expected) {
            // expected
        }
        expectIllegalArgument(() -> new DiffHunk(DiffKind.CHANGE, -1, 1, 0, 1, 0));
        expectIllegalArgument(() -> new DiffHunk(DiffKind.CHANGE, 2, 1, 0, 1, 0));
        expectIllegalArgument(() -> new DiffHunk(DiffKind.CHANGE, 0, 1, -1, 1, 0));
        expectIllegalArgument(() -> new DiffHunk(DiffKind.CHANGE, 0, 1, 2, 1, 0));
        expectIllegalArgument(() -> new DiffHunk(DiffKind.CHANGE, 0, 1, 0, 1, -1));
    }

    private static void expectIllegalArgument(Runnable construction) {
        try {
            construction.run();
            fail("expected rejection");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }

    @Test
    public void negativeContextRejected() {
        try {
            DiffHunk.group(java.util.Collections.<DiffDelta>emptyList(), -1);
            fail("expected rejection");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
