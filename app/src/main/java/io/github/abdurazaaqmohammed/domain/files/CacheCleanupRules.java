package io.github.abdurazaaqmohammed.domain.files;

import java.io.File;
import java.util.Locale;

/**
 * Pure filesystem rules for the settings "clear cache" tool.
 * <p>
 * This class holds the protection list, the cleanable size computation, and
 * the deletion order. It has no UI, no preferences, and no Android
 * dependencies. SettingsController delegates to these methods.
 */
public final class CacheCleanupRules {

    /** Shared instance for adapter call sites. */
    public static final CacheCleanupRules defaultInstance = new CacheCleanupRules();

    private CacheCleanupRules() {
    }

    /**
     * Preserves high-value caches that are lightweight but expensive to regenerate:
     * - apk_icon_cache / extractor_icons / apk_icon_tmp: App thumbnails & icons (prevents laggy reloads)
     * - oat_primary / code_cache: Pre-compiled runtime JIT/AOT code
     * - text_editor_session_*.json: Unsaved text editor drafts & sessions
     * - xposed-user-key.jks: User signing keystores
     */
    public static boolean isProtectedCacheItem(File file) {
        if (file == null) return false;
        String name = file.getName();
        if ("apk_icon_cache".equals(name) || "extractor_icons".equals(name) || "apk_icon_tmp".equals(name)) return true;
        if ("oat_primary".equals(name) || "code_cache".equals(name)) return true;
        String lower = name.toLowerCase(Locale.ROOT);
        if (name.startsWith("text_editor_session_") && lower.endsWith(".json")) return true;
        if (lower.endsWith(".jks") || lower.endsWith(".bks") || lower.endsWith(".keystore")) return true;
        return false;
    }

    public static long getCleanableDirectorySize(File dir) {
        if (dir == null || !dir.exists()) return 0L;
        long bytes = 0L;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (isProtectedCacheItem(child)) continue;
                if (child.isDirectory()) bytes += getCleanableDirectorySize(child);
                else bytes += child.length();
            }
        }
        return bytes;
    }

    public static void deleteCleanableDirContents(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (isProtectedCacheItem(child)) continue;
                if (child.isDirectory()) {
                    deleteCleanableDirContents(child);
                    //noinspection ResultOfMethodCallIgnored
                    child.delete();
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    child.delete();
                }
            }
        }
    }
}