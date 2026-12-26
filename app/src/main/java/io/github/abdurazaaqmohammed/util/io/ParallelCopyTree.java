package io.github.abdurazaaqmohammed.util.io;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Recursive directory copy helper mirroring {@link ParallelDeleteTree}.
 * Small flat directories and single files stay sequential; larger or nested
 * trees copy across a bounded work-stealing pool to hide IPC latency on
 * Android shared storage while capping concurrent large-file transfers and
 * keeping the displayed filename pinned to the largest active file.
 */
public final class ParallelCopyTree {

    private static final int SMALL_FLAT_THRESHOLD = 8;
    private static final int LEAF_BATCH_SIZE = 32;
    private static final long LARGE_FILE_THRESHOLD = 8L * 1024L * 1024L;
    private static final int MAX_CONCURRENT_LARGE_FILES = 2;

    private ParallelCopyTree() {
    }

    /** Returns true when {@code dir} has few direct entries and no subdirectories. */
    static boolean isSmallFlatDir(File dir) {
        if (dir == null) return false;
        String[] names = dir.list();
        if (names == null || names.length > SMALL_FLAT_THRESHOLD) return false;
        for (String name : names) {
            if (new File(dir, name).isDirectory()) return false;
        }
        return true;
    }

    /** Copies {@code src} to {@code dest}, parallelizing larger or nested directory trees. */
    public static void copy(File src, File dest, FileUtils.TransferListener listener) throws IOException {
        if (listener != null) listener.checkpoint();
        if (!src.isDirectory()) {
            File target = dest.isDirectory() ? new File(dest, src.getName()) : dest;
            FileUtils.copyFile(src, target, listener);
            return;
        }
        if (isSmallFlatDir(src)) {
            copySequential(src, dest, listener);
            return;
        }

        int workers = Math.min(8, Math.max(4, Runtime.getRuntime().availableProcessors()));
        ForkJoinPool pool = new ForkJoinPool(workers);
        Semaphore largeFilePermits = new Semaphore(Math.min(MAX_CONCURRENT_LARGE_FILES, workers));
        AtomicReference<Throwable> errorRef = new AtomicReference<>();
        PinnedProgressTracker tracker = listener == null ? null : new PinnedProgressTracker(listener);
        try {
            pool.invoke(new CopyDirTask(src, dest, workers, tracker, largeFilePermits, errorRef));
        } catch (Throwable ex) {
            errorRef.compareAndSet(null, ex);
        } finally {
            pool.shutdownNow();
        }
        rethrowIfFailed(errorRef.get());
    }

    private static void copySequential(File src, File dest, FileUtils.TransferListener listener) throws IOException {
        if (listener != null) listener.checkpoint();
        if (src.isDirectory()) {
            ensureDirectory(dest);
            String[] children = listChildren(src);
            for (String child : children) {
                if (listener != null) listener.checkpoint();
                copySequential(new File(src, child), new File(dest, child), listener);
            }
        } else {
            File target = dest.isDirectory() ? new File(dest, src.getName()) : dest;
            FileUtils.copyFile(src, target, listener);
        }
    }

    private static void ensureDirectory(File dest) throws IOException {
        if (!dest.exists() && !dest.mkdirs() && !dest.isDirectory()) {
            throw new IOException("Cannot create directory: " + dest.getAbsolutePath());
        }
    }

    private static String[] listChildren(File src) throws IOException {
        String[] children = src.list();
        if (children == null) {
            throw new IOException("Cannot read directory: " + src.getAbsolutePath());
        }
        return children;
    }

    private static boolean checkPointSafe(PinnedProgressTracker tracker, AtomicReference<Throwable> errorRef) {
        if (errorRef.get() != null) return false;
        if (tracker == null) return true;
        try {
            tracker.checkpoint();
            return true;
        } catch (Throwable ex) {
            errorRef.compareAndSet(null, ex);
            return false;
        }
    }

    private static boolean acquireLargeFilePermit(Semaphore permits,
                                                  PinnedProgressTracker tracker,
                                                  AtomicReference<Throwable> errorRef) {
        while (errorRef.get() == null) {
            if (!checkPointSafe(tracker, errorRef)) return false;
            try {
                if (permits.tryAcquire(100L, TimeUnit.MILLISECONDS)) {
                    return true;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                errorRef.compareAndSet(null, new TransferCancelledException());
                return false;
            }
        }
        return false;
    }

    private static void copySingleFile(File src,
                                       File dst,
                                       PinnedProgressTracker tracker,
                                       Semaphore largeFilePermits,
                                       AtomicReference<Throwable> errorRef) {
        if (!checkPointSafe(tracker, errorRef)) return;
        long size = Math.max(0L, src.length());
        boolean large = size >= LARGE_FILE_THRESHOLD;
        if (large && !acquireLargeFilePermit(largeFilePermits, tracker, errorRef)) {
            return;
        }
        long activeId = -1L;
        FileUtils.TransferListener adapter = null;
        try {
            if (tracker != null) {
                activeId = tracker.onFileStart(src, dst, size);
                adapter = tracker.adapterForFile(errorRef);
            }
            FileUtils.copyFile(src, dst, adapter);
        } catch (Throwable ex) {
            errorRef.compareAndSet(null, ex);
        } finally {
            if (tracker != null && activeId >= 0L) {
                tracker.onFileFinish(activeId);
            }
            if (large) {
                largeFilePermits.release();
            }
        }
    }

    private static void rethrowIfFailed(Throwable failure) throws IOException {
        if (failure == null) return;
        if (failure instanceof TransferCancelledException tc) throw tc;
        if (failure instanceof IOException ioe) throw ioe;
        if (failure instanceof RuntimeException re) throw re;
        if (failure instanceof Error err) throw err;
        throw new IOException(failure);
    }

    private static final class CopyPair {
        final File src;
        final File dst;

        CopyPair(File src, File dst) {
            this.src = src;
            this.dst = dst;
        }
    }

    private static final class CopyDirTask extends RecursiveAction {
        private final File src;
        private final File dest;
        private final int workers;
        private final PinnedProgressTracker tracker;
        private final Semaphore largeFilePermits;
        private final AtomicReference<Throwable> errorRef;

        CopyDirTask(File src,
                    File dest,
                    int workers,
                    PinnedProgressTracker tracker,
                    Semaphore largeFilePermits,
                    AtomicReference<Throwable> errorRef) {
            this.src = src;
            this.dest = dest;
            this.workers = workers;
            this.tracker = tracker;
            this.largeFilePermits = largeFilePermits;
            this.errorRef = errorRef;
        }

        @Override
        protected void compute() {
            if (!checkPointSafe(tracker, errorRef)) return;
            String[] children;
            try {
                ensureDirectory(dest);
                children = listChildren(src);
            } catch (Throwable ex) {
                errorRef.compareAndSet(null, ex);
                return;
            }
            if (!checkPointSafe(tracker, errorRef)) return;

            List<CopyDirTask> dirTasks = new ArrayList<>();
            List<CopyPair> files = new ArrayList<>();
            for (String child : children) {
                if (!checkPointSafe(tracker, errorRef)) return;
                File srcChild = new File(src, child);
                File dstChild = new File(dest, child);
                if (srcChild.isDirectory()) {
                    dirTasks.add(new CopyDirTask(srcChild, dstChild, workers, tracker, largeFilePermits, errorRef));
                } else {
                    files.add(new CopyPair(srcChild, dstChild));
                }
            }

            int batchSize = files.isEmpty()
                    ? LEAF_BATCH_SIZE
                    : Math.min(LEAF_BATCH_SIZE, Math.max(1, (files.size() + workers - 1) / workers));
            List<RecursiveAction> forked = new ArrayList<>(dirTasks.size() + (files.size() / batchSize));
            for (CopyDirTask dirTask : dirTasks) {
                if (errorRef.get() != null) break;
                dirTask.fork();
                forked.add(dirTask);
            }

            List<CopyPair> inlineBatch = null;
            for (int start = 0; start < files.size() && errorRef.get() == null; start += batchSize) {
                int end = Math.min(files.size(), start + batchSize);
                List<CopyPair> batch = files.subList(start, end);
                if (end < files.size()) {
                    CopyFilesBatchTask batchTask = new CopyFilesBatchTask(
                            new ArrayList<>(batch), tracker, largeFilePermits, errorRef);
                    batchTask.fork();
                    forked.add(batchTask);
                } else {
                    inlineBatch = batch;
                }
            }

            if (inlineBatch != null && errorRef.get() == null) {
                for (CopyPair pair : inlineBatch) {
                    if (!checkPointSafe(tracker, errorRef)) break;
                    copySingleFile(pair.src, pair.dst, tracker, largeFilePermits, errorRef);
                }
            }

            for (RecursiveAction task : forked) {
                try {
                    task.join();
                } catch (Throwable ex) {
                    errorRef.compareAndSet(null, ex);
                }
            }
        }
    }

    private static final class CopyFilesBatchTask extends RecursiveAction {
        private final List<CopyPair> pairs;
        private final PinnedProgressTracker tracker;
        private final Semaphore largeFilePermits;
        private final AtomicReference<Throwable> errorRef;

        CopyFilesBatchTask(List<CopyPair> pairs,
                           PinnedProgressTracker tracker,
                           Semaphore largeFilePermits,
                           AtomicReference<Throwable> errorRef) {
            this.pairs = pairs;
            this.tracker = tracker;
            this.largeFilePermits = largeFilePermits;
            this.errorRef = errorRef;
        }

        @Override
        protected void compute() {
            for (CopyPair pair : pairs) {
                if (!checkPointSafe(tracker, errorRef)) return;
                copySingleFile(pair.src, pair.dst, tracker, largeFilePermits, errorRef);
            }
        }
    }

    /**
     * Serializes listener notifications and pins the displayed filename to the
     * largest active file (ties break to the lexicographically smallest path).
     */
    static final class PinnedProgressTracker {
        private final FileUtils.TransferListener delegate;
        private final boolean supportsPinned;
        private final Object callbackLock = new Object();
        private final AtomicLong nextId = new AtomicLong(1L);
        private final Map<Long, ActiveFile> active = new HashMap<>();
        private ActiveFile pinned;

        PinnedProgressTracker(FileUtils.TransferListener delegate) {
            this.delegate = delegate;
            this.supportsPinned = delegate.supportsPinnedProgress();
        }

        long onFileStart(File src, File dst, long size) {
            long id = nextId.getAndIncrement();
            ActiveFile candidate = new ActiveFile(id, src, dst, size, src.getAbsolutePath());
            synchronized (callbackLock) {
                if (!supportsPinned) {
                    // Legacy listeners expect one onFile and onFileSize pair per
                    // file, the same as the sequential copy path.
                    delegate.onFile(src, dst);
                    delegate.onFileSize(size);
                    return id;
                }
                active.put(id, candidate);
                delegate.onFileCounted(src, dst);
                if (pinned == null || isHigherPriority(candidate, pinned)) {
                    pinned = candidate;
                    delegate.onPinnedFile(candidate.src, candidate.dst, candidate.size);
                }
            }
            return id;
        }

        void onFileFinish(long id) {
            if (!supportsPinned) return;
            synchronized (callbackLock) {
                ActiveFile removed = active.remove(id);
                if (removed == null || pinned == null || pinned.id != id) {
                    return;
                }
                ActiveFile next = null;
                for (ActiveFile entry : active.values()) {
                    if (next == null || isHigherPriority(entry, next)) {
                        next = entry;
                    }
                }
                pinned = next;
                if (next != null) {
                    delegate.onPinnedFile(next.src, next.dst, next.size);
                }
            }
        }

        void onBytes(long count) {
            if (count <= 0L) return;
            synchronized (callbackLock) {
                delegate.onBytes(count);
            }
        }

        void checkpoint() {
            // Intentionally outside callbackLock so a paused worker never blocks
            // peer threads reporting bytes or completion.
            delegate.checkpoint();
        }

        FileUtils.TransferListener adapterForFile(AtomicReference<Throwable> errorRef) {
            return new FileUtils.TransferListener() {
                @Override
                public void onFile(File source, File destination) {
                    // Start and pinned-label updates are already dispatched in onFileStart.
                }

                @Override
                public void onFileSize(long totalBytes) {
                    // Reported with the pinned entry in onFileStart / onFileFinish.
                }

                @Override
                public void onBytes(long count) {
                    PinnedProgressTracker.this.onBytes(count);
                }

                @Override
                public void checkpoint() throws TransferCancelledException {
                    if (errorRef.get() != null) {
                        Throwable err = errorRef.get();
                        if (err instanceof TransferCancelledException tc) throw tc;
                        throw new TransferCancelledException();
                    }
                    PinnedProgressTracker.this.checkpoint();
                }

                @Override
                public TransferControl control() {
                    return delegate.control();
                }
            };
        }

        private static boolean isHigherPriority(ActiveFile candidate, ActiveFile current) {
            if (candidate.size != current.size) {
                return candidate.size > current.size;
            }
            return candidate.sortPath.compareTo(current.sortPath) < 0;
        }

        private static final class ActiveFile {
            final long id;
            final File src;
            final File dst;
            final long size;
            final String sortPath;

            ActiveFile(long id, File src, File dst, long size, String sortPath) {
                this.id = id;
                this.src = src;
                this.dst = dst;
                this.size = size;
                this.sortPath = sortPath;
            }
        }
    }
}
