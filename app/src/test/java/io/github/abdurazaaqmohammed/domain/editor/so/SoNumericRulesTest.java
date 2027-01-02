package io.github.abdurazaaqmohammed.domain.editor.so;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;
import io.github.abdu.domain.editor.so.SoNumericRules;
import io.github.abdu.domain.editor.so.SoNumericRulesImpl;

/** Pure JVM tests for SoNumericRules. */
public class SoNumericRulesTest {
    private static final io.github.abdu.domain.editor.so.SoNumericRules svc_soNumericRules = new io.github.abdu.domain.editor.so.SoNumericRulesImpl();


    @Test
    public void parseHexAddressHandlesPrefixCaseAndWhitespace() {
        assertEquals(0xFFL, svc_soNumericRules.parseHexAddress("ff"));
        assertEquals(0x10L, svc_soNumericRules.parseHexAddress("0x10"));
        assertEquals(0xABCDL, svc_soNumericRules.parseHexAddress("0XAbCd"));
        assertEquals(0x20L, svc_soNumericRules.parseHexAddress("  0x20  "));
        assertEquals(0L, svc_soNumericRules.parseHexAddress("0x"));
        assertEquals(0L, svc_soNumericRules.parseHexAddress(""));
    }

    @Test
    public void parseHexAddressRejectsInvalidAndOutOfRangeValues() {
        assertEquals(-1L, svc_soNumericRules.parseHexAddress(null));
        assertEquals(-1L, svc_soNumericRules.parseHexAddress("xyz"));
        assertEquals(-1L, svc_soNumericRules.parseHexAddress("-1"));
        assertEquals(-1L, svc_soNumericRules.parseHexAddress("0x10000000000000000"));
        assertEquals(-1L, svc_soNumericRules.parseHexAddress("fffffffffffffffff"));
        assertEquals(0xFFFFFFFFFFFFFFFFL,
                svc_soNumericRules.parseHexAddress("0xFFFFFFFFFFFFFFFF"));
    }

    @Test
    public void parseIntegerLiteralHandlesDecimalAndHex() {
        assertEquals(123L, svc_soNumericRules.parseIntegerLiteral("123"));
        assertEquals(-42L, svc_soNumericRules.parseIntegerLiteral("-42"));
        assertEquals(16L, svc_soNumericRules.parseIntegerLiteral("0x10"));
        assertEquals(255L, svc_soNumericRules.parseIntegerLiteral("0XFF"));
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
        assertEquals(0L, svc_soNumericRules.parseIntegerInRange("0", 0, 255));
        assertEquals(255L, svc_soNumericRules.parseIntegerInRange("0xff", 0, 255));
        assertEquals(255L, svc_soNumericRules.parseIntegerInRange("255", 0, 255));
        assertOutOfRange(() -> svc_soNumericRules.parseIntegerInRange("-1", 0, 255));
        assertOutOfRange(() -> svc_soNumericRules.parseIntegerInRange("256", 0, 255));
        assertOutOfRange(() -> svc_soNumericRules.parseIntegerInRange("0x100", 0, 255));
        assertOutOfRange(() -> svc_soNumericRules.parseIntegerInRange("5", 10, 2));
    }

    @Test
    public void integerByteWidthUsesUnsigned32BitThreshold() {
        assertEquals(4, svc_soNumericRules.integerByteWidth(0));
        assertEquals(4, svc_soNumericRules.integerByteWidth(0xFFFFFFFFL));
        assertEquals(8, svc_soNumericRules.integerByteWidth(0x100000000L));
        assertEquals(4, svc_soNumericRules.integerByteWidth(-1L));
    }

    @Test
    public void toLittleEndianBytesEncodesAndValidatesByteCount() {
        assertArrayEquals(new byte[]{0x44, 0x33, 0x22, 0x11},
                svc_soNumericRules.toLittleEndianBytes(0x11223344L, 4));
        assertArrayEquals(
                new byte[]{(byte) 0x88, 0x77, 0x66, 0x55, 0x44, 0x33, 0x22, 0x11},
                svc_soNumericRules.toLittleEndianBytes(0x1122334455667788L, 8));
        assertArrayEquals(new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF},
                svc_soNumericRules.toLittleEndianBytes(-1L, 4));
        assertOutOfRange(() -> svc_soNumericRules.toLittleEndianBytes(1L, 0));
        assertOutOfRange(() -> svc_soNumericRules.toLittleEndianBytes(1L, 9));
    }

    private static void assertIllegalInteger(String raw) {
        try {
            svc_soNumericRules.parseIntegerLiteral(raw);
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
