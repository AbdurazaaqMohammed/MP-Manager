package io.github.abdurazaaqmohammed.ui.editor.diff;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import com.github.difflib.text.DiffRow;

import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.DiffCanvasMath;
import io.github.abdurazaaqmohammed.util.text.TextDiffEngine;

/**
 * Static Canvas and paint blocks extracted from {@link DualDiffCanvasView}.
 * Methods take explicit parameters so drawing order and paint state stay unchanged.
 */
public final class DualDiffCanvasViewCapHelper {

    private DualDiffCanvasViewCapHelper() {
    }

    /** Supplies cached inline highlight ranges for one pane line. */
    public interface InlineRangesProvider {
        int[] rangesForLine(int lineIdx, boolean isLeft);
    }

    /** Applies light or dark palette colors and stroke styles; returns marker colors. */
    public static int[] applyThemePaints(boolean isDarkTheme,
                                         Paint bgPaint, Paint gutterBgPaint,
                                         Paint equalBlockPaint, Paint equalBorderPaint,
                                         Paint changeBlockPaint, Paint changeBorderPaint,
                                         Paint inlineDiffPaint,
                                         Paint deleteBlockPaint, Paint deleteBorderPaint,
                                         Paint insertBlockPaint, Paint insertBorderPaint,
                                         Paint activeBorderPaint, Paint activeAccentPaint,
                                         Paint minimapBgPaint, Paint minimapThumbPaint,
                                         Paint searchHighlightPaint, Paint textPaint,
                                         Paint lineNumPaint, Paint dividerPaint) {
        int colorChangeMarker;
        int colorDeleteMarker;
        int colorInsertMarker;
        if (isDarkTheme) {
            bgPaint.setColor(0xFF1A1B1E);
            gutterBgPaint.setColor(0xFF121316);
            equalBlockPaint.setColor(0xFF26282E);
            equalBorderPaint.setColor(0xFF33363E);

            changeBlockPaint.setColor(0xFF26486B);
            changeBorderPaint.setColor(0xFF3F74AA);
            inlineDiffPaint.setColor(0xFF3E78B5);
            deleteBlockPaint.setColor(0xFF59252A);
            deleteBorderPaint.setColor(0xFFA8424B);
            insertBlockPaint.setColor(0xFF204D36);
            insertBorderPaint.setColor(0xFF388E60);

            activeBorderPaint.setColor(0xFFFFCA28);
            activeAccentPaint.setColor(0xFFFFB300);

            minimapBgPaint.setColor(0xFF141518);
            minimapThumbPaint.setColor(0x44FFFFFF);
            colorChangeMarker = 0xFF4C8ED9;
            colorDeleteMarker = 0xFFE5534B;
            colorInsertMarker = 0xFF3FB950;

            searchHighlightPaint.setColor(0x66FFC107);
            textPaint.setColor(0xFFDCDFE4);
            lineNumPaint.setColor(0xFF8C929C);
            dividerPaint.setColor(0xFF2F3238);
        } else {
            bgPaint.setColor(0xFFFAFAFA);
            gutterBgPaint.setColor(0xFFE3E5E8);
            equalBlockPaint.setColor(0xFFF0F1F3);
            equalBorderPaint.setColor(0xFFD6D9DF);

            changeBlockPaint.setColor(0xFFD6E6F5);
            changeBorderPaint.setColor(0xFF6BA3D6);
            inlineDiffPaint.setColor(0xFF9AC4EC);
            deleteBlockPaint.setColor(0xFFFADAD8);
            deleteBorderPaint.setColor(0xFFD96B68);
            insertBlockPaint.setColor(0xFFD4F2DC);
            insertBorderPaint.setColor(0xFF4CA868);

            activeBorderPaint.setColor(0xFFE65100);
            activeAccentPaint.setColor(0xFFFF8F00);

            minimapBgPaint.setColor(0xFFE9EBEE);
            minimapThumbPaint.setColor(0x33000000);
            colorChangeMarker = 0xFF2176D2;
            colorDeleteMarker = 0xFFD32F2F;
            colorInsertMarker = 0xFF2E7D32;

            searchHighlightPaint.setColor(0x88FFEB3B);
            textPaint.setColor(0xFF1F2328);
            lineNumPaint.setColor(0xFF656D76);
            dividerPaint.setColor(0xFFD0D7DE);
        }

        for (Paint p : new Paint[]{equalBorderPaint, changeBorderPaint, deleteBorderPaint, insertBorderPaint}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.25f);
        }
        activeBorderPaint.setStyle(Paint.Style.STROKE);
        activeBorderPaint.setStrokeWidth(3f);
        dividerPaint.setStrokeWidth(2f);
        return new int[]{colorChangeMarker, colorDeleteMarker, colorInsertMarker};
    }

    /** Draws visible hunk row backgrounds, center Bezier ribbons, and active accent bars. */
    public static void drawHunkRibbons(Canvas canvas, List<TextDiffEngine.DiffHunk> hunks,
                                       int[] hunkScrollStartRow,
                                       int[] hunkLeftStartRow, int[] hunkLeftEndRow,
                                       int[] hunkRightStartRow, int[] hunkRightEndRow,
                                       float rowHeight, float leftScrollY, float rightScrollY,
                                       float trackRow, int viewHeight,
                                       float leftPaneEnd, float rightPaneStart, float contentRight,
                                       float numColWidth, float activeAccentBarWidth,
                                       int highlightedHunkIndex, Path bezierPath,
                                       Paint equalBlockPaint, Paint equalBorderPaint,
                                       Paint changeBlockPaint, Paint changeBorderPaint,
                                       Paint deleteBlockPaint, Paint deleteBorderPaint,
                                       Paint insertBlockPaint, Paint insertBorderPaint,
                                       Paint activeBorderPaint, Paint activeAccentPaint) {
        float gx1 = leftPaneEnd + numColWidth;
        float gx2 = rightPaneStart - numColWidth;
        float midX = (gx1 + gx2) * 0.5f;

        int firstVisibleHunk = Math.max(0, DiffCanvasMath.findHunkForTrackRow(
                hunkScrollStartRow, hunks.size(), Math.max(0f, trackRow - 4)) - 2);
        int lastVisibleHunk = Math.min(hunks.size() - 1, DiffCanvasMath.findHunkForTrackRow(
                hunkScrollStartRow, hunks.size(), trackRow + viewHeight / rowHeight + 4) + 2);

        for (int i = firstVisibleHunk; i <= lastVisibleHunk; i++) {
            TextDiffEngine.DiffHunk hunk = hunks.get(i);
            float ly1 = hunkLeftStartRow[i] * rowHeight - leftScrollY;
            float ly2 = hunkLeftEndRow[i] * rowHeight - leftScrollY;
            float ry1 = hunkRightStartRow[i] * rowHeight - rightScrollY;
            float ry2 = hunkRightEndRow[i] * rowHeight - rightScrollY;

            if (Math.max(ly2, ry2) < -rowHeight || Math.min(ly1, ry1) > viewHeight + rowHeight) continue;

            boolean isDiff = hunk.tag != DiffRow.Tag.EQUAL;
            boolean isActive = isDiff && i == highlightedHunkIndex;
            Paint fillPaint = fillPaintFor(hunk.tag, deleteBlockPaint, insertBlockPaint,
                    changeBlockPaint, equalBlockPaint);
            Paint borderPaint = isActive ? activeBorderPaint
                    : borderPaintFor(hunk.tag, deleteBorderPaint, insertBorderPaint,
                            changeBorderPaint, equalBorderPaint);

            if (isDiff) {
                if (ly2 > ly1) {
                    canvas.drawRect(0, ly1, leftPaneEnd + numColWidth, ly2, fillPaint);
                } else {
                    canvas.drawLine(0, ly1, leftPaneEnd + numColWidth, ly1, borderPaint);
                }
                if (ry2 > ry1) {
                    canvas.drawRect(rightPaneStart - numColWidth, ry1, contentRight, ry2, fillPaint);
                } else {
                    canvas.drawLine(rightPaneStart - numColWidth, ry1, contentRight, ry1, borderPaint);
                }
            }

            // Draw cubic Bezier ribbon across the center bridge for both diffs and equal blocks
            // so matching blocks clearly connect across the dark gutter just like MT Manager.
            bezierPath.reset();
            bezierPath.moveTo(gx1, ly1);
            bezierPath.cubicTo(midX, ly1, midX, ry1, gx2, ry1);
            bezierPath.lineTo(gx2, ry2);
            bezierPath.cubicTo(midX, ry2, midX, ly2, gx1, ly2);
            bezierPath.close();
            canvas.drawPath(bezierPath, fillPaint);

            // Top & bottom ribbon borders
            bezierPath.reset();
            bezierPath.moveTo(gx1, ly1);
            bezierPath.cubicTo(midX, ly1, midX, ry1, gx2, ry1);
            canvas.drawPath(bezierPath, borderPaint);

            bezierPath.reset();
            bezierPath.moveTo(gx1, ly2);
            bezierPath.cubicTo(midX, ly2, midX, ry2, gx2, ry2);
            canvas.drawPath(bezierPath, borderPaint);

            if (isActive) {
                if (ly2 > ly1) {
                    canvas.drawLine(0, ly1, leftPaneEnd + numColWidth, ly1, activeBorderPaint);
                    canvas.drawLine(0, ly2, leftPaneEnd + numColWidth, ly2, activeBorderPaint);
                    canvas.drawRect(0, ly1, activeAccentBarWidth, ly2, activeAccentPaint);
                    canvas.drawRect(leftPaneEnd - activeAccentBarWidth, ly1, leftPaneEnd, ly2, activeAccentPaint);
                }
                if (ry2 > ry1) {
                    canvas.drawLine(rightPaneStart - numColWidth, ry1, contentRight, ry1, activeBorderPaint);
                    canvas.drawLine(rightPaneStart - numColWidth, ry2, contentRight, ry2, activeBorderPaint);
                    canvas.drawRect(rightPaneStart, ry1, rightPaneStart + activeAccentBarWidth, ry2, activeAccentPaint);
                    canvas.drawRect(contentRight - activeAccentBarWidth, ry1, contentRight, ry2, activeAccentPaint);
                }
            }
        }
    }

    /** Draws the right-edge diff overview minimap buckets and viewport thumb. */
    public static void drawMinimap(Canvas canvas, float left, int right, int viewHeight,
                                   int[] minimapBuckets, Paint minimapBgPaint,
                                   Paint minimapMarkerPaint, Paint minimapThumbPaint,
                                   int totalTrackRows, float rowHeight, float scrollY) {
        canvas.drawRect(left, 0, right, viewHeight, minimapBgPaint);
        int bucketCount = minimapBuckets.length;
        float bucketH = Math.max(2f, (float) viewHeight / bucketCount);
        for (int b = 0; b < bucketCount; b++) {
            int color = minimapBuckets[b];
            if (color != 0) {
                minimapMarkerPaint.setColor(color);
                float y = (float) b * viewHeight / bucketCount;
                canvas.drawRect(left + 1f, y, right - 1f, y + bucketH, minimapMarkerPaint);
            }
        }
        float totalH = Math.max(viewHeight, totalTrackRows * rowHeight);
        float thumbTop = (scrollY / totalH) * viewHeight;
        float thumbHeight = Math.max(14f, (viewHeight / totalH) * viewHeight);
        canvas.drawRect(left, thumbTop, right, Math.min(viewHeight, thumbTop + thumbHeight), minimapThumbPaint);
    }

    /** Draws visible wrapped or horizontally scrolled text rows with inline and search highlights. */
    public static void drawPaneLines(Canvas canvas, List<DualDiffCanvasView.PaneLine> lines,
                                     int[] startRows, float paneScrollY, float paneScrollX,
                                     float textX, float paneWidth, int viewHeight, boolean isLeft,
                                     float rowHeight, float textBaselineOffset, int charsPerLine,
                                     boolean wordWrap, float panePaddingH, int maxRenderedChars,
                                     String searchQuery, boolean searchMatchCase,
                                     Paint textPaint, Paint inlineDiffPaint,
                                     Paint searchHighlightPaint,
                                     InlineRangesProvider inlineRangesProvider) {
        if (lines.isEmpty()) return;
        int totalRows = startRows[lines.size()];
        int firstRow = Math.max(0, (int) Math.floor(paneScrollY / rowHeight));
        int lastRow = Math.min(totalRows - 1, (int) Math.ceil((paneScrollY + viewHeight) / rowHeight));
        if (firstRow > lastRow) return;

        int lineIdx = DiffCanvasMath.findLineForVisualRow(startRows, firstRow);
        String queryLower = searchQuery.isEmpty() ? "" : (searchMatchCase ? searchQuery : searchQuery.toLowerCase());
        float charW = Math.max(1f, textPaint.measureText("M"));

        int visColStart = wordWrap ? 0 : Math.max(0, (int) Math.floor((paneScrollX - panePaddingH) / charW) - 2);
        int visColEnd = wordWrap ? 0 : Math.max(visColStart + 1, (int) Math.ceil((paneScrollX + paneWidth) / charW) + 2);

        int cachedLineIdx = -1;
        int[] cachedRanges = null;

        for (int row = firstRow; row <= lastRow; row++) {
            while (lineIdx + 1 < lines.size() && startRows[lineIdx + 1] <= row) {
                lineIdx++;
            }
            if (lineIdx != cachedLineIdx) {
                cachedLineIdx = lineIdx;
                cachedRanges = inlineRangesProvider.rangesForLine(lineIdx, isLeft);
            }

            DualDiffCanvasView.PaneLine line = lines.get(lineIdx);
            int maxLen = Math.min(line.text.length(), maxRenderedChars);
            int sliceStart;
            int sliceEnd;
            float drawX;
            if (wordWrap) {
                int rowInLine = row - startRows[lineIdx];
                sliceStart = rowInLine * charsPerLine;
                if (sliceStart >= maxLen) continue;
                sliceEnd = Math.min(maxLen, sliceStart + charsPerLine);
                drawX = textX;
            } else {
                sliceStart = Math.min(maxLen, visColStart);
                if (sliceStart >= maxLen) continue;
                sliceEnd = Math.min(maxLen, visColEnd);
                drawX = textX - paneScrollX + sliceStart * charW;
            }

            float y = row * rowHeight - paneScrollY;

            if (cachedRanges != null) {
                for (int r = 0; r < cachedRanges.length; r += 2) {
                    int rStart = cachedRanges[r];
                    int rEnd = cachedRanges[r + 1];
                    if (rEnd <= sliceStart) continue;
                    if (rStart >= sliceEnd) break;
                    int drawStart = Math.max(sliceStart, rStart) - sliceStart;
                    int drawEnd = Math.min(sliceEnd, rEnd) - sliceStart;
                    if (drawEnd > drawStart) {
                        canvas.drawRect(drawX + drawStart * charW, y,
                                drawX + drawEnd * charW, y + rowHeight, inlineDiffPaint);
                    }
                }
            }

            if (!queryLower.isEmpty()) {
                String slice = line.text.substring(sliceStart, sliceEnd);
                String hay = searchMatchCase ? slice : slice.toLowerCase();
                int idx = hay.indexOf(queryLower);
                while (idx >= 0) {
                    float hx1 = drawX + idx * charW;
                    float hx2 = hx1 + queryLower.length() * charW;
                    canvas.drawRect(hx1, y, hx2, y + rowHeight, searchHighlightPaint);
                    idx = hay.indexOf(queryLower, idx + queryLower.length());
                }
            }
            canvas.drawText(line.text, sliceStart, sliceEnd, drawX, y + textBaselineOffset, textPaint);
        }
    }

    /** Draws visible line numbers with the requested gutter alignment. */
    public static void drawPaneNumbers(Canvas canvas, List<DualDiffCanvasView.PaneLine> lines,
                                       int[] startRows, float paneScrollY, float anchorX,
                                       int viewHeight, boolean rightAlign, float rowHeight,
                                       float numBaselineOffset, Paint lineNumPaint) {
        if (lines.isEmpty()) return;
        int totalRows = startRows[lines.size()];
        int firstRow = Math.max(0, (int) Math.floor(paneScrollY / rowHeight));
        int lastRow = Math.min(totalRows - 1, (int) Math.ceil((paneScrollY + viewHeight) / rowHeight));
        if (firstRow > lastRow) return;

        lineNumPaint.setTextAlign(rightAlign ? Paint.Align.RIGHT : Paint.Align.LEFT);
        int lineIdx = DiffCanvasMath.findLineForVisualRow(startRows, firstRow);
        while (lineIdx < lines.size()) {
            int row = startRows[lineIdx];
            if (row > lastRow) break;
            if (row >= firstRow) {
                float y = row * rowHeight - paneScrollY;
                canvas.drawText(String.valueOf(lines.get(lineIdx).lineNumber),
                        anchorX, y + numBaselineOffset, lineNumPaint);
            }
            lineIdx++;
        }
    }

    private static Paint fillPaintFor(DiffRow.Tag tag, Paint deleteBlockPaint,
                                      Paint insertBlockPaint, Paint changeBlockPaint,
                                      Paint equalBlockPaint) {
        return switch (tag) {
            case DELETE -> deleteBlockPaint;
            case INSERT -> insertBlockPaint;
            case CHANGE -> changeBlockPaint;
            default -> equalBlockPaint;
        };
    }

    private static Paint borderPaintFor(DiffRow.Tag tag, Paint deleteBorderPaint,
                                        Paint insertBorderPaint, Paint changeBorderPaint,
                                        Paint equalBorderPaint) {
        return switch (tag) {
            case DELETE -> deleteBorderPaint;
            case INSERT -> insertBorderPaint;
            case CHANGE -> changeBorderPaint;
            default -> equalBorderPaint;
        };
    }
}
