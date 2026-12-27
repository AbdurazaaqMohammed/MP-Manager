package io.github.abdurazaaqmohammed.domain.editor.theme;

import java.util.Locale;

/**
 * Pure ARGB color rules for the theme editor. Channels are extracted with bit
 * shifts so this class has no Android dependency.
 */
public final class ThemeColors {

    private ThemeColors() {
    }

    public static int alpha(int argb) {
        return (argb >>> 24) & 0xFF;
    }

    public static int red(int argb) {
        return (argb >>> 16) & 0xFF;
    }

    public static int green(int argb) {
        return (argb >>> 8) & 0xFF;
    }

    public static int blue(int argb) {
        return argb & 0xFF;
    }

    /** Parses 3-, 6-, or 8-digit hex (optional {@code #}) with opaque fallback alpha. */
    public static Integer parseHex(String text) {
        return parseHex(text, 0xFF);
    }

    /**
     * Parses 3-, 6-, or 8-digit hex (optional {@code #}). Three- and six-digit
     * forms use {@code fallbackAlpha} (0..255); eight-digit form carries AARRGGBB.
     * Returns {@code null} for malformed input.
     */
    public static Integer parseHex(String text, int fallbackAlpha) {
        if (text == null) return null;
        String hex = text.trim();
        if (hex.startsWith("#")) hex = hex.substring(1);
        int length = hex.length();
        if (length != 3 && length != 6 && length != 8) return null;

        int value = 0;
        for (int i = 0; i < length; i++) {
            int digit = hexDigit(hex.charAt(i));
            if (digit < 0) return null;
            value = (value << 4) | digit;
        }

        int alpha = fallbackAlpha & 0xFF;
        if (length == 3) {
            int r = ((value >> 8) & 0xF) * 17;
            int g = ((value >> 4) & 0xF) * 17;
            int b = (value & 0xF) * 17;
            return (alpha << 24) | (r << 16) | (g << 8) | b;
        }
        if (length == 6) {
            return (alpha << 24) | value;
        }
        return value;
    }

    /** Formats as {@code #AARRGGBB} uppercase. */
    public static String toHex(int argb) {
        return String.format(Locale.US, "#%08X", argb);
    }

    /** Formats as {@code #RRGGBB} when opaque, otherwise {@code #AARRGGBB}. */
    public static String toThemeColor(int argb) {
        if (alpha(argb) == 0xFF) {
            return String.format(Locale.US, "#%06X", argb & 0xFFFFFF);
        }
        return toHex(argb);
    }

    /**
     * Blends {@code overlay} over {@code base} using the editor preview's legacy
     * float ratio and truncation, producing an opaque result.
     */
    public static int blend(int overlay, int base) {
        int a = alpha(overlay);
        if (a == 0) return base;
        float ratio = a / 255f;
        int r = (int) (red(overlay) * ratio + red(base) * (1 - ratio));
        int g = (int) (green(overlay) * ratio + green(base) * (1 - ratio));
        int b = (int) (blue(overlay) * ratio + blue(base) * (1 - ratio));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** Blends {@code foregroundArgb} over {@code backgroundArgb} for indent guides. */
    public static int deriveIndentGuideColor(int backgroundArgb, int foregroundArgb, boolean active) {
        boolean darkSurface = isColorDark(backgroundArgb);
        float ratio = darkSurface ? (active ? 0.72f : 0.40f) : (active ? 0.58f : 0.30f);
        int r = Math.round(red(backgroundArgb) * (1f - ratio) + red(foregroundArgb) * ratio);
        int g = Math.round(green(backgroundArgb) * (1f - ratio) + green(foregroundArgb) * ratio);
        int b = Math.round(blue(backgroundArgb) * (1f - ratio) + blue(foregroundArgb) * ratio);
        return 0xFF000000 | (clampByte(r) << 16) | (clampByte(g) << 8) | clampByte(b);
    }

    /** Returns true when {@code argb} has perceptual luminance below mid-grey. */
    public static boolean isColorDark(int argb) {
        return (0.299 * red(argb) + 0.587 * green(argb) + 0.114 * blue(argb)) < 128.0;
    }

    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return c - 'a' + 10;
        if (c >= 'A' && c <= 'F') return c - 'A' + 10;
        return -1;
    }

    private static int clampByte(int v) {
        return Math.max(0, Math.min(255, v));
    }
}
