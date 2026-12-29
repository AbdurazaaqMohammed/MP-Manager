package io.github.abdurazaaqmohammed.domain.system.linux;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Pure path and header rules for the Cortex rootfs.
 *
 * <p>This class has no Android dependencies and performs no file or network I/O.
 * Every relative path is checked against traversal outside the rootfs root.
 */
public final class CortexRootfsPaths {

    public static final String OS_RELEASE_PATH = "etc/os-release";
    public static final String SHELL_PATH = "bin/sh";
    public static final String APT_PATH = "usr/bin/apt";
    public static final String STAGING_DIR_NAME = "rootfs.staging";
    public static final String PREVIOUS_DIR_NAME = "rootfs.previous";
    public static final String TAR_FILE_NAME = "rootfs.tar";

    private static final String PART_SUFFIX = ".part";

    private static final List<String> EXECUTABLE_PATHS = Collections.unmodifiableList(Arrays.asList(
            "bin/dash", "usr/bin/dash", APT_PATH, "usr/bin/apt-get", "usr/bin/dpkg"));

    private CortexRootfsPaths() {
    }

    /** Returns the rootfs-relative paths that the extractor must mark executable. */
    public static List<String> executablePaths() {
        return EXECUTABLE_PATHS;
    }

    /**
     * Normalizes a rootfs-relative path and rejects traversal above the root.
     *
     * @return normalized relative path, or {@code "."} when the path resolves to the root itself
     * @throws IllegalArgumentException when the path is null, empty, absolute, or escapes the root
     */
    public static String normalizeRelativePath(String path) {
        if (path == null || path.isEmpty()) {
            throw new IllegalArgumentException("path must not be null or empty");
        }
        if (path.startsWith("/")) {
            throw new IllegalArgumentException("path must be relative: " + path);
        }
        if (path.indexOf('\0') >= 0) {
            throw new IllegalArgumentException("path contains a NUL character");
        }
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (parts.isEmpty()) {
                    throw new IllegalArgumentException("path escapes the rootfs: " + path);
                }
                parts.remove(parts.size() - 1);
                continue;
            }
            parts.add(part);
        }
        if (parts.isEmpty()) {
            return ".";
        }
        StringBuilder joined = new StringBuilder();
        for (String part : parts) {
            if (joined.length() > 0) {
                joined.append('/');
            }
            joined.append(part);
        }
        return joined.toString();
    }

    /** Joins a checked rootfs-relative path under the given root directory. */
    public static File resolveInside(File root, String relativePath) {
        if (root == null) {
            throw new IllegalArgumentException("root must not be null");
        }
        return new File(root, normalizeRelativePath(relativePath));
    }

    /**
     * Spells a symbolic link target relative to the link's own directory.
     *
     * <p>{@code libcortex-pty.so} rejects an absolute link target as leaving the rootfs.
     * Rewriting {@code /run} inside {@code var/run} to {@code ../run} keeps the same target inside
     * the rootfs. Relative targets are returned untouched.
     */
    public static String relativeLink(String entryName, String linkName) {
        if (linkName == null || !linkName.startsWith("/")) {
            return linkName;
        }
        List<String> parents = components(entryName);
        if (!parents.isEmpty()) {
            parents.remove(parents.size() - 1);
        }
        List<String> target = components(linkName);
        int common = 0;
        while (common < parents.size() && common < target.size()
                && parents.get(common).equals(target.get(common))) {
            common++;
        }
        StringBuilder relative = new StringBuilder();
        for (int i = common; i < parents.size(); i++) {
            relative.append("../");
        }
        for (int i = common; i < target.size(); i++) {
            if (i > common) {
                relative.append('/');
            }
            relative.append(target.get(i));
        }
        return relative.length() == 0 ? "." : relative.toString();
    }

    /** Splits a tar entry name into parts, dropping ".", ".." and empty segments. */
    private static List<String> components(String path) {
        List<String> parts = new ArrayList<>();
        for (String part : path.split("/")) {
            if (part.isEmpty() || ".".equals(part)) {
                continue;
            }
            if ("..".equals(part)) {
                if (!parts.isEmpty()) {
                    parts.remove(parts.size() - 1);
                }
                continue;
            }
            parts.add(part);
        }
        return parts;
    }

    /** Parses an HTTP Content-Length value, or returns -1 when absent or invalid. */
    public static long parseContentLength(String value) {
        if (value == null || value.isEmpty()) {
            return -1L;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    /** Resolves a redirect Location header against the current URL. */
    public static String resolveRedirect(String currentUrl, String location) throws IOException {
        if (location == null) {
            throw new IOException("redirect without Location from " + currentUrl);
        }
        return new URL(new URL(currentUrl), location).toString();
    }

    /** Returns the temporary partial-download file name for a destination file name. */
    public static String partFileName(String fileName) {
        return fileName + PART_SUFFIX;
    }
}
