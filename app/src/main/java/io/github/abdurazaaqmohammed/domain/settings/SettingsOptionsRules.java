package io.github.abdurazaaqmohammed.domain.settings;

import java.text.SimpleDateFormat;
import java.util.Locale;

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
     * Returns the value at the given index, or {@code fallback} when
     * the index is out of bounds or the array is null/empty.
     *
     * @param values   the source array
     * @param index    the zero-based index
     * @param fallback value to return on failure
     * @return the element at {@code index}, or {@code fallback}
     */
    public static  String valueAtIndex(String[] values, int index, String fallback) {
        if (values == null || values.length == 0 || index < 0 || index >= values.length) {
            return fallback;
        }
        return values[index];
    }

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
    public static  int indexOfValue(String[] values, String value, int fallbackIndex) {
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
    public static  String[] datePatterns() {
        return DEFAULT_PATTERNS.clone();
    }

    /**
     * Returns {@code true} when {@code pattern} is a non-null,
     * non-empty date pattern that {@link SimpleDateFormat} can
     * parse without throwing.
     *
     * @param pattern the pattern string to validate
     * @return {@code true} if the pattern is valid
     */
    public static  boolean isValidDatePattern(String pattern) {
        if (pattern == null || pattern.isEmpty()) {
            return false;
        }
        try {
            new SimpleDateFormat(pattern, Locale.US);
            return true;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }
}
