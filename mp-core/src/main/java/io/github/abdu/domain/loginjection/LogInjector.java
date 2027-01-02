package io.github.abdu.domain.loginjection;

import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;
import com.reandroid.apk.APKLogger;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import io.github.abdu.util.io.TransferControl;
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
    static final String[] LIBRARY_PREFIXES = {
            "Landroid/", "Landroidx/", "Ljava/", "Ljavax/", "Ldalvik/",
            "Lkotlin/", "Lkotlinx/", "Lorg/jetbrains/", "Lorg/intellij/",
            "Lcom/google/android/material/", "Lcom/google/android/gms/",
            "Lcom/google/android/play/", "Lcom/google/gson/", "Lcom/google/common/",
            "Lokhttp3/", "Lokio/", "Lorg/apache/", "Lorg/bouncycastle/",
            "Lorg/json/", "Lsun/", "Lcom/android/tools/smali/",
            "Lcom/reandroid/", "Lio/github/abdurazaaqmohammed/", "Lio/github/abdu/"
    };

    static final Pattern DEX_ENTRY = Pattern.compile("^classes\\d*\\.dex$");

    static final int FLAG_STATIC = 0x0008;
    static final int FLAG_BRIDGE = 0x0040;
    static final int FLAG_SYNTHETIC = 0x1000;

    private LogInjector() {
    }

    /** Receives overall progress counts from scan and inject operations. */
    public interface ProgressReporter {
        /** Reports completed units out of total units. Calls can come from worker threads. */
        void onProgress(int done, int total);
    }

    private static String logLevel(String level) { return LogInjectOptionPathOps.logLevel(level); }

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

    public static String normalizeOutputMode(String mode) { return LogInjectOptionPathOps.normalizeOutputMode(mode); }

    public static String normalizeLogPath(String pathTemplate) { return LogInjectOptionPathOps.normalizeLogPath(pathTemplate); }

    public static String sanitizePackageName(String pkg) { return LogInjectOptionPathOps.sanitizePackageName(pkg); }

    public static String previewLogPath(String template, String pkg) { return LogInjectOptionPathOps.previewLogPath(template, pkg); }

    public static String previewFallbackPath(String pkg) { return LogInjectOptionPathOps.previewFallbackPath(pkg); }

    /** Returns a directory path when the resolved path contains a timestamp placeholder. */
    public static String copyableLogPath(String resolvedPath) {
        return LogInjectOptionPathOps.copyableLogPath(resolvedPath);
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
        return LogInjectScanCountOps.scan(apk, options);
    }

    /**
     * Counts candidates and reports progress per DEX entry.
     *
     * <p>The reporter receives permille counts as done out of 1000 units. Each DEX entry owns an equal share. The method reports every 100 classes and at each DEX boundary.</p>
     */
    public static ScanResult scan(File apk, Options options, ProgressReporter progress) throws IOException {
        return LogInjectScanCountOps.scan(apk, options, progress);
    }


    /**
     * Injects logging and writes a sibling {@code *_logged.apk}.
     *
     * @param workDir scratch directory; removed before returning.
     */
    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger) throws Exception {
        return LogInjectRunOps.inject(inputApk, workDir, options, logger);
    }

    /**
     * @param reusableScan a prior {@link #scan} of the same APK whose class
     *                     selection is reused when the selection-relevant
     *                     options are unchanged (the dialog's common case);
     *                     {@code null} recomputes the selection.
     */
    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger, ScanResult reusableScan) throws Exception {
        return LogInjectRunOps.inject(inputApk, workDir, options, logger, reusableScan);
    }

    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger, TransferControl control) throws Exception {
        return LogInjectRunOps.inject(inputApk, workDir, options, logger, control);
    }

    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger, ScanResult reusableScan,
                                TransferControl control) throws Exception {
        return LogInjectRunOps.inject(inputApk, workDir, options, logger, reusableScan, control);
    }

    public static Result inject(File inputApk, File workDir, Options options,
                                APKLogger logger, ScanResult reusableScan,
                                TransferControl control, ProgressReporter progress,
                                ApkZipAlignUtil.ProgressCallback rebuildProgress) throws Exception {
        return LogInjectRunOps.inject(inputApk, workDir, options, logger, reusableScan, control, progress, rebuildProgress);
    }

    /** Shared state for the per-DEX pipeline in {@link #inject}. */
    record DexContext(Options opts, ClassDef helperClass, TransferControl control,
                              ProgressTracker tracker, File workDir, boolean reuseSelection,
                              ScanResult reusableScan, HelperSlot helperSlot,
                              AtomicInteger successSeq, int innerPatchThreads, int totalDexes) {
    }

    /** Result of one DEX task. Counter fields aggregate only on pool success. */
    static final class DexOutcome {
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
    static final class HelperSlot {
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












    /**
     * Patches candidate classes on a bounded pool. Each task owns one class;
     * the pool joins before this method returns, so callers can intern the
     * results into a DexPool safely.
     */
    private static List<ClassPatch> patchCandidates(List<ClassDef> candidates, Options opts,
                                                    TransferControl control, int maxThreads) throws Exception {
        return LogPatchPoolOps.patchCandidates(candidates, opts, control, maxThreads);
    }

    /**
     * Maps DEX stages onto one monotonic permille scale.
     *
     * <p>Each DEX entry owns a weighted segment. The tracker reports only when the permille value changes.</p>
     */
    static final class ProgressTracker {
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


    /** methods counts entry logs; touchedMethods counts every instrumented method once. */
    record Patch(int methods, int returns, int fields, int touchedMethods, List<String> skipped) {
        boolean changed() {
            return methods > 0 || returns > 0 || fields > 0;
        }
    }

    record ClassPatch(ClassDef rewritten, Patch patch) {
    }

    record MethodOutcome(Method method, Patch patch) {
    }

    record FieldSite(int index, boolean read, int sourceRegister, String type, String message) {
    }

    record TypedSource(int register, String type) {
    }

    /** Safety rejection: the method stays unchanged and the reason is reported. */
    static final class SkipMethod extends RuntimeException {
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
        return LogClassPatchOps.patchClassDef(classDef, options);
    }
    private static MethodOutcome unchanged(Method method) { return LogClassPatchOps.unchanged(method); }
    private static MethodOutcome skipped(Method method, String reason) { return LogClassPatchOps.skipped(method, reason); }
    private static String signature(Method method) { return LogClassPatchOps.signature(method); }

























    private static String prettyOwner(String type) { return LogHelperOps.prettyOwner(type); }


    private static String logTag(String type) { return LogHelperOps.logTag(type); }











    private static void log(APKLogger logger, String message) { LogSupportOps.log(logger, message); }
    private static boolean isCancelled(TransferControl control) { return LogSupportOps.isCancelled(control); }
}
