package io.github.abdurazaaqmohammed.feature.files;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.core.widget.NestedScrollView;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Lists live progress operations and lets the user reopen their progress dialog. */
public final class OperationTasksDialog {

    private static final long REFRESH_MS = 500L;

    private OperationTasksDialog() {}

    public static void show(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();

        LinearLayout taskList = new LinearLayout(dialogContext);
        taskList.setOrientation(LinearLayout.VERTICAL);
        taskList.setPaddingRelative(dp(dialogContext, 16), dp(dialogContext, 8),
                dp(dialogContext, 16), dp(dialogContext, 8));

        TextView emptyView = new TextView(dialogContext);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(dialogContext, 24), dp(dialogContext, 36),
                dp(dialogContext, 24), dp(dialogContext, 36));
        TextViewCompat.setTextAppearance(emptyView, R.style.TextAppearance_MPManager_BodyMedium);
        int emptyIconTint = ColorUtils.setAlphaComponent(
                MaterialColors.getColor(dialogContext,
                        com.google.android.material.R.attr.colorOnSurfaceVariant, 0),
                140);
        Drawable infoIcon = ContextCompat.getDrawable(dialogContext, R.drawable.baseline_info_24);
        if (infoIcon != null) {
            infoIcon = infoIcon.mutate();
            int iconSize = dp(dialogContext, 44);
            infoIcon.setBounds(0, 0, iconSize, iconSize);
            infoIcon.setTint(emptyIconTint);
            emptyView.setCompoundDrawablesRelative(null, infoIcon, null, null);
            emptyView.setCompoundDrawablePadding(dp(dialogContext, 12));
        }
        emptyView.setTextColor(MaterialColors.getColor(dialogContext,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(emptyView);
        emptyView.setText(R.string.tasks_empty);

        // AppCompat replaces custom-view LayoutParams during attachment.
        // Bound measurement instead (55% cap, 48dp minimum viewport,
        // button-panel aware), as in DeadManWarningDialog.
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
        scroll.addView(taskList, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout content = new LinearLayout(dialogContext);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(emptyView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setTitle(R.string.tasks)
                .setView(content)
                .setNegativeButton(android.R.string.ok, null)
                .create();
        Handler handler = AppExecutors.mainHandler();
        Map<ProgressManager, TaskRow> rows = new IdentityHashMap<>();
        Runnable refresh = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing() || activity.isFinishing() || activity.isDestroyed()) return;

                List<ProgressManager.TaskSnapshot> tasks = ProgressManager.getLiveTasks();
                Set<ProgressManager> current = Collections.newSetFromMap(new IdentityHashMap<>());
                for (ProgressManager.TaskSnapshot task : tasks) {
                    ProgressManager operation = task.operation();
                    current.add(operation);
                    TaskRow row = rows.get(operation);
                    if (row == null) {
                        row = new TaskRow(dialogContext, v -> {
                            dialog.dismiss();
                            handler.postDelayed(() -> {
                                if (!activity.isFinishing() && !activity.isDestroyed()) operation.restore();
                            }, 180L);
                        });
                        rows.put(operation, row);
                        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        cardLp.bottomMargin = dp(dialogContext, 8);
                        taskList.addView(row.view, cardLp);
                    }
                    row.bind(task);
                }

                Iterator<Map.Entry<ProgressManager, TaskRow>> iterator = rows.entrySet().iterator();
                while (iterator.hasNext()) {
                    Map.Entry<ProgressManager, TaskRow> entry = iterator.next();
                    if (!current.contains(entry.getKey())) {
                        taskList.removeView(entry.getValue().view);
                        iterator.remove();
                    }
                }

                boolean empty = tasks.isEmpty();
                emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
                scroll.setVisibility(empty ? View.GONE : View.VISIBLE);
                handler.postDelayed(this, REFRESH_MS);
            }
        };
        dialog.setOnDismissListener(d -> handler.removeCallbacks(refresh));
        dialog.setOnShowListener(d -> {
            DialogUtil.keepButtonsHorizontal(dialog);
            refresh.run();
        });
        dialog.show();
        applyChrome(dialog);
    }

    // Inflated dialog title/buttons bypass the activity inflater's app-font
    // factory, so apply it explicitly. No-op without a custom font.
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

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static final class TaskRow {
        final MaterialCardView view;
        final TextView operationLabel;
        final TextView title;
        final TextView fileName;
        final TextView status;
        final TextView progressText;
        final ProgressBar progressBar;

        TaskRow(Context context, View.OnClickListener onClick) {
            int primary = MaterialColors.getColor(
                    context, androidx.appcompat.R.attr.colorPrimary, 0);
            int onSurface = MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorOnSurface, 0);
            int onSurfaceVariant = MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorOnSurfaceVariant, 0);
            int cardBg = MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorSurfaceContainer, Color.TRANSPARENT);
            int strokeColor = MaterialColors.getColor(
                    context, com.google.android.material.R.attr.colorOutlineVariant, onSurfaceVariant);

            view = new MaterialCardView(context);
            view.setCardBackgroundColor(cardBg);
            view.setCardElevation(0f);
            view.setRadius(dp(context, 16));
            view.setStrokeWidth(dp(context, 1));
            view.setStrokeColor(strokeColor);

            // Keep title as a direct child of the clickable row for OperationTasksDialogInstrumentedTest.
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(context, 48));
            row.setPaddingRelative(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
            TypedValue selectable = new TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selectable, true);
            row.setBackgroundResource(selectable.resourceId);
            row.setClickable(true);
            row.setOnClickListener(onClick);
            view.addView(row, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            operationLabel = new TextView(context);
            operationLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            operationLabel.setTypeface(operationLabel.getTypeface(), Typeface.BOLD);
            operationLabel.setTextColor(primary);
            AppFont.applyTo(operationLabel);
            row.addView(operationLabel, lineParams());

            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            title.setTypeface(title.getTypeface(), Typeface.BOLD);
            title.setTextColor(onSurface);
            title.setMaxLines(2);
            AppFont.applyTo(title);
            row.addView(title, lineParams());

            fileName = new TextView(context);
            fileName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            fileName.setTextColor(onSurfaceVariant);
            fileName.setMaxLines(1);
            fileName.setEllipsize(TextUtils.TruncateAt.START);
            fileName.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
            AppFont.applyTo(fileName);
            row.addView(fileName, lineParams());

            status = new TextView(context);
            status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            status.setTextColor(onSurfaceVariant);
            AppFont.applyTo(status);
            row.addView(status, lineParams());

            progressBar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
            progressBar.setMax(100);
            Drawable track = ContextCompat.getDrawable(context, R.drawable.bg_storage_progress_m3);
            if (track != null) progressBar.setProgressDrawable(track);
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 6));
            barParams.topMargin = dp(context, 8);
            row.addView(progressBar, barParams);

            progressText = new TextView(context);
            progressText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            progressText.setTextColor(onSurfaceVariant);
            AppFont.applyTo(progressText);
            LinearLayout.LayoutParams textParams = lineParams();
            textParams.topMargin = dp(context, 4);
            row.addView(progressText, textParams);
        }

        void bind(ProgressManager.TaskSnapshot task) {
            setLine(operationLabel, task.operationLabel());
            title.setText(task.title());
            setLine(fileName, task.fileName());
            status.setText(task.status());
            setLine(progressText, task.progressText());
            progressBar.setIndeterminate(task.indeterminate());
            if (!task.indeterminate()) progressBar.setProgress(task.percent());
        }

        private static void setLine(TextView view, String text) {
            boolean visible = !TextUtils.isEmpty(text);
            view.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (visible) view.setText(text);
        }

        private static LinearLayout.LayoutParams lineParams() {
            return new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
