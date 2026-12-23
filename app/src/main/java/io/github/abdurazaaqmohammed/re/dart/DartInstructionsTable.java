package io.github.abdurazaaqmohammed.re.dart;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Parses the Dart AOT InstructionsTable rodata object and resolves Code ranges.
 */
public final class DartInstructionsTable {
    private static final int ONE_BYTE_STRING_HEADER_SIZE = 16;
    private static final int DATA_HEADER_SIZE = 16;

    public final int length;
    public final int firstEntryWithCode;
    public final int[] pcOffsets;

    public static final class CodeRange {
        public final int codeRef;
        public final int ownerRef;
        public final int clusterIndex;
        public final long pcOffset;
        public long size;

        public CodeRange(int codeRef, int ownerRef, int clusterIndex, long pcOffset) {
            this.codeRef = codeRef;
            this.ownerRef = ownerRef;
            this.clusterIndex = clusterIndex;
            this.pcOffset = pcOffset;
        }
    }

    private DartInstructionsTable(int length, int firstEntryWithCode, int[] pcOffsets) {
        this.length = length;
        this.firstEntryWithCode = firstEntryWithCode;
        this.pcOffsets = pcOffsets;
    }

    public static DartInstructionsTable parse(
            byte[] data,
            long tableDataOffset,
            DartProfile profile,
            DartSnapshotHeader isoHeader) throws IOException {
        if (tableDataOffset <= 0) {
            throw new IOException("No instruction table data offset in cluster header");
        }
        long align = profile.dataImageAlignment;
        long totalSize = isoHeader.totalSize;
        long diStart = ((totalSize + align - 1L) / align) * align;
        long tableObjOff = diStart + tableDataOffset;
        long minSize = tableObjOff + ONE_BYTE_STRING_HEADER_SIZE + DATA_HEADER_SIZE;
        if (tableObjOff < 0 || minSize > data.length) {
            throw new IOException("Snapshot data too short for InstructionsTable at 0x"
                    + Long.toHexString(tableObjOff));
        }
        int payloadOff = (int) tableObjOff + ONE_BYTE_STRING_HEADER_SIZE;
        int length = readInt32LE(data, payloadOff + 4);
        int firstCode = readInt32LE(data, payloadOff + 8);
        if (length <= 0) {
            return new DartInstructionsTable(0, 0, new int[0]);
        }
        if (firstCode < 0 || firstCode > length) {
            throw new IOException("Invalid first_entry_with_code " + firstCode + " > " + length);
        }
        int entriesOff = payloadOff + DATA_HEADER_SIZE;
        long needed = (long) entriesOff + (long) length * 8L;
        if (needed > data.length) {
            throw new IOException("Snapshot data too short for " + length + " InstructionsTable entries");
        }
        int[] offsets = new int[length];
        for (int i = 0; i < length; i++) {
            offsets[i] = readInt32LE(data, entriesOff + i * 8);
        }
        return new DartInstructionsTable(length, firstCode, offsets);
    }

    public List<CodeRange> resolveCodeRanges(List<DartClusterParser.CodeEntry> codes, long payloadLength) throws IOException {
        if (pcOffsets.length == 0 || codes.isEmpty()) {
            return Collections.emptyList();
        }
        List<CodeRange> ranges = new ArrayList<>(codes.size());
        for (DartClusterParser.CodeEntry c : codes) {
            if (c.clusterIndex < 0) continue;
            int slot = firstEntryWithCode + c.clusterIndex;
            if (slot < 0 || slot >= pcOffsets.length) {
                throw new IOException("Code ref " + c.refId + " index " + c.clusterIndex
                        + " maps to invalid slot " + slot + " (len=" + pcOffsets.length + ")");
            }
            long off = pcOffsets[slot] & 0xFFFFFFFFL;
            ranges.add(new CodeRange(c.refId, c.ownerRef, c.clusterIndex, off));
        }
        ranges.sort(Comparator.comparingLong(r -> r.pcOffset));
        for (int i = 0; i < ranges.size() - 1; i++) {
            CodeRange cur = ranges.get(i);
            CodeRange next = ranges.get(i + 1);
            cur.size = Math.max(0L, next.pcOffset - cur.pcOffset);
        }
        if (!ranges.isEmpty()) {
            CodeRange last = ranges.get(ranges.size() - 1);
            if (payloadLength > last.pcOffset) {
                last.size = payloadLength - last.pcOffset;
            }
        }
        return ranges;
    }

    private static int readInt32LE(byte[] b, int off) {
        return (b[off] & 0xFF)
                | ((b[off + 1] & 0xFF) << 8)
                | ((b[off + 2] & 0xFF) << 16)
                | ((b[off + 3] & 0xFF) << 24);
    }
}
