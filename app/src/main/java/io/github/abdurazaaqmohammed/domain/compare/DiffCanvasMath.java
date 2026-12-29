package io.github.abdurazaaqmohammed.domain.compare;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Pure text and row-mapping math for the dual diff canvas.
 * Holds no Android types so JVM unit tests exercise every branch directly.
 */
public final class DiffCanvasMath {

    private DiffCanvasMath() {
    }

    /** Half-open character ranges highlighted on the left and right lines. */
    public static final class InlineRanges {
        public final int[] leftRanges;
        public final int[] rightRanges;

        public InlineRanges(int[] leftRanges, int[] rightRanges) {
            this.leftRanges = leftRanges;
            this.rightRanges = rightRanges;
        }
    }

    /**
     * Replaces NUL and control characters that Skia either ignores (creating huge
     * invisible wrapped blocks on binary files) or renders poorly, while collapsing
     * long NUL runs so binary headers remain readable next to diffs.
     */
    public static String sanitizeDisplayText(String raw, int maxChars) {
        if (raw == null || raw.isEmpty()) return "";
        int len = Math.min(raw.length(), maxChars);
        boolean needsChange = raw.length() > maxChars;
        if (!needsChange) {
            for (int i = 0; i < len; i++) {
                char c = raw.charAt(i);
                if (c < 0x20 || c == 0x7F) {
                    needsChange = true;
                    break;
                }
            }
        }
        if (!needsChange) return raw;

        StringBuilder sb = new StringBuilder(Math.min(len, 512));
        int i = 0;
        while (i < len) {
            char c = raw.charAt(i);
            if (c == '\0') {
                int j = i + 1;
                while (j < len && raw.charAt(j) == '\0') j++;
                int count = j - i;
                if (count >= 16) {
                    sb.append("[00×").append(count).append(']');
                } else {
                    for (int k = 0; k < count; k++) sb.append('\uFFFD');
                }
                i = j;
                continue;
            }
            if (c == '\t') {
                sb.append("  ");
            } else if (c < 0x20 || c == 0x7F) {
                sb.append('\uFFFD');
            } else {
                sb.append(c);
            }
            i++;
        }
        return sb.toString();
    }

    /** Computes inline character highlight ranges using prefix/suffix trim and bounded LCS. */
    public static InlineRanges computeInlineRanges(String left, String right,
                                                   int maxChars, int maxDpLen) {
        int len1 = Math.min(left.length(), maxChars);
        int len2 = Math.min(right.length(), maxChars);

        int prefix = 0;
        int minLen = Math.min(len1, len2);
        while (prefix < minLen && left.charAt(prefix) == right.charAt(prefix)) {
            prefix++;
        }

        int suffix = 0;
        int maxSuffix = minLen - prefix;
        while (suffix < maxSuffix && left.charAt(len1 - 1 - suffix) == right.charAt(len2 - 1 - suffix)) {
            suffix++;
        }

        int mid1 = len1 - prefix - suffix;
        int mid2 = len2 - prefix - suffix;
        if (mid1 <= 0 && mid2 <= 0) {
            return new InlineRanges(new int[0], new int[0]);
        }
        if (mid1 == 0) {
            return new InlineRanges(new int[0], new int[]{prefix, len2 - suffix});
        }
        if (mid2 == 0) {
            return new InlineRanges(new int[]{prefix, len1 - suffix}, new int[0]);
        }
        if (mid1 > maxDpLen || mid2 > maxDpLen) {
            return new InlineRanges(new int[]{prefix, len1 - suffix}, new int[]{prefix, len2 - suffix});
        }

        // Exact char-level LCS inside the small differing middle region.
        short[][] dp = new short[mid1 + 1][mid2 + 1];
        for (int i = mid1 - 1; i >= 0; i--) {
            char c1 = left.charAt(prefix + i);
            for (int j = mid2 - 1; j >= 0; j--) {
                if (c1 == right.charAt(prefix + j)) {
                    dp[i][j] = (short) (dp[i + 1][j + 1] + 1);
                } else {
                    dp[i][j] = dp[i + 1][j] >= dp[i][j + 1] ? dp[i + 1][j] : dp[i][j + 1];
                }
            }
        }

        boolean[] matchedLeft = new boolean[mid1];
        boolean[] matchedRight = new boolean[mid2];
        int i = 0, j = 0;
        while (i < mid1 && j < mid2) {
            if (left.charAt(prefix + i) == right.charAt(prefix + j)) {
                matchedLeft[i] = true;
                matchedRight[j] = true;
                i++;
                j++;
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                i++;
            } else {
                j++;
            }
        }

        return new InlineRanges(
                collectUnmatchedRanges(matchedLeft, prefix),
                collectUnmatchedRanges(matchedRight, prefix)
        );
    }

    private static int[] collectUnmatchedRanges(boolean[] matched, int offset) {
        List<Integer> ranges = new ArrayList<>();
        int i = 0;
        int n = matched.length;
        while (i < n) {
            if (matched[i]) {
                i++;
                continue;
            }
            int start = offset + i;
            while (i < n && !matched[i]) i++;
            int end = offset + i;
            ranges.add(start);
            ranges.add(end);
        }
        int[] out = new int[ranges.size()];
        for (int k = 0; k < ranges.size(); k++) out[k] = ranges.get(k);
        return out;
    }

    /** Finds the line index that owns a wrapped visual row. */
    public static int findLineForVisualRow(int[] startRows, int row) {
        int idx = Arrays.binarySearch(startRows, row);
        if (idx >= 0) {
            while (idx + 1 < startRows.length - 1 && startRows[idx + 1] == row) idx++;
            return Math.min(idx, startRows.length - 2);
        }
        return Math.max(0, Math.min(startRows.length - 2, -idx - 2));
    }

    /** Finds the hunk index that owns a scroll track row. */
    public static int findHunkForTrackRow(int[] hunkScrollStartRow, int hunkCount, float trackRow) {
        if (hunkCount == 0) return 0;
        int target = (int) Math.floor(trackRow);
        int lo = 0, hi = hunkCount - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (hunkScrollStartRow[mid + 1] <= target) lo = mid + 1;
            else if (hunkScrollStartRow[mid] > target) hi = mid - 1;
            else return mid;
        }
        return Math.max(0, Math.min(hunkCount - 1, lo));
    }

    /** Finds the hunk index that owns a left-pane visual row. */
    public static int findHunkForLeftRow(int[] hunkLeftStartRow, int[] hunkLeftEndRow,
                                        int hunkCount, int leftRow) {
        if (hunkCount == 0) return 0;
        int lo = 0, hi = hunkCount - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (hunkLeftEndRow[mid] <= leftRow) lo = mid + 1;
            else if (hunkLeftStartRow[mid] > leftRow) hi = mid - 1;
            else return mid;
        }
        return Math.max(0, Math.min(hunkCount - 1, lo));
    }

    /** Maps a shared track row to one pane's synchronized scroll offset in pixels. */
    public static float mapPaneScrollY(int hunkIdx, float trackRow, int hunkCount,
                                       int[] hunkScrollStartRow, int[] paneStartRow,
                                       int[] paneEndRow, float rowHeight) {
        if (hunkIdx < 0 || hunkIdx >= hunkCount) return 0f;
        int tStart = hunkScrollStartRow[hunkIdx];
        int tSpan = Math.max(1, hunkScrollStartRow[hunkIdx + 1] - tStart);
        float frac = Math.max(0f, Math.min(1f, (trackRow - tStart) / (float) tSpan));
        int lStart = paneStartRow[hunkIdx];
        int lSpan = paneEndRow[hunkIdx] - lStart;
        return (lStart + frac * lSpan) * rowHeight;
    }
}
