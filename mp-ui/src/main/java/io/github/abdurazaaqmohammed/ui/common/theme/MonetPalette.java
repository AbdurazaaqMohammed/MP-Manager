package io.github.abdurazaaqmohammed.ui.common.theme;

import android.annotation.SuppressLint;

import com.google.android.material.color.utilities.DynamicScheme;
import com.google.android.material.color.utilities.Hct;
import com.google.android.material.color.utilities.MaterialDynamicColors;
import com.google.android.material.color.utilities.SchemeMonochrome;
import com.google.android.material.color.utilities.SchemeNeutral;
import com.google.android.material.color.utilities.SchemeTonalSpot;
import com.google.android.material.color.utilities.SchemeVibrant;
import com.google.android.material.color.utilities.TonalPalette;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Generates full Material 3 Monet tonal palettes from any seed color and style
 * ({@code soft}, {@code tonal}, {@code vibrant}) or an achromatic monochrome
 * scheme using Material 1.12 color utilities.
 */
@SuppressLint("RestrictedApi")
final class MonetPalette {

    static final String STYLE_SOFT = "soft";
    static final String STYLE_TONAL = "tonal";
    static final String STYLE_VIBRANT = "vibrant";

    private MonetPalette() {
    }

    /** Generates all 33 {@link ThemePackPalette} tokens for {@code seedArgb} using {@link #STYLE_TONAL}. */
    static Map<String, Integer> generate(int seedArgb, boolean isDark) {
        return generate(seedArgb, isDark, STYLE_TONAL);
    }

    /** Generates all 33 {@link ThemePackPalette} tokens for {@code seedArgb} and {@code style}. */
    static Map<String, Integer> generate(int seedArgb, boolean isDark, String style) {
        return extractTokens(schemeFor(seedArgb, isDark, style));
    }

    /** Returns the primary tonal palette used for live preview strips. */
    static TonalPalette previewPrimaryPalette(int seedArgb, String style) {
        return schemeFor(seedArgb, false, style).primaryPalette;
    }

    /** Returns the canonical HCT seed ARGB for {@code hueDegrees} and {@code style}. */
    static int canonicalSeedForHue(double hueDegrees, String style) {
        double h = ((hueDegrees % 360.0) + 360.0) % 360.0;
        return Hct.from(h, displayChroma(style), 50.0).toInt() | 0xFF000000;
    }

    /** Returns the preview chroma matching {@code style}. */
    static double displayChroma(String style) {
        String normalized = normalizeStyle(style);
        if (STYLE_SOFT.equals(normalized)) return 20.0;
        if (STYLE_VIBRANT.equals(normalized)) return 72.0;
        return 48.0;
    }

    static String normalizeStyle(String style) {
        if (STYLE_SOFT.equalsIgnoreCase(style)) return STYLE_SOFT;
        if (STYLE_VIBRANT.equalsIgnoreCase(style)) return STYLE_VIBRANT;
        return STYLE_TONAL;
    }

    /**
     * Generates all 33 {@link ThemePackPalette} tokens with zero Monet chroma.
     * Overrides {@code colorPrimaryContainer} in dark and light modes so tinted
     * containers and launcher shortcuts match the active surface polarity.
     */
    static Map<String, Integer> generateMonochrome(boolean isDark) {
        DynamicScheme scheme = new SchemeMonochrome(Hct.fromInt(0xFF000000), isDark, 0.0);
        Map<String, Integer> colors = extractTokens(scheme);
        if (isDark) {
            colors.put("colorPrimaryContainer", scheme.neutralPalette.tone(24));
            colors.put("colorOnPrimaryContainer", 0xFFFFFFFF);
        } else {
            colors.put("colorPrimaryContainer", scheme.neutralPalette.tone(88));
            colors.put("colorOnPrimaryContainer", 0xFF1B1B1B);
        }
        return colors;
    }

    private static DynamicScheme schemeFor(int seedArgb, boolean isDark, String style) {
        Hct hct = Hct.fromInt(seedArgb | 0xFF000000);
        String normalized = normalizeStyle(style);
        if (STYLE_SOFT.equals(normalized)) {
            return new SchemeNeutral(hct, isDark, 0.0);
        }
        if (STYLE_VIBRANT.equals(normalized)) {
            return new SchemeVibrant(hct, isDark, 0.0);
        }
        return new SchemeTonalSpot(hct, isDark, 0.0);
    }

    private static Map<String, Integer> extractTokens(DynamicScheme scheme) {
        MaterialDynamicColors mdc = new MaterialDynamicColors();
        int primary = mdc.primary().getArgb(scheme);
        Map<String, Integer> colors = new LinkedHashMap<>();
        colors.put("colorPrimary", primary);
        colors.put("colorOnPrimary", mdc.onPrimary().getArgb(scheme));
        colors.put("colorPrimaryContainer", mdc.primaryContainer().getArgb(scheme));
        colors.put("colorOnPrimaryContainer", mdc.onPrimaryContainer().getArgb(scheme));
        colors.put("colorSecondary", mdc.secondary().getArgb(scheme));
        colors.put("colorOnSecondary", mdc.onSecondary().getArgb(scheme));
        colors.put("colorSecondaryContainer", mdc.secondaryContainer().getArgb(scheme));
        colors.put("colorOnSecondaryContainer", mdc.onSecondaryContainer().getArgb(scheme));
        colors.put("colorTertiary", mdc.tertiary().getArgb(scheme));
        colors.put("colorOnTertiary", mdc.onTertiary().getArgb(scheme));
        colors.put("colorTertiaryContainer", mdc.tertiaryContainer().getArgb(scheme));
        colors.put("colorOnTertiaryContainer", mdc.onTertiaryContainer().getArgb(scheme));
        colors.put("colorError", mdc.error().getArgb(scheme));
        colors.put("colorOnError", mdc.onError().getArgb(scheme));
        colors.put("colorErrorContainer", mdc.errorContainer().getArgb(scheme));
        colors.put("colorOnErrorContainer", mdc.onErrorContainer().getArgb(scheme));
        colors.put("colorSurfaceInverse", mdc.inverseSurface().getArgb(scheme));
        colors.put("colorOnSurfaceInverse", mdc.inverseOnSurface().getArgb(scheme));
        colors.put("colorPrimaryInverse", mdc.inversePrimary().getArgb(scheme));
        colors.put("colorSurface", mdc.surface().getArgb(scheme));
        colors.put("colorSurfaceDim", mdc.surfaceDim().getArgb(scheme));
        colors.put("colorSurfaceBright", mdc.surfaceBright().getArgb(scheme));
        colors.put("colorSurfaceContainerLowest", mdc.surfaceContainerLowest().getArgb(scheme));
        colors.put("colorSurfaceContainerLow", mdc.surfaceContainerLow().getArgb(scheme));
        colors.put("colorSurfaceContainer", mdc.surfaceContainer().getArgb(scheme));
        colors.put("colorSurfaceContainerHigh", mdc.surfaceContainerHigh().getArgb(scheme));
        colors.put("colorSurfaceContainerHighest", mdc.surfaceContainerHighest().getArgb(scheme));
        colors.put("colorOnSurface", mdc.onSurface().getArgb(scheme));
        colors.put("colorSurfaceVariant", mdc.surfaceVariant().getArgb(scheme));
        colors.put("colorOnSurfaceVariant", mdc.onSurfaceVariant().getArgb(scheme));
        colors.put("colorOutline", mdc.outline().getArgb(scheme));
        colors.put("colorOutlineVariant", mdc.outlineVariant().getArgb(scheme));
        colors.put("colorAccent", primary);
        return colors;
    }
}
