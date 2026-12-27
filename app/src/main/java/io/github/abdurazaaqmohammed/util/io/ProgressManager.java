package io.github.abdurazaaqmohammed.util.io;

import io.github.abdurazaaqmohammed.util.misc.AppLogs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.BackgroundOperationService;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;

import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressActionReceiver;
import io.github.abdurazaaqmohammed.util.io.TransferControl;

import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.reandroid.apk.APKLogger;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * Live progress dialog for long running file work (copy, move, delete, extract,
 * compress, …).
 *
 * <p>Callers push state from a worker thread ({@link #setText}, {@link #setProgress},
 * {@link #setFile}, {@link #setPaths}, {@link #addBytes}) and this class owns all
 * rendering: a 400 ms ticker on the main thread samples the counters, derives a
 * smoothed transfer rate and an ETA, and repaints the dialog (or the fallback
 * notification while the dialog is hidden).
 *
 * <p>Bytes are the preferred unit whenever {@link #setBytes} or {@link #addBytes}
 * reported a total, because a byte bar moves smoothly inside one large file
 * instead of jumping once per file. Item counts remain the fallback so every
 * existing caller that only calls {@link #setProgress} keeps working unchanged.
 */
public class ProgressManager {

    /** Repaint cadence. 10 fps keeps the bar visually smooth while staying light. */
    private static final long TICK_MS = 100L;
    /** Indeterminate mode animates natively in RenderThread; 500 ms suffices for elapsed time text. */
    private static final long INDETERMINATE_TICK_MS = 500L;
    /** Ignore samples closer together than this; the rate would be pure noise. */
    private static final long SAMPLE_MIN_MS = 120L;
    /** Minimum interval between background notification updates. */
    private static final long NOTIFICATION_MIN_MS = 500L;
    /**
     * Hide the rate and ETA once the counter has been static this long: a
     * stalled counter means the reported rate is stale, and dividing the
     * remaining bytes by it produces absurd estimates like "come back tomorrow".
     */
    private static final long STALL_LIMIT_MS = 3000L;
    /** Weight of the newest sample in the exponential moving average. */
    private static final double SPEED_SMOOTHING = 0.45d;
    /** Determinate byte bars use 10,000 steps for fine granularity without int overflow past 2 GB. */
    private static final int BYTE_BAR_SCALE = 10000;

    private static final long BACK_CANCEL_WINDOW_MS = 2000L;

    private volatile Activity activity;
    private final Handler handler;
    /** True when the caller has no idea about sizes yet (spinner until proven otherwise). */
    private final boolean indeterminate;

    /** Explicit control capability for a progress operation. */
    public enum ControlMode {
        NONE,
        CANCEL_ONLY,
        PAUSE_AND_CANCEL
    }

    /**
     * Pause / resume / cancel token for this operation.
     *
     * <p>It exists for every instance, but only operations that opt in via
     * {@link #setControllable(boolean)} or {@link #setCancellable(boolean)}
     * show controls and consult it, so a job that cannot be stopped safely
     * never offers a broken Stop button.
     */
    private final TransferControl control = new TransferControl();
    /** Control buttons exposed for this operation. */
    private volatile ControlMode controlMode = ControlMode.NONE;
    /** Whether the dialog shows the Hide-to-background button. */
    private volatile boolean hideable = true;
    /** Whether clicking Cancel asks for confirmation first (default true). */
    private volatile boolean confirmCancel = true;
    /** Set while a cancel has been requested but the worker has not stopped yet. */
    private volatile boolean cancelling;
    /** Sticky cancel request. onFinished() never clears this flag. */
    private volatile boolean cancelRequested;
    private long lastBackPressMs;

    public AlertDialog dialog;
    private View contentView;
    private DialogViews dialogViews;

    private static final class DialogViews {
        final View root;
        final TextView op;
        final TextView title;
        final TextView file;
        final ProgressBar currentFileProgressBar;
        final TextView totalProgressLabel;
        final View pathsBox;
        final View fromRow;
        final TextView fromPath;
        final View toRow;
        final TextView toPath;
        final ProgressBar progressBar;
        final TextView count;
        final TextView speed;
        final View controlRow;
        final TextView pausedBadge;
        final View pauseButton;
        final View cancelButton;

        DialogViews(View v) {
            this.root = v;
            this.op = v.findViewById(R.id.operationLabel);
            this.title = v.findViewById(R.id.dialogTitle);
            this.file = v.findViewById(R.id.currentFile);
            this.currentFileProgressBar = v.findViewById(R.id.currentFileProgressBar);
            this.totalProgressLabel = v.findViewById(R.id.totalProgressLabel);
            this.pathsBox = v.findViewById(R.id.pathsBox);
            this.fromRow = v.findViewById(R.id.fromRow);
            this.fromPath = v.findViewById(R.id.fromPath);
            this.toRow = v.findViewById(R.id.toRow);
            this.toPath = v.findViewById(R.id.toPath);
            this.progressBar = v.findViewById(R.id.progressBar);
            this.count = v.findViewById(R.id.progressCount);
            this.speed = v.findViewById(R.id.transferSpeed);
            this.controlRow = v.findViewById(R.id.controlRow);
            this.pausedBadge = v.findViewById(R.id.pausedBadge);
            this.pauseButton = v.findViewById(R.id.pauseButton);
            this.cancelButton = v.findViewById(R.id.cancelButton);
            // Inflated under the dialog builder context, whose inflater does
            // not carry the activity app-font factory: apply it to every
            // text in the body explicitly (styles preserved, no-op when unset).
            applyAppFontToTexts(v);
        }

        private static void applyAppFontToTexts(View root) {
            if (root instanceof TextView text) AppFont.applyTo(text);
            if (root instanceof android.view.ViewGroup group) {
                for (int i = 0; i < group.getChildCount(); i++) {
                    applyAppFontToTexts(group.getChildAt(i));
                }
            }
        }
    }

    // ---- pushed by callers, read by the ticker -----------------------------
    private volatile String currentText;
    private volatile String operationLabel;
    private volatile String fileName;
    private volatile String fromPath;
    private volatile String toPath;

    private volatile int progressVal;
    private volatile int maxVal;
    private final AtomicInteger streamedItemsDone = new AtomicInteger();
    private final AtomicLong bytesDone = new AtomicLong();
    /** Negative until a byte total is known. */
    private volatile long bytesTotal = -1L;
    private final AtomicLong currentFileBytesDone = new AtomicLong();
    private volatile long currentFileBytesTotal = -1L;
    private volatile boolean showDualProgress;
    private volatile boolean showItemCounterInTitle;
    private volatile boolean incrementItemsOnFile;
    private volatile String displayBasePath;
    private int savedProgressBarTopMargin = -1;

    private volatile boolean hidden;
    private volatile boolean keepAliveInBackground;
    private volatile boolean activityPaused;
    private volatile boolean dismissed;
    private final AtomicBoolean activated = new AtomicBoolean();
    private final AtomicBoolean dismissRequested = new AtomicBoolean();

    // ---- owned by the ticker (main thread only) ----------------------------
    private long startMs = -1L;
    private long lastSampleMs = -1L;
    private long lastNotificationMs = -1L;
    private long lastSampleBytes;
    private long lastSampleItems;
    /** When the counters last actually moved, so a stall can be detected. */
    private long lastByteMoveMs = -1L;
    private long lastItemMoveMs = -1L;
    private double speedBps;
    private double itemRate;

    private NotificationManagerCompat nm;

    private static final String CHANNEL_ID = "progress_channel";
    private static final AtomicInteger NEXT_NOTIFICATION_ID = new AtomicInteger(2000);
    private final int notificationId = NEXT_NOTIFICATION_ID.getAndIncrement();
    private final ExecutorService notificationWorker = AppExecutors.io();
    private final AtomicBoolean notificationQueued = new AtomicBoolean();

    private static final List<ProgressManager> activeInstances = new CopyOnWriteArrayList<>();
    /** Every live operation, hidden or not, so an app exit can cancel them all. */
    private static final List<ProgressManager> liveInstances = new CopyOnWriteArrayList<>();

    /**
     * Releases a worker parked in {@link TransferControl#checkpoint()} when the
     * host activity is destroyed (recreate/theme change): nobody can resume it
     * through the dead dialog, so without this the io thread parks forever
     * (§8.107/§8.110). Running (unpaused) operations are left to finish and
     * self-dismiss as before; only the paused-leak case is cancelled here.
     */
    private final android.app.Application.ActivityLifecycleCallbacks destroyWatcher =
            new android.app.Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityCreated(Activity a, Bundle b) {}
                @Override public void onActivityStarted(Activity a) {}
                @Override public void onActivityResumed(Activity a) {
                    if (a == activity && !dismissed) ProgressManager.onActivityResumed(a);
                }
                @Override public void onActivityPaused(Activity a) {
                    if (a == activity && !dismissed && !a.isFinishing()) {
                        activityPaused = true;
                        startBackgroundServiceQuietly();
                    }
                }
                @Override public void onActivityStopped(Activity a) {}
                @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
                @Override public void onActivityDestroyed(Activity a) {
                    if (a != activity) return;
                    AlertDialog d = dialog;
                    dialog = null;
                    contentView = null;
                    dialogViews = null;
                    if (d != null) {
                        try {
                            if (d.isShowing()) d.dismiss();
                        } catch (Exception ignored) {
                        }
                    }
                    if (!control.isPaused() || hidden) return;
                    cancelling = true;
                    try {
                        notificationWorker.execute(control::cancel);
                    } catch (java.util.concurrent.RejectedExecutionException ignored) {
                        control.cancel();
                    }
                    dismiss();
                }
            };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (dismissed) {
                stopTicker();
                return;
            }
            sampleRates();
            render();
            boolean isIndeterminateBar = bytesTotal <= 0 && maxVal <= 0;
            long delay = (hidden || activityPaused) ? NOTIFICATION_MIN_MS
                    : (isIndeterminateBar ? INDETERMINATE_TICK_MS : TICK_MS);
            handler.postDelayed(this, delay);
        }
    };

    public static void restoreHidden() {
        for (ProgressManager pm : activeInstances) {
            if (pm.hidden && !pm.dismissed) {
                pm.restore();
            }
        }
    }

    /**
     * Handles notification taps ({@code RESTORE_PROGRESS}) in both {@code onNewIntent}
     * and {@code onResume}/{@code onCreate}, re-hosting the dialog onto {@code resumed}
     * if the original host activity finished or was destroyed while hidden.
     */
    public static void restoreFromIntent(Activity resumed, Intent intent) {
        if (resumed == null || intent == null) return;
        boolean isRestoreAction = "io.github.abdurazaaqmohammed.RESTORE_PROGRESS".equals(intent.getAction());
        boolean hasExtra = intent.getBooleanExtra("restore_progress", false);
        if (!isRestoreAction && !hasExtra) return;

        int targetId = intent.getIntExtra("progress_notification_id", -1);
        // Consume the extras so onResume/onNewIntent do not restore twice.
        intent.removeExtra("restore_progress");
        intent.removeExtra("progress_notification_id");
        if (isRestoreAction) intent.setAction(null);

        Runnable action = () -> {
            if (resumed.isFinishing() || resumed.isDestroyed()) return;
            ProgressManager matched = null;
            if (targetId >= 0) {
                matched = operation(targetId);
            }
            // Legacy intents carry no id; only then fall back to any hidden
            // operation. An explicit id that no longer resolves must not
            // restore an unrelated operation.
            if (matched == null && targetId < 0) {
                for (ProgressManager pm : activeInstances) {
                    if (pm.hidden && !pm.dismissed) {
                        matched = pm;
                        break;
                    }
                }
            }
            if (matched == null || matched.dismissed) return;
            matched.restoreOn(resumed);
        };
        if (Looper.myLooper() == Looper.getMainLooper()) action.run();
        else AppExecutors.mainHandler().post(action);
    }

    private void restoreOn(Activity host) {
        if (dismissed || host == null || host.isFinishing() || host.isDestroyed()) return;
        hidden = false;
        activityPaused = false;
        cancelNotification();
        stopBackgroundServiceIfIdle();
        if (activity != host) {
            AlertDialog old = dialog;
            dialog = null;
            contentView = null;
            dialogViews = null;
            if (old != null) {
                try {
                    if (old.isShowing()) old.dismiss();
                } catch (Exception ignored) {
                }
            }
            activity = host;
            ensureDialogShown();
        } else if (dialog != null) {
            dialog.show();
            startTicker();
        } else {
            ensureDialogShown();
        }
    }

    /** A point-in-time view of an operation for the Tasks screen. */
    public record TaskSnapshot(ProgressManager operation, String title, String operationLabel,
                               String fileName, String status, String progressText,
                               int percent, boolean indeterminate) {}

    /** Returns a snapshot of every operation that has not finished yet. */
    public static List<TaskSnapshot> getLiveTasks() {
        List<TaskSnapshot> tasks = new ArrayList<>();
        for (ProgressManager pm : liveInstances) {
            if (!pm.dismissed) tasks.add(pm.taskSnapshot());
        }
        return tasks;
    }

    private TaskSnapshot taskSnapshot() {
        String title = currentText;
        if (isBlank(title)) title = operationLabel;
        if (isBlank(title)) title = activity.getString(R.string.progress_working);

        String status;
        if (cancelling || control.isCancelled()) {
            status = activity.getString(R.string.progress_cancelling);
        } else if (control.isPaused()) {
            status = activity.getString(R.string.progress_paused);
        } else if (hidden) {
            status = activity.getString(R.string.task_status_background);
        } else {
            status = activity.getString(R.string.task_status_running);
        }

        String progressText = buildStatsLine();
        String speed = buildSpeedLine();
        if (!isBlank(speed)) {
            progressText = isBlank(progressText) ? speed : progressText + " • " + speed;
        }
        return new TaskSnapshot(this, title, operationLabel, fileName, status, progressText,
                percent(), !hasBytes() && maxVal <= 0);
    }

    public static boolean hasHidden() {
        for (ProgressManager pm : activeInstances) {
            if (pm.hidden && !pm.dismissed) return true;
        }
        return false;
    }

    /** True while any live operation is hidden, backgrounded, or marked to survive app switching. */
    public static boolean hasBackgroundWork() {
        for (ProgressManager pm : liveInstances) {
            if (!pm.dismissed && (pm.hidden || pm.keepAliveInBackground || pm.activityPaused)) return true;
        }
        return false;
    }

    /**
     * Re-displays live non-hidden progress dialogs when their host activity resumes
     * (including after switching away/back or recreating the activity), and winds down
     * the foreground keep-alive service if nothing else requires it.
     */
    public static void onActivityResumed(Activity resumed) {
        if (resumed == null) return;
        Runnable action = () -> {
            if (resumed.isFinishing() || resumed.isDestroyed()) return;
            for (ProgressManager pm : liveInstances) {
                if (pm.dismissed || !pm.activated.get()) continue;
                Activity host = pm.activity;
                if (host == resumed) {
                    pm.activityPaused = false;
                    if (!pm.hidden && (pm.dialog == null || !pm.dialog.isShowing())) {
                        pm.ensureDialogShown();
                    }
                    pm.stopBackgroundServiceIfIdle();
                } else if (host != null && (host.isDestroyed() || host.isFinishing())
                        && host.getClass() == resumed.getClass()) {
                    pm.activity = resumed;
                    pm.activityPaused = false;
                    if (!pm.hidden) {
                        pm.ensureDialogShown();
                    }
                    pm.stopBackgroundServiceIfIdle();
                }
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) action.run();
        else AppExecutors.mainHandler().post(action);
    }

    public Activity getHostActivity() {
        return activity;
    }

    /** Keeps the foreground service active while this long-running job is alive, even before hiding. */
    public ProgressManager keepAliveInBackground() {
        this.keepAliveInBackground = true;
        return this;
    }

    /**
     * Pauses the running operation, or resumes it when it is already paused.
     *
     * <p>Called from the notification action, where there is no dialog to
     * read the current state from.
     */
    public static void togglePauseActive() {
        ProgressManager pm = activeOperation();
        if (pm == null) return;
        if (pm.control.isPaused()) pm.resume();
        else pm.pause();
    }

    public static void togglePause(int notificationId) {
        ProgressManager pm = operation(notificationId);
        if (pm == null) return;
        if (pm.control.isPaused()) pm.resume(); else pm.pause();
    }

    public static void cancel(int notificationId) {
        ProgressManager pm = operation(notificationId);
        if (pm != null) pm.cancel();
    }

    private static ProgressManager operation(int notificationId) {
        for (ProgressManager pm : liveInstances)
            if (pm.notificationId == notificationId && !pm.dismissed) return pm;
        return null;
    }

    /** Cancels the running operation from the notification action. */
    public static void cancelActive() {
        ProgressManager pm = activeOperation();
        if (pm != null) pm.cancel();
    }

    /**
     * Cancels and dismisses every live operation. Used when the app exits so
     * copy/move/delete/extract workers unwind instead of being killed mid-write.
     */
    public static void cancelAll() {
        for (ProgressManager pm : new ArrayList<>(liveInstances)) {
            try {
                pm.cancelForExit();
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Cancels this operation even when it does not expose user-facing controls
     * (the exit button must still unwind every worker it can).
     */
    private void cancelForExit() {
        cancelling = true;
        notificationWorker.execute(control::cancel);
        dismiss();
    }

    /** The controllable operation that is still running, or null. */
    private static ProgressManager activeOperation() {
        for (ProgressManager pm : activeInstances) {
            if (!pm.dismissed && pm.isCancellable() && !pm.control.isCancelled()) return pm;
        }
        return null;
    }

    public ProgressManager(Activity activity, boolean indeterminate) {
        this.activity = activity;
        this.handler = AppExecutors.mainHandler();
        this.indeterminate = indeterminate;
        initChannel();
    }

    /** Registers this operation as live only once UI/work actually starts. */
    private void activate() {
        if (dismissed || !activated.compareAndSet(false, true)) return;
        liveInstances.add(this);
        Activity host = activity;
        if (host != null) {
            try {
                host.getApplication().registerActivityLifecycleCallbacks(destroyWatcher);
            } catch (RuntimeException ignored) {
            }
        }
        // dismiss() may have raced the registration above: its cleanup
        // runnable can already have passed the activated check, so it would
        // never unregister this watcher or remove this instance. Self-clean
        // instead of leaking both until the host is destroyed.
        if (dismissed || dismissRequested.get()) {
            liveInstances.remove(this);
            activeInstances.remove(this);
            if (host != null) {
                try {
                    host.getApplication().unregisterActivityLifecycleCallbacks(destroyWatcher);
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    // =======================================================================
    // Pause / resume / cancel
    // =======================================================================

    /**
     * The token that carries the user's pause / cancel intent to the worker.
     *
     * <p>Callers pass it to the code that performs the work; that code calls
     * {@link TransferControl#checkpoint()} at safe points so a paused
     * operation really stops and a cancelled one really unwinds.
     */
    public TransferControl control() {
        return control;
    }

    /**
     * Offers the pause and cancel buttons for this operation.
     *
     * <p>Only enable this for work that really honours the control, otherwise
     * the buttons would be a lie.
     */
    public ProgressManager setControllable(boolean controllable) {
        this.controlMode = controllable ? ControlMode.PAUSE_AND_CANCEL : ControlMode.NONE;
        return this;
    }

    /**
     * Offers an immediate Cancel button without Pause for operations that can abort
     * safely but do not support mid-operation Pause.
     */
    public ProgressManager setCancellable(boolean cancellable) {
        this.controlMode = cancellable ? ControlMode.CANCEL_ONLY : ControlMode.NONE;
        if (cancellable) this.confirmCancel = false;
        return this;
    }

    /** Explicitly documents why an operation cannot safely offer cancellation. */
    public ProgressManager setNonCancellable(String reason) {
        this.controlMode = ControlMode.NONE;
        return this;
    }

    /** Controls whether the Hide-to-background button is shown on the dialog. */
    public ProgressManager setHideable(boolean hideable) {
        this.hideable = hideable;
        return this;
    }

    /** Controls whether the Cancel button asks for confirmation before cancelling. */
    public ProgressManager setConfirmCancel(boolean confirmCancel) {
        this.confirmCancel = confirmCancel;
        return this;
    }

    public boolean isCancellable() {
        return controlMode != ControlMode.NONE;
    }

    public boolean isPausable() {
        return controlMode == ControlMode.PAUSE_AND_CANCEL;
    }

    public boolean isControllable() {
        return isCancellable();
    }

    /** Registers a callback invoked immediately when this operation is cancelled. */
    public ProgressManager onCancel(Runnable action) {
        if (action == null) return this;
        control.addListener(new TransferControl.Listener() {
            @Override
            public void onCancel() {
                action.run();
            }
        });
        return this;
    }

    /** Interrupts and cancels the given {@link Future} when this operation is cancelled. */
    public ProgressManager bindFuture(Future<?> future) {
        return onCancel(() -> {
            if (future != null) future.cancel(true);
        });
    }

    /** Interrupts the given worker {@link Thread} when this operation is cancelled. */
    public ProgressManager bindThread(Thread thread) {
        return onCancel(() -> {
            if (thread != null) thread.interrupt();
        });
    }

    /** Terminates the given native {@link Process} forcibly when this operation is cancelled. */
    public ProgressManager bindProcess(Process process) {
        return onCancel(() -> {
            if (process != null) process.destroyForcibly();
        });
    }

    /** True while the operation is paused and waiting for the user. */
    public boolean isPaused() {
        return control.isPaused();
    }

    /** True once the user cancelled and the worker has not finished unwinding. */
    public boolean isCancelling() {
        // control.cancel() runs asynchronously on the notification worker.
        // The sticky flag covers the gap before that worker runs.
        // It also covers the gap after onFinished() clears cancelling.
        return cancelRequested || cancelling || control.isCancelled();
    }

    /**
     * Pauses the operation. The worker parks at its next checkpoint, so no
     * work continues in the background.
     */
    public void pause() {
        if (!isPausable() || dismissed || control.isCancelled()) return;
        notificationWorker.execute(() -> { control.pause(); handler.post(this::render); });
        handler.post(this::render);
    }

    /** Resumes a paused operation; the worker continues where it stopped. */
    public void resume() {
        if (!isPausable() || dismissed) return;
        notificationWorker.execute(() -> { control.resume(); handler.post(this::render); });
        handler.post(this::render);
    }

    /**
     * Cancels the operation.
     *
     * <p>The dialog stays up showing that the operation is being cancelled and
     * closes itself once the worker has actually stopped, so the user is never
     * told "cancelled" while work is still running.
     */
    public void cancel() {
        if (!isCancellable() || dismissed || control.isCancelled()) return;
        cancelling = true;
        cancelRequested = true;
        // A shell-control listener can spawn su and wait. Never do that on the
        // main thread: hiding/restoring or tapping Stop must remain responsive.
        notificationWorker.execute(() -> { control.cancel(); handler.post(this::render); });
        handler.post(this::render);
    }

    /**
     * Called by the worker once it has stopped for good. Closes the dialog
     * when the operation was cancelled.
     */
    public void onFinished() {
        cancelling = false;
        if (control.isCancelled()) dismiss();
        else render();
    }

    // =======================================================================
    // Public API
    // =======================================================================

    public ProgressManager show() {
        if (dismissed) return this;
        activate();
        markStarted();
        handler.post(() -> {
            if (dismissed || hidden) return;
            ensureDialogShown();
            if (keepAliveInBackground) startBackgroundServiceQuietly();
        });
        return this;
    }

    private void ensureDialogShown() {
        Activity host = activity;
        if (dismissed || hidden || host == null || host.isFinishing() || host.isDestroyed()
                || (dialog != null && dialog.isShowing())) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        contentView = LayoutInflater.from(builder.getContext())
                .inflate(R.layout.progress_dialog, null, false);
        dialogViews = new DialogViews(contentView);
        View hideBtn = contentView.findViewById(R.id.hideButton);
        hideBtn.setVisibility(hideable ? View.VISIBLE : View.GONE);
        hideBtn.setOnClickListener(v1 -> hide());
        dialogViews.progressBar.setIndeterminate(indeterminate);
        dialog = builder.setView(contentView).show();
        setupControls();
        render();
        startTicker();
    }

    /**
     * Wires the pause and cancel buttons, when this operation supports them.
     *
     * <p>The pause button toggles between Pause and Resume so one button
     * covers both directions, and the dialog itself is made non-cancelable:
     * closing it by tapping outside would leave the work running with no way
     * to stop it.
     */
    private void setupControls() {
        // The dialog must not be dismissed by tapping outside or by Back while work runs.
        if (dialog != null) {
            dialog.setCanceledOnTouchOutside(false);
            dialog.setCancelable(false);
        }
        View controlRow = contentView.findViewById(R.id.controlRow);
        if (!isCancellable()) {
            controlRow.setVisibility(View.GONE);
            return;
        }
        controlRow.setVisibility(View.VISIBLE);
        View pauseBtn = contentView.findViewById(R.id.pauseButton);
        if (isPausable()) {
            pauseBtn.setVisibility(View.VISIBLE);
            pauseBtn.setOnClickListener(v -> {
                if (control.isCancelled()) return;
                if (control.isPaused()) resume();
                else pause();
                render();
            });
        } else {
            pauseBtn.setVisibility(View.GONE);
        }
        contentView.findViewById(R.id.cancelButton).setOnClickListener(v -> {
            if (confirmCancel) confirmCancel();
            else cancel();
        });
        if (dialog != null) {
            dialog.setOnKeyListener((d, keyCode, event) -> {
                if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
                    if (!isCancellable() || dismissed || control.isCancelled()) return true;
                    long now = SystemClock.uptimeMillis();
                    if (now - lastBackPressMs <= BACK_CANCEL_WINDOW_MS) {
                        lastBackPressMs = 0L;
                        cancel();
                    } else {
                        lastBackPressMs = now;
                        feedback(R.string.progress_back_again_to_cancel);
                    }
                    return true;
                }
                return false;
            });
        }
    }

    /**
     * Asks before cancelling, because a cancelled copy or delete cannot be
     * undone.
     */
    private void confirmCancel() {
        if (control.isCancelled()) return;
        AlertDialog confirm = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.progress_cancel_confirm)
                .setMessage(R.string.progress_cancel_confirm_msg)
                .setPositiveButton(R.string.cancel, (d, w) -> cancel())
                .setNegativeButton(R.string.progress_keep_waiting, null));
        applyChrome(confirm);
    }

    // Shared-infra feedback: ProgressManager serves many hosts, so there is no
    // page bottom bar to anchor to — MpFeedback falls back to a Toast (or an
    // above-keyboard Snackbar) per its contract.
    private void feedback(int resId) {
        Activity host = activity;
        if (host == null || host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, host.getString(resId), null);
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    public void setText(int id, String append) {
        setText(activity.getString(id, append));
    }

    public ProgressManager setText(String text) {
        this.currentText = text;
        return this;
    }

    /**
     * Caption shown above the title, e.g. {@code COPY} or {@code EXTRACT}.
     * Pass 0 or null to hide it.
     */
    public ProgressManager setOperation(int resId) {
        return setOperation(resId == 0 ? null : activity.getString(resId));
    }

    public ProgressManager setOperation(String label) {
        this.operationLabel = label;
        return this;
    }

    /** Name of the item currently being processed, shown on its own line. */
    public ProgressManager setFile(String name) {
        this.fileName = name;
        return this;
    }

    public ProgressManager setFile(File file) {
        return setFile(file == null ? null : file.getName());
    }

    /** Absolute source/destination paths of the current item; either may be null. */
    public ProgressManager setPaths(String from, String to) {
        this.fromPath = from;
        this.toPath = to;
        return this;
    }

    public ProgressManager setPaths(File from, File to) {
        return setPaths(from == null ? null : from.getAbsolutePath(),
                to == null ? null : to.getAbsolutePath());
    }

    public ProgressManager setSource(File from) {
        this.fromPath = from == null ? null : from.getAbsolutePath();
        return this;
    }

    public ProgressManager setDestination(File to) {
        this.toPath = to == null ? null : to.getAbsolutePath();
        return this;
    }

    /** Declares the byte size of the work so speed, ETA and a smooth bar can be shown. */
    public ProgressManager setBytes(long done, long total) {
        markStarted();
        this.bytesDone.set(Math.max(0L, done));
        this.bytesTotal = total > 0 ? total : -1L;
        return this;
    }

    /** Adds to the byte counter. Safe to call thousands of times per second. */
    public ProgressManager addBytes(long delta) {
        if (delta > 0) bytesDone.addAndGet(delta);
        return this;
    }

    public ProgressManager setProgress(int progress, int max) {
        markStarted();
        this.progressVal = progress;
        this.streamedItemsDone.set(Math.max(0, progress));
        this.maxVal = max;
        return this;
    }

    /** Advances item count monotonically so streamed per-file counts never step backwards. */
    public ProgressManager setItemsAtLeast(int done, int total) {
        markStarted();
        synchronized (streamedItemsDone) {
            this.maxVal = total;
            int next = Math.max(done, Math.max(progressVal, streamedItemsDone.get()));
            int clamped = total > 0 ? Math.min(next, total) : next;
            this.progressVal = clamped;
            this.streamedItemsDone.set(Math.max(0, clamped));
        }
        return this;
    }

    /** Enables the MT-style dual progress bars (current file + total). */
    public ProgressManager setDualProgress(boolean enabled) {
        this.showDualProgress = enabled;
        return this;
    }

    /** Appends {@code (done/total)} to the dialog title whenever a total item count is known. */
    public ProgressManager setShowItemCounterInTitle(boolean enabled) {
        this.showItemCounterInTitle = enabled;
        return this;
    }

    /** Increments the item counter each time {@link #listener()} receives a new file. */
    public ProgressManager setIncrementItemsOnFile(boolean enabled) {
        this.incrementItemsOnFile = enabled;
        return this;
    }

    /** Shows paths relative to {@code dir} (prefixed with {@code dir.getName()}) in the current-file line. */
    public ProgressManager setDisplayBasePath(File dir) {
        this.displayBasePath = dir == null ? null : dir.getAbsolutePath();
        return this;
    }

    /** Scales {@code done / total} into {@code [startPct..endPct]} out of 100. */
    public ProgressManager setScaledProgress(int done, int total, int startPct, int endPct) {
        int clampedTotal = Math.max(1, total);
        int clampedDone = Math.max(0, Math.min(done, clampedTotal));
        int pct = startPct + (int) (((long) clampedDone * (endPct - startPct)) / clampedTotal);
        return setProgress(pct, 100);
    }

    /** Declares the work size up front so the dialog opens already determinate. */
    public ProgressManager setTotal(int total) {
        return setProgress(progressVal, total);
    }

    /** Item counts without touching the bar; used alongside {@link #setBytes}. */
    public ProgressManager setItems(int done, int total) {
        this.progressVal = done;
        this.streamedItemsDone.set(Math.max(0, done));
        this.maxVal = total;
        return this;
    }

    /**
     * Turns on the "n / total (x%)" line. Kept for source compatibility only:
     * the statistics line is now driven by whatever the caller reports and
     * appears as soon as there is anything to say.
     */
    public ProgressManager showCount(boolean show) {
        return this;
    }

    /**
     * Adapter for the copy/extract helpers so a transfer can report itself
     * without knowing anything about dialogs.
     *
     * <p>The returned listener also carries the pause / cancel token, so every
     * loop that takes a listener inherits real pause and stop behaviour without
     * knowing a dialog exists.
     */
    public FileUtils.TransferListener listener() {
        return new FileUtils.TransferListener() {
            @Override
            public void onFile(File source, File destination) {
                // The item being worked on is the destination when there is one
                // (copy/move/extract write it), otherwise the source (delete,
                // compress reading a file).
                File shown = destination != null ? destination : source;
                if (shown != null) fileName = formatDisplayFile(shown);
                if (source != null) fromPath = source.getAbsolutePath();
                if (destination != null) toPath = destination.getAbsolutePath();
                currentFileBytesDone.set(0L);
                currentFileBytesTotal = -1L;
                if (incrementItemsOnFile && (source == null || destination != null || !source.isDirectory())) {
                    synchronized (streamedItemsDone) {
                        int next = streamedItemsDone.incrementAndGet();
                        int limit = maxVal;
                        progressVal = limit > 0 ? Math.min(next, limit) : next;
                    }
                }
            }

            @Override
            public void onFileSize(long totalBytes) {
                currentFileBytesTotal = totalBytes > 0L ? totalBytes : -1L;
            }

            @Override
            public boolean supportsPinnedProgress() {
                return true;
            }

            @Override
            public void onPinnedFile(File source, File destination, long totalBytes) {
                File shown = destination != null ? destination : source;
                if (shown != null) fileName = formatDisplayFile(shown);
                if (source != null) fromPath = source.getAbsolutePath();
                if (destination != null) toPath = destination.getAbsolutePath();
                currentFileBytesDone.set(0L);
                currentFileBytesTotal = totalBytes > 0L ? totalBytes : -1L;
            }

            @Override
            public void onFileCounted(File source, File destination) {
                if (incrementItemsOnFile && (source == null || destination != null || !source.isDirectory())) {
                    synchronized (streamedItemsDone) {
                        int next = streamedItemsDone.incrementAndGet();
                        int limit = maxVal;
                        progressVal = limit > 0 ? Math.min(next, limit) : next;
                    }
                }
            }

            @Override
            public void onBytes(long count) {
                addBytes(count);
                if (count > 0L) currentFileBytesDone.addAndGet(count);
            }

            @Override
            public void checkpoint() {
                // Parks the worker while paused and unwinds it when cancelled.
                control.checkpoint();
            }

            @Override
            public TransferControl control() {
                return control;
            }
        };
    }

    public void dismiss() {
        if (!dismissRequested.compareAndSet(false, true)) return;
        dismissed = true;
        handler.post(() -> {
            Activity host = activity;
            if (startMs >= 0 && !cancelling && !control.isCancelled()
                    && host != null && !host.isFinishing() && !host.isDestroyed()
                    && host.getWindow() != null) {
                Haptics.perform(host.getWindow().getDecorView(), Haptics.Event.COMPLETION);
            }
            // A dismissed dialog must not leave a worker parked in a
            // checkpoint: release it so the operation can finish and unwind.
            if (control.isPaused()) notificationWorker.execute(control::resume);
            stopTicker();
            if (activated.get() && host != null) {
                try {
                    host.getApplication().unregisterActivityLifecycleCallbacks(destroyWatcher);
                } catch (RuntimeException ignored) {
                }
            }
            activeInstances.remove(this);
            liveInstances.remove(this);
            if (dialog != null && dialog.isShowing()) {
                try {
                    dialog.dismiss();
                } catch (IllegalArgumentException ignored) {
                }
            }
            cancelNotification();
            stopBackgroundServiceIfIdle();
            contentView = null;
            dialogViews = null;
        });
    }

    public APKLogger getLogger() {
        return getLogger(0, 100);
    }

    /** Returns an {@link APKLogger} whose {@code onProgress} scales into {@code [startPct..endPct]} of 100. */
    public APKLogger getLogger(int startPct, int endPct) {
        boolean saveLog = PreferenceManager.getDefaultSharedPreferences(activity).getBoolean("logEnabled", false);
        FileWriter fw = null;
        if (saveLog) try {
            fw = new FileWriter(AppLogs.newLogFile("log"), true);
        } catch (IOException ignored) {}
        FileWriter logFw = fw;
        return new APKLogger() {
            @Override public void logMessage(String s) {
                if (isCancellable()) control.checkpoint();
                setText(s);
                if (logFw != null) try { logFw.write(s + "\n"); } catch (IOException ignored) {}
            }
            @Override public void logError(String s, Throwable t) {
                if (TransferCancelledException.isCancellation(t) || isCancelling()) return;
                try { AppLogs.writeCrash(t, activity); } catch (Exception ignored) {}
                new ErrorUtil(activity).showError(t);
                if (logFw != null) try { logFw.write(s + "\n"); for (StackTraceElement e : t.getStackTrace()) logFw.write(e.toString() + "\n"); } catch (IOException ignored) {}
            }
            @Override public void logVerbose(String s) {
                if (isCancellable()) control.checkpoint();
                setText(s);
                if (logFw != null) try { logFw.write(s + "\n"); } catch (IOException ignored) {}
            }
            @Override public void onProgress(int done, int total) {
                if (isCancellable()) control.checkpoint();
                setScaledProgress(done, total, startPct, endPct);
            }
            @Override public void checkCancelled() {
                if (isCancellable()) control.checkpoint();
            }
            @Override public boolean isCancelled() {
                return isCancellable() && isCancelling();
            }
            @Override public void close() { if (logFw != null) try { logFw.close(); } catch (IOException ignored) {} }
        };
    }

    public void hide() {
        if (dismissed) return;
        activate();
        handler.post(() -> {
            if (dismissed) return;
            if (!nmAvailable()) {
                feedback(R.string.progress_notifications_needed);
                return;
            }
            hidden = true;
            Haptics.perform(contentView, Haptics.Event.ACTION);
            if (dialog != null) dialog.hide();
            if (!activeInstances.contains(this)) activeInstances.add(this);
            try {
                ContextCompat.startForegroundService(activity.getApplicationContext(),
                        new Intent(activity, BackgroundOperationService.class));
            } catch (RuntimeException unavailable) {
                // Keep the UI accessible if the OS refuses background execution.
                hidden = false;
                activeInstances.remove(this);
                if (dialog != null) dialog.show();
                return;
            }
            showNotification();
            startTicker();
        });
    }

    public void restore() {
        handler.post(() -> {
            if (dismissed) return;
            hidden = false;
            cancelNotification();
            stopBackgroundServiceIfIdle();
            if (!activity.isFinishing() && !activity.isDestroyed() && dialog != null) {
                // Dialog.hide() hides its decor but deliberately leaves
                // isShowing() true. Calling show() is required to reveal it.
                dialog.show();
            }
            startTicker();
        });
    }

    // =======================================================================
    // Rate sampling
    // =======================================================================

    private void markStarted() {
        if (startMs < 0) {
            startMs = SystemClock.elapsedRealtime();
            lastSampleMs = startMs;
            lastSampleBytes = bytesDone.get();
            lastSampleItems = progressVal;
        }
    }

    private void startTicker() {
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, TICK_MS);
    }

    private void stopTicker() {
        handler.removeCallbacks(ticker);
    }

    /**
     * Exponential moving average of bytes (and items) per second. Using a window
     * rather than "total / elapsed" means a transfer that stalls visibly drops to
     * 0 B/s instead of freezing at its historical average.
     */
    private void sampleRates() {
        long now = SystemClock.elapsedRealtime();
        long curBytes = bytesDone.get();
        if (lastSampleMs < 0) {
            lastSampleMs = now;
            lastSampleBytes = curBytes;
            lastSampleItems = progressVal;
            return;
        }
        long dt = now - lastSampleMs;
        if (dt < SAMPLE_MIN_MS) return;

        long dBytes = curBytes - lastSampleBytes;
        long dItems = (long) progressVal - lastSampleItems;
        // A negative delta means a new operation reused this instance; resync.
        if (dBytes < 0 || dItems < 0) {
            lastSampleMs = now;
            lastSampleBytes = curBytes;
            lastSampleItems = progressVal;
            lastByteMoveMs = now;
            lastItemMoveMs = now;
            return;
        }

        if (dBytes > 0) lastByteMoveMs = now;
        if (dItems > 0) lastItemMoveMs = now;

        double instantBytes = dBytes * 1000.0d / dt;
        double instantItems = dItems * 1000.0d / dt;
        speedBps = speedBps <= 0d ? instantBytes
                : speedBps * (1d - SPEED_SMOOTHING) + instantBytes * SPEED_SMOOTHING;
        itemRate = itemRate <= 0d ? instantItems
                : itemRate * (1d - SPEED_SMOOTHING) + instantItems * SPEED_SMOOTHING;

        lastSampleMs = now;
        lastSampleBytes = curBytes;
        lastSampleItems = progressVal;
    }

    // =======================================================================
    // Rendering
    // =======================================================================

    private void render() {
        if (Looper.myLooper() != Looper.getMainLooper()) { handler.post(this::render); return; }
        if (dismissed) return;
        if (!hidden && !activityPaused && !activity.isDestroyed()
                && contentView != null && dialog != null && dialog.isShowing()) {
            bind(contentView);
        }
        // Throttle notification updates while letting the in-dialog bar animate smoothly at 10 fps.
        if (hidden) {
            long now = SystemClock.elapsedRealtime();
            if (lastNotificationMs < 0 || now - lastNotificationMs >= NOTIFICATION_MIN_MS) {
                lastNotificationMs = now;
                updateNotification();
            }
        }
    }

    private boolean hasBytes() {
        return bytesTotal > 0;
    }

    private int percent() {
        long total = bytesTotal;
        if (total > 0) {
            long done = Math.min(bytesDone.get(), total);
            return clampPercent((int) ((done * 100.0d) / total));
        }
        if (maxVal > 0) return clampPercent((int) (progressVal * 100L / maxVal));
        return 0;
    }

    private static int clampPercent(int p) {
        return Math.min(100, Math.max(0, p));
    }

    private void bind(View v) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post(() -> bind(v));
            return;
        }
        if (dismissed || hidden || contentView != v || activity.isDestroyed()) return;
        DialogViews views = dialogViews;
        if (views == null || views.root != v) {
            views = new DialogViews(v);
            dialogViews = views;
        }

        if (isBlank(operationLabel)) {
            setVisibilityIfChanged(views.op, View.GONE);
        } else {
            setVisibilityIfChanged(views.op, View.VISIBLE);
            setTextIfChanged(views.op, operationLabel);
        }

        String titleText = isBlank(currentText) ? activity.getString(R.string.progress_working) : currentText;
        if (showItemCounterInTitle && maxVal > 0) {
            int shownDone = Math.min(Math.max(0, progressVal), maxVal);
            titleText = titleText + " (" + shownDone + "/" + maxVal + ")";
        }
        setTextIfChanged(views.title, titleText);

        if (isBlank(fileName)) {
            setVisibilityIfChanged(views.file, View.GONE);
        } else {
            setVisibilityIfChanged(views.file, View.VISIBLE);
            setTextIfChanged(views.file, fileName);
        }

        ProgressBar cfBar = views.currentFileProgressBar;
        if (showDualProgress) {
            boolean showFileBar = !isBlank(fileName);
            setVisibilityIfChanged(cfBar, showFileBar ? View.VISIBLE : View.GONE);
            setVisibilityIfChanged(views.totalProgressLabel, View.VISIBLE);
            if (showFileBar && cfBar != null) {
                long cfTotal = currentFileBytesTotal;
                long cfDone = currentFileBytesDone.get();
                if (cfTotal > 0L) {
                    int cfTarget = (int) ((BYTE_BAR_SCALE * (double) Math.min(cfDone, cfTotal)) / cfTotal);
                    if (cfBar.isIndeterminate()) cfBar.setIndeterminate(false);
                    if (cfBar.getMax() != BYTE_BAR_SCALE) cfBar.setMax(BYTE_BAR_SCALE);
                    if (cfBar.getProgress() != cfTarget) cfBar.setProgress(cfTarget);
                } else if (cfDone > 0L) {
                    if (!cfBar.isIndeterminate()) cfBar.setIndeterminate(true);
                } else {
                    if (cfBar.isIndeterminate()) cfBar.setIndeterminate(false);
                    if (cfBar.getProgress() != 0) cfBar.setProgress(0);
                }
            }
            if (views.progressBar != null && views.progressBar.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams lp) {
                if (savedProgressBarTopMargin < 0) savedProgressBarTopMargin = lp.topMargin;
                int compactTop = Math.round(4f * v.getResources().getDisplayMetrics().density);
                if (lp.topMargin != compactTop) {
                    lp.topMargin = compactTop;
                    views.progressBar.setLayoutParams(lp);
                }
            }
        } else {
            setVisibilityIfChanged(cfBar, View.GONE);
            setVisibilityIfChanged(views.totalProgressLabel, View.GONE);
            if (savedProgressBarTopMargin >= 0 && views.progressBar != null
                    && views.progressBar.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams lp
                    && lp.topMargin != savedProgressBarTopMargin) {
                lp.topMargin = savedProgressBarTopMargin;
                views.progressBar.setLayoutParams(lp);
            }
        }

        boolean hasFrom = !isBlank(fromPath);
        boolean hasTo = !isBlank(toPath);
        if (!hasFrom && !hasTo) {
            setVisibilityIfChanged(views.pathsBox, View.GONE);
        } else {
            setVisibilityIfChanged(views.pathsBox, View.VISIBLE);
            setVisibilityIfChanged(views.fromPath, hasFrom ? View.VISIBLE : View.GONE);
            setVisibilityIfChanged(views.fromRow, hasFrom ? View.VISIBLE : View.GONE);
            if (hasFrom) setTextIfChanged(views.fromPath, fromPath);
            setVisibilityIfChanged(views.toPath, hasTo ? View.VISIBLE : View.GONE);
            setVisibilityIfChanged(views.toRow, hasTo ? View.VISIBLE : View.GONE);
            if (hasTo) setTextIfChanged(views.toPath, toPath);
        }

        ProgressBar pb = views.progressBar;
        long total = bytesTotal;
        if (total > 0) {
            long done = Math.min(bytesDone.get(), total);
            int targetProgress = (int) ((BYTE_BAR_SCALE * (double) done) / total);
            if (pb.isIndeterminate()) pb.setIndeterminate(false);
            if (pb.getMax() != BYTE_BAR_SCALE) pb.setMax(BYTE_BAR_SCALE);
            if (pb.getProgress() != targetProgress) pb.setProgress(targetProgress);
        } else if (maxVal > 0) {
            int targetProgress = Math.min(progressVal, maxVal);
            if (pb.isIndeterminate()) pb.setIndeterminate(false);
            if (pb.getMax() != maxVal) pb.setMax(maxVal);
            if (pb.getProgress() != targetProgress) pb.setProgress(targetProgress);
        } else {
            if (!pb.isIndeterminate()) pb.setIndeterminate(true);
        }

        String stats = buildStatsLine();
        if (isBlank(stats)) {
            setVisibilityIfChanged(views.count, View.GONE);
        } else {
            setVisibilityIfChanged(views.count, View.VISIBLE);
            setTextIfChanged(views.count, stats);
        }

        String rate = buildSpeedLine();
        if (isBlank(rate)) {
            setVisibilityIfChanged(views.speed, View.GONE);
        } else {
            setVisibilityIfChanged(views.speed, View.VISIBLE);
            setTextIfChanged(views.speed, rate);
        }
        bindControlState(views);
    }

    private String formatDisplayFile(File shown) {
        String base = displayBasePath;
        if (!isBlank(base)) {
            String abs = shown.getAbsolutePath().replace('\\', '/');
            String normBase = base.replace('\\', '/');
            if (normBase.endsWith("/") && normBase.length() > 1) {
                normBase = normBase.substring(0, normBase.length() - 1);
            }
            String prefix = normBase + "/";
            if (abs.startsWith(prefix)) {
                String baseName = new File(normBase).getName();
                String rel = abs.substring(prefix.length());
                return baseName.isEmpty() ? rel : baseName + "/" + rel;
            }
        }
        return shown.getName();
    }

    private static void setTextIfChanged(TextView tv, CharSequence text) {
        if (tv == null) return;
        CharSequence safe = text == null ? "" : text;
        if (!TextUtils.equals(tv.getText(), safe)) tv.setText(safe);
    }

    private static void setVisibilityIfChanged(View v, int visibility) {
        if (v != null && v.getVisibility() != visibility) v.setVisibility(visibility);
    }

    /**
     * Renders the pause / cancel row.
     *
     * <p>The badge tells the user the truth about the state: while the operation
     * is paused the worker really is parked, and while it is cancelling the
     * worker is unwinding but may still be finishing the item it was on. The
     * buttons disable themselves so a second tap cannot queue another action.
     */
    private void bindControlState(DialogViews views) {
        View controlRow = views.controlRow;
        if (!isCancellable()) {
            setVisibilityIfChanged(controlRow, View.GONE);
            return;
        }
        setVisibilityIfChanged(controlRow, View.VISIBLE);

        TextView badge = views.pausedBadge;
        View pauseButton = views.pauseButton;
        View cancelButton = views.cancelButton;

        boolean cancelled = control.isCancelled();
        boolean pausing = control.isPaused();

        if (cancelled) {
            setVisibilityIfChanged(badge, View.VISIBLE);
            setTextIfChanged(badge, activity.getString(R.string.progress_cancelling));
        } else if (pausing) {
            setVisibilityIfChanged(badge, View.VISIBLE);
            setTextIfChanged(badge, activity.getString(R.string.progress_paused));
        } else {
            setVisibilityIfChanged(badge, View.GONE);
        }

        float targetAlpha = cancelled ? 0.4f : 1f;
        boolean targetEnabled = !cancelled;
        boolean pausable = isPausable();
        setVisibilityIfChanged(pauseButton, pausable ? View.VISIBLE : View.GONE);
        if (pausable && pauseButton instanceof TextView) {
            TextView p = (TextView) pauseButton;
            setTextIfChanged(p, activity.getString(pausing ? R.string.resume : R.string.progress_pause));
            if (p.isEnabled() != targetEnabled) p.setEnabled(targetEnabled);
            if (p.getAlpha() != targetAlpha) p.setAlpha(targetAlpha);
        }
        if (cancelButton instanceof TextView) {
            TextView c = (TextView) cancelButton;
            if (c.isEnabled() != targetEnabled) c.setEnabled(targetEnabled);
            if (c.getAlpha() != targetAlpha) c.setAlpha(targetAlpha);
        }
    }

    /** "42% • 3.4 MB / 8.1 MB • 4.7 MB left" or "128 / 300 (42%) • 172 left". */
    private String buildStatsLine() {
        StringBuilder sb = new StringBuilder();
        long done = bytesDone.get();
        long total = bytesTotal;
        if (total > 0) {
            sb.append(activity.getString(R.string.progress_stat_bytes,
                    percent(), formatSize(done), formatSize(total)));
            long left = total - done;
            if (left > 0) {
                sb.append(" • ").append(activity.getString(R.string.progress_left_bytes, formatSize(left)));
            }
        } else if (maxVal > 0) {
            sb.append(activity.getString(R.string.progress_stat_items,
                    Math.min(progressVal, maxVal), maxVal, percent()));
            int leftItems = maxVal - Math.min(progressVal, maxVal);
            if (leftItems > 0) {
                sb.append(" • ").append(activity.getString(R.string.progress_left_items, leftItems));
            }
        } else {
            long elapsed = elapsedSeconds();
            if (elapsed <= 0) return "";
            return activity.getString(R.string.progress_stat_elapsed, formatEta(elapsed));
        }
        return sb.toString();
    }

    /** "2.4 MB/s • 12s left", "18/s • 4s left" or just the elapsed time. */
    private String buildSpeedLine() {
        StringBuilder sb = new StringBuilder();
        long eta = -1L;
        long elapsed = elapsedSeconds();
        long now = SystemClock.elapsedRealtime();

        if (hasBytes() && speedBps >= 1d) {
            boolean moving = lastByteMoveMs >= 0
                    && now - lastByteMoveMs <= STALL_LIMIT_MS;
            // A stalled counter (sampling gave up, shell is opaque) means the
            // displayed rate is stale — hide it instead of extrapolating a
            // remaining time from it.
            if (moving) {
                sb.append(activity.getString(R.string.progress_speed_bytes, formatSize((long) speedBps)));
                long left = bytesTotal - bytesDone.get();
                // Only show ETA after a brief settling period (at least 1.5s elapsed and reasonable speed) to avoid wild initial spikes
                if (left > 0 && elapsed >= 1 && speedBps >= 1024d) {
                    eta = (long) (left / speedBps);
                    // Cap unreasonable ETA (over 48 hours)
                    if (eta > 172800L) eta = -1L;
                }
            }
        } else if (!hasBytes() && maxVal > 0 && itemRate >= 0.2d) {
            boolean moving = lastItemMoveMs >= 0
                    && now - lastItemMoveMs <= STALL_LIMIT_MS;
            if (moving) {
                sb.append(activity.getString(R.string.progress_speed_items, Math.round(itemRate)));
                int leftItems = maxVal - Math.min(progressVal, maxVal);
                if (leftItems > 0 && elapsed >= 1) {
                    eta = (long) (leftItems / itemRate);
                    if (eta > 172800L) eta = -1L;
                }
            }
        }

        if (eta > 0) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append(activity.getString(R.string.progress_eta, formatEta(eta)));
        }
        return sb.toString();
    }

    private long elapsedSeconds() {
        if (startMs < 0) return 0L;
        return Math.max(0L, (SystemClock.elapsedRealtime() - startMs) / 1000L);
    }

    private String formatSize(long bytes) {
        if (bytes < 0) bytes = 0;
        return Formatter.formatShortFileSize(activity, bytes);
    }

    private static String formatEta(long seconds) {
        if (seconds < 60) return seconds + "s";
        if (seconds < 3600) {
            long m = seconds / 60;
            long s = seconds % 60;
            return s == 0 ? m + "m" : m + "m " + s + "s";
        }
        long h = seconds / 3600;
        long m = (seconds % 3600) / 60;
        return m == 0 ? h + "h" : h + "h " + m + "m";
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    // =======================================================================
    // Hidden-dialog notification
    // =======================================================================

    private void initChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(CHANNEL_ID,
                    activity.getString(R.string.notif_channel_progress), NotificationManager.IMPORTANCE_LOW);
            NotificationManager m = activity.getSystemService(NotificationManager.class);
            if (m != null) m.createNotificationChannel(c);
        }
    }

    private void showNotification() {
        nm = NotificationManagerCompat.from(activity);
        lastNotificationMs = SystemClock.elapsedRealtime();
        updateNotification();
    }

    private void updateNotification() {
        if (nm == null) return;
        var notification = buildNotif().build();
        if (notificationQueued.compareAndSet(false, true)) notificationWorker.execute(() -> {
            try {
                if (hidden && !dismissed) nm.notify(notificationId, notification);
            } catch (SecurityException ignored) {
            } finally { notificationQueued.set(false); }
        });
    }

    private NotificationCompat.Builder buildNotif() {
        Intent intent = new Intent(activity, activity.getClass());
        intent.setAction("io.github.abdurazaaqmohammed.RESTORE_PROGRESS");
        intent.putExtra("restore_progress", true);
        intent.putExtra("progress_notification_id", notificationId);
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        PendingIntent pi = PendingIntent.getActivity(activity, notificationId, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        String title = isBlank(currentText) ? activity.getString(R.string.progress_working) : currentText;
        StringBuilder body = new StringBuilder();
        if (!isBlank(fileName)) body.append(fileName);
        String stats = buildStatsLine();
        if (!isBlank(stats)) {
            if (body.length() > 0) body.append('\n');
            body.append(stats);
        }
        String rate = buildSpeedLine();
        if (!isBlank(rate)) {
            if (body.length() > 0) body.append(" • ");
            body.append(rate);
        }

        NotificationCompat.Builder b = new NotificationCompat.Builder(activity, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(body.length() == 0 ? activity.getString(R.string.progress_working) : body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body.length() == 0
                        ? activity.getString(R.string.progress_working) : body.toString()))
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(pi);

        long total = bytesTotal;
        if (total > 0) {
            long done = Math.min(bytesDone.get(), total);
            b.setProgress(BYTE_BAR_SCALE,
                    (int) ((BYTE_BAR_SCALE * (double) done) / total), false);
        } else if (maxVal > 0) {
            b.setProgress(maxVal, Math.min(progressVal, maxVal), false);
        } else {
            b.setProgress(0, 0, true);
        }
        addControlActions(b);
        return b;
    }

    /**
     * Adds the pause / cancel buttons to the notification.
     *
     * <p>A hidden dialog is the one case where the user has no other way to
     * stop the work, so the notification carries the same two actions.
     */
    private void addControlActions(NotificationCompat.Builder b) {
        if (!isCancellable() || control.isCancelled()) return;
        if (isPausable()) {
            b.addAction(0,
                    activity.getString(control.isPaused() ? R.string.resume : R.string.progress_pause),
                    actionIntent(ProgressActionReceiver.ACTION_TOGGLE_PAUSE, 1));
        }
        b.addAction(0, activity.getString(R.string.cancel),
                actionIntent(ProgressActionReceiver.ACTION_CANCEL, 2));
    }

    private PendingIntent actionIntent(String action, int requestCode) {
        Intent intent = new Intent(activity, ProgressActionReceiver.class);
        intent.setAction(action);
        intent.putExtra("operation_id", notificationId);
        return PendingIntent.getBroadcast(activity, notificationId * 4 + requestCode, intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private void cancelNotification() {
        if (nm != null) {
            notificationWorker.execute(() -> {
                try { nm.cancel(notificationId); } catch (Exception ignored) {}
            });
        }
    }

    private boolean nmAvailable() {
        return NotificationManagerCompat.from(activity).areNotificationsEnabled();
    }

    private void startBackgroundServiceQuietly() {
        Activity host = activity;
        if (host == null || dismissed) return;
        try {
            ContextCompat.startForegroundService(host.getApplicationContext(),
                    new Intent(host, BackgroundOperationService.class));
        } catch (RuntimeException ignored) {
        }
    }

    private void stopBackgroundServiceIfIdle() {
        Activity host = activity;
        if (host != null && !hasBackgroundWork()) {
            host.getApplicationContext().stopService(new Intent(host, BackgroundOperationService.class));
        }
    }

}
