package io.github.abdurazaaqmohammed.domain.reader.settings;

/** Pure reader display rules (no SharedPreferences or Android dependencies). */
public interface ReaderDisplayRules {

    int clamp(int value, int min, int max);

    /** Resolved colors for the snapshot's theme mode under system night state. */
    PaletteColors palette(ReaderPrefs prefs, boolean systemNight);

    /** Resolved colors for a theme mode under system night state. */
    PaletteColors palette(ReaderPrefs.ThemeMode mode, boolean systemNight);

    /** CSS font-family declaration value for the given font family. */
    String cssFamily(ReaderPrefs.FontFamily family);

    /** Stylesheet injected into reflowable chapters for the snapshot and palette. */
    String readingStyle(ReaderPrefs prefs, PaletteColors palette);

    /** Formats an ARGB color as six uppercase RGB hex digits. */
    String hex(int argb);

    static ReaderDisplayRules defaultInstance() {
        return new ReaderDisplayRulesImpl();
    }
}
