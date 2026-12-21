package io.github.abdurazaaqmohammed.feature.organizer;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Runs several rules in sequence: preview each, then execute, aggregating the
 * log and progress into one dialog. A Stop button cancels the whole batch.
 * Rules run one after another; all callbacks arrive on the main thread and the
 * next rule is chained from the previous one's onFinished (no blocking waits).
 */
public final class OrganizerBatchDialog {

    private final AlertDialog dialog;
    private final TextView statusView;
    private final TextView logView;
    private final ScrollView scrollView;
    private final MaterialButton cancelButton;
    private final MaterialButton actionButton;
    private final Handler main = AppExecutors.mainHandler();
    private final StringBuilder buffer = new StringBuilder();
    private final Activity activity;
    private final List<OrganizerRule> rules;

    private OrganizerExecutor activeExecutor;
    private volatile boolean released;
    private volatile boolean stopRequested;

    public OrganizerBatchDialog(@NonNull Activity activity, @NonNull List<OrganizerRule> rules) {
        this.activity = activity;
        this.rules = rules;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context context = builder.getContext();
        View v = LayoutInflater.from(context).inflate(R.layout.dialog_organizer_run, null, false);
        statusView = v.findViewById(R.id.orgStatusView);
        logView = v.findViewById(R.id.orgLogView);
        scrollView = v.findViewById(R.id.orgLogScroll);

        LinearLayout buttonRow = v.findViewById(R.id.orgButtonRow);
        cancelButton = UiButtons.create(context, R.string.organizer_stop, UiButtons.Variant.TEXT);
        actionButton = UiButtons.create(context, android.R.string.ok, UiButtons.Variant.PRIMARY);
        buttonRow.addView(cancelButton, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.setMarginStart(UiButtons.dp(context, 8));
        buttonRow.addView(actionButton, p);

        dialog = builder.setTitle(activity.getString(R.string.organizer_run_all))
                .setView(v)
                .setCancelable(false)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);

        cancelButton.setOnClickListener(btn -> {
            stopRequested = true;
            if (activeExecutor != null) activeExecutor.stop();
            appendLine(activity.getString(R.string.organizer_stopping));
        });
        actionButton.setOnClickListener(btn -> dismiss());
        actionButton.setVisibility(View.GONE);
    }

    public void show() {
        if (activity.isFinishing() || activity.isDestroyed() || dialog.isShowing()) return;
        statusView.setText(activity.getString(R.string.organizer_batch_running, 0, rules.size()));
        logView.setText("");
        dialog.show();
        runNext(0, 0, 0);
    }

    /** Start previewing the rule at {@code index}; chain to the next on finish. */
    private void runNext(int index, int totalDone, int totalFailed) {
        if (released) return; // activity gone: callbacks must not touch views
        if (stopRequested || index >= rules.size()) {
            finish(totalDone, totalFailed);
            return;
        }
        OrganizerRule rule = rules.get(index);
        if (rule.sourceDir == null || rule.sourceDir.trim().isEmpty()) {
            appendLine("[" + (index + 1) + "] " + rule.name + ": "
                    + activity.getString(R.string.organizer_need_source));
            runNext(index + 1, totalDone, totalFailed + 1);
            return;
        }
        if (rule.needsTargetDir()
                && (rule.targetDir == null || rule.targetDir.trim().isEmpty())) {
            appendLine("[" + (index + 1) + "] " + rule.name + ": "
                    + activity.getString(R.string.organizer_need_target));
            runNext(index + 1, totalDone, totalFailed + 1);
            return;
        }
        statusView.setText(activity.getString(
                R.string.organizer_batch_running, index + 1, rules.size()));
        appendLine("[" + (index + 1) + "/" + rules.size() + "] " + rule.name);

        // preview() calls onPlan -> onFinished -> onLog (the failure detail) in
        // ONE main-loop turn, and the failure count f is only known in onFinished.
        // So stash the plans in onPlan and make the decision in onFinished. Defer
        // that decision one extra turn so onLog's "Failed ..." line is printed
        // BEFORE the next rule's header, keeping the log readable.
        final AtomicReference<List<OrganizerExecutor.Plan>> previewPlans = new AtomicReference<>();
        OrganizerExecutor preview = new OrganizerExecutor(activity, rule,
                new OrganizerExecutor.Callback() {
                    // The preview executor reports scan failures only through
                    // onLog(); surface them instead of silently swallowing them.
                    @Override public void onLog(String m) { appendLine("  " + m); }
                    @Override public void onProgress(int d, int t) {}
                    @Override public void onPlan(List<OrganizerExecutor.Plan> plans) {
                        previewPlans.set(plans);
                    }
                    @Override public void onFinished(boolean stopped, int d, int f, boolean isPreview) {
                        if (released) return;
                        main.post(() -> {
                            if (released) return;
                            if (stopped || stopRequested) {
                                finish(totalDone, totalFailed);
                                return;
                            }
                            List<OrganizerExecutor.Plan> plans = previewPlans.get();
                            if (f > 0) {
                                // Scan failed: onLog already printed WHY. Count it
                                // as a failed rule, and do NOT also print the
                                // contradictory "no matching files" line.
                                runNext(index + 1, totalDone, totalFailed + f);
                                return;
                            }
                            if (plans == null || plans.isEmpty()) {
                                appendLine("  " + activity.getString(R.string.organizer_preview_empty));
                                runNext(index + 1, totalDone, totalFailed);
                                return;
                            }
                            OrganizerExecutor exec = new OrganizerExecutor(activity, rule,
                                    new OrganizerExecutor.Callback() {
                                        @Override public void onLog(String m) { appendLine("  " + m); }
                                        @Override public void onProgress(int dd, int tt) {}
                                        @Override public void onPlan(List<OrganizerExecutor.Plan> p) {}
                                        @Override public void onFinished(boolean stopped, int dd, int ff,
                                                                         boolean isPreview) {
                                            if (stopped) stopRequested = true;
                                            runNext(index + 1, totalDone + dd, totalFailed + ff);
                                        }
                                    });
                            activeExecutor = exec;
                            exec.execute(plans);
                        });
                    }
                });
        activeExecutor = preview;
        preview.preview();
    }

    private void finish(int done, int failed) {
        statusView.setText(activity.getString(R.string.organizer_finished, done, failed));
        cancelButton.setVisibility(View.GONE);
        actionButton.setVisibility(View.VISIBLE);
    }

    private void appendLine(String line) {
        if (released) return;
        buffer.append(line).append('\n');
        if (buffer.length() > 20000) buffer.delete(0, buffer.length() - 20000);
        logView.setText(buffer.toString());
        scrollView.fullScroll(View.FOCUS_DOWN);
    }

    public boolean isShowing() {
        return dialog.isShowing();
    }

    public void dismiss() {
        main.post(() -> {
            if (dialog.isShowing()) {
                try { dialog.dismiss(); } catch (Exception ignored) {}
            }
        });
    }

    /** Called from the host Activity's onDestroy: stop work and release views. */
    public void release() {
        released = true;
        stopRequested = true;
        if (activeExecutor != null) activeExecutor.stop();
        // Do NOT clear AppExecutors.mainHandler(): it is process-wide shared.
        // `released` already short-circuits this dialog's chained callbacks.
        if (dialog.isShowing()) {
            try { dialog.dismiss(); } catch (Exception ignored) {}
        }
    }
}
