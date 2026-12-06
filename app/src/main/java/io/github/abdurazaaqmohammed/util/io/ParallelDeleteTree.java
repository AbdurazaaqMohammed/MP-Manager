package io.github.abdurazaaqmohammed.util.io;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveTask;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Recursive directory deletion helper that performs at most one stat per entry
 * and optionally executes work-stealing parallel unlinks across subdirectories
 * and leaf batches to amortize high IPC latency (e.g. Android FUSE/MediaProvider).
 */
public final class ParallelDeleteTree {

    private static final int SMALL_FLAT_THRESHOLD = 8;
    private static final int LEAF_BATCH_SIZE = 32;

    /** Single-call metadata provider so file type and size need only one lstat. */
    public interface StatProvider {
        int TYPE_UNKNOWN = -1;
        int TYPE_FILE = 0;
        int TYPE_DIR = 1;
        int TYPE_LINK = 2;

        int stat(File file, long[] outSize);
    }

    /** Listener invoked as each entry is removed and at pause/cancel checkpoints. */
    public interface Callbacks {
        void onDeleted(File file, long size);

        default void checkpoint() {
        }
    }

    private ParallelDeleteTree() {
    }

    /**
     * Returns true when {@code dir} is a small flat directory whose entries can be
     * removed directly with fewer IPC round-trips than staging or thread dispatch.
     */
    public static boolean isSmallFlatDir(File dir, StatProvider stat) {
        if (dir == null || stat == null) return false;
        String[] names;
        try {
            names = dir.list();
        } catch (Exception ignored) {
            return false;
        }
        if (names == null || names.length > SMALL_FLAT_THRESHOLD) return false;
        long[] sizeOut = new long[1];
        for (String name : names) {
            File kid = new File(dir, name);
            int type = stat.stat(kid, sizeOut);
            if (type == StatProvider.TYPE_DIR || (type == StatProvider.TYPE_UNKNOWN && kid.isDirectory())) {
                return false;
            }
        }
        return true;
    }

    /** Deletes {@code root} recursively, sequentially or across a bounded work-stealing pool. */
    public static boolean delete(File root, StatProvider stat, Callbacks callbacks, boolean parallel) {
        if (root == null) return true;
        if (stat == null) {
            throw new IllegalArgumentException("stat provider required");
        }
        if (callbacks != null) callbacks.checkpoint();

        long[] sizeOut = new long[1];
        int type = stat.stat(root, sizeOut);
        if (type != StatProvider.TYPE_DIR) {
            long size = type == StatProvider.TYPE_FILE ? Math.max(0L, sizeOut[0]) : 0L;
            boolean gone = root.delete();
            if (gone && callbacks != null) callbacks.onDeleted(root, size);
            return gone || !root.exists();
        }

        if (!parallel || isSmallFlatDir(root, stat)) {
            return deleteSequential(root, stat, callbacks, sizeOut);
        }

        int workers = Math.min(8, Math.max(4, Runtime.getRuntime().availableProcessors()));
        ForkJoinPool pool = new ForkJoinPool(workers);
        Object callbackLock = new Object();
        AtomicReference<RuntimeException> cancelRef = new AtomicReference<>();
        try {
            Boolean ok = pool.invoke(new DeleteDirTask(root, stat, callbacks, callbackLock, cancelRef));
            RuntimeException cancel = cancelRef.get();
            if (cancel != null) throw cancel;
            return Boolean.TRUE.equals(ok) || !root.exists();
        } catch (RuntimeException ex) {
            RuntimeException cancel = cancelRef.get();
            if (cancel != null) throw cancel;
            throw ex;
        } finally {
            pool.shutdownNow();
        }
    }

    private static boolean deleteSequential(File node, StatProvider stat, Callbacks callbacks, long[] sizeOut) {
        if (callbacks != null) callbacks.checkpoint();
        int type = stat.stat(node, sizeOut);
        long size = type == StatProvider.TYPE_FILE ? Math.max(0L, sizeOut[0]) : 0L;
        if (type == StatProvider.TYPE_DIR) {
            File[] kids;
            try {
                kids = node.listFiles();
            } catch (Exception ignored) {
                kids = null;
            }
            if (kids == null) return false;
            for (File kid : kids) {
                if (!deleteSequential(kid, stat, callbacks, sizeOut)) return false;
            }
        }
        boolean gone = node.delete();
        if (gone && callbacks != null) callbacks.onDeleted(node, size);
        return gone || !node.exists();
    }

    private static void notifyDeleted(Callbacks callbacks, Object lock, File file, long size) {
        if (callbacks == null) return;
        synchronized (lock) {
            callbacks.onDeleted(file, size);
        }
    }

    private static boolean checkPointSafe(Callbacks callbacks, AtomicReference<RuntimeException> cancelRef) {
        if (cancelRef.get() != null) return false;
        if (callbacks == null) return true;
        try {
            callbacks.checkpoint();
            return true;
        } catch (RuntimeException ex) {
            cancelRef.compareAndSet(null, ex);
            return false;
        }
    }

    private static final class LeafEntry {
        final File file;
        final long size;

        LeafEntry(File file, long size) {
            this.file = file;
            this.size = size;
        }
    }

    private static final class DeleteDirTask extends RecursiveTask<Boolean> {
        private final File dir;
        private final StatProvider stat;
        private final Callbacks callbacks;
        private final Object callbackLock;
        private final AtomicReference<RuntimeException> cancelRef;

        DeleteDirTask(File dir, StatProvider stat, Callbacks callbacks, Object callbackLock,
                      AtomicReference<RuntimeException> cancelRef) {
            this.dir = dir;
            this.stat = stat;
            this.callbacks = callbacks;
            this.callbackLock = callbackLock;
            this.cancelRef = cancelRef;
        }

        @Override
        protected Boolean compute() {
            if (!checkPointSafe(callbacks, cancelRef)) return false;
            File[] kids;
            try {
                kids = dir.listFiles();
            } catch (Exception ignored) {
                kids = null;
            }
            if (kids == null) return !dir.exists();

            List<File> subDirs = new ArrayList<>();
            List<LeafEntry> leaves = new ArrayList<>();
            long[] sizeOut = new long[1];
            for (File kid : kids) {
                if (!checkPointSafe(callbacks, cancelRef)) return false;
                int type = stat.stat(kid, sizeOut);
                if (type == StatProvider.TYPE_DIR) {
                    subDirs.add(kid);
                } else {
                    long size = type == StatProvider.TYPE_FILE ? Math.max(0L, sizeOut[0]) : 0L;
                    leaves.add(new LeafEntry(kid, size));
                }
            }

            List<RecursiveTask<Boolean>> tasks = new ArrayList<>();
            for (File sub : subDirs) {
                tasks.add(new DeleteDirTask(sub, stat, callbacks, callbackLock, cancelRef));
            }
            for (int start = 0; start < leaves.size(); start += LEAF_BATCH_SIZE) {
                int end = Math.min(leaves.size(), start + LEAF_BATCH_SIZE);
                tasks.add(new DeleteLeafBatchTask(leaves, start, end, callbacks, callbackLock, cancelRef));
            }

            boolean childrenOk = true;
            if (!tasks.isEmpty()) {
                int last = tasks.size() - 1;
                for (int i = 0; i < last; i++) {
                    tasks.get(i).fork();
                }
                childrenOk = Boolean.TRUE.equals(tasks.get(last).invoke());
                for (int i = last - 1; i >= 0; i--) {
                    if (!Boolean.TRUE.equals(tasks.get(i).join())) {
                        childrenOk = false;
                    }
                }
            }

            if (cancelRef.get() != null) return false;
            if (!childrenOk) return false;
            if (!checkPointSafe(callbacks, cancelRef)) return false;
            boolean gone = dir.delete();
            if (gone) notifyDeleted(callbacks, callbackLock, dir, 0L);
            return gone || !dir.exists();
        }
    }

    private static final class DeleteLeafBatchTask extends RecursiveTask<Boolean> {
        private final List<LeafEntry> leaves;
        private final int start;
        private final int end;
        private final Callbacks callbacks;
        private final Object callbackLock;
        private final AtomicReference<RuntimeException> cancelRef;

        DeleteLeafBatchTask(List<LeafEntry> leaves, int start, int end, Callbacks callbacks,
                            Object callbackLock, AtomicReference<RuntimeException> cancelRef) {
            this.leaves = leaves;
            this.start = start;
            this.end = end;
            this.callbacks = callbacks;
            this.callbackLock = callbackLock;
            this.cancelRef = cancelRef;
        }

        @Override
        protected Boolean compute() {
            for (int i = start; i < end; i++) {
                if (!checkPointSafe(callbacks, cancelRef)) return false;
                LeafEntry entry = leaves.get(i);
                boolean gone = entry.file.delete();
                if (gone) notifyDeleted(callbacks, callbackLock, entry.file, entry.size);
                else if (entry.file.exists()) return false;
            }
            return true;
        }
    }
}
