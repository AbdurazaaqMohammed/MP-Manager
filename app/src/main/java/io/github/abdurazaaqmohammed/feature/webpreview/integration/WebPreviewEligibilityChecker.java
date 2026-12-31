package io.github.abdurazaaqmohammed.feature.webpreview.integration;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.util.List;


import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.domain.viewer.web.DetectionStatus;
import io.github.abdurazaaqmohammed.domain.viewer.web.ProjectStructureReport;

/**
 * Determines whether a selected HTML file, folder, or ZIP archive contains a valid
 * web preview target and reports missing-dependency warnings for incomplete projects.
 */
public final class WebPreviewEligibilityChecker {

    /** Eligibility texts; the composition root binds them via {@link #setTexts}. */
    private static volatile java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.tools.WebPreviewTexts> texts =
            () -> { throw new IllegalStateException("WebPreviewTexts not bound"); };

    /** Binds the eligibility texts at the composition root. */
    public static void setTexts(java.util.function.Supplier<io.github.abdurazaaqmohammed.domain.tools.WebPreviewTexts> supplier) { texts = supplier; }

    public static final class EligibilityResult {
        public final boolean eligible;
        public final FileTypeResolver.FileKind kind;
        public final ProjectStructureReport report;
        public final boolean incompleteProject;
        public final int missingDepsCount;

        public EligibilityResult(boolean eligible,
                                 FileTypeResolver.FileKind kind,
                                 ProjectStructureReport report,
                                 boolean incompleteProject,
                                 int missingDepsCount) {
            this.eligible = eligible;
            this.kind = kind;
            this.report = report;
            this.incompleteProject = incompleteProject;
            this.missingDepsCount = missingDepsCount;
        }

        public static EligibilityResult ineligible(FileTypeResolver.FileKind kind) {
            return new EligibilityResult(false, kind, null, false, 0);
        }
    }

    private WebPreviewEligibilityChecker() {}

    /**
     * Evaluates smart opening dialog eligibility synchronously from cache only.
     * Directories always return ineligible; only valid HTML/HTM files and verified
     * web-project ZIP archives are eligible. Returns null on cache miss.
     */
    public static EligibilityResult peekCached(File target) {
        if (target == null || target.isDirectory() || !target.isFile() || !target.canRead()) {
            return EligibilityResult.ineligible(FileTypeResolver.resolve(target));
        }
        FileTypeResolver.FileKind kind = FileTypeResolver.resolve(target);
        if (!FileTypeResolver.isPotentiallyEligibleKind(kind)) {
            return EligibilityResult.ineligible(kind);
        }
        if (!WebProjectDetector.isQuickCandidate(target)) {
            return EligibilityResult.ineligible(kind);
        }
        ProjectStructureReport cached = WebProjectDetector.peekCached(target);
        if (cached == null) return null;
        return fromReport(kind, cached);
    }

    /**
     * Evaluates whether {@code target} should open the smart Web Preview choice dialog.
     * Folders (even containing index.html or nested projects), standalone CSS/JS/asset files,
     * corrupt/non-web ZIP archives, and binary/unreadable files return {@code eligible = false}.
     */
    public static EligibilityResult evaluate(File target) {
        if (target == null || !target.exists() || target.isDirectory() || !target.isFile() || !target.canRead()) {
            return EligibilityResult.ineligible(
                    target != null && target.isDirectory() ? FileTypeResolver.FileKind.FOLDER : FileTypeResolver.FileKind.OTHER);
        }
        FileTypeResolver.FileKind kind = FileTypeResolver.resolve(target);
        if (!FileTypeResolver.isPotentiallyEligibleKind(kind)) {
            return EligibilityResult.ineligible(kind);
        }
        if (!WebProjectDetector.isQuickCandidate(target)) {
            return EligibilityResult.ineligible(kind);
        }
        ProjectStructureReport report = WebProjectDetector.detectSync(target);
        return fromReport(kind, report);
    }

    private static EligibilityResult fromReport(FileTypeResolver.FileKind kind, ProjectStructureReport report) {
        if (kind != FileTypeResolver.FileKind.HTML_FILE && kind != FileTypeResolver.FileKind.ZIP_ARCHIVE) {
            return EligibilityResult.ineligible(kind);
        }
        if (report == null || !report.isPreviewable()) {
            return EligibilityResult.ineligible(kind);
        }
        boolean incomplete = report.status == DetectionStatus.PARTIALLY_SUPPORTED;
        int missingCount = report.missingDependencies == null ? 0 : report.missingDependencies.size();
        return new EligibilityResult(true, kind, report, incomplete, missingCount);
    }

    /**
     * Avoids prompting web-preview dialogs on "/" or the primary shared storage root itself.
     * Safe to invoke inside pure JVM unit tests when Android Environment stubs throw.
     */
    public static boolean isProtectedStorageRoot(File folder) {
        if (folder == null) return true;
        String path = folder.getAbsolutePath();
        if ("/".equals(path) || "/storage".equals(path) || "/storage/emulated".equals(path)) {
            return true;
        }
        try {
            File extRoot = Environment.getExternalStorageDirectory();
            if (extRoot != null && extRoot.getAbsolutePath().equals(path)) {
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static String buildWarningMessage(Context context, ProjectStructureReport report) {
        if (context == null || report == null || report.missingDependencies == null || report.missingDependencies.isEmpty()) {
            return "";
        }
        List<String> deps = report.missingDependencies;
        StringBuilder preview = new StringBuilder();
        int shown = Math.min(2, deps.size());
        for (int i = 0; i < shown; i++) {
            if (i > 0) preview.append(", ");
            preview.append(deps.get(i));
        }
        if (deps.size() > shown) {
            preview.append("…");
        }
        return String.format(texts.get().wpOpenIncompleteWarning(), deps.size(), preview.toString());
    }
}
