package io.github.abdu.domain.apk.optimize;

/** Reports staged decompile publish progress in files and bytes copied so far. */
public interface ApkOptStagingProgress {
    void onProgress(int filesDone, long bytesDone);
}
