package io.github.abdurazaaqmohammed.data.prefs;

import io.github.abdurazaaqmohammed.util.io.SafFs;


import android.content.Context;
import androidx.preference.PreferenceManager;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

/** Pane folder pins are independent of bookmark lists and survive app restarts. */
public final class FolderPins {
    private static final String KEY = "pane_folder_pins";
    private static final String REMOTE_FILE_CLASS = "io.github.abdurazaaqmohammed.feature.files.network.RemoteFile";
    private static final String FTP_FILE_WRAPPER_CLASS = "io.github.abdurazaaqmohammed.feature.ftp.FTPFileWrapper";
    private FolderPins() {}

    public static String key(File file) {
        // shortcut: class-name check avoids the data→feature.files/feature.ftp
        // imports; RemoteFile/FTPFileWrapper live above the data layer. Same
        // display-path contract: both expose displayPath() with no arguments.
        if (isInstanceOf(file, REMOTE_FILE_CLASS) || isInstanceOf(file, FTP_FILE_WRAPPER_CLASS)) {
            try {
                return (String) file.getClass().getMethod("displayPath").invoke(file);
            } catch (Exception ignored) {
            }
        }
        return SafFs.isSaf(file) ? file.getPath() : file.getAbsolutePath();
    }

    private static boolean isInstanceOf(Object o, String className) {
        Class<?> c;
        try {
            c = Class.forName(className, false, FolderPins.class.getClassLoader());
        } catch (Throwable t) {
            return false;
        }
        return c != null && c.isInstance(o);
    }

    public static Set<String> load(Context context) {
        return new HashSet<>(PreferenceManager.getDefaultSharedPreferences(context)
                .getStringSet(KEY, Collections.emptySet()));
    }

    public static boolean isPinned(Context context, File file) { return load(context).contains(key(file)); }

    public static void set(Context context, Iterable<? extends File> folders, boolean pinned) {
        Set<String> paths = load(context);
        for (File folder : folders) {
            if (folder == null || !folder.isDirectory() || "..".equals(folder.getName())) continue;
            if (pinned) paths.add(key(folder)); else paths.remove(key(folder));
        }
        PreferenceManager.getDefaultSharedPreferences(context).edit().putStringSet(KEY, paths).apply();
    }

    /** Stable partition: keep the chosen sort within each group, even in reverse sort. */
    public static void sort(File[] files, Set<String> pins) {
        if (pins.isEmpty()) return;
        // Snapshot pin membership once; the comparator must not re-stat folders
        // O(n log n) times when opening a very large directory.
        Set<File> pinned = new HashSet<>();
        for (File file : files) if (file != null && file.isDirectory() && pins.contains(key(file))) pinned.add(file);
        Arrays.sort(files, Comparator.comparingInt(file ->
                pinned.contains(file) ? 0 : 1));
    }
}
