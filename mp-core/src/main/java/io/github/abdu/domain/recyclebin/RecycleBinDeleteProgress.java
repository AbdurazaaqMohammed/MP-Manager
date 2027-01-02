package io.github.abdu.domain.recyclebin;

/** Progress callback for batch permanent deletion. */
public interface RecycleBinDeleteProgress {
    void onProgress(int filesDone, long bytesDone, String currentItem);
}
