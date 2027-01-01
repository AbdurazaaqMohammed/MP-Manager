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

    /** Installed-package snapshot fields (null/0/false/-1 when unavailable). */
    public final String packageName;
    public final String versionName;
    public final long versionCode;
    public final long firstInstall;
    public final long lastUpdate;
    public final boolean enabled;
    public final String[] splitSourceDirs;
    public final int targetSdk;
    public final int minSdk;
    public final String dataDir;
    public final int flags;

    public InstallPackageInfo(File file, Format format) {
        this.file = file;
        this.name = file != null ? file.getName() : "";
        this.path = file != null ? file.getAbsolutePath() : "";
        this.size = file != null ? file.length() : 0L;
        this.lastModified = file != null ? file.lastModified() : 0L;
        this.format = format;
        this.packageName = null;
        this.versionName = null;
        this.versionCode = 0L;
        this.firstInstall = 0L;
        this.lastUpdate = 0L;
        this.enabled = false;
        this.splitSourceDirs = null;
        this.targetSdk = 0;
        this.minSdk = -1;
        this.dataDir = null;
        this.flags = 0;
    }

    /** Snapshot constructor: pure data copied from an installed package. */
    public InstallPackageInfo(String packageName, String versionName, long versionCode,
                              long firstInstall, long lastUpdate, boolean enabled,
                              String[] splitSourceDirs, int targetSdk, int minSdk,
                              String dataDir, int flags, String name, Format format) {
        this.file = null;
        this.name = name;
        this.path = "";
        this.size = 0L;
        this.lastModified = 0L;
        this.format = format;
        this.packageName = packageName;
        this.versionName = versionName;
        this.versionCode = versionCode;
        this.firstInstall = firstInstall;
        this.lastUpdate = lastUpdate;
        this.enabled = enabled;
        this.splitSourceDirs = splitSourceDirs;
        this.targetSdk = targetSdk;
        this.minSdk = minSdk;
        this.dataDir = dataDir;
        this.flags = flags;
    }

    /** Convenience constructor carrying only the package name. */
    public InstallPackageInfo(String packageName) {
        this(packageName, null, 0L, 0L, 0L, false, null, 0, -1, null, 0, "", null);
    }

    /** Data label for the format (format names are plain data text). */
    public String formatLabel() {
        return format != null ? format.name() : "";
    }
}
