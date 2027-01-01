package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Typed outcome of one apply attempt.
 */
public interface ApplyResult {

    boolean applied();

    /** The document revision after the operation, or the unchanged revision. */
    long newRevision();

    enum Reason {
        /** Applied successfully. */
        APPLIED,
        /** The batch contained no edits; nothing changed. */
        EMPTY_BATCH,
        /** The batch base revision did not match the document revision. */
        REVISION_CONFLICT,
        /** Validation rejected the candidate result; nothing changed. */
        VALIDATION_FAILED
    }

    Reason reason();
}
