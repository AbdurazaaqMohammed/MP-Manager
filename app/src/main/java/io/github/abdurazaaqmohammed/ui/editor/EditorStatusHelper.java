package io.github.abdurazaaqmohammed.ui.editor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Pure-Java helpers behind the editor status strip: line-ending detection/conversion,
 * cursor label formatting, and Jump-to-Line parsing.
 *
 * <p>Detection deliberately inspects only a bounded prefix. The fragment caches the
 * result and refreshes it on content changes, never on cursor movement, so moving the
 * caret cannot trigger a full-file scan.</p>
 */
public final class EditorStatusHelper {

    /** Maximum characters inspected by {@link #detectLineEnding(CharSequence)}. */
    static final int LINE_ENDING_SAMPLE_LIMIT = 64 * 1024;
    /** Stop after this many line breaks; mixed files use the majority seen so far. */
    private static final int LINE_ENDING_SAMPLE_LINES = 16;

    public enum LineEnding {
        LF("\n", "LF"),
        CRLF("\r\n", "CRLF");

        public final String separator;
        public final String label;

        LineEnding(String separator, String label) {
            this.separator = separator;
            this.label = label;
        }
    }

    private EditorStatusHelper() {
    }

    @NonNull
    public static LineEnding detectLineEnding(@Nullable CharSequence text) {
        if (text == null || text.length() == 0) {
            return LineEnding.LF;
        }
        int limit = Math.min(text.length(), LINE_ENDING_SAMPLE_LIMIT);
        int lf = 0;
        int crlf = 0;
        for (int i = 0; i < limit; i++) {
            if (text.charAt(i) != '\n') continue;
            if (i > 0 && text.charAt(i - 1) == '\r') crlf++;
            else lf++;
            if (lf + crlf >= LINE_ENDING_SAMPLE_LINES) break;
        }
        return crlf > lf ? LineEnding.CRLF : LineEnding.LF;
    }

    @NonNull
    public static String convertLineEndings(@Nullable String text, @NonNull LineEnding target) {
        if (text == null) return "";
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        return target == LineEnding.CRLF ? normalized.replace("\n", "\r\n") : normalized;
    }

    @NonNull
    public static String formatCursorLabel(int zeroBasedLine, int zeroBasedColumn) {
        int line = Math.max(0, zeroBasedLine) + 1;
        int col = Math.max(0, zeroBasedColumn) + 1;
        return "Ln " + line + ", Col " + col;
    }

    /**
     * Parses {@code "line"} or {@code "line:col"} (1-based) into zero-based {@code {line, col}}
     * clamped to {@code [0, maxLines - 1]}, or {@code null} if invalid.
     */
    @Nullable
    public static int[] parseJumpTarget(@Nullable String rawInput, int maxLines) {
        if (rawInput == null) return null;
        String trimmed = rawInput.trim();
        if (trimmed.isEmpty()) return null;
        String[] parts = trimmed.split(":", 2);
        try {
            int line1 = Integer.parseInt(parts[0].trim());
            if (line1 < 1) return null;
            int col1 = parts.length == 2 && !parts[1].trim().isEmpty()
                    ? Integer.parseInt(parts[1].trim()) : 1;
            if (col1 < 1) return null;
            int safeMax = Math.max(1, maxLines);
            int zeroLine = Math.min(safeMax - 1, line1 - 1);
            int zeroCol = col1 - 1;
            return new int[]{zeroLine, zeroCol};
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
