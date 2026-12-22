package io.github.abdurazaaqmohammed.feature.organizer;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.List;

/**
 * Live console for one rule run: shows a preview, asks for confirmation,
 * then streams progress/log lines with a Stop button. Self-contained and
 * main-thread safe.
 */
public final class OrganizerRunDialog {

    private final AlertDialog dialog;
    private final TextView statusView;
    private final LinearProgressIndicator progress;
    private final TextView logView;
    private final LinearLayout previewList;
    private final ScrollView scrollView;
    private final MaterialButton actionButton;
    private final MaterialButton cancelButton;
    private final Handler main = AppExecutors.mainHandler();
    private final StringBuilder buffer = new StringBuilder();
    private final Activity activity;
    /** Builder context: dialog widgets must not use the activity context. */
    private final Context dialogContext;

    private List<OrganizerExecutor.Plan> pendingPlans;
    private OrganizerRule pendingRule;
    private OrganizerExecutor previewExecutor;
    private OrganizerExecutor hostRef;
    private volatile boolean released;

    public OrganizerRunDialog(@NonNull Activity activity, @NonNull String title) {
        this.activity = activity;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        // Build the dialog widgets with the builder context so the dialog
        // overlay theme is inherited instead of the activity theme.
        Context context = builder.getContext();
        dialogContext = context;
        View v = LayoutInflater.from(context)
                .inflate(R.layout.dialog_organizer_run, null, false);
        statusView = v.findViewById(R.id.orgStatusView);
        progress = v.findViewById(R.id.orgProgress);
        logView = v.findViewById(R.id.orgLogView);
        previewList = v.findViewById(R.id.orgPreviewList);
        scrollView = v.findViewById(R.id.orgLogScroll);

        LinearLayout buttonRow = v.findViewById(R.id.orgButtonRow);
        cancelButton = UiButtons.create(context, android.R.string.cancel, UiButtons.Variant.TEXT);
        actionButton = UiButtons.create(context, R.string.organizer_run, UiButtons.Variant.PRIMARY);
        buttonRow.addView(cancelButton, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        actionParams.setMarginStart(UiButtons.dp(context, 8));
        buttonRow.addView(actionButton, actionParams);

        dialog = builder
                .setTitle(title)
                .setView(v)
                .setCancelable(false)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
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
            progress.setVisibility(View.GONE);
            setStatusTone(false);
            logView.setText("");
            logView.setVisibility(View.VISIBLE);
            previewList.setVisibility(View.GONE);
            previewList.removeAllViews();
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

    /**
     * Called during the preview phase when the scan itself failed (permissions,
     * unreadable path, ...). The executor always resolves onPlan() first with an
     * empty list, which would show a misleading "No matching files"; this method
     * overrides that with the real error so the user can act on it.
     */
    public void onPreviewError(String message) {
        postIfAlive(() -> {
            pendingPlans = null; // nothing can be run after a scan failure
            progress.setVisibility(View.GONE);
            statusView.setText(R.string.organizer_scan_failed);
            logView.setVisibility(View.VISIBLE);
            previewList.setVisibility(View.GONE);
            buffer.setLength(0);
            buffer.append(message);
            logView.setText(buffer.toString());
            configButtons(false, 0, null,
                    true, R.string.organizer_close, v -> dismiss());
        });
    }

    /** Called after preview finishes: list the planned files and show a confirm button. */
    public void onPreview(List<OrganizerExecutor.Plan> plans, OrganizerRule rule) {
        postIfAlive(() -> {
            this.pendingPlans = plans;
            this.pendingRule = rule;
            progress.setVisibility(View.GONE);
            buffer.setLength(0);
            logView.setText("");
            if (plans.isEmpty()) {
                statusView.setText(R.string.organizer_preview_empty);
                logView.setVisibility(View.VISIBLE);
                previewList.setVisibility(View.GONE);
                logView.setText(R.string.organizer_preview_empty_hint);
                configButtons(false, 0, null,
                        true, R.string.organizer_close, v -> dismiss());
                return;
            }
            // Count skipped files so the mismatch between "matched" and
            // "runnable" is explained up front instead of leaving the user to
            // wonder why some greyed-out rows cannot be checked (issue: scan
            // shows many, runnable count is smaller).
            int skipped = 0;
            for (OrganizerExecutor.Plan p : plans) if (p.skipReason != null) skipped++;
            statusView.setText(skipped > 0
                    ? activity.getString(R.string.organizer_preview_count_skipped,
                            plans.size(), skipped)
                    : activity.getString(R.string.organizer_preview_count, plans.size()));
            // Build a checkable preview list; every plan starts enabled.
            previewList.removeAllViews();
            for (OrganizerExecutor.Plan p : plans) {
                StringBuilder line = new StringBuilder("• ").append(p.displayName);
                if (p.destAbs != null && !p.destAbs.equals(p.srcAbs)) {
                    line.append("\n    → ").append(p.destAbs);
                }
                if (p.skipReason != null) {
                    // Matched, but target occupied under SKIP policy. Put the
                    // reason on its own, clearly labelled line and keep the row
                    // disabled so it is never counted as a pending write.
                    line.append("\n    ").append(
                            activity.getString(R.string.organizer_preview_skip_reason, p.skipReason));
                } else {
                    p.enabled = true;
                }
                CheckBox cb = new CheckBox(dialogContext);
                cb.setText(line.toString());
                AppFont.applyTo(cb);
                cb.setChecked(p.enabled);
                if (p.skipReason != null) {
                    // Colliding files cannot be forced through SKIP; make the
                    // disabled state visible instead of letting the user check
                    // a box that would still be skipped at execution time.
                    cb.setEnabled(false);
                } else {
                    cb.setOnCheckedChangeListener((btn, checked) -> {
                        p.enabled = checked;
                        updateRunButton();
                    });
                }
                previewList.addView(cb);
            }
            logView.setVisibility(View.GONE);
            previewList.setVisibility(View.VISIBLE);
            scrollView.post(() -> scrollView.scrollTo(0, 0));
            int enabledCount = 0;
            for (OrganizerExecutor.Plan p : plans) if (p.enabled) enabledCount++;
            configButtons(true, android.R.string.cancel, v -> cancelAndDismiss(),
                    true, activity.getString(R.string.organizer_run_count, enabledCount),
                    v -> runPlans());
        });
    }

    /** Refresh the "Run on N" label to reflect the number of checked files. */
    private void updateRunButton() {
        if (pendingPlans == null) return;
        int n = 0;
        for (OrganizerExecutor.Plan p : pendingPlans) if (p.enabled) n++;
        actionButton.setText(activity.getString(R.string.organizer_run_count, n));
    }

    private void runPlans() {
        if (pendingPlans == null || pendingRule == null) return;
        int enabled = 0;
        for (OrganizerExecutor.Plan p : pendingPlans) if (p.enabled) enabled++;
        if (enabled == 0) {
            feedbackNothingSelected();
            return;
        }
        List<OrganizerExecutor.Plan> plans = pendingPlans;
        OrganizerRule rule = pendingRule;
        pendingPlans = null; // prevent the confirm button from starting a second run
        logView.setVisibility(View.VISIBLE);
        previewList.setVisibility(View.GONE);
        statusView.setText(activity.getString(R.string.organizer_running, 0, enabled));
        setStatusTone(false);
        progress.setIndeterminate(false);
        progress.setProgressCompat(0, false);
        progress.setVisibility(View.VISIBLE);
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
                postIfAlive(() -> {
                    statusView.setText(activity.getString(R.string.organizer_running, done, total));
                    // Definite bar: total is known up front from the plan list.
                    progress.setIndeterminate(false);
                    progress.setProgressCompat(done, true);
                });
            }

            @Override
            public void onPlan(List<OrganizerExecutor.Plan> unused) {}

            @Override
            public void onFinished(boolean stopped, int done, int failed, int skipped,
                                   boolean preview) {
                postIfAlive(() -> {
                    String status;
                    if (stopped) {
                        status = skipped > 0
                                ? activity.getString(R.string.organizer_stopped_skipped,
                                        done, skipped, failed)
                                : activity.getString(R.string.organizer_stopped, done, failed);
                    } else {
                        status = skipped > 0
                                ? activity.getString(R.string.organizer_finished_skipped,
                                        done, skipped, failed)
                                : activity.getString(R.string.organizer_finished, done, failed);
                    }
                    statusView.setText(status);
                    progress.setVisibility(View.GONE);
                    setStatusTone(failed > 0);
                    configButtons(false, 0, null,
                            true, R.string.organizer_close, v -> dismiss());
                });
            }
        });
        // Keep a handle so the Stop button can cancel this executor.
        hostRef = executor;
        executor.execute(plans);
    }

    /** Failures tint the status line; a clean run keeps the primary tone. */
    private void setStatusTone(boolean hasFailures) {
        statusView.setTextColor(MaterialColors.getColor(statusView, hasFailures
                ? com.google.android.material.R.attr.colorError
                : com.google.android.material.R.attr.colorPrimary));
    }

    private void feedbackNothingSelected() {
        statusView.setText(R.string.organizer_preview_empty);
        logView.setVisibility(View.VISIBLE);
        previewList.setVisibility(View.GONE);
        logView.setText(R.string.organizer_none_selected);
    }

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
        // Do NOT clear AppExecutors.mainHandler(): it is a process-wide shared
        // Handler and removeCallbacksAndMessages(null) would drop unrelated
        // components' UI callbacks. `released` already guards every callback
        // posted by this dialog (see postIfAlive / appendLine).
        if (dialog.isShowing()) {
            try { dialog.dismiss(); } catch (Exception ignored) {}
        }
    }

    /**
     * Cap the log buffer on a line boundary. Cutting at a raw character offset
     * could land inside a surrogate pair and leave half an emoji at the top.
     */
    private void trimBuffer() {
        final int cap = 20000;
        if (buffer.length() <= cap) return;
        int cut = buffer.length() - cap;
        int nl = buffer.indexOf("\n", cut);
        buffer.delete(0, nl >= 0 ? nl + 1 : cut);
    }

    private void appendLine(String line) {
        postIfAlive(() -> {
            buffer.append(line).append('\n');
            trimBuffer();
            logView.setText(buffer.toString());
            scrollView.fullScroll(View.FOCUS_DOWN);
        });
    }
}
