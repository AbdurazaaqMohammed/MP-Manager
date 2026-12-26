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
}
