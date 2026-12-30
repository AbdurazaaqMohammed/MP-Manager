package io.github.abdurazaaqmohammed.ui.editor.core;

import android.graphics.Paint;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.editor.HangingIndentWordwrapLayoutRules;
import io.github.rosemoe.sora.lang.styling.inlayHint.InlayHint;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentLine;
import io.github.rosemoe.sora.widget.layout.Row;
import io.github.rosemoe.sora.lang.analysis.StyleUpdateRange;

/**
 * Pure row-break and chunk-planning helpers for {@link HangingIndentWordwrapLayout}.
 */
final class WordwrapChunkHelper {

    static final class InvalidatePlan {
        final List<Integer> lines;
        final int firstLine;
        final boolean asyncNeeded;

        InvalidatePlan(List<Integer> lines, int firstLine, boolean asyncNeeded) {
            this.lines = lines;
            this.firstLine = firstLine;
            this.asyncNeeded = asyncNeeded;
        }
    }

    private WordwrapChunkHelper() {
    }

    static int computeHeadEndLine(@NonNull Content content, int lineCount,
                                  int syncLineThreshold, int syncCharThreshold) {
        int maxLines = Math.min(lineCount, syncLineThreshold);
        int chars = 0;
        int end = 0;
        while (end < maxLines) {
            int lineLen = content.getColumnCount(end);
            if (end > 0 && chars + lineLen > syncCharThreshold) break;
            if (end == 0 && lineLen > syncCharThreshold) return 0;
            chars += lineLen + 1;
            end++;
        }
        return end;
    }

    static InvalidatePlan planInvalidate(@NonNull Content text, @NonNull StyleUpdateRange range,
                                         int syncLineThreshold, int syncCharThreshold) {
        int maxLine = Math.max(0, text.getLineCount() - 1);
        kotlin.collections.IntIterator it = range.lineIndexIterator(maxLine);
        List<Integer> lines = new ArrayList<>();
        int firstLine = Integer.MAX_VALUE;
        boolean asyncNeeded = false;
        while (it.hasNext()) {
            int line = it.nextInt();
            if (line < firstLine) firstLine = line;
            if (line >= 0 && line <= maxLine && text.getColumnCount(line) > syncCharThreshold) {
                asyncNeeded = true;
                break;
            }
            lines.add(line);
            if (lines.size() >= syncLineThreshold) {
                asyncNeeded = true;
                break;
            }
        }
        return new InvalidatePlan(lines, firstLine, asyncNeeded);
    }

    static Row buildFallbackRow(@Nullable Content text, int lineIndex,
                                int maxFallbackCols, List<InlayHint> hints) {
        Row r = new Row();
        r.lineIndex = lineIndex;
        r.isLeadingRow = true;
        r.isTrailingRow = true;
        r.startColumn = 0;
        r.endColumn = text != null && lineIndex >= 0 && lineIndex < text.getLineCount()
                ? Math.min(text.getColumnCount(lineIndex), maxFallbackCols) : 0;
        r.inlayHints = hints;
        r.renderTranslateX = 0f;
        return r;
    }

    static int findFastRowEndWithTabs(
            @NonNull ContentLine line,
            int startCol,
            int lineLen,
            float maxWidth,
            @NonNull Paint paint,
            float spaceWidth,
            int tabWidth,
            boolean antiWordBreaking,
            int maxWordBacktrack,
            @NonNull char[] sliceBuf,
            int windowLen,
            @NonNull float[] measuredOut) {
        float used = 0f;
        int rel = 0;
        float tabAdvance = Math.max(1, tabWidth) * spaceWidth;
        while (rel < windowLen) {
            if (sliceBuf[rel] == '\t') {
                if (rel > 0 && used + tabAdvance > maxWidth) {
                    measuredOut[0] = used;
                    return startCol + rel;
                }
                used += tabAdvance;
                rel++;
                if (used >= maxWidth) {
                    measuredOut[0] = used;
                    return startCol + rel;
                }
                continue;
            }
            int segEnd = rel + 1;
            while (segEnd < windowLen && sliceBuf[segEnd] != '\t') {
                segEnd++;
            }
            int segLen = segEnd - rel;
            float remaining = Math.max(1f, maxWidth - used);
            int fit = paint.breakText(sliceBuf, rel, segLen, remaining, measuredOut);
            if (fit < segLen) {
                if (rel > 0 && fit <= 0) {
                    measuredOut[0] = used;
                    return startCol + rel;
                }
                fit = adjustFastBreakColumn(line, startCol + rel, lineLen, sliceBuf, rel, segLen,
                        fit, true, antiWordBreaking, maxWordBacktrack);
                measuredOut[0] = used + measuredOut[0];
                return startCol + rel + fit;
            }
            used += measuredOut[0];
            rel = segEnd;
        }
        measuredOut[0] = used;
        return startCol + windowLen;
    }

    static int adjustFastBreakColumn(
            @NonNull ContentLine line,
            int absSegmentStart,
            int lineLen,
            @NonNull char[] sliceBuf,
            int bufOffset,
            int segmentLen,
            int fit,
            boolean segmentEndsBeforeLimit,
            boolean antiWordBreaking,
            int maxWordBacktrack) {
        if (fit <= 0) {
            fit = 1;
        }
        int endAbs = absSegmentStart + fit;
        if (endAbs < lineLen
                && Character.isHighSurrogate(line.charAt(endAbs - 1))
                && Character.isLowSurrogate(line.charAt(endAbs))) {
            if (fit > 1) {
                fit--;
            } else if (absSegmentStart + 2 <= lineLen) {
                fit = 2;
            }
        }
        if (antiWordBreaking && (segmentEndsBeforeLimit || fit < segmentLen) && absSegmentStart + fit < lineLen) {
            char before = sliceBuf[bufOffset + fit - 1];
            char after = line.charAt(absSegmentStart + fit);
            if (HangingIndentWordwrapLayoutRules.defaultInstance.isBreakableWordChar(before)
                    && HangingIndentWordwrapLayoutRules.defaultInstance.isBreakableWordChar(after)) {
                int back = fit - 1;
                while (back > 0 && (fit - back) <= maxWordBacktrack
                        && HangingIndentWordwrapLayoutRules.defaultInstance.isBreakableWordChar(sliceBuf[bufOffset + back - 1])) {
                    back--;
                }
                if (back > 0
                        && !HangingIndentWordwrapLayoutRules.defaultInstance.isBreakableWordChar(sliceBuf[bufOffset + back - 1])
                        && (fit - back) <= maxWordBacktrack) {
                    fit = back;
                }
            }
        }
        return fit;
    }
}
