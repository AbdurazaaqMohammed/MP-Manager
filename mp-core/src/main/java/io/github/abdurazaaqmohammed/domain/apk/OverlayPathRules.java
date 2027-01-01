package io.github.abdurazaaqmohammed.domain.apk;

/**
 * Pure path, label, and hex helpers for overlay tools.
 * Extracted verbatim from ApkOverlayTools. No behavior changes.
 */
public class OverlayPathRules {

    public static final OverlayPathRules defaultInstance = new OverlayPathRules();

    /**
     * Formats a color int as a short hex string.
     * Original: ApkOverlayTools#shortHex, line 1285.
     */
    public String shortHex(int color) {
        return String.format("#%06X", color & 0xFFFFFF);
    }

    /**
     * Maps a font family name to a picker label.
     * Original: ApkOverlayTools#fontLabel, line 1476.
     */
    public String fontLabel(String family) {
        if (family == null || family.isEmpty()) return "Font: Default";
        return switch (family) {
            case "serif" -> "Font: Serif";
            case "monospace" -> "Font: Mono";
            case "sans-serif" -> "Font: Sans";
            case "sans-serif-light" -> "Font: Light";
            case "sans-serif-medium" -> "Font: Medium";
            case "sans-serif-black" -> "Font: Black";
            case "sans-serif-condensed" -> "Font: Condensed";
            default -> "Font: Default";
        };
    }

    /**
     * Returns the last path segment, trimmed to 23 chars with a leading ellipsis.
     * Original: ApkOverlayTools#baseName, line 1620.
     */
    public String baseName(String path) {
        if (path == null) return "";
        int i = path.lastIndexOf('/');
        String n = i >= 0 ? path.substring(i + 1) : path;
        return n.length() > 24 ? "…" + n.substring(n.length() - 23) : n;
    }
}
