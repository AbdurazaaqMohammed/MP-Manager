package io.github.abdurazaaqmohammed.domain.apk.tools;

import java.io.File;

/**
 * Output files and counts produced by resource name obfuscation.
 */
public record ApkResObfuscateResult(
        int renamedEntries,
        int renamedPaths,
        File outputFile,
        File mappingFile) {
}
