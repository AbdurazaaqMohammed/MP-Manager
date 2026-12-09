package io.github.abdurazaaqmohammed.feature.files;

import java.util.Locale;

/**
 * Pure text normalization and multi-token matching helpers for settings search,
 * including Arabic diacritic stripping and common orthographic folding.
 */
public final class SettingsSearchHelper {

    private SettingsSearchHelper() {
    }

    /**
     * Lowercases, strips Arabic diacritics/tatweel, folds common Arabic letter
     * variants, and collapses runs of whitespace to single spaces.
     */
    public static String normalize(String input) {
        if (input == null || input.isEmpty()) return "";
        String lower = input.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(lower.length());
        boolean lastWasSpace = true;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (isArabicIgnorable(c)) continue;
            c = foldArabicChar(c);
            if (Character.isWhitespace(c)) {
                if (!lastWasSpace) {
                    sb.append(' ');
                    lastWasSpace = true;
                }
            } else {
                sb.append(c);
                lastWasSpace = false;
            }
        }
        int len = sb.length();
        if (len > 0 && sb.charAt(len - 1) == ' ') {
            sb.setLength(len - 1);
        }
        return sb.toString();
    }

    private static boolean isArabicIgnorable(char c) {
        return c == '\u0640'
                || (c >= '\u064B' && c <= '\u065F')
                || c == '\u0670'
                || (c >= '\u06D6' && c <= '\u06ED');
    }

    private static char foldArabicChar(char c) {
        return switch (c) {
            case 'أ', 'إ', 'آ', 'ٱ' -> 'ا';
            case 'ة' -> 'ه';
            case 'ى', 'ئ' -> 'ي';
            case 'ؤ' -> 'و';
            default -> c;
        };
    }

    /**
     * Returns true if every whitespace-separated token in {@code query} appears
     * anywhere in {@code haystack} after {@link #normalize(String)}.
     */
    public static boolean matches(String haystack, String query) {
        String normQuery = normalize(query);
        if (normQuery.isEmpty()) return true;
        String normHaystack = normalize(haystack);
        if (normHaystack.isEmpty()) return false;
        String[] tokens = normQuery.split(" ");
        for (String token : tokens) {
            if (!token.isEmpty() && !normHaystack.contains(token)) {
                return false;
            }
        }
        return true;
    }
}
