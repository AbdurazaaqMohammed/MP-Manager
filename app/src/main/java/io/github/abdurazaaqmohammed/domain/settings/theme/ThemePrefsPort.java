package io.github.abdurazaaqmohammed.domain.settings.theme;

/** Read access to theme accent preferences. Implementations live in data. */
public interface ThemePrefsPort {
    /** Saved accent mode string, or null when unset. */
    String accentMode();

    /** Custom accent color int with the caller's fallback when unset. */
    int customAccent(int fallback);

    /** Custom font file path, or the empty string when unset. */
    String fontPath();
}
