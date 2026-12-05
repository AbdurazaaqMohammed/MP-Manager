package io.github.abdurazaaqmohammed.util.io;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Guards for filesystem paths that must not be modified without extra care.
 */
public final class PathGuards {

    private PathGuards() {
    }

    // Directories that should never be deleted (absolute block)
    private static final Set<String> BLOCKED_DELETE_PATHS = new HashSet<>(Arrays.asList(
            "/", "/system", "/system_ext", "/vendor", "/product", "/odm", "/oem",
            "/boot", "/recovery", "/sbin", "/proc", "/sys", "/dev",
            "/cache", "/tmp", "/mnt", "/storage",
            "/data", "/data/data", "/data/user", "/data/user_de",
            "/data/system", "/data/app", "/data/dalvik-cache",
            "/sdcard"
    ));

    public static boolean isPathBlocked(String path) {
        if (path == null) return true;
        String normalized = path.endsWith("/") && path.length() > 1 ? path.substring(0, path.length() - 1) : path;
        return BLOCKED_DELETE_PATHS.contains(normalized);
    }

    // Key directories: deletion is allowed but requires extra confirmation
    private static final Set<String> KEY_DIRECTORIES = new HashSet<>(Arrays.asList(
            "/data/data", "/data/user", "/data/user_de",
            "/data/system", "/data/system/packages.xml",
            "/system/build.prop", "/system/etc/hosts"
    ));

    public static boolean isPathInKeyDirectory(String path) {
        if (path == null) return false;
        String normalized = path.endsWith("/") && path.length() > 1 ? path.substring(0, path.length() - 1) : path;
        for (String key : KEY_DIRECTORIES) {
            if (normalized.equals(key) || normalized.startsWith(key + "/")) {
                return true;
            }
        }
        return false;
    }

    private static final String[] ROOT_ONLY_PREFIXES = {
            "/data", "/metadata", "/linkerconfig", "/bootstrap-apex",
            "/apex", "/config", "/cust", "/acct", "/dev",
            "/data_mirror", "/debug_ramdisk", "/mi_ext", "/root",
            "/mnt", "/mnt/media_rw"
    };

    public static String normalizePath(String path) {
        if (path == null) return "";
        String normalized = path;
        while (normalized.length() > 1 && normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    public static boolean isRootOnlyPath(String path) {
        if (path == null) return false;
        String normalized = normalizePath(path);
        for (String prefix : ROOT_ONLY_PREFIXES) {
            if (normalized.equals(prefix) || normalized.startsWith(prefix + "/")) return true;
        }
        return false;
    }

    /**
     * Checks whether navigating "up" from {@code currentPath} to {@code targetPath} is
     * valid for the current privilege level. Non-root browsing stops at user storage
     * boundaries ({@code /storage/emulated/<id>}, {@code /storage/emulated}, {@code /sdcard},
     * {@code /storage}, {@code /}) or unreadable parent directories, while root browsing
     * climbs to {@code "/"} and stops there.
     */
    public static boolean canStepUpTo(String currentPath,
                                        String targetPath,
                                        boolean rootBrowseActive,
                                        boolean targetCanRead,
                                        boolean shizukuAllowedTarget) {
        String tgt = normalizePath(targetPath);
        if (tgt.isEmpty()) return false;
        String cur = normalizePath(currentPath);
        if (!cur.isEmpty() && cur.equals(tgt)) return false;

        if (rootBrowseActive) {
            return !"/".equals(cur);
        }

        if ("/".equals(cur)
                || "/storage".equals(cur)
                || "/storage/emulated".equals(cur)
                || "/sdcard".equals(cur)
                || cur.matches("^/storage/emulated/\\d+$")) {
            return false;
        }
        if ("/storage/emulated".equals(tgt)) {
            return false;
        }
        if ("/".equals(tgt) && !targetCanRead && !shizukuAllowedTarget) {
            return false;
        }
        if ("/storage".equals(tgt) && !targetCanRead) {
            return false;
        }
        return targetCanRead || shizukuAllowedTarget;
    }

    /**
     * Returns {@code true} when Shizuku may step up into {@code targetPath}
     * (binder-allowed app-private storage, traversable restricted system trees,
     * root-side directories, or {@code /}), while never unlocking top-level
     * user-storage wrappers ({@code /storage}, {@code /storage/emulated}, {@code /sdcard}).
     */
    public static boolean isShizukuUpTarget(String targetPath, boolean shizukuBinderAllowed) {
        if (shizukuBinderAllowed) return true;
        String tgt = normalizePath(targetPath);
        if (tgt.isEmpty()) return false;
        if ("/storage".equals(tgt)
                || "/storage/emulated".equals(tgt)
                || "/sdcard".equals(tgt)
                || tgt.matches("^/storage/emulated/\\d+$")) {
            return false;
        }
        return "/".equals(tgt)
                || ShizukuTraversablePaths.isTraversableOrDescendant(tgt)
                || isRootOnlyPath(tgt);
    }

    private static final String[] NON_POSIX_SYMLINK_PREFIXES = {
            "/storage", "/sdcard", "/mnt/sdcard", "/mnt/media_rw", "/mnt/user",
            "/mnt/pass_through", "/mnt/androidwritable", "/mnt/installer",
            "/proc", "/sys", "/acct", "/config", "/apex", "/linkerconfig"
    };

    /**
     * Returns {@code true} when {@code dirPath} resides on a local POSIX filesystem
     * that supports symbolic links, excluding Android shared/external FUSE/vFAT/exFAT
     * storage and pseudo/immutable kernel mounts.
     */
    public static boolean isPosixSymlinkFilesystemPath(String dirPath) {
        if (dirPath == null || dirPath.isEmpty()) return false;
        String normalized = normalizePath(dirPath);
        if (!normalized.startsWith("/")) return false;
        for (String prefix : NON_POSIX_SYMLINK_PREFIXES) {
            if (normalized.equals(prefix) || normalized.startsWith(prefix + "/")) {
                return false;
            }
        }
        return true;
    }

    /**
     * Returns {@code true} when a symbolic link can be created inside {@code dirPath}
     * given the caller's effective write/privilege flags.
     */
    public static boolean canCreateSymlinkInPath(String dirPath,
                                                 boolean appWritable,
                                                 boolean rootWritable,
                                                 boolean shizukuGranted) {
        if (!isPosixSymlinkFilesystemPath(dirPath)) return false;
        if (appWritable || rootWritable) return true;
        if (!shizukuGranted) return false;
        String normalized = normalizePath(dirPath);
        return normalized.equals("/data/local/tmp")
                || normalized.startsWith("/data/local/tmp/");
    }
}
