package io.github.abdurazaaqmohammed.data.apk.extract;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Environment;

import com.reandroid.apk.APKLogger;
import com.reandroid.apk.ApkBundle;
import com.reandroid.apkeditor.Util;
import com.reandroid.archive.ArchiveEntry;
import com.reandroid.archive.ArchiveFile;
import com.reandroid.archive.InputSource;

import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.model.ZipParameters;

import org.apache.commons.collections4.Predicate;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.domain.apk.extract.ApkExtractPort;
import io.github.abdurazaaqmohammed.domain.apk.extract.ExtractedApkEntry;
import io.github.abdurazaaqmohammed.domain.apk.extract.ExtractedVersionMatch;
import io.github.abdurazaaqmohammed.domain.apk.extract.OperationProgress;
import io.github.abdurazaaqmohammed.feature.apk.ApkIconHelper;
import io.github.abdurazaaqmohammed.feature.apk.DocumentsProviderInjector;
import io.github.abdurazaaqmohammed.feature.apk.ExtractedApksIndex;
import io.github.abdurazaaqmohammed.feature.apk.ExtractorIconCache;
import io.github.abdurazaaqmohammed.feature.apk.MergeUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.utils.LegacyUtils;

/** Data adapter implementing APK extraction, index, and icon cache operations. */
public final class ApkExtractImpl implements ApkExtractPort {

    /** Shared process-wide icon cache so separate port lookups share memory hits. */
    private static final ExtractorIconCache ICON_CACHE = new ExtractorIconCache();

    private final Context appContext;

    public ApkExtractImpl(Context context) {
        Context app = context != null ? context.getApplicationContext() : null;
        this.appContext = app != null ? app : context;
    }

    @Override
    public File getOutputFolder() {
        try {
            String custom = UiPrefs.apkExtractDir(appContext, null);
            if (custom != null && !custom.trim().isEmpty()) {
                File dir = new File(custom.trim());
                if (dir.exists() || dir.mkdirs()) return dir;
            }
            String base = UiPrefs.appPathDir(appContext,
                    new File(Environment.getExternalStorageDirectory(), "MP Manager").getAbsolutePath());
            File dir = new File(base, "Extracted APKs");
            if (dir.exists() || dir.mkdirs()) return dir;
        } catch (Exception ignored) {
        }
        File appFolder = new File(new File(Environment.getExternalStorageDirectory(), "MP Manager"),
                "Extracted APKs");
        return appFolder.exists() || appFolder.mkdirs()
                ? appFolder : new File(Environment.getExternalStorageDirectory(), "Download");
    }

    @Override
    public File unusedFile(File dir, String name) {
        return FileUtils.getUnusedFile(dir, name);
    }

    @Override
    public String buildExtractFileName(String appName, String packageName, String versionName,
                                       boolean isSplit, boolean antisplit, boolean saveWithPkgName) {
        String base = sanitizeComponent(saveWithPkgName ? packageName : appName);
        String version = sanitizeComponent(versionName);
        StringBuilder name = new StringBuilder(base).append(" v").append(version).append(".apk");
        if (LegacyUtils.aboveSdk20 && isSplit && !antisplit) name.append('s');
        return name.toString();
    }

    private static String sanitizeComponent(String raw) {
        if (raw == null || raw.isEmpty()) return "app";
        return raw.replace('/', '_').replace('\\', '_');
    }

    @Override
    public File extractApk(File baseApk, String packageName, boolean isSplit, boolean antisplit,
                           File outputFile, OperationProgress progress) throws Exception {
        if (baseApk == null || outputFile == null) {
            throw new IOException("Missing input APK or output file");
        }
        File apkDirectory = baseApk.getParentFile();
        boolean split = LegacyUtils.aboveSdk20 && isSplit;
        if (split && apkDirectory == null) {
            throw new IOException("Cannot list " + baseApk.getPath());
        }
        ensureParent(outputFile);
        if (split && antisplit) {
            File finalOutput = outputFile;
            File mergedOutput = FileUtils.getUnusedFile(getOutputFolder(),
                    (packageName == null || packageName.isEmpty() ? "app" : packageName) + ".apk");
            boolean completed = false;
            try {
                checkpoint(progress);
                try (ApkBundle bundle = new ApkBundle()) {
                    bundle.loadApkDirectory(apkDirectory, false);
                    MergeUtil.applyPreferredCompression(bundle, appContext);
                    if (progress != null) bundle.setAPKLogger(loggerFor(progress));
                    File merged = MergeUtil.mergeBundle(bundle, appContext);
                    mergedOutput = merged;
                    checkpoint(progress);
                    if (isCancelled(progress)) throw new TransferCancelledException();
                    if (!merged.renameTo(finalOutput)) {
                        throw new IOException("Cannot move merged APK to " + finalOutput);
                    }
                    completed = true;
                }
            } catch (Exception e) {
                if (!completed) {
                    finalOutput.delete();
                    if (mergedOutput != null) mergedOutput.delete();
                }
                throw e;
            }
            return finalOutput;
        }
        if (split) {
            try (ZipFile zf = new ZipFile(outputFile)) {
                ZipParameters zp = MergeUtil.newPreferredZipParameters(appContext);
                File[] apkFiles = apkDirectory.listFiles();
                if (apkFiles == null) throw new IOException("Cannot list " + apkDirectory);
                for (File f : apkFiles) {
                    String name = f.getName();
                    if (f.isFile() && name.toLowerCase(Locale.ROOT).endsWith(".apk")) {
                        checkpoint(progress);
                        zf.addFile(f, zp);
                    }
                }
            } catch (Exception e) {
                outputFile.delete();
                throw e;
            }
            return outputFile;
        }
        checkpoint(progress);
        try {
            FileUtils.copyFile(baseApk, outputFile, transferListenerFor(progress));
        } catch (Exception e) {
            outputFile.delete();
            throw e;
        }
        return outputFile;
    }

    @Override
    public File extractArchiveEntry(File apkFile, String entryName, File destFile) throws Exception {
        if (apkFile == null || entryName == null || destFile == null) {
            throw new IOException("Missing archive entry parameters");
        }
        ensureParent(destFile);
        try (ArchiveFile zf = new ArchiveFile(apkFile)) {
            InputSource source = zf.getEntrySource(entryName);
            if (source == null) throw new IOException("Archive entry not found: " + entryName);
            source.write(destFile);
        } catch (Exception e) {
            destFile.delete();
            throw e;
        }
        return destFile;
    }

    @Override
    public File extractDexZip(File apkFile, File destZip, OperationProgress progress) throws Exception {
        if (apkFile == null || destZip == null) throw new IOException("Missing APK or output zip");
        ensureParent(destZip);
        ZipParameters zp = MergeUtil.newPreferredZipParameters(appContext);
        try (ZipFile izf = new ZipFile(apkFile); ZipFile ozf = new ZipFile(destZip)) {
            for (int i = 1; ; i++) {
                checkpoint(progress);
                String entryName = i == 1 ? "classes.dex" : "classes" + i + ".dex";
                FileHeader header = izf.getFileHeader(entryName);
                if (header == null) break;
                if (progress != null) progress.onMessage(entryName);
                try (InputStream in = izf.getInputStream(header)) {
                    zp.setFileNameInZip(entryName);
                    ozf.addStream(in, zp);
                }
            }
            if (isCancelled(progress)) throw new TransferCancelledException();
        } catch (Exception e) {
            destZip.delete();
            throw e;
        }
        return destZip;
    }

    @Override
    public File extractNativeLibs(File baseApk, File destDir, OperationProgress progress) throws Exception {
        if (baseApk == null || destDir == null) throw new IOException("Missing base APK or output dir");
        File[] files = baseApk.getParentFile() != null ? baseApk.getParentFile().listFiles() : null;
        if (files == null) return destDir;
        if (!destDir.isDirectory()) destDir.mkdirs();
        for (File f : files) {
            checkpoint(progress);
            if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                try (ArchiveFile zf = new ArchiveFile(f)) {
                    Predicate<ArchiveEntry> libOnly = entry -> entry.getName().startsWith("lib/");
                    APKLogger logger = loggerFor(progress);
                    if (logger != null) zf.extractAll(destDir, libOnly, logger);
                    else zf.extractAll(destDir, libOnly);
                }
            }
        }
        return destDir;
    }

    @Override
    public List<File> collectShareFiles(File baseApk, boolean isSplit, boolean antisplit,
                                        OperationProgress progress) throws Exception {
        List<File> out = new ArrayList<>();
        if (baseApk == null) return out;
        checkpoint(progress);
        if (isSplit && antisplit) {
            File apkDir = baseApk.getParentFile();
            File merged = null;
            try (ApkBundle bundle = new ApkBundle()) {
                bundle.loadApkDirectory(apkDir);
                MergeUtil.applyPreferredCompression(bundle, appContext);
                if (progress != null) bundle.setAPKLogger(loggerFor(progress));
                merged = MergeUtil.mergeBundle(bundle, appContext);
                if (isCancelled(progress)) {
                    if (merged != null) merged.delete();
                    throw new TransferCancelledException();
                }
            } catch (Exception e) {
                if (isCancelled(progress) && merged != null) merged.delete();
                throw e;
            }
            if (merged != null) out.add(merged);
            return out;
        }
        if (isSplit) {
            File[] files = baseApk.getParentFile() != null ? baseApk.getParentFile().listFiles() : null;
            if (files != null) {
                for (File f : files) {
                    checkpoint(progress);
                    if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) {
                        out.add(f);
                    }
                }
            }
            if (out.isEmpty()) out.add(baseApk);
            return out;
        }
        out.add(baseApk);
        return out;
    }

    @Override
    public void deleteDirectory(File dir) {
        if (dir != null) Util.deleteDir(dir);
    }

    private static void ensureParent(File file) {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory()) parent.mkdirs();
    }

    private static boolean isCancelled(OperationProgress progress) {
        return progress != null && (progress.isCancelled() || Thread.currentThread().isInterrupted());
    }

    private static void checkpoint(OperationProgress progress) throws Exception {
        if (isCancelled(progress)) throw new TransferCancelledException();
        if (progress != null) progress.checkpoint();
    }

    private static FileUtils.TransferListener transferListenerFor(OperationProgress progress) {
        if (progress == null) return null;
        return new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File destination) {
                progress.onMessage(destination != null ? destination.getName()
                        : (source != null ? source.getName() : ""));
            }

            @Override
            public void onBytes(long count) {
            }

            @Override
            public void checkpoint() {
                if (isCancelled(progress)) throw new TransferCancelledException();
                try {
                    progress.checkpoint();
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }
        };
    }

    private static APKLogger loggerFor(OperationProgress progress) {
        if (progress == null) return null;
        return new APKLogger() {
            @Override
            public void logMessage(String s) {
                progress.onMessage(s);
            }

            @Override
            public void logError(String s, Throwable t) {
            }

            @Override
            public void logVerbose(String s) {
                progress.onMessage(s);
            }

            @Override
            public void checkCancelled() {
                if (ApkExtractImpl.isCancelled(progress)) throw new TransferCancelledException();
            }

            @Override
            public boolean isCancelled() {
                return ApkExtractImpl.isCancelled(progress);
            }

            @Override
            public void close() {
            }
        };
    }

    // ---- Extracted APKs index ----

    @Override
    public String normalizeExtractKey(String raw) {
        return ExtractedApksIndex.normalizeKey(raw);
    }

    @Override
    public int compareVersions(String v1, String v2) {
        return ExtractedApksIndex.compareVersions(v1, v2);
    }

    @Override
    public Map<String, List<ExtractedApkEntry>> scanExtractedIndex() {
        Map<String, List<ExtractedApksIndex.Entry>> raw = ExtractedApksIndex.scanExtractedFolder(appContext);
        Map<String, List<ExtractedApkEntry>> out = new HashMap<>();
        if (raw != null) {
            for (Map.Entry<String, List<ExtractedApksIndex.Entry>> e : raw.entrySet()) {
                List<ExtractedApkEntry> list = new ArrayList<>();
                if (e.getValue() != null) {
                    for (ExtractedApksIndex.Entry entry : e.getValue()) {
                        if (entry != null) list.add(new ExtractedApkEntry(entry.file, entry.version));
                    }
                }
                out.put(e.getKey(), list);
            }
        }
        return out;
    }

    @Override
    public List<ExtractedApkEntry> entriesForApp(Map<String, List<ExtractedApkEntry>> index,
                                                 String appName, String packageName) {
        if (index == null || index.isEmpty()) return Collections.emptyList();
        List<ExtractedApkEntry> list = null;
        if (appName != null) list = index.get(normalizeExtractKey(appName));
        if ((list == null || list.isEmpty()) && packageName != null) {
            list = index.get(normalizeExtractKey(packageName));
        }
        return list != null ? list : Collections.emptyList();
    }

    @Override
    public ExtractedVersionMatch findExtractedMatch(Map<String, List<ExtractedApkEntry>> index,
                                                    String appName, String packageName,
                                                    String installedVersionName) {
        List<ExtractedApkEntry> entries = entriesForApp(index, appName, packageName);
        if (entries.isEmpty()) return null;
        ExtractedApkEntry newest = null;
        for (ExtractedApkEntry e : entries) {
            if (e == null) continue;
            if (newest == null || compareVersions(e.version, newest.version) > 0) newest = e;
        }
        if (newest == null) return null;
        String installedVer = installedVersionName != null ? installedVersionName.trim() : "";
        int cmp = compareVersions(newest.version, installedVer);
        int status = cmp == 0 ? ExtractedVersionMatch.STATUS_SAME
                : (cmp > 0 ? ExtractedVersionMatch.STATUS_NEWER : ExtractedVersionMatch.STATUS_OLDER);
        return new ExtractedVersionMatch(newest.file, newest.version, status);
    }

    // ---- Icon cache ----

    @Override
    public Bitmap getMemoryIcon(String packageName, int versionCode) {
        Drawable d = ICON_CACHE.getMemory(packageName, versionCode);
        return d != null ? ExtractorIconCache.toBitmap(d) : null;
    }

    @Override
    public Bitmap getDiskIcon(String packageName, int versionCode) {
        Drawable d = ICON_CACHE.getDisk(appContext, packageName, versionCode);
        return d != null ? ExtractorIconCache.toBitmap(d) : null;
    }

    @Override
    public void cacheIcon(String packageName, int versionCode, Bitmap icon) {
        if (icon == null || packageName == null || appContext == null) return;
        ICON_CACHE.put(appContext, packageName, versionCode,
                new BitmapDrawable(appContext.getResources(), icon));
    }

    @Override
    public Bitmap loadAppIcon(String packageName) {
        if (packageName == null || appContext == null) return null;
        try {
            PackageManager pm = appContext.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(packageName, 0);
            if (pi == null || pi.applicationInfo == null) return null;
            Drawable d = pi.applicationInfo.loadIcon(pm);
            Bitmap bm = ExtractorIconCache.toBitmap(d);
            if (bm != null) cacheIcon(packageName, pi.versionCode, bm);
            return bm;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public Bitmap getCachedOrLoadIcon(String packageName, int versionCode) {
        Bitmap bm = getMemoryIcon(packageName, versionCode);
        if (bm == null) bm = getDiskIcon(packageName, versionCode);
        if (bm == null) bm = loadAppIcon(packageName);
        return bm;
    }

    @Override
    public Bitmap loadArchiveIcon(String path) {
        try {
            Drawable d = ApkIconHelper.getApkIcon(appContext, path);
            return d != null ? ExtractorIconCache.toBitmap(d) : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @Override
    public boolean writeAppIconPng(String packageName, File outFile) {
        if (packageName == null || outFile == null || appContext == null) return false;
        try {
            ensureParent(outFile);
            PackageManager pm = appContext.getPackageManager();
            PackageInfo pi = pm.getPackageInfo(packageName, 0);
            ApplicationInfo info = pi != null ? pi.applicationInfo : null;
            if (info == null) return false;
            Bitmap bm = ExtractorIconCache.toBitmap(info.loadIcon(pm));
            if (bm == null) return false;
            try (OutputStream os = new FileOutputStream(outFile)) {
                return bm.compress(Bitmap.CompressFormat.PNG, 100, os);
            }
        } catch (Exception e) {
            outFile.delete();
            return false;
        }
    }

    // ---- Documents-provider repack helpers ----

    @Override
    public String providerAuthorityFor(String packageName) {
        return DocumentsProviderInjector.authorityFor(packageName);
    }

    @Override
    public boolean hasDocumentsProvider(File apkFile, String authority) {
        return DocumentsProviderInjector.hasProvider(apkFile, authority);
    }

    @Override
    public File buildDocumentsProviderDex(File workDir) throws IOException {
        return DocumentsProviderInjector.buildProviderDex(appContext, workDir);
    }

    @Override
    public File buildDocumentsProviderDexFrom(File sourceApk, File workDir) throws IOException {
        return DocumentsProviderInjector.buildProviderDex(sourceApk, workDir);
    }

    @Override
    public File patchDocumentsProviderManifest(File apkFile, String authority, File outFile) throws IOException {
        return DocumentsProviderInjector.patchManifest(apkFile, authority, outFile);
    }

    @Override
    public String nextDexEntryName(File apkFile) throws IOException {
        return DocumentsProviderInjector.nextDexName(apkFile);
    }

    @Override
    public String documentsProviderClassName() {
        return DocumentsProviderInjector.PROVIDER_CLASS;
    }
}
