package io.github.abdurazaaqmohammed.ui.editor.core;

import android.util.SparseArray;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;

import io.github.abdurazaaqmohammed.domain.editor.HangingIndentWordwrapLayoutRules;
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
    private static final int SYNC_CHAR_THRESHOLD = 16384;
    private static final int FAST_SYNC_MAX_LINES = 64;
    private static final int FAST_SYNC_MAX_CHARS = 2 * 1024 * 1024;
    private static final int FAST_BREAK_LINE_THRESHOLD = 2048;
    private static final int SINGLE_LINE_SYNC_MAX_CHARS = 16 * 1024;
    private static final int EXTRA_WIDTH_CACHE_SIZE = 2048;
    private static final int EXTRA_WIDTH_CACHE_MASK = EXTRA_WIDTH_CACHE_SIZE - 1;
    private static final int MAX_FALLBACK_COLS = 512;
    private static final int MAX_WORD_BACKTRACK = 48;
    private static final float LINES_PER_TASK = 3000f;
    private static final int MAX_TASKS = 8;
    private static final int MIN_WRAP_WIDTH_PX = 48;
    private static final float MIN_CONTINUATION_CHARS = 6f;

    private static final char[] ASCII_PRINTABLE = new char[95];
    static {
        for (int i = 0; i < ASCII_PRINTABLE.length; i++) {
            ASCII_PRINTABLE[i] = (char) (32 + i);
        }
    }

    private static final List<Span> WRAP_SPANS = Collections.singletonList(
            SpanFactory.obtainNoExt(0, TextStyle.makeStyle(0, 0, true, true, false)));
    private static final List<Span> NORMAL_SPANS = Collections.singletonList(
            SpanFactory.obtainNoExt(0, TextStyle.makeStyle(0)));

    private final boolean antiWordBreaking;
    private final boolean supportRtlRow;
    private final int viewportWidth;
    private final float miniGraphWidth;
    private final float fontSizePx;
    private final float spaceWidthPx;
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
        Paint hostPaint = editor.getTextPaint();
        this.fontSizePx = hostPaint != null ? hostPaint.getTextSize() : 0f;
        this.spaceWidthPx = hostPaint != null ? hostPaint.getSpaceWidth() : 0f;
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
        Paint hostPaint = ed.getTextPaint();
        float currentFontSize = hostPaint != null ? hostPaint.getTextSize() : 0f;
        float currentSpaceWidth = hostPaint != null ? hostPaint.getSpaceWidth() : 0f;
        float currentMiniGraph = (ed.getNonPrintablePaintingFlags() & CodeEditor.FLAG_DRAW_SOFT_WRAP) != 0
                ? ed.getRenderer().getMiniGraphWidth()
                : 0f;
        return Float.compare(fontSizePx, currentFontSize) == 0
                && Float.compare(spaceWidthPx, currentSpaceWidth) == 0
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
        if (canRunSyncBuild(content, lineCount)) {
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

        // Wrap leading lines synchronously so frame 1 renders wrapped right away.
        final int headEndLine = WordwrapChunkHelper.computeHeadEndLine(
                content, lineCount, SYNC_LINE_THRESHOLD, SYNC_CHAR_THRESHOLD);
        rowTable.clear();
        if (headEndLine > 0) {
            Paint headPaint = createWorkerPaint(host);
            List<WrappedRowRegion> headRows = new ArrayList<>(headEndLine + 16);
            for (int line = 0; line < headEndLine; line++) {
                headRows.addAll(breakSingleLine(line, content.getLine(line), headPaint, host, content));
            }
            rowTable.addAll(headRows);
        }
        if (lineCount - headEndLine <= 0) {
            host.setLayoutBusy(false);
            return;
        }
        submitTailChunks(host, content, headEndLine, lineCount, buildGen);
    }

    private void submitTailChunks(@NonNull CodeEditor host, @NonNull Content content,
                                  int startLine, int lineCount, int buildGen) {
        int remainingLines = lineCount - startLine;
        if (remainingLines <= 0) {
            host.setLayoutBusy(false);
            return;
        }
        int taskCount = Math.max(1, Math.min(MAX_TASKS, (int) Math.ceil(remainingLines / LINES_PER_TASK)));
        int linesPerTask = remainingLines / taskCount;
        AbstractLayout.TaskMonitor monitor = new AbstractLayout.TaskMonitor(taskCount, (results, cancelledCount) -> {
            List<ChunkResult> chunks = new ArrayList<>();
            if (results != null) {
                for (Object item : results) {
                    if (item instanceof ChunkResult) chunks.add((ChunkResult) item);
                }
            }
            Collections.sort(chunks);
            host.postInLifecycle(() -> {
                if (destroyed || editor != host) return;
                if (editGeneration != buildGen) {
                    rebuildAllRows();
                    return;
                }
                if (startLine == 0) rowTable.clear();
                else dropRowsFrom(startLine);
                for (ChunkResult chunk : chunks) rowTable.addAll(chunk.regions);
                host.setLayoutBusy(false);
                if (host.getEventHandler() != null) host.getEventHandler().scrollBy(0f, 0f);
            });
        });

        // Keep navigation and editing blocked until the row table covers the complete document.
        host.setLayoutBusy(true);
        for (int i = 0; i < taskCount; i++) {
            int chunkStart = startLine + i * linesPerTask;
            int chunkEnd = (i + 1 == taskCount) ? (lineCount - 1) : (startLine + (i + 1) * linesPerTask - 1);
            super.submitTask(new ChunkTask(monitor, i, chunkStart, chunkEnd, createWorkerPaint(host)));
        }
    }

    private void dropRowsFrom(int startLine) {
        int dropFrom = findFirstRowForLine(startLine);
        if (dropFrom < rowTable.size()) rowTable.subList(dropFrom, rowTable.size()).clear();
    }

    private boolean canRunSyncBuild(@NonNull Content content, int lineCount) {
        int totalLen = content.length();
        if (lineCount <= SYNC_LINE_THRESHOLD && totalLen <= SYNC_CHAR_THRESHOLD) {
            return true;
        }
        if (lineCount <= FAST_SYNC_MAX_LINES && totalLen <= FAST_SYNC_MAX_CHARS) {
            for (int line = 0; line < lineCount; line++) {
                ContentLine cl = content.getLine(line);
                if (cl.length() > SINGLE_LINE_SYNC_MAX_CHARS || cl.mayNeedBidi()) return false;
            }
            return true;
        }
        // A single ultra-long line (a one-line multi-megabyte token blob, for example) must also
        // build here. The chunked builder can lose the race with the first render, and when its
        // callback never lands getRowAt() and HangingRowIterator fall back to MAX_FALLBACK_COLS,
        // which silently hides everything past the first 512 columns. breakSingleLine() sends
        // such a line through breakLongLtrLine(), which walks it once with cached glyph widths,
        // so the synchronous build stays bounded and every column becomes addressable.
        if (lineCount == 1 && totalLen <= SINGLE_LINE_SYNC_MAX_CHARS) {
            ContentLine line = content.getLine(0);
            if (!line.mayNeedBidi()) {
                List<InlayHint> hints = getInlayHints(0);
                if (hints == null || hints.isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    @NonNull
    private Paint createWorkerPaint(@NonNull CodeEditor host) {
        Paint paint = new Paint(host.isRenderFunctionCharacters());
        if (host.getTextPaint() != null) {
            paint.set(host.getTextPaint());
            // Refresh Paint's cached `spaceWidth` after copying Android Paint attributes;
            // `Paint.set(Paint)` does not trigger `onAttributeUpdate()`, which leaves `\t` widths stale.
            paint.onAttributeUpdate();
        }
        return paint;
    }

    private static void resetWorkerPaintStyle(@NonNull Paint paint) {
        paint.setFakeBoldText(false);
        paint.setTextSkewX(0f);
    }

    private float resolveHangingIndentPx(float rawIndentPx, float spaceWidth, @NonNull CodeEditor host) {
        float minContTextPx = Math.max(
                Math.max(1f, spaceWidth) * MIN_CONTINUATION_CHARS,
                Math.min(viewportWidth * 0.35f, host.getDpUnit() * 48f));
        return WrappedIndentPolicy.computeVisualIndentWidth(
                rawIndentPx, viewportWidth - miniGraphWidth, minContTextPx);
    }

    @NonNull
    private static List<TextRow.WordwrapRow> breakTextWithWrapSpans(
            @NonNull TextRow textRow,
            @NonNull ContentLine line,
            int startCol,
            int endCol,
            @Nullable List<InlayHint> lineHints,
            @NonNull Directions directions,
            @NonNull Paint paint,
            @NonNull TextRowParams rowParams,
            int maxWidth,
            boolean antiWordBreak) {
        try {
            textRow.set(line, startCol, endCol, WRAP_SPANS, lineHints, directions, paint, null, rowParams);
            return textRow.breakText(maxWidth, antiWordBreak);
        } finally {
            resetWorkerPaintStyle(paint);
        }
    }

    private static float measureLeadingIndentPx(
            @NonNull TextRow textRow,
            @NonNull ContentLine line,
            int lineLen,
            int leadingCols,
            @Nullable List<InlayHint> lineHints,
            @NonNull Directions directions,
            @NonNull Paint paint,
            @NonNull TextRowParams rowParams) {
        resetWorkerPaintStyle(paint);
        textRow.set(line, 0, lineLen, NORMAL_SPANS, lineHints, directions, paint, null, rowParams);
        return textRow.getCursorOffsetForIndex(leadingCols);
    }

    @NonNull
    private static List<WrappedRowRegion> breakRemainderWithIndent(
            int lineNumber,
            @NonNull ContentLine line,
            int lineLen,
            int firstEnd,
            float firstWidth,
            @Nullable List<InlayHint> firstHints,
            @Nullable List<InlayHint> lineHints,
            @NonNull Directions directions,
            @NonNull Paint paint,
            @NonNull TextRowParams rowParams,
            @NonNull TextRow textRow,
            int contWrapWidth,
            float hangingIndentPx,
            boolean antiWordBreak) {
        List<TextRow.WordwrapRow> contRows = breakTextWithWrapSpans(
                textRow, line, firstEnd, lineLen, lineHints, directions, paint, rowParams,
                contWrapWidth, antiWordBreak);
        List<WrappedRowRegion> result = new ArrayList<>(contRows.size() + 1);
        result.add(new WrappedRowRegion(lineNumber, 0, firstEnd, firstHints, firstWidth, false, 0f));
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

        List<InlayHint> lineHints = getInlayHints(lineNumber);
        if (lineLen > FAST_BREAK_LINE_THRESHOLD && (lineHints == null || lineHints.isEmpty())) {
            return breakLongLtrLine(lineNumber, line, lineLen, paint, host, displayFromRight);
        }

        EditorRenderer renderer = host.getRenderer();
        TextRowParams rowParams = renderer != null ? renderer.createTextRowParams() : null;
        if (rowParams == null) {
            return Collections.singletonList(
                    new WrappedRowRegion(lineNumber, 0, lineLen, lineHints, 0f, displayFromRight, 0f));
        }

        Directions directions = content.getLineDirections(lineNumber);
        TextRow textRow = new TextRow();
        List<TextRow.WordwrapRow> fullRows = breakTextWithWrapSpans(
                textRow, line, 0, lineLen, lineHints, directions, paint, rowParams,
                viewportWidth, antiWordBreaking);
        if (fullRows.size() <= 1) {
            return toRegions(lineNumber, fullRows, displayFromRight, 0f);
        }

        int leadingCols = displayFromRight ? 0 : WrappedIndentPolicy.countLeadingWhitespace(line);
        if (leadingCols <= 0) {
            return toRegions(lineNumber, fullRows, displayFromRight, 0f);
        }

        TextRow.WordwrapRow firstRow = fullRows.get(0);
        int firstEnd = firstRow.endColumn;
        float firstWidth = firstRow.rowWidth;
        List<InlayHint> firstHints = firstRow.inlayHints;

        if (firstEnd <= leadingCols && antiWordBreaking) {
            List<TextRow.WordwrapRow> hardRows = breakTextWithWrapSpans(
                    textRow, line, 0, lineLen, lineHints, directions, paint, rowParams,
                    viewportWidth, false);
            if (hardRows.size() <= 1) {
                return toRegions(lineNumber, hardRows, displayFromRight, 0f);
            }
            TextRow.WordwrapRow hardFirst = hardRows.get(0);
            if (hardFirst.endColumn > leadingCols) {
                int chosenEnd = WrappedIndentPolicy.chooseFirstRowBreakAfterLeadingWhitespace(
                        line, leadingCols, hardFirst.endColumn, lineLen);
                if (chosenEnd >= lineLen) {
                    return toRegions(lineNumber, hardRows, displayFromRight, 0f);
                }
                if (chosenEnd == hardFirst.endColumn) {
                    firstEnd = hardFirst.endColumn;
                    firstWidth = hardFirst.rowWidth;
                    firstHints = hardFirst.inlayHints;
                } else {
                    firstEnd = chosenEnd;
                    List<TextRow.WordwrapRow> adjusted = breakTextWithWrapSpans(
                            textRow, line, 0, firstEnd, lineHints, directions, paint, rowParams,
                            Integer.MAX_VALUE / 4, false);
                    if (!adjusted.isEmpty()) {
                        firstWidth = adjusted.get(0).rowWidth;
                        firstHints = adjusted.get(0).inlayHints;
                    } else {
                        firstWidth = 0f;
                        firstHints = null;
                    }
                }
            }
        }

        if (firstEnd <= leadingCols || firstEnd >= lineLen) {
            return toRegions(lineNumber, fullRows, displayFromRight, 0f);
        }

        float rawIndentPx = measureLeadingIndentPx(
                textRow, line, lineLen, leadingCols, lineHints, directions, paint, rowParams);
        float hangingIndentPx = resolveHangingIndentPx(rawIndentPx, paint.getSpaceWidth(), host);
        if (hangingIndentPx <= 0f) {
            if (firstEnd != firstRow.endColumn) {
                return breakRemainderWithIndent(
                        lineNumber, line, lineLen, firstEnd, firstWidth, firstHints,
                        lineHints, directions, paint, rowParams, textRow,
                        viewportWidth, 0f, antiWordBreaking);
            }
            return toRegions(lineNumber, fullRows, displayFromRight, 0f);
        }

        int contWrapWidth = WrappedIndentPolicy.computeContinuationWrapWidth(
                viewportWidth, hangingIndentPx, miniGraphWidth, MIN_WRAP_WIDTH_PX);
        return breakRemainderWithIndent(
                lineNumber, line, lineLen, firstEnd, firstWidth, firstHints,
                lineHints, directions, paint, rowParams, textRow,
                contWrapWidth, hangingIndentPx, antiWordBreaking);
    }

    @NonNull
    private List<WrappedRowRegion> breakLongLtrLine(
            int lineNumber,
            @NonNull ContentLine line,
            int lineLen,
            @NonNull Paint paint,
            @NonNull CodeEditor host,
            boolean displayFromRight) {
        resetWorkerPaintStyle(paint);
        float[] asciiWidths = new float[128];
        float[] printableWidths = new float[ASCII_PRINTABLE.length];
        paint.getTextWidths(ASCII_PRINTABLE, 0, ASCII_PRINTABLE.length, printableWidths);
        for (int i = 0; i < ASCII_PRINTABLE.length; i++) {
            asciiWidths[32 + i] = printableWidths[i];
        }
        float spaceWidth = Math.max(1f, asciiWidths[' ']);
        asciiWidths['\t'] = Math.max(1, tabWidth) * spaceWidth;
        // O(1) fast widths for uniform CJK ideographs and fullwidth punctuation.
        float cjkWidth = paint.measureText("\u6211");
        float fullwidthWidth = paint.measureText("\uff0c");

        char[] extraKeys = new char[EXTRA_WIDTH_CACHE_SIZE];
        float[] extraVals = new float[EXTRA_WIDTH_CACHE_SIZE];
        boolean[] extraValid = new boolean[EXTRA_WIDTH_CACHE_SIZE];
        char[] singleCharBuf = new char[1];
        int minGlyphPx = Math.max(2, (int) Math.floor(paint.getTextSize() * 0.25f));
        char[] complexSliceBuf = new char[Math.max(256, Math.min(1024, (viewportWidth / minGlyphPx) + 32))];
        float[] measured = new float[1];

        int estRowChars = Math.max(16, (int) (viewportWidth / Math.max(4f, spaceWidth)));
        List<WrappedRowRegion> result = new ArrayList<>(Math.max(8, (lineLen / estRowChars) + 8));

        int leadingCols = displayFromRight ? 0 : WrappedIndentPolicy.countLeadingWhitespace(line);
        int firstEnd = findFastCachedRowEnd(
                line, 0, lineLen, viewportWidth, paint, spaceWidth, leadingCols,
                asciiWidths, cjkWidth, fullwidthWidth, extraKeys, extraVals, extraValid, singleCharBuf, complexSliceBuf, measured);
        result.add(new WrappedRowRegion(lineNumber, 0, firstEnd, null, measured[0], displayFromRight, 0f));
        if (firstEnd >= lineLen) {
            return result;
        }

        int contWidth = viewportWidth;
        float hangingIndentPx = 0f;
        if (!displayFromRight && leadingCols > 0 && firstEnd > leadingCols) {
            float rawIndentPx = measureWhitespaceWidth(line, leadingCols, spaceWidth);
            hangingIndentPx = resolveHangingIndentPx(rawIndentPx, spaceWidth, host);
            if (hangingIndentPx > 0f) {
                contWidth = WrappedIndentPolicy.computeContinuationWrapWidth(
                        viewportWidth, hangingIndentPx, miniGraphWidth, MIN_WRAP_WIDTH_PX);
            }
        }

        int pos = firstEnd;
        while (pos < lineLen) {
            int nextEnd = findFastCachedRowEnd(
                    line, pos, lineLen, contWidth, paint, spaceWidth, pos,
                    asciiWidths, cjkWidth, fullwidthWidth, extraKeys, extraVals, extraValid, singleCharBuf, complexSliceBuf, measured);
            result.add(new WrappedRowRegion(lineNumber, pos, nextEnd, null, measured[0], displayFromRight, hangingIndentPx));
            pos = nextEnd;
        }
        return result;
    }

    private float measureWhitespaceWidth(@NonNull ContentLine line, int count, float spaceWidth) {
        float total = 0f;
        float tabPx = Math.max(1, tabWidth) * spaceWidth;
        for (int i = 0; i < count; i++) {
            total += line.charAt(i) == '\t' ? tabPx : spaceWidth;
        }
        return total;
    }

    private int findFastCachedRowEnd(
            @NonNull ContentLine line,
            int startCol,
            int lineLen,
            int maxWidthPx,
            @NonNull Paint paint,
            float spaceWidth,
            int minBacktrackCol,
            @NonNull float[] asciiWidths, float cjkWidth, float fullwidthWidth,
            @NonNull char[] extraKeys, @NonNull float[] extraVals, @NonNull boolean[] extraValid,
            @NonNull char[] singleCharBuf, @NonNull char[] complexSliceBuf, @NonNull float[] measuredOut) {
        HangingIndentWordwrapLayoutRules rules = HangingIndentWordwrapLayoutRules.defaultInstance;
        float wrapLimit = Math.max(1f, maxWidthPx - 2f);
        float used = 0f;
        int col = startCol;
        while (col < lineLen) {
            char ch = line.charAt(col);
            float w;
            if (ch < 128) {
                if (ch < 32 && ch != '\t') {
                    return findFastRowEndComplex(line, startCol, lineLen, maxWidthPx, paint, spaceWidth, complexSliceBuf, measuredOut);
                }
                w = asciiWidths[ch];
            } else if (rules.isCjkIdeograph(ch)) {
                w = cjkWidth;
            } else if (rules.isFullwidthUniformChar(ch)) {
                w = fullwidthWidth;
            } else if (rules.isComplexBreakChar(ch)) {
                return findFastRowEndComplex(line, startCol, lineLen, maxWidthPx, paint, spaceWidth, complexSliceBuf, measuredOut);
            } else {
                int slot = ch & EXTRA_WIDTH_CACHE_MASK;
                if (extraValid[slot] && extraKeys[slot] == ch) {
                    w = extraVals[slot];
                } else {
                    singleCharBuf[0] = ch;
                    w = paint.measureText(singleCharBuf, 0, 1);
                    extraKeys[slot] = ch;
                    extraVals[slot] = w;
                    extraValid[slot] = true;
                }
            }
            if (col > startCol && used + w > wrapLimit) {
                break;
            }
            used += w;
            col++;
            if (used >= wrapLimit) {
                break;
            }
        }
        int backtrackFloor = Math.max(startCol, minBacktrackCol);
        if (antiWordBreaking && col < lineLen && col > backtrackFloor
                && isBreakableWordChar(line.charAt(col - 1))
                && isBreakableWordChar(line.charAt(col))) {
            int back = col - 1;
            while (back > backtrackFloor && (col - back) <= MAX_WORD_BACKTRACK
                    && isBreakableWordChar(line.charAt(back - 1))) {
                back--;
            }
            if (back > backtrackFloor && !isBreakableWordChar(line.charAt(back - 1))
                    && (col - back) <= MAX_WORD_BACKTRACK) {
                col = back;
            }
        }
        if (col <= startCol) col = Math.min(lineLen, startCol + 1);
        measuredOut[0] = used;
        return col;
    }

    private int findFastRowEndComplex(
            @NonNull ContentLine line,
            int startCol,
            int lineLen,
            int maxWidthPx,
            @NonNull Paint paint,
            float spaceWidth,
            @NonNull char[] sliceBuf,
            @NonNull float[] measuredOut) {
        int minGlyphPx = Math.max(2, (int) Math.floor(paint.getTextSize() * 0.25f));
        int sliceCap = Math.max(64, Math.min(sliceBuf.length, (maxWidthPx / minGlyphPx) + 32));
        int windowLen = Math.min(lineLen - startCol, sliceCap);
        if (windowLen <= 1) {
            measuredOut[0] = maxWidthPx;
            return startCol + windowLen;
        }
        int firstTabRel = -1;
        for (int i = 0; i < windowLen; i++) {
            char ch = line.charAt(startCol + i);
            sliceBuf[i] = ch;
            if (ch == '\t' && firstTabRel < 0) {
                firstTabRel = i;
            }
        }
        float maxWidth = Math.max(1f, maxWidthPx);
        if (firstTabRel < 0) {
            int fit = paint.breakText(sliceBuf, 0, windowLen, maxWidth, measuredOut);
            fit = WordwrapChunkHelper.adjustFastBreakColumn(
                    line, startCol, lineLen, sliceBuf, 0, windowLen, fit, false, antiWordBreaking, MAX_WORD_BACKTRACK);
            return startCol + fit;
        }
        return WordwrapChunkHelper.findFastRowEndWithTabs(
                line, startCol, lineLen, maxWidth, paint, spaceWidth, tabWidth,
                antiWordBreaking, MAX_WORD_BACKTRACK, sliceBuf, windowLen, measuredOut);
    }

    private static boolean isBreakableWordChar(char c) {
        return HangingIndentWordwrapLayoutRules.defaultInstance.isBreakableWordChar(c);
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
        int removeEnd = insertAt;
        while (removeEnd < rowTable.size() && rowTable.get(removeEnd).line <= endLine) {
            removeEnd++;
        }
        if (removeEnd > insertAt) {
            rowTable.subList(insertAt, removeEnd).clear();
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
        if (rowTable.isEmpty()) return;
        boolean largeInsert = (endLine - startLine) >= SYNC_LINE_THRESHOLD
                || (insertedContent != null && insertedContent.length() > SYNC_CHAR_THRESHOLD);
        if (largeInsert) {
            CodeEditor host = editor;
            if (host == null || content == null || destroyed) return;
            dropRowsFrom(startLine);
            submitTailChunks(host, content, Math.max(0, startLine), content.getLineCount(), editGeneration);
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
        if (rowTable.isEmpty()) return;
        int delta = endLine - startLine;
        if (delta > 0) {
            int removePos = findFirstRowForLine(startLine + 1);
            int removeEnd = removePos;
            while (removeEnd < rowTable.size() && rowTable.get(removeEnd).line <= endLine) {
                removeEnd++;
            }
            if (removeEnd > removePos) {
                rowTable.subList(removePos, removeEnd).clear();
            }
            for (int i = removePos; i < rowTable.size(); i++) {
                rowTable.get(i).line -= delta;
            }
        }
        if (content.getColumnCount(startLine) > SYNC_CHAR_THRESHOLD) {
            CodeEditor host = editor;
            if (host == null || destroyed) return;
            dropRowsFrom(startLine);
            submitTailChunks(host, content, Math.max(0, startLine), content.getLineCount(), editGeneration);
            return;
        }
        breakLinesRange(startLine, startLine);
    }

    @Override
    public void invalidateLines(@NonNull StyleUpdateRange range) {
        if (text == null || destroyed) return;
        WordwrapChunkHelper.InvalidatePlan plan = WordwrapChunkHelper.planInvalidate(
                text, range, SYNC_LINE_THRESHOLD, SYNC_CHAR_THRESHOLD);
        if (plan.lines.isEmpty() && !plan.asyncNeeded) return;
        if (plan.asyncNeeded) {
            CodeEditor host = editor;
            if (host == null || destroyed) return;
            editGeneration++;
            if (plan.firstLine <= 0) {
                rebuildAllRows();
            } else {
                dropRowsFrom(plan.firstLine);
                submitTailChunks(host, text, plan.firstLine, text.getLineCount(), editGeneration);
            }
            return;
        }
        for (int line : plan.lines) breakLinesRange(line, line);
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
            return WordwrapChunkHelper.buildFallbackRow(
                    text, rowIndex, MAX_FALLBACK_COLS, getInlayHints(rowIndex));
        }
        if (rowIndex < 0) {
            rowIndex = 0;
        } else if (rowIndex >= rowTable.size()) {
            int lastLine = rowTable.get(rowTable.size() - 1).line;
            int maxLine = text != null ? Math.max(0, text.getLineCount() - 1) : lastLine;
            int targetLine = Math.max(0, Math.min(lastLine + (rowIndex - rowTable.size()) + 1, maxLine));
            return WordwrapChunkHelper.buildFallbackRow(
                    text, targetLine, MAX_FALLBACK_COLS, getInlayHints(targetLine));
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
            int clampedCol = Math.max(0, Math.min(column, MAX_FALLBACK_COLS));
            dest[1] = clampedCol == 0 ? 0f
                    : host.getRenderer().createTextRow(line).getCursorOffsetForIndex(clampedCol);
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
                reusable.endColumn = Math.min(text.getColumnCount(currentRow), MAX_FALLBACK_COLS);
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
