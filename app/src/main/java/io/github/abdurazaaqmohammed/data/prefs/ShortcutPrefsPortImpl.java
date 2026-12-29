package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.domain.settings.theme.ShortcutPrefsPort;

/** Default SharedPreferences adapter for the shortcut badge preference. */
public final class ShortcutPrefsPortImpl implements ShortcutPrefsPort {
    private static final String APP_BADGE_KEY = "shortcut_app_badge";

    private final SharedPreferences prefs;

    public ShortcutPrefsPortImpl(Context context) {
        this.prefs = PreferenceManager.getDefaultSharedPreferences(context);
    }

    @Override
    public boolean appBadgeEnabled() {
        return prefs.getBoolean(APP_BADGE_KEY, true);
    }

    @Override
    public void setAppBadgeEnabled(boolean enabled) {
        prefs.edit().putBoolean(APP_BADGE_KEY, enabled).apply();
    }
}