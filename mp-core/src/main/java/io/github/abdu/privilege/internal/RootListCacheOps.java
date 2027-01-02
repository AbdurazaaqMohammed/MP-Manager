package io.github.abdu.privilege.internal;

import io.github.abdu.domain.tools.shell.RootPathRules;
import io.github.abdu.domain.tools.shell.RootShellRules;

import java.io.File;

// RootManager root listing cache and cache key helpers. Bodies move verbatim from RootManager.
public final class RootListCacheOps {

    private RootListCacheOps() {
    }

    public static boolean isStaticSystemDir(RootManager host, String dir) {
        return RootShellRules.defaultInstance.isStaticSystemDir(dir);
    }

    public static boolean isPackageRootDir(RootManager host, String dir) {
        return RootPathRules.defaultInstance.isPackageRootDir(dir);
    }

    public static File[] cachedList(RootManager host, String dirPath) {
        if (dirPath == null) return null;
        try {
            RootManager.ListCacheEntry e = host.listCache.get(dirPath);
            long ttl = isStaticSystemDir(host, dirPath)
                    ? host.STATIC_DIR_CACHE_TTL
                    : (isPackageRootDir(host, dirPath) ? host.PACKAGE_ROOT_CACHE_TTL : host.LIST_CACHE_TTL);
            if (e != null && e.files() != null && System.currentTimeMillis() - e.at() < ttl) {
                return e.files().clone();
            }
            if (e != null) host.listCache.remove(dirPath);
        } catch (Exception ignored) {
        }
        return null;
    }

    public static void putCachedList(RootManager host, String dirPath, File[] files) {
        if (dirPath == null) return;
        try {
            if (files == null) {
                host.listCache.remove(dirPath);
                return;
            }
            host.listCache.put(dirPath, new RootManager.ListCacheEntry(files.clone(), System.currentTimeMillis()));
        } catch (Exception ignored) {
        }
    }

    public static void invalidatePath(RootManager host, String dirPath) {
        if (dirPath == null) return;
        try {
            host.listCache.remove(dirPath);
            String target = canonicalCacheKey(host, dirPath);
            for (String key : host.listCache.snapshot().keySet()) {
                if (key != null && target.equals(canonicalCacheKey(host, key))) {
                    host.listCache.remove(key);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void invalidateTree(RootManager host, String path) {
        if (path == null || path.isEmpty()) return;
        try {
            String norm = canonicalCacheKey(host, path);
            String prefix = "/".equals(norm) ? "/" : norm + "/";
            String parent = parentOfPath(host, norm);
            for (String key : host.listCache.snapshot().keySet()) {
                if (key == null) continue;
                String k = canonicalCacheKey(host, key);
                if (k.equals(norm) || k.startsWith(prefix) || (parent != null && k.equals(parent))) {
                    host.listCache.remove(key);
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static String canonicalCacheKey(RootManager host, String path) {
        String p = trimTrailingSlash(host, path);
        if (p.equals("/sdcard") || p.startsWith("/sdcard/")) {
            p = "/storage/emulated/0" + p.substring("/sdcard".length());
        }
        return trimTrailingSlash(host, RootFsInfoOps.emulatedAlias(host, p));
    }

    public static String trimTrailingSlash(RootManager host, String path) {
        return RootShellRules.defaultInstance.trimTrailingSlash(path);
    }

    public static String parentOfPath(RootManager host, String norm) {
        return RootShellRules.defaultInstance.parentOfPath(norm);
    }

    public static void invalidateListCache(RootManager host) {
        try {
            host.listCache.evictAll();
        } catch (Exception ignored) {
        }
    }
}
