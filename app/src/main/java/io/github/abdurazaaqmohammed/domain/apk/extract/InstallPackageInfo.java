package io.github.abdurazaaqmohammed.domain.apk.extract;

import java.io.File;

/** Pure value describing one scanned install-package file and its format. */
public final class InstallPackageInfo {

    /** Install-package formats recognized by the scanner. */
    public enum Format {
        APK,
        SPLIT_APK,
        APKS,
        XAPK,
        APKM,
        AAB
    }

    public final File file;
    public final String name;
    public final String path;
    public final long size;
    public final long lastModified;
    public final Format format;

    public InstallPackageInfo(File file, Format format) {
        this.file = file;
        this.name = file != null ? file.getName() : "";
        this.path = file != null ? file.getAbsolutePath() : "";
        this.size = file != null ? file.length() : 0L;
        this.lastModified = file != null ? file.lastModified() : 0L;
        this.format = format;
    }

    /** Data label for the format (format names are plain data text). */
    public String formatLabel() {
        return format != null ? format.name() : "";
    }
}
