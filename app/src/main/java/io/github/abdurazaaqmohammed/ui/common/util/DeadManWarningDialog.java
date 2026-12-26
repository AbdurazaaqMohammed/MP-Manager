/*
 * This file is part of MP Manager.
 *
 * MP Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Warning gate and mandatory countdown pattern adapted from OpenManager's
 * DeadManProtectionManager warning dialog flow (GPL-3.0, uamo11/OpenManager).
 */
package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.CountDownTimer;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Material 3 confirmation gate for DFROOT / "Dead Man" protected operations. Displays flagged
 * risks and enforces a mandatory 5-second countdown before enabling the confirm action button.
 */
public final class DeadManWarningDialog {

    private DeadManWarningDialog() {
    }

    /** Opens the protected-rules reference dialog. The feature side wires
     *  this once so this dialog stays free of feature imports. */
    public interface RuleDialogOpener {
        void open(@NonNull Activity activity);
    }

    private static volatile RuleDialogOpener sRuleDialogOpener;

    /** Wires the rules-dialog opener; null clears it. */
    public static void setRuleDialogOpener(@Nullable RuleDialogOpener opener) {
        sRuleDialogOpener = opener;
    }

    /**
     * Blocking confirmation helper for worker-thread file transfers (such as move/copy plans).
     * Never blocks the main looper; returns {@code true} if safe or explicitly confirmed.
     */
    public static boolean awaitConfirmFileOp(@Nullable Activity activity,
                                             @NonNull DeadManProtectionManager.OperationType op,
                                             @NonNull List<String> targets,
                                             boolean elevatedMode) {
        if (activity == null || !AppExecutors.isActivityAlive(activity)) {
            return false;
        }
        if (!DeadManProtectionManager.isEnabled(activity)) {
            return true;
        }
        DeadManProtectionManager.RiskReport report =
                DeadManProtectionManager.assessFileOperation(op, targets, elevatedMode);
        if (!report.requiresConfirmation) {
            return true;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return false;
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean confirmed = new AtomicBoolean(false);
        confirmReport(activity, report, activity.getString(R.string.dead_man_proceed),
                () -> {
                    confirmed.set(true);
                    latch.countDown();
                },
                () -> {
                    confirmed.set(false);
                    latch.countDown();
                });
        try {
            while (!latch.await(250, TimeUnit.MILLISECONDS)) {
                if (!AppExecutors.isActivityAlive(activity)) return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
        return confirmed.get() && AppExecutors.isActivityAlive(activity);
    }

    public static void confirmFileOp(@Nullable Activity activity,
                                     @NonNull DeadManProtectionManager.OperationType op,
                                     @Nullable String target,
                                     boolean elevatedMode,
                                     @NonNull Runnable onProceed) {
        confirmFileOp(activity, op,
                target == null ? Collections.emptyList() : Collections.singletonList(target),
                elevatedMode, onProceed, null);
    }

    public static void confirmFileOp(@Nullable Activity activity,
                                     @NonNull DeadManProtectionManager.OperationType op,
                                     @NonNull List<String> targets,
                                     boolean elevatedMode,
                                     @NonNull Runnable onProceed) {
        confirmFileOp(activity, op, targets, elevatedMode, onProceed, null);
    }

    public static void confirmFileOp(@Nullable Activity activity,
                                     @NonNull DeadManProtectionManager.OperationType op,
                                     @NonNull List<String> targets,
                                     boolean elevatedMode,
                                     @NonNull Runnable onProceed,
                                     @Nullable Runnable onCancelled) {
        if (activity == null || !AppExecutors.isActivityAlive(activity)) {
            if (onCancelled != null) onCancelled.run();
            return;
        }
        if (!DeadManProtectionManager.isEnabled(activity)) {
            SafetyConfirmation.start(activity, onProceed, onCancelled, SafetyConfirmation::proceed);
            return;
        }
        SafetyConfirmation.start(activity, onProceed, onCancelled, confirmation ->
                AppExecutors.io().execute(() -> {
                    try {
                        DeadManProtectionManager.RiskReport report =
                                DeadManProtectionManager.assessFileOperation(op, targets, elevatedMode);
                        DeadManProtectionManager.EnvironmentState env = report.requiresConfirmation
                                ? DeadManProtectionManager.inspectEnvironmentCached()
                                : null;
                        confirmation.runOnUi(() -> {
                            if (!report.requiresConfirmation) {
                                confirmation.proceed();
                            } else {
                                showOnUi(activity, report, activity.getString(R.string.dead_man_proceed), confirmation, env);
                            }
                        });
                    } catch (RuntimeException failure) {
                        confirmation.runOnUi(confirmation::cancel);
                    }
                }));
    }

    /**
     * Guards staged elevated writes to key system files, enforcing the Dead Man countdown when
     * enabled or falling back to standard write confirmation when disabled.
     */
    public static boolean guardSystemWrite(@NonNull Activity activity,
                                           @Nullable String targetPath,
                                           boolean needsStagingConfirm,
                                           @NonNull Runnable onProceed) {
        if (!AppExecutors.isActivityAlive(activity)) return true;
        if (targetPath == null) return false;
        if (DeadManProtectionManager.isEnabled(activity)) {
            SafetyConfirmation.start(activity, onProceed, null, confirmation ->
                    AppExecutors.io().execute(() -> {
                        try {
                            DeadManProtectionManager.RiskReport assessed = DeadManProtectionManager.assessFileOperation(
                                    DeadManProtectionManager.OperationType.WRITE_OR_MODIFY, targetPath, true);
                            if (!assessed.requiresConfirmation && !needsStagingConfirm) {
                                confirmation.runOnUi(confirmation::proceed);
                                return;
                            }
                            DeadManProtectionManager.RiskReport report = assessed.requiresConfirmation
                                    ? assessed
                                    : new DeadManProtectionManager.RiskReport(
                                            true,
                                            true,
                                            activity.getString(R.string.editor_write_system_msg, targetPath),
                                            Collections.singletonList(activity.getString(R.string.editor_write_system_msg, targetPath)),
                                            Collections.singletonList(targetPath),
                                            DeadManProtectionManager.COUNTDOWN_SECONDS);
                            DeadManProtectionManager.EnvironmentState env =
                                    DeadManProtectionManager.inspectEnvironmentCached();
                            confirmation.runOnUi(() -> showOnUi(
                                    activity, report, activity.getString(android.R.string.ok), confirmation, env));
                        } catch (RuntimeException failure) {
                            confirmation.runOnUi(confirmation::cancel);
                        }
                    }));
            return true;
        }
        if (needsStagingConfirm) {
            SafetyConfirmation.start(activity, onProceed, null, confirmation -> {
                AlertDialog dialog = BaseDialog.builder(activity)
                    .setTitle(activity.getString(R.string.editor_write_system))
                    .setMessage(activity.getString(R.string.editor_write_system_msg, targetPath))
                    .setPositiveButton(android.R.string.ok, (d, w) -> confirmation.proceed())
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
                confirmation.bindDialog(dialog, () -> { });
                dialog.show();
                DialogUtil.keepButtonsHorizontal(dialog);
                applyChrome(dialog);
            });
            return true;
        }
        return false;
    }

    public static void confirmDisableProtection(@NonNull Activity activity,
                                                @NonNull Runnable onConfirmedDisable,
                                                @Nullable Runnable onCancelledRevert) {
        DeadManProtectionManager.RiskReport report = new DeadManProtectionManager.RiskReport(
                true,
                true,
                activity.getString(R.string.dead_man_disable_warning_summary),
                Collections.singletonList(activity.getString(R.string.dead_man_disable_warning_reason)),
                Collections.emptyList(),
                DeadManProtectionManager.COUNTDOWN_SECONDS);
        confirmReport(activity, report,
                activity.getString(R.string.dead_man_disable_confirm),
                onConfirmedDisable,
                onCancelledRevert);
    }

    public static void confirmReport(@NonNull Activity activity,
                                     @NonNull DeadManProtectionManager.RiskReport report,
                                     @NonNull String proceedLabel,
                                     @NonNull Runnable onProceed,
                                     @Nullable Runnable onCancelled) {
        SafetyConfirmation.start(activity, onProceed, onCancelled, confirmation ->
                AppExecutors.io().execute(() -> {
                    try {
                        DeadManProtectionManager.EnvironmentState env =
                                DeadManProtectionManager.inspectEnvironmentCached();
                        confirmation.runOnUi(() -> showOnUi(activity, report, proceedLabel, confirmation, env));
                    } catch (RuntimeException failure) {
                        confirmation.runOnUi(confirmation::cancel);
                    }
                }));
    }

    private static void showOnUi(@NonNull Activity activity,
                                 @NonNull DeadManProtectionManager.RiskReport report,
                                 @NonNull String proceedLabel,
                                 @NonNull SafetyConfirmation confirmation,
                                 @Nullable DeadManProtectionManager.EnvironmentState cachedEnv) {

        DeadManProtectionManager.EnvironmentState env = cachedEnv != null
                ? cachedEnv
                : DeadManProtectionManager.inspectEnvironmentCached();
        boolean dfrootBanner = report.dfrootCritical || env.dfrootAtRisk;

        var builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        int pad = dp(dialogContext, 18);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(dialogContext, 10), pad, dp(dialogContext, 6));

        int surfaceBg = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorSurfaceVariant,
                MaterialColors.getColor(dialogContext, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        int errorBg = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorErrorContainer, surfaceBg);
        int onSurface = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurface, Color.WHITE);
        int errorFg = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnErrorContainer, onSurface);
        int onSurfaceVar = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY);

        if (dfrootBanner) {
            TextView banner = new TextView(dialogContext);
            banner.setPadding(dp(dialogContext, 12), dp(dialogContext, 10), dp(dialogContext, 12), dp(dialogContext, 10));
            banner.setTextSize(12.5f);
            banner.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(banner);
            banner.setTextColor(errorFg);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(dialogContext, 10));
            bg.setColor(errorBg);
            banner.setBackground(bg);
            banner.setText(env.dfrootAtRisk
                    ? env.summary
                    : activity.getString(R.string.dead_man_critical_banner));
            container.addView(banner);
        }

        TextView reasonsTv = new TextView(dialogContext);
        reasonsTv.setPadding(0, dp(dialogContext, 10), 0, dp(dialogContext, 8));
        reasonsTv.setTextSize(13.5f);
        reasonsTv.setTextColor(onSurface);
        AppFont.applyTo(reasonsTv);
        reasonsTv.setText(report.summary);
        container.addView(reasonsTv);

        if (!report.targets.isEmpty()) {
            TextView targetBox = new TextView(dialogContext);
            targetBox.setPadding(dp(dialogContext, 10), dp(dialogContext, 8), dp(dialogContext, 10), dp(dialogContext, 8));
            targetBox.setTextSize(12f);
            targetBox.setTypeface(Typeface.MONOSPACE);
            targetBox.setTextColor(onSurfaceVar);
            GradientDrawable tBg = new GradientDrawable();
            tBg.setCornerRadius(dp(dialogContext, 8));
            tBg.setColor(surfaceBg);
            targetBox.setBackground(tBg);
            StringBuilder ts = new StringBuilder();
            int limit = Math.min(report.targets.size(), 5);
            for (int i = 0; i < limit; i++) {
                if (i > 0) ts.append('\n');
                ts.append(report.targets.get(i));
            }
            if (report.targets.size() > limit) {
                ts.append("\n(+").append(report.targets.size() - limit).append(" more)");
            }
            targetBox.setText(ts.toString());
            container.addView(targetBox);
        }

        TextView hintTv = new TextView(dialogContext);
        hintTv.setPadding(0, dp(dialogContext, 10), 0, 2);
        hintTv.setTextSize(12f);
        hintTv.setTextColor(onSurfaceVar);
        AppFont.applyTo(hintTv);
        hintTv.setText(activity.getString(R.string.dead_man_countdown_hint, report.countdownSeconds));
        container.addView(hintTv);

        // AppCompat replaces custom-view LayoutParams during attachment.
        // Bound measurement instead (55% cap, 48dp minimum viewport,
        // button-panel aware), as in HardeningDialog.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(dp(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(container, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final CountDownTimer[] timerHolder = new CountDownTimer[1];

        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog dialog = builder
                .setIcon(android.R.drawable.ic_dialog_alert)
                .setTitle(report.dfrootCritical ? R.string.dead_man_title_critical : R.string.dead_man_title)
                .setView(scroll)
                .setCancelable(true)
                .setPositiveButton(activity.getString(R.string.dead_man_wait_seconds, report.countdownSeconds),
                        (d, w) -> {
                            if (timerHolder[0] != null) timerHolder[0].cancel();
                            confirmation.proceed();
                        })
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    if (timerHolder[0] != null) timerHolder[0].cancel();
                    confirmation.cancel();
                })
                .setNeutralButton(R.string.dead_man_rules_button, null)
                .create();

        dialog.setOnCancelListener(d -> {
            if (timerHolder[0] != null) timerHolder[0].cancel();
            confirmation.cancel();
        });

        confirmation.bindDialog(dialog, () -> {
            if (timerHolder[0] != null) timerHolder[0].cancel();
        });

        dialog.setOnShowListener(dlg -> confirmation.runOnUi(() -> {
            Button neutral = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
            if (neutral != null) {
                neutral.setOnClickListener(v -> {
                    RuleDialogOpener opener = sRuleDialogOpener;
                    if (opener != null) opener.open(activity);
                });
            }
            Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pos == null) { dialog.dismiss(); return; }
            pos.setEnabled(false);
            pos.setAlpha(0.55f);
            int errorText = MaterialColors.getColor(
                    dialogContext, com.google.android.material.R.attr.colorError, onSurface);
            pos.setTextColor(errorText);

            long millis = Math.max(1, report.countdownSeconds) * 1000L;
            CountDownTimer timer = new CountDownTimer(millis, 1000L) {
                @Override
                public void onTick(long millisUntilFinished) {
                    if (!AppExecutors.isActivityAlive(activity)) { confirmation.cancel(); dialog.dismiss(); return; }
                    if (!dialog.isShowing()) return;
                    int secsLeft = Math.max(1, (int) Math.ceil(millisUntilFinished / 1000.0));
                    pos.setText(activity.getString(R.string.dead_man_wait_seconds, secsLeft));
                    pos.setEnabled(false);
                    pos.setAlpha(0.55f);
                }

                @Override
                public void onFinish() {
                    if (!AppExecutors.isActivityAlive(activity)) { confirmation.cancel(); dialog.dismiss(); return; }
                    if (!dialog.isShowing()) return;
                    pos.setText(proceedLabel);
                    pos.setAlpha(1.0f);
                    pos.setEnabled(true);
                }
            };
            timerHolder[0] = timer;
            timer.start();
            DialogUtil.keepButtonsHorizontal(dialog);
        }));

        dialog.show();
        applyChrome(dialog);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    // The countdown positive button keeps this typeface across its tick
    // label updates (setText does not reset it).
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static int dp(@NonNull Context context, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }
}
