package io.github.abdurazaaqmohammed.domain.editor.so;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

/** Pure JVM tests for SoNumericRules. */
public class SoNumericRulesTest {

    @Test
    public void parseHexAddressHandlesPrefixCaseAndWhitespace() {
        assertEquals(0xFFL, SoNumericRules.parseHexAddress("ff"));
        assertEquals(0x10L, SoNumericRules.parseHexAddress("0x10"));
        assertEquals(0xABCDL, SoNumericRules.parseHexAddress("0XAbCd"));
        assertEquals(0x20L, SoNumericRules.parseHexAddress("  0x20  "));
        assertEquals(0L, SoNumericRules.parseHexAddress("0x"));
        assertEquals(0L, SoNumericRules.parseHexAddress(""));
    }

    @Test
    public void parseHexAddressRejectsInvalidAndOutOfRangeValues() {
        assertEquals(-1L, SoNumericRules.parseHexAddress(null));
        assertEquals(-1L, SoNumericRules.parseHexAddress("xyz"));
        assertEquals(-1L, SoNumericRules.parseHexAddress("-1"));
        assertEquals(-1L, SoNumericRules.parseHexAddress("0x10000000000000000"));
        assertEquals(-1L, SoNumericRules.parseHexAddress("fffffffffffffffff"));
        assertEquals(0xFFFFFFFFFFFFFFFFL,
                SoNumericRules.parseHexAddress("0xFFFFFFFFFFFFFFFF"));
    }

    @Test
    public void parseIntegerLiteralHandlesDecimalAndHex() {
        assertEquals(123L, SoNumericRules.parseIntegerLiteral("123"));
        assertEquals(-42L, SoNumericRules.parseIntegerLiteral("-42"));
        assertEquals(16L, SoNumericRules.parseIntegerLiteral("0x10"));
        assertEquals(255L, SoNumericRules.parseIntegerLiteral("0XFF"));
    }

    @Test
    public void parseIntegerLiteralRejectsMalformedAndLongOverflow() {
        assertIllegalInteger("0x");
        assertIllegalInteger("");
        assertIllegalInteger("12a");
        assertIllegalInteger("0xGG");
        assertIllegalInteger("9223372036854775808");
        assertIllegalInteger("-9223372036854775809");
        assertIllegalInteger(null);
    }

    @Test
    public void parseIntegerInRangeAcceptsBoundsAndRejectsOutOfRange() {
        assertEquals(0L, SoNumericRules.parseIntegerInRange("0", 0, 255));
        assertEquals(255L, SoNumericRules.parseIntegerInRange("0xff", 0, 255));
        assertEquals(255L, SoNumericRules.parseIntegerInRange("255", 0, 255));
        assertOutOfRange(() -> SoNumericRules.parseIntegerInRange("-1", 0, 255));
        assertOutOfRange(() -> SoNumericRules.parseIntegerInRange("256", 0, 255));
        assertOutOfRange(() -> SoNumericRules.parseIntegerInRange("0x100", 0, 255));
        assertOutOfRange(() -> SoNumericRules.parseIntegerInRange("5", 10, 2));
    }

    @Test
    public void integerByteWidthUsesUnsigned32BitThreshold() {
        assertEquals(4, SoNumericRules.integerByteWidth(0));
        assertEquals(4, SoNumericRules.integerByteWidth(0xFFFFFFFFL));
        assertEquals(8, SoNumericRules.integerByteWidth(0x100000000L));
        assertEquals(4, SoNumericRules.integerByteWidth(-1L));
    }

    @Test
    public void toLittleEndianBytesEncodesAndValidatesByteCount() {
        assertArrayEquals(new byte[]{0x44, 0x33, 0x22, 0x11},
                SoNumericRules.toLittleEndianBytes(0x11223344L, 4));
        assertArrayEquals(
                new byte[]{(byte) 0x88, 0x77, 0x66, 0x55, 0x44, 0x33, 0x22, 0x11},
                SoNumericRules.toLittleEndianBytes(0x1122334455667788L, 8));
        assertArrayEquals(new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF},
                SoNumericRules.toLittleEndianBytes(-1L, 4));
        assertOutOfRange(() -> SoNumericRules.toLittleEndianBytes(1L, 0));
        assertOutOfRange(() -> SoNumericRules.toLittleEndianBytes(1L, 9));
    }

    private static void assertIllegalInteger(String raw) {
        try {
            SoNumericRules.parseIntegerLiteral(raw);
            fail("Expected IllegalArgumentException for: " + raw);
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void assertOutOfRange(Runnable action) {
        try {
            action.run();
            fail("Expected IllegalArgumentException for out-of-range value");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }
}
