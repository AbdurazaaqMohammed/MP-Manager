package io.github.abdu.ui.editor.diff;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.text.Layout;
import android.util.AttributeSet;
import android.view.ActionMode;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.GestureDetectorCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.color.MaterialColors;
import io.github.abdurazaaqmohammed.MPManager.R;




/**
 * Overlay sitting directly above the DEX diff {@link RecyclerView} inside a
 * {@link android.widget.FrameLayout}. Owns column-locked long-press selection,
 * draggable start/end teardrop handles across any lines within the chosen
 * column, edge auto-scrolling, and the floating {@link ActionMode} bar
 * (including whole-column {@code Select all}, {@code Copy}, and {@code Share}).
 */
public final class DiffSelectionOverlayView extends View {

    /** Host contract implemented by the enclosing diff activity. */
    public interface Host extends DiffColumnSelection.LineSource {
        @Nullable
        TextView findRowTextView(@NonNull RecyclerView.ViewHolder holder, int side, int subLine);

        int detectSideAt(@NonNull RecyclerView.ViewHolder holder, float xInRecycler);

        int detectSubLineAt(@NonNull RecyclerView.ViewHolder holder, int side, float yInRecycler);

        void refreshVisibleSelection();

        void onCopySelected(@NonNull String text);

        void onShareSelected(@NonNull String text);
    }

    static final int MENU_SHARE_ID = 0x5A110001;
    static final int DRAG_NONE = 0;
    static final int DRAG_START = 1;
    static final int DRAG_END = 2;
    static final int DRAG_LONG_PRESS = 3;

    final DiffColumnSelection selection = new DiffColumnSelection();
    private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint caretPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path dropletPath = new Path();
    private final RectF dropletArcRect = new RectF();
    private final Rect scratchRect = new Rect();
    final Rect lastContentRect = new Rect();

    private float handleRadius;
    float handleTouchRadiusSq;
    private float edgeScrollZonePx;
    private float maxEdgeScrollStepPx;
    private float dropletOffsetRatio = 1.4142135f;

    RecyclerView recyclerView;
    Host host;
    private GestureDetectorCompat gestureDetector;
    ActionMode activeActionMode;

    boolean startHandleVisible;
    float startTipX;
    float startLineTop;
    float startLineBottom;
    float startTouchCenterX;
    float startTouchCenterY;

    boolean endHandleVisible;
    float endTipX;
    float endLineTop;
    float endLineBottom;
    float endTouchCenterX;
    float endTouchCenterY;

    int dragMode = DRAG_NONE;
    float dragOffsetY;
    float lastDragX;
    float lastDragY;
    private boolean autoScrollScheduled;
    private float touchSlop;
    private float gestureDownX;
    private float gestureDownY;
    boolean gestureCancelled;

    int cachedColLeft = -1;
    int cachedColRight = -1;

    private final Runnable autoScrollRunnable = new Runnable() {
        @Override
        public void run() {
            autoScrollScheduled = false;
            if (dragMode == DRAG_NONE || recyclerView == null || host == null) return;
            int dy = computeEdgeScrollDelta(lastDragY);
            if (dy == 0) return;
            recyclerView.scrollBy(0, dy);
            DiffSelectionOverlayDragGestureOps.updateDragPosition(DiffSelectionOverlayView.this, lastDragX, lastDragY - dragOffsetY);
            if (dragMode != DRAG_NONE) {
                autoScrollScheduled = true;
                postOnAnimation(this);
            }
        }
    };

    public DiffSelectionOverlayView(Context context) {
        super(context);
        init(context);
    }

    public DiffSelectionOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public DiffSelectionOverlayView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        setWillNotDraw(false);
        float density = context.getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        handleRadius = 10f * density;
        float touchRadius = 32f * density;
        handleTouchRadiusSq = touchRadius * touchRadius;
        edgeScrollZonePx = 48f * density;
        maxEdgeScrollStepPx = 14f * density;

        int accent = MaterialColors.getColor(context,
                androidx.appcompat.R.attr.colorPrimary, 0xFF6750A4);
        handlePaint.setStyle(Paint.Style.FILL);
        handlePaint.setColor(accent);
        caretPaint.setStyle(Paint.Style.STROKE);
        caretPaint.setStrokeWidth(Math.max(1.5f, 1.8f * density));
        caretPaint.setColor(accent);
    }

    /** Wires touch gestures and scroll tracking to {@code rv} and {@code selectionHost}. */
    public void attach(@NonNull RecyclerView rv, @NonNull Host selectionHost) {
        this.recyclerView = rv;
        this.host = selectionHost;

        gestureDetector = new GestureDetectorCompat(rv.getContext(),
                new GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public void onLongPress(@NonNull MotionEvent e) {
                        DiffSelectionOverlayDragGestureOps.beginLongPressSelection(DiffSelectionOverlayView.this, e);
                    }

                    @Override
                    public boolean onSingleTapUp(@NonNull MotionEvent e) {
                        if (selection.isActive() && dragMode == DRAG_NONE) {
                            clearSelection();
                            return true;
                        }
                        return false;
                    }
                });
        gestureDetector.setIsLongpressEnabled(true);

        rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView r, int dx, int dy) {
                invalidate();
            }

            @Override
            public void onScrollStateChanged(@NonNull RecyclerView r, int newState) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE && dragMode == DRAG_NONE) {
                    cancelPendingGesture();
                }
                if (activeActionMode == null || dragMode != DRAG_NONE) return;
                if (newState != RecyclerView.SCROLL_STATE_IDLE) {
                    hideActionModeTemporarily(2500);
                } else {
                    revealActionMode();
                }
            }
        });

        rv.addOnItemTouchListener(new RecyclerView.OnItemTouchListener() {
            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView r, @NonNull MotionEvent e) {
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    gestureCancelled = false;
                    gestureDownX = e.getX();
                    gestureDownY = e.getY();
                } else if (dragMode == DRAG_NONE && !gestureCancelled) {
                    if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL) {
                        cancelPendingGesture();
                    } else if (action == MotionEvent.ACTION_MOVE) {
                        double dist = Math.hypot(e.getX() - gestureDownX, e.getY() - gestureDownY);
                        if (dist > touchSlop * 0.6f) {
                            cancelPendingGesture();
                        }
                    }
                }
                if (!gestureCancelled) {
                    gestureDetector.onTouchEvent(e);
                }
                if (dragMode == DRAG_LONG_PRESS) {
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                        finishDragInteraction();
                    }
                    return true;
                }
                return false;
            }

            @Override
            public void onTouchEvent(@NonNull RecyclerView r, @NonNull MotionEvent e) {
                if (dragMode != DRAG_LONG_PRESS) return;
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_MOVE) {
                    lastDragX = e.getX();
                    lastDragY = e.getY();
                    DiffSelectionOverlayDragGestureOps.updateDragPosition(DiffSelectionOverlayView.this, lastDragX, lastDragY);
                    ensureEdgeAutoScroll();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    finishDragInteraction();
                }
            }

            @Override
            public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            }
        });
    }

    /** Cancels any armed long-press timer when an external pan/scroll takes over the gesture. */
    public void cancelPendingGesture() {
        gestureCancelled = true;
        if (gestureDetector != null) {
            long now = SystemClock.uptimeMillis();
            MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
            try {
                gestureDetector.onTouchEvent(cancel);
            } finally {
                cancel.recycle();
            }
        }
    }

    public boolean isDragging() {
        return dragMode != DRAG_NONE;
    }

    public boolean isSideSelected(int side) {
        return selection.isSideActive(side);
    }

    @Nullable
    public int[] getLineSelectionRange(int row, int side, int subLine, int lineLength) {
        return selection.getLineSelectionRange(row, side, subLine, lineLength);
    }

    public boolean hasActiveSelection() {
        return selection.isActive();
    }

    /** Clears all highlighted text, removes handles, and closes the ActionMode. */
    public void clearSelection() {
        stopAutoScroll();
        dragMode = DRAG_NONE;
        boolean wasActive = selection.isActive();
        selection.clear();
        cachedColLeft = -1;
        cachedColRight = -1;
        ActionMode mode = activeActionMode;
        activeActionMode = null;
        if (mode != null) mode.finish();
        if (wasActive && host != null) host.refreshVisibleSelection();
        invalidate();
    }

    private void beginLongPressSelection(@NonNull MotionEvent e) { DiffSelectionOverlayDragGestureOps.beginLongPressSelection(this, e); }


    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!selection.isActive() || recyclerView == null || host == null) {
            return false;
        }
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();

        switch (action) {
            case MotionEvent.ACTION_DOWN -> {
                updateHandleCoordinates();
                int hit = DiffSelectionOverlayDragGestureOps.hitTestHandles(DiffSelectionOverlayView.this, x, y);
                if (hit == DRAG_NONE) return false;
                dragMode = hit;
                lastDragX = x;
                lastDragY = y;
                float lineMid = (hit == DRAG_START)
                        ? 0.5f * (startLineTop + startLineBottom)
                        : 0.5f * (endLineTop + endLineBottom);
                dragOffsetY = y - lineMid;
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                hideActionModeTemporarily(5000);
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (dragMode != DRAG_START && dragMode != DRAG_END) return false;
                lastDragX = x;
                lastDragY = y;
                DiffSelectionOverlayDragGestureOps.updateDragPosition(DiffSelectionOverlayView.this, x, y - dragOffsetY);
                ensureEdgeAutoScroll();
                return true;
            }
            case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragMode != DRAG_START && dragMode != DRAG_END) return false;
                finishDragInteraction();
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private int hitTestHandles(float x, float y) { return DiffSelectionOverlayDragGestureOps.hitTestHandles(this, x, y); }
    private void updateDragPosition(float xInOverlay, float targetLineY) { DiffSelectionOverlayDragGestureOps.updateDragPosition(this, xInOverlay, targetLineY); }

    @Override
    protected void onDetachedFromWindow() {
        stopAutoScroll();
        if (activeActionMode != null) {
            ActionMode mode = activeActionMode;
            activeActionMode = null;
            mode.finish();
        }
        super.onDetachedFromWindow();
    }

    private void finishDragInteraction() {
        stopAutoScroll();
        dragMode = DRAG_NONE;
        if (getParent() != null) {
            getParent().requestDisallowInterceptTouchEvent(false);
        }
        if (!selection.isActive()) return;
        ensureFloatingActionMode();
        revealActionMode();
        invalidate();
    }

    private void ensureEdgeAutoScroll() {
        if (autoScrollScheduled) return;
        if (computeEdgeScrollDelta(lastDragY) != 0) {
            autoScrollScheduled = true;
            postOnAnimation(autoScrollRunnable);
        }
    }

    private void stopAutoScroll() {
        if (autoScrollScheduled) {
            removeCallbacks(autoScrollRunnable);
            autoScrollScheduled = false;
        }
    }

    private int computeEdgeScrollDelta(float pointerY) {
        if (recyclerView == null) return 0;
        int h = getHeight();
        if (h <= 0) return 0;
        if (pointerY < edgeScrollZonePx && recyclerView.canScrollVertically(-1)) {
            float factor = Math.min(1f, (edgeScrollZonePx - Math.max(0f, pointerY)) / edgeScrollZonePx);
            return -Math.max(2, Math.round(maxEdgeScrollStepPx * factor));
        }
        if (pointerY > h - edgeScrollZonePx && recyclerView.canScrollVertically(1)) {
            float factor = Math.min(1f, (Math.min(h, pointerY) - (h - edgeScrollZonePx)) / edgeScrollZonePx);
            return Math.max(2, Math.round(maxEdgeScrollStepPx * factor));
        }
        return 0;
    }

    @Nullable
    View findChildNearY(float y) {
        int count = recyclerView.getChildCount();
        if (count == 0) return null;
        View first = recyclerView.getChildAt(0);
        if (y < first.getTop()) return first;
        for (int i = 0; i < count; i++) {
            View c = recyclerView.getChildAt(i);
            if (y >= c.getTop() && y <= c.getBottom()) return c;
        }
        return recyclerView.getChildAt(count - 1);
    }

    int computeOffsetInTextView(@Nullable TextView tv, float xInOverlay, float yInOverlay) {
        if (tv == null || tv.getLayout() == null || tv.getText().length() == 0) return 0;
        getViewBoundsInOverlay(tv, scratchRect);
        float localX = Math.max(0f, Math.min(xInOverlay - scratchRect.left, Math.max(0f, tv.getWidth())));
        float localY = Math.max(0f, Math.min(yInOverlay - scratchRect.top, Math.max(0f, tv.getHeight() - 1f)));
        int offset = tv.getOffsetForPosition(localX, localY);
        return Math.max(0, Math.min(offset, tv.getText().length()));
    }

    void updateCachedColumnBounds(@NonNull RecyclerView.ViewHolder holder, int side, int subLine) {
        TextView tv = host.findRowTextView(holder, side, subLine);
        if (tv == null || tv.getWidth() <= 0) return;
        getViewBoundsInOverlay(tv, scratchRect);
        cachedColLeft = scratchRect.left;
        cachedColRight = scratchRect.right;
    }

    private void getViewBoundsInOverlay(@NonNull View target, @NonNull Rect out) {
        int left = 0;
        int top = 0;
        View cur = target;
        while (cur != null && cur != recyclerView) {
            left += cur.getLeft();
            top += cur.getTop();
            if (!(cur.getParent() instanceof View parent)) break;
            cur = parent;
        }
        if (recyclerView != null) {
            left += recyclerView.getLeft();
            top += recyclerView.getTop();
        }
        out.set(left, top, left + target.getWidth(), top + target.getHeight());
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (!selection.isActive() || recyclerView == null || host == null) return;
        updateHandleCoordinates();

        if (startHandleVisible) {
            drawHandle(canvas, startTipX, startLineTop, startLineBottom, true);
        }
        if (endHandleVisible) {
            drawHandle(canvas, endTipX, endLineTop, endLineBottom, false);
        }
    }

    void updateHandleCoordinates() {
        startHandleVisible = false;
        endHandleVisible = false;
        DiffColumnSelection.Pos start = selection.getStart();
        DiffColumnSelection.Pos end = selection.getEnd();
        if (start == null || end == null || recyclerView == null || host == null) return;

        int side = selection.getActiveSide();

        RecyclerView.ViewHolder startVh = recyclerView.findViewHolderForAdapterPosition(start.row);
        if (startVh != null) {
            TextView tv = host.findRowTextView(startVh, side, start.subLine);
            if (tv != null && tv.getLayout() != null) {
                float[] coords = computeCaretCoords(tv, start.offset);
                startTipX = coords[0];
                startLineTop = coords[1];
                startLineBottom = coords[2];
                startHandleVisible = startLineBottom >= 0 && startLineTop <= getHeight()
                        && startTipX >= scratchRect.left && startTipX <= scratchRect.right;
                updateCachedColumnBounds(startVh, side, start.subLine);
                if (startHandleVisible) {
                    float[] bulbCenter = computeBulbCenter(startTipX, startLineBottom, true);
                    startTouchCenterX = bulbCenter[0];
                    startTouchCenterY = bulbCenter[1];
                }
            }
        }

        RecyclerView.ViewHolder endVh = recyclerView.findViewHolderForAdapterPosition(end.row);
        if (endVh != null) {
            TextView tv = host.findRowTextView(endVh, side, end.subLine);
            if (tv != null && tv.getLayout() != null) {
                float[] coords = computeCaretCoords(tv, end.offset);
                endTipX = coords[0];
                endLineTop = coords[1];
                endLineBottom = coords[2];
                endHandleVisible = endLineBottom >= 0 && endLineTop <= getHeight()
                        && endTipX >= scratchRect.left && endTipX <= scratchRect.right;
                updateCachedColumnBounds(endVh, side, end.subLine);
                if (endHandleVisible) {
                    float[] bulbCenter = computeBulbCenter(endTipX, endLineBottom, false);
                    endTouchCenterX = bulbCenter[0];
                    endTouchCenterY = bulbCenter[1];
                }
            }
        }
    }

    @NonNull
    private float[] computeCaretCoords(@NonNull TextView tv, int offset) {
        getViewBoundsInOverlay(tv, scratchRect);
        Layout layout = tv.getLayout();
        int safeOffset = Math.max(0, Math.min(offset, tv.getText().length()));
        int visualLine = layout.getLineForOffset(safeOffset);
        float primaryX = layout.getPrimaryHorizontal(safeOffset);
        float tipX = scratchRect.left + tv.getTotalPaddingLeft() + primaryX - tv.getScrollX();
        float topY = scratchRect.top + tv.getTotalPaddingTop() + layout.getLineTop(visualLine);
        float botY = scratchRect.top + tv.getTotalPaddingTop() + layout.getLineBottom(visualLine);
        return new float[]{tipX, topY, botY};
    }

    @NonNull
    private float[] computeBulbCenter(float tipX, float tipY, boolean isStart) {
        double angleRad = Math.toRadians(isStart ? 30.0 : -30.0);
        double dist = handleRadius * dropletOffsetRatio;
        float cx = (float) (tipX - dist * Math.sin(angleRad));
        float cy = (float) (tipY + dist * Math.cos(angleRad));
        return new float[]{cx, cy};
    }

    private void drawHandle(@NonNull Canvas canvas, float tipX, float lineTop, float lineBottom, boolean isStart) {
        canvas.drawLine(tipX, lineTop, tipX, lineBottom, caretPaint);

        dropletPath.reset();
        float r = handleRadius;
        float centerY = r * dropletOffsetRatio;
        float tangentX = r * 0.70710677f;
        float tangentY = r * 0.70710677f;
        dropletArcRect.set(-r, centerY - r, r, centerY + r);
        dropletPath.moveTo(0f, 0f);
        dropletPath.lineTo(tangentX, tangentY);
        dropletPath.arcTo(dropletArcRect, -45f, 270f, false);
        dropletPath.close();

        canvas.save();
        canvas.translate(tipX, lineBottom);
        canvas.rotate(isStart ? 30f : -30f);
        canvas.drawPath(dropletPath, handlePaint);
        canvas.restore();
    }

    private void ensureFloatingActionMode() { DiffSelectionOverlayActionModeOps.ensureFloatingActionMode(this); }
    private void computeFloatingBarRect(@NonNull Rect outRect) { DiffSelectionOverlayActionModeOps.computeFloatingBarRect(this, outRect); }
    public void hideActionModeTemporarily(long durationMs) { DiffSelectionOverlayActionModeOps.hideActionModeTemporarily(this, durationMs); }
    public void revealActionMode() { DiffSelectionOverlayActionModeOps.revealActionMode(this); }
}
