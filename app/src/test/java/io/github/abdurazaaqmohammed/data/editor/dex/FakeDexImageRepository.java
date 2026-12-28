package io.github.abdurazaaqmohammed.data.editor.dex;

import io.github.abdurazaaqmohammed.domain.editor.DexImageRepository;
import io.github.abdurazaaqmohammed.domain.editor.DexImageSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.DexSaveResult;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * In-memory DexImageRepository for JVM tests.
 * Deterministic: records every committed snapshot and returns fixed
 * revisions. A latch field serializes two threads for concurrency
 * tests, and a latch-plus-throwable pair plants one failure.
 * Lives in test sources only: androidTest cannot see it. S8 reuses it
 * for the save use-case tests.
 */
public final class FakeDexImageRepository implements DexImageRepository {

    /** One committed snapshot, in commit order. */
    public static final class Commit {
        public final DexImageSnapshot snapshot;
        public final int index;

        Commit(DexImageSnapshot snapshot, int index) {
            this.snapshot = snapshot;
            this.index = index;
        }
    }

    private final List<Commit> commits = new ArrayList<>();
    private final AtomicInteger counter = new AtomicInteger();

    /** When non-null, the first commitImage call waits here before completing. */
    public CountDownLatch enterGate;

    /** Set together with enterGate; the blocked thread releases this when past the gate. */
    public CountDownLatch exitGate;

    /** When non-null, the next commitImage call fails with this throwable. */
    public Throwable failureLatch;

    @Override
    public synchronized CompletableFuture<DexSaveResult> commitImage(DexImageSnapshot snapshot) {
        int index = counter.getAndIncrement();
        CountDownLatch enter = enterGate;
        if (enter != null) {
            try {
                enter.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
            CountDownLatch exit = exitGate;
            if (exit != null) {
                exit.countDown();
            }
        }
        Throwable failure = failureLatch;
        if (failure != null) {
            failureLatch = null;
            return CompletableFuture.completedFuture(new DexSaveResult(
                    SaveResult.Status.FAILED, failure, snapshot.baseRevision(), -1L,
                    snapshot.dexFileName(), -1L));
        }
        commits.add(new Commit(snapshot, index));
        return CompletableFuture.completedFuture(new DexSaveResult(
                SaveResult.Status.SAVED, null,
                snapshot.baseRevision(), snapshot.baseRevision(),
                snapshot.dexFileName(), snapshot.generationSnapshot()));
    }

    /** Committed snapshots in completion order. Call from the test thread. */
    public synchronized List<Commit> commits() {
        return new ArrayList<>(commits);
    }

    public synchronized int commitCount() {
        return commits.size();
    }
}
