package io.github.abdurazaaqmohammed.data.reader.store;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.feature.reader.settings.ReaderSettingsRepositoryImpl;
import io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderDisplayRules;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository;
import io.github.abdurazaaqmohammed.feature.reader.ReaderSettings;

public class ReaderSettingsRepositoryImplTest {

    /** Pure Java map-backed SharedPreferences (no Android runtime calls). */
    private static final class MapPrefs implements SharedPreferences {
        final Map<String, Object> map = new HashMap<>();

        @Override public Map<String, ?> getAll() { return map; }
        @Override public String getString(String key, String defValue) {
            Object v = map.get(key);
            return v instanceof String ? (String) v : defValue;
        }
        @Override public Set<String> getStringSet(String key, Set<String> defValues) {
            Object v = map.get(key);
            @SuppressWarnings("unchecked")
            Set<String> s = v instanceof Set ? (Set<String>) v : defValues;
            return s;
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
        @Override public Editor edit() { return new EditorImpl(); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }

        final class EditorImpl implements SharedPreferences.Editor {
            @Override public Editor putString(String key, String value) { map.put(key, value); return this; }
            @Override public Editor putStringSet(String key, Set<String> values) { map.put(key, values); return this; }
            @Override public Editor putInt(String key, int value) { map.put(key, value); return this; }
            @Override public Editor putLong(String key, long value) { map.put(key, value); return this; }
            @Override public Editor putFloat(String key, float value) { map.put(key, value); return this; }
            @Override public Editor putBoolean(String key, boolean value) { map.put(key, value); return this; }
            @Override public Editor remove(String key) { map.remove(key); return this; }
            @Override public Editor clear() { map.clear(); return this; }
            @Override public boolean commit() { return true; }
            @Override public void apply() { }
        }
    }

    @Test
    public void writesExactLegacyKeysAndReadsLegacyFallbacks() {
        MapPrefs prefs = new MapPrefs();
        prefs.edit()
                .putInt("pdf_reader_brightness", 42)
                .putBoolean("pdf_night_mode_enabled", true)
                .putBoolean("pdf_reader_fit_page", true)
                .apply();

        ReaderSettingsRepository repo = new ReaderSettingsRepositoryImpl(prefs);
        // Legacy fallbacks apply when new keys absent.
        assertEquals(42, repo.brightness());
        assertEquals(ReaderPrefs.ThemeMode.NIGHT, repo.themeMode());
        assertEquals(ReaderPrefs.FitMode.PAGE, repo.fitMode());

        repo.setThemeMode(ReaderPrefs.ThemeMode.SEPIA);
        repo.setFontFamily(ReaderPrefs.FontFamily.MONOSPACE);
        repo.setFontSize(99);
        repo.setLineSpacingX10(20);
        repo.setMarginDp(24);
        repo.setAlignment(ReaderPrefs.Alignment.JUSTIFY);
        repo.setBoldText(true);
        repo.setBrightness(80);
        repo.setContrast(130);
        repo.setPageMode(ReaderPrefs.PageMode.PAGED);
        repo.setFitMode(ReaderPrefs.FitMode.PAGE);
        repo.setOrientation(ReaderPrefs.Orientation.LANDSCAPE);
        repo.setKeepScreenOn(false);
        repo.setTapZones(false);
        repo.setVolumeKeys(false);
        repo.setTtsRateX10(14);
        repo.setTtsPitchX10(9);
        repo.setEyeProtection(true);
        repo.setEyeIntensity(55);

        // Verify exact SharedPreferences keys and raw clamped values.
        assertEquals("SEPIA", prefs.map.get("reader_theme_mode"));
        assertEquals("MONOSPACE", prefs.map.get("reader_font_family"));
        assertEquals(Integer.valueOf(34), prefs.map.get("reader_font_size"));
        assertEquals(Integer.valueOf(20), prefs.map.get("reader_line_spacing_x10"));
        assertEquals(Integer.valueOf(24), prefs.map.get("reader_margin_dp"));
        assertEquals("JUSTIFY", prefs.map.get("reader_alignment"));
        assertEquals(Boolean.TRUE, prefs.map.get("reader_bold_text"));
        assertEquals(Integer.valueOf(80), prefs.map.get("reader_brightness"));
        assertEquals(Integer.valueOf(130), prefs.map.get("reader_contrast"));
        assertEquals("PAGED", prefs.map.get("reader_page_mode"));
        assertEquals("PAGE", prefs.map.get("reader_fit_mode"));
        assertEquals("LANDSCAPE", prefs.map.get("reader_orientation"));
        assertEquals(Boolean.FALSE, prefs.map.get("reader_keep_screen_on"));
        assertEquals(Boolean.FALSE, prefs.map.get("reader_tap_zones"));
        assertEquals(Boolean.FALSE, prefs.map.get("reader_volume_keys"));
        assertEquals(Integer.valueOf(14), prefs.map.get("reader_tts_rate_x10"));
        assertEquals(Integer.valueOf(9), prefs.map.get("reader_tts_pitch_x10"));
        assertEquals(Boolean.TRUE, prefs.map.get("reader_eye_protection"));
        assertEquals(Integer.valueOf(55), prefs.map.get("reader_eye_intensity"));

        // Reopen wrapper over the same prefs -> all values persist.
        ReaderSettingsRepository reopened = new ReaderSettingsRepositoryImpl(prefs);
        ReaderPrefs snap = reopened.snapshot();
        assertEquals(ReaderPrefs.ThemeMode.SEPIA, snap.themeMode);
        assertEquals(34, snap.fontSize);
        assertEquals(ReaderPrefs.Alignment.JUSTIFY, snap.alignment);
        assertEquals(1.4f, snap.ttsRate, 0.0001f);
        assertEquals(0.9f, snap.ttsPitch, 0.0001f);
        assertEquals(55, snap.eyeIntensity);

        // Legacy Pdf keys untouched by resetAll; new keys removed like ReaderSettings.
        reopened.resetAll();
        assertFalse(prefs.map.containsKey("reader_theme_mode"));
        assertFalse(prefs.map.containsKey("reader_font_size"));
        assertTrue(prefs.contains("pdf_reader_brightness"));
        assertEquals(42, reopened.brightness());
        assertEquals(ReaderPrefs.ThemeMode.NIGHT, reopened.themeMode());
        assertEquals(ReaderPrefs.FitMode.PAGE, reopened.fitMode());
        assertEquals(18, reopened.fontSize());
        assertEquals(Boolean.TRUE, prefs.map.get("reader_keep_screen_on"));
    }

    @Test
    public void resetKeepsLegacyKeysAndSaveSnapshotRoundTrips() {
        MapPrefs prefs = new MapPrefs();
        prefs.edit().putInt("pdf_reader_brightness", 42)
                .putBoolean("pdf_reader_fit_page", true).apply();

        ReaderSettingsRepository repo = new ReaderSettingsRepositoryImpl(prefs);
        repo.setBrightness(77);
        repo.resetAll();
        assertEquals(42, repo.brightness());
        assertTrue(prefs.contains("pdf_reader_brightness"));
        assertFalse(prefs.map.containsKey("reader_brightness"));

        ReaderSettings legacy = new ReaderSettings(prefs);
        ReaderPrefs base = new ReaderPrefs()
                .withThemeMode(ReaderPrefs.ThemeMode.CONSOLE)
                .withFontFamily(ReaderPrefs.FontFamily.SANS)
                .withFontSize(22)
                .withLineSpacingX10(18)
                .withMarginDp(12)
                .withAlignment(ReaderPrefs.Alignment.CENTER)
                .withBoldText(true)
                .withBrightness(65)
                .withContrast(120)
                .withPageMode(ReaderPrefs.PageMode.PAGED)
                .withFitMode(ReaderPrefs.FitMode.PAGE)
                .withOrientation(ReaderPrefs.Orientation.PORTRAIT)
                .withKeepScreenOn(false)
                .withTapZones(false)
                .withVolumeKeys(false)
                .withTtsRateX10(16)
                .withTtsPitchX10(11)
                .withEyeProtection(true)
                .withEyeIntensity(40);
        repo.save(base);
        ReaderPrefs loaded = repo.load();
        assertEquals(base.themeMode, loaded.themeMode);
        assertEquals(base.fontFamily, loaded.fontFamily);
        assertEquals(base.fontSize, loaded.fontSize);
        assertEquals(base.lineSpacingX10, loaded.lineSpacingX10);
        assertEquals(base.marginDp, loaded.marginDp);
        assertEquals(base.alignment, loaded.alignment);
        assertEquals(base.boldText, loaded.boldText);
        assertEquals(base.brightness, loaded.brightness);
        assertEquals(base.contrast, loaded.contrast);
        assertEquals(base.pageMode, loaded.pageMode);
        assertEquals(base.fitMode, loaded.fitMode);
        assertEquals(base.orientation, loaded.orientation);
        assertEquals(base.keepScreenOn, loaded.keepScreenOn);
        assertEquals(base.tapZones, loaded.tapZones);
        assertEquals(base.volumeKeys, loaded.volumeKeys);
        assertEquals(base.ttsRate, loaded.ttsRate, 0.0001f);
        assertEquals(base.ttsPitch, loaded.ttsPitch, 0.0001f);
        assertEquals(base.eyeProtection, loaded.eyeProtection);
        assertEquals(base.eyeIntensity, loaded.eyeIntensity);

        // Cross-check getters and CSS/palette with raw ReaderSettings on same prefs.
        assertEquals(legacy.fontSize(), repo.fontSize());
        assertEquals(legacy.cssFamily(), repo.cssFamily());
        assertEquals(legacy.readingStyle(false), repo.readingStyle(false));
        for (boolean night : new boolean[]{false, true}) {
            assertEquals(legacy.readingStyle(night), repo.readingStyle(night));
            ReaderSettings.Palette lp = legacy.palette(night);
            PaletteColors rp = repo.palette(night);
            assertEquals(lp.background, rp.background);
            assertEquals(lp.foreground, rp.foreground);
            assertEquals(lp.muted, rp.muted);
            assertEquals(lp.link, rp.link);
            assertEquals(lp.selection, rp.selection);
            assertEquals(legacy.readingStyle(lp),
                    repo.readingStyle(new PaletteColors(rp.background, rp.foreground,
                            rp.muted, rp.link, rp.selection)));
        }

        // Pure domain ReaderDisplayRules produces identical palette and CSS.
        ReaderDisplayRules rules = ReaderDisplayRules.defaultInstance();
        PaletteColors dp = rules.palette(loaded, true);
        PaletteColors sp = repo.palette(true);
        assertEquals(sp.background, dp.background);
        assertEquals(legacy.readingStyle(legacy.palette(true)), rules.readingStyle(loaded, dp));
    }
}
