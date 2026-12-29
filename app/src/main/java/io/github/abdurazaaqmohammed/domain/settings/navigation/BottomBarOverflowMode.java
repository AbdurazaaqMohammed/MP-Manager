package io.github.abdurazaaqmohammed.domain.settings.navigation;

/**
 * Pure-Java model and layout math for how bottom bars behave when more than
 * five buttons are configured (applies to both normal and selection bars).
 */
public enum BottomBarOverflowMode {
    /** Default: keep >=48dp touch width per button and scroll horizontally. */
    SCROLL("scroll"),
    /** Keep first 5 buttons on the bottom row and place buttons 6..10 on a row above. */
    TWO_ROWS("two_rows"),
    /** Fit all configured buttons evenly in a single non-scrolling row. */
    SHRINK("shrink");

    public static final String PREF_KEY = "bottom_bar_overflow_mode";
    public static final int DEFAULT_ROW_CAPACITY = 5;

    public final String rawValue;

    BottomBarOverflowMode(String rawValue) {
        this.rawValue = rawValue;
    }

    public static BottomBarOverflowMode fromRaw(String raw) {
        if (raw == null) return SCROLL;
        String trimmed = raw.trim();
        for (BottomBarOverflowMode mode : values()) {
            if (mode.rawValue.equals(trimmed)) return mode;
        }
        return SCROLL;
    }

    /** Returns true when a second upper row should be shown for {@code buttonCount}. */
    public boolean usesTwoRows(int buttonCount) {
        return this == TWO_ROWS && buttonCount > DEFAULT_ROW_CAPACITY;
    }

    /** Number of items placed in the main bottom row (first 5 when {@link #TWO_ROWS} overflows). */
    public int bottomRowCount(int buttonCount) {
        if (buttonCount <= 0) return 0;
        if (usesTwoRows(buttonCount)) {
            return DEFAULT_ROW_CAPACITY;
        }
        return buttonCount;
    }

    /** Computes button width in pixels for a row under the selected mode. */
    public int cellWidthPx(int availableWidthPx, int rowButtonCount, int minTouchPx, int shrinkMinPx) {
        int safeWidth = Math.max(0, availableWidthPx);
        int count = Math.max(1, rowButtonCount);
        if (this == SHRINK) {
            int divisor = Math.max(DEFAULT_ROW_CAPACITY, count);
            return Math.max(shrinkMinPx, safeWidth / divisor);
        }
        if (this == TWO_ROWS) {
            return Math.max(shrinkMinPx, safeWidth / DEFAULT_ROW_CAPACITY);
        }
        int divisor = Math.max(DEFAULT_ROW_CAPACITY, count);
        return Math.max(minTouchPx, safeWidth / divisor);
    }
}
