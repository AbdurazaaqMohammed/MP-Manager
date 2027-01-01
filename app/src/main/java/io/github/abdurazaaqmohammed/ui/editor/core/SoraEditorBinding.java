package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.abdurazaaqmohammed.domain.editor.EditBatch;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.TextEdit;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentListener;
import io.github.rosemoe.sora.widget.CodeEditor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Binds one Sora {@link CodeEditor} to one business {@link EditorSession}.
 *
 * <p>The binding converts view edits into business batches. It never owns
 * history. Route undo, redo, and toolbar state through the session only.
 * The business document is authoritative; the view is a projection.
 *
 * <p>Use {@link #attach} once per view. Use {@link #project} for initial
 * content, session replay, reload, and recreation. Never replace the view
 * content with {@code setText} after attach; use {@link #project}, or the
 * binding stays bound to a dead Content object.
 *
 * <p>Call every method on the UI thread. Sora fires content events on the
 * thread that mutates the content, and user edits mutate on the UI thread.
 */
public final class SoraEditorBinding implements ContentListener {

    private final CodeEditor editor;
    private final EditorSession session;
    private Runnable onCommitted;
    private final ContentEventCoalescer coalescer = new ContentEventCoalescer();

    /** The one Content object this binding currently listens to. */
    private Content attachedContent;

    /** True while a projection writes the view. Events are then ignored. */
    private boolean projecting;

    /** True inside {@link #suppressWhile}. Events then fold into one batch. */
    private boolean folding;

    private SoraEditorBinding(CodeEditor editor, EditorSession session) {
        this.editor = editor;
        this.session = session;
    }

    /**
     * Attaches the single ContentListener and disables Sora history.
     * Sora keeps no undo stack after this call. Do not re-enable it.
     */
    public static SoraEditorBinding attach(CodeEditor editor, EditorSession session) {
        SoraEditorBinding binding = new SoraEditorBinding(editor, session);
        editor.setUndoEnabled(false);
        binding.attachTo(editor.getText());
        return binding;
    }

    /** Sets the callback for completed business edits. Call it on the UI thread. */
    public void setOnCommitted(Runnable callback) {
        onCommitted = callback;
    }

    /**
     * Removes the listener. Never resets undoEnabled: Sora history stays off
     * for the session lifetime, and the business session owns history.
     */
    public void detach() {
        if (attachedContent != null) {
            attachedContent.removeContentListener(this);
            attachedContent = null;
        }
        coalescer.reset();
    }

    /**
     * Replaces the view content with the given projection. Records no
     * history: the projection comes from the business document, and the
     * business document already owns that state.
     *
     * <p>Pass the page region only for a paged document. Do not build one
     * full Content for a large paged document.
     *
     * @param recordPosition true restores the caret across the swap
     */
    public void project(Content content, boolean recordPosition) {
        int line = -1;
        int column = -1;
        if (recordPosition && editor.getCursor() != null) {
            line = editor.getCursor().getLeftLine();
            column = editor.getCursor().getLeftColumn();
        }
        projecting = true;
        try {
            if (attachedContent != null) {
                attachedContent.removeContentListener(this);
                attachedContent = null;
            }
            coalescer.reset();
            editor.setText(content);
            attachTo(editor.getText());
        } finally {
            projecting = false;
        }
        if (line >= 0) {
            restorePosition(line, column);
        }
    }

    /**
     * Folds every content change inside the runnable into one batch, then
     * applies that batch as one history entry. Use it around flows that
     * fire several replace calls, for example replace-all or sorting.
     *
     * <p>Contract: the calls inside the runnable must touch disjoint
     * ranges in batch-origin coordinates. Two inserts stacked at one
     * origin point cannot be one batch; such flows must not fold.
     */
    public void suppressWhile(Runnable externalEdit) {
        folding = true;
        try {
            externalEdit.run();
        } finally {
            folding = false;
            commitPending();
        }
    }

    /** Remove-then-add keeps exactly one listener instance attached. */
    private void attachTo(Content content) {
        content.removeContentListener(this);
        content.addContentListener(this);
        attachedContent = content;
    }

    private void restorePosition(int line, int column) {
        Content content = editor.getText();
        int safeLine = Math.min(line, content.getLineCount() - 1);
        if (safeLine < 0) {
            return;
        }
        int safeColumn = Math.min(column, content.getColumnCount(safeLine));
        editor.setSelection(safeLine, safeColumn);
    }

    // ContentListener. Sora fires these synchronously on the UI thread.

    @Override
    public void beforeReplace(Content content) {
        if (!accepts(content)) {
            return;
        }
        coalescer.onBeforeReplace();
        maybeCommit();
    }

    @Override
    public void afterInsert(Content content, int startLine, int startColumn,
            int endLine, int endColumn, CharSequence insertedText) {
        if (!accepts(content)) {
            return;
        }
        long start = content.getIndexer().getCharIndex(startLine, startColumn);
        coalescer.onInsert(start, insertedText);
        maybeCommit();
    }

    @Override
    public void afterDelete(Content content, int startLine, int startColumn,
            int endLine, int endColumn, CharSequence deletedText) {
        if (!accepts(content)) {
            return;
        }
        long start = content.getIndexer().getCharIndex(startLine, startColumn);
        // The end anchor shifts after deletion. The deleted length stays
        // exact, so the range end is start plus that length.
        coalescer.onDelete(start, start + deletedText.length());
        maybeCommit();
    }

    /** Accepts only events from the content this binding listens to. */
    private boolean accepts(Content content) {
        return !projecting && attachedContent == content;
    }

    /** One replace unit ends at afterInsert. Commit each unit at once. */
    private void maybeCommit() {
        if (!folding && coalescer.isIdle()) {
            commitPending();
        }
    }

    private void commitPending() {
        List<TextEdit> edits = coalescer.takeEdits();
        if (edits.isEmpty()) {
            return;
        }
        try {
            // The UI thread serializes view edits with session applies, so
            // the base revision is current at commit time.
            session.apply(EditBatch.of(session.document().revision(), edits));
        } catch (IllegalArgumentException rejected) {
            // shortcut: a malformed legacy range drops its batch and the
            // view stays ahead of the document; upgrade when a view repair
            // flow lands
        }
        if (onCommitted != null) onCommitted.run();
        // A refused apply also leaves the view ahead of the document. Do
        // not write the view content here; the next projection repairs it.
    }
}

/**
 * Coalesces Sora content events into {@link TextEdit} lists in the
 * coordinate space of the batch origin. Pure JVM. Not thread safe; call
 * from one thread only.
 *
 * <p>Sora sends one event sequence per Content.replace call:
 * beforeReplace, at most one afterDelete, then one afterInsert. Standalone
 * insert or delete calls skip beforeReplace. Every sequence completes
 * synchronously, so unit completion is detectable: afterInsert or a
 * standalone event ends a unit.
 *
 * <p>Events report positions in the content state at event time. A folded
 * batch of several units needs one coordinate space, so each unit is
 * translated by the accumulated length delta of the units before it.
 */
final class ContentEventCoalescer {

    private final List<TextEdit> edits = new ArrayList<>();
    private final long[] pendingDelete = new long[2];
    private boolean hasPendingDelete;
    private boolean replaceOpen;
    private long shift;

    /** Opens one replace unit. Flushes a dangling unit from a broken flow. */
    void onBeforeReplace() {
        if (hasPendingDelete) {
            long start = pendingDelete[0];
            long end = pendingDelete[1];
            hasPendingDelete = false;
            emitDelete(start, end);
        }
        replaceOpen = true;
    }

    /** Records the delete part of a unit, or emits a standalone delete. */
    void onDelete(long start, long end) {
        if (end == start) {
            // Content never dispatches a delete for an empty range.
            return;
        }
        if (replaceOpen && !hasPendingDelete) {
            pendingDelete[0] = start - shift;
            pendingDelete[1] = end - shift;
            hasPendingDelete = true;
            return;
        }
        emitDelete(start - shift, end - shift);
    }

    /**
     * Ends the current unit. Merges with a pending delete at the same
     * origin into one replace edit. Copies the text at event time, because
     * Sora may recycle the event buffer.
     */
    void onInsert(long start, CharSequence text) {
        String copy = text.toString();
        long origin = start - shift;
        int removed = 0;
        if (hasPendingDelete) {
            hasPendingDelete = false;
            long delStart = pendingDelete[0];
            long delEnd = pendingDelete[1];
            removed = (int) (delEnd - delStart);
            if (delStart == origin) {
                edits.add(TextEdit.replace(delStart, delEnd, copy));
                shift += copy.length() - removed;
                replaceOpen = false;
                return;
            }
            emitDelete(delStart, delEnd);
        } else if (copy.isEmpty()) {
            // An empty insert with no delete changes no text. It only
            // closes the unit.
            replaceOpen = false;
            return;
        }
        emitInsert(origin, copy);
        shift += copy.length() - removed;
        replaceOpen = false;
    }

    /**
     * True when no unit waits for its remaining events.
     */
    boolean isIdle() {
        return !replaceOpen && !hasPendingDelete;
    }

    /**
     * Returns the edits in ascending order and starts a new batch. Flushes
     * a dangling delete from a broken flow.
     */
    List<TextEdit> takeEdits() {
        if (hasPendingDelete) {
            hasPendingDelete = false;
            emitDelete(pendingDelete[0], pendingDelete[1]);
        }
        if (edits.size() > 1) {
            edits.sort(Comparator.comparingLong(TextEdit::start));
        }
        List<TextEdit> taken = new ArrayList<>(edits);
        edits.clear();
        shift = 0L;
        return taken;
    }

    /** Discards all pending state. Used before a projection. */
    void reset() {
        edits.clear();
        hasPendingDelete = false;
        replaceOpen = false;
        shift = 0L;
    }

    private void emitDelete(long start, long end) {
        edits.add(TextEdit.replace(start, end, ""));
        shift -= end - start;
    }

    /**
     * Adds an insert. Appends onto an insert at the same origin, because
     * the kernel batch forbids two inserts at one point.
     */
    private void emitInsert(long origin, String text) {
        if (!edits.isEmpty()) {
            TextEdit last = edits.get(edits.size() - 1);
            if (last.start() == origin && last.end() == origin) {
                edits.set(edits.size() - 1,
                        TextEdit.replace(origin, origin,
                                last.replacement().toString() + text));
                return;
            }
        }
        edits.add(TextEdit.replace(origin, origin, text));
    }
}
