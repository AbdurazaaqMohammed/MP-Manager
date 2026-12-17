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
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.ratul.topactivity.App;
import io.github.ratul.topactivity.analysis.UiBounds;
import io.github.ratul.topactivity.analysis.UiHitTester;
import io.github.ratul.topactivity.analysis.UiNode;
import io.github.ratul.topactivity.analysis.UiSnapshot;
import io.github.ratul.topactivity.analysis.UiText;
import io.github.ratul.topactivity.services.AccessibilityMonitoringService;
import io.github.ratul.topactivity.ui.UiAnalysisPanel;

public class InspectOverlayManager {

    private static final long POLL_INTERVAL_MS = 400L;

    private final Context context;
    private final WindowManager windowManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable pollRunnable = this::pollLive;

    private InspectOverlayView overlayView;
    private UiAnalysisPanel panel;
    private boolean isInspecting;
    private boolean panelOpen;
    private Runnable onHideListener;

    private ExecutorService captureExecutor;
    private int captureToken;
    private boolean captureInFlight;
    private long lastObservedVersion = -1;

    private UiSnapshot liveSnapshot;
    private AccessibilityMonitoringService snapshotService;
    private long snapshotVersion = -1;
    private int selectedIndex = -1;
    private List<UiNode> hitCandidates = Collections.emptyList();
    private int candidatePos;
    private int[] pendingTap;

    public void setOnHideListener(Runnable listener) {
        this.onHideListener = listener;
    }

    public InspectOverlayManager(Context context) {
        this.context = context;
        this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
    }

    public void show() {
        if (overlayView != null) return;
        captureToken++;
        captureInFlight = false;
        lastObservedVersion = -1;
        pendingTap = null;
        liveSnapshot = null;
        snapshotService = null;
        snapshotVersion = -1;
        selectedIndex = -1;
        hitCandidates = Collections.emptyList();
        candidatePos = 0;
        panelOpen = false;
        panel = null;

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
            // Surface missing overlay permission instead of crashing.
            isInspecting = false;
            App.showToast(context, context.getString(R.string.inspect_unavailable));
            return;
        }
        overlayView = overlay;
        isInspecting = true;
        captureExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "ui-analysis-capture");
            thread.setDaemon(true);
            return thread;
        });
        overlay.startDrawing();
        mainHandler.post(pollRunnable);
    }

    public void inspectViewAt(int x, int y) {
        if (!isInspecting) return;
        AccessibilityMonitoringService service = AccessibilityMonitoringService.getInstance();
        if (service == null) {
            feedback(context.getString(R.string.inspect_unavailable));
            return;
        }
        if (panelOpen) {
            if (liveSnapshot != null) processTapWithSnapshot(x, y, liveSnapshot);
            else {
                pendingTap = new int[]{x, y};
                startCapture();
            }
            return;
        }
        if (liveSnapshot != null && service == snapshotService
                && service.getContentVersion() == snapshotVersion) {
            processTapWithSnapshot(x, y, liveSnapshot);
        } else {
            pendingTap = new int[]{x, y};
            if (!captureInFlight) startCapture();
        }
    }

    public void requestRefresh() {
        if (!panelOpen || panel == null) return;
        AccessibilityMonitoringService service = AccessibilityMonitoringService.getInstance();
        if (service == null) {
            panel.showFeedback(context.getString(R.string.inspect_unavailable));
            return;
        }
        panel.setCapturing(true);
        if (!captureInFlight) startCapture();
    }

    public void onPanelNodeSelected(UiNode node) {
        if (!panelOpen || node == null) return;
        selectedIndex = node.index;
        hitCandidates = Collections.emptyList();
        candidatePos = 0;
        if (overlayView != null) overlayView.setSelectedNodeIndex(selectedIndex);
    }

    public void cycleOverlappingCandidates() {
        if (!panelOpen || panel == null || liveSnapshot == null || hitCandidates.size() <= 1) return;
        candidatePos = (candidatePos + 1) % hitCandidates.size();
        selectedIndex = hitCandidates.get(candidatePos).index;
        if (overlayView != null) overlayView.setSelectedNodeIndex(selectedIndex);
        panel.updateSelection(liveSnapshot, selectedIndex, hitCandidates, candidatePos);
    }

    public void onPanelMinimize() {
        if (!panelOpen) return;
        UiAnalysisPanel oldPanel = panel;
        panel = null;
        panelOpen = false;
        hitCandidates = Collections.emptyList();
        candidatePos = 0;
        selectedIndex = -1;
        if (oldPanel != null) oldPanel.dismissWindow();
        if (overlayView != null) overlayView.setSelectedNodeIndex(-1);
        maybeStartLiveCapture(true);
    }

    public void onPanelDone() {
        hide();
    }

    private void processTapWithSnapshot(int x, int y, UiSnapshot snapshot) {
        if (snapshot == null) return;
        List<UiNode> candidates = UiHitTester.findCandidates(snapshot, x, y);
        if (candidates.isEmpty()) {
            feedback(context.getString(R.string.ui_analysis_no_node_at_point));
            return;
        }
        hitCandidates = candidates;
        candidatePos = 0;
        selectedIndex = candidates.get(0).index;
        if (overlayView != null) overlayView.setSnapshot(snapshot, selectedIndex);
        if (panelOpen && panel != null) {
            panel.updateSelection(snapshot, selectedIndex, hitCandidates, candidatePos);
        } else {
            openPanel(snapshot, selectedIndex, hitCandidates, candidatePos);
        }
    }

    private void openPanel(UiSnapshot snapshot, int index, List<UiNode> candidates, int pos) {
        UiAnalysisPanel newPanel = null;
        try {
            newPanel = new UiAnalysisPanel(context, this);
            panel = newPanel;
            panelOpen = true;
            newPanel.show(snapshot, index, candidates, pos);
        } catch (RuntimeException e) {
            if (newPanel != null) newPanel.dismissWindow();
            panel = null;
            panelOpen = false;
            feedback(context.getString(R.string.inspect_unavailable));
        }
    }

    private void pollLive() {
        if (!isInspecting || overlayView == null) return;
        maybeStartLiveCapture(false);
        mainHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
    }

    private void maybeStartLiveCapture(boolean immediate) {
        if (!isInspecting || panelOpen || captureInFlight) return;
        AccessibilityMonitoringService service = AccessibilityMonitoringService.getInstance();
        if (service == null) return;
        long version = service.getContentVersion();
        if (liveSnapshot == null || service != snapshotService) {
            lastObservedVersion = version;
            startCapture();
            return;
        }
        if (version == snapshotVersion) {
            lastObservedVersion = version;
            return;
        }
        if (!immediate && version != lastObservedVersion) {
            lastObservedVersion = version;
            return;
        }
        lastObservedVersion = version;
        startCapture();
    }

    private void startCapture() {
        if (!isInspecting || captureInFlight) return;
        AccessibilityMonitoringService service = AccessibilityMonitoringService.getInstance();
        if (service == null) {
            handleCaptureFailure();
            return;
        }
        if (captureExecutor == null || captureExecutor.isShutdown()) {
            handleCaptureFailure();
            return;
        }
        captureInFlight = true;
        lastObservedVersion = service.getContentVersion();
        final int token = ++captureToken;
        try {
            captureExecutor.execute(() -> {
                UiSnapshot captured = null;
                try {
                    if (service == AccessibilityMonitoringService.getInstance()) {
                        captured = service.captureUiSnapshot();
                    }
                } catch (RuntimeException ignored) {
                }
                final UiSnapshot result = captured;
                mainHandler.post(() -> finishCapture(token, service, result));
            });
        } catch (RuntimeException e) {
            captureInFlight = false;
            handleCaptureFailure();
        }
    }

    private void handleCaptureFailure() {
        if (panelOpen && panel != null) {
            panel.setCapturing(false);
            panel.showFeedback(context.getString(R.string.ui_analysis_capture_failed));
        } else if (pendingTap != null) {
            pendingTap = null;
            feedback(context.getString(R.string.ui_analysis_capture_failed));
        }
    }

    private void finishCapture(int token, AccessibilityMonitoringService service, UiSnapshot result) {
        if (token != captureToken) return;
        captureInFlight = false;
        if (!isInspecting || overlayView == null) return;
        if (result == null) {
            handleCaptureFailure();
            return;
        }
        int refreshedSelection = panelOpen && panel != null
                ? resolveRefreshSelection(result) : -1;
        liveSnapshot = result;
        snapshotService = service;
        snapshotVersion = result.contentVersion;
        int[] tap = pendingTap;
        pendingTap = null;

        if (panelOpen && panel != null) {
            selectedIndex = refreshedSelection;
            hitCandidates = Collections.emptyList();
            candidatePos = 0;
            overlayView.setSnapshot(result, selectedIndex);
            panel.updateSnapshot(result, selectedIndex);
        } else if (tap != null) {
            processTapWithSnapshot(tap[0], tap[1], result);
        } else {
            overlayView.setSnapshot(result, -1);
        }
    }

    private int resolveRefreshSelection(UiSnapshot newSnapshot) {
        if (newSnapshot == null) return 0;
        UiNode oldNode = liveSnapshot == null ? null : liveSnapshot.nodeAt(selectedIndex);
        UiNode node = oldNode == null ? null : newSnapshot.navigate(oldNode.path);
        return node != null ? node.index : 0;
    }

    private void feedback(String message) {
        if (panelOpen && panel != null && panel.isShowing()) {
            panel.showFeedback(message);
        } else {
            App.showToast(context, message);
        }
    }

    public void setHighlight(Rect bounds) {
        if (overlayView != null) overlayView.setLegacyHighlight(bounds);
    }

    public boolean hasHighlight() {
        return overlayView != null && overlayView.hasLegacyHighlight();
    }

    public void clearHighlight() {
        if (overlayView != null) overlayView.clearLegacyHighlight();
    }

    public void hide() {
        isInspecting = false;
        panelOpen = false;
        pendingTap = null;
        mainHandler.removeCallbacks(pollRunnable);
        captureToken++;
        captureInFlight = false;
        UiAnalysisPanel oldPanel = panel;
        panel = null;
        if (oldPanel != null) oldPanel.dismissWindow();
        if (captureExecutor != null) {
            captureExecutor.shutdownNow();
            captureExecutor = null;
        }
        hitCandidates = Collections.emptyList();
        candidatePos = 0;
        selectedIndex = -1;
        liveSnapshot = null;
        snapshotService = null;
        snapshotVersion = -1;
        if (overlayView != null) {
            overlayView.stopDrawing();
            try {
                windowManager.removeView(overlayView);
            } catch (IllegalArgumentException ignored) {
                // Ignore a view that is not attached.
            }
            overlayView = null;
        }
        if (onHideListener != null) onHideListener.run();
    }

    public boolean isShowing() {
        return isInspecting;
    }

    public boolean isInspecting() {
        return isInspecting;
    }

    static final class ViewBox {
        final int nodeIndex;
        final Rect bounds;
        final String className;
        String label;
        float labelWidth;

        ViewBox(int nodeIndex, Rect bounds, String className, String label,
                float labelWidth) {
            this.nodeIndex = nodeIndex;
            this.bounds = bounds;
            this.className = className;
            this.label = label;
            this.labelWidth = labelWidth;
        }
    }

    static final class InspectOverlayView extends FrameLayout {

        // Use annotation colors with high contrast over arbitrary app content.
        private static final int COLOR_BOX = 0xFF00E5FF;
        private static final int COLOR_SELECTED = 0xFFFFC400;
        private static final int COLOR_LABEL_BG = 0xCC000000;
        private static final int COLOR_LABEL_TEXT = 0xFFFFFFFF;

        final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint textBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint highlightFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final InspectOverlayManager manager;
        private final int insetTop;
        private final float density;
        private List<ViewBox> viewBoxes = Collections.emptyList();
        private UiSnapshot snapshot;
        private int selectedNodeIndex = -1;
        private boolean drawing;
        private Rect legacyHighlightBounds;
        private boolean legacyHighlight;

        InspectOverlayView(Context context, InspectOverlayManager manager) {
            super(context);
            this.manager = manager;
            density = context.getResources().getDisplayMetrics().density;
            float scaled = density <= 0f ? 1f : density;

            boxPaint.setStyle(Paint.Style.STROKE);
            boxPaint.setStrokeWidth(1.5f * scaled);
            boxPaint.setColor(COLOR_BOX);

            textPaint.setColor(COLOR_LABEL_TEXT);
            textPaint.setTextSize(10f * scaled);
            textPaint.setFakeBoldText(false);

            textBgPaint.setColor(COLOR_LABEL_BG);

            highlightPaint.setStyle(Paint.Style.STROKE);
            highlightPaint.setStrokeWidth(3f * scaled);
            highlightPaint.setColor(COLOR_SELECTED);

            highlightFillPaint.setStyle(Paint.Style.FILL);
            highlightFillPaint.setColor(COLOR_SELECTED);
            highlightFillPaint.setAlpha(56);

            setBackgroundColor(Color.TRANSPARENT);

            int resourceId = context.getResources().getIdentifier(
                    "status_bar_height", "dimen", "android");
            if (resourceId > 0) {
                insetTop = context.getResources().getDimensionPixelSize(resourceId);
            } else {
                insetTop = 0;
            }
        }

        void startDrawing() {
            drawing = true;
            invalidate();
        }

        void stopDrawing() {
            drawing = false;
            snapshot = null;
            viewBoxes = Collections.emptyList();
            selectedNodeIndex = -1;
            legacyHighlight = false;
            legacyHighlightBounds = null;
            invalidate();
        }

        void setSnapshot(UiSnapshot snapshot, int selectedNodeIndex) {
            if (this.snapshot == snapshot) {
                setSelectedNodeIndex(selectedNodeIndex);
                return;
            }
            this.snapshot = snapshot;
            this.selectedNodeIndex = selectedNodeIndex;
            rebuildBoxes();
            invalidate();
        }

        void setSelectedNodeIndex(int nodeIndex) {
            if (selectedNodeIndex == nodeIndex) return;
            selectedNodeIndex = nodeIndex;
            if (nodeIndex >= 0) {
                for (ViewBox box : viewBoxes) {
                    if (box.nodeIndex == nodeIndex && box.label == null) {
                        box.label = labelFor(box.className);
                        box.labelWidth = textPaint.measureText(box.label);
                        break;
                    }
                }
            }
            invalidate();
        }

        void setLegacyHighlight(Rect bounds) {
            if (bounds == null) {
                clearLegacyHighlight();
                return;
            }
            Rect adjusted = new Rect(bounds);
            if (Build.VERSION.SDK_INT > 32) {
                // Android 13 and later start overlay window coordinates below the status bar.
                adjusted.top -= insetTop;
                adjusted.bottom -= insetTop;
            }
            legacyHighlightBounds = adjusted;
            legacyHighlight = true;
            invalidate();
        }

        boolean hasLegacyHighlight() {
            return legacyHighlight;
        }

        void clearLegacyHighlight() {
            legacyHighlight = false;
            legacyHighlightBounds = null;
            invalidate();
        }

        private void rebuildBoxes() {
            if (!drawing || snapshot == null) {
                viewBoxes = Collections.emptyList();
                return;
            }
            List<ViewBox> boxes = new ArrayList<>(Math.min(snapshot.nodeCount(), 2048));
            for (UiNode node : snapshot.nodes()) {
                if (!node.visibleToUser) continue;
                UiBounds bounds = node.bounds;
                if (bounds.isEmpty()) continue;
                Rect adjusted = new Rect(bounds.left, bounds.top, bounds.right, bounds.bottom);
                if (Build.VERSION.SDK_INT > 32) {
                    // Android 13 and later start overlay window coordinates below the status bar.
                    adjusted.top -= insetTop;
                    adjusted.bottom -= insetTop;
                }
                if (adjusted.width() <= 0 || adjusted.height() <= 0) continue;
                String label = null;
                float labelWidth = 0f;
                if (node.index == selectedNodeIndex) {
                    label = labelFor(node.className);
                    labelWidth = textPaint.measureText(label);
                }
                boxes.add(new ViewBox(node.index, adjusted, node.className, label, labelWidth));
            }
            viewBoxes = boxes;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!manager.isInspecting()) return false;
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_CANCEL:
                    return true;
                case MotionEvent.ACTION_UP:
                    int x = (int) event.getRawX();
                    int y = (int) event.getRawY();
                    manager.inspectViewAt(x, y);
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            ViewBox selectedBox = null;
            if (selectedNodeIndex >= 0) {
                for (ViewBox box : viewBoxes) {
                    if (box.nodeIndex == selectedNodeIndex) {
                        selectedBox = box;
                        break;
                    }
                }
            }
            boolean hasSelection = selectedBox != null;
            boxPaint.setAlpha(hasSelection ? 80 : 180);
            for (ViewBox box : viewBoxes) {
                if (box == selectedBox) continue;
                Rect b = box.bounds;
                canvas.drawRect(b.left, b.top, b.right, b.bottom, boxPaint);
            }
            if (selectedBox != null) {
                Rect b = selectedBox.bounds;
                canvas.drawRect(b.left, b.top, b.right, b.bottom, highlightFillPaint);
                canvas.drawRect(b.left, b.top, b.right, b.bottom, highlightPaint);
                drawLabel(canvas, selectedBox, 255);
            }
            if (legacyHighlight && legacyHighlightBounds != null) {
                canvas.drawRect(legacyHighlightBounds, highlightPaint);
            }
        }

        private String labelFor(String className) {
            String shortName = UiText.shortClassName(className);
            if (!shortName.isEmpty()) return shortName;
            return getContext().getString(android.R.string.unknownName);
        }

        private void drawLabel(Canvas canvas, ViewBox box, int alpha) {
            if (box.label == null) return;
            Rect b = box.bounds;
            float textSize = textPaint.getTextSize();
            float textX = b.left + 4f;
            float textY = b.top - 4f;
            if (textY - textSize - 2f < 0f) {
                textY = b.top + textSize + 4f;
            }
            float maxX = getWidth() - box.labelWidth - 8f;
            if (textX > maxX) textX = Math.max(4f, maxX);
            float left = textX - 2f;
            float top = textY - textSize - 2f;
            float right = textX + box.labelWidth + 4f;
            float bottom = textY + 2f;
            textPaint.setAlpha(alpha);
            textBgPaint.setAlpha(alpha == 255 ? 204 : (int) (204 * alpha / 255f));
            canvas.drawRect(left, top, right, bottom, textBgPaint);
            canvas.drawText(box.label, textX, textY, textPaint);
        }
    }
}
