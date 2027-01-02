package io.github.abdurazaaqmohammed.domain.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import io.github.abdu.domain.editor.DocumentId;
import io.github.abdu.domain.editor.EditBatch;
import io.github.abdu.domain.editor.EditorDocument;
import io.github.abdu.domain.editor.EditorDocumentImpl;
import io.github.abdu.domain.editor.EditorSessionImpl;
import io.github.abdu.domain.editor.TextEdit;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;
import io.github.abdu.domain.editor.ApplyResult;

/**
 * Apply-path checks for the editor kernel: empty batch, success with derived
 * dirty state, revision conflict, validation failure, suppression, and save
 * marking.
 */
public class EditorSessionApplyTest {

    private static EditorSessionImpl sessionWith(String text) {
        return new EditorSessionImpl(
                new EditorDocumentImpl(new DocumentId("doc-1"), text));
    }

    @Test
    public void emptyBatchIsNoOp() {
        EditorSessionImpl session = sessionWith("abc");
        ApplyResult result = session.apply(EditBatch.EMPTY);
        assertFalse(result.applied());
        assertEquals(ApplyResult.Reason.EMPTY_BATCH, result.reason());
        assertEquals(0L, session.document().revision());
        assertFalse(session.canUndo());
        assertEquals(0, session.history().size());
        assertEquals("abc", session.document().text().region(0, 3).toString());
    }

    @Test
    public void emptyEditListIsNoOp() {
        EditorSessionImpl session = sessionWith("abc");
        ApplyResult result = session.apply(
                EditBatch.of(0L, Collections.<TextEdit>emptyList()));
        assertFalse(result.applied());
        assertEquals(ApplyResult.Reason.EMPTY_BATCH, result.reason());
        assertEquals(0L, session.document().revision());
    }

    @Test
    public void applySuccessBumpsRevisionAndDerivesDirty() {
        EditorSessionImpl session = sessionWith("abc");
        EditorDocument doc = session.document();
        assertFalse(doc.isDirty());

        ApplyResult result = session.apply(
                EditBatch.of(0L, Collections.singletonList(TextEdit.replace(3, 3, "def"))));

        assertTrue(result.applied());
        assertEquals(ApplyResult.Reason.APPLIED, result.reason());
        assertEquals(1L, result.newRevision());
        assertEquals(1L, doc.revision());
        assertEquals("abcdef", doc.text().region(0, 6).toString());
        assertEquals(1, session.history().size());
        assertTrue(doc.isDirty());

        session.markSaved(1L);
        assertFalse(doc.isDirty());
        assertEquals(1L, doc.savedRevision());
    }

    @Test
    public void multiEditBatchAppliesAtomicallyAsOneEntry() {
        EditorSessionImpl session = sessionWith("hello world");
        ApplyResult result = session.apply(EditBatch.of(0L, java.util.Arrays.asList(
                TextEdit.replace(0, 5, "goodbye"),
                TextEdit.replace(11, 11, "!"))));
        assertTrue(result.applied());
        assertEquals("goodbye world!",
                session.document().text().region(0, 14).toString());
        assertEquals(1, session.history().size());
        assertEquals(1L, session.document().revision());
    }

    @Test
    public void baseRevisionConflictChangesNothing() {
        EditorSessionImpl session = sessionWith("abc");
        EditBatch stale = EditBatch.of(5L,
                Collections.singletonList(TextEdit.replace(0, 1, "X")));
        long revisionBefore = session.document().revision();
        int historyBefore = session.history().size();

        ApplyResult result = session.apply(stale);

        assertFalse(result.applied());
        assertEquals(ApplyResult.Reason.REVISION_CONFLICT, result.reason());
        assertEquals("abc", session.document().text().region(0, 3).toString());
        assertEquals(revisionBefore, session.document().revision());
        assertEquals(historyBefore, session.history().size());
        assertFalse(session.document().isDirty());
    }

    @Test
    public void outOfRangeEditFailsValidationAndChangesNothing() {
        EditorSessionImpl session = sessionWith("abc");
        long revisionBefore = session.document().revision();

        ApplyResult result = session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 99, "X"))));

        assertFalse(result.applied());
        assertEquals(ApplyResult.Reason.VALIDATION_FAILED, result.reason());
        assertEquals("abc", session.document().text().region(0, 3).toString());
        assertEquals(revisionBefore, session.document().revision());
        assertEquals(0, session.history().size());
        assertFalse(session.canUndo());
    }

    @Test
    public void suppressedApplyChangesTextWithoutHistory() {
        EditorSessionImpl session = sessionWith("abc");
        session.suppressRecording(true);
        ApplyResult result = session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 3, "xyz"))));
        assertTrue(result.applied());
        assertEquals("xyz", session.document().text().region(0, 3).toString());
        assertEquals(1L, session.document().revision());
        assertEquals(0, session.history().size());
        assertFalse(session.canUndo());

        session.suppressRecording(false);
        ApplyResult recorded = session.apply(EditBatch.of(1L,
                Collections.singletonList(TextEdit.replace(0, 3, "q"))));
        assertTrue(recorded.applied());
        assertEquals(1, session.history().size());
    }

    @Test
    public void markSavedWithStaleRevisionIsIgnored() {
        EditorSessionImpl session = sessionWith("abc");
        session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(3, 3, "d"))));
        session.markSaved(1L);
        assertFalse(session.document().isDirty());

        session.apply(EditBatch.of(1L,
                Collections.singletonList(TextEdit.replace(4, 4, "e"))));
        assertTrue(session.document().isDirty());

        session.markSaved(1L);
        assertEquals("Stale save must not lower savedRevision",
                1L, session.document().savedRevision());
        assertTrue(session.document().isDirty());

        session.markSaved(2L);
        assertEquals(2L, session.document().savedRevision());
        assertFalse(session.document().isDirty());
    }

    @Test
    public void derivedDirtyTracksRevisionsNotAFlag() {
        EditorSessionImpl session = sessionWith("");
        EditorDocument doc = session.document();
        session.markSaved(0L);
        assertFalse(doc.isDirty());
        session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 0, "a"))));
        assertTrue(doc.isDirty());
        session.undo();
        assertTrue("Undo changes content; revision moved past savedRevision",
                doc.isDirty());
        session.redo();
        assertTrue(doc.isDirty());
    }
}
