package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.util.List;

/** Deep APK optimization (resource/dex/code passes) backed by the RE engine. */
public interface ApkOptDeepOptimizePort {
    /**
     * Deep-optimizes {@code inputApk} into an unused sibling {@code *_deep.apk} using the
     * caller's stored deep-opt preferences. {@code filesToDelete} of null disables junk removal.
     * Blocking; call off the UI thread.
     */
    ApkOptDeepOptResult optimize(File inputApk, List<String> filesToDelete,
                                 ApkOptLogCallback logger, ApkOptProgressCallback progress,
                                 ApkOptTaskControl control) throws Exception;
}
