package io.github.abdurazaaqmohammed.domain.perf;

/**
 * Rules for hex token text. Callers must pass a non-null string.
 */
public final class HexTokenRules {

    public static final HexTokenRules defaultInstance = new HexTokenRules();

    private HexTokenRules() {
    }

    /**
     * Return true when every character is a digit, or the letter x, or a-f.
     * The check lowercases each character first.
     */
    public boolean isHexOrDigits(String s) {
        if (s.isEmpty()) return false;
        for (int k = 0; k < s.length(); k++) {
            char c = Character.toLowerCase(s.charAt(k));
            if (!Character.isDigit(c) && c != 'x' && (c < 'a' || c > 'f')) return false;
        }
        return true;
    }
}
