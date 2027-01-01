package io.github.abdurazaaqmohammed.domain.settings;

/**
 * Pure numeric rules extracted from SettingsController.
 * Each method copies one formula from the original file.
 * The comments give the original line numbers.
 * This class has no imports. It uses only long, int, and boolean.
 */
public final class BackupIntervalRules {

    public static final BackupIntervalRules defaultInstance = new BackupIntervalRules();

    private BackupIntervalRules() {
    }

    /**
     * Return the freed byte count. The result cannot be below 0.
     * Original formula: Math.max(0L, before - after).
     * Source line: 4339.
     */
    public long clampFreedBytes(long before, long after) {
        return Math.max(0L, before - after);
    }

    /**
     * Return a value of at least 1. Zero and negative values become 1.
     * Original shape: Math.max(1, value).
     * Source lines: 1421, 2234, 2245.
     */
    public int positiveGuard(int value) {
        return Math.max(1, value);
    }

    /**
     * Return the value inside the low and high bounds.
     * Original shape: Math.max(lo, Math.min(value, hi)).
     * Source lines: 2287-2289. The UI calls at the source call sites are not part of this rule.
     */
    public int clampInRange(int value, int lo, int hi) {
        return Math.max(lo, Math.min(value, hi));
    }
}
