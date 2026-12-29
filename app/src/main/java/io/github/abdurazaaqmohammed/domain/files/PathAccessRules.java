package io.github.abdurazaaqmohammed.domain.files;

import java.nio.file.Path;

/**
 * Rules for resolving accessible storage paths.
 */
public final class PathAccessRules {

    public static final PathAccessRules defaultInstance = new PathAccessRules();

    private PathAccessRules() {
    }

    public String resolveAccessiblePath(String path) {
        if (path == null) return null;
        if (path.startsWith("/data/media/0/")) {
            return "/storage/emulated/0/" + path.substring("/data/media/0/".length());
        } else if (path.startsWith("/data/media/")) {
            return "/storage/emulated/" + path.substring("/data/media/".length());
        }
        return path;
    }
}
