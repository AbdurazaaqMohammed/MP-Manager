package io.github.abdurazaaqmohammed.util.diff;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.util.text.TextDiffEngine;

/**
 * Adapter from the text comparator's row model to the shared
 * {@link DiffDelta} model, in line units.
 *
 * <p>The text engine still owns line matching (whitespace modes, case
 * matching, patience anchors); this class only normalises its output so the
 * rest of the app (unified export, minimap, hunk renderers, reports) works
 * against one delta shape regardless of the feature that produced it.
 */
public final class LineDeltas {

    private LineDeltas() {
    }

    /**
     * Converts ordered text rows into line deltas.
     *
     * <p>Pass the unfiltered row list ({@code FilterMode.ALL}); filtered rows
     * leave gaps that would be reported as changes.
     */
    public static List<DiffDelta> fromRows(List<TextDiffEngine.DiffLine> rows) {
        List<DiffDelta> out = new ArrayList<>();
        if (rows == null || rows.isEmpty()) return out;

        int oldCursor = 0;
        int newCursor = 0;
        boolean pending = false;
        int oldStart = 0;
        int oldEnd = 0;
        int newStart = 0;
        int newEnd = 0;

        for (TextDiffEngine.DiffLine row : rows) {
            int oldIndex = row.oldNumber > 0 ? row.oldNumber - 1 : -1;
            int newIndex = row.newNumber > 0 ? row.newNumber - 1 : -1;

            if (row.tag == com.github.difflib.text.DiffRow.Tag.EQUAL) {
                if (pending) {
                    addDelta(out, oldStart, oldEnd, newStart, newEnd);
                    pending = false;
                }
                if (oldIndex >= 0) oldCursor = oldIndex + 1;
                if (newIndex >= 0) newCursor = newIndex + 1;
                continue;
            }

            if (!pending) {
                pending = true;
                // Start from this row's own indices, not the cursor left by the
                // previous row: the cursor points just past the previous EQUAL
                // row, so starting there would bridge any lines the text engine
                // dropped between that row and this one (for example blank
                // lines dropped under WHITESPACE_EMPTY) into this delta. The
                // cursor is only the insertion/deletion point for the side a
                // pure insert/delete row does not carry.
                oldStart = oldIndex >= 0 ? oldIndex : oldCursor;
                oldEnd = oldStart;
                newStart = newIndex >= 0 ? newIndex : newCursor;
                newEnd = newStart;
            }
            if (oldIndex >= 0) {
                oldStart = Math.min(oldStart, oldIndex);
                oldEnd = Math.max(oldEnd, oldIndex + 1);
                oldCursor = Math.max(oldCursor, oldIndex + 1);
            }
            if (newIndex >= 0) {
                newStart = Math.min(newStart, newIndex);
                newEnd = Math.max(newEnd, newIndex + 1);
                newCursor = Math.max(newCursor, newIndex + 1);
            }
        }
        if (pending) addDelta(out, oldStart, oldEnd, newStart, newEnd);
        return out;
    }

    /** Convenience: rows -> deltas -> hunks with the given context. */
    public static List<DiffHunk> toHunks(List<TextDiffEngine.DiffLine> rows, int context) {
        return DiffHunk.group(fromRows(rows), context);
    }

    private static void addDelta(List<DiffDelta> out, int oldStart, int oldEnd,
                                 int newStart, int newEnd) {
        int oldCount = oldEnd - oldStart;
        int newCount = newEnd - newStart;
        if (oldCount == 0 && newCount == 0) return;
        DiffKind kind;
        if (oldCount == 0) kind = DiffKind.INSERT;
        else if (newCount == 0) kind = DiffKind.DELETE;
        else kind = DiffKind.CHANGE;
        DiffDelta delta = new DiffDelta(kind, oldStart, oldEnd, newStart, newEnd);
        // Adjacent deltas of the same kind are one change when the text engine
        // splits them between rows (for example delete rows followed by
        // insert rows inside one changed block).
        if (!out.isEmpty()) {
            DiffDelta last = out.get(out.size() - 1);
            if (last.kind == kind
                    && last.oldEnd == delta.oldStart
                    && last.newEnd == delta.newStart) {
                out.set(out.size() - 1, new DiffDelta(kind,
                        last.oldStart, delta.oldEnd, last.newStart, delta.newEnd));
                return;
            }
        }
        out.add(delta);
    }
}
