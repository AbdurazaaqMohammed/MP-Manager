package io.github.abdurazaaqmohammed.domain.settings;

/**
 * Pure value-mapping rules for the settings behavior page.
 *
 * <p>Domain layer class. Only {@code java.*} imports are allowed.
 * No Android, UI, feature, data, or reflection references.
 *
 * <p>Extracted from {@code SettingsController.bindBehaviorPage} and
 * {@code SettingsController.wireBehaviorRows}. Each method takes and
 * returns only primitives, {@code String}, or {@code String[]}.
 */
public final class BehaviorPageRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final BehaviorPageRules defaultInstance = new BehaviorPageRules();

    /** Install info mode values, mirrored from InstallerConfig. */
    public static final String INFO_MODE_NEVER = "never";
    public static final String INFO_MODE_WHEN_DIFFERS = "when_differs";
    public static final String INFO_MODE_ALWAYS = "always";

    private static final String MENU_SIDE_LEFT = "left";
    private static final String MENU_SIDE_RIGHT = "right";
    private static final String KEY_SIDEBAR_SHOW_BOOKMARKS = "sidebar_show_bookmarks";

    private BehaviorPageRules() {
        // utility class
    }

    /**
     * Maps a minimized-processes menu side to a select position.
     * Position 1 means left; position 0 means right or unknown.
     */
    public int menuSideToIndex(String side) {
        return MENU_SIDE_LEFT.equals(side) ? 1 : 0;
    }

    /**
     * Maps a select position back to a menu side value.
     * Position 1 returns "left"; any other position returns "right".
     */
    public String menuSideFromIndex(int position) {
        return position == 1 ? MENU_SIDE_LEFT : MENU_SIDE_RIGHT;
    }

    /**
     * Maps the individual-display flag to a select position.
     * Position 1 means individual; position 0 means grouped.
     */
    public int displayModeToIndex(boolean individual) {
        return individual ? 1 : 0;
    }

    /**
     * Maps a select position back to the individual-display flag.
     * Position 1 means individual; any other position means grouped.
     */
    public boolean displayModeFromIndex(int position) {
        return position == 1;
    }

    /**
     * Maps an install info mode to a select position.
     * "always" is 1, "never" is 2, and every other value is 0.
     */
    public int installInfoModeToIndex(String mode) {
        if (INFO_MODE_ALWAYS.equals(mode)) return 1;
        if (INFO_MODE_NEVER.equals(mode)) return 2;
        return 0;
    }

    /**
     * Maps a select position back to an install info mode value.
     * Position 1 is "always", position 2 is "never", any other is
     * "when_differs".
     */
    public String installInfoModeFromIndex(int position) {
        if (position == 1) return INFO_MODE_ALWAYS;
        if (position == 2) return INFO_MODE_NEVER;
        return INFO_MODE_WHEN_DIFFERS;
    }

    /**
     * Returns the default checked state for a behavior toggle key.
     * Only the bookmark toggle defaults to visible; every other key
     * and a null key default to hidden.
     */
    public boolean toggleDefaultVisible(String key) {
        return KEY_SIDEBAR_SHOW_BOOKMARKS.equals(key);
    }

    /**
     * Sets or clears the collapse bit for one fold index.
     * A set bit means the section is collapsed. Index values outside
     * 0-30 leave the bits unchanged.
     */
    public int setCollapseBit(int bits, int index, boolean collapsed) {
        if (index < 0 || index > 30) return bits;
        int mask = 1 << index;
        return collapsed ? (bits | mask) : (bits & ~mask);
    }

    /**
     * Reports whether the collapse bit is set for one fold index.
     * Index values outside 0-30 report false.
     */
    public boolean isCollapsed(int bits, int index) {
        if (index < 0 || index > 30) return false;
        return (bits & (1 << index)) != 0;
    }

    /**
     * Clamps a search history limit into the accepted range.
     * Values below 1 become 1; values above 1000 become 1000.
     */
    public int clampSearchHistoryLimit(int limit) {
        if (limit < 1) return 1;
        if (limit > 1000) return 1000;
        return limit;
    }
}
