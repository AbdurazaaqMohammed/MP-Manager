package io.github.abdurazaaqmohammed.re.apk.loginjection;

import com.android.tools.smali.dexlib2.Format;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.builder.BuilderDebugItem;
import com.android.tools.smali.dexlib2.builder.BuilderInstruction;
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction;
import com.android.tools.smali.dexlib2.builder.BuilderTryBlock;
import com.android.tools.smali.dexlib2.builder.Label;
import com.android.tools.smali.dexlib2.builder.MethodLocation;
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.builder.debug.BuilderEndLocal;
import com.android.tools.smali.dexlib2.builder.debug.BuilderRestartLocal;
import com.android.tools.smali.dexlib2.builder.debug.BuilderStartLocal;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderArrayPayload;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction12x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction20bc;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction20t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21ih;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21lh;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21s;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22b;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22cs;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22s;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction23x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction30t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31i;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31t;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction32x;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35mi;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35ms;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rmi;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rms;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction45cc;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction4rcc;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction51l;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderPackedSwitchPayload;
import com.android.tools.smali.dexlib2.builder.instruction.BuilderSparseSwitchPayload;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction11x;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction21c;
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction22c;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.reandroid.apk.APKLogger;
import com.reandroid.arsc.chunk.xml.AndroidManifestBlock;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;

import org.apache.commons.io.FilenameUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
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
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import io.github.abdurazaaqmohammed.re.apk.FastDexPatch;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Injects entry, exit and field-access logging calls into an APK's DEX files.
 *
 * <p>Methods are rewritten directly in memory with dexlib2
 * {@link MutableMethodImplementation} and serialized through {@link DexPool}.
 * No Smali text is written or parsed, so try/catch ranges, goto widening and
 * string-reference encoding are recomputed by the builder and the writer.
 * Untouched classes are interned into the pool unchanged. Only the single
 * {@code AutoLog} helper class is built, once, for the first patched DEX.</p>
 *
 * <p>Each selected method receives a call at entry:</p>
 * <pre>
 *   const-string/jumbo vX, "MP/ClassName"
 *   const-string/jumbo vY, "-&gt;method(int, java.lang.String)"
 *   invoke-static/range {vX .. vY}, Lmpmanager/inject/AutoLog;-&gt;d(...)V
 * </pre>
 *
 * <p>Register growth is kept small. One shared scratch window of two registers
 * holds the tag and message for every site. Typed value sites (parameters,
 * return values and field accesses) call the overloaded helpers directly on
 * the existing source register with {@code invoke-static} when every operand
 * fits in v0-v15. A site that cannot use the direct form copies its value
 * into the two extra scratch registers and uses {@code invoke-static/range};
 * only then does the window grow to four registers. Adding scratch registers
 * shifts the parameter window, so every original register operand at or above
 * the old locals count is shifted by the same amount. Operands are widened
 * when a wider encoding exists ({@code move/from16}, {@code const/16},
 * invoke-range forms); a method that needs an encoding that does not exist is
 * left unchanged and counted as skipped.</p>
 *
 * <p>The helper class is built in memory, so the output APK has no runtime
 * dependency on MP Manager; the helpers wrap {@code android.util.Log}.</p>
 */
public final class LogInjector {

    public static final String HELPER_TYPE = "Lmpmanager/inject/AutoLog;";
    public static final String OUTPUT_FILE_AND_LOGCAT = "both";
    public static final String OUTPUT_FILE_ONLY = "file";
    public static final String OUTPUT_LOGCAT_ONLY = "logcat";
    public static final String DEFAULT_LOG_PATH = "[SDCARD]/Download/MP_Logs/[PACKAGE]_[TIME].log";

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

    private static final int FLAG_STATIC = 0x0008;
    private static final int FLAG_BRIDGE = 0x0040;
    private static final int FLAG_SYNTHETIC = 0x1000;

    private LogInjector() {
    }

    /** Receives overall progress counts from scan and inject operations. */
    public interface ProgressReporter {
        /** Reports completed units out of total units. Calls can come from worker threads. */
        void onProgress(int done, int total);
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
        /** Output target: {@link #OUTPUT_FILE_AND_LOGCAT}, {@link #OUTPUT_FILE_ONLY} or {@link #OUTPUT_LOGCAT_ONLY}. */
        public String outputMode = OUTPUT_FILE_AND_LOGCAT;
        /** Target file path template supporting [SDCARD], [PACKAGE] and [TIME]. */
        public String logFilePath = DEFAULT_LOG_PATH;
        /** Resolved APK application package name, used for [PACKAGE] placeholders. */
        public String packageName = "";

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
            o.outputMode = outputMode;
            o.logFilePath = logFilePath;
            o.packageName = packageName;
            return o;
        }
    }

    public static String normalizeOutputMode(String mode) {
        if (OUTPUT_FILE_ONLY.equals(mode) || OUTPUT_LOGCAT_ONLY.equals(mode)) {
            return mode;
        }
        return OUTPUT_FILE_AND_LOGCAT;
    }

    public static String normalizeLogPath(String pathTemplate) {
        if (pathTemplate == null || pathTemplate.trim().isEmpty()) {
            return DEFAULT_LOG_PATH;
        }
        return pathTemplate.trim();
    }

    static String sanitizePackageName(String pkg) {
        if (pkg == null) return "app";
        String cleaned = pkg.trim().replaceAll("[^a-zA-Z0-9._-]", "_");
        while (cleaned.startsWith(".")) cleaned = cleaned.substring(1);
        return cleaned.isEmpty() ? "app" : cleaned;
    }

    public static String previewLogPath(String template, String pkg) {
        String normalized = normalizeLogPath(template);
        String resolvedPkg = sanitizePackageName(pkg);
        return normalized
                .replace("[SDCARD]", "/sdcard")
                .replace("[PACKAGE]", resolvedPkg)
                .replace("[TIME]", "<timestamp>")
                .replace('\\', '/')
                .replace("//", "/");
    }

    public static String previewFallbackPath(String pkg) {
        return "/sdcard/Android/data/" + sanitizePackageName(pkg) + "/files/mp_logs/<timestamp>.log";
    }

    /** Returns a directory path when the resolved path contains a timestamp placeholder. */
    public static String copyableLogPath(String resolvedPath) {
        if (resolvedPath == null) return "";
        if (resolvedPath.contains("<timestamp>")) {
            int slash = resolvedPath.lastIndexOf('/');
            if (slash > 0) return resolvedPath.substring(0, slash);
        }
        return resolvedPath;
    }

    public static final class ScanResult {
        public int dexFiles;
        public int classes;
        public int methods;
        /** APK package name from AndroidManifest.xml, if readable. */
        public String packageName = "";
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
        /** Resolved primary log file path pattern when file logging is active; null otherwise. */
        public String resolvedLogPath;
        /** Resolved Android 11+ app-private fallback log path when file logging is active. */
        public String fallbackLogPath;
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
        // One ZipFile for the whole pass: reopening the APK per DEX entry pays
        // the central-directory parse once per file.
        try (ZipFile zip = new ZipFile(apk)) {
            result.packageName = readPackageName(zip);
            Map<String, FileHeader> headers = dexHeaders(zip);
            result.dexFiles = headers.size();
            int totalDex = headers.size();
            int dexIndex = 0;
            for (Map.Entry<String, FileHeader> dexEntry : headers.entrySet()) {
                String entry = dexEntry.getKey();
                byte[] bytes = readDex(zip, dexEntry.getValue());
                DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), bytes);
                boolean mayReferenceHelper = dexMayReferenceHelper(dex);
                Set<? extends ClassDef> classes = dex.getClasses();
                int totalClasses = classes.size();
                int scannedClasses = 0;
                Set<String> descriptors = new LinkedHashSet<>();
                for (ClassDef classDef : classes) {
                    scannedClasses++;
                    if (shouldConsiderClass(classDef, options)) {
                        int count = countEligibleMethods(classDef, options, mayReferenceHelper);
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
        ZipFile zip = null;
        try {
            // One ZipFile for the whole pass: reopening the APK per DEX entry
            // pays the central-directory parse once per file.
            zip = new ZipFile(inputApk);
            String rawPkg = opts.packageName != null && !opts.packageName.trim().isEmpty()
                    ? opts.packageName
                    : readPackageName(zip);
            String pkg = rawPkg.trim().isEmpty()
                    ? sanitizePackageName(FilenameUtils.getBaseName(inputApk.getName()))
                    : sanitizePackageName(rawPkg);
            opts.packageName = pkg;
            opts.outputMode = normalizeOutputMode(opts.outputMode);
            opts.logFilePath = normalizeLogPath(opts.logFilePath);
            ClassDef helperClass = OUTPUT_LOGCAT_ONLY.equals(opts.outputMode)
                    ? buildHelper(opts)
                    : AutoLogHelperTemplate.build(opts.logLevel,
                            OUTPUT_FILE_AND_LOGCAT.equals(opts.outputMode),
                            opts.logFilePath, pkg, workDir);

            Map<String, FileHeader> headers = dexHeaders(zip);
            List<String> entries = new ArrayList<>(headers.keySet());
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
            // DEX files are processed by a bounded task pool. A byte semaphore
            // caps the total size of DEX files in flight, so peak memory stays
            // within a fraction of the heap limit. Low-memory hosts and small
            // APKs fall back to one DEX at a time through the same pipeline.
            int dexParallelism = dexParallelism(headers);
            long byteBudget = dexByteBudget();
            Semaphore bytePermits = new Semaphore((int) byteBudget);
            HelperSlot helperSlot = new HelperSlot();
            AtomicInteger successSeq = new AtomicInteger();
            DexContext context = new DexContext(opts, helperClass, control, tracker, workDir,
                    reuseSelection, reusableScan, helperSlot, successSeq,
                    dexParallelism == 1 ? 8 : 2, entries.size());
            ExecutorService dexExec = AppExecutors.cpu();
            List<Future<DexOutcome>> futures = new ArrayList<>(entries.size());
            try {
                int submitIndex = 0;
                for (String entry : entries) {
                    submitIndex++;
                    final int dexIndex = submitIndex;
                    final int dexSlot = dexIndex - 1;
                    checkCancelled(control);
                    long uncompressed = headers.get(entry).getUncompressedSize();
                    int permitBytes = (int) Math.min(Math.max(1L, uncompressed), byteBudget);
                    acquirePermits(bytePermits, permitBytes, control);
                    byte[] origBytes;
                    try {
                        origBytes = readDex(zip, headers.get(entry));
                    } catch (IOException | RuntimeException e) {
                        bytePermits.release(permitBytes);
                        throw e;
                    }
                    final byte[] taskBytes = origBytes;
                    futures.add(dexExec.submit(() -> {
                        try {
                            return processDex(entry, dexIndex, dexSlot, taskBytes, context);
                        } finally {
                            bytePermits.release(permitBytes);
                        }
                    }));
                }
            } catch (IOException | RuntimeException | Error e) {
                cancelAll(futures);
                awaitFutures(futures);
                throw e;
            }
            List<DexOutcome> outcomes = new ArrayList<>(futures.size());
            try {
                for (Future<DexOutcome> future : futures) {
                    outcomes.add(getDexOutcome(future, futures, control));
                }
            } finally {
                cancelAll(futures);
                awaitFutures(futures);
            }
            for (DexOutcome outcome : outcomes) {
                aggregateOutcome(outcome, result, replacements, logger, entries.size());
            }
            if (!replacements.isEmpty() && !helperSlot.isEmitted()) {
                emitHelperWithRedo(outcomes, headers, zip, result, replacements, logger, context);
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
            if (!OUTPUT_LOGCAT_ONLY.equals(opts.outputMode)) {
                result.resolvedLogPath = previewLogPath(opts.logFilePath, pkg);
                result.fallbackLogPath = previewFallbackPath(pkg);
            }
            log(logger, "wrote " + output.getName() + ": " + result.methodsPatched
                    + " methods in " + result.classesPatched + " classes; "
                    + result.methodsSkipped + " methods skipped by safety checks");
            return result;
        } finally {
            if (zip != null) {
                try {
                    zip.close();
                } catch (IOException ignored) {
                }
            }
            FileUtils.deleteTree(workDir, null);
        }
    }

    /** Shared state for the per-DEX pipeline in {@link #inject}. */
    private record DexContext(Options opts, ClassDef helperClass, TransferControl control,
                              ProgressTracker tracker, File workDir, boolean reuseSelection,
                              ScanResult reusableScan, HelperSlot helperSlot,
                              AtomicInteger successSeq, int innerPatchThreads, int totalDexes) {
    }

    /** Result of one DEX task. Counter fields aggregate only on pool success. */
    private static final class DexOutcome {
        final String entry;
        final int dexIndex;
        final int dexSlot;
        File mergedFile;
        int rewrittenClasses;
        int methods;
        int returns;
        int fields;
        int touched;
        int candidates;
        final List<String> skippedLogs = new ArrayList<>();
        boolean poolSucceeded;
        boolean overflowPreserved;
        // Retained only for the first successful DEX, for the helper redo path.
        DexBackedDexFile retainedDex;
        Map<String, ClassDef> retainedRewritten;
        int retainedApi;

        DexOutcome(String entry, int dexIndex, int dexSlot) {
            this.entry = entry;
            this.dexIndex = dexIndex;
            this.dexSlot = dexSlot;
        }
    }

    /**
     * Single claim slot for the helper class. Exactly one DEX task claims the
     * slot and interns a freshly built helper. A pool overflow releases the
     * claim so a later DEX can host the helper instead.
     */
    private static final class HelperSlot {
        private int state; // 0 none, 1 claimed, 2 emitted

        synchronized boolean claim() {
            if (state != 0) return false;
            state = 1;
            return true;
        }

        synchronized void emitted() {
            state = 2;
        }

        synchronized void release() {
            if (state == 1) state = 0;
        }

        synchronized boolean isEmitted() {
            return state == 2;
        }
    }

    private static int dexParallelism(Map<String, FileHeader> headers) {
        long maxMemory = Runtime.getRuntime().maxMemory();
        if (maxMemory != Long.MAX_VALUE && maxMemory < 384L * 1024 * 1024) return 1;
        if (Runtime.getRuntime().availableProcessors() < 2) return 1;
        long total = 0;
        for (FileHeader header : headers.values()) {
            if (header.getUncompressedSize() > 0) total += header.getUncompressedSize();
        }
        if (total < 8L * 1024 * 1024) return 1;
        return Math.min(3, Runtime.getRuntime().availableProcessors());
    }

    /** Cap on in-flight DEX bytes: a fraction of the heap limit, clamped. */
    private static long dexByteBudget() {
        long maxMemory = Runtime.getRuntime().maxMemory();
        long budget = maxMemory == Long.MAX_VALUE ? 64L * 1024 * 1024 : maxMemory / 12;
        return Math.max(16L * 1024 * 1024, Math.min(96L * 1024 * 1024, budget));
    }

    private static void acquirePermits(Semaphore permits, int count, TransferControl control)
            throws IOException {
        try {
            permits.acquire(count);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (control != null) throw new TransferCancelledException();
            throw new IOException("Interrupted while queueing DEX files", e);
        }
    }

    private static DexOutcome getDexOutcome(Future<DexOutcome> future, List<Future<DexOutcome>> futures,
                                            TransferControl control) throws Exception {
        try {
            return future.get();
        } catch (ExecutionException e) {
            cancelAll(futures);
            Throwable cause = e.getCause();
            if (cause instanceof Error) throw (Error) cause;
            if (cause instanceof Exception) throw (Exception) cause;
            throw e;
        } catch (CancellationException e) {
            cancelAll(futures);
            if (control != null) throw new TransferCancelledException();
            throw new IOException("DEX patching was cancelled", e);
        } catch (InterruptedException e) {
            cancelAll(futures);
            Thread.currentThread().interrupt();
            if (control != null) throw new TransferCancelledException();
            throw new IOException("Interrupted while patching DEX files", e);
        }
    }

    private static DexOutcome processDex(String entry, int dexIndex, int dexSlot, byte[] origBytes,
                                         DexContext context) throws Exception {
        Options opts = context.opts();
        TransferControl control = context.control();
        DexOutcome outcome = new DexOutcome(entry, dexIndex, dexSlot);
        DexBackedDexFile dex = new DexBackedDexFile(Opcodes.getDefault(), origBytes);
        int api = FastDexPatch.detectDexApi(origBytes, Math.min(8, origBytes.length));

        Set<String> descriptors = null;
        if (context.reuseSelection()) {
            descriptors = context.reusableScan().descriptorsByEntry.get(entry);
        }
        if (descriptors == null) {
            descriptors = new LinkedHashSet<>();
            boolean mayReferenceHelper = dexMayReferenceHelper(dex);
            Set<? extends ClassDef> allClasses = dex.getClasses();
            int totalClasses = allClasses.size();
            int scannedClasses = 0;
            for (ClassDef classDef : allClasses) {
                scannedClasses++;
                if (shouldConsiderClass(classDef, opts)
                        && countEligibleMethods(classDef, opts, mayReferenceHelper) > 0) {
                    descriptors.add(classDef.getType());
                }
                if (scannedClasses % 100 == 0) {
                    context.tracker().selection(dexSlot, scannedClasses, totalClasses);
                }
            }
            context.tracker().selection(dexSlot, totalClasses, totalClasses);
        }
        if (descriptors.isEmpty()) {
            context.tracker().dexDone(dexSlot);
            return outcome;
        }
        outcome.candidates = descriptors.size();

        Map<String, ClassDef> rewritten = new LinkedHashMap<>();
        List<ClassDef> candidates = new ArrayList<>();
        for (ClassDef classDef : dex.getClasses()) {
            if (descriptors.contains(classDef.getType())) candidates.add(classDef);
        }
        List<ClassPatch> classPatches = patchCandidates(candidates, opts, control,
                context.innerPatchThreads());
        int patchedCandidates = 0;
        for (int i = 0; i < candidates.size(); i++) {
            ClassDef classDef = candidates.get(i);
            ClassPatch classPatch = classPatches.get(i);
            Patch patch = classPatch.patch();
            outcome.methods += patch.methods();
            outcome.returns += patch.returns();
            outcome.fields += patch.fields();
            outcome.touched += patch.touchedMethods();
            for (String reason : patch.skipped()) {
                outcome.skippedLogs.add("skipped " + classDef.getType() + " " + reason);
            }
            if (classPatch.rewritten() != classDef) {
                rewritten.put(classDef.getType(), classPatch.rewritten());
            }
            patchedCandidates++;
            context.tracker().patch(dexSlot, patchedCandidates, descriptors.size());
        }
        if (rewritten.isEmpty()) {
            context.tracker().dexDone(dexSlot);
            return outcome;
        }

        checkCancelled(control);
        context.tracker().assembleStart(dexSlot);
        boolean claim = context.helperSlot().claim();
        byte[] merged;
        try {
            merged = writeDexPool(dex, rewritten, api, claim, context.helperClass(), opts);
        } catch (RuntimeException e) {
            if (claim) context.helperSlot().release();
            if (!isBranchOffsetOverflow(e)) throw e;
            outcome.overflowPreserved = true;
            context.tracker().dexDone(dexSlot);
            return outcome;
        }
        File mergedFile = new File(context.workDir(), "dex_" + dexIndex + ".merged");
        writeBytes(mergedFile, merged);
        outcome.mergedFile = mergedFile;
        outcome.poolSucceeded = true;
        outcome.rewrittenClasses = rewritten.size();
        if (claim) context.helperSlot().emitted();
        if (context.successSeq().getAndIncrement() == 0) {
            outcome.retainedDex = dex;
            outcome.retainedRewritten = rewritten;
            outcome.retainedApi = api;
        }
        context.tracker().dexDone(dexSlot);
        return outcome;
    }

    /** Interns one DEX into a fresh pool and writes it using the shared helper ClassDef. */
    private static byte[] writeDexPool(DexBackedDexFile dex, Map<String, ClassDef> rewritten,
                                       int api, boolean withHelper, ClassDef helperClass,
                                       Options opts) throws IOException {
        DexPool pool = new DexPool(Opcodes.forApi(api));
        for (ClassDef classDef : dex.getClasses()) {
            ClassDef replacement = rewritten.get(classDef.getType());
            pool.internClass(replacement != null ? replacement : classDef);
        }
        if (withHelper) pool.internClass(helperClass != null ? helperClass : buildHelper(opts));
        MemoryDataStore store = new MemoryDataStore();
        pool.writeTo(store);
        return Arrays.copyOf(store.getData(), store.getSize());
    }

    private static void aggregateOutcome(DexOutcome outcome, Result result,
                                         Map<String, File> replacements, APKLogger logger,
                                         int totalDexes) {
        if (outcome.candidates > 0) {
            log(logger, "dex " + outcome.dexIndex + "/" + totalDexes
                    + ": scanning " + outcome.candidates + " classes");
        }
        result.methodsSkipped += outcome.skippedLogs.size();
        for (String line : outcome.skippedLogs) log(logger, line);
        if (outcome.overflowPreserved) {
            result.methodsSkipped += outcome.touched;
            logOverflowPreserved(outcome, logger);
            return;
        }
        if (outcome.poolSucceeded) aggregateSuccess(outcome, result, replacements, logger);
    }

    private static void aggregateSuccess(DexOutcome outcome, Result result,
                                         Map<String, File> replacements, APKLogger logger) {
        replacements.put(outcome.entry, outcome.mergedFile);
        result.dexFilesPatched++;
        result.classesPatched += outcome.rewrittenClasses;
        result.methodsPatched += outcome.methods;
        result.returnSites += outcome.returns;
        result.fieldSites += outcome.fields;
        log(logger, "dex " + outcome.dexIndex + ": injected " + outcome.methods
                + " methods in " + outcome.rewrittenClasses + " classes"
                + (outcome.returns > 0 ? ", " + outcome.returns + " return sites" : "")
                + (outcome.fields > 0 ? ", " + outcome.fields + " field sites" : ""));
    }

    private static void logOverflowPreserved(DexOutcome outcome, APKLogger logger) {
        log(logger, "skipped " + outcome.entry + ": DEX serialization exceeds a signed 16-bit "
                + "branch offset; preserved original DEX, " + outcome.touched
                + " additional methods skipped");
    }

    /** Removes a counted replacement after its pool write overflowed on redo. */
    private static void dropReplacement(DexOutcome outcome, Result result,
                                        Map<String, File> replacements, APKLogger logger) {
        if (replacements.remove(outcome.entry) == null) return;
        result.dexFilesPatched--;
        result.classesPatched -= outcome.rewrittenClasses;
        result.methodsPatched -= outcome.methods;
        result.returnSites -= outcome.returns;
        result.fieldSites -= outcome.fields;
        result.methodsSkipped += outcome.touched;
        logOverflowPreserved(outcome, logger);
    }

    /**
     * Safety net for the helper claim: if the claiming DEX overflowed after
     * every other DEX already succeeded without the helper, rewrite a
     * successful DEX with the helper, then reprocess further successes in
     * entry order until one hosts it. Aborts the run when none can.
     */
    private static void emitHelperWithRedo(List<DexOutcome> outcomes,
                                           Map<String, FileHeader> headers, ZipFile zip,
                                           Result result, Map<String, File> replacements,
                                           APKLogger logger, DexContext context) throws Exception {
        for (DexOutcome outcome : outcomes) {
            if (outcome.retainedRewritten == null) continue;
            checkCancelled(context.control());
            try {
                byte[] merged = writeDexPool(outcome.retainedDex, outcome.retainedRewritten,
                        outcome.retainedApi, true, context.helperClass(), context.opts());
                writeBytes(outcome.mergedFile, merged);
                context.helperSlot().emitted();
                return;
            } catch (RuntimeException e) {
                if (!isBranchOffsetOverflow(e)) throw e;
                outcome.retainedRewritten = null;
                dropReplacement(outcome, result, replacements, logger);
                break;
            }
        }
        for (DexOutcome outcome : outcomes) {
            if (context.helperSlot().isEmitted()) return;
            if (!outcome.poolSucceeded || !replacements.containsKey(outcome.entry)) continue;
            checkCancelled(context.control());
            dropReplacement(outcome, result, replacements, logger);
            byte[] bytes = readDex(zip, headers.get(outcome.entry));
            DexOutcome fresh = processDex(outcome.entry, outcome.dexIndex, outcome.dexSlot,
                    bytes, context);
            if (fresh.poolSucceeded) {
                aggregateSuccess(fresh, result, replacements, logger);
            } else if (fresh.overflowPreserved) {
                result.methodsSkipped += fresh.touched;
                logOverflowPreserved(fresh, logger);
            }
        }
        if (!context.helperSlot().isEmitted()) {
            throw new IOException("No DEX file could host the log helper class "
                    + "after branch-offset overflow");
        }
    }

    /**
     * Patches candidate classes on a bounded pool. Each task owns one class;
     * the pool joins before this method returns, so callers can intern the
     * results into a DexPool safely.
     */
    private static List<ClassPatch> patchCandidates(List<ClassDef> candidates, Options opts,
                                                    TransferControl control, int maxThreads) throws Exception {
        List<ClassPatch> results = new ArrayList<>(candidates.size());
        int total = candidates.size();
        if (total == 0) return results;
        int threads = total <= 1 ? 1
                : Math.min(Math.max(1, maxThreads),
                        Math.min(Math.max(1, Runtime.getRuntime().availableProcessors()), total));
        List<Callable<ClassPatch>> tasks = new ArrayList<>(total);
        for (ClassDef classDef : candidates) {
            tasks.add(() -> {
                checkCancelled(control);
                try {
                    return patchClassDef(classDef, opts);
                } catch (RuntimeException e) {
                    throw new IOException("While patching " + classDef.getType()
                            + ": " + e, e);
                }
            });
        }
        if (threads <= 1) {
            for (Callable<ClassPatch> task : tasks) {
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
        List<Future<List<ClassPatch>>> futures = new ArrayList<>(threads);
        int chunkSize = (total + threads - 1) / threads;
        for (int start = 0; start < total; start += chunkSize) {
            final int from = start;
            final int to = Math.min(total, start + chunkSize);
            futures.add(AppExecutors.io().submit(() -> {
                List<ClassPatch> part = new ArrayList<>(to - from);
                for (int i = from; i < to; i++) part.add(tasks.get(i).call());
                return part;
            }));
        }
        try {
            for (Future<List<ClassPatch>> future : futures) {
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

    private static void cancelAll(List<? extends Future<?>> futures) {
        for (Future<?> future : futures) future.cancel(true);
    }

    private static void awaitFutures(List<? extends Future<?>> futures) {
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

        synchronized void patch(int dexSlot, int doneClasses, int totalClasses) {
            if (totalClasses <= 0) return;
            if (reusedSelection) phase(dexSlot, 0.0, 0.85, doneClasses, totalClasses);
            else phase(dexSlot, 0.15, 0.85, doneClasses, totalClasses);
        }

        synchronized void assembleStart(int dexSlot) {
            report(dexSlot, 0.85);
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

    private static boolean isBranchOffsetOverflow(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause.getMessage() != null
                    && cause.getMessage().contains("Offset must be in [-32768, 32767]")) {
                return true;
            }
        }
        return false;
    }

    /** DEX entry names to headers, sorted by DEX number. The zip stays open. */
    private static Map<String, FileHeader> dexHeaders(ZipFile zip) throws IOException {
        Map<String, FileHeader> headers = new LinkedHashMap<>();
        for (FileHeader header : zip.getFileHeaders()) {
            if (header == null || header.isDirectory()) continue;
            String name = header.getFileName();
            if (name != null && DEX_ENTRY.matcher(name).matches()) {
                headers.put(name, header);
            }
        }
        List<String> names = new ArrayList<>(headers.keySet());
        Collections.sort(names, Comparator.comparingInt(LogInjector::dexNumber));
        Map<String, FileHeader> sorted = new LinkedHashMap<>();
        for (String name : names) sorted.put(name, headers.get(name));
        return sorted;
    }

    private static byte[] readDex(ZipFile zip, FileHeader header) throws IOException {
        try (InputStream input = zip.getInputStream(header);
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] chunk = new byte[65536];
            int read;
            while ((read = input.read(chunk)) != -1) buffer.write(chunk, 0, read);
            return buffer.toByteArray();
        }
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

    /**
     * True when some method reference in this DEX can define the helper type.
     * Type ids are sorted by string in a valid DEX, so one binary search over
     * the type section replaces a full instruction decode of every method.
     * Any failure falls back to the expensive per-class check.
     */
    private static boolean dexMayReferenceHelper(DexBackedDexFile dex) {
        try {
            return Collections.binarySearch(dex.getTypeSection(), HELPER_TYPE) >= 0;
        } catch (RuntimeException e) {
            return true;
        }
    }

    private static int countEligibleMethods(ClassDef classDef, Options options,
                                            boolean mayReferenceHelper) {
        // Classes already referencing the helper were injected by an earlier
        // run; patchClassDef skips them wholesale, so scan and patch selection
        // must agree or the dialog summary overstates.
        if (mayReferenceHelper && classReferencesHelper(classDef)) return 0;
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
            if (methodReferencesHelper(implementation)) return true;
        }
        return false;
    }

    private static boolean methodReferencesHelper(MethodImplementation implementation) {
        for (Instruction instruction : implementation.getInstructions()) {
            if (!(instruction instanceof ReferenceInstruction)) continue;
            Reference reference = ((ReferenceInstruction) instruction).getReference();
            if (reference instanceof MethodReference
                    && HELPER_TYPE.equals(((MethodReference) reference).getDefiningClass())) {
                return true;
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
        if ((flags & FLAG_SYNTHETIC) != 0 && !options.includeSynthetic) return false;
        if ((flags & FLAG_BRIDGE) != 0 && !options.includeSynthetic) return false;
        return true;
    }

    /** methods counts entry logs; touchedMethods counts every instrumented method once. */
    record Patch(int methods, int returns, int fields, int touchedMethods, List<String> skipped) {
        boolean changed() {
            return methods > 0 || returns > 0 || fields > 0;
        }
    }

    record ClassPatch(ClassDef rewritten, Patch patch) {
    }

    private record MethodOutcome(Method method, Patch patch) {
    }

    private record FieldSite(int index, boolean read, int sourceRegister, String type, String message) {
    }

    private record TypedSource(int register, String type) {
    }

    /** Safety rejection: the method stays unchanged and the reason is reported. */
    private static final class SkipMethod extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final String reason;

        SkipMethod(String reason) {
            super(reason);
            this.reason = reason;
        }
    }

    /**
     * Rewrites every eligible method of one class in memory. Returns the
     * original class when nothing changed.
     */
    static ClassPatch patchClassDef(ClassDef classDef, Options options) {
        String tag = logTag(classDef.getType());
        int methods = 0;
        int returns = 0;
        int fields = 0;
        int touched = 0;
        List<String> skipped = new ArrayList<>();
        List<Method> direct = new ArrayList<>();
        List<Method> virtual = new ArrayList<>();
        for (Method method : classDef.getDirectMethods()) {
            MethodOutcome outcome = patchMethod(method, classDef, tag, options);
            direct.add(outcome.method());
            methods += outcome.patch().methods();
            returns += outcome.patch().returns();
            fields += outcome.patch().fields();
            touched += outcome.patch().touchedMethods();
            skipped.addAll(outcome.patch().skipped());
        }
        for (Method method : classDef.getVirtualMethods()) {
            MethodOutcome outcome = patchMethod(method, classDef, tag, options);
            virtual.add(outcome.method());
            methods += outcome.patch().methods();
            returns += outcome.patch().returns();
            fields += outcome.patch().fields();
            touched += outcome.patch().touchedMethods();
            skipped.addAll(outcome.patch().skipped());
        }
        Patch patch = new Patch(methods, returns, fields, touched, skipped);
        if (!patch.changed()) return new ClassPatch(classDef, patch);
        ClassDef rewritten = new ImmutableClassDef(
                classDef.getType(),
                classDef.getAccessFlags(),
                classDef.getSuperclass(),
                classDef.getInterfaces(),
                classDef.getSourceFile(),
                classDef.getAnnotations(),
                classDef.getStaticFields(),
                classDef.getInstanceFields(),
                direct,
                virtual);
        return new ClassPatch(rewritten, patch);
    }

    private static MethodOutcome unchanged(Method method) {
        return new MethodOutcome(method, new Patch(0, 0, 0, 0, List.of()));
    }

    private static MethodOutcome skipped(Method method, String reason) {
        return new MethodOutcome(method,
                new Patch(0, 0, 0, 0, List.of(signature(method) + ": " + reason)));
    }

    private static String signature(Method method) {
        StringBuilder signature = new StringBuilder(method.getName()).append('(');
        for (CharSequence type : method.getParameterTypes()) signature.append(type);
        return signature.append(')').append(method.getReturnType()).toString();
    }

    private static MethodOutcome patchMethod(Method method, ClassDef owner, String tag, Options options) {
        MethodImplementation impl = method.getImplementation();
        if (impl == null) return unchanged(method);
        if (!isEligible(method.getName(), method.getAccessFlags(), options)) return unchanged(method);
        if (!(options.logEntry || options.logExit || options.logFieldReads || options.logFieldWrites)) {
            return unchanged(method);
        }

        boolean isStatic = (method.getAccessFlags() & FLAG_STATIC) != 0;
        List<String> paramTypes = new ArrayList<>();
        for (CharSequence type : method.getParameterTypes()) paramTypes.add(type.toString());
        int paramWords = parameterWords(paramTypes, isStatic);
        int origRegisters = impl.getRegisterCount();
        int locals = origRegisters - paramWords;
        if (locals < 0) return skipped(method, "register count is smaller than the parameter window");

        // Lite scan over the backed instructions: decide whether any site can
        // exist and which typed sources the window decision needs. The same
        // pass detects a prior helper reference, so patching decodes each
        // method once here and once in the builder conversion.
        boolean entry = options.logEntry;
        boolean hasReturn = false;
        boolean sawHelperReference = false;
        List<TypedSource> fieldSources = new ArrayList<>();
        List<TypedSource> returnSources = new ArrayList<>();
        for (Instruction instruction : impl.getInstructions()) {
            Opcode opcode = instruction.getOpcode();
            if (!sawHelperReference && instruction instanceof ReferenceInstruction) {
                Reference reference = ((ReferenceInstruction) instruction).getReference();
                if (reference instanceof MethodReference
                        && HELPER_TYPE.equals(((MethodReference) reference).getDefiningClass())) {
                    sawHelperReference = true;
                }
            }
            if (isReturn(opcode)) {
                hasReturn = true;
                if (instruction instanceof Instruction11x && opcode != Opcode.RETURN_VOID) {
                    returnSources.add(new TypedSource(((Instruction11x) instruction).getRegisterA(),
                            method.getReturnType()));
                }
            } else if (options.logFieldReads && isFieldRead(opcode)
                    || options.logFieldWrites && isFieldWrite(opcode)) {
                // Instance accesses are Format22c (value, object); static
                // accesses are Format21c (value only).
                Integer register = null;
                if (instruction instanceof Instruction21c) {
                    register = ((Instruction21c) instruction).getRegisterA();
                } else if (instruction instanceof Instruction22c) {
                    register = ((Instruction22c) instruction).getRegisterA();
                }
                if (register != null
                        && ((ReferenceInstruction) instruction).getReference() instanceof FieldReference) {
                    fieldSources.add(new TypedSource(register,
                            ((FieldReference) ((ReferenceInstruction) instruction).getReference()).getType()));
                }
            }
        }
        if (sawHelperReference) return unchanged(method);
        boolean exit = options.logExit && hasReturn;
        boolean logArgs = entry && options.logArguments && !paramTypes.isEmpty();
        if (!entry && !exit && fieldSources.isEmpty()) return unchanged(method);

        // Parameter registers in the original numbering.
        List<TypedSource> argSources = new ArrayList<>(paramTypes.size());
        int paramRegister = locals + (isStatic ? 0 : 1);
        for (String type : paramTypes) {
            argSources.add(new TypedSource(paramRegister, type));
            paramRegister += typeWords(type);
        }

        List<TypedSource> valueSources = new ArrayList<>();
        if (logArgs) valueSources.addAll(argSources);
        if (exit && options.logReturnValues && !"V".equals(method.getReturnType())) {
            valueSources.addAll(returnSources);
        }
        valueSources.addAll(fieldSources);

        int extra = 2;
        boolean needCopy = false;
        for (TypedSource source : valueSources) {
            if (!directFeasible(source, locals, extra)) {
                needCopy = true;
                break;
            }
        }
        if (needCopy) extra = 4;
        if (origRegisters + extra > 0xFFFF) {
            return skipped(method, "DEX register count would exceed 65535");
        }
        if (locals > 255 || locals + 1 > 255 || (needCopy && locals + 2 > 255)) {
            return skipped(method, "injected const-string/jumbo destination would exceed v255");
        }

        try {
            return patchMethodBody(method, owner, impl, tag, options, locals, extra,
                    entry, paramTypes, argSources);
        } catch (SkipMethod skip) {
            return skipped(method, skip.reason);
        } catch (RuntimeException e) {
            return skipped(method, "unsupported method encoding (" + e.getClass().getSimpleName() + ")");
        }
    }

    private static MethodOutcome patchMethodBody(Method method, ClassDef owner, MethodImplementation impl,
                                                 String tag, Options options, int locals, int extra,
                                                 boolean entry, List<String> paramTypes,
                                                 List<TypedSource> argSources) {
        MutableMethodImplementation mutable =
                new MutableMethodImplementation(impl, impl.getRegisterCount() + extra);
        // Settled list: goto widening and payload alignment happen here, so
        // site indices below refer to this exact list.
        List<BuilderInstruction> settled = new ArrayList<>(mutable.getInstructions());
        if (settled.isEmpty()) return unchanged(method);
        List<MethodLocation> locations = new ArrayList<>(settled.size());
        Map<Integer, Integer> indexByAddress = new HashMap<>();
        for (int i = 0; i < settled.size(); i++) {
            MethodLocation location = settled.get(i).getLocation();
            locations.add(location);
            indexByAddress.put(location.getCodeAddress(), i);
        }

        Set<Integer> handlerStarts = new HashSet<>();
        for (BuilderTryBlock tryBlock : mutable.getTryBlocks()) {
            for (Object handler : tryBlock.getExceptionHandlers()) {
                Integer index = indexByAddress.get(
                        ((com.android.tools.smali.dexlib2.builder.BuilderExceptionHandler) handler)
                                .getHandlerCodeAddress());
                if (index != null) handlerStarts.add(index);
            }
        }

        boolean isConstructor = "<init>".equals(method.getName());
        String returnType = method.getReturnType();
        boolean exit = options.logExit;
        List<Integer> returns = new ArrayList<>();
        List<FieldSite> fieldSites = new ArrayList<>();
        for (int i = 0; i < settled.size(); i++) {
            BuilderInstruction instruction = settled.get(i);
            Opcode opcode = instruction.getOpcode();
            if (isReturn(opcode)) {
                if (!handlerStarts.contains(i)) returns.add(i);
            } else if (options.logFieldReads && isFieldRead(opcode)
                    || options.logFieldWrites && isFieldWrite(opcode)) {
                Integer register = null;
                if (instruction instanceof BuilderInstruction21c) {
                    register = ((BuilderInstruction21c) instruction).getRegisterA();
                } else if (instruction instanceof BuilderInstruction22c) {
                    register = ((BuilderInstruction22c) instruction).getRegisterA();
                }
                if (register != null
                        && ((ReferenceInstruction) instruction).getReference() instanceof FieldReference) {
                    FieldReference field =
                            (FieldReference) ((ReferenceInstruction) instruction).getReference();
                    String message = "field " + prettyOwner(field.getDefiningClass())
                            + "." + field.getName() + ":" + prettyType(field.getType()) + " = ";
                    fieldSites.add(new FieldSite(i, isFieldRead(opcode),
                            register, field.getType(), message));
                }
            }
        }
        boolean hasExit = exit && !returns.isEmpty();
        if (!entry && !hasExit && fieldSites.isEmpty()) return unchanged(method);

        int constructorAt = -1;
        if (isConstructor) {
            int p0 = locals;
            int calls = 0;
            for (int i = 0; i < settled.size(); i++) {
                BuilderInstruction instruction = settled.get(i);
                Opcode opcode = instruction.getOpcode();
                if (opcode != Opcode.INVOKE_DIRECT && opcode != Opcode.INVOKE_DIRECT_RANGE) continue;
                Reference reference = ((ReferenceInstruction) instruction).getReference();
                if (!(reference instanceof MethodReference)) continue;
                MethodReference target = (MethodReference) reference;
                if (!"<init>".equals(target.getName())) continue;
                if (!target.getDefiningClass().equals(owner.getType())
                        && !target.getDefiningClass().equals(owner.getSuperclass())) continue;
                Integer receiver = null;
                if (instruction instanceof BuilderInstruction35c
                        && ((BuilderInstruction35c) instruction).getRegisterCount() >= 1) {
                    receiver = ((BuilderInstruction35c) instruction).getRegisterC();
                } else if (instruction instanceof BuilderInstruction3rc) {
                    receiver = ((BuilderInstruction3rc) instruction).getStartRegister();
                }
                if (receiver != null && receiver == p0) {
                    constructorAt = i;
                    calls++;
                }
            }
            if (calls != 1) {
                throw new SkipMethod("requires one direct p0 super/this constructor call");
            }
            for (FieldSite field : fieldSites) {
                int insertAt = field.read() ? field.index() + 1 : field.index();
                if (insertAt <= constructorAt) {
                    throw new SkipMethod("field logging before this is initialized");
                }
            }
            for (int i = 0; i < constructorAt; i++) {
                BuilderInstruction instruction = settled.get(i);
                Opcode opcode = instruction.getOpcode();
                String name = opcode.name;
                if (name.startsWith("if-") || name.startsWith("goto") || name.endsWith("-switch")
                        || isReturn(opcode) || opcode == Opcode.MOVE_EXCEPTION
                        || usesRegister(instruction, p0)) {
                    throw new SkipMethod(
                            "control flow or this use/alias before direct initialization is unsupported");
                }
            }
            int constructorAddress = locations.get(constructorAt).getCodeAddress();
            int constructorEnd = constructorAddress + settled.get(constructorAt).getCodeUnits();
            for (BuilderTryBlock tryBlock : mutable.getTryBlocks()) {
                int start = tryBlock.getStartCodeAddress();
                int end = start + tryBlock.getCodeUnitCount();
                if (start < constructorAddress && end <= constructorEnd) {
                    throw new SkipMethod("exception handler before this initialization is unsupported");
                }
            }
        }

        // Shift the parameter window: every operand at or above the old locals
        // count moves up by the scratch window size.
        for (int i = 0; i < settled.size(); i++) {
            BuilderInstruction replacement = shiftInstruction(settled.get(i), locals, extra);
            if (replacement != null) mutable.replaceInstruction(i, replacement);
        }
        shiftDebugLocals(locations, locals, extra);

        int tagRegister = locals;
        String prefix = "->" + method.getName() + "(" + prettyParams(paramTypes) + ")";
        Map<Integer, List<BuilderInstruction>> inserts = new HashMap<>();
        int entryBlockSizeAtZero = 0;
        if (entry) {
            List<BuilderInstruction> block = plainBlock(tagRegister, tag, prefix);
            if (options.logArguments) {
                for (int i = 0; i < argSources.size(); i++) {
                    TypedSource arg = argSources.get(i);
                    block.addAll(typedBlock(tagRegister, tag, prefix + " arg" + i + "=",
                            arg, locals, extra));
                }
            }
            int entryPosition = isConstructor ? constructorAt + 1 : 0;
            inserts.put(entryPosition, block);
            if (entryPosition == 0) entryBlockSizeAtZero = block.size();
        }
        for (FieldSite field : fieldSites) {
            int at = field.read() ? field.index() + 1 : field.index();
            inserts.computeIfAbsent(at, key -> new ArrayList<>())
                    .addAll(typedBlock(tagRegister, tag, field.message(),
                            new TypedSource(field.sourceRegister(), field.type()), locals, extra));
        }
        if (hasExit) {
            for (int at : returns) {
                BuilderInstruction instruction = settled.get(at);
                List<BuilderInstruction> block;
                if (options.logReturnValues && !"V".equals(returnType)
                        && instruction instanceof BuilderInstruction11x) {
                    int source = ((BuilderInstruction11x) instruction).getRegisterA();
                    block = typedBlock(tagRegister, tag, prefix + " return=",
                            new TypedSource(source, returnType), locals, extra);
                } else {
                    block = plainBlock(tagRegister, tag, prefix + " exit");
                }
                inserts.computeIfAbsent(at, key -> new ArrayList<>()).addAll(block);
            }
        }

        // Branch labels move to the inserted block so a branch to the original
        // instruction still executes the logging placed before it. Try labels
        // stay on the original instruction, so inserted blocks do not extend
        // or shrink any protected range.
        Set<Label> tryLabels = new HashSet<>();
        for (BuilderTryBlock tryBlock : mutable.getTryBlocks()) {
            tryLabels.add(tryBlock.start);
            tryLabels.add(tryBlock.end);
            for (Object handler : tryBlock.getExceptionHandlers()) {
                tryLabels.add(((com.android.tools.smali.dexlib2.builder.BuilderExceptionHandler) handler)
                        .getHandler());
            }
        }
        List<Integer> positions = new ArrayList<>(inserts.keySet());
        positions.sort(Comparator.reverseOrder());
        for (int position : positions) {
            List<BuilderInstruction> block = inserts.get(position);
            MethodLocation targetLocation = position < locations.size() ? locations.get(position) : null;
            List<Label> moveLabels = new ArrayList<>();
            if (targetLocation != null) {
                for (Label label : targetLocation.getLabels()) {
                    if (!tryLabels.contains(label)
                            && !"SwitchPayloadReferenceLabel".equals(label.getClass().getSimpleName())) {
                        moveLabels.add(label);
                    }
                }
            }
            for (int i = 0; i < block.size(); i++) {
                mutable.addInstruction(position + i, block.get(i));
            }
            // A branch back to the first instruction must not re-run the entry
            // block, so labels at position zero stay on the original
            // instruction (or move past the entry block to a field block that
            // shares the position).
            BuilderInstruction labelTarget = block.get(0);
            if (position == 0 && entryBlockSizeAtZero > 0) {
                labelTarget = block.size() > entryBlockSizeAtZero
                        ? block.get(entryBlockSizeAtZero) : null;
            }
            if (targetLocation != null && labelTarget != null && !moveLabels.isEmpty()) {
                MethodLocation firstLocation = labelTarget.getLocation();
                for (Label label : moveLabels) {
                    targetLocation.getLabels().remove(label);
                    firstLocation.getLabels().add(label);
                }
            }
        }

        List<BuilderInstruction> finished = new ArrayList<>(mutable.getInstructions());
        int codeUnits = 0;
        for (BuilderInstruction instruction : finished) {
            codeUnits += instruction.getCodeUnits();
            if (instruction instanceof BuilderOffsetInstruction) {
                Format format = instruction.getFormat();
                if (format == Format.Format21t || format == Format.Format22t
                        || format == Format.Format10t || format == Format.Format20t) {
                    try {
                        ((BuilderOffsetInstruction) instruction).getCodeOffset();
                    } catch (RuntimeException e) {
                        throw new SkipMethod("conditional branch may exceed signed 16-bit offset "
                                + "(branch rewriting unsupported)");
                    }
                }
            }
        }
        if (codeUnits > 0xFFFF) {
            throw new SkipMethod("code size would exceed 65535 code units");
        }

        Method rewritten = new ImmutableMethod(
                method.getDefiningClass(),
                method.getName(),
                method.getParameters(),
                method.getReturnType(),
                method.getAccessFlags(),
                method.getAnnotations(),
                method.getHiddenApiRestrictions(),
                mutable);
        Patch patch = new Patch(entry ? 1 : 0, hasExit ? returns.size() : 0,
                fieldSites.size(), 1, List.of());
        return new MethodOutcome(rewritten, patch);
    }

    private static boolean directFeasible(TypedSource source, int locals, int extra) {
        int shifted = shiftRegister(source.register(), locals, extra);
        if (locals > 15 || locals + 1 > 15 || shifted > 15) return false;
        return !isWideType(source.type()) || shifted + 1 <= 15;
    }

    private static int shiftRegister(int register, int locals, int extra) {
        return register >= locals ? register + extra : register;
    }

    private static boolean isWideType(String type) {
        return "J".equals(type) || "D".equals(type);
    }

    private static List<BuilderInstruction> plainBlock(int tagRegister, String tag, String message) {
        List<BuilderInstruction> block = new ArrayList<>(3);
        block.add(new BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, tagRegister,
                new ImmutableStringReference(tag)));
        block.add(new BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, tagRegister + 1,
                new ImmutableStringReference(message)));
        MethodReference reference = helperReference("d",
                List.of("Ljava/lang/String;", "Ljava/lang/String;"));
        if (tagRegister <= 15) {
            block.add(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 2,
                    tagRegister, tagRegister + 1, 0, 0, 0, reference));
        } else {
            block.add(new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, tagRegister, 2, reference));
        }
        return block;
    }

    private static List<BuilderInstruction> typedBlock(int tagRegister, String tag, String message,
                                                       TypedSource source, int locals, int extra) {
        boolean wide = isWideType(source.type());
        boolean object = source.type().startsWith("L") || source.type().startsWith("[");
        String helperName;
        String helperParam;
        if (wide) {
            helperName = "D".equals(source.type()) ? "x" : "j";
            helperParam = source.type();
        } else if (object) {
            helperName = "l";
            helperParam = "Ljava/lang/Object;";
        } else if ("F".equals(source.type())) {
            helperName = "f";
            helperParam = "F";
        } else {
            helperName = "i";
            helperParam = "I";
        }
        List<BuilderInstruction> block = new ArrayList<>(4);
        block.add(new BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, tagRegister,
                new ImmutableStringReference(tag)));
        block.add(new BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, tagRegister + 1,
                new ImmutableStringReference(message)));
        MethodReference reference = helperReference(helperName,
                List.of("Ljava/lang/String;", "Ljava/lang/String;", helperParam));
        int shifted = shiftRegister(source.register(), locals, extra);
        if (directFeasible(source, locals, extra)) {
            int[] registers = wide
                    ? new int[]{tagRegister, tagRegister + 1, shifted, shifted + 1}
                    : new int[]{tagRegister, tagRegister + 1, shifted};
            int[] padded = new int[5];
            System.arraycopy(registers, 0, padded, 0, registers.length);
            block.add(new BuilderInstruction35c(Opcode.INVOKE_STATIC, registers.length,
                    padded[0], padded[1], padded[2], padded[3], padded[4], reference));
        } else {
            int copyDest = tagRegister + 2;
            if (shifted != copyDest) {
                Opcode move = wide ? Opcode.MOVE_WIDE_FROM16
                        : object ? Opcode.MOVE_OBJECT_FROM16 : Opcode.MOVE_FROM16;
                block.add(new BuilderInstruction22x(move, copyDest, shifted));
            }
            block.add(new BuilderInstruction3rc(Opcode.INVOKE_STATIC_RANGE, tagRegister,
                    wide ? 4 : 3, reference));
        }
        return block;
    }

    private static MethodReference helperReference(String name, List<String> params) {
        return new ImmutableMethodReference(HELPER_TYPE, name, params, "V");
    }

    /** Returns a shifted/widened replacement, or null when the instruction is unchanged. */
    private static BuilderInstruction shiftInstruction(BuilderInstruction instruction, int locals, int extra) {
        Opcode opcode = instruction.getOpcode();
        if (instruction instanceof BuilderPackedSwitchPayload
                || instruction instanceof BuilderSparseSwitchPayload
                || instruction instanceof BuilderArrayPayload
                || instruction instanceof BuilderInstruction10t
                || instruction instanceof BuilderInstruction10x
                || instruction instanceof BuilderInstruction20bc
                || instruction instanceof BuilderInstruction20t
                || instruction instanceof BuilderInstruction30t) {
            return null;
        }
        if (instruction instanceof BuilderInstruction11n) {
            BuilderInstruction11n original = (BuilderInstruction11n) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted <= 15) return new BuilderInstruction11n(opcode, shifted, original.getNarrowLiteral());
            if (shifted > 255) throw new SkipMethod(v255Reason());
            if (opcode != Opcode.CONST_4) throw new SkipMethod(v15Reason());
            return new BuilderInstruction21s(Opcode.CONST_16, shifted, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction11x) {
            BuilderInstruction11x original = (BuilderInstruction11x) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction11x(opcode, shifted);
        }
        if (instruction instanceof BuilderInstruction12x) {
            BuilderInstruction12x original = (BuilderInstruction12x) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = shiftRegister(original.getRegisterA(), locals, extra);
            int b = shiftRegister(original.getRegisterB(), locals, extra);
            if (a <= 15 && b <= 15) return new BuilderInstruction12x(opcode, a, b);
            Opcode widened;
            switch (opcode) {
                case MOVE: widened = Opcode.MOVE_FROM16; break;
                case MOVE_WIDE: widened = Opcode.MOVE_WIDE_FROM16; break;
                case MOVE_OBJECT: widened = Opcode.MOVE_OBJECT_FROM16; break;
                default: throw new SkipMethod(v15Reason());
            }
            if (a > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction22x(widened, a, b);
        }
        if (instruction instanceof BuilderInstruction21c) {
            BuilderInstruction21c original = (BuilderInstruction21c) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction21c(opcode, shifted, original.getReference());
        }
        if (instruction instanceof BuilderInstruction21ih) {
            BuilderInstruction21ih original = (BuilderInstruction21ih) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction21ih(opcode, shifted, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction21lh) {
            BuilderInstruction21lh original = (BuilderInstruction21lh) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction21lh(opcode, shifted, original.getWideLiteral());
        }
        if (instruction instanceof BuilderInstruction21s) {
            BuilderInstruction21s original = (BuilderInstruction21s) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction21s(opcode, shifted, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction51l) {
            BuilderInstruction51l original = (BuilderInstruction51l) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction51l(opcode, shifted, original.getWideLiteral());
        }
        if (instruction instanceof BuilderInstruction21t) {
            BuilderInstruction21t original = (BuilderInstruction21t) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction21t(opcode, shifted, original.getTarget());
        }
        if (instruction instanceof BuilderInstruction22t) {
            BuilderInstruction22t original = (BuilderInstruction22t) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = shiftRegister(original.getRegisterA(), locals, extra);
            int b = shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 15 || b > 15) throw new SkipMethod(v15Reason());
            return new BuilderInstruction22t(opcode, a, b, original.getTarget());
        }
        if (instruction instanceof BuilderInstruction22b) {
            BuilderInstruction22b original = (BuilderInstruction22b) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = shiftRegister(original.getRegisterA(), locals, extra);
            int b = shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 255 || b > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction22b(opcode, a, b, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction22s) {
            BuilderInstruction22s original = (BuilderInstruction22s) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = shiftRegister(original.getRegisterA(), locals, extra);
            int b = shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 15 || b > 15) throw new SkipMethod(v15Reason());
            return new BuilderInstruction22s(opcode, a, b, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction22c) {
            BuilderInstruction22c original = (BuilderInstruction22c) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = shiftRegister(original.getRegisterA(), locals, extra);
            int b = shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 15 || b > 15) throw new SkipMethod(v15Reason());
            return new BuilderInstruction22c(opcode, a, b, original.getReference());
        }
        if (instruction instanceof BuilderInstruction22cs) {
            BuilderInstruction22cs original = (BuilderInstruction22cs) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = shiftRegister(original.getRegisterA(), locals, extra);
            int b = shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 15 || b > 15) throw new SkipMethod(v15Reason());
            return new BuilderInstruction22cs(opcode, a, b, original.getFieldOffset());
        }
        if (instruction instanceof BuilderInstruction22x) {
            BuilderInstruction22x original = (BuilderInstruction22x) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = shiftRegister(original.getRegisterA(), locals, extra);
            int b = shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 255) throw new SkipMethod(v255Reason());
            if (b > 0xFFFF) throw new SkipMethod(shortReason());
            return new BuilderInstruction22x(opcode, a, b);
        }
        if (instruction instanceof BuilderInstruction23x) {
            BuilderInstruction23x original = (BuilderInstruction23x) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals
                    && original.getRegisterC() < locals) return null;
            int a = shiftRegister(original.getRegisterA(), locals, extra);
            int b = shiftRegister(original.getRegisterB(), locals, extra);
            int c = shiftRegister(original.getRegisterC(), locals, extra);
            if (a > 255 || b > 255 || c > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction23x(opcode, a, b, c);
        }
        if (instruction instanceof BuilderInstruction31c) {
            BuilderInstruction31c original = (BuilderInstruction31c) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction31c(opcode, shifted, original.getReference());
        }
        if (instruction instanceof BuilderInstruction31i) {
            BuilderInstruction31i original = (BuilderInstruction31i) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction31i(opcode, shifted, original.getNarrowLiteral());
        }
        if (instruction instanceof BuilderInstruction31t) {
            BuilderInstruction31t original = (BuilderInstruction31t) instruction;
            int a = original.getRegisterA();
            if (a < locals) return null;
            int shifted = a + extra;
            if (shifted > 255) throw new SkipMethod(v255Reason());
            return new BuilderInstruction31t(opcode, shifted, original.getTarget());
        }
        if (instruction instanceof BuilderInstruction32x) {
            BuilderInstruction32x original = (BuilderInstruction32x) instruction;
            if (original.getRegisterA() < locals && original.getRegisterB() < locals) return null;
            int a = shiftRegister(original.getRegisterA(), locals, extra);
            int b = shiftRegister(original.getRegisterB(), locals, extra);
            if (a > 0xFFFF || b > 0xFFFF) throw new SkipMethod(shortReason());
            return new BuilderInstruction32x(opcode, a, b);
        }
        if (instruction instanceof BuilderInstruction35c) {
            BuilderInstruction35c original = (BuilderInstruction35c) instruction;
            int[] regs = {original.getRegisterC(), original.getRegisterD(), original.getRegisterE(),
                    original.getRegisterF(), original.getRegisterG()};
            int[] shifted = shiftedUsed(regs, original.getRegisterCount(), locals, extra);
            if (shifted == null) return null;
            if (fitsNibbles(regs, shifted, original.getRegisterCount())) {
                return new BuilderInstruction35c(opcode, original.getRegisterCount(),
                        regs[0], regs[1], regs[2], regs[3], regs[4], original.getReference());
            }
            Opcode rangeOpcode = rangeOpcode(opcode);
            if (rangeOpcode != null && isConsecutive(shifted, original.getRegisterCount())) {
                return new BuilderInstruction3rc(rangeOpcode, shifted[0],
                        original.getRegisterCount(), original.getReference());
            }
            throw new SkipMethod(v15Reason());
        }
        if (instruction instanceof BuilderInstruction35mi) {
            BuilderInstruction35mi original = (BuilderInstruction35mi) instruction;
            int[] regs = {original.getRegisterC(), original.getRegisterD(), original.getRegisterE(),
                    original.getRegisterF(), original.getRegisterG()};
            int[] shifted = shiftedUsed(regs, original.getRegisterCount(), locals, extra);
            if (shifted == null) return null;
            if (!fitsNibbles(regs, shifted, original.getRegisterCount())) throw new SkipMethod(v15Reason());
            return new BuilderInstruction35mi(opcode, original.getRegisterCount(),
                    regs[0], regs[1], regs[2], regs[3], regs[4], original.getInlineIndex());
        }
        if (instruction instanceof BuilderInstruction35ms) {
            BuilderInstruction35ms original = (BuilderInstruction35ms) instruction;
            int[] regs = {original.getRegisterC(), original.getRegisterD(), original.getRegisterE(),
                    original.getRegisterF(), original.getRegisterG()};
            int[] shifted = shiftedUsed(regs, original.getRegisterCount(), locals, extra);
            if (shifted == null) return null;
            if (!fitsNibbles(regs, shifted, original.getRegisterCount())) throw new SkipMethod(v15Reason());
            return new BuilderInstruction35ms(opcode, original.getRegisterCount(),
                    regs[0], regs[1], regs[2], regs[3], regs[4], original.getVtableIndex());
        }
        if (instruction instanceof BuilderInstruction45cc) {
            BuilderInstruction45cc original = (BuilderInstruction45cc) instruction;
            int[] regs = {original.getRegisterC(), original.getRegisterD(), original.getRegisterE(),
                    original.getRegisterF(), original.getRegisterG()};
            int[] shifted = shiftedUsed(regs, original.getRegisterCount(), locals, extra);
            if (shifted == null) return null;
            if (fitsNibbles(regs, shifted, original.getRegisterCount())) {
                return new BuilderInstruction45cc(opcode, original.getRegisterCount(),
                        regs[0], regs[1], regs[2], regs[3], regs[4],
                        original.getReference(), original.getReference2());
            }
            if (opcode == Opcode.INVOKE_POLYMORPHIC && isConsecutive(shifted, original.getRegisterCount())) {
                return new BuilderInstruction4rcc(Opcode.INVOKE_POLYMORPHIC_RANGE, shifted[0],
                        original.getRegisterCount(), original.getReference(), original.getReference2());
            }
            throw new SkipMethod(v15Reason());
        }
        if (instruction instanceof BuilderInstruction3rc) {
            BuilderInstruction3rc original = (BuilderInstruction3rc) instruction;
            int start = shiftRangeStart(original.getStartRegister(), original.getRegisterCount(), locals, extra);
            if (start < 0) return null;
            return new BuilderInstruction3rc(opcode, start, original.getRegisterCount(), original.getReference());
        }
        if (instruction instanceof BuilderInstruction3rmi) {
            BuilderInstruction3rmi original = (BuilderInstruction3rmi) instruction;
            int start = shiftRangeStart(original.getStartRegister(), original.getRegisterCount(), locals, extra);
            if (start < 0) return null;
            return new BuilderInstruction3rmi(opcode, start, original.getRegisterCount(), original.getInlineIndex());
        }
        if (instruction instanceof BuilderInstruction3rms) {
            BuilderInstruction3rms original = (BuilderInstruction3rms) instruction;
            int start = shiftRangeStart(original.getStartRegister(), original.getRegisterCount(), locals, extra);
            if (start < 0) return null;
            return new BuilderInstruction3rms(opcode, start, original.getRegisterCount(), original.getVtableIndex());
        }
        if (instruction instanceof BuilderInstruction4rcc) {
            BuilderInstruction4rcc original = (BuilderInstruction4rcc) instruction;
            int start = shiftRangeStart(original.getStartRegister(), original.getRegisterCount(), locals, extra);
            if (start < 0) return null;
            return new BuilderInstruction4rcc(opcode, start, original.getRegisterCount(),
                    original.getReference(), original.getReference2());
        }
        if (usesRegisterAtLeast(instruction, locals)) {
            throw new SkipMethod("unsupported instruction format for register shifting");
        }
        return null;
    }

    /** Shifts the used operands in place; returns null when nothing moved. */
    private static int[] shiftedUsed(int[] regs, int count, int locals, int extra) {
        boolean changed = false;
        for (int i = 0; i < count; i++) {
            if (regs[i] >= locals) changed = true;
        }
        if (!changed) return null;
        int[] shifted = regs.clone();
        for (int i = 0; i < count; i++) shifted[i] = shiftRegister(regs[i], locals, extra);
        return shifted;
    }

    private static boolean fitsNibbles(int[] regs, int[] shifted, int count) {
        for (int i = 0; i < count; i++) {
            if (shifted[i] > 15) return false;
        }
        System.arraycopy(shifted, 0, regs, 0, count);
        return true;
    }

    private static boolean isConsecutive(int[] shifted, int count) {
        for (int i = 1; i < count; i++) {
            if (shifted[i] != shifted[i - 1] + 1) return false;
        }
        return true;
    }

    private static Opcode rangeOpcode(Opcode opcode) {
        switch (opcode) {
            case INVOKE_VIRTUAL: return Opcode.INVOKE_VIRTUAL_RANGE;
            case INVOKE_SUPER: return Opcode.INVOKE_SUPER_RANGE;
            case INVOKE_DIRECT: return Opcode.INVOKE_DIRECT_RANGE;
            case INVOKE_STATIC: return Opcode.INVOKE_STATIC_RANGE;
            case INVOKE_INTERFACE: return Opcode.INVOKE_INTERFACE_RANGE;
            case INVOKE_CUSTOM: return Opcode.INVOKE_CUSTOM_RANGE;
            default: return null;
        }
    }

    /** Returns the shifted range start, or -1 when the range is unchanged. */
    private static int shiftRangeStart(int start, int count, int locals, int extra) {
        if (start + count <= locals) return -1;
        if (start < locals) {
            throw new SkipMethod("register range crosses the locals/parameters boundary");
        }
        int shifted = start + extra;
        if (shifted + count - 1 > 0xFFFF) throw new SkipMethod(shortReason());
        return shifted;
    }

    private static String v15Reason() {
        return "shifted register would exceed v15 (opcode rewriting unsupported)";
    }

    private static String v255Reason() {
        return "shifted register would exceed v255 (opcode rewriting unsupported)";
    }

    private static String shortReason() {
        return "shifted register would exceed the 16-bit register limit";
    }

    private static boolean usesRegisterAtLeast(BuilderInstruction instruction, int threshold) {
        return registerOperands(instruction, threshold, true);
    }

    private static boolean usesRegister(BuilderInstruction instruction, int register) {
        return registerOperands(instruction, register, false);
    }

    /**
     * Tests operands against a threshold: at-least mode for shifting, exact
     * register mode for the constructor prefix check. Range operands test the
     * whole span.
     */
    private static boolean registerOperands(BuilderInstruction instruction, int value, boolean atLeast) {
        if (instruction instanceof BuilderInstruction35c) {
            BuilderInstruction35c i = (BuilderInstruction35c) instruction;
            return test35c(i.getRegisterCount(), value, atLeast,
                    i.getRegisterC(), i.getRegisterD(), i.getRegisterE(), i.getRegisterF(), i.getRegisterG());
        }
        if (instruction instanceof BuilderInstruction35mi) {
            BuilderInstruction35mi i = (BuilderInstruction35mi) instruction;
            return test35c(i.getRegisterCount(), value, atLeast,
                    i.getRegisterC(), i.getRegisterD(), i.getRegisterE(), i.getRegisterF(), i.getRegisterG());
        }
        if (instruction instanceof BuilderInstruction35ms) {
            BuilderInstruction35ms i = (BuilderInstruction35ms) instruction;
            return test35c(i.getRegisterCount(), value, atLeast,
                    i.getRegisterC(), i.getRegisterD(), i.getRegisterE(), i.getRegisterF(), i.getRegisterG());
        }
        if (instruction instanceof BuilderInstruction45cc) {
            BuilderInstruction45cc i = (BuilderInstruction45cc) instruction;
            return test35c(i.getRegisterCount(), value, atLeast,
                    i.getRegisterC(), i.getRegisterD(), i.getRegisterE(), i.getRegisterF(), i.getRegisterG());
        }
        if (instruction instanceof BuilderInstruction3rc) {
            BuilderInstruction3rc i = (BuilderInstruction3rc) instruction;
            return testRange(i.getStartRegister(), i.getRegisterCount(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction3rmi) {
            BuilderInstruction3rmi i = (BuilderInstruction3rmi) instruction;
            return testRange(i.getStartRegister(), i.getRegisterCount(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction3rms) {
            BuilderInstruction3rms i = (BuilderInstruction3rms) instruction;
            return testRange(i.getStartRegister(), i.getRegisterCount(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction4rcc) {
            BuilderInstruction4rcc i = (BuilderInstruction4rcc) instruction;
            return testRange(i.getStartRegister(), i.getRegisterCount(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction12x) {
            BuilderInstruction12x i = (BuilderInstruction12x) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22x) {
            BuilderInstruction22x i = (BuilderInstruction22x) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22t) {
            BuilderInstruction22t i = (BuilderInstruction22t) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22c) {
            BuilderInstruction22c i = (BuilderInstruction22c) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22b) {
            BuilderInstruction22b i = (BuilderInstruction22b) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22s) {
            BuilderInstruction22s i = (BuilderInstruction22s) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction22cs) {
            BuilderInstruction22cs i = (BuilderInstruction22cs) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction23x) {
            BuilderInstruction23x i = (BuilderInstruction23x) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast)
                    || test(i.getRegisterC(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction32x) {
            BuilderInstruction32x i = (BuilderInstruction32x) instruction;
            return test(i.getRegisterA(), value, atLeast) || test(i.getRegisterB(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction11n) {
            return test(((BuilderInstruction11n) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction11x) {
            return test(((BuilderInstruction11x) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21c) {
            return test(((BuilderInstruction21c) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21ih) {
            return test(((BuilderInstruction21ih) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21lh) {
            return test(((BuilderInstruction21lh) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21s) {
            return test(((BuilderInstruction21s) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction21t) {
            return test(((BuilderInstruction21t) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction31c) {
            return test(((BuilderInstruction31c) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction31i) {
            return test(((BuilderInstruction31i) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction31t) {
            return test(((BuilderInstruction31t) instruction).getRegisterA(), value, atLeast);
        }
        if (instruction instanceof BuilderInstruction51l) {
            return test(((BuilderInstruction51l) instruction).getRegisterA(), value, atLeast);
        }
        return false;
    }

    private static boolean test(int register, int value, boolean atLeast) {
        return atLeast ? register >= value : register == value;
    }

    private static boolean test35c(int count, int value, boolean atLeast, int... registers) {
        for (int i = 0; i < count; i++) {
            if (test(registers[i], value, atLeast)) return true;
        }
        return false;
    }

    private static boolean testRange(int start, int count, int value, boolean atLeast) {
        return atLeast ? start + count - 1 >= value && count > 0
                : value >= start && value < start + count;
    }

    private static void shiftDebugLocals(List<MethodLocation> locations, int locals, int extra) {
        try {
            for (MethodLocation location : locations) {
                Set<BuilderDebugItem> items = location.getDebugItems();
                if (items.isEmpty()) continue;
                List<BuilderDebugItem> snapshot = new ArrayList<>(items);
                for (BuilderDebugItem item : snapshot) {
                    BuilderDebugItem replacement = shiftedDebugItem(item, locals, extra);
                    if (replacement != null) {
                        items.remove(item);
                        items.add(replacement);
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Debug locals do not affect execution. Keep the shifted code.
        }
    }

    private static BuilderDebugItem shiftedDebugItem(BuilderDebugItem item, int locals, int extra) {
        if (item instanceof BuilderStartLocal) {
            BuilderStartLocal start = (BuilderStartLocal) item;
            if (start.getRegister() < locals) return null;
            return new BuilderStartLocal(start.getRegister() + extra,
                    start.getNameReference(), start.getTypeReference(), start.getSignatureReference());
        }
        if (item instanceof BuilderEndLocal) {
            BuilderEndLocal end = (BuilderEndLocal) item;
            if (end.getRegister() < locals) return null;
            return new BuilderEndLocal(end.getRegister() + extra);
        }
        if (item instanceof BuilderRestartLocal) {
            BuilderRestartLocal restart = (BuilderRestartLocal) item;
            if (restart.getRegister() < locals) return null;
            return new BuilderRestartLocal(restart.getRegister() + extra);
        }
        return null;
    }

    private static boolean isReturn(Opcode opcode) {
        return opcode == Opcode.RETURN || opcode == Opcode.RETURN_WIDE
                || opcode == Opcode.RETURN_OBJECT || opcode == Opcode.RETURN_VOID;
    }

    private static boolean isFieldRead(Opcode opcode) {
        switch (opcode) {
            case IGET:
            case IGET_WIDE:
            case IGET_OBJECT:
            case IGET_BOOLEAN:
            case IGET_BYTE:
            case IGET_CHAR:
            case IGET_SHORT:
            case SGET:
            case SGET_WIDE:
            case SGET_OBJECT:
            case SGET_BOOLEAN:
            case SGET_BYTE:
            case SGET_CHAR:
            case SGET_SHORT:
                return true;
            default:
                return false;
        }
    }

    private static boolean isFieldWrite(Opcode opcode) {
        switch (opcode) {
            case IPUT:
            case IPUT_WIDE:
            case IPUT_OBJECT:
            case IPUT_BOOLEAN:
            case IPUT_BYTE:
            case IPUT_CHAR:
            case IPUT_SHORT:
            case SPUT:
            case SPUT_WIDE:
            case SPUT_OBJECT:
            case SPUT_BOOLEAN:
            case SPUT_BYTE:
            case SPUT_CHAR:
            case SPUT_SHORT:
                return true;
            default:
                return false;
        }
    }

    private static int parameterWords(List<String> paramTypes, boolean isStatic) {
        int words = isStatic ? 0 : 1;
        for (String type : paramTypes) words += typeWords(type);
        return words;
    }

    private static int typeWords(String type) {
        int i = 0;
        while (i < type.length() && type.charAt(i) == '[') i++;
        if (i >= type.length()) return 1;
        if (i > 0) return 1;
        char base = type.charAt(i);
        return base == 'J' || base == 'D' ? 2 : 1;
    }

    private static String prettyOwner(String type) {
        if (type.startsWith("L") && type.endsWith(";")) {
            return type.substring(1, type.length() - 1).replace('/', '.');
        }
        return type;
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

    private static String logTag(String type) {
        String simple = prettyOwner(type);
        int dot = simple.lastIndexOf('.');
        if (dot >= 0) simple = simple.substring(dot + 1);
        String tag = "MP/" + simple;
        return tag.length() > 23 ? tag.substring(0, 23) : tag;
    }

    private static String prettyParams(List<String> paramTypes) {
        List<String> out = new ArrayList<>(paramTypes.size());
        for (String type : paramTypes) out.add(prettyType(type));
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

    /** Builds the AutoLog helper once per injection run; the level is baked in. */
    private static ClassDef buildHelper(Options options) {
        String level = logLevel(options.logLevel);
        List<Method> methods = new ArrayList<>();
        methods.add(helperConstructor());
        methods.add(helperEntry(level));
        methods.add(helperTyped("i", "I", level));
        methods.add(helperTyped("j", "J", level));
        methods.add(helperTyped("f", "F", level));
        methods.add(helperTyped("x", "D", level));
        methods.add(helperTyped("l", "Ljava/lang/Object;", level));
        return new ImmutableClassDef(HELPER_TYPE, 0x0011, "Ljava/lang/Object;",
                null, null, null, null, methods);
    }

    private static ImmutableMethod helperConstructor() {
        MutableMethodImplementation impl = new MutableMethodImplementation(1);
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_DIRECT, 1, 0, 0, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/Object;", "<init>", List.of(), "V")));
        impl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return new ImmutableMethod(HELPER_TYPE, "<init>", List.of(), "V",
                0x0002 | 0x10000, null, null, impl);
    }

    private static ImmutableMethod helperEntry(String level) {
        MutableMethodImplementation impl = new MutableMethodImplementation(2);
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 2, 0, 1, 0, 0, 0,
                logReference(level)));
        impl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return helperMethod("d", List.of("Ljava/lang/String;", "Ljava/lang/String;"), 0x0009, impl);
    }

    private static ImmutableMethod helperTyped(String name, String valueType, String level) {
        boolean wide = isWideType(valueType);
        int registers = 2 + (wide ? 4 : 3);
        int p0 = 2;
        int p1 = 3;
        int p2 = 4;
        MutableMethodImplementation impl = new MutableMethodImplementation(registers);
        impl.addInstruction(new BuilderInstruction21c(Opcode.NEW_INSTANCE, 0,
                new ImmutableTypeReference("Ljava/lang/StringBuilder;")));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_DIRECT, 1, 0, 0, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/StringBuilder;", "<init>", List.of(), "V")));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 2, 0, p1, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/StringBuilder;", "append",
                        List.of("Ljava/lang/String;"), "Ljava/lang/StringBuilder;")));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, wide ? 3 : 2,
                0, p2, wide ? p2 + 1 : 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/StringBuilder;", "append",
                        List.of(valueType), "Ljava/lang/StringBuilder;")));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_VIRTUAL, 1, 0, 0, 0, 0, 0,
                new ImmutableMethodReference("Ljava/lang/StringBuilder;", "toString",
                        List.of(), "Ljava/lang/String;")));
        impl.addInstruction(new BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 1));
        impl.addInstruction(new BuilderInstruction35c(Opcode.INVOKE_STATIC, 2, p0, 1, 0, 0, 0,
                logReference(level)));
        impl.addInstruction(new BuilderInstruction10x(Opcode.RETURN_VOID));
        return helperMethod(name,
                List.of("Ljava/lang/String;", "Ljava/lang/String;", valueType), 0x0009, impl);
    }

    private static ImmutableMethod helperMethod(String name, List<String> params, int flags,
                                                MutableMethodImplementation impl) {
        List<ImmutableMethodParameter> parameters = new ArrayList<>(params.size());
        for (String param : params) {
            parameters.add(new ImmutableMethodParameter(param, null, null));
        }
        return new ImmutableMethod(HELPER_TYPE, name, parameters, "V", flags, null, null, impl);
    }

    private static MethodReference logReference(String level) {
        return new ImmutableMethodReference("Landroid/util/Log;", level,
                List.of("Ljava/lang/String;", "Ljava/lang/String;"), "I");
    }

    private static String readPackageName(ZipFile zip) {
        if (zip == null) return "";
        try {
            FileHeader header = zip.getFileHeader("AndroidManifest.xml");
            if (header == null) return "";
            byte[] manifestBytes = readDex(zip, header);
            AndroidManifestBlock manifest = AndroidManifestBlock.load(new ByteArrayInputStream(manifestBytes));
            String pkg = manifest != null ? manifest.getPackageName() : null;
            return pkg != null ? pkg.trim() : "";
        } catch (Exception ignored) {
            return "";
        }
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
