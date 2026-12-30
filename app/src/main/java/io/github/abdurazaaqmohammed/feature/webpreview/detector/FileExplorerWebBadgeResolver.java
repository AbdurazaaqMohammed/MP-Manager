package io.github.abdurazaaqmohammed.feature.webpreview.detector;

import java.io.File;
import java.util.Locale;
import java.util.Set;

import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.domain.viewer.web.HtmlEntryPointResolver;

/**
 * Provides lightweight folder classification helpers for event-driven web project detection.
 * File Explorer row badge scanning and background badge resolution have been intentionally removed
 * so file-list rendering and scrolling incur zero I/O or animation overhead.
 */
public final class FileExplorerWebBadgeResolver {

    public enum BadgeType {
        NONE,
        BROWSER,
        GLOBE_QUESTION
    }

    public interface BadgeCallback {
        void onResolved(BadgeType badgeType);
    }

    public interface Callback {
        void onResolved(boolean eligible);
    }

    private static final int MAX_ROOT_SCAN_ENTRIES = 250;

    private static final Set<String> SYSTEM_BUCKET_NAMES = Set.of(
            "download", "downloads", "documents", "dcim", "pictures",
            "music", "movies", "alarms", "notifications", "podcasts",
            "ringtones", "audiobooks", "android", "backups", "crash"
    );

    private static final Set<String> SYSTEM_BUCKET_PATHS = Set.of(
            "/", "/storage", "/storage/emulated", "/storage/emulated/0",
            "/sdcard", "/mnt", "/mnt/sdcard"
    );

    private FileExplorerWebBadgeResolver() {}

    public static void invalidate(String path) {
        // Badges are disabled in File Explorer.
    }

    public static void clearCache() {
        // Badges are disabled in File Explorer.
    }

    public static boolean isQuickCandidate(File target) {
        return false;
    }

    public static BadgeType peekCachedBadge(File target) {
        return BadgeType.NONE;
    }

    public static Boolean peekCached(File target) {
        return Boolean.FALSE;
    }

    public static void resolveBadgeAsync(File target, BadgeCallback callback) {
        if (callback != null) {
            callback.onResolved(BadgeType.NONE);
        }
    }

    public static void resolveAsync(File target, Callback callback) {
        if (callback != null) {
            callback.onResolved(false);
        }
    }

    public static boolean isEligibleSync(File target) {
        return false;
    }

    public static BadgeType resolveBadgeSync(File target) {
        return BadgeType.NONE;
    }

    public static BadgeType peekCachedZipEntryBadge(ZipEntryInfo entry) {
        return BadgeType.NONE;
    }

    public static void resolveZipEntryBadgeAsync(ZipEntryInfo entry, BadgeCallback callback) {
        if (callback != null) {
            callback.onResolved(BadgeType.NONE);
        }
    }

    public static BadgeType resolveZipEntryBadgeSync(ZipEntryInfo entry) {
        return BadgeType.NONE;
    }

    public static boolean isSystemOrStorageBucket(File folder) {
        if (folder == null) return true;
        String normPath = normalizePath(folder.getAbsolutePath()).toLowerCase(Locale.ROOT);
        if (SYSTEM_BUCKET_PATHS.contains(normPath)) return true;

        String name = folder.getName().toLowerCase(Locale.ROOT);
        if (name.startsWith(".")) return true;
        if (SYSTEM_BUCKET_NAMES.contains(name)) {
            File parent = folder.getParentFile();
            if (parent == null) return true;
            String parentPath = normalizePath(parent.getAbsolutePath()).toLowerCase(Locale.ROOT);
            if (SYSTEM_BUCKET_PATHS.contains(parentPath)
                    || "0".equals(parent.getName())
                    || "sdcard".equals(parent.getName().toLowerCase(Locale.ROOT))) {
                return true;
            }
            return "download".equals(name) || "downloads".equals(name) || "dcim".equals(name);
        }
        return false;
    }

    /**
     * Returns true ONLY if folder is not a system storage bucket and contains a direct depth-0
     * readable HTML entry point (e.g. index.html / index.htm / *.html directly at its root).
     */
    public static boolean isActualProjectRootFolder(File folder) {
        if (folder == null || !folder.isDirectory() || !folder.canRead() || isSystemOrStorageBucket(folder)) {
            return false;
        }
        File[] children = folder.listFiles();
        if (children == null) return false;
        int checked = 0;
        for (File child : children) {
            if (++checked > MAX_ROOT_SCAN_ENTRIES) break;
            if (child != null && child.isFile() && child.canRead()
                    && HtmlEntryPointResolver.isHtmlFileName(child.getName())) {
                return true;
            }
        }
        return false;
    }

    private static String normalizePath(String path) {
        if (path == null) return "";
        String p = path.replace('\\', '/');
        while (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }
}
