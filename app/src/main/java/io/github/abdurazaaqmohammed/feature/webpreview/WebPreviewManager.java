package io.github.abdurazaaqmohammed.feature.webpreview;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveInspectionResult;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveSubProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.feature.webpreview.importer.WebProjectImporter;
import io.github.abdurazaaqmohammed.feature.webpreview.library.WebPreviewLibrary;
import io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProjectType;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.ui.viewer.web.JavaScriptConsoleActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.LiveReloadActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.ProjectPreviewActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.ResponsiveInspectorActivity;
import io.github.abdurazaaqmohammed.ui.viewer.web.WebPreviewStudioActivity;

/**
 * Central coordinator for Web Preview Studio: manages workspace preparation (for archives),
 * library updates, project re-scanning, and launching any of the 4 independent tools.
 */
public final class WebPreviewManager {

    public static final String EXTRA_PROJECT_ID = "wp_project_id";
    public static final String EXTRA_ENTRY_PATH = "wp_entry_path";

    public enum ToolTarget {
        STUDIO,
        LIVE_RELOAD,
        RESPONSIVE_INSPECTOR,
        JS_CONSOLE,
        PROJECT_PREVIEW
    }

    private WebPreviewManager() {}

    public static WebPreviewLibrary library(Context context) {
        return new WebPreviewLibrary(context);
    }

    /**
     * Resolves or lazily prepares a readable disk root directory for a {@link WebProject}.
     * For {@link WebProjectType#SAF_TREE} projects returns null (handled via SAF streams in WebViewEngine).
     */
    public static File prepareWorkspaceRoot(Context context, WebProject project) throws IOException {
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
            File wsDir = getOrCreateWorkspaceDir(context, project);
            File entryCheck = new File(wsDir, project.safeEntryPath());
            if (!wsDir.isDirectory() || !entryCheck.exists()) {
                File archiveFile = new File(project.originalPath);
                ArchiveProjectAnalyzer.extractProjectWorkspace(archiveFile, project.archiveProjectSubdir, wsDir);
                project.workspaceCachePath = wsDir.getAbsolutePath();
                library(context).addOrUpdate(project);
            }
            return wsDir;
        }
        return null;
    }

    public static File getOrCreateWorkspaceDir(Context context, WebProject project) {
        if (project.workspaceCachePath != null && !project.workspaceCachePath.isEmpty()) {
            return new File(project.workspaceCachePath);
        }
        File base = new File(context.getApplicationContext().getCacheDir(), "webpreview_workspaces");
        if (!base.exists()) //noinspection ResultOfMethodCallIgnored
            base.mkdirs();
        File ws = new File(base, project.id);
        project.workspaceCachePath = ws.getAbsolutePath();
        return ws;
    }

    /**
     * Registers or updates a project in the library from a file-manager item and returns it.
     */
    public static WebProject addOrGetFromFile(Context context, File target) {
        if (target == null) return null;
        WebPreviewLibrary lib = library(context);
        WebProject existing = lib.findByOriginalPath(target.getPath(), "");
        if (existing != null) {
            rescanProject(context, existing);
            return existing;
        }
        WebProject created = WebProjectImporter.buildFromLocalTarget(target);
        if (created != null) {
            lib.addOrUpdate(created);
        }
        return created;
    }

    /**
     * Re-evaluates project structure, HTML entry points, and missing dependencies.
     */
    public static ProjectStructureReport rescanProject(Context context, WebProject project) {
        if (project == null) return new ProjectStructureReport();
        ProjectStructureReport report;
        if (project.type == WebProjectType.SAF_TREE) {
            if (project.safTreeUri != null && !project.safTreeUri.isEmpty()) {
                report = WebProjectImporter.inspectSafTree(context, Uri.parse(project.safTreeUri));
            } else {
                SafFs.init(context);
                File f = SafFs.wrap(new File(project.originalPath));
                if (f instanceof SafFile sf) {
                    WebProjectDetector.invalidate(sf.getPath());
                    report = WebProjectDetector.detectSync(sf);
                } else {
                    report = new ProjectStructureReport();
                }
            }
        } else if (project.type == WebProjectType.ARCHIVE) {
            File archive = new File(project.originalPath);
            WebProjectDetector.invalidate(archive.getPath());
            ArchiveInspectionResult inspection = ArchiveProjectAnalyzer.inspect(archive);
            report = inspection.overallReport;
            if (project.archiveProjectSubdir != null && !project.archiveProjectSubdir.isEmpty()) {
                for (ArchiveSubProject sub : inspection.subProjects) {
                    if (project.archiveProjectSubdir.equals(sub.subdirPrefix)) {
                        report = sub.report;
                        break;
                    }
                }
            }
            // Refresh extracted workspace if cached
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
        library(context).addOrUpdate(project);
        return report;
    }

    /**
     * Lists relative paths inside a project for the Project Explorer panel.
     */
    public static List<String> listProjectFiles(Context context, WebProject project) {
        if (project == null) return new ArrayList<>();
        try {
            if (project.type == WebProjectType.SAF_TREE) {
                if (project.safTreeUri != null && !project.safTreeUri.isEmpty()) {
                    return WebProjectImporter.inspectSafTree(context, Uri.parse(project.safTreeUri)).allFiles;
                }
                SafFs.init(context);
                File f = SafFs.wrap(new File(project.originalPath));
                return WebProjectDetector.detectSync(f).allFiles;
            }
            File root = prepareWorkspaceRoot(context, project);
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

    public static void launchTool(Context context, ToolTarget tool, WebProject project) {
        if (context == null) return;
        if (project != null) {
            library(context).markPreviewed(project.id);
        }
        Class<?> cls = switch (tool) {
            case LIVE_RELOAD -> LiveReloadActivity.class;
            case RESPONSIVE_INSPECTOR -> ResponsiveInspectorActivity.class;
            case JS_CONSOLE -> JavaScriptConsoleActivity.class;
            case PROJECT_PREVIEW -> ProjectPreviewActivity.class;
            case STUDIO -> WebPreviewStudioActivity.class;
        };
        Intent intent = new Intent(context, cls);
        if (project != null) {
            intent.putExtra(EXTRA_PROJECT_ID, project.id);
            intent.putExtra(EXTRA_ENTRY_PATH, project.safeEntryPath());
        }
        context.startActivity(intent);
    }

    public static WebProject resolveProjectFromIntent(Context context, Intent intent) {
        WebPreviewLibrary lib = library(context);
        if (intent != null) {
            String id = intent.getStringExtra(EXTRA_PROJECT_ID);
            if (id != null && !id.isEmpty()) {
                WebProject p = lib.findById(id);
                if (p != null) return p;
            }
        }
        List<WebProject> recent = lib.getRecentProjects();
        if (!recent.isEmpty()) return recent.get(0);
        List<WebProject> all = lib.getAllProjects();
        return all.isEmpty() ? null : all.get(0);
    }

    public static String formatRelativeStatus(DetectionStatus status) {
        return status == null ? DetectionStatus.UNSUPPORTED.name() : status.name();
    }

    public static boolean isEntryPath(String relPath) {
        return HtmlEntryPointResolver.isHtmlFileName(relPath);
    }
}
