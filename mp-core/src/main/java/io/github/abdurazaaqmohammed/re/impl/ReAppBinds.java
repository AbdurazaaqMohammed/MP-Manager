package io.github.abdurazaaqmohammed.re.impl;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import io.github.abdurazaaqmohammed.re.api.ReHost;

/**
 * Reflective lookup for the app-backed bind target. The re files must stay
 * free of app, ui, provider and data imports for the mp-core module, so the
 * composition-root methods behind {@code app.ReUiBinds} resolve by name at
 * run time. Callers cast results to module-visible types only.
 * Mirrors the {@code re.api.RbTextBindings} bind flow.
 */
public final class ReAppBinds {

    private static final String TARGET = "io.github.abdurazaaqmohammed.app.ReUiBinds";

    private ReAppBinds() {
    }

    /** Invokes one named static bind method and unwraps its cause. */
    public static Object invoke(String method, Object... args) {
        Class<?> target;
        try {
            target = Class.forName(TARGET);
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(
                    "ReUiBinds not bound: the app shell must provide " + TARGET, e);
        }
        try {
            for (Method m : target.getDeclaredMethods()) {
                if (m.getName().equals(method)) {
                    return m.invoke(null, args);
                }
            }
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw new IllegalStateException("ReUiBinds." + method + " failed", cause);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("ReUiBinds." + method + " is not accessible", e);
        }
        throw new IllegalStateException("ReUiBinds lacks " + method);
    }

    /** Shows the anchored feedback message on the host activity; quiet when absent. */
    public static void feedback(ReHost context, CharSequence message) {
        android.app.Activity activity =
                context == null ? null : (android.app.Activity) context.context();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        invoke("feedback", activity, message);
    }
}
