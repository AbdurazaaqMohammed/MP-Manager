// LogInjector inject entry points, DEX pool sizing and permit control. Bodies move verbatim from LogInjector.
package io.github.abdu.domain.loginjection;

import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.reandroid.apk.APKLogger;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import org.apache.commons.io.FilenameUtils;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

public final class LogInjectRunOps {
    public static LogInjector.Result inject(File inputApk, File workDir, LogInjector.Options options,
                                APKLogger logger) throws Exception {
        return inject(inputApk, workDir, options, logger, null, null);
    }

    public static LogInjector.Result inject(File inputApk, File workDir, LogInjector.Options options,
                                APKLogger logger, LogInjector.ScanResult reusableScan) throws Exception {
        return inject(inputApk, workDir, options, logger, reusableScan, null);
    }

    public static LogInjector.Result inject(File inputApk, File workDir, LogInjector.Options options,
                                APKLogger logger, TransferControl control) throws Exception {
        return inject(inputApk, workDir, options, logger, null, control);
    }

    public static LogInjector.Result inject(File inputApk, File workDir, LogInjector.Options options,
                                APKLogger logger, LogInjector.ScanResult reusableScan,
                                TransferControl control) throws Exception {
        return inject(inputApk, workDir, options, logger, reusableScan, control, null, null);
    }

    public static LogInjector.Result inject(File inputApk, File workDir, LogInjector.Options options,
                                APKLogger logger, LogInjector.ScanResult reusableScan,
                                TransferControl control, LogInjector.ProgressReporter progress,
                                ApkZipAlignUtil.ProgressCallback rebuildProgress) throws Exception {
        LogSupportOps.checkCancelled(control);
        if (workDir.exists() && !FileUtils.deleteTree(workDir, null)) {
            throw new IOException("Cannot clean work directory: " + workDir);
        }
        if (!workDir.mkdirs() && !workDir.isDirectory()) {
            throw new IOException("Cannot create work directory: " + workDir);
        }
        LogInjector.Options opts = options == null ? new LogInjector.Options() : options.copy();
        LogInjector.Result result = new LogInjector.Result();
        ZipFile zip = null;
        try {
            // One ZipFile for the whole pass: reopening the APK per DEX entry
            // pays the central-directory parse once per file.
            zip = new ZipFile(inputApk);
            String rawPkg = opts.packageName != null && !opts.packageName.trim().isEmpty()
                    ? opts.packageName
                    : LogSupportOps.readPackageName(zip);
            String pkg = rawPkg.trim().isEmpty()
                    ? LogInjectOptionPathOps.sanitizePackageName(FilenameUtils.getBaseName(inputApk.getName()))
                    : LogInjectOptionPathOps.sanitizePackageName(rawPkg);
            opts.packageName = pkg;
            opts.outputMode = LogInjectOptionPathOps.normalizeOutputMode(opts.outputMode);
            opts.logFilePath = LogInjectOptionPathOps.normalizeLogPath(opts.logFilePath);
            ClassDef helperClass = LogInjector.OUTPUT_LOGCAT_ONLY.equals(opts.outputMode)
                    ? LogHelperOps.buildHelper(opts)
                    : AutoLogHelperTemplate.build(opts.logLevel,
                            LogInjector.OUTPUT_FILE_AND_LOGCAT.equals(opts.outputMode),
                            opts.logFilePath, pkg, workDir);

            Map<String, FileHeader> headers = LogDexEntryOps.dexHeaders(zip);
            List<String> entries = new ArrayList<>(headers.keySet());
            if (entries.isEmpty()) throw new IOException("APK contains no classes*.dex entries");
            boolean reuseSelection = reusableScan != null && reusableScan.scanOptions != null
                    && LogInjectOptionPathOps.sameSelection(reusableScan.scanOptions, opts);
            int[] dexWeights = new int[entries.size()];
            for (int i = 0; i < entries.size(); i++) {
                dexWeights[i] = 1;
                if (reuseSelection) {
                    Set<String> scanned = reusableScan.descriptorsByEntry.get(entries.get(i));
                    if (scanned != null) dexWeights[i] = Math.max(1, scanned.size());
                }
            }
            LogInjector.ProgressTracker tracker = new LogInjector.ProgressTracker(progress, dexWeights, reuseSelection);
            Map<String, File> replacements = new LinkedHashMap<>();
            // DEX files are processed by a bounded task pool. A byte semaphore
            // caps the total size of DEX files in flight, so peak memory stays
            // within a fraction of the heap limit. Low-memory hosts and small
            // APKs fall back to one DEX at a time through the same pipeline.
            int dexParallelism = dexParallelism(headers);
            long byteBudget = dexByteBudget();
            Semaphore bytePermits = new Semaphore((int) byteBudget);
            LogInjector.HelperSlot helperSlot = new LogInjector.HelperSlot();
            AtomicInteger successSeq = new AtomicInteger();
            LogInjector.DexContext context = new LogInjector.DexContext(opts, helperClass, control, tracker, workDir,
                    reuseSelection, reusableScan, helperSlot, successSeq,
                    dexParallelism == 1 ? 8 : 2, entries.size());
            ExecutorService dexExec = AppExecutors.cpu();
            List<Future<LogInjector.DexOutcome>> futures = new ArrayList<>(entries.size());
            try {
                int submitIndex = 0;
                for (String entry : entries) {
                    submitIndex++;
                    final int dexIndex = submitIndex;
                    final int dexSlot = dexIndex - 1;
                    LogSupportOps.checkCancelled(control);
                    long uncompressed = headers.get(entry).getUncompressedSize();
                    int permitBytes = (int) Math.min(Math.max(1L, uncompressed), byteBudget);
                    acquirePermits(bytePermits, permitBytes, control);
                    byte[] origBytes;
                    try {
                        origBytes = LogDexEntryOps.readDex(zip, headers.get(entry));
                    } catch (IOException | RuntimeException e) {
                        bytePermits.release(permitBytes);
                        throw e;
                    }
                    final byte[] taskBytes = origBytes;
                    futures.add(dexExec.submit(() -> {
                        try {
                            return LogInjectDexPoolOps.processDex(entry, dexIndex, dexSlot, taskBytes, context);
                        } finally {
                            bytePermits.release(permitBytes);
                        }
                    }));
                }
            } catch (IOException | RuntimeException | Error e) {
                LogPatchPoolOps.cancelAll(futures);
                LogPatchPoolOps.awaitFutures(futures);
                throw e;
            }
            List<LogInjector.DexOutcome> outcomes = new ArrayList<>(futures.size());
            try {
                for (Future<LogInjector.DexOutcome> future : futures) {
                    outcomes.add(getDexOutcome(future, futures, control));
                }
            } finally {
                LogPatchPoolOps.cancelAll(futures);
                LogPatchPoolOps.awaitFutures(futures);
            }
            for (LogInjector.DexOutcome outcome : outcomes) {
                LogInjectDexPoolOps.aggregateOutcome(outcome, result, replacements, logger, entries.size());
            }
            if (!replacements.isEmpty() && !helperSlot.isEmitted()) {
                LogInjectDexPoolOps.emitHelperWithRedo(outcomes, headers, zip, result, replacements, logger, context);
            }

            if (replacements.isEmpty()) {
                throw new IOException("No methods were eligible for log injection; "
                        + result.methodsSkipped + " methods skipped by safety checks");
            }

            tracker.finished();
            LogSupportOps.checkCancelled(control);
            File base = new File(inputApk.getParentFile(),
                    FilenameUtils.getBaseName(inputApk.getName()) + "_logged.apk");
            File output = FileUtils.getUnusedFile(base);
            try {
                ApkZipAlignUtil.rebuildApk(inputApk, output, replacements, null, null, null, rebuildProgress);
            } catch (IOException | RuntimeException e) {
                output.delete();
                throw e;
            }
            if (LogSupportOps.isCancelled(control)) {
                //noinspection ResultOfMethodCallIgnored
                output.delete();
                throw new TransferCancelledException();
            }
            result.apk = output;
            if (!LogInjector.OUTPUT_LOGCAT_ONLY.equals(opts.outputMode)) {
                result.resolvedLogPath = LogInjectOptionPathOps.previewLogPath(opts.logFilePath, pkg);
                result.fallbackLogPath = LogInjectOptionPathOps.previewFallbackPath(pkg);
            }
            LogSupportOps.log(logger, "wrote " + output.getName() + ": " + result.methodsPatched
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

    public static int dexParallelism(Map<String, FileHeader> headers) {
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
    public static long dexByteBudget() {
        long maxMemory = Runtime.getRuntime().maxMemory();
        long budget = maxMemory == Long.MAX_VALUE ? 64L * 1024 * 1024 : maxMemory / 12;
        return Math.max(16L * 1024 * 1024, Math.min(96L * 1024 * 1024, budget));
    }

    public static void acquirePermits(Semaphore permits, int count, TransferControl control)
            throws IOException {
        try {
            permits.acquire(count);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (control != null) throw new TransferCancelledException();
            throw new IOException("Interrupted while queueing DEX files", e);
        }
    }

    public static LogInjector.DexOutcome getDexOutcome(Future<LogInjector.DexOutcome> future, List<Future<LogInjector.DexOutcome>> futures,
                                            TransferControl control) throws Exception {
        try {
            return future.get();
        } catch (ExecutionException e) {
            LogPatchPoolOps.cancelAll(futures);
            Throwable cause = e.getCause();
            if (cause instanceof Error) throw (Error) cause;
            if (cause instanceof Exception) throw (Exception) cause;
            throw e;
        } catch (CancellationException e) {
            LogPatchPoolOps.cancelAll(futures);
            if (control != null) throw new TransferCancelledException();
            throw new IOException("DEX patching was cancelled", e);
        } catch (InterruptedException e) {
            LogPatchPoolOps.cancelAll(futures);
            Thread.currentThread().interrupt();
            if (control != null) throw new TransferCancelledException();
            throw new IOException("Interrupted while patching DEX files", e);
        }
    }

}
