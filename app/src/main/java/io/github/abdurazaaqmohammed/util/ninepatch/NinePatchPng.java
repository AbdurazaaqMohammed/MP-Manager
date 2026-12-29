package io.github.abdurazaaqmohammed.util.ninepatch;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/**
 * Reads and rewrites the {@code npTc} chunk of a compiled nine-patch PNG.
 *
 * <p>The PNG is walked chunk by chunk instead of being decoded: nine-patch
 * editing only needs the chunk stream, and this keeps large images out of the
 * heap. Every length is bounds-checked before use, so a truncated or hostile
 * file fails with {@link IOException} instead of an index error.
 *
 * <p>{@link #rewrite(byte[], NinePatchChunk)} replaces an existing {@code npTc}
 * payload or inserts a new chunk before {@code IEND}, recalculating only that
 * chunk's CRC. All other chunks are copied byte-for-byte.
 */
public final class NinePatchPng {

    /** An 8-byte PNG signature begins every file. */
    private static final byte[] SIGNATURE = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private static final String CHUNK_NINE_PATCH = "npTc";
    private static final String CHUNK_END = "IEND";

    private NinePatchPng() {
    }

    /** True when the file starts with the PNG signature. */
    public static boolean isPng(byte[] data) {
        if (data == null || data.length < SIGNATURE.length) return false;
        for (int i = 0; i < SIGNATURE.length; i++) {
            if (data[i] != SIGNATURE[i]) return false;
        }
        return true;
    }

    /** True when the file is a PNG carrying an {@code npTc} chunk. */
    public static boolean isNinePatch(byte[] png) {
        try {
            return chunkOf(png) != null;
        } catch (IOException e) {
            return false;
        }
    }

    /** True when the PNG stream carries a valid {@code npTc} chunk without buffering the image. */
    public static boolean isNinePatch(InputStream in) {
        if (in == null) return false;
        try {
            byte[] header = new byte[SIGNATURE.length];
            readFully(in, header, header.length);
            if (!isPng(header)) return false;
            byte[] chunkHeader = new byte[8];
            byte[] crc = new byte[4];
            NinePatchChunk found = null;
            for (;;) {
                int first = in.read();
                if (first < 0) break;
                chunkHeader[0] = (byte) first;
                readFully(in, chunkHeader, 1, 7);
                int length = readInt(chunkHeader, 0);
                if (length < 0) return false;
                String type = new String(chunkHeader, 4, 4, StandardCharsets.US_ASCII);
                if (CHUNK_NINE_PATCH.equals(type)) {
                    if (length > 16 * 1024 * 1024) return false;
                    byte[] payload = new byte[length];
                    readFully(in, payload, length);
                    found = NinePatchChunk.parse(payload);
                    readFully(in, crc, 4);
                } else {
                    skipFully(in, length + 4L);
                }
                if (CHUNK_END.equals(type)) break;
            }
            return found != null;
        } catch (IOException e) {
            return false;
        }
    }

    private static void readFully(InputStream in, byte[] dst, int len) throws IOException {
        readFully(in, dst, 0, len);
    }

    private static void readFully(InputStream in, byte[] dst, int offset, int len) throws IOException {
        int remaining = len;
        while (remaining > 0) {
            int n = in.read(dst, offset, remaining);
            if (n < 0) throw new EOFException("Truncated PNG stream");
            offset += n;
            remaining -= n;
        }
    }

    private static void skipFully(InputStream in, long count) throws IOException {
        byte[] scratch = null;
        long remaining = count;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped > 0) {
                remaining -= skipped;
            } else {
                if (scratch == null) scratch = new byte[4096];
                int want = (int) Math.min(scratch.length, remaining);
                int read = in.read(scratch, 0, want);
                if (read < 0) throw new EOFException("Truncated PNG chunk");
                remaining -= read;
            }
        }
    }

    /**
     * Returns the parsed nine-patch chunk, or {@code null} for a PNG without one.
     *
     * @throws IOException when the file is not a PNG or a chunk is malformed
     */
    public static NinePatchChunk chunkOf(byte[] png) throws IOException {
        if (!isPng(png)) throw new IOException("Not a PNG file");
        int offset = SIGNATURE.length;
        NinePatchChunk found = null;
        while (offset < png.length) {
            if (offset + 12 > png.length)
                throw new IOException("Truncated PNG chunk header at byte " + offset);
            int length = readInt(png, offset);
            if (length < 0 || length > png.length - offset - 12)
                throw new IOException("PNG chunk length " + length + " exceeds the file");
            String type = new String(png, offset + 4, 4, StandardCharsets.US_ASCII);
            int dataStart = offset + 8;
            if (CHUNK_NINE_PATCH.equals(type)) {
                byte[] payload = new byte[length];
                System.arraycopy(png, dataStart, payload, 0, length);
                found = NinePatchChunk.parse(payload);
            }
            offset = dataStart + length + 4;
            if (CHUNK_END.equals(type)) break;
        }
        return found;
    }

    /**
     * Returns a copy of {@code png} with {@code chunk} as its {@code npTc}
     * payload. An existing chunk is replaced; otherwise one is inserted before
     * {@code IEND}.
     *
     * @throws IOException when the input is not a PNG or has no {@code IEND}
     */
    public static byte[] rewrite(byte[] png, NinePatchChunk chunk) throws IOException {
        if (chunk == null) throw new NullPointerException("chunk");
        if (!isPng(png)) throw new IOException("Not a PNG file");
        byte[] payload = chunk.encode();

        ByteArrayOutputStream out = new ByteArrayOutputStream(png.length + payload.length + 12);
        out.write(png, 0, SIGNATURE.length);
        int offset = SIGNATURE.length;
        boolean replaced = false;
        boolean ended = false;
        while (offset < png.length) {
            if (offset + 12 > png.length)
                throw new IOException("Truncated PNG chunk header at byte " + offset);
            int length = readInt(png, offset);
            if (length < 0 || length > png.length - offset - 12)
                throw new IOException("PNG chunk length " + length + " exceeds the file");
            String type = new String(png, offset + 4, 4, StandardCharsets.US_ASCII);
            if (CHUNK_NINE_PATCH.equals(type)) {
                writeChunk(out, CHUNK_NINE_PATCH, payload);
                replaced = true;
            } else if (CHUNK_END.equals(type) && !replaced) {
                writeChunk(out, CHUNK_NINE_PATCH, payload);
                replaced = true;
                out.write(png, offset, length + 12);
                ended = true;
                break;
            } else {
                out.write(png, offset, length + 12);
                if (CHUNK_END.equals(type)) {
                    ended = true;
                    break;
                }
            }
            offset += length + 12;
        }
        if (!ended) throw new IOException("PNG has no IEND chunk");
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

    private static int readInt(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 24)
                | ((data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8)
                | (data[offset + 3] & 0xFF);
    }
}
