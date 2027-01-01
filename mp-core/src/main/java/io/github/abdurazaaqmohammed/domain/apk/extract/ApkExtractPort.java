package io.github.abdurazaaqmohammed.domain.apk.extract;

import android.graphics.Bitmap;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Port for APK content extraction, split merge/pack, share file preparation,
 * extracted-folder version index, icon caching, and Documents-provider repack
 * helpers. Pure data and file types only; UI owns progress dialogs, intents,
 * and toast/dialog feedback.
 */
public interface ApkExtractPort {

    /** Resolves the Extracted APKs output directory (creating it if needed). */
    File getOutputFolder();

    /** Returns an unused target File inside {@code dir} for the given name. */
    File unusedFile(File dir, String name);

    /** Builds the sanitized extraction output file name. */
    String buildExtractFileName(String appName, String packageName, String versionName,
                                boolean isSplit, boolean antisplit, boolean saveWithPkgName);

    /**
     * Synchronously extracts one package to {@code outputFile}: merges splits
     * when {@code isSplit && antisplit}, packs split APKs into an APKS zip when
     * {@code isSplit && !antisplit}, or copies the base APK otherwise. Partial
     * outputs are deleted on failure or cancellation. Runs on a worker thread.
     */
    File extractApk(File baseApk, String packageName, boolean isSplit, boolean antisplit,
                    File outputFile, OperationProgress progress) throws Exception;

    /** Extracts a single zip entry (such as resources.arsc or AndroidManifest.xml) to {@code destFile}. */
    File extractArchiveEntry(File apkFile, String entryName, File destFile) throws Exception;

    /** Extracts all classes*.dex entries from an APK into a new zip archive at {@code destZip}. */
    File extractDexZip(File apkFile, File destZip, OperationProgress progress) throws Exception;

    /** Extracts native lib/ entries from all sibling APKs into {@code destDir}. */
    File extractNativeLibs(File baseApk, File destDir, OperationProgress progress) throws Exception;

    /**
     * Collects the concrete APK files to share for a package: merged single APK
     * when {@code isSplit && antisplit}, sibling split APKs when split without
     * merge, or the base APK itself. Returns a list the UI can turn into Uris.
     */
    List<File> collectShareFiles(File baseApk, boolean isSplit, boolean antisplit,
                                 OperationProgress progress) throws Exception;

    /** Deletes a directory tree quietly. */
    void deleteDirectory(File dir);

    // ---- Extracted APKs index and version matching ----

    String normalizeExtractKey(String raw);

    int compareVersions(String v1, String v2);

    /** Scans the Extracted APKs folder into a lookup map keyed by normalized name. */
    Map<String, List<ExtractedApkEntry>> scanExtractedIndex();

    /** Returns all extracted entries matching app label or package name. */
    List<ExtractedApkEntry> entriesForApp(Map<String, List<ExtractedApkEntry>> index,
                                          String appName, String packageName);

    /** Finds the newest extracted entry for an app and compares it with the installed version. */
    ExtractedVersionMatch findExtractedMatch(Map<String, List<ExtractedApkEntry>> index,
                                             String appName, String packageName,
                                             String installedVersionName);

    // ---- Icon cache and loading ----

    /** Memory-cache icon lookup (fast, safe for UI thread); null when absent. */
    Bitmap getMemoryIcon(String packageName, int versionCode);

    /** Disk-cache icon lookup (decodes PNG and warms memory cache); null when absent. */
    Bitmap getDiskIcon(String packageName, int versionCode);

    /** Stores an icon in both memory and disk caches. */
    void cacheIcon(String packageName, int versionCode, Bitmap icon);

    /** Loads an installed app's icon from the package manager and caches it. */
    Bitmap loadAppIcon(String packageName);

    /** Memory then disk then package-manager icon lookup. */
    Bitmap getCachedOrLoadIcon(String packageName, int versionCode);

    /** Loads an icon from an APK file path or split container path. */
    Bitmap loadArchiveIcon(String path);

    /** Writes an installed app's icon as a PNG file; returns true on success. */
    boolean writeAppIconPng(String packageName, File outFile);

    // ---- Documents-provider repack helpers ----

    String providerAuthorityFor(String packageName);

    boolean hasDocumentsProvider(File apkFile, String authority);

    /** Builds a dex holding the documents provider classes from this app into {@code workDir}. */
    File buildDocumentsProviderDex(File workDir) throws IOException;

    /** Builds a provider dex extracted from an explicit source APK. */
    File buildDocumentsProviderDexFrom(File sourceApk, File workDir) throws IOException;

    /**
     * Writes a patched binary manifest declaring the documents provider to
     * {@code outFile}, or returns null when the authority is already declared.
     */
    File patchDocumentsProviderManifest(File apkFile, String authority, File outFile) throws IOException;

    /** Next free dex entry name such as classes2.dex. */
    String nextDexEntryName(File apkFile) throws IOException;

    String documentsProviderClassName();

    /** Reserves a collision-free output File among parallel workers and returns it. */
    default File reserveUnusedFile(Set<String> reservedPaths, File dir, String name) {
        synchronized (reservedPaths) {
            File candidate = unusedFile(dir, name);
            int n = 1;
            String stem = name;
            String ext = "";
            int dot = name.lastIndexOf('.');
            if (dot > 0) {
                stem = name.substring(0, dot);
                ext = name.substring(dot);
            }
            while (reservedPaths.contains(candidate.getPath())) {
                candidate = unusedFile(dir, stem + " (" + (n++) + ")" + ext);
            }
            reservedPaths.add(candidate.getPath());
            return candidate;
        }
    }
}
