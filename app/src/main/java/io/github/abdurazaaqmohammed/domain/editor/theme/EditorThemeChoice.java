package io.github.abdurazaaqmohammed.domain.editor.theme;

/**
 * Resolves the editor color scheme key from the saved preference.
 * The gray scheme keeps the legacy key {@code drac} for compatibility.
 * The black scheme is the default when the app uses the pure black theme.
 */
public final class EditorThemeChoice {

    public static final String GRAY_KEY = "drac";
    public static final String BLACK_KEY = "blk";
    public static final String WHITE_KEY = "wht";

    private EditorThemeChoice() {
    }

    /**
     * Returns the stored key when it is not empty.
     * Otherwise returns the black key for the pure black app theme.
     * Otherwise returns the gray key.
     */
    public static String resolve(String storedKey, boolean pureBlackAppTheme) {
        if (storedKey != null && !storedKey.isEmpty()) return storedKey;
        return pureBlackAppTheme ? BLACK_KEY : GRAY_KEY;
    }
}
