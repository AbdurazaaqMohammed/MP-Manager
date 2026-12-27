package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;

/**
 * Summary of a deep optimization pass and its output APK.
 */
public record ApkDeepOptimizeReport(
        File outputFile,
        int classesTotal,
        int classesRemoved,
        int methodsRemoved,
        int fieldsRemoved,
        int entriesRemoved,
        int filesRemoved,
        int passesUsed,
        boolean fixedPoint,
        boolean reflectionMode,
        boolean allResourcesKept,
        boolean dynamicNameKeep,
        boolean fellBackToRepack,
        String fallbackReason) {
}
