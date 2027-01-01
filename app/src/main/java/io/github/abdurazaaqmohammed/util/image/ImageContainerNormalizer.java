package io.github.abdurazaaqmohammed.util.image;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure Java container repair helpers for malformed image files.
 * It rebuilds a valid RIFF/WEBP container when sizes, padding, or header bytes
 * are wrong. It also strips metadata chunks for a second decode attempt.
 */
public final class ImageContainerNormalizer {

    private static final byte[] RIFF = {'R', 'I', 'F', 'F'};
    private static final byte[] WEBP = {'W', 'E', 'B', 'P'};
    private static final int MAX_CHUNKS = 4096;
    private static final int VP8X_METADATA_FLAGS = 0x20 | 0x08 | 0x04;
    private static final Set<String> IMAGE_CHUNKS = new HashSet<>(Arrays.asList(
            "VP8 ", "VP8L", "VP8X", "ALPH", "ANIM", "ANMF"));
    private static final Set<String> KNOWN_CHUNKS = new HashSet<>(Arrays.asList(
            "VP8 ", "VP8L", "VP8X", "ALPH", "ANIM", "ANMF",
            "ICCP", "EXIF", "XMP "));

    private ImageContainerNormalizer() {
    }

    /**
     * Returns true for a RIFF WebP container, a file with a WEBP signature at
     * offset 8, a raw VP8L bitstream, or a raw VP8 keyframe.
     */
    public static boolean isWebP(byte[] data) {
        if (data == null || data.length < 5) return false;
        if (data.length >= 12 && matches(data, 8, WEBP)) {
            if (matches(data, 0, RIFF) || !parseChunks(data).isEmpty()) return true;
        }
        return isRawVp8l(data) || isRawVp8(data);
    }

    /** Returns a repaired WebP container, or the original array if nothing changed. */
    public static byte[] normalize(byte[] data) {
        if (data == null || data.length == 0) return data;
        if (isRawVp8l(data)) return wrapRaw("VP8L", data);
        if (isRawVp8(data)) return wrapRaw("VP8 ", data);
        if (data.length < 12 || !matches(data, 8, WEBP)) return data;
        List<Chunk> chunks = parseChunks(data);
        if (chunks.isEmpty()) return data;
        byte[] repaired = buildRiff(chunks);
        return Arrays.equals(data, repaired) ? data : repaired;
    }

    /** Returns a WebP container with only image and animation chunks. */
    public static byte[] stripMetadata(byte[] data) {
        if (data == null || data.length == 0) return data;
        if (isRawVp8l(data)) return wrapRaw("VP8L", data);
        if (isRawVp8(data)) return wrapRaw("VP8 ", data);
        if (data.length < 12 || !matches(data, 8, WEBP)) return data;
        List<Chunk> all = parseChunks(data);
        if (all.isEmpty()) return data;
        List<Chunk> kept = new ArrayList<>();
        boolean image = false;
        boolean removed = false;
        for (Chunk chunk : all) {
            if (IMAGE_CHUNKS.contains(chunk.fourcc)) {
                kept.add(chunk);
                if (!"VP8X".equals(chunk.fourcc)) image = true;
            } else {
                removed = true;
            }
        }
        if (!image || !removed) return normalize(data);
        for (Chunk chunk : kept) {
            if ("VP8X".equals(chunk.fourcc) && chunk.data.length >= 1) {
                chunk.data[0] = (byte) (chunk.data[0] & ~VP8X_METADATA_FLAGS);
            }
        }
        byte[] stripped = buildRiff(kept);
        return Arrays.equals(data, stripped) ? data : stripped;
    }

    private static boolean isRawVp8l(byte[] data) {
        if (data == null || data.length < 5 || (data[0] & 0xFF) != 0x2F) return false;
        long header = readLe32(data, 1);
        return ((header >>> 29) & 0x7L) == 0L;
    }

    private static boolean isRawVp8(byte[] data) {
        if (data == null || data.length < 10 || (data[0] & 0x01) != 0) return false;
        if ((data[3] & 0xFF) != 0x9D || (data[4] & 0xFF) != 0x01
                || (data[5] & 0xFF) != 0x2A) return false;
        int width = (data[6] & 0xFF) | ((data[7] & 0x3F) << 8);
        int height = (data[8] & 0xFF) | ((data[9] & 0x3F) << 8);
        return width > 0 && height > 0;
    }

    private static byte[] wrapRaw(String fourcc, byte[] raw) {
        return buildRiff(java.util.Collections.singletonList(new Chunk(fourcc, raw)));
    }

    private static List<Chunk> parseChunks(byte[] data) {
        List<Chunk> chunks = new ArrayList<>();
        int offset = 12;
        int len = data.length;
        int scanned = 0;
        while (offset + 8 <= len && scanned++ < MAX_CHUNKS) {
            String fourcc = new String(data, offset, 4, StandardCharsets.US_ASCII);
            long declared = readLe32(data, offset + 4);
            long available = len - offset - 8L;
            int size = (int) Math.min(declared, available);
            if (size < 0) break;
            if (size > 0 && KNOWN_CHUNKS.contains(fourcc)) {
                byte[] payload = Arrays.copyOfRange(data, offset + 8, offset + 8 + size);
                chunks.add(new Chunk(fourcc, payload));
            }
            long step = 8L + declared + (declared & 1L);
            if (declared > available) break;
            if (step <= 0 || offset + step > len) break;
            offset += (int) step;
        }
        return chunks;
    }

    private static byte[] buildRiff(List<Chunk> chunks) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(RIFF, 0, 4);
        writeLe32(out, 0);
        out.write(WEBP, 0, 4);
        for (Chunk chunk : chunks) {
            byte[] fourcc = chunk.fourcc.getBytes(StandardCharsets.US_ASCII);
            out.write(fourcc, 0, Math.min(4, fourcc.length));
            for (int i = Math.min(4, fourcc.length); i < 4; i++) out.write(0);
            writeLe32(out, chunk.data.length);
            out.write(chunk.data, 0, chunk.data.length);
            if ((chunk.data.length & 1) != 0) out.write(0);
        }
        byte[] result = out.toByteArray();
        int riffSize = result.length - 8;
        result[4] = (byte) riffSize;
        result[5] = (byte) (riffSize >>> 8);
        result[6] = (byte) (riffSize >>> 16);
        result[7] = (byte) (riffSize >>> 24);
        return result;
    }

    private static boolean matches(byte[] data, int offset, byte[] magic) {
        if (data.length < offset + magic.length) return false;
        for (int i = 0; i < magic.length; i++) if (data[offset + i] != magic[i]) return false;
        return true;
    }

    private static long readLe32(byte[] data, int offset) {
        return (data[offset] & 0xFFL)
                | ((data[offset + 1] & 0xFFL) << 8)
                | ((data[offset + 2] & 0xFFL) << 16)
                | ((data[offset + 3] & 0xFFL) << 24);
    }

    private static void writeLe32(ByteArrayOutputStream out, int value) {
        out.write(value);
        out.write(value >>> 8);
        out.write(value >>> 16);
        out.write(value >>> 24);
    }

    private static final class Chunk {
        final String fourcc;
        final byte[] data;

        Chunk(String fourcc, byte[] data) {
            this.fourcc = fourcc;
            this.data = data;
        }
    }
}
