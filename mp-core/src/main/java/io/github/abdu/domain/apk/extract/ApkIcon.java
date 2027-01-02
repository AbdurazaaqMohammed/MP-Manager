package io.github.abdu.domain.apk.extract;

/**
 * Plain-data APK icon. Carries PNG-encoded pixels and the source version code.
 * No caller reads density, so this record does not carry it.
 */
public record ApkIcon(byte[] png, int versionCode) {
}