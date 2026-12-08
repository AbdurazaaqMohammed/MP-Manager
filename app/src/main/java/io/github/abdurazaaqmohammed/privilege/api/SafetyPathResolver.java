package io.github.abdurazaaqmohammed.privilege.api;

import java.io.File;
import java.io.IOException;

/** Best-effort symlink resolution for this warning layer, including a new entry's existing parent. */
public final class SafetyPathResolver {
    public interface Resolver {
        String resolve(String absolutePath) throws IOException;
    }

    private SafetyPathResolver() { }

    public static String resolve(String absolutePath) throws IOException {
        // Android paths are POSIX paths. Keep host JVM tests independent of Windows drive roots.
        if (File.separatorChar != '/') return absolutePath;
        return new File(absolutePath).getCanonicalPath();
    }
}
