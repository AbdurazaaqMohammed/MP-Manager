package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.impl.ReBinder;

/**
 * Binding point for the dex editor resource-id port. No shell binding step
 * is needed: the default implementation is created lazily on first use.
 */
public final class DexResourceResolveHolder {

    private DexResourceResolveHolder() {}

    /** Returns the port, creating the default on first use. */
    public static DexResourceResolveApi getDefault() {
        return LazyHolder.DEFAULT;
    }

    /** Classic holder idiom: lazy and thread-safe without locking. */
    private static final class LazyHolder {
        private static final DexResourceResolveApi DEFAULT =
                ReBinder.newDexResourceResolveApi();
    }
}
