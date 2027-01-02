package io.github.abdu.domain.apk.tools;

/**
 * Central-directory facts derived in one pass over an archive.
 */
public record ApkArchiveFacts(
        int entryCount,
        boolean il2cpp,
        boolean nativeLibs,
        boolean flutter) {
}
