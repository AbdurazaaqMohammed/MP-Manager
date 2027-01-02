package io.github.abdurazaaqmohammed.util.image;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import io.github.abdu.util.image.ImageContainerNormalizer;

public class ImageContainerNormalizerTest {

    private static byte[] riff(byte[]... chunks) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write('R');
        out.write('I');
        out.write('F');
        out.write('F');
        int payload = 4;
        for (byte[] c : chunks) payload += c.length;
        writeLe32(out, payload);
        out.write('W');
        out.write('E');
        out.write('B');
        out.write('P');
        for (byte[] c : chunks) out.write(c, 0, c.length);
        return out.toByteArray();
    }

    private static byte[] chunk(String fourcc, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] id = fourcc.getBytes(StandardCharsets.US_ASCII);
        out.write(id, 0, 4);
        writeLe32(out, data.length);
        out.write(data, 0, data.length);
        if ((data.length & 1) != 0) out.write(0);
        return out.toByteArray();
    }

    private static byte[] chunkNoPad(String fourcc, byte[] data) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] id = fourcc.getBytes(StandardCharsets.US_ASCII);
        out.write(id, 0, 4);
        writeLe32(out, data.length);
        out.write(data, 0, data.length);
        return out.toByteArray();
    }

    private static void writeLe32(ByteArrayOutputStream out, int v) {
        out.write(v);
        out.write(v >>> 8);
        out.write(v >>> 16);
        out.write(v >>> 24);
    }

    private static int le32(byte[] d, int off) {
        return (d[off] & 0xFF) | ((d[off + 1] & 0xFF) << 8)
                | ((d[off + 2] & 0xFF) << 16) | ((d[off + 3] & 0xFF) << 24);
    }

    private static byte[] fakeVp8(int len) {
        byte[] b = new byte[len];
        for (int i = 0; i < len; i++) b[i] = (byte) (i * 7 + 1);
        return b;
    }

    private static byte[] rawVp8Keyframe(int width, int height, int bodyLen) {
        byte[] raw = new byte[10 + bodyLen];
        raw[0] = 0; // key frame, version 0
        raw[1] = 1;
        raw[2] = 0;
        raw[3] = (byte) 0x9D;
        raw[4] = 0x01;
        raw[5] = 0x2A;
        raw[6] = (byte) (width & 0xFF);
        raw[7] = (byte) ((width >> 8) & 0x3F);
        raw[8] = (byte) (height & 0xFF);
        raw[9] = (byte) ((height >> 8) & 0x3F);
        for (int i = 10; i < raw.length; i++) raw[i] = (byte) (i * 13 + 3);
        return raw;
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    @Test
    public void isWebpDetectsContainerAndRawVp8l() {
        assertTrue(ImageContainerNormalizer.isWebP(
                riff(chunk("VP8 ", fakeVp8(8)))));
        assertTrue(ImageContainerNormalizer.isWebP(new byte[]{(byte) 0x2F, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13}));
        assertFalse(ImageContainerNormalizer.isWebP("not webp".getBytes(StandardCharsets.US_ASCII)));
        assertFalse(ImageContainerNormalizer.isWebP(null));
    }

    @Test
    public void repairsWrongRiffSize() {
        byte[] data = riff(chunk("VP8 ", fakeVp8(10)));
        data[4] = 0;
        data[5] = 0;
        data[6] = 0;
        data[7] = 0;
        byte[] fixed = ImageContainerNormalizer.normalize(data);
        assertNotSame(data, fixed);
        assertEquals(fixed.length - 8, le32(fixed, 4));
        assertArrayEquals(chunk("VP8 ", fakeVp8(10)),
                java.util.Arrays.copyOfRange(fixed, 12, fixed.length));
    }

    @Test
    public void repairsMissingOddChunkPadding() {
        byte[] raw = riff(chunkNoPad("VP8L", fakeVp8(5)));
        byte[] fixed = ImageContainerNormalizer.normalize(raw);
        assertEquals(raw.length + 1, fixed.length);
        assertEquals(0, fixed[fixed.length - 1]);
        assertEquals(fixed.length - 8, le32(fixed, 4));
        assertEquals("VP8L", new String(fixed, 12, 4, StandardCharsets.US_ASCII));
        assertEquals(5, le32(fixed, 16));
    }

    @Test
    public void clampsTruncatedChunkAndKeepsRiffConsistent() {
        byte[] data = riff(chunk("VP8 ", fakeVp8(12)));
        // Change chunk size to a huge number.
        data[16] = (byte) 0xFF;
        data[17] = (byte) 0xFF;
        data[18] = (byte) 0xFF;
        data[19] = 0x7F;
        byte[] fixed = ImageContainerNormalizer.normalize(data);
        assertEquals(fixed.length - 8, le32(fixed, 4));
        assertEquals(12, le32(fixed, 16));
        assertArrayEquals(fakeVp8(12),
                java.util.Arrays.copyOfRange(fixed, 20, fixed.length));
    }

    @Test
    public void stripsMetadataChunksForDecoderFallback() {
        byte[] image = riff(
                chunk("VP8X", new byte[10]),
                chunk("EXIF", fakeVp8(7)),
                chunk("XMP ", fakeVp8(9)),
                chunk("VP8 ", fakeVp8(11)));
        byte[] stripped = ImageContainerNormalizer.stripMetadata(image);
        assertTrue(ImageContainerNormalizer.isWebP(stripped));
        assertEquals(stripped.length - 8, le32(stripped, 4));
        assertEquals("VP8X", new String(stripped, 12, 4, StandardCharsets.US_ASCII));
        assertEquals("VP8 ", new String(stripped, 30, 4, StandardCharsets.US_ASCII));
        assertFalse(new String(stripped, StandardCharsets.ISO_8859_1).contains("EXIF"));
        assertFalse(new String(stripped, StandardCharsets.ISO_8859_1).contains("XMP "));
    }

    @Test
    public void wrapsRawVp8lBitstream() {
        byte[] raw = new byte[20];
        raw[0] = 0x2F;
        for (int i = 1; i < raw.length; i++) raw[i] = (byte) i;
        byte[] wrapped = ImageContainerNormalizer.normalize(raw);
        assertTrue(ImageContainerNormalizer.isWebP(wrapped));
        assertEquals("RIFF", new String(wrapped, 0, 4, StandardCharsets.US_ASCII));
        assertEquals("WEBP", new String(wrapped, 8, 4, StandardCharsets.US_ASCII));
        assertEquals("VP8L", new String(wrapped, 12, 4, StandardCharsets.US_ASCII));
        assertEquals(raw.length, le32(wrapped, 16));
        assertArrayEquals(raw, java.util.Arrays.copyOfRange(wrapped, 20, 20 + raw.length));
    }

    @Test
    public void nonWebpInputReturnsSameInstance() {
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4};
        assertSame(png, ImageContainerNormalizer.normalize(png));
        assertSame(png, ImageContainerNormalizer.stripMetadata(png));
    }

    @Test
    public void rejectsInvalidRawVp8lHeader() {
        byte[] badVersion = new byte[16];
        badVersion[0] = 0x2F;
        badVersion[4] = 0x20; // version bits 29..31 = 1
        assertFalse(ImageContainerNormalizer.isWebP(badVersion));
        assertSame(badVersion, ImageContainerNormalizer.normalize(badVersion));
        assertSame(badVersion, ImageContainerNormalizer.stripMetadata(badVersion));

        byte[] tooShort = new byte[]{0x2F, 1, 2, 3};
        assertFalse(ImageContainerNormalizer.isWebP(tooShort));
        assertSame(tooShort, ImageContainerNormalizer.normalize(tooShort));
    }

    @Test
    public void wrapsRawVp8Keyframe() {
        byte[] raw = rawVp8Keyframe(4, 3, 6);
        assertTrue(ImageContainerNormalizer.isWebP(raw));
        byte[] wrapped = ImageContainerNormalizer.normalize(raw);
        assertNotSame(raw, wrapped);
        assertEquals("RIFF", new String(wrapped, 0, 4, StandardCharsets.US_ASCII));
        assertEquals("WEBP", new String(wrapped, 8, 4, StandardCharsets.US_ASCII));
        assertEquals("VP8 ", new String(wrapped, 12, 4, StandardCharsets.US_ASCII));
        assertEquals(raw.length, le32(wrapped, 16));
        assertEquals(wrapped.length - 8, le32(wrapped, 4));
        assertArrayEquals(raw, java.util.Arrays.copyOfRange(wrapped, 20, 20 + raw.length));
        assertArrayEquals(wrapped, ImageContainerNormalizer.stripMetadata(raw));
    }

    @Test
    public void rejectsInvalidRawVp8Streams() {
        byte[] interFrame = rawVp8Keyframe(4, 3, 2);
        interFrame[0] = 1;
        assertFalse(ImageContainerNormalizer.isWebP(interFrame));
        assertSame(interFrame, ImageContainerNormalizer.normalize(interFrame));

        byte[] badStartCode = rawVp8Keyframe(4, 3, 2);
        badStartCode[3] = 0;
        assertFalse(ImageContainerNormalizer.isWebP(badStartCode));

        byte[] zeroWidth = rawVp8Keyframe(0, 3, 2);
        assertFalse(ImageContainerNormalizer.isWebP(zeroWidth));
        assertSame(zeroWidth, ImageContainerNormalizer.normalize(zeroWidth));
    }

    @Test
    public void repairsWrongRiffMagicWhenChunksExist() {
        byte[] original = riff(chunk("VP8 ", fakeVp8(10)));
        byte[] damaged = original.clone();
        damaged[0] = 'X';
        damaged[1] = 'X';
        damaged[2] = 'X';
        damaged[3] = 'X';
        assertTrue(ImageContainerNormalizer.isWebP(damaged));
        byte[] fixed = ImageContainerNormalizer.normalize(damaged);
        assertNotSame(damaged, fixed);
        assertArrayEquals(original, fixed);

        byte[] fake = new byte[24];
        fake[8] = 'W';
        fake[9] = 'E';
        fake[10] = 'B';
        fake[11] = 'P';
        assertFalse(ImageContainerNormalizer.isWebP(fake));
        assertSame(fake, ImageContainerNormalizer.normalize(fake));
    }

    @Test
    public void ignoresTrailingGarbageAndUnknownChunks() {
        byte[] valid = riff(chunk("VP8 ", fakeVp8(10)));
        byte[] withGarbage = concat(valid, "garbage-trailing".getBytes(StandardCharsets.US_ASCII));
        assertArrayEquals(valid, ImageContainerNormalizer.normalize(withGarbage));

        byte[] withUnknown = riff(
                chunk("JUNK", fakeVp8(4)),
                chunk("VP8 ", fakeVp8(8)));
        byte[] expected = riff(chunk("VP8 ", fakeVp8(8)));
        assertArrayEquals(expected, ImageContainerNormalizer.normalize(withUnknown));
    }

    @Test
    public void clearsVp8xMetadataFlagsWhenStripping() {
        byte[] vp8x = new byte[10];
        vp8x[0] = (byte) (0x10 | 0x08 | 0x04 | 0x02 | 0x20);
        byte[] image = riff(
                chunk("VP8X", vp8x),
                chunk("ICCP", fakeVp8(6)),
                chunk("EXIF", fakeVp8(7)),
                chunk("XMP ", fakeVp8(9)),
                chunk("VP8 ", fakeVp8(11)));
        byte[] stripped = ImageContainerNormalizer.stripMetadata(image);
        assertEquals(stripped.length - 8, le32(stripped, 4));
        assertEquals("VP8X", new String(stripped, 12, 4, StandardCharsets.US_ASCII));
        assertEquals((byte) (0x10 | 0x02), stripped[20]);
        assertEquals("VP8 ", new String(stripped, 30, 4, StandardCharsets.US_ASCII));
        String text = new String(stripped, StandardCharsets.ISO_8859_1);
        assertFalse(text.contains("ICCP"));
        assertFalse(text.contains("EXIF"));
        assertFalse(text.contains("XMP "));
    }

    @Test
    public void canonicalContainerAndEmptyHeaderStayUnchanged() {
        byte[] valid = riff(chunk("VP8 ", fakeVp8(10)));
        assertSame(valid, ImageContainerNormalizer.normalize(valid));
        assertSame(valid, ImageContainerNormalizer.stripMetadata(valid));

        byte[] empty = riff();
        assertTrue(ImageContainerNormalizer.isWebP(empty));
        assertSame(empty, ImageContainerNormalizer.normalize(empty));
        assertSame(empty, ImageContainerNormalizer.stripMetadata(empty));
    }
}
