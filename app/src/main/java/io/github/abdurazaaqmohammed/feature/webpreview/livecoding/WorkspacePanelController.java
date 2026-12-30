package io.github.abdurazaaqmohammed.feature.webpreview.livecoding;

import android.annotation.SuppressLint;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.viewer.web.WorkspaceStateManager;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Manages responsive Split vs. Fullscreen panel sizing, draggable divider resizing,
 * wide-screen/tablet orientation adaptation, immersive preview chrome, and intelligent
 * keyboard-aware workspace resizing that preserves comfortable visible code lines.
 */
public final class WorkspacePanelController {

    public interface ModeChangeListener {
        void onPanelModeChanged(WorkspaceStateManager.PanelMode mode, boolean immersive);
    }

    public interface ViewportResizeListener {
        void onViewportResized(boolean keyboardVisible);
    }

    public interface ErudaLayoutListener {
        void onErudaBoundsChanged(boolean horizontalSplit, float leftPercent, float topPercent);
    }

    private final WorkspaceStateManager stateManager;
    private final View rootView;
    private final View topChrome;
    private final View progressBar;
    private final LinearLayout workspaceArea;
    private final View previewCard;
    private final View previewFrame;
    private final View splitDivider;
    private final ImageView splitHandleIcon;
    private final View editorCard;
    private final View explorerCard;

    private final View previewHeader;
    private final View previewFsBack;
    private final View previewImmersiveBtn;
    private final ImageButton previewExpandBtn;
    private final View immersiveExitChip;
    private final View editorFsBack;
    private final ImageButton editorExpandBtn;
    private final View editorSearchBar;
    private final View erudaReturnBar;
    private final CodeEditor codeEditor;

    private ModeChangeListener modeChangeListener;
    private ViewportResizeListener viewportResizeListener;
    private ErudaLayoutListener erudaLayoutListener;
    private boolean isWideHorizontalSplit = false;
    private boolean keyboardVisible = false;
    private boolean erudaOpen = false;
    private int estimatedWorkspaceHeightPx = 0;
    private float dragStartRaw = 0f;
    private float dragStartRatio = 0.50f;

    @SuppressLint("ClickableViewAccessibility")
    public WorkspacePanelController(View root, WorkspaceStateManager stateManager) {
        this.rootView = root;
        this.stateManager = stateManager;
        this.topChrome = root.findViewById(R.id.lr_top_chrome);
        this.progressBar = root.findViewById(R.id.lr_progress);
        this.workspaceArea = root.findViewById(R.id.lr_workspace_area);
        this.previewCard = root.findViewById(R.id.lr_preview_card);
        this.previewFrame = root.findViewById(R.id.lr_preview_frame);
        this.splitDivider = root.findViewById(R.id.lr_split_divider);
        this.splitHandleIcon = root.findViewById(R.id.lr_split_handle_icon);
        this.editorCard = root.findViewById(R.id.lr_editor_card);
        this.explorerCard = root.findViewById(R.id.lr_explorer_card);

        this.previewHeader = root.findViewById(R.id.lr_preview_header);
        this.previewFsBack = root.findViewById(R.id.lr_preview_fs_back);
        this.previewImmersiveBtn = root.findViewById(R.id.lr_preview_immersive_btn);
        this.previewExpandBtn = root.findViewById(R.id.lr_preview_expand_btn);
        this.immersiveExitChip = root.findViewById(R.id.lr_immersive_exit_chip);
        this.editorFsBack = root.findViewById(R.id.lr_editor_fs_back);
        this.editorExpandBtn = root.findViewById(R.id.lr_editor_expand_btn);
        this.editorSearchBar = root.findViewById(R.id.lr_editor_search_bar);
        this.erudaReturnBar = root.findViewById(R.id.lr_eruda_return_bar);
        this.codeEditor = root.findViewById(R.id.lr_code_editor);

        setupDragHandle();
        setupWindowInsets();
        setupWorkspaceLayoutObserver();
        setupPreviewFrameObserver();
        updateAdaptiveOrientation(root.getResources().getConfiguration());
        applyState();
    }

    public void setModeChangeListener(ModeChangeListener listener) {
        this.modeChangeListener = listener;
    }

    public void setViewportResizeListener(ViewportResizeListener listener) {
        this.viewportResizeListener = listener;
    }

    public void setErudaLayoutListener(ErudaLayoutListener listener) {
        this.erudaLayoutListener = listener;
    }

    public boolean isKeyboardVisible() {
        return keyboardVisible;
    }

    public boolean isWideHorizontalSplit() {
        return isWideHorizontalSplit;
    }

    public boolean isErudaOpen() {
        return erudaOpen;
    }

    public void setErudaOpen(boolean open) {
        if (this.erudaOpen == open) return;
        this.erudaOpen = open;
        applyState();
    }

    public void togglePanelMode(WorkspaceStateManager.PanelMode targetMode) {
        if (stateManager.getPanelMode() == targetMode) {
            setPanelMode(WorkspaceStateManager.PanelMode.SPLIT);
        } else {
            setPanelMode(targetMode);
        }
    }

    public void setPanelMode(WorkspaceStateManager.PanelMode mode) {
        stateManager.setPanelMode(mode);
        applyState();
        if (modeChangeListener != null) {
            modeChangeListener.onPanelModeChanged(stateManager.getPanelMode(), stateManager.isImmersivePreview());
        }
    }

    public void setImmersivePreview(boolean immersive) {
        if (stateManager.getPanelMode() != WorkspaceStateManager.PanelMode.PREVIEW_EXPANDED) {
            stateManager.setPanelMode(WorkspaceStateManager.PanelMode.PREVIEW_EXPANDED);
        }
        stateManager.setImmersivePreview(immersive);
        applyState();
        if (modeChangeListener != null) {
            modeChangeListener.onPanelModeChanged(stateManager.getPanelMode(), stateManager.isImmersivePreview());
        }
    }

    public void refreshKeyboardLayout() {
        applyState();
    }

    public void updateAdaptiveOrientation(Configuration cfg) {
        if (cfg == null) return;
        boolean wideTabletLandscape = cfg.screenWidthDp >= 720
                && cfg.orientation == Configuration.ORIENTATION_LANDSCAPE;
        this.isWideHorizontalSplit = wideTabletLandscape;
        workspaceArea.setOrientation(wideTabletLandscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        float density = rootView.getResources().getDisplayMetrics().density;
        int handleThickness = (int) (22 * density);
        LinearLayout.LayoutParams divLp = (LinearLayout.LayoutParams) splitDivider.getLayoutParams();
        if (wideTabletLandscape) {
            divLp.width = handleThickness;
            divLp.height = ViewGroup.LayoutParams.MATCH_PARENT;
            splitHandleIcon.setRotation(90f);
        } else {
            divLp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            divLp.height = handleThickness;
            splitHandleIcon.setRotation(0f);
        }
        splitDivider.setLayoutParams(divLp);
        applySplitWeights();
    }

    public void applyState() {
        WorkspaceStateManager.PanelMode mode = stateManager.getPanelMode();
        if (erudaOpen) {
            topChrome.setVisibility(View.VISIBLE);
            previewCard.setVisibility(View.VISIBLE);
            splitDivider.setVisibility(View.GONE);
            editorCard.setVisibility(View.GONE);
            explorerCard.setVisibility(View.GONE);

            previewHeader.setVisibility(View.VISIBLE);
            immersiveExitChip.setVisibility(View.GONE);
            previewFsBack.setVisibility(View.GONE);
            previewImmersiveBtn.setVisibility(View.GONE);
            previewExpandBtn.setVisibility(View.GONE);
            if (erudaReturnBar != null) {
                erudaReturnBar.setVisibility(View.VISIBLE);
            }
            applySplitWeights(1f, true);
            applyErudaSplitLayout();
            return;
        }

        if (erudaReturnBar != null) {
            erudaReturnBar.setVisibility(View.GONE);
        }
        previewExpandBtn.setVisibility(View.VISIBLE);

        boolean isSplit = mode == WorkspaceStateManager.PanelMode.SPLIT;
        boolean isPreviewFs = mode == WorkspaceStateManager.PanelMode.PREVIEW_EXPANDED;
        boolean isEditorFs = mode == WorkspaceStateManager.PanelMode.EDITOR_EXPANDED;
        boolean isExplorerFs = mode == WorkspaceStateManager.PanelMode.EXPLORER_EXPANDED;
        boolean immersive = isPreviewFs && stateManager.isImmersivePreview();

        topChrome.setVisibility(isSplit ? View.VISIBLE : View.GONE);

        float effectiveSplitRatio = computeEffectiveSplitRatio();
        boolean collapsePreviewForTightIme = isSplit && keyboardVisible && !isWideHorizontalSplit
                && effectiveSplitRatio <= 0.001f;

        previewCard.setVisibility(((isSplit && !collapsePreviewForTightIme) || isPreviewFs) ? View.VISIBLE : View.GONE);
        splitDivider.setVisibility((isSplit && !collapsePreviewForTightIme) ? View.VISIBLE : View.GONE);
        editorCard.setVisibility((isSplit || isEditorFs) ? View.VISIBLE : View.GONE);
        explorerCard.setVisibility(isExplorerFs ? View.VISIBLE : View.GONE);

        // Full-screen card headers
        previewHeader.setVisibility(immersive ? View.GONE : View.VISIBLE);
        immersiveExitChip.setVisibility(immersive ? View.VISIBLE : View.GONE);
        previewFsBack.setVisibility(isPreviewFs ? View.VISIBLE : View.GONE);
        previewImmersiveBtn.setVisibility(isPreviewFs ? View.VISIBLE : View.GONE);
        previewExpandBtn.setImageResource(isPreviewFs ? R.drawable.ic_fullscreen_exit_24 : R.drawable.fullscreen_24px);
        previewExpandBtn.setContentDescription(rootView.getContext().getString(
                isPreviewFs ? R.string.wp_lc_restore_split : R.string.wp_lc_btn_expand_preview));

        editorFsBack.setVisibility(isEditorFs ? View.VISIBLE : View.GONE);
        editorExpandBtn.setImageResource(isEditorFs ? R.drawable.ic_fullscreen_exit_24 : R.drawable.fullscreen_24px);
        editorExpandBtn.setContentDescription(rootView.getContext().getString(
                isEditorFs ? R.string.wp_lc_restore_split : R.string.wp_lc_btn_expand_editor));

        applySplitWeights(effectiveSplitRatio, false);
    }

    private float computeEffectiveSplitRatio() {
        float ratio = stateManager.getSplitRatio();
        if (!keyboardVisible || isWideHorizontalSplit) {
            return ratio;
        }
        int wsHeight = resolveWorkspaceHeightPx();
        if (wsHeight <= 0) {
            return Math.min(ratio, 0.28f);
        }
        float density = rootView.getResources().getDisplayMetrics().density;
        int dividerH = splitDivider.getHeight() > 0 ? splitDivider.getHeight() : Math.round(22 * density);
        // Editor header (48dp) + tabs (48dp) + symbol bar (48dp) + footer (48dp) + card border (2dp) = 194dp
        // Search bar is measured when laid out; 56dp outlined-field fallback before first layout.
        int searchH = (editorSearchBar != null && editorSearchBar.getVisibility() == View.VISIBLE)
                ? (editorSearchBar.getHeight() > 0 ? editorSearchBar.getHeight() : Math.round(56 * density))
                : 0;
        int editorChromePx = Math.round(194 * density) + searchH;
        int lineHeightPx = (codeEditor != null && codeEditor.getRowHeight() > 0)
                ? codeEditor.getRowHeight()
                : Math.round(19 * density);
        float minPreviewContentPx = 92f * density;
        float minPreviewHeaderPx = 42f * density;

        return computeKeyboardAwareSplitRatio(
                wsHeight,
                dividerH,
                editorChromePx,
                lineHeightPx,
                ratio,
                minPreviewContentPx,
                minPreviewHeaderPx);
    }

    /**
     * Dynamically calculates the upper preview panel weight when the soft keyboard is visible
     * based on the actual remaining workspace height, ensuring at least 4-5 code lines stay visible
     * whenever the screen permits, and compacting preview further on tight viewports.
     */
    public static float computeKeyboardAwareSplitRatio(int workspaceHeightPx,
                                                      int dividerHeightPx,
                                                      int editorChromePx,
                                                      int lineHeightPx,
                                                      float userSplitRatio,
                                                      float minPreviewHeightPx,
                                                      float minPreviewHeaderPx) {
        if (workspaceHeightPx <= 0) {
            return Math.min(userSplitRatio, 0.28f);
        }
        int flexSpan = Math.max(1, workspaceHeightPx - Math.max(0, dividerHeightPx));
        int safeLineH = Math.max(1, lineHeightPx);

        // Comfortably fit 5 visible code lines + breathing margin
        float targetEditorPx = editorChromePx + 5.2f * safeLineH;
        // Minimum acceptable 4+ visible code lines on compact screens
        float hardMinEditorPx = editorChromePx + 4.2f * safeLineH;

        if (flexSpan >= targetEditorPx + minPreviewHeightPx) {
            float maxPreviewRatio = (flexSpan - targetEditorPx) / (float) flexSpan;
            float clamped = Math.min(userSplitRatio, Math.min(0.44f, maxPreviewRatio));
            return Math.max(0.14f, clamped);
        }
        if (flexSpan >= hardMinEditorPx + minPreviewHeaderPx) {
            float maxPreviewRatio = Math.max(0.08f, (flexSpan - hardMinEditorPx) / (float) flexSpan);
            return Math.min(userSplitRatio, maxPreviewRatio);
        }
        // Ultra-tight viewport (e.g., short landscape phone with IME): yield full flex area to editor
        return 0f;
    }

    private int resolveWorkspaceHeightPx() {
        int measured = workspaceArea.getHeight();
        if (estimatedWorkspaceHeightPx > 0) {
            return estimatedWorkspaceHeightPx;
        }
        return measured;
    }

    private void applySplitWeights() {
        applySplitWeights(erudaOpen ? 1f : computeEffectiveSplitRatio(), erudaOpen);
    }

    private void applySplitWeights(float splitPreviewRatio, boolean fullPreviewSpan) {
        WorkspaceStateManager.PanelMode mode = stateManager.getPanelMode();
        LinearLayout.LayoutParams prevLp = (LinearLayout.LayoutParams) previewCard.getLayoutParams();
        LinearLayout.LayoutParams edLp = (LinearLayout.LayoutParams) editorCard.getLayoutParams();
        boolean changed = false;

        if (fullPreviewSpan || mode == WorkspaceStateManager.PanelMode.PREVIEW_EXPANDED) {
            int w = isWideHorizontalSplit ? 0 : ViewGroup.LayoutParams.MATCH_PARENT;
            int h = isWideHorizontalSplit ? ViewGroup.LayoutParams.MATCH_PARENT : 0;
            if (prevLp.width != w || prevLp.height != h || Math.abs(prevLp.weight - 1f) > 0.002f) {
                prevLp.width = w;
                prevLp.height = h;
                prevLp.weight = 1f;
                changed = true;
            }
        } else if (mode == WorkspaceStateManager.PanelMode.EDITOR_EXPANDED) {
            int w = isWideHorizontalSplit ? 0 : ViewGroup.LayoutParams.MATCH_PARENT;
            int h = isWideHorizontalSplit ? ViewGroup.LayoutParams.MATCH_PARENT : 0;
            if (edLp.width != w || edLp.height != h || Math.abs(edLp.weight - 1f) > 0.002f) {
                edLp.width = w;
                edLp.height = h;
                edLp.weight = 1f;
                changed = true;
            }
        } else {
            int w = isWideHorizontalSplit ? 0 : ViewGroup.LayoutParams.MATCH_PARENT;
            int h = isWideHorizontalSplit ? ViewGroup.LayoutParams.MATCH_PARENT : 0;
            float editorWeight = Math.max(0f, 1f - splitPreviewRatio);
            if (prevLp.width != w || prevLp.height != h
                    || edLp.width != w || edLp.height != h
                    || Math.abs(prevLp.weight - splitPreviewRatio) > 0.004f
                    || Math.abs(edLp.weight - editorWeight) > 0.004f) {
                prevLp.width = w;
                prevLp.height = h;
                edLp.width = w;
                edLp.height = h;
                prevLp.weight = splitPreviewRatio;
                edLp.weight = editorWeight;
                changed = true;
            }
        }

        if (changed) {
            previewCard.setLayoutParams(prevLp);
            editorCard.setLayoutParams(edLp);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupDragHandle() {
        splitDivider.setOnTouchListener((v, event) -> {
            if (stateManager.getPanelMode() != WorkspaceStateManager.PanelMode.SPLIT) return false;
            int axisSpan = isWideHorizontalSplit ? workspaceArea.getWidth() : workspaceArea.getHeight();
            if (axisSpan <= 0) return false;

            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragStartRaw = isWideHorizontalSplit ? event.getRawX() : event.getRawY();
                    dragStartRatio = stateManager.getSplitRatio();
                    v.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float curRaw = isWideHorizontalSplit ? event.getRawX() : event.getRawY();
                    float delta = curRaw - dragStartRaw;
                    if (isWideHorizontalSplit && workspaceArea.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
                        delta = -delta;
                    }
                    stateManager.setSplitRatio(dragStartRatio + (delta / (float) axisSpan));
                    applyState();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    return true;
                default:
                    return false;
            }
        });
    }

    private void setupWorkspaceLayoutObserver() {
        workspaceArea.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int newH = bottom - top;
            int oldH = oldBottom - oldTop;
            if (newH > 0 && newH != oldH) {
                estimatedWorkspaceHeightPx = Math.max(0, newH - v.getPaddingTop() - v.getPaddingBottom());
                if (keyboardVisible && !isWideHorizontalSplit) {
                    v.post(() -> {
                        applyState();
                        if (viewportResizeListener != null) {
                            viewportResizeListener.onViewportResized(true);
                        }
                    });
                } else if (viewportResizeListener != null) {
                    final boolean imeOpen = keyboardVisible;
                    v.post(() -> viewportResizeListener.onViewportResized(imeOpen));
                }
            }
        });
    }

    private void setupPreviewFrameObserver() {
        if (previewFrame != null) {
            previewFrame.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                int newW = right - left;
                int oldW = oldRight - oldLeft;
                int newH = bottom - top;
                int oldH = oldBottom - oldTop;
                if (erudaOpen && (newW != oldW || newH != oldH) && newW > 0 && newH > 0) {
                    v.post(this::applyErudaSplitLayout);
                }
            });
        }
        if (erudaReturnBar != null) {
            erudaReturnBar.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
                int newH = bottom - top;
                int oldH = oldBottom - oldTop;
                if (erudaOpen && newH > 0 && newH != oldH) {
                    v.post(this::applyErudaSplitLayout);
                }
            });
        }
    }

    public void applyErudaSplitLayout() {
        if (!erudaOpen || previewFrame == null || erudaReturnBar == null) return;
        int frameW = previewFrame.getWidth();
        int frameH = previewFrame.getHeight();
        float density = rootView.getResources().getDisplayMetrics().density;
        int headerH = erudaReturnBar.getHeight() > 0 ? erudaReturnBar.getHeight() : Math.round(41 * density);

        if (frameW <= 0 || frameH <= 0) {
            float fallbackTop = isWideHorizontalSplit ? 10f : 48f;
            float fallbackLeft = isWideHorizontalSplit ? 44f : 0f;
            if (erudaLayoutListener != null) {
                erudaLayoutListener.onErudaBoundsChanged(isWideHorizontalSplit, fallbackLeft, fallbackTop);
            }
            return;
        }

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) erudaReturnBar.getLayoutParams();
        float leftPct;
        float topPct;

        if (isWideHorizontalSplit) {
            float previewRatio = Math.max(0.32f, Math.min(0.48f, stateManager.getSplitRatio()));
            int previewW = Math.round(frameW * previewRatio);
            int erudaW = Math.max(Math.round(180 * density), frameW - previewW);
            previewW = Math.max(Math.round(120 * density), frameW - erudaW);

            if (lp.width != erudaW || lp.height != ViewGroup.LayoutParams.WRAP_CONTENT
                    || lp.gravity != (Gravity.TOP | Gravity.START)
                    || lp.getMarginStart() != previewW || lp.topMargin != 0) {
                lp.width = erudaW;
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                // Logical START keeps the header beside the preview in both LTR and RTL.
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.setMarginStart(previewW);
                lp.topMargin = 0;
                erudaReturnBar.setLayoutParams(lp);
            }
            leftPct = (previewW * 100f) / (float) frameW;
            topPct = (headerH * 100f) / (float) frameH;
        } else {
            float previewRatio = Math.max(0.30f, Math.min(0.45f, stateManager.getSplitRatio()));
            int minPreviewH = Math.round(88 * density);
            int minErudaH = Math.round(120 * density);
            int maxPreviewH = Math.max(minPreviewH, frameH - headerH - minErudaH);
            int previewH = Math.max(minPreviewH, Math.min(maxPreviewH, Math.round(frameH * previewRatio)));
            previewH = Math.min(previewH, Math.max(0, frameH - headerH));

            if (lp.width != ViewGroup.LayoutParams.MATCH_PARENT
                    || lp.height != ViewGroup.LayoutParams.WRAP_CONTENT
                    || lp.gravity != (Gravity.TOP | Gravity.START)
                    || lp.getMarginStart() != 0 || lp.topMargin != previewH) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                lp.gravity = Gravity.TOP | Gravity.START;
                lp.setMarginStart(0);
                lp.topMargin = previewH;
                erudaReturnBar.setLayoutParams(lp);
            }
            leftPct = 0f;
            topPct = ((previewH + headerH) * 100f) / (float) frameH;
        }

        if (erudaLayoutListener != null) {
            erudaLayoutListener.onErudaBoundsChanged(isWideHorizontalSplit, leftPct, topPct);
        }
    }

    /**
     * Returns only the remaining inset padding not already consumed by ancestor view paddings
     * (such as BaseActivity's decor content wrapper or system fitsSystemWindows containers).
     */
    public static int computeRemainingInsetPadding(int requestedInsetPx, int ancestorPaddingPx) {
        return Math.max(0, requestedInsetPx - Math.max(0, ancestorPaddingPx));
    }

    private void setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            boolean imeNow = insets.isVisible(WindowInsetsCompat.Type.ime()) && ime.bottom > sys.bottom;
            int bottomPad = Math.max(sys.bottom, ime.bottom);

            // BaseActivity attaches its inset listener to the framework content frame before
            // AppCompat's setContentView() installs subDecor and moves android.R.id.content to a
            // nested ContentFrameLayout. Walk all ancestor Views to avoid double-applying insets.
            int ancestorLeft = 0;
            int ancestorTop = 0;
            int ancestorRight = 0;
            int ancestorBottom = 0;
            for (android.view.ViewParent p = v.getParent(); p instanceof View; p = p.getParent()) {
                View pv = (View) p;
                ancestorLeft += pv.getPaddingLeft();
                ancestorTop += pv.getPaddingTop();
                ancestorRight += pv.getPaddingRight();
                ancestorBottom += pv.getPaddingBottom();
            }

            int needLeft = computeRemainingInsetPadding(sys.left, ancestorLeft);
            int needTop = computeRemainingInsetPadding(sys.top, ancestorTop);
            int needRight = computeRemainingInsetPadding(sys.right, ancestorRight);
            int needBottom = computeRemainingInsetPadding(bottomPad, ancestorBottom);

            if (v.getPaddingLeft() != needLeft || v.getPaddingTop() != needTop
                    || v.getPaddingRight() != needRight || v.getPaddingBottom() != needBottom) {
                v.setPadding(needLeft, needTop, needRight, needBottom);
            }

            boolean imeChanged = (imeNow != keyboardVisible);
            keyboardVisible = imeNow;

            // Estimate true workspace height immediately for the upcoming layout pass when
            // transitioning IME visibility or before first layout; otherwise preserve real height.
            int currentWsInnerH = Math.max(0,
                    workspaceArea.getHeight() - workspaceArea.getPaddingTop() - workspaceArea.getPaddingBottom());
            if (imeChanged || currentWsInnerH <= 0) {
                View decor = v.getRootView();
                int totalH = decor != null && decor.getHeight() > 0 ? decor.getHeight() : v.getHeight();
                if (totalH > 0) {
                    float density = rootView.getResources().getDisplayMetrics().density;
                    int topChromeH = topChrome.getVisibility() == View.VISIBLE
                            ? (topChrome.getHeight() > 0 ? topChrome.getHeight() : Math.round(56 * density))
                            : 0;
                    int progH = (progressBar != null && progressBar.getVisibility() == View.VISIBLE)
                            ? progressBar.getHeight() : 0;
                    int wsPadTop = workspaceArea.getPaddingTop();
                    int wsPadBottom = workspaceArea.getPaddingBottom();
                    int effectiveTopInset = Math.max(sys.top, ancestorTop + needTop);
                    int effectiveBottomInset = Math.max(bottomPad, ancestorBottom + needBottom);
                    estimatedWorkspaceHeightPx = Math.max(0,
                            totalH - effectiveTopInset - effectiveBottomInset
                                    - topChromeH - progH - wsPadTop - wsPadBottom);
                }
            } else {
                estimatedWorkspaceHeightPx = currentWsInnerH;
            }

            applyState();
            if (imeChanged && viewportResizeListener != null) {
                v.post(() -> viewportResizeListener.onViewportResized(keyboardVisible));
            }
            return insets;
        });
    }
}
