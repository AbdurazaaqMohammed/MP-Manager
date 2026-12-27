package io.github.abdurazaaqmohammed.domain.apk.tools;

/**
 * Central-directory facts derived in one pass over an archive.
 */
public record ApkArchiveFacts(
        int entryCount,
        boolean il2cpp,
        boolean nativeLibs,
        boolean flutter) {
}
