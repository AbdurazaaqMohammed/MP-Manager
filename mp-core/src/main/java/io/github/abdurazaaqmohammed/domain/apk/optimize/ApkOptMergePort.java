package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.io.IOException;
import java.util.List;

/** Split APK (AntiSplit) merge rules, merge pipeline, and preferred compression settings. */
public interface ApkOptMergePort {
    String getPreferredCompressionLevel();

    List<String> getCompressionLevels();

    void setPreferredCompressionLevel(String levelName);

    /** Deflater level for a named compression level (unknown/null falls back to default compression). */
    int toDeflaterLevel(String levelName);

    int preferredDeflaterLevel();

    boolean isStoreOnlyCompression(String levelName);

    /** APK entry names inside a split container archive, in archive order. */
    List<String> listSplitEntries(File archive) throws IOException;

    /** Entry name of the base split inside the container, or null when there are no splits. */
    String findBaseSplit(File archive) throws IOException;

    boolean matchesDeviceSplit(String entryName);

    /** Selects base plus device-matching splits; ensures baseName is present at index 0. */
    List<String> selectDeviceSplits(List<String> entryNames, String baseName);

    /** Ensures {@code baseName} is included at index 0 of a user selection. */
    List<String> normalizeSplitSelection(List<String> selectedNames, String baseName);

    /** Saved AntiSplit preferences (autosign, deviceOnly, extractNativeLibs; splitNames is null). */
    ApkOptMergeOptions loadDefaultMergeOptions();

    void saveAntisplitPreferences(boolean deviceOnly, boolean extractNativeLibs, boolean autosign);

    /**
     * Merges split APKs from {@code archive} into a sibling {@code *_antisplit.apk} and signs it
     * when {@code signer != null}. Pass a non-null {@code protectionSummary} to log the protected
     * warning line after loading modules. Returns the merged (and optionally signed) APK file.
     * Blocking; call off the UI thread.
     */
    File mergeSplitApk(File archive, ApkOptMergeOptions options, String protectionSummary,
                       ApkOptSigner signer, ApkOptProgressCallback progress,
                       ApkOptLogCallback logger, ApkOptTaskControl control) throws Exception;
}
