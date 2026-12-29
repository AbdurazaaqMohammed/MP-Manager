package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Pure parse and clamp rules for overlay tools.
 * Extracted verbatim from ApkOverlayTools. No behavior changes.
 * Every method falls back to a default value when input is bad.
 */
public class OverlayErrorRules {

    public static final OverlayErrorRules defaultInstance = new OverlayErrorRules();

    /**
     * Parses a hex color string and ORs in full alpha for 6-digit forms.
     * Original: ApkOverlayTools#parseHexColor, line 1307.
     */
    public int parseHexColor(String text, int def) {
        try {
            String hex = text == null ? "" : text.trim();
            if (hex.isEmpty()) return 0;
            if (!hex.startsWith("#")) hex = "#" + hex;
            if (!hex.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) return def;
            return (int) Long.parseLong(hex.substring(1), 16)
                    | (hex.length() == 7 ? 0xFF000000 : 0);
        } catch (Exception e) {
            return def;
        }
    }

    /**
     * Parses a trimmed int and falls back to def on any failure.
     * Original: ApkOverlayTools#parseIntSafe, line 1328.
     */
    public int parseIntSafe(String text, int def) {
        try {
            return Integer.parseInt(text.trim());
        } catch (Exception e) {
            return def;
        }
    }

    /**
     * Parses a trimmed int offset and clamps it to -9999..9999.
     * Original: ApkOverlayTools#clampOffset, line 3094.
     */
    public int clampOffset(String text) {
        try {
            int v = Integer.parseInt(text.trim());
            if (v > 9999) return 9999;
            return Math.max(v, -9999);
        } catch (Exception e) {
            return 0;
        }
    }
}
