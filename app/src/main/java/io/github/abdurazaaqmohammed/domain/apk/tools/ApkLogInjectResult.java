package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;

/**
 * Counts and output APK produced by log injection.
 */
public record ApkLogInjectResult(
        File apk,
        int dexFilesPatched,
        int classesPatched,
        int methodsPatched,
        int returnSites,
        int fieldSites,
        int methodsSkipped,
        String resolvedLogPath,
        String fallbackLogPath) {
}
