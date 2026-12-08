package io.github.abdurazaaqmohammed.ui.common.util;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Owns a pending safety decision, including cancellation before a dialog can be shown. */
public final class SafetyConfirmation implements Application.ActivityLifecycleCallbacks {
    private final Activity activity;
    private final Decision decision;
    private boolean registered;
    private AlertDialog dialog;

    private SafetyConfirmation(Activity activity, Runnable onProceed, @Nullable Runnable onCancelled) {
        this.activity = activity;
        decision = new Decision(onProceed, onCancelled);
    }

    public static void start(Activity activity, Runnable onProceed, @Nullable Runnable onCancelled,
                             Consumer<SafetyConfirmation> action) {
        SafetyConfirmation confirmation = new SafetyConfirmation(activity, onProceed, onCancelled);
        confirmation.runOnUi(() -> {
            activity.getApplication().registerActivityLifecycleCallbacks(confirmation);
            confirmation.registered = true;
            action.accept(confirmation);
        });
    }

    public void runOnUi(Runnable action) {
        Runnable guarded = () -> {
            if (decision.isDecided()) return;
            if (!AppExecutors.isActivityAlive(activity)) {
                cancel();
                return;
            }
            try {
                action.run();
            } catch (RuntimeException failure) {
                Log.w("SafetyConfirmation", "Safety confirmation failed; operation cancelled", failure);
                cancel();
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) guarded.run();
        else if (!new Handler(Looper.getMainLooper()).post(guarded)) cancel();
    }

    public void bindDialog(AlertDialog dialog, Runnable onDismiss) {
        this.dialog = dialog;
        dialog.setOnDismissListener(d -> {
            onDismiss.run();
            cancel();
        });
    }

    public void proceed() {
        finish(AppExecutors.isActivityAlive(activity));
    }

    public void cancel() {
        finish(false);
    }

    private void finish(boolean proceed) {
        if (decision.isDecided()) return;
        if (registered) {
            activity.getApplication().unregisterActivityLifecycleCallbacks(this);
            registered = false;
        }
        try {
            decision.finish(proceed);
        } finally {
            if (!proceed && dialog != null) dialog.dismiss();
        }
    }

    @Override public void onActivityDestroyed(Activity destroyed) {
        if (destroyed != activity) return;
        cancel();
    }

    @Override public void onActivityCreated(Activity activity, Bundle state) { }
    @Override public void onActivityStarted(Activity activity) { }
    @Override public void onActivityResumed(Activity activity) { }
    @Override public void onActivityPaused(Activity activity) { }
    @Override public void onActivityStopped(Activity activity) { }
    @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) { }

    static final class Decision {
        private final AtomicBoolean decided = new AtomicBoolean();
        private final Runnable onProceed;
        private final Runnable onCancelled;

        Decision(Runnable onProceed, @Nullable Runnable onCancelled) {
            this.onProceed = onProceed;
            this.onCancelled = onCancelled;
        }

        boolean isDecided() { return decided.get(); }

        void finish(boolean proceed) {
            if (!decided.compareAndSet(false, true)) return;
            if (proceed) onProceed.run();
            else if (onCancelled != null) onCancelled.run();
        }
    }
}
