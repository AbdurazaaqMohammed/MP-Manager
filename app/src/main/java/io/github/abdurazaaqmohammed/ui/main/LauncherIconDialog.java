package io.github.abdurazaaqmohammed.ui.main;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons.Choice;

/**
 * "App Icon" chooser for the Appearance settings (wired by SettingsController:
 * {@code LauncherIconDialog.show(activity)}). Lists the bundled launcher
 * variants declared as activity-aliases in AndroidManifest.xml plus a
 * "follow theme" option, and applies a selection immediately through
 * {@link LauncherIcons#setSelection}.
 *
 * <p>Plain dialog (no DialogFragment) on purpose: a single static
 * {@link #show(Activity)} entry point keeps the settings hookup one line, and
 * the choice persists instantly so losing the dialog to rotation is harmless.
 */
public final class LauncherIconDialog {

    private LauncherIconDialog() {}

    /** Builds and shows the chooser against the current active alias. */
    public static void show(Activity activity) {
        Choice[] choices = LauncherIcons.choices();
        String selection = LauncherIcons.selection(activity);

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(dialogContext, 20);
        int padHalf = dp(dialogContext, 6);
        root.setPadding(pad, padHalf, pad, padHalf);

        TextView note = new TextView(dialogContext);
        AppFont.applyTo(note);
        note.setText(activity.getString(R.string.app_icon_note) + "\n\n"
                + activity.getString(R.string.app_icon_theme_note));
        note.setTextSize(12.5f);
        note.setTextColor(MaterialColors.getColor(note,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        note.setPadding(0, padHalf, 0, dp(activity, 10));
        root.addView(note, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        RadioButton[] radios = new RadioButton[choices.length + 1];
        for (int i = 0; i < choices.length; i++) {
            final int index = i;
            final Choice choice = choices[i];
            radios[i] = new RadioButton(dialogContext);
            radios[i].setChecked(choice.id.equals(selection));
            radios[i].setClickable(false); // the row handles taps
            radios[i].setFocusable(false);

            LinearLayout row = iconRow(dialogContext, choice.iconRes, choice.labelRes,
                    radios[i], () -> {
                        if (LauncherIcons.setSelection(activity, choice.id)) {
                            io.github.abdurazaaqmohammed.feature.system.ToolShortcuts
                                    .refreshPinnedToolShortcuts(activity);
                            checkOnly(radios, index);
                            MpFeedback.show(activity,
                                    activity.getString(R.string.app_icon_applied), null);
                        } else {
                            MpFeedback.show(activity,
                                    activity.getString(R.string.app_icon_apply_failed), null);
                        }
                    });
            root.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // "Follow theme": the icon tracks the active theme pack's request
        // (default when the pack requests none or none is active).
        radios[choices.length] = new RadioButton(dialogContext);
        radios[choices.length].setChecked(LauncherIcons.ID_FOLLOW_THEME.equals(selection));
        radios[choices.length].setClickable(false);
        radios[choices.length].setFocusable(false);
        LinearLayout themeRow = iconRow(dialogContext, R.mipmap.ic_launcher,
                R.string.app_icon_follow_theme, radios[choices.length], () -> {
                    if (LauncherIcons.setSelection(activity, LauncherIcons.ID_FOLLOW_THEME)) {
                        io.github.abdurazaaqmohammed.feature.system.ToolShortcuts
                                .refreshPinnedToolShortcuts(activity);
                        checkOnly(radios, choices.length);
                        MpFeedback.show(activity,
                                activity.getString(R.string.app_icon_applied), null);
                    } else {
                        MpFeedback.show(activity,
                                activity.getString(R.string.app_icon_apply_failed), null);
                    }
                });
        root.addView(themeRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int backgroundInset = dp(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog iconDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.app_icon_title)
                .setView(boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(iconDialog);
    }

    private static void checkOnly(RadioButton[] radios, int checked) {
        for (int j = 0; j < radios.length; j++) radios[j].setChecked(j == checked);
    }

    private static LinearLayout iconRow(Context activity, int iconRes, int labelRes,
                                        RadioButton radio, Runnable onPick) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(activity, 48));
        row.setBackgroundResource(attrSelectable(activity));

        ImageView preview = new ImageView(activity);
        preview.setImageResource(iconRes);
        int side = dp(activity, 44);

        TextView label = new TextView(activity);
        label.setText(labelRes);
        label.setTextSize(16f);
        AppFont.applyTo(label);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurface));

        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(side, side);
        previewLp.setMargins(0, dp(activity, 8), dp(activity, 16), dp(activity, 8));
        row.addView(preview, previewLp);
        row.addView(label, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams radioLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        radioLp.setMarginEnd(dp(activity, 4));
        row.addView(radio, radioLp);
        row.setOnClickListener(v -> onPick.run());
        return row;
    }

    private static int attrSelectable(Context activity) {
        android.util.TypedValue tv = new android.util.TypedValue();
        activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        return tv.resourceId != 0 ? tv.resourceId : 0;
    }

    private static int dp(Context activity, int dp) {
        return Math.round(android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_DIP, dp,
                activity.getResources().getDisplayMetrics()));
    }

    // Inflated dialog title/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    /**
     * Bounded-scroll precedent (48dp minimum viewport, 55% cap): AppCompat
     * replaces custom-view LayoutParams during attachment, so measurement
     * is bounded instead, respecting the space left by the title/actions.
     */
    private static NestedScrollView boundedScroll(Context context, View body) {
        NestedScrollView scroll = new NestedScrollView(context) {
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
                    maxHeight = Math.min(cap55, Math.max(0, available));
                }
                int minViewport = Math.min(dp(getContext(), 48), Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }
}
