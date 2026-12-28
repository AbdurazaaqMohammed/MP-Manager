package io.github.abdurazaaqmohammed.domain.apk.optimize;

/** Raw AAPT2 optimize filter inputs (comma-separated filters and API level text fields). */
public final class ApkOptAapt2Filter {
    private final String densities;
    private final String configurations;
    private final String abis;
    private final String minSdk;
    private final String targetSdk;

    public ApkOptAapt2Filter(String densities, String configurations, String abis,
                             String minSdk, String targetSdk) {
        this.densities = densities == null ? "" : densities;
        this.configurations = configurations == null ? "" : configurations;
        this.abis = abis == null ? "" : abis;
        this.minSdk = minSdk == null ? "" : minSdk;
        this.targetSdk = targetSdk == null ? "" : targetSdk;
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
}
