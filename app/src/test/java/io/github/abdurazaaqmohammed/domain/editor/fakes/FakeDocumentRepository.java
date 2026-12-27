package io.github.abdurazaaqmohammed.domain.editor.fakes;

import io.github.abdurazaaqmohammed.domain.editor.DocumentRepository;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

/**
 * Deterministic in-memory {@link DocumentRepository} for business tests.
 * Self-contained: no other test infrastructure required.
 * Configurable: fail every save with a set exception, hold each save on a
 * latch so a concurrent edit can land mid-save, and record every save for
 * zero-write assertions. Never sets savedRevision itself.
 */
public final class FakeDocumentRepository implements DocumentRepository {

    private final List<DocumentSnapshot> saves = new ArrayList<>();
    private Throwable failure;
    private SaveResult.Status status = SaveResult.Status.SAVED;
    private CountDownLatch enteredGate;
    private CountDownLatch releaseGate;

    /** Succeeds as an in-memory save: SAVED at the snapshot's revision. */
    public FakeDocumentRepository() {
    }

    /** Marks every subsequent save failed with the given exception. */
    public void failWith(Throwable cause) {
        failure = cause;
    }

    /**
     * Marks every subsequent save NOT_MODIFIED at the snapshot revision.
     * A set failure takes precedence over this status.
     */
    public void reportNotModified() {
        status = SaveResult.Status.NOT_MODIFIED;
    }

    /**
     * Blocks every subsequent save on {@code release} after recording it.
     * Counts down {@code entered} when the save body starts, so a test can
     * wait for the in-flight state deterministically. The save body holds
     * no monitor while it waits, so a concurrent edit cannot deadlock.
     */
    public void holdSavesOn(CountDownLatch entered, CountDownLatch release) {
        enteredGate = entered;
        releaseGate = release;
    }

    /** Releases a save held by {@link #holdSavesOn}. Does nothing if none. */
    public void releaseSave() {
        if (releaseGate != null) {
            releaseGate.countDown();
        }
    }

    /** Returns every snapshot passed to save, in call order. */
    public synchronized List<DocumentSnapshot> recordedSaves() {
        return new ArrayList<>(saves);
    }

    /** Returns the number of save calls. Zero means nothing persisted. */
    public synchronized int saveCount() {
        return saves.size();
    }

    /** Copies the text of one recorded snapshot as one String. */
    public synchronized String recordedText(int index) {
        DocumentSnapshot snapshot = saves.get(index);
        return snapshot.region(0, snapshot.length()).toString();
    }

    @Override
    public CompletableFuture<SaveResult> save(DocumentSnapshot snapshot) {
        record(snapshot);
        if (releaseGate == null) {
            return CompletableFuture.completedFuture(resultFor(snapshot));
        }
        if (enteredGate != null) {
            enteredGate.countDown();
        }
        // Off-thread completion so the calling thread stays free while the
        // save is in flight, like the real off-UI-thread repositories.
        return CompletableFuture.supplyAsync(() -> {
            try {
                releaseGate.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new SaveResult(SaveResult.Status.FAILED, e,
                        snapshot.revision(), -1L);
            }
            return resultFor(snapshot);
        });
    }

    @Override
    public CompletableFuture<SaveResult> saveCopy(DocumentSnapshot snapshot, Path target) {
        throw new UnsupportedOperationException("saveCopy is outside this fake's scope");
    }

    private synchronized void record(DocumentSnapshot snapshot) {
        saves.add(snapshot);
    }

    private synchronized SaveResult resultFor(DocumentSnapshot snapshot) {
        if (failure != null) {
            return new SaveResult(SaveResult.Status.FAILED, failure,
                    snapshot.revision(), -1L);
        }
        if (status == SaveResult.Status.NOT_MODIFIED) {
            return new SaveResult(SaveResult.Status.NOT_MODIFIED, null,
                    snapshot.revision(), snapshot.revision());
        }
        return new SaveResult(SaveResult.Status.SAVED, null,
                snapshot.revision(), snapshot.revision());
    }
}
