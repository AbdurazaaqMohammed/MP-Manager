package io.github.abdu.ui.editor.dex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import io.github.abdu.data.editor.dex.DexWorkspaceStoreAdapter;
import io.github.abdu.domain.editor.EditBatch;
import io.github.abdu.domain.editor.EditorDocument;
import io.github.abdu.domain.editor.EditorSession;
import io.github.abdu.domain.editor.EditorSessionFactoryImpl;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.TextEdit;
import io.github.abdu.domain.editor.dex.DexWorkspaceRepository;
import io.github.abdu.domain.editor.dex.DexTreeFactory;
import io.github.abdu.ui.editor.dex.DexEditorSession;
import io.github.abdu.ui.editor.dex.utils.ClassTree;

/**
 * Lifecycle checks for the DEX editor session holder.
 * Covers obtain, existing, close, closeAll, parking, and adoption.
 */
public class DexEditorSessionTest {
    private static final io.github.abdu.domain.editor.dex.DexTreeFactory TEST_TREE_FACTORY =
            (paths, cacheDir) -> new io.github.abdu.ui.editor.dex.utils.ClassTree(paths, cacheDir);


    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void obtainStartsAtRevisionZeroAndCachesByDocumentKey() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        EditorSession first = holder.obtainEditorSession("a.smali", ".class public Lx;\n");

        EditorDocument document = first.document();
        assertEquals(0L, document.revision());
        assertEquals(0L, document.savedRevision());
        assertFalse(document.isDirty());
        assertEquals(".class public Lx;\n",
                document.text().region(0, document.text().length()).toString());

        // A second obtain for the same key returns the cached session.
        assertSame(first, holder.obtainEditorSession("a.smali", "ignored new text"));
        assertSame(first, holder.existingEditorSession("a.smali"));
    }

    @Test
    public void existingEditorSessionReturnsNullForUnknownKey() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        assertNull(holder.existingEditorSession("missing.smali"));
        holder.obtainEditorSession("a.smali", "text");
        assertNull(holder.existingEditorSession("other.smali"));
    }

    @Test
    public void closeEditorSessionRemovesAndClosesThatSessionOnly() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        EditorSession target = holder.obtainEditorSession("a.smali", "abc");
        EditorSession kept = holder.obtainEditorSession("b.smali", "abc");
        assertTrue(target.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 1, "X")))).applied());
        assertTrue(target.canUndo());

        holder.closeEditorSession("a.smali");

        assertNull(holder.existingEditorSession("a.smali"));
        assertSame(kept, holder.existingEditorSession("b.smali"));
        assertFalse("Closed session must report no undo", target.canUndo());
        try {
            target.undo();
            fail("Closed session must refuse undo");
        } catch (IllegalStateException expected) {
            // Expected.
        }
        // Unrelated session stays open and still accepts edits.
        assertTrue(kept.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 1, "Y")))).applied());
    }

    @Test
    public void closeAllEditorSessionsClosesEverySession() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        EditorSession one = holder.obtainEditorSession("a.smali", "abc");
        EditorSession two = holder.obtainEditorSession("b.smali", "abc");
        one.apply(EditBatch.of(0L, Collections.singletonList(TextEdit.replace(0, 1, "X"))));
        two.apply(EditBatch.of(0L, Collections.singletonList(TextEdit.replace(0, 1, "Y"))));

        holder.closeAllEditorSessions();

        assertNull(holder.existingEditorSession("a.smali"));
        assertNull(holder.existingEditorSession("b.smali"));
        assertFalse(one.canUndo());
        assertFalse(two.canUndo());
    }

    @Test
    public void clearedHolderClosesItsSessions() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        EditorSession session = holder.obtainEditorSession("a.smali", "abc");
        session.apply(EditBatch.of(0L, Collections.singletonList(TextEdit.replace(0, 1, "X"))));

        holder.onCleared();

        assertNull(holder.existingEditorSession("a.smali"));
        assertFalse(session.canUndo());
    }

    @Test
    public void clearedParkedHolderKeepsItsSessionsAlive() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        EditorSession session = holder.obtainEditorSession("a.smali", "abc");
        session.apply(EditBatch.of(0L, Collections.singletonList(TextEdit.replace(0, 1, "X"))));
        holder.setParked(true);

        holder.onCleared();

        assertSame(session, holder.existingEditorSession("a.smali"));
        assertTrue(session.canUndo());
        assertTrue(session.undo());
        assertEquals("abc", session.document().text().region(0, 3).toString());
    }

    @Test
    public void trackSaveKeepsLatestFuturePerDocumentKey() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        CompletableFuture<SaveResult> first = new CompletableFuture<>();
        CompletableFuture<SaveResult> second = new CompletableFuture<>();

        assertNull(holder.existingSave("a.smali"));
        holder.trackSave("a.smali", first);
        assertSame(first, holder.existingSave("a.smali"));
        assertNull(holder.existingSave("other.smali"));

        // A later save replaces the tracked future.
        holder.trackSave("a.smali", second);
        assertSame(second, holder.existingSave("a.smali"));
    }

    @Test
    public void existingSaveReturnsTrackedFutureWithoutReplacingIt() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        CompletableFuture<SaveResult> future = new CompletableFuture<>();
        holder.trackSave("a.smali", future);

        assertSame(future, holder.existingSave("a.smali"));
        assertSame(future, holder.existingSave("a.smali"));
        // The holder never swaps futures on its own, even after completion.
        future.complete(new SaveResult(SaveResult.Status.SAVED, null, 0L, 0L));
        assertSame(future, holder.existingSave("a.smali"));
    }

    @Test
    public void clearSaveDropsOwnershipWithoutCompletingTheFuture() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        CompletableFuture<SaveResult> future = new CompletableFuture<>();
        holder.trackSave("a.smali", future);

        holder.clearSave("a.smali");

        assertNull(holder.existingSave("a.smali"));
        assertFalse(future.isDone());
        // The completer keeps full ownership after the holder drops it.
        assertTrue(future.complete(
                new SaveResult(SaveResult.Status.SAVED, null, 0L, 0L)));
        assertTrue(holder.existingSave("a.smali") == null);
    }

    @Test
    public void closingSessionsDoesNotCompleteOrDropSaveFutures() {
        DexEditorSession holder = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        holder.obtainEditorSession("a.smali", "abc");
        holder.obtainEditorSession("b.smali", "abc");
        CompletableFuture<SaveResult> futureA = new CompletableFuture<>();
        CompletableFuture<SaveResult> futureB = new CompletableFuture<>();
        holder.trackSave("a.smali", futureA);
        holder.trackSave("b.smali", futureB);

        holder.closeEditorSession("a.smali");

        assertFalse(futureA.isDone());
        assertFalse(futureB.isDone());
        assertSame(futureA, holder.existingSave("a.smali"));
        assertSame(futureB, holder.existingSave("b.smali"));

        holder.closeAllEditorSessions();

        assertFalse(futureA.isDone());
        assertFalse(futureB.isDone());
        assertSame(futureA, holder.existingSave("a.smali"));
        assertSame(futureB, holder.existingSave("b.smali"));
    }

    @Test
    public void adoptFromMovesSessionsAndParkedDiscardLeavesThemOpen() throws Exception {
        DexEditorSession parked = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        Field workspaceField = DexEditorSession.class.getDeclaredField("workspace");
        workspaceField.setAccessible(true);
        workspaceField.set(parked, new DexWorkspaceStoreAdapter()
                .create(folder.getRoot(), DexWorkspaceRepository.EDITOR_PREFIX));
        EditorSession session = parked.obtainEditorSession("a.smali", "abc");
        assertTrue(session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 1, "X")))).applied());
        parked.setParked(true);

        DexEditorSession adopter = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        adopter.adoptFrom(parked);

        // The adopter owns the session now; the parked holder must not keep it.
        assertSame(session, adopter.existingEditorSession("a.smali"));
        assertNull(parked.existingEditorSession("a.smali"));

        // Final shutdown of the parked holder must not close the adopted session.
        parked.discardParked();
        assertTrue(session.canUndo());
        assertTrue(session.apply(EditBatch.of(1L,
                Collections.singletonList(TextEdit.replace(1, 2, "Y")))).applied());
        assertTrue(session.undo());
        assertEquals("Xbc", session.document().text().region(0, 3).toString());
        assertSame(session, adopter.existingEditorSession("a.smali"));
    }

    @Test
    public void adoptFromTransfersSaveFuturesAndParkedDiscardKeepsThemObservable() throws Exception {
        DexEditorSession parked = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        Field workspaceField = DexEditorSession.class.getDeclaredField("workspace");
        workspaceField.setAccessible(true);
        workspaceField.set(parked, new DexWorkspaceStoreAdapter()
                .create(folder.getRoot(), DexWorkspaceRepository.EDITOR_PREFIX));
        CompletableFuture<SaveResult> future = new CompletableFuture<>();
        parked.trackSave("a.smali", future);
        parked.setParked(true);

        DexEditorSession adopter = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        adopter.adoptFrom(parked);

        // The adopter owns the save now; the parked holder must not keep it.
        assertSame(future, adopter.existingSave("a.smali"));
        assertNull(parked.existingSave("a.smali"));

        // Final shutdown of the parked holder must not complete the adopted save.
        parked.discardParked();
        assertFalse(future.isDone());
        assertSame(future, adopter.existingSave("a.smali"));
    }

    @Test
    public void adoptFromTransfersPathsSoParkedDiscardCannotFinishThem() throws Exception {
        DexEditorSession parked = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        Field workspaceField = DexEditorSession.class.getDeclaredField("workspace");
        workspaceField.setAccessible(true);
        workspaceField.set(parked, new DexWorkspaceStoreAdapter()
                .create(folder.getRoot(), DexWorkspaceRepository.EDITOR_PREFIX));
        Field pathsField = DexEditorSession.class.getDeclaredField("paths");
        pathsField.setAccessible(true);
        List<String> inputPaths = new ArrayList<>(Collections.singletonList(
                new File(folder.getRoot(), "input.dex").getPath()));
        pathsField.set(parked, inputPaths);
        EditorSession session = parked.obtainEditorSession("a.smali", "abc");
        assertTrue(session.apply(EditBatch.of(0L,
                Collections.singletonList(TextEdit.replace(0, 1, "X")))).applied());
        parked.setParked(true);

        DexEditorSession adopter = new DexEditorSession(new DexWorkspaceStoreAdapter(), new EditorSessionFactoryImpl(), TEST_TREE_FACTORY);
        adopter.adoptFrom(parked);

        // The adopter owns the input paths; the parked holder must not keep them.
        assertSame(inputPaths, pathsField.get(adopter));
        assertNull(pathsField.get(parked));

        // Final shutdown of the parked holder must not finish the adopter's inputs.
        parked.discardParked();
        assertNull(pathsField.get(parked));
        assertSame(inputPaths, pathsField.get(adopter));
        assertSame(session, adopter.existingEditorSession("a.smali"));
        assertTrue(session.canUndo());
    }
}
