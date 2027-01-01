package io.github.abdurazaaqmohammed.re.dart;

import java.io.EOFException;
import java.io.IOException;

/**
 * Reads Dart AOT snapshot binary streams using Dart VM integer encodings.
 */
public final class DartStream {
    private static final int DATA_BITS_PER_BYTE = 7;
    private static final int MAX_UNSIGNED_DATA_PER_BYTE = (1 << DATA_BITS_PER_BYTE) - 1; // 127
    private static final int END_UNSIGNED_BYTE_MARKER = 255 - MAX_UNSIGNED_DATA_PER_BYTE; // 128
    private static final int MAX_SIGNED_DATA_PER_BYTE = 63;
    private static final int END_SIGNED_BYTE_MARKER = 255 - MAX_SIGNED_DATA_PER_BYTE; // 192

    private final byte[] data;
    private int pos;
    private final int end;

    public DartStream(byte[] data, int offset) throws IOException {
        if (data == null) {
            throw new IllegalArgumentException("data is null");
        }
        if (offset < 0 || offset > data.length) {
            throw new IOException("Start offset out of bounds: " + offset + " (len=" + data.length + ")");
        }
        this.data = data;
        this.pos = offset;
        this.end = data.length;
    }

    public int position() {
        return pos;
    }

    public void setPosition(int newPos) throws IOException {
        if (newPos < 0 || newPos > end) {
            throw new IOException("Position out of bounds: " + newPos);
        }
        this.pos = newPos;
    }

    public int remaining() {
        return end - pos;
    }

    public int readByte() throws IOException {
        if (pos >= end) {
            throw new EOFException("Unexpected end of Dart snapshot stream at " + pos);
        }
        return data[pos++] & 0xFF;
    }

    public void skip(int n) throws IOException {
        if (n < 0 || n > end - pos) {
            throw new EOFException("Cannot skip " + n + " bytes at " + pos);
        }
        pos += n;
    }

    public byte[] readBytes(int n) throws IOException {
        if (n < 0 || n > end - pos) {
            throw new EOFException("Cannot read " + n + " bytes at " + pos);
        }
        byte[] out = new byte[n];
        System.arraycopy(data, pos, out, 0, n);
        pos += n;
        return out;
    }

    public int readUint16LE() throws IOException {
        if (2 > end - pos) throw new EOFException("EOF reading uint16");
        int v = (data[pos] & 0xFF) | ((data[pos + 1] & 0xFF) << 8);
        pos += 2;
        return v;
    }

    public int readInt32LE() throws IOException {
        if (4 > end - pos) throw new EOFException("EOF reading int32");
        int v = (data[pos] & 0xFF)
                | ((data[pos + 1] & 0xFF) << 8)
                | ((data[pos + 2] & 0xFF) << 16)
                | ((data[pos + 3] & 0xFF) << 24);
        pos += 4;
        return v;
    }

    public long readInt64LE() throws IOException {
        if (8 > end - pos) throw new EOFException("EOF reading int64");
        long v = ((long) data[pos] & 0xFFL)
                | (((long) data[pos + 1] & 0xFFL) << 8)
                | (((long) data[pos + 2] & 0xFFL) << 16)
                | (((long) data[pos + 3] & 0xFFL) << 24)
                | (((long) data[pos + 4] & 0xFFL) << 32)
                | (((long) data[pos + 5] & 0xFFL) << 40)
                | (((long) data[pos + 6] & 0xFFL) << 48)
                | (((long) data[pos + 7] & 0xFFL) << 56);
        pos += 8;
        return v;
    }

    public long readUnsigned() throws IOException {
        return readVarint(END_UNSIGNED_BYTE_MARKER, 56, 0, 127);
    }

    public long readUnsigned64() throws IOException {
        int b = readByte();
        if (b > MAX_UNSIGNED_DATA_PER_BYTE) {
            return b - END_UNSIGNED_BYTE_MARKER;
        }
        long r = 0L;
        int shift = 0;
        while (true) {
            r |= ((long) b) << shift;
            if (shift >= 63) {
                throw new IOException("Dart varint uint64 overrun at " + pos);
            }
            shift += DATA_BITS_PER_BYTE;
            b = readByte();
            if (b > MAX_UNSIGNED_DATA_PER_BYTE) {
                long contrib = b - END_UNSIGNED_BYTE_MARKER;
                if (shift > 63 || (shift == 63 && contrib > 1)) {
                    throw new IOException("Dart varint uint64 overrun at " + pos);
                }
                r |= contrib << shift;
                return r;
            }
        }
    }

    public int readTagged16() throws IOException {
        return (int) readVarint(END_SIGNED_BYTE_MARKER, 14, -2, 1);
    }

    public int readTagged32() throws IOException {
        return (int) readVarint(END_SIGNED_BYTE_MARKER, 28, -8, 7);
    }

    public long readTagged64() throws IOException {
        return readVarint(END_SIGNED_BYTE_MARKER, 63, -1, 0);
    }

    public long readRefId() throws IOException {
        long result = 0L;
        for (int i = 0; i < 4; i++) {
            if (pos >= end) {
                throw new EOFException("EOF reading refId at " + pos);
            }
            byte b = data[pos++];
            result = b + (result << 7);
            if (b < 0) {
                return result + 128L;
            }
        }
        throw new IOException("Dart refId overrun at " + pos);
    }

    public int readRef(boolean unsigned) throws IOException {
        if (unsigned) {
            return (int) readUnsigned();
        }
        return (int) readRefId();
    }

    private long readVarint(int endMarker, int maxShift, long finalMin, long finalMax) throws IOException {
        int b = readByte();
        if (b > MAX_UNSIGNED_DATA_PER_BYTE) {
            return b - endMarker;
        }
        long r = 0L;
        int shift = 0;
        while (true) {
            r |= ((long) b) << shift;
            if (shift >= maxShift) {
                throw new IOException("Dart varint overrun at " + pos);
            }
            shift += DATA_BITS_PER_BYTE;
            b = readByte();
            if (b > MAX_UNSIGNED_DATA_PER_BYTE) {
                long contrib = b - endMarker;
                if (shift > maxShift || (shift == maxShift && (contrib < finalMin || contrib > finalMax))) {
                    throw new IOException("Dart varint overrun at " + pos);
                }
                r |= contrib << shift;
                return r;
            }
        }
    }
}
