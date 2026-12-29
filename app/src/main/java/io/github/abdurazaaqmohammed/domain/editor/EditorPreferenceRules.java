package io.github.abdurazaaqmohammed.domain.editor;

/**
 * Pure computation rules for editor preference conversion.
 *
 * Every method takes basic types or Strings and returns basic types or Strings.
 * No Android, data, feature, or regex imports.
 */
public final class EditorPreferenceRules {

    public static final EditorPreferenceRules defaultInstance = new EditorPreferenceRules();

    // ── Line spacing ──────────────────────────────────────────────

    /**
     * Parse a line-spacing multiplier string into a float.
     * Returns the parsed value if within [0.1f, 3.0f]; otherwise the fallback.
     */
    public float parseLineSpacing(String rawValue, float fallback) {
        if (rawValue == null) return fallback;
        try {
            float value = Float.parseFloat(rawValue.trim());
            if (value < 0.1f || value > 3.0f) return fallback;
            return value;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    // ── Boolean conversion ────────────────────────────────────────

    /**
     * Parse a boolean value from a String. Returns the fallback on null,
     * empty, or unrecognized content.
     */
    public boolean parseBoolean(String rawValue, boolean fallback) {
        if (rawValue == null) return fallback;
        String trimmed = rawValue.trim();
        if (trimmed.isEmpty()) return fallback;
        switch (trimmed.toLowerCase()) {
            case "true":
            case "1":
            case "yes":
                return true;
            case "false":
            case "0":
            case "no":
                return false;
            default:
                return fallback;
        }
    }

    // ── Integer (tab-size) conversion ─────────────────────────────

    /**
     * Parse a tab-size integer string into an int.
     * Returns the fallback if raw is null, empty, or out of [1, 16].
     */
    public int parseTabSize(String rawValue, int fallback) {
        if (rawValue == null) return fallback;
        try {
            int value = Integer.parseInt(rawValue.trim());
            if (value < 1 || value > 16) return fallback;
            return value;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    // ── Derived computations ──────────────────────────────────────

    /**
     * Compute the delete-multi-spaces width from tab-size and the
     * use-spaces preference. Returns tabSize when useSpaces is true;
     * otherwise returns 1.
     */
    public int computeDeleteMultiSpaces(int tabSize, boolean useSpaces) {
        return useSpaces ? tabSize : 1;
    }

    /**
     * Clamp sticky-scroll max-lines to [1, Integer.MAX_VALUE].
     * Returns 3 when input is zero or negative.
     */
    public int clampStickyScrollMaxLines(int value) {
        if (value <= 0) return 3;
        return value;
    }

    /**
     * Compute the non-printable-painting flags from the two booleans.
     *
     * <p>When showBlank is false all flags are zero.
     * When showBlank is true:
     * <ul>
     *   <li>hideSingleSpace=true  -> LEADING + TRAILING + LINE_SEPARATOR</li>
     *   <li>hideSingleSpace=false -> LEADING + INNER + TRAILING + LINE_SEPARATOR</li>
     * </ul>
     */
    public int computeWhitespaceFlags(boolean showBlank, boolean hideSingleSpace) {
        if (!showBlank) return 0;
        if (hideSingleSpace) {
            return 0x01 | 0x02 | 0x10;   // LEADING | TRAILING | LINE_SEPARATOR
        }
        return 0x01 | 0x04 | 0x02 | 0x10; // LEADING | INNER | TRAILING | LINE_SEPARATOR
    }

    // ── Constants ─────────────────────────────────────────────────

    /** Default line-spacing multiplier. */
    public float defaultLineSpacing() {
        return 1.1f;
    }

    /** Default tab-size in columns. */
    public int defaultTabSize() {
        return 4;
    }

    /** Default sticky-scroll max visible lines. */
    public int defaultStickyScrollMaxLines() {
        return 3;
    }

    /** Default delete-multi-spaces value when useSpaces is false. */
    public int defaultDeleteMultiSpacesWhenNoSpaces() {
        return 1;
    }
}
