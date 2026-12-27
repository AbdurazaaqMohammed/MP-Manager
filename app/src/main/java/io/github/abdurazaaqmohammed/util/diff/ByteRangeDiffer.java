package io.github.abdurazaaqmohammed.util.diff;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.editor.text.PagedSource;

/**
 * Positional byte comparison over two {@link PagedSource}s.
 *
 * <p>Reads fixed windows (64 KiB by default) from each side and emits one
 * {@link DiffDelta} per maximal differing run. Working memory is the two
 * fixed window buffers plus the returned delta list, which is O(changes) in
 * the number of differing runs (a file differing everywhere still yields
 * runs the caller must hold). This is the engine behind large-file hex diff;
 * the UI maps offsets to visible rows and only asks the sources for the
 * bytes it paints.
 *
 * <p>The sources are caller-owned: this differ never closes them, so the
 * caller stays responsible for closing both {@link PagedSource}s.
 *
 * <p>The model is positional: byte {@code n} on the left is compared with
 * byte {@code n} on the right. Insertions and deletions are therefore
 * reported at the point where one side ends (tail blocks), not as internal
 * shifts; the hex view offers its own alignment tools for those.
 *
 * <p>Offsets and lengths are {@code int} to match {@link DiffDelta}; sources
 * larger than {@link Integer#MAX_VALUE} bytes are rejected.
 */
public final class ByteRangeDiffer {

    public static final int DEFAULT_WINDOW = 64 * 1024;

    private final PagedSource left;
    private final PagedSource right;
    private final int window;

    public ByteRangeDiffer(PagedSource left, PagedSource right) {
        this(left, right, DEFAULT_WINDOW);
    }

    public ByteRangeDiffer(PagedSource left, PagedSource right, int window) {
        if (left == null || right == null) throw new NullPointerException("sources");
        if (window <= 0) throw new IllegalArgumentException("window must be positive");
        this.left = left;
        this.right = right;
        this.window = window;
    }

    /**
     * Compares the two sources and returns ordered, non-overlapping deltas.
     * Returns an empty list for identical files.
     */
    public List<DiffDelta> compare() throws IOException {
        int leftSize = checkedSize(left);
        int rightSize = checkedSize(right);
        int limit = Math.max(leftSize, rightSize);

        byte[] leftBuffer = new byte[Math.min(window, Math.max(leftSize, 1))];
        byte[] rightBuffer = new byte[Math.min(window, Math.max(rightSize, 1))];
        List<DiffDelta> deltas = new ArrayList<>();

        int cursor = 0;
        int runStart = -1;
        while (cursor < limit) {
            int wantLeft = Math.max(0, Math.min(window, leftSize - cursor));
            int wantRight = Math.max(0, Math.min(window, rightSize - cursor));
            int gotLeft = readFully(left, cursor, leftBuffer, wantLeft);
            int gotRight = readFully(right, cursor, rightBuffer, wantRight);
            if (gotLeft < wantLeft || gotRight < wantRight) {
                throw new IOException("Source under-read at byte " + cursor);
            }
            int common = Math.min(gotLeft, gotRight);

            for (int i = 0; i < common; i++) {
                if (leftBuffer[i] != rightBuffer[i]) {
                    if (runStart < 0) runStart = cursor + i;
                } else if (runStart >= 0) {
                    add(deltas, DiffKind.CHANGE, runStart, cursor + i, runStart, cursor + i);
                    runStart = -1;
                }
            }

            int consumed = Math.max(gotLeft, gotRight);
            if (consumed == 0) {
                throw new IOException("Source under-read at byte " + cursor);
            }

            if (gotLeft > common || gotRight > common) {
                // One side has bytes past the common window, so its tail from
                // here to its end is pure insert/delete on the other side.
                if (runStart >= 0 && runStart < cursor + common) {
                    add(deltas, DiffKind.CHANGE, runStart, cursor + common,
                            runStart, cursor + common);
                    runStart = -1;
                }
                if (gotLeft > common) {
                    add(deltas, DiffKind.DELETE,
                            cursor + common, cursor + gotLeft,
                            rightSize, rightSize);
                } else {
                    add(deltas, DiffKind.INSERT,
                            leftSize, leftSize,
                            cursor + common, cursor + gotRight);
                }
            }

            // Only the bytes actually consumed are compared; if a read came
            // back short mid-file, the next iteration would repeat the same
            // offset and still make progress because the source is positional.
            cursor = Math.max(cursor + 1, cursor + consumed);
        }

        if (runStart >= 0) {
            add(deltas, DiffKind.CHANGE, runStart, Math.min(leftSize, limit),
                    runStart, Math.min(rightSize, limit));
        }
        return deltas;
    }

    /** Reads exactly {@code want} bytes or fails at EOF. */
    private static int readFully(PagedSource source, int offset, byte[] target, int want)
            throws IOException {
        if (want == 0) return 0;
        int total = 0;
        while (total < want) {
            int n = source.read(offset + (long) total, target, total, want - total);
            if (n < 0) break;
            if (n == 0) break;
            total += n;
        }
        return total;
    }

    private static int checkedSize(PagedSource source) throws IOException {
        long size = source.size();
        if (size < 0) {
            throw new IOException("Source reports a negative size: " + size);
        }
        if (size > Integer.MAX_VALUE) {
            throw new IOException("Source too large for byte diff: " + size);
        }
        return (int) size;
    }

    private static void add(List<DiffDelta> deltas, DiffKind kind,
                            int oldStart, int oldEnd, int newStart, int newEnd) {
        if (oldStart == oldEnd && newStart == newEnd) return;
        if (!deltas.isEmpty()) {
            DiffDelta last = deltas.get(deltas.size() - 1);
            if (last.kind == kind
                    && last.oldEnd == oldStart
                    && last.newEnd == newStart) {
                deltas.set(deltas.size() - 1,
                        new DiffDelta(kind, last.oldStart, oldEnd, last.newStart, newEnd));
                return;
            }
        }
        deltas.add(new DiffDelta(kind, oldStart, oldEnd, newStart, newEnd));
    }
}
