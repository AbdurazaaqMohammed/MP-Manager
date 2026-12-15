/*
 *  Copyright (C) 2022 github.com/REAndroid
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.reandroid.apk;

import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Shared cancellation, monotonic progress scaling, and heap-budget coordinator
 * for multi-threaded DEX disassembly/assembly tasks in apkkit.
 */
public final class DexTaskContext {

    /**
     * Scoped progress and cancellation state inherited by worker threads
     * created within a DEX disassembly or assembly call.
     */
    public static final class Scope {
        final APKLogger logger;
        final int startPct;
        final int endPct;
        final AtomicBoolean aborted = new AtomicBoolean(false);
        final AtomicInteger lastPct;

        Scope(APKLogger logger, int startPct, int endPct) {
            this.logger = logger;
            this.startPct = startPct;
            this.endPct = Math.max(startPct, endPct);
            this.lastPct = new AtomicInteger(startPct);
        }
    }

    private static final InheritableThreadLocal<Scope> SCOPE = new InheritableThreadLocal<>();

    private DexTaskContext() {
    }

    /** Pushes a scaled progress scope for the current thread and its child workers. */
    public static Scope pushScope(APKLogger logger, int startPct, int endPct) {
        Scope prev = SCOPE.get();
        SCOPE.set(new Scope(logger, startPct, endPct));
        return prev;
    }

    /** Pushes a per-DEX slice inside {@code [rangeStart..rangeEnd]}. */
    public static Scope pushSliceScope(APKLogger logger, int index, int total,
                                       int rangeStart, int rangeEnd) {
        int safeTotal = Math.max(1, total);
        int span = Math.max(0, rangeEnd - rangeStart);
        int start = rangeStart + (index * span) / safeTotal;
        int end = rangeStart + ((index + 1) * span) / safeTotal;
        return pushScope(logger, start, Math.max(start + 1, end));
    }

    /** Restores a previously active progress scope. */
    public static void popScope(Scope prev) {
        if (prev != null) {
            SCOPE.set(prev);
        } else {
            SCOPE.remove();
        }
    }

    /** True when the current thread or active scope has been cancelled. */
    public static boolean isCancelled() {
        if (Thread.currentThread().isInterrupted()) {
            return true;
        }
        Scope s = SCOPE.get();
        if (s == null) {
            return false;
        }
        if (s.aborted.get()) {
            return true;
        }
        APKLogger logger = s.logger;
        return logger != null && logger.isCancelled();
    }

    /** Throws the logger's cancellation exception (or {@link CancellationException}) if cancelled. */
    public static void checkCancelled() {
        if (!isCancelled()) {
            return;
        }
        Scope s = SCOPE.get();
        if (s != null) {
            s.aborted.set(true);
            if (s.logger != null) {
                s.logger.checkCancelled();
            }
        }
        throw new CancellationException("Operation cancelled");
    }

    /** Reports strictly monotonic progress scaled into the active scope's range. */
    public static void reportProgress(int done, int total) {
        Scope s = SCOPE.get();
        if (s == null || s.logger == null || total <= 0) {
            return;
        }
        int clamped = Math.max(0, Math.min(done, total));
        int pct = s.startPct + ((clamped * (s.endPct - s.startPct)) / total);
        if (pct > s.endPct) {
            pct = s.endPct;
        }
        while (true) {
            int cur = s.lastPct.get();
            if (pct <= cur) {
                return;
            }
            if (s.lastPct.compareAndSet(cur, pct)) {
                break;
            }
        }
        try {
            s.logger.onProgress(pct, 100);
        } catch (Throwable t) {
            if (Thread.currentThread().isInterrupted() || s.logger.isCancelled()) {
                s.aborted.set(true);
            }
        }
    }

    private static void markAborted() {
        Scope s = SCOPE.get();
        if (s != null) {
            s.aborted.set(true);
        }
    }

    private static void abortPool(List<? extends Future<?>> tasks, ExecutorService executor) {
        markAborted();
        for (int i = 0, n = tasks.size(); i < n; i++) {
            tasks.get(i).cancel(true);
        }
        executor.shutdownNow();
        boolean wasInterrupted = Thread.interrupted();
        try {
            executor.awaitTermination(2L, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            wasInterrupted = true;
        } finally {
            if (wasInterrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Waits for all submitted {@code Boolean} worker futures while polling cancellation
     * every 100ms and scaling per-task completion into the active progress scope.
     */
    public static boolean awaitBooleanTasks(List<Future<Boolean>> tasks, ExecutorService executor) {
        boolean errorOccurred = false;
        int total = tasks.size();
        try {
            for (int i = 0; i < total; i++) {
                Future<Boolean> task = tasks.get(i);
                while (true) {
                    if (isCancelled()) {
                        abortPool(tasks, executor);
                        return false;
                    }
                    try {
                        Boolean result = task.get(100L, TimeUnit.MILLISECONDS);
                        if (result == null || !result) {
                            errorOccurred = true;
                        }
                        reportProgress(i + 1, total);
                        break;
                    } catch (TimeoutException te) {
                        if (isCancelled()) {
                            abortPool(tasks, executor);
                            return false;
                        }
                    } catch (InterruptedException ie) {
                        abortPool(tasks, executor);
                        Thread.currentThread().interrupt();
                        return false;
                    } catch (CancellationException ce) {
                        abortPool(tasks, executor);
                        return false;
                    } catch (ExecutionException ee) {
                        abortPool(tasks, executor);
                        throw new RuntimeException(ee);
                    }
                }
            }
        } finally {
            if (!executor.isShutdown()) {
                executor.shutdown();
            }
        }
        return !errorOccurred;
    }

    private static void interruptAndJoinBrief(Thread[] workers) {
        for (Thread w : workers) {
            if (w != null) {
                w.interrupt();
            }
        }
        boolean wasInterrupted = Thread.interrupted();
        long deadline = System.currentTimeMillis() + 2000L;
        try {
            for (Thread w : workers) {
                if (w == null) {
                    continue;
                }
                long rem = deadline - System.currentTimeMillis();
                if (rem <= 0L) {
                    break;
                }
                try {
                    w.join(rem);
                } catch (InterruptedException ignored) {
                    wasInterrupted = true;
                    break;
                }
            }
        } finally {
            if (wasInterrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Joins worker threads in 100ms slices, stopping them promptly on cancellation. */
    public static void awaitThreads(Thread[] workers, AtomicInteger failure) {
        for (Thread w : workers) {
            if (w == null) {
                continue;
            }
            while (w.isAlive()) {
                if (isCancelled()) {
                    markAborted();
                    if (failure != null) {
                        failure.compareAndSet(0, 1);
                    }
                    interruptAndJoinBrief(workers);
                    checkCancelled();
                    return;
                }
                try {
                    w.join(100L);
                } catch (InterruptedException ie) {
                    markAborted();
                    if (failure != null) {
                        failure.compareAndSet(0, 1);
                    }
                    interruptAndJoinBrief(workers);
                    Thread.currentThread().interrupt();
                    checkCancelled();
                    return;
                }
            }
        }
    }

    /** Joins parallel smali parser producers and consumer latch with cancellation support. */
    public static void awaitProducersAndLatch(Thread[] producers, Thread consumer,
                                              CountDownLatch done,
                                              AtomicReference<Throwable> failure) {
        for (Thread p : producers) {
            if (p == null) {
                continue;
            }
            while (p.isAlive()) {
                if (isCancelled()) {
                    abortParseThreads(producers, consumer, failure, false);
                    return;
                }
                try {
                    p.join(100L);
                } catch (InterruptedException ie) {
                    abortParseThreads(producers, consumer, failure, true);
                    return;
                }
            }
        }
        while (true) {
            if (isCancelled()) {
                abortParseThreads(producers, consumer, failure, false);
                return;
            }
            try {
                if (done.await(100L, TimeUnit.MILLISECONDS)) {
                    return;
                }
            } catch (InterruptedException ie) {
                abortParseThreads(producers, consumer, failure, true);
                return;
            }
        }
    }

    private static void abortParseThreads(Thread[] producers, Thread consumer,
                                          AtomicReference<Throwable> failure,
                                          boolean restoreInterrupt) {
        markAborted();
        if (failure != null) {
            failure.compareAndSet(null, new CancellationException("Operation cancelled"));
        }
        if (consumer != null) {
            consumer.interrupt();
        }
        interruptAndJoinBrief(producers);
        if (consumer != null && consumer.isAlive()) {
            boolean wasInt = Thread.interrupted();
            try {
                consumer.join(500L);
            } catch (InterruptedException ignored) {
                wasInt = true;
            } finally {
                if (wasInt) {
                    Thread.currentThread().interrupt();
                }
            }
        }
        if (restoreInterrupt) {
            Thread.currentThread().interrupt();
        }
        checkCancelled();
    }

    /** Joins {@code DexWriter} threads in 100ms slices and records cancellation failure. */
    public static void awaitThreadsAndRecord(Thread[] threads,
                                             AtomicReference<Throwable> failure) {
        for (Thread t : threads) {
            if (t == null) {
                continue;
            }
            while (t.isAlive()) {
                if (isCancelled()) {
                    markAborted();
                    if (failure != null) {
                        failure.compareAndSet(null, new CancellationException("Operation cancelled"));
                    }
                    interruptAndJoinBrief(threads);
                    return;
                }
                try {
                    t.join(100L);
                } catch (InterruptedException ie) {
                    markAborted();
                    if (failure != null) {
                        failure.compareAndSet(null, new CancellationException("Operation cancelled"));
                    }
                    interruptAndJoinBrief(threads);
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    /**
     * Conservative pre-flight check estimating whether internal AST loading of
     * {@code dexBytes} fits safely inside the remaining JVM heap headroom.
     */
    public static boolean fitsInternalDexBudget(long dexBytes) {
        if (dexBytes <= 0L) {
            return true;
        }
        Runtime rt = Runtime.getRuntime();
        long maxMem = rt.maxMemory();
        long usedMem = rt.totalMemory() - rt.freeMemory();
        long headroom = Math.max(0L, maxMem - usedMem);
        long safeBudget = (headroom * 55L) / 100L;
        return (dexBytes * 28L) <= safeBudget;
    }
}
