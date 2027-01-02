package io.github.abdu.ui.editor.diff;

import android.graphics.Rect;
import android.os.Build;
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;

import androidx.annotation.NonNull;

import io.github.abdurazaaqmohammed.MPManager.R;

// DiffSelectionOverlayView Floating ActionMode bar: lifecycle, content rect, hide/reveal. Bodies move verbatim from DiffSelectionOverlayView.
public final class DiffSelectionOverlayActionModeOps {

    private DiffSelectionOverlayActionModeOps() {
    }

    static void ensureFloatingActionMode(DiffSelectionOverlayView host) {
        if (host.activeActionMode != null) return;
        ActionMode.Callback2 callback = new ActionMode.Callback2() {
            @Override
            public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                menu.add(0, android.R.id.selectAll, 0, android.R.string.selectAll)
                        .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                menu.add(0, android.R.id.copy, 1, android.R.string.copy)
                        .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                menu.add(0, host.MENU_SHARE_ID, 2, R.string.share)
                        .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
                return true;
            }

            @Override
            public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
                return false;
            }

            @Override
            public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                if (host.host == null || !host.selection.isActive()) {
                    mode.finish();
                    return true;
                }
                int id = item.getItemId();
                if (id == android.R.id.selectAll) {
                    if (host.selection.selectAll(host.host, host.selection.getActiveSide())) {
                        host.host.refreshVisibleSelection();
                        host.invalidate();
                        mode.invalidateContentRect();
                    }
                    return true;
                }
                if (id == android.R.id.copy) {
                    String text = host.selection.extractSelectedText(host.host);
                    if (!text.isEmpty()) host.host.onCopySelected(text);
                    host.clearSelection();
                    return true;
                }
                if (id == host.MENU_SHARE_ID) {
                    String text = host.selection.extractSelectedText(host.host);
                    if (!text.isEmpty()) host.host.onShareSelected(text);
                    host.clearSelection();
                    return true;
                }
                return false;
            }

            @Override
            public void onDestroyActionMode(ActionMode mode) {
                if (host.activeActionMode == mode) {
                    host.activeActionMode = null;
                    host.clearSelection();
                }
            }

            @Override
            public void onGetContentRect(ActionMode mode, View view, Rect outRect) {
                computeFloatingBarRect(host, outRect);
            }
        };
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            host.activeActionMode = host.startActionMode(callback, ActionMode.TYPE_FLOATING);
        } else {
            host.activeActionMode = host.startActionMode(callback);
        }
    }

    static void computeFloatingBarRect(DiffSelectionOverlayView host, @NonNull Rect outRect) {
        host.updateHandleCoordinates();
        int colLeft = host.cachedColLeft >= 0 ? host.cachedColLeft : 0;
        int colRight = host.cachedColRight > colLeft ? host.cachedColRight : host.getWidth();
        int h = Math.max(1, host.getHeight());
        int margin = Math.round(8f * host.getResources().getDisplayMetrics().density);

        if (host.startHandleVisible && host.endHandleVisible) {
            int left = Math.round(Math.min(host.startTipX, host.endTipX));
            int right = Math.round(Math.max(host.startTipX, host.endTipX));
            if (Math.abs(host.startLineTop - host.endLineTop) >= 4f) {
                left = colLeft;
                right = colRight;
            }
            int top = Math.max(margin, Math.round(host.startLineTop));
            int bottom = Math.min(h - margin, Math.round(host.endLineBottom));
            outRect.set(Math.max(colLeft, left), top, Math.min(colRight, Math.max(left + 1, right)),
                    Math.max(top + 1, bottom));
        } else if (host.startHandleVisible) {
            int top = Math.max(margin, Math.round(host.startLineTop));
            outRect.set(colLeft, top, colRight, Math.max(top + 1, h - margin));
        } else if (host.endHandleVisible) {
            int bottom = Math.min(h - margin, Math.round(host.endLineBottom));
            outRect.set(colLeft, margin, colRight, Math.max(margin + 1, bottom));
        } else {
            outRect.set(colLeft, margin, colRight, Math.max(margin + 1, h - margin));
        }
        host.lastContentRect.set(outRect);
    }

    public static void hideActionModeTemporarily(DiffSelectionOverlayView host, long durationMs) {
        if (host.activeActionMode != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            host.activeActionMode.hide(durationMs);
        }
    }

    public static void revealActionMode(DiffSelectionOverlayView host) {
        if (host.activeActionMode == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            host.activeActionMode.hide(0);
            host.activeActionMode.invalidateContentRect();
        }
    }
}