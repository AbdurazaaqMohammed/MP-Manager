package io.github.abdurazaaqmohammed.feature.webpreview.integration;

import java.io.File;
import java.io.InputStream;
import java.util.Locale;

import io.github.abdurazaaqmohammed.feature.webpreview.detector.ArchiveProjectAnalyzer;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;

/**
 * Classifies shared files/folders/archives received by the File Action Screen
 * and checks ZIP streams safely for valid HTML project entry points.
 */
public final class SharedWebPreviewHelper {

    public enum CandidateKind {
        HTML_FILE,
        FOLDER,
        ZIP_ARCHIVE,
        UNSUPPORTED
    }

    private SharedWebPreviewHelper() {}

    public static CandidateKind classifyCandidate(String displayName, String mime, File resolvedFile) {
        if (resolvedFile != null && resolvedFile.isDirectory()) {
            return CandidateKind.FOLDER;
        }
        String lowerMime = mime == null ? null : mime.trim().toLowerCase(Locale.ROOT);
        if ("vnd.android.document/directory".equals(lowerMime)
                || "resource/folder".equals(lowerMime)) {
            return CandidateKind.FOLDER;
        }

        String ext = extensionOf(displayName);
        if ("html".equals(ext) || "htm".equals(ext)) {
            return CandidateKind.HTML_FILE;
        }
        if ("text/html".equals(lowerMime) || "application/xhtml+xml".equals(lowerMime)) {
            // Only treat as HTML when extension isn't explicitly a different non-HTML asset
            if (ext == null || ext.isEmpty() || "html".equals(ext) || "htm".equals(ext) || "xhtml".equals(ext)) {
                return CandidateKind.HTML_FILE;
            }
        }

        // Exclude known package/non-zip archives even if zip-backed
        if ("apk".equals(ext) || "apks".equals(ext) || "xapk".equals(ext)
                || "apkm".equals(ext) || "aab".equals(ext) || "jar".equals(ext)
                || "rar".equals(ext) || "7z".equals(ext) || "tar".equals(ext)
                || "gz".equals(ext) || "tgz".equals(ext) || "bz2".equals(ext)
                || "xz".equals(ext) || "epub".equals(ext) || "cbz".equals(ext)) {
            return CandidateKind.UNSUPPORTED;
        }

        if ("zip".equals(ext)) {
            return CandidateKind.ZIP_ARCHIVE;
        }
        if ("application/zip".equals(lowerMime) || "application/x-zip-compressed".equals(lowerMime)) {
            return CandidateKind.ZIP_ARCHIVE;
        }

        if (resolvedFile != null && resolvedFile.isFile() && ext == null && ArchiveBrowseUtil.isZipLike(resolvedFile)) {
            return CandidateKind.ZIP_ARCHIVE;
        }

        return CandidateKind.UNSUPPORTED;
    }

    public static ArchiveProjectAnalyzer.StreamCheckResult inspectZipStream(InputStream in) {
        return ArchiveProjectAnalyzer.inspectStreamContainsHtml(in);
    }

    public static String extensionOf(String name) {
        if (name == null) return null;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        int dot = name.lastIndexOf('.');
        if (dot <= slash || dot == name.length() - 1) return null;
        String ext = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        int q = ext.indexOf('?');
        if (q >= 0) ext = ext.substring(0, q);
        return ext.isEmpty() ? null : ext;
    }
}
