package io.github.abdurazaaqmohammed.feature.organizer;

import android.app.Activity;
import android.app.Dialog;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;

import java.util.List;

/**
 * Live console for one rule run: shows a preview, asks for confirmation,
 * then streams progress/log lines with a Stop button. Self-contained and
 * main-thread safe.
 */
public final class OrganizerRunDialog {

    private final Dialog dialog;
    private final TextView statusView;
    private final TextView logView;
    private final ScrollView scrollView;
    private final Button actionButton;
    private final Button cancelButton;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final StringBuilder buffer = new StringBuilder();
    private final Activity activity;

    private List<OrganizerExecutor.Plan> pendingPlans;
    private OrganizerRule pendingRule;
    private OrganizerExecutor previewExecutor;
    private volatile boolean released;

    public OrganizerRunDialog(@NonNull Activity activity, @NonNull String title) {
        this.activity = activity;
        View v = BaseDialog.inflate(activity, R.layout.dialog_organizer_run);
        statusView = v.findViewById(R.id.orgStatusView);
        logView = v.findViewById(R.id.orgLogView);
        scrollView = v.findViewById(R.id.orgLogScroll);
        actionButton = v.findViewById(R.id.orgActionButton);
        cancelButton = v.findViewById(R.id.orgCancelButton);

        dialog = BaseDialog.builder(activity)
                .setTitle(title)
                .setView(v)
                .setCancelable(false)
                .create();
        // Defaults; actual roles are (re)assigned per phase via configButtons.
        cancelButton.setOnClickListener(btn -> cancelAndDismiss());
        actionButton.setOnClickListener(btn -> {
            if (pendingPlans != null) runPlans();
        });
    }

    /** Cancel closes the dialog without touching files and stops any preview work. */
    private void cancelAndDismiss() {
        if (previewExecutor != null) previewExecutor.stop();
        dismiss();
    }

    public void show() {
        if (!activity.isFinishing() && !activity.isDestroyed() && !dialog.isShowing()) {
            statusView.setText(R.string.organizer_scanning);
            logView.setText("");
            // While scanning, only offer Cancel; confirm controls appear after preview.
            configButtons(true, android.R.string.cancel, v -> cancelAndDismiss(),
                    false, 0, null);
            dialog.show();
        }
    }

    /** Configure the two-button row; hidden buttons ignore their text/listener. */
    private void configButtons(boolean showCancel, int cancelText, View.OnClickListener cancelClick,
                               boolean showAction, Object actionText, View.OnClickListener actionClick) {
        cancelButton.setVisibility(showCancel ? View.VISIBLE : View.GONE);
        if (showCancel) {
            cancelButton.setText(cancelText);
            cancelButton.setOnClickListener(cancelClick);
        }
        actionButton.setVisibility(showAction ? View.VISIBLE : View.GONE);
        if (showAction) {
            if (actionText instanceof Integer) {
                actionButton.setText((Integer) actionText);
            } else if (actionText instanceof CharSequence) {
                actionButton.setText((CharSequence) actionText);
            }
            actionButton.setOnClickListener(actionClick);
        }
    }

    public void dismiss() {
        main.post(() -> {
            if (dialog.isShowing()) {
                try { dialog.dismiss(); } catch (Exception ignored) {}
            }
        });
    }

    private void postIfAlive(Runnable r) {
        if (!released && !activity.isFinishing() && !activity.isDestroyed()) {
            main.post(r);
        }
    }

    /** Called after preview finishes: list the planned files and show a confirm button. */
    public void onPreview(List<OrganizerExecutor.Plan> plans, OrganizerRule rule) {
        postIfAlive(() -> {
            this.pendingPlans = plans;
            this.pendingRule = rule;
            buffer.setLength(0);
            logView.setText("");
            if (plans.isEmpty()) {
                statusView.setText(R.string.organizer_preview_empty);
                logView.setText(R.string.organizer_preview_empty_hint);
                // Nothing to run: show a single Close button on the right.
                configButtons(false, 0, null,
                        true, R.string.organizer_close, v -> dismiss());
                return;
            }
            statusView.setText(activity.getString(R.string.organizer_preview_count, plans.size()));
            StringBuilder sb = new StringBuilder();
            int shown = Math.min(plans.size(), 40);
            for (int i = 0; i < shown; i++) {
                OrganizerExecutor.Plan p = plans.get(i);
                sb.append("• ").append(p.displayName);
                if (rule.needsTargetDir() && p.destAbs != null && !p.destAbs.equals(p.srcAbs)) {
                    sb.append("\n    → ").append(p.destAbs);
                }
                sb.append('\n');
            }
            if (plans.size() > shown) {
                sb.append(activity.getString(R.string.organizer_preview_more, plans.size() - shown));
            }
            logView.setText(sb.toString());
            scrollView.post(() -> scrollView.scrollTo(0, 0));
            // Matched files: Cancel (left) + Run on N (right), side by side.
            configButtons(true, android.R.string.cancel, v -> cancelAndDismiss(),
                    true, activity.getString(R.string.organizer_run_count, plans.size()),
                    v -> runPlans());
        });
    }

    private void runPlans() {
        if (pendingPlans == null || pendingRule == null) return;
        List<OrganizerExecutor.Plan> plans = pendingPlans;
        OrganizerRule rule = pendingRule;
        pendingPlans = null; // prevent the confirm button from starting a second run
        statusView.setText(activity.getString(R.string.organizer_running, 0, plans.size()));
        buffer.setLength(0);
        logView.setText("");
        // Running: a single Stop button (no Close, so a run is never orphaned).
        configButtons(false, 0, null,
                true, R.string.organizer_stop,
                v -> {
                    appendLine(activity.getString(R.string.organizer_stopping));
                    requestStop();
                });
        OrganizerExecutor executor = new OrganizerExecutor(activity, rule, new OrganizerExecutor.Callback() {
            @Override
            public void onLog(String message) {
                appendLine(message);
            }

            @Override
            public void onProgress(int done, int total) {
                postIfAlive(() -> statusView.setText(
                        activity.getString(R.string.organizer_running, done, total)));
            }

            @Override
            public void onPlan(List<OrganizerExecutor.Plan> unused) {}

            @Override
            public void onFinished(boolean stopped, int done, int failed, boolean preview) {
                postIfAlive(() -> {
                    String status;
                    if (stopped) {
                        status = activity.getString(R.string.organizer_stopped, done, failed);
                    } else {
                        status = activity.getString(R.string.organizer_finished, done, failed);
                    }
                    statusView.setText(status);
                    configButtons(false, 0, null,
                            true, R.string.organizer_close, v -> dismiss());
                });
            }
        });
        // Keep a handle so the Stop button can cancel this executor.
        hostRef = executor;
        executor.execute(plans);
    }

    private OrganizerExecutor hostRef;

    /** Forward a stop request to the active executor. */
    public void requestStop() {
        if (hostRef != null) hostRef.stop();
    }

    /** Attach the preview executor so it can be cancelled if the host goes away. */
    public void attachPreviewExecutor(OrganizerExecutor executor) {
        this.previewExecutor = executor;
    }

    public boolean isShowing() {
        return dialog.isShowing();
    }

    /** Called from the host Activity's onDestroy: stop all work and release views. */
    public void release() {
        released = true;
        if (hostRef != null) hostRef.stop();
        if (previewExecutor != null) previewExecutor.stop();
        main.removeCallbacksAndMessages(null);
        if (dialog.isShowing()) {
            try { dialog.dismiss(); } catch (Exception ignored) {}
        }
    }

    private void appendLine(String line) {
        postIfAlive(() -> {
            buffer.append(line).append('\n');
            // Cap the log buffer so a very large run cannot grow unbounded.
            if (buffer.length() > 20000) {
                buffer.delete(0, buffer.length() - 20000);
            }
            logView.setText(buffer.toString());
            scrollView.fullScroll(View.FOCUS_DOWN);
        });
    }
}
