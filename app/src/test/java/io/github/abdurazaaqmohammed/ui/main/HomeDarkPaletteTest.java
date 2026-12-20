package io.github.abdurazaaqmohammed.ui.main;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;

import org.junit.Test;

/** Verifies the home-screen dark charcoal palette gate and reference colors. */
public class HomeDarkPaletteTest {

    @Test
    public void appliesToBuiltInDarkAndSystemDefaultDark() {
        assertTrue(HomeDarkPalette.shouldApply(true, BuiltInThemes.DARK_ID, false));
        assertTrue(HomeDarkPalette.shouldApply(true, BuiltInThemes.SYSTEM_DEFAULT_ID, false));
    }

    @Test
    public void neverAppliesToLightTheme() {
        assertFalse(HomeDarkPalette.shouldApply(false, BuiltInThemes.LIGHT_ID, false));
        assertFalse(HomeDarkPalette.shouldApply(false, BuiltInThemes.SYSTEM_DEFAULT_ID, false));
        assertFalse(HomeDarkPalette.shouldApply(false, BuiltInThemes.DARK_ID, false));
    }

    @Test
    public void neverAppliesToExplicitBlackTheme() {
        assertFalse(HomeDarkPalette.shouldApply(true, BuiltInThemes.BLACK_ID, false));
    }

    @Test
    public void neverAppliesWhileAThemePackIsActive() {
        assertFalse(HomeDarkPalette.shouldApply(true, BuiltInThemes.DARK_ID, true));
        assertFalse(HomeDarkPalette.shouldApply(true, BuiltInThemes.SYSTEM_DEFAULT_ID, true));
    }

    @Test
    public void paletteMatchesReferenceCharcoalValues() {
        assertEquals(0xFF3F3F3F, HomeDarkPalette.TOP_BAR_BG);
        assertEquals(0xFF303030, HomeDarkPalette.PANE_BG);
        assertEquals(0xFF303030, HomeDarkPalette.BOTTOM_BAR_BG);
        assertEquals(0xFFD0D0D0, HomeDarkPalette.HEADER_PATH);
        assertEquals(0xFFB9B9B9, HomeDarkPalette.HEADER_SUBTITLE);
        assertEquals(0xFFE8E8E8, HomeDarkPalette.HEADER_ICON);
        assertEquals(0xFFC4C4C4, HomeDarkPalette.FILENAME);
        assertEquals(0xFF888888, HomeDarkPalette.DATE);
        assertEquals(0xFF4B4B4B, HomeDarkPalette.FOLDER_TILE);
        assertEquals(0xFFD8D8D8, HomeDarkPalette.FOLDER_GLYPH);
        assertEquals(0xFF4B636F, HomeDarkPalette.FILE_TILE);
        assertEquals(0xFFD8DDE0, HomeDarkPalette.FILE_GLYPH);
        assertEquals(0xFFA3A3A3, HomeDarkPalette.BOTTOM_ICON);
        assertEquals(0xFF5A5A5A, HomeDarkPalette.BOTTOM_ICON_DISABLED);
        assertEquals(0xFF262626, HomeDarkPalette.DIVIDER);
    }
}
