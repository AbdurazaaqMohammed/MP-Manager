package io.github.abdurazaaqmohammed.re.dart;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Parses Dart AOT snapshot data headers and instructions image headers.
 */
public final class DartSnapshotHeader {
    public static final int MAGIC = 0xDCDCF5F5;
    public static final int KIND_FULL_AOT = 3;

    public final long length;
    public final long totalSize;
    public final long kind;
    public final String hash;
    public final String features;
    public final int headerEnd;

    private DartSnapshotHeader(long length, long kind, String hash, String features, int headerEnd) {
        this.length = length;
        this.totalSize = length + 4L;
        this.kind = kind;
        this.hash = hash;
        this.features = features;
        this.headerEnd = headerEnd;
    }

    public static DartSnapshotHeader parse(byte[] data) throws IOException {
        if (data == null || data.length < 0x35) {
            throw new IOException("Snapshot data too short for header");
        }
        int magic = readInt32LE(data, 0);
        if (magic != MAGIC) {
            throw new IOException(String.format("Invalid Dart snapshot magic: 0x%08X", magic));
        }
        long length = readInt64LE(data, 4);
        long kind = readInt64LE(data, 12);
        String hash = new String(data, 20, 32, StandardCharsets.US_ASCII);
        int pos = 52;
        int nul = pos;
        while (nul < data.length && data[nul] != 0) {
            nul++;
        }
        String features = new String(data, pos, nul - pos, StandardCharsets.US_ASCII);
        int headerEnd = (nul < data.length) ? (nul + 1) : nul;
        return new DartSnapshotHeader(length, kind, hash, features, headerEnd);
    }

    public static final class CodeRegion {
        public final long codeOffsetInImage;
        public final long payloadLength;

        public CodeRegion(long codeOffsetInImage, long payloadLength) {
            this.codeOffsetInImage = codeOffsetInImage;
            this.payloadLength = payloadLength;
        }
    }

    public static CodeRegion parseCodeRegion(byte[] imageData, DartProfile profile) throws IOException {
        if (imageData == null || imageData.length < 16) {
            throw new IOException("Instructions image too short");
        }
        long imageSize = readInt64LE(imageData, 0);
        long sectOffset = readInt64LE(imageData, 8);
        long minHeader = profile.imageHeaderSize;
        if (imageSize < minHeader || imageSize > imageData.length) {
            throw new IOException("Invalid instructions image size: " + imageSize);
        }
        if (sectOffset < minHeader || sectOffset >= imageSize) {
            throw new IOException("Invalid InstructionsSection offset: 0x" + Long.toHexString(sectOffset));
        }
        int sectHeaderSize = (profile.instructionsImageLayout == DartProfile.INSTR_IMAGE_SECTION_64) ? 64 : 40;
        if (sectOffset + 40 > imageSize || sectOffset + sectHeaderSize > imageSize) {
            throw new IOException("InstructionsSection header truncated");
        }
        long payloadLen = readInt64LE(imageData, (int) sectOffset + 8);
        long codeStart = sectOffset + sectHeaderSize;
        if (codeStart > imageSize || payloadLen < 0 || payloadLen > imageSize - codeStart) {
            throw new IOException("Instructions payload exceeds image size");
        }
        return new CodeRegion(codeStart, payloadLen);
    }

    private static int readInt32LE(byte[] b, int off) {
        return (b[off] & 0xFF)
                | ((b[off + 1] & 0xFF) << 8)
                | ((b[off + 2] & 0xFF) << 16)
                | ((b[off + 3] & 0xFF) << 24);
    }

    private static long readInt64LE(byte[] b, int off) {
        return ((long) b[off] & 0xFFL)
                | (((long) b[off + 1] & 0xFFL) << 8)
                | (((long) b[off + 2] & 0xFFL) << 16)
                | (((long) b[off + 3] & 0xFFL) << 24)
                | (((long) b[off + 4] & 0xFFL) << 32)
                | (((long) b[off + 5] & 0xFFL) << 40)
                | (((long) b[off + 6] & 0xFFL) << 48)
                | (((long) b[off + 7] & 0xFFL) << 56);
    }
}
