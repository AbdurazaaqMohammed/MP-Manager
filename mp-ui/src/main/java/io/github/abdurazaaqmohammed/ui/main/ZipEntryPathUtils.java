package io.github.abdurazaaqmohammed.ui.main;



import io.github.abdurazaaqmohammed.util.archive.ArchiveBrowseUtil;





import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.ZipParameters;


import java.io.File;
import java.util.List;


/** Static zip entry path helpers shared by the archive write flows. */
final class ZipEntryPathUtils {

    private ZipEntryPathUtils() { }

    /** True when at least one stored entry lives under {@code dirPath + "/"}. */
    static boolean hasRawDescendant(List<ArchiveBrowseUtil.RawEntry> entries, String dirPath) {
        if (dirPath.isEmpty()) return false;
        for (ArchiveBrowseUtil.RawEntry re : entries) {
            if (re.isDirectory()) continue;
            if (normalizeEntryPath(re.path()).startsWith(dirPath + "/")) return true;
        }
        return false;
    }

    static String normalizeEntryPath(String entryPath) {
        if (entryPath == null) return "";
        String name = entryPath.replace('\\', '/');
        while (name.endsWith("/")) name = name.substring(0, name.length() - 1);
        return name;
    }

    /** Keeps genuinely empty folders copied out of an archive visible in the target. */
    static void addEmptyFolders(File tempDir, ZipFile zip, List<String> folderPaths) {
        if (folderPaths.isEmpty() || tempDir == null) return;
        int n = 0;
        for (String path : folderPaths) {
            String clean = normalizeEntryPath(path);
            if (clean.isEmpty()) continue;
            int cut = clean.lastIndexOf('/');
            String leaf = cut >= 0 ? clean.substring(cut + 1) : clean;
            if (leaf.isEmpty()) continue;
            try {
                // zip4j can only add a directory it can see on disk, so a scratch
                // one is created with the wanted leaf name under its wanted parent.
                File container = new File(tempDir, "empty_" + (n++));
                if (!container.mkdirs()) continue;
                File scratch = new File(container, leaf);
                if (!scratch.mkdirs()) continue;
                ZipParameters params = new ZipParameters();
                if (cut > 0) params.setRootFolderNameInZip(clean.substring(0, cut));
                zip.addFolder(scratch, params);
            } catch (Exception ignored) {
            }
        }
    }
}
