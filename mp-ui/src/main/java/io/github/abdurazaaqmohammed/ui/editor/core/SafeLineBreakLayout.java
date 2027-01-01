package io.github.abdurazaaqmohammed.ui.editor.core;

import android.graphics.Typeface;
import android.util.SparseArray;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.NoSuchElementException;

import io.github.rosemoe.sora.graphics.Paint;
import io.github.rosemoe.sora.graphics.SingleCharacterWidths;
import io.github.rosemoe.sora.graphics.TextRow;
import io.github.rosemoe.sora.lang.analysis.StyleUpdateRange;
import io.github.rosemoe.sora.lang.styling.inlayHint.InlayHint;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentLine;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorRenderer;
import io.github.rosemoe.sora.widget.layout.Layout;
import io.github.rosemoe.sora.widget.layout.LineBreakLayout;
import io.github.rosemoe.sora.widget.layout.RowIterator;

/**
 * Unwrapped {@link LineBreakLayout} that horizontally slices ultra-long lines around the
 * active viewport so Sora never feeds multi-hundred-thousand-character rows into {@link TextRow}
 * or {@code libminikin} on the UI thread when word wrap is disabled.
 */
final class SafeLineBreakLayout extends LineBreakLayout {

    static final int LONG_LINE_SLICE_THRESHOLD = 2048;
    private static final int CHUNK_COLS = 1024;
    private static final int MAX_SLICE_CHARS = 2048;
    private static final int TAIL_FALLBACK_CHARS = 256;

    private final SparseArray<float[]> chunkPrefixCache = new SparseArray<>();

    @Nullable
    private SingleCharacterWidths sliceMeasurer;
    @Nullable
    private Paint measurePaint;
    private int lastTabWidth = -1;
    private float lastTextSize = -1f;
    @Nullable
    private Typeface lastTypeface;
    private boolean lastRenderFunctionChars;
    private final int[] clusterStep = new int[1];

    SafeLineBreakLayout(@NonNull CodeEditor editor, @Nullable Content text) {
        super(editor, text);
    }

    @Override
    public void reuse(@Nullable Content text) {
        invalidateAllCaches();
        super.reuse(text);
    }

    @Override
    public void invalidateLines(@NonNull StyleUpdateRange range) {
        super.invalidateLines(range);
        // Style updates do not alter character positions; keep chunkPrefixCache intact.
    }

    @Override
    public void beforeReplace(@NonNull Content content) {
        chunkPrefixCache.clear();
        super.beforeReplace(content);
    }

    @Override
    public void afterInsert(
            @NonNull Content content,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn,
            @NonNull CharSequence insertedContent) {
        invalidateLinesRange(startLine, endLine);
        super.afterInsert(content, startLine, startColumn, endLine, endColumn, insertedContent);
    }

    @Override
    public void afterDelete(
            @NonNull Content content,
            int startLine,
            int startColumn,
            int endLine,
            int endColumn,
            @NonNull CharSequence deletedContent) {
        invalidateLinesRange(startLine, endLine);
        super.afterDelete(content, startLine, startColumn, endLine, endColumn, deletedContent);
    }

    @Override
    public void destroyLayout() {
        invalidateAllCaches();
        super.destroyLayout();
    }

    @Override
    @NonNull
    public io.github.rosemoe.sora.widget.layout.Row getRowAt(int rowIndex) {
        if (text == null || text.getLineCount() == 0) {
            return super.getRowAt(rowIndex);
        }
        int lineIdx = Math.max(0, Math.min(rowIndex, text.getLineCount() - 1));
        ContentLine line = text.getLine(lineIdx);
        io.github.rosemoe.sora.widget.layout.Row row = new io.github.rosemoe.sora.widget.layout.Row();
        fillRowForViewport(row, lineIdx, line);
        return row;
    }

    @Override
    @NonNull
    public RowIterator obtainRowIterator(
            int initialRow, @Nullable SparseArray<ContentLine> preloadedLines) {
        return new SlicedRowIterator(initialRow, preloadedLines);
    }

    @Override
    @NonNull
    public float[] getCharLayoutOffset(int line, int column, @Nullable float[] dest) {
        if (dest == null || dest.length < 2) {
            dest = new float[2];
        }
        if (text == null || line < 0 || line >= text.getLineCount()) {
            return super.getCharLayoutOffset(line, column, dest);
        }
        ContentLine contentLine = text.getLine(line);
        if (!shouldSliceLine(line, contentLine)) {
            return super.getCharLayoutOffset(line, column, dest);
        }

        dest[0] = editor.getRowBottom(line);
        int len = contentLine.length();
        int clampedCol = Math.max(0, Math.min(column, len));

        io.github.rosemoe.sora.widget.layout.Row viewportRow = getRowAt(line);
        EditorRenderer renderer = editor.getRenderer();
        if (renderer != null
                && clampedCol >= viewportRow.startColumn
                && clampedCol <= viewportRow.endColumn) {
            TextRow textRow = renderer.createTextRow(line);
            dest[1] = viewportRow.renderTranslateX + textRow.getCursorOffsetForIndex(clampedCol);
            return dest;
        }

        Paint paint = syncMeasurerAndPaint();
        float[] prefix = getOrBuildChunkPrefix(line, contentLine, paint);
        dest[1] = measurePrefixX(contentLine, prefix, clampedCol, paint);
        return dest;
    }

    @Override
    @NonNull
    public Layout.VisualLocation getVisualPositionForLayoutOffset(float offsetX, float offsetY) {
        if (text == null || text.getLineCount() == 0) {
            return super.getVisualPositionForLayoutOffset(offsetX, offsetY);
        }
        int rowHeight = Math.max(1, editor.getRowHeight());
        int lineIdx = Math.max(0, Math.min(text.getLineCount() - 1, (int) (offsetY / rowHeight)));
        ContentLine contentLine = text.getLine(lineIdx);
        if (!shouldSliceLine(lineIdx, contentLine)) {
            return super.getVisualPositionForLayoutOffset(offsetX, offsetY);
        }

        Paint paint = syncMeasurerAndPaint();
        float[] prefix = getOrBuildChunkPrefix(lineIdx, contentLine, paint);
        int len = contentLine.length();
        io.github.rosemoe.sora.widget.layout.Row viewportRow = getRowAt(lineIdx);
        EditorRenderer renderer = editor.getRenderer();
        if (renderer != null && offsetX >= viewportRow.renderTranslateX) {
            float sliceEndX = viewportRow.renderTranslateX
                    + measureRangeWidth(contentLine, viewportRow.startColumn, viewportRow.endColumn, paint);
            if (offsetX <= sliceEndX || viewportRow.endColumn == len) {
                TextRow textRow = renderer.createTextRow(lineIdx);
                TextRow.ElementPosition pos = textRow.getElementPositionForCursorOffset(
                        Math.max(0f, offsetX - viewportRow.renderTranslateX));
                int resolvedCol = Math.max(0, Math.min(pos.textOffset, len));
                return new Layout.VisualLocation(lineIdx, resolvedCol, pos.element, pos.isInElementBounds);
            }
        }

        int col = findColumnForX(contentLine, prefix, offsetX, paint);
        return new Layout.VisualLocation(lineIdx, col, null, col < len);
    }

    private void invalidateAllCaches() {
        chunkPrefixCache.clear();
        sliceMeasurer = null;
        lastTabWidth = -1;
        lastTextSize = -1f;
        lastTypeface = null;
    }

    private void invalidateLinesRange(int startLine, int endLine) {
        if (startLine == endLine) {
            chunkPrefixCache.remove(startLine);
        } else {
            chunkPrefixCache.clear();
        }
    }

    private boolean shouldSliceLine(int lineIndex, @Nullable ContentLine line) {
        if (line == null || line.length() <= LONG_LINE_SLICE_THRESHOLD || line.mayNeedBidi()) {
            return false;
        }
        List<InlayHint> hints = getInlayHints(lineIndex);
        return hints == null || hints.isEmpty();
    }

    private void ensureRenderNodeBypassed(int sliceLength) {
        // Sora draws Row slices through RenderNodeHolder (full 0..length) when HW accel is on
        // and either cacheRenderNodeForLongLines=true or slice length <= 128 chars.
        if (editor.getProps() != null) {
            editor.getProps().cacheRenderNodeForLongLines = false;
        }
        if (sliceLength <= 128 && editor.isHardwareAcceleratedDrawAllowed()) {
            editor.setHardwareAcceleratedDrawAllowed(false);
        }
    }

    @NonNull
    private Paint syncMeasurerAndPaint() {
        Paint editorPaint = editor.getTextPaint();
        int tabWidth = Math.max(1, editor.getTabWidth());
        boolean renderFunc = editor.isRenderFunctionCharacters();
        float textSize = editorPaint != null ? editorPaint.getTextSize() : 0f;
        Typeface typeface = editorPaint != null ? editorPaint.getTypeface() : null;

        boolean invalidate = sliceMeasurer == null
                || measurePaint == null
                || lastTabWidth != tabWidth
                || lastRenderFunctionChars != renderFunc
                || Float.compare(lastTextSize, textSize) != 0
                || lastTypeface != typeface;

        if (invalidate) {
            chunkPrefixCache.clear();
            sliceMeasurer = new SingleCharacterWidths(tabWidth);
            sliceMeasurer.setHandleFunctionCharacters(renderFunc);
            measurePaint = new Paint(renderFunc);
            if (editorPaint != null) {
                measurePaint.set(editorPaint);
            }
            measurePaint.onAttributeUpdate();
            lastTabWidth = tabWidth;
            lastRenderFunctionChars = renderFunc;
            lastTextSize = textSize;
            lastTypeface = typeface;
        }
        return measurePaint;
    }

    @NonNull
    private float[] getOrBuildChunkPrefix(
            int lineIndex, @NonNull ContentLine line, @NonNull Paint paint) {
        float[] cached = chunkPrefixCache.get(lineIndex);
        int len = line.length();
        int chunkCount = (len + CHUNK_COLS - 1) / CHUNK_COLS;
        if (cached != null && cached.length == chunkCount + 1) {
            return cached;
        }
        float[] prefix = new float[chunkCount + 1];
        float acc = 0f;
        prefix[0] = 0f;
        for (int i = 0; i < chunkCount; i++) {
            int start = i * CHUNK_COLS;
            int end = Math.min(len, start + CHUNK_COLS);
            acc += measureRangeWidth(line, start, end, paint);
            prefix[i + 1] = acc;
        }
        chunkPrefixCache.put(lineIndex, prefix);
        return prefix;
    }

    private float measureRangeWidth(
            @NonNull ContentLine line, int start, int end, @NonNull Paint paint) {
        if (end <= start || sliceMeasurer == null) {
            return 0f;
        }
        return sliceMeasurer.measureText(line, start, end, paint);
    }

    private float measurePrefixX(
            @NonNull ContentLine line,
            @NonNull float[] prefix,
            int column,
            @NonNull Paint paint) {
        int clamped = Math.max(0, Math.min(column, line.length()));
        int chunk = Math.min(clamped / CHUNK_COLS, prefix.length - 1);
        int baseCol = chunk * CHUNK_COLS;
        float baseX = prefix[chunk];
        if (clamped <= baseCol) {
            return baseX;
        }
        return baseX + measureRangeWidth(line, baseCol, clamped, paint);
    }

    private int findColumnForX(
            @NonNull ContentLine line,
            @NonNull float[] prefix,
            float targetX,
            @NonNull Paint paint) {
        if (targetX <= 0f) {
            return 0;
        }
        int len = line.length();
        float totalWidth = prefix[prefix.length - 1];
        if (targetX >= totalWidth) {
            return len;
        }
        int chunk = binarySearchFloorChunk(prefix, targetX);
        int col = chunk * CHUNK_COLS;
        float curX = prefix[chunk];
        int limit = Math.min(len, col + CHUNK_COLS);
        while (col < limit) {
            float w = measureNextCluster(line, col, len, paint, clusterStep);
            if (curX + w * 0.5f >= targetX) {
                return col;
            }
            curX += w;
            col += clusterStep[0];
        }
        return Math.min(col, len);
    }

    private static int binarySearchFloorChunk(@NonNull float[] prefix, float targetX) {
        int idx = Arrays.binarySearch(prefix, targetX);
        int chunk = idx >= 0 ? idx : (-idx - 2);
        return Math.max(0, Math.min(chunk, prefix.length - 2));
    }

    private float measureNextCluster(
            @NonNull ContentLine line,
            int index,
            int limit,
            @NonNull Paint paint,
            @NonNull int[] stepOut) {
        char ch = line.charAt(index);
        if (Character.isHighSurrogate(ch) && index + 1 < limit) {
            char low = line.charAt(index + 1);
            if (Character.isLowSurrogate(low)) {
                stepOut[0] = 2;
                return sliceMeasurer != null
                        ? sliceMeasurer.measureCodePoint(Character.toCodePoint(ch, low), paint)
                        : 0f;
            }
        }
        stepOut[0] = 1;
        return sliceMeasurer != null ? sliceMeasurer.measureChar(ch, paint) : 0f;
    }

    private void fillRowForViewport(
            @NonNull io.github.rosemoe.sora.widget.layout.Row row,
            int lineIndex,
            @NonNull ContentLine line) {
        row.lineIndex = lineIndex;
        row.isLeadingRow = true;
        row.isTrailingRow = true;
        row.inlayHints = getInlayHints(lineIndex);

        int len = line.length();
        if (!shouldSliceLine(lineIndex, line)) {
            row.startColumn = 0;
            row.endColumn = len;
            row.renderTranslateX = 0f;
            return;
        }

        if (editor.getProps() != null) {
            editor.getProps().cacheRenderNodeForLongLines = false;
        }
        Paint paint = syncMeasurerAndPaint();
        float[] prefix = getOrBuildChunkPrefix(lineIndex, line, paint);

        float scrollTextX = Math.max(0f, editor.getOffsetX() - editor.measureTextRegionOffset());
        float viewW = editor.getWidth() > 0 ? Math.max(512f, editor.getWidth()) : 2048f;
        float padPx = Math.max(256f, viewW * 0.5f);
        float minX = Math.max(0f, scrollTextX - padPx);
        float maxX = scrollTextX + viewW + padPx;

        float totalWidth = prefix[prefix.length - 1];
        if (minX >= totalWidth) {
            int tailStart = Math.max(0, len - TAIL_FALLBACK_CHARS);
            if (tailStart > 0 && Character.isLowSurrogate(line.charAt(tailStart))
                    && Character.isHighSurrogate(line.charAt(tailStart - 1))) {
                tailStart++;
            }
            row.startColumn = tailStart;
            row.endColumn = len;
            row.renderTranslateX = measurePrefixX(line, prefix, tailStart, paint);
            ensureRenderNodeBypassed(row.endColumn - row.startColumn);
            return;
        }

        int startCol = 0;
        float translateX = 0f;
        if (minX > 0f) {
            int chunk = binarySearchFloorChunk(prefix, minX);
            startCol = chunk * CHUNK_COLS;
            translateX = prefix[chunk];
            // Step forward up to minX, keeping exact char offset so translateX matches draw origin.
            int limit = Math.min(len, startCol + CHUNK_COLS);
            while (startCol < limit) {
                float w = measureNextCluster(line, startCol, len, paint, clusterStep);
                if (translateX + w > minX) {
                    break;
                }
                translateX += w;
                startCol += clusterStep[0];
            }
        }

        int endCol = startCol;
        float endX = translateX;
        int charBudget = startCol + MAX_SLICE_CHARS;
        int hardLimit = Math.min(len, charBudget);
        while (endCol < hardLimit && endX < maxX) {
            float w = measureNextCluster(line, endCol, len, paint, clusterStep);
            endX += w;
            endCol += clusterStep[0];
        }

        // Keep sliced rows above 128 chars so Sora skips RenderNodeHolder without disabling GPU.
        if (len > 128 && (endCol - startCol) <= 128) {
            if (startCol > 0) {
                startCol = Math.max(0, endCol - 129);
                if (startCol > 0 && Character.isLowSurrogate(line.charAt(startCol))
                        && Character.isHighSurrogate(line.charAt(startCol - 1))) {
                    startCol--;
                }
                translateX = measurePrefixX(line, prefix, startCol, paint);
            }
            if ((endCol - startCol) <= 128) {
                endCol = Math.min(len, startCol + 129);
                if (endCol < len && Character.isHighSurrogate(line.charAt(endCol - 1))
                        && Character.isLowSurrogate(line.charAt(endCol))) {
                    endCol++;
                }
            }
        }

        row.startColumn = startCol;
        row.endColumn = endCol;
        row.renderTranslateX = translateX;
        ensureRenderNodeBypassed(row.endColumn - row.startColumn);
    }

    private final class SlicedRowIterator implements RowIterator {

        private final int initialRow;
        @Nullable
        private final SparseArray<ContentLine> preloadedLines;
        private final io.github.rosemoe.sora.widget.layout.Row result =
                new io.github.rosemoe.sora.widget.layout.Row();
        private int currentRow;

        SlicedRowIterator(int initialRow, @Nullable SparseArray<ContentLine> preloadedLines) {
            this.initialRow = initialRow;
            this.currentRow = initialRow;
            this.preloadedLines = preloadedLines;
        }

        @Override
        public boolean hasNext() {
            return text != null && currentRow >= 0 && currentRow < text.getLineCount();
        }

        @Override
        @NonNull
        public io.github.rosemoe.sora.widget.layout.Row next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            ContentLine line = preloadedLines != null ? preloadedLines.get(currentRow) : null;
            if (line == null) {
                line = text.getLine(currentRow);
            }
            fillRowForViewport(result, currentRow, line);
            currentRow++;
            return result;
        }

        @Override
        public void reset() {
            currentRow = initialRow;
        }
    }
}
