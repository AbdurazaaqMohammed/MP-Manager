package io.github.abdurazaaqmohammed.ui.editor.diff;

/**
 * Pure state and range model for free multi-line text selection locked within
 * a single column of the DEX diff viewer (left/old side, right/new side, or
 * unified single-column view). Keeps selection ordering, line highlight spans,
 * word-boundary expansion, select-all bounds, and clipboard extraction
 * independent of Android view coordinates.
 */
public final class DiffColumnSelection {

    public static final int SIDE_NONE = 0;
    public static final int SIDE_LEFT = 1;
    public static final int SIDE_RIGHT = 2;
    public static final int SIDE_UNIFIED = 3;

    /** Logical boundary inside a single diff column. */
    static final class Pos implements Comparable<Pos> {
        final int row;
        final int subLine;
        final int offset;

        Pos(int row, int subLine, int offset) {
            this.row = row;
            this.subLine = subLine;
            this.offset = Math.max(0, offset);
        }

        @Override
        public int compareTo(Pos other) {
            if (row != other.row) return Integer.compare(row, other.row);
            if (subLine != other.subLine) return Integer.compare(subLine, other.subLine);
            return Integer.compare(offset, other.offset);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Pos other)) return false;
            return row == other.row && subLine == other.subLine && offset == other.offset;
        }

        @Override
        public int hashCode() {
            int result = row;
            result = 31 * result + subLine;
            result = 31 * result + offset;
            return result;
        }
    }

    /** Data source supplying per-row lines and side availability. */
    interface LineSource {
        int getRowCount();

        boolean isUnifiedMode();

        boolean isLineAvailable(int row, int side, int subLine);

        String getLineText(int row, int side, int subLine);
    }

    private int activeSide = SIDE_NONE;
    private Pos anchor;
    private Pos focus;

    boolean isActive() {
        return activeSide != SIDE_NONE && anchor != null && focus != null;
    }

    int getActiveSide() {
        return activeSide;
    }

    boolean isSideActive(int side) {
        return isActive() && activeSide == side;
    }

    void setSelection(int side, Pos start, Pos end) {
        if (side == SIDE_NONE || start == null || end == null) {
            clear();
            return;
        }
        activeSide = side;
        anchor = start;
        focus = end;
    }

    void clear() {
        activeSide = SIDE_NONE;
        anchor = null;
        focus = null;
    }

    Pos getStart() {
        if (!isActive()) return null;
        return anchor.compareTo(focus) <= 0 ? anchor : focus;
    }

    Pos getEnd() {
        if (!isActive()) return null;
        return anchor.compareTo(focus) <= 0 ? focus : anchor;
    }

    /**
     * Moves either the visual start boundary or visual end boundary, returning
     * whether the moving handle crossed past the opposite boundary so the
     * caller can swap which handle is considered active during a drag.
     */
    boolean moveBoundary(boolean movingStart, Pos target) {
        Pos curStart = getStart();
        Pos curEnd = getEnd();
        if (curStart == null || curEnd == null || target == null) return false;
        if (movingStart) {
            boolean crossed = target.compareTo(curEnd) > 0;
            anchor = curEnd;
            focus = target;
            return crossed;
        } else {
            boolean crossed = target.compareTo(curStart) < 0;
            anchor = curStart;
            focus = target;
            return crossed;
        }
    }

    /**
     * Selects all available lines within {@code targetSide} from the first
     * non-filler line to the very end of the last non-filler line.
     */
    boolean selectAll(LineSource source, int targetSide) {
        if (source == null || targetSide == SIDE_NONE) return false;
        int rowCount = source.getRowCount();
        Pos first = null;
        Pos last = null;
        int maxSub = source.isUnifiedMode() ? 2 : 1;
        for (int r = 0; r < rowCount; r++) {
            for (int sub = 0; sub < maxSub; sub++) {
                if (!source.isLineAvailable(r, targetSide, sub)) continue;
                String text = source.getLineText(r, targetSide, sub);
                if (first == null) first = new Pos(r, sub, 0);
                last = new Pos(r, sub, text.length());
            }
        }
        if (first == null || last == null) return false;
        activeSide = targetSide;
        anchor = first;
        focus = last;
        return true;
    }

    /**
     * Returns {@code [selStart, selEnd]} within {@code lineLength} for the
     * given {@code (row, side, subLine)}, or {@code null} when untouched.
     */
    int[] getLineSelectionRange(int row, int side, int subLine, int lineLength) {
        if (!isSideActive(side) || lineLength <= 0) return null;
        Pos start = getStart();
        Pos end = getEnd();
        if (start == null || end == null || start.compareTo(end) >= 0) return null;

        int rowCmpStart = compareLine(row, subLine, start);
        int rowCmpEnd = compareLine(row, subLine, end);
        if (rowCmpStart < 0 || rowCmpEnd > 0) return null;

        int s = (row == start.row && subLine == start.subLine)
                ? Math.min(start.offset, lineLength) : 0;
        int e = (row == end.row && subLine == end.subLine)
                ? Math.min(end.offset, lineLength) : lineLength;
        return s < e ? new int[]{s, e} : null;
    }

    private static int compareLine(int row, int subLine, Pos p) {
        if (row != p.row) return Integer.compare(row, p.row);
        return Integer.compare(subLine, p.subLine);
    }

    /** Extracts clean selected text for {@link #activeSide}, skipping synthetic filler rows. */
    String extractSelectedText(LineSource source) {
        if (!isActive() || source == null) return "";
        Pos start = getStart();
        Pos end = getEnd();
        if (start == null || end == null || start.compareTo(end) >= 0) return "";

        StringBuilder sb = new StringBuilder();
        boolean firstAppended = false;
        int maxSub = source.isUnifiedMode() ? 2 : 1;
        int endRow = Math.min(end.row, source.getRowCount() - 1);
        for (int r = Math.max(0, start.row); r <= endRow; r++) {
            for (int sub = 0; sub < maxSub; sub++) {
                if (r == start.row && sub < start.subLine) continue;
                if (r == end.row && sub > end.subLine) break;
                if (!source.isLineAvailable(r, activeSide, sub)) continue;

                String text = source.getLineText(r, activeSide, sub);
                int s = (r == start.row && sub == start.subLine)
                        ? Math.min(start.offset, text.length()) : 0;
                int e = (r == end.row && sub == end.subLine)
                        ? Math.min(end.offset, text.length()) : text.length();
                if (e < s) continue;

                if (firstAppended) sb.append('\n');
                sb.append(text, s, e);
                firstAppended = true;
            }
        }
        return sb.toString();
    }

    /**
     * Expands an offset inside {@code text} to the word or token around it.
     * Falls back to {@code [0, text.length()]} when the line only holds blanks.
     */
    static int[] expandWordBounds(String text, int offset) {
        if (text == null || text.isEmpty()) return new int[]{0, 0};
        int len = text.length();
        int idx = Math.max(0, Math.min(offset, len - 1));
        if (Character.isWhitespace(text.charAt(idx))) {
            int probe = idx;
            while (probe < len && Character.isWhitespace(text.charAt(probe))) probe++;
            if (probe < len) {
                idx = probe;
            } else {
                probe = idx;
                while (probe >= 0 && Character.isWhitespace(text.charAt(probe))) probe--;
                if (probe < 0) return new int[]{0, len};
                idx = probe;
            }
        }
        char c = text.charAt(idx);
        if (isWordChar(c)) {
            int start = idx;
            while (start > 0 && isWordChar(text.charAt(start - 1))) start--;
            int end = idx + 1;
            while (end < len && isWordChar(text.charAt(end))) end++;
            return new int[]{start, end};
        }
        return new int[]{idx, idx + 1};
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }
}
