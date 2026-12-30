package io.github.abdurazaaqmohammed.feature.webpreview.integration;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.Nullable;
import io.github.abdurazaaqmohammed.domain.viewer.web.ArchiveInspectionResult;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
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
import io.github.abdurazaaqmohammed.ui.viewer.web.ProjectPreviewActivity;

/**
 * Coordinates Web Preview Eye-button visibility checks and project-aware preview launching
 * for {@link io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity}, reusing MP Manager's
 * existing detection cache, library, and {@link ProjectPreviewActivity} without modifying editor tabs.
 */
public final class GlobalEditorPreviewHelper {

    public static final class PreviewLaunchSpec {
        public final WebProject project;
        public final String entryRelativePath;

        public PreviewLaunchSpec(WebProject project, String entryRelativePath) {
            this.project = project;
            this.entryRelativePath = entryRelativePath;
        }
    }

    private GlobalEditorPreviewHelper() {}

    /**
     * Returns true when the tab's effective file name has an HTML/HTM extension and is not a
     * binary XML (AXML/ABX) or failed-load tab.
     */
    public static boolean isHtmlTabNameCandidate(
            @Nullable String effectiveFileName,
            boolean isAxml,
            boolean isAbx,
            boolean loadFailed) {
        if (isAxml || isAbx || loadFailed || effectiveFileName == null) return false;
        String clean = stripRootDisplaySuffix(effectiveFileName.trim());
        if (clean.isEmpty()) return false;
        return HtmlEntryPointResolver.isHtmlFileName(clean);
    }

    /**
     * Full non-blocking/off-thread eligibility check combining name, binary-payload rejection,
     * local file readability, and optional loaded text sanity.
     */
    public static boolean isTabPreviewEligibleSync(
            @Nullable String effectiveFileName,
            @Nullable File file,
            boolean hasUriFallback,
            boolean loaded,
            @Nullable CharSequence loadedSample,
            boolean isAxml,
            boolean isAbx,
            boolean loadFailed) {
        if (!isHtmlTabNameCandidate(effectiveFileName, isAxml, isAbx, loadFailed)) {
            return false;
        }
        if (loaded && containsBinaryNullByte(loadedSample)) {
            return false;
        }
        if (file != null) {
            if (file.isFile() && file.canRead()) {
                return !WebProjectDetector.looksLikeBinary(file);
            }
            return loaded && hasUriFallback;
        }
        return loaded && hasUriFallback;
    }

    public static boolean containsBinaryNullByte(@Nullable CharSequence sample) {
        if (sample == null || sample.length() == 0) return false;
        int limit = Math.min(sample.length(), 1024);
        for (int i = 0; i < limit; i++) {
            if (sample.charAt(i) == '\0') return true;
        }
        return false;
    }

    public static String stripRootDisplaySuffix(@Nullable String name) {
        if (name == null) return "";
        if (name.endsWith(" (root)")) {
            return name.substring(0, name.length() - 7).trim();
        }
        return name;
    }

    /**
     * Computes normalized relative path of {@code childFile} under {@code ancestorDir},
     * or {@code null} if {@code childFile} does not reside inside {@code ancestorDir}.
     */
    @Nullable
    public static String computeRelativeEntryPath(@Nullable File ancestorDir, @Nullable File childFile) {
        if (ancestorDir == null || childFile == null) return null;
        String rootCanon = normalizeFsPath(WebProjectDetector.resolveCanonicalPath(ancestorDir));
        String childCanon = normalizeFsPath(WebProjectDetector.resolveCanonicalPath(childFile));
        if (rootCanon.isEmpty() || childCanon.isEmpty()) return null;
        String prefix = rootCanon.endsWith("/") ? rootCanon : rootCanon + "/";
        if (!childCanon.startsWith(prefix)) return null;
        String rel = HtmlEntryPointResolver.normalizeRelativePath(childCanon.substring(prefix.length()));
        return rel.isEmpty() ? null : rel;
    }

    /**
     * Resolves a validated {@link WebProject} and entry relative path for launching
     * {@link ProjectPreviewActivity} with full asset/CSS/JS context whenever available.
     */
    @Nullable
    public static PreviewLaunchSpec resolveLaunchSpec(
            Context context,
            @Nullable File htmlFile,
            @Nullable String effectiveFileName,
            @Nullable String zipFilePath,
            @Nullable String zipEntryPath,
            boolean archiveModifiedOrStaged,
            @Nullable String fallbackBufferText) {
        if (context == null) return null;
        WebPreviewLibrary library = WebPreviewManager.library(context);

        // 1. Archive-backed HTML opened unmodified: preserve full ZIP asset context
        if (zipFilePath != null && !zipFilePath.isEmpty()
                && zipEntryPath != null && !zipEntryPath.isEmpty()
                && !archiveModifiedOrStaged) {
            File zipFile = new File(zipFilePath);
            if (zipFile.isFile() && zipFile.canRead()) {
                PreviewLaunchSpec zipSpec = resolveFromZipArchive(library, zipFile, zipEntryPath);
                if (zipSpec != null) {
                    return zipSpec;
                }
            }
        }

        // 2. Local file on disk: prefer enclosing validated WebProject folder if known
        if (htmlFile != null && htmlFile.isFile() && htmlFile.canRead()) {
            if (WebProjectDetector.looksLikeBinary(htmlFile)) {
                return null;
            }
            PreviewLaunchSpec folderSpec = resolveFromEnclosingFolderProject(library, htmlFile);
            if (folderSpec != null) {
                return folderSpec;
            }

            // Fall back to standalone HTML_FILE project (engine still serves sibling assets in parent dir)
            String canonicalHtml = WebProjectDetector.resolveCanonicalPath(htmlFile);
            WebProject existingSingle = library.findByOriginalPath(canonicalHtml, "");
            if (existingSingle == null && !canonicalHtml.equals(htmlFile.getAbsolutePath())) {
                existingSingle = library.findByOriginalPath(htmlFile.getAbsolutePath(), "");
            }
            if (existingSingle != null) {
                ProjectStructureReport rep = WebProjectDetector.detectSync(htmlFile);
                if (!rep.isPreviewable()) return null;
                existingSingle.detectionStatus = rep.status;
                existingSingle.missingDepsCount = rep.missingDependencies == null ? 0 : rep.missingDependencies.size();
                existingSingle.entryPointRelativePath = htmlFile.getName();
                library.addOrUpdate(existingSingle);
                return new PreviewLaunchSpec(existingSingle, htmlFile.getName());
            }
            WebProject created = WebProjectImporter.buildFromLocalTarget(htmlFile);
            if (created != null) {
                library.addOrUpdate(created);
                return new PreviewLaunchSpec(created, created.safeEntryPath());
            }
            return null;
        }

        // 3. Content URI / buffer-only HTML fallback: stage into app cache
        if (fallbackBufferText != null && !containsBinaryNullByte(fallbackBufferText)) {
            File staged = stageBufferToTempHtml(context, effectiveFileName, fallbackBufferText);
            if (staged != null) {
                WebProject created = WebProjectImporter.buildFromLocalTarget(staged);
                if (created != null) {
                    library.addOrUpdate(created);
                    return new PreviewLaunchSpec(created, created.safeEntryPath());
                }
            }
        }
        return null;
    }

    @Nullable
    public static PreviewLaunchSpec resolveFromEnclosingFolderProject(
            WebPreviewLibrary library,
            File htmlFile) {
        if (htmlFile == null) return null;

        // A. Existing FOLDER project in WebPreviewLibrary whose root encloses htmlFile
        if (library != null) {
            List<WebProject> all = library.getAllProjects();
            WebProject bestMatch = null;
            String bestRel = null;
            for (WebProject p : all) {
                if (p == null || p.type != WebProjectType.FOLDER
                        || p.detectionStatus == DetectionStatus.UNSUPPORTED
                        || p.originalPath == null || p.originalPath.isEmpty()) {
                    continue;
                }
                File projectRoot = new File(p.originalPath);
                if (!projectRoot.isDirectory() || !projectRoot.canRead()) continue;
                String rel = computeRelativeEntryPath(projectRoot, htmlFile);
                if (rel != null && (bestRel == null || rel.length() < bestRel.length())) {
                    bestMatch = p;
                    bestRel = rel;
                }
            }
            if (bestMatch != null && bestRel != null) {
                if (bestMatch.availableEntries == null) {
                    bestMatch.availableEntries = new ArrayList<>();
                }
                if (!bestMatch.availableEntries.contains(bestRel)) {
                    bestMatch.availableEntries.add(bestRel);
                    library.addOrUpdate(bestMatch);
                }
                return new PreviewLaunchSpec(bestMatch, bestRel);
            }
        }

        // B. Previously detected & cached web project folder enclosing htmlFile
        ProjectStructureReport cachedProject = WebProjectDetector.findCachedContainingProject(htmlFile);
        if (cachedProject != null && cachedProject.rootPath != null && !cachedProject.rootPath.isEmpty()) {
            File projectDir = new File(cachedProject.rootPath);
            String rel = computeRelativeEntryPath(projectDir, htmlFile);
            if (rel != null) {
                WebProject project = library != null
                        ? library.findByOriginalPath(projectDir.getAbsolutePath(), "")
                        : null;
                if (project == null) {
                    project = new WebProject(
                            UUID.randomUUID().toString(),
                            projectDir.getName(),
                            WebProjectType.FOLDER,
                            projectDir.getAbsolutePath());
                    project.entryPointRelativePath = cachedProject.selectedEntry != null && !cachedProject.selectedEntry.isEmpty()
                            ? cachedProject.selectedEntry : rel;
                    project.detectionStatus = cachedProject.status;
                    project.missingDepsCount = cachedProject.missingDependencies == null ? 0 : cachedProject.missingDependencies.size();
                    project.availableEntries = new ArrayList<>(cachedProject.entryRelativePaths());
                    if (!project.availableEntries.contains(rel)) {
                        project.availableEntries.add(rel);
                    }
                    if (library != null) {
                        library.addOrUpdate(project);
                    }
                }
                return new PreviewLaunchSpec(project, rel);
            }
        }
        return null;
    }

    @Nullable
    private static PreviewLaunchSpec resolveFromZipArchive(
            WebPreviewLibrary library,
            File zipFile,
            String rawZipEntryPath) {
        String normEntry = HtmlEntryPointResolver.normalizeRelativePath(rawZipEntryPath);
        if (normEntry.isEmpty() || !HtmlEntryPointResolver.isHtmlFileName(normEntry)) return null;

        ArchiveInspectionResult inspection = ArchiveProjectAnalyzer.inspect(zipFile);
        if (inspection == null || inspection.subProjects == null || inspection.subProjects.isEmpty()) {
            return null;
        }
        ArchiveSubProject matchedSub = null;
        String entryInsideSub = normEntry;
        for (ArchiveSubProject sub : inspection.subProjects) {
            if (sub == null || sub.report == null || !sub.report.isPreviewable()) continue;
            String prefix = sub.subdirPrefix == null ? "" : HtmlEntryPointResolver.normalizeRelativePath(sub.subdirPrefix);
            if (!prefix.isEmpty() && !prefix.endsWith("/")) {
                prefix = prefix + "/";
            }
            if (prefix.isEmpty()) {
                if (matchedSub == null) {
                    matchedSub = sub;
                    entryInsideSub = normEntry;
                }
            } else if (normEntry.startsWith(prefix)) {
                matchedSub = sub;
                entryInsideSub = normEntry.substring(prefix.length());
                break;
            }
        }
        if (matchedSub == null) return null;

        String subdirKey = matchedSub.subdirPrefix == null ? "" : matchedSub.subdirPrefix;
        WebProject existing = library.findByOriginalPath(zipFile.getAbsolutePath(), subdirKey);
        if (existing != null) {
            return new PreviewLaunchSpec(existing, entryInsideSub);
        }
        WebProject created = WebProjectImporter.buildFromArchiveSubProject(zipFile, matchedSub, entryInsideSub);
        if (created == null) return null;
        library.addOrUpdate(created);
        return new PreviewLaunchSpec(created, entryInsideSub);
    }

    public static void launchPreview(Context context, PreviewLaunchSpec spec) {
        if (context == null || spec == null || spec.project == null) return;
        WebPreviewManager.library(context).markPreviewed(spec.project.id);
        Intent intent = new Intent(context, ProjectPreviewActivity.class);
        intent.putExtra(WebPreviewManager.EXTRA_PROJECT_ID, spec.project.id);
        String entry = (spec.entryRelativePath != null && !spec.entryRelativePath.isEmpty())
                ? spec.entryRelativePath
                : spec.project.safeEntryPath();
        intent.putExtra(WebPreviewManager.EXTRA_ENTRY_PATH, entry);
        context.startActivity(intent);
    }

    @Nullable
    private static File stageBufferToTempHtml(Context context, @Nullable String fileName, String content) {
        try {
            File stageDir = new File(context.getCacheDir(), "webpreview_editor_stage");
            if (!stageDir.exists() && !stageDir.mkdirs()) return null;
            String cleanName = stripRootDisplaySuffix(fileName);
            if (cleanName.isEmpty() || !HtmlEntryPointResolver.isHtmlFileName(cleanName)) {
                cleanName = "index.html";
            }
            cleanName = cleanName.replaceAll("[^a-zA-Z0-9._-]", "_");
            File out = new File(stageDir, cleanName);
            try (FileOutputStream fos = new FileOutputStream(out, false)) {
                fos.write(content.getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            return out;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String normalizeFsPath(@Nullable String path) {
        if (path == null) return "";
        String p = path.replace('\\', '/');
        while (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p.toLowerCase(Locale.ROOT).equals("/") ? "/" : p;
    }
}
