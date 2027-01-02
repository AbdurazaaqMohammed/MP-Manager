package io.github.abdu.ui.editor.dex.utils;

import io.github.abdu.domain.editor.dex.ClassNameRules;
import android.annotation.SuppressLint;
import com.android.tools.smali.dexlib2.Opcodes;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.misc.AppExecutors;
import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.Map.Entry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

// ClassTree dex autosave and commit operations. Bodies move verbatim from ClassTree.
public final class ClassTreeAutoSaveOps {

    public static void saveAllDexFiles(ClassTree host, io.github.abdu.domain.editor.dex.DexSaveProgress dexSaveProgress) throws Exception {
        if (host.dexClassMap == null || host.dexClassMap.isEmpty()) return;
        // Ask any running background pass to yield after the dex it is currently writing, then
        // take the coordinator so only one pass is ever saving at a time.
        host.foregroundWaiting = true;
        try {
            dexSaveProgress.onMessage("Finishing background save...");
            synchronized (host.saveCoordinator) {
                if (host.closed) throw new ClassTree.SaveCancelledException();
                saveAllDexFilesLocked(host, dexSaveProgress, false);
            }
        } finally {
            host.foregroundWaiting = false;
        }
    }

    public static void runAutoSavePass(ClassTree host) {
        if (host.closed || !host.autoSaveEnabled || host.foregroundWaiting) return;
        try {
            synchronized (host.saveCoordinator) {
                if (host.closed || !host.autoSaveEnabled || host.foregroundWaiting) return;
                saveAllDexFilesLocked(host, host.SILENT_PROGRESS, true);
            }
        } catch (Throwable t) {
            // A failed background pass costs nothing: the foreground save recompiles the dex.
            t.printStackTrace();
        }
    }

    public static AtomicLong dexGen(ClassTree host, String fileName) {
        return host.dexGenerations.computeIfAbsent(fileName, k -> new AtomicLong());
    }

    public static void bumpDexForType(ClassTree host, String type) {
        String fileName = host.typeToDexMap.get(ClassNameRules.defaultInstance.typeNameToDescriptor(type));
        if (fileName != null) {
            dexGen(host, fileName).incrementAndGet();
            scheduleAutoSave(host);
        }
    }

    public static void setAutoSaveEnabled(ClassTree host, boolean enabled) {
        host.autoSaveEnabled = enabled;
        if (enabled) scheduleAutoSave(host, 0L);
    }

    public static boolean isAutoSaveEnabled(ClassTree host) {
        return host.autoSaveEnabled;
    }

    public static void scheduleAutoSave(ClassTree host) {
        scheduleAutoSave(host, host.AUTO_SAVE_DEBOUNCE_MS);
    }

    public static void scheduleAutoSave(ClassTree host, long delayMs) {
        if (host.closed || !host.autoSaveEnabled) return;
        if (host.autoSaveScheduled.getAndSet(true)) return;
        try {
            host.autoSaveExecutor.schedule(() -> {
                host.autoSaveScheduled.set(false);
                runAutoSavePass(host);
            }, delayMs, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ignored) {
            host.autoSaveScheduled.set(false);
        }
    }

    public static File autoSaveDir(ClassTree host) {
        File dir = new File(host.workDir, "autosave");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static void saveAllDexFilesLocked(ClassTree host, io.github.abdu.domain.editor.dex.DexSaveProgress dexSaveProgress, boolean background) throws Exception {
        final long saveStart = System.nanoTime();
        long compileNanos = 0L;
        long writeFileNanos = 0L;

        int total = host.dexClassMap.size();

        int targetDexVersion = host.dexVersion;
        if (host.compilationOptions.dexVersion.rewritesVersion()) {
            targetDexVersion = host.compilationOptions.dexVersion.dexVersion();
        }
        final int finalTargetDexVersion = targetDexVersion;

        final Opcodes opcodes = Opcodes.forDexVersion(targetDexVersion);

        boolean forceCompileAll = host.compilationOptions.removeAllDebug || host.compilationOptions.removeDebugSource ||
                                 host.compilationOptions.removeDebugLine || host.compilationOptions.removeDebugParam ||
                                 host.compilationOptions.removeDebugPrologue || host.compilationOptions.removeDebugLocal ||
                                 host.compilationOptions.dexVersion.rewritesVersion();

        int numThreads = Math.max(2, Runtime.getRuntime().availableProcessors());
        ExecutorService executor = AppExecutors.fixedWorkerPool(numThreads);

        try {
            int current = 1;
            for (Entry<String, List<String>> entry : host.dexClassMap.entrySet()) {
            String fileName = entry.getKey();

            // A background pass yields as soon as the user asks for the real save.
            if (host.closed || (background && host.foregroundWaiting)) break;

            long gen = dexGen(host, fileName).get();
            // persistedGenerations tracks what is in the REAL dex file; an autosave file is
            // only a candidate the foreground save applies - it never counts as persisted.
            long realGen = host.persistedGenerations.getOrDefault(fileName, 0L);

            if (background) {
                ClassTree.AutosavedDex savedSoFar = host.autosavedDexes.get(fileName);
                long savedGen = savedSoFar != null ? savedSoFar.generation : 0L;
                if (gen <= savedGen || gen <= realGen) {
                    // Already compiled to an autosave, or already in the real file.
                    current++;
                    continue;
                }
            } else {
                if (gen <= realGen) {
                    current++;
                    continue;
                }
                dexSaveProgress.onTitle(fileName + " (" + current + "/" + total + ")");

                // Fast path: this exact state was already compiled in the background - apply
                // it with a file copy instead of recompiling for seconds.
                ClassTree.AutosavedDex saved = host.autosavedDexes.get(fileName);
                if (saved != null && saved.generation == dexGen(host, fileName).get()) {
                    boolean applied = false;
                    try {
                        applyAutosavedDex(host, fileName, saved, dexSaveProgress);
                        applied = true;
                    } catch (ClassTree.SaveCancelledException cancel) {
                        throw cancel;
                    } catch (Exception applyFailed) {
                        // The autosave file is dispensable; fall through to a real compile.
                        applyFailed.printStackTrace();
                        host.autosavedDexes.remove(fileName);
                    }
                    if (applied && dexGen(host, fileName).get() != saved.generation) {
                        // An edit landing mid-apply invalidates the applied bytes: recompile.
                        ClassTreeDexCompileOps.compileAndWriteDex(host, fileName, entry.getValue(), dexSaveProgress, false,
                                dexGen(host, fileName).get(), executor, numThreads, opcodes,
                                finalTargetDexVersion, forceCompileAll);
                    } else if (!applied) {
                        ClassTreeDexCompileOps.compileAndWriteDex(host, fileName, entry.getValue(), dexSaveProgress, false,
                                dexGen(host, fileName).get(), executor, numThreads, opcodes,
                                finalTargetDexVersion, forceCompileAll);
                    }
                    current++;
                    continue;
                }
            }

            ClassTreeDexCompileOps.compileAndWriteDex(host, fileName, entry.getValue(), dexSaveProgress, background,
                    gen, executor, numThreads, opcodes, finalTargetDexVersion, forceCompileAll);
            if (!background && dexGen(host, fileName).get() != gen) {
                // An edit landed on this dex while it was being compiled: redo it once so the
                // bytes on disk are guaranteed to include everything the user changed.
                ClassTreeDexCompileOps.compileAndWriteDex(host, fileName, entry.getValue(), dexSaveProgress, false,
                        dexGen(host, fileName).get(), executor, numThreads, opcodes,
                        finalTargetDexVersion, forceCompileAll);
            }
            current++;
            }
        } finally {
            executor.shutdownNow();
        }

        if (!background) {
            // The dexes on disk now already contain every pending edit and deletion, so stop
            // reporting those dex files as "touched". Without this, every subsequent save would
            // recompile each dex all over again even when nothing changed since the last save.
            host.editedClassMap.clear();

            host.saveStateListener.accept(false, true);
        }

        dexSaveProgress.onFinished((System.nanoTime() - saveStart) / 1_000_000L,
                compileNanos / 1_000_000L, writeFileNanos / 1_000_000L);
    }

    public static void applyAutosavedDex(ClassTree host, String fileName, ClassTree.AutosavedDex saved, io.github.abdu.domain.editor.dex.DexSaveProgress dexSaveProgress) throws Exception {
        dexSaveProgress.onMessage("Applying saved " + fileName + "...");
        byte[] bytes = ClassTreeTreeBuildOps.read(host, saved.file.getAbsolutePath());
        commitDexBytes(host, fileName, bytes, bytes.length);
        host.persistedGenerations.put(fileName, saved.generation);
        host.autosavedDexes.remove(fileName);
        try {
            saved.file.delete();
        } catch (Exception ignored) {
        }
    }

    public static void commitDexBytes(ClassTree host, String fileName, byte[] buf, int size) throws Exception {
        boolean committed = false;
        File backupOfThisDex = null;
        File outFile = null;
        try {
            String outputDir = host.paths != null && !host.paths.isEmpty() && host.paths.get(0) != null
                    ? new File(host.paths.get(0)).getParent()
                    : "/sdcard";
            outFile = new File(outputDir, fileName);
            File bakFile = new File(outFile.getAbsolutePath() + ".bak");
            backupOfThisDex = bakFile.exists() ? null : bakFile;

            if (outFile.exists() && !bakFile.exists()) {
                // Instant backup: rename the inode instead of byte-copying the whole
                // file and then deleting the original. Same end state (previous bytes
                // at .bak, new bytes at outFile) for ~free in the same directory.
                // Falls back to the old copy+delete when rename is unsupported.
                if (bakFile.exists()) bakFile.delete();
                if (!outFile.renameTo(bakFile)) {
                    long mtime = outFile.lastModified();
                    FileUtils.copyFile(outFile, bakFile);
                    if (mtime > 0) bakFile.setLastModified(mtime);
                    outFile.delete();
                }
            }

            try (FileOutputStream out = new FileOutputStream(outFile)) {
                out.write(buf, 0, size);
                out.flush();
            }
            // Nothing may throw after this point: the dex on disk is now the new one.
            committed = true;
        } catch (final Throwable e) {
            e.printStackTrace();
            if (e instanceof Exception) throw (Exception) e;
            throw new Exception(e);
        } finally {
            if (!committed && backupOfThisDex != null && backupOfThisDex.exists() && outFile != null) {
                // The old bytes were renamed aside before writing, so a failure here would
                // otherwise leave a truncated or missing dex. Put the backup back.
                try {
                    if (outFile.exists() && !outFile.delete()) outFile.deleteOnExit();
                    if (!backupOfThisDex.renameTo(outFile)) {
                        FileUtils.copyFile(backupOfThisDex, outFile);
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }

}
