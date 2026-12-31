package io.github.abdurazaaqmohammed.util.archive;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.util.Arrays;

/**
 * Streaming LZ4 decoder for legacy blocks, standard frames, skippable frames
 * and concatenated streams. Pure Java so it also works on old Android builds
 * without a native lz4 binary.
 */
public final class Lz4Streams {

    public static final int LEGACY_MAGIC = 0x184C2102;
    public static final int FRAME_MAGIC = 0x184D2204;

    private static final int SKIP_MAGIC_MASK = 0xFFFFFFF0;
    private static final int SKIP_MAGIC_BASE = 0x184D2A50;
    private static final int LEGACY_BLOCK_MAX = 8 * 1024 * 1024;
    private static final int MAX_BLOCK_SIZE = 4 * 1024 * 1024;
    private static final int HISTORY_SIZE = 64 * 1024;
    private static final int XXH_PRIME1 = 0x9E3779B1;
    private static final int XXH_PRIME2 = 0x85EBCA77;
    private static final int XXH_PRIME3 = 0xC2B2AE3D;
    private static final int XXH_PRIME4 = 0x27D4EB2F;
    private static final int XXH_PRIME5 = 0x165667B1;

    private Lz4Streams() {
    }

    public static boolean isLz4Magic(int magic) {
        return magic == LEGACY_MAGIC || magic == FRAME_MAGIC
                || (magic & SKIP_MAGIC_MASK) == SKIP_MAGIC_BASE;
    }

    /** Opens a stream that accepts any valid LZ4 header sequence. */
    public static InputStream open(InputStream raw) throws IOException {
        if (raw == null) throw new IOException("Missing LZ4 input stream");
        return new Decoder(new PushbackInputStream(new BufferedInputStream(raw, 64 * 1024), 8));
    }

    private static final class Decoder extends InputStream {
        private final PushbackInputStream in;
        private final byte[] lenBuf = new byte[4];
        private byte[] out = new byte[0];
        private int outPos;
        private int outLen;
        private boolean eof;

        // Current frame state.
        private boolean inFrame;
        private boolean legacy;
        private boolean blockIndependent = true;
        private boolean blockChecksum;
        private boolean contentChecksum;
        private boolean hasContentSize;
        private long expectedContentSize;
        private int blockMax = 64 * 1024;
        private byte[] history = new byte[0];
        private int historyLen;
        private long frameBytes;
        private XxHash32 contentHash = new XxHash32();

        Decoder(PushbackInputStream in) throws IOException {
            this.in = in;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n == -1 ? -1 : one[0] & 0xFF;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (b == null) throw new NullPointerException();
            if (off < 0 || len < 0 || len > b.length - off) throw new IndexOutOfBoundsException();
            if (len == 0) return 0;
            if (!ensureOutput()) return -1;
            int available = outLen - outPos;
            int take = Math.min(len, available);
            System.arraycopy(out, outPos, b, off, take);
            outPos += take;
            return take;
        }

        private boolean ensureOutput() throws IOException {
            while (outPos >= outLen) {
                out = new byte[0];
                outPos = 0;
                outLen = 0;
                if (eof) return false;
                if (!inFrame) {
                    if (!startNextSection()) {
                        eof = true;
                        return false;
                    }
                    continue;
                }
                if (!readNextBlock()) {
                    // The block reader consumed the end of this frame. Loop to
                    // look for another frame or clean EOF.
                    inFrame = false;
                }
            }
            return true;
        }

        private boolean startNextSection() throws IOException {
            int magic = readIntOrEof();
            if (magic == -1) return false;
            if (magic == LEGACY_MAGIC) {
                legacy = true;
                inFrame = true;
                blockIndependent = true;
                blockChecksum = false;
                contentChecksum = false;
                hasContentSize = false;
                expectedContentSize = 0;
                frameBytes = 0;
                history = new byte[0];
                historyLen = 0;
                contentHash = null;
                return true;
            }
            if ((magic & SKIP_MAGIC_MASK) == SKIP_MAGIC_BASE) {
                long size = readUnsignedInt();
                skipFully(size);
                return true;
            }
            if (magic != FRAME_MAGIC) {
                throw new IOException("Invalid LZ4 magic: 0x" + Integer.toHexString(magic));
            }
            legacy = false;
            inFrame = true;
            readFrameHeader();
            return true;
        }

        private void readFrameHeader() throws IOException {
            int flg = readByteRequired();
            int bd = readByteRequired();
            if ((flg >>> 6) != 1) throw new IOException("Unsupported LZ4 frame version");
            if ((flg & 0x02) != 0) throw new IOException("Invalid LZ4 frame flags");
            if ((bd & 0x8F) != 0) throw new IOException("Invalid LZ4 block descriptor");
            int maxCode = (bd >>> 4) & 7;
            if (maxCode == 4) blockMax = 64 * 1024;
            else if (maxCode == 5) blockMax = 256 * 1024;
            else if (maxCode == 6) blockMax = 1024 * 1024;
            else if (maxCode == 7) blockMax = 4 * 1024 * 1024;
            else throw new IOException("Invalid LZ4 block maximum size");

            blockIndependent = (flg & 0x20) != 0;
            blockChecksum = (flg & 0x10) != 0;
            hasContentSize = (flg & 0x08) != 0;
            contentChecksum = (flg & 0x04) != 0;
            boolean dictId = (flg & 0x01) != 0;

            int headerLen = 0;
            byte[] header = new byte[14];
            header[headerLen++] = (byte) flg;
            header[headerLen++] = (byte) bd;
            if (hasContentSize) {
                for (int i = 0; i < 8; i++) header[headerLen++] = (byte) readByteRequired();
                expectedContentSize = readLongLE(header, 2);
                if (expectedContentSize < 0) throw new IOException("Invalid LZ4 content size");
            } else {
                expectedContentSize = -1;
            }
            if (dictId) {
                for (int i = 0; i < 4; i++) header[headerLen++] = (byte) readByteRequired();
            }
            int expectedHc = readByteRequired();
            int actualHc = (XxHash32.hash(header, 0, headerLen, 0) >>> 8) & 0xFF;
            if (expectedHc != actualHc) throw new IOException("Corrupt LZ4 frame header checksum");

            frameBytes = 0;
            history = new byte[0];
            historyLen = 0;
            contentHash = contentChecksum ? new XxHash32() : null;
        }

        private boolean readNextBlock() throws IOException {
            if (legacy) return readLegacyBlock();
            int rawSize = readIntOrThrow();
            if (rawSize == 0) {
                finishFrame();
                return false;
            }
            boolean uncompressed = (rawSize & 0x80000000) != 0;
            int size = rawSize & 0x7FFFFFFF;
            if (size <= 0 || size > blockMax) throw new IOException("Invalid LZ4 block size: " + size);
            if (!uncompressed && size > MAX_BLOCK_SIZE) throw new IOException("LZ4 block too large");
            byte[] block = new byte[size];
            readFully(block, 0, size);
            byte[] decoded;
            if (uncompressed) {
                decoded = block;
            } else {
                decoded = decompressBlock(block, 0, size, blockMax, history, historyLen);
            }
            if (blockChecksum) {
                int expected = readIntOrThrow();
                if (expected != XxHash32.hash(block, 0, size, 0)) {
                    throw new IOException("Corrupt LZ4 block checksum");
                }
            }
            frameBytes += decoded.length;
            if (hasContentSize && frameBytes > expectedContentSize) {
                throw new IOException("LZ4 frame content is larger than its declared size");
            }
            if (contentHash != null) contentHash.update(decoded, 0, decoded.length);
            if (!blockIndependent) rememberHistory(decoded);
            out = decoded;
            outPos = 0;
            outLen = decoded.length;
            return true;
        }

        private boolean readLegacyBlock() throws IOException {
            int blockSize = readIntOrEof();
            if (blockSize == -1) {
                finishLegacyFrame();
                return false;
            }
            if (isLz4Magic(blockSize)) {
                // A concatenated section starts directly after a legacy block.
                unreadInt(blockSize);
                finishLegacyFrame();
                return false;
            }
            if (blockSize <= 0 || blockSize > LEGACY_BLOCK_MAX + 65536) {
                throw new IOException("Invalid legacy LZ4 block size: " + blockSize);
            }
            byte[] compressed = new byte[blockSize];
            readFully(compressed, 0, blockSize);
            byte[] decoded = decompressBlock(compressed, 0, blockSize, LEGACY_BLOCK_MAX, null, 0);
            frameBytes += decoded.length;
            out = decoded;
            outPos = 0;
            outLen = decoded.length;
            return true;
        }

        private void finishLegacyFrame() {
            inFrame = false;
        }

        private void finishFrame() throws IOException {
            if (hasContentSize && frameBytes != expectedContentSize) {
                throw new IOException("LZ4 frame content size does not match header");
            }
            if (contentChecksum) {
                int expected = readIntOrThrow();
                int actual = contentHash.digest();
                if (expected != actual) throw new IOException("Corrupt LZ4 content checksum");
            }
            inFrame = false;
        }

        private void rememberHistory(byte[] block) {
            if (block.length >= HISTORY_SIZE) {
                if (history.length != HISTORY_SIZE) history = new byte[HISTORY_SIZE];
                System.arraycopy(block, block.length - HISTORY_SIZE, history, 0, HISTORY_SIZE);
                historyLen = HISTORY_SIZE;
                return;
            }
            int keep = Math.min(historyLen, HISTORY_SIZE - block.length);
            if (history.length < HISTORY_SIZE) history = Arrays.copyOf(history, HISTORY_SIZE);
            if (keep > 0 && keep < historyLen) {
                System.arraycopy(history, historyLen - keep, history, 0, keep);
            }
            System.arraycopy(block, 0, history, keep, block.length);
            historyLen = keep + block.length;
        }

        private int readByteRequired() throws IOException {
            int b = in.read();
            if (b < 0) throw new EOFException("Truncated LZ4 stream");
            return b;
        }

        private int readIntOrThrow() throws IOException {
            int v = readIntOrEof();
            if (v == -1) throw new EOFException("Truncated LZ4 stream");
            return v;
        }

        private int readIntOrEof() throws IOException {
            int first = in.read();
            if (first < 0) return -1;
            int b1 = readByteRequired();
            int b2 = readByteRequired();
            int b3 = readByteRequired();
            return first | (b1 << 8) | (b2 << 16) | (b3 << 24);
        }

        private long readUnsignedInt() throws IOException {
            return readIntOrThrow() & 0xFFFFFFFFL;
        }

        private void unreadInt(int value) throws IOException {
            lenBuf[0] = (byte) value;
            lenBuf[1] = (byte) (value >>> 8);
            lenBuf[2] = (byte) (value >>> 16);
            lenBuf[3] = (byte) (value >>> 24);
            in.unread(lenBuf, 0, 4);
        }

        private void readFully(byte[] dst, int off, int len) throws IOException {
            int done = 0;
            while (done < len) {
                int n = in.read(dst, off + done, len - done);
                if (n < 0) throw new EOFException("Truncated LZ4 block");
                done += n;
            }
        }

        private void skipFully(long count) throws IOException {
            byte[] skip = new byte[8192];
            long remaining = count;
            while (remaining > 0) {
                int n = in.read(skip, 0, (int) Math.min(skip.length, remaining));
                if (n < 0) throw new EOFException("Truncated LZ4 skippable frame");
                remaining -= n;
            }
        }
    }

    private static long readLongLE(byte[] b, int off) {
        long v = 0;
        for (int i = 0; i < 8; i++) v |= (b[off + i] & 0xFFL) << (8 * i);
        return v;
    }

    /**
     * Decodes one raw LZ4 block. {@code history[0..historyLen)} is the tail of
     * the previous block for dependent frames; matches may refer into it.
     */
    static byte[] decompressBlock(byte[] src, int srcOff, int srcLen, int maxOut,
                                  byte[] history, int historyLen) throws IOException {
        if (srcLen <= 0) return new byte[0];
        int srcEnd = srcOff + srcLen;
        int srcIdx = srcOff;
        int initial = Math.min(maxOut, Math.max(64, srcLen * 3));
        byte[] dest = new byte[initial];
        int destIdx = 0;

        while (srcIdx < srcEnd) {
            int token = src[srcIdx++] & 0xFF;
            int literalLen = token >>> 4;
            if (literalLen == 15) {
                int add;
                do {
                    if (srcIdx >= srcEnd) throw new IOException("Malformed LZ4 block: missing literal length");
                    add = src[srcIdx++] & 0xFF;
                    literalLen += add;
                    if (literalLen < 0 || literalLen > maxOut) throw new IOException("LZ4 literal length too large");
                } while (add == 255);
            }
            if (literalLen > srcEnd - srcIdx) throw new IOException("Malformed LZ4 block: literal overrun");
            if ((long) destIdx + literalLen > maxOut) throw new IOException("LZ4 block exceeds output limit");
            if (destIdx + literalLen > dest.length) {
                dest = Arrays.copyOf(dest, growSize(dest.length, destIdx + literalLen, maxOut));
            }
            System.arraycopy(src, srcIdx, dest, destIdx, literalLen);
            srcIdx += literalLen;
            destIdx += literalLen;
            if (srcIdx >= srcEnd) break;
            if (srcEnd - srcIdx < 2) throw new IOException("Malformed LZ4 block: missing match offset");
            int offset = (src[srcIdx] & 0xFF) | ((src[srcIdx + 1] & 0xFF) << 8);
            srcIdx += 2;
            if (offset == 0) throw new IOException("Malformed LZ4 block: match offset 0");

            int matchLen = (token & 0x0F) + 4;
            if ((token & 0x0F) == 15) {
                int add;
                do {
                    if (srcIdx >= srcEnd) throw new IOException("Malformed LZ4 block: missing match length");
                    add = src[srcIdx++] & 0xFF;
                    matchLen += add;
                    if (matchLen < 0 || matchLen > maxOut) throw new IOException("LZ4 match length too large");
                } while (add == 255);
            }
            if ((long) destIdx + matchLen > maxOut) throw new IOException("LZ4 block exceeds output limit");
            if (destIdx + matchLen > dest.length) {
                dest = Arrays.copyOf(dest, growSize(dest.length, destIdx + matchLen, maxOut));
            }
            int matchPos = destIdx - offset;
            if (matchPos < -historyLen) throw new IOException("Malformed LZ4 block: match offset out of range");
            for (int i = 0; i < matchLen; i++) {
                if (matchPos < 0) {
                    int h = historyLen + matchPos;
                    if (history == null || h < 0 || h >= historyLen) {
                        throw new IOException("Malformed LZ4 block: match offset out of range");
                    }
                    dest[destIdx++] = history[h];
                } else {
                    if (matchPos >= destIdx) throw new IOException("Malformed LZ4 block: match position invalid");
                    dest[destIdx++] = dest[matchPos];
                }
                matchPos++;
            }
        }
        return destIdx == dest.length ? dest : Arrays.copyOf(dest, destIdx);
    }

    private static int growSize(int current, int need, int max) throws IOException {
        if (need > max) throw new IOException("LZ4 block exceeds output limit");
        long next = Math.max((long) current * 2, (long) need);
        if (next > max) next = max;
        if (next <= current) throw new IOException("LZ4 block exceeds output limit");
        return (int) next;
    }

    /** Standard XXH32 implementation used by LZ4 frame headers and checksums. */
    static final class XxHash32 {
        private int v1 = XXH_PRIME1 + XXH_PRIME2;
        private int v2 = XXH_PRIME2;
        private int v3 = 0;
        private int v4 = -XXH_PRIME1;
        private final byte[] mem = new byte[16];
        private int memSize;
        private long totalLen;

        XxHash32() {
        }

        void update(byte[] data, int off, int len) {
            if (data == null || len <= 0) return;
            totalLen += len;
            int idx = off;
            int end = off + len;
            if (memSize + len < 16) {
                System.arraycopy(data, idx, mem, memSize, len);
                memSize += len;
                return;
            }
            if (memSize > 0) {
                int fill = 16 - memSize;
                System.arraycopy(data, idx, mem, memSize, fill);
                consume(mem, 0);
                idx += fill;
                memSize = 0;
            }
            while (end - idx >= 16) {
                consume(data, idx);
                idx += 16;
            }
            if (idx < end) {
                System.arraycopy(data, idx, mem, 0, end - idx);
                memSize = end - idx;
            }
        }

        private void consume(byte[] b, int off) {
            v1 = round(v1, readInt(b, off));
            v2 = round(v2, readInt(b, off + 4));
            v3 = round(v3, readInt(b, off + 8));
            v4 = round(v4, readInt(b, off + 12));
        }

        int digest() {
            int h;
            if (totalLen >= 16) {
                h = Integer.rotateLeft(v1, 1) + Integer.rotateLeft(v2, 7)
                        + Integer.rotateLeft(v3, 12) + Integer.rotateLeft(v4, 18);
            } else {
                h = XXH_PRIME5;
            }
            h += (int) totalLen;
            int idx = 0;
            while (idx + 4 <= memSize) {
                h += readInt(mem, idx) * XXH_PRIME3;
                h = Integer.rotateLeft(h, 17) * XXH_PRIME4;
                idx += 4;
            }
            while (idx < memSize) {
                h += (mem[idx] & 0xFF) * XXH_PRIME5;
                h = Integer.rotateLeft(h, 11) * XXH_PRIME1;
                idx++;
            }
            h ^= h >>> 15;
            h *= XXH_PRIME2;
            h ^= h >>> 13;
            h *= XXH_PRIME3;
            h ^= h >>> 16;
            return h;
        }

        static int hash(byte[] data, int off, int len, int seed) {
            byte[] one = data;
            if (seed != 0) {
                one = new byte[len];
                for (int i = 0; i < len; i++) one[i] = data[off + i];
                XxHash32 x = new XxHash32();
                x.v1 = seed + XXH_PRIME1 + XXH_PRIME2;
                x.v2 = seed + XXH_PRIME2;
                x.v3 = seed;
                x.v4 = seed - XXH_PRIME1;
                x.update(one, 0, len);
                return x.digest();
            }
            XxHash32 x = new XxHash32();
            x.update(data, off, len);
            return x.digest();
        }

        private static int round(int acc, int input) {
            acc += input * XXH_PRIME2;
            acc = Integer.rotateLeft(acc, 13);
            return acc * XXH_PRIME1;
        }

        private static int readInt(byte[] b, int off) {
            return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8)
                    | ((b[off + 2] & 0xFF) << 16) | (b[off + 3] & 0xFF) << 24;
        }
    }
}
