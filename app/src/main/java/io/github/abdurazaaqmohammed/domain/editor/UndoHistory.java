package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Undo/redo stacks of one session.
 * Driven only by the owning EditorSession.
 */
public interface UndoHistory {

    boolean canUndo();

    boolean canRedo();

    /** Number of recorded entries. */
    int size();

    /**
     * Removes all entries.
     * Called on explicit save or after an out-of-history source replacement.
     */
    void clear();
}

