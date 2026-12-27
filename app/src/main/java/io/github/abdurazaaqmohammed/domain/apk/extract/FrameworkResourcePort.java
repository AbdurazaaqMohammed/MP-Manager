package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.File;
import java.io.IOException;

/**
 * Port for Android framework APK pin metadata, selection index resolution,
 * and verified download/caching of framework resources. Pure values only.
 */
public interface FrameworkResourcePort {

    int minApiLevel();

    int maxApiLevel();

    int defaultFrameworkApi();

    boolean isSupportedApi(int apiLevel);

    int clampApiLevel(int apiLevel);

    /** Entry file name for a supported API level, e.g. android_31.apk. */
    String entryNameForApi(int apiLevel);

    String sha256ForApi(int apiLevel);

    String sha256ForEntry(String entryName);

    boolean isAllowlistedEntry(String entryName);

    String zipUrl();

    long zipSizeBytes();

    String zipSha256();

    /** Picks array index matching savedVersion, then API 35, then the newest entry. */
    int resolveFrameworkIndex(int[] versions, int savedVersion);

    /** Cheap presence hint (file exists and non-empty); does not hash or hit network. */
    boolean isFrameworkAvailable(int apiLevel);

    /** Directory where extracted framework APKs live. */
    File frameworksDirectory();

    /**
     * Returns the verified cached {@code android_<api>.apk} file without any
     * network I/O. Deletes a corrupt file and throws {@link FrameworkNotDownloadedException}
     * when not downloaded, or {@link IOException} when storage cannot be prepared.
     */
    File ensureFrameworkExtracted(int apiLevel) throws IOException;

    /**
     * Downloads the pinned archive and extracts every allowlisted framework,
     * verifying sizes and SHA-256 digests. Runs on a worker thread. Throws
     * {@link FrameworkUnavailableException} on network/integrity failure, or
     * {@link java.io.InterruptedIOException} on cancellation.
     */
    void downloadFrameworks(OperationProgress progress) throws IOException;
}
