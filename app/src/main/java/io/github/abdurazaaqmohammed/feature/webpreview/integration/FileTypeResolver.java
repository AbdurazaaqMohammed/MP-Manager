package io.github.abdurazaaqmohammed.feature.webpreview.integration;

import android.content.Context;
import android.text.format.Formatter;

import java.io.File;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.HtmlEntryPointResolver;
import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;

/**
 * Classifies file-manager entries into web-preview-relevant categories while keeping
 * supporting assets (CSS, JS, fonts, images) and unsupported files clearly separated.
 */
public final class FileTypeResolver {

    public enum FileKind {
        HTML_FILE,
        FOLDER,
        ZIP_ARCHIVE,
        SUPPORTING_ASSET,
        OTHER
    }

    private FileTypeResolver() {}

    public static FileKind resolve(File file) {
        if (file == null) return FileKind.OTHER;
        return resolve(file, file.isDirectory());
    }

    public static FileKind resolve(File file, boolean directoryHint) {
        if (file == null) return FileKind.OTHER;
        if (directoryHint || file.isDirectory()) {
            return FileKind.FOLDER;
        }
        String name = file.getName();
        if (name == null || name.isEmpty()) return FileKind.OTHER;
        String lower = name.toLowerCase(Locale.ROOT);

        if (HtmlEntryPointResolver.isHtmlFileName(lower)) {
            return FileKind.HTML_FILE;
        }
        if (HtmlEntryPointResolver.isWebSupportingAssetName(lower)) {
            return FileKind.SUPPORTING_ASSET;
        }
        if (lower.endsWith(".zip")) {
            return FileKind.ZIP_ARCHIVE;
        }
        // Only treat non-APK/JAR/package archives as potential ZIP web archives when magic bytes match ZIP
        if (!lower.endsWith(".apk") && !lower.endsWith(".apks") && !lower.endsWith(".xapk")
                && !lower.endsWith(".apkm") && !lower.endsWith(".aab") && !lower.endsWith(".jar")
                && file.isFile() && ArchiveBrowseUtil.isZipLike(file)) {
            return FileKind.ZIP_ARCHIVE;
        }
        return FileKind.OTHER;
    }

    public static boolean isPotentiallyEligibleKind(FileKind kind) {
        return kind == FileKind.HTML_FILE
                || kind == FileKind.ZIP_ARCHIVE;
    }

    public static String formatSubtitle(Context context, File file, FileKind kind) {
        if (context == null || file == null || kind == null) return "";
        long len = file.isFile() ? Math.max(0L, file.length()) : 0L;
        String sizeText = Formatter.formatShortFileSize(context, len);
        return switch (kind) {
            case HTML_FILE -> context.getString(R.string.wp_open_subtitle_html, sizeText);
            case FOLDER -> context.getString(R.string.wp_open_subtitle_folder);
            case ZIP_ARCHIVE -> context.getString(R.string.wp_open_subtitle_zip, sizeText);
            default -> sizeText;
        };
    }
}
