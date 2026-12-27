package io.github.abdurazaaqmohammed.domain.editor.so;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

/** Pure JVM tests for SoHexCodec. */
public class SoHexCodecTest {

    @Test
    public void parseHexBytesHandlesPlainAndWhitespace() {
        byte[] expected = {(byte) 0xDE, (byte) 0xAD, (byte) 0xBE, (byte) 0xEF};
        assertArrayEquals(expected, SoHexCodec.parseHexBytes("DEADBEEF"));
        assertArrayEquals(expected, SoHexCodec.parseHexBytes("de ad\nbe\t ef"));
    }

    @Test
    public void parseHexBytesHandlesPrefixAndMixedCase() {
        assertArrayEquals(new byte[]{(byte) 0xDE, (byte) 0xAD},
                SoHexCodec.parseHexBytes("0xDeAd"));
        assertArrayEquals(new byte[]{(byte) 0xBE, (byte) 0xEF},
                SoHexCodec.parseHexBytes("0XBEEF"));
        assertArrayEquals(new byte[]{0x00, 0x7F},
                SoHexCodec.parseHexBytes("  0x00 7F  "));
    }

    @Test
    public void parseHexBytesRejectsOddLength() {
        assertIllegalHex("abc");
        assertIllegalHex("0x1");
        assertIllegalHex("12345");
    }

    @Test
    public void parseHexBytesRejectsInvalidCharactersAndEmptyInput() {
        assertIllegalHex(null);
        assertIllegalHex("");
        assertIllegalHex("   ");
        assertIllegalHex("0x");
        assertIllegalHex("GG");
        assertIllegalHex("12G4");
        assertIllegalHex("12-4");
        assertIllegalHex("0xZZ");
    }

    @Test
    public void toHexFormatsUppercaseSpaceSeparatedPairs() {
        assertEquals("0A FF 00", SoHexCodec.toHex(new byte[]{0x0A, (byte) 0xFF, 0x00}));
        assertEquals("", SoHexCodec.toHex(new byte[0]));
        assertEquals("", SoHexCodec.toHex(null));
    }

    @Test
    public void formatHexPreviewFormatsTruncatesAndValidatesBounds() {
        byte[] data = {(byte) 0xAB, 0x01, 0x02};
        assertEquals("AB 01 02", SoHexCodec.formatHexPreview(data, 8));
        assertEquals("AB 01 …", SoHexCodec.formatHexPreview(data, 2));
        assertEquals("(none)", SoHexCodec.formatHexPreview(new byte[0], 8));
        assertEquals("(none)", SoHexCodec.formatHexPreview(null, 8));
        try {
            SoHexCodec.formatHexPreview(data, -1);
            fail("Negative maxBytes must throw");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    @Test
    public void indexOfBytesMatchesAndRejectsOutOfRangeStarts() {
        byte[] haystack = "ababab".getBytes(StandardCharsets.US_ASCII);
        byte[] ab = "ab".getBytes(StandardCharsets.US_ASCII);
        assertEquals(0, SoHexCodec.indexOfBytes(haystack, ab, 0));
        assertEquals(2, SoHexCodec.indexOfBytes(haystack, ab, 1));
        assertEquals(4, SoHexCodec.indexOfBytes(haystack, ab, 3));
        assertEquals(-1, SoHexCodec.indexOfBytes(haystack, ab, 5));
        assertEquals(-1, SoHexCodec.indexOfBytes(haystack, ab, -1));
        assertEquals(-1, SoHexCodec.indexOfBytes(haystack, ab, 99));
        assertEquals(-1, SoHexCodec.indexOfBytes(haystack, new byte[0], 0));
        assertEquals(-1, SoHexCodec.indexOfBytes("hi".getBytes(StandardCharsets.US_ASCII),
                "hello".getBytes(StandardCharsets.US_ASCII), 0));
        assertEquals(-1, SoHexCodec.indexOfBytes(null, ab, 0));
        assertEquals(-1, SoHexCodec.indexOfBytes(haystack, null, 0));
    }

    private static void assertIllegalHex(String raw) {
        try {
            SoHexCodec.parseHexBytes(raw);
            fail("Expected IllegalArgumentException for: " + raw);
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }
}
