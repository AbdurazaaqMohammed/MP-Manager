package io.github.abdurazaaqmohammed.feature.webpreview.detector;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;

/**
 * Abstraction for durable persistence of web project detection and ZIP archive inspection metadata
 * so verified projects, HTML files, and ZIP archives are restored across app launches without
 * redundant recursive directory traversal or archive re-parsing.
 */
public interface DetectionCacheStore {

    Gson GSON = new Gson();
    Type STRING_LIST_TYPE = new TypeToken<List<String>>() {}.getType();
    Type ENTRY_LIST_TYPE = new TypeToken<List<HtmlEntryPoint>>() {}.getType();
    Type SUBPROJECT_LIST_TYPE = new TypeToken<List<SerializedSubProject>>() {}.getType();

    final class CachedDetectionRecord {
        public String canonicalPath;
        public String itemType;
        public String detectionStatus;
        public String selectedEntry;
        public String displayTitle;
        public String rootPath;
        public String entryPointsJson;
        public String missingDepsJson;
        public String allFilesJson;
        public int htmlCount;
        public int cssCount;
        public int jsCount;
        public int imageCount;
        public int fontCount;
        public int otherAssetCount;
        public long fileSize;
        public long lastModified;
        public long parentLastModified;
        public long entryLastModified;
        public long entryFileSize;
        public long updatedAt;

        public ProjectStructureReport toReport() {
            ProjectStructureReport report = new ProjectStructureReport();
            try {
                report.type = itemType != null ? WebProjectType.valueOf(itemType) : WebProjectType.FOLDER;
            } catch (Exception ignored) {
                report.type = WebProjectType.FOLDER;
            }
            try {
                report.status = detectionStatus != null
                        ? DetectionStatus.valueOf(detectionStatus)
                        : DetectionStatus.UNSUPPORTED;
            } catch (Exception ignored) {
                report.status = DetectionStatus.UNSUPPORTED;
            }
            report.rootPath = rootPath != null ? rootPath : "";
            report.displayTitle = displayTitle != null ? displayTitle : "";
            report.selectedEntry = selectedEntry != null ? selectedEntry : "";
            report.htmlCount = htmlCount;
            report.cssCount = cssCount;
            report.jsCount = jsCount;
            report.imageCount = imageCount;
            report.fontCount = fontCount;
            report.otherAssetCount = otherAssetCount;
            report.entryPoints = decodeEntries(entryPointsJson);
            report.missingDependencies = decodeStringList(missingDepsJson);
            report.allFiles = decodeStringList(allFilesJson);
            return report;
        }

        public static CachedDetectionRecord fromReport(
                String canonicalPath,
                long fileSize,
                long lastModified,
                long parentLastModified,
                long entryLastModified,
                long entryFileSize,
                ProjectStructureReport report) {
            CachedDetectionRecord r = new CachedDetectionRecord();
            r.canonicalPath = canonicalPath;
            r.itemType = report != null && report.type != null ? report.type.name() : WebProjectType.FOLDER.name();
            r.detectionStatus = report != null && report.status != null
                    ? report.status.name() : DetectionStatus.UNSUPPORTED.name();
            r.selectedEntry = report != null && report.selectedEntry != null ? report.selectedEntry : "";
            r.displayTitle = report != null && report.displayTitle != null ? report.displayTitle : "";
            r.rootPath = report != null && report.rootPath != null ? report.rootPath : "";
            r.entryPointsJson = report != null ? GSON.toJson(report.entryPoints, ENTRY_LIST_TYPE) : "[]";
            r.missingDepsJson = report != null ? GSON.toJson(report.missingDependencies, STRING_LIST_TYPE) : "[]";
            r.allFilesJson = report != null ? GSON.toJson(report.allFiles, STRING_LIST_TYPE) : "[]";
            r.htmlCount = report != null ? report.htmlCount : 0;
            r.cssCount = report != null ? report.cssCount : 0;
            r.jsCount = report != null ? report.jsCount : 0;
            r.imageCount = report != null ? report.imageCount : 0;
            r.fontCount = report != null ? report.fontCount : 0;
            r.otherAssetCount = report != null ? report.otherAssetCount : 0;
            r.fileSize = fileSize;
            r.lastModified = lastModified;
            r.parentLastModified = parentLastModified;
            r.entryLastModified = entryLastModified;
            r.entryFileSize = entryFileSize;
            r.updatedAt = System.currentTimeMillis();
            return r;
        }
    }

    final class SerializedSubProject {
        public String subdirPrefix;
        public String displayName;
        public ProjectStructureReport report;

        public SerializedSubProject() {}

        public SerializedSubProject(String subdirPrefix, String displayName, ProjectStructureReport report) {
            this.subdirPrefix = subdirPrefix;
            this.displayName = displayName;
            this.report = report;
        }
    }

    final class CachedArchiveRecord {
        public String canonicalPath;
        public long fileSize;
        public long lastModified;
        public boolean hasZipSlipViolation;
        public String errorMessage;
        public String overallReportJson;
        public String subProjectsJson;
        public long updatedAt;

        public ArchiveProjectAnalyzer.ArchiveInspectionResult toInspectionResult() {
            ProjectStructureReport overall = null;
            if (overallReportJson != null && !overallReportJson.isEmpty()) {
                try {
                    overall = GSON.fromJson(overallReportJson, ProjectStructureReport.class);
                } catch (Exception ignored) {
                }
            }
            if (overall == null) {
                overall = new ProjectStructureReport();
                overall.type = WebProjectType.ARCHIVE;
                overall.status = DetectionStatus.UNSUPPORTED;
            }
            if (overall.entryPoints == null) overall.entryPoints = new ArrayList<>();
            if (overall.missingDependencies == null) overall.missingDependencies = new ArrayList<>();
            if (overall.allFiles == null) overall.allFiles = new ArrayList<>();

            List<ArchiveProjectAnalyzer.ArchiveSubProject> subs = new ArrayList<>();
            if (subProjectsJson != null && !subProjectsJson.isEmpty()) {
                try {
                    List<SerializedSubProject> parsed = GSON.fromJson(subProjectsJson, SUBPROJECT_LIST_TYPE);
                    if (parsed != null) {
                        for (SerializedSubProject sp : parsed) {
                            if (sp == null || sp.report == null) continue;
                            if (sp.report.entryPoints == null) sp.report.entryPoints = new ArrayList<>();
                            if (sp.report.missingDependencies == null) sp.report.missingDependencies = new ArrayList<>();
                            if (sp.report.allFiles == null) sp.report.allFiles = new ArrayList<>();
                            subs.add(new ArchiveProjectAnalyzer.ArchiveSubProject(
                                    sp.subdirPrefix != null ? sp.subdirPrefix : "",
                                    sp.displayName != null ? sp.displayName : "",
                                    sp.report));
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            return new ArchiveProjectAnalyzer.ArchiveInspectionResult(
                    overall, subs, hasZipSlipViolation, errorMessage);
        }

        public static CachedArchiveRecord fromInspectionResult(
                String canonicalPath,
                long fileSize,
                long lastModified,
                ArchiveProjectAnalyzer.ArchiveInspectionResult res) {
            CachedArchiveRecord r = new CachedArchiveRecord();
            r.canonicalPath = canonicalPath;
            r.fileSize = fileSize;
            r.lastModified = lastModified;
            r.hasZipSlipViolation = res != null && res.hasZipSlipViolation;
            r.errorMessage = res != null ? res.errorMessage : null;
            r.overallReportJson = res != null && res.overallReport != null
                    ? GSON.toJson(res.overallReport) : "";
            List<SerializedSubProject> subs = new ArrayList<>();
            if (res != null && res.subProjects != null) {
                for (ArchiveProjectAnalyzer.ArchiveSubProject sp : res.subProjects) {
                    if (sp != null) {
                        subs.add(new SerializedSubProject(sp.subdirPrefix, sp.displayName, sp.report));
                    }
                }
            }
            r.subProjectsJson = GSON.toJson(subs, SUBPROJECT_LIST_TYPE);
            r.updatedAt = System.currentTimeMillis();
            return r;
        }
    }

    private static List<String> decodeStringList(String json) {
        if (json == null || json.isEmpty()) return new ArrayList<>();
        try {
            List<String> list = GSON.fromJson(json, STRING_LIST_TYPE);
            return list != null ? new ArrayList<>(list) : new ArrayList<>();
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    private static List<HtmlEntryPoint> decodeEntries(String json) {
        if (json == null || json.isEmpty()) return new ArrayList<>();
        try {
            List<HtmlEntryPoint> list = GSON.fromJson(json, ENTRY_LIST_TYPE);
            return list != null ? new ArrayList<>(list) : new ArrayList<>();
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    CachedDetectionRecord getDetection(String canonicalPath);

    List<CachedDetectionRecord> loadAllDetections(int limit);

    void upsertDetection(CachedDetectionRecord record);

    void deleteDetection(String canonicalPath);

    void clearDetections();

    CachedArchiveRecord getArchive(String canonicalPath);

    void upsertArchive(CachedArchiveRecord record);

    void deleteArchive(String canonicalPath);

    void clearArchives();
}
