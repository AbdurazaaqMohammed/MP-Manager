package io.github.abdurazaaqmohammed.ui.editor.hex;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.ui.editor.hex.HexUndoHistory;

public class HexUndoHistoryTest {

    private static byte[] splice(byte[] src, long pos, int oldLen, byte[] data) {
        int start = (int) Math.max(0L, Math.min(pos, src.length));
        int end = Math.min(start + Math.max(0, oldLen), src.length);
        byte[] out = new byte[start + data.length + (src.length - end)];
        System.arraycopy(src, 0, out, 0, start);
        System.arraycopy(data, 0, out, start, data.length);
        System.arraycopy(src, end, out, start + data.length, src.length - end);
        return out;
    }

    @Test
    public void undoRestoresBytesAndCursor() {
        HexUndoHistory history = new HexUndoHistory();
        byte[] data = new byte[]{0x10, 0x20, 0x30, 0x40};

        byte[] before1 = {0x20};
        byte[] after1 = {0x55};
        data = splice(data, 1L, before1.length, after1);
        history.push(1L, before1, after1);
        after1[0] = (byte) 0x7F;

        byte[] before2 = new byte[0];
        byte[] after2 = {0x66, 0x77};
        data = splice(data, 2L, 0, after2);
        history.push(2L, before2, after2);
        assertArrayEquals(new byte[]{0x10, 0x55, 0x66, 0x77, 0x30, 0x40}, data);

        HexUndoHistory.EditOp undo2 = history.undo();
        assertNotNull(undo2);
        data = splice(data, undo2.pos(), undo2.after().length, undo2.before());
        long cursor = undo2.pos();
        assertArrayEquals(new byte[]{0x10, 0x55, 0x30, 0x40}, data);
        assertEquals(2L, cursor);

        HexUndoHistory.EditOp undo1 = history.undo();
        assertNotNull(undo1);
        byte[] returnedAfter = undo1.after();
        returnedAfter[0] = 0x00;
        data = splice(data, undo1.pos(), undo1.after().length, undo1.before());
        cursor = undo1.pos();
        assertArrayEquals(new byte[]{0x10, 0x20, 0x30, 0x40}, data);
        assertEquals(1L, cursor);
        assertFalse(history.canUndo());
        assertNull(history.undo());
    }

    @Test
    public void redoReappliesAfterUndo() {
        HexUndoHistory history = new HexUndoHistory();
        byte[] data = new byte[]{0x01, 0x02, 0x03};
        history.push(0L, new byte[]{0x01}, new byte[]{0x0A});
        data = splice(data, 0L, 1, new byte[]{0x0A});
        history.push(1L, new byte[]{0x02, 0x03}, new byte[]{0x0B});
        data = splice(data, 1L, 2, new byte[]{0x0B});
        assertArrayEquals(new byte[]{0x0A, 0x0B}, data);

        HexUndoHistory.EditOp undone = history.undo();
        data = splice(data, undone.pos(), undone.after().length, undone.before());
        assertArrayEquals(new byte[]{0x0A, 0x02, 0x03}, data);
        assertTrue(history.canRedo());

        HexUndoHistory.EditOp redone = history.redo();
        assertNotNull(redone);
        data = splice(data, redone.pos(), redone.before().length, redone.after());
        assertArrayEquals(new byte[]{0x0A, 0x0B}, data);
        assertEquals(1L, redone.pos());
        assertFalse(history.canRedo());
        assertNull(history.redo());
        assertTrue(history.canUndo());
    }

    @Test
    public void lowNibbleCoalescesIntoTopEntry() {
        HexUndoHistory history = new HexUndoHistory();
        history.pushNibble(4L, (byte) 0x00, (byte) 0xA0, true);
        assertEquals(1, history.size());

        history.pushNibble(4L, (byte) 0xA0, (byte) 0xAB, false);
        assertEquals(1, history.size());

        HexUndoHistory.EditOp merged = history.undo();
        assertNotNull(merged);
        assertEquals(4L, merged.pos());
        assertArrayEquals(new byte[]{0x00}, merged.before());
        assertArrayEquals(new byte[]{(byte) 0xAB}, merged.after());

        history.redo();
        history.pushNibble(5L, (byte) 0x00, (byte) 0x30, true);
        history.pushNibble(6L, (byte) 0x00, (byte) 0x05, false);
        assertEquals(3, history.size());
    }

    @Test
    public void newEditClearsRedoStack() {
        HexUndoHistory history = new HexUndoHistory();
        history.push(0L, new byte[]{0x01}, new byte[]{0x02});
        history.push(1L, new byte[]{0x03}, new byte[]{0x04});
        history.undo();
        assertTrue(history.canRedo());

        history.push(2L, new byte[]{0x05}, new byte[]{0x06});
        assertFalse(history.canRedo());
        assertTrue(history.canUndo());
        assertEquals(2, history.size());

        history.undo();
        assertTrue(history.canRedo());
        history.pushNibble(3L, (byte) 0x00, (byte) 0x10, true);
        assertFalse(history.canRedo());
    }

    @Test
    public void clearOnSaveAndRevert() {
        HexUndoHistory history = new HexUndoHistory();
        history.push(0L, new byte[]{0x01}, new byte[]{0x02});
        history.push(1L, new byte[]{0x03}, new byte[]{0x04});
        history.undo();

        history.clear();
        assertEquals(0, history.size());
        assertFalse(history.canUndo());
        assertFalse(history.canRedo());
        assertNull(history.undo());
        assertNull(history.redo());

        history.push(5L, new byte[0], new byte[]{0x09});
        history.push(6L, new byte[]{0x0A}, new byte[0]);
        history.clear();
        assertEquals(0, history.size());
        assertFalse(history.canUndo());
        assertFalse(history.canRedo());
    }

    @Test
    public void parkRestoreRoundTripPreservesStacks() {
        HexUndoHistory history = new HexUndoHistory();
        history.push(0L, new byte[]{0x01}, new byte[]{0x11});
        history.push(1L, new byte[]{0x02}, new byte[]{0x22});
        history.push(2L, new byte[]{0x03}, new byte[]{0x33});
        history.undo();

        HexUndoHistory.Snapshot snapshot = history.snapshot();
        assertEquals(2, snapshot.undoSize());
        assertEquals(1, snapshot.redoSize());

        history.push(9L, new byte[]{0x00}, new byte[]{0x7F});
        assertEquals(3, history.size());
        assertEquals(2, snapshot.undoSize());
        assertEquals(1, snapshot.redoSize());

        history.restore(snapshot);
        assertEquals(2, history.size());
        assertTrue(history.canUndo());
        assertTrue(history.canRedo());
        assertEquals(1L, history.undo().pos());
        assertEquals(0L, history.undo().pos());
        assertFalse(history.canUndo());
        assertTrue(history.canRedo());

        history.restore(snapshot);
        assertEquals(2, history.size());
        HexUndoHistory.EditOp redone = history.redo();
        assertNotNull(redone);
        assertEquals(2L, redone.pos());
        assertArrayEquals(new byte[]{0x33}, redone.after());
    }

    @Test
    public void discardClearsAll() {
        HexUndoHistory history = new HexUndoHistory();
        history.push(0L, new byte[]{0x01}, new byte[]{0x02});
        history.push(1L, new byte[]{0x03}, new byte[]{0x04});
        history.undo();

        HexUndoHistory.Snapshot snapshot = history.snapshot();
        assertEquals(1, snapshot.undoSize());
        assertEquals(1, snapshot.redoSize());

        snapshot.discard();
        assertEquals(0, snapshot.undoSize());
        assertEquals(0, snapshot.redoSize());

        history.restore(snapshot);
        assertEquals(0, history.size());
        assertFalse(history.canUndo());
        assertFalse(history.canRedo());
    }

    @Test
    public void sizeMatchesStackDepth() {
        HexUndoHistory history = new HexUndoHistory();
        assertEquals(0, history.size());
        assertEquals(history.undoStack().size(), history.size());

        history.push(0L, new byte[]{0x00}, new byte[]{0x01});
        history.push(1L, new byte[]{0x00}, new byte[]{0x02});
        history.push(2L, new byte[]{0x00}, new byte[]{0x03});
        assertEquals(3, history.size());
        assertEquals(history.undoStack().size(), history.size());

        history.undo();
        assertEquals(2, history.size());
        assertEquals(history.undoStack().size(), history.size());
        assertTrue(history.canRedo());

        history.pushNibble(2L, (byte) 0x00, (byte) 0x10, true);
        assertEquals(3, history.size());
        history.pushNibble(2L, (byte) 0x10, (byte) 0x1A, false);
        assertEquals(3, history.size());
        assertEquals(history.undoStack().size(), history.size());

        history.clear();
        assertEquals(0, history.size());
        assertEquals(history.undoStack().size(), history.size());
    }
}
