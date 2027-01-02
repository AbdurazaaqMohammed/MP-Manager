package io.github.abdu.ui.editor.diff;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import io.github.abdu.ui.editor.diff.DiffColumnSelection;

/** Unit tests for {@link DiffColumnSelection}. */
public class DiffColumnSelectionTest {

    private static final class Row {
        final boolean hasOld;
        final boolean hasNew;
        final String oldText;
        final String newText;

        Row(boolean hasOld, boolean hasNew, String oldText, String newText) {
            this.hasOld = hasOld;
            this.hasNew = hasNew;
            this.oldText = oldText;
            this.newText = newText;
        }
    }

    private static DiffColumnSelection.LineSource sideBySideSource(List<Row> rows) {
        return new DiffColumnSelection.LineSource() {
            @Override
            public int getRowCount() {
                return rows.size();
            }

            @Override
            public boolean isUnifiedMode() {
                return false;
            }

            @Override
            public boolean isLineAvailable(int row, int side, int subLine) {
                Row r = rows.get(row);
                return side == DiffColumnSelection.SIDE_LEFT ? r.hasOld : r.hasNew;
            }

            @Override
            public String getLineText(int row, int side, int subLine) {
                Row r = rows.get(row);
                return side == DiffColumnSelection.SIDE_LEFT ? r.oldText : r.newText;
            }
        };
    }

    private static DiffColumnSelection.LineSource unifiedSource(List<Row> rows) {
        return new DiffColumnSelection.LineSource() {
            @Override
            public int getRowCount() {
                return rows.size();
            }

            @Override
            public boolean isUnifiedMode() {
                return true;
            }

            @Override
            public boolean isLineAvailable(int row, int side, int subLine) {
                Row r = rows.get(row);
                return subLine == 0 ? r.hasOld : r.hasNew;
            }

            @Override
            public String getLineText(int row, int side, int subLine) {
                Row r = rows.get(row);
                return subLine == 0 ? r.oldText : r.newText;
            }
        };
    }

    @Test
    public void selectAllCoversWholeColumnAndSkipsSyntheticFillerRows() {
        List<Row> rows = Arrays.asList(
                new Row(false, true, "", "insertedAtTop"),
                new Row(true, true, ".class public LTest;", ".class public LTest;"),
                new Row(false, true, "", "insertedMiddle"),
                new Row(true, false, "oldDeletedLine", ""),
                new Row(true, true, ".end class", ".end class")
        );
        DiffColumnSelection.LineSource source = sideBySideSource(rows);
        DiffColumnSelection sel = new DiffColumnSelection();

        assertTrue(sel.selectAll(source, DiffColumnSelection.SIDE_LEFT));
        assertArrayEquals(new int[]{0, 20},
                sel.getLineSelectionRange(1, DiffColumnSelection.SIDE_LEFT, 0, 20));
        assertArrayEquals(new int[]{0, 14},
                sel.getLineSelectionRange(3, DiffColumnSelection.SIDE_LEFT, 0, 14));
        assertNull(sel.getLineSelectionRange(1, DiffColumnSelection.SIDE_RIGHT, 0, 20));
        assertEquals(".class public LTest;\noldDeletedLine\n.end class",
                sel.extractSelectedText(source));
    }

    @Test
    public void selectAllOnCompletelyEmptyColumnReturnsFalse() {
        List<Row> rows = Arrays.asList(
                new Row(false, true, "", "added1"),
                new Row(false, true, "", "added2")
        );
        DiffColumnSelection sel = new DiffColumnSelection();
        assertFalse(sel.selectAll(sideBySideSource(rows), DiffColumnSelection.SIDE_LEFT));
        assertFalse(sel.isActive());
    }

    @Test
    public void moveBoundaryCrossesHandlesAndReversesCleanly() {
        DiffColumnSelection sel = new DiffColumnSelection();
        sel.setSelection(DiffColumnSelection.SIDE_RIGHT,
                new DiffColumnSelection.Pos(2, 0, 5),
                new DiffColumnSelection.Pos(4, 0, 10));

        // Dragging end handle above start handle swaps order cleanly.
        assertTrue(sel.moveBoundary(false, new DiffColumnSelection.Pos(1, 0, 2)));
        assertEquals(new DiffColumnSelection.Pos(1, 0, 2), sel.getStart());
        assertEquals(new DiffColumnSelection.Pos(2, 0, 5), sel.getEnd());

        // Now dragging start handle back below end handle swaps again.
        assertTrue(sel.moveBoundary(true, new DiffColumnSelection.Pos(3, 0, 7)));
        assertEquals(new DiffColumnSelection.Pos(2, 0, 5), sel.getStart());
        assertEquals(new DiffColumnSelection.Pos(3, 0, 7), sel.getEnd());
    }

    @Test
    public void unifiedChangeSubLinesSelectAndExtractAccurately() {
        List<Row> rows = Arrays.asList(
                new Row(true, false, "# header", ""),
                new Row(true, true, "const v0, 0x1", "const v0, 0x2"),
                new Row(false, true, "", "# footer")
        );
        DiffColumnSelection.LineSource src = unifiedSource(rows);
        DiffColumnSelection sel = new DiffColumnSelection();
        sel.setSelection(DiffColumnSelection.SIDE_UNIFIED,
                new DiffColumnSelection.Pos(1, 0, 6),
                new DiffColumnSelection.Pos(1, 1, 8));

        assertArrayEquals(new int[]{6, 13},
                sel.getLineSelectionRange(1, DiffColumnSelection.SIDE_UNIFIED, 0, 13));
        assertArrayEquals(new int[]{0, 8},
                sel.getLineSelectionRange(1, DiffColumnSelection.SIDE_UNIFIED, 1, 13));
        assertEquals("v0, 0x1\nconst v0", sel.extractSelectedText(src));
    }

    @Test
    public void expandWordBoundsSelectsSmaliTokensCleanly() {
        String line = "    .field public static report_drawn:I = 0x7f0904f3";
        int idx = line.indexOf("report_drawn") + 3;
        int[] word = DiffColumnSelection.expandWordBounds(line, idx);
        assertEquals("report_drawn", line.substring(word[0], word[1]));

        int[] hex = DiffColumnSelection.expandWordBounds(line, line.indexOf("0x7f") + 4);
        assertEquals("0x7f0904f3", line.substring(hex[0], hex[1]));
    }
}
