package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.impl.ReToolActionsImpl;

/**
 * Static access point for the reverse-engineering tool actions. The
 * application shell may bind its implementation at startup. Unbound callers
 * get the default implementation, so call sites work without wiring.
 */
public final class ReToolActionsHolder {

    private static volatile ReToolActions instance;

    private ReToolActionsHolder() {}

    /** Installs the implementation. Call this from the application shell. */
    public static void bind(ReToolActions actions) {
        instance = actions;
    }

    /** Returns the bound actions. Creates the default implementation lazily. */
    public static ReToolActions actions() {
        ReToolActions actions = instance;
        if (actions != null) return actions;
        synchronized (ReToolActionsHolder.class) {
            if (instance == null) instance = new ReToolActionsImpl();
            return instance;
        }
    }
}
