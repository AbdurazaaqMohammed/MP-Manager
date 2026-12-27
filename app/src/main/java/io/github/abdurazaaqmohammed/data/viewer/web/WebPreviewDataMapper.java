package io.github.abdurazaaqmohammed.data.viewer.web;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveInspectionResult;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveSubProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry;
import io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.ViewportProfile;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;

/** Package-private converter between pure domain DTOs and legacy web preview records. */
final class WebPreviewDataMapper {

    private WebPreviewDataMapper() {}

    static WebProjectType toDomainType(io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType type) {
        return type == null ? null : WebProjectType.valueOf(type.name());
    }

    static io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType toFeatureType(WebProjectType type) {
        return type == null ? null : io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.valueOf(type.name());
    }

    static DetectionStatus toDomainStatus(io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus status) {
        return status == null ? null : DetectionStatus.valueOf(status.name());
    }

    static io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus toFeatureStatus(DetectionStatus status) {
        return status == null ? null : io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus.valueOf(status.name());
    }

    static ConsoleLogEntry.LogLevel toDomainLogLevel(
            io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry.LogLevel level) {
        return level == null ? null : ConsoleLogEntry.LogLevel.valueOf(level.name());
    }

    static io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry.LogLevel toFeatureLogLevel(
            ConsoleLogEntry.LogLevel level) {
        return level == null ? null : io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry.LogLevel.valueOf(level.name());
    }

    static WebProject toDomainProject(io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject src) {
        if (src == null) return null;
        WebProject dst = new WebProject();
        dst.id = src.id;
        dst.displayName = src.displayName;
        dst.type = toDomainType(src.type);
        dst.originalPath = src.originalPath;
        dst.safTreeUri = src.safTreeUri;
        dst.entryPointRelativePath = src.entryPointRelativePath;
        dst.workspaceCachePath = src.workspaceCachePath;
        dst.archiveProjectSubdir = src.archiveProjectSubdir;
        dst.importTimestamp = src.importTimestamp;
        dst.lastPreviewedTimestamp = src.lastPreviewedTimestamp;
        dst.detectionStatus = toDomainStatus(src.detectionStatus);
        dst.missingDepsCount = src.missingDepsCount;
        dst.availableEntries = src.availableEntries == null ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
        return dst;
    }

    static List<WebProject> toDomainProjectList(
            List<io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject> src) {
        List<WebProject> out = new ArrayList<>();
        if (src != null) {
            for (io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject p : src) {
                if (p != null) out.add(toDomainProject(p));
            }
        }
        return out;
    }

    static io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject toFeatureProject(WebProject src) {
        if (src == null) return null;
        io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject dst =
                new io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject();
        dst.id = src.id;
        dst.displayName = src.displayName;
        dst.type = toFeatureType(src.type);
        dst.originalPath = src.originalPath;
        dst.safTreeUri = src.safTreeUri;
        dst.entryPointRelativePath = src.entryPointRelativePath;
        dst.workspaceCachePath = src.workspaceCachePath;
        dst.archiveProjectSubdir = src.archiveProjectSubdir;
        dst.importTimestamp = src.importTimestamp;
        dst.lastPreviewedTimestamp = src.lastPreviewedTimestamp;
        dst.detectionStatus = toFeatureStatus(src.detectionStatus);
        dst.missingDepsCount = src.missingDepsCount;
        dst.availableEntries = src.availableEntries == null ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
        return dst;
    }

    static void copyWorkspaceState(io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject src,
                                   WebProject dst) {
        if (src == null || dst == null) return;
        dst.workspaceCachePath = src.workspaceCachePath;
        dst.entryPointRelativePath = src.entryPointRelativePath;
        dst.detectionStatus = toDomainStatus(src.detectionStatus);
        dst.missingDepsCount = src.missingDepsCount;
        dst.availableEntries = src.availableEntries == null ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
    }

    static HtmlEntryPoint toDomainEntry(io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint src) {
        if (src == null) return null;
        return new HtmlEntryPoint(src.relativePath, src.displayName, src.priorityScore, src.isIndex);
    }

    static io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint toFeatureEntry(HtmlEntryPoint src) {
        if (src == null) return null;
        return new io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint(
                src.relativePath, src.displayName, src.priorityScore, src.isIndex);
    }

    static ProjectStructureReport toDomainReport(
            io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport src) {
        if (src == null) return null;
        ProjectStructureReport dst = new ProjectStructureReport();
        dst.status = toDomainStatus(src.status);
        dst.type = toDomainType(src.type);
        dst.rootPath = src.rootPath;
        dst.displayTitle = src.displayTitle;
        dst.entryPoints = new ArrayList<>();
        if (src.entryPoints != null) {
            for (io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint ep : src.entryPoints) {
                dst.entryPoints.add(toDomainEntry(ep));
            }
        }
        dst.selectedEntry = src.selectedEntry;
        dst.htmlCount = src.htmlCount;
        dst.cssCount = src.cssCount;
        dst.jsCount = src.jsCount;
        dst.imageCount = src.imageCount;
        dst.fontCount = src.fontCount;
        dst.otherAssetCount = src.otherAssetCount;
        dst.missingDependencies = src.missingDependencies == null
                ? new ArrayList<>() : new ArrayList<>(src.missingDependencies);
        dst.allFiles = src.allFiles == null ? new ArrayList<>() : new ArrayList<>(src.allFiles);
        return dst;
    }

    static io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport toFeatureReport(
            ProjectStructureReport src) {
        if (src == null) return null;
        io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport dst =
                new io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport();
        dst.status = toFeatureStatus(src.status);
        dst.type = toFeatureType(src.type);
        dst.rootPath = src.rootPath;
        dst.displayTitle = src.displayTitle;
        dst.entryPoints = new ArrayList<>();
        if (src.entryPoints != null) {
            for (HtmlEntryPoint ep : src.entryPoints) {
                dst.entryPoints.add(toFeatureEntry(ep));
            }
        }
        dst.selectedEntry = src.selectedEntry;
        dst.htmlCount = src.htmlCount;
        dst.cssCount = src.cssCount;
        dst.jsCount = src.jsCount;
        dst.imageCount = src.imageCount;
        dst.fontCount = src.fontCount;
        dst.otherAssetCount = src.otherAssetCount;
        dst.missingDependencies = src.missingDependencies == null
                ? new ArrayList<>() : new ArrayList<>(src.missingDependencies);
        dst.allFiles = src.allFiles == null ? new ArrayList<>() : new ArrayList<>(src.allFiles);
        return dst;
    }

    static ArchiveInspectionResult toDomainArchiveInspection(ArchiveProjectAnalyzer.ArchiveInspectionResult src) {
        if (src == null) return null;
        List<ArchiveSubProject> subs = new ArrayList<>();
        if (src.subProjects != null) {
            for (ArchiveProjectAnalyzer.ArchiveSubProject sub : src.subProjects) {
                if (sub != null) {
                    subs.add(new ArchiveSubProject(sub.subdirPrefix, sub.displayName, toDomainReport(sub.report)));
                }
            }
        }
        return new ArchiveInspectionResult(
                toDomainReport(src.overallReport), subs, src.hasZipSlipViolation, src.errorMessage);
    }

    static ArchiveProjectAnalyzer.ArchiveSubProject toFeatureSubProject(ArchiveSubProject src) {
        if (src == null) return null;
        return new ArchiveProjectAnalyzer.ArchiveSubProject(
                src.subdirPrefix, src.displayName, toFeatureReport(src.report));
    }

    static ViewportProfile toDomainViewportProfile(
            io.github.abdurazaaqmohammed.feature.webpreview.model.ViewportProfile src) {
        if (src == null) return null;
        return new ViewportProfile(src.id, src.label, src.widthPx, src.heightPx, src.dpr, src.isCustom);
    }

    static io.github.abdurazaaqmohammed.feature.webpreview.model.ViewportProfile toFeatureViewportProfile(
            ViewportProfile src) {
        if (src == null) return null;
        return new io.github.abdurazaaqmohammed.feature.webpreview.model.ViewportProfile(
                src.id, src.label, src.widthPx, src.heightPx, src.dpr, src.isCustom);
    }

    static ConsoleLogEntry toDomainConsoleEntry(
            io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry src) {
        if (src == null) return null;
        return new ConsoleLogEntry(
                src.id, src.timestampMs, toDomainLogLevel(src.level), src.message, src.sourceUrl,
                src.lineNumber, src.stackTrace, src.requestType, src.httpStatus);
    }

    static List<ConsoleLogEntry> toDomainConsoleList(
            List<io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry> src) {
        List<ConsoleLogEntry> out = new ArrayList<>();
        if (src != null) {
            for (io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry e : src) {
                if (e != null) out.add(toDomainConsoleEntry(e));
            }
        }
        return out;
    }

    static List<io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry> toFeatureConsoleList(
            List<ConsoleLogEntry> src) {
        List<io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry> out = new ArrayList<>();
        if (src != null) {
            for (ConsoleLogEntry e : src) {
                if (e == null) continue;
                out.add(new io.github.abdurazaaqmohammed.feature.webpreview.model.ConsoleLogEntry(
                        e.id, e.timestampMs, toFeatureLogLevel(e.level), e.message, e.sourceUrl,
                        e.lineNumber, e.stackTrace, e.requestType, e.httpStatus));
            }
        }
        return out;
    }
}
