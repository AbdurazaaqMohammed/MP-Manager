package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.impl.RepackOptimizeBridgeImpl;

/**
 * Static access point for the repack and ABI pruning bridge. The
 * application shell may bind its implementation at startup. Unbound callers
 * get the default implementation, so call sites work without wiring.
 */
public final class RepackOptimizeBridgeHolder {

    private static volatile RepackOptimizeBridge instance;

    private RepackOptimizeBridgeHolder() {}

    /** Installs the implementation. Call this from the application shell. */
    public static void bind(RepackOptimizeBridge bridge) {
        instance = bridge;
    }

    /** Returns the bound bridge. Creates the default implementation lazily. */
    public static RepackOptimizeBridge bridge() {
        RepackOptimizeBridge bridge = instance;
        if (bridge != null) return bridge;
        synchronized (RepackOptimizeBridgeHolder.class) {
            if (instance == null) instance = new RepackOptimizeBridgeImpl();
            return instance;
        }
    }
}
