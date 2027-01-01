package io.github.abdurazaaqmohammed.domain.compare.dex;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

import io.github.abdurazaaqmohammed.util.io.FileUtils;

/** File operations for DEX and ARSC comparison exports. */
public final class DexExportFileOps {

    private static final int IO_BUFFER_SIZE = 131072;
    private static final long STALE_CACHE_MAX_AGE_MS = 3600_000L;

    private DexExportFileOps() {}

    /** Moves {@code cacheFile} to {@code targetFile}, falling back to stream+delete across filesystems. */
    public static void moveExportFile(File cacheFile, File targetFile) throws IOException {
        if (cacheFile == null || targetFile == null) {
            throw new IOException("Missing export path");
        }
        if (cacheFile.getAbsolutePath().equals(targetFile.getAbsolutePath())) return;
        File parent = targetFile.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        if (!targetFile.exists() && cacheFile.renameTo(targetFile)) return;

        File staging = new File(parent != null ? parent : cacheFile.getParentFile(),
                "." + targetFile.getName() + "." + System.nanoTime() + ".tmp");
        try (InputStream in = new BufferedInputStream(new FileInputStream(cacheFile), IO_BUFFER_SIZE);
             OutputStream out = new BufferedOutputStream(new FileOutputStream(staging), IO_BUFFER_SIZE)) {
            FileUtils.copyFile(in, out);
            out.flush();
        } catch (IOException e) {
            deleteQuietly(staging);
            throw e;
        }
        if (targetFile.exists() && !targetFile.delete()) {
            deleteQuietly(staging);
            throw new IOException("Cannot replace existing file: " + targetFile.getAbsolutePath());
        }
        if (!staging.renameTo(targetFile)) {
            deleteQuietly(staging);
            throw new IOException("Failed to finalize file: " + targetFile.getAbsolutePath());
        }
        deleteQuietly(cacheFile);
    }

    /** Deletes temporary export files older than one hour from {@code cacheDir}. */
    public static void cleanupStaleExportCache(File cacheDir) {
        if (cacheDir == null || !cacheDir.isDirectory()) return;
        File[] children = cacheDir.listFiles();
        if (children == null) return;
        long cutoff = System.currentTimeMillis() - STALE_CACHE_MAX_AGE_MS;
        for (File child : children) {
            if (child.isFile() && child.lastModified() < cutoff) {
                deleteQuietly(child);
            }
        }
    }

    /** Best-effort file deletion ignoring missing files. */
    public static void deleteQuietly(File f) {
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }
}
