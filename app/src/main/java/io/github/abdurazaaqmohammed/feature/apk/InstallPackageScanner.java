package io.github.abdurazaaqmohammed.feature.apk;

import android.os.Environment;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Finds install-package files in shared storage with bounded recursion. */
public final class InstallPackageScanner {
    private static final int MAX_DEPTH = 6;
    private static final int MAX_RESULTS = 2000;

    private InstallPackageScanner() {
    }

    /** Detects a format from a file name. Returns null for other files. */
    public static InstallPackage.Format detectFormat(String name) {
        if (name == null) return null;
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".apks")) return InstallPackage.Format.APKS;
        if (lower.endsWith(".xapk")) return InstallPackage.Format.XAPK;
        if (lower.endsWith(".apkm")) return InstallPackage.Format.APKM;
        if (lower.endsWith(".aab")) return InstallPackage.Format.AAB;
        if (lower.endsWith(".apk")) {
            if (lower.startsWith("split_config.") || lower.startsWith("split_")) {
                return InstallPackage.Format.SPLIT_APK;
            }
            return InstallPackage.Format.APK;
        }
        return null;
    }

    /** Scans shared storage roots and returns matches sorted by name. */
    public static List<InstallPackage> scan() {
        List<InstallPackage> result = new ArrayList<>();
        File root = Environment.getExternalStorageDirectory();
        walk(root, 0, result, new HashSet<>());
        Collections.sort(result, new Comparator<InstallPackage>() {
            @Override
            public int compare(InstallPackage a, InstallPackage b) {
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return result;
    }

    private static void walk(File dir, int depth, List<InstallPackage> result, Set<String> visited) {
        if (dir == null || depth > MAX_DEPTH || result.size() >= MAX_RESULTS) return;
        if (Thread.currentThread().isInterrupted()) return;
        try {
            // Do not follow a symlink cycle into the same directory twice.
            if (!visited.add(dir.getCanonicalPath())) return;
        } catch (IOException ignored) {
            return;
        }
        File[] children;
        try {
            children = dir.listFiles();
        } catch (Exception ignored) {
            return;
        }
        if (children == null) return;
        for (File child : children) {
            if (result.size() >= MAX_RESULTS) return;
            if (Thread.currentThread().isInterrupted()) return;
            try {
                if (child.isDirectory()) {
                    if (skipDir(child, depth)) continue;
                    walk(child, depth + 1, result, visited);
                } else if (child.isFile()) {
                    InstallPackage.Format format = detectFormat(child.getName());
                    if (format != null) result.add(new InstallPackage(child, format));
                }
            } catch (Exception ignored) {
                // Continue scanning; one unreadable entry must not stop the walk.
            }
        }
    }

    private static boolean skipDir(File dir, int depth) {
        if (depth >= MAX_DEPTH) return true;
        String name = dir.getName();
        return name.startsWith(".")
                || "Android".equals(name)
                || "data".equals(name)
                || "obb".equals(name)
                || "cache".equals(name);
    }
}
