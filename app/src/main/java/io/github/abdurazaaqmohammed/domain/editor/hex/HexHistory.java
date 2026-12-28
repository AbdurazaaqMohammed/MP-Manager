package io.github.abdurazaaqmohammed.domain.editor.hex;

import io.github.abdurazaaqmohammed.domain.editor.UndoHistory;

import java.util.ArrayDeque;

/**
 * Undo and redo stacks for the hex editor.
 * The caller applies returned operations and refreshes the view.
 */
public interface HexHistory extends UndoHistory {

    /** One applied content change. Before and after can differ in length. */
    record EditOp(long pos, byte[] before, byte[] after) {
        public EditOp {
            before = before.clone();
            after = after.clone();
        }

        @Override
        public byte[] before() {
            return before.clone();
        }

        @Override
        public byte[] after() {
            return after.clone();
        }
    }

    /** Captures both stacks for a parked editor state. */
    final class Snapshot {
        private final ArrayDeque<EditOp> undo;
        private final ArrayDeque<EditOp> redo;

        public Snapshot(ArrayDeque<EditOp> undo, ArrayDeque<EditOp> redo) {
            this.undo = copyStack(undo);
            this.redo = copyStack(redo);
        }

        public int undoSize() {
            return undo.size();
        }

        public int redoSize() {
            return redo.size();
        }

        /** Releases the entries that this snapshot holds. */
        public void discard() {
            undo.clear();
            redo.clear();
        }

        public ArrayDeque<EditOp> undoOps() {
            return new ArrayDeque<>(undo);
        }

        public ArrayDeque<EditOp> redoOps() {
            return new ArrayDeque<>(redo);
        }

        private static ArrayDeque<EditOp> copyStack(ArrayDeque<EditOp> source) {
            ArrayDeque<EditOp> copy = new ArrayDeque<>(source.size());
            for (EditOp op : source) {
                copy.addLast(new EditOp(op.pos(), op.before(), op.after()));
            }
            return copy;
        }
    }

    /** Pushes a byte edit and clears the redo stack. */
    void push(long pos, byte[] before, byte[] after);

    /** Pushes a high nibble edit or merges a low nibble edit into the top entry. */
    void pushNibble(long pos, byte oldVal, byte newVal, boolean highNibble);

    /**
     * Pops the top undo entry and moves it to the redo stack.
     * The caller applies the inverse change with after as old bytes and before as new bytes.
     */
    EditOp undo();

    /**
     * Pops the top redo entry and moves it to the undo stack.
     * The caller applies the forward change with before as old bytes and after as new bytes.
     */
    EditOp redo();

    /** Returns a snapshot of both stacks. */
    Snapshot snapshot();

    /** Replaces both stacks with entries from the snapshot. */
    void restore(Snapshot snapshot);

    /** Live undo deque for legacy reflection on the owning screen. */
    ArrayDeque<EditOp> undoStack();
}
