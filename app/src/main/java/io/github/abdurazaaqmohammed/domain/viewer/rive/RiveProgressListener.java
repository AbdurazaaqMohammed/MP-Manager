package io.github.abdurazaaqmohammed.domain.viewer.rive;

/**
 * Receives runtime download byte progress on the calling worker thread.
 * Pure values only so callers never touch runtime loader classes.
 */
@FunctionalInterface
public interface RiveProgressListener {
    void onProgress(long done, long total);
}
