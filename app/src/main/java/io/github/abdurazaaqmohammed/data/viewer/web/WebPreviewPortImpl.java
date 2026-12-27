package io.github.abdurazaaqmohammed.data.viewer.web;

import android.content.Context;
import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import io.github.abdurazaaqmohammed.data.prefs.SearchHistoryHelper;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveInspectionResult;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveSubProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.feature.webpreview.importer.WebProjectImporter;
import io.github.abdurazaaqmohammed.feature.webpreview.library.WebPreviewLibrary;
import io.github.abdurazaaqmohammed.feature.webpreview.livecoding.WorkspaceStateManager;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;

/**
 * Storage and project-management adapter for web preview screens. Delegates to the
 * existing library, importer, detector, and archive helpers without touching view classes.
 */
public final class WebPreviewPortImpl implements WebPreviewPort {

    private final Context appContext;
    private final java.io.File storeFileOverride;

    public WebPreviewPortImpl(Context context) {
        this.appContext = context.getApplicationContext();
        this.storeFileOverride = null;
    }

    /** Package-private JVM test seam: binds every fresh handle to one explicit store file. */
    WebPreviewPortImpl(java.io.File storeFile) {
        this.appContext = null;
        this.storeFileOverride = storeFile;
    }

    /** Fresh per-call library handle so cross-instance writes are never overwritten by a stale cache,
     * matching baseline WebPreviewManager.library(context) semantics. */
    private WebPreviewLibrary library() {
        return storeFileOverride != null
                ? new WebPreviewLibrary(storeFileOverride)
                : new WebPreviewLibrary(appContext);
    }

    @Override
    public List<WebProject> getAllProjects() {
        return WebPreviewDataMapper.toDomainProjectList(library().getAllProjects());
    }

    @Override
    public List<WebProject> getRecentProjects() {
        return WebPreviewDataMapper.toDomainProjectList(library().getRecentProjects());
    }

    @Override
    public List<WebProject> searchProjects(String query) {
        return WebPreviewDataMapper.toDomainProjectList(library().search(query));
    }

    @Override
    public WebProject findProjectById(String id) {
        return WebPreviewDataMapper.toDomainProject(library().findById(id));
    }

    @Override
    public WebProject findProjectByOriginalPath(String path, String subdir) {
        return WebPreviewDataMapper.toDomainProject(library().findByOriginalPath(path, subdir));
    }

    @Override
    public void addOrUpdateProject(WebProject project) {
        if (project == null) return;
        library().addOrUpdate(WebPreviewDataMapper.toFeatureProject(project));
    }

    @Override
    public boolean removeProject(String id) {
        return library().remove(id);
    }

    @Override
    public void renameProject(String id, String newName) {
        library().rename(id, newName);
    }

    @Override
    public void setProjectEntryPoint(String projectId, String relativeEntryPath) {
        library().setEntryPoint(projectId, relativeEntryPath);
    }

    @Override
    public void markProjectPreviewed(String projectId) {
        library().markPreviewed(projectId);
    }

    @Override
    public WebProject resolveInitialProject(String projectId) {
        WebPreviewLibrary freshLibrary = new WebPreviewLibrary(appContext);
        if (projectId != null && !projectId.isEmpty()) {
            io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject p = freshLibrary.findById(projectId);
            if (p != null) return WebPreviewDataMapper.toDomainProject(p);
        }
        List<io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject> recent =
                freshLibrary.getRecentProjects();
        if (!recent.isEmpty()) return WebPreviewDataMapper.toDomainProject(recent.get(0));
        List<io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject> all =
                freshLibrary.getAllProjects();
        return all.isEmpty() ? null : WebPreviewDataMapper.toDomainProject(all.get(0));
    }

    @Override
    public WebProject addOrGetFromFile(File target) {
        if (target == null) return null;
        WebPreviewLibrary freshLibrary = new WebPreviewLibrary(appContext);
        io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject existing =
                freshLibrary.findByOriginalPath(target.getPath(), "");
        if (existing != null) {
            rescanFeatureProject(freshLibrary, existing);
            return WebPreviewDataMapper.toDomainProject(existing);
        }
        io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject created =
                WebProjectImporter.buildFromLocalTarget(target);
        if (created != null) freshLibrary.addOrUpdate(created);
        return WebPreviewDataMapper.toDomainProject(created);
    }

    @Override
    public File prepareWorkspaceRoot(WebProject project) throws IOException {
        if (project == null) return null;
        io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject fp =
                WebPreviewDataMapper.toFeatureProject(project);
        File root = prepareWorkspaceRootInternal(fp);
        WebPreviewDataMapper.copyWorkspaceState(fp, project);
        return root;
    }

    private File prepareWorkspaceRootInternal(io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject project)
            throws IOException {
        if (project == null) return null;
        if (project.type == io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.SAF_TREE) {
            return null;
        }
        if (project.type == io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.HTML_FILE) {
            File f = new File(project.originalPath);
            return f.getParentFile() != null ? f.getParentFile() : f;
        }
        if (project.type == io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.FOLDER) {
            return new File(project.originalPath);
        }
        if (project.type == io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.ARCHIVE) {
            File wsDir = getOrCreateWorkspaceDirInternal(project);
            File entryCheck = new File(wsDir, project.safeEntryPath());
            if (!wsDir.isDirectory() || !entryCheck.exists()) {
                File archiveFile = new File(project.originalPath);
                ArchiveProjectAnalyzer.extractProjectWorkspace(
                        archiveFile, project.archiveProjectSubdir, wsDir);
                project.workspaceCachePath = wsDir.getAbsolutePath();
                library().addOrUpdate(project);
            }
            return wsDir;
        }
        return null;
    }

    private File getOrCreateWorkspaceDirInternal(
            io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject project) {
        if (project.workspaceCachePath != null && !project.workspaceCachePath.isEmpty()) {
            return new File(project.workspaceCachePath);
        }
        File base = new File(appContext.getCacheDir(), "webpreview_workspaces");
        if (!base.exists()) {
            base.mkdirs();
        }
        File ws = new File(base, project.id);
        project.workspaceCachePath = ws.getAbsolutePath();
        return ws;
    }

    @Override
    public List<String> listProjectFiles(WebProject project) {
        if (project == null) return new ArrayList<>();
        try {
            if (project.type == WebProjectType.SAF_TREE) {
                if (project.safTreeUri != null && !project.safTreeUri.isEmpty()) {
                    List<String> files = WebProjectImporter.inspectSafTree(
                            appContext, Uri.parse(project.safTreeUri)).allFiles;
                    return files != null ? new ArrayList<>(files) : new ArrayList<>();
                }
                SafFs.init(appContext);
                File f = SafFs.wrap(new File(project.originalPath));
                List<String> files = WebProjectDetector.detectSync(f).allFiles;
                return files != null ? new ArrayList<>(files) : new ArrayList<>();
            }
            File root = prepareWorkspaceRoot(project);
            if (root != null && root.isDirectory()) {
                List<String> files = WebProjectDetector.scanLocalFilesBounded(root, 6, 1500);
                List<String> sorted = new ArrayList<>(files);
                sorted.sort(String.CASE_INSENSITIVE_ORDER);
                return sorted;
            }
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    @Override
    public ProjectStructureReport rescanProject(WebProject project) {
        if (project == null) return new ProjectStructureReport();
        io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject fp =
                WebPreviewDataMapper.toFeatureProject(project);
        io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport report =
                rescanFeatureProject(library(), fp);
        WebPreviewDataMapper.copyWorkspaceState(fp, project);
        return WebPreviewDataMapper.toDomainReport(report);
    }

    private io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport rescanFeatureProject(
            WebPreviewLibrary targetLibrary,
            io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject project) {
        io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport report;
        if (project.type == io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.SAF_TREE) {
            if (project.safTreeUri != null && !project.safTreeUri.isEmpty()) {
                report = WebProjectImporter.inspectSafTree(appContext, Uri.parse(project.safTreeUri));
            } else {
                SafFs.init(appContext);
                File f = SafFs.wrap(new File(project.originalPath));
                if (f instanceof SafFile sf) {
                    WebProjectDetector.invalidate(sf.getPath());
                    report = WebProjectDetector.detectSync(sf);
                } else {
                    report = new io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport();
                }
            }
        } else if (project.type == io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType.ARCHIVE) {
            File archive = new File(project.originalPath);
            WebProjectDetector.invalidate(archive.getPath());
            ArchiveProjectAnalyzer.ArchiveInspectionResult inspection = ArchiveProjectAnalyzer.inspect(archive);
            report = inspection.overallReport;
            if (project.archiveProjectSubdir != null && !project.archiveProjectSubdir.isEmpty()) {
                for (ArchiveProjectAnalyzer.ArchiveSubProject sub : inspection.subProjects) {
                    if (project.archiveProjectSubdir.equals(sub.subdirPrefix)) {
                        report = sub.report;
                        break;
                    }
                }
            }
            if (project.workspaceCachePath != null && !project.workspaceCachePath.isEmpty()) {
                try {
                    ArchiveProjectAnalyzer.extractProjectWorkspace(
                            archive, project.archiveProjectSubdir, new File(project.workspaceCachePath));
                } catch (Exception ignored) {
                }
            }
        } else {
            File target = new File(project.originalPath);
            WebProjectDetector.invalidate(target.getPath());
            report = WebProjectDetector.detectSync(target);
        }

        project.detectionStatus = report.status;
        project.missingDepsCount = report.missingDependencies == null ? 0 : report.missingDependencies.size();
        project.availableEntries = new ArrayList<>(report.entryRelativePaths());
        if (!project.availableEntries.isEmpty() && !project.availableEntries.contains(project.entryPointRelativePath)) {
            project.entryPointRelativePath = report.selectedEntry;
        }
        targetLibrary.addOrUpdate(project);
        return report;
    }

    @Override
    public WebProject importFromLocalTarget(File target) {
        return WebPreviewDataMapper.toDomainProject(WebProjectImporter.buildFromLocalTarget(target));
    }

    @Override
    public WebProject importFromSafTree(String treeUri) {
        if (treeUri == null) return null;
        return WebPreviewDataMapper.toDomainProject(
                WebProjectImporter.buildFromSafTree(appContext, Uri.parse(treeUri)));
    }

    @Override
    public File resolveOrCopyUriToCache(String uriString, String fallbackName) {
        if (uriString == null) return null;
        return WebProjectImporter.resolveOrCopyUriToCache(appContext, Uri.parse(uriString), fallbackName);
    }

    @Override
    public ArchiveInspectionResult inspectArchive(File zipFile) {
        return WebPreviewDataMapper.toDomainArchiveInspection(ArchiveProjectAnalyzer.inspect(zipFile));
    }

    @Override
    public WebProject buildFromArchiveSubProject(File archiveFile, ArchiveSubProject subProject, String chosenEntry) {
        if (subProject == null) return null;
        return WebPreviewDataMapper.toDomainProject(WebProjectImporter.buildFromArchiveSubProject(
                archiveFile, WebPreviewDataMapper.toFeatureSubProject(subProject), chosenEntry));
    }

    @Override
    public boolean isHtmlFileName(String name) {
        return HtmlEntryPointResolver.isHtmlFileName(name);
    }

    @Override
    public String normalizeRelativePath(String path) {
        return HtmlEntryPointResolver.normalizeRelativePath(path);
    }

    @Override
    public String guessMimeType(String path) {
        String ext = HtmlEntryPointResolver.extensionOf(path);
        return switch (ext) {
            case "html", "htm" -> "text/html";
            case "css" -> "text/css";
            case "js", "mjs" -> "application/javascript";
            case "json", "map" -> "application/json";
            case "svg" -> "image/svg+xml";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "ico" -> "image/x-icon";
            case "avif" -> "image/avif";
            case "woff" -> "font/woff";
            case "woff2" -> "font/woff2";
            case "ttf" -> "font/ttf";
            case "otf" -> "font/otf";
            case "eot" -> "application/vnd.ms-fontobject";
            case "wasm" -> "application/wasm";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            case "mp3" -> "audio/mpeg";
            case "wav" -> "audio/wav";
            case "ogg" -> "audio/ogg";
            case "xml" -> "application/xml";
            case "txt", "md" -> "text/plain";
            default -> "application/octet-stream";
        };
    }

    @Override
    public String formatDateTime(long ms) {
        if (ms <= 0L) return "-";
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(ms));
    }

    @Override
    public String studioSearchHistoryKey() {
        return SearchHistoryHelper.KEY_STUDIO_LIBRARY_SEARCH;
    }

    @Override
    public void pushStudioSearchQuery(String query) {
        SearchHistoryHelper.push(appContext, SearchHistoryHelper.KEY_STUDIO_LIBRARY_SEARCH, query);
    }

    @Override
    public void writeLiveCodingSnapshot(long id, Serializable snapshot) {
        File file = snapshotFile(id);
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(file))) {
            out.writeObject(snapshot);
        } catch (Exception ignored) {
        }
    }

    @Override
    public Serializable readLiveCodingSnapshot(long id) {
        File file = snapshotFile(id);
        if (!file.isFile()) return null;
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(file))) {
            Object value = in.readObject();
            return value instanceof WorkspaceStateManager.Snapshot snapshot ? snapshot : null;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public void deleteLiveCodingSnapshot(long id) {
        try {
            snapshotFile(id).delete();
        } catch (Exception ignored) {
        }
    }

    private File snapshotFile(long id) {
        return new File(appContext.getCacheDir(), "wp_lc_snapshot_" + id + ".ser");
    }
}
