package io.github.abdurazaaqmohammed.re.api;

/**
 * Binding point between the host and DEX editor navigation. The application
 * shell installs the implementation at startup; callers use {@link #gateway()}.
 */
public final class EditorNavigationHolder {

    private static volatile EditorNavigation instance;

    private EditorNavigationHolder() {}

    public static void bind(EditorNavigation navigation) {
        instance = navigation;
    }

    /** Returns the bound navigation port and fails fast when unbound. */
    public static EditorNavigation gateway() {
        EditorNavigation g = instance;
        if (g == null) {
            throw new IllegalStateException(
                    "EditorNavigation not bound: the application shell must call EditorNavigationHolder.bind(...) in onCreate");
        }
        return g;
    }
}
