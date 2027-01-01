package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Receives progress and per-item events during a batch APK optimize run. */
public interface ApkOptBatchCallback {
    /** Overall determinate progress; callers pass (done, 100) style percentages. */
    void onProgress(long done, long total);

    default void onItemStart(int index, int totalItems, String apkName) {
    }

    default void onItemCount(int completedItems, int totalItems) {
    }

    default void onCurrentFile(String name) {
    }

    default void onLog(String message) {
    }
}
