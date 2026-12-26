package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Outcome of one save attempt. Pure data.
 * The session holder compares submittedRevision with the current document
 * revision on completion, then calls markSaved with persistedRevision.
 */
public final class SaveResult {

    public enum Status { SAVED, NOT_MODIFIED, FAILED, CANCELLED }

    private final Status status;
    private final Throwable failure;
    private final long submittedRevision;
    private final long persistedRevision;

    public SaveResult(Status status, Throwable failure,
                      long submittedRevision, long persistedRevision) {
        this.status = status;
        this.failure = failure;
        this.submittedRevision = submittedRevision;
        this.persistedRevision = persistedRevision;
    }

    public Status status() {
        return status;
    }

    public Throwable failure() {
        return failure;
    }

    public long submittedRevision() {
        return submittedRevision;
    }

    public long persistedRevision() {
        return persistedRevision;
    }
}
