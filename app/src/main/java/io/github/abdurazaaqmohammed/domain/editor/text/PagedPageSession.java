package io.github.abdurazaaqmohammed.domain.editor.text;

/**
 * Family-private session for one on-screen paged document page.
 * Mirrors EditorDocument dirty semantics: derived revision != savedRevision,
 * no second boolean flag. Deliberately not an EditorSession: the paged model
 * is bounded in memory and never holds a full-document StringBuilder.
 */
public final class PagedPageSession {

    private final int pageIndex;
    private long revision;
    private long savedRevision;

    /** Creates a clean session for one page (revision == savedRevision == 0). */
    public PagedPageSession(int pageIndex) {
        this.pageIndex = pageIndex;
    }

    public int pageIndex() {
        return pageIndex;
    }

    /** Bumps only on an accepted page edit. */
    public long revision() {
        return revision;
    }

    /** Updated only by markSaved after a successful page write. */
    public long savedRevision() {
        return savedRevision;
    }

    /** Derived dirty state: revision() != savedRevision(). */
    public boolean isDirty() {
        return revision != savedRevision;
    }

    /** Records one accepted page edit. */
    public void notePageEdit() {
        revision++;
    }

    /** Marks the current revision as saved. Forward-only, never un-saves. */
    public void markSaved() {
        savedRevision = revision;
    }
}
