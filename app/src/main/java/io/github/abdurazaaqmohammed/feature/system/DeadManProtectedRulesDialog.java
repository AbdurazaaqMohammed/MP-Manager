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
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;

import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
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

        var builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        int pad = dp(dialogContext, 18);
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, dp(dialogContext, 10), pad, dp(dialogContext, 10));

        TextView statusCard = new TextView(dialogContext);
        statusCard.setPadding(dp(dialogContext, 12), dp(dialogContext, 10), dp(dialogContext, 12), dp(dialogContext, 10));
        statusCard.setTextSize(13f);

        boolean highRisk = env.dfrootAtRisk;
        int bgColor = MaterialColors.getColor(
                dialogContext,
                highRisk ? com.google.android.material.R.attr.colorErrorContainer
                        : com.google.android.material.R.attr.colorPrimaryContainer,
                highRisk ? Color.parseColor("#4A1D1D") : Color.parseColor("#1D354A"));
        int fgColor = MaterialColors.getColor(
                dialogContext,
                highRisk ? com.google.android.material.R.attr.colorOnErrorContainer
                        : com.google.android.material.R.attr.colorOnPrimaryContainer,
                Color.WHITE);

        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(dialogContext, 12));
        cardBg.setColor(bgColor);
        statusCard.setBackground(cardBg);
        statusCard.setTextColor(fgColor);
        statusCard.setTypeface(Typeface.DEFAULT_BOLD);
        AppFont.applyTo(statusCard);
        statusCard.setText(env.summary);
        root.addView(statusCard);

        List<String> rules = DeadManProtectionManager.getProtectedRulesSummary();
        int textColor = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurface, Color.WHITE);
        int subColor = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.LTGRAY);

        TextView header = new TextView(dialogContext);
        header.setPadding(0, dp(dialogContext, 14), 0, dp(dialogContext, 6));
        header.setTextSize(13f);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setTextColor(textColor);
        AppFont.applyTo(header);
        header.setText(activity.getString(R.string.dead_man_rules_heading));
        root.addView(header);

        for (String rule : rules) {
            TextView item = new TextView(dialogContext);
            item.setPadding(0, dp(dialogContext, 5), 0, dp(dialogContext, 5));
            item.setTextSize(12.5f);
            item.setTextColor(subColor);
            AppFont.applyTo(item);
            item.setText("• " + rule);
            root.addView(item);
        }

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
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog dialog = builder
                .setTitle(R.string.dead_man_rules_title)
                .setView(scroll)
                .setPositiveButton(R.string.close, null)
                .create();
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (title != null) AppFont.applyTo(title);
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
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
