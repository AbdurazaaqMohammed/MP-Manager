package io.github.abdurazaaqmohammed.domain.settings;

/**
 * Pure value-mapping rules extracted from {@code SettingsController}.
 *
 * <p>Domain layer class. Only {@code java.*} imports are allowed.
 * No Android, UI, feature, data, or reflection references.
 *
 * <p>Methods handle numeric/boolean conversions used on the font and
 * folder settings rows.  Each method takes and returns only primitives,
 * {@code String}, or {@code String[]}.
 */
public final class FontFolderSettingsRules {

    /** Shared instance for callers that route through an interface-like handle. */
    public static final FontFolderSettingsRules defaultInstance = new FontFolderSettingsRules();

    private FontFolderSettingsRules() {
        // utility class
    }

    /**
     * Returns the zero-based index at which {@code selected} appears in
     * {@code values}, or {@code -1} when not found or the array is null.
     *
     * <p>Source: {@code SettingsController.setupFontSettings} L2511.
     *
     * @param values   the font-value array
     * @param selected the currently selected font path
     * @return the zero-based index, or {@code -1}
     */
    public int indexOfSelectedFontValue(String[] values, String selected) {
        if (values == null) {
            return -1;
        }
        for (int i = 0; i < values.length; i++) {
            if ((selected == null && values[i] == null) ||
                    (selected != null && selected.equals(values[i]))) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Maps the startup-mode pane flag to a select position.
     * Position 1 means last-opened; position 0 means home folder.
     *
     * <p>Source: {@code SettingsController.setupFolderSettings} L2982-2984.
     *
     * @param pane1 {@code true} for pane 1, {@code false} for pane 2
     * @return the select position
     */
    /**
     * Maps a select position back to a startup-mode value.
     * Position 1 returns {@code "last"}; any other position returns {@code "home"}.
     *
     * <p>Source: {@code SettingsController.setupFolderSettings} L2982-2984.
     *
     * @param position the select position
     * @return the mode value
     */
    public String startupModeFromIndex(int position) {
        return position == 1 ? "last" : "home";
    }

    /**
     * Clamps the file-list scale into the accepted range.
     * Values below 60 become 60; values above 140 become 140.
     *
     * <p>The SeekBar max is 80 and the base offset is 60 (L2254-2261),
     * so the real scale spans 60 to 140 inclusive.
     *
     * @param scale the raw scale value
     * @return the clamped scale in range [60, 140]
     */
    public int clampFileListScale(int scale) {
        if (scale < 60) return 60;
        if (scale > 140) return 140;
        return scale;
    }

    /**
     * Clamps the filename max-lines into the accepted range.
     * Values below 1 become 1; values above 8 become 8.
     *
     * <p>The SeekBar max is 7 and the base offset is 1 (L2256-2257),
     * so the real lines span 1 to 8 inclusive.
     *
     * @param lines the raw max-lines value
     * @return the clamped lines in range [1, 8]
     */
    public int clampFilenameMaxLines(int lines) {
        if (lines < 1) return 1;
        if (lines > 8) return 8;
        return lines;
    }
}
