package io.github.abdurazaaqmohammed.feature.files;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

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

        TextView emptyView = new TextView(dialogContext);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(dialogContext, 24), dp(dialogContext, 36),
                dp(dialogContext, 24), dp(dialogContext, 36));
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
        Handler handler = new Handler(Looper.getMainLooper());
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
                        taskList.addView(row.view, new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
        final LinearLayout view;
        final TextView operationLabel;
        final TextView title;
        final TextView fileName;
        final TextView status;
        final TextView progressText;
        final ProgressBar progressBar;

        TaskRow(Context context, View.OnClickListener onClick) {
            view = new LinearLayout(context);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setGravity(Gravity.CENTER_VERTICAL);
            view.setMinimumHeight(dp(context, 48));
            view.setPadding(dp(context, 20), dp(context, 12), dp(context, 20), dp(context, 12));
            TypedValue selectable = new TypedValue();
            context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selectable, true);
            view.setBackgroundResource(selectable.resourceId);
            view.setClickable(true);
            view.setOnClickListener(onClick);

            operationLabel = new TextView(context);
            operationLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            operationLabel.setAlpha(0.7f);
            AppFont.applyTo(operationLabel);
            view.addView(operationLabel, lineParams());

            title = new TextView(context);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            title.setMaxLines(2);
            AppFont.applyTo(title);
            view.addView(title, lineParams());

            fileName = new TextView(context);
            fileName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            fileName.setAlpha(0.75f);
            fileName.setMaxLines(1);
            AppFont.applyTo(fileName);
            view.addView(fileName, lineParams());

            status = new TextView(context);
            status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            AppFont.applyTo(status);
            view.addView(status, lineParams());

            progressBar = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal);
            progressBar.setMax(100);
            LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 4));
            barParams.topMargin = dp(context, 6);
            view.addView(progressBar, barParams);

            progressText = new TextView(context);
            progressText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            progressText.setAlpha(0.75f);
            AppFont.applyTo(progressText);
            LinearLayout.LayoutParams textParams = lineParams();
            textParams.topMargin = dp(context, 3);
            view.addView(progressText, textParams);

            View divider = new View(context);
            divider.setBackgroundColor(MaterialColors.getColor(context,
                    com.google.android.material.R.attr.colorOutlineVariant, 0x1F000000));
            view.addView(divider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1)));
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
