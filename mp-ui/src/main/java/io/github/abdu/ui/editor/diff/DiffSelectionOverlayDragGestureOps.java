package io.github.abdu.ui.editor.diff;

import android.view.ActionMode;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import io.github.abdu.ui.common.util.Haptics;

// DiffSelectionOverlayView Long-press selection start and handle drag geometry. Bodies move verbatim from DiffSelectionOverlayView.
public final class DiffSelectionOverlayDragGestureOps {

    private DiffSelectionOverlayDragGestureOps() {
    }

    static void beginLongPressSelection(DiffSelectionOverlayView host, @NonNull MotionEvent e) {
        if (host.gestureCancelled || host.recyclerView == null || host.host == null || host.host.getRowCount() == 0) return;
        if (host.recyclerView.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) return;

        View child = host.findChildNearY(e.getY());
        if (child == null) return;
        RecyclerView.ViewHolder holder = host.recyclerView.getChildViewHolder(child);
        int row = holder.getBindingAdapterPosition();
        if (row == RecyclerView.NO_POSITION) return;

        int side = host.host.detectSideAt(holder, e.getX());
        int subLine = host.host.detectSubLineAt(holder, side, e.getY());
        if (side == DiffColumnSelection.SIDE_NONE) return;

        int targetRow = row;
        int targetSub = subLine;
        DiffColumnSelection.Pos anchorPos;
        DiffColumnSelection.Pos focusPos;

        if (!host.host.isLineAvailable(targetRow, side, targetSub)
                || host.host.getLineText(targetRow, side, targetSub).isEmpty()) {
            int[] nearest = findNearestAvailableLine(host, side, targetRow, targetSub);
            if (nearest == null) return;
            targetRow = nearest[0];
            targetSub = nearest[1];
            String text = host.host.getLineText(targetRow, side, targetSub);
            int[] bounds = DiffColumnSelection.expandWordBounds(text, 0);
            anchorPos = new DiffColumnSelection.Pos(targetRow, targetSub, bounds[0]);
            focusPos = new DiffColumnSelection.Pos(targetRow, targetSub, bounds[1]);
        } else {
            TextView tv = host.host.findRowTextView(holder, side, targetSub);
            String text = host.host.getLineText(targetRow, side, targetSub);
            int offset = host.computeOffsetInTextView(tv, e.getX(), e.getY());
            int[] bounds = DiffColumnSelection.expandWordBounds(text, offset);
            anchorPos = new DiffColumnSelection.Pos(targetRow, targetSub, bounds[0]);
            focusPos = new DiffColumnSelection.Pos(targetRow, targetSub, bounds[1]);
        }

        if (host.activeActionMode != null) {
            ActionMode prev = host.activeActionMode;
            host.activeActionMode = null;
            prev.finish();
        }
        host.cachedColLeft = -1;
        host.cachedColRight = -1;
        host.updateCachedColumnBounds(holder, side, targetSub);

        host.selection.setSelection(side, anchorPos, focusPos);
        host.dragMode = DiffSelectionOverlayView.DRAG_LONG_PRESS;
        host.dragOffsetY = 0f;
        host.lastDragX = e.getX();
        host.lastDragY = e.getY();
        if (host.recyclerView.getParent() != null) {
            host.recyclerView.getParent().requestDisallowInterceptTouchEvent(true);
        }
        Haptics.perform(host.recyclerView, Haptics.Event.LONG_PRESS);
        host.host.refreshVisibleSelection();
        host.invalidate();
    }

    @Nullable
    static int[] findNearestAvailableLine(DiffSelectionOverlayView host, int side, int originRow, int originSub) {
        int count = host.host.getRowCount();
        int maxSub = host.host.isUnifiedMode() ? 2 : 1;
        for (int delta = 0; delta < count; delta++) {
            int up = originRow - delta;
            if (up >= 0) {
                for (int s = maxSub - 1; s >= 0; s--) {
                    if (host.host.isLineAvailable(up, side, s) && !host.host.getLineText(up, side, s).isEmpty()) {
                        return new int[]{up, s};
                    }
                }
            }
            if (delta > 0) {
                int down = originRow + delta;
                if (down < count) {
                    for (int s = 0; s < maxSub; s++) {
                        if (host.host.isLineAvailable(down, side, s) && !host.host.getLineText(down, side, s).isEmpty()) {
                            return new int[]{down, s};
                        }
                    }
                }
            }
        }
        return null;
    }

    static int hitTestHandles(DiffSelectionOverlayView host, float x, float y) {
        float startDist = Float.MAX_VALUE;
        if (host.startHandleVisible) {
            float dx = x - host.startTouchCenterX;
            float dy = y - host.startTouchCenterY;
            startDist = dx * dx + dy * dy;
        }
        float endDist = Float.MAX_VALUE;
        if (host.endHandleVisible) {
            float dx = x - host.endTouchCenterX;
            float dy = y - host.endTouchCenterY;
            endDist = dx * dx + dy * dy;
        }
        boolean hitStart = startDist <= host.handleTouchRadiusSq;
        boolean hitEnd = endDist <= host.handleTouchRadiusSq;
        if (hitStart && hitEnd) return startDist <= endDist ? DiffSelectionOverlayView.DRAG_START : DiffSelectionOverlayView.DRAG_END;
        if (hitStart) return DiffSelectionOverlayView.DRAG_START;
        if (hitEnd) return DiffSelectionOverlayView.DRAG_END;
        return DiffSelectionOverlayView.DRAG_NONE;
    }

    static void updateDragPosition(DiffSelectionOverlayView host, float xInOverlay, float targetLineY) {
        if (!host.selection.isActive() || host.recyclerView == null || host.host == null) return;
        int side = host.selection.getActiveSide();

        View child = host.findChildNearY(targetLineY);
        if (child == null) return;
        RecyclerView.ViewHolder holder = host.recyclerView.getChildViewHolder(child);
        int row = holder.getBindingAdapterPosition();
        if (row == RecyclerView.NO_POSITION) return;

        int subLine = host.host.detectSubLineAt(holder, side, targetLineY);
        TextView tv = host.host.findRowTextView(holder, side, subLine);
        if (tv == null) return;

        host.updateCachedColumnBounds(holder, side, subLine);

        int offset;
        if (!host.host.isLineAvailable(row, side, subLine)) {
            // Crossing a synthetic diff filler row: map boundary linearly cleanly.
            offset = 0;
        } else {
            offset = host.computeOffsetInTextView(tv, xInOverlay, targetLineY);
        }
        DiffColumnSelection.Pos targetPos = new DiffColumnSelection.Pos(row, subLine, offset);

        if (host.dragMode == DiffSelectionOverlayView.DRAG_LONG_PRESS) {
            boolean crossed = host.selection.moveBoundary(false, targetPos);
            if (crossed) {
                host.dragMode = DiffSelectionOverlayView.DRAG_START;
            }
        } else {
            boolean movingStart = (host.dragMode == DiffSelectionOverlayView.DRAG_START);
            boolean crossed = host.selection.moveBoundary(movingStart, targetPos);
            if (crossed) {
                host.dragMode = movingStart ? DiffSelectionOverlayView.DRAG_END : DiffSelectionOverlayView.DRAG_START;
            }
        }
        host.host.refreshVisibleSelection();
        host.invalidate();
    }
}