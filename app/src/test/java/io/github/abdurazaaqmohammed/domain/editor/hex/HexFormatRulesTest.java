package io.github.abdurazaaqmohammed.domain.editor.hex;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class HexFormatRulesTest {
    private static final HexFormatRules F = HexFormatRules.defaultInstance;

    @Test
    public void formatByteHexValues() {
        assertEquals("00", F.formatByteHex((byte) 0x00));
        assertEquals("0F", F.formatByteHex((byte) 0x0F));
        assertEquals("FF", F.formatByteHex((byte) 0xFF));
        assertEquals("FF", F.formatByteHex((byte) -1));
        assertEquals("A0", F.formatByteHex((byte) 0xA0));
    }

    @Test
    public void formatOffsetHexValues() {
        assertEquals("0", F.formatOffsetHex(0L));
        assertEquals("FF", F.formatOffsetHex(255L));
        assertEquals("1A2B3C", F.formatOffsetHex(0x1A2B3CL));
        assertEquals("7FFFFFFFFFFFFFFF", F.formatOffsetHex(Long.MAX_VALUE));
    }

    @Test
    public void formatRowOffsetHexValues() {
        assertEquals("0000", F.formatRowOffsetHex(0L));
        assertEquals("00FF", F.formatRowOffsetHex(255L));
        assertEquals("ABCD", F.formatRowOffsetHex(0xABCDL));
        assertEquals("1ABCD", F.formatRowOffsetHex(0x1ABCDL));
        assertEquals("7FFFFFFFFFFFFFFF", F.formatRowOffsetHex(Long.MAX_VALUE));
    }
}
