package io.github.abdurazaaqmohammed.domain.reader.pack;

/**
 * Receives download progress for an optional reader engine pack.
 * Uses pure values so callers never touch downloader classes.
 */
@FunctionalInterface
public interface ProgressListener {
    void onProgress(long done, long total);
}
