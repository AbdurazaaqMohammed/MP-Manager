package io.github.abdurazaaqmohammed.ui.editor;

import android.util.SparseArray;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;

import io.github.rosemoe.sora.graphics.Paint;
import io.github.rosemoe.sora.graphics.TextRow;
import io.github.rosemoe.sora.graphics.TextRowParams;
import io.github.rosemoe.sora.lang.analysis.StyleUpdateRange;
import io.github.rosemoe.sora.lang.styling.Span;
import io.github.rosemoe.sora.lang.styling.SpanFactory;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.lang.styling.inlayHint.InlayHint;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentLine;
import io.github.rosemoe.sora.text.bidi.Directions;
import io.github.rosemoe.sora.util.IntPair;
import io.github.rosemoe.sora.widget.CodeEditor;
import io.github.rosemoe.sora.widget.EditorRenderer;
import io.github.rosemoe.sora.widget.layout.AbstractLayout;
import io.github.rosemoe.sora.widget.layout.Layout;
import io.github.rosemoe.sora.widget.layout.RowIterator;
import io.github.rosemoe.sora.widget.layout.WordwrapLayout;

/**
 * Word-wrap layout that aligns wrapped continuation rows with the visual
 * indentation of the parent logical line without mutating document text.
 *
 * <p>Extends {@link WordwrapLayout} because {@link CodeEditor} internally casts
 * {@code layout} to {@code WordwrapLayout} in a few places (such as {@link #findRow(int, int)}).
 * Visual horizontal indentation is applied solely through {@link io.github.rosemoe.sora.widget.layout.Row#renderTranslateX}
 * and hit-testing/offset translation, so document {@link Content} stays completely untouched.
 */
public final class HangingIndentWordwrapLayout extends WordwrapLayout {

    private static final int SYNC_LINE_THRESHOLD = 256;
    private static final float LINES_PER_TASK = 3000f;
    private static final int MAX_TASKS = 8;
    private static final int MIN_WRAP_WIDTH_PX = 48;
    private static final float MIN_CONTINUATION_CHARS = 6f;

    private static final List<Span> WRAP_SPANS = Collections.singletonList(
            SpanFactory.obtainNoExt(0, TextStyle.makeStyle(0, 0, true, true, false)));

    private final boolean antiWordBreaking;
    private final boolean supportRtlRow;
    private final int viewportWidth;
    private final float miniGraphWidth;
    private final float fontSizePx;
    private final int tabWidth;
    private final ArrayList<WrappedRowRegion> rowTable = new ArrayList<>();
    private final boolean initialized;
    private volatile boolean destroyed;
    private int editGeneration;

    public HangingIndentWordwrapLayout(
            @NonNull CodeEditor editor,
            @NonNull Content text,
            boolean antiWordBreaking,
            boolean supportRtlRow) {
        // Super ctor submits a baseline WordwrapLayout task before `initialized` becomes true;
        // our submitTask override drops that dummy task so only hanging-indent tasks run.
        super(editor, text, antiWordBreaking, supportRtlRow, null, false);
        this.antiWordBreaking = antiWordBreaking;
        this.supportRtlRow = supportRtlRow;
        this.miniGraphWidth = (editor.getNonPrintablePaintingFlags() & CodeEditor.FLAG_DRAW_SOFT_WRAP) != 0
                ? editor.getRenderer().getMiniGraphWidth()
                : 0f;
        this.viewportWidth = computeAvailableWidth(editor, this.miniGraphWidth);
        this.fontSizePx = editor.getTextPaint() != null ? editor.getTextPaint().getTextSize() : 0f;
        this.tabWidth = editor.getTabWidth();
        this.initialized = true;
        rebuildAllRows();
    }

    public static int computeAvailableWidth(@NonNull CodeEditor editor) {
        float miniGraph = (editor.getNonPrintablePaintingFlags() & CodeEditor.FLAG_DRAW_SOFT_WRAP) != 0
                ? editor.getRenderer().getMiniGraphWidth()
                : 0f;
        return computeAvailableWidth(editor, miniGraph);
    }

    private static int computeAvailableWidth(@NonNull CodeEditor editor, float miniGraphWidth) {
        float textMeasure = editor.getTextPaint() != null ? editor.getTextPaint().measureText("a") : 0f;
        return editor.getWidth() - (int) (editor.measureTextRegionOffset() + textMeasure) - ((int) miniGraphWidth) * 2;
    }

    public boolean canReuse(@Nullable Content currentText, int expectedWidth) {
        if (destroyed || currentText != text || viewportWidth != expectedWidth) {
            return false;
        }
        CodeEditor ed = editor;
        if (ed == null) return false;
        float currentFontSize = ed.getTextPaint() != null ? ed.getTextPaint().getTextSize() : 0f;
        float currentMiniGraph = (ed.getNonPrintablePaintingFlags() & CodeEditor.FLAG_DRAW_SOFT_WRAP) != 0
                ? ed.getRenderer().getMiniGraphWidth()
                : 0f;
        return Float.compare(fontSizePx, currentFontSize) == 0
                && Float.compare(miniGraphWidth, currentMiniGraph) == 0
                && tabWidth == ed.getTabWidth()
                && antiWordBreaking == ed.isAntiWordBreaking()
                && supportRtlRow == ed.isWordwrapRtlDisplaySupport();
    }

    @Override
    protected void submitTask(AbstractLayout.LayoutTask<?> task) {
        if (!initialized) {
            return;
        }
        super.submitTask(task);
    }

    private void rebuildAllRows() {
        CodeEditor host = editor;
        Content content = text;
        if (host == null || content == null || destroyed) return;

        int lineCount = content.getLineCount();
        if (lineCount <= 0 || viewportWidth <= 0) {
            rowTable.clear();
            host.setLayoutBusy(false);
            return;
        }

        final int buildGen = editGeneration;
        if (lineCount <= SYNC_LINE_THRESHOLD) {
            Paint paint = createWorkerPaint(host);
            List<WrappedRowRegion> built = new ArrayList<>(lineCount + 16);
            for (int line = 0; line < lineCount; line++) {
                built.addAll(breakSingleLine(line, content.getLine(line), paint, host, content));
            }
            rowTable.clear();
            rowTable.addAll(built);
            host.setLayoutBusy(false);
            return;
        }

        int taskCount = Math.max(1, Math.min(MAX_TASKS, (int) Math.ceil(lineCount / LINES_PER_TASK)));
        int linesPerTask = lineCount / taskCount;
        AbstractLayout.TaskMonitor monitor = new AbstractLayout.TaskMonitor(taskCount, (results, cancelledCount) -> {
            List<ChunkResult> chunks = new ArrayList<>();
            if (results != null) {
                for (Object item : results) {
                    if (item instanceof ChunkResult) {
                        chunks.add((ChunkResult) item);
                    }
                }
            }
            Collections.sort(chunks);
            host.postInLifecycle(() -> {
                if (destroyed || editor != host) {
                    return;
                }
                if (editGeneration != buildGen) {
                    rebuildAllRows();
                    return;
                }
                rowTable.clear();
                for (ChunkResult chunk : chunks) {
                    rowTable.addAll(chunk.regions);
                }
                host.setLayoutBusy(false);
                if (host.getEventHandler() != null) {
                    host.getEventHandler().scrollBy(0f, 0f);
                }
            });
        });

        host.setLayoutBusy(true);
        for (int i = 0; i < taskCount; i++) {
            int startLine = i * linesPerTask;
            int endLine = (i + 1 == taskCount) ? (lineCount - 1) : ((i + 1) * linesPerTask - 1);
            super.submitTask(new ChunkTask(monitor, i, startLine, endLine, createWorkerPaint(host)));
        }
    }

    @NonNull
    private Paint createWorkerPaint(@NonNull CodeEditor host) {
        Paint paint = new Paint(host.isRenderFunctionCharacters());
        if (host.getTextPaint() != null) {
            paint.set(host.getTextPaint());
        }
        return paint;
    }

    @NonNull
    private List<WrappedRowRegion> breakSingleLine(
            int lineNumber,
            @NonNull ContentLine line,
            @NonNull Paint paint,
            @NonNull CodeEditor host,
            @NonNull Content content) {
        int lineLen = line.length();
        boolean displayFromRight = isRtlLine(lineNumber, line, content);

        if (viewportWidth <= 0) {
            return Collections.singletonList(
                    new WrappedRowRegion(lineNumber, 0, lineLen, getInlayHints(lineNumber), 0f, displayFromRight, 0f));
        }

        EditorRenderer renderer = host.getRenderer();
        TextRowParams rowParams = renderer != null ? renderer.createTextRowParams() : null;
        if (rowParams == null) {
            return Collections.singletonList(
                    new WrappedRowRegion(lineNumber, 0, lineLen, getInlayHints(lineNumber), 0f, displayFromRight, 0f));
        }

        Directions directions = content.getLineDirections(lineNumber);
        List<InlayHint> lineHints = getInlayHints(lineNumber);
        TextRow textRow = new TextRow();
        textRow.set(line, 0, lineLen, WRAP_SPANS, lineHints, directions, paint, null, rowParams);

        List<TextRow.WordwrapRow> fullRows = textRow.breakText(viewportWidth, antiWordBreaking);
        if (fullRows.size() <= 1) {
            return toRegions(lineNumber, fullRows, displayFromRight, 0f);
        }

        int leadingCols = displayFromRight ? 0 : WrappedIndentPolicy.countLeadingWhitespace(line);
        TextRow.WordwrapRow firstRow = fullRows.get(0);
        if (leadingCols <= 0 || firstRow.endColumn <= leadingCols || firstRow.endColumn >= lineLen) {
            return toRegions(lineNumber, fullRows, displayFromRight, 0f);
        }

        float rawIndentPx = textRow.getCursorOffsetForIndex(leadingCols);
        float minContTextPx = Math.max(
                paint.getSpaceWidth() * MIN_CONTINUATION_CHARS,
                Math.min(viewportWidth * 0.35f, host.getDpUnit() * 48f));
        float hangingIndentPx = WrappedIndentPolicy.computeVisualIndentWidth(
                rawIndentPx, viewportWidth - miniGraphWidth, minContTextPx);
        if (hangingIndentPx <= 0f) {
            return toRegions(lineNumber, fullRows, displayFromRight, 0f);
        }

        int contWrapWidth = WrappedIndentPolicy.computeContinuationWrapWidth(
                viewportWidth, hangingIndentPx, miniGraphWidth, MIN_WRAP_WIDTH_PX);

        List<WrappedRowRegion> result = new ArrayList<>(fullRows.size() + 1);
        result.add(new WrappedRowRegion(
                lineNumber,
                firstRow.startColumn,
                firstRow.endColumn,
                firstRow.inlayHints,
                firstRow.rowWidth,
                false,
                0f));

        textRow.set(line, firstRow.endColumn, lineLen, WRAP_SPANS, lineHints, directions, paint, null, rowParams);
        List<TextRow.WordwrapRow> contRows = textRow.breakText(contWrapWidth, antiWordBreaking);
        for (TextRow.WordwrapRow row : contRows) {
            result.add(new WrappedRowRegion(
                    lineNumber,
                    row.startColumn,
                    row.endColumn,
                    row.inlayHints,
                    row.rowWidth,
                    false,
                    hangingIndentPx));
        }
        return result;
    }

    private static List<WrappedRowRegion> toRegions(
            int lineNumber,
            @NonNull List<TextRow.WordwrapRow> rows,
            boolean displayFromRight,
            float continuationTranslateX) {
        List<WrappedRowRegion> list = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            TextRow.WordwrapRow r = rows.get(i);
            float tx = (!displayFromRight && r.startColumn > 0) ? continuationTranslateX : 0f;
            list.add(new WrappedRowRegion(lineNumber, r.startColumn, r.endColumn, r.inlayHints, r.rowWidth, displayFromRight, tx));
        }
        return list;
    }

    private boolean isRtlLine(int lineNumber, @NonNull ContentLine line, @NonNull Content content) {
        if (!supportRtlRow || !line.mayNeedBidi()) {
            return false;
        }
        Directions directions = content.getLineDirections(lineNumber);
        int minLevel = Integer.MAX_VALUE;
        int runCount = directions.getRunCount();
        for (int i = 0; i < runCount; i++) {
            minLevel = Math.min(minLevel, directions.getRunLevel(i));
        }
        return minLevel != Integer.MAX_VALUE && (minLevel & 1) != 0;
    }

    private int findFirstRowForLine(int line) {
        int lo = 0;
        int hi = rowTable.size() - 1;
        int ans = rowTable.size();
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int midLine = rowTable.get(mid).line;
            if (midLine >= line) {
                ans = mid;
                hi = mid - 1;
            } else {
                lo = mid + 1;
            }
        }
        return ans;
    }

    @Override
    public int findRow(int line, int column) {
        if (rowTable.isEmpty()) {
            return 0;
        }
        int row = findFirstRowForLine(line);
        if (row >= rowTable.size()) {
            return rowTable.size() - 1;
        }
        while (row + 1 < rowTable.size()
                && rowTable.get(row).endColumn <= column
                && rowTable.get(row + 1).line == line) {
            row++;
        }
        return row;
    }

    private void breakLinesRange(int startLine, int endLine) {
        CodeEditor host = editor;
        Content content = text;
        if (host == null || content == null || destroyed) return;

        int insertAt = findFirstRowForLine(startLine);
        while (insertAt < rowTable.size()) {
            int rLine = rowTable.get(insertAt).line;
            if (rLine >= startLine && rLine <= endLine) {
                rowTable.remove(insertAt);
            } else {
                break;
            }
        }

        Paint paint = createWorkerPaint(host);
        int clampedEnd = Math.min(endLine, content.getLineCount() - 1);
        List<WrappedRowRegion> replacement = new ArrayList<>();
        for (int line = Math.max(0, startLine); line <= clampedEnd; line++) {
            replacement.addAll(breakSingleLine(line, content.getLine(line), paint, host, content));
        }
        rowTable.addAll(insertAt, replacement);
    }

    @Override
    public void beforeReplace(Content content) {
        // No-op matching stock WordwrapLayout.
    }

    @Override
    public void afterInsert(Content content, int startLine, int startColumn, int endLine, int endColumn, CharSequence insertedContent) {
        editGeneration++;
        if (rowTable.isEmpty()) {
            return;
        }
        int delta = endLine - startLine;
        if (delta != 0) {
            int shiftStart = findFirstRowForLine(startLine + 1);
            for (int i = shiftStart; i < rowTable.size(); i++) {
                rowTable.get(i).line += delta;
            }
        }
        breakLinesRange(startLine, endLine);
    }

    @Override
    public void afterDelete(Content content, int startLine, int startColumn, int endLine, int endColumn, CharSequence deletedContent) {
        editGeneration++;
        if (rowTable.isEmpty()) {
            return;
        }
        int delta = endLine - startLine;
        if (delta > 0) {
            int removePos = findFirstRowForLine(startLine + 1);
            while (removePos < rowTable.size() && rowTable.get(removePos).line <= endLine) {
                rowTable.remove(removePos);
            }
            for (int i = removePos; i < rowTable.size(); i++) {
                rowTable.get(i).line -= delta;
            }
        }
        breakLinesRange(startLine, startLine);
    }

    @Override
    public void invalidateLines(@NonNull StyleUpdateRange range) {
        if (text == null || destroyed) return;
        int maxLine = Math.max(0, text.getLineCount() - 1);
        kotlin.collections.IntIterator it = range.lineIndexIterator(maxLine);
        while (it.hasNext()) {
            int line = it.nextInt();
            breakLinesRange(line, line);
        }
    }

    @Override
    public void destroyLayout() {
        destroyed = true;
        rowTable.clear();
        super.destroyLayout();
    }

    @Override
    public io.github.rosemoe.sora.widget.layout.Row getRowAt(int rowIndex) {
        if (rowTable.isEmpty()) {
            io.github.rosemoe.sora.widget.layout.Row r = new io.github.rosemoe.sora.widget.layout.Row();
            r.lineIndex = rowIndex;
            r.isLeadingRow = true;
            r.isTrailingRow = true;
            r.startColumn = 0;
            r.endColumn = text != null && rowIndex >= 0 && rowIndex < text.getLineCount()
                    ? text.getColumnCount(rowIndex) : 0;
            r.inlayHints = getInlayHints(rowIndex);
            r.renderTranslateX = 0f;
            return r;
        }
        WrappedRowRegion region = rowTable.get(rowIndex);
        boolean isLeading = rowIndex <= 0 || rowTable.get(rowIndex - 1).line != region.line;
        boolean isTrailing = rowIndex + 1 >= rowTable.size() || rowTable.get(rowIndex + 1).line != region.line;
        return region.toRow(isLeading, isTrailing, viewportWidth);
    }

    @Override
    public int getLineNumberForRow(int row) {
        if (rowTable.isEmpty()) {
            int count = text != null ? text.getLineCount() : 1;
            return Math.max(0, Math.min(row, count - 1));
        }
        int clamped = Math.max(0, Math.min(row, rowTable.size() - 1));
        return rowTable.get(clamped).line;
    }

    @Override
    public RowIterator obtainRowIterator(int initialRow, @Nullable SparseArray<ContentLine> contentLines) {
        return new HangingRowIterator(initialRow);
    }

    @Override
    public int getLayoutWidth() {
        return 0;
    }

    @Override
    public int getLayoutHeight() {
        CodeEditor host = editor;
        int rowHeight = host != null ? host.getRowHeight() : 0;
        return getRowCount() * rowHeight;
    }

    @Override
    public int getRowCount() {
        if (rowTable.isEmpty()) {
            return text != null ? text.getLineCount() : 0;
        }
        return rowTable.size();
    }

    @Override
    public int getRowCountForLine(int line) {
        if (rowTable.isEmpty()) {
            return 1;
        }
        int idx = findFirstRowForLine(line);
        int count = 0;
        while (idx < rowTable.size() && rowTable.get(idx).line == line) {
            count++;
            idx++;
        }
        return Math.max(1, count);
    }

    @Override
    public int getRowIndexForPosition(int index) {
        CodeEditor host = editor;
        if (host == null || text == null) return 0;
        CharPosition pos = text.getIndexer().getCharPosition(index);
        if (rowTable.isEmpty()) {
            return pos.line;
        }
        return findRow(pos.line, pos.column);
    }

    @Override
    public long getUpPosition(int line, int column) {
        if (rowTable.isEmpty()) {
            if (line - 1 < 0) return IntPair.pack(0, 0);
            int prevCols = text.getColumnCount(line - 1);
            return IntPair.pack(line - 1, Math.min(column, prevCols));
        }
        int curRow = findRow(line, column);
        if (curRow <= 0) {
            return IntPair.pack(0, 0);
        }
        return resolveVerticalMoveColumn(line, column, curRow - 1);
    }

    @Override
    public long getDownPosition(int line, int column) {
        if (rowTable.isEmpty()) {
            int lineCount = text.getLineCount();
            if (line + 1 >= lineCount) {
                return IntPair.pack(line, text.getColumnCount(line));
            }
            int nextCols = text.getColumnCount(line + 1);
            return IntPair.pack(line + 1, Math.min(column, nextCols));
        }
        int curRow = findRow(line, column);
        if (curRow + 1 >= rowTable.size()) {
            return IntPair.pack(line, text.getColumnCount(line));
        }
        return resolveVerticalMoveColumn(line, column, curRow + 1);
    }

    private long resolveVerticalMoveColumn(int line, int column, int targetRowIndex) {
        CodeEditor host = editor;
        WrappedRowRegion target = rowTable.get(targetRowIndex);
        if (host != null && host.getRenderer() != null) {
            float visualX = getCharLayoutOffset(line, column, new float[2])[1];
            float localX = visualX;
            if (target.startColumn != 0) {
                localX -= miniGraphWidth;
            }
            localX -= target.getRenderTranslateX(viewportWidth);
            TextRow tr = host.getRenderer().createTextRow(targetRowIndex);
            TextRow.ElementPosition pos = tr.getElementPositionForCursorOffset(localX);
            int col = Math.max(target.startColumn, Math.min(target.endColumn, pos.textOffset));
            return IntPair.pack(target.line, col);
        }
        int targetLen = target.endColumn - target.startColumn;
        int curStart = rowTable.get(findRow(line, column)).startColumn;
        int colDelta = Math.max(0, Math.min(column - curStart, targetLen));
        return IntPair.pack(target.line, target.startColumn + colDelta);
    }

    @NonNull
    @Override
    public Layout.VisualLocation getVisualPositionForLayoutOffset(float offsetX, float offsetY) {
        CodeEditor host = editor;
        if (host == null) {
            return new Layout.VisualLocation(0, 0, null, false);
        }
        int rowHeight = Math.max(1, host.getRowHeight());
        if (rowTable.isEmpty()) {
            int lineCount = Math.max(1, text.getLineCount());
            int line = Math.max(0, Math.min(lineCount - 1, (int) (offsetY / rowHeight)));
            TextRow tr = host.getRenderer().createTextRow(line);
            TextRow.ElementPosition pos = tr.getElementPositionForCursorOffset(offsetX);
            return new Layout.VisualLocation(line, pos.textOffset, pos.element, pos.isInElementBounds);
        }
        int row = Math.max(0, Math.min(rowTable.size() - 1, (int) (offsetY / rowHeight)));
        WrappedRowRegion region = rowTable.get(row);
        float adjustedX = offsetX;
        if (region.startColumn != 0) {
            adjustedX -= miniGraphWidth;
        }
        adjustedX -= region.getRenderTranslateX(viewportWidth);
        TextRow tr = host.getRenderer().createTextRow(row);
        TextRow.ElementPosition pos = tr.getElementPositionForCursorOffset(adjustedX);
        return new Layout.VisualLocation(region.line, pos.textOffset, pos.element, pos.isInElementBounds);
    }

    @NonNull
    @Override
    public float[] getCharLayoutOffset(int line, int column, @Nullable float[] dest) {
        if (dest == null) {
            dest = new float[2];
        }
        CodeEditor host = editor;
        if (host == null) {
            Arrays.fill(dest, 0f);
            return dest;
        }
        if (rowTable.isEmpty()) {
            dest[0] = host.getRowBottom(line);
            dest[1] = host.getRenderer().createTextRow(line).getCursorOffsetForIndex(column);
            return dest;
        }
        int row = findFirstRowForLine(line);
        if (row < rowTable.size()) {
            while (row + 1 < rowTable.size()
                    && rowTable.get(row).line == line
                    && rowTable.get(row + 1).line == line
                    && rowTable.get(row + 1).startColumn <= column) {
                row++;
            }
            WrappedRowRegion region = rowTable.get(row);
            dest[0] = host.getRowBottom(row);
            dest[1] = host.getRenderer().createTextRow(row).getCursorOffsetForIndex(column);
            if (region.startColumn != 0) {
                dest[1] += miniGraphWidth;
            }
            dest[1] += region.getRenderTranslateX(viewportWidth);
        } else {
            dest[0] = 0f;
            dest[1] = 0f;
        }
        return dest;
    }

    private static final class WrappedRowRegion {
        int line;
        final int startColumn;
        final int endColumn;
        final List<InlayHint> inlayHints;
        final float rowWidth;
        final boolean displayFromRight;
        final float hangingTranslateX;

        WrappedRowRegion(
                int line,
                int startColumn,
                int endColumn,
                @Nullable List<InlayHint> inlayHints,
                float rowWidth,
                boolean displayFromRight,
                float hangingTranslateX) {
            this.line = line;
            this.startColumn = startColumn;
            this.endColumn = endColumn;
            this.inlayHints = inlayHints;
            this.rowWidth = rowWidth;
            this.displayFromRight = displayFromRight;
            this.hangingTranslateX = hangingTranslateX;
        }

        float getRenderTranslateX(float width) {
            if (displayFromRight && width > rowWidth) {
                return width - rowWidth;
            }
            return hangingTranslateX;
        }

        io.github.rosemoe.sora.widget.layout.Row toRow(boolean isLeading, boolean isTrailing, float width) {
            io.github.rosemoe.sora.widget.layout.Row r = new io.github.rosemoe.sora.widget.layout.Row();
            r.isLeadingRow = isLeading;
            r.isTrailingRow = isTrailing;
            r.startColumn = startColumn;
            r.endColumn = endColumn;
            r.lineIndex = line;
            r.inlayHints = inlayHints == null ? Collections.emptyList() : inlayHints;
            r.renderTranslateX = getRenderTranslateX(width);
            return r;
        }
    }

    private final class HangingRowIterator implements RowIterator {
        private final int initRow;
        private int currentRow;
        private final io.github.rosemoe.sora.widget.layout.Row reusable = new io.github.rosemoe.sora.widget.layout.Row();

        HangingRowIterator(int initialRow) {
            this.initRow = initialRow;
            this.currentRow = initialRow;
        }

        @Override
        public boolean hasNext() {
            if (rowTable.isEmpty()) {
                return text != null && currentRow >= 0 && currentRow < text.getLineCount();
            }
            return currentRow >= 0 && currentRow < rowTable.size();
        }

        @Override
        public io.github.rosemoe.sora.widget.layout.Row next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            if (rowTable.isEmpty()) {
                reusable.lineIndex = currentRow;
                reusable.startColumn = 0;
                reusable.endColumn = text.getColumnCount(currentRow);
                reusable.inlayHints = getInlayHints(currentRow);
                reusable.isLeadingRow = true;
                reusable.isTrailingRow = true;
                reusable.renderTranslateX = 0f;
                currentRow++;
                return reusable;
            }
            WrappedRowRegion region = rowTable.get(currentRow);
            reusable.lineIndex = region.line;
            reusable.startColumn = region.startColumn;
            reusable.endColumn = region.endColumn;
            reusable.inlayHints = region.inlayHints == null ? Collections.emptyList() : region.inlayHints;
            reusable.isLeadingRow = currentRow <= 0 || rowTable.get(currentRow - 1).line != region.line;
            reusable.isTrailingRow = currentRow + 1 >= rowTable.size() || rowTable.get(currentRow + 1).line != region.line;
            reusable.renderTranslateX = region.getRenderTranslateX(viewportWidth);
            currentRow++;
            return reusable;
        }

        @Override
        public void reset() {
            currentRow = initRow;
        }
    }

    private static final class ChunkResult implements Comparable<ChunkResult> {
        final int index;
        final List<WrappedRowRegion> regions;

        ChunkResult(int index, List<WrappedRowRegion> regions) {
            this.index = index;
            this.regions = regions;
        }

        @Override
        public int compareTo(@NonNull ChunkResult other) {
            return Integer.compare(index, other.index);
        }
    }

    private final class ChunkTask extends AbstractLayout.LayoutTask<ChunkResult> {
        private final int taskIndex;
        private final int startLine;
        private final int endLine;
        private final Paint workerPaint;

        ChunkTask(AbstractLayout.TaskMonitor monitor, int taskIndex, int startLine, int endLine, Paint workerPaint) {
            super(monitor);
            this.taskIndex = taskIndex;
            this.startLine = startLine;
            this.endLine = endLine;
            this.workerPaint = workerPaint;
        }

        @Override
        protected ChunkResult compute() {
            CodeEditor host = editor;
            Content content = text;
            List<WrappedRowRegion> out = new ArrayList<>(Math.max(16, (endLine - startLine + 1)));
            if (host != null && content != null && !destroyed) {
                int clampedEnd = Math.min(endLine, content.getLineCount() - 1);
                for (int line = startLine; line <= clampedEnd && shouldRun(); line++) {
                    out.addAll(breakSingleLine(line, content.getLine(line), workerPaint, host, content));
                }
            }
            return new ChunkResult(taskIndex, out);
        }
    }
}
