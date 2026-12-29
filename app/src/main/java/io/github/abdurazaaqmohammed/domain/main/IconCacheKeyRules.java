package io.github.abdurazaaqmohammed.domain.main;

import java.util.Locale;

/**
 * Pure string rules for icon cache keys and split archive names.
 * Extracted from the row icon loader class in the app module.
 * Line numbers refer to the original FileIconLoader.java source.
 * This class uses only java.* types and has no platform dependency.
 */
public class IconCacheKeyRules {

    /** Shared instance for callers that hold no state of their own. */
    public static final IconCacheKeyRules defaultInstance = new IconCacheKeyRules();

    /**
     * Builds the zip thumbnail cache key. Original line 429:
     * "zip:" + archive path + "!" + entry path + ":" + archive mtime.
     * The original caller rejects a null entry path first (line 421).
     */
    public String zipThumbCacheKey(String archivePath, String entryPath,
            long archiveLastModified) {
        return "zip:" + archivePath + "!" + entryPath + ":" + archiveLastModified;
    }

    /**
     * Checks a file name for a split archive suffix. Original lines 1454-1456.
     * The original caller rejects null and empty names first (line 1450),
     * so a null name returns false here.
     */
    public boolean isSplitArchiveName(String name) {
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".apks")
                || lower.endsWith(".xapk")
                || lower.endsWith(".apkm")
                || lower.endsWith(".aspk");
    }

    /**
     * Removes one trailing slash from a path. Original line 1380.
     * The same expression repeats at lines 1386 and 1554.
     * Original callers reject null and empty paths first (lines 1379, 1385);
     * this method passes them through unchanged.
     */
    public String trimTrailingSlash(String path) {
        if (path == null || path.isEmpty()) return path;
        return path.endsWith("/") && path.length() > 1
                ? path.substring(0, path.length() - 1)
                : path;
    }

    /** Builds the split badge cache key. Original lines 1458 and 1499. */
    public String splitBadgeCacheKey(String tag) {
        return "split:" + tag;
    }

    /** Builds the package badge cache key. Original lines 1471 and 1521. */
    public String pkgBadgeCacheKey(String pkg) {
        return "pkg:" + pkg;
    }
}
