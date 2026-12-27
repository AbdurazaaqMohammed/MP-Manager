package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.File;

/** One previously extracted APK/APKS file with its parsed version string. */
public final class ExtractedApkEntry {
    public final File file;
    public final String version;

    public ExtractedApkEntry(File file, String version) {
        this.file = file;
        this.version = version;
    }
}
