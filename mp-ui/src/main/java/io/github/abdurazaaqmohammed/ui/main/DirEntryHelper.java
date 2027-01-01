package io.github.abdurazaaqmohammed.ui.main;



import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;






import org.apache.commons.io.FilenameUtils;

import java.io.File;
import java.util.HashMap;
import java.util.Map;


/** Directory listing cache and unused-destination helpers. */
final class DirEntryHelper {

    private final FileOperationsHelper host;
    private final Map<String, String[]> dirListingCache = new HashMap<>();

    DirEntryHelper(FileOperationsHelper host) {
        this.host = host;
    }

    File getUnusedDest(File destDir, String name, boolean useElevated) {
        File first = FileUtils.getUnusedFile(destDir, name);
        if (!useElevated) return first;
        try {
            if (!dirHasEntry(destDir, name)) return first;
            String base = FilenameUtils.getBaseName(name);
            String ext = FilenameUtils.getExtension(name);
            String unique = FileUtils.getUnusedName(name, host.conflictStyle(), candidate -> {
                try {
                    return dirHasEntry(destDir, candidate);
                } catch (Exception ignored) {
                    return new java.io.File(destDir, candidate).exists();
                }
            });
            return new File(destDir, unique);
        } catch (Exception ignored) {
        }
        return first;
    }

    /**
     * Existence test inside one folder, backed by a single directory listing.
     * Asking the elevated backend per name costs one shell round trip each, which
     * dominated the runtime of every multi-selection copy.
     */
    boolean dirHasEntry(File dir, String name) {
        if (dir == null || name == null) return false;
        try {
            if (new File(dir, name).exists()) return true;
        } catch (Exception ignored) {
        }
        // Shell copies of Android/data paths need the same answer as elevated
        // ones: with the file-ops toggle off the shell still does the copy, so
        // an existing directory destination must be detected before cp runs.
        final boolean elevated = PrivilegeManager.Files.fileOpsOn(host.context)
                || PrivilegeManager.Files.shellCopyOn(host.context);
        if (!elevated) return false;
        // When the app can list the folder itself, a missing name really is
        // missing: no su/Shizuku round trip needed. Only folders the uid
        // cannot read (/data/data, Android/data on 11+) go to the backend.
        try {
            String[] own = dir.list();
            if (own != null) {
                for (String n : own) if (n.equals(name)) return true;
                return false;
            }
        } catch (Exception ignored) {
        }
        String key = dir.getAbsolutePath();
        String[] names = dirListingCache.get(key);
        if (names == null) {
            try {
                File[] listed = PrivilegeManager.Files.listWithStat(host.context, key);
                if (listed != null) {
                    names = new String[listed.length];
                    for (int i = 0; i < listed.length; i++) names[i] = listed[i].getName();
                    dirListingCache.put(key, names);
                    for (String n : names) if (n.equals(name)) return true;
                    return false;
                }
            } catch (Exception ignored) {
            }
            return PrivilegeManager.Files.exists(host.context, new File(dir, name).getAbsolutePath());
        }
        for (String n : names) if (n.equals(name)) return true;
        return false;
    }


    void clearDirListingCache() {
        dirListingCache.clear();
    }
}
