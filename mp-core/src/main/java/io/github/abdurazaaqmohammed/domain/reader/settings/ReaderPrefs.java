package io.github.abdurazaaqmohammed.domain.reader.settings;

/**
 * Immutable snapshot of all reader display/behavior preferences.
 * Enum names and order match the legacy ReaderSettings enums so ordinal and
 * valueOf conversions are interchangeable.
 */
public final class ReaderPrefs {

    public enum ThemeMode { SYSTEM, DAY, NIGHT, SEPIA, CONSOLE }
    public enum FontFamily { SERIF, SANS, MONOSPACE, SYSTEM }
    public enum Alignment { START, JUSTIFY, CENTER }
    public enum PageMode { SCROLL, PAGED }
    public enum FitMode { WIDTH, PAGE }
    public enum Orientation { AUTO, PORTRAIT, LANDSCAPE }

    public final ThemeMode themeMode;
    public final FontFamily fontFamily;
    public final int fontSize;
    public final int lineSpacingX10;
    public final int marginDp;
    public final Alignment alignment;
    public final boolean boldText;
    public final int brightness;
    public final int contrast;
    public final PageMode pageMode;
    public final FitMode fitMode;
    public final Orientation orientation;
    public final boolean keepScreenOn;
    public final boolean tapZones;
    public final boolean volumeKeys;
    public final float ttsRate;
    public final float ttsPitch;
    public final boolean eyeProtection;
    public final int eyeIntensity;

    /** Snapshot with the default values used when no preference has been stored. */
    public ReaderPrefs() {
        this(ThemeMode.SYSTEM, FontFamily.SERIF, 18, 16, 18, Alignment.START,
                false, 100, 100, PageMode.SCROLL, FitMode.WIDTH, Orientation.AUTO,
                true, true, true, 1.0f, 1.0f, false, 30);
    }

    public ReaderPrefs(ThemeMode themeMode, FontFamily fontFamily, int fontSize,
                       int lineSpacingX10, int marginDp, Alignment alignment,
                       boolean boldText, int brightness, int contrast,
                       PageMode pageMode, FitMode fitMode, Orientation orientation,
                       boolean keepScreenOn, boolean tapZones, boolean volumeKeys,
                       float ttsRate, float ttsPitch, boolean eyeProtection,
                       int eyeIntensity) {
        this.themeMode = themeMode == null ? ThemeMode.SYSTEM : themeMode;
        this.fontFamily = fontFamily == null ? FontFamily.SERIF : fontFamily;
        this.fontSize = fontSize;
        this.lineSpacingX10 = lineSpacingX10;
        this.marginDp = marginDp;
        this.alignment = alignment == null ? Alignment.START : alignment;
        this.boldText = boldText;
        this.brightness = brightness;
        this.contrast = contrast;
        this.pageMode = pageMode == null ? PageMode.SCROLL : pageMode;
        this.fitMode = fitMode == null ? FitMode.WIDTH : fitMode;
        this.orientation = orientation == null ? Orientation.AUTO : orientation;
        this.keepScreenOn = keepScreenOn;
        this.tapZones = tapZones;
        this.volumeKeys = volumeKeys;
        this.ttsRate = ttsRate;
        this.ttsPitch = ttsPitch;
        this.eyeProtection = eyeProtection;
        this.eyeIntensity = eyeIntensity;
    }

    public static ReaderPrefs defaults() {
        return new ReaderPrefs();
    }

    public ReaderPrefs withThemeMode(ThemeMode value) {
        return copy(value, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withFontFamily(FontFamily value) {
        return copy(themeMode, value, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withFontSize(int value) {
        return copy(themeMode, fontFamily, value, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withLineSpacingX10(int value) {
        return copy(themeMode, fontFamily, fontSize, value, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withMarginDp(int value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, value, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withAlignment(Alignment value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, value,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withBoldText(boolean value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                value, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withBrightness(int value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, value, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withContrast(int value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, value, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withPageMode(PageMode value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, value, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withFitMode(FitMode value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, value, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withOrientation(Orientation value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, value,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withKeepScreenOn(boolean value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                value, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withTapZones(boolean value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, value, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withVolumeKeys(boolean value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, value, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withTtsRate(float value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, value, ttsPitch, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withTtsRateX10(int valueX10) {
        return withTtsRate(valueX10 / 10f);
    }

    public ReaderPrefs withTtsPitch(float value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, value, eyeProtection, eyeIntensity);
    }

    public ReaderPrefs withTtsPitchX10(int valueX10) {
        return withTtsPitch(valueX10 / 10f);
    }

    public ReaderPrefs withEyeProtection(boolean value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, value, eyeIntensity);
    }

    public ReaderPrefs withEyeIntensity(int value) {
        return copy(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp, alignment,
                boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, value);
    }

    private static ReaderPrefs copy(ThemeMode themeMode, FontFamily fontFamily, int fontSize,
                                    int lineSpacingX10, int marginDp, Alignment alignment,
                                    boolean boldText, int brightness, int contrast,
                                    PageMode pageMode, FitMode fitMode, Orientation orientation,
                                    boolean keepScreenOn, boolean tapZones, boolean volumeKeys,
                                    float ttsRate, float ttsPitch, boolean eyeProtection,
                                    int eyeIntensity) {
        return new ReaderPrefs(themeMode, fontFamily, fontSize, lineSpacingX10, marginDp,
                alignment, boldText, brightness, contrast, pageMode, fitMode, orientation,
                keepScreenOn, tapZones, volumeKeys, ttsRate, ttsPitch, eyeProtection, eyeIntensity);
    }
}
