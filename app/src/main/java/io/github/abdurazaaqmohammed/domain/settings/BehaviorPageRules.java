package io.github.abdurazaaqmohammed.domain.settings;

/**
 * Pure value-mapping rules for the settings behavior page.
 *
 * <p>Domain layer class. Only {@code java.*} imports are allowed.
 * No Android, UI, feature, data, or reflection references.
 *
 * <p>Extracted from {@code SettingsController.bindBehaviorPage} and
 * {@code SettingsController.wireBehaviorRows}. Each method takes and
 * returns only primitives, {@code String[]}, or the nested enums below.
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

    private BehaviorPageRules() {
        // utility class
    }

    /**
     * Maps a minimized-processes menu side to a select position.
     * Position 1 means LEFT; position 0 means RIGHT or null.
     */
    public int menuSideToIndex(MenuSide side) {
        return side == MenuSide.LEFT ? 1 : 0;
    }

    /**
     * Maps a select position back to a menu side value.
     * Position 1 returns LEFT; any other position returns RIGHT.
     */
    public MenuSide menuSideFromIndex(int position) {
        return position == 1 ? MenuSide.LEFT : MenuSide.RIGHT;
    }

    /**
     * Maps the individual-display flag to a select position.
     * Position 1 means INDIVIDUAL; position 0 means GROUPED.
     */
    public int displayModeToIndex(DisplayMode mode) {
        return mode == DisplayMode.INDIVIDUAL ? 1 : 0;
    }

    /**
     * Maps a select position back to the individual-display flag.
     * Position 1 means INDIVIDUAL; any other position means GROUPED.
     */
    public DisplayMode displayModeFromIndex(int position) {
        return position == 1 ? DisplayMode.INDIVIDUAL : DisplayMode.GROUPED;
    }

    /**
     * Maps an install info mode to a select position.
     * ALWAYS is 1, NEVER is 2, and every other value is 0.
     */
    public int installInfoModeToIndex(InstallInfoMode mode) {
        if (mode == InstallInfoMode.ALWAYS) return 1;
        if (mode == InstallInfoMode.NEVER) return 2;
        return 0;
    }

    /**
     * Maps a select position back to an install info mode value.
     * Position 1 is ALWAYS, position 2 is NEVER, any other is
     * WHEN_DIFFERS.
     */
    public InstallInfoMode installInfoModeFromIndex(int position) {
        if (position == 1) return InstallInfoMode.ALWAYS;
        if (position == 2) return InstallInfoMode.NEVER;
        return InstallInfoMode.WHEN_DIFFERS;
    }

    /** Stored menu side; prefs keep the "left"/"right" strings. */
    public enum MenuSide {
        RIGHT(MENU_SIDE_RIGHT), LEFT(MENU_SIDE_LEFT);

        private final String stored;

        MenuSide(String stored) {
            this.stored = stored;
        }

        public String storedValue() {
            return stored;
        }

        public static MenuSide fromStored(String value) {
            return MENU_SIDE_LEFT.equals(value) ? LEFT : RIGHT;
        }
    }

    /** Stored individual-display flag; prefs keep the boolean. */
    public enum DisplayMode {
        GROUPED(false), INDIVIDUAL(true);

        private final boolean flag;

        DisplayMode(boolean flag) {
            this.flag = flag;
        }

        public boolean asFlag() {
            return flag;
        }

        public static DisplayMode fromFlag(boolean individual) {
            return individual ? INDIVIDUAL : GROUPED;
        }
    }

    /** Stored install info mode; InstallerConfig keeps those strings. */
    public enum InstallInfoMode {
        WHEN_DIFFERS(INFO_MODE_WHEN_DIFFERS),
        ALWAYS(INFO_MODE_ALWAYS),
        NEVER(INFO_MODE_NEVER);

        private final String stored;

        InstallInfoMode(String stored) {
            this.stored = stored;
        }

        public String storedValue() {
            return stored;
        }

        public static InstallInfoMode fromStored(String value) {
            if (INFO_MODE_ALWAYS.equals(value)) return ALWAYS;
            if (INFO_MODE_NEVER.equals(value)) return NEVER;
            return WHEN_DIFFERS;
        }
    }




}
