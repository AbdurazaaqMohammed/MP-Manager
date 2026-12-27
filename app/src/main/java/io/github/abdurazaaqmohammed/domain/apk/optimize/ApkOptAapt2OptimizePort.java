package io.github.abdurazaaqmohammed.domain.apk.optimize;

import java.io.File;

/** AAPT2 resource optimization with optional signing of the aligned output. */
public interface ApkOptAapt2OptimizePort {
    /** Validates filter lists and SDK fields; throws IllegalArgumentException with user-safe detail. */
    void validateOptions(String densities, String configurations, String abis,
                         String minSdk, String targetSdk);

    /**
     * Runs AAPT2 optimize into a sibling {@code *_aapt2.apk} (input is never overwritten), then
     * signs it when {@code sign} is true using {@code signer}. Deletes partial output on failure.
     * Blocking; call off the UI thread.
     */
    File optimize(File input, ApkOptAapt2Filter options, boolean sign, ApkOptSigner signer,
                  ApkOptProgressCallback progress, ApkOptTaskControl control) throws Exception;
}
