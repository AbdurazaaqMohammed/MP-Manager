package io.github.abdurazaaqmohammed.ui.editor;

import io.github.abdurazaaqmohammed.ui.editor.hex.HexDataDecoder;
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

    @Test
    public void decodesBigEndianUnsignedAndDoubleValues() {
        int[] bytes = {0x3F, 0xF0, 0, 0, 0, 0, 0, 0};
        HexDataDecoder.DecodedValues v = HexDataDecoder.decode(0L, bytes, true);

        assertEquals("1072693248", v.uint32);
        assertEquals("4607182418800017408", v.uint64);
        assertEquals("1.0", v.float64);
    }

    @Test
    public void formatsHighBitUnsigned64AndRejectsPartial64BitValues() {
        HexDataDecoder.DecodedValues allBits = HexDataDecoder.decode(
                0L, new int[]{0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF}, true);
        assertEquals("18446744073709551615", allBits.uint64);
        assertEquals("-1", allBits.int64);

        HexDataDecoder.DecodedValues partial = HexDataDecoder.decode(
                0L, new int[]{1, 2, 3, 4, 5, 6, 7, -1}, false);
        assertEquals("—", partial.uint64);
        assertEquals("—", partial.float64);
    }

    @Test
    public void decodesLittleEndianDoubleAndUnsigned32Boundary() {
        HexDataDecoder.DecodedValues one = HexDataDecoder.decode(
                0L, new int[]{0, 0, 0, 0, 0, 0, 0xF0, 0x3F}, false);
        assertEquals("1.0", one.float64);
        assertEquals("4607182418800017408", one.uint64);

        HexDataDecoder.DecodedValues highBits = HexDataDecoder.decode(
                0L, new int[]{0xFF, 0xFF, 0xFF, 0xFF}, false);
        assertEquals("-1", highBits.int8);
        assertEquals("255", highBits.uint8);
        assertEquals("-1", highBits.int16);
        assertEquals("65535", highBits.uint16);
        assertEquals("-1", highBits.int32);
        assertEquals("4294967295", highBits.uint32);
        assertEquals("—", highBits.int64);
        assertEquals("—", highBits.float64);
    }

    @Test
    public void handlesNullAndEmptyInputAtEof() {
        for (int[] bytes : new int[][]{null, new int[0]}) {
            HexDataDecoder.DecodedValues v = HexDataDecoder.decode(-1L, bytes, false);
            assertTrue(v.offsetHexAndDec.startsWith("0x00000000 (0)"));
            assertEquals("—", v.uint8);
            assertEquals("—", v.int16);
            assertEquals("—", v.uint32);
            assertEquals("—", v.int64);
            assertEquals("—", v.float32);
            assertEquals("—", v.float64);
            assertEquals("—", v.binary8);
            assertEquals("—", v.ascii);
        }
    }
}
