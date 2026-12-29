package io.github.abdurazaaqmohammed.domain.tools.shell;

import java.util.regex.Pattern;

/**
 * Extracted path and permission command-string helpers from RootManager.
 * Each method is extracted verbatim from the source file.
 */
public class RootPathRules {

    public static final RootPathRules defaultInstance = new RootPathRules();

    /**
     * Original method: emulatedAlias — RootManager.java line 686
     */
    public String emulatedAlias(String path) {
        if (path == null) return null;
        if (path.equals("/storage/emulated")) return "/data/media";
        if (path.startsWith("/storage/emulated/")) {
            return "/data/media/" + path.substring("/storage/emulated/".length());
        }
        return path;
    }

    /**
     * Original method: isPackageRootDir — RootManager.java line 1927
     */
    public boolean isPackageRootDir(String dir) {
        return dir != null && PACKAGE_ROOT_DIR.matcher(dir).matches();
    }

    /**
     * Original method: canonicalCacheKey — RootManager.java line 1990
     */
    public String canonicalCacheKey(String path) {
        if (path == null) return null;
        String p = RootShellRules.defaultInstance.trimTrailingSlash(path);
        if (p.equals("/sdcard") || p.startsWith("/sdcard/")) {
            p = "/storage/emulated/0" + p.substring("/sdcard".length());
        }
        return RootShellRules.defaultInstance.trimTrailingSlash(emulatedAlias(p));
    }

    private static final Pattern PACKAGE_ROOT_DIR = Pattern.compile(
            "^/(?:storage/emulated/\\d+|sdcard|data/media/\\d+)/Android/(?:data|obb)/?$");
}
