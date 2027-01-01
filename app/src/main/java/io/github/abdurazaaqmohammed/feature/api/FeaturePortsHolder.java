package io.github.abdurazaaqmohammed.feature.api;

/**
 * Static binding point for {@link FeaturePorts}, mirroring the holder shape
 * of {@code re.api.ReHostHolder}. The composition root installs its adapter
 * at startup so feature classes can reach ports without importing app.*.
 */
public final class FeaturePortsHolder {

    private static volatile FeaturePorts instance;

    private FeaturePortsHolder() {
    }

    /** Called only from the composition root. Never from a consumer class. */
    public static void bind(FeaturePorts ports) {
        instance = ports;
    }

    public static void unbind() {
        instance = null;
    }

    /** The bound ports. Throws when the composition root has not started. */
    public static FeaturePorts get() {
        FeaturePorts ports = instance;
        if (ports == null) {
            throw new IllegalStateException("FeaturePorts not bound");
        }
        return ports;
    }
}
