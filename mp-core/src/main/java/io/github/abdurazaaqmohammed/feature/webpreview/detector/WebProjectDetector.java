package io.github.abdurazaaqmohammed.feature.webpreview.detector;

import android.content.Context;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveInspectionCachePort;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.WebPreviewEligibilityChecker;
import io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlProjectAnalyzer;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectFileFacts;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Background-compatible detection engine for Web Preview Studio.
 * Performs fast, context-aware structural analysis (HTML files, direct project folders,
 * SAF trees, ZIP archives) with LRU + SQLite persistent metadata caching, in-flight request
 * deduplication, and incremental invalidation when files/folders/archives change or disappear.
 */
public final class WebProjectDetector {

    public interface DetectionCallback {
        void onDetected(ProjectStructureReport report);
    }

    private static final int MAX_DIR_DEPTH = 6;
    private static final int MAX_DIR_FILES = 1500;
    private static final int CACHE_SIZE = 400;
    private static final int MAX_ANCESTOR_SEARCH_DEPTH = 4;

    private static final Set<String> EXCLUDED_ARCHIVE_EXTENSIONS = Set.of(
            "apk", "apks", "xapk", "apkm", "aab", "jar", "war", "ear",
            "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "epub", "cbz", "docx", "xlsx", "pptx", "odt", "ods", "odp"
    );

    private record CacheRecord(
            long mtime, long parentMtime, long length, long entryMtime, long entrySize,
            ProjectStructureReport report) {}

    private static final Map<String, CacheRecord> CACHE = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CacheRecord> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    private static final Map<String, List<DetectionCallback>> IN_FLIGHT = new HashMap<>();

    private static volatile DetectionCacheStore persistentStore;
    private static final AtomicBoolean PRELOAD_SCHEDULED = new AtomicBoolean(false);

    private WebProjectDetector() {}

    static {
        ArchiveInspectionCachePort.Holder.bind(new ArchiveInspectionCacheAdapter()); // startup bind
    }

    /**
     * Initializes the SQLite persistent cache once per process and asynchronously preloads
     * verified entries into memory without blocking the caller or UI thread.
     */
    public static void init(Context context) {
        if (context == null) return;
        if (persistentStore == null) {
            synchronized (WebProjectDetector.class) {
                if (persistentStore == null) {
                    persistentStore = new SqliteDetectionCacheStore(context.getApplicationContext());
                }
            }
        }
        if (PRELOAD_SCHEDULED.compareAndSet(false, true)) {
            AppExecutors.io().execute(WebProjectDetector::preloadSyncFromStore);
        }
    }

    /**
     * Opens the SQLite cache on the detector worker instead of the caller's
     * thread. Used during application startup: detection falls back to the
     * in-memory cache until the store is ready, so the first paint is not
     * charged for a database open. Any caller that needs the persistent store
     * immediately can keep calling {@link #init(Context)} directly.
     */
    public static void initAsync(Context context) {
        if (context == null) return;
        Context appContext = context.getApplicationContext();
        AppExecutors.io().execute(() -> init(appContext != null ? appContext : context));
    }

    public static DetectionCacheStore getPersistentStore() {
        return persistentStore;
    }

    public static void setPersistentStoreForTesting(DetectionCacheStore store) {
        synchronized (CACHE) {
            CACHE.clear();
        }
        ArchiveProjectAnalyzer.clearMemoryCacheOnlyForTest();
        persistentStore = store;
        PRELOAD_SCHEDULED.set(store != null);
        if (store != null) {
            preloadSyncFromStore();
        }
    }

    public static void clearMemoryCacheOnlyForTest() {
        synchronized (CACHE) {
            CACHE.clear();
        }
        ArchiveProjectAnalyzer.clearMemoryCacheOnlyForTest();
        PRELOAD_SCHEDULED.set(false);
    }

    public static void preloadSyncFromStore() {
        DetectionCacheStore store = persistentStore;
        if (store == null) return;
        List<DetectionCacheStore.CachedDetectionRecord> records = store.loadAllDetections(CACHE_SIZE);
        if (records == null || records.isEmpty()) return;
        for (DetectionCacheStore.CachedDetectionRecord rec : records) {
            if (rec == null || rec.canonicalPath == null || rec.canonicalPath.isEmpty()) continue;
            File target = new File(rec.canonicalPath);
            if (!isTargetAccessible(target)) {
                store.deleteDetection(rec.canonicalPath);
                continue;
            }
            if (isRecordMatchingCurrentMetadata(target, rec.lastModified, rec.parentLastModified,
                    rec.fileSize, rec.selectedEntry, rec.entryLastModified, rec.entryFileSize)) {
                ProjectStructureReport report = rec.toReport();
                synchronized (CACHE) {
                    CACHE.put(rec.canonicalPath, new CacheRecord(
                            rec.lastModified, rec.parentLastModified, rec.fileSize,
                            rec.entryLastModified, rec.entryFileSize, report));
                }
            } else {
                store.deleteDetection(rec.canonicalPath);
            }
        }
    }

    public static String resolveCanonicalPath(File target) {
        if (target == null) return "";
        if (target instanceof SafFile) {
            return target.getPath();
        }
        try {
            return target.getCanonicalPath();
        } catch (Exception ignored) {
            return target.getAbsolutePath();
        }
    }

    public static ProjectStructureReport peekCached(File target) {
        if (target == null) return null;
        String key = resolveCanonicalPath(target);
        if (!isTargetAccessible(target)) {
            evictEntry(key, target.getPath());
            return null;
        }
        long mtime = target.lastModified();
        long parentMtime = WebProjectFileFacts.resolveParentMtime(target);
        long len = target.isDirectory() ? 0L : target.length();

        CacheRecord rec;
        synchronized (CACHE) {
            rec = CACHE.get(key);
            if (rec == null && !key.equals(target.getPath())) {
                rec = CACHE.get(target.getPath());
            }
        }
        if (rec == null) return null;

        String selected = rec.report != null ? rec.report.selectedEntry : "";
        if (isRecordMatchingCurrentMetadata(target, rec.mtime, rec.parentMtime, rec.length,
                selected, rec.entryMtime, rec.entrySize)) {
            return rec.report;
        }
        evictEntry(key, target.getPath());
        return null;
    }

    public static void invalidate(String path) {
        if (path == null) return;
        String canonical = resolveCanonicalPath(new File(path));
        synchronized (CACHE) {
            CACHE.remove(path);
            if (canonical != null && !canonical.isEmpty()) CACHE.remove(canonical);
        }
        DetectionCacheStore store = persistentStore;
        if (store != null) {
            if (canonical != null && !canonical.isEmpty()) store.deleteDetection(canonical);
            if (!path.equals(canonical)) store.deleteDetection(path);
        }
        ArchiveProjectAnalyzer.invalidate(path);
    }

    public static void clearCache() {
        synchronized (CACHE) {
            CACHE.clear();
        }
        DetectionCacheStore store = persistentStore;
        if (store != null) {
            store.clearDetections();
        }
        ArchiveProjectAnalyzer.clearCache();
    }

    public static boolean isQuickCandidate(File target) {
        return WebProjectFileFacts.isQuickCandidate(target);
    }

    /**
     * Queries memory and persistent cache for a previously detected and still-valid web project
     * directory that encloses {@code file} (including its direct parent or up to
     * {@link #MAX_ANCESTOR_SEARCH_DEPTH} ancestor directories, excluding storage root buckets).
     */
    public static ProjectStructureReport findCachedContainingProject(File file) {
        if (file == null || file instanceof SafFile) return null;
        File dir = file.isDirectory() ? file : file.getParentFile();
        for (int depth = 0; dir != null && depth < MAX_ANCESTOR_SEARCH_DEPTH; depth++) {
            if (WebPreviewEligibilityChecker.isProtectedStorageRoot(dir)
                    || FileExplorerWebBadgeResolver.isSystemOrStorageBucket(dir)) {
                break;
            }
            if (!dir.isDirectory() || !dir.canRead()) {
                dir = dir.getParentFile();
                continue;
            }
            ProjectStructureReport report = peekOrLoadPersistentCached(dir);
            if (report != null && report.type == WebProjectType.FOLDER && report.isPreviewable()) {
                return report;
            }
            dir = dir.getParentFile();
        }
        return null;
    }

    private static ProjectStructureReport peekOrLoadPersistentCached(File target) {
        ProjectStructureReport mem = peekCached(target);
        if (mem != null) return mem;
        DetectionCacheStore store = persistentStore;
        if (store == null || target == null || !isTargetAccessible(target)) return null;
        String canonical = resolveCanonicalPath(target);
        DetectionCacheStore.CachedDetectionRecord rec = store.getDetection(canonical);
        if (rec == null) return null;
        if (isRecordMatchingCurrentMetadata(target, rec.lastModified, rec.parentLastModified,
                rec.fileSize, rec.selectedEntry, rec.entryLastModified, rec.entryFileSize)) {
            ProjectStructureReport restored = rec.toReport();
            synchronized (CACHE) {
                CACHE.put(canonical, new CacheRecord(
                        rec.lastModified, rec.parentLastModified, rec.fileSize,
                        rec.entryLastModified, rec.entryFileSize, restored));
            }
            return restored;
        }
        store.deleteDetection(canonical);
        return null;
    }

    public static void detectAsync(File target, DetectionCallback callback) {
        if (target == null || callback == null) return;
        ProjectStructureReport cached = peekCached(target);
        if (cached != null) {
            callback.onDetected(cached);
            return;
        }

        final String flightKey = buildFlightKey(target);
        final boolean isLeader;
        synchronized (IN_FLIGHT) {
            List<DetectionCallback> waiters = IN_FLIGHT.get(flightKey);
            if (waiters != null) {
                waiters.add(callback);
                return;
            }
            IN_FLIGHT.put(flightKey, waiters = new ArrayList<>(2));
            waiters.add(callback);
            isLeader = true;
        }

        if (isLeader) {
            AppExecutors.io().execute(() -> {
                ProjectStructureReport report = null;
                try {
                    report = detectSync(target);
                } finally {
                    if (report == null) {
                        report = new ProjectStructureReport();
                        report.status = DetectionStatus.UNSUPPORTED;
                    }
                    List<DetectionCallback> toNotify;
                    synchronized (IN_FLIGHT) {
                        toNotify = IN_FLIGHT.remove(flightKey);
                    }
                    if (toNotify != null) {
                        for (DetectionCallback cb : toNotify) {
                            cb.onDetected(report);
                        }
                    }
                }
            });
        }
    }
    public static ProjectStructureReport detectSync(File target) {
        if (target == null || !isTargetAccessible(target)) {
            if (target != null) {
                invalidate(target.getPath());
            }
            ProjectStructureReport missing = new ProjectStructureReport();
            missing.status = DetectionStatus.UNSUPPORTED;
            return missing;
        }

        ProjectStructureReport memOrPersisted = peekOrLoadPersistentCached(target);
        if (memOrPersisted != null) {
            return memOrPersisted;
        }

        String canonicalKey = resolveCanonicalPath(target);
        long mtime = target.lastModified();
        long parentMtime = WebProjectFileFacts.resolveParentMtime(target);
        long len = target.isDirectory() ? 0L : target.length();

        ProjectStructureReport report = new ProjectStructureReport();
        if (target instanceof SafFile saf) {
            report = saf.isDirectory() ? analyzeSafFolder(saf) : analyzeSafFile(saf);
        } else if (target.isDirectory()) {
            report = analyzeLocalFolder(target);
        } else {
            String lower = target.getName().toLowerCase(Locale.ROOT);
            String ext = HtmlEntryPointResolver.extensionOf(lower);
            if (HtmlEntryPointResolver.isHtmlFileName(lower)) {
                if (target.isFile() && target.canRead() && !WebProjectFileFacts.looksLikeBinary(target)) {
                    report = HtmlProjectAnalyzer.analyzeHtmlFile(target);
                } else {
                    report.type = WebProjectType.HTML_FILE;
                    report.rootPath = target.getAbsolutePath();
                    report.displayTitle = target.getName();
                    report.status = DetectionStatus.UNSUPPORTED;
                }
            } else if (lower.endsWith(".zip") || (!HtmlEntryPointResolver.isWebSupportingAssetName(lower)
                    && !EXCLUDED_ARCHIVE_EXTENSIONS.contains(ext)
                    && ArchiveBrowseUtil.isZipLike(target))) {
                report = ArchiveProjectAnalyzer.inspect(target).overallReport;
            } else {
                // CSS, JS, images, fonts, APKs, etc. are NOT standalone web projects
                report.type = WebProjectType.HTML_FILE;
                report.rootPath = target.getAbsolutePath();
                report.displayTitle = target.getName();
                report.status = DetectionStatus.UNSUPPORTED;
            }
        }

        long entryMtime = 0L, entrySize = 0L;
        if (target.isDirectory() && report.selectedEntry != null && !report.selectedEntry.isEmpty()) {
            File entryFile = new File(target, report.selectedEntry);
            if (entryFile.isFile()) {
                entryMtime = entryFile.lastModified();
                entrySize = entryFile.length();
            }
        }

        synchronized (CACHE) {
            CACHE.put(canonicalKey, new CacheRecord(mtime, parentMtime, len, entryMtime, entrySize, report));
        }
        DetectionCacheStore store = persistentStore;
        if (store != null && !(target instanceof SafFile)) {
            store.upsertDetection(DetectionCacheStore.CachedDetectionRecord.fromReport(
                    canonicalKey, len, mtime, parentMtime, entryMtime, entrySize, report));
        }
        return report;
    }

    private static void evictEntry(String canonicalKey, String rawPath) {
        synchronized (CACHE) {
            if (canonicalKey != null) CACHE.remove(canonicalKey);
            if (rawPath != null) CACHE.remove(rawPath);
        }
        DetectionCacheStore store = persistentStore;
        if (store != null) {
            AppExecutors.io().execute(() -> {
                if (canonicalKey != null) store.deleteDetection(canonicalKey);
                if (rawPath != null && !rawPath.equals(canonicalKey)) store.deleteDetection(rawPath);
            });
        }
    }

    private static boolean isTargetAccessible(File target) {
        if (target == null) return false;
        if (target instanceof SafFile) return target.exists();
        return target.exists() && (target.isDirectory() || target.isFile()) && target.canRead();
    }

    private static boolean isRecordMatchingCurrentMetadata(
            File target,
            long cachedMtime,
            long cachedParentMtime,
            long cachedLength,
            String selectedEntry,
            long cachedEntryMtime,
            long cachedEntrySize) {
        if (!isTargetAccessible(target)) return false;
        long mtime = target.lastModified();
        long parentMtime = WebProjectFileFacts.resolveParentMtime(target);
        long len = target.isDirectory() ? 0L : target.length();
        if (mtime != cachedMtime || parentMtime != cachedParentMtime || len != cachedLength) {
            return false;
        }
        if (target.isDirectory() && !(target instanceof SafFile)
                && selectedEntry != null && !selectedEntry.isEmpty()) {
            File entryFile = new File(target, selectedEntry);
            if (!entryFile.isFile() || !entryFile.canRead()) {
                return false;
            }
            if (entryFile.lastModified() != cachedEntryMtime || entryFile.length() != cachedEntrySize) {
                return false;
            }
        }
        return true;
    }

    public static boolean looksLikeBinary(File file) {
        return WebProjectFileFacts.looksLikeBinary(file);
    }

    private static String buildFlightKey(File target) {
        long mtime = target.lastModified(), parentMtime = WebProjectFileFacts.resolveParentMtime(target);
        long len = target.isDirectory() ? 0L : target.length();
        return resolveCanonicalPath(target) + "|" + mtime + "|" + parentMtime + "|" + len;
    }

    private static ProjectStructureReport analyzeLocalFolder(File folder) {
        ProjectStructureReport report = new ProjectStructureReport();
        report.type = WebProjectType.FOLDER;
        report.rootPath = folder.getAbsolutePath();
        report.displayTitle = folder.getName();

        if (!folder.canRead() || FileExplorerWebBadgeResolver.isSystemOrStorageBucket(folder)) {
            report.status = DetectionStatus.UNSUPPORTED;
            return report;
        }

        // Fast fail O(direct children): a folder is ONLY an actual web project if it has a
        // direct depth-0 readable HTML/HTM entry point at its root (never nested subfolder hits).
        if (!WebProjectFileFacts.hasDirectRootHtmlFile(folder)) {
            report.status = DetectionStatus.UNSUPPORTED;
            return report;
        }

        List<String> files = WebProjectFileFacts.scanLocalFilesBounded(folder, MAX_DIR_DEPTH, MAX_DIR_FILES);
        report.allFiles = files;
        HtmlEntryPointResolver.populateAssetCounts(report, files);
        report.entryPoints = HtmlEntryPointResolver.findAndRankEntries(files);

        if (!report.entryPoints.isEmpty()) {
            HtmlEntryPoint primary = report.entryPoints.get(0);
            report.selectedEntry = primary.relativePath;
            File entryFile = new File(folder, primary.relativePath);
            String html = HtmlEntryPointResolver.readTextCapped(entryFile);
            report.missingDependencies = HtmlEntryPointResolver.findMissingDependencies(
                    primary.relativePath, html, new HashSet<>(files), folder);
        }
        report.status = HtmlEntryPointResolver.computeStatus(report.entryPoints, report.missingDependencies);
        return report;
    }

    private static ProjectStructureReport analyzeSafFile(SafFile safFile) {
        ProjectStructureReport report = new ProjectStructureReport();
        report.type = WebProjectType.SAF_TREE;
        report.rootPath = safFile.getPath();
        report.displayTitle = safFile.getName();
        if (!HtmlEntryPointResolver.isHtmlFileName(safFile.getName())) {
            report.status = DetectionStatus.UNSUPPORTED;
            return report;
        }
        List<String> files = List.of(safFile.getName());
        report.allFiles = files;
        HtmlEntryPointResolver.populateAssetCounts(report, files);
        report.entryPoints = HtmlEntryPointResolver.findAndRankEntries(files);
        report.selectedEntry = safFile.getName();
        try (InputStream in = SafFs.openInput(safFile)) {
            String html = HtmlEntryPointResolver.readTextCapped(in);
            report.missingDependencies = HtmlEntryPointResolver.findMissingDependencies(
                    safFile.getName(), html, new HashSet<>(files), null);
        } catch (Exception ignored) {
        }
        report.status = HtmlEntryPointResolver.computeStatus(report.entryPoints, report.missingDependencies);
        return report;
    }

    private static ProjectStructureReport analyzeSafFolder(SafFile safDir) {
        ProjectStructureReport report = new ProjectStructureReport();
        report.type = WebProjectType.SAF_TREE;
        report.rootPath = safDir.getPath();
        report.displayTitle = safDir.getName();

        if (FileExplorerWebBadgeResolver.isSystemOrStorageBucket(safDir)) {
            report.status = DetectionStatus.UNSUPPORTED;
            return report;
        }

        List<SafFile> directChildren = SafFs.children(safDir);
        boolean hasDirectHtml = false;
        if (directChildren != null) {
            for (SafFile kid : directChildren) {
                if (kid != null && !kid.isDirectory() && HtmlEntryPointResolver.isHtmlFileName(kid.getName())) {
                    hasDirectHtml = true;
                    break;
                }
            }
        }
        if (!hasDirectHtml) {
            report.status = DetectionStatus.UNSUPPORTED;
            return report;
        }

        List<String> relFiles = new ArrayList<>();
        scanSafRecursive(safDir, "", 0, relFiles);
        report.allFiles = relFiles;
        HtmlEntryPointResolver.populateAssetCounts(report, relFiles);
        report.entryPoints = HtmlEntryPointResolver.findAndRankEntries(relFiles);

        if (!report.entryPoints.isEmpty()) {
            report.selectedEntry = report.entryPoints.get(0).relativePath;
            SafFile primarySaf = findSafByRelPath(safDir, report.selectedEntry);
            if (primarySaf != null) {
                try (InputStream in = SafFs.openInput(primarySaf)) {
                    String html = HtmlEntryPointResolver.readTextCapped(in);
                    report.missingDependencies = HtmlEntryPointResolver.findMissingDependencies(
                            report.selectedEntry, html, new HashSet<>(relFiles), null);
                } catch (Exception ignored) {
                }
            }
        }
        report.status = HtmlEntryPointResolver.computeStatus(report.entryPoints, report.missingDependencies);
        return report;
    }

    private static void scanSafRecursive(SafFile dir, String prefix, int depth, List<String> out) {
        if (depth > MAX_DIR_DEPTH || out.size() >= MAX_DIR_FILES) return;
        List<SafFile> kids = SafFs.children(dir);
        if (kids == null) return;
        for (SafFile kid : kids) {
            if (out.size() >= MAX_DIR_FILES) break;
            String name = kid.getName();
            if (name == null || name.startsWith(".")) continue;
            String rel = prefix.isEmpty() ? name : prefix + "/" + name;
            if (kid.isDirectory()) {
                if ("node_modules".equals(name) || ".git".equals(name)) continue;
                scanSafRecursive(kid, rel, depth + 1, out);
            } else {
                out.add(rel);
            }
        }
    }

    public static SafFile findSafByRelPath(SafFile root, String relPath) {
        if (root == null || relPath == null) return null;
        String clean = HtmlEntryPointResolver.normalizeRelativePath(relPath);
        if (clean.isEmpty()) return root;
        String[] parts = clean.split("/");
        SafFile current = root;
        for (String part : parts) {
            List<SafFile> kids = SafFs.children(current);
            if (kids == null) return null;
            SafFile next = null;
            for (SafFile k : kids) {
                if (part.equals(k.getName())) {
                    next = k;
                    break;
                }
            }
            if (next == null) return null;
            current = next;
        }
        return current;
    }

    public static List<String> scanLocalFilesBounded(File root, int maxDepth, int maxFiles) {
        return WebProjectFileFacts.scanLocalFilesBounded(root, maxDepth, maxFiles);
    }
}
