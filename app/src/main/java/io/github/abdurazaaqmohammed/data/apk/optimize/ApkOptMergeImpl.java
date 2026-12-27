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
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CancellationException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptLogCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMergeOptions;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptMergePort;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptProgressCallback;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptSigner;
import io.github.abdurazaaqmohammed.domain.apk.optimize.ApkOptTaskControl;
import io.github.abdurazaaqmohammed.feature.apk.MergeUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

/** AntiSplit merge and compression adapter delegating to MergeUtil and bundle engines. */
public final class ApkOptMergeImpl implements ApkOptMergePort {
    private final Context context;
    private final SharedPreferences prefs;

    public ApkOptMergeImpl(Context context) {
        Context app = context.getApplicationContext();
        this.context = app != null ? app : context;
        this.prefs = PreferenceManager.getDefaultSharedPreferences(this.context);
    }

    @Override
    public String getPreferredCompressionLevel() {
        return MergeUtil.getPreferredCompressionLevel(context).name();
    }

    @Override
    public List<String> getCompressionLevels() {
        List<String> levels = new ArrayList<>();
        for (CompressionLevel cl : CompressionLevel.values()) levels.add(cl.name());
        return levels;
    }

    @Override
    public void setPreferredCompressionLevel(String levelName) {
        if (levelName == null) return;
        try {
            CompressionLevel.valueOf(levelName);
            prefs.edit().putString(MergeUtil.APK_COMPRESS_LEVEL_KEY, levelName).apply();
        } catch (Exception ignored) {
        }
    }

    @Override
    public int toDeflaterLevel(String levelName) {
        CompressionLevel level = null;
        try {
            if (levelName != null) level = CompressionLevel.valueOf(levelName);
        } catch (Exception ignored) {
        }
        return MergeUtil.toDeflaterLevel(level);
    }

    @Override
    public int preferredDeflaterLevel() {
        return MergeUtil.toDeflaterLevel(MergeUtil.getPreferredCompressionLevel(context));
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
        List<FileHeader> splits = splitHeaders(archive);
        if (splits.isEmpty()) return null;
        try {
            Method m = MergeUtil.class.getDeclaredMethod("findBaseSplit", List.class);
            m.setAccessible(true);
            return (String) m.invoke(null, splits);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof IOException) throw (IOException) cause;
            throw new IOException("findBaseSplit failed", cause);
        } catch (Exception e) {
            if (e instanceof RuntimeException) throw (RuntimeException) e;
            throw new IOException("findBaseSplit failed", e);
        }
    }

    @Override
    public boolean matchesDeviceSplit(String entryName) {
        if (entryName == null) return false;
        String lower = entryName.toLowerCase(Locale.US);
        String shortName = new File(lower).getName();
        if (shortName.equals("base.apk")) return true;
        boolean looksLikeConfig = shortName.contains("config.")
                || shortName.contains("split_config")
                || shortName.contains("density")
                || shortName.contains("language")
                || shortName.contains("dpi")
                || shortName.contains("arm")
                || shortName.contains("x86")
                || shortName.contains("mips");
        if (!looksLikeConfig) return true;
        int dpi = 320;
        try {
            dpi = context.getResources().getDisplayMetrics().densityDpi;
        } catch (Exception ignored) {
        }
        String bucket = dpi <= 120 ? "ldpi" : dpi <= 160 ? "mdpi" : dpi <= 213 ? "tvdpi"
                : dpi <= 320 ? "xhdpi" : dpi <= 480 ? "xxhdpi" : "xxxhdpi";
        String normalized = lower.replace('_', '-');
        String bucketDash = bucket.replace('_', '-');
        if (normalized.contains(bucketDash) || lower.contains("nodpi")) return true;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                for (String abi : Build.SUPPORTED_ABIS) {
                    if (abi == null) continue;
                    String a = abi.toLowerCase(Locale.US);
                    String alt = a.replace('-', '_');
                    String alt2 = a.replace('_', '-');
                    if (lower.contains(a) || lower.contains(alt) || normalized.contains(alt2)) {
                        return true;
                    }
                }
            } else {
                String abi = Build.CPU_ABI;
                if (abi != null) {
                    String a = abi.toLowerCase(Locale.US);
                    if (lower.contains(a) || lower.contains(a.replace('-', '_'))) return true;
                }
            }
        } catch (Exception ignored) {
        }
        try {
            String lang = Locale.getDefault().getLanguage();
            if (lang != null && !lang.isEmpty()) {
                String l = lang.toLowerCase(Locale.US);
                if (lower.contains("config." + l) || lower.contains("config_" + l)
                        || lower.contains("-" + l + ".") || lower.contains("_" + l + ".")) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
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
                MergeUtil.applyPreferredCompression(bundle, context);
                List<String> names = opts.getSplitNames();
                if (names != null && !names.isEmpty()) {
                    if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
                        String msg = context.getString(R.string.logger_cannot_create_tmp);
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
                                String msg = context.getString(R.string.logger_skip_entry, name,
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
                    sanitizeManifest(mergedModule);
                    try {
                        mergedModule.setExtractNativeLibs(opts.isExtractNativeLibs());
                    } catch (Exception e) {
                        String msg = context.getString(R.string.logger_extract_native_libs,
                                String.valueOf(e.getMessage()));
                        if (log != null) log.onLog(msg);
                    }
                    mergedModule.refreshTable();
                    mergedModule.refreshManifest();
                    ApkOptDataSupport.checkpoint(transfer, control);
                    if (log != null) log.onLog(context.getString(R.string.logger_writing_apk));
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

    private static void sanitizeManifest(ApkModule module) throws Exception {
        Method m = MergeUtil.class.getDeclaredMethod("sanitizeManifest", ApkModule.class);
        m.setAccessible(true);
        try {
            m.invoke(null, module);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IOException(cause);
        }
    }
}
