package io.github.abdurazaaqmohammed.domain.settings;

/**
 * Pure mapping rules for appearance preferences.
 * These rules came from SettingsController.setupAppearanceSettings.
 * The class uses no Android types. It has no imports.
 */
public class AppearancePrefRules {

    /** Default size seek bar progress. Source line 2222. */
    public static final int DEFAULT_SIZE_PROGRESS = 40;

    /** Default max lines seek bar progress. Source line 2223. */
    public static final int DEFAULT_LINES_PROGRESS = 1;

    /** Stored size value equals this offset plus the progress. Source line 2261. */
    public static final int SIZE_OFFSET = 60;

    /** Stored max lines value equals this offset plus the progress. Source line 2262. */
    public static final int LINES_OFFSET = 1;

    /** Folder animation values in index order. Source line 2395. */
    public static final String[] FOLDER_ANIM_VALUES = {
            "off", "slide", "slide_up", "fade", "slide_fade"
    };

    public static final AppearancePrefRules defaultInstance = new AppearancePrefRules();

    /**
     * Return the seek bar progress for a stored size value.
     * Source line 2255.
     */
    public int sizeProgressFromStoredValue(int storedValue) {
        return storedValue - SIZE_OFFSET;
    }

    /**
     * Return the stored size value for a seek bar progress.
     * Source line 2261.
     */
    public int storedValueFromSizeProgress(int progress) {
        return SIZE_OFFSET + progress;
    }

    /**
     * Return true when the size progress equals the default.
     * Source line 2256.
     */
    public boolean isDefaultSizeProgress(int progress) {
        return progress == DEFAULT_SIZE_PROGRESS;
    }

    /**
     * Return the seek bar progress for a stored max lines value.
     * Source line 2257.
     */
    public int linesProgressFromStoredValue(int storedValue) {
        return storedValue - LINES_OFFSET;
    }

    /**
     * Return the stored max lines value for a seek bar progress.
     * Source line 2262.
     */
    public int storedValueFromLinesProgress(int progress) {
        return LINES_OFFSET + progress;
    }

    /**
     * Return true when the max lines progress equals the default.
     * Source line 2258.
     */
    public boolean isDefaultLinesProgress(int progress) {
        return progress == DEFAULT_LINES_PROGRESS;
    }

    /**
     * Return the spinner index for a folder animation value.
     * Return 0 when the value is unknown.
     * Source lines 2403-2409.
     */
    public int folderAnimValueToIndex(String value) {
        for (int i = 0; i < FOLDER_ANIM_VALUES.length; i++) {
            if (FOLDER_ANIM_VALUES[i].equals(value)) {
                return i;
            }
        }
        return 0;
    }
}
