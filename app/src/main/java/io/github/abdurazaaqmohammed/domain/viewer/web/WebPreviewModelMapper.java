package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;

import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;

/** Converts between pure domain web DTOs and legacy feature web records. */
public final class WebPreviewModelMapper {

    private WebPreviewModelMapper() {
    }

    public static io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType toDomainType(
            WebProjectType type) {
        return type == null ? null
                : io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType.valueOf(type.name());
    }

    public static WebProjectType toFeatureType(
            io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType type) {
        return type == null ? null : WebProjectType.valueOf(type.name());
    }

    public static io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus toDomainStatus(
            DetectionStatus status) {
        return status == null ? null
                : io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus.valueOf(status.name());
    }

    public static DetectionStatus toFeatureStatus(
            io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus status) {
        return status == null ? null : DetectionStatus.valueOf(status.name());
    }

    public static WebProject toDomainProject(io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject src) {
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
        dst.availableEntries = src.availableEntries == null
                ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
        return dst;
    }

    public static io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject toFeatureProject(
            WebProject src) {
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
        dst.availableEntries = src.availableEntries == null
                ? new ArrayList<>() : new ArrayList<>(src.availableEntries);
        return dst;
    }

    public static List<io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject> toFeatureProjects(
            List<WebProject> src) {
        List<io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject> out = new ArrayList<>();
        if (src != null) {
            for (WebProject p : src) {
                if (p != null) out.add(toFeatureProject(p));
            }
        }
        return out;
    }

    public static ProjectStructureReport toDomainReport(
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
                if (ep != null) dst.entryPoints.add(toDomainEntry(ep));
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

    public static io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport toFeatureReport(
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
            for (io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPoint ep : src.entryPoints) {
                if (ep != null) dst.entryPoints.add(toFeatureEntry(ep));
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

    public static io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPoint toDomainEntry(
            io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint src) {
        if (src == null) return null;
        return new io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPoint(
                src.relativePath, src.displayName, src.priorityScore, src.isIndex);
    }

    public static io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint toFeatureEntry(
            io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPoint src) {
        if (src == null) return null;
        return new io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint(
                src.relativePath, src.displayName, src.priorityScore, src.isIndex);
    }
}
