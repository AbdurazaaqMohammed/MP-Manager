package io.github.abdurazaaqmohammed.feature.webpreview.importer;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.feature.webpreview.model.DetectionStatus;
import io.github.abdurazaaqmohammed.feature.webpreview.model.HtmlEntryPoint;
import io.github.abdurazaaqmohammed.feature.webpreview.model.ProjectStructureReport;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProject;
import io.github.abdurazaaqmohammed.feature.webpreview.model.WebProjectType;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;

/**
 * Handles manual and context-menu project imports across:
 * A. Individual HTML/HTM files (with sibling asset detection)
 * B. Folders (SAF Storage Access Framework tree URI or local directory)
 * C. ZIP archives (inspected without eager full extraction, supporting multi-project archives)
 */
public final class WebProjectImporter {

    private static final int MAX_SAF_FILES = 1200;

    private WebProjectImporter() {}

    public static WebProject buildFromLocalTarget(File target) {
        if (target == null) return null;
        ProjectStructureReport report = WebProjectDetector.detectSync(target);
        if (!report.isPreviewable()) return null;

        WebProjectType type;
        String origPath;
        String title;
        if (target instanceof SafFile saf) {
            type = WebProjectType.SAF_TREE;
            origPath = saf.getPath();
            title = saf.getName();
        } else if (target.isDirectory()) {
            type = WebProjectType.FOLDER;
            origPath = target.getAbsolutePath();
            title = target.getName();
        } else if (report.type == WebProjectType.ARCHIVE) {
            type = WebProjectType.ARCHIVE;
            origPath = target.getAbsolutePath();
            title = stripExtension(target.getName());
        } else {
            type = WebProjectType.HTML_FILE;
            origPath = target.getAbsolutePath();
            title = target.getName();
        }

        WebProject project = new WebProject(UUID.randomUUID().toString(), title, type, origPath);
        project.entryPointRelativePath = report.selectedEntry;
        project.detectionStatus = report.status;
        project.missingDepsCount = report.missingDependencies == null ? 0 : report.missingDependencies.size();
        project.availableEntries = new ArrayList<>(report.entryRelativePaths());
        return project;
    }

    public static WebProject buildFromArchiveSubProject(File archiveFile, ArchiveProjectAnalyzer.ArchiveSubProject sub, String chosenEntry) {
        if (archiveFile == null || sub == null || sub.report == null || !sub.report.isPreviewable()) return null;
        WebProject project = new WebProject(
                UUID.randomUUID().toString(),
                sub.displayName != null && !sub.displayName.isEmpty() ? sub.displayName : stripExtension(archiveFile.getName()),
                WebProjectType.ARCHIVE,
                archiveFile.getAbsolutePath()
        );
        project.archiveProjectSubdir = sub.subdirPrefix == null ? "" : sub.subdirPrefix;
        project.entryPointRelativePath = (chosenEntry != null && !chosenEntry.isEmpty())
                ? chosenEntry : sub.report.selectedEntry;
        project.detectionStatus = sub.report.status;
        project.missingDepsCount = sub.report.missingDependencies == null ? 0 : sub.report.missingDependencies.size();
        project.availableEntries = new ArrayList<>(sub.report.entryRelativePaths());
        return project;
    }

    /**
     * Imports an Android SAF tree URI selected via {@code ACTION_OPEN_DOCUMENT_TREE}.
     * Persists read permission and scans structure cleanly.
     */
    public static ProjectStructureReport inspectSafTree(Context context, Uri treeUri) {
        ProjectStructureReport report = new ProjectStructureReport();
        report.type = WebProjectType.SAF_TREE;
        report.rootPath = treeUri == null ? "" : treeUri.toString();
        if (context == null || treeUri == null) {
            report.status = DetectionStatus.UNSUPPORTED;
            return report;
        }

        try {
            context.getContentResolver().takePersistableUriPermission(
                    treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }

        ContentResolver cr = context.getContentResolver();
        String rootDocId = DocumentsContract.getTreeDocumentId(treeUri);
        report.displayTitle = queryDocName(cr, DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId));
        if (report.displayTitle == null || report.displayTitle.isEmpty()) {
            report.displayTitle = "SAF Web Project";
        }

        record Node(String docId, String prefix, int depth) {}
        ArrayDeque<Node> queue = new ArrayDeque<>();
        queue.add(new Node(rootDocId, "", 0));

        List<String> files = new ArrayList<>();
        String primaryDocId = null;

        while (!queue.isEmpty() && files.size() < MAX_SAF_FILES) {
            Node cur = queue.poll();
            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, cur.docId);
            try (Cursor c = cr.query(childrenUri,
                    new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                            DocumentsContract.Document.COLUMN_MIME_TYPE},
                    null, null, null)) {
                if (c == null) continue;
                while (c.moveToNext() && files.size() < MAX_SAF_FILES) {
                    String docId = c.getString(0);
                    String name = c.getString(1);
                    String mime = c.getString(2);
                    if (docId == null || name == null || name.startsWith(".")) continue;
                    String rel = cur.prefix.isEmpty() ? name : cur.prefix + "/" + name;
                    if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                        if (!"node_modules".equals(name) && cur.depth < 6) {
                            queue.add(new Node(docId, rel, cur.depth + 1));
                        }
                    } else {
                        files.add(rel);
                    }
                }
            } catch (Exception ignored) {
            }
        }

        report.allFiles = files;
        HtmlEntryPointResolver.populateAssetCounts(report, files);
        report.entryPoints = HtmlEntryPointResolver.findAndRankEntries(files);

        if (!report.entryPoints.isEmpty()) {
            HtmlEntryPoint primary = report.entryPoints.get(0);
            report.selectedEntry = primary.relativePath;
            Uri entryUri = findSafEntryUri(cr, treeUri, rootDocId, primary.relativePath);
            if (entryUri != null) {
                try (InputStream in = cr.openInputStream(entryUri)) {
                    String html = HtmlEntryPointResolver.readTextCapped(in);
                    report.missingDependencies = HtmlEntryPointResolver.findMissingDependencies(
                            primary.relativePath, html, new HashSet<>(files), null);
                } catch (Exception ignored) {
                }
            }
        }
        report.status = HtmlEntryPointResolver.computeStatus(report.entryPoints, report.missingDependencies);
        return report;
    }

    public static WebProject buildFromSafTree(Context context, Uri treeUri) {
        ProjectStructureReport report = inspectSafTree(context, treeUri);
        if (!report.isPreviewable()) return null;
        WebProject project = new WebProject(
                UUID.randomUUID().toString(),
                report.displayTitle,
                WebProjectType.SAF_TREE,
                treeUri.toString()
        );
        project.safTreeUri = treeUri.toString();
        project.entryPointRelativePath = report.selectedEntry;
        project.detectionStatus = report.status;
        project.missingDepsCount = report.missingDependencies == null ? 0 : report.missingDependencies.size();
        project.availableEntries = new ArrayList<>(report.entryRelativePaths());
        return project;
    }

    /**
     * Stages a single picked SAF document (HTML or ZIP) into controlled app cache if no raw disk path exists,
     * returning the staged File or resolved local File.
     */
    public static File resolveOrCopyUriToCache(Context context, Uri uri, String fallbackName) {
        if (context == null || uri == null) return null;
        File cacheDir = new File(context.getCacheDir(), "webpreview_imported_files");
        if (!cacheDir.exists()) //noinspection ResultOfMethodCallIgnored
            cacheDir.mkdirs();
        String name = queryDocName(context.getContentResolver(), uri);
        if (name == null || name.trim().isEmpty()) name = fallbackName;
        name = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        File out = new File(cacheDir, System.currentTimeMillis() + "_" + name);
        try (InputStream in = context.getContentResolver().openInputStream(uri);
             java.io.OutputStream os = new java.io.FileOutputStream(out)) {
            if (in == null) return null;
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    private static Uri findSafEntryUri(ContentResolver cr, Uri treeUri, String rootDocId, String relPath) {
        String currentDocId = rootDocId;
        String[] parts = HtmlEntryPointResolver.normalizeRelativePath(relPath).split("/");
        for (int i = 0; i < parts.length; i++) {
            String seg = parts[i];
            if (seg.isEmpty()) continue;
            Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, currentDocId);
            String nextId = null;
            try (Cursor c = cr.query(childrenUri,
                    new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                            DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                    null, null, null)) {
                if (c != null) {
                    while (c.moveToNext()) {
                        if (seg.equals(c.getString(1))) {
                            nextId = c.getString(0);
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
                return null;
            }
            if (nextId == null) return null;
            currentDocId = nextId;
        }
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, currentDocId);
    }

    private static String queryDocName(ContentResolver cr, Uri uri) {
        try (Cursor c = cr.query(uri, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
