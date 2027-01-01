package io.github.abdurazaaqmohammed.util.misc;

import android.app.Application;

/** Composition-root holder for the application context. Bound in App.onCreate. */
public final class AppContextHolder {

    private static volatile Application app;

    private AppContextHolder() {
    }

    public static void bind(Application application) {
        app = application;
    }

    public static Application get() {
        Application a = app;
        if (a == null) throw new IllegalStateException("App.onCreate() not called");
        return a;
    }
}
