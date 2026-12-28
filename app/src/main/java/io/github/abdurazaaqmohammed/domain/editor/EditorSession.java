package io.github.abdurazaaqmohammed.domain.editor;

/**
 * The only mutation path for one document.
 * All operations are atomic under one monitor.
 */
public interface EditorSession {

    EditorDocument document();

    /**
     * Applies one batch atomically. One batch produces one history entry.
     * EMPTY_BATCH is a no-op. A base revision mismatch changes nothing.
     */
    ApplyResult apply(EditBatch batch);

    boolean undo();

    boolean redo();

    boolean canUndo();

    boolean canRedo();

    /** Caps retained undo entries, dropping the oldest when exceeded (default 500). */
    default void setMaxUndoStackSize(int maxStackSize) {
    }

    /**
     * Records a successful save. Only-forward: a revision older than the
     * current saved revision is ignored. Does not change the text or history.
     */
    void markSaved(long revision);

    /**
     * Stops history recording. Used for initial attach and session replay.
     * Applies while suppressed change the text and bump the revision,
     * but record no history entry.
     */
    void suppressRecording(boolean suppressed);

    /**
     * Releases the session. The document text stays readable through the
     * document interface; history operations stop.
     */
    void close();
}
