/*
 * This file is part of MP Manager.
 *
 * MP Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * UI rules inspection pattern adapted from OpenManager's DeadManProtectedRulesDialogFragment
 * (GPL-3.0, uamo11/OpenManager).
 */
package io.github.abdurazaaqmohammed.feature.system;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Material 3 dialog displaying DFRoot device protection telemetry and the partition/command
 * guardrails enforced by {@link DeadManProtectionManager}.
 */
public final class DeadManProtectedRulesDialog {

    private DeadManProtectedRulesDialog() {
    }

    public static void show(@NonNull Activity activity) {
        if (!AppExecutors.isActivityAlive(activity)) return;
        DeadManProtectionManager.EnvironmentState env = DeadManProtectionManager.inspectEnvironment();

        int pad = dp(activity, 18);
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(activity, 10), pad, dp(activity, 10));

        TextView statusCard = new TextView(activity);
        statusCard.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        statusCard.setTextSize(13f);

        boolean highRisk = env.dfrootAtRisk;
        int bgColor = MaterialColors.getColor(
                activity,
                highRisk ? com.google.android.material.R.attr.colorErrorContainer
                        : com.google.android.material.R.attr.colorPrimaryContainer,
                highRisk ? Color.parseColor("#4A1D1D") : Color.parseColor("#1D354A"));
        int fgColor = MaterialColors.getColor(
                activity,
                highRisk ? com.google.android.material.R.attr.colorOnErrorContainer
                        : com.google.android.material.R.attr.colorOnPrimaryContainer,
                Color.WHITE);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(activity, 12));
        cardBg.setColor(bgColor);
        statusCard.setBackground(cardBg);
        statusCard.setTextColor(fgColor);
        statusCard.setTypeface(Typeface.DEFAULT_BOLD);
        statusCard.setText(env.summary);
        root.addView(statusCard);

        List<String> rules = DeadManProtectionManager.getProtectedRulesSummary();
        int textColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, Color.WHITE);
        int subColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY);

        TextView header = new TextView(activity);
        header.setPadding(0, dp(activity, 14), 0, dp(activity, 6));
        header.setTextSize(13f);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextColor(textColor);
        header.setText(activity.getString(R.string.dead_man_rules_heading));
        root.addView(header);

        for (String rule : rules) {
            TextView item = new TextView(activity);
            item.setPadding(0, dp(activity, 5), 0, dp(activity, 5));
            item.setTextSize(12.5f);
            item.setTextColor(subColor);
            item.setText("• " + rule);
            root.addView(item);
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(root);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.dead_man_rules_title)
                .setView(scroll)
                .setPositiveButton(R.string.close, null)
                .create();
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    private static int dp(@NonNull Context context, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics());
    }
}
