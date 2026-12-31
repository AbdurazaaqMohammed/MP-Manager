package io.github.abdurazaaqmohammed.re.api;

/**
 * Static binding point for the host shell capability, mirroring
 * {@link ReGatewayHolder}. The UI shell installs its ReHost at startup so
 * re/ engine classes can reach host screens without importing ui.*.
 */
public final class ReHostHolder {
    private static volatile ReHost instance;

    private ReHostHolder() {}

    public static void bind(ReHost host) {
        instance = host;
    }

    public static void unbind() {
        instance = null;
    }

    /** The bound host, or null when no UI shell has started. */
    public static ReHost host() {
        return instance;
    }
}
