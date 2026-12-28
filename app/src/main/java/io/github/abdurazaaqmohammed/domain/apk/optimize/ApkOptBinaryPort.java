package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/** On-demand AAPT2 binary lifecycle: readiness, verification info and download. */
public interface ApkOptBinaryPort {
    boolean isReady();

    boolean isDownloaded();

    /** Verified AAPT2 binary file, or null when not installed. */
    File binary();

    long mainOffset();

    String approximateSizeMb();

    boolean is16KbPageDevice();

    String defaultDownloadUrl();

    /** Downloads, patches and checksum-verifies AAPT2 into private storage. Blocking; call off the UI thread. */
    void download(ApkOptProgressCallback progress, ApkOptTaskControl control) throws Exception;
}
