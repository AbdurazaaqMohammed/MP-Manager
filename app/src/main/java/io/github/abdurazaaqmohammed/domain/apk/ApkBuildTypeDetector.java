package io.github.abdurazaaqmohammed.domain.apk;

import com.reandroid.apkeditor.compile.BuildOptions;

import java.io.File;

/**
 * Detects the build type of a decompiled APK root directory.
 * Moved verbatim from ui/main/MainActivity.java lines 3552-3641
 * (W3-1 extraction); behavior is unchanged.
 */
public final class ApkBuildTypeDetector {

    private ApkBuildTypeDetector() {
    }

    /**
     * Returns the matching {@link BuildOptions} type constant when {@code files}
     * represents a decompiled APK root directory, or {@code null} otherwise.
     */
    public static String detectDecompiledApkBuildType(File[] files) {
        if (files == null || files.length == 0) return null;
        boolean hasXmlManifest = false;
        boolean hasBinManifest = false;
        boolean hasCode = false;
        boolean hasResourcesDir = false;
        boolean hasResDir = false;
        boolean hasUncompressedJson = false;
        boolean hasArsc = false;
        for (File f : files) {
            if (f == null) continue;
            String n = f.getName();
            if ("AndroidManifest.xml.json".equals(n)) return BuildOptions.TYPE_JSON;
            else if ("AndroidManifest.xml.bin".equals(n)) hasBinManifest = true;
            else if ("AndroidManifest.xml".equals(n)) hasXmlManifest = true;
            else if ("dex".equals(n) || "classes.dex".equals(n) || "classes".equals(n) || "smali".equals(n) || n.startsWith("smali_classes")) hasCode = true;
            else if ("resources".equals(n)) hasResourcesDir = true;
            else if ("res".equals(n)) hasResDir = true;
            else if ("uncompressed-files.json".equals(n)) hasUncompressedJson = true;
            else if ("resources.arsc".equals(n)) hasArsc = true;
        }
        boolean hasAnyRes = hasResourcesDir || hasResDir;
        if (hasBinManifest) {
            if (hasArsc) return BuildOptions.TYPE_RAW;
            if (hasAnyRes) return BuildOptions.TYPE_XML;
            if (hasUncompressedJson || hasCode) return BuildOptions.TYPE_RAW;
            return null;
        }
        if (!hasXmlManifest) return null;
        if (hasResourcesDir && hasUncompressedJson) return BuildOptions.TYPE_XML;
        if (!hasCode) return null;
        if (hasAnyRes || hasUncompressedJson) return BuildOptions.TYPE_XML;
        if (hasArsc) return BuildOptions.TYPE_RAW;
        return null;
    }

    /**
     * Checks whether {@code folder} is a decompiled APK root without listing
     * unrelated directories (returns immediately if no manifest marker is present).
     */
    public static String detectDecompiledApkBuildType(File folder) {
        if (folder == null || !folder.isDirectory() || !folder.canRead()) return null;
        if (new File(folder, "AndroidManifest.xml.json").isFile()) {
            return BuildOptions.TYPE_JSON;
        }
        boolean hasBinManifest = new File(folder, "AndroidManifest.xml.bin").isFile();
        boolean hasXmlManifest = !hasBinManifest && new File(folder, "AndroidManifest.xml").isFile();
        if (!hasBinManifest && !hasXmlManifest) return null;

        boolean hasResourcesDir = new File(folder, "resources").exists();
        boolean hasAnyRes = hasResourcesDir || new File(folder, "res").exists();
        boolean hasUncompressedJson = new File(folder, "uncompressed-files.json").exists();
        boolean hasArsc = new File(folder, "resources.arsc").exists();

        if (hasBinManifest) {
            if (hasArsc) return BuildOptions.TYPE_RAW;
            if (hasAnyRes) return BuildOptions.TYPE_XML;
            if (hasUncompressedJson || hasDecompiledCodeDir(folder)) return BuildOptions.TYPE_RAW;
            return null;
        }
        if (hasResourcesDir && hasUncompressedJson) {
            return BuildOptions.TYPE_XML;
        }
        if (!hasDecompiledCodeDir(folder)) return null;
        if (hasAnyRes || hasUncompressedJson) return BuildOptions.TYPE_XML;
        if (hasArsc) return BuildOptions.TYPE_RAW;
        return null;
    }

    private static boolean hasDecompiledCodeDir(File folder) {
        if (new File(folder, "dex").exists()
                || new File(folder, "classes.dex").exists()
                || new File(folder, "classes").exists()
                || new File(folder, "smali").exists()) {
            return true;
        }
        String[] names = folder.list();
        if (names != null) {
            for (String n : names) {
                if (n != null && n.startsWith("smali_classes")) {
                    return true;
                }
            }
        }
        return false;
    }
}