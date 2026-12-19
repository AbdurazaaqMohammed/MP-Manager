package io.github.ratul.topactivity.ui;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.ratul.topactivity.extensions.ActivityExtensions;
import io.github.ratul.topactivity.services.AccessibilityMonitoringService;
import io.github.ratul.topactivity.repository.DataRepository;
import io.github.ratul.topactivity.repository.HistoryItem;
import io.github.ratul.topactivity.repository.ServiceState;
import io.github.ratul.topactivity.utils.DatabaseUtil;
import io.github.ratul.topactivity.utils.UiAnalysisState;

/**
 * Setup and active-control dialogs for the UI Analysis service.
 * All foreground UI work stays on the main thread.
 */
public final class UiAnalysisFlow {

    public interface Host {
        void startUiAnalysisService();

        void stopUiAnalysisService();

        void requestNotificationPermission();

        void feedback(CharSequence message);
    }

    private enum PendingGate {
        NONE,
        MANUAL,
        OVERLAY,
        USAGE
    }

    private final AppCompatActivity activity;
    private final Host host;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private AlertDialog setupDialog;
    private AlertDialog controlDialog;
    private TextView setupMessage;
    private TextView setupAccessibilityValue;
    private TextView setupElevatedValue;
    private ImageView setupAccessibilityIcon;
    private ImageView setupElevatedIcon;

    private TextView controlStatusValue;
    private ImageView controlStatusIcon;
    private RecyclerView historyList;
    private TextView historyEmpty;
    private HistoryAdapter historyAdapter;
    private PendingGate pendingGate = PendingGate.NONE;

    private final DataRepository.StateListener controlStateListener = state -> {
        if (controlDialog == null || !controlDialog.isShowing()) return;
        updateControlStatus();
        renderHistory(state.getHistory());
    };

    public UiAnalysisFlow(AppCompatActivity activity, Host host) {
        this.activity = activity;
        this.host = host;
    }

    /**
     * Releases Activity-owned dialogs and the repository listener before the
     * host Activity is destroyed. The running analysis session, overlay, and
     * notification stay active.
     */
    public void onDestroy() {
        if (setupDialog != null) {
            try {
                setupDialog.dismiss();
            } catch (RuntimeException ignored) {
            }
            setupDialog = null;
        }
        if (controlDialog != null) {
            try {
                controlDialog.dismiss();
            } catch (RuntimeException ignored) {
            }
            controlDialog = null;
        }
        DataRepository.getInstance().removeListener(controlStateListener);
        pendingGate = PendingGate.NONE;
    }

    public void open() {
        if (Build.VERSION.SDK_INT < 20) return;
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (DataRepository.getInstance().getAppState().isRunning()) {
            showControlDialog();
            return;
        }
        if (PrivilegeManager.Permissions.hasAccessibility(activity)) {
            // The user enabled the service outside one-click start.
            DatabaseUtil.setUiAnalysisStartedViaOneClick(false);
            ensureReadyAndStart();
            return;
        }
        DatabaseUtil.setUiAnalysisStartedViaOneClick(false);
        showSetupDialog();
    }

    public void onResume() {
        if (pendingGate == PendingGate.NONE) return;
        PendingGate gate = pendingGate;
        pendingGate = PendingGate.NONE;
        if (gate == PendingGate.MANUAL) {
            if (PrivilegeManager.Permissions.hasAccessibility(activity)) {
                DatabaseUtil.setUiAnalysisStartedViaOneClick(false);
                ensureReadyAndStart();
            } else {
                host.feedback(activity.getString(R.string.ui_analysis_manual_not_enabled));
                showSetupDialog();
            }
            return;
        }
        if (!PrivilegeManager.Permissions.hasAccessibility(activity)) {
            return;
        }
        if (gate == PendingGate.OVERLAY) {
            if (ActivityExtensions.isSystemOverlayGranted(activity)) {
                ensureReadyAndStart();
            } else {
                host.feedback(activity.getString(R.string.ui_analysis_overlay_required));
            }
        } else if (gate == PendingGate.USAGE) {
            if (ActivityExtensions.isUsageStatsGranted(activity)) {
                ensureReadyAndStart();
            } else {
                host.feedback(activity.getString(R.string.ui_analysis_usage_required));
            }
        }
    }

    private void ensureReadyAndStart() {
        if (!PrivilegeManager.Permissions.hasAccessibility(activity)) {
            showSetupDialog();
            return;
        }
        if (needsOverlayPermission() || !ActivityExtensions.isUsageStatsGranted(activity)) {
            // Try elevated grants first. Open system settings after a failure.
            AppExecutors.io().execute(() -> {
                try {
                    PrivilegeManager.Permissions.tryAutoGrantInspector(
                            activity.getApplicationContext());
                } catch (RuntimeException ignored) {
                }
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    continueAfterGrantAttempt();
                });
            });
            return;
        }
        startWhenAccessibilityReady();
    }

    private boolean needsOverlayPermission() {
        // Mode 1 shows a notification only. It needs no overlay permission.
        return DatabaseUtil.getServiceMode().equals("0")
                && !ActivityExtensions.isSystemOverlayGranted(activity);
    }

    private void continueAfterGrantAttempt() {
        if (needsOverlayPermission()) {
            pendingGate = PendingGate.OVERLAY;
            openSettings(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + activity.getPackageName())));
            return;
        }
        if (!ActivityExtensions.isUsageStatsGranted(activity)) {
            pendingGate = PendingGate.USAGE;
            openSettings(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            return;
        }
        startWhenAccessibilityReady();
    }

    private void startWhenAccessibilityReady() {
        if (AccessibilityMonitoringService.getInstance() != null) {
            startNow();
            return;
        }
        // Wait for the accessibility service to connect. Poll off the UI thread.
        AppExecutors.io().execute(() -> {
            for (int attempt = 0; attempt < 20
                    && AccessibilityMonitoringService.getInstance() == null; attempt++) {
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            AppExecutors.runOnUiIfAlive(activity, this::startNow);
        });
    }

    private void startNow() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (DataRepository.getInstance().getAppState().isRunning()) {
            showControlDialog();
            return;
        }
        if (setupDialog != null && setupDialog.isShowing()) setupDialog.dismiss();
        host.startUiAnalysisService();
        showControlDialog();
        if (!ActivityExtensions.isNotificationGranted(activity)) {
            host.requestNotificationPermission();
        }
    }

    private void openSettings(Intent intent) {
        try {
            activity.startActivity(intent);
        } catch (RuntimeException e) {
            pendingGate = PendingGate.NONE;
            host.feedback(activity.getString(R.string.ui_analysis_open_settings_failed));
        }
    }

    private void showSetupDialog() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (setupDialog != null && setupDialog.isShowing()) {
            updateSetupStatus();
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                .setTitle(R.string.ui_analysis_setup_title);
        Context ctx = builder.getContext();

        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPaddingRelative(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4));
        scroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setupAccessibilityValue = addStatusCard(body, ctx,
                R.string.ui_analysis_status_accessibility,
                icon -> setupAccessibilityIcon = icon);
        setupElevatedValue = addStatusCard(body, ctx,
                R.string.ui_analysis_status_elevated,
                icon -> setupElevatedIcon = icon);
        updateSetupStatus();

        TextView warning = makeText(ctx, ctx.getString(R.string.ui_analysis_setup_warning),
                13f, com.google.android.material.R.attr.colorError, false);
        warning.setPaddingRelative(0, dp(ctx, 10), 0, dp(ctx, 6));
        body.addView(warning, matchWrap());

        TextView tip = makeText(ctx, ctx.getString(R.string.ui_analysis_setup_tip),
                13f, com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        tip.setPaddingRelative(0, 0, 0, dp(ctx, 10));
        body.addView(tip, matchWrap());

        MaterialSwitch autoDisable = MpFields.switchControl(ctx,
                ctx.getString(R.string.ui_analysis_auto_disable_on_stop),
                DatabaseUtil.isUiAnalysisAutoDisableOnStop(),
                checked -> DatabaseUtil.setUiAnalysisAutoDisableOnStop(checked));
        body.addView(autoDisable, matchWrap());
        TextView autoHint = makeText(ctx, ctx.getString(R.string.ui_analysis_auto_disable_hint),
                12f, com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        autoHint.setPaddingRelative(dp(ctx, 12), 0, 0, dp(ctx, 6));
        body.addView(autoHint, matchWrap());

        setupMessage = makeText(ctx, "", 13f,
                com.google.android.material.R.attr.colorError, false);
        setupMessage.setVisibility(View.GONE);
        setupMessage.setPaddingRelative(0, dp(ctx, 4), 0, 0);
        body.addView(setupMessage, matchWrap());

        builder.setView(scroll)
                .setPositiveButton(R.string.ui_analysis_one_click_start, null)
                .setNeutralButton(R.string.ui_analysis_manual_start, null)
                .setNegativeButton(R.string.ui_analysis_close, (dialog, which) -> dialog.dismiss());
        setupDialog = builder.create();
        setupDialog.setOnDismissListener(dialog -> {
            if (setupDialog == dialog) {
                setupMessage = null;
            }
        });
        setupDialog.show();
        DialogUtil.keepButtonsHorizontal(setupDialog);
        applyDialogChrome(setupDialog);
        Button positive = setupDialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive != null) positive.setOnClickListener(v -> attemptOneClick());
        Button neutral = setupDialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (neutral != null) neutral.setOnClickListener(v -> attemptManualStart());
    }

    private interface ValueSink<T> {
        void accept(T value);
    }

    private TextView addStatusCard(LinearLayout parent, Context ctx, @StringRes int labelRes,
                                   ValueSink<ImageView> iconSink) {
        MaterialCardView card = new MaterialCardView(ctx);
        card.setRadius(dp(ctx, 14));
        card.setCardElevation(0f);
        card.setCardBackgroundColor(color(ctx,
                com.google.android.material.R.attr.colorSurfaceContainer, 0xFF1F1F23));
        card.setStrokeWidth(dp(ctx, 1));
        card.setStrokeColor(color(ctx,
                com.google.android.material.R.attr.colorOutlineVariant, 0xFF49454F));
        card.setMinimumHeight(dp(ctx, 56));

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPaddingRelative(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));

        ImageView icon = new ImageView(ctx);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon, new LinearLayout.LayoutParams(dp(ctx, 24), dp(ctx, 24)));
        iconSink.accept(icon);

        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textsParams.setMarginStart(dp(ctx, 12));
        TextView label = makeText(ctx, ctx.getString(labelRes), 12f,
                com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        TextView value = makeText(ctx, "", 15f,
                com.google.android.material.R.attr.colorOnSurface, true);
        texts.addView(label);
        texts.addView(value);
        row.addView(texts, textsParams);
        card.addView(row, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(ctx, 8);
        parent.addView(card, params);
        return value;
    }

    private void updateSetupStatus() {
        boolean active = PrivilegeManager.Permissions.hasAccessibility(activity);
        boolean elevated = PrivilegeManager.Permissions.hasElevatedShell(activity);
        Context ctx = activity;
        if (setupAccessibilityValue != null) {
            setupAccessibilityValue.setText(active
                    ? R.string.ui_analysis_status_enabled : R.string.ui_analysis_status_disabled);
            if (setupAccessibilityIcon != null) {
                setupAccessibilityIcon.setImageResource(active
                        ? R.drawable.baseline_check_circle_24
                        : R.drawable.baseline_remove_circle_24);
                // Fixed semantic green for the active status checkmark.
                setupAccessibilityIcon.setImageTintList(ColorStateList.valueOf(active
                        ? 0xFF4CAF50 : color(ctx,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF9E9E9E)));
            }
        }
        if (setupElevatedValue != null) {
            setupElevatedValue.setText(elevated
                    ? R.string.ui_analysis_status_available : R.string.ui_analysis_status_unavailable);
            if (setupElevatedIcon != null) {
                setupElevatedIcon.setImageResource(elevated
                        ? R.drawable.baseline_check_circle_24
                        : R.drawable.baseline_remove_circle_24);
                setupElevatedIcon.setImageTintList(ColorStateList.valueOf(elevated
                        ? 0xFF4CAF50 : color(ctx,
                        com.google.android.material.R.attr.colorError, 0xFFBA1A1A)));
            }
        }
    }

    private void attemptManualStart() {
        DatabaseUtil.setUiAnalysisStartedViaOneClick(false);
        pendingGate = PendingGate.MANUAL;
        if (setupDialog != null) setupDialog.dismiss();
        openSettings(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    private void attemptOneClick() {
        if (!PrivilegeManager.Permissions.hasElevatedShell(activity)) {
            showSetupMessage(R.string.ui_analysis_one_click_unavailable, true);
            return;
        }
        Button positive = setupDialog == null ? null
                : setupDialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive != null) positive.setEnabled(false);
        showSetupMessage(R.string.ui_analysis_enabling, false);

        AppExecutors.io().execute(() -> {
            boolean granted = false;
            try {
                granted = PrivilegeManager.Permissions.tryAutoGrantInspector(
                        activity.getApplicationContext());
            } catch (RuntimeException ignored) {
            }
            boolean active = granted || PrivilegeManager.Permissions.hasAccessibility(activity);
            final boolean isActive = active;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (setupDialog == null || !setupDialog.isShowing()) {
                    // The user left. Do not mark a one-click start.
                    DatabaseUtil.setUiAnalysisStartedViaOneClick(false);
                    return;
                }
                Button button = setupDialog.getButton(AlertDialog.BUTTON_POSITIVE);
                if (button != null) button.setEnabled(true);
                if (!isActive) {
                    DatabaseUtil.setUiAnalysisStartedViaOneClick(false);
                    showSetupMessage(R.string.ui_analysis_one_click_failed, true);
                    updateSetupStatus();
                    return;
                }
                DatabaseUtil.setUiAnalysisStartedViaOneClick(true);
                setupDialog.dismiss();
                ensureReadyAndStart();
            });
        });
    }

    private void showSetupMessage(@StringRes int messageRes, boolean error) {
        if (setupMessage == null) return;
        setupMessage.setText(messageRes);
        setupMessage.setTextColor(color(activity, error
                ? com.google.android.material.R.attr.colorError
                : com.google.android.material.R.attr.colorPrimary, 0xFF6750A4));
        setupMessage.setVisibility(View.VISIBLE);
    }

    private void showControlDialog() {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        if (controlDialog != null && controlDialog.isShowing()) {
            updateControlStatus();
            renderHistory(DataRepository.getInstance().getAppState().getHistory());
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                .setTitle(R.string.ui_analysis_setup_title);
        Context ctx = builder.getContext();
        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPaddingRelative(dp(ctx, 4), dp(ctx, 4), dp(ctx, 4), dp(ctx, 4));
        scroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialCardView statusCard = new MaterialCardView(ctx);
        statusCard.setRadius(dp(ctx, 14));
        statusCard.setCardElevation(0f);
        statusCard.setCardBackgroundColor(color(ctx,
                com.google.android.material.R.attr.colorSurfaceContainer, 0xFF1F1F23));
        statusCard.setStrokeWidth(dp(ctx, 1));
        statusCard.setStrokeColor(color(ctx,
                com.google.android.material.R.attr.colorOutlineVariant, 0xFF49454F));
        statusCard.setMinimumHeight(dp(ctx, 56));
        statusCard.setClickable(true);
        statusCard.setFocusable(true);
        statusCard.setRippleColor(ColorStateList.valueOf(color(ctx,
                com.google.android.material.R.attr.colorPrimary, 0xFF6750A4)));

        LinearLayout statusRow = new LinearLayout(ctx);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        statusRow.setPaddingRelative(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));
        controlStatusIcon = new ImageView(ctx);
        controlStatusIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        statusRow.addView(controlStatusIcon, new LinearLayout.LayoutParams(dp(ctx, 24), dp(ctx, 24)));

        LinearLayout statusTexts = new LinearLayout(ctx);
        statusTexts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams statusTextsParams = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        statusTextsParams.setMarginStart(dp(ctx, 12));
        TextView statusLabel = makeText(ctx, ctx.getString(R.string.ui_analysis_status_accessibility),
                12f, com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        controlStatusValue = makeText(ctx, "", 15f,
                com.google.android.material.R.attr.colorOnSurface, true);
        statusTexts.addView(statusLabel);
        statusTexts.addView(controlStatusValue);
        statusRow.addView(statusTexts, statusTextsParams);
        statusCard.addView(statusRow, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        statusCard.setOnClickListener(v -> {
            if (!PrivilegeManager.Permissions.hasAccessibility(activity)) return;
            if (controlDialog != null) controlDialog.dismiss();
            // Apply the same auto-disable rule as the STOP button.
            boolean disable = UiAnalysisState.shouldDisableOnStop(
                    DatabaseUtil.isUiAnalysisAutoDisableOnStop(),
                    DatabaseUtil.wasUiAnalysisStartedViaOneClick());
            stopServiceAndMaybeDisable(disable);
        });
        body.addView(statusCard, matchWrap());

        TextView recordTitle = makeText(ctx, ctx.getString(R.string.ui_analysis_activity_record),
                14f, com.google.android.material.R.attr.colorPrimary, true);
        recordTitle.setPaddingRelative(0, dp(ctx, 12), 0, dp(ctx, 6));
        body.addView(recordTitle, matchWrap());

        historyEmpty = makeText(ctx, ctx.getString(R.string.ui_analysis_no_records),
                14f, com.google.android.material.R.attr.colorOnSurfaceVariant, false);
        historyEmpty.setPaddingRelative(0, dp(ctx, 8), 0, dp(ctx, 8));
        body.addView(historyEmpty, matchWrap());

        historyList = new RecyclerView(ctx);
        historyList.setLayoutManager(new LinearLayoutManager(ctx));
        historyList.setNestedScrollingEnabled(false);
        historyAdapter = new HistoryAdapter(ctx);
        historyList.setAdapter(historyAdapter);
        historyList.setVisibility(View.GONE);
        body.addView(historyList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 180)));

        builder.setView(scroll)
                .setNegativeButton(R.string.ui_analysis_close, (dialog, which) -> dialog.dismiss())
                .setPositiveButton(R.string.ui_analysis_stop, (dialog, which) -> {
                    boolean disable = UiAnalysisState.shouldDisableOnStop(
                            DatabaseUtil.isUiAnalysisAutoDisableOnStop(),
                            DatabaseUtil.wasUiAnalysisStartedViaOneClick());
                    stopServiceAndMaybeDisable(disable);
                });
        controlDialog = builder.create();
        controlDialog.setOnDismissListener(dialog -> {
            DataRepository.getInstance().removeListener(controlStateListener);
            if (controlDialog == dialog) {
                controlDialog = null;
                controlStatusValue = null;
                controlStatusIcon = null;
                historyList = null;
                historyEmpty = null;
                historyAdapter = null;
            }
        });
        updateControlStatus();
        renderHistory(DataRepository.getInstance().getAppState().getHistory());
        DataRepository.getInstance().addListener(controlStateListener);
        controlDialog.show();
        DialogUtil.keepButtonsHorizontal(controlDialog);
        applyDialogChrome(controlDialog);
    }

    private void updateControlStatus() {
        boolean active = PrivilegeManager.Permissions.hasAccessibility(activity);
        if (controlStatusValue != null) {
            controlStatusValue.setText(active
                    ? R.string.ui_analysis_accessibility_enabled_tap
                    : R.string.ui_analysis_status_disabled);
        }
        if (controlStatusIcon != null) {
            controlStatusIcon.setImageResource(active
                    ? R.drawable.baseline_check_circle_24
                    : R.drawable.baseline_remove_circle_24);
            controlStatusIcon.setImageTintList(ColorStateList.valueOf(active
                    // Fixed semantic green for the active status checkmark.
                    ? 0xFF4CAF50 : color(activity,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF9E9E9E)));
        }
    }

    private void renderHistory(List<HistoryItem> history) {
        if (historyAdapter == null || historyList == null || historyEmpty == null) return;
        boolean empty = history == null || history.isEmpty();
        historyAdapter.submit(empty ? new ArrayList<>() : history);
        historyList.setVisibility(empty ? View.GONE : View.VISIBLE);
        historyEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private void stopServiceAndMaybeDisable(boolean disableAccessibility) {
        // Clear the one-click flag on every stop path. Callers read it first.
        DatabaseUtil.setUiAnalysisStartedViaOneClick(false);
        boolean hadAccessibility = PrivilegeManager.Permissions.hasAccessibility(activity);
        host.stopUiAnalysisService();
        if (!disableAccessibility || !hadAccessibility) return;
        AppExecutors.io().execute(() -> {
            boolean result = false;
            try {
                result = PrivilegeManager.Permissions.disableAccessibilityViaRoot(
                        activity.getApplicationContext());
            } catch (RuntimeException ignored) {
            }
            if (!result) {
                AppExecutors.runOnUiIfAlive(activity, () -> host.feedback(
                        activity.getString(R.string.ui_analysis_disable_unavailable)));
            }
        });
    }

    private void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private static TextView makeText(Context ctx, CharSequence text, float sizeSp,
                                     int colorAttr, boolean bold) {
        TextView view = new TextView(ctx);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(MaterialColors.getColor(ctx, colorAttr, 0xFFE6E1E5));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        AppFont.applyTo(view);
        return view;
    }

    private static int color(Context ctx, int attr, int fallback) {
        return MaterialColors.getColor(ctx, attr, fallback);
    }

    private static int dp(Context ctx, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                ctx.getResources().getDisplayMetrics()));
    }

    private static LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static final class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.Holder> {
        private final Context context;
        private final List<HistoryItem> items = new ArrayList<>();

        HistoryAdapter(Context context) {
            this.context = context;
        }

        void submit(List<HistoryItem> history) {
            items.clear();
            if (history != null) items.addAll(history);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setMinimumHeight(dp(context, 48));
            row.setPaddingRelative(dp(context, 8), dp(context, 6), dp(context, 8), dp(context, 6));
            TextView pkg = makeText(context, "", 13f,
                    com.google.android.material.R.attr.colorOnSurface, true);
            TextView cls = makeText(context, "", 12f,
                    com.google.android.material.R.attr.colorOnSurfaceVariant, false);
            pkg.setSingleLine(true);
            pkg.setEllipsize(TextUtils.TruncateAt.END);
            cls.setSingleLine(true);
            cls.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(pkg);
            row.addView(cls);
            return new Holder(row, pkg, cls);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            HistoryItem item = items.get(position);
            holder.pkg.setText(item.getPkg());
            holder.cls.setText(item.getCls());
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView pkg;
            final TextView cls;

            Holder(View itemView, TextView pkg, TextView cls) {
                super(itemView);
                this.pkg = pkg;
                this.cls = cls;
            }
        }
    }
}
