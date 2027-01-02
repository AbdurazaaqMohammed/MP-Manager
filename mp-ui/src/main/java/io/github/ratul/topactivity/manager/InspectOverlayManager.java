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
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.ratul.topactivity.analysis.UiBounds;
import io.github.ratul.topactivity.analysis.UiHitTester;
import io.github.ratul.topactivity.analysis.UiNode;
import io.github.ratul.topactivity.analysis.UiSnapshot;
import io.github.ratul.topactivity.analysis.UiText;
import io.github.ratul.topactivity.services.AccessibilityMonitoringService;
import io.github.ratul.topactivity.ui.UiAnalysisPanel;
import io.github.ratul.topactivity.utils.ClipboardFeedback;

public class InspectOverlayManager {

    private static final String TAG = "UiAnalysis";
    private static final long POLL_INTERVAL_MS = 400L;
    // Accessibility windows can briefly lag behind a focus change (for
    // example right after the analysis panel takes focus), so allow a
    // couple of quick retries before surfacing a capture failure.
    private static final int CAPTURE_ATTEMPTS = 3;
    private static final long CAPTURE_RETRY_DELAY_MS = 120L;

    private final Context context;
    private final WindowManager windowManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Runnable pollRunnable = this::pollLive;

    private InspectTouchCaptureView touchView;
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

    private WindowManager.LayoutParams createOverlayWindowParams(int flags,
                                                                 boolean accessibilityOverlay) {
        int type;
        if (accessibilityOverlay) {
            // Accessibility overlays are excluded from the window occlusion
            // calculation used by AccessibilityService.getWindows(), so the
            // app underneath stays inspectable while the panel is open.
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        } else {
            type = WindowManager.LayoutParams.TYPE_PHONE;
        }
        WindowManager.LayoutParams layoutParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                type,
                flags,
                PixelFormat.TRANSLUCENT
        );
        layoutParams.gravity = Gravity.CENTER;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutParams.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutParams.setFitInsetsTypes(0);
        }
        return layoutParams;
    }

    private void removeWindowView(View view, String label) {
        if (view == null) return;
        try {
            windowManager.removeViewImmediate(view);
        } catch (RuntimeException e) {
            Log.w(TAG, label + " remove failed", e);
        }
    }

    public void show() {
        if (isInspecting || overlayView != null || touchView != null) return;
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

        // TYPE_ACCESSIBILITY_OVERLAY windows must be added through the
        // AccessibilityService's WindowManager, which carries the overlay
        // window token and keeps the app underneath in getWindows().
        WindowManager serviceWindowManager = null;
        AccessibilityMonitoringService overlayService = AccessibilityMonitoringService.getInstance();
        if (overlayService != null) {
            serviceWindowManager = (WindowManager) overlayService
                    .getSystemService(Context.WINDOW_SERVICE);
        }
        WindowManager activeOverlayManager =
                serviceWindowManager != null ? serviceWindowManager : windowManager;
        boolean accessibilityOverlay = serviceWindowManager != null;

        InspectTouchCaptureView capture = new InspectTouchCaptureView(context, this);
        int captureFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        try {
            activeOverlayManager.addView(capture,
                    createOverlayWindowParams(captureFlags, accessibilityOverlay));
        } catch (RuntimeException e) {
            if (!accessibilityOverlay) {
                Log.e(TAG, "inspect capture layer add failed", e);
                isInspecting = false;
                ClipboardFeedback.showToast(context, context.getString(R.string.inspect_unavailable));
                return;
            }
            Log.w(TAG, "accessibility capture layer add failed; using app overlay", e);
            accessibilityOverlay = false;
            activeOverlayManager = windowManager;
            try {
                activeOverlayManager.addView(capture,
                        createOverlayWindowParams(captureFlags, false));
            } catch (RuntimeException fallbackError) {
                Log.e(TAG, "inspect capture layer add failed", fallbackError);
                isInspecting = false;
                ClipboardFeedback.showToast(context, context.getString(R.string.inspect_unavailable));
                return;
            }
        }
        touchView = capture;

        InspectOverlayView overlay = new InspectOverlayView(context);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        // The drawing layer never receives touches. The separate capture layer
        // below the floating controls receives the selection taps.
        int drawFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        try {
            activeOverlayManager.addView(overlay,
                    createOverlayWindowParams(drawFlags, accessibilityOverlay));
        } catch (RuntimeException e) {
            Log.e(TAG, "inspect overlay add failed", e);
            touchView = null;
            removeWindowView(capture, "inspect capture layer");
            isInspecting = false;
            ClipboardFeedback.showToast(context, context.getString(R.string.inspect_unavailable));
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
        if (!isInspecting || overlayView == null) return;
        AccessibilityMonitoringService service = AccessibilityMonitoringService.getInstance();
        if (service == null) {
            feedback(context.getString(R.string.inspect_unavailable));
            return;
        }
        if (liveSnapshot != null && service == snapshotService
                && service.getContentVersion() == snapshotVersion) {
            processTapWithSnapshot(x, y, liveSnapshot);
            return;
        }
        pendingTap = new int[]{x, y};
        clearSelectionState(true);
        if (!captureInFlight) startCapture();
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
        clearSelectionState(false);
        if (oldPanel != null) oldPanel.dismissWindow();
        maybeStartLiveCapture(true);
    }

    private void clearSelectionState(boolean updatePanel) {
        selectedIndex = -1;
        hitCandidates = Collections.emptyList();
        candidatePos = 0;
        if (overlayView != null) overlayView.setSelectedNodeIndex(-1);
        if (updatePanel && panelOpen && panel != null) panel.clearSelection();
    }

    public void onPanelDone() {
        hide();
    }

    private void processTapWithSnapshot(int x, int y, UiSnapshot snapshot) {
        if (snapshot == null) return;
        List<UiNode> candidates = UiHitTester.findCandidates(snapshot, x, y);
        if (candidates.isEmpty()) {
            clearSelectionState(true);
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
            return;
        } catch (RuntimeException e) {
            Log.w(TAG, "accessibility overlay panel failed; retrying with app overlay", e);
            if (newPanel != null) {
                try {
                    newPanel.dismissWindow();
                } catch (RuntimeException ignored) {
                }
            }
            newPanel = null;
            panel = null;
            panelOpen = false;
        }
        try {
            newPanel = new UiAnalysisPanel(context, this, false);
            panel = newPanel;
            panelOpen = true;
            newPanel.show(snapshot, index, candidates, pos);
        } catch (RuntimeException e) {
            Log.e(TAG, "analysis panel open failed", e);
            if (newPanel != null) {
                try {
                    newPanel.dismissWindow();
                } catch (RuntimeException ignored) {
                }
            }
            panel = null;
            panelOpen = false;
            hide();
            ClipboardFeedback.showToast(context, context.getString(R.string.ui_analysis_panel_failed));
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
            Log.w(TAG, "capture skipped: accessibility service unavailable");
            handleCaptureFailure();
            return;
        }
        if (captureExecutor == null || captureExecutor.isShutdown()) {
            Log.w(TAG, "capture skipped: capture executor unavailable");
            handleCaptureFailure();
            return;
        }
        captureInFlight = true;
        lastObservedVersion = service.getContentVersion();
        final int token = ++captureToken;
        try {
            captureExecutor.execute(() -> {
                UiSnapshot captured = null;
                for (int attempt = 1; attempt <= CAPTURE_ATTEMPTS && captured == null; attempt++) {
                    if (service != AccessibilityMonitoringService.getInstance()) {
                        Log.w(TAG, "capture aborted: accessibility service changed");
                        break;
                    }
                    try {
                        captured = service.captureUiSnapshot();
                    } catch (RuntimeException e) {
                        Log.w(TAG, "snapshot capture failed on attempt " + attempt, e);
                    }
                    if (captured == null && attempt < CAPTURE_ATTEMPTS) {
                        try {
                            Thread.sleep(CAPTURE_RETRY_DELAY_MS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            break;
                        }
                    }
                }
                if (captured == null) {
                    Log.w(TAG, "capture failed after " + CAPTURE_ATTEMPTS + " attempts");
                }
                final UiSnapshot result = captured;
                mainHandler.post(() -> finishCapture(token, service, result));
            });
        } catch (RuntimeException e) {
            Log.w(TAG, "capture task rejected", e);
            captureInFlight = false;
            handleCaptureFailure();
        }
    }

    private void handleCaptureFailure() {
        pendingTap = null;
        if (panelOpen && panel != null) {
            panel.setCapturing(false);
            panel.showFeedback(context.getString(R.string.ui_analysis_capture_failed));
        } else {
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
        UiSnapshot previousSnapshot = liveSnapshot;
        liveSnapshot = result;
        snapshotService = service;
        snapshotVersion = result.contentVersion;
        int[] tap = pendingTap;
        pendingTap = null;
        if (tap != null) {
            processTapWithSnapshot(tap[0], tap[1], result);
            return;
        }
        if (panelOpen && panel != null) {
            selectedIndex = resolveRefreshSelection(previousSnapshot, result);
            hitCandidates = Collections.emptyList();
            candidatePos = 0;
            overlayView.setSnapshot(result, selectedIndex);
            panel.updateSnapshot(result, selectedIndex);
        } else {
            overlayView.setSnapshot(result, selectedIndex);
        }
    }

    private int resolveRefreshSelection(UiSnapshot oldSnapshot, UiSnapshot newSnapshot) {
        if (newSnapshot == null || oldSnapshot == null) return -1;
        UiNode oldNode = oldSnapshot.nodeAt(selectedIndex);
        UiNode node = oldNode == null ? null : newSnapshot.navigate(oldNode.path);
        return node != null ? node.index : -1;
    }

    private void feedback(String message) {
        if (panelOpen && panel != null && panel.isShowing()) {
            panel.showFeedback(message);
        } else {
            ClipboardFeedback.showToast(context, message);
        }
    }

    public void hide() {
        if (!isInspecting && overlayView == null && touchView == null && panel == null) return;
        isInspecting = false;
        panelOpen = false;
        pendingTap = null;
        mainHandler.removeCallbacks(pollRunnable);
        captureToken++;
        captureInFlight = false;
        UiAnalysisPanel oldPanel = panel;
        panel = null;
        if (oldPanel != null) {
            try {
                oldPanel.dismissWindow();
            } catch (RuntimeException e) {
                Log.w(TAG, "analysis panel dismiss failed", e);
            }
        }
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
        InspectOverlayView oldOverlay = overlayView;
        overlayView = null;
        if (oldOverlay != null) {
            oldOverlay.stopDrawing();
            removeWindowView(oldOverlay, "inspect overlay");
        }
        InspectTouchCaptureView oldTouch = touchView;
        touchView = null;
        removeWindowView(oldTouch, "inspect capture layer");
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
        String[] labelLines;
        float labelWidth;

        ViewBox(int nodeIndex, Rect bounds, String className) {
            this.nodeIndex = nodeIndex;
            this.bounds = bounds;
            this.className = className;
        }
    }

    static final class InspectOverlayView extends FrameLayout {

        // Fixed annotation colors stay readable over arbitrary app content.
        // Thin blue boxes mark every visible node; amber marks the selection.
        private static final int COLOR_BOX = 0xFF2196F3;
        private static final int COLOR_SELECTED = 0xFFFFC400;
        private static final int COLOR_LABEL_BG = 0xCC000000;
        private static final int COLOR_LABEL_TEXT = 0xFFFFFFFF;

        final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint textBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint highlightFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final float density;
        private final float scaledDensity;
        private List<ViewBox> viewBoxes = Collections.emptyList();
        private UiSnapshot snapshot;
        private int selectedNodeIndex = -1;
        private boolean drawing;
        private int overlayOffsetX;
        private int overlayOffsetY;

        InspectOverlayView(Context context) {
            super(context);
            density = context.getResources().getDisplayMetrics().density;
            float scaled = density <= 0f ? 1f : density;
            scaledDensity = scaled;

            boxPaint.setStyle(Paint.Style.STROKE);
            boxPaint.setStrokeWidth(Math.max(1f, 1f * scaled));
            boxPaint.setColor(COLOR_BOX);

            textPaint.setColor(COLOR_LABEL_TEXT);
            textPaint.setTextSize(10f * scaled);
            textPaint.setFakeBoldText(false);

            textBgPaint.setColor(COLOR_LABEL_BG);

            highlightPaint.setStyle(Paint.Style.STROKE);
            highlightPaint.setStrokeWidth(2f * scaled);
            highlightPaint.setColor(COLOR_SELECTED);

            highlightFillPaint.setStyle(Paint.Style.FILL);
            highlightFillPaint.setColor(COLOR_SELECTED);
            highlightFillPaint.setAlpha(56);

            setBackgroundColor(Color.TRANSPARENT);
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
            for (ViewBox box : viewBoxes) {
                box.labelLines = null;
                box.labelWidth = 0f;
            }
            if (nodeIndex >= 0 && snapshot != null) {
                UiNode node = snapshot.nodeAt(nodeIndex);
                if (node != null) {
                    for (ViewBox box : viewBoxes) {
                        if (box.nodeIndex == nodeIndex) {
                            setBoxLabel(box, node);
                            break;
                        }
                    }
                }
            }
            invalidate();
        }

        private void rebuildBoxes() {
            if (!drawing || snapshot == null) {
                viewBoxes = Collections.emptyList();
                return;
            }
            int[] location = new int[2];
            getLocationOnScreen(location);
            overlayOffsetX = location[0];
            overlayOffsetY = location[1];
            List<ViewBox> boxes = new ArrayList<>(Math.min(snapshot.nodeCount(), 2048));
            for (UiNode node : snapshot.nodes()) {
                if (!node.visibleToUser) continue;
                UiBounds bounds = node.bounds;
                if (bounds.isEmpty()) continue;
                UiBounds local = bounds.offsetBy(-overlayOffsetX, -overlayOffsetY);
                Rect adjusted = new Rect(local.left, local.top, local.right, local.bottom);
                if (adjusted.width() <= 0 || adjusted.height() <= 0) continue;
                ViewBox box = new ViewBox(node.index, adjusted, node.className);
                if (node.index == selectedNodeIndex) setBoxLabel(box, node);
                boxes.add(box);
            }
            viewBoxes = boxes;
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            super.onLayout(changed, left, top, right, bottom);
            if (!drawing || snapshot == null) return;
            int[] location = new int[2];
            getLocationOnScreen(location);
            if (location[0] != overlayOffsetX || location[1] != overlayOffsetY) {
                rebuildBoxes();
                invalidate();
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
        }

        private void setBoxLabel(ViewBox box, UiNode node) {
            String shortName = UiText.shortClassName(node.className);
            if (shortName.isEmpty()) shortName = getContext().getString(android.R.string.unknownName);
            List<String> lines = new ArrayList<>(4);
            lines.add(shortName);
            String id = UiText.shortResourceId(node.resourceId);
            if (!id.isEmpty()) lines.add(getContext().getString(R.string.ui_lens_id, id));
            String label = !UiText.isBlank(node.contentDescription)
                    ? node.contentDescription : node.text;
            if (!UiText.isBlank(label)) {
                lines.add(getContext().getString(R.string.ui_lens_text, UiText.preview(label, 36)));
            }
            UiBounds bounds = node.bounds;
            lines.add(getContext().getString(R.string.ui_lens_bounds,
                    bounds.width(), bounds.height(),
                    Math.round(bounds.width() / scaledDensity),
                    Math.round(bounds.height() / scaledDensity)));
            box.labelLines = lines.toArray(new String[0]);
            float width = 0f;
            for (String line : box.labelLines) {
                width = Math.max(width, textPaint.measureText(line));
            }
            box.labelWidth = width;
        }

        private void drawLabel(Canvas canvas, ViewBox box, int alpha) {
            if (box.labelLines == null || box.labelLines.length == 0) return;
            Rect b = box.bounds;
            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float lineHeight = fm.descent - fm.ascent + 2f * scaledDensity;
            float pad = 3f * scaledDensity;
            float totalHeight = pad * 2f + lineHeight * box.labelLines.length;
            float left = Math.max(2f, Math.min(b.left + 2f,
                    getWidth() - box.labelWidth - pad * 2f - 2f));
            float top = b.top - totalHeight - 3f * scaledDensity;
            if (top < 2f) top = b.bottom + 3f * scaledDensity;
            float maxTop = getHeight() - totalHeight - 2f;
            if (top > maxTop) top = Math.max(2f, maxTop);
            float right = Math.min(getWidth() - 2f, left + box.labelWidth + pad * 2f);
            float bottom = top + totalHeight;
            textPaint.setAlpha(alpha);
            textBgPaint.setAlpha(alpha == 255 ? 204 : (int) (204 * alpha / 255f));
            canvas.drawRect(left, top, right, bottom, textBgPaint);
            float baseline = top + pad - fm.ascent;
            for (String line : box.labelLines) {
                canvas.drawText(line, left + pad, baseline, textPaint);
                baseline += lineHeight;
            }
        }
    }

    static final class InspectTouchCaptureView extends View {

        private final InspectOverlayManager manager;

        InspectTouchCaptureView(Context context, InspectOverlayManager manager) {
            super(context);
            this.manager = manager;
            setBackgroundColor(Color.TRANSPARENT);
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
                    final int x = (int) event.getRawX();
                    final int y = (int) event.getRawY();
                    manager.mainHandler.post(() -> {
                        if (manager.isInspecting()) manager.inspectViewAt(x, y);
                    });
                    return true;
                default:
                    return false;
            }
        }
    }
}
