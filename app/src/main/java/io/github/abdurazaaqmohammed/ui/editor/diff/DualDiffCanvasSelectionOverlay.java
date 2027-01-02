package io.github.abdurazaaqmohammed.ui.editor.diff;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import io.github.abdurazaaqmohammed.MPManager.R;
/**
 * Character-level drag selection overlay for {@link DualDiffCanvasView}.
 * Long-press on a line number keeps the original line-actions dialog; long-press
 * on text starts column-locked selection with teardrop handles and a floating
 * Copy / Select all / Share bar.
 */
public final class DualDiffCanvasSelectionOverlay extends View {
    static final int SIDE_NONE = 0, HIT_NONE = DualDiffCanvasSelectionHitTest.HIT_NONE, HIT_START = DualDiffCanvasSelectionHitTest.HIT_START;
    static final int SIDE_LEFT = DiffColumnSelection.SIDE_LEFT;
    static final int SIDE_RIGHT = DiffColumnSelection.SIDE_RIGHT;
    private static final int MENU_SHARE_ID = 0x5A110002;
    private static final float DROPLET_OFFSET_RATIO = 1.4142135f;
    private final Paint selectionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint caretPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path dropletPath = new Path();
    private final RectF dropletArcRect = new RectF();
    private DualDiffCanvasView canvas;
    private ViewGroup wrapper;
    private int side = SIDE_NONE;
    private DualDiffCanvasSelectionPos anchor;
    private DualDiffCanvasSelectionPos focus;
    private boolean draggingStart;
    private boolean initialDrag;
    private boolean draggingHandle;
    private boolean pendingHandle;
    private boolean barFollowsHandle;
    private float downX;
    private float downY;
    private float dragOffsetY;
    private float handleRadius;
    private float touchRadiusSq;
    private float edgeZone;
    private float edgeStep;
    private float lastX;
    private float lastY;
    private boolean autoScrollScheduled;
    private ActionMode actionMode;
    private DiffSelectionColumn cachedColumn;
    private final Runnable autoScrollRunnable = new Runnable() {
        @Override
        public void run() {
            autoScrollScheduled = false;
            if (side == SIDE_NONE || canvas == null || (!initialDrag && !draggingHandle)) return;
            int dy = edgeDelta(lastY);
            int dx = edgeDeltaX(lastX);
            if (dy != 0 || dx != 0) {
                if (dy != 0) canvas.scrollByY(dy);
                if (dx != 0) canvas.scrollPaneX(side == SIDE_LEFT, dx);
                updateFromTouch(lastX, lastY);
            }
            autoScrollScheduled = true;
            postOnAnimation(this);
        }
    };
    public DualDiffCanvasSelectionOverlay(Context context) {
        super(context);
        float d = context.getResources().getDisplayMetrics().density;
        handleRadius = 10f * d;
        touchRadiusSq = (40f * d) * (40f * d);
        edgeZone = 48f * d;
        edgeStep = 14f * d;
        int accent = com.google.android.material.color.MaterialColors.getColor(context,
                androidx.appcompat.R.attr.colorPrimary, 0xFF6750A4);
        selectionPaint.setColor(accent);
        selectionPaint.setAlpha(0x55);
        handlePaint.setStyle(Paint.Style.FILL);
        handlePaint.setColor(accent);
        caretPaint.setStyle(Paint.Style.STROKE);
        caretPaint.setStrokeWidth(Math.max(1.5f, 1.8f * d));
        caretPaint.setColor(accent);
        setWillNotDraw(false);
        setClickable(false);
    }
    /** Wraps the canvas in a FrameLayout and attaches this overlay above it. */
    public static DualDiffCanvasSelectionOverlay attach(@NonNull DualDiffCanvasView canvas) {
        DualDiffCanvasSelectionOverlay existing = (DualDiffCanvasSelectionOverlay) canvas.getTag();
        if (existing != null) return existing;
        DualDiffCanvasSelectionOverlay overlay = new DualDiffCanvasSelectionOverlay(canvas.getContext());
        ViewGroup parent = (ViewGroup) canvas.getParent();
        if (parent != null) {
            int index = parent.indexOfChild(canvas);
            ViewGroup.LayoutParams lp = canvas.getLayoutParams();
            parent.removeView(canvas);
            FrameLayout wrap = new FrameLayout(canvas.getContext());
            wrap.addView(canvas, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            wrap.addView(overlay, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            wrap.setVisibility(canvas.getVisibility());
            parent.addView(wrap, index, lp);
            overlay.wrapper = wrap;
        }
        overlay.canvas = canvas;
        canvas.setTag(overlay);
        return overlay;
    }
    /** Redraws selection highlights and repositions the floating bar while the canvas scrolls. */
    static void invalidateFor(@NonNull DualDiffCanvasView canvas) {
        DualDiffCanvasSelectionOverlay o = (DualDiffCanvasSelectionOverlay) canvas.getTag();
        if (o != null) o.cachedColumn = null;
        if (o != null && o.side != SIDE_NONE) {
            o.invalidate();
            if (o.actionMode != null) o.actionMode.invalidateContentRect();
        }
    }
    /** Sets canvas visibility and keeps the wrapping container in sync. */
    public static void setCanvasVisible(@NonNull DualDiffCanvasView canvas, boolean visible) {
        DualDiffCanvasSelectionOverlay overlay = (DualDiffCanvasSelectionOverlay) canvas.getTag();
        if (overlay != null) overlay.cachedColumn = null;
        if (overlay != null && overlay.wrapper != null)
            overlay.wrapper.setVisibility(visible ? View.VISIBLE : View.GONE);
        canvas.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible) clearSelectionFor(canvas);
    }
    /** Clears an active selection when the canvas data or layout changes. */
    public static void clearSelectionFor(@NonNull DualDiffCanvasView canvas) {
        DualDiffCanvasSelectionOverlay overlay = (DualDiffCanvasSelectionOverlay) canvas.getTag();
        if (overlay != null) overlay.clearSelection();
    }
    /** Called by DualDiffCanvasView.handleLongPress. Returns true when handled. */
    static boolean onCanvasLongPress(@NonNull DualDiffCanvasView c, @NonNull MotionEvent e) {
        DualDiffCanvasSelectionOverlay overlay = (DualDiffCanvasSelectionOverlay) c.getTag();
        if (overlay == null || c.draggingMinimap || c.pinchInProgress || c.scaleDetector.isInProgress()
                || c.waitForFreshDown || c.currentPointerCount > 1 || c.hunks.isEmpty()) return false;
        float contentRight = c.getWidth() - c.minimapWidth;
        float x = e.getX();
        if (x >= contentRight) return false;
        float leftPaneEnd = DiffSelectionColumn.of(c, true).right;
        float rightPaneStart = DiffSelectionColumn.of(c, false).left;
        boolean leftPane = x <= (leftPaneEnd + rightPaneStart) * 0.5f;
        if (x >= leftPaneEnd && x <= rightPaneStart) {
            boolean onLeftNumber = x <= leftPaneEnd + c.numColWidth;
            boolean onRightNumber = x >= rightPaneStart - c.numColWidth;
            if ((!onLeftNumber && !onRightNumber) || c.longPressListener == null) return false;
            return overlay.handleLineNumberLongPress(c, e, onLeftNumber);
        }
        boolean inText = leftPane ? x < leftPaneEnd : x > rightPaneStart;
        if (!inText) return false;
        overlay.startSelection(leftPane, x, e.getY());
        return true;
    }
    /** Forwards the rest of the long-press touch stream so selection extends without lifting. */
    static boolean forwardTouch(@NonNull DualDiffCanvasView c, @NonNull MotionEvent e) {
        DualDiffCanvasSelectionOverlay o = (DualDiffCanvasSelectionOverlay) c.getTag();
        if (o == null || !o.initialDrag) return false;
        return o.onTouchEvent(e);
    }
    /** Tap outside the selection cancels it; tap inside keeps it. */
    static void onCanvasSingleTap(@NonNull DualDiffCanvasView c, @NonNull MotionEvent e) {
        DualDiffCanvasSelectionOverlay o = (DualDiffCanvasSelectionOverlay) c.getTag();
        if (o == null || o.side == SIDE_NONE) return;
        if (!o.isInsideSelection(e.getX(), e.getY())) o.clearSelection();
    }
    private boolean handleLineNumberLongPress(@NonNull DualDiffCanvasView c, @NonNull MotionEvent e,
                                              boolean leftPane) {
        DiffSelectionColumn col = DiffSelectionColumn.of(c, leftPane);
        if (col.isEmpty()) return false;
        DualDiffCanvasSelectionPos pos = col.offsetAt(e.getX(), e.getY());
        if (pos == null) return false;
        DualDiffCanvasView.PaneLine line = col.lines.get(pos.lineIndex);
        int hunkIndex = c.findHunkForLineIndex(leftPane, pos.lineIndex);
        c.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        c.longPressListener.onLineLongPress(leftPane, pos.lineIndex, line.lineNumber, line.text, hunkIndex);
        return true;
    }
    private void startSelection(boolean leftPane, float x, float y) {
        clearSelection();
        side = leftPane ? SIDE_LEFT : SIDE_RIGHT;
        DualDiffCanvasSelectionPos pos = column().offsetAt(x, y);
        if (pos == null) {
            side = SIDE_NONE;
            return;
        }
        anchor = pos;
        focus = pos;
        draggingStart = false;
        initialDrag = true;
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        ensureActionMode();
        if (actionMode != null) actionMode.invalidateContentRect();
        invalidate();
    }
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (side == SIDE_NONE || canvas == null) return false;
        int action = event.getActionMasked();
        float x = event.getX();
        float y = event.getY();
        if (initialDrag) {
            if (action == MotionEvent.ACTION_MOVE) {
                if (event.getPointerCount() > 1) { initialDrag = false; stopEdgeScroll(); return true; }
                lastX = x;
                lastY = y;
                updateFromTouch(x, y);
                scheduleEdgeScroll();
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                initialDrag = false;
                stopEdgeScroll();
                return true;
            }
            return false;
        }
        if (action == MotionEvent.ACTION_DOWN) {
            downX = x;
            downY = y;
            int hit = hitTestHandles(x, y);
            if (hit == HIT_NONE) {
                pendingHandle = nearHandles(x, y);
                return false;
            }
            beginHandleDrag(hit, x, y);
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (!draggingHandle && pendingHandle) {
                boolean inWindow = Math.hypot(x - downX, y - downY) <= 24f
                        * getResources().getDisplayMetrics().density;
                if (!inWindow) pendingHandle = false;
                else { int hit = hitTestHandles(x, y); if (hit != HIT_NONE) beginHandleDrag(hit, downX, downY); }
            }
            if (!draggingHandle) return false;
            pendingHandle = false;
            lastX = x;
            lastY = y;
            updateFromTouch(x, y - dragOffsetY);
            scheduleEdgeScroll();
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            if (!draggingHandle) return false;
            stopEdgeScroll();
            draggingHandle = false;
            pendingHandle = false;
            if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
            revealActionMode();
            invalidate();
            return true;
        }
        return false;
    }
    /** Nearest bulb or caret within 40dp wins, matching the original overlay. */
    private int hitTestHandles(float x, float y) { return nearest(x, y, (float) Math.sqrt(touchRadiusSq)); }
    private DiffSelectionColumn column() { if (cachedColumn == null) cachedColumn = DiffSelectionColumn.of(canvas, side == SIDE_LEFT); return cachedColumn; }
    private boolean nearHandles(float x, float y) { return nearest(x, y, (float) Math.sqrt(touchRadiusSq) * 2f) != HIT_NONE; }
    private int nearest(float x, float y, float radius) { DiffSelectionColumn col = column(); if (!col.containsX(x, handleRadius * 2f)) return HIT_NONE; return DualDiffCanvasSelectionHitTest.nearest(x, y, handlePoint(startPos()), handlePoint(endPos()), handleRadius, radius, getHeight()); }
    private void beginHandleDrag(int hit, float x, float y) {
        draggingHandle = true;
        pendingHandle = false;
        draggingStart = hit == HIT_START;
        lastX = x;
        lastY = y;
        float[] hp = draggingStart ? handlePoint(startPos()) : handlePoint(endPos());
        float lineMid = hp == null ? y : 0.5f * (hp[1] + hp[2]);
        dragOffsetY = y - lineMid;
        stopEdgeScroll();
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        barFollowsHandle = true;
        if (actionMode != null) actionMode.invalidateContentRect();
    }
    private void revealActionMode() { if (actionMode != null) actionMode.invalidateContentRect(); }
    private void updateFromTouch(float x, float y) { DualDiffCanvasSelectionPos pos = column().offsetAt(x, y); if (pos == null) return; moveBoundary(pos); if (actionMode != null) actionMode.invalidateContentRect(); invalidate(); }
    /** Equivalent of Selection.moveBoundary: swap the active handle when it crosses the other one. */
    private void moveBoundary(DualDiffCanvasSelectionPos pos) { if (draggingStart) { if (focus != null && pos.compareTo(focus) > 0) { anchor = focus; focus = pos; draggingStart = false; } else anchor = pos; } else { if (anchor != null && pos.compareTo(anchor) < 0) { focus = anchor; anchor = pos; draggingStart = true; } else focus = pos; } }
    private void scheduleEdgeScroll() { if ((edgeDelta(lastY) != 0 || edgeDeltaX(lastX) != 0) && !autoScrollScheduled) { autoScrollScheduled = true; postOnAnimation(autoScrollRunnable); } }
    private void stopEdgeScroll() { autoScrollScheduled = false; removeCallbacks(autoScrollRunnable); }
    /** Horizontal edge scroll relative to the active column, like a Layout's horizontal bounds. */
    private int edgeDeltaX(float x) { return column().edgeScrollDeltaX(x, edgeZone, edgeStep); }
    private int edgeDelta(float y) { if (y < edgeZone) return -Math.round(edgeStep * (1f - y / edgeZone)); int h = getHeight(); if (y > h - edgeZone) return Math.round(edgeStep * (1f - (h - y) / edgeZone)); return 0; }
    /** Android standard: a tap inside the current selection keeps the selection. */
    private boolean isInsideSelection(float x, float y) {
        DualDiffCanvasSelectionPos start = startPos();
        DualDiffCanvasSelectionPos end = endPos();
        if (start == null || end == null) return false;
        DiffSelectionColumn col = column();
        if (!col.containsX(x, 0f)) return false;
        DualDiffCanvasSelectionPos tap = col.offsetAt(x, y);
        if (tap == null) return false;
        return tap.compareTo(start) >= 0 && tap.compareTo(end) <= 0;
    }
    private DualDiffCanvasSelectionPos startPos() {
        return anchor != null && focus != null && anchor.compareTo(focus) <= 0 ? anchor : focus;
    }
    private DualDiffCanvasSelectionPos endPos() {
        return anchor != null && focus != null && anchor.compareTo(focus) <= 0 ? focus : anchor;
    }
    @Override
    protected void onDraw(@NonNull Canvas c) {
        super.onDraw(c);
        if (side == SIDE_NONE || canvas == null || anchor == null || focus == null) return;
        DualDiffCanvasSelectionPos start = startPos();
        DualDiffCanvasSelectionPos end = endPos();
        DiffSelectionColumn col = column();
        if (col.isEmpty()) return;
        float[] startHandle = col.pointAt(start);
        float[] endHandle = col.pointAt(end);
        c.save();
        c.clipRect(col.left, 0, col.right, getHeight());
        for (int row = Math.max(start.visualRow, 0); row <= Math.min(end.visualRow, col.totalRows() - 1); row++) {
            float[] g = col.lineGeometry(row);
            if (g == null) continue;
            int sliceStart = (int) g[0];
            int sliceEnd = (int) g[1];
            float yTop = g[3];
            if (yTop + col.rowHeight < 0 || yTop > getHeight()) continue;
            int from = Math.max(sliceStart, row == start.visualRow ? start.offset : sliceStart);
            int to = Math.min(sliceEnd, row == end.visualRow ? end.offset : sliceEnd);
            float x1 = g[2] + (from - sliceStart) * col.charW;
            float x2 = g[2] + (to - sliceStart) * col.charW;
            if (to <= from) continue;
            c.drawRect(x1, yTop, x2, yTop + col.rowHeight, selectionPaint);
        }
        c.restore();
        if (startHandle != null) drawHandle(c, startHandle[0], startHandle[1], startHandle[2], true);
        if (endHandle != null) drawHandle(c, endHandle[0], endHandle[1], endHandle[2], false);
    }
    @Nullable
    private float[] handlePoint(DualDiffCanvasSelectionPos pos) { return column().pointAt(pos); }
    private void drawHandle(Canvas c, float tipX, float lineTop, float lineBottom, boolean isStart) {
        c.drawLine(tipX, lineTop, tipX, lineBottom, caretPaint);
        dropletPath.reset();
        float r = handleRadius;
        float centerY = r * DROPLET_OFFSET_RATIO;
        float tangent = r * 0.70710677f;
        dropletArcRect.set(-r, centerY - r, r, centerY + r);
        dropletPath.moveTo(0f, 0f);
        dropletPath.lineTo(tangent, tangent);
        dropletPath.arcTo(dropletArcRect, -45f, 270f, false);
        dropletPath.close();
        c.save();
        c.translate(tipX, lineBottom);
        c.rotate(isStart ? 30f : -30f);
        c.drawPath(dropletPath, handlePaint);
        c.restore();
    }
    private String selectedText() {
        if (side == SIDE_NONE || canvas == null || startPos() == null || endPos() == null) return "";
        DualDiffCanvasSelectionPos start = startPos();
        DualDiffCanvasSelectionPos end = endPos();
        DiffSelectionColumn col = column();
        if (col.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int row = start.visualRow; row <= end.visualRow; row++) {
            if (row < 0 || row >= col.totalRows()) break;
            float[] g = col.lineGeometry(row);
            if (g == null) break;
            String text = col.lines.get((int) g[4]).text;
            int sliceStart = (int) g[0];
            int sliceEnd = (int) g[1];
            int from = Math.max(sliceStart, row == start.visualRow ? start.offset : sliceStart);
            int to = Math.min(sliceEnd, row == end.visualRow ? end.offset : sliceEnd);
            if (to > from) sb.append(text, from, to);
            if (row < end.visualRow) sb.append('\n');
        }
        return sb.toString();
    }
    private void ensureActionMode() {
        if (actionMode != null) return;
        ActionMode.Callback2 callback = new ActionMode.Callback2() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                menu.add(0, android.R.id.copy, 0, android.R.string.copy)
                        .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                menu.add(0, android.R.id.selectAll, 1, android.R.string.selectAll)
                        .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                menu.add(0, MENU_SHARE_ID, 2, R.string.share)
                        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
                return true;
            }
            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return true;
            }
            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                int id = item.getItemId();
                if (id == android.R.id.copy) {
                    copy(selectedText());
                    clearSelection();
                    return true;
                }
                if (id == android.R.id.selectAll) {
                    selectAll();
                    return true;
                }
                if (id == MENU_SHARE_ID) {
                    share(selectedText());
                    clearSelection();
                    return true;
                }
                return false;
            }
            @Override
            public void onGetContentRect(ActionMode mode, View view, Rect outRect) {
                computeFloatingBarRect(outRect);
            }
            @Override
            public void onDestroyActionMode(ActionMode mode) {
                if (actionMode == mode) { actionMode = null; clearSelection(); }
            }
        };
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            actionMode = startActionMode(callback, ActionMode.TYPE_FLOATING);
        } else {
            actionMode = startActionMode(callback);
        }
    }
    private void selectAll() {
        if (canvas == null || side == SIDE_NONE) return;
        DiffSelectionColumn col = column();
        if (col.isEmpty()) return;
        int lastRow = col.totalRows() - 1;
        int lastOffset = col.lines.get(col.lines.size() - 1).text.length();
        anchor = new DualDiffCanvasSelectionPos(0, 0, 0);
        focus = new DualDiffCanvasSelectionPos(col.lines.size() - 1, lastRow, lastOffset);
        barFollowsHandle = false;
        if (actionMode != null) actionMode.invalidateContentRect();
        invalidate();
    }
    /** Matches DiffSelectionOverlayView: system places the floating bar above this selection rect. */
    private void computeFloatingBarRect(@NonNull Rect outRect) {
        DualDiffCanvasSelectionPos start = startPos();
        DualDiffCanvasSelectionPos end = endPos();
        if (start == null || end == null || canvas == null) { outRect.setEmpty(); return; }
        float[] a = handlePoint(start);
        float[] b = handlePoint(end);
        DiffSelectionColumn col = column();
        int colLeft = Math.round(col.left);
        int colRight = Math.round(col.right);
        int margin = Math.round(8f * getResources().getDisplayMetrics().density);
        int h = Math.max(1, getHeight());
        float[] first = a != null ? a : b;
        float[] last = b != null ? b : a;
        if (first == null || last == null) {
            outRect.set(colLeft, margin, colRight, h - margin);
            return;
        }
        // While a handle is dragged the system centres the floating bar on the
        // content rect, so keep the rect narrow around the visible active handle.
        if (barFollowsHandle) {
            float[] hp = draggingStart ? a : b;
            if (hp == null) hp = draggingStart ? b : a;
            int hx = Math.round(hp[0]);
            int hy = Math.max(margin, Math.round(hp[1]));
            int left = Math.max(colLeft, hx - margin);
            int right = Math.min(colRight, hx + margin);
            outRect.set(left, hy, Math.max(left + 1, right), hy + 1);
            return;
        }
        int top = Math.max(margin, Math.min((int) first[1], (int) last[1]));
        int bottom = Math.min(h - margin, Math.max((int) first[2], (int) last[2]));
        outRect.set(colLeft, top, colRight, Math.max(top + 1, bottom));
    }
    @Override
    protected void onDetachedFromWindow() {
        clearSelection();
        super.onDetachedFromWindow();
    }
    public void clearSelection() { side = SIDE_NONE; cachedColumn = null; anchor = null; focus = null; initialDrag = false; draggingHandle = false; pendingHandle = false; barFollowsHandle = false; stopEdgeScroll(); if (actionMode != null) { ActionMode mode = actionMode; actionMode = null; mode.finish(); } invalidate(); }
    private void copy(String text) { ClipboardManager cm = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE); if (cm != null && !text.isEmpty()) cm.setPrimaryClip(ClipData.newPlainText("diff_selection", text)); }
    private void share(String text) {
        if (text.isEmpty()) return;
        Intent intent = new Intent(Intent.ACTION_SEND).setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, text);
        getContext().startActivity(Intent.createChooser(intent, getContext().getString(R.string.share)));
    }
}
