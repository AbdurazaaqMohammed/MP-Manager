package io.github.abdurazaaqmohammed.domain.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * In-memory {@link EditorDocument} over one StringBuilder.
 * One monitor guards the text, the revision, and the saved revision.
 * Every read copies its region under the monitor, so no reader ever
 * observes a partial batch.
 */
public final class EditorDocumentImpl implements EditorDocument, TextBuffer {

    private final DocumentId id;
    private final StringBuilder buffer = new StringBuilder();
    private final List<EditorSessionImpl> sessions = new ArrayList<>();
    private long revision;
    private long savedRevision;

    public EditorDocumentImpl(DocumentId id, CharSequence initialText) {
        this.id = Objects.requireNonNull(id, "id");
        if (initialText != null) {
            buffer.append(initialText);
        }
    }

    @Override
    public DocumentId id() {
        return id;
    }

    @Override
    public long revision() {
        synchronized (this) {
            return revision;
        }
    }

    @Override
    public long savedRevision() {
        synchronized (this) {
            return savedRevision;
        }
    }

    @Override
    public boolean isDirty() {
        synchronized (this) {
            return revision != savedRevision;
        }
    }

    @Override
    public TextBuffer text() {
        return this;
    }

    @Override
    public long length() {
        synchronized (this) {
            return buffer.length();
        }
    }

    @Override
    public CharSequence region(long start, long end) {
        synchronized (this) {
            return substring(start, end);
        }
    }

    @Override
    public DocumentSnapshot snapshot() {
        synchronized (this) {
            return new BufferSnapshot(revision, buffer.toString());
        }
    }

    /**
     * Records an out-of-history change. Bumps the revision and clears the
     * forward history of every attached session.
     * Callers that replace text outside apply, undo, and redo call this
     * method afterwards.
     */
    public void noteOutOfHistoryChange() {
        synchronized (this) {
            revision++;
            for (EditorSessionImpl session : sessions) {
                session.clearForwardHistoryInternal();
            }
        }
    }

    long bumpRevision() {
        synchronized (this) {
            return ++revision;
        }
    }

    void markSavedInternal(long savedRevision) {
        synchronized (this) {
            // Only forward: a stale save completion must not un-save a newer state.
            if (savedRevision >= this.savedRevision) {
                this.savedRevision = savedRevision;
            }
        }
    }

    /** Returns the live buffer. Call only while holding the document monitor. */
    StringBuilder editBuffer() {
        return buffer;
    }

    void attachSession(EditorSessionImpl session) {
        synchronized (this) {
            sessions.add(session);
        }
    }

    void detachSession(EditorSessionImpl session) {
        synchronized (this) {
            sessions.remove(session);
        }
    }

    private String substring(long start, long end) {
        long length = buffer.length();
        if (start < 0 || end > length || start > end) {
            throw new IndexOutOfBoundsException(
                    "start=" + start + ", end=" + end + ", length=" + length);
        }
        return buffer.substring((int) start, (int) end);
    }

    /** Immutable view of one copied text state. */
    private static final class BufferSnapshot implements DocumentSnapshot {

        private final long revision;
        private final String text;

        BufferSnapshot(long revision, String text) {
            this.revision = revision;
            this.text = text;
        }

        @Override
        public long revision() {
            return revision;
        }

        @Override
        public long length() {
            return text.length();
        }

        @Override
        public CharSequence region(long start, long end) {
            long length = text.length();
            if (start < 0 || end > length || start > end) {
                throw new IndexOutOfBoundsException(
                        "start=" + start + ", end=" + end + ", length=" + length);
            }
            return text.subSequence((int) start, (int) end);
        }
    }
}
