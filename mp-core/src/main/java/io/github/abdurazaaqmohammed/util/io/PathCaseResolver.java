package io.github.abdurazaaqmohammed.util.io;

import java.io.File;

/**
 * Recovers a stored path whose letter case no longer matches the disk.
 *
 * <p>A bookmark keeps the path text from the moment the user saved it.
 * Android storage is case-sensitive, so a later rename of one folder
 * ("Download" to "download") makes the saved path invalid even though the
 * folder is still there. Resolution walks the path one segment at a time and
 * accepts a child when exactly one child matches ignoring case.</p>
 *
 * <p>The resolver returns the input unchanged when the path already exists,
 * when a segment is missing, or when a match is ambiguous. It never invents a
 * path, so a wrong input keeps the old behavior.</p>
 */
public final class PathCaseResolver {

    private PathCaseResolver() {
    }

    /** Resolves {@code path} against the disk, or returns it unchanged. */
    public static File resolve(File path) {
        if (path == null) return null;
        String raw = path.getAbsolutePath();
        if (path.exists() || isSyntheticPath(raw)) return path;

        String[] parts = raw.split("[\\\\/]+");
        if (parts.length == 0) return path;
        File current;
        int start;
        if (raw.startsWith("/")) {
            current = new File("/");
            start = 0;
        } else if (parts[0].length() == 2 && parts[0].charAt(1) == ':') {
            current = new File(parts[0] + File.separator);
            start = 1;
        } else {
            current = new File("");
            start = 0;
        }
        for (int i = start; i < parts.length; i++) {
            String segment = parts[i];
            if (segment.isEmpty()) continue;
            File exact = new File(current, segment);
            if (exact.exists()) {
                current = exact;
                continue;
            }
            File match = uniqueIgnoreCaseChild(current, segment);
            if (match == null) return path;
            current = match;
        }
        return current.exists() ? current : path;
    }

    /** Convenience overload for nullable path strings. */
    public static File resolve(String path) {
        if (path == null) return null;
        return resolve(new File(path));
    }

    private static File uniqueIgnoreCaseChild(File parent, String segment) {
        File[] children;
        try {
            children = parent.listFiles();
        } catch (Exception e) {
            return null;
        }
        if (children == null) return null;
        File match = null;
        for (File child : children) {
            if (child.getName().equalsIgnoreCase(segment)) {
                if (match != null) return null; // ambiguous: two names differ only by case
                match = child;
            }
        }
        return match;
    }

    /** Provider and network paths are not real disk paths and must not be resolved. */
    private static boolean isSyntheticPath(String path) {
        return path.startsWith("saf:") || path.contains("://");
    }
}
