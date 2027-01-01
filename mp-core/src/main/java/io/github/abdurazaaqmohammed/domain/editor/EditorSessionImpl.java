package io.github.abdurazaaqmohammed.domain.editor;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

/**
 * In-memory {@link EditorSession}. One session owns one {@link UndoHistory}.
 * Several sessions may attach to one document; revision and text checks
 * resolve cross-session edits without cross-session notification.
 * The document monitor is the one monitor. Apply, undo, redo, and history
 * mutations are atomic under it. A snapshot reader holds the same monitor,
 * so no reader observes a partial batch.
 */
public final class EditorSessionImpl implements EditorSession {

    private final EditorDocumentImpl document;
    private final History history = new History();
    // Mirrors Sora Content.DEFAULT_MAX_UNDO_STACK_SIZE (500) and large-file cap (50).
    private static final int DEFAULT_MAX_UNDO_ENTRIES = 500;

    private boolean suppressed;
    private boolean closed;
    private int maxUndoStackSize = DEFAULT_MAX_UNDO_ENTRIES;

    public EditorSessionImpl(EditorDocumentImpl document) {
        this.document = Objects.requireNonNull(document, "document");
        document.attachSession(this);
    }

    /**
     * The session-owned history.
     * Wiring lanes read canUndo, canRedo, and size through this view.
     */
    public UndoHistory history() {
        return history;
    }

    @Override
    public EditorDocument document() {
        return document;
    }

    @Override
    public ApplyResult apply(EditBatch batch) {
        synchronized (document) {
            requireOpen();
            if (batch.isEmpty()) {
                return result(false, ApplyResult.Reason.EMPTY_BATCH);
            }
            if (batch.baseRevision() != document.revision()) {
                return result(false, ApplyResult.Reason.REVISION_CONFLICT);
            }
            StringBuilder buffer = document.editBuffer();
            long length = buffer.length();
            for (TextEdit edit : batch.edits()) {
                if (edit.start() > length || edit.end() > length) {
                    return result(false, ApplyResult.Reason.VALIDATION_FAILED);
                }
            }
            String before = buffer.toString();
            // Edits ascend and do not overlap. Apply in descending order at
            // original coordinates. No offset arithmetic is needed.
            for (int i = batch.edits().size() - 1; i >= 0; i--) {
                TextEdit edit = batch.edits().get(i);
                buffer.replace((int) edit.start(), (int) edit.end(), edit.replacement().toString());
            }
            long newRevision = document.bumpRevision();
            if (!suppressed) {
                history.record(new Entry(before, buffer.toString(), newRevision));
            }
            return new Result(true, newRevision, ApplyResult.Reason.APPLIED);
        }
    }

    /** Steps history in one direction while holding the document monitor. */
    private boolean stepThrough(Deque<Entry> from, Deque<Entry> to, boolean forward) {
        synchronized (document) {
            requireOpen();
            return step(from, to, forward);
        }
    }

    /** True when one direction still has recorded history. */
    private boolean canStep(Deque<Entry> stack) {
        synchronized (document) {
            return !closed && !stack.isEmpty();
        }
    }

    @Override
    public boolean undo() {
        return stepThrough(history.undoStack, history.redoStack, false);
    }

    @Override
    public boolean redo() {
        return stepThrough(history.redoStack, history.undoStack, true);
    }

    @Override
    public boolean canUndo() {
        return canStep(history.undoStack);
    }

    @Override
    public boolean canRedo() {
        return canStep(history.redoStack);
    }

    @Override
    public void markSaved(long revision) {
        synchronized (document) {
            requireOpen();
            document.markSavedInternal(revision);
        }
    }

    @Override
    public void suppressRecording(boolean suppressed) {
        synchronized (document) {
            requireOpen();
            this.suppressed = suppressed;
        }
    }

    @Override
    public void close() {
        synchronized (document) {
            if (closed) {
                return;
            }
            closed = true;
            history.undoStack.clear();
            history.redoStack.clear();
            document.detachSession(this);
        }
    }

    /**
     * Clears the forward stack. Called by the document under its monitor
     * when an out-of-history change lands.
     */
    void clearForwardHistoryInternal() {
        history.redoStack.clear();
        // Undo entries that remain keep their pre-change expected text and
        // revision. The boundary check refuses them.
    }

    /**
     * Moves one entry to the other stack.
     * Refuses when the entry does not sit exactly at the current revision
     * boundary: expected revision and expected text must both match.
     */
    private boolean step(Deque<Entry> from, Deque<Entry> to, boolean forward) {
        Entry entry = from.peek();
        if (entry == null) {
            return false;
        }
        if (entry.expectedRevision != document.revision()
                || !entry.expectedText.equals(document.editBuffer().toString())) {
            return false;
        }
        StringBuilder buffer = document.editBuffer();
        String target = forward ? entry.redoText : entry.undoText;
        buffer.replace(0, buffer.length(), target);
        long movedRevision = document.bumpRevision();
        entry.expectedRevision = movedRevision;
        entry.expectedText = target;
        from.pop();
        to.push(entry);
        trimStackLocked(to);
        Entry next = from.peek();
        if (next != null) {
            // Deeper entries stay reachable in a normal chain. Their stored
            // text already equals the stepped buffer; only the boundary
            // revision moves with the step.
            next.expectedRevision = movedRevision;
            next.expectedText = target;
        }
        return true;
    }

    private ApplyResult result(boolean applied, ApplyResult.Reason reason) {
        return new Result(applied, document.revision(), reason);
    }

    private void requireOpen() {
        if (closed) {
            throw new IllegalStateException("Session is closed");
        }
    }

    /**
     * One recorded batch. Stores the exact text before and after, so undo
     * and redo are byte-exact, and the expected text plus revision detect
     * divergence at the boundary.
     */
    private static final class Entry {

        final String undoText;
        final String redoText;
        long expectedRevision;
        String expectedText;

        Entry(String undoText, String redoText, long expectedRevision) {
            this.undoText = undoText;
            this.redoText = redoText;
            this.expectedRevision = expectedRevision;
            // A fresh entry sits on the undo stack. The document must carry
            // the post-batch text for the undo step to apply.
            this.expectedText = redoText;
        }
    }

    @Override
    public void setMaxUndoStackSize(int maxStackSize) {
        synchronized (document) {
            requireOpen();
            this.maxUndoStackSize = Math.max(1, maxStackSize);
            trimStackLocked(history.undoStack);
            trimStackLocked(history.redoStack);
        }
    }

    private void trimUndoStackLocked() {
        trimStackLocked(history.undoStack);
    }

    private void trimStackLocked(Deque<Entry> stack) {
        while (stack.size() > maxUndoStackSize) {
            stack.pollLast();
        }
    }

    private final class History implements UndoHistory {

        final Deque<Entry> undoStack = new ArrayDeque<>();
        final Deque<Entry> redoStack = new ArrayDeque<>();

        /** Call only while holding the document monitor. */
        void record(Entry entry) {
            undoStack.push(entry);
            trimUndoStackLocked();
            redoStack.clear();
        }

        @Override
        public boolean canUndo() {
            return EditorSessionImpl.this.canUndo();
        }

        @Override
        public boolean canRedo() {
            return EditorSessionImpl.this.canRedo();
        }

        @Override
        public int size() {
            synchronized (document) {
                return undoStack.size();
            }
        }

        @Override
        public void clear() {
            synchronized (document) {
                undoStack.clear();
                redoStack.clear();
            }
        }
    }

    private static final class Result implements ApplyResult {

        private final boolean applied;
        private final long newRevision;
        private final ApplyResult.Reason reason;

        Result(boolean applied, long newRevision, ApplyResult.Reason reason) {
            this.applied = applied;
            this.newRevision = newRevision;
            this.reason = reason;
        }

        @Override
        public boolean applied() {
            return applied;
        }

        @Override
        public long newRevision() {
            return newRevision;
        }

        @Override
        public ApplyResult.Reason reason() {
            return reason;
        }
    }
}
