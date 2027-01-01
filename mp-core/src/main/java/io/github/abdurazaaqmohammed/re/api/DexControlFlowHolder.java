package io.github.abdurazaaqmohammed.re.api;

/**
 * Binding point for the Smali control-flow cleanup port. Unlike
 * {@link EditorNavigationHolder} no shell binding step is needed: the default
 * implementation is created lazily on first use.
 */
public final class DexControlFlowHolder {

    private DexControlFlowHolder() {}

    /** Returns the control-flow port, creating the default on first use. */
    public static DexControlFlowApi getDefault() {
        return LazyHolder.DEFAULT;
    }

    /** Classic holder idiom: lazy and thread-safe without locking. */
    private static final class LazyHolder {
        private static final DexControlFlowApi DEFAULT =
                new io.github.abdurazaaqmohammed.re.dex.DexControlFlowApiImpl();
    }
}
