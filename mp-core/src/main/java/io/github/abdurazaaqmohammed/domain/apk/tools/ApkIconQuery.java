package io.github.abdurazaaqmohammed.domain.apk.tools;

/** APK icon extraction as PNG bytes and archive filename predicates. */
public interface ApkIconQuery {

    boolean isApkLikeExt(String extWithDot);

    boolean isApkLikeFile(String name);

    boolean isApkArchiveName(String name);

    /** Returns PNG-encoded icon bytes for the APK or split container at path, or null. */
    byte[] apkIconPng(String path);
}
