package io.github.abdurazaaqmohammed.util.io;

import java.io.File;
import java.io.IOException;

/** Canonical containment check for a child path inside a root directory. */
public final class SafePath {

    private SafePath() {}

    /**
     * Resolves one relative path inside the canonical root.
     * Throws when the resolved path escapes the root.
     */
    public static File resolveSafeChild(File root, String relativePath) throws IOException {
        File rootCanonical = root.getCanonicalFile();
        File resolved = new File(rootCanonical, relativePath).getCanonicalFile();
        String rootPath = rootCanonical.getPath();
        String prefix = rootPath.endsWith(File.separator) ? rootPath : rootPath + File.separator;
        if (!resolved.getPath().startsWith(prefix)) {
            throw new IOException("Blocked unsafe output path: " + relativePath);
        }
        return resolved;
    }
}
