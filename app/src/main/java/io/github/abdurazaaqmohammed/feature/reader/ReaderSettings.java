package io.github.abdurazaaqmohammed.feature.reader;

import android.content.SharedPreferences;

import java.util.Locale;
import io.github.abdurazaaqmohammed.ui.reader.pdf.PdfViewerActivity;

/**
 * Unified reader settings shared by every format.
 *
 * <p>New keys use the {@code reader_} prefix. Legacy PDF viewer keys are read
 * as fallback defaults only; they are never deleted or rewritten here.</p>
 */
public final class ReaderSettings {

    public enum ThemeMode { SYSTEM, DAY, NIGHT, SEPIA, CONSOLE }
    public enum FontFamily { SERIF, SANS, MONOSPACE, SYSTEM }
    public enum Alignment { START, JUSTIFY, CENTER }
    public enum PageMode { SCROLL, PAGED }
    public enum FitMode { WIDTH, PAGE }
    public enum Orientation { AUTO, PORTRAIT, LANDSCAPE }

    private static final String K_THEME = "reader_theme_mode";
    private static final String K_FONT = "reader_font_family";
    private static final String K_FONT_SIZE = "reader_font_size";
    private static final String K_LINE_SPACING = "reader_line_spacing_x10";
    private static final String K_MARGIN = "reader_margin_dp";
    private static final String K_ALIGN = "reader_alignment";
    private static final String K_BOLD = "reader_bold_text";
    private static final String K_BRIGHTNESS = "reader_brightness";
    private static final String K_CONTRAST = "reader_contrast";
    private static final String K_PAGE_MODE = "reader_page_mode";
    private static final String K_FIT = "reader_fit_mode";
    private static final String K_ORIENTATION = "reader_orientation";
    private static final String K_KEEP_ON = "reader_keep_screen_on";
    private static final String K_TAP_ZONES = "reader_tap_zones";
    private static final String K_VOLUME_KEYS = "reader_volume_keys";
    private static final String K_TTS_RATE = "reader_tts_rate_x10";
    private static final String K_TTS_PITCH = "reader_tts_pitch_x10";
    private static final String K_EYE = "reader_eye_protection";
    private static final String K_EYE_INTENSITY = "reader_eye_intensity";

    // Legacy PdfViewerActivity keys (fallback reads only).
    private static final String LEGACY_BRIGHTNESS = "pdf_reader_brightness";
    private static final String LEGACY_CONTRAST = "pdf_reader_contrast";
    private static final String LEGACY_FIT_PAGE = "pdf_reader_fit_page";
    private static final String LEGACY_NIGHT = "pdf_night_mode_enabled";
    private static final String LEGACY_EYE = "pdf_eye_protection_enabled";
    private static final String LEGACY_EYE_INTENSITY = "pdf_eye_comfort_intensity";

    public static final int FONT_SIZE_MIN = 12;
    public static final int FONT_SIZE_MAX = 34;
    public static final int LINE_SPACING_MIN_X10 = 10;
    public static final int LINE_SPACING_MAX_X10 = 22;
    public static final int MARGIN_MIN = 0;
    public static final int MARGIN_MAX = 48;
    public static final int BRIGHTNESS_MIN = 10;
    public static final int CONTRAST_MIN = 50;
    public static final int CONTRAST_MAX = 160;

    private final SharedPreferences prefs;

    public ReaderSettings(SharedPreferences prefs) {
        this.prefs = prefs;
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private <E extends Enum<E>> E enumValue(Class<E> type, String key, E fallback) {
        String raw = prefs.getString(key, null);
        if (raw == null) return fallback;
        try {
            return Enum.valueOf(type, raw);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    public ThemeMode themeMode() {
        ThemeMode mode = enumValue(ThemeMode.class, K_THEME, null);
        if (mode != null) return mode;
        return prefs.getBoolean(LEGACY_NIGHT, false) ? ThemeMode.NIGHT : ThemeMode.SYSTEM;
    }

    public void setThemeMode(ThemeMode mode) {
        prefs.edit().putString(K_THEME, mode.name()).apply();
    }

    public FontFamily fontFamily() {
        FontFamily value = enumValue(FontFamily.class, K_FONT, null);
        return value != null ? value : FontFamily.SERIF;
    }

    public void setFontFamily(FontFamily family) {
        prefs.edit().putString(K_FONT, family.name()).apply();
    }

    public int fontSize() {
        return clamp(prefs.getInt(K_FONT_SIZE, 18), FONT_SIZE_MIN, FONT_SIZE_MAX);
    }

    public void setFontSize(int size) {
        prefs.edit().putInt(K_FONT_SIZE, clamp(size, FONT_SIZE_MIN, FONT_SIZE_MAX)).apply();
    }

    public int lineSpacingX10() {
        return clamp(prefs.getInt(K_LINE_SPACING, 16), LINE_SPACING_MIN_X10, LINE_SPACING_MAX_X10);
    }

    public void setLineSpacingX10(int value) {
        prefs.edit().putInt(K_LINE_SPACING,
                clamp(value, LINE_SPACING_MIN_X10, LINE_SPACING_MAX_X10)).apply();
    }

    public int marginDp() {
        return clamp(prefs.getInt(K_MARGIN, 18), MARGIN_MIN, MARGIN_MAX);
    }

    public void setMarginDp(int dp) {
        prefs.edit().putInt(K_MARGIN, clamp(dp, MARGIN_MIN, MARGIN_MAX)).apply();
    }

    public Alignment alignment() {
        Alignment value = enumValue(Alignment.class, K_ALIGN, null);
        return value != null ? value : Alignment.START;
    }

    public void setAlignment(Alignment alignment) {
        prefs.edit().putString(K_ALIGN, alignment.name()).apply();
    }

    public boolean boldText() {
        return prefs.getBoolean(K_BOLD, false);
    }

    public void setBoldText(boolean bold) {
        prefs.edit().putBoolean(K_BOLD, bold).apply();
    }

    public int brightness() {
        int value = prefs.getInt(K_BRIGHTNESS, prefs.getInt(LEGACY_BRIGHTNESS, 100));
        return clamp(value, BRIGHTNESS_MIN, 100);
    }

    public void setBrightness(int percent) {
        prefs.edit().putInt(K_BRIGHTNESS, clamp(percent, BRIGHTNESS_MIN, 100)).apply();
    }

    public int contrast() {
        int value = prefs.getInt(K_CONTRAST, prefs.getInt(LEGACY_CONTRAST, 100));
        return clamp(value, CONTRAST_MIN, CONTRAST_MAX);
    }

    public void setContrast(int percent) {
        prefs.edit().putInt(K_CONTRAST, clamp(percent, CONTRAST_MIN, CONTRAST_MAX)).apply();
    }

    public PageMode pageMode() {
        PageMode value = enumValue(PageMode.class, K_PAGE_MODE, null);
        return value != null ? value : PageMode.SCROLL;
    }

    public void setPageMode(PageMode mode) {
        prefs.edit().putString(K_PAGE_MODE, mode.name()).apply();
    }

    public FitMode fitMode() {
        FitMode value = enumValue(FitMode.class, K_FIT, null);
        if (value != null) return value;
        return prefs.getBoolean(LEGACY_FIT_PAGE, false) ? FitMode.PAGE : FitMode.WIDTH;
    }

    public void setFitMode(FitMode mode) {
        prefs.edit().putString(K_FIT, mode.name()).apply();
    }

    public Orientation orientation() {
        Orientation value = enumValue(Orientation.class, K_ORIENTATION, null);
        return value != null ? value : Orientation.AUTO;
    }

    public void setOrientation(Orientation orientation) {
        prefs.edit().putString(K_ORIENTATION, orientation.name()).apply();
    }

    public boolean keepScreenOn() {
        return prefs.getBoolean(K_KEEP_ON, true);
    }

    public void setKeepScreenOn(boolean keep) {
        prefs.edit().putBoolean(K_KEEP_ON, keep).apply();
    }

    public boolean tapZones() {
        return prefs.getBoolean(K_TAP_ZONES, true);
    }

    public void setTapZones(boolean enabled) {
        prefs.edit().putBoolean(K_TAP_ZONES, enabled).apply();
    }

    public boolean volumeKeys() {
        return prefs.getBoolean(K_VOLUME_KEYS, true);
    }

    public void setVolumeKeys(boolean enabled) {
        prefs.edit().putBoolean(K_VOLUME_KEYS, enabled).apply();
    }

    public float ttsRate() {
        return clamp(prefs.getInt(K_TTS_RATE, 10), 5, 20) / 10f;
    }

    public void setTtsRateX10(int value) {
        prefs.edit().putInt(K_TTS_RATE, clamp(value, 5, 20)).apply();
    }

    public float ttsPitch() {
        return clamp(prefs.getInt(K_TTS_PITCH, 10), 5, 20) / 10f;
    }

    public void setTtsPitchX10(int value) {
        prefs.edit().putInt(K_TTS_PITCH, clamp(value, 5, 20)).apply();
    }

    public boolean eyeProtection() {
        return prefs.getBoolean(K_EYE, prefs.getBoolean(LEGACY_EYE, false));
    }

    public void setEyeProtection(boolean enabled) {
        prefs.edit().putBoolean(K_EYE, enabled).apply();
    }

    public int eyeIntensity() {
        int value = prefs.getInt(K_EYE_INTENSITY, prefs.getInt(LEGACY_EYE_INTENSITY, 30));
        return clamp(value, 0, 100);
    }

    public void setEyeIntensity(int percent) {
        prefs.edit().putInt(K_EYE_INTENSITY, clamp(percent, 0, 100)).apply();
    }

    public void resetAll() {
        prefs.edit()
                .remove(K_THEME).remove(K_FONT).remove(K_FONT_SIZE).remove(K_LINE_SPACING)
                .remove(K_MARGIN).remove(K_ALIGN).remove(K_BRIGHTNESS).remove(K_CONTRAST)
                .remove(K_PAGE_MODE).remove(K_FIT).remove(K_ORIENTATION).remove(K_TTS_RATE)
                .remove(K_TTS_PITCH).remove(K_EYE_INTENSITY)
                .putBoolean(K_BOLD, false).putBoolean(K_KEEP_ON, true)
                .putBoolean(K_TAP_ZONES, true).putBoolean(K_VOLUME_KEYS, true)
                .putBoolean(K_EYE, false)
                .apply();
    }

    /** Resolved colors for one theme mode under the current system night state. */
    public static final class Palette {
        public final int background;
        public final int foreground;
        public final int muted;
        public final int link;
        public final int selection;

        public Palette(int background, int foreground, int muted, int link, int selection) {
            this.background = background;
            this.foreground = foreground;
            this.muted = muted;
            this.link = link;
            this.selection = selection;
        }
    }

    public Palette palette(boolean systemNight) {
        ThemeMode mode = themeMode();
        boolean night = mode == ThemeMode.NIGHT || (mode == ThemeMode.SYSTEM && systemNight);
        switch (mode) {
            case SEPIA:
                return new Palette(0xFFF3E9D2, 0xFF433422, 0xFF8A7557, 0xFF8D5A2B, 0xFFE8CF9F);
            case CONSOLE:
                return new Palette(0xFF0B1710, 0xFFB9E7C4, 0xFF6FA37F, 0xFF7DE3A7, 0xFF1E4630);
            case DAY:
                return new Palette(0xFFFAF7F2, 0xFF1F1B16, 0xFF6F6459, 0xFF1565C0, 0xFFFFE0B2);
            case NIGHT:
                return new Palette(0xFF000000, 0xFFE6E1E5, 0xFF9E9A9F, 0xFF8AB4F8, 0xFF4A4458);
            default:
                return night
                        ? new Palette(0xFF121212, 0xFFE6E1E5, 0xFF9E9A9F, 0xFF8AB4F8, 0xFF4A4458)
                        : new Palette(0xFFFAF7F2, 0xFF1F1B16, 0xFF6F6459, 0xFF1565C0, 0xFFFFE0B2);
        }
    }

    public String cssFamily() {
        switch (fontFamily()) {
            case SANS: return "'Noto Sans',sans-serif";
            case MONOSPACE: return "'Noto Sans Mono',monospace";
            case SYSTEM: return "system-ui,sans-serif";
            default: return "Georgia,'Noto Serif',serif";
        }
    }

    /** Stylesheet injected into every reflowable chapter. Pure string logic (unit-testable). */
    public String readingStyle(boolean systemNight) {
        return readingStyle(palette(systemNight));
    }

    /** Stylesheet for a resolved palette (supports custom theme pack overrides). */
    public String readingStyle(Palette p) {
        String align = alignment() == Alignment.JUSTIFY ? "justify"
                : alignment() == Alignment.CENTER ? "center" : "start";
        int m = marginDp();
        return "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<style>"
                + "html,body{margin:0;padding:" + m + "px " + (m + 2) + "px 64px;background:#"
                + hex(p.background) + ";color:#" + hex(p.foreground) + ";font-family:" + cssFamily()
                + ";font-size:" + fontSize() + "px;line-height:" + (lineSpacingX10() / 10f)
                + ";overflow-wrap:break-word;text-align:" + align + ";"
                + (boldText() ? "font-weight:600;" : "")
                + "max-width:100%;overflow-x:hidden;}"
                + "img,svg,video{max-width:100%!important;height:auto!important;}"
                + "div,figure,table,p{max-width:100%!important;box-sizing:border-box;}"
                + "h1,h2,h3,h4{line-height:1.3;}"
                + "a{color:#" + hex(p.link) + ";}"
                + "blockquote{margin:1em 0;padding:0 1em;border-left:3px solid #" + hex(p.muted)
                + ";color:#" + hex(p.muted) + ";}"
                + "hr{border:0;border-top:1px solid #" + hex(p.muted) + ";opacity:.4;}"
                + "::selection{background:#" + hex(p.selection) + ";}"
                + "mark{background:#" + hex(p.selection) + ";color:inherit;}"
                + "</style>";
    }

    public static String hex(int argb) {
        return String.format(Locale.ROOT, "%06X", argb & 0xFFFFFF);
    }
}
