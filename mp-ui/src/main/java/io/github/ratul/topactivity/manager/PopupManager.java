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

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.provider.Settings;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Pair;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.slider.Slider;

import java.lang.ref.WeakReference;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.ratul.topactivity.extensions.GenericExtensions;
import io.github.ratul.topactivity.repository.DataRepository;
import io.github.ratul.topactivity.repository.ServiceState;
import io.github.ratul.topactivity.services.AccessibilityMonitoringService;
import io.github.ratul.topactivity.services.PackageMonitoringService;
import io.github.ratul.topactivity.utils.ClipboardFeedback;
import io.github.ratul.topactivity.utils.DatabaseUtil;
import io.github.ratul.topactivity.utils.PermissionUtil;
import io.github.ratul.topactivity.utils.UiAnalysisState;
import io.github.ratul.topactivity.utils.WindowManagerUtil;

public class PopupManager {

    private static final String TAG = "UiAnalysis";

    private final Context context;
    private final WeakReference<Activity> activityRef;
    private final Context overlayContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final InspectOverlayManager inspectOverlayManager;
    private final WindowManager windowManager;

    private View baseView;
    private View bubbleView;
    private WindowManager.LayoutParams recordingParams;
    private WindowManager.LayoutParams bubbleParams;
    private MaterialButton inspectBtn;
    private MaterialButton settingsBtn;
    private MaterialButton minimizeBtn;
    private MaterialButton closeBtn;
    private LinearLayout transparencyPanel;
    private TextView transparencyValue;
    private TextView appNameView;
    private TextView packageNameView;
    private TextView classNameView;
    private int transparency;
    private boolean minimized;
    private boolean configCallbacksRegistered;
    private double recordingScaleFactor = 1.0;

    private final ComponentCallbacks configCallbacks = new ComponentCallbacks() {
        @Override
        public void onConfigurationChanged(Configuration newConfig) {
            reclampWindowsAfterRotation();
        }

        @Override
        public void onLowMemory() {
        }
    };

    private final DataRepository.StateListener stateListener = this::onStateChanged;

    public PopupManager(Context context) {
        Context appContext = context.getApplicationContext();
        this.context = appContext != null ? appContext : context;
        this.activityRef = context instanceof Activity
                ? new WeakReference<>((Activity) context)
                : null;
        this.overlayContext = ThemeRegistry.overlayContext(this.context);
        this.inspectOverlayManager = new InspectOverlayManager(this.context);
        this.windowManager = (WindowManager) this.context.getSystemService(Context.WINDOW_SERVICE);
    }

    public void show() {
        if (baseView != null || bubbleView != null) return;
        // Stop here when the overlay permission is missing.
        if (!Settings.canDrawOverlays(context)) {
            showToast(context.getString(R.string.inspect_unavailable));
            return;
        }
        AccessibilityMonitoringService accessibilityService = AccessibilityMonitoringService.getInstance();
        if (accessibilityService == null && !PrivilegeManager.Permissions.hasAccessibility(context)) {
            requestAccessibilityPermission();
        }
        Context viewContext = overlayContext != null ? overlayContext : context;
        View view = LayoutInflater.from(viewContext).inflate(R.layout.layout_activity_info, null);
        baseView = view;
        applyFontRecursively(view);

        Pair<Integer, Integer> screenSize = GenericExtensions.getScreenSize(windowManager);
        int displayWidth = screenSize.first;
        recordingScaleFactor = mapPreferenceToWindowSize(DatabaseUtil.getWindowSize());
        int viewSize = Math.max(1, Math.min(displayWidth,
                (int) Math.round(displayWidth * recordingScaleFactor)));
        transparency = DatabaseUtil.getUiAnalysisOverlayTransparency();

        WindowManager.LayoutParams layoutParams = WindowManagerUtil.getLayoutParams();
        layoutParams.gravity = Gravity.TOP | Gravity.START;
        layoutParams.width = viewSize;
        layoutParams.alpha = overlayAlpha();
        recordingParams = layoutParams;

        appNameView = view.findViewById(R.id.app_name);
        packageNameView = view.findViewById(R.id.package_name);
        classNameView = view.findViewById(R.id.class_name);
        transparencyPanel = view.findViewById(R.id.transparencyPanel);
        transparencyValue = view.findViewById(R.id.transparencyValue);
        FrameLayout sliderHost = view.findViewById(R.id.transparencySliderHost);
        ViewGroup actions = view.findViewById(R.id.recordingActions);

        inspectBtn = UiButtons.createIcon(viewContext, R.drawable.ic_overlay_inspect,
                R.string.inspect_mode);
        inspectBtn.setId(R.id.inspectBtn);
        settingsBtn = UiButtons.createIcon(viewContext, R.drawable.baseline_settings_24,
                R.string.ui_analysis_transparency_settings);
        settingsBtn.setId(R.id.settingsBtn);
        minimizeBtn = UiButtons.createIcon(viewContext, R.drawable.baseline_compress_24,
                R.string.ui_analysis_minimize);
        minimizeBtn.setId(R.id.minimizeBtn);
        closeBtn = UiButtons.createIcon(viewContext, R.drawable.close_24px,
                R.string.ui_analysis_close);
        closeBtn.setId(R.id.closeBtn);
        actions.addView(settingsBtn);
        actions.addView(minimizeBtn);
        actions.addView(closeBtn);
        actions.addView(inspectBtn);

        Slider slider = MpFields.integerSlider(viewContext,
                UiAnalysisState.OVERLAY_TRANSPARENCY_MIN,
                UiAnalysisState.OVERLAY_TRANSPARENCY_MAX,
                transparency, value -> {
                    transparency = value;
                    updateTransparencyViews();
                    applyTransparency();
                    DatabaseUtil.setUiAnalysisOverlayTransparency(value);
                });
        slider.setContentDescription(viewContext.getString(R.string.ui_analysis_transparency_slider));
        sliderHost.addView(slider, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        updateTransparencyViews();

        settingsBtn.setOnClickListener(v -> toggleTransparencyPanel());
        minimizeBtn.setOnClickListener(v -> minimizeToBubble());
        closeBtn.setOnClickListener(v -> closeOverlay());
        inspectBtn.setOnClickListener(v -> toggleInspectOverlay());

        View.OnLongClickListener copyListener = v -> {
            TextView textView = (TextView) v;
            int message;
            if (v.getId() == R.id.package_name) {
                message = R.string.package_copied;
            } else if (v.getId() == R.id.class_name) {
                message = R.string.class_copied;
            } else {
                message = R.string.copied;
            }
            ClipboardFeedback.copyString(context, GenericExtensions.value(textView), context.getString(message));
            return true;
        };
        packageNameView.setOnLongClickListener(copyListener);
        classNameView.setOnLongClickListener(copyListener);

        inspectOverlayManager.setOnHideListener(() -> {
            if (inspectBtn != null) inspectBtn.setIconResource(R.drawable.ic_overlay_inspect);
        });

        view.setOnTouchListener(new DragTouchManager(windowManager, layoutParams));
        view.measure(View.MeasureSpec.makeMeasureSpec(viewSize, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        OverlayWindowGeometry.Position initial = OverlayWindowGeometry.centered(
                viewSize, view.getMeasuredHeight(), screenSize.first, screenSize.second);
        layoutParams.x = initial.x;
        layoutParams.y = initial.y;
        try {
            windowManager.addView(baseView, layoutParams);
        } catch (RuntimeException e) {
            baseView = null;
            recordingParams = null;
            inspectBtn = null;
            settingsBtn = null;
            minimizeBtn = null;
            closeBtn = null;
            transparencyPanel = null;
            transparencyValue = null;
            appNameView = null;
            packageNameView = null;
            classNameView = null;
            showToast(context.getString(R.string.inspect_unavailable));
            return;
        }

        if (!configCallbacksRegistered) {
            // Use the application context. Activity relaunch must not
            // drop the rotation reclamp registration.
            context.registerComponentCallbacks(configCallbacks);
            configCallbacksRegistered = true;
        }
        view.addOnLayoutChangeListener((v, left, top, right, bottom,
                                        oldLeft, oldTop, oldRight, oldBottom) -> {
            if (v == baseView && !minimized) clampRecordingPanel();
        });
        bindState(DataRepository.getInstance().getAppState());
        DataRepository.getInstance().addListener(stateListener);
    }

    private void clampRecordingPanel() {
        if (baseView == null || recordingParams == null || windowManager == null) return;
        if (!baseView.isAttachedToWindow()) return;
        Pair<Integer, Integer> screen = GenericExtensions.getScreenSize(windowManager);
        int width = Math.max(1, Math.min(screen.first,
                recordingParams.width > 0 ? recordingParams.width : baseView.getWidth()));
        int height = Math.max(baseView.getHeight(), baseView.getMeasuredHeight());
        if (height <= 0) height = dp(48);
        OverlayWindowGeometry.Position clamped = OverlayWindowGeometry.clamp(
                recordingParams.x, recordingParams.y, width, height, screen.first, screen.second);
        if (clamped.x == recordingParams.x && clamped.y == recordingParams.y) return;
        recordingParams.x = clamped.x;
        recordingParams.y = clamped.y;
        try {
            windowManager.updateViewLayout(baseView, recordingParams);
        } catch (RuntimeException ignored) {
        }
    }

    private void toggleTransparencyPanel() {
        if (transparencyPanel == null) return;
        boolean show = transparencyPanel.getVisibility() != View.VISIBLE;
        transparencyPanel.setVisibility(show ? View.VISIBLE : View.GONE);
        if (settingsBtn != null) settingsBtn.setSelected(show);
    }

    private void updateTransparencyViews() {
        if (transparencyValue == null) return;
        transparencyValue.setText(context.getString(
                R.string.ui_analysis_transparency_value, transparency));
    }

    private float overlayAlpha() {
        // Keep a small visible floor at 100% so the recording panel stays recoverable.
        return Math.max(0.05f, UiAnalysisState.alphaForTransparency(transparency));
    }

    private void applyTransparency() {
        if (baseView == null || recordingParams == null) return;
        recordingParams.alpha = overlayAlpha();
        if (!baseView.isAttachedToWindow()) return;
        try {
            windowManager.updateViewLayout(baseView, recordingParams);
        } catch (RuntimeException ignored) {
        }
    }

    private void toggleInspectOverlay() {
        if (inspectOverlayManager.isShowing()) {
            inspectOverlayManager.hide();
            if (inspectBtn != null) inspectBtn.setIconResource(R.drawable.ic_overlay_inspect);
            showToast(context.getString(R.string.inspect_stopped));
            return;
        }
        if (AccessibilityMonitoringService.getInstance() == null) {
            requestAccessibilityPermission();
            return;
        }
        showToast(context.getString(R.string.tap_view_to_inspect));
        baseView.post(() -> {
            if (baseView == null) return;
            inspectOverlayManager.show();
            if (inspectOverlayManager.isShowing()) {
                raiseRecordingPanelAboveInspectOverlay();
                if (inspectBtn != null) {
                    inspectBtn.setIconResource(R.drawable.ic_overlay_inspect_active);
                }
            }
        });
    }

    private void raiseRecordingPanelAboveInspectOverlay() {
        if (baseView == null || recordingParams == null || minimized) return;
        if (!baseView.isAttachedToWindow()) return;
        recordingParams.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        recordingParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try {
            windowManager.removeViewImmediate(baseView);
        } catch (RuntimeException e) {
            Log.w(TAG, "recording panel detach failed", e);
            return;
        }
        try {
            windowManager.addView(baseView, recordingParams);
        } catch (RuntimeException e) {
            Log.e(TAG, "recording panel reattach failed", e);
            hide();
        }
    }

    private void requestAccessibilityPermission() {
        Activity activity = currentActivity();
        if (activity instanceof AppCompatActivity appCompatActivity) {
            PermissionUtil.requestAccessibilityPermission(appCompatActivity);
            return;
        }
        try {
            context.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException ignored) {
        }
    }

    private Activity currentActivity() {
        Activity activity = activityRef == null ? null : activityRef.get();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return null;
        return activity;
    }

    private void showToast(String message) {
        Activity activity = currentActivity();
        ClipboardFeedback.showToast(activity != null ? activity : context, message);
    }

    private void closeOverlay() {
        if (inspectOverlayManager.isShowing()) {
            inspectOverlayManager.hide();
        }
        if (inspectBtn != null) inspectBtn.setIconResource(R.drawable.ic_overlay_inspect);
        boolean disableAccessibility = UiAnalysisState.shouldDisableOnStop(
                DatabaseUtil.isUiAnalysisAutoDisableOnStop(),
                DatabaseUtil.wasUiAnalysisStartedViaOneClick());
        // Clear the one-click flag on every stop path. Capture it first.
        DatabaseUtil.setUiAnalysisStartedViaOneClick(false);
        DataRepository.getInstance().updateStatus(false);
        try {
            context.stopService(new Intent(context, PackageMonitoringService.class));
        } catch (RuntimeException ignored) {
        }
        if (!disableAccessibility) return;
        AppExecutors.io().execute(() -> {
            boolean disabled = false;
            try {
                disabled = PrivilegeManager.Permissions.disableAccessibilityViaRoot(context);
            } catch (RuntimeException ignored) {
            }
            if (!disabled) {
                mainHandler.post(() -> showToast(
                        context.getString(R.string.ui_analysis_disable_unavailable)));
            }
        });
    }

    private void minimizeToBubble() {
        if (baseView == null || bubbleView != null || minimized) return;
        if (inspectOverlayManager.isShowing()) inspectOverlayManager.hide();
        ViewGroup.LayoutParams current = baseView.getLayoutParams();
        if (current instanceof WindowManager.LayoutParams params) recordingParams = params;
        try {
            windowManager.removeViewImmediate(baseView);
        } catch (RuntimeException e) {
            return;
        }
        minimized = true;

        Context bubbleBase = overlayContext != null ? overlayContext : context;
        // Blue circular control is a fixed recognition cue over arbitrary apps.
        Context bubbleContext = new ContextThemeWrapper(bubbleBase, R.style.ThemeOverlay_Accent_Blue_Light);
        MaterialButton bubble = UiButtons.createIcon(bubbleContext, R.drawable.ic_overlay_inspect,
                R.string.ui_analysis_minimized_bubble);
        bubble.setId(R.id.minimizedBubble);
        int size = dp(56);
        bubble.setMinWidth(size);
        bubble.setMinimumWidth(size);
        bubble.setMinHeight(size);
        bubble.setMinimumHeight(size);
        bubble.setInsetTop(0);
        bubble.setInsetBottom(0);
        bubble.setPadding(0, 0, 0, 0);
        bubble.setCornerRadius(dp(28));
        bubble.setIconSize(dp(28));
        int primary = MaterialColors.getColor(bubbleContext,
                com.google.android.material.R.attr.colorPrimary, 0xFF1565C0);
        int onPrimary = MaterialColors.getColor(bubbleContext,
                com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);
        bubble.setBackgroundTintList(ColorStateList.valueOf(primary));
        bubble.setIconTint(ColorStateList.valueOf(onPrimary));

        WindowManager.LayoutParams params = WindowManagerUtil.getLayoutParams();
        params.width = size;
        params.height = size;
        params.gravity = Gravity.TOP | Gravity.START;
        Pair<Integer, Integer> screen = GenericExtensions.getScreenSize(windowManager);
        params.x = Math.max(0, screen.first - size);
        params.y = Math.max(dp(48), screen.second / 3);
        bubbleParams = params;

        try {
            windowManager.addView(bubble, params);
        } catch (RuntimeException e) {
            bubbleParams = null;
            minimized = false;
            try {
                if (recordingParams != null) windowManager.addView(baseView, recordingParams);
            } catch (RuntimeException ignored) {
                hide();
            }
            return;
        }
        bubbleView = bubble;
        bubble.setOnClickListener(v -> restoreFromBubble());
        bubble.setOnTouchListener(createBubbleTouchListener(bubble, params, size));
    }

    @SuppressLint("ClickableViewAccessibility")
    private View.OnTouchListener createBubbleTouchListener(View bubble,
                                                           WindowManager.LayoutParams params,
                                                           int bubbleSize) {
        final int slop = ViewConfiguration.get(context).getScaledTouchSlop();
        return new View.OnTouchListener() {
            private float downRawX;
            private float downRawY;
            private int startX;
            private int startY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downRawX = event.getRawX();
                        downRawY = event.getRawY();
                        startX = params.x;
                        startY = params.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = Math.round(event.getRawX() - downRawX);
                        int dy = Math.round(event.getRawY() - downRawY);
                        if (Math.abs(dx) > slop || Math.abs(dy) > slop) moved = true;
                        if (moved) {
                            Pair<Integer, Integer> screen = GenericExtensions.getScreenSize(windowManager);
                            int width = bubble.getWidth() > 0 ? bubble.getWidth() : bubbleSize;
                            int height = bubble.getHeight() > 0 ? bubble.getHeight() : bubbleSize;
                            params.x = clamp(startX + dx, 0, Math.max(0, screen.first - width));
                            params.y = clamp(startY + dy, 0, Math.max(0, screen.second - height));
                            try {
                                windowManager.updateViewLayout(bubble, params);
                            } catch (RuntimeException ignored) {
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) v.performClick();
                        else snapBubbleToEdge(bubble, params, bubbleSize);
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        if (moved) snapBubbleToEdge(bubble, params, bubbleSize);
                        return true;
                    default:
                        return false;
                }
            }
        };
    }

    private void snapBubbleToEdge(View bubble, WindowManager.LayoutParams params, int bubbleSize) {
        Pair<Integer, Integer> screen = GenericExtensions.getScreenSize(windowManager);
        int width = bubble.getWidth() > 0 ? bubble.getWidth() : bubbleSize;
        int height = bubble.getHeight() > 0 ? bubble.getHeight() : bubbleSize;
        int maxX = Math.max(0, screen.first - width);
        int maxY = Math.max(0, screen.second - height);
        params.x = params.x <= maxX / 2 ? 0 : maxX;
        params.y = clamp(params.y, 0, maxY);
        try {
            windowManager.updateViewLayout(bubble, params);
        } catch (RuntimeException ignored) {
        }
    }

    private void reclampWindowsAfterRotation() {
        if (bubbleView != null && bubbleParams != null) {
            int bubbleSize = bubbleView.getWidth() > 0 ? bubbleView.getWidth() : dp(56);
            snapBubbleToEdge(bubbleView, bubbleParams, bubbleSize);
        }
        if (baseView != null && recordingParams != null) {
            Pair<Integer, Integer> screen = GenericExtensions.getScreenSize(windowManager);
            recordingParams.width = Math.max(1, Math.min(screen.first,
                    (int) Math.round(screen.first * recordingScaleFactor)));
            int panelHeight = Math.max(baseView.getHeight(), baseView.getMeasuredHeight());
            if (panelHeight <= 0) panelHeight = dp(96);
            OverlayWindowGeometry.Position clamped = OverlayWindowGeometry.clamp(
                    recordingParams.x, recordingParams.y, recordingParams.width,
                    panelHeight, screen.first, screen.second);
            recordingParams.x = clamped.x;
            recordingParams.y = clamped.y;
            if (!minimized && baseView.isAttachedToWindow()) {
                try {
                    windowManager.updateViewLayout(baseView, recordingParams);
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    private void restoreFromBubble() {
        View oldBubble = bubbleView;
        bubbleView = null;
        if (oldBubble != null) removeViewSafely(oldBubble);
        bubbleParams = null;
        if (baseView == null) {
            minimized = false;
            hide();
            return;
        }
        if (!baseView.isAttachedToWindow()) {
            if (recordingParams == null) recordingParams = WindowManagerUtil.getLayoutParams();
            recordingParams.alpha = overlayAlpha();
            try {
                windowManager.addView(baseView, recordingParams);
            } catch (RuntimeException e) {
                minimized = false;
                hide();
                return;
            }
        }
        minimized = false;
        applyTransparency();
        baseView.post(this::clampRecordingPanel);
    }

    private void bindState(ServiceState serviceState) {
        if (serviceState == null || appNameView == null || packageNameView == null
                || classNameView == null) {
            return;
        }
        String defaultAppName = context.getString(android.R.string.unknownName);
        boolean isPackageChanged = !serviceState.getPkg().equals(
                GenericExtensions.value(packageNameView));
        boolean isClassChanged = !serviceState.getCls().equals(
                GenericExtensions.value(classNameView));

        if (isClassChanged) classNameView.setText(serviceState.getCls());
        if (isPackageChanged) {
            packageNameView.setText(serviceState.getPkg());
            appNameView.setText(defaultAppName);
            final String pkg = serviceState.getPkg();
            mainHandler.post(() -> AppExecutors.io().execute(() -> {
                String fetched = getAppName(pkg);
                final String label = fetched != null ? fetched : defaultAppName;
                mainHandler.post(() -> {
                    if (appNameView != null && pkg.equals(
                            GenericExtensions.value(packageNameView))) {
                        appNameView.setText(label);
                    }
                });
            }));
        }
    }

    private void onStateChanged(ServiceState state) {
        if (state == null || !state.isRunning()) {
            hide();
            return;
        }
        bindState(state);
    }

    private void hide() {
        inspectOverlayManager.hide();
        removeViewSafely(baseView);
        removeViewSafely(bubbleView);
        baseView = null;
        bubbleView = null;
        recordingParams = null;
        bubbleParams = null;
        inspectBtn = null;
        settingsBtn = null;
        minimizeBtn = null;
        closeBtn = null;
        transparencyPanel = null;
        transparencyValue = null;
        appNameView = null;
        packageNameView = null;
        classNameView = null;
        minimized = false;
        DataRepository.getInstance().removeListener(stateListener);
        if (configCallbacksRegistered) {
            context.unregisterComponentCallbacks(configCallbacks);
            configCallbacksRegistered = false;
        }
    }

    private void removeViewSafely(View view) {
        if (view == null) return;
        try {
            windowManager.removeViewImmediate(view);
        } catch (RuntimeException e) {
            Log.w(TAG, "overlay view remove failed", e);
        }
    }

    private String getAppName(String pkg) {
        try {
            PackageManager pm = context.getPackageManager();
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(info).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private void applyFontRecursively(View view) {
        if (view instanceof TextView) AppFont.applyTo((TextView) view);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyFontRecursively(group.getChildAt(i));
            }
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    public static double mapPreferenceToWindowSize(String value) {
        return switch (value) {
            case "0" -> 0.80;
            case "1" -> 0.65;
            default -> 0.50;
        };
    }
}
