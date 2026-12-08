package io.github.abdurazaaqmohammed.ui.editor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Pure-Java status strip helpers for {@link UnifiedEditorFragment}:
 * line-ending detection & conversion (LF / CRLF), encoding list (UTF-8, GBK, UTF-16, ISO-8859-1),
 * cursor formatting, and Jump-to-Line parsing.
 */
public final class EditorStatusHelper {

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

    public static final List<String> SUPPORTED_CHARSETS = Collections.unmodifiableList(
            Arrays.asList("UTF-8", "GBK", "UTF-16", "ISO-8859-1"));

    private EditorStatusHelper() {
    }

    @NonNull
    public static LineEnding detectLineEnding(@Nullable CharSequence text) {
        if (text == null || text.length() == 0) {
            return LineEnding.LF;
        }
        for (int i = 0; i < text.length() - 1; i++) {
            if (text.charAt(i) == '\r' && text.charAt(i + 1) == '\n') {
                return LineEnding.CRLF;
            }
        }
        return LineEnding.LF;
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
