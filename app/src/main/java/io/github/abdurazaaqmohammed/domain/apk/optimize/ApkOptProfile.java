package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Immutable AAPT2 filter profile value; filter lists are comma-separated strings. */
public final class ApkOptProfile {
    private final String name;
    private final String densities;
    private final String configurations;
    private final String abis;
    private final String minSdk;
    private final String targetSdk;
    private final boolean deviceDefault;

    public ApkOptProfile(String name, String densities, String configurations, String abis,
                         String minSdk, String targetSdk, boolean deviceDefault) {
        this.name = name == null ? "" : name;
        this.densities = nullToEmpty(densities);
        this.configurations = nullToEmpty(configurations);
        this.abis = nullToEmpty(abis);
        this.minSdk = nullToEmpty(minSdk);
        this.targetSdk = nullToEmpty(targetSdk);
        this.deviceDefault = deviceDefault;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    public String getName() {
        return name;
    }

    public String getDensities() {
        return densities;
    }

    public String getConfigurations() {
        return configurations;
    }

    public String getAbis() {
        return abis;
    }

    public String getMinSdk() {
        return minSdk;
    }

    public String getTargetSdk() {
        return targetSdk;
    }

    public boolean isDeviceDefault() {
        return deviceDefault;
    }

    public ApkOptProfile withName(String newName) {
        return new ApkOptProfile(newName, densities, configurations, abis, minSdk, targetSdk,
                deviceDefault);
    }

    /** True when every filter value matches; name and device-default flag are ignored. */
    public boolean sameValues(ApkOptProfile other) {
        return other != null
                && densities.equals(other.densities)
                && configurations.equals(other.configurations)
                && abis.equals(other.abis)
                && minSdk.equals(other.minSdk)
                && targetSdk.equals(other.targetSdk);
    }
}
