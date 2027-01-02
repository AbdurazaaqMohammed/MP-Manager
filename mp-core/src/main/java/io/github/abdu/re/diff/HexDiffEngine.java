package io.github.abdu.re.diff;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.abdu.util.io.TransferControl;

/**
 * Read-only byte alignment for two blobs.
 *
 * <p>Alignment happens in three layers:
 * <ol>
 *   <li>identical prefix and suffix are trimmed with block compares;</li>
 *   <li>the middle is split into content-defined chunks (gear rolling hash).
 *       A chunk boundary depends only on the bytes inside the chunk, so an
 *       insertion or deletion only disturbs the chunks that span it. Chunks
 *       that verify equal on both sides become anchors;</li>
 *   <li>the bytes between two anchors are refined with a patience-style split
 *       on unique 8-byte windows, which aligns replacements and small moves
 *       inside a gap.</li>
 * </ol>
 *
 * <p>Gaps larger than {@link #REFINE_LIMIT} stay as one modified run instead
 * of being materialised, so huge unrelated files never blow up the heap.
 * Refinement work is charged against one budget shared by the whole
 * comparison (window scans and match extensions alike), and the chunk index
 * and anchor list are capped, so very large inputs degrade to coarser runs
 * instead of consuming unbounded time or memory.
 *
 * <p>The returned runs cover both inputs exactly: run lengths, in order, add
 * up to each source size, and every {@link Run#TYPE_EQUAL} run is guaranteed
 * byte-identical. Passing a {@link TransferControl} lets the caller pause or
 * cancel the comparison at block boundaries; cancellation unwinds with
 * {@code TransferCancelledException} instead of returning a result.
 */
public final class HexDiffEngine {

    public static final int TYPE_EQUAL = 0;
    /** Bytes differ, but both sides have data in the run. */
    public static final int TYPE_MODIFIED = 1;
    /** Bytes exist only on the right side. */
    public static final int TYPE_INSERT = 2;
    /** Bytes exist only on the left side. */
    public static final int TYPE_DELETE = 3;

    static final int BLOCK = 64 * 1024;
    private static final int ANCHOR_WINDOW = 8;
    private static final int ANCHOR_MIN = 8;
    private static final int REFINE_LIMIT = 256 * 1024;
    private static final int MAX_REFINE_DEPTH = 40;
    private static final int REFINE_BUDGET = 4_000_000;

    private HexDiffEngine() {
    }

    /** One aligned run. Offsets are absolute in their own source. */
    public static final class Run {
        public final int type;
        public final long aStart;
        public final long bStart;
        public final long aLength;
        public final long bLength;

        Run(int type, long aStart, long bStart, long aLength, long bLength) {
            this.type = type;
            this.aStart = aStart;
            this.bStart = bStart;
            this.aLength = aLength;
            this.bLength = bLength;
        }
    }

    /** Immutable comparison result plus precomputed statistics. */
    public static final class Result {
        private final long leftSize;
        private final long rightSize;
        private final List<Run> runs;
        private final int changedRegions;
        private final long changedBytes;
        private final long insertedBytes;
        private final long removedBytes;

        Result(long leftSize, long rightSize, List<Run> runs) {
            this.leftSize = leftSize;
            this.rightSize = rightSize;
            this.runs = Collections.unmodifiableList(runs);
            int regions = 0;
            long changed = 0;
            long inserted = 0;
            long removed = 0;
            for (Run run : runs) {
                if (run.type == TYPE_EQUAL) continue;
                regions++;
                changed += Math.max(run.aLength, run.bLength);
                if (run.type == TYPE_INSERT) inserted += run.bLength;
                if (run.type == TYPE_DELETE) removed += run.aLength;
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

        public List<Run> runs() {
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

        /** Rows needed by an 8-bytes-per-row viewer. */
        public long rowCount() {
            long rows = 0;
            for (Run run : runs) {
                rows += Math.max((run.aLength + 7) / 8, (run.bLength + 7) / 8);
            }
            return rows;
        }
    }

    public interface ProgressListener {
        void onProgress(long done, long total);
    }

    public static Result compare(HexSource left, HexSource right) throws IOException {
        return compare(left, right, null, null);
    }

    /**
     * Compares with an optional pause/cancel token. The token is checkpointed
     * at block boundaries of every scan, so a cancelled comparison stops
     * promptly instead of running to completion.
     */
    public static Result compare(HexSource left, HexSource right, TransferControl control) throws IOException {
        return compare(left, right, control, null);
    }

    /** Compares with optional pause/cancel control and byte-level progress updates. */
    public static Result compare(HexSource left, HexSource right, TransferControl control,
                                 ProgressListener progress) throws IOException {
        checkpoint(control);
        long leftSize = left.size();
        long rightSize = right.size();
        long totalBytes = Math.max(1L, leftSize + rightSize);
        long[] accounted = {0L};
        long prefix = commonPrefix(left, right, Math.min(leftSize, rightSize), control,
                delta -> reportBytes(accounted, totalBytes, delta, progress));
        long suffixLimit = Math.min(leftSize, rightSize) - prefix;
        long suffix = commonSuffix(left, leftSize, right, rightSize, suffixLimit, control,
                delta -> reportBytes(accounted, totalBytes, delta, progress));
        long leftMidEnd = leftSize - suffix;
        long rightMidEnd = rightSize - suffix;

        // One refinement budget for the whole comparison: resetting it per
        // gap would let total refinement work grow with the number of gaps.
        Budget budget = new Budget();

        List<Run> runs = new ArrayList<>();
        if (prefix > 0) addEqual(runs, 0, 0, prefix);

        long cursorLeft = prefix;
        long cursorRight = prefix;
        if (leftMidEnd > prefix && rightMidEnd > prefix) {
            List<long[]> anchors = HexDiffChunkOps.findAnchors(left, right, prefix, leftMidEnd, rightMidEnd, control,
                    delta -> reportBytes(accounted, totalBytes, delta, progress));
            for (long[] anchor : anchors) {
                checkpoint(control);
                long aOff = anchor[0];
                long bOff = anchor[1];
                long length = anchor[2];
                appendGap(left, right, runs, cursorLeft, aOff, cursorRight, bOff, budget, control);
                addEqual(runs, aOff, bOff, length);
                cursorLeft = aOff + length;
                cursorRight = bOff + length;
            }
        }
        appendGap(left, right, runs, cursorLeft, leftMidEnd, cursorRight, rightMidEnd, budget, control);
        if (suffix > 0) addEqual(runs, leftMidEnd, rightMidEnd, suffix);
        if (progress != null) progress.onProgress(totalBytes, totalBytes);

        return new Result(leftSize, rightSize, runs);
    }

    interface DeltaSink {
        void add(long bytes);
    }

    private static void reportBytes(long[] accounted, long totalBytes, long delta, ProgressListener progress) {
        if (progress == null || delta <= 0) return;
        accounted[0] = Math.min(totalBytes, accounted[0] + delta);
        progress.onProgress(accounted[0], totalBytes);
    }

    static void checkpoint(TransferControl control) {
        if (control != null) control.checkpoint();
    }

    // ------------------------------------------------------------------ prefix

    private static long commonPrefix(HexSource a, HexSource b, long limit, TransferControl control,
                                     DeltaSink sink) throws IOException {
        if (limit <= 0) return 0;
        byte[] bufA = new byte[BLOCK];
        byte[] bufB = new byte[BLOCK];
        long position = 0;
        while (position < limit) {
            checkpoint(control);
            int want = (int) Math.min(BLOCK, limit - position);
            int readA = readFully(a, position, bufA, want);
            int readB = readFully(b, position, bufB, want);
            int count = Math.min(readA, readB);
            if (count <= 0) break;
            if (sink != null) sink.add(count * 2L);
            for (int i = 0; i < count; i++) {
                if (bufA[i] != bufB[i]) return position + i;
            }
            position += count;
            if (count < want) break;
        }
        return position;
    }

    private static long commonSuffix(HexSource a, long aSize, HexSource b, long bSize, long limit,
                                     TransferControl control, DeltaSink sink) throws IOException {
        if (limit <= 0) return 0;
        byte[] bufA = new byte[BLOCK];
        byte[] bufB = new byte[BLOCK];
        long matched = 0;
        while (matched < limit) {
            checkpoint(control);
            int want = (int) Math.min(BLOCK, limit - matched);
            long aPosition = aSize - matched - want;
            long bPosition = bSize - matched - want;
            int readA = readFully(a, aPosition, bufA, want);
            int readB = readFully(b, bPosition, bufB, want);
            int count = Math.min(readA, readB);
            if (count < want) return matched;
            if (sink != null) sink.add(count * 2L);
            for (int i = count - 1; i >= 0; i--) {
                if (bufA[i] != bufB[i]) return matched + (count - 1 - i);
            }
            matched += count;
        }
        return matched;
    }

    // ------------------------------------------------------------------ gaps

    private static void appendGap(HexSource left, HexSource right, List<Run> runs,
                                  long aFrom, long aTo, long bFrom, long bTo,
                                  Budget budget, TransferControl control) throws IOException {
        checkpoint(control);
        long aLength = aTo - aFrom;
        long bLength = bTo - bFrom;
        if (aLength <= 0 && bLength <= 0) return;
        if (aLength <= 0) {
            addRun(runs, TYPE_INSERT, aFrom, bFrom, 0, bLength);
            return;
        }
        if (bLength <= 0) {
            addRun(runs, TYPE_DELETE, aFrom, bFrom, aLength, 0);
            return;
        }
        if (aLength > REFINE_LIMIT || bLength > REFINE_LIMIT) {
            addRun(runs, TYPE_MODIFIED, aFrom, bFrom, aLength, bLength);
            return;
        }
        byte[] a = readRegion(left, aFrom, (int) aLength);
        byte[] b = readRegion(right, bFrom, (int) bLength);
        List<long[]> segments = new ArrayList<>();
        refine(a, 0, a.length, b, 0, b.length, segments, budget, 0, control);

        long cursorA = aFrom;
        long cursorB = bFrom;
        for (long[] segment : segments) {
            long segA = aFrom + segment[0];
            long segB = bFrom + segment[1];
            long segLength = segment[2];
            if (segA > cursorA || segB > cursorB) emitUnmatched(runs, cursorA, segA, cursorB, segB);
            addEqual(runs, segA, segB, segLength);
            cursorA = segA + segLength;
            cursorB = segB + segLength;
        }
        if (cursorA < aTo || cursorB < bTo) emitUnmatched(runs, cursorA, aTo, cursorB, bTo);
    }

    private static void emitUnmatched(List<Run> runs, long aFrom, long aTo, long bFrom, long bTo) {
        long aLength = aTo - aFrom;
        long bLength = bTo - bFrom;
        if (aLength <= 0 && bLength <= 0) return;
        if (aLength <= 0) {
            addRun(runs, TYPE_INSERT, aFrom, bFrom, 0, bLength);
        } else if (bLength <= 0) {
            addRun(runs, TYPE_DELETE, aFrom, bFrom, aLength, 0);
        } else {
            addRun(runs, TYPE_MODIFIED, aFrom, bFrom, aLength, bLength);
        }
    }

    private static final class Budget {
        private int remaining = REFINE_BUDGET;

        boolean spend() {
            return --remaining < 0;
        }

        boolean exhausted() {
            return remaining <= 0;
        }
    }

    /**
     * Recursively finds equal segments inside a small gap. Segments are
     * expressed in local coordinates and sorted ascending.
     */
    private static void refine(byte[] a, int aFrom, int aTo, byte[] b, int bFrom, int bTo,
                               List<long[]> out, Budget budget, int depth, TransferControl control) {
        if (aFrom >= aTo || bFrom >= bTo) return;
        checkpoint(control);

        int maxPrefix = Math.min(aTo - aFrom, bTo - bFrom);
        int prefix = 0;
        while (prefix < maxPrefix && a[aFrom + prefix] == b[bFrom + prefix]) {
            prefix++;
            if (budget.spend()) break;
        }

        int maxSuffix = Math.min(aTo - aFrom, bTo - bFrom) - prefix;
        int suffix = 0;
        while (suffix < maxSuffix && a[aTo - 1 - suffix] == b[bTo - 1 - suffix]) {
            suffix++;
            if (budget.spend()) break;
        }

        if (prefix > 0) out.add(new long[]{aFrom, bFrom, prefix});

        int middleAFrom = aFrom + prefix;
        int middleATo = aTo - suffix;
        int middleBFrom = bFrom + prefix;
        int middleBTo = bTo - suffix;
        if (middleAFrom < middleATo && middleBFrom < middleBTo
                && depth < MAX_REFINE_DEPTH && !budget.exhausted()) {
            long[] best = longestUniqueMatch(a, middleAFrom, middleATo, b, middleBFrom, middleBTo, budget);
            if (best != null) {
                int matchA = (int) best[0];
                int matchB = (int) best[1];
                int matchLength = (int) best[2];
                refine(a, middleAFrom, matchA, b, middleBFrom, matchB, out, budget, depth + 1, control);
                out.add(new long[]{matchA, matchB, matchLength});
                refine(a, matchA + matchLength, middleATo, b, matchB + matchLength, middleBTo,
                        out, budget, depth + 1, control);
            }
        }

        if (suffix > 0) out.add(new long[]{aTo - suffix, bTo - suffix, suffix});
    }

    /**
     * Longest common substring anchored on windows that occur exactly once in
     * the left region. Unambiguous windows keep the split stable on repeated
     * binary data.
     */
    private static long[] longestUniqueMatch(byte[] a, int aFrom, int aTo,
                                             byte[] b, int bFrom, int bTo, Budget budget) {
        int aWindows = aTo - aFrom - ANCHOR_WINDOW + 1;
        int bWindows = bTo - bFrom - ANCHOR_WINDOW + 1;
        if (aWindows <= 0 || bWindows <= 0) return null;

        LongIntMap index = new LongIntMap(nextPowerOfTwo(aWindows * 2));
        for (int i = 0; i < aWindows; i++) {
            if (budget.spend()) return null;
            index.putUnique(windowHash(a, aFrom + i), aFrom + i);
        }

        int bestA = -1;
        int bestB = -1;
        int bestLength = 0;
        for (int j = 0; j < bWindows; j++) {
            if (budget.spend()) break;
            int candidate = index.get(windowHash(b, bFrom + j));
            if (candidate < 0) continue;
            // Extension scans are charged to the same budget as the window
            // scans: on repetitive data they are the dominant cost, and an
            // uncharged extension could walk a whole gap per candidate window.
            // A segment from the bytes actually compared stays valid even
            // when the budget stops the extension early.
            int left = 0;
            boolean exhausted = false;
            while (candidate - left > aFrom && bFrom + j - left > bFrom
                    && a[candidate - left - 1] == b[bFrom + j - left - 1]) {
                left++;
                if (budget.spend()) {
                    exhausted = true;
                    break;
                }
            }
            int right = ANCHOR_WINDOW;
            if (!exhausted) {
                while (candidate + right < aTo && bFrom + j + right < bTo
                        && a[candidate + right] == b[bFrom + j + right]) {
                    right++;
                    if (budget.spend()) break;
                }
            }
            int length = left + right;
            if (length > bestLength) {
                bestLength = length;
                bestA = candidate - left;
                bestB = bFrom + j - left;
            }
        }
        if (bestLength < ANCHOR_MIN) return null;
        return new long[]{bestA, bestB, bestLength};
    }

    // ------------------------------------------------------------------ runs

    private static void addEqual(List<Run> runs, long aStart, long bStart, long length) {
        if (length <= 0) return;
        addRun(runs, TYPE_EQUAL, aStart, bStart, length, length);
    }

    private static void addRun(List<Run> runs, int type, long aStart, long bStart,
                               long aLength, long bLength) {
        if (!runs.isEmpty()) {
            Run last = runs.get(runs.size() - 1);
            if (last.type == type
                    && last.aStart + last.aLength == aStart
                    && last.bStart + last.bLength == bStart) {
                runs.set(runs.size() - 1, new Run(type, last.aStart, last.bStart,
                        last.aLength + aLength, last.bLength + bLength));
                return;
            }
        }
        runs.add(new Run(type, aStart, bStart, aLength, bLength));
    }

    // ------------------------------------------------------------------ io

    static int readFully(HexSource source, long position, byte[] buffer, int length)
            throws IOException {
        int total = 0;
        while (total < length) {
            int read = source.read(position + total, buffer, length - total);
            if (read <= 0) break;
            // Source reads fill the start of the buffer; copy forward so a
            // partial read still lands at the expected offset.
            if (total > 0) System.arraycopy(buffer, 0, buffer, total, read);
            total += read;
        }
        return total;
    }

    private static byte[] readRegion(HexSource source, long position, int length) throws IOException {
        byte[] data = new byte[length];
        int read = readFully(source, position, data, length);
        if (read < length) {
            byte[] shorter = new byte[read];
            System.arraycopy(data, 0, shorter, 0, read);
            return shorter;
        }
        return data;
    }

    // ------------------------------------------------------------------ hashing

    private static long windowHash(byte[] data, int at) {
        long value = 0;
        for (int i = 0; i < ANCHOR_WINDOW; i++) {
            value = (value << 8) | (data[at + i] & 0xFFL);
        }
        return mix64(value);
    }

    static long mix64(long value) {
        long z = value;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static int nextPowerOfTwo(int value) {
        int result = 1;
        while (result < value && result < 1 << 30) result <<= 1;
        return result;
    }

    /**
     * Open-addressed long-to-int map. Values are stored as {@code value + 1};
     * zero marks an empty slot. Insertion keeps the first value for a key.
     */
    static final class LongIntMap {
        private long[] keys;
        private int[] values;
        private int mask;
        private int size;

        LongIntMap(int capacity) {
            int slotCount = nextPowerOfTwo(Math.max(4, capacity));
            keys = new long[slotCount];
            values = new int[slotCount];
            mask = slotCount - 1;
        }

        void putIfAbsent(long key, int value) {
            int slot = mix64(key) == 0 ? 0 : (int) mix64(key) & mask;
            while (values[slot] != 0) {
                if (keys[slot] == key) return;
                slot = (slot + 1) & mask;
            }
            keys[slot] = key;
            values[slot] = value + 1;
            size++;
            if (size * 4 >= values.length * 3) resize();
        }

        /**
         * Inserts a position for a window hash. A repeated window marks the
         * key as ambiguous, and {@link #get(long)} then returns {@code -1}.
         */
        void putUnique(long key, int position) {
            int slot = (int) mix64(key) & mask;
            while (values[slot] != 0) {
                if (keys[slot] == key) {
                    values[slot] = -1;
                    return;
                }
                slot = (slot + 1) & mask;
            }
            keys[slot] = key;
            values[slot] = position + 1;
            size++;
            if (size * 4 >= values.length * 3) resize();
        }

        /** Returns the stored value, {@code -1} for an ambiguous key, or {@code -1}. */
        int get(long key) {
            int slot = (int) mix64(key) & mask;
            while (values[slot] != 0) {
                if (keys[slot] == key) return values[slot] - 1;
                slot = (slot + 1) & mask;
            }
            return -1;
        }

        private void resize() {
            long[] oldKeys = keys;
            int[] oldValues = values;
            int nextCount = oldValues.length << 1;
            keys = new long[nextCount];
            values = new int[nextCount];
            mask = nextCount - 1;
            size = 0;
            for (int i = 0; i < oldValues.length; i++) {
                if (oldValues[i] == 0) continue;
                reinsert(oldKeys[i], oldValues[i]);
            }
        }

        private void reinsert(long key, int storedValue) {
            int slot = (int) mix64(key) & mask;
            while (values[slot] != 0) slot = (slot + 1) & mask;
            keys[slot] = key;
            values[slot] = storedValue;
            size++;
        }
    }
}
