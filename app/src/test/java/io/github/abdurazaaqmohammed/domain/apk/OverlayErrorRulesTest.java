package io.github.abdurazaaqmohammed.domain.apk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import io.github.abdu.domain.apk.OverlayErrorRules;

public class OverlayErrorRulesTest {

    // --- parseHexColor (original: ApkOverlayTools#parseHexColor, line 1307) ---

    @Test
    public void parseHexColorNullBlankOrEmptyReturnsZero() {
        assertEquals(0, OverlayErrorRules.defaultInstance.parseHexColor(null, 99));
        assertEquals(0, OverlayErrorRules.defaultInstance.parseHexColor("", 99));
        assertEquals(0, OverlayErrorRules.defaultInstance.parseHexColor("   ", 99));
    }

    @Test
    public void parseHexColorSixDigitsPadsFullAlpha() {
        // 0x00FF0000 | 0xFF000000 = 0xFFFF0000 = -65536
        assertEquals(-65536, OverlayErrorRules.defaultInstance.parseHexColor("#FF0000", 0));
        assertEquals(-65536, OverlayErrorRules.defaultInstance.parseHexColor("FF0000", 0));
        assertEquals(-65536, OverlayErrorRules.defaultInstance.parseHexColor("#ff0000", 0));
    }

    @Test
    public void parseHexColorZeroPadsAlphaOnly() {
        // 0x000000 | 0xFF000000 = -16777216
        assertEquals(-16777216, OverlayErrorRules.defaultInstance.parseHexColor("#000000", 7));
    }

    @Test
    public void parseHexColorEightDigitsKeepsValueAsIs() {
        // 0xFFFF0000 as int is already -65536, no OR added
        assertEquals(-65536, OverlayErrorRules.defaultInstance.parseHexColor("#FFFF0000", 0));
    }

    @Test
    public void parseHexColorInvalidReturnsDefault() {
        assertEquals(99, OverlayErrorRules.defaultInstance.parseHexColor("abc", 99));
        assertEquals(99, OverlayErrorRules.defaultInstance.parseHexColor("#12345", 99));
        assertEquals(99, OverlayErrorRules.defaultInstance.parseHexColor("#GG0000", 99));
    }

    // --- parseIntSafe (original: ApkOverlayTools#parseIntSafe, line 1328) ---

    @Test
    public void parseIntSafeTrimsAndParses() {
        assertEquals(42, OverlayErrorRules.defaultInstance.parseIntSafe("42", -1));
        assertEquals(17, OverlayErrorRules.defaultInstance.parseIntSafe("  17  ", -1));
        assertEquals(-5, OverlayErrorRules.defaultInstance.parseIntSafe("-5", -1));
    }

    @Test
    public void parseIntSafeNullReturnsDefault() {
        assertEquals(-1, OverlayErrorRules.defaultInstance.parseIntSafe(null, -1));
    }

    @Test
    public void parseIntSafeEmptyReturnsDefault() {
        assertEquals(-1, OverlayErrorRules.defaultInstance.parseIntSafe("", -1));
        assertEquals(-1, OverlayErrorRules.defaultInstance.parseIntSafe("   ", -1));
    }

    @Test
    public void parseIntSafeGarbageReturnsDefault() {
        assertEquals(-1, OverlayErrorRules.defaultInstance.parseIntSafe("abc", -1));
        assertEquals(-1, OverlayErrorRules.defaultInstance.parseIntSafe("12x", -1));
    }

    @Test
    public void parseIntSafeBoundaryValues() {
        assertEquals(Integer.MAX_VALUE,
                OverlayErrorRules.defaultInstance.parseIntSafe("2147483647", -1));
        // 2147483648 overflows int, so it falls back to the default
        assertEquals(-1, OverlayErrorRules.defaultInstance.parseIntSafe("2147483648", -1));
    }

    // --- clampOffset (original: ApkOverlayTools#clampOffset, line 3094) ---

    @Test
    public void clampOffsetNullEmptyOrGarbageReturnsZero() {
        assertEquals(0, OverlayErrorRules.defaultInstance.clampOffset(null));
        assertEquals(0, OverlayErrorRules.defaultInstance.clampOffset(""));
        assertEquals(0, OverlayErrorRules.defaultInstance.clampOffset("abc"));
    }

    @Test
    public void clampOffsetInRangePassesThrough() {
        assertEquals(500, OverlayErrorRules.defaultInstance.clampOffset("500"));
        assertEquals(250, OverlayErrorRules.defaultInstance.clampOffset("  250  "));
        assertEquals(-5, OverlayErrorRules.defaultInstance.clampOffset("-5"));
        assertEquals(0, OverlayErrorRules.defaultInstance.clampOffset("0"));
    }

    @Test
    public void clampOffsetUpperBoundary() {
        assertEquals(9999, OverlayErrorRules.defaultInstance.clampOffset("9999"));
        assertEquals(9999, OverlayErrorRules.defaultInstance.clampOffset("10000"));
    }

    @Test
    public void clampOffsetLowerBoundary() {
        assertEquals(-9999, OverlayErrorRules.defaultInstance.clampOffset("-9999"));
        assertEquals(-9999, OverlayErrorRules.defaultInstance.clampOffset("-10000"));
    }

    @Test
    public void clampOffsetNonIntegerReturnsZero() {
        assertEquals(0, OverlayErrorRules.defaultInstance.clampOffset("9.5"));
    }
}
