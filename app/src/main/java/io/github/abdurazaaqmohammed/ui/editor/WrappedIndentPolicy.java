package io.github.abdurazaaqmohammed.ui.editor;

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
}
