package io.github.abdurazaaqmohammed.domain.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.file.Path;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.domain.editor.fakes.FakeDocumentRepository;
import io.github.abdu.domain.editor.DocumentId;
import io.github.abdu.domain.editor.DocumentRepository;
import io.github.abdu.domain.editor.DocumentSnapshot;
import io.github.abdu.domain.editor.EditBatch;
import io.github.abdu.domain.editor.EditorDocumentImpl;
import io.github.abdu.domain.editor.EditorSessionImpl;
import io.github.abdu.domain.editor.SaveDocument;
import io.github.abdu.domain.editor.TextEdit;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.SaveResult;

/**
 * Explicit-save acceptance tests: frozen-contracts §6 items 8, 9, and 10,
 * JVM halves. Only the explicit save persists. A failed save and a
 * concurrent edit during save keep the document dirty.
 */
public class SaveDocumentTest {

    private static EditorSessionImpl sessionWith(String text) {
        return new EditorSessionImpl(
                new EditorDocumentImpl(new DocumentId("doc-save"), text));
    }

    private static void apply(EditorSessionImpl session, long baseRevision,
            long start, long end, String replacement) {
        session.apply(EditBatch.of(baseRevision,
                Collections.singletonList(TextEdit.replace(start, end, replacement))));
    }

    @Test
    public void savePersistsOnlyAfterExplicitAction() {
        EditorSessionImpl session = sessionWith("abc");
        FakeDocumentRepository repository = new FakeDocumentRepository();
        SaveDocument saveDocument = new SaveDocument(session, repository);

        apply(session, 0L, 3, 3, "def");
        assertEquals("Apply must not persist", 0, repository.saveCount());

        assertTrue(session.undo());
        assertEquals("Undo must not persist", 0, repository.saveCount());
        assertTrue(session.document().isDirty());

        SaveResult result = saveDocument.save().join();

        assertEquals("One explicit save makes exactly one repository call",
                1, repository.saveCount());
        assertEquals("The snapshot is captured at the user action",
                2L, repository.recordedSaves().get(0).revision());
        assertEquals("abc", repository.recordedText(0));
        assertEquals(SaveResult.Status.SAVED, result.status());
        assertEquals(2L, session.document().savedRevision());
        assertFalse(session.document().isDirty());
    }

    @Test
    public void failedSavePreservesDirtyState() {
        EditorSessionImpl session = sessionWith("abc");
        FakeDocumentRepository repository = new FakeDocumentRepository();
        repository.failWith(new IllegalStateException("disk full"));
        SaveDocument saveDocument = new SaveDocument(session, repository);
        apply(session, 0L, 3, 3, "def");

        SaveResult result = saveDocument.save().join();

        assertEquals(SaveResult.Status.FAILED, result.status());
        assertTrue(result.failure() instanceof IllegalStateException);
        assertEquals("disk full", result.failure().getMessage());
        assertEquals("A failed save must not move savedRevision",
                0L, session.document().savedRevision());
        assertTrue("A failed save must keep the document dirty",
                session.document().isDirty());
        assertEquals("A failed save must not change the text",
                "abcdef", session.document().text().region(0, 6).toString());

        // A repository future that completes exceptionally converts to the
        // same typed failure and leaves the state untouched.
        EditorSessionImpl second = sessionWith("abc");
        SaveDocument exceptional = new SaveDocument(second, new DocumentRepository() {
            @Override
            public CompletableFuture<SaveResult> save(DocumentSnapshot snapshot) {
                return CompletableFuture.failedFuture(new IllegalStateException("io"));
            }

            @Override
            public CompletableFuture<SaveResult> saveCopy(DocumentSnapshot snapshot, Path target) {
                throw new UnsupportedOperationException();
            }
        });
        apply(second, 0L, 3, 3, "def");

        SaveResult typed = exceptional.save().join();

        assertEquals(SaveResult.Status.FAILED, typed.status());
        assertTrue(typed.failure() instanceof IllegalStateException);
        assertEquals(0L, second.document().savedRevision());
        assertTrue(second.document().isDirty());
    }

    @Test
    public void concurrentEditDuringSavePreservesDirty() throws Exception {
        EditorSessionImpl session = sessionWith("abc");
        FakeDocumentRepository repository = new FakeDocumentRepository();
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        repository.holdSavesOn(entered, release);
        SaveDocument saveDocument = new SaveDocument(session, repository);
        apply(session, 0L, 3, 3, "def");

        CompletableFuture<SaveResult> future = saveDocument.save();

        assertTrue("The save must reach the repository",
                entered.await(5, TimeUnit.SECONDS));
        assertEquals(1, repository.saveCount());
        assertEquals("The snapshot is captured before the concurrent edit",
                "abcdef", repository.recordedText(0));

        // The user edits while the save is in flight. Revision moves to 2.
        apply(session, 1L, 6, 6, "ghi");
        assertEquals(2L, session.document().revision());

        repository.releaseSave();
        SaveResult result = future.get(5, TimeUnit.SECONDS);

        assertEquals(SaveResult.Status.SAVED, result.status());
        assertEquals("The submitted revision is the one captured at the action",
                1L, result.submittedRevision());
        assertEquals("The stale completion must not mark the newer revision saved",
                0L, session.document().savedRevision());
        assertTrue("A concurrent edit during save must keep the document dirty",
                session.document().isDirty());

        // The save is re-offered. No edit lands during this one.
        SaveResult second = saveDocument.save().join();
        assertEquals(SaveResult.Status.SAVED, second.status());
        assertEquals(2L, session.document().savedRevision());
        assertFalse(session.document().isDirty());
    }

    @Test
    public void successfulSaveClearsDirtyAtSameRevision() {
        EditorSessionImpl session = sessionWith("abc");
        FakeDocumentRepository repository = new FakeDocumentRepository();
        SaveDocument saveDocument = new SaveDocument(session, repository);
        apply(session, 0L, 3, 3, "def");
        assertTrue(session.document().isDirty());
        long revisionAtAction = session.document().revision();

        SaveResult result = saveDocument.save().join();

        assertEquals(SaveResult.Status.SAVED, result.status());
        assertEquals(revisionAtAction, result.submittedRevision());
        assertEquals(revisionAtAction, result.persistedRevision());
        assertEquals("The revision does not move during the save",
                revisionAtAction, session.document().revision());
        assertEquals("markSaved records the persisted revision",
                revisionAtAction, session.document().savedRevision());
        assertFalse(session.document().isDirty());
    }

    @Test
    public void notModifiedResultDoesNotDirty() {
        EditorSessionImpl session = sessionWith("abc");
        FakeDocumentRepository repository = new FakeDocumentRepository();
        repository.reportNotModified();
        SaveDocument saveDocument = new SaveDocument(session, repository);
        apply(session, 0L, 3, 3, "def");

        SaveResult result = saveDocument.save().join();

        assertEquals(SaveResult.Status.NOT_MODIFIED, result.status());
        assertEquals(1L, session.document().savedRevision());
        assertFalse("NOT_MODIFIED behaves as clean",
                session.document().isDirty());
    }
}
