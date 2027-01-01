package io.github.abdurazaaqmohammed.ui.common.theme;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Direct references to the static Material 3 accent themes so resource
 * shrinking keeps them even when selected at runtime. For each seed the
 * first entry is the light theme and the second the dark theme; outer order
 * matches {@link ThemeRegistry#ACCENT_PRESETS}. Every style carries a complete,
 * precomputed M3 palette, so applying one is a plain applyStyle() with no
 * runtime color generation and no ResourcesLoader involved.
 */
final class AccentOverlays {
    static final int[][] RES = {
            {R.style.ThemeOverlay_Accent_Teal_Light, R.style.ThemeOverlay_Accent_Teal_Dark},
            {R.style.ThemeOverlay_Accent_Blue_Light, R.style.ThemeOverlay_Accent_Blue_Dark},
            {R.style.ThemeOverlay_Accent_Purple_Light, R.style.ThemeOverlay_Accent_Purple_Dark},
            {R.style.ThemeOverlay_Accent_Magenta_Light, R.style.ThemeOverlay_Accent_Magenta_Dark},
            {R.style.ThemeOverlay_Accent_Red_Light, R.style.ThemeOverlay_Accent_Red_Dark},
    };

    static final int MONOCHROME_LIGHT = R.style.ThemeOverlay_Accent_Monochrome_Light;
    static final int MONOCHROME_DARK = R.style.ThemeOverlay_Accent_Monochrome_Dark;

    /** Forces every surface and background role back to pure black. Applied
     *  after an accent overlay so Pure Black keeps its black backgrounds. */
    static final int PURE_BLACK_SURFACES = R.style.ThemeOverlay_MPManager_PureBlackSurfaces;

    private AccentOverlays() { }
}
