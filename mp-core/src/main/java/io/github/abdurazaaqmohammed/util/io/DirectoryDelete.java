package io.github.abdurazaaqmohammed.util.io;

import java.io.File;

/** Deletes a directory tree and ignores the delete results. */
public final class DirectoryDelete {

    private DirectoryDelete() {
    }

    public static void deleteDirectory(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) deleteDirectory(f);
                else //noinspection ResultOfMethodCallIgnored
                    f.delete();
            }
        }
        //noinspection ResultOfMethodCallIgnored
        dir.delete();
    }
}