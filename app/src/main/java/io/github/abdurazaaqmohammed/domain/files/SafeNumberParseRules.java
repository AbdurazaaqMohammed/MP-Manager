package io.github.abdurazaaqmohammed.domain.files;

/**
 * Domain rules for safe number parsing.
 * A bad string returns the fallback value.
 * No exception leaves these methods.
 */
public final class SafeNumberParseRules {

    public static final SafeNumberParseRules defaultInstance = new SafeNumberParseRules();

    private SafeNumberParseRules() {
    }

    public long parseLongSafe(String value, long fallback) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public int parseIntSafe(String s, int fallback) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
