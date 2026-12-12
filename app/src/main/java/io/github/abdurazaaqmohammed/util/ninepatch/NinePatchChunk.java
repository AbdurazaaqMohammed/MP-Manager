package io.github.abdurazaaqmohammed.util.ninepatch;

import java.io.IOException;
import java.util.Arrays;

/**
 * The {@code npTc} payload of a compiled nine-patch PNG.
 *
 * <p>Two layouts exist. The legacy one is a bare header followed by the
 * arrays; the one written by modern {@code aapt}/{@code aapt2} has a 32-byte
 * fixed prefix so padding travels with the chunk:
 *
 * <pre>
 * legacy (aapt before padding support):
 *   byte wasDeserialized
 *   byte numXDivs
 *   byte numYDivs
 *   byte numColors
 *   int[] xDivs
 *   int[] yDivs
 *   int[] colors
 *
 * modern (32-byte prefix, offsets are little-endian, arrays big-endian):
 *   byte[4]  wasDeserialized, numXDivs, numYDivs, numColors
 *   int32    xDivsOffset      (little-endian, ignored by readers)
 *   int32    yDivsOffset      (little-endian, ignored by readers)
 *   int32    paddingLeft      (big-endian)
 *   int32    paddingRight
 *   int32    paddingTop
 *   int32    paddingBottom
 *   int32    colorsOffset     (little-endian, ignored by readers)
 *   int[]    xDivs, yDivs, colors  (big-endian)
 * </pre>
 *
 * <p>Divs pair up in order: index 0..1 form the first stretch region, 2..3 the
 * second, and so on. An odd div count cannot describe a region and is
 * rejected. The padding ints and color array are preserved verbatim so a save
 * does not silently drop content-box data written by {@code aapt}.
 *
 * <p>Instances are immutable snapshots; edit through the {@code with*}
 * methods and write the result back with {@link NinePatchPng}.
 */
public final class NinePatchChunk {

    /** Maximum div count per axis that fits the unsigned count byte. */
    public static final int MAX_DIVS = 255;

    /** Fixed prefix of the modern layout, before the arrays. */
    static final int MODERN_PREFIX = 32;

    private final boolean wasDeserialized;
    private final boolean modernLayout;
    private final int[] xDivs;
    private final int[] yDivs;
    private final int[] colors;
    private final int[] padding;

    NinePatchChunk(boolean wasDeserialized, boolean modernLayout,
                   int[] xDivs, int[] yDivs, int[] colors, int[] padding) {
        this.wasDeserialized = wasDeserialized;
        this.modernLayout = modernLayout;
        this.xDivs = xDivs;
        this.yDivs = yDivs;
        this.colors = colors;
        this.padding = padding;
    }

    /**
     * Parses a chunk payload in either layout.
     *
     * @throws IOException when the header or a count does not match the payload
     *                     length, or an axis has an odd div count
     */
    public static NinePatchChunk parse(byte[] payload) throws IOException {
        if (payload == null || payload.length < 4)
            throw new IOException("Nine-patch chunk is shorter than its header");
        int numX = payload[1] & 0xFF;
        int numY = payload[2] & 0xFF;
        int numColors = payload[3] & 0xFF;
        if ((numX & 1) != 0) throw new IOException("Nine-patch x div count is odd: " + numX);
        if ((numY & 1) != 0) throw new IOException("Nine-patch y div count is odd: " + numY);
        int arrayBytes = 4 * (numX + numY + numColors);
        int legacyLength = 4 + arrayBytes;
        int modernLength = MODERN_PREFIX + arrayBytes;

        boolean modern;
        int offset;
        int[] padding;
        if (payload.length == modernLength) {
            modern = true;
            padding = new int[]{
                    readInt(payload, 12), readInt(payload, 16),
                    readInt(payload, 20), readInt(payload, 24)
            };
            offset = MODERN_PREFIX;
        } else if (payload.length == legacyLength) {
            modern = false;
            padding = new int[4];
            offset = 4;
        } else {
            throw new IOException("Nine-patch chunk length " + payload.length
                    + " does not match header counts (expected " + legacyLength
                    + " legacy or " + modernLength + " modern)");
        }

        int[] xDivs = new int[numX];
        int[] yDivs = new int[numY];
        int[] colors = new int[numColors];
        for (int i = 0; i < numX; i++, offset += 4) xDivs[i] = readInt(payload, offset);
        for (int i = 0; i < numY; i++, offset += 4) yDivs[i] = readInt(payload, offset);
        for (int i = 0; i < numColors; i++, offset += 4) colors[i] = readInt(payload, offset);
        return new NinePatchChunk((payload[0] & 0xFF) != 0, modern, xDivs, yDivs, colors, padding);
    }

    /** Serializes the chunk in the layout it was parsed from. */
    public byte[] encode() {
        int prefix = modernLayout ? MODERN_PREFIX : 4;
        byte[] out = new byte[prefix + 4 * (xDivs.length + yDivs.length + colors.length)];
        out[0] = (byte) (wasDeserialized ? 1 : 0);
        out[1] = (byte) xDivs.length;
        out[2] = (byte) yDivs.length;
        out[3] = (byte) colors.length;
        int offset;
        if (modernLayout) {
            // Readers skip these offsets; write the same values aapt2 does.
            writeIntLe(out, 4, MODERN_PREFIX);
            writeIntLe(out, 8, MODERN_PREFIX + 4 * xDivs.length);
            writeInt(out, 12, padding[0]);
            writeInt(out, 16, padding[1]);
            writeInt(out, 20, padding[2]);
            writeInt(out, 24, padding[3]);
            writeIntLe(out, 28, MODERN_PREFIX + 4 * (xDivs.length + yDivs.length));
            offset = MODERN_PREFIX;
        } else {
            offset = 4;
        }
        for (int value : xDivs) {
            writeInt(out, offset, value);
            offset += 4;
        }
        for (int value : yDivs) {
            writeInt(out, offset, value);
            offset += 4;
        }
        for (int value : colors) {
            writeInt(out, offset, value);
            offset += 4;
        }
        return out;
    }

    public boolean wasDeserialized() {
        return wasDeserialized;
    }

    /** True when this chunk uses the 32-byte prefix that carries padding. */
    public boolean hasPaddingBlock() {
        return modernLayout;
    }

    /** X divs, stitched into {@code [start, end]} pairs by the caller. */
    public int[] xDivs() {
        return xDivs.clone();
    }

    /** Y divs, stitched into {@code [start, end]} pairs by the caller. */
    public int[] yDivs() {
        return yDivs.clone();
    }

    /** Color components written by {@code aapt}; empty for hand-made chunks. */
    public int[] colors() {
        return colors.clone();
    }

    /** Content box as {@code [left, right, top, bottom]}; zeros in legacy chunks. */
    public int[] padding() {
        return padding.clone();
    }

    public boolean hasStretchRegions() {
        return xDivs.length > 0 || yDivs.length > 0;
    }

    /**
     * Replaces the x divs. Values are sorted; duplicate values and an odd count
     * are rejected because a region needs both edges.
     *
     * @throws IllegalArgumentException when a value is negative, duplicated, or the count is odd
     */
    public NinePatchChunk withXDivs(int[] divs) {
        return new NinePatchChunk(wasDeserialized, modernLayout,
                normalize("x", divs), yDivs, colors, padding);
    }

    /** Same as {@link #withXDivs(int[])} for the y axis. */
    public NinePatchChunk withYDivs(int[] divs) {
        return new NinePatchChunk(wasDeserialized, modernLayout,
                xDivs, normalize("y", divs), colors, padding);
    }

    /**
     * Replaces the content box, in {@code [left, right, top, bottom]} order.
     *
     * <p>Legacy payloads have nowhere to store padding. Asking for an all-zero
     * box keeps the legacy layout untouched; asking for any non-zero value
     * promotes the chunk to the modern layout so the padding has a home.
     *
     * @throws IllegalArgumentException when a value is negative
     */
    public NinePatchChunk withPadding(int left, int right, int top, int bottom) {
        if (left < 0 || right < 0 || top < 0 || bottom < 0)
            throw new IllegalArgumentException("Nine-patch padding must not be negative");
        int[] updated = new int[]{left, right, top, bottom};
        if (Arrays.equals(updated, padding)) return this;
        if (!modernLayout && left == 0 && right == 0 && top == 0 && bottom == 0) return this;
        return new NinePatchChunk(wasDeserialized, true, xDivs, yDivs, colors, updated);
    }

    /** Stretch regions as pairs; convenient for overlays and editors. */
    public int[][] stretchXRegions() {
        return pairsOf(xDivs);
    }

    /** Stretch regions as pairs; convenient for overlays and editors. */
    public int[][] stretchYRegions() {
        return pairsOf(yDivs);
    }

    private static int[][] pairsOf(int[] divs) {
        int[][] regions = new int[divs.length / 2][2];
        for (int i = 0; i < regions.length; i++) {
            regions[i][0] = divs[i * 2];
            regions[i][1] = divs[i * 2 + 1];
        }
        return regions;
    }

    private static int[] normalize(String axis, int[] divs) {
        if (divs == null) throw new IllegalArgumentException(axis + " divs must not be null");
        if ((divs.length & 1) != 0)
            throw new IllegalArgumentException("Nine-patch " + axis + " div count must be even, was "
                    + divs.length);
        if (divs.length > MAX_DIVS)
            throw new IllegalArgumentException("Nine-patch " + axis + " div count exceeds "
                    + MAX_DIVS + ": " + divs.length);
        int[] sorted = divs.clone();
        for (int value : sorted) {
            if (value < 0) throw new IllegalArgumentException("Negative nine-patch div: " + value);
        }
        Arrays.sort(sorted);
        for (int i = 1; i < sorted.length; i++) {
            if (sorted[i] == sorted[i - 1])
                throw new IllegalArgumentException("Nine-patch " + axis + " divs contain duplicates");
        }
        return sorted;
    }

    private static int readInt(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 24)
                | ((data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8)
                | (data[offset + 3] & 0xFF);
    }

    private static void writeInt(byte[] data, int offset, int value) {
        data[offset] = (byte) (value >>> 24);
        data[offset + 1] = (byte) (value >>> 16);
        data[offset + 2] = (byte) (value >>> 8);
        data[offset + 3] = (byte) value;
    }

    private static void writeIntLe(byte[] data, int offset, int value) {
        data[offset] = (byte) value;
        data[offset + 1] = (byte) (value >>> 8);
        data[offset + 2] = (byte) (value >>> 16);
        data[offset + 3] = (byte) (value >>> 24);
    }
}
