package io.github.abdurazaaqmohammed.data.reader.settings;

import android.content.SharedPreferences;
import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.domain.reader.settings.KeyValuePrefs;

/** Backed by the exact same default SharedPreferences so all legacy keys remain compatible. */
public final class KeyValuePrefsImpl implements KeyValuePrefs {
    private final SharedPreferences prefs;

    public KeyValuePrefsImpl(android.content.Context context) {
        this.prefs = PreferenceManager.getDefaultSharedPreferences(context);
    }

    @Override
    public int getInt(String key, int defValue) {
        return prefs.getInt(key, defValue);
    }

    @Override
    public boolean getBoolean(String key, boolean defValue) {
        return prefs.getBoolean(key, defValue);
    }

    @Override
    public String getString(String key, String defValue) {
        return prefs.getString(key, defValue);
    }

    @Override
    public void putInt(String key, int value) {
        prefs.edit().putInt(key, value).apply();
    }

    @Override
    public void putBoolean(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    @Override
    public void putString(String key, String value) {
        prefs.edit().putString(key, value).apply();
    }

    @Override
    public void remove(String key) {
        prefs.edit().remove(key).apply();
    }
}
