package io.github.abdu.domain.apk.optimize;

/** Reports per-entry repack progress together with the current archive entry name. */
public interface ApkOptEntryProgress {
    void onProgress(long done, long total, String name);
}
