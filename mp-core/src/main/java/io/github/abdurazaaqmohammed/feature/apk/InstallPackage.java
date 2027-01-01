package io.github.abdurazaaqmohammed.feature.apk;

import java.io.File;

/** One scanned install-package file with its detected format and size. */
public final class InstallPackage {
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

    public InstallPackage(File file, Format format) {
        this.file = file;
        this.name = file.getName();
        this.path = file.getAbsolutePath();
        this.size = file.length();
        this.lastModified = file.lastModified();
        this.format = format;
    }

    /** Returns the format label shown in the list. Format names are data text. */
    public String formatLabel() {
        return format.name();
    }
}
