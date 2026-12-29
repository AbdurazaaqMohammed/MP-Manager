package io.github.abdurazaaqmohammed.data.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.domain.settings.theme.HapticsPrefsPort;

/** Default SharedPreferences adapter for haptic feedback preferences. */
public final class HapticsPrefsPortImpl implements HapticsPrefsPort {
    private static final String ENABLED_KEY = "haptics_enabled";

    private final SharedPreferences prefs;

    public HapticsPrefsPortImpl(Context context) {
        this.prefs = PreferenceManager.getDefaultSharedPreferences(context);
    }

    @Override
    public boolean hapticsEnabled() {
        return prefs.getBoolean(ENABLED_KEY, true);
    }

    @Override
    public boolean eventEnabled(String eventKey, boolean fallback) {
        return prefs.getBoolean(eventKey, fallback);
    }
}