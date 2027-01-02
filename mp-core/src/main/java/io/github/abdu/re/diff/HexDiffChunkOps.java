package io.github.abdu.re.diff;

// Content-defined chunk index and anchor scan, split out of HexDiffEngine.

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.abdu.util.io.TransferControl;

final class HexDiffChunkOps {

    private static final int CDC_MIN = 64;
    private static final int CDC_MAX = 1024;
    private static final long CDC_MASK = 0xFFL;
    // Bounds the chunk index heap (offsets + lengths + hash map slots) and
    // the anchor list to a few megabytes even for multi-gigabyte inputs.
    // Chunks past the cap simply never become anchors; coverage is unaffected.
    private static final int MAX_CHUNKS = 1 << 18;
    private static final int MAX_ANCHORS = 1 << 18;

    private static final long FNV_OFFSET = 0xCBF29CE484222325L;
    private static final long FNV_PRIME = 0x100000001B3L;
    private static final long[] GEAR = new long[256];

    static {
        long state = 0x243F6A8885A308D3L;
        for (int i = 0; i < GEAR.length; i++) {
            state += 0x9E3779B97F4A7C15L;
            GEAR[i] = HexDiffEngine.mix64(state);
        }
    }

    private HexDiffChunkOps() {
    }

    /** Content-defined chunk index of the left middle region. */
    private static final class ChunkIndex {
        private final HexDiffEngine.LongIntMap map = new HexDiffEngine.LongIntMap(1 << 12);
        private long[] offsets = new long[1024];
        private int[] lengths = new int[1024];
        private int count;

        void add(long hash, long offset, int length) {
            if (count == MAX_CHUNKS) return;
            if (count == offsets.length) {
                long[] nextOffsets = new long[offsets.length * 2];
                int[] nextLengths = new int[lengths.length * 2];
                System.arraycopy(offsets, 0, nextOffsets, 0, count);
                System.arraycopy(lengths, 0, nextLengths, 0, count);
                offsets = nextOffsets;
                lengths = nextLengths;
            }
            int index = count++;
            offsets[index] = offset;
            lengths[index] = length;
            map.putIfAbsent(hash, index);
        }

        int find(long hash) {
            return map.get(hash);
        }

        long offset(int index) {
            return offsets[index];
        }

        int length(int index) {
            return lengths[index];
        }
    }

    private interface ChunkSink {
        boolean chunk(long offset, int length, long hash) throws IOException;
    }

    static List<long[]> findAnchors(HexSource left, HexSource right,
                                    long from, long leftTo, long rightTo,
                                    TransferControl control, HexDiffEngine.DeltaSink sink) throws IOException {
        final ChunkIndex index = new ChunkIndex();
        scanChunks(left, from, leftTo, control, sink, (offset, length, hash) -> {
            index.add(hash, offset, length);
            return true;
        });

        final List<long[]> anchors = new ArrayList<>();
        final long[] lastEnd = {from};
        scanChunks(right, from, rightTo, control, sink, (offset, length, hash) -> {
            if (anchors.size() >= MAX_ANCHORS) return false;
            int match = index.find(hash);
            if (match < 0) return true;
            long aOffset = index.offset(match);
            int aLength = index.length(match);
            if (aLength != length || aOffset < lastEnd[0]) return true;
            if (!regionsEqual(left, aOffset, right, offset, length)) return true;
            anchors.add(new long[]{aOffset, offset, length});
            lastEnd[0] = aOffset + length;
            return true;
        });
        return anchors;
    }

    private static void scanChunks(HexSource source, long from, long to, TransferControl control,
                                   HexDiffEngine.DeltaSink sinkProgress, ChunkSink sink)
            throws IOException {
        byte[] buffer = new byte[HexDiffEngine.BLOCK];
        long position = from;
        long chunkStart = from;
        int chunkLength = 0;
        long gear = 0;
        long content = FNV_OFFSET;
        while (position < to) {
            HexDiffEngine.checkpoint(control);
            int want = (int) Math.min(buffer.length, to - position);
            int read = source.read(position, buffer, want);
            if (read <= 0) break;
            if (sinkProgress != null) sinkProgress.add(read);
            for (int i = 0; i < read; i++) {
                int value = buffer[i] & 0xFF;
                gear = (gear << 1) + GEAR[value];
                content = (content ^ value) * FNV_PRIME;
                chunkLength++;
                if (chunkLength >= CDC_MIN && ((gear & CDC_MASK) == 0 || chunkLength >= CDC_MAX)) {
                    if (!sink.chunk(chunkStart, chunkLength, chunkHash(content, chunkLength))) return;
                    chunkStart += chunkLength;
                    chunkLength = 0;
                    gear = 0;
                    content = FNV_OFFSET;
                }
            }
            position += read;
            if (read < want) break;
        }
        if (chunkLength > 0) {
            sink.chunk(chunkStart, chunkLength, chunkHash(content, chunkLength));
        }
    }

    private static long chunkHash(long content, int length) {
        return HexDiffEngine.mix64(content ^ (length * 0x9E3779B97F4A7C15L));
    }

    private static boolean regionsEqual(HexSource a, long aOffset, HexSource b, long bOffset, int length)
            throws IOException {
        byte[] bufA = new byte[Math.min(HexDiffEngine.BLOCK, Math.max(1, length))];
        byte[] bufB = new byte[bufA.length];
        int done = 0;
        while (done < length) {
            int want = Math.min(bufA.length, length - done);
            int readA = HexDiffEngine.readFully(a, aOffset + done, bufA, want);
            int readB = HexDiffEngine.readFully(b, bOffset + done, bufB, want);
            if (readA < want || readB < want) return false;
            for (int i = 0; i < want; i++) {
                if (bufA[i] != bufB[i]) return false;
            }
            done += want;
        }
        return true;
    }
}