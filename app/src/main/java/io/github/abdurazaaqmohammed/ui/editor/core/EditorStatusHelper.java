package io.github.abdurazaaqmohammed.ui.editor.core;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Pure-Java helpers behind the editor status strip: cursor label formatting and
 * Jump-to-Line parsing.
 *
 * <p>Line-ending and encoding state are deliberately not re-derived here. The
 * fragment reads them from the editor itself ({@code CodeEditor.getLineSeparator()}
 * and the tab's {@code TextFileEncoding}), both O(1), so cursor movement never
 * scans the document. Switching the line ending reuses Sora's
 * {@code setLineSeparator} — the same mechanism as the existing linebreak
 * menu — instead of rewriting the whole buffer, which preserves undo history
 * and the cursor position and is what the save path actually writes.</p>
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
