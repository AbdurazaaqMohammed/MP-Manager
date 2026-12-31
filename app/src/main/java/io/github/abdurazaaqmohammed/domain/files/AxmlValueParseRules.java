package io.github.abdurazaaqmohammed.domain.files;

import java.util.Locale;

/**
 * Pure value-parse rules extracted from
 * feature/files/AxmlBulkReplaceEngine.java (card AXML-1b-1).
 * Rows: stripIdPrefix :679-684, parseResourceId :686-701, parseColor :704-736.
 */
public final class AxmlValueParseRules {

    private AxmlValueParseRules() {
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:679-684.
     */
    static String stripIdPrefix(String value) {
        if (value == null) return "";
        String v = value.trim();
        if (v.startsWith("@") || v.startsWith("?")) v = v.substring(1);
        return v;
    }

    /**
     * Extracted from feature/files/AxmlBulkReplaceEngine.java:686-701.
     */
    public static Long parseResourceId(String value) {
        if (value == null) return null;
        String v = stripIdPrefix(value).toLowerCase(Locale.ROOT);
        if (v.startsWith("0x")) v = v.substring(2);
        if (v.isEmpty() || v.length() > 8 || v.contains("/")) return null;
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            boolean hex = c >= '0' && c <= '9' || c >= 'a' && c <= 'f';
            if (!hex) return null;
        }
        try {
            return Long.parseLong(v, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Parses #RGB, #ARGB, #RRGGBB and #AARRGGBB into an ARGB int. */
    public static Integer parseColor(String value) {
        if (value == null) return null;
        String v = value.trim();
        if (!v.startsWith("#")) return null;
        v = v.substring(1);
        try {
            switch (v.length()) {
                case 3: {
                    int r = Integer.parseInt(v.substring(0, 1), 16);
                    int g = Integer.parseInt(v.substring(1, 2), 16);
                    int b = Integer.parseInt(v.substring(2, 3), 16);
                    return 0xFF000000 | r * 17 << 16 | g * 17 << 8 | b * 17;
                }
                case 4: {
                    int a = Integer.parseInt(v.substring(0, 1), 16);
                    int r = Integer.parseInt(v.substring(1, 2), 16);
                    int g = Integer.parseInt(v.substring(2, 3), 16);
                    int b = Integer.parseInt(v.substring(3, 4), 16);
                    return a * 17 << 24 | r * 17 << 16 | g * 17 << 8 | b * 17;
                }
                case 6: {
                    return 0xFF000000 | Integer.parseInt(v, 16);
                }
                case 8: {
                    return (int) Long.parseLong(v, 16);
                }
                default:
                    return null;
            }
        } catch (NumberFormatException e) {
            return null;
        }
    }
}