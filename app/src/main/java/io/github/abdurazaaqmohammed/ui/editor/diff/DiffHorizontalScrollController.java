package io.github.abdurazaaqmohammed.ui.editor.diff;

import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.OverScroller;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Shared synchronized horizontal scroll, fling, layout-clamp, and optional
 * pinch-to-zoom controller for RecyclerView-based diff screens
 * ({@code CompareDexActivity}, {@code CompareTextActivity} unified mode).
 *
 * <p>Keeps line-number gutters and markers pinned while shifting only the text
 * columns via {@code scrollTo(scrollX, 0)}. Multi-touch pinch gestures cancel
 * single-finger horizontal drags and temporarily suppress vertical scrolling so
 * zooming never fights panning.</p>
 */
public final class DiffHorizontalScrollController {

    public static final float MIN_ZOOM = 0.6f;
    public static final float MAX_ZOOM = 3.0f;
    public static final float BASE_TEXT_SP = 11f;
    public static final float BASE_NUM_SP = 10f;
    private static final float UNIFIED_NUM_PAD_DP = 6f;
    private static final float UNIFIED_MARKER_PAD_DP = 4f;
    private static final float SIDE_NUM_PAD_DP = 7f;
    private static final String DIGITS = "0123456789";
    private static final float ZOOM_EPSILON = 0.01f;
    private static final Paint NUM_MEASURE_PAINT = new Paint();
    private static final Paint MARKER_MEASURE_PAINT = new Paint();

    static {
        NUM_MEASURE_PAINT.setTypeface(Typeface.DEFAULT);
        MARKER_MEASURE_PAINT.setTypeface(Typeface.DEFAULT_BOLD);
    }

    public static float clampZoom(float scale) {
        if (Float.isNaN(scale) || Float.isInfinite(scale)) return 1f;
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, scale));
    }

    /** Optional hooks for host activities (row scrolling, selection overlay, zoom sync). */
    public interface Host {
        void applyScrollToHolder(@NonNull RecyclerView.ViewHolder holder, int scrollX);

        default boolean isDraggingSelection() {
            return false;
        }

        default void cancelSelectionGesture() {
        }

        default void hideSelectionActionMode() {
        }

        default void revealSelectionActionMode() {
        }

        default void onAfterScrollApplied() {
        }

        default void onZoomChanged(float zoomScale, boolean finished) {
        }
    }

    private final RecyclerView recyclerView;
    private final Host host;
    private final OverScroller scroller;
    private final Paint measurePaint = new Paint();
    private final ScaleGestureDetector scaleDetector;
    private final int touchSlop;
    private final int minFlingVelocity;
    private final int maxFlingVelocity;
    private final DisplayMetrics metrics;

    private boolean wordWrap = true;
    private boolean unified;
    private boolean zoomEnabled;
    private float zoomScale = 1f;
    private int horizontalScrollX;
    private int maxLineLength;
    private int maxLineNumber = 1;
    private boolean pinchInProgress;
    private boolean waitForFreshDown;
    private int currentPointerCount;
    private boolean destroyed;

    private final Runnable flingRunnable = new Runnable() {
        @Override
        public void run() {
            if (destroyed || wordWrap) return;
            if (scroller.computeScrollOffset()) {
                applyScroll(scroller.getCurrX());
                recyclerView.postOnAnimation(this);
            } else if (!host.isDraggingSelection()) {
                host.revealSelectionActionMode();
            }
        }
    };

    public DiffHorizontalScrollController(@NonNull Context context,
                                          @NonNull RecyclerView recyclerView,
                                          boolean zoomEnabled,
                                          @NonNull Host host) {
        this.recyclerView = recyclerView;
        this.zoomEnabled = zoomEnabled;
        this.host = host;
        this.metrics = context.getResources().getDisplayMetrics();
        this.scroller = new OverScroller(context);
        ViewConfiguration vc = ViewConfiguration.get(context);
        this.touchSlop = vc.getScaledTouchSlop();
        this.minFlingVelocity = vc.getScaledMinimumFlingVelocity();
        this.maxFlingVelocity = vc.getScaledMaximumFlingVelocity();

        measurePaint.setTypeface(Typeface.MONOSPACE);
        updateMeasureTextSize();

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(@NonNull ScaleGestureDetector detector) {
                if (!DiffHorizontalScrollController.this.zoomEnabled || currentPointerCount < 2) {
                    return false;
                }
                pinchInProgress = true;
                abortFling();
                host.cancelSelectionGesture();
                if (recyclerView.getParent() != null) {
                    recyclerView.getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            }

            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                if (!DiffHorizontalScrollController.this.zoomEnabled || currentPointerCount < 2) {
                    return false;
                }
                float factor = detector.getScaleFactor();
                if (Float.isNaN(factor) || Float.isInfinite(factor) || factor <= 0f) return false;
                float raw = zoomScale * factor;
                float next = clampZoom(raw);
                if (Math.abs(next - zoomScale) >= ZOOM_EPSILON) {
                    zoomScale = next;
                    updateMeasureTextSize();
                    clampScrollInternal();
                    host.onZoomChanged(zoomScale, false);
                    return true;
                }
                // Consume only when clamped at min/max so slow pinches still accumulate.
                return next == zoomScale && raw != next;
            }

            @Override
            public void onScaleEnd(@NonNull ScaleGestureDetector detector) {
                pinchInProgress = false;
                waitForFreshDown = true;
                if (DiffHorizontalScrollController.this.zoomEnabled) {
                    clampScrollInternal();
                    host.onZoomChanged(zoomScale, true);
                }
            }
        });
        scaleDetector.setQuickScaleEnabled(false);

        attach();
    }

    private void updateMeasureTextSize() {
        measurePaint.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, BASE_TEXT_SP * zoomScale, metrics));
    }

    public void setZoomEnabled(boolean enabled) {
        this.zoomEnabled = enabled;
    }

    public boolean isWordWrap() {
        return wordWrap;
    }

    public void setWordWrap(boolean wrap) {
        this.wordWrap = wrap;
        if (wordWrap) {
            abortFling();
            applyScroll(0);
        } else {
            int clamped = Math.min(horizontalScrollX, computeMaxScrollX());
            applyScroll(clamped);
        }
    }

    public void setUnified(boolean unified) {
        if (this.unified == unified) return;
        this.unified = unified;
        abortFling();
        clampScrollInternal();
    }

    public void setMaxLineLength(int maxLineLength) {
        this.maxLineLength = Math.max(0, maxLineLength);
        clampScrollInternal();
    }

    public void setMaxLineNumber(int maxLineNumber) {
        this.maxLineNumber = Math.max(1, maxLineNumber);
        clampScrollInternal();
    }

    public float getZoomScale() {
        return zoomScale;
    }

    public void setZoomScale(float scale) {
        float clamped = clampZoom(scale);
        if (Math.abs(clamped - zoomScale) < 0.001f) return;
        zoomScale = clamped;
        updateMeasureTextSize();
        clampScrollInternal();
    }

    public int getScrollX() {
        return wordWrap ? 0 : horizontalScrollX;
    }

    public void resetScroll() {
        abortFling();
        applyScroll(0);
    }

    public void clampScroll() {
        clampScrollInternal();
    }

    private void clampScrollInternal() {
        if (wordWrap) {
            if (horizontalScrollX != 0) applyScroll(0);
            return;
        }
        int maxScroll = computeMaxScrollX();
        if (horizontalScrollX > maxScroll) {
            applyScroll(maxScroll);
        }
    }

    public void abortFling() {
        recyclerView.removeCallbacks(flingRunnable);
        scroller.abortAnimation();
    }

    public void destroy() {
        destroyed = true;
        abortFling();
    }

    public void applyScroll(int scrollX) {
        int clamped = wordWrap ? 0 : Math.max(0, scrollX);
        horizontalScrollX = clamped;
        int childCount = recyclerView.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View child = recyclerView.getChildAt(i);
            RecyclerView.ViewHolder holder = recyclerView.getChildViewHolder(child);
            if (holder != null) {
                host.applyScrollToHolder(holder, clamped);
            }
        }
        host.onAfterScrollApplied();
    }

    public int computeMaxScrollX() {
        if (wordWrap || maxLineLength <= 0) return 0;
        int viewWidth = recyclerView.getWidth();
        if (viewWidth <= 0) return 0;
        float density = metrics.density;
        float charW = measurePaint.measureText("M");
        float maxTextPx = maxLineLength * charW;
        int contentWidth;
        if (unified) {
            int maxGutter = Math.max(1, Math.round(viewWidth * 0.30f));
            int numW = measureNumWidth(metrics, zoomScale, maxLineNumber, UNIFIED_NUM_PAD_DP, maxGutter);
            int markerW = measureMarkerWidth(metrics, zoomScale, UNIFIED_MARKER_PAD_DP,
                    Math.max(1, Math.round(viewWidth * 0.12f)));
            contentWidth = Math.max(1, viewWidth - numW - markerW);
        } else {
            int maxNum = Math.max(1, Math.round(viewWidth * 0.18f));
            int numW = measureNumWidth(metrics, zoomScale, maxLineNumber, SIDE_NUM_PAD_DP, maxNum);
            contentWidth = Math.max(1, (viewWidth - numW * 2 - Math.round(2f * density)) / 2);
        }
        int margin = Math.round(48f * density);
        return Math.max(0, Math.round(maxTextPx - contentWidth + margin));
    }

    private static int measureNumWidth(@NonNull DisplayMetrics metrics, float zoomScale,
                                       int maxLineNumber, float padDp, int maxPx) {
        int digits = Math.max(2, String.valueOf(Math.max(1, maxLineNumber)).length());
        NUM_MEASURE_PAINT.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, BASE_NUM_SP * Math.min(1f, zoomScale), metrics));
        float digitW = NUM_MEASURE_PAINT.measureText("8");
        for (int i = 0; i < DIGITS.length(); i++) {
            float w = NUM_MEASURE_PAINT.measureText(DIGITS, i, i + 1);
            if (w > digitW) digitW = w;
        }
        int desired = (int) Math.ceil(digitW * digits) + Math.round(padDp * metrics.density);
        return Math.max(1, Math.min(maxPx, desired));
    }

    private static int measureMarkerWidth(@NonNull DisplayMetrics metrics, float zoomScale,
                                          float padDp, int maxPx) {
        MARKER_MEASURE_PAINT.setTextSize(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, BASE_TEXT_SP * Math.min(1f, zoomScale), metrics));
        float glyphW = Math.max(
                MARKER_MEASURE_PAINT.measureText("+"),
                MARKER_MEASURE_PAINT.measureText("-"));
        int desired = (int) Math.ceil(glyphW) + Math.round(padDp * metrics.density);
        return Math.max(1, Math.min(maxPx, desired));
    }

    /** Scales a unified diff row's text, marker, and tight line-number/marker gutters. */
    public static void applyUnifiedZoom(@NonNull TextView numOld, @NonNull TextView markerOld,
                                        @NonNull TextView textOld, @NonNull TextView numNew,
                                        @NonNull TextView markerNew, @NonNull TextView textNew,
                                        float zoomScale, int containerWidthPx, int maxLineNumber) {
        DisplayMetrics dm = textOld.getResources().getDisplayMetrics();
        int maxNum = containerWidthPx > 0 ? Math.max(1, Math.round(containerWidthPx * 0.30f)) : Integer.MAX_VALUE;
        int maxMarker = containerWidthPx > 0 ? Math.max(1, Math.round(containerWidthPx * 0.12f)) : Integer.MAX_VALUE;
        int numW = measureNumWidth(dm, zoomScale, maxLineNumber, UNIFIED_NUM_PAD_DP, maxNum);
        int markerW = measureMarkerWidth(dm, zoomScale, UNIFIED_MARKER_PAD_DP, maxMarker);
        setViewWidthIfChanged(numOld, numW);
        setViewWidthIfChanged(numNew, numW);
        setViewWidthIfChanged(markerOld, markerW);
        setViewWidthIfChanged(markerNew, markerW);
        float numScale = Math.min(1f, zoomScale);
        setTextSizeIfChanged(numOld, BASE_NUM_SP * numScale);
        setTextSizeIfChanged(numNew, BASE_NUM_SP * numScale);
        setTextSizeIfChanged(markerOld, BASE_TEXT_SP * numScale);
        setTextSizeIfChanged(markerNew, BASE_TEXT_SP * numScale);
        setTextSizeIfChanged(textOld, BASE_TEXT_SP * zoomScale);
        setTextSizeIfChanged(textNew, BASE_TEXT_SP * zoomScale);
    }

    /** Scales a side-by-side RecyclerView diff row's text and tight line-number gutters. */
    public static void applySideZoom(@NonNull TextView numOld, @NonNull TextView oldText,
                                     @NonNull TextView numNew, @NonNull TextView newText,
                                     float zoomScale, int containerWidthPx, int maxLineNumber) {
        DisplayMetrics dm = oldText.getResources().getDisplayMetrics();
        int maxNum = containerWidthPx > 0 ? Math.max(1, Math.round(containerWidthPx * 0.18f)) : Integer.MAX_VALUE;
        int numW = measureNumWidth(dm, zoomScale, maxLineNumber, SIDE_NUM_PAD_DP, maxNum);
        setViewWidthIfChanged(numOld, numW);
        setViewWidthIfChanged(numNew, numW);
        float numScale = Math.min(1f, zoomScale);
        setTextSizeIfChanged(numOld, BASE_NUM_SP * numScale);
        setTextSizeIfChanged(numNew, BASE_NUM_SP * numScale);
        setTextSizeIfChanged(oldText, BASE_TEXT_SP * zoomScale);
        setTextSizeIfChanged(newText, BASE_TEXT_SP * zoomScale);
    }

    private static void setViewWidthIfChanged(View view, int widthPx) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp != null && lp.width != widthPx) {
            lp.width = widthPx;
            view.setLayoutParams(lp);
        }
    }

    private static void setTextSizeIfChanged(TextView tv, float sizeSp) {
        float targetPx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_SP, sizeSp, tv.getResources().getDisplayMetrics());
        if (Math.abs(tv.getTextSize() - targetPx) > 0.25f) {
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        }
    }

    private void attach() {
        recyclerView.addOnItemTouchListener(new RecyclerView.OnItemTouchListener() {
            private float downX;
            private float downY;
            private float lastX;
            private boolean isDraggingHorizontal;
            private VelocityTracker velocityTracker;

            private void recycleTracker() {
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
            }

            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
                int action = e.getActionMasked();
                currentPointerCount = e.getPointerCount();
                if (action == MotionEvent.ACTION_DOWN) {
                    waitForFreshDown = false;
                }
                if (zoomEnabled) {
                    scaleDetector.onTouchEvent(e);
                    if (pinchInProgress || scaleDetector.isInProgress()
                            || action == MotionEvent.ACTION_POINTER_DOWN || e.getPointerCount() > 1) {
                        isDraggingHorizontal = false;
                        recycleTracker();
                        abortFling();
                        host.cancelSelectionGesture();
                        if (rv.getParent() != null) {
                            rv.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        return true;
                    }
                    if (waitForFreshDown) {
                        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                            waitForFreshDown = false;
                        }
                        return true;
                    }
                } else if (e.getPointerCount() > 1 || action == MotionEvent.ACTION_POINTER_DOWN) {
                    isDraggingHorizontal = false;
                    recycleTracker();
                    return false;
                }

                if (wordWrap || host.isDraggingSelection()) {
                    return false;
                }

                if (velocityTracker == null) {
                    velocityTracker = VelocityTracker.obtain();
                }
                velocityTracker.addMovement(e);

                switch (action) {
                    case MotionEvent.ACTION_DOWN -> {
                        downX = e.getX();
                        downY = e.getY();
                        lastX = downX;
                        isDraggingHorizontal = false;
                        if (!scroller.isFinished()) {
                            abortFling();
                            isDraggingHorizontal = true;
                            host.cancelSelectionGesture();
                            host.hideSelectionActionMode();
                            if (rv.getParent() != null) {
                                rv.getParent().requestDisallowInterceptTouchEvent(true);
                            }
                            return true;
                        }
                    }
                    case MotionEvent.ACTION_MOVE -> {
                        float dx = e.getX() - downX;
                        float dy = e.getY() - downY;
                        if (!isDraggingHorizontal) {
                            if (Math.hypot(dx, dy) > touchSlop * 0.5f) {
                                host.cancelSelectionGesture();
                            }
                            if (computeMaxScrollX() > 0
                                    && Math.abs(dx) > touchSlop * 0.75f
                                    && Math.abs(dx) > Math.abs(dy)) {
                                isDraggingHorizontal = true;
                                lastX = e.getX();
                                host.cancelSelectionGesture();
                                host.hideSelectionActionMode();
                                if (rv.getParent() != null) {
                                    rv.getParent().requestDisallowInterceptTouchEvent(true);
                                }
                                return true;
                            }
                        }
                    }
                    case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        isDraggingHorizontal = false;
                        recycleTracker();
                    }
                }
                return isDraggingHorizontal;
            }

            @Override
            public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
                int action = e.getActionMasked();
                currentPointerCount = e.getPointerCount();
                if (zoomEnabled) {
                    scaleDetector.onTouchEvent(e);
                    if (pinchInProgress || scaleDetector.isInProgress()
                            || action == MotionEvent.ACTION_POINTER_DOWN || e.getPointerCount() > 1) {
                        isDraggingHorizontal = false;
                        recycleTracker();
                        return;
                    }
                    if (waitForFreshDown) {
                        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                            waitForFreshDown = false;
                        }
                        return;
                    }
                }
                if (wordWrap) return;

                if (velocityTracker == null) {
                    velocityTracker = VelocityTracker.obtain();
                }
                velocityTracker.addMovement(e);

                switch (action) {
                    case MotionEvent.ACTION_MOVE -> {
                        float curX = e.getX();
                        float deltaX = lastX - curX;
                        lastX = curX;
                        if (isDraggingHorizontal) {
                            int maxScroll = computeMaxScrollX();
                            int targetScroll = Math.max(0, Math.min(maxScroll, horizontalScrollX + Math.round(deltaX)));
                            if (targetScroll != horizontalScrollX) {
                                applyScroll(targetScroll);
                            }
                        }
                    }
                    case MotionEvent.ACTION_UP -> {
                        boolean flinging = false;
                        if (isDraggingHorizontal) {
                            velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity);
                            float vx = velocityTracker.getXVelocity();
                            if (Math.abs(vx) > minFlingVelocity) {
                                int maxScroll = computeMaxScrollX();
                                scroller.fling(horizontalScrollX, 0, (int) -vx, 0, 0, maxScroll, 0, 0);
                                rv.postOnAnimation(flingRunnable);
                                flinging = true;
                            }
                        }
                        if (!flinging && !host.isDraggingSelection()) {
                            host.revealSelectionActionMode();
                        }
                        isDraggingHorizontal = false;
                        recycleTracker();
                    }
                    case MotionEvent.ACTION_CANCEL -> {
                        if (!host.isDraggingSelection()) {
                            host.revealSelectionActionMode();
                        }
                        isDraggingHorizontal = false;
                        recycleTracker();
                    }
                }
            }

            @Override
            public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            }
        });

        recyclerView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (!wordWrap && (right - left != oldRight - oldLeft)) {
                clampScrollInternal();
            }
        });
    }
}
