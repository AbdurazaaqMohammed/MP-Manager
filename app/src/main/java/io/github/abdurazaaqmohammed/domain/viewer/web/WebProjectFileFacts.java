package io.github.abdurazaaqmohammed.domain.viewer.web;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure file-fact helpers for web project detection.
 * Bodies are verbatim from feature/webpreview/detector/WebProjectDetector.java
 * (cards/C2.md rows 13-17) and
 * feature/webpreview/detector/FileExplorerWebBadgeResolver.java (:100-119).
 */
public final class WebProjectFileFacts {

    /** Origin: FileExplorerWebBadgeResolver.java:33-37. */
    private static final Set<String> SYSTEM_BUCKET_NAMES = Set.of(
            "download", "downloads", "documents", "dcim", "pictures",
            "music", "movies", "alarms", "notifications", "podcasts",
            "ringtones", "audiobooks", "android", "backups", "crash"
    );

    /** Origin: FileExplorerWebBadgeResolver.java:39-42. */
    private static final Set<String> SYSTEM_BUCKET_PATHS = Set.of(
            "/", "/storage", "/storage/emulated", "/storage/emulated/0",
            "/sdcard", "/mnt", "/mnt/sdcard"
    );

    private WebProjectFileFacts() {}

    /**
     * Origin: FileExplorerWebBadgeResolver.java:100-119 (C2.md row 17 precondition).
     * Pure File/Locale/Set. Moved before anything references it.
     */
    public static boolean isSystemOrStorageBucket(File folder) {
        if (folder == null) return true;
        String normPath = normalizePath(folder.getAbsolutePath()).toLowerCase(Locale.ROOT);
        if (SYSTEM_BUCKET_PATHS.contains(normPath)) return true;

        String name = folder.getName().toLowerCase(Locale.ROOT);
        if (name.startsWith(".")) return true;
        if (SYSTEM_BUCKET_NAMES.contains(name)) {
            File parent = folder.getParentFile();
            if (parent == null) return true;
            String parentPath = normalizePath(parent.getAbsolutePath()).toLowerCase(Locale.ROOT);
            if (SYSTEM_BUCKET_PATHS.contains(parentPath)
                    || "0".equals(parent.getName())
                    || "sdcard".equals(parent.getName().toLowerCase(Locale.ROOT))) {
                return true;
            }
            return "download".equals(name) || "downloads".equals(name) || "dcim".equals(name);
        }
        return false;
    }

    /** Origin: FileExplorerWebBadgeResolver.java:142-149. Sole caller is isSystemOrStorageBucket. */
    private static String normalizePath(String path) {
        if (path == null) return "";
        String p = path.replace('\\', '/');
        while (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    /**
     * Origin: WebProjectDetector.java:225-232 (C2.md row 17).
     * Call site :228 repathed from FileExplorerWebBadgeResolver to the local move.
     */
    public static boolean isQuickCandidate(File target) {
        if (target == null) return false;
        if (target.isDirectory()) {
            return !isSystemOrStorageBucket(target);
        }
        String name = target.getName().toLowerCase(Locale.ROOT);
        return HtmlEntryPointResolver.isHtmlFileName(name) || name.endsWith(".zip");
    }

    /** Origin: WebProjectDetector.java:444-458 (C2.md row 13). */
    public static boolean looksLikeBinary(File file) {
        if (file == null || !file.isFile() || !file.canRead()) return true;
        long len = file.length();
        if (len == 0L) return false;
        byte[] buf = new byte[(int) Math.min(1024L, len)];
        try (FileInputStream fis = new FileInputStream(file)) {
            int n = fis.read(buf);
            for (int i = 0; i < n; i++) {
                if (buf[i] == 0) return true;
            }
            return false;
        } catch (Exception e) {
            return true;
        }
    }

    /**
     * Origin: WebProjectDetector.java:460-464 (C2.md row 14).
     * Visibility private -> public: cross-package callers :178,:343,:426,:467.
     */
    public static long resolveParentMtime(File target) {
        if (target == null || target.isDirectory()) return 0L;
        File parent = target.getParentFile();
        return parent != null ? parent.lastModified() : 0L;
    }

    /**
     * Origin: WebProjectDetector.java:534-544 (C2.md row 15).
     * Visibility private -> public: cross-package caller :512.
     */
    public static boolean hasDirectRootHtmlFile(File folder) {
        File[] children = folder.listFiles();
        if (children == null) return false;
        for (File child : children) {
            if (child != null && child.isFile() && child.canRead()
                    && HtmlEntryPointResolver.isHtmlFileName(child.getName())) {
                return true;
            }
        }
        return false;
    }

    /** Origin: WebProjectDetector.java:658-686 (C2.md row 16). */
    public static List<String> scanLocalFilesBounded(File root, int maxDepth, int maxFiles) {
        List<String> out = new ArrayList<>();
        if (root == null || !root.isDirectory()) return out;

        record Node(File dir, String prefix, int depth) {}
        ArrayDeque<Node> queue = new ArrayDeque<>();
        queue.add(new Node(root, "", 0));

        while (!queue.isEmpty() && out.size() < maxFiles) {
            Node cur = queue.poll();
            File[] children = cur.dir.listFiles();
            if (children == null) continue;
            for (File child : children) {
                if (out.size() >= maxFiles) break;
                String name = child.getName();
                if (name.startsWith(".")) continue;
                String rel = cur.prefix.isEmpty() ? name : cur.prefix + "/" + name;
                if (child.isDirectory()) {
                    if ("node_modules".equals(name) || ".git".equals(name)) continue;
                    if (cur.depth + 1 <= maxDepth) {
                        queue.add(new Node(child, rel, cur.depth + 1));
                    }
                } else {
                    out.add(rel);
                }
            }
        }
        return out;
    }
}
