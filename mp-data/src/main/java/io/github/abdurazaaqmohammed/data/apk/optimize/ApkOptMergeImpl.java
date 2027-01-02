package io.github.abdurazaaqmohammed.data.apk.optimize;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.preference.PreferenceManager;

import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkBundle;
import com.reandroid.apk.ApkModule;
import com.reandroid.apkeditor.Util;
import com.reandroid.archive.ArchiveFile;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.enums.CompressionLevel;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.domain.apk.SplitDeviceMatcher;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkMergeEnginePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMergeTexts;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMergeHelperPort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMergeOptions;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMergePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSigner;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.domain.apk.optimize.MergeCompressionRules;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** AntiSplit merge and compression adapter delegating to MergeUtil and bundle engines. */
public final class ApkOptMergeImpl implements ApkOptMergePort {
    private final Context context;
    private final SharedPreferences prefs;
    private final ApkOptMergeHelperPort mergeHelper;
    private final ApkMergeEnginePort mergeEngine;
    private final ApkOptMergeTexts texts;

    public ApkOptMergeImpl(Context context, ApkOptMergeHelperPort mergeHelper,
                           ApkMergeEnginePort mergeEngine, ApkOptMergeTexts texts) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.prefs = PreferenceManager.getDefaultSharedPreferences(this.context);
        this.mergeHelper = mergeHelper;
        this.mergeEngine = mergeEngine;
        this.texts = texts;
    }

    @Override
    public String getPreferredCompressionLevel() {
        return mergeEngine.preferredCompressionLevelName();
    }

    @Override
    public List<String> getCompressionLevels() {
        return new ArrayList<>(Arrays.asList("NO_COMPRESSION", "FASTEST", "NORMAL", "ULTRA"));
    }

    @Override
    public void setPreferredCompressionLevel(String levelName) {
        if (levelName == null) return;
        try {
            String normalized = normalizeApkLevel(levelName);
            prefs.edit().putString(mergeEngine.compressionLevelKey(), normalized).apply();
        } catch (Exception ignored) {
        }
    }

    @Override
    public int toDeflaterLevel(String levelName) {
        CompressionLevel level = CompressionLevel.NO_COMPRESSION;
        try {
            if (levelName != null) {
                level = CompressionLevel.valueOf(normalizeApkLevel(levelName));
            }
        } catch (Exception ignored) {
        }
        return mergeEngine.toDeflaterLevel(level);
    }

    @Override
    public int preferredDeflaterLevel() {
        return mergeEngine.preferredDeflaterLevel();
    }

    @Override
    public boolean isStoreOnlyCompression(String levelName) {
        return CompressionLevel.NO_COMPRESSION.name().equals(levelName);
    }

    @Override
    public List<String> listSplitEntries(File archive) throws IOException {
        List<String> names = new ArrayList<>();
        for (FileHeader fh : splitHeaders(archive)) names.add(fh.getFileName());
        return names;
    }

    private static List<FileHeader> splitHeaders(File archive) throws IOException {
        List<FileHeader> splits = new ArrayList<>();
        try (ZipFile zf = new ZipFile(archive)) {
            for (FileHeader fh : zf.getFileHeaders()) {
                if (!fh.isDirectory()
                        && fh.getFileName().toLowerCase(Locale.US).endsWith(".apk")) {
                    splits.add(fh);
                }
            }
        }
        return splits;
    }

    @Override
    public String findBaseSplit(File archive) throws IOException {
        return mergeHelper.findBaseSplit(archive);
    }

    @Override
    public boolean matchesDeviceSplit(String entryName) {
        if (entryName == null) return false;
        int dpi = 320;
        try {
            dpi = context.getResources().getDisplayMetrics().densityDpi;
        } catch (Exception ignored) {
        }
        return SplitDeviceMatcher.matchesDevice(entryName, dpi, Build.SUPPORTED_ABIS,
                Locale.getDefault().getLanguage());
    }

    @Override
    public List<String> selectDeviceSplits(List<String> entryNames, String baseName) {
        List<String> selected = new ArrayList<>();
        if (entryNames != null) {
            for (String name : entryNames) {
                if (name == null) continue;
                if (name.equals(baseName)) selected.add(name);
                else if (matchesDeviceSplit(name)) selected.add(name);
            }
        }
        return normalizeSplitSelection(selected, baseName);
    }

    @Override
    public List<String> normalizeSplitSelection(List<String> selectedNames, String baseName) {
        List<String> selected = selectedNames == null
                ? new ArrayList<String>() : new ArrayList<>(selectedNames);
        if (baseName != null && !selected.contains(baseName)) selected.add(0, baseName);
        return selected;
    }

    @Override
    public ApkOptMergeOptions loadDefaultMergeOptions() {
        boolean autosign = true;
        boolean deviceOnly = true;
        boolean extractLibs = true;
        try {
            autosign = prefs.getBoolean("autosign", true);
            deviceOnly = prefs.getBoolean("antisplit_device_only", true);
            extractLibs = prefs.getBoolean("antisplit_extract_native_libs", true);
        } catch (Exception ignored) {
        }
        return new ApkOptMergeOptions(autosign, deviceOnly, extractLibs, null);
    }

    @Override
    public void saveAntisplitPreferences(boolean deviceOnly, boolean extractNativeLibs,
                                         boolean autosign) {
        try {
            prefs.edit()
                    .putBoolean("antisplit_device_only", deviceOnly)
                    .putBoolean("antisplit_extract_native_libs", extractNativeLibs)
                    .putBoolean("autosign", autosign)
                    .apply();
        } catch (Exception ignored) {
        }
    }

    @Override
    public File mergeSplitApk(File archive, ApkOptMergeOptions options, String protectionSummary,
                              ApkOptSigner signer, ApkOptProgressCallback progress,
                              ApkOptLogCallback log, ApkOptTaskControl control) throws Exception {
        ApkOptMergeOptions opts = options != null ? options
                : new ApkOptMergeOptions(true, true, true, null);
        TransferControl transfer = new TransferControl();
        APKLogger logger = ApkOptDataSupport.logger(log, null, transfer, control);
        File dir = new File(context.getCacheDir(), UUID.randomUUID().toString());
        File outputFile = null;
        try {
            ApkOptDataSupport.checkpoint(transfer, control);
            System.gc();
            try (ApkBundle bundle = new ApkBundle()) {
                bundle.setAPKLogger(logger);
                mergeEngine.applyPreferredCompression(bundle);
                List<String> names = opts.getSplitNames();
                if (names != null && !names.isEmpty()) {
                    if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
                        String msg = texts.cannotCreateTmp();
                        if (log != null) log.onLog(msg);
                        throw new IOException(msg);
                    }
                    try (ZipFile zf = new ZipFile(archive)) {
                        int splitIdx = 0;
                        int splitTotal = names.size();
                        for (String name : names) {
                            ApkOptDataSupport.checkpoint(transfer, control);
                            try {
                                FileHeader fh = zf.getFileHeader(name);
                                if (fh != null) zf.extractFile(fh, dir.getAbsolutePath());
                            } catch (Exception e) {
                                String msg = String.format(texts.skipEntryFormat(), name,
                                        String.valueOf(e.getMessage()));
                                if (log != null) log.onLog(msg);
                            }
                            splitIdx++;
                            if (progress != null) {
                                progress.onProgress((splitIdx * 40) / Math.max(1, splitTotal), 100);
                            }
                        }
                    }
                    bundle.loadApkDirectory(dir, false);
                } else {
                    try (ArchiveFile zf = new ArchiveFile(archive)) {
                        ApkOptDataSupport.checkpoint(transfer, control);
                        zf.extractAll(dir);
                        ApkOptDataSupport.checkpoint(transfer, control);
                        if (progress != null) progress.onProgress(40, 100);
                        bundle.loadApkDirectory(dir, false);
                    }
                }
                ApkOptDataSupport.checkpoint(transfer, control);
                if (protectionSummary != null) {
                    if (log != null) log.onLog("⚠️ Protected APK: " + protectionSummary);
                }
                System.gc();
                try (ApkModule mergedModule = bundle.mergeModules(false)) {
                    mergedModule.setAPKLogger(logger);
                    mergeHelper.sanitizeMergedModule(mergedModule);
                    try {
                        mergedModule.setExtractNativeLibs(opts.isExtractNativeLibs());
                    } catch (Exception e) {
                        String msg = String.format(texts.extractNativeLibsFormat(),
                                String.valueOf(e.getMessage()));
                        if (log != null) log.onLog(msg);
                    }
                    String saved = prefs.getString("apk_compress_level", "NORMAL");
                    boolean ultra = "ULTRA".equals(normalizeApkLevel(saved));
                    MergeCompressionRules.applyUltraMergeCompression(mergedModule, ultra, logger);
                    mergedModule.refreshTable();
                    mergedModule.refreshManifest();
                    ApkOptDataSupport.checkpoint(transfer, control);
                    if (log != null) log.onLog(texts.writingApk());
                    String outName = archive.getName().replaceFirst(
                            "(?i)\\.(xapk|aspk|apks|apkm)$", "_antisplit.apk");
                    if (outName.equals(archive.getName())) {
                        outName = archive.getName() + "_antisplit.apk";
                    }
                    outputFile = FileUtils.getUnusedFile(
                            new File(archive.getParentFile(), outName));
                    mergedModule.writeApk(outputFile);
                    ApkOptDataSupport.checkpoint(transfer, control);
                }
            }
            if (progress != null) progress.onProgress(100, 100);
            if (signer != null && outputFile != null) {
                ApkOptDataSupport.checkpoint(transfer, control);
                signer.sign(outputFile, outputFile);
                ApkOptDataSupport.checkpoint(transfer, control);
            }
            return outputFile;
        } catch (Throwable t) {
            boolean cancelledNow = ApkOptDataSupport.isCancelled(control)
                    || TransferCancelledException.isCancellation(t);
            if (cancelledNow || t instanceof OutOfMemoryError) {
                if (outputFile != null) {
                    //noinspection ResultOfMethodCallIgnored
                    outputFile.delete();
                }
                System.gc();
            }
            if (cancelledNow && !(t instanceof CancellationException)
                    && !(t instanceof TransferCancelledException)) {
                CancellationException cancel = new CancellationException("Operation cancelled");
                cancel.initCause(t);
                throw cancel;
            }
            if (t instanceof Exception) throw (Exception) t;
            if (t instanceof Error) throw (Error) t;
            throw new IOException(t);
        } finally {
            try {
                logger.close();
            } catch (Exception ignored) {
            }
            Util.deleteDir(dir);
        }
    }

    /** Inline copy of ui.common.util.CompressionLevelLabels.normalizeApkLevel mapping. */
    private static String normalizeApkLevel(String storedName) {
        if ("FASTEST".equals(storedName) || "NORMAL".equals(storedName) || "ULTRA".equals(storedName)) {
            return storedName;
        }
        return "NO_COMPRESSION";
    }
}
