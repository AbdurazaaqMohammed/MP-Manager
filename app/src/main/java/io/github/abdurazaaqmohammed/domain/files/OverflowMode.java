package io.github.abdurazaaqmohammed.domain.files;

/**
 * Typed value of the bottom-bar overflow preference. Stored strings are
 * frozen; AppSettingsPrefsPort persists the raw string.
 */
public enum OverflowMode {
    TWO_ROWS("two_rows"),
    SHRINK("shrink"),
    SCROLL("scroll");

    private final String storedValue;

    OverflowMode(String storedValue) {
        this.storedValue = storedValue;
    }

    public String storedValue() {
        return storedValue;
    }

    /** Maps a stored preference string; null and unknown map to SCROLL. */
    public static OverflowMode fromStored(String s) {
        for (OverflowMode mode : values()) {
            if (mode.storedValue.equals(s)) return mode;
        }
        return SCROLL;
    }
}