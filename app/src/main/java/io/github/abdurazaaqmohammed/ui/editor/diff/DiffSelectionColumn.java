package io.github.abdurazaaqmohammed.ui.editor.diff;

import java.util.List;

import androidx.annotation.Nullable;

import io.github.abdurazaaqmohammed.domain.compare.DiffCanvasMath;

/**
 * One selectable column of the dual-pane canvas. Plays the role of an Android
 * text Layout: owns the column bounds, the character geometry and the screen
 * coordinate conversion. Touch coordinates enter through {@link #offsetAt},
 * which clamps to this column before resolving a character boundary. Every
 * consumer reads geometry from here, so gutter width, scroll and zoom have one
 * source of truth. The constructor takes plain values so unit tests can build
 * a column without an Android View.
 */
final class DiffSelectionColumn {

    final List<DualDiffCanvasView.PaneLine> lines;
    final int[] startRows;
    final float left;
    final float right;
    final float textX;
    final float charW;
    final float rowHeight;
    final float paneScrollY;
    final boolean wordWrap;
    private final float paneScrollX;
    private final float panePaddingH;
    private final float paneWidth;
    private final int charsPerLine;

    DiffSelectionColumn(List<DualDiffCanvasView.PaneLine> lines, int[] startRows,
                        float left, float right, float textX, float charW, float rowHeight,
                        float paneScrollY, boolean wordWrap, int charsPerLine,
                        float paneScrollX, float panePaddingH, float paneWidth) {
        this.lines = lines;
        this.startRows = startRows;
        this.left = left;
        this.right = right;
        this.textX = textX;
        this.charW = charW;
        this.rowHeight = rowHeight;
        this.paneScrollY = paneScrollY;
        this.wordWrap = wordWrap;
        this.charsPerLine = charsPerLine;
        this.paneScrollX = paneScrollX;
        this.panePaddingH = panePaddingH;
        this.paneWidth = paneWidth;
    }

    /** Single factory that reads canvas layout fields. */
    static DiffSelectionColumn of(DualDiffCanvasView c, boolean leftPane) {
        float contentRight = c.getWidth() - c.minimapWidth;
        float rightPaneStart = (contentRight + c.gutterWidth) * 0.5f;
        float paneWidth = (contentRight - c.gutterWidth) * 0.5f;
        float rowHeight = c.rowHeight;
        float trackRow = rowHeight > 0f ? c.scrollY / rowHeight : 0f;
        int anchorHunk = DiffCanvasMath.findHunkForTrackRow(
                c.hunkScrollStartRow, c.hunks.size(), trackRow);
        float paneScrollY = DiffCanvasMath.mapPaneScrollY(anchorHunk, trackRow, c.hunks.size(),
                c.hunkScrollStartRow,
                leftPane ? c.hunkLeftStartRow : c.hunkRightStartRow,
                leftPane ? c.hunkLeftEndRow : c.hunkRightEndRow, rowHeight);
        return new DiffSelectionColumn(
                leftPane ? c.leftLines : c.rightLines,
                leftPane ? c.leftLineStartRow : c.rightLineStartRow,
                leftPane ? 0f : rightPaneStart,
                leftPane ? paneWidth : contentRight,
                (leftPane ? c.panePaddingH : rightPaneStart + c.panePaddingH),
                Math.max(1f, c.textPaint.measureText("M")),
                rowHeight, paneScrollY, c.wordWrap, c.charsPerLine,
                leftPane ? c.leftScrollX : c.rightScrollX,
                c.panePaddingH, paneWidth);
    }

    boolean isEmpty() {
        return lines.isEmpty() || startRows.length < 2 || rowHeight <= 0f;
    }

    int totalRows() {
        return isEmpty() ? 0 : startRows[lines.size()];
    }

    /** Strict hit-test dispatch: does x belong to this column? */
    boolean containsX(float x) {
        return containsX(x, 0f);
    }

    /** Hit-test dispatch with an extension for handle reach. */
    boolean containsX(float x, float extension) {
        return x >= left - extension && x <= right + extension;
    }

    /** Equivalent of Layout.getLineStart / getLineEnd plus caret geometry. */
    @Nullable
    float[] lineGeometry(int visualRow) {
        int lineIndex = DiffCanvasMath.findLineForVisualRow(startRows, visualRow);
        if (lineIndex < 0 || lineIndex >= lines.size()) return null;
        int maxLen = Math.min(lines.get(lineIndex).text.length(),
                DualDiffCanvasView.MAX_RENDERED_CHARS_PER_LINE);
        int sliceStart;
        int sliceEnd;
        if (wordWrap) {
            sliceStart = (visualRow - startRows[lineIndex]) * charsPerLine;
            sliceEnd = Math.min(maxLen, sliceStart + charsPerLine);
        } else {
            int vs = Math.max(0, (int) Math.floor((paneScrollX - panePaddingH) / charW) - 2);
            int ve = Math.max(vs + 1,
                    (int) Math.ceil((paneScrollX + paneWidth) / charW) + 2);
            sliceStart = Math.min(vs, maxLen);
            sliceEnd = Math.min(ve, maxLen);
        }
        float drawX = wordWrap ? textX : textX - paneScrollX + sliceStart * charW;
        float yTop = visualRow * rowHeight - paneScrollY;
        return new float[]{sliceStart, sliceEnd, drawX, yTop, lineIndex};
    }

    /** Equivalent of Layout.getOffsetForPosition. Clamps to this column first. */
    @Nullable
    DualDiffCanvasSelectionPos offsetAt(float x, float y) {
        if (isEmpty()) return null;
        float localX = Math.max(left, Math.min(right, x));
        int visualRow = (int) Math.floor((paneScrollY + y) / rowHeight);
        if (visualRow < 0 || visualRow >= totalRows()) return null;
        float[] g = lineGeometry(visualRow);
        if (g == null) return null;
        int sliceStart = (int) g[0];
        int sliceEnd = (int) g[1];
        if (sliceStart >= sliceEnd) return null;
        int col = sliceStart + (int) Math.round((localX - g[2]) / charW);
        col = Math.max(sliceStart, Math.min(sliceEnd, col));
        return new DualDiffCanvasSelectionPos((int) g[4], visualRow, col);
    }

    /** Horizontal edge auto-scroll for this column, expressed as pure geometry. */
    int edgeScrollDeltaX(float x, float zone, float step) {
        if (wordWrap || zone <= 0f) return 0;
        float rel = x - left;
        float w = right - left;
        if (rel < zone) return -Math.round(step * (1f - Math.max(0f, rel) / zone));
        if (rel > w - zone) return Math.round(step * (1f - (w - Math.min(w, rel)) / zone));
        return 0;
    }

    /**
     * Single source of handle coordinates. Equivalent of Layout.getPrimaryHorizontal
     * and getLineTop / getLineBottom plus Editor.HandleView visibility: when the
     * cursor position leaves the text view bounds, the handle hides instead of
     * being clamped to the edge. Every consumer (drawing, hit test, floating bar)
     * calls this, so a hidden handle is hidden everywhere at once.
     */
    @Nullable
    float[] pointAt(DualDiffCanvasSelectionPos pos) {
        if (pos == null || isEmpty()) return null;
        float[] g = lineGeometry(pos.visualRow);
        if (g == null) return null;
        float x = g[2] + (pos.offset - g[0]) * charW;
        if (x < left || x > right) return null;
        return new float[]{x, g[3], g[3] + rowHeight};
    }
}
