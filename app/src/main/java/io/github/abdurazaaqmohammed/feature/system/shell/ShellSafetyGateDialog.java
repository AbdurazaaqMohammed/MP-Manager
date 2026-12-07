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
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.CountDownTimer;
import android.util.TypedValue;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.ShellCommandAuditor;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Material 3 safety gate enforcing a mandatory 5-second countdown before executing high-risk
 * shell commands or scripts flagged by {@link ShellCommandAuditor}.
 */
public final class ShellSafetyGateDialog {

    private static final String PREF_DEAD_MAN_ENABLED = "dead_man_protection_enabled";
    private static final String PREF_SCRIPT_AUDIT_ENABLED = "dead_man_script_audit_enabled";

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
        if (activity == null || !AppExecutors.isActivityAlive(activity)) {
            return;
        }
        if (!isGuardActive(activity)) {
            AppExecutors.runOnUiIfAlive(activity, onProceed);
            return;
        }
        AppExecutors.io().execute(() -> {
            String enriched = enrichWithTargetScriptBody(commandOrScript);
            ShellCommandAuditor.AuditResult audit = ShellCommandAuditor.audit(enriched, cwd);
            if (!audit.hasHighRiskFindings()) {
                AppExecutors.runOnUiIfAlive(activity, onProceed);
                return;
            }
            AppExecutors.runOnUiIfAlive(activity, () -> showCountdownDialog(activity, audit, onProceed));
        });
    }

    private static boolean isGuardActive(@NonNull Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        return prefs.getBoolean(PREF_DEAD_MAN_ENABLED, true)
                && prefs.getBoolean(PREF_SCRIPT_AUDIT_ENABLED, true);
    }

    private static void showCountdownDialog(@NonNull Activity activity,
                                            @NonNull ShellCommandAuditor.AuditResult audit,
                                            @NonNull Runnable onProceed) {
        if (!AppExecutors.isActivityAlive(activity)) return;

        int pad = dp(activity, 18);
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, dp(activity, 10), pad, dp(activity, 6));

        int errBg = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorErrorContainer, Color.parseColor("#541D1D"));
        int errFg = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnErrorContainer, Color.WHITE);
        int surfBg = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorSurfaceVariant, Color.parseColor("#2A2D32"));
        int onSurf = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE);
        int onSurfVar = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY);

        if (audit.hasDfrootCritical()) {
            TextView banner = new TextView(activity);
            banner.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
            banner.setTextSize(12.5f);
            banner.setTypeface(Typeface.DEFAULT_BOLD);
            banner.setTextColor(errFg);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(activity, 10));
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

        TextView detailsTv = new TextView(activity);
        detailsTv.setPadding(0, dp(activity, 10), 0, dp(activity, 8));
        detailsTv.setTextSize(13.5f);
        detailsTv.setTextColor(onSurf);
        detailsTv.setText(body.toString());
        container.addView(detailsTv);

        List<String> snippets = audit.getSnippets();
        if (!snippets.isEmpty()) {
            TextView codeBox = new TextView(activity);
            codeBox.setPadding(dp(activity, 10), dp(activity, 8), dp(activity, 10), dp(activity, 8));
            codeBox.setTextSize(12f);
            codeBox.setTypeface(Typeface.MONOSPACE);
            codeBox.setTextColor(onSurfVar);
            GradientDrawable cBg = new GradientDrawable();
            cBg.setCornerRadius(dp(activity, 8));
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

        TextView hintTv = new TextView(activity);
        hintTv.setPadding(0, dp(activity, 10), 0, 2);
        hintTv.setTextSize(12f);
        hintTv.setTextColor(onSurfVar);
        hintTv.setText(activity.getString(R.string.shell_guard_countdown_hint, ShellCommandAuditor.COUNTDOWN_SECONDS));
        container.addView(hintTv);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(container);

        final CountDownTimer[] timerHolder = new CountDownTimer[1];
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setIcon(android.R.drawable.ic_dialog_alert)
                .setTitle(R.string.shell_guard_title)
                .setView(scroll)
                .setCancelable(true)
                .setPositiveButton(activity.getString(R.string.shell_guard_wait, ShellCommandAuditor.COUNTDOWN_SECONDS),
                        (d, w) -> {
                            if (timerHolder[0] != null) timerHolder[0].cancel();
                            onProceed.run();
                        })
                .setNegativeButton(android.R.string.cancel, (d, w) -> {
                    if (timerHolder[0] != null) timerHolder[0].cancel();
                })
                .create();

        dialog.setOnCancelListener(d -> {
            if (timerHolder[0] != null) timerHolder[0].cancel();
        });

        dialog.setOnShowListener(dlg -> {
            Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (pos == null) return;
            pos.setEnabled(false);
            pos.setAlpha(0.55f);
            pos.setTextColor(MaterialColors.getColor(
                    activity, com.google.android.material.R.attr.colorError, Color.parseColor("#FF5252")));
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
            dialog.setOnDismissListener(d -> timer.cancel());
            timer.start();
            DialogUtil.keepButtonsHorizontal(dialog);
        });
        dialog.show();
    }

    @Nullable
    private static String enrichWithTargetScriptBody(@Nullable String commandOrScript) {
        if (commandOrScript == null) return null;
        String trimmed = commandOrScript.trim();
        if (trimmed.isEmpty() || trimmed.contains("\n")) return commandOrScript;
        String[] parts = trimmed.split("\\s+", 2);
        if (parts.length == 2) {
            String cmd = parts[0];
            if ("sh".equals(cmd) || "ash".equals(cmd) || "bash".equals(cmd)
                    || "mksh".equals(cmd) || "dash".equals(cmd) || ".".equals(cmd)) {
                String path = unquoteSingleArg(parts[1].trim());
                if (path != null) {
                    File f = new File(path);
                    if (f.isFile() && f.length() > 0 && f.length() <= 262144L) {
                        try {
                            return trimmed + "\n" + new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                        } catch (Exception ignored) {
                        }
                    }
                }
            }
        }
        return commandOrScript;
    }

    @Nullable
    private static String unquoteSingleArg(@NonNull String raw) {
        if (raw.length() >= 2 && ((raw.startsWith("'") && raw.endsWith("'"))
                || (raw.startsWith("\"") && raw.endsWith("\"")))) {
            return raw.substring(1, raw.length() - 1).replace("'\\''", "'");
        }
        return raw.contains(" ") ? null : raw;
    }

    private static int dp(@NonNull Context context, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }
}
