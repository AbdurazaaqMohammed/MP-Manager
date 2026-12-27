package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Authoritative state of one open document.
 * The revision bumps only after a successful apply, undo, redo, or out-of-history event.
 * Dirty state derives from the revisions. Do not keep a second dirty flag.
 */
public interface EditorDocument {

    DocumentId id();

    long revision();

    /** Revision of the last successful save. Updated only through the session. */
    long savedRevision();

    /** Derived: true when revision() differs from savedRevision(). */
    boolean isDirty();

    TextBuffer text();

    DocumentSnapshot snapshot();

    /**
     * Records a change that landed outside apply, undo, and redo, such as
     * a projection, a reload, or a source replacement. Bumps the revision
     * and clears the forward history of every attached session.
     * Call this once per out-of-history change, after the text is in place.
     */
    void noteOutOfHistoryChange();
}
