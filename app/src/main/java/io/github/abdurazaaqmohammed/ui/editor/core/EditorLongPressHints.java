package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.lifecycle.ViewModelStoreOwner;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.EditorTasks;

/**
 * Shows a per-editor dialog listing controls whose long-press performs an actual action,
 * along with an independent per-editor "Don't show again" preference.
 */
public final class EditorLongPressHints {

    public static final String PREFS_NAME = EditorLongPressHintPolicy.PREFS_NAME;
    public static final String KEY_PREFIX = EditorLongPressHintPolicy.KEY_PREFIX;

    /** Process-retained set of editor hint keys already shown in the current Activity session. */
    public static final class HintSessionViewModel extends ViewModel {
        final Set<String> shownKeys = new HashSet<>();
    }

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
        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open(PREFS_NAME);
        String key = prefKey(editorKey);
        HintSessionViewModel sessionVm = (activity instanceof ViewModelStoreOwner owner)
                ? new ViewModelProvider(owner).get(HintSessionViewModel.class)
                : null;
        boolean shownThisSession = sessionVm != null && sessionVm.shownKeys.contains(key);
        if (!EditorLongPressHintPolicy.shouldShowHint(
                prefs.getBoolean(key, false), restoredFromMinimized, shownThisSession, items.size())) {
            decor.setTag(R.id.tag_long_press_hint_shown, Boolean.TRUE);
            if (sessionVm != null) sessionVm.shownKeys.add(key);
            return;
        }

        decor.setTag(R.id.tag_long_press_hint_shown, Boolean.TRUE);
        if (sessionVm != null) sessionVm.shownKeys.add(key);
        decor.post(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            showDialogNow(activity, prefs, key, editorTitleRes, items);
        });
    }

    private static void showDialogNow(@NonNull Activity activity,
                                      @NonNull UiStorePort.Store prefs,
                                      @NonNull String key,
                                      @StringRes int editorTitleRes,
                                      @NonNull List<HintItem> items) {
        var builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        int padH = dp(dialogContext, 20);
        int padV = dp(dialogContext, 10);
        int onSurface = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurface, Color.BLACK);
        int onSurfaceVariant = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.DKGRAY);
        int dividerColor = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY);

        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, dp(dialogContext, 8), padH, dp(dialogContext, 4));

        TextView subtitle = new TextView(dialogContext);
        subtitle.setText(activity.getString(R.string.long_press_hints_subtitle,
                activity.getString(editorTitleRes)));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setTextColor(onSurfaceVariant);
        AppFont.applyTo(subtitle);
        subtitle.setPadding(0, 0, 0, padV);
        container.addView(subtitle);

        int surfaceHighest = MaterialColors.getColor(
                dialogContext, com.google.android.material.R.attr.colorSurfaceContainerHighest, Color.TRANSPARENT);
        int cardRadius = dialogContext.getResources().getDimensionPixelSize(R.dimen.mp_radius_md_sm);
        int cardPad = dp(dialogContext, 12);
        int cardGap = dp(dialogContext, 6);

        for (int i = 0; i < items.size(); i++) {
            HintItem item = items.get(i);
            MaterialCardView card = new MaterialCardView(dialogContext);
            card.setCardBackgroundColor(surfaceHighest);
            card.setRadius(cardRadius);
            card.setStrokeWidth(0);
            card.setCardElevation(0f);

            LinearLayout row = new LinearLayout(dialogContext);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(cardPad, cardPad, cardPad, cardPad);

            TextView target = new TextView(dialogContext);
            target.setText(activity.getString(item.targetRes));
            target.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            target.setTypeface(null, Typeface.BOLD);
            target.setTextColor(onSurface);
            AppFont.applyTo(target);
            row.addView(target);

            TextView action = new TextView(dialogContext);
            action.setText(activity.getString(item.actionRes));
            action.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            action.setTextColor(onSurfaceVariant);
            AppFont.applyTo(action);
            action.setPadding(0, dp(dialogContext, 2), 0, 0);
            row.addView(action);

            card.addView(row);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) cardLp.topMargin = cardGap;
            container.addView(card, cardLp);
        }

        MaterialCheckBox checkBox = new MaterialCheckBox(dialogContext);
        checkBox.setText(R.string.install_dont_show_again);
        checkBox.setTextColor(onSurface);
        checkBox.setMinHeight(dp(dialogContext, 48));
        checkBox.setMaxLines(2);
        AppFont.applyTo(checkBox);

        ScrollView scroll = new ScrollView(dialogContext);
        scroll.addView(container);

        final boolean[] persisted = {false};
        AlertDialog dialog = builder
                .setTitle(R.string.long_press_hints_title)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, (d, w) ->
                        persistIfChecked(prefs, key, checkBox, persisted))
                .create();
        if (activity instanceof LifecycleOwner lifecycleOwner) {
            final Lifecycle lifecycle = lifecycleOwner.getLifecycle();
            final LifecycleEventObserver[] observerRef = new LifecycleEventObserver[1];
            observerRef[0] = (source, event) -> {
                if (event == Lifecycle.Event.ON_DESTROY && dialog.isShowing()) {
                    try {
                        dialog.dismiss();
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            };
            lifecycle.addObserver(observerRef[0]);
            dialog.setOnDismissListener(d -> {
                lifecycle.removeObserver(observerRef[0]);
                persistIfChecked(prefs, key, checkBox, persisted);
            });
        } else {
            dialog.setOnDismissListener(d -> persistIfChecked(prefs, key, checkBox, persisted));
        }
        try {
            dialog.show();
            DialogUtil.keepButtonsHorizontal(dialog);
            Button okBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (okBtn != null && okBtn.getParent() instanceof LinearLayout buttonBar) {
                for (int i = 0; i < buttonBar.getChildCount(); i++) {
                    View child = buttonBar.getChildAt(i);
                    if (child instanceof Space) {
                        child.setVisibility(View.GONE);
                    }
                }
                LinearLayout.LayoutParams cbLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                cbLp.gravity = Gravity.CENTER_VERTICAL;
                cbLp.setMarginEnd(dp(dialogContext, 8));
                buttonBar.setGravity(Gravity.CENTER_VERTICAL);
                buttonBar.addView(checkBox, 0, cbLp);
            } else {
                container.addView(checkBox);
            }
            TextView title = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
            if (title != null) AppFont.applyTo(title);
            AppFont.applyTo(okBtn);
        } catch (WindowManager.BadTokenException ignored) {
        }
    }

    private static void persistIfChecked(@NonNull UiStorePort.Store prefs,
                                         @NonNull String key,
                                         @Nullable MaterialCheckBox checkBox,
                                         @NonNull boolean[] persisted) {
        if (!persisted[0] && checkBox != null && checkBox.isChecked()) {
            persisted[0] = true;
            prefs.edit().putBoolean(key, true).apply();
        }
    }

    private static int dp(Context context, int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }
}
