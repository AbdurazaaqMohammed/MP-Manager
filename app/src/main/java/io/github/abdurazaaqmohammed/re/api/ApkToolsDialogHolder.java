package io.github.abdurazaaqmohammed.re.api;

import io.github.abdurazaaqmohammed.re.impl.ApkToolsDialogApiImpl;

/**
 * Static access point for the APK tool dialog launches. The application
 * shell may bind its implementation at startup. Unbound callers get the
 * default implementation, so call sites work without wiring.
 */
public final class ApkToolsDialogHolder {

    private static volatile ApkToolsDialogApi instance;

    private ApkToolsDialogHolder() {}

    /** Installs the implementation. Call this from the application shell. */
    public static void bind(ApkToolsDialogApi api) {
        instance = api;
    }

    /** Returns the bound api. Creates the default implementation lazily. */
    public static ApkToolsDialogApi dialogs() {
        ApkToolsDialogApi api = instance;
        if (api != null) return api;
        synchronized (ApkToolsDialogHolder.class) {
            if (instance == null) instance = new ApkToolsDialogApiImpl();
            return instance;
        }
    }
}
