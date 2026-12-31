package io.github.abdurazaaqmohammed.feature.apk;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.luoye.dpt.util.ProgressListener;
import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkBundle;
import com.reandroid.apkeditor.compile.BuildOptions;
import io.github.abdurazaaqmohammed.domain.apk.ApkOptCompressionRules;

import net.lingala.zip4j.model.enums.CompressionLevel;

import java.io.File;
import java.io.IOException;
import java.util.Set;

import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkMergeEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2Filter;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptAapt2OptimizeEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBinaryEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptBuildEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDecompileEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDecompileResult;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptDptProtectOptions;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderCompileEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptFolderKind;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptOptimizeEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProtectEnginePort;
import io.github.abdurazaaqmohammed.feature.reader.ReaderPackDownloader;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.utils.ApkZipAlignUtil;

/**
 * Adapter exposing the APK optimize engines through the domain engine ports.
 * Holds the application context the engines require.
 */
public final class ApkOptEnginesAdapter implements ApkMergeEnginePort, ApkOptBuildEnginePort,
        ApkOptDecompileEnginePort, ApkOptAapt2OptimizeEnginePort, ApkOptFolderCompileEnginePort,
        ApkOptBinaryEnginePort, ApkOptProtectEnginePort, ApkOptOptimizeEnginePort {

    private final Context appContext;
    private final ApkMergeEnginePort mergeEngine;

    public ApkOptEnginesAdapter(Context context, ApkMergeEnginePort mergeEngine) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
        this.mergeEngine = mergeEngine;
    }

    // ---- Merge engine (delegates to the injected ApkMergeEnginePort) ----

    @Override
    public String compressionLevelKey() {
        return mergeEngine.compressionLevelKey();
    }

    @Override
    public String preferredCompressionLevelName() {
        return mergeEngine.preferredCompressionLevelName();
    }

    @Override
    public CompressionLevel preferredCompressionLevel() {
        return mergeEngine.preferredCompressionLevel();
    }

    @Override
    public int toDeflaterLevel(CompressionLevel level) {
        return mergeEngine.toDeflaterLevel(level);
    }

    @Override
    public int preferredDeflaterLevel() {
        return mergeEngine.preferredDeflaterLevel();
    }

    @Override
    public void applyPreferredCompression(ApkBundle bundle) {
        mergeEngine.applyPreferredCompression(bundle);
    }

    @Override
    public File mergeBundle(ApkBundle bundle) throws IOException {
        return mergeEngine.mergeBundle(bundle);
    }

    // ---- Aapt2ApkBuilder build engine ----

    @Override
    public File buildApkEngine(BuildOptions options, APKLogger logger, TransferControl control)
            throws Exception {
        return Aapt2ApkBuilder.build(appContext, options, logger, control);
    }

    // ---- Aapt2ResourceDecompiler decompile engine ----

    @Override
    public ApkOptDecompileResult decompileResources(File input, APKLogger logger,
                                                    TransferControl control) throws Exception {
        return toDomainResult(Aapt2ResourceDecompiler.decompile(appContext, input, logger, control));
    }

    @Override
    public ApkOptDecompileResult decompileResourcesInto(File input, File decompiledFolder,
                                                        APKLogger logger, TransferControl control)
            throws Exception {
        return toDomainResult(Aapt2ResourceDecompiler.decompileInto(
                appContext, input, decompiledFolder, logger, control));
    }

    private static ApkOptDecompileResult toDomainResult(Aapt2ResourceDecompiler.Result result) {
        return new ApkOptDecompileResult(result.dir, result.xmlFiles, result.copiedFiles,
                result.failedXml);
    }

    // ---- Aapt2Optimizer optimize engine ----

    @Override
    public void validateOptions(String densities, String configurations, String abis,
                                String minSdk, String targetSdk) {
        new Aapt2Optimizer.Options(densities, configurations, abis, minSdk, targetSdk);
    }

    @Override
    public File optimize(File input, ApkOptAapt2Filter options,
                         final ApkOptAapt2OptimizeEnginePort.OptimizeBridge bridge) throws Exception {
        Aapt2Optimizer.Options aaptOptions = new Aapt2Optimizer.Options(
                options.getDensities(), options.getConfigurations(), options.getAbis(),
                options.getMinSdk(), options.getTargetSdk());
        return Aapt2Optimizer.optimize(appContext, input, aaptOptions, new Aapt2Optimizer.Bridge() {
            @Override public void checkpoint() {
                bridge.checkpoint();
            }

            @Override public void setProgress(int done, int total) {
                bridge.setProgress(done, total);
            }
        });
    }

    // ---- FolderCompiler compile engine ----

    @Override
    public ApkOptFolderKind kindOf(File folder) {
        FolderCompiler.Kind kind = FolderCompiler.kindOf(folder);
        if (kind == FolderCompiler.Kind.RESOURCES) return ApkOptFolderKind.RESOURCES;
        if (kind == FolderCompiler.Kind.SMALI) return ApkOptFolderKind.SMALI;
        return null;
    }

    @Override
    public boolean isResourceFolder(File folder) {
        return FolderCompiler.isResourceFolder(folder);
    }

    @Override
    public boolean isSmaliFolder(File folder) {
        return FolderCompiler.isSmaliFolder(folder);
    }

    @Override
    public File compileResources(File resFolder, APKLogger logger, TransferControl control)
            throws Exception {
        return FolderCompiler.compileResources(appContext, resFolder, logger, control);
    }

    @Override
    public File compileSmali(File smaliDir, APKLogger logger) throws Exception {
        return FolderCompiler.compileSmali(smaliDir, logger);
    }

    // ---- Aapt2BinaryManager binary engine ----

    @Override
    public boolean isReady() {
        return Aapt2BinaryManager.isReady(appContext);
    }

    @Override
    public boolean isDownloaded() {
        return Aapt2BinaryManager.isDownloaded(appContext);
    }

    @Override
    public File binary() {
        return Aapt2BinaryManager.binary(appContext);
    }

    @Override
    public long mainOffset() {
        return Aapt2BinaryManager.mainOffset(appContext);
    }

    @Override
    public String approximateSizeMb() {
        return Aapt2BinaryManager.approximateSizeMb();
    }

    @Override
    public boolean is16KbPageDevice() {
        return Aapt2BinaryManager.is16KbPageDevice();
    }

    @Override
    public String defaultDownloadUrl() {
        return Aapt2BinaryManager.DEFAULT_URL;
    }

    @Override
    public void download(final ApkOptBinaryEnginePort.DownloadListener progress,
                         TransferControl control) throws Exception {
        Aapt2BinaryManager.download(appContext, new Aapt2BinaryManager.Progress() {
            @Override
            public void onProgress(long done, long total) {
                progress.onProgress(done, total);
            }
        }, control);
    }

    // ---- DptShellProtector, DptShellPack and ReaderPackDownloader protect engine ----

    @Override
    public File dptOutputFile(File input) {
        return DptShellProtector.generateOutputFile(input);
    }

    @Override
    public File protectWithDpt(File input, File outputOrNull, ApkOptDptProtectOptions opts,
                               ProgressListener listener) throws Exception {
        DptShellProtector.Options legacy = new DptShellProtector.Options();
        legacy.inputFile = input;
        legacy.outputFile = outputOrNull;
        // Run dpt unsigned first, then sign the pre-aligned result via the domain signer.
        legacy.sign = false;
        legacy.keepClasses = opts.isKeepClasses();
        legacy.smaller = opts.isSmaller();
        legacy.debuggable = opts.isDebuggable();
        legacy.force = opts.isForce();
        legacy.riskCheckFlags = opts.getRiskCheckFlags();
        legacy.progressManager = null;
        legacy.progressListener = listener;
        return DptShellProtector.protect(appContext, legacy);
    }

    @Override
    public boolean isDptPackInstalled() {
        return DptShellPack.isInstalled(appContext);
    }

    @Override
    public File dptRuntimeBaseDir() {
        return DptShellPack.runtimeBase(appContext);
    }

    @Override
    public File dptShellDir() {
        return DptShellPack.shellDir(appContext);
    }

    @Override
    public void installDptPack(File zipFile) throws IOException {
        DptShellPack.install(appContext, zipFile);
    }

    @Override
    public File downloadPack(String url, long size, String sha256, String cacheName,
                             final ApkOptProtectEnginePort.PackDownloadListener progress)
            throws Exception {
        ReaderPackDownloader.Progress rp = new ReaderPackDownloader.Progress() {
            @Override
            public void onProgress(long done, long total) {
                progress.onProgress(done, total);
            }
        };
        return ReaderPackDownloader.downloadAar(
                appContext, url, size, sha256, cacheName, rp, true);
    }

    // ---- ApkOptimizer optimize engine ----

    @Override
    public File optimize(File apk, boolean deleteFiles, APKLogger logger,
                         TransferControl control, ApkZipAlignUtil.ProgressCallback progress)
            throws Exception {
        return ApkOptimizer.optimize(appContext, apk, deleteFiles, defaultSettings(), logger,
                control, progress);
    }

    @Override
    public Set<String> resolveFilesToDelete() {
        return ApkOptimizer.resolveFilesToDelete(defaultSettings());
    }

    private SharedPreferences defaultSettings() {
        return PreferenceManager.getDefaultSharedPreferences(appContext);
    }
}
