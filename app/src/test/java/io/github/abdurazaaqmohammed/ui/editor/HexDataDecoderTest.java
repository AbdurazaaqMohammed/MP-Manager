package io.github.abdurazaaqmohammed.ui.editor;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HexDataDecoderTest {

    @Test
    public void decodesInt8Int16LeInt32LeFloat32BinaryAndAscii() {
        // 0x41 ('A'), 0x01 -> Int16 LE = 0x0141 = 321
        // IEEE-754 Float32 LE for 1.5f (0x3FC00000) -> bytes: 00 00 C0 3F
        int[] bytes = {0x00, 0x00, 0xC0, 0x3F, 0x41, 0x42, 0x43, 0x44};
        HexDataDecoder.DecodedValues v = HexDataDecoder.decode(0x100L, bytes, false);
        assertTrue(v.offsetHexAndDec.startsWith("0x00000100 (256)"));
        assertEquals("0", v.int8);
        assertEquals("1069547520", v.int32Le); // 0x3FC00000 = 1069547520
        assertEquals("1.5", v.float32);
        assertEquals("00000000", v.binary8);

        int[] asciiBytes = {'M', 'P', '-', 'M', 'a', 'n', 0x0A, 0x00};
        HexDataDecoder.DecodedValues a = HexDataDecoder.decode(0L, asciiBytes, false);
        assertEquals("77", a.int8);
        assertEquals("20557", a.int16Le); // 0x504D = 20557
        assertEquals("01001101", a.binary8);
        assertTrue(a.ascii.startsWith("'M'"));
        assertTrue(a.ascii.contains("MP-Man.."));
    }

    @Test
    public void handlesTruncatedEofBytesCleanly() {
        int[] partial = {0x7F, -1, -1, -1, -1, -1, -1, -1};
        HexDataDecoder.DecodedValues v = HexDataDecoder.decode(10L, partial, true);
        assertEquals("127", v.int8);
        assertEquals("01111111", v.binary8);
        assertEquals("—", v.int16);
        assertEquals("—", v.int16Le);
        assertEquals("—", v.int32);
        assertEquals("—", v.int32Le);
        assertEquals("—", v.float32);
    }
}
