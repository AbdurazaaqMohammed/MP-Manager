package io.github.abdurazaaqmohammed.util.diff;

import java.util.ArrayList;
import java.util.List;

/**
 * A block of nearby deltas, together with the surrounding context, in the
 * same 0-based / exclusive-end convention as {@link DiffDelta}.
 *
 * <p>Renderers (unified export, dual-pane Bezier view, minimap) need "one
 * change region" rather than every individual delta: a delete followed by an
 * insert three lines later is one block to look at. {@link #group} performs
 * that merge. Deltas closer than {@code 2 * context} are joined, which is the
 * same rule a unified diff uses for hunk splitting.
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
        this.kind = kind;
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
     * @param context unchanged elements kept around each hunk, >= 0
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
