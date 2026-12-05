package io.github.abdurazaaqmohammed.ui.editor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.misc.EditorTasks;

/**
 * Shows a per-editor dialog listing controls whose long-press performs an actual action,
 * along with an independent per-editor "Don't show again" preference.
 */
public final class EditorLongPressHints {

    public static final String PREFS_NAME = EditorLongPressHintPolicy.PREFS_NAME;
    public static final String KEY_PREFIX = EditorLongPressHintPolicy.KEY_PREFIX;

    public static final class HintItem {
        @StringRes public final int targetRes;
        @StringRes public final int actionRes;

        public HintItem(@StringRes int targetRes, @StringRes int actionRes) {
            this.targetRes = targetRes;
            this.actionRes = actionRes;
        }
    }

    private EditorLongPressHints() {
    }

    @NonNull
    public static String prefKey(@NonNull String editorKey) {
        return EditorLongPressHintPolicy.prefKey(editorKey);
    }

    public static boolean shouldShowHint(boolean dismissed,
                                         boolean restoredFromMinimized,
                                         int itemCount) {
        return EditorLongPressHintPolicy.shouldShowHint(dismissed, restoredFromMinimized, itemCount);
    }

    @NonNull
    public static HintItem hint(@StringRes int targetRes, @StringRes int actionRes) {
        return new HintItem(targetRes, actionRes);
    }

    @NonNull
    public static HintItem minimizeHint() {
        return hint(R.string.lp_target_more_menu, R.string.lp_action_minimize);
    }

    @NonNull
    public static HintItem translateHint() {
        return hint(R.string.lp_target_translate_selection, R.string.lp_action_translate_options);
    }

    public static void showMinimizeOnlyHint(@NonNull Activity activity,
                                            @NonNull String editorKey,
                                            @StringRes int editorTitleRes) {
        showIfNeeded(activity, editorKey, editorTitleRes, Collections.singletonList(minimizeHint()));
    }

    public static void showIfNeeded(@NonNull Activity activity,
                                    @NonNull String editorKey,
                                    @StringRes int editorTitleRes,
                                    @NonNull HintItem... items) {
        if (items.length == 0) return;
        showIfNeeded(activity, editorKey, editorTitleRes, Arrays.asList(items));
    }

    public static void showIfNeeded(@NonNull Activity activity,
                                    @NonNull String editorKey,
                                    @StringRes int editorTitleRes,
                                    @NonNull List<HintItem> items) {
        if (activity.isFinishing() || activity.isDestroyed() || items.isEmpty()) return;

        View decor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
        if (decor == null) return;
        if (Boolean.TRUE.equals(decor.getTag(R.id.tag_long_press_hint_shown))) return;

        Intent intent = activity.getIntent();
        boolean restoredFromMinimized = intent != null
                && intent.getBooleanExtra(EditorTasks.EXTRA_RESTORED_FROM_MINIMIZED, false);
        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String key = prefKey(editorKey);
        if (!shouldShowHint(prefs.getBoolean(key, false), restoredFromMinimized, items.size())) {
            decor.setTag(R.id.tag_long_press_hint_shown, Boolean.TRUE);
            return;
        }

        decor.setTag(R.id.tag_long_press_hint_shown, Boolean.TRUE);
        decor.post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            showDialogNow(activity, prefs, key, editorTitleRes, items);
        });
    }

    private static void showDialogNow(@NonNull Activity activity,
                                      @NonNull SharedPreferences prefs,
                                      @NonNull String key,
                                      @StringRes int editorTitleRes,
                                      @NonNull List<HintItem> items) {
        int padH = dp(activity, 20);
        int padV = dp(activity, 10);
        int onSurface = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int onSurfaceVariant = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY);
        int dividerColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY);

        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, dp(activity, 8), padH, dp(activity, 4));

        TextView subtitle = new TextView(activity);
        subtitle.setText(activity.getString(R.string.long_press_hints_subtitle,
                activity.getString(editorTitleRes)));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextColor(onSurfaceVariant);
        subtitle.setPadding(0, 0, 0, padV);
        container.addView(subtitle);

        for (int i = 0; i < items.size(); i++) {
            HintItem item = items.get(i);
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(0, dp(activity, 6), 0, dp(activity, 6));

            TextView target = new TextView(activity);
            target.setText("\u2022 " + activity.getString(item.targetRes));
            target.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            target.setTypeface(null, Typeface.BOLD);
            target.setTextColor(onSurface);
            row.addView(target);

            TextView action = new TextView(activity);
            action.setText(activity.getString(item.actionRes));
            action.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            action.setTextColor(onSurfaceVariant);
            action.setPadding(dp(activity, 12), dp(activity, 2), 0, 0);
            row.addView(action);

            container.addView(row);
        }

        View divider = new View(activity);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1));
        divLp.topMargin = dp(activity, 8);
        divLp.bottomMargin = dp(activity, 4);
        divider.setLayoutParams(divLp);
        divider.setBackgroundColor(dividerColor);
        container.addView(divider);

        MaterialCheckBox checkBox = new MaterialCheckBox(activity);
        checkBox.setText(R.string.install_dont_show_again);
        checkBox.setTextColor(onSurface);
        container.addView(checkBox);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(container);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.long_press_hints_title)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, (d, w) -> persistIfChecked(prefs, key, checkBox))
                .create();
        dialog.setOnDismissListener(d -> persistIfChecked(prefs, key, checkBox));
        dialog.show();
    }

    private static void persistIfChecked(@NonNull SharedPreferences prefs,
                                         @NonNull String key,
                                         @Nullable MaterialCheckBox checkBox) {
        if (checkBox != null && checkBox.isChecked()) {
            prefs.edit().putBoolean(key, true).apply();
        }
    }

    private static int dp(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }
}
