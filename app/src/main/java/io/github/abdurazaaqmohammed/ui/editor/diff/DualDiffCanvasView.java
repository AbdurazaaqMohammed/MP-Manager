package io.github.abdurazaaqmohammed.ui.editor.diff;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.OverScroller;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.difflib.text.DiffRow;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.DiffCanvasMath;
import io.github.abdurazaaqmohammed.util.text.TextDiffEngine;

/**
 * High-performance dual-pane diff view modeled after MT Manager's comparator:
 * renders only visible wrapped lines directly on Canvas without blank spacer
 * rows, synchronizes matching blocks smoothly, draws cubic Bezier ribbons
 * in a wide center gutter, differentiates CHANGE/DELETE/INSERT colors,
 * highlights inline character differences lazily, highlights the active jumped
 * hunk, and renders a side diff minimap scrollbar.
 */
public class DualDiffCanvasView extends View {

    static final int MAX_RENDERED_CHARS_PER_LINE = 4096;
    private static final int MINIMAP_BUCKETS = 360;
    private static final int MAX_INLINE_DP_LEN = 256;

    public static final class PaneLine {
        public final String text;
        public final int lineNumber;

        public PaneLine(String text, int lineNumber) {
            this.text = sanitizeDisplayText(text);
            this.lineNumber = lineNumber;
        }
    }

    /**
     * Replaces NUL and control characters that Skia either ignores (creating huge
     * invisible wrapped blocks on binary files) or renders poorly, while collapsing
     * long NUL runs so binary headers remain readable next to diffs.
     */
    public static String sanitizeDisplayText(String raw) {
        return DiffCanvasMath.sanitizeDisplayText(raw, MAX_RENDERED_CHARS_PER_LINE);
    }

    List<PaneLine> leftLines = Collections.emptyList();
    List<PaneLine> rightLines = Collections.emptyList();
    List<TextDiffEngine.DiffHunk> hunks = Collections.emptyList();

    int[] leftLineStartRow = new int[]{0};
    int[] rightLineStartRow = new int[]{0};
    private int[] pairedRightForLeft = new int[0];
    private int[] pairedLeftForRight = new int[0];
    int[] hunkScrollStartRow = new int[]{0};
    int[] hunkLeftStartRow = new int[0];
    int[] hunkLeftEndRow = new int[0];
    int[] hunkRightStartRow = new int[0];
    int[] hunkRightEndRow = new int[0];

    private final LruCache<Long, DiffCanvasMath.InlineRanges> inlineDiffCache = new LruCache<>(256);
    private final DualDiffCanvasViewCapHelper.InlineRangesProvider inlineRangesProvider =
            (lineIdx, isLeft) -> getInlineRangesForLine(lineIdx, isLeft);

    /** Precomputed bucket colors for O(1) minimap drawing on huge files. */
    private final int[] minimapBuckets = new int[MINIMAP_BUCKETS];

    private int totalTrackRows = 0;
    int charsPerLine = 28;
    float rowHeight;
    float textBaselineOffset;
    private float numBaselineOffset;
    float gutterWidth;
    float numColWidth;
    float panePaddingH;
    float minimapWidth;
    private float activeAccentBarWidth;

    boolean wordWrap = true;
    float scrollY = 0f;
    private float maxScrollY = 0f;
    float leftScrollX = 0f;
    float rightScrollX = 0f;
    private float maxLeftScrollX = 0f;
    private float maxRightScrollX = 0f;
    private int maxLeftLineChars = 0;
    private int maxRightLineChars = 0;
    private boolean activeTouchLeftPane = true;
    private boolean flingLeftPane = true;

    private int highlightedHunkIndex = -1;
    private String searchQuery = "";
    private boolean searchMatchCase = false;
    boolean draggingMinimap = false;

    private final Paint bgPaint = new Paint();
    private final Paint gutterBgPaint = new Paint();
    private final Paint equalBlockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint equalBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint changeBlockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint changeBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inlineDiffPaint = new Paint();
    private final Paint deleteBlockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint deleteBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint insertBlockPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint insertBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeAccentPaint = new Paint();
    private final Paint minimapBgPaint = new Paint();
    private final Paint minimapMarkerPaint = new Paint();
    private final Paint minimapThumbPaint = new Paint();
    private final Paint searchHighlightPaint = new Paint();
    final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lineNumPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dividerPaint = new Paint();
    private final Path bezierPath = new Path();
    public interface OnZoomChangeListener {
        void onZoomChanged(float zoomScale, boolean finished);
    }

    private static final float BASE_TEXT_SIZE_SP = 11.5f;
    private static final float BASE_NUM_SIZE_SP = 9.5f;
    private static final float ZOOM_EPSILON = 0.01f;
    private final OverScroller scroller;
    private final GestureDetector gestureDetector;
    final ScaleGestureDetector scaleDetector;
    private float zoomScale = 1f;
    boolean pinchInProgress;
    boolean waitForFreshDown;
    int currentPointerCount;
    @Nullable
    private OnZoomChangeListener zoomChangeListener;
    @Nullable
    OnLineLongPressListener longPressListener;

    public interface OnLineLongPressListener {
        void onLineLongPress(boolean leftPane, int lineIndex, int lineNumber,
                             @NonNull String lineText, int hunkIndex);
    }

    private int colorChangeMarker;
    private int colorDeleteMarker;
    private int colorInsertMarker;

    public DualDiffCanvasView(Context context) {
        this(context, null);
    }

    public DualDiffCanvasView(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public DualDiffCanvasView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        scroller = new OverScroller(context);
        gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(@NonNull MotionEvent e) {
                scroller.forceFinished(true);
                float centerX = (getWidth() - minimapWidth) * 0.5f;
                activeTouchLeftPane = e.getX() <= centerX;
                return true;
            }

            @Override
            public boolean onScroll(@Nullable MotionEvent e1, @NonNull MotionEvent e2, float distanceX, float distanceY) {
                if (!draggingMinimap) {
                    if (!wordWrap && Math.abs(distanceX) > Math.abs(distanceY) * 1.15f) {
                        scrollPaneX(activeTouchLeftPane, distanceX);
                    } else if (!wordWrap && Math.abs(distanceY) <= Math.abs(distanceX) * 1.15f) {
                        scrollPaneX(activeTouchLeftPane, distanceX);
                        scrollByY(distanceY);
                    } else {
                        scrollByY(distanceY);
                    }
                }
                return true;
            }

            @Override
            public boolean onFling(@Nullable MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
                if (!draggingMinimap) {
                    if (!wordWrap) {
                        float curX = leftScrollX;
                        float maxX = Math.max(maxLeftScrollX, maxRightScrollX);
                        float vx = Math.abs(velocityX) > Math.abs(velocityY) * 0.65f ? -velocityX : 0f;
                        float vy = Math.abs(velocityY) > Math.abs(velocityX) * 0.65f ? -velocityY : 0f;
                        scroller.fling((int) curX, (int) scrollY, (int) vx, (int) vy,
                                0, (int) Math.max(0f, maxX), 0, (int) Math.max(0f, maxScrollY));
                    } else {
                        scroller.fling(0, (int) scrollY, 0, (int) -velocityY,
                                0, 0, 0, (int) Math.max(0f, maxScrollY));
                    }
                    postInvalidateOnAnimation();
                }
                return true;
            }

            @Override
            public void onLongPress(@NonNull MotionEvent e) {
                handleLongPress(e);
            }
        });

        initPaints(context);
        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(@NonNull ScaleGestureDetector detector) {
                if (currentPointerCount < 2) return false;
                pinchInProgress = true;
                draggingMinimap = false;
                scroller.forceFinished(true);
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }

            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                if (currentPointerCount < 2) return false;
                float factor = detector.getScaleFactor();
                if (Float.isNaN(factor) || Float.isInfinite(factor) || factor <= 0f) return false;
                float raw = zoomScale * factor;
                float next = DiffHorizontalScrollController.clampZoom(raw);
                if (Math.abs(next - zoomScale) >= ZOOM_EPSILON) {
                    applyZoomInternal(next);
                    if (zoomChangeListener != null) {
                        zoomChangeListener.onZoomChanged(zoomScale, false);
                    }
                    return true;
                }
                // Consume only when clamped at min/max so slow pinches still accumulate.
                return next == zoomScale && raw != next;
            }

            @Override
            public void onScaleEnd(@NonNull ScaleGestureDetector detector) {
                pinchInProgress = false;
                waitForFreshDown = true;
                if (zoomChangeListener != null) {
                    zoomChangeListener.onZoomChanged(zoomScale, true);
                }
            }
        });
        scaleDetector.setQuickScaleEnabled(false);
    }

    public void setOnZoomChangeListener(@Nullable OnZoomChangeListener listener) {
        this.zoomChangeListener = listener;
    }

    public void setOnLineLongPressListener(@Nullable OnLineLongPressListener listener) {
        this.longPressListener = listener;
    }

    private void handleLongPress(@NonNull MotionEvent e) {
        if (DualDiffCanvasSelectionOverlay.onCanvasLongPress(this, e)) return;
        if (longPressListener == null || draggingMinimap || pinchInProgress
                || scaleDetector.isInProgress() || waitForFreshDown
                || currentPointerCount > 1 || hunks.isEmpty()) {
            return;
        }
        float contentRight = getWidth() - minimapWidth;
        if (e.getX() >= contentRight) return;
        boolean leftPane = e.getX() <= contentRight * 0.5f;
        List<PaneLine> lines = leftPane ? leftLines : rightLines;
        int[] startRows = leftPane ? leftLineStartRow : rightLineStartRow;
        if (lines.isEmpty() || startRows.length < 2 || rowHeight <= 0f) return;

        float trackRow = scrollY / rowHeight;
        int anchorHunk = findHunkForTrackRow(trackRow);
        float paneScrollY = leftPane
                ? mapLeftScrollY(anchorHunk, trackRow)
                : mapRightScrollY(anchorHunk, trackRow);
        int totalRows = startRows[lines.size()];
        int visualRow = (int) Math.floor((paneScrollY + e.getY()) / rowHeight);
        if (visualRow < 0 || visualRow >= totalRows) return;

        int lineIndex = DiffCanvasMath.findLineForVisualRow(startRows, visualRow);
        if (lineIndex < 0 || lineIndex >= lines.size()) return;
        PaneLine line = lines.get(lineIndex);
        int hunkIndex = findHunkForLineIndex(leftPane, lineIndex);
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        longPressListener.onLineLongPress(leftPane, lineIndex, line.lineNumber, line.text, hunkIndex);
    }

    int findHunkForLineIndex(boolean leftPane, int lineIndex) {
        int lo = 0;
        int hi = hunks.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            TextDiffEngine.DiffHunk hunk = hunks.get(mid);
            int start = leftPane ? hunk.leftStart : hunk.rightStart;
            int end = leftPane ? hunk.leftEnd : hunk.rightEnd;
            if (end <= lineIndex) {
                lo = mid + 1;
            } else if (start > lineIndex) {
                hi = mid - 1;
            } else {
                return mid;
            }
        }
        return -1;
    }

    public float getZoomScale() {
        return zoomScale;
    }

    public void setZoomScale(float scale) {
        float clamped = DiffHorizontalScrollController.clampZoom(scale);
        if (Math.abs(clamped - zoomScale) < 0.001f) return;
        applyZoomInternal(clamped);
    }

    private void applyZoomInternal(float scale) {
        float anchorRow = rowHeight > 0f ? scrollY / rowHeight : 0f;
        zoomScale = scale;
        updateFontMetrics();
        rebuildLayoutTables();
        scrollY = Math.max(0f, Math.min(maxScrollY, anchorRow * rowHeight));
        invalidate();
    }

    private void updateFontMetrics() {
        float textSizePx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, BASE_TEXT_SIZE_SP * zoomScale, getResources().getDisplayMetrics());
        float numSizePx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, BASE_NUM_SIZE_SP * Math.min(1f, zoomScale), getResources().getDisplayMetrics());
        textPaint.setTextSize(textSizePx);
        lineNumPaint.setTextSize(numSizePx);

        Paint.FontMetrics fm = textPaint.getFontMetrics();
        rowHeight = Math.max(18f, (float) Math.ceil((fm.descent - fm.ascent) * 1.25f));
        textBaselineOffset = (rowHeight - (fm.descent + fm.ascent)) * 0.5f;

        Paint.FontMetrics nfm = lineNumPaint.getFontMetrics();
        numBaselineOffset = (rowHeight - (nfm.descent + nfm.ascent)) * 0.5f;
    }

    private void initPaints(Context context) {
        int nightMask = context.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        boolean isDarkTheme = nightMask == android.content.res.Configuration.UI_MODE_NIGHT_YES;

        panePaddingH = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 4f, context.getResources().getDisplayMetrics());
        minimapWidth = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 8f, context.getResources().getDisplayMetrics());
        activeAccentBarWidth = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 3f, context.getResources().getDisplayMetrics());

        textPaint.setTypeface(Typeface.MONOSPACE);
        lineNumPaint.setTypeface(Typeface.MONOSPACE);
        updateFontMetrics();

        int[] markers = DualDiffCanvasViewCapHelper.applyThemePaints(isDarkTheme,
                bgPaint, gutterBgPaint, equalBlockPaint, equalBorderPaint,
                changeBlockPaint, changeBorderPaint, inlineDiffPaint,
                deleteBlockPaint, deleteBorderPaint, insertBlockPaint, insertBorderPaint,
                activeBorderPaint, activeAccentPaint, minimapBgPaint, minimapThumbPaint,
                searchHighlightPaint, textPaint, lineNumPaint, dividerPaint);
        colorChangeMarker = markers[0];
        colorDeleteMarker = markers[1];
        colorInsertMarker = markers[2];
    }

    public void setWordWrap(boolean wordWrap) {
        if (this.wordWrap == wordWrap) return;
        DualDiffCanvasSelectionOverlay.clearSelectionFor(this);
        this.wordWrap = wordWrap;
        this.leftScrollX = 0f;
        this.rightScrollX = 0f;
        scroller.forceFinished(true);
        rebuildLayoutTables();
        invalidate();
    }

    public boolean isWordWrap() {
        return wordWrap;
    }

    public void setData(List<PaneLine> left, List<PaneLine> right, List<TextDiffEngine.DiffHunk> diffHunks) {
        DualDiffCanvasSelectionOverlay.clearSelectionFor(this);
        this.leftLines = left != null ? left : Collections.emptyList();
        this.rightLines = right != null ? right : Collections.emptyList();
        this.hunks = diffHunks != null ? diffHunks : Collections.emptyList();
        this.highlightedHunkIndex = -1;
        this.scrollY = 0f;
        this.leftScrollX = 0f;
        this.rightScrollX = 0f;
        this.maxLeftLineChars = maxLineLength(this.leftLines);
        this.maxRightLineChars = maxLineLength(this.rightLines);
        inlineDiffCache.evictAll();
        scroller.forceFinished(true);
        rebuildLayoutTables();
        invalidate();
    }

    private static int maxLineLength(List<PaneLine> lines) {
        int max = 0;
        for (int i = 0; i < lines.size(); i++) {
            int len = Math.min(lines.get(i).text.length(), MAX_RENDERED_CHARS_PER_LINE);
            if (len > max) max = len;
        }
        return max;
    }

    public void setSearchQuery(String query, boolean matchCase) {
        this.searchQuery = query != null ? query : "";
        this.searchMatchCase = matchCase;
        invalidate();
    }

    public void scrollToHunk(int hunkIndex) {
        if (hunkIndex < 0 || hunkIndex >= hunks.size()) return;
        this.highlightedHunkIndex = hunkIndex;
        float targetY = hunkScrollStartRow[hunkIndex] * rowHeight - Math.max(0f, getHeight() * 0.22f);
        setScrollYClamped(targetY);
    }

    public void scrollToLineNumber(int targetLineNumber) {
        if (leftLines.isEmpty() && rightLines.isEmpty()) return;
        int leftIdx = findLineIndexByNumber(leftLines, targetLineNumber);
        int leftRow = leftIdx < leftLineStartRow.length ? leftLineStartRow[leftIdx] : 0;
        int hunkIdx = DiffCanvasMath.findHunkForLeftRow(hunkLeftStartRow, hunkLeftEndRow, hunks.size(), leftRow);
        if (hunkIdx >= 0 && hunkIdx < hunks.size()) {
            int lStart = hunkLeftStartRow[hunkIdx];
            int lLen = Math.max(1, hunkLeftEndRow[hunkIdx] - lStart);
            int tLen = (hunkIdx + 1 < hunkScrollStartRow.length ? hunkScrollStartRow[hunkIdx + 1] : totalTrackRows)
                    - hunkScrollStartRow[hunkIdx];
            float frac = (float) (leftRow - lStart) / (float) lLen;
            float targetTrack = hunkScrollStartRow[hunkIdx] + frac * tLen;
            setScrollYClamped(targetTrack * rowHeight);
        }
    }

    private static int findLineIndexByNumber(List<PaneLine> lines, int targetNumber) {
        int lo = 0, hi = lines.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int num = lines.get(mid).lineNumber;
            if (num < targetNumber) lo = mid + 1;
            else if (num > targetNumber) hi = mid - 1;
            else return mid;
        }
        return Math.min(lo, Math.max(0, lines.size() - 1));
    }

    private void setScrollYClamped(float y) {
        scroller.forceFinished(true);
        scrollY = Math.max(0f, Math.min(maxScrollY, y));
        invalidate();
    }

    void scrollByY(float dy) {
        scrollY = Math.max(0f, Math.min(maxScrollY, scrollY + dy));
        postInvalidateOnAnimation();
    }

    private void scrollPaneX(boolean isLeft, float dx) {
        leftScrollX = Math.max(0f, Math.min(maxLeftScrollX, leftScrollX + dx));
        rightScrollX = Math.max(0f, Math.min(maxRightScrollX, rightScrollX + dx));
        postInvalidateOnAnimation();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && w != oldw) {
            rebuildLayoutTables();
        } else {
            updateMaxScroll();
        }
    }

    private void rebuildLayoutTables() {
        int w = getWidth();
        if (w <= 0) return;

        int maxNum = Math.max(
                leftLines.isEmpty() ? 1 : leftLines.get(leftLines.size() - 1).lineNumber,
                rightLines.isEmpty() ? 1 : rightLines.get(rightLines.size() - 1).lineNumber);
        int digits = Math.max(2, String.valueOf(maxNum).length());
        float digitW = lineNumPaint.measureText("8");
        numColWidth = Math.min(w * 0.15f, digitW * digits + panePaddingH);
        // Keep 3 mm clear space between the left and right line-number columns.
        float centerBridgeMin = Math.max(0f, TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_MM, 3f, getResources().getDisplayMetrics()) - panePaddingH);
        gutterWidth = Math.min(w * 0.36f, numColWidth * 2f + centerBridgeMin);
        float contentWidth = Math.max(1f, w - minimapWidth);
        float paneWidth = Math.max(1f, (contentWidth - gutterWidth) * 0.5f);
        float charWidth = Math.max(1f, textPaint.measureText("M"));
        charsPerLine = Math.max(10, (int) Math.floor((paneWidth - panePaddingH * 2f) / charWidth));

        leftLineStartRow = buildWrapOffsets(leftLines, charsPerLine, wordWrap);
        rightLineStartRow = buildWrapOffsets(rightLines, charsPerLine, wordWrap);

        int hCount = hunks.size();
        hunkScrollStartRow = new int[hCount + 1];
        hunkLeftStartRow = new int[hCount];
        hunkLeftEndRow = new int[hCount];
        hunkRightStartRow = new int[hCount];
        hunkRightEndRow = new int[hCount];

        int trackAcc = 0;
        for (int i = 0; i < hCount; i++) {
            TextDiffEngine.DiffHunk hunk = hunks.get(i);
            int lStart = leftLineStartRow[Math.min(hunk.leftStart, leftLines.size())];
            int lEnd = leftLineStartRow[Math.min(hunk.leftEnd, leftLines.size())];
            int rStart = rightLineStartRow[Math.min(hunk.rightStart, rightLines.size())];
            int rEnd = rightLineStartRow[Math.min(hunk.rightEnd, rightLines.size())];
            hunkLeftStartRow[i] = lStart;
            hunkLeftEndRow[i] = lEnd;
            hunkRightStartRow[i] = rStart;
            hunkRightEndRow[i] = rEnd;
            hunkScrollStartRow[i] = trackAcc;
            int trackSpan = Math.max(1, Math.max(lEnd - lStart, rEnd - rStart));
            trackAcc += trackSpan;
        }
        hunkScrollStartRow[hCount] = trackAcc;
        totalTrackRows = trackAcc;

        pairedRightForLeft = new int[leftLines.size()];
        pairedLeftForRight = new int[rightLines.size()];
        Arrays.fill(pairedRightForLeft, -1);
        Arrays.fill(pairedLeftForRight, -1);
        for (int i = 0; i < hCount; i++) {
            TextDiffEngine.DiffHunk hunk = hunks.get(i);
            if (hunk.tag != DiffRow.Tag.CHANGE) continue;
            int common = Math.min(hunk.leftEnd - hunk.leftStart, hunk.rightEnd - hunk.rightStart);
            for (int k = 0; k < common; k++) {
                int lIdx = hunk.leftStart + k;
                int rIdx = hunk.rightStart + k;
                if (lIdx < pairedRightForLeft.length && rIdx < pairedLeftForRight.length) {
                    pairedRightForLeft[lIdx] = rIdx;
                    pairedLeftForRight[rIdx] = lIdx;
                }
            }
        }

        Arrays.fill(minimapBuckets, 0);
        if (totalTrackRows > 0) {
            for (int i = 0; i < hCount; i++) {
                DiffRow.Tag tag = hunks.get(i).tag;
                if (tag == DiffRow.Tag.EQUAL) continue;
                int markerColor = colorForMarker(tag);
                int bStart = Math.max(0, Math.min(MINIMAP_BUCKETS - 1,
                        (int) ((long) hunkScrollStartRow[i] * MINIMAP_BUCKETS / totalTrackRows)));
                int bEnd = Math.max(bStart, Math.min(MINIMAP_BUCKETS - 1,
                        (int) ((long) hunkScrollStartRow[i + 1] * MINIMAP_BUCKETS / totalTrackRows)));
                for (int b = bStart; b <= bEnd; b++) {
                    if (minimapBuckets[b] == 0 || tag != DiffRow.Tag.CHANGE) {
                        minimapBuckets[b] = markerColor;
                    }
                }
            }
        }
        updateMaxScroll();
    }

    private void updateMaxScroll() {
        float totalH = totalTrackRows * rowHeight;
        maxScrollY = Math.max(0f, totalH - getHeight() + rowHeight * 2f);
        if (scrollY > maxScrollY) scrollY = maxScrollY;
        if (wordWrap || getWidth() <= 0) {
            maxLeftScrollX = 0f;
            maxRightScrollX = 0f;
            leftScrollX = 0f;
            rightScrollX = 0f;
        } else {
            float contentWidth = Math.max(1f, getWidth() - minimapWidth);
            float paneWidth = Math.max(1f, (contentWidth - gutterWidth) * 0.5f);
            float charWidth = Math.max(1f, textPaint.measureText("M"));
            maxLeftScrollX = Math.max(0f, maxLeftLineChars * charWidth + panePaddingH * 2f - paneWidth);
            maxRightScrollX = Math.max(0f, maxRightLineChars * charWidth + panePaddingH * 2f - paneWidth);
            if (leftScrollX > maxLeftScrollX) leftScrollX = maxLeftScrollX;
            if (rightScrollX > maxRightScrollX) rightScrollX = maxRightScrollX;
        }
    }

    private static int[] buildWrapOffsets(List<PaneLine> lines, int wrapCols, boolean wrap) {
        int n = lines.size();
        int[] offsets = new int[n + 1];
        if (!wrap) {
            for (int i = 0; i <= n; i++) {
                offsets[i] = i;
            }
            return offsets;
        }
        int acc = 0;
        for (int i = 0; i < n; i++) {
            offsets[i] = acc;
            int len = Math.min(lines.get(i).text.length(), MAX_RENDERED_CHARS_PER_LINE);
            int rows = len == 0 ? 1 : (len + wrapCols - 1) / wrapCols;
            acc += rows;
        }
        offsets[n] = acc;
        return offsets;
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollY = Math.max(0f, Math.min(maxScrollY, scroller.getCurrY()));
            if (!wordWrap) {
                leftScrollX = Math.max(0f, Math.min(maxLeftScrollX, scroller.getCurrX()));
                rightScrollX = Math.max(0f, Math.min(maxRightScrollX, scroller.getCurrX()));
            }
            postInvalidateOnAnimation();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked(); currentPointerCount = event.getPointerCount();
        if (DualDiffCanvasSelectionOverlay.forwardTouch(this, event)) return true;
        if (action == MotionEvent.ACTION_DOWN) {
            waitForFreshDown = false;
        }
        scaleDetector.onTouchEvent(event);
        if (pinchInProgress || scaleDetector.isInProgress()
                || action == MotionEvent.ACTION_POINTER_DOWN || event.getPointerCount() > 1) {
            draggingMinimap = false;
            scroller.forceFinished(true);
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        if (waitForFreshDown) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                waitForFreshDown = false;
            }
            return true;
        }

        float w = getWidth();
        float minimapStart = w - minimapWidth * 2.5f;
        if (action == MotionEvent.ACTION_DOWN && event.getX() >= minimapStart && maxScrollY > 0) {
            draggingMinimap = true;
            scroller.forceFinished(true);
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
            jumpScrollFromMinimap(event.getY());
            return true;
        }
        if (draggingMinimap) {
            if (action == MotionEvent.ACTION_MOVE) {
                jumpScrollFromMinimap(event.getY());
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                draggingMinimap = false;
                return true;
            }
        }

        boolean handled = gestureDetector.onTouchEvent(event);
        if (action == MotionEvent.ACTION_DOWN && getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        return handled || super.onTouchEvent(event);
    }

    private void jumpScrollFromMinimap(float touchY) {
        int h = Math.max(1, getHeight());
        float frac = Math.max(0f, Math.min(1f, touchY / h));
        scrollY = frac * maxScrollY;
        invalidate();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        canvas.drawRect(0, 0, w, h, bgPaint);
        if (hunks.isEmpty()) return;

        float contentRight = w - minimapWidth;
        float paneWidth = (contentRight - gutterWidth) * 0.5f;
        float leftPaneEnd = paneWidth;
        float rightPaneStart = paneWidth + gutterWidth;

        float trackRow = scrollY / rowHeight;
        int anchorHunk = findHunkForTrackRow(trackRow);
        float leftScrollY = mapLeftScrollY(anchorHunk, trackRow);
        float rightScrollY = mapRightScrollY(anchorHunk, trackRow);

        // 1. Center gutter background
        canvas.drawRect(leftPaneEnd, 0, rightPaneStart, h, gutterBgPaint);

        // 2. Visible hunk backgrounds & Bezier connectors
        DualDiffCanvasViewCapHelper.drawHunkRibbons(canvas, hunks, hunkScrollStartRow,
                hunkLeftStartRow, hunkLeftEndRow, hunkRightStartRow, hunkRightEndRow,
                rowHeight, leftScrollY, rightScrollY, trackRow, h, leftPaneEnd, rightPaneStart,
                contentRight, numColWidth, activeAccentBarWidth, highlightedHunkIndex, bezierPath,
                equalBlockPaint, equalBorderPaint, changeBlockPaint, changeBorderPaint,
                deleteBlockPaint, deleteBorderPaint, insertBlockPaint, insertBorderPaint,
                activeBorderPaint, activeAccentPaint);

        // 3. Left pane text & line numbers
        canvas.save();
        canvas.clipRect(0, 0, leftPaneEnd, h);
        DualDiffCanvasViewCapHelper.drawPaneLines(canvas, leftLines, leftLineStartRow,
                leftScrollY, leftScrollX, panePaddingH, paneWidth, h, true, rowHeight,
                textBaselineOffset, charsPerLine, wordWrap, panePaddingH,
                MAX_RENDERED_CHARS_PER_LINE, searchQuery, searchMatchCase, textPaint,
                inlineDiffPaint, searchHighlightPaint, inlineRangesProvider);
        canvas.restore();
        DualDiffCanvasViewCapHelper.drawPaneNumbers(canvas, leftLines, leftLineStartRow,
                leftScrollY, leftPaneEnd + numColWidth - panePaddingH * 0.5f, h, true,
                rowHeight, numBaselineOffset, lineNumPaint);

        // 4. Right pane text & line numbers
        canvas.save();
        canvas.clipRect(rightPaneStart, 0, contentRight, h);
        DualDiffCanvasViewCapHelper.drawPaneLines(canvas, rightLines, rightLineStartRow,
                rightScrollY, rightScrollX, rightPaneStart + panePaddingH, paneWidth, h, false,
                rowHeight, textBaselineOffset, charsPerLine, wordWrap, panePaddingH,
                MAX_RENDERED_CHARS_PER_LINE, searchQuery, searchMatchCase, textPaint,
                inlineDiffPaint, searchHighlightPaint, inlineRangesProvider);
        canvas.restore();
        DualDiffCanvasViewCapHelper.drawPaneNumbers(canvas, rightLines, rightLineStartRow,
                rightScrollY, rightPaneStart - numColWidth + panePaddingH * 0.5f, h, false,
                rowHeight, numBaselineOffset, lineNumPaint);

        canvas.drawLine(leftPaneEnd, 0, leftPaneEnd, h, dividerPaint);
        canvas.drawLine(rightPaneStart, 0, rightPaneStart, h, dividerPaint);

        // 5. Diff Overview Minimap on the right edge
        DualDiffCanvasViewCapHelper.drawMinimap(canvas, contentRight, w, h, minimapBuckets,
                minimapBgPaint, minimapMarkerPaint, minimapThumbPaint, totalTrackRows, rowHeight, scrollY);
    }

    private int colorForMarker(DiffRow.Tag tag) {
        return switch (tag) {
            case DELETE -> colorDeleteMarker;
            case INSERT -> colorInsertMarker;
            default -> colorChangeMarker;
        };
    }

    @Nullable
    private int[] getInlineRangesForLine(int lineIdx, boolean isLeft) {
        int leftIdx;
        int rightIdx;
        if (isLeft) {
            if (lineIdx < 0 || lineIdx >= pairedRightForLeft.length) return null;
            rightIdx = pairedRightForLeft[lineIdx];
            if (rightIdx < 0) return null;
            leftIdx = lineIdx;
        } else {
            if (lineIdx < 0 || lineIdx >= pairedLeftForRight.length) return null;
            leftIdx = pairedLeftForRight[lineIdx];
            if (leftIdx < 0) return null;
            rightIdx = lineIdx;
        }
        long key = (((long) leftIdx) << 32) | (rightIdx & 0xFFFFFFFFL);
        DiffCanvasMath.InlineRanges spans = inlineDiffCache.get(key);
        if (spans == null) {
            spans = DiffCanvasMath.computeInlineRanges(leftLines.get(leftIdx).text,
                    rightLines.get(rightIdx).text, MAX_RENDERED_CHARS_PER_LINE, MAX_INLINE_DP_LEN);
            inlineDiffCache.put(key, spans);
        }
        return isLeft ? spans.leftRanges : spans.rightRanges;
    }

    private int findHunkForTrackRow(float trackRow) {
        return DiffCanvasMath.findHunkForTrackRow(hunkScrollStartRow, hunks.size(), trackRow);
    }

    private float mapLeftScrollY(int hunkIdx, float trackRow) {
        return DiffCanvasMath.mapPaneScrollY(hunkIdx, trackRow, hunks.size(), hunkScrollStartRow,
                hunkLeftStartRow, hunkLeftEndRow, rowHeight);
    }

    private float mapRightScrollY(int hunkIdx, float trackRow) {
        return DiffCanvasMath.mapPaneScrollY(hunkIdx, trackRow, hunks.size(), hunkScrollStartRow,
                hunkRightStartRow, hunkRightEndRow, rowHeight);
    }
}
