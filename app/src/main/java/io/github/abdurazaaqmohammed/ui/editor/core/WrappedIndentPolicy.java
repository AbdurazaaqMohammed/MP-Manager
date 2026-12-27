package io.github.abdurazaaqmohammed.ui.editor.core;

/**
 * Pure-Java policy helpers for visual continuation indentation of wrapped lines.
 *
 * <p>All calculations operate solely on read-only line prefixes and pixel geometry
 * so wrapped continuation rows align visually with the first non-whitespace
 * character of their logical parent line without modifying document text.
 */
public final class WrappedIndentPolicy {

    private WrappedIndentPolicy() {
    }

    /**
     * Counts leading space ({@code ' '}) and tab ({@code '\t'}) characters at the
     * beginning of {@code line}. Returns {@code 0} for {@code null}, empty, or
     * whitespace-only lines so pure-whitespace lines do not carry empty hanging indents.
     */
    public static int countLeadingWhitespace(CharSequence line) {
        if (line == null) {
            return 0;
        }
        int len = line.length();
        int idx = 0;
        while (idx < len) {
            char c = line.charAt(idx);
            if (c != ' ' && c != '\t') {
                return idx;
            }
            idx++;
        }
        return 0;
    }

    /**
     * Computes the horizontal pixel translation ({@code renderTranslateX}) to apply
     * to wrapped continuation rows of a logical line.
     *
     * @param leadingWhitespacePx exact measured pixel width of leading indentation
     * @param availableWidthPx layout viewport width in pixels
     * @param minContinuationTextWidthPx minimum horizontal room preserved for wrapped text
     * @return clamped non-negative visual X offset in pixels
     */
    public static float computeVisualIndentWidth(
            float leadingWhitespacePx,
            float availableWidthPx,
            float minContinuationTextWidthPx) {
        if (leadingWhitespacePx <= 0f || availableWidthPx <= 0f) {
            return 0f;
        }
        float safeMinText = Math.max(0f, minContinuationTextWidthPx);
        float maxIndent = Math.max(0f, availableWidthPx - safeMinText);
        if (maxIndent <= 0f) {
            return 0f;
        }
        return Math.min(leadingWhitespacePx, maxIndent);
    }

    /**
     * Computes the effective wrapping width in pixels for continuation rows
     * ({@code startColumn > 0}) after reserving visual hanging indent and any
     * soft-wrap indicator width.
     */
    public static int computeContinuationWrapWidth(
            int fullWidthPx,
            float visualIndentPx,
            float miniGraphWidthPx,
            int minWrapWidthPx) {
        int safeMin = Math.max(1, minWrapWidthPx);
        if (fullWidthPx <= safeMin) {
            return safeMin;
        }
        float remaining = fullWidthPx - Math.max(0f, visualIndentPx) - Math.max(0f, miniGraphWidthPx);
        return Math.max(safeMin, (int) Math.floor(remaining));
    }

    /**
     * Picks a non-blank break column for Row 0 when word breaking rewound all the way into
     * leading whitespace ({@code rowEnd <= leadingWhitespaceCols}) despite visible text after
     * {@code leadingWhitespaceCols} fitting within Row 0 ({@code hardEnd > leadingWhitespaceCols}).
     *
     * <p>Prefers breaking right after a code/path separator strictly after
     * {@code leadingWhitespaceCols} in the trailing half of the fitted prefix so Row 0 remains
     * populated and visually readable, falling back to {@code hardEnd} when no separator fits.
     */
    public static int chooseFirstRowBreakAfterLeadingWhitespace(
            CharSequence line,
            int leadingWhitespaceCols,
            int hardEnd,
            int maxLen) {
        if (line == null || leadingWhitespaceCols <= 0) {
            return hardEnd;
        }
        int bound = Math.min(maxLen, line.length());
        int clampedHardEnd = Math.min(hardEnd, bound);
        if (clampedHardEnd <= leadingWhitespaceCols || clampedHardEnd >= bound) {
            return clampedHardEnd;
        }
        int tokenSpan = clampedHardEnd - leadingWhitespaceCols;
        int minBreak = leadingWhitespaceCols + Math.max(1, tokenSpan / 2);
        for (int i = clampedHardEnd - 1; i >= minBreak - 1; i--) {
            char ch = line.charAt(i);
            if (isFirstRowBreakDelimiter(ch) && i + 1 > leadingWhitespaceCols) {
                return i + 1;
            }
        }
        return clampedHardEnd;
    }

    private static boolean isFirstRowBreakDelimiter(char ch) {
        return ch == '.' || ch == '/' || ch == ':' || ch == '='
                || ch == ',' || ch == ';' || ch == ')' || ch == ']'
                || ch == '}' || ch == '-' || ch == '>' || ch == '|'
                || ch == '_';
    }
}
