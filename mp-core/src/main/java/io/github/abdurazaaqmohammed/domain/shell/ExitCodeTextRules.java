package io.github.abdurazaaqmohammed.domain.shell;

/**
 * Parses and clamps exit-code and offset text values.
 *
 * NOTE: Parse failures return a sentinel value instead of throwing.
 */
public final class ExitCodeTextRules {

    public static final ExitCodeTextRules defaultInstance = new ExitCodeTextRules();

    public ExitCodeTextRules() {
    }

    /**
     * Parse an exit-code suffix. Return -1 when the text is not an int.
     */
    public int parseExitCode(String suffix) {
        try {
            return Integer.parseInt(suffix.trim());
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * Clamp an offset value to the range -9999 to 9999.
     * Return 0 when the text is not an int.
     */
    public static int clampOffset(String text) {
        try {
            int v = Integer.parseInt(text.trim());
            if (v > 9999) return 9999;
            return Math.max(v, -9999);
        } catch (Exception e) {
            return 0;
        }
    }
}
