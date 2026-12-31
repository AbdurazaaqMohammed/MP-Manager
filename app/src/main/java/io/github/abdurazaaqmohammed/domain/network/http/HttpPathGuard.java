package io.github.abdurazaaqmohammed.domain.network.http;

import java.io.File;
import java.io.IOException;

/**
 * Path-containment rules extracted verbatim from
 * feature/httpserv/FileHttpServer.java:543-551 and :559-563.
 */
public final class HttpPathGuard {

    private HttpPathGuard() {}

    /** Parsed from feature/httpserv/FileHttpServer.java:543-551. */
    public static File canonicalInsideRoot(File root, String relative) throws IOException {
        String path = relative == null ? "" : relative;
        if (path.indexOf('\0') >= 0) throw new SecurityException("Invalid path");
        while (path.startsWith("/")) path = path.substring(1);
        File candidate = path.isEmpty() ? root : new File(root, path);
        File canonical = candidate.getCanonicalFile();
        String base = root.getPath();
        String resolved = canonical.getPath();
        if (!resolved.equals(base) && !resolved.startsWith(base + File.separator)) {
            throw new SecurityException("Path outside root");
        }
        return canonical;
    }

    /** Parsed from feature/httpserv/FileHttpServer.java:559-563. */
    public static String displayPath(String relative) {
        String path = relative == null ? "" : relative.replace('\\', '/');
        while (path.startsWith("/")) path = path.substring(1);
        return path.isEmpty() ? "/" : "/" + path;
    }
}