package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;
import java.util.List;

/** Fast repack optimization and single/batch APK optimize orchestration. */
public interface ApkOptOptimizePort {
    /** Fast single-pass repack into an unused sibling {@code *_opt.apk}. Blocking. */
    File optimizeFast(File apk, boolean deleteFiles, ApkOptLogCallback logger,
                      ApkOptEntryProgress progress, ApkOptTaskControl control) throws Exception;

    /**
     * Runs the batch optimize pipeline over {@code targets}: fast repack or (when {@code deepOpt}
     * is true) deep optimization through {@code deepPort}, then optional signing per item.
     * Progress percentages reported to {@code callback} are overall 0..100 values. Returns a
     * summary DTO rather than showing UI feedback. Blocking; call off the UI thread.
     */
    ApkOptBatchResult optimizeBatch(List<File> targets, boolean deepOpt, boolean delFiles,
                                    boolean sign, ApkOptDeepOptimizePort deepPort,
                                    ApkOptSigner signer, ApkOptBatchCallback callback,
                                    ApkOptTaskControl control);
}
