package io.github.abdurazaaqmohammed.domain.apk.extract;

/**
 * Pure value snapshot of installed package metadata used by the extractor
 * list and app details sheet. Fields are plain values only; date strings and
 * labels are formatted by the UI from timestamps and identifiers.
 */
public final class PackageDetails {

    public String filePath;
    public String name;
    public String packageName;
    public boolean enabled;
    public boolean isSplit;
    public String versionName;
    public long versionCode;
    public long firstInstall;
    public long lastUpdate;
    public int targetSdk;
    public int minSdk = -1;
    public long baseSize;
    public long totalSize;
    public int splitCount;
    public String apkDir;
    public String dataDir;
    public String extDataDir;
    public String installer;
    public String installInitiator;
    public String installOrigin;
    public String sigType;

    public PackageDetails() {
    }

    public PackageDetails(String filePath, String name, String packageName, boolean enabled,
                          boolean isSplit, String versionName, long versionCode) {
        this.filePath = filePath;
        this.name = name;
        this.packageName = packageName;
        this.enabled = enabled;
        this.isSplit = isSplit;
        this.versionName = versionName;
        this.versionCode = versionCode;
    }

    public long getVersionCode() {
        return versionCode;
    }
}
