package io.github.abdurazaaqmohammed.re.apk.loginjection;

import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.util.ExceptionWithContext;
import com.reandroid.apk.APKLogger;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Injects entry, exit and field-access logging calls into an APK's DEX files.
 *
 * <p>The pipeline matches the existing overlay injector: disassemble only affected
 * classes, edit Smali text, reassemble a mini DEX and merge it back. Text-level injection
 * lets the assembler recompute try/catch offsets, debug addresses and instruction widths,
 * which a hand-built binary rewrite would have to patch manually.</p>
 *
 * <p>Each selected method receives three instructions at entry:</p>
 * <pre>
 *   const-string/jumbo vX, "MP/ClassName"
 *   const-string/jumbo vY, "-&gt;method(int, java.lang.String)"
 *   invoke-static/range {vX .. vY}, Lmpmanager/inject/AutoLog;-&gt;d(...)V
 * </pre>
 *
 * <p>Field reads are logged after the {@code iget*}/{@code sget*} instruction, field
 * writes before the {@code iput*}/{@code sput*}. The value is copied into fresh high
 * locals first, so the original register is never clobbered.</p>
 *
 * <p>The helper class is assembled from Smali into the first patched DEX, so the output
 * APK has no runtime dependency on MP Manager; the helpers wrap
 * {@code android.util.Log.d}.</p>
 */
public final class LogInjector {

    public static final String HELPER_TYPE = "Lmpmanager/inject/AutoLog;";
    private static final String HELPER_MARKER = "mpmanager/inject/AutoLog;";
    private static final String HELPER_PATH = "mpmanager/inject/AutoLog.smali";

    private static final String HELPER_SMALI =
            ".class public final Lmpmanager/inject/AutoLog;\n"
            + ".super Ljava/lang/Object;\n"
            + "\n"
            + ".method private constructor <init>()V\n"
            + "    .locals 0\n"
            + "\n"
            + "    invoke-direct {p0}, Ljava/lang/Object;-><init>()V\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static d(Ljava/lang/String;Ljava/lang/String;)V\n"
            + "    .locals 0\n"
            + "\n"
            + "    invoke-static {p0, p1}, Landroid/util/Log;->$LEVEL$(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static i(Ljava/lang/String;Ljava/lang/String;I)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2}, Ljava/lang/StringBuilder;->append(I)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->$LEVEL$(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static j(Ljava/lang/String;Ljava/lang/String;J)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2, p3}, Ljava/lang/StringBuilder;->append(J)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->$LEVEL$(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static f(Ljava/lang/String;Ljava/lang/String;F)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2}, Ljava/lang/StringBuilder;->append(F)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->$LEVEL$(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static x(Ljava/lang/String;Ljava/lang/String;D)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2, p3}, Ljava/lang/StringBuilder;->append(D)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->$LEVEL$(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n"
            + "\n"
            + ".method public static l(Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)V\n"
            + "    .locals 2\n"
            + "\n"
            + "    new-instance v0, Ljava/lang/StringBuilder;\n"
            + "    invoke-direct {v0}, Ljava/lang/StringBuilder;-><init>()V\n"
            + "    invoke-virtual {v0, p1}, Ljava/lang/StringBuilder;->append(Ljava/lang/String;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0, p2}, Ljava/lang/StringBuilder;->append(Ljava/lang/Object;)Ljava/lang/StringBuilder;\n"
            + "    invoke-virtual {v0}, Ljava/lang/StringBuilder;->toString()Ljava/lang/String;\n"
            + "    move-result-object v1\n"
            + "    invoke-static {p0, v1}, Landroid/util/Log;->$LEVEL$(Ljava/lang/String;Ljava/lang/String;)I\n"
            + "\n"
            + "    return-void\n"
            + ".end method\n";

    /** Package prefixes skipped unless the caller turns library skipping off. */
    private static final String[] LIBRARY_PREFIXES = {
            "Landroid/", "Landroidx/", "Ljava/", "Ljavax/", "Ldalvik/",
            "Lkotlin/", "Lkotlinx/", "Lorg/jetbrains/", "Lorg/intellij/",
            "Lcom/google/android/material/", "Lcom/google/android/gms/",
            "Lcom/google/android/play/", "Lcom/google/gson/", "Lcom/google/common/",
            "Lokhttp3/", "Lokio/", "Lorg/apache/", "Lorg/bouncycastle/",
            "Lorg/json/", "Lsun/", "Lcom/android/tools/smali/",
            "Lcom/reandroid/", "Lio/github/abdurazaaqmohammed/"
    };

    private static final Pattern DEX_ENTRY = Pattern.compile("^classes\\d*\\.dex$");
    private static final Pattern REGISTER = Pattern.compile("(?<![\\w/$:;>])([vp])(\\d+)\\b");
    private static final Pattern CONSTRUCTOR_CALL = Pattern.compile(
            "^invoke-direct(?:/range)?\\s+\\{([^}]*)\\},\\s*(L[^;]+;)-><init>\\(");
    private static final Map<String, Integer> INSTRUCTION_WIDTHS = instructionWidths();

    private LogInjector() {
    }

    /** Receives overall progress counts from scan and inject operations. */
    public interface ProgressReporter {
        /** Reports completed units out of total units. Calls can come from worker threads. */
        void onProgress(int done, int total);
    }

    /** Bakes the selected android.util.Log level into the helper wrapper. */
    private static String helperSmali(Options options) {
        return HELPER_SMALI.replace("$LEVEL$", logLevel(options.logLevel));
    }

    private static String logLevel(String level) {
        if (level != null && level.length() == 1 && "vdiwe".indexOf(level.charAt(0)) >= 0) {
            return level;
        }
        return "d";
    }

    public static final class Options {
        /** Inject into constructors. Constructors are logged after the super call. */
        public boolean includeConstructors = true;
        /** Inject into static initializers ({@code <clinit>}). Off: runs very early. */
        public boolean includeStaticInitializers = false;
        /** Skip platform and third-party library packages. On by default. */
        public boolean skipLibraries = true;
        /** Include compiler-generated synthetic and bridge methods. Off by default. */
        public boolean includeSynthetic = false;
        /** Log method entry, after the locals/param directives. On by default. */
        public boolean logEntry = true;
        /** Log every normal return as well, using fresh high registers. On by default. */
        public boolean logExit = true;
        /** Log field reads ({@code iget*}, {@code sget*}) after the access. Off by default. */
        public boolean logFieldReads = false;
        /** Log field writes ({@code iput*}, {@code sput*}) before the access. Off by default. */
        public boolean logFieldWrites = false;
        /** Log each parameter value at entry. Off by default. */
        public boolean logArguments = false;
        /** Log each return value at exit. Off by default. */
        public boolean logReturnValues = false;
        /** android.util.Log level letter: v, d, i, w or e. */
        public String logLevel = "d";

        public Options copy() {
            Options o = new Options();
            o.includeConstructors = includeConstructors;
            o.includeStaticInitializers = includeStaticInitializers;
            o.skipLibraries = skipLibraries;
            o.includeSynthetic = includeSynthetic;
            o.logEntry = logEntry;
            o.logExit = logExit;
            o.logFieldReads = logFieldReads;
            o.logFieldWrites = logFieldWrites;
            o.logArguments = logArguments;
            o.logReturnValues = logReturnValues;
            o.logLevel = logLevel;
            return o;
        }
    }

    public static final class ScanResult {
        public int dexFiles;
        public int classes;
        public int methods;
        /** Candidate class descriptors per dex entry, from the scan pass. */
        public final Map<String, Set<String>> descriptorsByEntry = new LinkedHashMap<>();
        /** Options the scan selection was computed with (selection fields). */
        public Options scanOptions;

        public boolean isEmpty() {
            return methods == 0;
        }
    }

    /** True when both option sets select the same candidate classes. */
    private static boolean sameSelection(Options a, Options b) {
        return a.includeConstructors == b.includeConstructors
                && a.includeStaticInitializers == b.includeStaticInitializers
                && a.skipLibraries == b.skipLibraries
                && a.includeSynthetic == b.includeSynthetic;
    }

    public static final class Result {
        public File apk;
        public int dexFilesPatched;
        public int classesPatched;
        public int methodsPatched;
        /** Number of {@code return} instructions that received an exit log. */
        public int returnSites;
        /** Number of field accesses that received a read/write log. */
        public int fieldSites;
        /** Candidate methods left unchanged by method or DEX serialization safety checks. */
        public int methodsSkipped;
    }

    /** Counts candidates without writing; patch-time safety checks can reduce these counts. */
    public static ScanResult scan(File apk, Options options) throws IOException {
        return scan(apk, options, null);
    }

    /**
     * Counts candidates and reports progress per DEX entry.
     *
     * <p>The reporter receives permille counts as done out of 1000 units. Each DEX entry owns an equal share. The method reports every 100 classes and at each DEX boundary.</p>
     */
    public static ScanResult scan(File apk, Options options, ProgressReporter progress) throws IOException {
        ScanResult result = new ScanResult();
        result.scanOptions = options == null ? new Options() : options.copy();
        List<String> entries = dexEntries(apk);
        result.dexFiles = entries.size();
        int totalDex = entries.size();
        int dexIndex = 0;
        for (String entry : entries) {
            byte[] bytes = FastDexPatch.readDexBytes(apk, entry);
            DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), bytes);
            Set<? extends ClassDef> classes = dex.getClasses();
            int totalClasses = classes.size();
            int scannedClasses = 0;
            Set<String> descriptors = new LinkedHashSet<>();
            for (ClassDef classDef : classes) {
                scannedClasses++;
                if (shouldConsiderClass(classDef, options)) {
                    int count = countEligibleMethods(classDef, options);
                    if (count > 0) {
                        result.classes++;
                        result.methods += count;
                        descriptors.add(classDef.getType());
                    }
                }
                if (progress != null && scannedClasses % 100 == 0) {
                    reportScanProgress(progress, dexIndex, scannedClasses, totalClasses, totalDex);
                }
            }
            result.descriptorsByEntry.put(entry, descriptors);
            if (progress != null) {
                reportScanProgress(progress, dexIndex, totalClasses, totalClasses, totalDex);
            }
            dexIndex++;
        }
        return result;
    }

    private static void reportScanProgress(ProgressReporter progress, int dexIndex, int doneClasses,
                                           int totalClasses, int totalDex) {
        if (totalDex <= 0 || totalClasses <= 0) return;
        long completed = dexIndex * 1000L + (1000L * Math.min(doneClasses, totalClasses)) / totalClasses;
        progress.onProgress((int) (completed / totalDex), 1000);
    }

    /**
     * Injects logging and writes a sibling {@code *_logged.apk}.
     *
     * @param workDir scratch directory; removed before returning.
     */
    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger) throws Exception {
        return inject(inputApk, workDir, options, logger, null, null);
    }

    /**
     * @param reusableScan a prior {@link #scan} of the same APK whose class
     *                     selection is reused when the selection-relevant
     *                     options are unchanged (the dialog's common case);
     *                     {@code null} recomputes the selection.
     */
    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger, ScanResult reusableScan) throws Exception {
        return inject(inputApk, workDir, options, logger, reusableScan, null);
    }

    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger, TransferControl control) throws Exception {
        return inject(inputApk, workDir, options, logger, null, control);
    }

    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger, ScanResult reusableScan,
                                TransferControl control) throws Exception {
        return inject(inputApk, workDir, options, logger, reusableScan, control, null, null);
    }

    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger, ScanResult reusableScan,
                                TransferControl control, ProgressReporter progress,
                                ApkZipAlignUtil.ProgressCallback rebuildProgress) throws Exception {
        checkCancelled(control);
        if (workDir.exists() && !FileUtils.deleteTree(workDir, null)) {
            throw new IOException("Cannot clean work directory: " + workDir);
        }
        if (!workDir.mkdirs() && !workDir.isDirectory()) {
            throw new IOException("Cannot create work directory: " + workDir);
        }
        Options opts = options == null ? new Options() : options.copy();
        Result result = new Result();
        try {
            List<String> entries = dexEntries(inputApk);
            if (entries.isEmpty()) throw new IOException("APK contains no classes*.dex entries");
            boolean reuseSelection = reusableScan != null && reusableScan.scanOptions != null
                    && sameSelection(reusableScan.scanOptions, opts);
            int[] dexWeights = new int[entries.size()];
            for (int i = 0; i < entries.size(); i++) {
                dexWeights[i] = 1;
                if (reuseSelection) {
                    Set<String> scanned = reusableScan.descriptorsByEntry.get(entries.get(i));
                    if (scanned != null) dexWeights[i] = Math.max(1, scanned.size());
                }
            }
            ProgressTracker tracker = new ProgressTracker(progress, dexWeights, reuseSelection);
            Map<String, File> replacements = new LinkedHashMap<>();
            boolean helperEmitted = false;
            int dexIndex = 0;
            for (String entry : entries) {
                checkCancelled(control);
                dexIndex++;
                final int dexSlot = dexIndex - 1;
                byte[] origBytes = FastDexPatch.readDexBytes(inputApk, entry);
                DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), origBytes);
                int api = FastDexPatch.detectDexApi(origBytes, Math.min(8, origBytes.length));

                Set<String> descriptors = null;
                if (reusableScan != null && reusableScan.scanOptions != null
                        && sameSelection(reusableScan.scanOptions, opts)) {
                    // The scan pass already decoded every instruction to test
                    // for a prior helper reference; reuse its selection
                    // instead of paying that decode a second time.
                    descriptors = reusableScan.descriptorsByEntry.get(entry);
                }
                if (descriptors == null) {
                    descriptors = new LinkedHashSet<>();
                    Set<? extends ClassDef> allClasses = dex.getClasses();
                    int totalClasses = allClasses.size();
                    int scannedClasses = 0;
                    for (ClassDef classDef : allClasses) {
                        scannedClasses++;
                        if (shouldConsiderClass(classDef, opts)
                                && countEligibleMethods(classDef, opts) > 0) {
                            descriptors.add(classDef.getType());
                        }
                        if (scannedClasses % 100 == 0) {
                            tracker.selection(dexSlot, scannedClasses, totalClasses);
                        }
                    }
                    tracker.selection(dexSlot, totalClasses, totalClasses);
                }
                if (descriptors.isEmpty()) {
                    tracker.dexDone(dexSlot);
                    continue;
                }
                log(logger, "dex " + dexIndex + "/" + entries.size()
                        + ": scanning " + descriptors.size() + " classes");

                File patchDir = new File(workDir, "patch_" + dexIndex);
                Map<String, File> smaliFiles = FastDexPatch.disassembleClasses(
                        null, dex, descriptors, patchDir,
                        FastDexPatch.defaultBaksmaliOptions(), logger,
                        (doneClasses, totalClasses) ->
                                tracker.disassemble(dexSlot, doneClasses, totalClasses));

                // Patching runs on a bounded pool. Each task owns one smali file. The pool joins before assembly starts.
                List<Map.Entry<String, File>> patchEntries = new ArrayList<>(smaliFiles.entrySet());
                PatchRun patchRun = runPatchTasks(patchEntries, opts, control, tracker, dexSlot);
                if (patchRun.failure != null) throwPatchFailure(patchRun.failure, control);
                int dexMethods = patchRun.methods;
                int dexClasses = patchRun.classes;
                int dexReturns = patchRun.returns;
                int dexFields = patchRun.fields;
                int dexTouchedMethods = patchRun.touchedMethods;
                result.methodsSkipped += patchRun.skipped;
                for (int i = 0; i < patchEntries.size(); i++) {
                    for (String reason : patchRun.patches[i].skipped) {
                        log(logger, "skipped " + patchEntries.get(i).getKey() + "->" + reason);
                    }
                }
                if (dexMethods == 0 && dexReturns == 0 && dexFields == 0) {
                    tracker.dexDone(dexSlot);
                    continue;
                }

                if (!helperEmitted) {
                    File helper = new File(patchDir, HELPER_PATH);
                    File parent = helper.getParentFile();
                    if (parent != null && !parent.mkdirs() && !parent.isDirectory()) {
                        throw new IOException("Cannot create helper directory: " + parent);
                    }
                    writeBytes(helper, helperSmali(options).getBytes(StandardCharsets.UTF_8));
                }

                checkCancelled(control);
                byte[] merged;
                String serializationStage = "mini DEX";
                tracker.assembleStart(dexSlot);
                try {
                    File miniDex = FastDexPatch.assembleMiniDex(null, patchDir, api, logger);
                    serializationStage = "final DEX";
                    tracker.mergeStart(dexSlot);
                    merged = FastDexPatch.mergeDex(dex, miniDex, api, logger);
                } catch (RuntimeException e) {
                    if (!isBranchOffsetOverflow(e)) throw e;
                    // Either writer can promote an original const-string to jumbo
                    // even in an untouched method. Preserve this whole DEX.
                    result.methodsSkipped += dexTouchedMethods;
                    log(logger, "skipped " + entry + ": " + serializationStage
                            + " serialization exceeds a signed 16-bit "
                            + "branch offset; preserved original DEX, " + dexTouchedMethods
                            + " additional methods skipped");
                    tracker.dexDone(dexSlot);
                    continue;
                }
                File mergedFile = new File(workDir, "dex_" + dexIndex + ".merged");
                writeBytes(mergedFile, merged);
                replacements.put(entry, mergedFile);
                helperEmitted = true;
                result.dexFilesPatched++;
                result.classesPatched += dexClasses;
                result.methodsPatched += dexMethods;
                result.returnSites += dexReturns;
                result.fieldSites += dexFields;
                log(logger, "dex " + dexIndex + ": injected " + dexMethods
                        + " methods in " + dexClasses + " classes"
                        + (dexReturns > 0 ? ", " + dexReturns + " return sites" : "")
                        + (dexFields > 0 ? ", " + dexFields + " field sites" : ""));
                tracker.dexDone(dexSlot);
            }

            if (replacements.isEmpty()) {
                throw new IOException("No methods were eligible for log injection; "
                        + result.methodsSkipped + " methods skipped by safety checks");
            }

            tracker.finished();
            checkCancelled(control);
            File base = new File(inputApk.getParentFile(),
                    FilenameUtils.getBaseName(inputApk.getName()) + "_logged.apk");
            File output = FileUtils.getUnusedFile(base);
            try {
                ApkZipAlignUtil.rebuildApk(inputApk, output, replacements, null, null, null, rebuildProgress);
            } catch (IOException | RuntimeException e) {
                output.delete();
                throw e;
            }
            if (isCancelled(control)) {
                //noinspection ResultOfMethodCallIgnored
                output.delete();
                throw new TransferCancelledException();
            }
            result.apk = output;
            log(logger, "wrote " + output.getName() + ": " + result.methodsPatched
                    + " methods in " + result.classesPatched + " classes; "
                    + result.methodsSkipped + " methods skipped by safety checks");
            return result;
        } finally {
            FileUtils.deleteTree(workDir, null);
        }
    }

    private static final class PatchRun {
        Patch[] patches;
        int methods;
        int classes;
        int returns;
        int fields;
        int touchedMethods;
        int skipped;
        Throwable failure;
    }

    private static PatchRun runPatchTasks(List<Map.Entry<String, File>> entries, Options opts,
                                          TransferControl control, ProgressTracker tracker, int dexSlot) {
        PatchRun run = new PatchRun();
        int total = entries.size();
        run.patches = new Patch[total];
        AtomicInteger methods = new AtomicInteger();
        AtomicInteger classes = new AtomicInteger();
        AtomicInteger returns = new AtomicInteger();
        AtomicInteger fields = new AtomicInteger();
        AtomicInteger touched = new AtomicInteger();
        AtomicInteger skipped = new AtomicInteger();
        AtomicInteger done = new AtomicInteger();
        int threads = total <= 1 ? 1
                : Math.min(8, Math.min(Math.max(1, Runtime.getRuntime().availableProcessors()), total));
        List<Callable<Void>> tasks = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            final int slot = i;
            final Map.Entry<String, File> entry = entries.get(i);
            tasks.add(() -> {
                checkCancelled(control);
                Patch patch;
                try {
                    patch = patchClass(entry.getValue(), opts);
                } catch (IOException e) {
                    throw new IOException("While patching " + entry.getKey()
                            + ": " + e.getMessage(), e);
                } catch (RuntimeException e) {
                    throw new IOException("While patching " + entry.getKey()
                            + ": " + e, e);
                }
                run.patches[slot] = patch;
                methods.addAndGet(patch.methods);
                returns.addAndGet(patch.returns);
                fields.addAndGet(patch.fields);
                touched.addAndGet(patch.touchedMethods);
                skipped.addAndGet(patch.skipped.size());
                if (patch.changed()) classes.incrementAndGet();
                else entry.getValue().delete();
                tracker.patch(dexSlot, done.incrementAndGet(), total);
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
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            List<Future<?>> futures = new ArrayList<>(total);
            for (Callable<Void> task : tasks) futures.add(pool.submit(task));
            for (Future<?> future : futures) {
                try {
                    future.get();
                } catch (ExecutionException e) {
                    if (failure == null) failure = e.getCause();
                    pool.shutdownNow();
                } catch (CancellationException e) {
                    if (failure == null) failure = e;
                } catch (InterruptedException e) {
                    if (failure == null) failure = e;
                    pool.shutdownNow();
                }
            }
            pool.shutdownNow();
            awaitPool(pool);
        }
        run.failure = failure;
        if (failure == null) {
            run.methods = methods.get();
            run.classes = classes.get();
            run.returns = returns.get();
            run.fields = fields.get();
            run.touchedMethods = touched.get();
            run.skipped = skipped.get();
        }
        return run;
    }

    private static void throwPatchFailure(Throwable failure, TransferControl control) throws IOException {
        if (failure instanceof IOException) throw (IOException) failure;
        if (failure instanceof RuntimeException) throw (RuntimeException) failure;
        if (failure instanceof Error) throw (Error) failure;
        if (failure instanceof InterruptedException) {
            Thread.currentThread().interrupt();
            if (control != null) throw new TransferCancelledException();
            throw new IOException("Interrupted while patching classes", failure);
        }
        throw new IOException("Failed to patch classes", failure);
    }

    private static void awaitPool(ExecutorService pool) {
        boolean interrupted = false;
        while (true) {
            try {
                pool.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
                break;
            } catch (InterruptedException e) {
                interrupted = true;
                pool.shutdownNow();
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
    }

    /**
     * Maps DEX stages onto one monotonic permille scale.
     *
     * <p>Each DEX entry owns a weighted segment. The tracker reports only when the permille value changes.</p>
     */
    private static final class ProgressTracker {
        private final ProgressReporter reporter;
        private final int[] starts;
        private final int[] ends;
        private final boolean reusedSelection;
        private int lastPermille = -1;

        ProgressTracker(ProgressReporter reporter, int[] weights, boolean reusedSelection) {
            this.reporter = reporter;
            this.reusedSelection = reusedSelection;
            starts = new int[weights.length];
            ends = new int[weights.length];
            long totalWeight = 0;
            for (int weight : weights) totalWeight += Math.max(1, weight);
            long cumulative = 0;
            for (int i = 0; i < weights.length; i++) {
                starts[i] = (int) (cumulative * 1000 / totalWeight);
                cumulative += Math.max(1, weights[i]);
                ends[i] = (int) (cumulative * 1000 / totalWeight);
            }
        }

        synchronized void selection(int dexSlot, int doneClasses, int totalClasses) {
            if (reusedSelection || totalClasses <= 0) return;
            phase(dexSlot, 0.0, 0.15, doneClasses, totalClasses);
        }

        synchronized void disassemble(int dexSlot, int doneClasses, int totalClasses) {
            if (totalClasses <= 0) return;
            if (reusedSelection) phase(dexSlot, 0.0, 0.45, doneClasses, totalClasses);
            else phase(dexSlot, 0.15, 0.50, doneClasses, totalClasses);
        }

        synchronized void patch(int dexSlot, int doneClasses, int totalClasses) {
            if (totalClasses <= 0) return;
            if (reusedSelection) phase(dexSlot, 0.45, 0.90, doneClasses, totalClasses);
            else phase(dexSlot, 0.50, 0.85, doneClasses, totalClasses);
        }

        synchronized void assembleStart(int dexSlot) {
            report(dexSlot, reusedSelection ? 0.90 : 0.85);
        }

        synchronized void mergeStart(int dexSlot) {
            report(dexSlot, reusedSelection ? 0.95 : 0.93);
        }

        synchronized void dexDone(int dexSlot) {
            report(dexSlot, 1.0);
        }

        synchronized void finished() {
            if (starts.length == 0) {
                if (reporter != null && lastPermille != 1000) {
                    lastPermille = 1000;
                    reporter.onProgress(1000, 1000);
                }
                return;
            }
            report(starts.length - 1, 1.0);
        }

        private void phase(int dexSlot, double begin, double end, int doneClasses, int totalClasses) {
            double fraction = (double) Math.min(doneClasses, totalClasses) / totalClasses;
            report(dexSlot, begin + (end - begin) * fraction);
        }

        private void report(int dexSlot, double fraction) {
            if (reporter == null || dexSlot < 0 || dexSlot >= starts.length) return;
            double clamped = Math.max(0.0, Math.min(1.0, fraction));
            int permille = starts[dexSlot] + (int) ((ends[dexSlot] - starts[dexSlot]) * clamped);
            if (permille < lastPermille) permille = lastPermille;
            if (permille == lastPermille) return;
            lastPermille = permille;
            reporter.onProgress(permille, 1000);
        }
    }

    private static boolean isBranchOffsetOverflow(RuntimeException failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (!(cause instanceof ExceptionWithContext) || cause.getMessage() == null
                    || !cause.getMessage().contains("Offset must be in [-32768, 32767]")) continue;
            for (StackTraceElement frame : cause.getStackTrace()) {
                if (frame.getClassName().equals(BuilderOffsetInstruction.class.getName())
                        && frame.getMethodName().equals("getCodeOffset")) return true;
            }
        }
        return false;
    }

    private static List<String> dexEntries(File apk) throws IOException {
        List<String> entries = new ArrayList<>();
        try (ZipFile zip = new ZipFile(apk)) {
            for (FileHeader header : zip.getFileHeaders()) {
                if (header == null || header.isDirectory()) continue;
                String name = header.getFileName();
                if (name != null && DEX_ENTRY.matcher(name).matches()) {
                    entries.add(name);
                }
            }
        }
        Collections.sort(entries, Comparator.comparingInt(LogInjector::dexNumber));
        return entries;
    }

    private static int dexNumber(String name) {
        String digits = name.substring("classes".length(), name.length() - ".dex".length());
        if (digits.isEmpty()) return 1;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    private static boolean shouldConsiderClass(ClassDef classDef, Options options) {
        String type = classDef.getType();
        if (HELPER_TYPE.equals(type)) return false;
        if (!options.skipLibraries) return true;
        for (String prefix : LIBRARY_PREFIXES) {
            if (type.startsWith(prefix)) return false;
        }
        return true;
    }

    private static int countEligibleMethods(ClassDef classDef, Options options) {
        // Classes already referencing the helper were injected by an earlier
        // run; patchClass skips them wholesale (HELPER_MARKER), so scan and
        // patch selection must agree or the dialog summary overstates.
        if (classReferencesHelper(classDef)) return 0;
        int count = 0;
        for (Method method : classDef.getMethods()) {
            if (method.getImplementation() == null) continue;
            if (isEligible(method.getName(), method.getAccessFlags(), options)) count++;
        }
        return count;
    }

    private static boolean classReferencesHelper(ClassDef classDef) {
        for (Method method : classDef.getMethods()) {
            MethodImplementation implementation = method.getImplementation();
            if (implementation == null) continue;
            for (Instruction instruction : implementation.getInstructions()) {
                if (!(instruction instanceof ReferenceInstruction)) continue;
                Reference reference = ((ReferenceInstruction) instruction).getReference();
                if (reference instanceof MethodReference
                        && HELPER_TYPE.equals(((MethodReference) reference).getDefiningClass())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isEligible(String name, int flags, Options options) {
        boolean constructor = "<init>".equals(name);
        boolean clinit = "<clinit>".equals(name);
        if (constructor && !options.includeConstructors) return false;
        if (clinit && !options.includeStaticInitializers) return false;
        if (!constructor && !clinit && (name.startsWith("access$") || name.isEmpty())) return false;
        if ((flags & 0x1000) != 0 && !options.includeSynthetic) return false; // synthetic
        if ((flags & 0x0040) != 0 && !options.includeSynthetic) return false; // bridge
        return true;
    }

    /**
     * Rewrites one Smali file. Returns the number of methods, return sites and
     * field sites that received logging.
     */
    static Patch patchClass(File file, Options options) throws IOException {
        String content = new String(java.nio.file.Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        if (content.contains(HELPER_MARKER)) return new Patch(0, 0, 0, 0, List.of());
        String[] lines = content.split("\n", -1);
        String className = classNameOf(file, content);
        String tag = logTag(className);
        String[] directiveTypes = directiveTypes(lines);
        String owner = directiveTypes[0];
        String superType = directiveTypes[1];
        List<String> out = new ArrayList<>(lines.length + 32);
        int injected = 0;
        int returnSites = 0;
        int fieldSites = 0;
        int touchedMethods = 0;
        List<String> skipped = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String header = lines[i].trim();
            if (!header.startsWith(".method ")) {
                out.add(lines[i]);
                continue;
            }
            List<String> block = new ArrayList<>();
            block.add(lines[i]);
            while (++i < lines.length) {
                block.add(lines[i]);
                if (lines[i].trim().startsWith(".end method")) break;
            }
            Patch patch = patchMethod(block, header.substring(".method ".length()), tag,
                    owner, superType, options);
            injected += patch.methods;
            returnSites += patch.returns;
            fieldSites += patch.fields;
            touchedMethods += patch.touchedMethods;
            skipped.addAll(patch.skipped);
            out.addAll(block);
        }
        Patch patch = new Patch(injected, returnSites, fieldSites, touchedMethods, skipped);
        if (patch.changed()) {
            writeBytes(file, String.join("\n", out).getBytes(StandardCharsets.UTF_8));
        }
        return patch;
    }

    private static Patch patchMethod(List<String> block, String header, String tag,
                                     String owner, String superType, Options options) {
        Patch unchanged = new Patch(0, 0, 0, 0, List.of());
        header = codePart(header);
        MethodHeader method = parseMethodHeader(header);
        int methodFlags = flagsOf(header);
        if (method == null || !isEligible(method.name, methodFlags, options)
                || hasMarker(block) || !(options.logEntry || options.logExit
                || options.logFieldReads || options.logFieldWrites)) return unchanged;
        boolean isConstructor = "<init>".equals(method.name);
        int localsLine = -1;
        int locals = -1;
        int entryAt = -1;
        int constructorAt = -1;
        int constructorCalls = 0;
        boolean constructorPrefixSafe = true;
        int annotationDepth = 0;
        boolean payload = false;
        Set<String> handlerLabels = new HashSet<>();
        for (String line : block) {
            String code = codePart(line);
            if (code.startsWith(".catch")) {
                int colon = code.lastIndexOf(':');
                if (colon >= 0) handlerLabels.add(code.substring(colon).trim());
            }
        }
        Set<String> labels = new HashSet<>();
        List<Integer> returns = new ArrayList<>();
        List<FieldAccess> fields = new ArrayList<>();
        List<String> registerCode = new ArrayList<>();
        Map<String, Integer> labelLines = new LinkedHashMap<>();
        List<ConditionalBranch> branches = new ArrayList<>();
        int[] widths = new int[block.size()];
        for (int i = 1; i < block.size() - 1; i++) {
            String trimmed = block.get(i).trim();
            String code = codePart(trimmed);
            if (code.startsWith(".annotation ") || code.contains(".subannotation ")) {
                annotationDepth++;
            }
            if (annotationDepth > 0) {
                if (code.startsWith(".end annotation") || code.startsWith(".end subannotation")) {
                    annotationDepth--;
                }
                continue;
            }
            if (trimmed.startsWith(".locals ")) {
                localsLine = i;
                locals = parseInt(code.substring(".locals ".length()).trim(), -1);
            } else if (trimmed.startsWith(".registers ")) {
                return skipped(method, ".registers directive is unsupported");
            }
            boolean payloadStart = code.startsWith(".array-data") || code.startsWith(".packed-switch")
                    || code.startsWith(".sparse-switch");
            if (payloadStart) {
                payload = true;
                widths[i] = 5; // At most four header units plus one alignment nop.
            }
            if (payload) {
                if (code.startsWith(".end array-data") || code.startsWith(".end packed-switch")
                        || code.startsWith(".end sparse-switch")) payload = false;
                else if (!payloadStart && !code.isEmpty()) widths[i] = 4; // At most an 8-byte element.
                continue;
            }
            registerCode.add(code);
            if (code.startsWith(":")) {
                if (entryAt < 0) entryAt = i;
                labels.add(code);
                labelLines.put(code, i);
            } else if (isInstructionLine(code)) {
                widths[i] = maximumInstructionWidth(code);
                if (code.startsWith("if-")) {
                    int target = code.lastIndexOf(':');
                    branches.add(new ConditionalBranch(i, target < 0 ? "" : code.substring(target).trim()));
                }
                if (entryAt < 0) entryAt = i;
                boolean handlerEntry = !Collections.disjoint(labels, handlerLabels);
                if (isReturn(code) && !handlerEntry) returns.add(i);
                // Parsing a field access per instruction is wasted work when
                // both field logging switches are off (the default).
                FieldAccess access = (options.logFieldReads || options.logFieldWrites)
                        ? parseFieldAccess(trimmed, i) : null;
                if (access != null && (access.read ? options.logFieldReads : options.logFieldWrites)) {
                    fields.add(access);
                }
                if (isConstructor) {
                    Matcher call = CONSTRUCTOR_CALL.matcher(code);
                    if (call.find() && (call.group(2).equals(owner) || call.group(2).equals(superType))
                            && call.group(1).trim().split("\\s*(?:,|\\.\\.)\\s*")[0].equals("p0")) {
                        constructorAt = i;
                        constructorCalls++;
                    } else if (constructorAt < 0) {
                        String op = code.split("\\s+", 2)[0];
                        if (op.startsWith("if-") || op.startsWith("goto") || op.endsWith("-switch")
                                || isReturn(code) || op.equals("move-exception")) {
                            constructorPrefixSafe = false;
                        }
                        Matcher operands = REGISTER.matcher(code);
                        while (operands.find()) {
                            if (operands.group().equals("p0")) constructorPrefixSafe = false;
                        }
                    }
                }
                labels.clear();
            }
        }
        if (localsLine < 0 || entryAt < 0) return unchanged;
        boolean entry = options.logEntry;
        boolean exit = options.logExit && !returns.isEmpty();
        if (!entry && !exit && fields.isEmpty()) return unchanged;
        if ("<init>".equals(method.name)) {
            if (constructorCalls != 1) return skipped(method, "requires one direct p0 super/this constructor call");
            entryAt = constructorAt + 1;
            for (FieldAccess access : fields) {
                if (access.at <= constructorAt) return skipped(method, "field logging before this is initialized");
            }
            // Track only actual instructions, excluding annotations/payloads.
            if (!constructorPrefixSafe) {
                return skipped(method, "control flow or this use/alias before direct initialization is unsupported");
            }
            for (String line : block.subList(1, constructorAt)) {
                if (codePart(line).startsWith(".catch")) {
                    return skipped(method, "exception handler before this initialization is unsupported");
                }
            }
        }
        int entryExtra = entry ? 2 : 0;
        boolean staticMethod = (methodFlags & 0x0008) != 0;
        List<Param> params = parameters(method.descriptor, staticMethod);
        boolean logArgs = entry && options.logArguments && !params.isEmpty();
        int argExtra = logArgs ? 4 : 0;
        char returnType = returnType(method.descriptor);
        String returnDesc = returnDescriptor(method.descriptor);
        boolean logReturn = exit && options.logReturnValues && returnType != 'V';
        int exitExtra = exit ? (logReturn ? 4 : 2) : 0;
        int fieldExtra = fields.isEmpty() ? 0 : 4;
        int totalExtra = entryExtra + argExtra + exitExtra + fieldExtra;
        int tailWords = fieldExtra > 0 ? 4
                : exitExtra > 0 ? (exitExtra == 4 ? 4 : 2)
                : argExtra > 0 ? 4 : entryExtra;
        String unsafe = unsafeRegisters(registerCode, methodFlags, method.descriptor, locals,
                totalExtra, tailWords);
        if (unsafe != null) return skipped(method, unsafe);
        int fieldBase = locals + entryExtra + argExtra + exitExtra;
        List<Insertion> inserts = new ArrayList<>();
        for (FieldAccess access : fields) {
            inserts.add(new Insertion(access.at, 2,
                    valueLines(fieldBase, tag, access.message, access.type, access.register)));
        }
        if (exit) {
            String exitMessage = "->" + method.name + "(" + prettyParams(method.descriptor) + ")";
            for (int at : returns) {
                List<String> lines;
                String operand = logReturn ? returnOperand(codePart(block.get(at))) : null;
                if (logReturn && operand != null) {
                    lines = valueLines(locals + entryExtra + argExtra, tag,
                            exitMessage + " return=", returnDesc, operand);
                } else {
                    lines = injectionLines(locals + entryExtra + argExtra, tag,
                            exitMessage + " exit");
                }
                inserts.add(new Insertion(at, 1, lines));
            }
        }
        if (entry) {
            List<String> lines = new ArrayList<>(injectionLines(locals, tag, method.name,
                    method.descriptor));
            if (logArgs) {
                String prefix = "->" + method.name + "(" + prettyParams(method.descriptor) + ")";
                int argBase = locals + entryExtra;
                for (int index = 0; index < params.size(); index++) {
                    Param param = params.get(index);
                    lines.addAll(valueLines(argBase, tag,
                            prefix + " arg" + index + "=", param.type, "p" + param.register));
                }
            }
            inserts.add(new Insertion(entryAt, 3, lines));
        }
        unsafe = unsafeBranches(widths, labelLines, branches, inserts);
        if (unsafe != null) return skipped(method, unsafe);
        block.set(localsLine, "    .locals " + (locals + totalExtra));
        // Apply bottom-up; at a shared index entry precedes field, then exit.
        inserts.sort(Comparator.comparingInt((Insertion i) -> i.at).reversed()
                .thenComparingInt(i -> i.order));
        for (Insertion insert : inserts) block.addAll(insert.at, insert.lines);
        return new Patch(entry ? 1 : 0, exit ? returns.size() : 0, fields.size(), 1, List.of());
    }

    private static Patch skipped(MethodHeader method, String reason) {
        return new Patch(0, 0, 0, 0, List.of(method.descriptor + ": " + reason));
    }

    private static Map<String, Integer> instructionWidths() {
        Map<String, Integer> widths = new LinkedHashMap<>();
        for (Opcode opcode : Opcode.values()) {
            if (opcode.format.size > 0) widths.put(opcode.name, opcode.format.size / 2);
        }
        return widths;
    }

    private static int maximumInstructionWidth(String code) {
        String op = code.split("\\s+", 2)[0];
        // Assembly/merge can widen gotos and string indexes. Budget their largest forms
        // so a later widening cannot invalidate a conditional that passed this check.
        if (op.startsWith("goto") || op.equals("const-string")) return 3;
        return INSTRUCTION_WIDTHS.getOrDefault(op, 65536);
    }

    /** Prove each conditional fits before changing any text; Smali only widens gotos. */
    private static String unsafeBranches(int[] widths, Map<String, Integer> labels,
                                         List<ConditionalBranch> branches, List<Insertion> inserts) {
        if (branches.isEmpty()) return null;
        long[] addresses = new long[widths.length];
        for (Insertion insert : inserts) {
            for (String line : insert.lines) addresses[insert.at] += maximumInstructionWidth(codePart(line));
        }
        long address = 0;
        for (int i = 0; i < widths.length; i++) {
            address += addresses[i]; // Insertions precede the original line, including labels.
            addresses[i] = address;
            address += widths[i];
        }
        for (ConditionalBranch branch : branches) {
            Integer target = labels.get(branch.target);
            if (target == null) return "conditional branch target is unsupported";
            long offset = addresses[target] - addresses[branch.at];
            if (offset < Short.MIN_VALUE || offset > Short.MAX_VALUE) {
                return "conditional branch may exceed signed 16-bit offset (branch rewriting unsupported)";
            }
        }
        return null;
    }

    /** No opcode rewriting: reject shapes whose original operands could change meaning/width. */
    private static String unsafeRegisters(List<String> code, int methodFlags, String descriptor,
                                          int locals, int extra, int tailWords) {
        int params = parameterWords(descriptor, (methodFlags & 0x0008) != 0);
        if (locals < 0 || params < 0 || (long) locals + extra + params > 0xFFFF) {
            return "DEX register count would exceed 65535";
        }
        // The combined scratch area is a sequence of 2- or 4-word windows. The
        // last window's first 8-bit destination is its const/move target:
        // base+1 for a plain window, base+2 for a typed-value window. A wide
        // copy's implicit high word may be v256; its explicit start must not.
        if (extra > 0) {
            int lastDestination = locals + extra - tailWords + (tailWords == 4 ? 2 : 1);
            if (lastDestination > 255) {
                return "injected const-string/jumbo or move/from16 destination would exceed v255";
            }
        }
        // Conservatively keep every shifted parameter in the 4-bit register bank.
        // This covers non-range invokes, iget/iput, const/4, if-* and move alike.
        if (params > 0 && locals + extra + params > 16) {
            return "shifted parameter registers would exceed v15 (opcode rewriting unsupported)";
        }
        for (String line : code) {
            Matcher registers = REGISTER.matcher(line);
            boolean localRange = false;
            boolean paramRange = false;
            String op = line.split("\\s+", 2)[0];
            boolean wide = op.contains("wide") || op.contains("long") || op.contains("double")
                    || (op.startsWith("invoke-") && (line.indexOf('J') >= 0 || line.indexOf('D') >= 0))
                    || (op.equals(".local") && line.matches(".*:\\s*[JD](?:\\s*,.*)?"));
            while (registers.find()) {
                int index = parseInt(registers.group(2), Integer.MAX_VALUE);
                if ("v".equals(registers.group(1))) {
                    if (index >= locals || (params > 0 && wide && index == locals - 1)) {
                        return "explicit v register aliases the original parameter window";
                    }
                    localRange = true;
                } else {
                    if (index >= params) return "parameter register is outside the method signature";
                    paramRange = true;
                }
            }
            if (op.endsWith("/range") && localRange && paramRange) {
                return "register range crosses the locals/parameters boundary";
            }
        }
        return null;
    }

    private static int parameterWords(String descriptor, boolean isStatic) {
        String params = paramDescriptors(descriptor);
        int words = isStatic ? 0 : 1;
        for (int i = 0; i < params.length(); i++) {
            boolean array = false;
            while (i < params.length() && params.charAt(i) == '[') {
                array = true;
                i++;
            }
            if (i >= params.length()) return -1;
            char type = params.charAt(i);
            if (type == 'L') {
                i = params.indexOf(';', i);
                if (i < 0) return -1;
            } else if ("ZBSCIJFD".indexOf(type) < 0) {
                return -1;
            }
            words += !array && (type == 'J' || type == 'D') ? 2 : 1;
        }
        return words;
    }

    /** Parameters in call order with their {@code pN} register (receiver excluded). */
    private static List<Param> parameters(String descriptor, boolean isStatic) {
        String params = paramDescriptors(descriptor);
        List<Param> out = new ArrayList<>();
        int register = isStatic ? 0 : 1;
        for (int i = 0; i < params.length(); i++) {
            int start = i;
            boolean array = false;
            while (i < params.length() && params.charAt(i) == '[') {
                array = true;
                i++;
            }
            if (i >= params.length()) return out;
            char type = params.charAt(i);
            if (type == 'L') {
                i = params.indexOf(';', i);
                if (i < 0) return out;
            } else if ("ZBSCIJFD".indexOf(type) < 0) {
                return out;
            }
            out.add(new Param(params.substring(start, i + 1), register));
            register += !array && (type == 'J' || type == 'D') ? 2 : 1;
        }
        return out;
    }

    private static String returnDescriptor(String descriptor) {
        int close = descriptor.indexOf(')');
        return close < 0 || close + 1 >= descriptor.length()
                ? "V" : descriptor.substring(close + 1);
    }

    private static char returnType(String descriptor) {
        String type = returnDescriptor(descriptor);
        return type.isEmpty() ? 'V' : type.charAt(0);
    }

    /** Register operand of a return instruction, or null for {@code return-void}. */
    private static String returnOperand(String code) {
        String[] parts = code.split("\\s+");
        if (parts.length < 2 || "return-void".equals(parts[0])) return null;
        if (!parts[0].startsWith("return")) return null;
        return parts[1].trim();
    }

    /** Strip comments and quoted literals before inspecting register operands. */
    private static String codePart(String line) {
        StringBuilder code = new StringBuilder();
        boolean quoted = false;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == quote) quoted = false;
            } else if (c == '#') {
                break;
            } else if (c == '"' || c == '\'') {
                quoted = true;
                quote = c;
                code.append(' ');
            } else {
                code.append(c);
            }
        }
        return code.toString().trim();
    }

    private static String[] directiveTypes(String[] lines) {
        String owner = "";
        String superType = "";
        boolean foundOwner = false;
        boolean foundSuper = false;
        for (String line : lines) {
            String code = codePart(line);
            if (!foundOwner && code.startsWith(".class ")) {
                owner = lastToken(code);
                foundOwner = true;
            } else if (!foundSuper && code.startsWith(".super ")) {
                superType = lastToken(code);
                foundSuper = true;
            }
            if (foundOwner && foundSuper) break;
        }
        return new String[]{owner, superType};
    }

    private static String lastToken(String code) {
        String[] parts = code.split("\\s+");
        return parts[parts.length - 1];
    }

    /**
     * Parses a field access instruction and records where its log block goes.
     * Reads insert after the access (destination is live), writes insert before
     * it (value is live). Instructions inside array payloads never match.
     */
    private static FieldAccess parseFieldAccess(String trimmed, int index) {
        int comment = trimmed.indexOf('#');
        String code = comment >= 0 ? trimmed.substring(0, comment).trim() : trimmed;
        String[] parts = code.split("\\s+");
        if (parts.length < 2) return null;
        String op = parts[0];
        boolean read;
        if (op.startsWith("iget") || op.startsWith("sget")) {
            read = true;
        } else if (op.startsWith("iput") || op.startsWith("sput")) {
            read = false;
        } else {
            return null;
        }

        String register = null;
        String reference = null;
        for (int i = 1; i < parts.length; i++) {
            String token = parts[i];
            if (token.endsWith(",")) token = token.substring(0, token.length() - 1);
            if (token.isEmpty()) continue;
            if (token.startsWith("L") && token.contains("->")) {
                reference = token;
                break;
            }
            if (register == null && (token.startsWith("v") || token.startsWith("p"))) {
                register = token;
            }
        }
        if (register == null || reference == null) return null;

        int arrow = reference.indexOf("->");
        int colon = reference.lastIndexOf(':');
        int semi = reference.indexOf(';');
        if (arrow <= 1 || colon <= arrow + 2 || semi <= 0 || semi > colon) return null;
        String owner = reference.substring(1, semi).replace('/', '.');
        String name = reference.substring(arrow + 2, colon);
        String type = reference.substring(colon + 1).trim();
        if (name.isEmpty() || type.isEmpty()) return null;

        String message = "field " + owner + "." + name + ":" + prettyType(type) + " = ";
        return new FieldAccess(read, read ? index + 1 : index, register, message, type);
    }

    /**
     * Emits a scratch-window value log: tag, message prefix, typed copy from the
     * source register, then the matching helper call. Wide values use two words.
     */
    private static List<String> valueLines(int base, String tag, String message,
                                           String type, String source) {
        boolean wide = "J".equals(type) || "D".equals(type);
        boolean object = type.startsWith("L") || type.startsWith("[");
        List<String> lines = new ArrayList<>(4);
        lines.add("    const-string/jumbo v" + base + ", \"" + escape(tag) + "\"");
        lines.add("    const-string/jumbo v" + (base + 1) + ", \""
                + escape(message) + "\"");
        if (wide) {
            lines.add("    move-wide/from16 v" + (base + 2) + ", " + source);
            lines.add("    invoke-static/range {v" + base + " .. v" + (base + 3) + "}, "
                    + HELPER_TYPE + "->" + ("D".equals(type) ? "x" : "j")
                    + "(Ljava/lang/String;Ljava/lang/String;" + type + ")V");
        } else if (object) {
            lines.add("    move-object/from16 v" + (base + 2) + ", " + source);
            lines.add("    invoke-static/range {v" + base + " .. v" + (base + 2) + "}, "
                    + HELPER_TYPE + "->l(Ljava/lang/String;Ljava/lang/String;"
                    + "Ljava/lang/Object;)V");
        } else {
            lines.add("    move/from16 v" + (base + 2) + ", " + source);
            lines.add("    invoke-static/range {v" + base + " .. v" + (base + 2) + "}, "
                    + HELPER_TYPE + "->" + ("F".equals(type) ? "f" : "i")
                    + "(Ljava/lang/String;Ljava/lang/String;"
                    + ("F".equals(type) ? "F" : "I") + ")V");
        }
        return lines;
    }

    private static String prettyType(String desc) {
        int arrays = 0;
        int i = 0;
        while (i < desc.length() && desc.charAt(i) == '[') {
            arrays++;
            i++;
        }
        String base;
        if (i < desc.length() && desc.charAt(i) == 'L' && desc.endsWith(";")) {
            base = desc.substring(i + 1, desc.length() - 1)
                    .replace('/', '.').replace('$', '.');
        } else if (i < desc.length()) {
            base = primitiveName(desc.charAt(i));
        } else {
            base = desc;
        }
        StringBuilder out = new StringBuilder(base);
        for (int a = 0; a < arrays; a++) out.append("[]");
        return out.toString();
    }

    private static boolean isReturn(String trimmed) {
        return "return".equals(trimmed) || trimmed.startsWith("return ")
                || trimmed.startsWith("return-");
    }

    /** methods counts entry logs; touchedMethods counts every instrumented method once. */
    record Patch(int methods, int returns, int fields, int touchedMethods, List<String> skipped) {
        boolean changed() {
            return methods > 0 || returns > 0 || fields > 0;
        }
    }

    private record Insertion(int at, int order, List<String> lines) {
    }

    private record ConditionalBranch(int at, String target) {
    }

    private record FieldAccess(boolean read, int at, String register,
                               String message, String type) {
    }

    private record Param(String type, int register) {
    }

    private static int flagsOf(String methodHeader) {
        if (methodHeader == null) return 0;
        int flags = 0;
        // Access flags are whole tokens before the name(descriptor) token;
        // substring matching would false-positive on names like bridgeWork.
        for (String token : methodHeader.trim().split("\\s+")) {
            if (token.contains("(")) break;
            if (token.equals("synthetic")) flags |= 0x1000;
            else if (token.equals("bridge")) flags |= 0x0040;
            else if (token.equals("static")) flags |= 0x0008;
        }
        return flags;
    }

    private static boolean isInstructionLine(String trimmed) {
        if (trimmed.isEmpty()) return false;
        char c = trimmed.charAt(0);
        if (c == '.' || c == ':' || c == '#') return false;
        return true;
    }

    private record MethodHeader(String name, String descriptor) {
    }

    private static MethodHeader parseMethodHeader(String header) {
        if (header == null) return null;
        String[] parts = header.split("\\s+");
        String descriptor = null;
        for (int i = parts.length - 1; i >= 0; i--) {
            if (parts[i].contains("(")) {
                descriptor = parts[i];
                break;
            }
        }
        if (descriptor == null) return null;
        int paren = descriptor.indexOf('(');
        if (paren <= 0) return null;
        return new MethodHeader(descriptor.substring(0, paren), descriptor);
    }

    private static String paramDescriptors(String descriptor) {
        int open = descriptor.indexOf('(');
        int close = descriptor.indexOf(')', open < 0 ? 0 : open + 1);
        if (open < 0 || close < open) return "";
        return descriptor.substring(open + 1, close);
    }

    private static boolean hasMarker(List<String> block) {
        for (String line : block) {
            if (line.contains(HELPER_MARKER)) return true;
        }
        return false;
    }

    private static List<String> injectionLines(int firstRegister, String tag,
                                               String methodName, String methodDesc) {
        return injectionLines(firstRegister, tag,
                "->" + methodName + "(" + prettyParams(methodDesc) + ")");
    }

    private static List<String> injectionLines(int firstRegister, String tag, String message) {
        List<String> lines = new ArrayList<>(3);
        lines.add("    const-string/jumbo v" + firstRegister + ", \""
                + escape(tag) + "\"");
        lines.add("    const-string/jumbo v" + (firstRegister + 1) + ", \""
                + escape(message) + "\"");
        lines.add("    invoke-static/range {v" + firstRegister + " .. v"
                + (firstRegister + 1) + "}, " + HELPER_TYPE
                + "->d(Ljava/lang/String;Ljava/lang/String;)V");
        return lines;
    }

    private static String classNameOf(File file, String content) {
        int idx = content.indexOf(".class ");
        if (idx >= 0) {
            int end = content.indexOf('\n', idx);
            String line = end < 0 ? content.substring(idx) : content.substring(idx, end);
            String[] parts = line.trim().split("\\s+");
            for (int i = parts.length - 1; i >= 0; i--) {
                String last = parts[i];
                if (last.startsWith("L") && last.endsWith(";")) {
                    return last.substring(1, last.length() - 1).replace('/', '.');
                }
            }
        }
        String path = file.getPath().replace('\\', '/');
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        return name.endsWith(".smali")
                ? name.substring(0, name.length() - ".smali".length()) : name;
    }

    private static String logTag(String className) {
        String simple = className;
        int dot = simple.lastIndexOf('.');
        if (dot >= 0) simple = simple.substring(dot + 1);
        String tag = "MP/" + simple;
        return tag.length() > 23 ? tag.substring(0, 23) : tag;
    }

    private static String prettyParams(String methodDesc) {
        String params = paramDescriptors(methodDesc == null ? "" : methodDesc);
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < params.length()) {
            int arrays = 0;
            while (i < params.length() && params.charAt(i) == '[') {
                arrays++;
                i++;
            }
            if (i >= params.length()) break;
            char c = params.charAt(i);
            String type;
            if (c == 'L') {
                int semi = params.indexOf(';', i);
                if (semi < 0) break;
                type = params.substring(i + 1, semi).replace('/', '.').replace('$', '.');
                i = semi + 1;
            } else {
                type = primitiveName(c);
                i++;
            }
            StringBuilder sb = new StringBuilder(type);
            for (int a = 0; a < arrays; a++) sb.append("[]");
            out.add(sb.toString());
        }
        return String.join(", ", out);
    }

    private static String primitiveName(char c) {
        switch (c) {
            case 'I': return "int";
            case 'J': return "long";
            case 'Z': return "boolean";
            case 'B': return "byte";
            case 'C': return "char";
            case 'S': return "short";
            case 'F': return "float";
            case 'D': return "double";
            case 'V': return "void";
            default: return String.valueOf(c);
        }
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }


    private static void writeBytes(File file, byte[] bytes) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(bytes);
        }
    }

    private static void log(APKLogger logger, String message) {
        if (logger != null) logger.logMessage(message);
    }

    private static boolean isCancelled(TransferControl control) {
        // A stale interrupt flag on a pooled thread must not cancel work
        // that has no control token. Only honour the flag with a control.
        return control != null && (control.isCancelled() || Thread.currentThread().isInterrupted());
    }

    private static void checkCancelled(TransferControl control) throws TransferCancelledException {
        if (isCancelled(control)) throw new TransferCancelledException();
    }
}
