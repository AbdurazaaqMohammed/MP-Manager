package io.github.abdurazaaqmohammed.domain.reader.settings;

/**
 * Repository port for unified reader settings shared by every format.
 * Method shapes mirror ReaderSettings (getters/setters, palette and stylesheet)
 * so UI call sites only swap enum qualifiers and the field type.
 */
public interface ReaderSettingsRepository {

    int FONT_SIZE_MIN = 12;
    int FONT_SIZE_MAX = 34;
    int LINE_SPACING_MIN_X10 = 10;
    int LINE_SPACING_MAX_X10 = 22;
    int MARGIN_MIN = 0;
    int MARGIN_MAX = 48;
    int BRIGHTNESS_MIN = 10;
    int CONTRAST_MIN = 50;
    int CONTRAST_MAX = 160;

    /** Read all current settings into one immutable snapshot. */
    ReaderPrefs load();

    /** Alias of load(): read all current settings into one immutable snapshot. */
    ReaderPrefs snapshot();

    /** Persist all fields of the snapshot through the underlying settings setters. */
    void save(ReaderPrefs prefs);

    ReaderPrefs.ThemeMode themeMode();

    void setThemeMode(ReaderPrefs.ThemeMode mode);

    ReaderPrefs.FontFamily fontFamily();

    void setFontFamily(ReaderPrefs.FontFamily family);

    int fontSize();

    void setFontSize(int size);

    int lineSpacingX10();

    void setLineSpacingX10(int value);

    int marginDp();

    void setMarginDp(int dp);

    ReaderPrefs.Alignment alignment();

    void setAlignment(ReaderPrefs.Alignment alignment);

    boolean boldText();

    void setBoldText(boolean bold);

    int brightness();

    void setBrightness(int percent);

    int contrast();

    void setContrast(int percent);

    ReaderPrefs.PageMode pageMode();

    void setPageMode(ReaderPrefs.PageMode mode);

    ReaderPrefs.FitMode fitMode();

    void setFitMode(ReaderPrefs.FitMode mode);

    ReaderPrefs.Orientation orientation();

    void setOrientation(ReaderPrefs.Orientation orientation);

    boolean keepScreenOn();

    void setKeepScreenOn(boolean keep);

    boolean tapZones();

    void setTapZones(boolean enabled);

    boolean volumeKeys();

    void setVolumeKeys(boolean enabled);

    float ttsRate();

    void setTtsRateX10(int value);

    float ttsPitch();

    void setTtsPitchX10(int value);

    boolean eyeProtection();

    void setEyeProtection(boolean enabled);

    int eyeIntensity();

    void setEyeIntensity(int percent);

    void resetAll();

    PaletteColors palette(boolean systemNight);

    String cssFamily();

    String readingStyle(boolean systemNight);

    String readingStyle(PaletteColors p);
}
