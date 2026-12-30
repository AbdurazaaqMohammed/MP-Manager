package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.impl.UtilToolBridgeImpl;

/**
 * Static access point for the utility tool bridge. The application shell may
 * bind its implementation at startup. Unbound callers get the default
 * implementation, so call sites work without wiring.
 */
public final class UtilToolBridgeHolder {

    private static volatile UtilToolBridge instance;

    private UtilToolBridgeHolder() {}

    /** Installs the implementation. Call this from the application shell. */
    public static void bind(UtilToolBridge bridge) {
        instance = bridge;
    }

    /** Returns the bound bridge. Creates the default implementation lazily. */
    public static UtilToolBridge bridge() {
        UtilToolBridge bridge = instance;
        if (bridge != null) return bridge;
        synchronized (UtilToolBridgeHolder.class) {
            if (instance == null) instance = new UtilToolBridgeImpl();
            return instance;
        }
    }
}
