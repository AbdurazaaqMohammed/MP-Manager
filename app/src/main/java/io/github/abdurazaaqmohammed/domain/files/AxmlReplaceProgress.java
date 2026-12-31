package io.github.abdurazaaqmohammed.domain.files;

/**
 * Extracted from feature/files/AxmlBulkReplaceEngine.java:92-104 (card AXML-1).
 * onFile, onProgress, isCancelled and checkpoint are unchanged.
 */
public interface AxmlReplaceProgress {
    void onFile(String entryName, int scanned);

    default void onProgress(String entryName, int done, int total) {
    }

    default boolean isCancelled() {
        return false;
    }

    default void checkpoint() {
    }
}