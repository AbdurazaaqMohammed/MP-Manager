package io.github.abdurazaaqmohammed.domain.compare.core;

/** Progress callback for compare and export operations. */
public interface CompareProgress {
    void onProgress(int done, int total);

    default void onScaledProgress(int done, int total, int startPercent, int endPercent) {
    }

    default void onBytes(long doneBytes, long totalBytes) {
    }
}
