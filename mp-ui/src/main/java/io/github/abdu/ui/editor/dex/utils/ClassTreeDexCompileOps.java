package io.github.abdu.ui.editor.dex.utils;

import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.writer.builder.DexBuilder;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.smali2.Smali;
import com.google.gson.GsonBuilder;
import io.github.abdu.domain.editor.dex.SharedSmaliUtils;
import io.github.abdu.ui.editor.dex.smali.SmaliHelper;
import io.github.abdu.util.misc.AppExecutors;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

// ClassTree dex compile, image snapshot, and write-target bodies. Bodies move verbatim from ClassTree.
public final class ClassTreeDexCompileOps {

    /**
     * Assembles and interns one dex and serializes it into memory. Shared by the
     * legacy write path and {@link #compileDexImage}; never touches the file system
     * or the live class state.
     */
    public static ClassTree.DexCompilation compileDexToBytes(ClassTree host, String fileName, List<String> classNames,
                                             io.github.abdu.domain.editor.dex.DexSaveProgress dexSaveProgress,
                                             ExecutorService executor, int numThreads,
                                             Opcodes opcodes, int finalTargetDexVersion,
                                             boolean forceCompileAll) throws Exception {
        int classCount = classNames.size();
        AtomicInteger processed = new AtomicInteger(0);
        final Exception[] threadException = {null};

        DexBuilder dexBuilder = new DexBuilder(opcodes);
        dexBuilder.setIgnoreMethodAndFieldError(true);

        final Map<String, ClassDef> assembledDefs = new ConcurrentHashMap<>();
        HashSet<String> deleted = host.deletedClassJson.get(fileName);
        final HashSet<String> deletedSet = deleted;

        // Chunk the work instead of submitting one Future per class.
        // A 30k-class dex used to allocate 30k FutureTask objects plus 30k queue entries and
        // 30k ThreadPoolExecutor queue offers, all to do ~30k tiny intern() calls. Handing each
        // worker a contiguous slice collapses that to a handful of tasks while keeping every
        // worker busy and the per-class work identical.
        final int chunkSize = Math.max(64, (classCount + (numThreads * 8) - 1) / (numThreads * 8));
        List<Future<?>> futures = new ArrayList<>((classCount + chunkSize - 1) / chunkSize);
        for (int start = 0; start < classCount; start += chunkSize) {
            final int from = start;
            final int to = Math.min(start + chunkSize, classCount);
            futures.add(executor.submit(() -> {
                // Type-tagged compile failures: the save-error dialog in
                // DexEditorActivity consumes COMPILE_ERROR:<internal-type>:<message>
                // to offer jump-to-faulty-class (with [line,column] parsed from
                // the message), so failures are wrapped with the current type.
                String currentType = null;
                try {
                    for (int idx = from; idx < to; idx++) {
                        if (threadException[0] != null) return null;
                        final String rawType = classNames.get(idx);
                        final String type = rawType.substring(1, rawType.length() - 1);
                        currentType = type;

                        if (deletedSet != null && deletedSet.contains(type)) {
                            int p = processed.incrementAndGet();
                            if (p % 100 == 0 || p == classCount) {
                                dexSaveProgress.onProgress(p, classCount);
                            }
                            continue;
                        }

                        final ClassDef defToIntern;
                        String pending = host.pendingSmaliMap.get(type);
                        if (pending != null) {
                            if (processed.get() % 50 == 0) {
                                dexSaveProgress.onMessage("Assembling " + type + "...");
                            }
                            defToIntern = Smali.assemble(pending, SharedSmaliUtils.ASSEMBLE_OPTIONS, finalTargetDexVersion);
                            assembledDefs.put(type, defToIntern);
                        } else {
                            defToIntern = host.classMap.get(type);
                        }

                        if (defToIntern == null) {
                            int p = processed.incrementAndGet();
                            if (p % 100 == 0 || p == classCount) {
                                dexSaveProgress.onProgress(p, classCount);
                            }
                            continue;
                        }

                        ClassDef strippedDef = defToIntern;
                        if (forceCompileAll) {
                            strippedDef = new DebugInfoStripper(defToIntern, host.compilationOptions);
                        }

                        dexBuilder.internClassDef(strippedDef);

                        int p = processed.incrementAndGet();
                        if (p % 200 == 0 || p == classCount) {
                            dexSaveProgress.onMessage("Compiling...");
                        }
                        if (p % 100 == 0 || p == classCount) {
                            dexSaveProgress.onProgress(p, classCount);
                        }
                    }
                } catch (final Throwable t) {
                    synchronized (threadException) {
                        if (threadException[0] == null) {
                            // Preserve cancel identity through the worker boundary: a
                            // user-stop must reach the caller as SaveCancelledException,
                            // never as a typed COMPILE_ERROR build failure.
                            if (t instanceof ClassTree.SaveCancelledException) {
                                threadException[0] = (ClassTree.SaveCancelledException) t;
                            } else {
                                threadException[0] = currentType != null
                                        ? new Exception("COMPILE_ERROR:" + currentType + ":" + t.getMessage())
                                        : ClassTreeSaveOps.asException(t);
                            }
                        }
                    }
                }
                return null;
            }));
        }

        for (Future<?> f : futures) {
            try {
                f.get();
            } catch (InterruptedException e) {
                // A cancelled save is not a compile failure; record it as such
                // so the caller can report it without an error dialog.
                Thread.currentThread().interrupt();
                synchronized (threadException) {
                    if (threadException[0] == null) threadException[0] = new ClassTree.SaveCancelledException();
                }
                break;
            } catch (Exception e) {
                Throwable cause = e;
                if (e instanceof ExecutionException && e.getCause() != null) {
                    cause = e.getCause();
                }
                synchronized (threadException) {
                    if (threadException[0] == null) threadException[0] = ClassTreeSaveOps.asException(cause);
                }
                break;
            }
            if (threadException[0] != null) break;
        }
        if (threadException[0] != null) {
            throw threadException[0];
        }

        dexSaveProgress.onMessage("Writing file...");

        // Size the scratch buffer from the original dex when we know it, and otherwise
        // from a per-class estimate. MemoryDataStore grows by copying in fixed steps, so
        // starting too small means repeatedly copying the whole buffer. The 512 B/class
        // guess badly under-shoots for any dex with real code.
        DexBackedDexFile original = host.dexFileByName.get(fileName);
        int estimate = original != null && original.getFileSize() > 0
                ? (int) Math.min(Integer.MAX_VALUE - 64L, (long) original.getFileSize() * 12L / 10L + (1 << 20))
                : classCount * 1024;
        MemoryDataStore memoryDataStore = new MemoryDataStore(Math.max(1 << 16, estimate));
        byte[] buf;
        int size;
        try {
            // Write the live buffer slice directly. Anything that copies it
            // first (a byte[] clone, a buffered stream, a channel transfer)
            // only pays for a second full-dex memory pass before the bytes
            // even reach the disk.
            dexBuilder.writeTo(memoryDataStore);
            buf = memoryDataStore.getBuffer();
            size = memoryDataStore.getSize();
        } catch (OutOfMemoryError tooBig) {
            // The preallocated buffer is one contiguous array sized from the
            // original dex, which a low-RAM device cannot always hold. Drop
            // it before retrying so the collector can actually reclaim it,
            // then let the store grow in fixed steps instead of failing the
            // whole save.
            memoryDataStore = null;
            System.gc();
            memoryDataStore = new MemoryDataStore(1 << 16);
            dexBuilder.writeTo(memoryDataStore);
            buf = memoryDataStore.getBuffer();
            size = memoryDataStore.getSize();
        }

        return new ClassTree.DexCompilation(assembledDefs, buf, size);
    }

    /**
     * Compiles one dex and writes it - to the real file (foreground) or to a session autosave
     * file (background). The compile body is unchanged from the original saveAllDexFiles loop;
     * only the write target and the post-processing guard are new.
     *
     * @param genSnapshot the dex's generation when this pass decided to save it
     */
    public static void compileAndWriteDex(ClassTree host, String fileName, List<String> classNames,
                                    io.github.abdu.domain.editor.dex.DexSaveProgress dexSaveProgress, boolean background,
                                    long genSnapshot, ExecutorService executor, int numThreads,
                                    Opcodes opcodes, int finalTargetDexVersion,
                                    boolean forceCompileAll) throws Exception {
        ClassTree.DexCompilation compiled = compileDexToBytes(host, fileName, classNames, dexSaveProgress,
                executor, numThreads, opcodes, finalTargetDexVersion, forceCompileAll);

        // Post the assembled definitions back into the live state. A background pass must not
        // post if the dex changed while it was compiling - that would overwrite a newer in-memory
        // edit with the older bytes it compiled from. The generation check under editLock makes
        // "still current" and "post" atomic with respect to new edits. A foreground pass posts
        // unconditionally, exactly as it always did.
        if (!background || ClassTreeAutoSaveOps.dexGen(host, fileName).get() == genSnapshot) {
            synchronized (host.editLock) {
                if (background && ClassTreeAutoSaveOps.dexGen(host, fileName).get() != genSnapshot) {
                    // Lost the race between the check and the lock: leave the state alone.
                } else if (!compiled.assembledDefs.isEmpty()) {
                    host.classMap.putAll(compiled.assembledDefs);
                    for (Map.Entry<String, ClassDef> e : compiled.assembledDefs.entrySet()) {
                        String typeKey = e.getKey();
                        String rawType = "L" + typeKey + ";";
                        Integer index = host.classDefIndex.get(rawType);
                        if (index != null) {
                            host.classDefList.set(index, e.getValue());
                        }
                        String pending = host.pendingSmaliMap.remove(typeKey);
                        if (pending != null) {
                            host.pureSmaliCache.put(typeKey, SmaliHelper.stripSmaliHeader(pending));
                        }
                    }
                }
            }
        }

        if (background) {
            File target = new File(ClassTreeAutoSaveOps.autoSaveDir(host), fileName);
            try (FileOutputStream out = new FileOutputStream(target)) {
                out.write(compiled.buffer, 0, compiled.size);
                out.flush();
            }
            if (ClassTreeAutoSaveOps.dexGen(host, fileName).get() == genSnapshot) {
                host.autosavedDexes.put(fileName, new ClassTree.AutosavedDex(genSnapshot, target));
            } else {
                // Compiled from a state the user has already moved past: keep it out of the way.
                target.delete();
            }
            return;
        }

        ClassTreeAutoSaveOps.commitDexBytes(host, fileName, compiled.buffer, compiled.size);
        host.persistedGenerations.put(fileName, ClassTreeAutoSaveOps.dexGen(host, fileName).get());
        host.autosavedDexes.remove(fileName);
    }

    /** Current compile generation of one dex. Capture this to build a DexImageSnapshot. */
    public static long dexGeneration(ClassTree host, String fileName) {
        AtomicLong generation = host.dexGenerations.get(fileName);
        return generation == null ? 0L : generation.get();
    }

    /**
     * Compiles one dex into memory for a snapshot commit. The returned bytes are
     * exactly the state identified by {@code generationSnapshot}. When the live
     * generation has moved on, this throws instead of returning bytes that belong
     * to a different generation than the snapshot claims. It does not post
     * assembled state back into the live model and does not write any file.
     */
    public static byte[] compileDexImage(ClassTree host, String fileName, long generationSnapshot) throws Exception {
        return compileDexImage(host, fileName, generationSnapshot, host.SILENT_PROGRESS);
    }

    /**
     * Compiles one dex into memory for a snapshot commit, reporting compile
     * progress through {@code progress}. The returned bytes are exactly the
     * state identified by {@code generationSnapshot}. When the live generation
     * has moved on, this throws instead of returning bytes that belong to a
     * different generation than the snapshot claims. A cancelled save
     * (a user-stop raised from {@code progress}) surfaces as a
     * {@link CancellationException}, not a compile failure. It does not post
     * assembled state back into the live model and does not write any file.
     */
    public static byte[] compileDexImage(ClassTree host, String fileName, long generationSnapshot,
                                  io.github.abdu.domain.editor.dex.DexSaveProgress progress) throws Exception {
        // One save pass (background or image compile) at a time, and a running
        // background pass yields, exactly like the foreground save does.
        host.foregroundWaiting = true;
        try {
            synchronized (host.saveCoordinator) {
                if (host.closed) throw new ClassTree.SaveCancelledException();
                return compileDexImageLocked(host, fileName, generationSnapshot, progress);
            }
        } catch (ClassTree.SaveCancelledException cancelled) {
            throw new CancellationException(cancelled.getMessage());
        } finally {
            host.foregroundWaiting = false;
        }
    }

    /** Image-compile body run under {@code saveCoordinator}. */
    public static byte[] compileDexImageLocked(ClassTree host, String fileName, long generationSnapshot,
                                         io.github.abdu.domain.editor.dex.DexSaveProgress progress) throws Exception {
        List<String> classNames = host.dexClassMap.get(fileName);
        if (classNames == null) {
            throw new IllegalArgumentException("Unknown dex file: " + fileName);
        }
        int targetDexVersion = host.dexVersion;
        if (host.compilationOptions.dexVersion.rewritesVersion()) {
            targetDexVersion = host.compilationOptions.dexVersion.dexVersion();
        }
        final Opcodes opcodes = Opcodes.forDexVersion(targetDexVersion);
        boolean forceCompileAll = host.compilationOptions.removeAllDebug || host.compilationOptions.removeDebugSource ||
                                 host.compilationOptions.removeDebugLine || host.compilationOptions.removeDebugParam ||
                                 host.compilationOptions.removeDebugPrologue || host.compilationOptions.removeDebugLocal ||
                                 host.compilationOptions.dexVersion.rewritesVersion();
        int numThreads = Math.max(2, Runtime.getRuntime().availableProcessors());
        ExecutorService executor = AppExecutors.fixedWorkerPool(numThreads);
        try {
            ClassTree.DexCompilation compiled = compileDexToBytes(host, fileName, classNames, progress,
                    executor, numThreads, opcodes, targetDexVersion, forceCompileAll);
            long live = ClassTreeAutoSaveOps.dexGen(host, fileName).get();
            if (live != generationSnapshot) {
                throw new Exception("Dex generation changed for " + fileName
                        + ": snapshot=" + generationSnapshot + " live=" + live);
            }
            return Arrays.copyOf(compiled.buffer, compiled.size);
        } finally {
            executor.shutdownNow();
        }
    }

    /** Deleted-classes sidecar content, exactly as {@link #saveDeletedClasses()} writes it. */
    public static String deletedClassesJson(ClassTree host) {
        Map<String, List<String>> toSave = new HashMap<>();
        for (Entry<String, HashSet<String>> entry : host.deletedClassJson.entrySet()) {
            toSave.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return new GsonBuilder().create().toJson(toSave);
    }
}
