package io.github.abdurazaaqmohammed.feature.webpreview.integration;

import android.content.Context;

import java.io.File;
import java.util.List;

import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.importer.WebProjectImporter;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;

/**
 * Resolves entry points and WebProject descriptors for HTML files, folders, and ZIP archives
 * without eagerly extracting entire archives or modifying original source files.
 */
public final class WebProjectEntryResolver {

    public static final class ArchiveResolution {
        public final boolean success;
        public final boolean multiProject;
        public final boolean zipSlipBlocked;
        public final boolean corruptArchive;
        public final List<ArchiveProjectAnalyzer.ArchiveSubProject> subProjects;
        public final WebProject singleProject;
        public final String errorMessage;

        private ArchiveResolution(boolean success,
                                  boolean multiProject,
                                  boolean zipSlipBlocked,
                                  boolean corruptArchive,
                                  List<ArchiveProjectAnalyzer.ArchiveSubProject> subProjects,
                                  WebProject singleProject,
                                  String errorMessage) {
            this.success = success;
            this.multiProject = multiProject;
            this.zipSlipBlocked = zipSlipBlocked;
            this.corruptArchive = corruptArchive;
            this.subProjects = subProjects;
            this.singleProject = singleProject;
            this.errorMessage = errorMessage;
        }

        public static ArchiveResolution multi(List<ArchiveProjectAnalyzer.ArchiveSubProject> subs) {
            return new ArchiveResolution(true, true, false, false, subs, null, null);
        }

        public static ArchiveResolution single(WebProject project) {
            return new ArchiveResolution(true, false, false, false, null, project, null);
        }

        public static ArchiveResolution error(boolean zipSlipBlocked, boolean corruptArchive, String message) {
            return new ArchiveResolution(false, false, zipSlipBlocked, corruptArchive, null, null, message);
        }
    }

    private WebProjectEntryResolver() {}

    public static WebProject resolveLocalOrSingle(Context context, File target, String overrideEntry) {
        if (context == null || target == null) return null;
        WebProject project = WebPreviewManager.addOrGetFromFile(context, target);
        if (project == null) return null;
        if (overrideEntry != null && !overrideEntry.isEmpty() && !overrideEntry.equals(project.entryPointRelativePath)) {
            project.entryPointRelativePath = overrideEntry;
            WebPreviewManager.library(context).addOrUpdate(project);
        }
        return project;
    }

    public static ArchiveResolution resolveArchive(Context context, File archiveFile, String overrideEntry) {
        if (context == null || archiveFile == null || !archiveFile.isFile()) {
            return ArchiveResolution.error(false, true, "Missing archive");
        }
        ArchiveProjectAnalyzer.ArchiveInspectionResult inspection = ArchiveProjectAnalyzer.inspect(archiveFile);
        if (inspection.errorMessage != null && !inspection.overallReport.isPreviewable()) {
            return ArchiveResolution.error(inspection.hasZipSlipViolation, true, inspection.errorMessage);
        }
        if (inspection.subProjects != null && inspection.subProjects.size() > 1) {
            return ArchiveResolution.multi(inspection.subProjects);
        }
        WebProject project;
        if (inspection.subProjects != null && inspection.subProjects.size() == 1) {
            project = selectArchiveSubProject(context, archiveFile, inspection.subProjects.get(0), overrideEntry);
        } else {
            project = resolveLocalOrSingle(context, archiveFile, overrideEntry);
        }
        if (project == null) {
            return ArchiveResolution.error(inspection.hasZipSlipViolation, false, inspection.errorMessage);
        }
        return ArchiveResolution.single(project);
    }

    public static WebProject selectArchiveSubProject(Context context,
                                                     File archiveFile,
                                                     ArchiveProjectAnalyzer.ArchiveSubProject sub,
                                                     String overrideEntry) {
        if (context == null || archiveFile == null || sub == null) return null;
        WebProject existing = WebPreviewManager.library(context)
                .findByOriginalPath(archiveFile.getAbsolutePath(), sub.subdirPrefix == null ? "" : sub.subdirPrefix);
        if (existing != null) {
            if (overrideEntry != null && !overrideEntry.isEmpty()) {
                existing.entryPointRelativePath = overrideEntry;
            }
            WebPreviewManager.rescanProject(context, existing);
            return existing;
        }
        WebProject created = WebProjectImporter.buildFromArchiveSubProject(archiveFile, sub, overrideEntry);
        if (created != null) {
            WebPreviewManager.library(context).addOrUpdate(created);
        }
        return created;
    }
}
