/*
 *   Copyright (C) 2022 Ratul Hasan
 *
 *   This program is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU General Public License as published by
 *   the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 *
 *   This program is distributed in the hope that it will be useful,
 *   but WITHOUT ANY WARRANTY; without even the implied warranty of
 *   MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *   GNU General Public License for more details.
 *
 *   You should have received a copy of the GNU General Public License
 *   along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package io.github.ratul.topactivity.manager;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

import io.github.ratul.topactivity.App;
import io.github.ratul.topactivity.services.AccessibilityMonitoringService;
import io.github.ratul.topactivity.services.ViewNodeSnapshot;
import io.github.ratul.topactivity.ui.ViewInspectorDialog;

public class InspectOverlayManager {

    private final Context context;
    private final WindowManager windowManager;
    private InspectOverlayView overlayView;
    private ViewInspectorDialog infoDialog;
    private boolean isInspecting = false;
    private Runnable onHideListener;

    public void setOnHideListener(Runnable listener) {
        this.onHideListener = listener;
    }

    public InspectOverlayManager(Context context) {
        this.context = context;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
    }

    public void show() {
        if (overlayView != null) return;

        InspectOverlayView overlay = new InspectOverlayView(context, this);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        WindowManager.LayoutParams layoutParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        layoutParams.gravity = Gravity.CENTER;

        try {
            windowManager.addView(overlay, layoutParams);
        } catch (RuntimeException e) {
            // Missing/denied overlay permission (BadTokenException /
            // SecurityException): surface it instead of crashing or
            // leaving the user staring at a screen where nothing happens.
            isInspecting = false;
            App.showToast(context, context.getString(io.github.abdurazaaqmohammed.MPManager.R.string.inspect_unavailable));
            return;
        }
        overlayView = overlay;
        isInspecting = true;

        overlay.startDrawingViewBoxes();
    }

    public void inspectViewAt(int x, int y) {
        AccessibilityMonitoringService accessibilityService = AccessibilityMonitoringService.getInstance();
        if (accessibilityService == null) {
            App.showToast(context, context.getString(io.github.abdurazaaqmohammed.MPManager.R.string.inspect_unavailable));
            return;
        }

        ViewInspectorDialog existing = infoDialog;
        if (existing != null) {
            existing.hideWindow();

            new Handler(Looper.getMainLooper()).postDelayed(() -> doInspect(x, y, existing, 0), 20);
        } else {
            doInspect(x, y, null, 0);
        }
    }

    private void doInspect(int x, int y, ViewInspectorDialog existing, int retry) {
        AccessibilityMonitoringService accessibilityService = AccessibilityMonitoringService.getInstance();
        if (accessibilityService == null) {
            if (existing != null) existing.showWindow();
            else App.showToast(context, context.getString(io.github.abdurazaaqmohammed.MPManager.R.string.inspect_unavailable));
            return;
        }

        AccessibilityMonitoringService.FoundView found = accessibilityService.findViewAt(x, y);
        if (found == null) {
            if (existing != null) existing.showWindow();
            else App.showToast(context, context.getString(io.github.abdurazaaqmohammed.MPManager.R.string.inspect_unavailable));
            return;
        }


        String pkg = found.viewInfo.getPackageName();
        if (pkg != null && pkg.equals(context.getPackageName()) && retry < 3) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> doInspect(x, y, existing, retry + 1), 40);
            return;
        }

        if (overlayView != null) {
            overlayView.setInspectedSnapshot(found.rootSnapshot);
            overlayView.setHighlight(found.viewInfo.getBounds());
        }
        isInspecting = true;

        if (existing != null) {
            existing.updateFoundView(found);
            existing.showWindow();
        } else {
            showInspectorDialog(found);
        }
    }

    public void setHighlight(Rect bounds) {
        if (overlayView != null) overlayView.setHighlight(bounds);
    }

    public boolean hasHighlight() {
        return  (overlayView != null && overlayView.hasHighlight);
    }

    public void clearHighlight() {
        if (overlayView != null) overlayView.clearHighlight();
    }

    public void setInfoDialog(ViewInspectorDialog dialog) {
        this.infoDialog = dialog;
    }

    public void hide() {
        if (infoDialog != null) {
            infoDialog.hideWindow();
            infoDialog = null;
        }
        isInspecting = false;
        if (overlayView != null) {
            overlayView.stopDrawingViewBoxes();
            try {
                windowManager.removeView(overlayView);
            } catch (IllegalArgumentException ignored) {
                // View was never attached (failed addView) or already removed.
            }
            overlayView = null;
        }
        if (onHideListener != null) {
            onHideListener.run();
        }
    }

    public boolean isShowing() {
        return isInspecting;
    }

    private void showInspectorDialog(AccessibilityMonitoringService.FoundView found) {
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                new ViewInspectorDialog(App.getInstance(), found, this).show();
            } catch (RuntimeException e) {
                App.showToast(context, context.getString(io.github.abdurazaaqmohammed.MPManager.R.string.inspect_unavailable));
            }
        });
    }

    public boolean isInspecting() {
        return isInspecting;
    }

    static class ViewBox {
        final Rect bounds;
        final String className;
        final String resourceId;
        /** Short label (class name without package/nesting), computed once at collect time. */
        final String label;
        /** Measured label width, computed once at collect time (not per frame). */
        final float labelWidth;

        ViewBox(Rect bounds, String className, String resourceId, String label, float labelWidth) {
            this.bounds = bounds;
            this.className = className;
            this.resourceId = resourceId;
            this.label = label;
            this.labelWidth = labelWidth;
        }
    }

    static class InspectOverlayView extends FrameLayout {

        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint textBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private List<ViewBox> viewBoxes = new ArrayList<>();
        private boolean isDrawing = false;
        private final Runnable drawRunnable = this::drawViewBoxes;
        // Cache keys for the last collected boxes: a snapshot identity for
        // the inspected-tree mode, or (service instance, contentVersion)
        // for the live mode. Polling then only re-walks the accessibility
        // tree when the window actually changed.
        private ViewNodeSnapshot lastCollectedSnapshot;
        private AccessibilityMonitoringService lastCollectedService;
        private long lastCollectedVersion = -1;
        private int insetTop = 0;
        private int insetBottom = 0;
        private final InspectOverlayManager manager;

        private ViewNodeSnapshot inspectedSnapshot;
        private Rect highlightBounds;
        private boolean hasHighlight = false;

        InspectOverlayView(Context context, InspectOverlayManager manager) {
            super(context);
            this.manager = manager;

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setColor(Color.GREEN);

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(Color.TRANSPARENT);

            textPaint.setColor(Color.WHITE);
            textPaint.setTextSize(12f);
            textPaint.setFakeBoldText(false);

            textBgPaint.setColor(Color.argb(180, 0, 0, 0));

            highlightPaint.setStyle(Paint.Style.STROKE);
            highlightPaint.setStrokeWidth(4f);
            highlightPaint.setColor(Color.YELLOW);

            setBackgroundColor(Color.TRANSPARENT);

            int resourceId = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (resourceId > 0) {
                insetTop = context.getResources().getDimensionPixelSize(resourceId);
            }

            int navResourceId = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
            if (navResourceId > 0) {
                insetBottom = context.getResources().getDimensionPixelSize(navResourceId);
            }
        }

        void setInspectedSnapshot(ViewNodeSnapshot snapshot) {
            this.inspectedSnapshot = snapshot;
            this.lastCollectedSnapshot = null;
        }

        void setHighlight(Rect bounds) {
            Rect adjusted = new Rect(bounds);
            if (Build.VERSION.SDK_INT > 32) {
                adjusted.top -= insetTop;
                adjusted.bottom -= insetTop;
            }
            this.highlightBounds = adjusted;
            this.hasHighlight = true;
            invalidate();
        }

        void clearHighlight() {
            this.hasHighlight = false;
            this.highlightBounds = null;
            invalidate();
        }

        void startDrawingViewBoxes() {
            isDrawing = true;
            drawViewBoxes();
        }

        void stopDrawingViewBoxes() {
            isDrawing = false;
            removeCallbacks(drawRunnable);
            viewBoxes = new ArrayList<>();
            lastCollectedSnapshot = null;
            lastCollectedService = null;
            lastCollectedVersion = -1;
            invalidate();
        }

        /**
         * Polls for tree changes. Walking the accessibility tree costs a
         * Binder call per node property, so when nothing changed this is
         * now just an identity/version comparison: the inspected snapshot
         * is static by definition, and the live tree is only re-walked when
         * the service's contentVersion moved (window/content changed) or
         * the service instance changed.
         */
        private void drawViewBoxes() {
            if (!isDrawing) return;

            List<ViewBox> newBoxes;
            if (inspectedSnapshot != null) {
                if (inspectedSnapshot == lastCollectedSnapshot) {
                    postDelayed(drawRunnable, 500);
                    return;
                }
                newBoxes = collectViewBoxes(inspectedSnapshot);
                lastCollectedSnapshot = inspectedSnapshot;
                lastCollectedService = null;
                lastCollectedVersion = -1;
            } else {
                AccessibilityMonitoringService accessibilityService = AccessibilityMonitoringService.getInstance();
                if (accessibilityService == null) {
                    lastCollectedService = null;
                    postDelayed(drawRunnable, 500);
                    return;
                }
                long version = accessibilityService.getContentVersion();
                if (accessibilityService == lastCollectedService
                        && version == lastCollectedVersion) {
                    postDelayed(drawRunnable, 500);
                    return;
                }
                AccessibilityNodeInfo root = accessibilityService.getRootInActiveWindow();
                if (root == null) {
                    postDelayed(drawRunnable, 500);
                    return;
                }
                // collectViewBoxes recycles every child it visits; only the
                // root (owned by the caller) remains to recycle here. The
                // old code additionally re-fetched and re-recycled the
                // whole subtree via recycleSubtree for no benefit.
                newBoxes = collectViewBoxes(root);
                root.recycle();
                lastCollectedService = accessibilityService;
                lastCollectedVersion = version;
                lastCollectedSnapshot = null;
            }

            viewBoxes = newBoxes;
            invalidate();
            postDelayed(drawRunnable, 500);
        }

        private ViewBox newViewBox(Rect bounds, String className, String resourceId) {
            String label = className == null ? "Unknown" : className;
            int lastDot = label.lastIndexOf('.');
            if (lastDot >= 0) label = label.substring(lastDot + 1);
            int lastDollar = label.lastIndexOf('$');
            if (lastDollar >= 0) label = label.substring(lastDollar + 1);
            return new ViewBox(bounds, className, resourceId, label, textPaint.measureText(label));
        }

        private List<ViewBox> collectViewBoxes(ViewNodeSnapshot node) {
            List<ViewBox> boxes = new ArrayList<>();

            Rect adjustedBounds = new Rect(node.bounds);
            if (Build.VERSION.SDK_INT > 32) {
                // I got no idea what is real cause of this problem this is what work in my android 13 device
                // I checked no problem in android 12 emulator or android 10 phone
                adjustedBounds.top -= insetTop;
                adjustedBounds.bottom -= insetTop;
            }

            if (adjustedBounds.width() > 0 && adjustedBounds.height() > 0) {
                boxes.add(newViewBox(adjustedBounds, node.className, node.resourceId));
            }

            for (ViewNodeSnapshot child : node.children) {
                boxes.addAll(collectViewBoxes(child));
            }

            return boxes;
        }

        private List<ViewBox> collectViewBoxes(AccessibilityNodeInfo node) {
            List<ViewBox> boxes = new ArrayList<>();
            Rect bounds = new Rect();
            node.getBoundsInScreen(bounds);

            Rect adjustedBounds = new Rect(bounds);
            if (Build.VERSION.SDK_INT > 32) {
                adjustedBounds.top -= insetTop;
                adjustedBounds.bottom -= insetTop;
            }

            if (adjustedBounds.width() > 0 && adjustedBounds.height() > 0) {
                boxes.add(newViewBox(
                        adjustedBounds,
                        node.getClassName() != null ? node.getClassName().toString() : "Unknown",
                        node.getViewIdResourceName()));
            }

            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child == null) continue;
                boxes.addAll(collectViewBoxes(child));
                child.recycle();
            }

            return boxes;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!manager.isInspecting()) return false;

            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_CANCEL:
                    return true;
                case MotionEvent.ACTION_UP:
                    int x = (int) event.getRawX();
                    int y = (int) event.getRawY();
                    manager.inspectViewAt(x, y);
                    return true;
            }
            return super.onTouchEvent(event);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            for (ViewBox box : viewBoxes) {
                Rect b = box.bounds;

                boolean isSelected = hasHighlight && highlightBounds != null
                        && b.left == highlightBounds.left && b.top == highlightBounds.top
                        && b.right == highlightBounds.right && b.bottom == highlightBounds.bottom;

                if (hasHighlight && !isSelected) {
                    paint.setAlpha(60);
                    textPaint.setAlpha(60);
                    textBgPaint.setAlpha(60);
                } else {
                    paint.setAlpha(255);
                    textPaint.setAlpha(255);
                    textBgPaint.setAlpha(180);
                }

                canvas.drawRect(b.left, b.top, b.right, b.bottom, fillPaint);
                canvas.drawRect(b.left, b.top, b.right, b.bottom, paint);

                float textX = b.left + 4f;
                float textY = b.top - 4f;

                canvas.drawRect(
                        textX - 2f, textY - textPaint.getTextSize() - 2f,
                        textX + box.labelWidth + 4f, textY + 2f,
                        textBgPaint
                );

                canvas.drawText(box.label, textX, textY, textPaint);

                if (isSelected) {
                    canvas.drawRect(b.left, b.top, b.right, b.bottom, highlightPaint);
                }
            }
        }
    }
}
