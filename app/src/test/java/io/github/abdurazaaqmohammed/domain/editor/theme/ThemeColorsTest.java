package io.github.abdurazaaqmohammed.domain.editor.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import io.github.abdu.domain.editor.theme.ThemeColors;
import io.github.abdu.domain.editor.theme.ThemeColorsImpl;

public class ThemeColorsTest {
    private static final io.github.abdu.domain.editor.theme.ThemeColors svc_themeColors = new io.github.abdu.domain.editor.theme.ThemeColorsImpl();


    @Test
    public void parsesThreeDigitHexWithFallbackAlpha() {
        assertEquals(Integer.valueOf(0x80AABBCC), svc_themeColors.parseHex("#abc", 0x80));
        assertEquals(Integer.valueOf(0xFFFF00FF), svc_themeColors.parseHex(" f0F ", 0xFF));
        assertEquals(Integer.valueOf(0xFFAABBCC), svc_themeColors.parseHex("abc"));
    }

    @Test
    public void parsesSixDigitHexWithFallbackAlpha() {
        assertEquals(Integer.valueOf(0x40A1B2C3), svc_themeColors.parseHex("#A1b2C3", 0x40));
        assertEquals(Integer.valueOf(0xFF00FF00), svc_themeColors.parseHex("  #00ff00  ", 0xFF));
        assertEquals(Integer.valueOf(0xFF123456), svc_themeColors.parseHex("123456"));
    }

    @Test
    public void parsesEightDigitHexIgnoringFallbackAlpha() {
        assertEquals(Integer.valueOf(0x80123456), svc_themeColors.parseHex("#80123456", 0xFF));
        assertEquals(Integer.valueOf(0x00000000), svc_themeColors.parseHex("00000000", 0xFF));
        assertEquals(Integer.valueOf(0xFFFFFFFF), svc_themeColors.parseHex("#ffffffff", 0x00));
    }

    @Test
    public void rejectsInvalidHex() {
        String[] invalid = {
                null, "", " ", "#", "##123456", "#12", "#1234", "#12345",
                "#1234567", "#123456789", "#GGGGGG", "0x112233", "# 123456",
                "#１２３４５６", "#-123456"
        };
        for (String text : invalid) {
            assertNull("expected null for " + text, svc_themeColors.parseHex(text, 0x80));
        }
    }

    @Test
    public void formatsHexAndThemeColor() {
        assertEquals("#80123456", svc_themeColors.toHex(0x80123456));
        assertEquals("#FF00FF00", svc_themeColors.toHex(0xFF00FF00));
        assertEquals("#00FF00", svc_themeColors.toThemeColor(0xFF00FF00));
        assertEquals("#80123456", svc_themeColors.toThemeColor(0x80123456));
        assertEquals("#00000000", svc_themeColors.toThemeColor(0x00000000));
    }

    @Test
    public void extractsChannelsWithBitShiftsOnly() {
        int argb = 0x80123456;
        assertEquals(0x80, svc_themeColors.alpha(argb));
        assertEquals(0x12, svc_themeColors.red(argb));
        assertEquals(0x34, svc_themeColors.green(argb));
        assertEquals(0x56, svc_themeColors.blue(argb));

        int highBit = 0xFF80007F;
        assertEquals(255, svc_themeColors.alpha(highBit));
        assertEquals(128, svc_themeColors.red(highBit));
        assertEquals(0, svc_themeColors.green(highBit));
        assertEquals(127, svc_themeColors.blue(highBit));
    }

    @Test
    public void blendsWithLegacyAlphaPrecision() {
        assertEquals(0xFF445566, svc_themeColors.blend(0x00112233, 0xFF445566));
        assertEquals(0xFF7E7E7E, svc_themeColors.blend(0x80000000, 0xFFFFFFFF));
        assertEquals(0xFF0F6070, svc_themeColors.blend(0x80008080, 0xFF204060));
        assertEquals(0xFF000001, svc_themeColors.blend(0x010000FF, 0xFF000000));
        assertEquals(0xFF2A3B4C, svc_themeColors.blend(0x7F112233, 0xFF445566));
    }

    @Test
    public void computesLuminanceAndIndentGuides() {
        assertTrue(svc_themeColors.isColorDark(0xFF000000));
        assertTrue(svc_themeColors.isColorDark(0xFF7F7F7F));
        assertFalse(svc_themeColors.isColorDark(0xFF909090));
        assertFalse(svc_themeColors.isColorDark(0x00FFFFFF));

        assertEquals(0xFF5A5A5A,
                svc_themeColors.deriveIndentGuideColor(0xFF000000, 0xFFE0E0E0, false));
        assertEquals(0xFFA1A1A1,
                svc_themeColors.deriveIndentGuideColor(0xFF000000, 0xFFE0E0E0, true));
        assertEquals(0xFFB3B3B3,
                svc_themeColors.deriveIndentGuideColor(0xFFFFFFFF, 0xFF000000, false));
        assertEquals(0xFF6B6B6B,
                svc_themeColors.deriveIndentGuideColor(0xFFFFFFFF, 0xFF000000, true));
    }
}
