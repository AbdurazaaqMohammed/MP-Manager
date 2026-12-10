package io.github.abdurazaaqmohammed.util.diff;

import java.util.Objects;

/**
 * One changed range between two sequences, in 0-based element units (lines
 * for text, bytes for binary). End offsets are exclusive.
 *
 * <p>The ranges never overlap and are ordered by {@code oldStart} (and then
 * {@code newStart}). A pure insertion has {@code oldStart == oldEnd}; a pure
 * deletion has {@code newStart == newEnd}. Unchanged elements are implied by
 * the gaps between deltas, so the model stays O(changes) instead of O(file).
 *
 * <p>This is the shared unit of the diff kernel: the text comparator, the
 * byte/heap comparator, and future AXML/ARSC/hash views all emit these, and
 * renderers only have to understand this one shape.
 */
public final class DiffDelta {

    public final DiffKind kind;
    public final int oldStart;
    public final int oldEnd;
    public final int newStart;
    public final int newEnd;

    public DiffDelta(DiffKind kind, int oldStart, int oldEnd, int newStart, int newEnd) {
        this.kind = Objects.requireNonNull(kind, "kind");
        if (kind == DiffKind.EQUAL) {
            throw new IllegalArgumentException("EQUAL is not a stored delta");
        }
        if (oldStart < 0 || oldEnd < oldStart) {
            throw new IllegalArgumentException("Bad old range " + oldStart + ".." + oldEnd);
        }
        if (newStart < 0 || newEnd < newStart) {
            throw new IllegalArgumentException("Bad new range " + newStart + ".." + newEnd);
        }
        if (oldStart == oldEnd && newStart == newEnd) {
            throw new IllegalArgumentException("Delta must cover at least one element");
        }
        if (kind == DiffKind.INSERT && oldEnd > oldStart) {
            throw new IllegalArgumentException("INSERT must have an empty old range");
        }
        if (kind == DiffKind.DELETE && newEnd > newStart) {
            throw new IllegalArgumentException("DELETE must have an empty new range");
        }
        if (kind == DiffKind.CHANGE && (oldEnd == oldStart || newEnd == newStart)) {
            throw new IllegalArgumentException("CHANGE must cover both ranges");
        }
        this.oldStart = oldStart;
        this.oldEnd = oldEnd;
        this.newStart = newStart;
        this.newEnd = newEnd;
    }

    /** Number of elements removed from the old sequence. */
    public int oldCount() {
        return oldEnd - oldStart;
    }

    /** Number of elements added on the new sequence. */
    public int newCount() {
        return newEnd - newStart;
    }

    /** True when this block only adds elements. */
    public boolean isInsert() {
        return kind == DiffKind.INSERT;
    }

    /** True when this block only removes elements. */
    public boolean isDelete() {
        return kind == DiffKind.DELETE;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof DiffDelta)) return false;
        DiffDelta that = (DiffDelta) other;
        return kind == that.kind
                && oldStart == that.oldStart
                && oldEnd == that.oldEnd
                && newStart == that.newStart
                && newEnd == that.newEnd;
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, oldStart, oldEnd, newStart, newEnd);
    }

    @Override
    public String toString() {
        return kind + " old[" + oldStart + "," + oldEnd + ") new["
                + newStart + "," + newEnd + ")";
    }
}
