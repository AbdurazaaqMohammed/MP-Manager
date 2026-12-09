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
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.DeadManProtectedRulesDialog;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Material 3 confirmation gate for DFROOT / "Dead Man" protected operations. Displays flagged
 * risks and enforces a mandatory 5-second countdown before enabling the confirm action button.
 */
public final class DeadManWarningDialog {

    private DeadManWarningDialog() {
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
                AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                    .setTitle(activity.getString(R.string.editor_write_system))
                    .setMessage(activity.getString(R.string.editor_write_system_msg, targetPath))
                    .setPositiveButton(android.R.string.ok, (d, w) -> confirmation.proceed())
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
                confirmation.bindDialog(dialog, () -> { });
                dialog.show();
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

        int pad = dp(activity, 18);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(activity, 10), pad, dp(activity, 6));

        int errorBg = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorErrorContainer, Color.parseColor("#541D1D"));
        int errorFg = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnErrorContainer, Color.WHITE);
        int surfaceBg = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorSurfaceVariant, Color.parseColor("#2A2D32"));
        int onSurface = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE);
        int onSurfaceVar = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY);

        if (dfrootBanner) {
            TextView banner = new TextView(activity);
            banner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
            banner.setTextSize(12.5f);
            banner.setTypeface(Typeface.DEFAULT_BOLD);
            banner.setTextColor(errorFg);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(activity, 10));
            bg.setColor(errorBg);
            banner.setBackground(bg);
            banner.setText(env.dfrootAtRisk
                    ? env.summary
                    : activity.getString(R.string.dead_man_critical_banner));
            container.addView(banner);
        }

        TextView reasonsTv = new TextView(activity);
        reasonsTv.setPadding(0, dp(activity, 10), 0, dp(activity, 8));
        reasonsTv.setTextSize(13.5f);
        reasonsTv.setTextColor(onSurface);
        reasonsTv.setText(report.summary);
        container.addView(reasonsTv);

        if (!report.targets.isEmpty()) {
            TextView targetBox = new TextView(activity);
            targetBox.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
            targetBox.setTextSize(12f);
            targetBox.setTypeface(Typeface.MONOSPACE);
            targetBox.setTextColor(onSurfaceVar);
            GradientDrawable tBg = new GradientDrawable();
            tBg.setCornerRadius(dp(activity, 8));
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

        TextView hintTv = new TextView(activity);
        hintTv.setPadding(0, dp(activity, 10), 0, 2);
        hintTv.setTextSize(12f);
        hintTv.setTextColor(onSurfaceVar);
        hintTv.setText(activity.getString(R.string.dead_man_countdown_hint, report.countdownSeconds));
        container.addView(hintTv);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(container);

        final CountDownTimer[] timerHolder = new CountDownTimer[1];

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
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
                neutral.setOnClickListener(v -> DeadManProtectedRulesDialog.show(activity));
            }
            Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pos == null) { dialog.dismiss(); return; }
            pos.setEnabled(false);
            pos.setAlpha(0.55f);
            int errorText = MaterialColors.getColor(
                    activity, com.google.android.material.R.attr.colorError, Color.parseColor("#FF5252"));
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
    }

    private static int dp(@NonNull Context context, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }
}
