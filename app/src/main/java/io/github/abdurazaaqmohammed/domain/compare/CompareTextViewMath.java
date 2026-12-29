package io.github.abdurazaaqmohammed.domain.compare;

import com.github.difflib.text.DiffRow;

import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;

/**
 * Pure view calculations for the text comparison screen.
 * Zoom clamping and gutter sizing stay in the shared horizontal scroll controller.
 */
public final class CompareTextViewMath {

    public static final CompareTextViewMath defaultInstance = new CompareTextViewMath();

    private CompareTextViewMath() {
    }

    /**
     * Finds the next matching row index from the last position in the given direction.
     * Returns -1 when no row matches.
     */
    public int findNextMatch(List<LineDiff> rows, String needle, boolean matchCase,
                             int lastSearchIndex, int direction) {
        int size = rows.size();
        for (int offset = 0; offset < size; offset++) {
            int index = direction > 0
                    ? Math.floorMod(lastSearchIndex + 1 + offset, size)
                    : Math.floorMod(lastSearchIndex - 1 - offset, size);
            LineDiff line = rows.get(index);
            if (contains(line.oldLine, needle, matchCase)
                    || contains(line.newLine, needle, matchCase)) {
                return index;
            }
        }
        return -1;
    }

    private static boolean contains(String text, String needle, boolean matchCase) {
        if (text == null) return false;
        return (matchCase ? text : text.toLowerCase(Locale.ROOT)).contains(needle);
    }

    /**
     * Parses a 1-based line number into a 0-based row index within the row count.
     * Throws NumberFormatException for non-numeric or out-of-range values.
     */
    public int parseJumpLineIndex(CharSequence raw, int rowCount) {
        if (raw == null) throw new NumberFormatException("null line number");
        int line = Integer.parseInt(raw.toString().trim());
        if (line < 1 || line > rowCount) throw new NumberFormatException("line out of range");
        return line - 1;
    }

    /** Decides whether one sub-line of a unified diff tag can take selection. */
    public boolean isUnifiedSubLineAvailable(DiffRow.Tag tag, int subLine) {
        if (tag == null) return false;
        if (tag == DiffRow.Tag.EQUAL || tag == DiffRow.Tag.DELETE) return subLine == 0;
        if (tag == DiffRow.Tag.INSERT) return subLine == 1;
        return subLine == 0 || subLine == 1;
    }

    /** Returns the unified sub-line index at a vertical position inside a row. */
    public int detectUnifiedSubLine(float yInRecycler, float itemTop, float rowOldBottom,
                                    boolean rowNewVisible, boolean rowOldVisible) {
        if (!rowNewVisible) return 0;
        if (!rowOldVisible) return 1;
        float splitY = itemTop + rowOldBottom;
        return yInRecycler <= splitY ? 0 : 1;
    }

    /**
     * Joins a clamped half-open slice of lines with newlines.
     * Returns null when the clamped range is empty.
     */
    public String blockTextSlice(List<String> lines, int startInclusive, int endExclusive) {
        int start = Math.max(0, startInclusive);
        int end = Math.min(lines.size(), endExclusive);
        if (end <= start) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < end; i++) {
            if (i > start) sb.append('\n');
            sb.append(lines.get(i));
        }
        return sb.toString();
    }
}
