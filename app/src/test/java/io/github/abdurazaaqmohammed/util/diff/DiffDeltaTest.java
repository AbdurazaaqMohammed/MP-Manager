package io.github.abdurazaaqmohammed.util.diff;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import io.github.abdu.util.diff.DiffDelta;
import io.github.abdu.util.diff.DiffKind;

public class DiffDeltaTest {

    @Test
    public void validInsertDeleteAndChangeAreAccepted() {
        DiffDelta insert = new DiffDelta(DiffKind.INSERT, 2, 2, 2, 5);
        assertEquals(0, insert.oldCount());
        assertEquals(3, insert.newCount());

        DiffDelta delete = new DiffDelta(DiffKind.DELETE, 2, 5, 2, 2);
        assertEquals(3, delete.oldCount());
        assertEquals(0, delete.newCount());

        DiffDelta change = new DiffDelta(DiffKind.CHANGE, 1, 3, 1, 4);
        assertEquals(2, change.oldCount());
        assertEquals(3, change.newCount());
    }

    @Test
    public void insertWithOldRangeRejected() {
        expectIllegalArgument(() -> new DiffDelta(DiffKind.INSERT, 1, 2, 1, 2));
        expectIllegalArgument(() -> new DiffDelta(DiffKind.INSERT, 0, 1, 0, 1));
    }

    @Test
    public void deleteWithNewRangeRejected() {
        expectIllegalArgument(() -> new DiffDelta(DiffKind.DELETE, 1, 2, 1, 2));
        expectIllegalArgument(() -> new DiffDelta(DiffKind.DELETE, 0, 1, 0, 1));
    }

    @Test
    public void changeWithEmptySideRejected() {
        expectIllegalArgument(() -> new DiffDelta(DiffKind.CHANGE, 1, 1, 1, 2));
        expectIllegalArgument(() -> new DiffDelta(DiffKind.CHANGE, 1, 2, 1, 1));
    }

    @Test
    public void equalAndEmptyDeltasRejected() {
        expectIllegalArgument(() -> new DiffDelta(DiffKind.EQUAL, 0, 1, 0, 1));
        expectIllegalArgument(() -> new DiffDelta(DiffKind.CHANGE, 1, 1, 1, 1));
        expectIllegalArgument(() -> new DiffDelta(DiffKind.INSERT, 1, 1, 1, 1));
        expectIllegalArgument(() -> new DiffDelta(DiffKind.DELETE, 1, 1, 1, 1));
    }

    @Test
    public void badRangesAndNullKindRejected() {
        expectIllegalArgument(() -> new DiffDelta(DiffKind.CHANGE, -1, 1, 0, 1));
        expectIllegalArgument(() -> new DiffDelta(DiffKind.CHANGE, 2, 1, 0, 1));
        expectIllegalArgument(() -> new DiffDelta(DiffKind.CHANGE, 0, 1, -1, 1));
        expectIllegalArgument(() -> new DiffDelta(DiffKind.CHANGE, 0, 1, 2, 1));
        try {
            new DiffDelta(null, 0, 1, 0, 1);
            fail("expected rejection");
        } catch (NullPointerException expected) {
            // expected
        }
    }

    private static void expectIllegalArgument(Runnable construction) {
        try {
            construction.run();
            fail("expected rejection");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
