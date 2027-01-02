// LogInjector class patching on a bounded worker pool. Bodies move verbatim from LogInjector.
package io.github.abdu.domain.loginjection;

import com.android.tools.smali.dexlib2.iface.ClassDef;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;
public final class LogPatchPoolOps {

    /**
     * Patches candidate classes on a bounded pool. Each task owns one class;
     * the pool joins before this method returns, so callers can intern the
     * results into a DexPool safely.
     */
    static List<LogInjector.ClassPatch> patchCandidates(List<ClassDef> candidates, LogInjector.Options opts,
                                                    TransferControl control, int maxThreads) throws Exception {
        List<LogInjector.ClassPatch> results = new ArrayList<>(candidates.size());
        int total = candidates.size();
        if (total == 0) return results;
        int threads = total <= 1 ? 1
                : Math.min(Math.max(1, maxThreads),
                        Math.min(Math.max(1, Runtime.getRuntime().availableProcessors()), total));
        List<Callable<LogInjector.ClassPatch>> tasks = new ArrayList<>(total);
        for (ClassDef classDef : candidates) {
            tasks.add(() -> {
                LogSupportOps.checkCancelled(control);
                try {
                    return LogClassPatchOps.patchClassDef(classDef, opts);
                } catch (RuntimeException e) {
                    throw new IOException("While patching " + classDef.getType()
                            + ": " + e, e);
                }
            });
        }
        if (threads <= 1) {
            for (Callable<LogInjector.ClassPatch> task : tasks) {
                try {
                    results.add(task.call());
                } catch (IOException | RuntimeException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IOException("Failed to patch classes", e);
                }
            }
            return results;
        }
        // Chunked onto the shared io pool: callers may already run on a
        // cpu() worker, and a bounded shared pool could deadlock there.
        List<Future<List<LogInjector.ClassPatch>>> futures = new ArrayList<>(threads);
        int chunkSize = (total + threads - 1) / threads;
        for (int start = 0; start < total; start += chunkSize) {
            final int from = start;
            final int to = Math.min(total, start + chunkSize);
            futures.add(AppExecutors.io().submit(() -> {
                List<LogInjector.ClassPatch> part = new ArrayList<>(to - from);
                for (int i = from; i < to; i++) part.add(tasks.get(i).call());
                return part;
            }));
        }
        try {
            for (Future<List<LogInjector.ClassPatch>> future : futures) {
                try {
                    results.addAll(future.get());
                } catch (ExecutionException e) {
                    cancelAll(futures);
                    Throwable cause = e.getCause();
                    if (cause instanceof Error) throw (Error) cause;
                    if (cause instanceof Exception) throw (Exception) cause;
                    throw e;
                } catch (CancellationException e) {
                    cancelAll(futures);
                    if (control != null) throw new TransferCancelledException();
                    throw new IOException("Patching classes was cancelled", e);
                } catch (InterruptedException e) {
                    cancelAll(futures);
                    Thread.currentThread().interrupt();
                    if (control != null) throw new TransferCancelledException();
                    throw new IOException("Interrupted while patching classes", e);
                }
            }
        } finally {
            cancelAll(futures);
            awaitFutures(futures);
        }
        return results;
    }

    static void cancelAll(List<? extends Future<?>> futures) {
        for (Future<?> future : futures) future.cancel(true);
    }

    static void awaitFutures(List<? extends Future<?>> futures) {
        boolean interrupted = false;
        for (Future<?> future : futures) {
            while (true) {
                try {
                    future.get();
                    break;
                } catch (InterruptedException e) {
                    interrupted = true;
                } catch (ExecutionException | CancellationException ignored) {
                    break;
                }
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

}
