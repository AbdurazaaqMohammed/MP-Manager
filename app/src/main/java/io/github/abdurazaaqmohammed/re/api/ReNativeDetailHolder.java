package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.impl.ReNativeDetailImpl;

/**
 * Static access point for the native RE function-detail port. The
 * application shell may bind its implementation at startup. Unbound callers
 * get the default implementation, so call sites work without wiring.
 */
public final class ReNativeDetailHolder {

    private static volatile ReNativeDetail instance;

    private ReNativeDetailHolder() {}

    /** Installs the implementation. Call this from the application shell. */
    public static void bind(ReNativeDetail detail) {
        instance = detail;
    }

    /** Returns the bound detail port. Creates the default lazily. */
    public static ReNativeDetail detail() {
        ReNativeDetail detail = instance;
        if (detail != null) return detail;
        synchronized (ReNativeDetailHolder.class) {
            if (instance == null) instance = new ReNativeDetailImpl();
            return instance;
        }
    }
}
