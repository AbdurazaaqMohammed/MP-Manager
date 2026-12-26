/*
 * This file is part of MP Manager.
 *
 * MP Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package io.github.abdurazaaqmohammed.feature.system.shell;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.CountDownTimer;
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

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.ShellCommandAuditor;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SafetyConfirmation;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Material 3 safety gate enforcing a mandatory 5-second countdown before executing high-risk
 * shell commands or scripts flagged by {@link ShellCommandAuditor}.
 */
public final class ShellSafetyGateDialog {

    private ShellSafetyGateDialog() {
    }

    public static void confirmExecution(@Nullable Activity activity,
                                        @Nullable String commandOrScript,
                                        @NonNull Runnable onProceed) {
        confirmExecution(activity, commandOrScript, null, onProceed);
    }

    public static void confirmExecution(@Nullable Activity activity,
                                        @Nullable String commandOrScript,
                                        @Nullable String cwd,
                                        @NonNull Runnable onProceed) {
        confirmExecution(activity, commandOrScript, cwd, onProceed, null);
    }

    public static void confirmExecution(@Nullable Activity activity,
                                        @Nullable String commandOrScript,
                                        @Nullable String cwd,
                                        @NonNull Runnable onProceed,
                                        @Nullable Runnable onCancelled) {
        SafetyConfirmation.start(activity, onProceed, onCancelled, confirmation -> {
            if (!isGuardActive(activity)) {
                confirmation.proceed();
                return;
            }
            AppExecutors.io().execute(() -> {
                try {
                    ShellCommandAuditor.AuditResult audit = ShellCommandAuditor.audit(
                            commandOrScript, cwd, ShellSafetyGateDialog::readScript);
                    confirmation.runOnUi(() -> {
                        if (audit.hasHighRiskFindings()) showCountdownDialog(activity, audit, confirmation);
                        else confirmation.proceed();
                    });
                } catch (RuntimeException failure) {
                    confirmation.runOnUi(confirmation::cancel);
                }
            });
        });
    }

    private static boolean isGuardActive(@NonNull Context context) {
        return DeadManProtectionManager.isEnabled(context)
                && DeadManProtectionManager.isScriptAuditEnabled(context);
    }

    private static void showCountdownDialog(@NonNull Activity activity,
                                            @NonNull ShellCommandAuditor.AuditResult audit,
                                            @NonNull SafetyConfirmation confirmation) {

        var builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        int pad = dp(dialogContext, 18);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(dialogContext, 10), pad, dp(dialogContext, 6));

        int surfBg = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorSurfaceVariant,
                MaterialColors.getColor(dialogContext, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        int errBg = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorErrorContainer, surfBg);
        int onSurf = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurface, Color.WHITE);
        int errFg = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnErrorContainer, onSurf);
        int onSurfVar = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY);

        if (audit.hasDfrootCritical()) {
            TextView banner = new TextView(dialogContext);
            banner.setPadding(dp(dialogContext, 12), dp(dialogContext, 10), dp(dialogContext, 12), dp(dialogContext, 10));
            banner.setTextSize(12.5f);
            banner.setTypeface(Typeface.DEFAULT_BOLD);
            AppFont.applyTo(banner);
            banner.setTextColor(errFg);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(dialogContext, 10));
            bg.setColor(errBg);
            banner.setBackground(bg);
            banner.setText(R.string.shell_guard_critical_banner);
            container.addView(banner);
        }

        List<String> descs = audit.getDescriptions();
        StringBuilder body = new StringBuilder();
        int limit = Math.min(descs.size(), 5);
        for (int i = 0; i < limit; i++) {
            if (i > 0) body.append('\n');
            body.append("• ").append(descs.get(i));
        }
        if (descs.size() > limit) {
            body.append("\n• (+").append(descs.size() - limit).append(" more findings)");
        }

        TextView detailsTv = new TextView(dialogContext);
        detailsTv.setPadding(0, dp(dialogContext, 10), 0, dp(dialogContext, 8));
        detailsTv.setTextSize(13.5f);
        detailsTv.setTextColor(onSurf);
        AppFont.applyTo(detailsTv);
        detailsTv.setText(body.toString());
        container.addView(detailsTv);

        List<String> snippets = audit.getSnippets();
        if (!snippets.isEmpty()) {
            TextView codeBox = new TextView(dialogContext);
            codeBox.setPadding(dp(dialogContext, 10), dp(dialogContext, 8), dp(dialogContext, 10), dp(dialogContext, 8));
            codeBox.setTextSize(12f);
            codeBox.setTypeface(Typeface.MONOSPACE);
            codeBox.setTextColor(onSurfVar);
            GradientDrawable cBg = new GradientDrawable();
            cBg.setCornerRadius(dp(dialogContext, 8));
            cBg.setColor(surfBg);
            codeBox.setBackground(cBg);
            StringBuilder cs = new StringBuilder();
            int sLimit = Math.min(snippets.size(), 4);
            for (int i = 0; i < sLimit; i++) {
                if (i > 0) cs.append('\n');
                cs.append(snippets.get(i));
            }
            codeBox.setText(cs.toString());
            container.addView(codeBox);
        }

        TextView hintTv = new TextView(dialogContext);
        hintTv.setPadding(0, dp(dialogContext, 10), 0, 2);
        hintTv.setTextSize(12f);
        hintTv.setTextColor(onSurfVar);
        AppFont.applyTo(hintTv);
        hintTv.setText(activity.getString(R.string.shell_guard_countdown_hint, ShellCommandAuditor.COUNTDOWN_SECONDS));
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
                .setTitle(R.string.shell_guard_title)
                .setView(scroll)
                .setCancelable(true)
                .setPositiveButton(activity.getString(R.string.shell_guard_wait, ShellCommandAuditor.COUNTDOWN_SECONDS),
                        (d, w) -> {
                            if (timerHolder[0] != null) timerHolder[0].cancel();
                            confirmation.proceed();
                        })
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    if (timerHolder[0] != null) timerHolder[0].cancel();
                    confirmation.cancel();
                })
                .create();

        dialog.setOnCancelListener(d -> {
            if (timerHolder[0] != null) timerHolder[0].cancel();
            confirmation.cancel();
        });

        confirmation.bindDialog(dialog, () -> {
            if (timerHolder[0] != null) timerHolder[0].cancel();
        });

        dialog.setOnShowListener(dlg -> confirmation.runOnUi(() -> {
            Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pos == null) { dialog.dismiss(); return; }
            pos.setEnabled(false);
            pos.setAlpha(0.55f);
            pos.setTextColor(MaterialColors.getColor(
                    dialogContext, com.google.android.material.R.attr.colorError, onSurf));
            CountDownTimer timer = new CountDownTimer(ShellCommandAuditor.COUNTDOWN_SECONDS * 1000L, 1000L) {
                @Override
                public void onTick(long millisUntilFinished) {
                    if (!dialog.isShowing()) return;
                    int secs = Math.max(1, (int) Math.ceil(millisUntilFinished / 1000.0));
                    pos.setText(activity.getString(R.string.shell_guard_wait, secs));
                    pos.setEnabled(false);
                    pos.setAlpha(0.55f);
                }

                @Override
                public void onFinish() {
                    if (!dialog.isShowing()) return;
                    pos.setText(R.string.shell_guard_run_anyway);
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

    @Nullable
    private static String readScript(@NonNull String path) throws Exception {
        File file = new File(path);
        if (!file.isFile() || file.length() > 262144L) return null;
        // Bound reads even if the file grows between stat and open.
        try (java.io.InputStream input = Files.newInputStream(file.toPath())) {
            java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > 262144) return null;
                output.write(buffer, 0, count);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static int dp(@NonNull Context context, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }
}
