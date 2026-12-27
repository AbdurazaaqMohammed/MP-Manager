package io.github.abdurazaaqmohammed.domain.editor.theme;

import java.util.Locale;

public interface ThemeColors {
    int alpha(int argb);
    int red(int argb);
    int green(int argb);
    int blue(int argb);
    Integer parseHex(String text);
    Integer parseHex(String text, int fallbackAlpha);
    String toHex(int argb);
    String toThemeColor(int argb);
    int blend(int overlay, int base);
    int deriveIndentGuideColor(int backgroundArgb, int foregroundArgb, boolean active);
    boolean isColorDark(int argb);
}
