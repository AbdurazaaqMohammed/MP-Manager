package io.github.abdurazaaqmohammed.domain.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * Undo/redo round-trip checks, boundary refusal, out-of-history clear
 * behavior, and the two-session document case.
 */
public class EditorSessionUndoTest {

    private static EditorSessionImpl sessionWith(String text) {
        return new EditorSessionImpl(
                new EditorDocumentImpl(new DocumentId("doc-undo"), text));
    }

    @Test
    public void initialTextIsNotHistoryEntry() {
        EditorSessionImpl session = sessionWith("abc");
        assertFalse(session.canUndo());
        assertFalse(session.undo());
        assertFalse(session.document().isDirty());
    }

    @Test
    public void undoRedoRoundTripIsByteExact() {
        // CRLF content plus multi-code-unit characters.
        String original = "line one\r\nline two é\r\n\ttabbed";
        EditorSessionImpl session = sessionWith(original);
        session.apply(EditBatch.of(0L, Arrays.asList(
                TextEdit.replace(10, 18, "2"),
                TextEdit.replace(original.length(), original.length(), " [end]"))));
        String after = session.document().text().region(0, session.document().text().length()).toString();
        assertEquals("line one\r\n2 é\r\n\ttabbed [end]", after);

        assertTrue(session.undo());
        assertEquals(original,
                session.document().text().region(0, original.length()).toString());
        assertEquals(2L, session.document().revision());
        assertTrue(session.canRedo());
        assertFalse(session.canUndo());

        assertTrue(session.redo());
        assertEquals("line one\r\n2 é\r\n\ttabbed [end]",
                session.document().text().region(0, session.document().text().length()).toString());
        assertEquals(3L, session.document().revision());
    }

    @Test
    public void undoRefusedAfterOutOfHistoryBumpAndForwardHistoryCleared() {
        EditorSessionImpl session = sessionWith("abc");
        session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 1, "X"))));
        session.apply(EditBatch.of(1L,
                Collections.singletonList(TextEdit.replace(1, 2, "Y"))));
        assertTrue(session.canUndo());
        assertFalse("Two applies leave an empty redo stack",
                session.canRedo());
        EditorDocumentImpl doc = (EditorDocumentImpl) session.document();

        // Reload or source replacement lands outside apply.
        doc.noteOutOfHistoryChange();

        assertTrue(session.canUndo());
        assertFalse("Out-of-history bump must keep forward history empty",
                session.canRedo());
        assertEquals("XYc", session.document().text().region(0, 3).toString());
        assertEquals(3L, doc.revision());

        // Boundary refusal: the top undo entry expects the pre-bump text.
        assertFalse(session.undo());
        assertEquals("Text must stay unchanged after refusal",
                "XYc", session.document().text().region(0, 3).toString());
        assertEquals(3L, doc.revision());
    }

    @Test
    public void undoOnEmptyHistoryIsRefused() {
        EditorSessionImpl session = sessionWith("abc");
        assertFalse(session.undo());
        assertFalse(session.redo());
        assertEquals("abc", session.document().text().region(0, 3).toString());
        assertEquals(0L, session.document().revision());
    }

    @Test
    public void historyClearRemovesAllEntries() {
        EditorSessionImpl session = sessionWith("abc");
        session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(3, 3, "d"))));
        session.apply(EditBatch.of(1L,
                Collections.singletonList(TextEdit.replace(4, 4, "e"))));
        assertEquals(2, session.history().size());
        session.history().clear();
        assertEquals(0, session.history().size());
        assertFalse(session.canUndo());
        assertFalse(session.canRedo());
        assertEquals("Text stays after history clear",
                "abcde", session.document().text().region(0, 5).toString());
    }

    @Test
    public void secondSessionApplyRefusesFirstSessionUndo() {
        EditorDocumentImpl doc = new EditorDocumentImpl(new DocumentId("shared"), "abc");
        EditorSessionImpl sessionA = new EditorSessionImpl(doc);
        EditorSessionImpl sessionB = new EditorSessionImpl(doc);

        assertTrue(sessionA.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 3, "xyz")))).applied());
        assertEquals(1L, doc.revision());
        assertTrue(sessionA.canUndo());

        // Session B builds on the new state.
        assertTrue(sessionB.apply(EditBatch.of(1L,
                Collections.singletonList(TextEdit.replace(3, 3, "!")))).applied());
        assertEquals(2L, doc.revision());
        assertEquals("xyz!", doc.text().region(0, 4).toString());

        // Session A's undo entry expects revision 1 with text "xyz". Refused.
        assertFalse("Session A must not undo across session B's edit",
                sessionA.undo());
        assertEquals("xyz!", doc.text().region(0, 4).toString());
        assertEquals(2L, doc.revision());

        // Session B still sits at its own boundary and can undo.
        assertTrue(sessionB.undo());
        assertEquals("xyz", doc.text().region(0, 3).toString());
        assertEquals(3L, doc.revision());
    }

    @Test
    public void redoOfSupersededEntryIsRefused() {
        EditorSessionImpl session = sessionWith("abc");
        session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 1, "X"))));
        session.undo();
        // New apply clears the forward stack anyway; assert both guards:
        session.apply(EditBatch.of(2L,
                Collections.singletonList(TextEdit.replace(0, 3, "new"))));
        assertFalse("Redo stack was cleared by the new apply",
                session.canRedo());
        assertFalse(session.redo());
    }

    @Test
    public void closeDetachesAndRefusesFurtherMutations() {
        EditorDocumentImpl doc = new EditorDocumentImpl(new DocumentId("closing"), "abc");
        EditorSessionImpl session = new EditorSessionImpl(doc);
        session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 1, "X"))));
        session.close();
        assertFalse(doc.revision() == 0);
        try {
            session.apply(EditBatch.of(doc.revision(),
                    Collections.singletonList(TextEdit.replace(0, 1, "Y"))));
            throw new AssertionError("apply after close must throw");
        } catch (IllegalStateException expected) {
            // Expected: closed session refuses work.
        }
        try {
            session.undo();
            throw new AssertionError("undo after close must throw");
        } catch (IllegalStateException expected) {
            // Expected.
        }
    }
}
