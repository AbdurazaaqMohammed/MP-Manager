package io.github.abdurazaaqmohammed.app;

/** Bound in App.onCreate to the composition-root ServiceLocator. */
public final class ServiceBridge {
    private static volatile AppServices services;
    private ServiceBridge() {}
    public static void bind(AppServices s) { services = s; }
    public static AppServices services() {
        AppServices s = services;
        if (s == null) throw new IllegalStateException("App.onCreate() not called");
        return s;
    }
}
