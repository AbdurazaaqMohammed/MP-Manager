package io.github.abdurazaaqmohammed.ui.main;

import android.os.Bundle;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;

import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/**
 * W-13 pass 2 (R05): pane split divider controller extracted from MainActivity.
 * Ratio and drag fields relocate here. Bodies byte-identical; instance access
 * goes through {@code main}.
 */
final class PaneSplitController {
    private final MainActivity main;

    static final String STATE_PANE_SPLIT_RATIO = "pane_split_ratio";
    static final float DEFAULT_PANE_SPLIT_RATIO = 0.5f;
    private static final String PREF_PANE_SPLIT_RATIO = "pane_split_ratio";
    private static final int MIN_PANE_WIDTH_DP = 112;

    private float paneSplitRatio = DEFAULT_PANE_SPLIT_RATIO;
    private float paneDividerDragStartX;
    private float paneDividerDragStartRatio;
    private boolean paneDividerDragging;
    private boolean paneResizeMode;

    PaneSplitController(MainActivity main) {
        this.main = main;
    }

    float paneSplitRatio() {
        return paneSplitRatio;
    }

    void setupPaneDivider(@Nullable Bundle savedInstanceState) {
        LinearLayout panesRow = main.findViewById(R.id.panesRow);
        View dividerHandle = main.findViewById(R.id.panesDividerHandle);
        if (panesRow == null || dividerHandle == null) return;
        UiStorePort.Store preferences = UiPortsPrefs.uiStore()
                        .open(main.getPackageName() + "_preferences");
        float storedRatio = preferences.getFloat(PREF_PANE_SPLIT_RATIO, DEFAULT_PANE_SPLIT_RATIO);
        paneSplitRatio = savedInstanceState == null
                ? storedRatio
                : savedInstanceState.getFloat(STATE_PANE_SPLIT_RATIO, storedRatio);
        dividerHandle.setContentDescription(main.getString(R.string.resize_panes));
        setupPaneResizeExitButton();
        setPaneResizeMode(false);
        panesRow.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> applyPaneSplitRatio());
        panesRow.post(this::applyPaneSplitRatio);
    }
    private void setupPaneResizeExitButton() {
        View mainView = main.findViewById(R.id.main);
        if (!(mainView instanceof RelativeLayout)) return;

        MaterialButton stopButton = UiButtons.createIcon(
                main, R.drawable.baseline_check_circle_24, R.string.done_resizing_panes);
        stopButton.setId(R.id.paneResizeExitButton);
        stopButton.setElevation(UiButtons.dp(main, 6));
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.addRule(RelativeLayout.CENTER_HORIZONTAL);
        params.addRule(RelativeLayout.ABOVE, R.id.bottomBarContainer);
        params.bottomMargin = main.getResources().getDimensionPixelSize(R.dimen.mp_space_md);
        ((RelativeLayout) mainView).addView(stopButton, params);
        stopButton.setOnClickListener(view -> setPaneResizeMode(false));
    }
    public void setPaneResizeMode(boolean enabled) {
        View dividerHandle = main.findViewById(R.id.panesDividerHandle);
        if (dividerHandle == null) return;

        paneResizeMode = enabled;
        // Keep the divider line visible while resize mode is off.
        dividerHandle.setVisibility(View.VISIBLE);
        ViewGroup.LayoutParams handleLp = dividerHandle.getLayoutParams();
        if (handleLp != null) {
            handleLp.width = enabled
                    ? main.getResources().getDimensionPixelSize(R.dimen.mp_touch_target)
                    : Math.max(1, (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 1,
                            main.getResources().getDisplayMetrics()));
            dividerHandle.setLayoutParams(handleLp);
        }
        View dragIcon = dividerHandle.findViewById(R.id.panesDividerDragIcon);
        if (dragIcon != null) {
            dragIcon.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
        dividerHandle.setClickable(enabled);
        dividerHandle.setFocusable(enabled);
        if (enabled) {
            dividerHandle.setOnTouchListener(this::handlePaneDividerTouch);
            dividerHandle.setOnKeyListener(this::handlePaneDividerKey);
        } else {
            dividerHandle.setOnTouchListener(null);
            dividerHandle.setOnKeyListener(null);
            paneDividerDragging = false;
            if (dividerHandle.getParent() != null) {
                dividerHandle.getParent().requestDisallowInterceptTouchEvent(false);
            }
        }

        View stopButton = main.findViewById(R.id.paneResizeExitButton);
        if (stopButton != null) {
            stopButton.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
        LinearLayout panesRow = main.findViewById(R.id.panesRow);
        if (panesRow != null) {
            applyPaneSplitRatio();
            panesRow.post(this::applyPaneSplitRatio);
        }
    }
    private boolean handlePaneDividerTouch(View view, MotionEvent event) {
        if (!paneResizeMode) return false;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                paneDividerDragStartX = event.getRawX();
                paneDividerDragStartRatio = paneSplitRatio;
                paneDividerDragging = true;
                if (view.getParent() != null) {
                    view.getParent().requestDisallowInterceptTouchEvent(true);
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                updatePaneSplitRatioFromTouch(event.getRawX());
                return true;
            case MotionEvent.ACTION_UP:
                updatePaneSplitRatioFromTouch(event.getRawX());
                paneDividerDragging = false;
                persistPaneSplitRatio();
                if (view.getParent() != null) {
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                paneDividerDragging = false;
                persistPaneSplitRatio();
                if (view.getParent() != null) {
                    view.getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            default:
                return true;
        }
    }
    private boolean handlePaneDividerKey(View view, int keyCode, KeyEvent event) {
        if (!paneResizeMode) return false;
        if (keyCode != KeyEvent.KEYCODE_DPAD_LEFT && keyCode != KeyEvent.KEYCODE_DPAD_RIGHT) {
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_UP) {
            persistPaneSplitRatio();
            return true;
        }
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;

        LinearLayout panesRow = main.findViewById(R.id.panesRow);
        if (panesRow == null) return false;
        boolean isRtl = panesRow.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        float direction = keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1f : -1f;
        if (isRtl) direction = -direction;
        int availableWidth = panesRow.getWidth() - paneDividerWidth(view);
        paneSplitRatio = clampPaneSplitRatio(paneSplitRatio + direction * 0.02f, availableWidth);
        applyPaneSplitRatio();
        return true;
    }
    private int paneDividerWidth(View dividerHandle) {
        if (dividerHandle.getVisibility() == View.GONE) return 0;
        ViewGroup.LayoutParams params = dividerHandle.getLayoutParams();
        if (params != null && params.width >= 0) return params.width;
        return dividerHandle.getWidth();
    }
    private void updatePaneSplitRatioFromTouch(float rawX) {
        LinearLayout panesRow = main.findViewById(R.id.panesRow);
        View dividerHandle = main.findViewById(R.id.panesDividerHandle);
        if (!paneDividerDragging || panesRow == null || dividerHandle == null) return;
        int availableWidth = panesRow.getWidth() - paneDividerWidth(dividerHandle);
        if (availableWidth <= 0) return;

        float movement = rawX - paneDividerDragStartX;
        if (panesRow.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) movement = -movement;
        paneSplitRatio = clampPaneSplitRatio(
                paneDividerDragStartRatio + movement / availableWidth, availableWidth);
        applyPaneSplitRatio();
    }
    private float clampPaneSplitRatio(float ratio, int availableWidth) {
        if (availableWidth <= 0) return DEFAULT_PANE_SPLIT_RATIO;
        if (Float.isNaN(ratio) || Float.isInfinite(ratio)) ratio = DEFAULT_PANE_SPLIT_RATIO;
        int requestedMinimum = Math.round(MIN_PANE_WIDTH_DP * main.getResources().getDisplayMetrics().density);
        int minimumWidth = Math.min(requestedMinimum, availableWidth / 2);
        float minimumRatio = minimumWidth / (float) availableWidth;
        return Math.max(minimumRatio, Math.min(1f - minimumRatio, ratio));
    }
    private void applyPaneSplitRatio() {
        LinearLayout panesRow = main.findViewById(R.id.panesRow);
        View dividerHandle = main.findViewById(R.id.panesDividerHandle);
        View pane1 = main.findViewById(R.id.swipeRefreshPane1);
        View pane2 = main.findViewById(R.id.swipeRefreshPane2);
        if (panesRow == null || dividerHandle == null || pane1 == null || pane2 == null) return;

        int availableWidth = panesRow.getWidth() - paneDividerWidth(dividerHandle);
        if (availableWidth <= 0) return;
        paneSplitRatio = clampPaneSplitRatio(paneSplitRatio, availableWidth);
        int requestedMinimum = Math.round(MIN_PANE_WIDTH_DP * main.getResources().getDisplayMetrics().density);
        int minimumWidth = Math.min(requestedMinimum, availableWidth / 2);
        int pane1Width = Math.round(availableWidth * paneSplitRatio);
        pane1Width = Math.max(minimumWidth, Math.min(availableWidth - minimumWidth, pane1Width));
        setPaneWidth(pane1, pane1Width);
        setPaneWidth(pane2, availableWidth - pane1Width);
    }

    private void setPaneWidth(View pane, int width) {
        ViewGroup.LayoutParams layoutParams = pane.getLayoutParams();
        if (!(layoutParams instanceof LinearLayout.LayoutParams)) return;
        LinearLayout.LayoutParams paneParams = (LinearLayout.LayoutParams) layoutParams;
        if (paneParams.width == width && paneParams.weight == 0f) return;
        paneParams.width = width;
        paneParams.weight = 0f;
        pane.setLayoutParams(paneParams);
    }

    private void persistPaneSplitRatio() {
        UiPortsPrefs.uiStore()
                .open(main.getPackageName() + "_preferences").edit()
                .putFloat(PREF_PANE_SPLIT_RATIO, paneSplitRatio)
                .apply();
    }
}
