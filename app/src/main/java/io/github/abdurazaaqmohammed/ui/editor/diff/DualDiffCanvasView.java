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
    private final InlineRangesProvider inlineRangesProvider =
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
    private DiffSyntaxPainter leftSyntax, rightSyntax;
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
            @Override public boolean onSingleTapUp(@NonNull MotionEvent e) { DualDiffCanvasSelectionOverlay.onCanvasSingleTap(DualDiffCanvasView.this, e); return false; }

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
        invalidate(); DualDiffCanvasSelectionOverlay.invalidateFor(this);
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

        int[] markers = applyThemePaints(isDarkTheme,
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
        leftSyntax = DiffSyntaxPainter.create(getContext(), this.leftLines);
        rightSyntax = DiffSyntaxPainter.create(getContext(), this.rightLines);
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
        invalidate(); DualDiffCanvasSelectionOverlay.invalidateFor(this);
    }

    void scrollByY(float dy) {
        scrollY = Math.max(0f, Math.min(maxScrollY, scrollY + dy));
        postInvalidateOnAnimation(); DualDiffCanvasSelectionOverlay.invalidateFor(this);
    }

    void scrollPaneX(boolean isLeft, float dx) {
        leftScrollX = Math.max(0f, Math.min(maxLeftScrollX, leftScrollX + dx));
        rightScrollX = Math.max(0f, Math.min(maxRightScrollX, rightScrollX + dx));
        postInvalidateOnAnimation(); DualDiffCanvasSelectionOverlay.invalidateFor(this);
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
            postInvalidateOnAnimation(); DualDiffCanvasSelectionOverlay.invalidateFor(this);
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
        invalidate(); DualDiffCanvasSelectionOverlay.invalidateFor(this);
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
        drawHunkRibbons(canvas, hunks, hunkScrollStartRow,
                hunkLeftStartRow, hunkLeftEndRow, hunkRightStartRow, hunkRightEndRow,
                rowHeight, leftScrollY, rightScrollY, trackRow, h, leftPaneEnd, rightPaneStart,
                contentRight, numColWidth, activeAccentBarWidth, highlightedHunkIndex, bezierPath,
                equalBlockPaint, equalBorderPaint, changeBlockPaint, changeBorderPaint,
                deleteBlockPaint, deleteBorderPaint, insertBlockPaint, insertBorderPaint,
                activeBorderPaint, activeAccentPaint);

        // 3. Left pane text & line numbers
        canvas.save();
        canvas.clipRect(0, 0, leftPaneEnd, h);
        drawPaneLines(canvas, leftLines, leftLineStartRow,
                leftScrollY, leftScrollX, panePaddingH, paneWidth, h, true, rowHeight,
                textBaselineOffset, charsPerLine, wordWrap, panePaddingH,
                MAX_RENDERED_CHARS_PER_LINE, searchQuery, searchMatchCase, textPaint,
                inlineDiffPaint, searchHighlightPaint, inlineRangesProvider, leftSyntax);
        canvas.restore();
        drawPaneNumbers(canvas, leftLines, leftLineStartRow,
                leftScrollY, leftPaneEnd + numColWidth - panePaddingH * 0.5f, h, true,
                rowHeight, numBaselineOffset, lineNumPaint);

        // 4. Right pane text & line numbers
        canvas.save();
        canvas.clipRect(rightPaneStart, 0, contentRight, h);
        drawPaneLines(canvas, rightLines, rightLineStartRow,
                rightScrollY, rightScrollX, rightPaneStart + panePaddingH, paneWidth, h, false,
                rowHeight, textBaselineOffset, charsPerLine, wordWrap, panePaddingH,
                MAX_RENDERED_CHARS_PER_LINE, searchQuery, searchMatchCase, textPaint,
                inlineDiffPaint, searchHighlightPaint, inlineRangesProvider, rightSyntax);
        canvas.restore();
        drawPaneNumbers(canvas, rightLines, rightLineStartRow,
                rightScrollY, rightPaneStart - numColWidth + panePaddingH * 0.5f, h, false,
                rowHeight, numBaselineOffset, lineNumPaint);

        canvas.drawLine(leftPaneEnd, 0, leftPaneEnd, h, dividerPaint);
        canvas.drawLine(rightPaneStart, 0, rightPaneStart, h, dividerPaint);

        // 5. Diff Overview Minimap on the right edge
        drawMinimap(canvas, contentRight, w, h, minimapBuckets,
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
    public static void drawPaneLines(Canvas canvas, List<PaneLine> lines,
                                     int[] startRows, float paneScrollY, float paneScrollX,
                                     float textX, float paneWidth, int viewHeight, boolean isLeft,
                                     float rowHeight, float textBaselineOffset, int charsPerLine,
                                     boolean wordWrap, float panePaddingH, int maxRenderedChars,
                                     String searchQuery, boolean searchMatchCase,
                                     Paint textPaint, Paint inlineDiffPaint,
                                     Paint searchHighlightPaint,
                                     InlineRangesProvider inlineRangesProvider,
                                     DiffSyntaxPainter syntaxPainter) {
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

            PaneLine line = lines.get(lineIdx);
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
            if (syntaxPainter != null) syntaxPainter.drawText(canvas, line.text, sliceStart, sliceEnd, drawX, y + textBaselineOffset, textPaint, charW, lineIdx); else canvas.drawText(line.text, sliceStart, sliceEnd, drawX, y + textBaselineOffset, textPaint);
        }
    }

    /** Draws visible line numbers with the requested gutter alignment. */
    public static void drawPaneNumbers(Canvas canvas, List<PaneLine> lines,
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
