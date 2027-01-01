package io.github.abdurazaaqmohammed.re.api;

/**
 * Binding point between the host and the reverse-engineering domain. The
 * application shell installs the domain's implementation at startup; host
 * call-sites read through {@link #gateway()}.
 *
 * <p>Unbound by default; {@link #gateway()} fails fast so a missing
 * composition-root binding is caught in the first smoke test instead of
 * silently degrading every RE entry point. (The host compiles against the
 * interface alone — the isolation property future split-APK or Gradle-module
 * extractions build on.)</p>
 */
public final class ReGatewayHolder {

    private static volatile ReGateway instance;

    private ReGatewayHolder() {}

    public static void bind(ReGateway gateway) {
        instance = gateway;
    }

    /** The bound gateway; fails fast when the composition root forgot to bind. */
    public static ReGateway gateway() {
        ReGateway g = instance;
        if (g == null) {
            throw new IllegalStateException(
                    "ReGateway not bound: the application shell must call ReGatewayHolder.bind(...) in onCreate");
        }
        return g;
    }
}
