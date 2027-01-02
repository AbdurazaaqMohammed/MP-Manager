package io.github.abdu.ui.files;

import io.github.abdu.domain.files.BackupOpenPolicy;
import io.github.abdu.domain.files.ZipEntryInfo;
import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

// MainFilesArrayAdapter compare-entry helpers for dex, axml and archive items. Bodies move verbatim from MainFilesArrayAdapter.
public final class MainFilesCompareOps {
    private MainFilesCompareOps() {}

    /**
     * Returns the selected files when the selection is exactly one APK or one or
     * more DEX files. Returns null for anything else (kept files, folders, mixed
     * types, archive entries) so the Compare DEX item only shows for valid input.
     */
    public static List<Object> collectDexCompareItems(MainFilesArrayAdapter host, Set<Integer> positions) {
        if (positions.isEmpty()) return null;
        List<Object> items = new ArrayList<>();
        boolean hasApk = false;
        for (int position : positions) {
            if (position < 0 || position >= host.values.length) return null;
            Object selected = host.values[position];
            String rawName;
            if (selected instanceof File selectedFile) {
                if (selectedFile.isDirectory()) return null;
                rawName = selectedFile.getName();
            } else if (selected instanceof ZipEntryInfo entryInfo) {
                if (entryInfo.isDirectory()) return null;
                rawName = entryInfo.getName();
            } else {
                return null;
            }
            String unwrapped = BackupOpenPolicy.originalName(rawName).toLowerCase(Locale.ROOT);
            if (selected instanceof File && unwrapped.endsWith(".apk")) {
                hasApk = true;
            } else if (!unwrapped.endsWith(".dex")) {
                return null;
            }
            items.add(selected);
        }
        if (hasApk && items.size() != 1) return null;
        return items;
    }

    /** True when both sides expose an Android binary XML document worth comparing. */
    public static boolean isAxmlComparable(MainFilesArrayAdapter host, String name, String ext) {
        String original = BackupOpenPolicy.originalName(name);
        if ("AndroidManifest.xml".equalsIgnoreCase(original)) return true;
        if ("axml".equals(ext)) return true;
        return isArchiveExtension(host, ext);
    }

    public static boolean isArchiveExtension(MainFilesArrayAdapter host, String ext) {
        return "apk".equals(ext) || "zip".equals(ext) || "jar".equals(ext);
    }

    public static String extensionOf(MainFilesArrayAdapter host, String name) {
        return FilenameUtils.getExtension(BackupOpenPolicy.originalName(name))
                .toLowerCase(Locale.ROOT);
    }

    /**
     * True for a nested archive entry: it must be extracted to a file before
     * the AXML comparator opens it, unlike a manifest entry inside a zip,
     * which the comparator can read in place.
     */
    public static boolean needsAxmlStaging(MainFilesArrayAdapter host, Object item) {
        if (!(item instanceof ZipEntryInfo z)) return false;
        return isArchiveExtension(host, extensionOf(host, z.getName()));
    }

    public static File resolveAxmlCompareFile(MainFilesArrayAdapter host, Object o) throws Exception {
        if (o instanceof File f) return f;
        if (o instanceof ZipEntryInfo z) {
            String ext = extensionOf(host, z.getName());
            // The temp suffix carries only a sanitized extension: entry paths
            // contain '/' separators that createTempFile would reject.
            String suffix = ext.matches("[a-z0-9]{1,8}") ? "." + ext : ".tmp";
            File tmp = File.createTempFile("cmp_axml_", suffix, host.context.getCacheDir());
            io.github.abdu.ui.common.ArchivePasswordPrompt.extractEntry(
                    host.context, z.getZipFile(), z.getFullPath(), tmp);
            return tmp;
        }
        return null;
    }

    public static boolean isComparableEntry(MainFilesArrayAdapter host, Object o) {
        if (o == null) return false;
        if (o instanceof File f) {
            try {
                String n = f.getName();
                if (n == null || n.equals("..")) return false;
                if (f.getAbsolutePath() == null) return false;
            } catch (Exception ignored) { return false; }
            return true;
        }
        if (o instanceof ZipEntryInfo z) {
            try {
                String n = z.getName();
                if (n == null || n.equals("..")) return false;
            } catch (Exception ignored) { return false; }
            return true;
        }
        return false;
    }

    public static File resolveCompareFile(MainFilesArrayAdapter host, Object o) throws Exception {
        if (o instanceof File f) return f;
        if (o instanceof ZipEntryInfo z) {
            // Same sanitization as resolveAxmlCompareFile: entry paths contain
            // '/' separators that createTempFile would reject.
            String ext = extensionOf(host, z.getName());
            String suffix = ext.matches("[a-z0-9]{1,8}") ? "." + ext : ".tmp";
            File tmp = File.createTempFile("cmp_entry_", suffix, host.context.getCacheDir());
            io.github.abdu.ui.common.ArchivePasswordPrompt.extractEntry(
                    host.context, z.getZipFile(), z.getFullPath(), tmp);
            return tmp;
        }
        return null;
    }

    public static boolean allRealFiles(MainFilesArrayAdapter host, List<Object> items) {
        for (Object o : items) {
            if (!(o instanceof File)) return false;
        }
        return true;
    }

    public static List<File> toFileList(MainFilesArrayAdapter host, List<Object> items) {
        List<File> out = new ArrayList<>(items.size());
        for (Object o : items) out.add((File) o);
        return out;
    }

    public static List<File> resolveCompareFileList(MainFilesArrayAdapter host, List<Object> items) throws Exception {
        List<File> out = new ArrayList<>(items.size());
        for (Object o : items) {
            File f = resolveCompareFile(host, o);
            if (f != null) out.add(f);
        }
        return out;
    }

    public static List<Object> singleDexItemList(MainFilesArrayAdapter host, Object o) {
        if (o == null) return null;
        try {
            String rawName;
            if (o instanceof File f) {
                if (f.isDirectory()) return null;
                rawName = f.getName();
            } else if (o instanceof ZipEntryInfo z) {
                if (z.isDirectory()) return null;
                rawName = z.getName();
            } else {
                return null;
            }
            String unwrapped = BackupOpenPolicy.originalName(rawName).toLowerCase(Locale.ROOT);
            if ((o instanceof File && unwrapped.endsWith(".apk")) || unwrapped.endsWith(".dex")) {
                List<Object> l = new ArrayList<>();
                l.add(o);
                return l;
            }
        } catch (Exception ignored) {}
        return null;
    }
}
