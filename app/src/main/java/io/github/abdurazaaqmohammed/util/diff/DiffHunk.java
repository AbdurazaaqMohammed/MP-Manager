package io.github.abdurazaaqmohammed.util.diff;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A block of nearby deltas, in the same 0-based / exclusive-end convention
 * as {@link DiffDelta}.
 *
 * <p>A hunk spans only the change itself: from the first grouped delta's
 * start to the last grouped delta's end. It does not include the surrounding
 * unchanged context elements; a renderer that wants to show context expands
 * the hunk's ranges by that many elements itself.
 *
 * <p>Renderers (unified export, dual-pane Bezier view, minimap) need "one
 * change region" rather than every individual delta: a delete followed by an
 * insert three lines later is one block to look at. {@link #group} performs
 * that merge. Deltas closer than {@code 2 * context} are joined, which is the
 * same rule a unified diff uses for hunk splitting; {@code context} there is
 * only the merge threshold, not elements stored in the hunk.
 */
public final class DiffHunk {

    public final DiffKind kind;
    public final int oldStart;
    public final int oldEnd;
    public final int newStart;
    public final int newEnd;
    /** Index of the first delta of this hunk in the source delta list. */
    public final int firstDelta;

    public DiffHunk(DiffKind kind, int oldStart, int oldEnd, int newStart, int newEnd,
                    int firstDelta) {
        this.kind = Objects.requireNonNull(kind, "kind");
        if (oldStart < 0 || oldEnd < oldStart) {
            throw new IllegalArgumentException("Bad old range " + oldStart + ".." + oldEnd);
        }
        if (newStart < 0 || newEnd < newStart) {
            throw new IllegalArgumentException("Bad new range " + newStart + ".." + newEnd);
        }
        if (firstDelta < 0) {
            throw new IllegalArgumentException("Bad firstDelta " + firstDelta);
        }
        this.oldStart = oldStart;
        this.oldEnd = oldEnd;
        this.newStart = newStart;
        this.newEnd = newEnd;
        this.firstDelta = firstDelta;
    }

    public int oldCount() {
        return oldEnd - oldStart;
    }

    public int newCount() {
        return newEnd - newStart;
    }

    /**
     * Groups ordered deltas into hunks. Consecutive deltas are merged while
     * the unchanged gap between them is at most {@code 2 * context} elements
     * on the old side (the new side gap follows from the same rule because
     * deltas are aligned).
     *
     * @param deltas  ordered, non-overlapping deltas
     * @param context merge threshold, >= 0: deltas whose unchanged gap is at
     *                most {@code 2 * context} elements join one hunk. The
     *                returned hunks contain only the change span; context
     *                elements themselves are not included in their ranges
     */
    public static List<DiffHunk> group(List<DiffDelta> deltas, int context) {
        if (context < 0) throw new IllegalArgumentException("context must not be negative");
        List<DiffHunk> hunks = new ArrayList<>();
        if (deltas == null || deltas.isEmpty()) return hunks;

        int start = 0;
        int n = deltas.size();
        while (start < n) {
            DiffDelta first = deltas.get(start);
            int oldStart = first.oldStart;
            int newStart = first.newStart;
            int oldEnd = first.oldEnd;
            int newEnd = first.newEnd;
            boolean hasInsert = first.kind == DiffKind.INSERT;
            boolean hasDelete = first.kind == DiffKind.DELETE;
            boolean hasChange = first.kind == DiffKind.CHANGE;

            int next = start + 1;
            while (next < n) {
                DiffDelta delta = deltas.get(next);
                int gapOld = delta.oldStart - oldEnd;
                int gapNew = delta.newStart - newEnd;
                if (gapOld > 2L * context || gapNew > 2L * context) break;
                oldEnd = delta.oldEnd;
                newEnd = delta.newEnd;
                if (delta.kind == DiffKind.INSERT) hasInsert = true;
                else if (delta.kind == DiffKind.DELETE) hasDelete = true;
                else hasChange = true;
                next++;
            }

            DiffKind kind;
            if (hasChange || (hasInsert && hasDelete)) kind = DiffKind.CHANGE;
            else if (hasDelete) kind = DiffKind.DELETE;
            else kind = DiffKind.INSERT;

            hunks.add(new DiffHunk(kind, oldStart, oldEnd, newStart, newEnd, start));
            start = next;
        }
        return hunks;
    }
}
