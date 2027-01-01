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

import java.util.List;

import io.github.abdurazaaqmohammed.domain.compare.DiffCanvasMath;
import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Character-level drag selection overlay for {@link DualDiffCanvasView}.
 * Long-press on a line number keeps the original line-actions dialog; long-press
 * on text starts column-locked selection with teardrop handles and a floating
 * Copy / Select all / Share bar.
 */
public final class DualDiffCanvasSelectionOverlay extends View {

    static final int SIDE_NONE = 0;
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
    private Pos anchor;
    private Pos focus;
    private boolean draggingStart;
    private boolean initialDrag;
    private float handleRadius;
    private float touchRadiusSq;
    private float edgeZone;
    private float edgeStep;
    private float lastX;
    private float lastY;
    private boolean autoScrollScheduled;
    private ActionMode actionMode;

    private final Runnable autoScrollRunnable = new Runnable() {
        @Override
        public void run() {
            autoScrollScheduled = false;
            if (side == SIDE_NONE || canvas == null) return;
            int dy = edgeDelta(lastY);
            if (dy != 0) {
                canvas.scrollByY(dy);
                updateFromTouch(lastX, lastY);
            }
            if (side != SIDE_NONE) {
                autoScrollScheduled = true;
                postOnAnimation(this);
            }
        }
    };

    public DualDiffCanvasSelectionOverlay(Context context) {
        super(context);
        float d = context.getResources().getDisplayMetrics().density;
        handleRadius = 10f * d;
        touchRadiusSq = (32f * d) * (32f * d);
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

    /** Sets canvas visibility and keeps the wrapping container in sync. */
    public static void setCanvasVisible(@NonNull DualDiffCanvasView canvas, boolean visible) {
        DualDiffCanvasSelectionOverlay overlay = (DualDiffCanvasSelectionOverlay) canvas.getTag();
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
        float paneWidth = (contentRight - c.gutterWidth) * 0.5f;
        float leftPaneEnd = paneWidth;
        float rightPaneStart = paneWidth + c.gutterWidth;
        boolean leftPane = x <= (leftPaneEnd + rightPaneStart) * 0.5f;
        if (x >= leftPaneEnd && x <= rightPaneStart) {
            if (c.longPressListener == null) return false;
            return overlay.handleLineNumberLongPress(c, e, leftPane);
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
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) o.initialDrag = false;
        return o.onTouchEvent(e);
    }

    private boolean handleLineNumberLongPress(@NonNull DualDiffCanvasView c, @NonNull MotionEvent e,
                                              boolean leftPane) {
        List<DualDiffCanvasView.PaneLine> lines = leftPane ? c.leftLines : c.rightLines;
        int[] startRows = leftPane ? c.leftLineStartRow : c.rightLineStartRow;
        if (lines.isEmpty() || startRows.length < 2 || c.rowHeight <= 0f) return false;
        float trackRow = c.scrollY / c.rowHeight;
        int anchorHunk = DiffCanvasMath.findHunkForTrackRow(
                c.hunkScrollStartRow, c.hunks.size(), trackRow);
        float paneScrollY = DiffCanvasMath.mapPaneScrollY(anchorHunk, trackRow, c.hunks.size(),
                c.hunkScrollStartRow, c.hunkLeftStartRow, c.hunkLeftEndRow, c.rowHeight);
        if (!leftPane) {
            paneScrollY = DiffCanvasMath.mapPaneScrollY(anchorHunk, trackRow, c.hunks.size(),
                    c.hunkScrollStartRow, c.hunkRightStartRow, c.hunkRightEndRow, c.rowHeight);
        }
        int visualRow = (int) Math.floor((paneScrollY + e.getY()) / c.rowHeight);
        if (visualRow < 0 || visualRow >= startRows[lines.size()]) return false;
        int lineIndex = DiffCanvasMath.findLineForVisualRow(startRows, visualRow);
        if (lineIndex < 0 || lineIndex >= lines.size()) return false;
        DualDiffCanvasView.PaneLine line = lines.get(lineIndex);
        int hunkIndex = c.findHunkForLineIndex(leftPane, lineIndex);
        c.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        c.longPressListener.onLineLongPress(leftPane, lineIndex, line.lineNumber, line.text, hunkIndex);
        return true;
    }

    private void startSelection(boolean leftPane, float x, float y) {
        clearSelection();
        side = leftPane ? SIDE_LEFT : SIDE_RIGHT;
        Pos pos = posAt(leftPane, x, y);
        if (pos == null) {
            side = SIDE_NONE;
            return;
        }
        anchor = pos;
        focus = pos;
        draggingStart = false;
        initialDrag = true;
        if (actionMode != null) actionMode.invalidateContentRect();
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        ensureActionMode();
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (side == SIDE_NONE || canvas == null) return false;
        float x = event.getX();
        float y = event.getY();
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            Pos start = startPos();
            Pos end = endPos();
            float[] startHandle = handlePoint(start, true);
            float[] endHandle = handlePoint(end, false);
            if (startHandle != null && near(x, y, bulbCenter(startHandle, true))) {
                draggingStart = true;
            } else if (endHandle != null && near(x, y, bulbCenter(endHandle, false))) {
                draggingStart = false;
            } else {
                clearSelection();
                return true;
            }
            lastX = x;
            lastY = y;
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_MOVE) {
            lastX = x;
            lastY = y;
            updateFromTouch(x, y);
            scheduleEdgeScroll();
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_UP || event.getAction() == MotionEvent.ACTION_CANCEL) {
            stopEdgeScroll();
            return true;
        }
        return false;
    }

    private float[] bulbCenter(float[] handle, boolean isStart) {
        double angleRad = Math.toRadians(isStart ? 30.0 : -30.0);
        double dist = handleRadius * DROPLET_OFFSET_RATIO;
        return new float[]{(float) (handle[0] - dist * Math.sin(angleRad)),
                (float) (handle[2] + dist * Math.cos(angleRad))};
    }

    private boolean near(float x, float y, float[] handle) {
        float dx = x - handle[0];
        float dy = y - handle[1];
        return dx * dx + dy * dy <= touchRadiusSq;
    }

    private void updateFromTouch(float x, float y) {
        Pos pos = posAt(side == SIDE_LEFT, x, y);
        if (pos == null) return;
        if (draggingStart) {
            anchor = pos;
        } else {
            focus = pos;
        }
        if (actionMode != null) actionMode.invalidateContentRect();
        invalidate();
    }

    private void scheduleEdgeScroll() {
        if (edgeDelta(lastY) != 0 && !autoScrollScheduled) {
            autoScrollScheduled = true;
            postOnAnimation(autoScrollRunnable);
        }
    }

    private void stopEdgeScroll() {
        autoScrollScheduled = false;
        removeCallbacks(autoScrollRunnable);
    }

    private int edgeDelta(float y) {
        if (y < edgeZone) return -Math.round(edgeStep * (1f - y / edgeZone));
        int h = getHeight();
        if (y > h - edgeZone) return Math.round(edgeStep * (1f - (h - y) / edgeZone));
        return 0;
    }

    @Nullable
    private Pos posAt(boolean leftPane, float x, float y) {
        if (canvas == null || canvas.rowHeight <= 0f) return null;
        List<DualDiffCanvasView.PaneLine> lines = leftPane ? canvas.leftLines : canvas.rightLines;
        int[] startRows = leftPane ? canvas.leftLineStartRow : canvas.rightLineStartRow;
        if (lines.isEmpty() || startRows.length < 2) return null;
        float trackRow = canvas.scrollY / canvas.rowHeight;
        int anchorHunk = DiffCanvasMath.findHunkForTrackRow(
                canvas.hunkScrollStartRow, canvas.hunks.size(), trackRow);
        float paneScrollY = DiffCanvasMath.mapPaneScrollY(anchorHunk, trackRow, canvas.hunks.size(),
                canvas.hunkScrollStartRow,
                leftPane ? canvas.hunkLeftStartRow : canvas.hunkRightStartRow,
                leftPane ? canvas.hunkLeftEndRow : canvas.hunkRightEndRow,
                canvas.rowHeight);
        int visualRow = (int) Math.floor((paneScrollY + y) / canvas.rowHeight);
        if (visualRow < 0 || visualRow >= startRows[lines.size()]) return null;
        int lineIndex = DiffCanvasMath.findLineForVisualRow(startRows, visualRow);
        if (lineIndex < 0 || lineIndex >= lines.size()) return null;
        DualDiffCanvasView.PaneLine line = lines.get(lineIndex);
        int maxLen = Math.min(line.text.length(), DualDiffCanvasView.MAX_RENDERED_CHARS_PER_LINE);
        float charW = Math.max(1f, canvas.textPaint.measureText("M"));
        float paneScrollX = leftPane ? canvas.leftScrollX : canvas.rightScrollX;
        float contentRight = canvas.getWidth() - canvas.minimapWidth;
        float rightPaneStart = (contentRight + canvas.gutterWidth) * 0.5f;
        float textX = (leftPane ? canvas.panePaddingH : rightPaneStart + canvas.panePaddingH);
        int sliceStart;
        int sliceEnd;
        float drawX;
        if (canvas.wordWrap) {
            int rowInLine = visualRow - startRows[lineIndex];
            sliceStart = rowInLine * canvas.charsPerLine;
            if (sliceStart >= maxLen) return null;
            sliceEnd = Math.min(maxLen, sliceStart + canvas.charsPerLine);
            drawX = textX;
        } else {
            int visColStart = Math.max(0, (int) Math.floor((paneScrollX - canvas.panePaddingH) / charW) - 2);
            sliceStart = Math.min(maxLen, visColStart);
            if (sliceStart >= maxLen) return null;
            sliceEnd = Math.min(maxLen, Math.max(sliceStart + 1,
                    (int) Math.ceil((paneScrollX + (contentRight - canvas.gutterWidth) * 0.5f) / charW) + 2));
            drawX = textX - paneScrollX + sliceStart * charW;
        }
        int col = sliceStart + (int) Math.round((x - drawX) / charW);
        col = Math.max(sliceStart, Math.min(sliceEnd, col));
        return new Pos(lineIndex, visualRow, col);
    }

    private Pos startPos() {
        return anchor != null && focus != null && anchor.compareTo(focus) <= 0 ? anchor : focus;
    }

    private Pos endPos() {
        return anchor != null && focus != null && anchor.compareTo(focus) <= 0 ? focus : anchor;
    }

    @Override
    protected void onDraw(@NonNull Canvas c) {
        super.onDraw(c);
        if (side == SIDE_NONE || canvas == null || anchor == null || focus == null) return;
        Pos start = startPos();
        Pos end = endPos();
        float[] startHandle = null;
        float[] endHandle = null;
        float charW = Math.max(1f, canvas.textPaint.measureText("M"));
        float contentRight = canvas.getWidth() - canvas.minimapWidth;
        float rightPaneStart = (contentRight + canvas.gutterWidth) * 0.5f;
        boolean leftPane = side == SIDE_LEFT;
        List<DualDiffCanvasView.PaneLine> lines = leftPane ? canvas.leftLines : canvas.rightLines;
        int[] startRows = leftPane ? canvas.leftLineStartRow : canvas.rightLineStartRow;
        if (lines.isEmpty() || startRows.length < 2) return;
        float paneScrollX = leftPane ? canvas.leftScrollX : canvas.rightScrollX;
        float textX = leftPane ? canvas.panePaddingH : rightPaneStart + canvas.panePaddingH;
        float trackRow = canvas.scrollY / canvas.rowHeight;
        int anchorHunk = DiffCanvasMath.findHunkForTrackRow(
                canvas.hunkScrollStartRow, canvas.hunks.size(), trackRow);
        float paneScrollY = DiffCanvasMath.mapPaneScrollY(anchorHunk, trackRow, canvas.hunks.size(),
                canvas.hunkScrollStartRow,
                leftPane ? canvas.hunkLeftStartRow : canvas.hunkRightStartRow,
                leftPane ? canvas.hunkLeftEndRow : canvas.hunkRightEndRow,
                canvas.rowHeight);

        for (int row = Math.max(start.visualRow, 0); row <= Math.min(end.visualRow,
                startRows[lines.size()] - 1); row++) {
            float yTop = row * canvas.rowHeight - paneScrollY;
            if (yTop + canvas.rowHeight < 0 || yTop > getHeight()) continue;
            int lineIndex = DiffCanvasMath.findLineForVisualRow(startRows, row);
            DualDiffCanvasView.PaneLine line = lines.get(lineIndex);
            int maxLen = Math.min(line.text.length(), DualDiffCanvasView.MAX_RENDERED_CHARS_PER_LINE);
            int sliceStart = canvas.wordWrap ? (row - startRows[lineIndex]) * canvas.charsPerLine : 0;
            int sliceEnd = Math.min(maxLen, canvas.wordWrap ? sliceStart + canvas.charsPerLine
                    : (int) Math.ceil((textX + (contentRight - canvas.gutterWidth) * 0.5f) / charW));
            int from = Math.max(sliceStart, row == start.visualRow ? start.offset : sliceStart);
            int to = Math.min(sliceEnd, row == end.visualRow ? end.offset : sliceEnd);
            if (to <= from) continue;
            float drawX = canvas.wordWrap ? textX : textX - paneScrollX + sliceStart * charW;
            float x1 = drawX + (from - sliceStart) * charW;
            float x2 = drawX + (to - sliceStart) * charW;
            c.drawRect(x1, yTop, x2, yTop + canvas.rowHeight, selectionPaint);
            if (row == start.visualRow) startHandle = new float[]{x1, yTop, yTop + canvas.rowHeight};
            if (row == end.visualRow) endHandle = new float[]{x2, yTop, yTop + canvas.rowHeight};
        }
        if (startHandle != null) drawHandle(c, startHandle[0], startHandle[1], startHandle[2], true);
        if (endHandle != null) drawHandle(c, endHandle[0], endHandle[1], endHandle[2], false);
    }

    @Nullable
    private float[] handlePoint(Pos pos, boolean isStart) {
        if (pos == null || canvas == null) return null;
        List<DualDiffCanvasView.PaneLine> lines = side == SIDE_LEFT ? canvas.leftLines : canvas.rightLines;
        int[] startRows = side == SIDE_LEFT ? canvas.leftLineStartRow : canvas.rightLineStartRow;
        if (lines.isEmpty() || startRows.length < 2) return null;
        float charW = Math.max(1f, canvas.textPaint.measureText("M"));
        float contentRight = canvas.getWidth() - canvas.minimapWidth;
        float rightPaneStart = (contentRight + canvas.gutterWidth) * 0.5f;
        float paneScrollX = side == SIDE_LEFT ? canvas.leftScrollX : canvas.rightScrollX;
        float textX = side == SIDE_LEFT ? canvas.panePaddingH : rightPaneStart + canvas.panePaddingH;
        float trackRow = canvas.scrollY / canvas.rowHeight;
        int anchorHunk = DiffCanvasMath.findHunkForTrackRow(
                canvas.hunkScrollStartRow, canvas.hunks.size(), trackRow);
        float paneScrollY = DiffCanvasMath.mapPaneScrollY(anchorHunk, trackRow, canvas.hunks.size(),
                canvas.hunkScrollStartRow,
                side == SIDE_LEFT ? canvas.hunkLeftStartRow : canvas.hunkRightStartRow,
                side == SIDE_LEFT ? canvas.hunkLeftEndRow : canvas.hunkRightEndRow,
                canvas.rowHeight);
        int lineIndex = DiffCanvasMath.findLineForVisualRow(startRows, pos.visualRow);
        int sliceStart = canvas.wordWrap ? (pos.visualRow - startRows[lineIndex]) * canvas.charsPerLine : 0;
        float drawX = canvas.wordWrap ? textX : textX - paneScrollX + sliceStart * charW;
        float x = drawX + (pos.offset - sliceStart) * charW;
        float yTop = pos.visualRow * canvas.rowHeight - paneScrollY;
        return new float[]{x, yTop, yTop + canvas.rowHeight};
    }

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
        Pos start = startPos();
        Pos end = endPos();
        List<DualDiffCanvasView.PaneLine> lines = side == SIDE_LEFT ? canvas.leftLines : canvas.rightLines;
        int[] startRows = side == SIDE_LEFT ? canvas.leftLineStartRow : canvas.rightLineStartRow;
        if (lines.isEmpty() || startRows.length < 2) return "";
        StringBuilder sb = new StringBuilder();
        for (int row = start.visualRow; row <= end.visualRow; row++) {
            if (row < 0 || row >= startRows[lines.size()]) break;
            int lineIndex = DiffCanvasMath.findLineForVisualRow(startRows, row);
            String text = lines.get(lineIndex).text;
            int sliceStart = canvas.wordWrap ? (row - startRows[lineIndex]) * canvas.charsPerLine : 0;
            int sliceEnd = Math.min(text.length(), canvas.wordWrap
                    ? sliceStart + canvas.charsPerLine : text.length());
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
                actionMode = null;
                clearSelection();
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
        List<DualDiffCanvasView.PaneLine> lines = side == SIDE_LEFT ? canvas.leftLines : canvas.rightLines;
        int[] startRows = side == SIDE_LEFT ? canvas.leftLineStartRow : canvas.rightLineStartRow;
        if (lines.isEmpty() || startRows.length < 2) return;
        int lastRow = startRows[lines.size()] - 1;
        int lastOffset = lines.get(lines.size() - 1).text.length();
        anchor = new Pos(0, 0, 0);
        focus = new Pos(lines.size() - 1, lastRow, lastOffset);
        invalidate();
    }

    /** Matches DiffSelectionOverlayView: system places the floating bar above this selection rect. */
    private void computeFloatingBarRect(@NonNull Rect outRect) {
        Pos start = startPos();
        Pos end = endPos();
        if (start == null || end == null || canvas == null) return;
        float[] a = handlePoint(start, true);
        float[] b = handlePoint(end, false);
        float contentRight = canvas.getWidth() - canvas.minimapWidth;
        float paneWidth = (contentRight - canvas.gutterWidth) * 0.5f;
        int colLeft = Math.round(side == SIDE_LEFT ? 0f : paneWidth + canvas.gutterWidth);
        int colRight = Math.round(side == SIDE_LEFT ? paneWidth : contentRight);
        int margin = Math.round(8f * getResources().getDisplayMetrics().density);
        int h = Math.max(1, getHeight());
        if (a == null || b == null) {
            outRect.set(colLeft, margin, colRight, h - margin);
            return;
        }
        int top = Math.max(margin, Math.min((int) a[1], (int) b[1]));
        int bottom = Math.min(h - margin, Math.max((int) a[2], (int) b[2]));
        outRect.set(colLeft, top, colRight, Math.max(top + 1, bottom));
    }

    public void clearSelection() {
        side = SIDE_NONE;
        anchor = null;
        focus = null;
        initialDrag = false;
        stopEdgeScroll();
        if (actionMode != null) {
            ActionMode mode = actionMode;
            actionMode = null;
            mode.finish();
        }
        invalidate();
    }

    private void copy(String text) {
        ClipboardManager cm = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && !text.isEmpty()) cm.setPrimaryClip(ClipData.newPlainText("diff_selection", text));
    }

    private void share(String text) {
        if (text.isEmpty()) return;
        Intent intent = new Intent(Intent.ACTION_SEND).setType("text/plain");
        intent.putExtra(Intent.EXTRA_TEXT, text);
        getContext().startActivity(Intent.createChooser(intent, getContext().getString(R.string.share)));
    }

    private static final class Pos implements Comparable<Pos> {
        final int lineIndex;
        final int visualRow;
        final int offset;

        Pos(int lineIndex, int visualRow, int offset) {
            this.lineIndex = lineIndex;
            this.visualRow = visualRow;
            this.offset = Math.max(0, offset);
        }

        @Override
        public int compareTo(Pos other) {
            if (visualRow != other.visualRow) return Integer.compare(visualRow, other.visualRow);
            return Integer.compare(offset, other.offset);
        }
    }
}
