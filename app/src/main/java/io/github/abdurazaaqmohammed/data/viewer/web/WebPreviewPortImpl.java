package io.github.abdurazaaqmohammed.data.viewer.web;

import android.content.Context;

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
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveSubProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewLibraryPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewModelMapper;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewRecordMapper;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectDetectorPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectImporterPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType;
import io.github.abdurazaaqmohammed.domain.viewer.web.WorkspaceStateManager;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;

/**
 * Storage and project-management adapter for web preview screens.
 * Delegates to injected library, importer, and detector ports. Touches no view classes.
 */
public final class WebPreviewPortImpl implements WebPreviewPort {

    private final Context appContext;
    private final WebPreviewLibraryPort libraryPort;
    private final WebProjectImporterPort importerPort;
    private final WebProjectDetectorPort detectorPort;

    public WebPreviewPortImpl(Context context, WebPreviewLibraryPort libraryPort,
                              WebProjectImporterPort importerPort, WebProjectDetectorPort detectorPort) {
        this.appContext = context.getApplicationContext();
        this.libraryPort = libraryPort;
        this.importerPort = importerPort;
        this.detectorPort = detectorPort;
    }

    /** Package-private JVM test seam: libraryPort binds one explicit store file. */
    WebPreviewPortImpl(WebPreviewLibraryPort libraryPort) {
        this.appContext = null;
        this.libraryPort = libraryPort;
        this.importerPort = null;
        this.detectorPort = null;
    }

    @Override
    public List<WebProject> getAllProjects() {
        return libraryPort.getAllProjects();
    }

    @Override
    public List<WebProject> getRecentProjects() {
        return libraryPort.getRecentProjects();
    }

    @Override
    public List<WebProject> searchProjects(String query) {
        return libraryPort.search(query);
    }

    @Override
    public WebProject findProjectById(String id) {
        return libraryPort.findById(id);
    }

    @Override
    public WebProject findProjectByOriginalPath(String path, String subdir) {
        return libraryPort.findByOriginalPath(path, subdir);
    }

    @Override
    public void addOrUpdateProject(WebProject project) {
        if (project == null) return;
        libraryPort.addOrUpdate(project);
    }

    @Override
    public boolean removeProject(String id) {
        return libraryPort.remove(id);
    }

    @Override
    public void renameProject(String id, String newName) {
        libraryPort.rename(id, newName);
    }

    @Override
    public void setProjectEntryPoint(String projectId, String relativeEntryPath) {
        libraryPort.setEntryPoint(projectId, relativeEntryPath);
    }

    @Override
    public void markProjectPreviewed(String projectId) {
        libraryPort.markPreviewed(projectId);
    }

    @Override
    public WebProject resolveInitialProject(String projectId) {
        if (projectId != null && !projectId.isEmpty()) {
            WebProject p = libraryPort.findById(projectId);
            if (p != null) return p;
        }
        List<WebProject> recent = libraryPort.getRecentProjects();
        if (!recent.isEmpty()) return recent.get(0);
        List<WebProject> all = libraryPort.getAllProjects();
        return all.isEmpty() ? null : all.get(0);
    }

    @Override
    public WebProject addOrGetFromFile(File target) {
        if (target == null) return null;
        WebProject existing = libraryPort.findByOriginalPath(target.getPath(), "");
        if (existing != null) {
            rescanAndUpdate(existing);
            return existing;
        }
        WebProject created = importerPort.buildFromLocalTarget(target);
        if (created != null) libraryPort.addOrUpdate(created);
        return created;
    }

    @Override
    public File prepareWorkspaceRoot(WebProject project) throws IOException {
        if (project == null) return null;
        return prepareWorkspaceRootInternal(project);
    }

    private File prepareWorkspaceRootInternal(WebProject project) throws IOException {
        if (project == null) return null;
        if (project.type == WebProjectType.SAF_TREE) {
            return null;
        }
        if (project.type == WebProjectType.HTML_FILE) {
            File f = new File(project.originalPath);
            return f.getParentFile() != null ? f.getParentFile() : f;
        }
        if (project.type == WebProjectType.FOLDER) {
            return new File(project.originalPath);
        }
        if (project.type == WebProjectType.ARCHIVE) {
            File wsDir = getOrCreateWorkspaceDirInternal(project);
            File entryCheck = new File(wsDir, project.safeEntryPath());
            if (!wsDir.isDirectory() || !entryCheck.exists()) {
                File archiveFile = new File(project.originalPath);
                ArchiveProjectAnalyzer.extractProjectWorkspace(
                        archiveFile, project.archiveProjectSubdir, wsDir);
                project.workspaceCachePath = wsDir.getAbsolutePath();
                libraryPort.addOrUpdate(project);
            }
            return wsDir;
        }
        return null;
    }

    private File getOrCreateWorkspaceDirInternal(WebProject project) {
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
                    List<String> files = importerPort.inspectSafTree(project.safTreeUri).allFiles;
                    return files != null ? new ArrayList<>(files) : new ArrayList<>();
                }
                SafFs.init(appContext);
                File f = SafFs.wrap(new File(project.originalPath));
                List<String> files = detectorPort.detect(f).allFiles;
                return files != null ? new ArrayList<>(files) : new ArrayList<>();
            }
            File root = prepareWorkspaceRoot(project);
            if (root != null && root.isDirectory()) {
                List<String> files = detectorPort.scanLocalFilesBounded(root, 6, 1500);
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
        return rescanAndUpdate(project);
    }

    /**
     * Re-evaluates structure and entry points, updates the project record,
     * and persists it through the library port. Returns the fresh report.
     */
    private ProjectStructureReport rescanAndUpdate(WebProject project) {
        ProjectStructureReport report;
        if (project.type == WebProjectType.SAF_TREE) {
            if (project.safTreeUri != null && !project.safTreeUri.isEmpty()) {
                report = importerPort.inspectSafTree(project.safTreeUri);
            } else {
                SafFs.init(appContext);
                File f = SafFs.wrap(new File(project.originalPath));
                if (f instanceof SafFile sf) {
                    detectorPort.invalidate(sf.getPath());
                    report = detectorPort.detect(sf);
                } else {
                    report = new ProjectStructureReport();
                }
            }
        } else if (project.type == WebProjectType.ARCHIVE) {
            File archive = new File(project.originalPath);
            detectorPort.invalidate(archive.getPath());
            ArchiveProjectAnalyzer.ArchiveInspectionResult inspection = ArchiveProjectAnalyzer.inspect(archive);
            report = WebPreviewModelMapper.toDomainReport(inspection.overallReport);
            if (project.archiveProjectSubdir != null && !project.archiveProjectSubdir.isEmpty()) {
                for (ArchiveProjectAnalyzer.ArchiveSubProject sub : inspection.subProjects) {
                    if (project.archiveProjectSubdir.equals(sub.subdirPrefix)) {
                        report = WebPreviewModelMapper.toDomainReport(sub.report);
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
            detectorPort.invalidate(target.getPath());
            report = detectorPort.detect(target);
        }

        project.detectionStatus = report.status;
        project.missingDepsCount = report.missingDependencies == null ? 0 : report.missingDependencies.size();
        project.availableEntries = new ArrayList<>(report.entryRelativePaths());
        if (!project.availableEntries.isEmpty() && !project.availableEntries.contains(project.entryPointRelativePath)) {
            project.entryPointRelativePath = report.selectedEntry;
        }
        libraryPort.addOrUpdate(project);
        return report;
    }

    @Override
    public WebProject importFromLocalTarget(File target) {
        return importerPort.buildFromLocalTarget(target);
    }

    @Override
    public WebProject importFromSafTree(String treeUri) {
        if (treeUri == null) return null;
        return importerPort.buildFromSafTree(treeUri);
    }

    @Override
    public File resolveOrCopyUriToCache(String uriString, String fallbackName) {
        if (uriString == null) return null;
        return importerPort.resolveOrCopyUriToCache(uriString, fallbackName);
    }

    @Override
    public ArchiveInspectionResult inspectArchive(File zipFile) {
        return WebPreviewRecordMapper.toDomainArchiveInspection(ArchiveProjectAnalyzer.inspect(zipFile));
    }

    @Override
    public WebProject buildFromArchiveSubProject(File archiveFile, ArchiveSubProject subProject, String chosenEntry) {
        if (subProject == null) return null;
        return importerPort.buildFromArchiveSubProject(archiveFile, subProject, chosenEntry);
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
