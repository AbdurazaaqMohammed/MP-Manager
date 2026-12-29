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


}
