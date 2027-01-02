package io.github.abdurazaaqmohammed.feature.reader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import io.github.abdu.feature.reader.ReaderSettings;

/** Minimal map-backed SharedPreferences for pure JVM tests. */
final class FakePrefs implements SharedPreferences {
    final Map<String, Object> map = new HashMap<>();

    @Override public Map<String, ?> getAll() { return map; }
    @Override public String getString(String key, String defValue) {
        Object v = map.get(key);
        return v instanceof String ? (String) v : defValue;
    }
    @Override public Set<String> getStringSet(String key, Set<String> defValues) {
        Object v = map.get(key);
        return v instanceof Set ? (Set<String>) v : defValues;
    }
    @Override public int getInt(String key, int defValue) {
        Object v = map.get(key);
        return v instanceof Integer ? (Integer) v : defValue;
    }
    @Override public long getLong(String key, long defValue) {
        Object v = map.get(key);
        return v instanceof Long ? (Long) v : defValue;
    }
    @Override public float getFloat(String key, float defValue) {
        Object v = map.get(key);
        return v instanceof Float ? (Float) v : defValue;
    }
    @Override public boolean getBoolean(String key, boolean defValue) {
        Object v = map.get(key);
        return v instanceof Boolean ? (Boolean) v : defValue;
    }
    @Override public boolean contains(String key) { return map.containsKey(key); }
    @Override public Editor edit() { return new Editor(); }
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }

    final class Editor implements SharedPreferences.Editor {
        @Override public SharedPreferences.Editor putString(String key, String value) { map.put(key, value); return this; }
        @Override public SharedPreferences.Editor putStringSet(String key, Set<String> values) { map.put(key, values); return this; }
        @Override public SharedPreferences.Editor putInt(String key, int value) { map.put(key, value); return this; }
        @Override public SharedPreferences.Editor putLong(String key, long value) { map.put(key, value); return this; }
        @Override public SharedPreferences.Editor putFloat(String key, float value) { map.put(key, value); return this; }
        @Override public SharedPreferences.Editor putBoolean(String key, boolean value) { map.put(key, value); return this; }
        @Override public SharedPreferences.Editor remove(String key) { map.remove(key); return this; }
        @Override public SharedPreferences.Editor clear() { map.clear(); return this; }
        @Override public boolean commit() { return true; }
        @Override public void apply() { }
    }
}

public class ReaderSettingsTest {

    @Test
    public void defaultsAndClamping() {
        FakePrefs prefs = new FakePrefs();
        ReaderSettings settings = new ReaderSettings(prefs);
        assertEquals(18, settings.fontSize());
        settings.setFontSize(999);
        assertEquals(ReaderSettings.FONT_SIZE_MAX, settings.fontSize());
        settings.setFontSize(1);
        assertEquals(ReaderSettings.FONT_SIZE_MIN, settings.fontSize());
        settings.setBrightness(3);
        assertEquals(ReaderSettings.BRIGHTNESS_MIN, settings.brightness());
        settings.setContrast(500);
        assertEquals(ReaderSettings.CONTRAST_MAX, settings.contrast());
        settings.setLineSpacingX10(99);
        assertEquals(ReaderSettings.LINE_SPACING_MAX_X10, settings.lineSpacingX10());
    }

    @Test
    public void legacyPdfKeysAreFallbackOnly() {
        FakePrefs prefs = new FakePrefs();
        prefs.edit()
                .putInt("pdf_reader_brightness", 42)
                .putInt("pdf_reader_contrast", 130)
                .putBoolean("pdf_reader_fit_page", true)
                .putBoolean("pdf_night_mode_enabled", true)
                .putBoolean("pdf_eye_protection_enabled", true)
                .putInt("pdf_eye_comfort_intensity", 55)
                .apply();
        ReaderSettings settings = new ReaderSettings(prefs);
        assertEquals(42, settings.brightness());
        assertEquals(130, settings.contrast());
        assertEquals(ReaderSettings.FitMode.PAGE, settings.fitMode());
        assertEquals(ReaderSettings.ThemeMode.NIGHT, settings.themeMode());
        assertTrue(settings.eyeProtection());
        assertEquals(55, settings.eyeIntensity());
        // New keys win once set.
        settings.setBrightness(77);
        assertEquals(77, settings.brightness());
        // Reset removes new keys but never deletes legacy keys.
        settings.resetAll();
        assertEquals(42, settings.brightness());
        assertTrue(prefs.contains("pdf_reader_brightness"));
    }

    @Test
    public void palettesAreDistinct() {
        ReaderSettings settings = new ReaderSettings(new FakePrefs());
        settings.setThemeMode(ReaderSettings.ThemeMode.DAY);
        int day = settings.palette(true).background;
        settings.setThemeMode(ReaderSettings.ThemeMode.NIGHT);
        int night = settings.palette(false).background;
        settings.setThemeMode(ReaderSettings.ThemeMode.SEPIA);
        int sepia = settings.palette(false).background;
        settings.setThemeMode(ReaderSettings.ThemeMode.CONSOLE);
        int console = settings.palette(false).background;
        assertTrue(day != night && night != sepia && sepia != console && day != sepia);
        settings.setThemeMode(ReaderSettings.ThemeMode.SYSTEM);
        assertEquals(0xFF121212, settings.palette(true).background);
        assertEquals(0xFFFAF7F2, settings.palette(false).background);
    }

    @Test
    public void readingStyleReflectsSettings() {
        FakePrefs prefs = new FakePrefs();
        ReaderSettings settings = new ReaderSettings(prefs);
        settings.setThemeMode(ReaderSettings.ThemeMode.DAY);
        settings.setFontSize(24);
        settings.setMarginDp(30);
        settings.setBoldText(true);
        String css = settings.readingStyle(false);
        assertTrue(css.contains("font-size:24px"));
        assertTrue(css.contains("padding:30px 32px 64px"));
        assertTrue(css.contains("font-weight:600"));
        assertTrue(css.contains("#FAF7F2"));
        assertTrue(css.contains("Georgia"));
    }

    @Test
    public void enumRoundTripAndBadValues() {
        FakePrefs prefs = new FakePrefs();
        ReaderSettings settings = new ReaderSettings(prefs);
        settings.setFontFamily(ReaderSettings.FontFamily.MONOSPACE);
        settings.setAlignment(ReaderSettings.Alignment.JUSTIFY);
        settings.setPageMode(ReaderSettings.PageMode.PAGED);
        settings.setOrientation(ReaderSettings.Orientation.LANDSCAPE);
        assertEquals(ReaderSettings.FontFamily.MONOSPACE, settings.fontFamily());
        assertEquals(ReaderSettings.Alignment.JUSTIFY, settings.alignment());
        assertEquals(ReaderSettings.PageMode.PAGED, settings.pageMode());
        assertEquals(ReaderSettings.Orientation.LANDSCAPE, settings.orientation());
        assertTrue(settings.readingStyle(false).contains("text-align:justify"));
        prefs.edit().putString("reader_font_family", "NOPE").apply();
        assertEquals(ReaderSettings.FontFamily.SERIF, settings.fontFamily());
    }
}
