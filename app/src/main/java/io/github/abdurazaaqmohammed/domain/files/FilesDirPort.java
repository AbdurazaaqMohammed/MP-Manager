package io.github.abdurazaaqmohammed.domain.files;

import java.io.File;

/** Read-only app-private directory roots that engines need. */
public interface FilesDirPort {

    /** App cache directory. Returns the same path as Context.getCacheDir(). */
    File cacheDir();

    /** No-backup files directory. Returns the same path as Context.getNoBackupFilesDir(). */
    File noBackupFilesDir();
}