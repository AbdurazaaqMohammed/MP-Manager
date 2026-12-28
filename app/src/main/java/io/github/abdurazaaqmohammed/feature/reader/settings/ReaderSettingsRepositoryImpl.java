package io.github.abdurazaaqmohammed.feature.reader.settings;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import io.github.abdurazaaqmohammed.domain.reader.settings.PaletteColors;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderPrefs;
import io.github.abdurazaaqmohammed.domain.reader.settings.ReaderSettingsRepository;
import io.github.abdurazaaqmohammed.feature.reader.ReaderSettings;

/**
 * SharedPreferences adapter for ReaderSettingsRepository wrapping ReaderSettings.
 * Uses androidx PreferenceManager default shared preferences, the exact file
 * read and written by the reader UI and legacy PDF fallback keys.
 */
public final class ReaderSettingsRepositoryImpl implements ReaderSettingsRepository {

    private final ReaderSettings settings;

    /** Composition root / Android entry point: default shared preferences of the app. */
    public ReaderSettingsRepositoryImpl(Context context) {
        this(PreferenceManager.getDefaultSharedPreferences(context.getApplicationContext()));
    }

    /** Explicit SharedPreferences entry point (uses the given preferences instance). */
    public ReaderSettingsRepositoryImpl(SharedPreferences prefs) {
        this.settings = new ReaderSettings(prefs);
    }

    @Override
    public ReaderPrefs load() {
        return snapshot();
    }

    @Override
    public ReaderPrefs snapshot() {
        return new ReaderPrefs(
                ReaderPrefs.ThemeMode.valueOf(settings.themeMode().name()),
                ReaderPrefs.FontFamily.valueOf(settings.fontFamily().name()),
                settings.fontSize(),
                settings.lineSpacingX10(),
                settings.marginDp(),
                ReaderPrefs.Alignment.valueOf(settings.alignment().name()),
                settings.boldText(),
                settings.brightness(),
                settings.contrast(),
                ReaderPrefs.PageMode.valueOf(settings.pageMode().name()),
                ReaderPrefs.FitMode.valueOf(settings.fitMode().name()),
                ReaderPrefs.Orientation.valueOf(settings.orientation().name()),
                settings.keepScreenOn(),
                settings.tapZones(),
                settings.volumeKeys(),
                settings.ttsRate(),
                settings.ttsPitch(),
                settings.eyeProtection(),
                settings.eyeIntensity());
    }

    @Override
    public void save(ReaderPrefs prefs) {
        if (prefs == null) return;
        settings.setThemeMode(ReaderSettings.ThemeMode.valueOf(prefs.themeMode.name()));
        settings.setFontFamily(ReaderSettings.FontFamily.valueOf(prefs.fontFamily.name()));
        settings.setFontSize(prefs.fontSize);
        settings.setLineSpacingX10(prefs.lineSpacingX10);
        settings.setMarginDp(prefs.marginDp);
        settings.setAlignment(ReaderSettings.Alignment.valueOf(prefs.alignment.name()));
        settings.setBoldText(prefs.boldText);
        settings.setBrightness(prefs.brightness);
        settings.setContrast(prefs.contrast);
        settings.setPageMode(ReaderSettings.PageMode.valueOf(prefs.pageMode.name()));
        settings.setFitMode(ReaderSettings.FitMode.valueOf(prefs.fitMode.name()));
        settings.setOrientation(ReaderSettings.Orientation.valueOf(prefs.orientation.name()));
        settings.setKeepScreenOn(prefs.keepScreenOn);
        settings.setTapZones(prefs.tapZones);
        settings.setVolumeKeys(prefs.volumeKeys);
        settings.setTtsRateX10(Math.round(prefs.ttsRate * 10f));
        settings.setTtsPitchX10(Math.round(prefs.ttsPitch * 10f));
        settings.setEyeProtection(prefs.eyeProtection);
        settings.setEyeIntensity(prefs.eyeIntensity);
    }

    @Override
    public ReaderPrefs.ThemeMode themeMode() {
        return ReaderPrefs.ThemeMode.valueOf(settings.themeMode().name());
    }

    @Override
    public void setThemeMode(ReaderPrefs.ThemeMode mode) {
        settings.setThemeMode(ReaderSettings.ThemeMode.valueOf(mode.name()));
    }

    @Override
    public ReaderPrefs.FontFamily fontFamily() {
        return ReaderPrefs.FontFamily.valueOf(settings.fontFamily().name());
    }

    @Override
    public void setFontFamily(ReaderPrefs.FontFamily family) {
        settings.setFontFamily(ReaderSettings.FontFamily.valueOf(family.name()));
    }

    @Override
    public int fontSize() {
        return settings.fontSize();
    }

    @Override
    public void setFontSize(int size) {
        settings.setFontSize(size);
    }

    @Override
    public int lineSpacingX10() {
        return settings.lineSpacingX10();
    }

    @Override
    public void setLineSpacingX10(int value) {
        settings.setLineSpacingX10(value);
    }

    @Override
    public int marginDp() {
        return settings.marginDp();
    }

    @Override
    public void setMarginDp(int dp) {
        settings.setMarginDp(dp);
    }

    @Override
    public ReaderPrefs.Alignment alignment() {
        return ReaderPrefs.Alignment.valueOf(settings.alignment().name());
    }

    @Override
    public void setAlignment(ReaderPrefs.Alignment alignment) {
        settings.setAlignment(ReaderSettings.Alignment.valueOf(alignment.name()));
    }

    @Override
    public boolean boldText() {
        return settings.boldText();
    }

    @Override
    public void setBoldText(boolean bold) {
        settings.setBoldText(bold);
    }

    @Override
    public int brightness() {
        return settings.brightness();
    }

    @Override
    public void setBrightness(int percent) {
        settings.setBrightness(percent);
    }

    @Override
    public int contrast() {
        return settings.contrast();
    }

    @Override
    public void setContrast(int percent) {
        settings.setContrast(percent);
    }

    @Override
    public ReaderPrefs.PageMode pageMode() {
        return ReaderPrefs.PageMode.valueOf(settings.pageMode().name());
    }

    @Override
    public void setPageMode(ReaderPrefs.PageMode mode) {
        settings.setPageMode(ReaderSettings.PageMode.valueOf(mode.name()));
    }

    @Override
    public ReaderPrefs.FitMode fitMode() {
        return ReaderPrefs.FitMode.valueOf(settings.fitMode().name());
    }

    @Override
    public void setFitMode(ReaderPrefs.FitMode mode) {
        settings.setFitMode(ReaderSettings.FitMode.valueOf(mode.name()));
    }

    @Override
    public ReaderPrefs.Orientation orientation() {
        return ReaderPrefs.Orientation.valueOf(settings.orientation().name());
    }

    @Override
    public void setOrientation(ReaderPrefs.Orientation orientation) {
        settings.setOrientation(ReaderSettings.Orientation.valueOf(orientation.name()));
    }

    @Override
    public boolean keepScreenOn() {
        return settings.keepScreenOn();
    }

    @Override
    public void setKeepScreenOn(boolean keep) {
        settings.setKeepScreenOn(keep);
    }

    @Override
    public boolean tapZones() {
        return settings.tapZones();
    }

    @Override
    public void setTapZones(boolean enabled) {
        settings.setTapZones(enabled);
    }

    @Override
    public boolean volumeKeys() {
        return settings.volumeKeys();
    }

    @Override
    public void setVolumeKeys(boolean enabled) {
        settings.setVolumeKeys(enabled);
    }

    @Override
    public float ttsRate() {
        return settings.ttsRate();
    }

    @Override
    public void setTtsRateX10(int value) {
        settings.setTtsRateX10(value);
    }

    @Override
    public float ttsPitch() {
        return settings.ttsPitch();
    }

    @Override
    public void setTtsPitchX10(int value) {
        settings.setTtsPitchX10(value);
    }

    @Override
    public boolean eyeProtection() {
        return settings.eyeProtection();
    }

    @Override
    public void setEyeProtection(boolean enabled) {
        settings.setEyeProtection(enabled);
    }

    @Override
    public int eyeIntensity() {
        return settings.eyeIntensity();
    }

    @Override
    public void setEyeIntensity(int percent) {
        settings.setEyeIntensity(percent);
    }

    @Override
    public void resetAll() {
        settings.resetAll();
    }

    @Override
    public PaletteColors palette(boolean systemNight) {
        return toDomainPalette(settings.palette(systemNight));
    }

    @Override
    public String cssFamily() {
        return settings.cssFamily();
    }

    @Override
    public String readingStyle(boolean systemNight) {
        return settings.readingStyle(systemNight);
    }

    @Override
    public String readingStyle(PaletteColors p) {
        ReaderSettings.Palette legacy = p == null ? null
                : new ReaderSettings.Palette(p.background, p.foreground, p.muted, p.link, p.selection);
        return settings.readingStyle(legacy);
    }

    private static PaletteColors toDomainPalette(ReaderSettings.Palette p) {
        return new PaletteColors(p.background, p.foreground, p.muted, p.link, p.selection);
    }
}
