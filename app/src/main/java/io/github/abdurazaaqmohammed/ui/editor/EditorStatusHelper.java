package io.github.abdurazaaqmohammed.ui.editor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Pure-Java formatting and parsing helpers for the editor bottom status strip.
 */
public final class EditorStatusHelper {

    private EditorStatusHelper() {
    }

    @NonNull
    public static String formatCursorLabel(int zeroBasedLine, int zeroBasedColumn) {
        int line = Math.max(0, zeroBasedLine) + 1;
        int col = Math.max(0, zeroBasedColumn) + 1;
        return "Ln " + line + ", Col " + col;
    }

    @NonNull
    public static String formatLineSeparatorName(@Nullable String separatorEnumName) {
        if ("CRLF".equalsIgnoreCase(separatorEnumName)) return "CRLF";
        if ("CR".equalsIgnoreCase(separatorEnumName)) return "CR";
        return "LF";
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
            int col1 = parts.length == 2 && !parts[1].trim().isEmpty()
                    ? Integer.parseInt(parts[1].trim()) : 1;
            int safeMax = Math.max(1, maxLines);
            int zeroLine = Math.max(0, Math.min(safeMax - 1, line1 - 1));
            int zeroCol = Math.max(0, col1 - 1);
            return new int[]{zeroLine, zeroCol};
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
