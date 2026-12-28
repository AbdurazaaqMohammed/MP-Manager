package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.domain.settings.theme.ThemePrefsPort;

/** Default SharedPreferences adapter for accent and font preferences. */
public final class ThemePrefsPortImpl implements ThemePrefsPort {
    private static final String ACCENT_KEY = "accent_color";
    private static final String ACCENT_CUSTOM_KEY = "accent_custom_color";
    private static final String FONT_PATH_KEY = "app_font";

    private final SharedPreferences prefs;

    public ThemePrefsPortImpl(Context context) {
        this.prefs = PreferenceManager.getDefaultSharedPreferences(context);
    }

    @Override
    public String accentMode() {
        return prefs.getString(ACCENT_KEY, null);
    }

    @Override
    public int customAccent(int fallback) {
        return prefs.getInt(ACCENT_CUSTOM_KEY, fallback);
    }

    @Override
    public String fontPath() {
        return prefs.getString(FONT_PATH_KEY, "");
    }
}
