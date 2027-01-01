package io.github.abdurazaaqmohammed.ui.apk;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.ui.apk.APKExtractorActivity;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

public final class AppDetailsDialogHelper {

    private AppDetailsDialogHelper() {
    }

    public static TextView addRow(APKExtractorActivity act, Context dialogContext, LinearLayout root, String label, String value, String tapPath, boolean isExpandable) {
        LinearLayout row = new LinearLayout(dialogContext);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int vPad = UiButtons.dp(dialogContext, 6);
        row.setPadding(0, vPad, 0, vPad);

        TextView labelView = new TextView(dialogContext);
        labelView.setText(label);
        labelView.setTextSize(14);
        AppFont.applyTo(labelView);
        labelView.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(labelView);

        TextView valueView = new TextView(dialogContext);
        valueView.setText(value == null ? "" : value);
        valueView.setTextSize(14);
        valueView.setTypeface(Typeface.MONOSPACE);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f);
        vp.setMarginStart(UiButtons.dp(dialogContext, 8));
        valueView.setLayoutParams(vp);
        row.addView(valueView);

        if (tapPath != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setBackgroundResource(getSelectableBackground(dialogContext));
            row.setOnClickListener(v -> act.openInFileManager(tapPath));
        }

        root.addView(row);
        row.setTag(valueView);
        return valueView;
    }

    public static void addDivider(Context context, LinearLayout root) {
        View divider = new View(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, UiButtons.dp(context, 1));
        int m = UiButtons.dp(context, 8);
        lp.setMargins(0, m, 0, m);
        divider.setLayoutParams(lp);
        divider.setBackgroundColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOutlineVariant, 0x22000000));
        root.addView(divider);
    }

    public static int getSelectableBackground(Context context) {
        TypedValue tv = new TypedValue();
        try {
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            return tv.resourceId;
        } catch (Exception ignored) {
            return 0;
        }
    }
}