package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.DetectionCacheStore;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;

/**
 * Inspects ZIP archives without eager full extraction, detects single or multiple
 * embedded web projects using structural project rules, checks dependencies, and extracts
 * required files safely with strict ZIP Slip and size-limit protection.
 */
public final class ArchiveProjectAnalyzer {

    private static final int MAX_INSPECT_ENTRIES = 6000;
    private static final int MAX_EXTRACT_FILES = 4000;
    private static final long MAX_EXTRACT_TOTAL_BYTES = 200L * 1024L * 1024L;
    private static final long MAX_SINGLE_ENTRY_BYTES = 64L * 1024L * 1024L;
    private static final int CACHE_SIZE = 128;

    private record CacheEntry(long mtime, long length, ArchiveInspectionResult result) {}

    private static final Map<String, CacheEntry> ARCHIVE_CACHE = new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CacheEntry> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    public static final class ArchiveSubProject {
        public final String subdirPrefix; // "" for archive root, or "site-a/"
        public final String displayName;
        public final ProjectStructureReport report;

        public ArchiveSubProject(String subdirPrefix, String displayName, ProjectStructureReport report) {
            this.subdirPrefix = subdirPrefix;
            this.displayName = displayName;
            this.report = report;
        }
    }

    public static final class ArchiveInspectionResult {
        public final ProjectStructureReport overallReport;
        public final List<ArchiveSubProject> subProjects;
        public final boolean hasZipSlipViolation;
        public final String errorMessage;

        public ArchiveInspectionResult(ProjectStructureReport overallReport,
                                       List<ArchiveSubProject> subProjects,
                                       boolean hasZipSlipViolation,
                                       String errorMessage) {
            this.overallReport = overallReport;
            this.subProjects = subProjects;
            this.hasZipSlipViolation = hasZipSlipViolation;
            this.errorMessage = errorMessage;
        }
    }

    private ArchiveProjectAnalyzer() {}

    public static void invalidate(String path) {
        if (path == null) return;
        String canonical = WebProjectDetector.resolveCanonicalPath(new File(path));
        synchronized (ARCHIVE_CACHE) {
            ARCHIVE_CACHE.remove(path);
            if (canonical != null) ARCHIVE_CACHE.remove(canonical);
        }
        DetectionCacheStore store = WebProjectDetector.getPersistentStore();
        if (store != null) {
            store.deleteArchive(canonical != null ? canonical : path);
            if (canonical != null && !canonical.equals(path)) {
                store.deleteArchive(path);
            }
        }
    }

    public static void clearCache() {
        synchronized (ARCHIVE_CACHE) {
            ARCHIVE_CACHE.clear();
        }
        DetectionCacheStore store = WebProjectDetector.getPersistentStore();
        if (store != null) {
            store.clearArchives();
        }
    }

    public static void clearMemoryCacheOnlyForTest() {
        synchronized (ARCHIVE_CACHE) {
            ARCHIVE_CACHE.clear();
        }
    }

    /**
     * Validates a raw ZIP entry name against path traversal / ZIP Slip patterns.
     */
    public static boolean isSafeEntryName(String rawName) {
        if (rawName == null || rawName.isEmpty()) return false;
        if (rawName.indexOf('\0') >= 0) return false;
        String normalized = rawName.replace('\\', '/');
        if (normalized.startsWith("/")) return false;
        // Reject Windows drive letter paths like C:/...
        if (normalized.length() >= 2 && Character.isLetter(normalized.charAt(0)) && normalized.charAt(1) == ':') {
            return false;
        }
        String[] segments = normalized.split("/");
        for (String seg : segments) {
            if ("..".equals(seg)) return false;
        }
        return true;
    }

    /**
     * Resolves a relative path safely inside {@code destRoot}, verifying the canonical
     * path cannot escape {@code destRoot}.
     */
    public static File resolveSafeChild(File destRoot, String relativePath) throws IOException {
        if (destRoot == null || !isSafeEntryName(relativePath)) {
            throw new SecurityException("Unsafe archive entry path rejected: " + relativePath);
        }
        String clean = HtmlEntryPointResolver.normalizeRelativePath(relativePath);
        if (clean.isEmpty()) {
            throw new SecurityException("Empty archive entry path rejected");
        }
        String rootCanonical = destRoot.getCanonicalPath();
        File target = new File(destRoot, clean);
        String targetCanonical = target.getCanonicalPath();
        if (!targetCanonical.equals(rootCanonical)
                && !targetCanonical.startsWith(rootCanonical + File.separator)) {
            throw new SecurityException("ZIP Slip attempt blocked: " + relativePath);
        }
        return target;
    }

    /**
     * Inspects a ZIP archive without extracting it to disk. Reads only the central directory
     * and the selected HTML entry point (in-memory) to detect valid web project structures
     * and missing local references. Uses persistent cache across app launches when archive
     * metadata (canonical path, size, lastModified) is unchanged.
     */
    public static ArchiveInspectionResult inspect(File archiveFile) {
        if (archiveFile == null || !archiveFile.isFile() || !archiveFile.canRead()) {
            if (archiveFile != null) {
                invalidate(archiveFile.getPath());
            }
            ProjectStructureReport missing = new ProjectStructureReport();
            missing.type = WebProjectType.ARCHIVE;
            missing.rootPath = archiveFile == null ? "" : archiveFile.getAbsolutePath();
            missing.displayTitle = archiveFile == null ? "" : archiveFile.getName();
            missing.status = DetectionStatus.UNSUPPORTED;
            return new ArchiveInspectionResult(missing, new ArrayList<>(), false, "Archive not found");
        }

        String cacheKey = WebProjectDetector.resolveCanonicalPath(archiveFile);
        long mtime = archiveFile.lastModified();
        long len = archiveFile.length();
        synchronized (ARCHIVE_CACHE) {
            CacheEntry hit = ARCHIVE_CACHE.get(cacheKey);
            if (hit != null && hit.mtime == mtime && hit.length == len) {
                return hit.result;
            }
        }

        DetectionCacheStore store = WebProjectDetector.getPersistentStore();
        if (store != null) {
            DetectionCacheStore.CachedArchiveRecord persisted = store.getArchive(cacheKey);
            if (persisted != null) {
                if (persisted.lastModified == mtime && persisted.fileSize == len) {
                    ArchiveInspectionResult restored = persisted.toInspectionResult();
                    synchronized (ARCHIVE_CACHE) {
                        ARCHIVE_CACHE.put(cacheKey, new CacheEntry(mtime, len, restored));
                    }
                    return restored;
                } else {
                    store.deleteArchive(cacheKey);
                }
            }
        }

        ProjectStructureReport overall = new ProjectStructureReport();
        overall.type = WebProjectType.ARCHIVE;
        overall.rootPath = archiveFile.getAbsolutePath();
        overall.displayTitle = archiveFile.getName();

        List<String> allSafeFiles = new ArrayList<>();
        boolean zipSlipFound = false;

        try (ZipFile zip = new ZipFile(archiveFile)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            int count = 0;
            while (entries.hasMoreElements() && count < MAX_INSPECT_ENTRIES) {
                ZipEntry ze = entries.nextElement();
                count++;
                String raw = ze.getName();
                if (!isSafeEntryName(raw)) {
                    zipSlipFound = true;
                    continue;
                }
                if (ze.isDirectory()) continue;
                String norm = HtmlEntryPointResolver.normalizeRelativePath(raw);
                if (!norm.isEmpty() && !isIgnoredArchiveMetadata(norm)) {
                    allSafeFiles.add(norm);
                }
            }

            overall.allFiles = allSafeFiles;
            HtmlEntryPointResolver.populateAssetCounts(overall, allSafeFiles);

            List<ArchiveSubProject> subProjects = detectSubProjects(archiveFile.getName(), allSafeFiles, zip);
            if (!subProjects.isEmpty()) {
                ArchiveSubProject primarySub = subProjects.get(0);
                List<HtmlEntryPoint> combinedEntries = new ArrayList<>();
                for (ArchiveSubProject sub : subProjects) {
                    String prefix = sub.subdirPrefix == null ? "" : sub.subdirPrefix;
                    for (HtmlEntryPoint ep : sub.report.entryPoints) {
                        String fullRel = prefix + ep.relativePath;
                        combinedEntries.add(new HtmlEntryPoint(fullRel, fullRel, ep.priorityScore, ep.isIndex));
                    }
                }
                overall.entryPoints = combinedEntries;
                String firstPrefix = primarySub.subdirPrefix == null ? "" : primarySub.subdirPrefix;
                overall.selectedEntry = primarySub.report.selectedEntry == null || primarySub.report.selectedEntry.isEmpty()
                        ? ""
                        : firstPrefix + primarySub.report.selectedEntry;
                overall.missingDependencies = primarySub.report.missingDependencies != null
                        ? new ArrayList<>(primarySub.report.missingDependencies)
                        : new ArrayList<>();
                overall.status = primarySub.report.status;
            } else {
                overall.entryPoints = Collections.emptyList();
                overall.selectedEntry = "";
                overall.missingDependencies = Collections.emptyList();
                overall.status = DetectionStatus.UNSUPPORTED;
            }

            ArchiveInspectionResult result = new ArchiveInspectionResult(overall, subProjects, zipSlipFound, null);
            synchronized (ARCHIVE_CACHE) {
                ARCHIVE_CACHE.put(cacheKey, new CacheEntry(mtime, len, result));
            }
            if (store != null) {
                store.upsertArchive(DetectionCacheStore.CachedArchiveRecord
                        .fromInspectionResult(cacheKey, len, mtime, result));
            }
            return result;
        } catch (Exception e) {
            overall.status = DetectionStatus.UNSUPPORTED;
            ArchiveInspectionResult err = new ArchiveInspectionResult(overall, new ArrayList<>(), zipSlipFound, e.getMessage());
            synchronized (ARCHIVE_CACHE) {
                ARCHIVE_CACHE.put(cacheKey, new CacheEntry(mtime, len, err));
            }
            if (store != null) {
                store.upsertArchive(DetectionCacheStore.CachedArchiveRecord
                        .fromInspectionResult(cacheKey, len, mtime, err));
            }
            return err;
        }
    }

    public enum StreamCheckResult {
        VALID_WEB_PROJECT,
        NO_HTML_FOUND,
        CORRUPT_OR_UNREADABLE
    }

    /**
     * Inspects a streamed ZIP archive (such as a {@code content://} URI) without extracting
     * files to disk. Detects whether it contains a structurally valid web project
     * (root HTML or top-level project directory with direct HTML).
     */
    public static StreamCheckResult inspectStreamContainsHtml(InputStream rawStream) {
        if (rawStream == null) return StreamCheckResult.CORRUPT_OR_UNREADABLE;
        int entryCount = 0;
        List<String> safeFiles = new ArrayList<>();
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(rawStream))) {
            ZipEntry entry;
            while (entryCount < MAX_INSPECT_ENTRIES && (entry = zis.getNextEntry()) != null) {
                entryCount++;
                String name = entry.getName();
                if (!isSafeEntryName(name)) {
                    zis.closeEntry();
                    continue;
                }
                if (!entry.isDirectory()) {
                    String norm = HtmlEntryPointResolver.normalizeRelativePath(name);
                    if (!norm.isEmpty() && !isIgnoredArchiveMetadata(norm)) {
                        safeFiles.add(norm);
                    }
                }
                zis.closeEntry();
            }
            if (entryCount == 0) {
                return StreamCheckResult.CORRUPT_OR_UNREADABLE;
            }
            return hasStructuralWebProject(safeFiles)
                    ? StreamCheckResult.VALID_WEB_PROJECT
                    : StreamCheckResult.NO_HTML_FOUND;
        } catch (Exception e) {
            return StreamCheckResult.CORRUPT_OR_UNREADABLE;
        }
    }

    private static boolean hasStructuralWebProject(List<String> files) {
        if (files == null || files.isEmpty()) return false;
        for (String f : files) {
            if (!HtmlEntryPointResolver.isHtmlFileName(f)) continue;
            int firstSlash = f.indexOf('/');
            // Depth 0 (root index.html) OR Depth 1 (topFolder/index.html)
            if (firstSlash < 0 || f.indexOf('/', firstSlash + 1) < 0) {
                return true;
            }
        }
        return false;
    }

    private static List<ArchiveSubProject> detectSubProjects(
            String archiveName, List<String> allFiles, ZipFile zip) {
        List<ArchiveSubProject> out = new ArrayList<>();
        if (allFiles.isEmpty()) return out;

        // 1. Project at ZIP root: must contain a direct depth-0 HTML/HTM entry point
        boolean hasRootHtml = hasDirectHtml(allFiles);
        if (hasRootHtml) {
            List<HtmlEntryPoint> rootEntries = HtmlEntryPointResolver.findAndRankEntries(allFiles);
            if (!rootEntries.isEmpty()) {
                ProjectStructureReport rootReport = new ProjectStructureReport();
                rootReport.type = WebProjectType.ARCHIVE;
                rootReport.displayTitle = stripZipExt(archiveName);
                rootReport.allFiles = allFiles;
                rootReport.entryPoints = rootEntries;
                rootReport.selectedEntry = rootEntries.get(0).relativePath;
                HtmlEntryPointResolver.populateAssetCounts(rootReport, allFiles);
                String htmlText = readZipEntryText(zip, rootReport.selectedEntry);
                rootReport.missingDependencies = HtmlEntryPointResolver.findMissingDependencies(
                        rootReport.selectedEntry, htmlText, new HashSet<>(allFiles), null);
                rootReport.status = HtmlEntryPointResolver.computeStatus(rootEntries, rootReport.missingDependencies);
                out.add(new ArchiveSubProject("", rootReport.displayTitle, rootReport));
            }
            return out;
        }

        // 2. No root HTML: inspect top-level directories only.
        // A top-level directory qualifies as an identifiable web project ONLY if it has a
        // direct HTML/HTM entry point at its own root (depth 1 in archive, e.g. MySite/index.html).
        // Deeply nested arbitrary HTML files (e.g. docs/sub/page.html) do NOT trigger detection.
        Map<String, List<String>> grouped = new LinkedHashMap<>();
        for (String f : allFiles) {
            int slash = f.indexOf('/');
            if (slash <= 0) continue;
            String top = f.substring(0, slash);
            String rel = f.substring(slash + 1);
            if (!rel.isEmpty()) {
                grouped.computeIfAbsent(top, k -> new ArrayList<>()).add(rel);
            }
        }

        for (Map.Entry<String, List<String>> e : grouped.entrySet()) {
            List<String> dirFiles = e.getValue();
            if (!hasDirectHtml(dirFiles)) continue;

            List<HtmlEntryPoint> subEntries = HtmlEntryPointResolver.findAndRankEntries(dirFiles);
            if (subEntries.isEmpty()) continue;

            ProjectStructureReport subReport = new ProjectStructureReport();
            subReport.type = WebProjectType.ARCHIVE;
            subReport.displayTitle = e.getKey();
            subReport.allFiles = dirFiles;
            subReport.entryPoints = subEntries;
            subReport.selectedEntry = subEntries.get(0).relativePath;
            HtmlEntryPointResolver.populateAssetCounts(subReport, dirFiles);
            String fullZipEntry = e.getKey() + "/" + subReport.selectedEntry;
            String htmlText = readZipEntryText(zip, fullZipEntry);
            subReport.missingDependencies = HtmlEntryPointResolver.findMissingDependencies(
                    subReport.selectedEntry, htmlText, new HashSet<>(dirFiles), null);
            subReport.status = HtmlEntryPointResolver.computeStatus(subEntries, subReport.missingDependencies);
            out.add(new ArchiveSubProject(e.getKey() + "/", e.getKey(), subReport));
        }

        return out;
    }

    private static boolean hasDirectHtml(List<String> relativeFiles) {
        if (relativeFiles == null) return false;
        for (String f : relativeFiles) {
            if (!f.contains("/") && HtmlEntryPointResolver.isHtmlFileName(f)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isIgnoredArchiveMetadata(String normPath) {
        if (normPath.startsWith("__MACOSX/") || "__MACOSX".equals(normPath)) return true;
        int slash = normPath.lastIndexOf('/');
        String fileName = slash >= 0 ? normPath.substring(slash + 1) : normPath;
        return ".DS_Store".equalsIgnoreCase(fileName) || fileName.startsWith("._");
    }

    /**
     * Safely extracts ONLY the files belonging to {@code subdirPrefix} (or entire archive if empty)
     * into {@code destWorkspace}, enforcing ZIP Slip canonical verification and size bounds.
     */
    public static int extractProjectWorkspace(File archiveFile, String subdirPrefix, File destWorkspace) throws IOException {
        if (archiveFile == null || !archiveFile.isFile()) {
            throw new IOException("Archive file missing");
        }
        if (destWorkspace.exists()) {
            deleteRecursively(destWorkspace);
        }
        if (!destWorkspace.mkdirs() && !destWorkspace.isDirectory()) {
            throw new IOException("Could not create workspace directory");
        }

        String normalizedPrefix = subdirPrefix == null ? "" : HtmlEntryPointResolver.normalizeRelativePath(subdirPrefix);
        if (!normalizedPrefix.isEmpty() && !normalizedPrefix.endsWith("/")) {
            normalizedPrefix += "/";
        }

        int extractedCount = 0;
        long totalBytes = 0;

        try (ZipFile zip = new ZipFile(archiveFile)) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            byte[] buffer = new byte[16384];
            while (entries.hasMoreElements()) {
                ZipEntry ze = entries.nextElement();
                String rawName = ze.getName();
                if (!isSafeEntryName(rawName)) {
                    throw new SecurityException("ZIP Slip blocked for entry: " + rawName);
                }
                if (ze.isDirectory()) continue;

                String norm = HtmlEntryPointResolver.normalizeRelativePath(rawName);
                if (!normalizedPrefix.isEmpty()) {
                    if (!norm.startsWith(normalizedPrefix)) continue;
                    norm = norm.substring(normalizedPrefix.length());
                }
                if (norm.isEmpty()) continue;

                if (++extractedCount > MAX_EXTRACT_FILES) {
                    throw new IOException("Archive exceeds safe file count limit");
                }
                long declaredSize = ze.getSize();
                if (declaredSize > MAX_SINGLE_ENTRY_BYTES) {
                    throw new IOException("Archive entry exceeds safe size limit: " + norm);
                }

                File outFile = resolveSafeChild(destWorkspace, norm);
                File parent = outFile.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) {
                    throw new IOException("Failed to create directory: " + parent.getAbsolutePath());
                }

                try (InputStream in = zip.getInputStream(ze);
                     OutputStream out = new FileOutputStream(outFile)) {
                    int n;
                    long entryBytes = 0;
                    while ((n = in.read(buffer)) != -1) {
                        entryBytes += n;
                        totalBytes += n;
                        if (entryBytes > MAX_SINGLE_ENTRY_BYTES || totalBytes > MAX_EXTRACT_TOTAL_BYTES) {
                            throw new IOException("Archive exceeds safe extraction size limit");
                        }
                        out.write(buffer, 0, n);
                    }
                }
            }
        }
        return extractedCount;
    }

    private static String readZipEntryText(ZipFile zip, String entryPath) {
        if (zip == null || entryPath == null) return "";
        ZipEntry ze = zip.getEntry(entryPath);
        if (ze == null) return "";
        try (InputStream in = zip.getInputStream(ze)) {
            return HtmlEntryPointResolver.readTextCapped(in);
        } catch (Exception e) {
            return "";
        }
    }

    private static String stripZipExt(String name) {
        if (name == null) return "Web Project";
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    public static void deleteRecursively(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteRecursively(c);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
