package io.github.abdu.domain.apk.optimize;

import io.github.abdu.util.io.TransferControl;

import java.io.File;

/** On-demand AAPT2 binary management entries of the binary engine. */
public interface ApkOptBinaryEnginePort {
    boolean isReady();

    boolean isDownloaded();

    File binary();

    long mainOffset();

    String approximateSizeMb();

    boolean is16KbPageDevice();

    String defaultDownloadUrl();

    void download(DownloadListener progress, TransferControl control) throws Exception;

    /** Domain mirror of the engine download progress callback. */
    interface DownloadListener {
        void onProgress(long done, long total);
    }
}
