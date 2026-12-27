package io.github.abdurazaaqmohammed.ui.editor.hex;

import io.github.abdurazaaqmohammed.domain.editor.hex.HexHistory;

import java.util.ArrayDeque;

/**
 * Family-private undo and redo stacks for the hex editor.
 * The caller applies returned operations and refreshes the view.
 */
public final class HexUndoHistory implements HexHistory {

    private final ArrayDeque<EditOp> undoStack = new ArrayDeque<>();
    private final ArrayDeque<EditOp> redoStack = new ArrayDeque<>();

    /** Pushes a byte edit and clears the redo stack. */
    @Override
    public void push(long pos, byte[] before, byte[] after) {
        undoStack.push(new EditOp(pos, before, after));
        redoStack.clear();
    }

    /** Pushes a high nibble edit or merges a low nibble edit into the top entry. */
    @Override
    public void pushNibble(long pos, byte oldVal, byte newVal, boolean highNibble) {
        if (highNibble) {
            push(pos, new byte[]{oldVal}, new byte[]{newVal});
        } else {
            EditOp top = undoStack.peek();
            if (top != null && top.pos() == pos && top.after().length == 1) {
                undoStack.pop();
                undoStack.push(new EditOp(pos, top.before(), new byte[]{newVal}));
            } else {
                undoStack.push(new EditOp(pos, new byte[]{oldVal}, new byte[]{newVal}));
            }
        }
    }

    @Override
    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    @Override
    public boolean canRedo() {
        return !redoStack.isEmpty();
    }

    @Override
    public int size() {
        return undoStack.size();
    }

    /**
     * Pops the top undo entry and moves it to the redo stack.
     * The caller applies the inverse change with after as old bytes and before as new bytes.
     */
    @Override
    public EditOp undo() {
        if (!canUndo()) return null;
        EditOp e = undoStack.pop();
        redoStack.push(e);
        return e;
    }

    /**
     * Pops the top redo entry and moves it to the undo stack.
     * The caller applies the forward change with before as old bytes and after as new bytes.
     */
    @Override
    public EditOp redo() {
        if (!canRedo()) return null;
        EditOp e = redoStack.pop();
        undoStack.push(e);
        return e;
    }

    @Override
    public void clear() {
        undoStack.clear();
        redoStack.clear();
    }

    /** Returns a snapshot of both stacks. */
    @Override
    public Snapshot snapshot() {
        return new Snapshot(undoStack, redoStack);
    }

    /** Replaces both stacks with entries from the snapshot. */
    @Override
    public void restore(Snapshot snapshot) {
        undoStack.clear();
        redoStack.clear();
        undoStack.addAll(snapshot.undoOps());
        redoStack.addAll(snapshot.redoOps());
    }

    @Override
    public ArrayDeque<EditOp> undoStack() {
        return undoStack;
    }
}
