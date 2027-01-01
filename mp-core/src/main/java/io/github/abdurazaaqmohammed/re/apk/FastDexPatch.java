package io.github.abdurazaaqmohammed.re.apk;

import android.content.Context;

import com.android.tools.smali.baksmali.Adaptors.ClassDefinition;
import com.android.tools.smali.baksmali.BaksmaliOptions;
import com.android.tools.smali.baksmali.formatter.BaksmaliWriter;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.VersionMap;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.android.tools.smali.smali.Smali;
import com.android.tools.smali.smali.SmaliOptions;
import com.reandroid.apk.APKLogger;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.domain.re.FastDexPatchTexts;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Fast dex patching in the style of DexPatcher: work on the binary dex model,
 * disassemble only the classes being changed, assemble only the changed/new
 * smali files, and merge everything back with DexPool.
 */
public final class FastDexPatch {

    private FastDexPatch() {
    }

    /** Patch log texts; the composition root binds them via {@link #setTexts}. */
    private static volatile Supplier<FastDexPatchTexts> texts =
            () -> { throw new IllegalStateException("FastDexPatchTexts not bound"); };

    /** Binds the patch log texts at the composition root. */
    public static void setTexts(Supplier<FastDexPatchTexts> supplier) { texts = supplier; }

    /** Upper bound for the disassembly pool and for Smali assembly jobs. */
    private static final int MAX_PARALLEL_WORKERS = 8;

    /** Receives per-class disassembly completion counts. */
    public interface ProgressCallback {
        /** Reports one completed class. Calls can come from pool threads. */
        void onProgress(int done, int total);
    }

    public static BaksmaliOptions defaultBaksmaliOptions() {
        BaksmaliOptions options = new BaksmaliOptions();
        options.parameterRegisters = true;
        options.localsDirective = true;
        return options;
    }

    public static byte[] readDexBytes(File apk, String entry) throws IOException {
        try (ZipFile zin = new ZipFile(apk)) {
            FileHeader header = zin.getFileHeader(entry);
            if (header == null) throw new IOException("Missing " + entry + " in " + apk.getName());
            try (InputStream is = zin.getInputStream(header);
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = is.read(buf)) != -1) bos.write(buf, 0, n);
                return bos.toByteArray();
            }
        }
    }

    public static Map<String, File> disassembleClasses(DexBackedDexFile dex, Set<String> descriptors,
                                                       File outDir, BaksmaliOptions options,
                                                       APKLogger logger) throws IOException {
        return disassembleClasses(null, dex, descriptors, outDir, options, logger);
    }

    public static Map<String, File> disassembleClasses(Context context, DexBackedDexFile dex, Set<String> descriptors,
                                                       File outDir, BaksmaliOptions options,
                                                       APKLogger logger) throws IOException {
        return disassembleClasses(context, dex, descriptors, outDir, options, logger, null);
    }

    /**
     * Disassembles the selected classes on a bounded worker pool.
     *
     * <p>Each task owns one Baksmali options copy and one writer. The pool joins before this method returns. Callers can then read all output files safely.</p>
     */
    public static Map<String, File> disassembleClasses(Context context, DexBackedDexFile dex, Set<String> descriptors,
                                                       File outDir, BaksmaliOptions options,
                                                       APKLogger logger, ProgressCallback progress) throws IOException {
        List<ClassDef> selected = new ArrayList<>();
        for (ClassDef classDef : dex.getClasses()) {
            if (descriptors.contains(classDef.getType())) selected.add(classDef);
        }
        List<File> outputs = new ArrayList<>(selected.size());
        for (ClassDef classDef : selected) {
            String relPath = classDef.getType().substring(1, classDef.getType().length() - 1) + ".smali";
            File out = new File(outDir, relPath);
            outputs.add(out);
            File parent = out.getParentFile();
            if (parent != null) parent.mkdirs();
        }
        int total = selected.size();
        if (total == 0) return new LinkedHashMap<>();

        int threads = Math.min(MAX_PARALLEL_WORKERS,
                Math.min(Math.max(1, Runtime.getRuntime().availableProcessors()), total));
        Object logLock = new Object();
        AtomicInteger done = new AtomicInteger();
        List<Callable<Void>> tasks = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            final ClassDef classDef = selected.get(i);
            final File out = outputs.get(i);
            tasks.add(() -> {
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException("Disassembly interrupted");
                }
                disassembleOne(context, classDef, out, options, logger, logLock);
                int completed = done.incrementAndGet();
                if (progress != null) progress.onProgress(completed, total);
                return null;
            });
        }

        Throwable failure = null;
        if (threads <= 1) {
            for (Callable<Void> task : tasks) {
                try {
                    task.call();
                } catch (Throwable t) {
                    failure = t;
                    break;
                }
            }
        } else {
            List<Future<?>> futures = new ArrayList<>(threads);
            int chunkSize = (total + threads - 1) / threads;
            for (int start = 0; start < total; start += chunkSize) {
                final int from = start;
                final int to = Math.min(total, start + chunkSize);
                futures.add(AppExecutors.io().submit(() -> {
                    for (int i = from; i < to; i++) tasks.get(i).call();
                    return null;
                }));
            }
            for (Future<?> future : futures) {
                try {
                    future.get();
                } catch (ExecutionException e) {
                    if (failure == null) failure = e.getCause();
                    cancelAll(futures);
                } catch (CancellationException e) {
                    if (failure == null) failure = e;
                } catch (InterruptedException e) {
                    if (failure == null) failure = e;
                    cancelAll(futures);
                }
            }
        }
        if (failure != null) throw propagateFailure(failure);

        Map<String, File> result = new LinkedHashMap<>();
        for (int i = 0; i < total; i++) result.put(selected.get(i).getType(), outputs.get(i));
        return result;
    }

    private static void disassembleOne(Context context, ClassDef classDef, File out,
                                       BaksmaliOptions options, APKLogger logger,
                                       Object logLock) throws IOException {
        ClassDefinition def = new ClassDefinition(copyOptions(options), classDef);
        try (OutputStreamWriter writer = new OutputStreamWriter(
                new java.io.BufferedOutputStream(new FileOutputStream(out), 65536),
                StandardCharsets.UTF_8)) {
            BaksmaliWriter bw = new BaksmaliWriter(writer);
            def.writeTo(bw);
            bw.close();
        }
        if (logger != null) {
            String message = context != null
                    ? String.format(texts.get().disassembled(), classDef.getType())
                    : "Disassembled " + classDef.getType();
            synchronized (logLock) {
                logger.logMessage(message);
            }
        }
    }

    private static BaksmaliOptions copyOptions(BaksmaliOptions source) {
        if (source == null) return new BaksmaliOptions();
        BaksmaliOptions copy = new BaksmaliOptions();
        copy.apiLevel = source.apiLevel;
        copy.parameterRegisters = source.parameterRegisters;
        copy.localsDirective = source.localsDirective;
        copy.sequentialLabels = source.sequentialLabels;
        copy.debugInfo = source.debugInfo;
        copy.codeOffsets = source.codeOffsets;
        copy.accessorComments = source.accessorComments;
        copy.allowOdex = source.allowOdex;
        copy.deodex = source.deodex;
        copy.implicitReferences = source.implicitReferences;
        copy.normalizeVirtualMethods = source.normalizeVirtualMethods;
        copy.registerInfo = source.registerInfo;
        copy.resourceIds.putAll(source.resourceIds);
        copy.inlineResolver = source.inlineResolver;
        copy.classPath = source.classPath;
        copy.syntheticAccessorResolver = source.syntheticAccessorResolver;
        return copy;
    }

    private static void cancelAll(List<? extends Future<?>> futures) {
        for (Future<?> future : futures) future.cancel(true);
    }

    private static IOException propagateFailure(Throwable failure) throws IOException {
        if (failure instanceof IOException) throw (IOException) failure;
        if (failure instanceof RuntimeException) throw (RuntimeException) failure;
        if (failure instanceof Error) throw (Error) failure;
        if (failure instanceof InterruptedException) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while disassembling classes", failure);
        }
        throw new IOException("Failed to disassemble classes", failure);
    }

    public static File assembleMiniDex(File smaliDir, int api, APKLogger logger) throws IOException {
        return assembleMiniDex(null, smaliDir, api, logger);
    }

    public static File assembleMiniDex(Context context, File smaliDir, int api, APKLogger logger) throws IOException {
        File outDex = new File(smaliDir.getParentFile(), smaliDir.getName() + ".mini.dex");
        SmaliOptions options = new SmaliOptions();
        options.outputDexFile = outDex.getPath();
        // Smali assembly dominates the dex patching cost. Run parse jobs in parallel up to eight jobs.
        // Each job holds parsed files in memory. The cap limits peak memory use.
        options.jobs = Math.max(1, Math.min(MAX_PARALLEL_WORKERS, Runtime.getRuntime().availableProcessors()));
        options.apiLevel = api;
        if (logger != null) {
            if (context != null) logger.logMessage(texts.get().assembling());
            else logger.logMessage("Assembling patched classes ...");
        }
        String errOut = assembleWithErrCapture(options, smaliDir.getPath());
        if (errOut == null) {
            throw new IOException("Failed to assemble patched classes"
                    + (logger == null ? "" : " (see injector log)"));
        }
        return outDex;
    }

    public static byte[] mergeDex(DexBackedDexFile orig, File miniDexFile, int api) throws IOException {
        return mergeDex(orig, miniDexFile, api, null);
    }

    public static byte[] mergeDex(DexBackedDexFile orig, File miniDexFile, int api,
                                  APKLogger logger) throws IOException {
        if (logger != null) logger.logMessage("Merging mini DEX into original DEX ...");
        DexBackedDexFile mini = DexFileFactory.loadDexFile(miniDexFile, Opcodes.getDefault());
        Map<String, ClassDef> replacements = new HashMap<>();
        for (ClassDef c : mini.getClasses()) replacements.put(c.getType(), c);
        DexPool pool = new DexPool(Opcodes.forApi(api));
        for (ClassDef c : orig.getClasses()) {
            ClassDef r = replacements.remove(c.getType());
            pool.internClass(r != null ? r : c);
        }
        for (ClassDef c : replacements.values()) pool.internClass(c);
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        byte[] merged = Arrays.copyOf(store.getData(), store.getSize());
        if (logger != null) logger.logMessage("Mini DEX merge finished");
        return merged;
    }

    public static Set<String> findClassesWithMethodCalls(DexBackedDexFile dex, String definingClass,
                                                         Set<String> methodNames) {
        Set<String> result = new LinkedHashSet<>();
        for (ClassDef classDef : dex.getClasses()) {
            if (referencesMethods(classDef, definingClass, methodNames)) result.add(classDef.getType());
        }
        return result;
    }

    private static boolean referencesMethods(ClassDef classDef, String definingClass, Set<String> methodNames) {
        List<Iterable<? extends Method>> groups = new ArrayList<>(2);
        groups.add(classDef.getDirectMethods());
        groups.add(classDef.getVirtualMethods());
        for (Iterable<? extends Method> group : groups) {
            for (Method method : group) {
                MethodImplementation impl = method.getImplementation();
                if (impl == null) continue;
                for (Instruction instruction : impl.getInstructions()) {
                    if (!(instruction instanceof ReferenceInstruction)) continue;
                    Opcode opcode = instruction.getOpcode();
                    if (!isInvoke(opcode)) continue;
                    Reference ref = ((ReferenceInstruction) instruction).getReference();
                    if (!(ref instanceof MethodReference mr)) continue;
                    if (definingClass.equals(mr.getDefiningClass()) && methodNames.contains(mr.getName())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isInvoke(Opcode opcode) {
        return switch (opcode) {
            case INVOKE_VIRTUAL, INVOKE_SUPER, INVOKE_DIRECT, INVOKE_STATIC, INVOKE_INTERFACE,
                 INVOKE_VIRTUAL_RANGE, INVOKE_SUPER_RANGE, INVOKE_DIRECT_RANGE, INVOKE_STATIC_RANGE,
                 INVOKE_INTERFACE_RANGE -> true;
            default -> false;
        };
    }

    private static String assembleWithErrCapture(SmaliOptions options, String input) throws IOException {
        PrintStream oldErr = System.err;
        ByteArrayOutputStream errBuf = new ByteArrayOutputStream();
        PrintStream capture;
        // PrintStream(OutputStream,boolean,Charset) is missing below API 26
        // (NoSuchMethodError is an Error, so catch(Throwable) - catching
        // Exception alone leaks it and breaks add/remove-toast on SDK 24).
        try {
            capture = new PrintStream(errBuf, true, StandardCharsets.UTF_8);
        } catch (Throwable e) {
            capture = new PrintStream(errBuf);
        }
        System.setErr(capture);
        boolean ok;
        try {
            ok = Smali.assemble(options, input);
        } finally {
            try {
                capture.flush();
            } catch (Exception ignored) {
            }
            System.setErr(oldErr);
        }
        String captured = "";
        try {
            captured = new String(errBuf.toByteArray(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
        }
        return ok ? captured : null;
    }

    public static String descriptorToClassName(String descriptor) {
        String s = descriptor;
        if (s.startsWith("L")) s = s.substring(1);
        if (s.endsWith(";")) s = s.substring(0, s.length() - 1);
        return s.replace('/', '.');
    }

    public static int detectDexApi(File inputApk, String entryName) {
        try (ZipFile zin = new ZipFile(inputApk)) {
            FileHeader header = zin.getFileHeader(entryName);
            if (header == null) return 28;
            try (InputStream is = zin.getInputStream(header)) {
                byte[] magic = new byte[8];
                int read = 0;
                while (read < 8) {
                    int n = is.read(magic, read, 8 - read);
                    if (n < 0) break;
                    read += n;
                }
                return detectDexApi(magic, read);
            }
        } catch (Exception ignored) {
        }
        return 28;
    }

    /** API level from dex magic bytes already in memory (avoids reopening the APK). */
    public static int detectDexApi(byte[] magic, int length) {
        try {
            String m = new String(magic, 0, Math.min(length, magic.length), StandardCharsets.US_ASCII);
            if (m.startsWith("dex\n") && m.length() >= 7) {
                int ver = Integer.parseInt(m.substring(4, 7));
                int api = VersionMap.mapDexVersionToApi(ver);
                if (api > 0) return api;
            }
        } catch (Exception ignored) {
        }
        return 28;
    }
}
