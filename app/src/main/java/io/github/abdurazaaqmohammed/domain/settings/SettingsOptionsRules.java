package io.github.abdurazaaqmohammed.domain.settings;


/**
 * Pure-static helper rules for settings options.
 *
 * <p>Domain layer class. Only {@code java.*} imports are allowed.
 * No Android, UI, feature, data, or reflection references.
 */
public final class SettingsOptionsRules {
    /** Shared instance for callers that route through an interface-like handle. */
    public static final SettingsOptionsRules defaultInstance = new SettingsOptionsRules();


    private SettingsOptionsRules() {
        // utility class
    }

    /** Common date-format presets extracted from SettingsController. */
    public static final String[] DEFAULT_PATTERNS = {
            "yy-MM-dd HH:mm",
            "yyyy-MM-dd HH:mm",
            "dd/MM/yyyy HH:mm",
            "MM-dd-yyyy hh:mm a",
            "EEE, dd MMM yyyy HH:mm"
    };


    /**
     * Returns the first index at which {@code value} appears in the
     * array, or {@code fallbackIndex} when not found or the array is
     * null/empty.
     *
     * @param values        the source array
     * @param value         the value to search for
     * @param fallbackIndex index to return on failure
     * @return the found index, or {@code fallbackIndex}
     */
    public int indexOfValue(String[] values, String value, int fallbackIndex) {
        if (values == null || values.length == 0) {
            return fallbackIndex;
        }
        for (int i = 0; i < values.length; i++) {
            if (value != null && value.equals(values[i])) {
                return i;
            }
        }
        return fallbackIndex;
    }

    /**
     * Returns the list of default date-pattern constants.
     *
     * <p>These patterns cover the most common date-time shapes used
     * as presets in the Settings UI.  The array is immutable from
     * the caller's perspective; copy before modifying.
     *
     * @return a copy of {@link #DEFAULT_PATTERNS}
     */
    public String[] datePatterns() {
        return DEFAULT_PATTERNS.clone();
    }

    /**
     * Returns the first index at which {@code displayLabel} matches the
     * {@code displayLabel()} of an enum constant, or {@code fallbackIndex}
     * when not found or the array is null/empty.
     *
     * @param values        the source enum array
     * @param displayLabel  the display label to search for
     * @param fallbackIndex index to return on failure
     * @return the found index, or {@code fallbackIndex}
     */
    public <E extends Enum<E> & LabeledOption> int indexOfValue(E[] values, String displayLabel, int fallbackIndex) {
        if (values == null || values.length == 0) {
            return fallbackIndex;
        }
        for (int i = 0; i < values.length; i++) {
            if (displayLabel != null && displayLabel.equals(values[i].displayLabel())) {
                return i;
            }
        }
        return fallbackIndex;
    }

}
