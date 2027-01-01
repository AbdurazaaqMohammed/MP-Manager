package io.github.abdurazaaqmohammed.domain.compare.hex;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable byte-alignment result with precomputed statistics. */
public final class HexDiffResult {
    public static final int TYPE_EQUAL = HexRun.TYPE_EQUAL;
    public static final int TYPE_MODIFIED = HexRun.TYPE_MODIFIED;
    public static final int TYPE_INSERT = HexRun.TYPE_INSERT;
    public static final int TYPE_DELETE = HexRun.TYPE_DELETE;

    public final long leftSize;
    public final long rightSize;
    public final List<HexRun> runs;
    public final int changedRegions;
    public final long changedBytes;
    public final long insertedBytes;
    public final long removedBytes;

    public HexDiffResult(long leftSize, long rightSize, List<HexRun> runs) {
        this.leftSize = leftSize;
        this.rightSize = rightSize;
        List<HexRun> copy = runs == null ? new ArrayList<>() : new ArrayList<>(runs);
        this.runs = Collections.unmodifiableList(copy);
        int regions = 0;
        long changed = 0;
        long inserted = 0;
        long removed = 0;
        for (HexRun run : copy) {
            if (run == null || run.type == HexRun.TYPE_EQUAL) continue;
            regions++;
            changed += Math.max(run.aLength, run.bLength);
            if (run.type == HexRun.TYPE_INSERT) inserted += run.bLength;
            if (run.type == HexRun.TYPE_DELETE) removed += run.aLength;
        }
        this.changedRegions = regions;
        this.changedBytes = changed;
        this.insertedBytes = inserted;
        this.removedBytes = removed;
    }

    public long leftSize() {
        return leftSize;
    }

    public long rightSize() {
        return rightSize;
    }

    public List<HexRun> runs() {
        return runs;
    }

    public boolean identical() {
        return changedRegions == 0;
    }

    public int changedRegions() {
        return changedRegions;
    }

    public long changedBytes() {
        return changedBytes;
    }

    public long insertedBytes() {
        return insertedBytes;
    }

    public long removedBytes() {
        return removedBytes;
    }

    /** Rows needed by an 8-bytes-per-row display. */
    public long rowCount() {
        long rows = 0;
        for (HexRun run : runs) {
            if (run == null) continue;
            rows += Math.max((run.aLength + 7) / 8, (run.bLength + 7) / 8);
        }
        return rows;
    }
}
