package io.github.abdurazaaqmohammed.data.files;

import android.content.Context;

import java.io.File;

import io.github.abdurazaaqmohammed.domain.files.FilesDirPort;

/** Default Context-backed dir port. Keys and paths are unchanged. */
public final class FilesDirPortImpl implements FilesDirPort {

    private final Context context;

    public FilesDirPortImpl(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public File cacheDir() {
        return context.getCacheDir();
    }

    @Override
    public File noBackupFilesDir() {
        return context.getNoBackupFilesDir();
    }
}