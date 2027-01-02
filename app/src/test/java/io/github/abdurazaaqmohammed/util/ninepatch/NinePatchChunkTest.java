package io.github.abdurazaaqmohammed.util.ninepatch;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.zip.CRC32;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import io.github.abdu.util.ninepatch.NinePatchChunk;
import io.github.abdu.util.ninepatch.NinePatchPng;

public class NinePatchChunkTest {

    @Rule
    public final TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void encodeAndParseRoundTrip() throws Exception {
        byte[] payload = NinePatchChunk.parse(payload(1,
                new int[]{1, 30}, new int[]{2, 40}, new int[]{0, 0, 0, 0})).encode();
        NinePatchChunk chunk = NinePatchChunk.parse(payload);

        assertTrue(chunk.wasDeserialized());
        assertArrayEquals(new int[]{1, 30}, chunk.xDivs());
        assertArrayEquals(new int[]{2, 40}, chunk.yDivs());
        assertArrayEquals(new int[]{0, 0, 0, 0}, chunk.colors());
        assertTrue(chunk.hasStretchRegions());
    }

    @Test
    public void regionPairsGroupDivsInOrder() throws Exception {
        NinePatchChunk chunk = NinePatchChunk.parse(payload(0,
                new int[]{1, 10, 20, 30}, new int[]{5, 50}, new int[0]));

        int[][] x = chunk.stretchXRegions();
        assertEquals(2, x.length);
        assertArrayEquals(new int[]{1, 10}, x[0]);
        assertArrayEquals(new int[]{20, 30}, x[1]);
        assertArrayEquals(new int[]{5, 50}, chunk.stretchYRegions()[0]);
        assertArrayEquals(new int[0], chunk.colors());
    }

    @Test
    public void lengthMismatchAndOddCountsAreRejected() throws Exception {
        assertThrows(IOException.class, () -> NinePatchChunk.parse(new byte[]{0, 1, 0, 0}));
        assertThrows(IOException.class, () -> NinePatchChunk.parse(
                new byte[]{0, 1, 0, 0, 0, 0, 0, 1}));
        assertThrows(IOException.class, () -> NinePatchChunk.parse(
                payload(0, new int[]{1}, new int[]{2, 3}, new int[0])));
        assertThrows(IOException.class, () -> NinePatchChunk.parse(
                payload(0, new int[]{1, 2}, new int[]{3}, new int[0])));
        assertThrows(IOException.class, () -> NinePatchChunk.parse(new byte[3]));
        NinePatchChunk empty = NinePatchChunk.parse(new byte[]{0, 0, 0, 0});
        assertFalse(empty.hasStretchRegions());
    }

    @Test
    public void withDivsSortsAndRejectsBadInput() throws Exception {
        NinePatchChunk chunk = NinePatchChunk.parse(payload(0,
                new int[]{10, 20}, new int[]{1, 2}, new int[0]));

        assertArrayEquals(new int[]{2, 5, 8, 9}, chunk.withXDivs(new int[]{8, 2, 9, 5}).xDivs());
        assertArrayEquals(new int[]{1, 2}, chunk.yDivs());

        assertThrows(IllegalArgumentException.class, () -> chunk.withXDivs(new int[]{1}));
        assertThrows(IllegalArgumentException.class, () -> chunk.withXDivs(new int[]{1, 1}));
        assertThrows(IllegalArgumentException.class, () -> chunk.withYDivs(new int[]{-1, 2}));
        assertThrows(IllegalArgumentException.class, () -> chunk.withYDivs(null));
    }

    @Test
    public void withPaddingUpdatesModernChunk() throws Exception {
        NinePatchChunk chunk = NinePatchChunk.parse(REAL_AAPT_PAYLOAD.clone());
        NinePatchChunk padded = chunk.withPadding(3, 4, 5, 6);

        assertTrue(padded.hasPaddingBlock());
        assertArrayEquals(new int[]{3, 4, 5, 6}, padded.padding());
        assertArrayEquals(chunk.xDivs(), padded.xDivs());
        assertArrayEquals(chunk.yDivs(), padded.yDivs());
        assertArrayEquals(chunk.colors(), padded.colors());

        NinePatchChunk reread = NinePatchChunk.parse(padded.encode());
        assertArrayEquals(new int[]{3, 4, 5, 6}, reread.padding());
    }

    @Test
    public void withPaddingPromotesLegacyChunkOnlyWhenNeeded() throws Exception {
        NinePatchChunk legacy = NinePatchChunk.parse(payload(0,
                new int[]{2, 8}, new int[]{3, 9}, new int[0]));

        assertSame(legacy, legacy.withPadding(0, 0, 0, 0));

        NinePatchChunk promoted = legacy.withPadding(1, 2, 3, 4);
        assertTrue(promoted.hasPaddingBlock());
        assertArrayEquals(new int[]{1, 2, 3, 4}, promoted.padding());
        assertArrayEquals(new int[]{2, 8}, promoted.xDivs());
        assertArrayEquals(new int[]{3, 9}, promoted.yDivs());

        NinePatchChunk reread = NinePatchChunk.parse(promoted.encode());
        assertTrue(reread.hasPaddingBlock());
        assertArrayEquals(new int[]{1, 2, 3, 4}, reread.padding());
    }

    @Test
    public void withPaddingRejectsNegativeValues() throws Exception {
        NinePatchChunk chunk = NinePatchChunk.parse(REAL_AAPT_PAYLOAD.clone());
        assertThrows(IllegalArgumentException.class, () -> chunk.withPadding(-1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> chunk.withPadding(0, -1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> chunk.withPadding(0, 0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> chunk.withPadding(0, 0, 0, -1));
    }

    @Test
    public void chunkOfFindsChunkAmongOthers() throws Exception {
        NinePatchChunk chunk = NinePatchChunk.parse(payload(0,
                new int[]{2, 6}, new int[]{3, 7}, new int[0]));
        byte[] png = png(chunk.encode());

        NinePatchChunk found = NinePatchPng.chunkOf(png);
        assertNotNull(found);
        assertArrayEquals(new int[]{2, 6}, found.xDivs());
        assertTrue(NinePatchPng.isNinePatch(png));
        assertTrue(NinePatchPng.isPng(png));
    }

    @Test
    public void chunkOfReturnsNullWithoutNinePatchChunk() throws Exception {
        byte[] plainPng = png(null);
        assertNull(NinePatchPng.chunkOf(plainPng));
        assertFalse(NinePatchPng.isNinePatch(plainPng));
        assertFalse(NinePatchPng.isPng(new byte[]{1, 2, 3, 4, 5, 6, 7, 8}));
        assertThrows(IOException.class, () -> NinePatchPng.chunkOf(new byte[]{1, 2, 3}));
    }

    @Test
    public void streamDetectionMatchesCompletePngs() throws Exception {
        assertDetectorParity(png(REAL_AAPT_PAYLOAD), true);
        assertDetectorParity(png(null), false);
    }

    @Test
    public void streamDetectionRejectsTruncatedNinePatchPayloadAndCrc() throws Exception {
        byte[] png = png(REAL_AAPT_PAYLOAD);
        assertTruncatedChunkRejected(png, 8 + 12 + 13, 12 + REAL_AAPT_PAYLOAD.length);
    }

    @Test
    public void streamDetectionRejectsTruncatedImagePayloadAndCrc() throws Exception {
        byte[] png = png(REAL_AAPT_PAYLOAD);
        assertTruncatedChunkRejected(png, png.length - 12 - 15, 15);
    }

    @Test
    public void streamDetectionRejectsTruncatedIend() throws Exception {
        byte[] png = png(REAL_AAPT_PAYLOAD);
        assertTruncatedChunkRejected(png, png.length - 12, 12);
    }

    private void assertTruncatedChunkRejected(byte[] png, int offset, int length) throws Exception {
        for (int retained = 1; retained < length; retained++) {
            assertDetectorParity(Arrays.copyOf(png, offset + retained), false);
        }
    }

    private void assertDetectorParity(byte[] png, boolean expected) throws Exception {
        assertEquals("byte array, length " + png.length, expected, NinePatchPng.isNinePatch(png));
        assertEquals("byte stream, length " + png.length, expected,
                NinePatchPng.isNinePatch(new ByteArrayInputStream(png)));
        ByteArrayInputStream overskip = new ByteArrayInputStream(png) {
            @Override
            public synchronized long skip(long count) {
                super.skip(count);
                return count;
            }
        };
        assertEquals("overskip stream, length " + png.length, expected,
                NinePatchPng.isNinePatch(overskip));
        File file = temporaryFolder.newFile();
        Files.write(file.toPath(), png);
        try (FileInputStream in = new FileInputStream(file)) {
            assertEquals("file stream, length " + png.length, expected, NinePatchPng.isNinePatch(in));
        }
    }

    @Test
    public void rewriteReplacesExistingChunkAndFixesCrc() throws Exception {
        NinePatchChunk before = NinePatchChunk.parse(payload(0,
                new int[]{1, 2}, new int[]{3, 4}, new int[0]));
        NinePatchChunk after = before.withXDivs(new int[]{5, 6});
        byte[] original = png(before.encode());
        byte[] updated = NinePatchPng.rewrite(original, after);

        NinePatchChunk reread = NinePatchPng.chunkOf(updated);
        assertNotNull(reread);
        assertArrayEquals(new int[]{5, 6}, reread.xDivs());
        assertArrayEquals(new int[]{3, 4}, reread.yDivs());
        assertEquals(updated.length, original.length);
        assertChunkCrcValid(updated, "npTc");
    }

    @Test
    public void rewriteInsertsChunkBeforeIend() throws Exception {
        byte[] plain = png(null);
        byte[] updated = NinePatchPng.rewrite(plain, NinePatchChunk.parse(payload(0,
                new int[]{4, 8}, new int[]{5, 9}, new int[0])));

        assertTrue(updated.length > plain.length);
        assertNotNull(NinePatchPng.chunkOf(updated));
        assertEquals("IEND", chunkTypes(updated)[chunkTypes(updated).length - 1]);
        assertChunkCrcValid(updated, "npTc");
        assertChunkCrcValid(updated, "IEND");
    }

    @Test
    public void malformedPngsAreRejectedNotGuessed() throws Exception {
        byte[] truncatedHeader = Arrays.copyOf(png(null), 12);
        assertThrows(IOException.class, () -> NinePatchPng.chunkOf(truncatedHeader));
        assertThrows(IOException.class, () -> NinePatchPng.rewrite(new byte[]{1, 2, 3},
                NinePatchChunk.parse(payload(0, new int[0], new int[0], new int[0]))));

        byte[] noEnd = Arrays.copyOf(png(null), png(null).length - 12);
        assertThrows(IOException.class, () -> NinePatchPng.rewrite(noEnd,
                NinePatchChunk.parse(payload(0, new int[0], new int[0], new int[0]))));
    }

    @Test
    public void parsesRealAaptBytes() throws Exception {
        byte[] payload = REAL_AAPT_PAYLOAD.clone();
        NinePatchChunk chunk = NinePatchChunk.parse(payload);

        assertTrue(chunk.hasPaddingBlock());
        assertArrayEquals(new int[]{18, 21}, chunk.xDivs());
        assertArrayEquals(new int[]{30, 32}, chunk.yDivs());
        assertArrayEquals(new int[]{0, 0, 0, 0, 0, 0, 1, 1, 1}, chunk.colors());
        assertArrayEquals(new int[]{0, 0, 0, 0}, chunk.padding());
        assertArrayEquals(payload, chunk.encode());
    }

    @Test
    public void modernRewriteKeepsPaddingBlock() throws Exception {
        NinePatchChunk chunk = NinePatchChunk.parse(REAL_AAPT_PAYLOAD.clone());
        byte[] png = png(REAL_AAPT_PAYLOAD.clone());
        byte[] updated = NinePatchPng.rewrite(png, chunk.withYDivs(new int[]{10, 12}));

        NinePatchChunk reread = NinePatchPng.chunkOf(updated);
        assertNotNull(reread);
        assertTrue(reread.hasPaddingBlock());
        assertArrayEquals(new int[]{18, 21}, reread.xDivs());
        assertArrayEquals(new int[]{10, 12}, reread.yDivs());
        assertArrayEquals(new int[]{0, 0, 0, 0}, reread.padding());
        assertArrayEquals(new int[]{0, 0, 0, 0, 0, 0, 1, 1, 1}, reread.colors());
        assertChunkCrcValid(updated, "npTc");
    }

    @Test
    public void modernPayloadBuilderMatchesParser() throws Exception {
        byte[] payload = modernPayload(new int[]{5, 9}, new int[]{2, 4},
                new int[]{1, 1, 1, 1, 1, 1, 1, 1, 1}, new int[]{1, 2, 3, 4});
        NinePatchChunk chunk = NinePatchChunk.parse(payload);

        assertTrue(chunk.hasPaddingBlock());
        assertArrayEquals(new int[]{5, 9}, chunk.xDivs());
        assertArrayEquals(new int[]{2, 4}, chunk.yDivs());
        assertArrayEquals(new int[]{1, 2, 3, 4}, chunk.padding());
        assertArrayEquals(payload, chunk.encode());
    }

    private static final byte[] REAL_AAPT_PAYLOAD = {
            0, 2, 2, 9,
            32, 0, 0, 0, 40, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            48, 0, 0, 0,
            0, 0, 0, 18, 0, 0, 0, 21,
            0, 0, 0, 30, 0, 0, 0, 32,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0, 1
    };

    private static byte[] modernPayload(int[] x, int[] y, int[] colors, int[] padding) {
        byte[] out = new byte[32 + 4 * (x.length + y.length + colors.length)];
        out[0] = 0;
        out[1] = (byte) x.length;
        out[2] = (byte) y.length;
        out[3] = (byte) colors.length;
        writeIntLe(out, 4, 32);
        writeIntLe(out, 8, 32 + 4 * x.length);
        writeInt(out, 12, padding[0]);
        writeInt(out, 16, padding[1]);
        writeInt(out, 20, padding[2]);
        writeInt(out, 24, padding[3]);
        writeIntLe(out, 28, 32 + 4 * (x.length + y.length));
        int offset = 32;
        for (int value : x) {
            writeInt(out, offset, value);
            offset += 4;
        }
        for (int value : y) {
            writeInt(out, offset, value);
            offset += 4;
        }
        for (int value : colors) {
            writeInt(out, offset, value);
            offset += 4;
        }
        return out;
    }

    private static void writeIntLe(byte[] out, int offset, int value) {
        out[offset] = (byte) value;
        out[offset + 1] = (byte) (value >>> 8);
        out[offset + 2] = (byte) (value >>> 16);
        out[offset + 3] = (byte) (value >>> 24);
    }

    private static byte[] payload(int wasDeserialized, int[] x, int[] y, int[] colors) {
        byte[] out = new byte[4 + 4 * (x.length + y.length + colors.length)];
        out[0] = (byte) wasDeserialized;
        out[1] = (byte) x.length;
        out[2] = (byte) y.length;
        out[3] = (byte) colors.length;
        int offset = 4;
        for (int value : x) {
            writeInt(out, offset, value);
            offset += 4;
        }
        for (int value : y) {
            writeInt(out, offset, value);
            offset += 4;
        }
        for (int value : colors) {
            writeInt(out, offset, value);
            offset += 4;
        }
        return out;
    }

    private static byte[] png(byte[] ninePatchPayload) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
        writeChunk(out, "IHDR", new byte[13]);
        if (ninePatchPayload != null) writeChunk(out, "npTc", ninePatchPayload);
        writeChunk(out, "IDAT", new byte[]{1, 2, 3});
        writeChunk(out, "IEND", new byte[0]);
        return out.toByteArray();
    }

    private static void writeChunk(ByteArrayOutputStream out, String type, byte[] payload) {
        writeInt(out, payload.length);
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        out.write(typeBytes, 0, typeBytes.length);
        out.write(payload, 0, payload.length);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(payload);
        writeInt(out, (int) crc.getValue());
    }

    private static void writeInt(ByteArrayOutputStream out, int value) {
        out.write(value >>> 24);
        out.write(value >>> 16);
        out.write(value >>> 8);
        out.write(value);
    }

    private static void writeInt(byte[] out, int offset, int value) {
        out[offset] = (byte) (value >>> 24);
        out[offset + 1] = (byte) (value >>> 16);
        out[offset + 2] = (byte) (value >>> 8);
        out[offset + 3] = (byte) value;
    }

    private static String[] chunkTypes(byte[] png) {
        java.util.List<String> types = new java.util.ArrayList<>();
        int offset = 8;
        while (offset + 12 <= png.length) {
            int length = ((png[offset] & 0xFF) << 24) | ((png[offset + 1] & 0xFF) << 16)
                    | ((png[offset + 2] & 0xFF) << 8) | (png[offset + 3] & 0xFF);
            String type = new String(png, offset + 4, 4, StandardCharsets.US_ASCII);
            types.add(type);
            if (type.equals("IEND")) break;
            offset += length + 12;
        }
        return types.toArray(new String[0]);
    }

    private static void assertChunkCrcValid(byte[] png, String wanted) {
        int offset = 8;
        while (offset + 12 <= png.length) {
            int length = ((png[offset] & 0xFF) << 24) | ((png[offset + 1] & 0xFF) << 16)
                    | ((png[offset + 2] & 0xFF) << 8) | (png[offset + 3] & 0xFF);
            String type = new String(png, offset + 4, 4, StandardCharsets.US_ASCII);
            if (type.equals(wanted)) {
                CRC32 crc = new CRC32();
                crc.update(png, offset + 4, 4 + length);
                int expected = ((png[offset + 8 + length] & 0xFF) << 24)
                        | ((png[offset + 9 + length] & 0xFF) << 16)
                        | ((png[offset + 10 + length] & 0xFF) << 8)
                        | (png[offset + 11 + length] & 0xFF);
                assertEquals(wanted + " CRC", (int) crc.getValue(), expected);
                return;
            }
            if (type.equals("IEND")) break;
            offset += length + 12;
        }
        throw new AssertionError("Chunk not found: " + wanted);
    }
}
