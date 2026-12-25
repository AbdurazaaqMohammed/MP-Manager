/*
 * Copyright (c) 2026 Ratul Hasan
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 */
package io.github.codehasan.colorpicker.extensions;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.CountDownTimer;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

import com.google.android.material.snackbar.Snackbar;

import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

public final class Extensions {

    public static boolean canShowNotification(Activity activity) {
        return ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public static void showMessage(Activity activity, @StringRes int message) {
        showMessage(activity, activity instanceof MainActivity m ? m.rss.getString(message) : activity.getString(message));
    }

    public static void showMessage(Activity activity, CharSequence message) {
        showMessageWithAction(activity, message, 0, null);
    }

    public static void showMessageWithAction(Activity activity, @StringRes int message, @StringRes int actionLabel, Runnable action) {
        String msg = activity instanceof MainActivity m ? m.rss.getString(message) : activity.getString(message);
        showMessageWithAction(activity, msg, actionLabel, action);
    }

    public static void showMessageWithAction(Activity activity, CharSequence message, @StringRes int actionLabel, Runnable action) {
        if (activity == null) return;
        Snackbar snackbar;
        View bottomBar = activity.findViewById(R.id.bottomBar);
        int duration = action != null ? Snackbar.LENGTH_LONG : Snackbar.LENGTH_SHORT;
        if (bottomBar != null && bottomBar.getVisibility() == View.VISIBLE) {
            snackbar = Snackbar.make(bottomBar, message, duration).setAnchorView(bottomBar);
            applyBottomMargin(snackbar, dp2px(activity, 16));
        } else {
            View root = activity.findViewById(android.R.id.content);
            if (root == null) return;
            snackbar = Snackbar.make(root, message, duration);
            applyBottomMargin(snackbar, dp2px(activity, 64));
        }
        if (action != null && actionLabel != 0) {
            snackbar.setAction(actionLabel, v -> action.run());
        } else {
            snackbar.getView().setOnTouchListener((v, event) -> {
                snackbar.dismiss();
                return false;
            });
        }
        snackbar.show();
    }

    /**
     * Shows an indefinitely-lived Snackbar whose message counts down from
     * {@code seconds} and offers an undo action. Reaching zero dismisses the
     * bar and runs {@code onExpire}; tapping the action cancels the timer and
     * runs {@code onUndo}. A swipe/manual dismiss is treated as expiry so a
     * pending deletion is never left hidden without a decision, except when
     * the host activity is tearing down: the hidden paths are in-memory only
     * and vanish with it, so no files are deleted without a chance to undo.
     */
    public static void showUndoCountdown(@NonNull Activity activity,
                                         @NonNull CharSequence message,
                                         @StringRes int actionLabel,
                                         int seconds,
                                         @NonNull Runnable onUndo,
                                         @NonNull Runnable onExpire) {
        View bottomBar = activity.findViewById(R.id.bottomBar);
        boolean anchored = bottomBar != null && bottomBar.getVisibility() == View.VISIBLE;
        View anchor = anchored ? bottomBar : activity.findViewById(android.R.id.content);
        // The caller already hid these paths from listings. If no anchor exists,
        // run expiry now so files never stay hidden without a decision.
        if (anchor == null) {
            onExpire.run();
            return;
        }

        final boolean[] settled = {false};
        final CountDownTimer[] timer = new CountDownTimer[1];
        final String prefix = message.toString();

        Snackbar snackbar = Snackbar.make(anchor, countdownText(prefix, seconds),
                Snackbar.LENGTH_INDEFINITE);
        if (anchored) {
            snackbar.setAnchorView(bottomBar);
            applyBottomMargin(snackbar, dp2px(activity, 16));
        } else {
            applyBottomMargin(snackbar, dp2px(activity, 64));
        }
        snackbar.setAction(actionLabel, v -> {
            if (settled[0]) return;
            settled[0] = true;
            if (timer[0] != null) timer[0].cancel();
            snackbar.dismiss();
            onUndo.run();
        });
        snackbar.addCallback(new Snackbar.Callback() {
            @Override
            public void onDismissed(Snackbar transientBottomBar, int event) {
                if (settled[0]) return;
                settled[0] = true;
                if (timer[0] != null) timer[0].cancel();
                // Activity teardown or configuration change clears the in-memory
                // hidden paths. Do not delete files the user had no chance to undo.
                if (activity.isFinishing() || activity.isDestroyed()) return;
                onExpire.run();
            }
        });

        timer[0] = new CountDownTimer(seconds * 1000L, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (settled[0]) return;
                int left = (int) Math.ceil(millisUntilFinished / 1000.0);
                snackbar.setText(countdownText(prefix, Math.max(0, left)));
            }

            @Override
            public void onFinish() {
                if (settled[0]) return;
                settled[0] = true;
                snackbar.dismiss();
                // Activity teardown or configuration change clears the in-memory
                // hidden paths. Do not delete files the user had no chance to undo.
                if (activity.isFinishing() || activity.isDestroyed()) return;
                onExpire.run();
            }
        };
        snackbar.show();
        timer[0].start();
    }

    private static CharSequence countdownText(String prefix, int seconds) {
        return prefix + " (" + seconds + "s)";
    }

    private static void applyBottomMargin(Snackbar snackbar, int extraPx) {
        try {
            View snackView = snackbar.getView();
            if (snackView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams mlp) {
                mlp.bottomMargin += extraPx;
                snackView.setLayoutParams(mlp);
            }
        } catch (Exception ignored) {}
    }

    /**
     * Message with a "Details" action that opens a dialog with the full
     * diagnostics/stack trace, for failures whose one-line text ("Failed to
     * create folder X") hides the actual cause.
     */
    public static void showMessage(Activity activity, CharSequence message, CharSequence details) {
        if (activity == null) return;
        if (details == null || details.length() == 0) {
            showMessage(activity, message);
            return;
        }
        View bottomBar = activity.findViewById(R.id.bottomBar);
        View anchor = (bottomBar != null && bottomBar.getVisibility() == View.VISIBLE) ? bottomBar : activity.findViewById(android.R.id.content);
        if (anchor == null) return;
        Snackbar snackbar = Snackbar.make(anchor, message, Snackbar.LENGTH_LONG);
        if (bottomBar != null && bottomBar.getVisibility() == View.VISIBLE) {
            snackbar.setAnchorView(bottomBar);
            try {
                View snackView = snackbar.getView();
                if (snackView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams mlp) {
                    mlp.bottomMargin += dp2px(activity, 16);
                    snackView.setLayoutParams(mlp);
                }
            } catch (Exception ignored) {}
        } else {
            try {
                View snackView = snackbar.getView();
                if (snackView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams mlp) {
                    mlp.bottomMargin += dp2px(activity, 64);
                    snackView.setLayoutParams(mlp);
                }
            } catch (Exception ignored) {}
        }
        snackbar.setAction(R.string.details, v ->
                new ErrorUtil(activity)
                        .showError(String.valueOf(details)))
                .show();
    }

    public static void showMessage(Dialog d, @StringRes int message) {
        if (d == null) return;
        showMessage(d, d.getContext().getString(message));
    }

    public static void showMessage(Dialog d, CharSequence message) {
        if (d == null) return;
        View root = d.findViewById(android.R.id.content);
        if (root == null) return;
        Snackbar snackbar = Snackbar.make(root, message, Snackbar.LENGTH_SHORT);
        try {
            View snackView = snackbar.getView();
            if (snackView.getLayoutParams() instanceof ViewGroup.MarginLayoutParams mlp) {
                mlp.bottomMargin += dp2px(root.getContext(), 24);
                snackView.setLayoutParams(mlp);
            }
        } catch (Exception ignored) {}
        snackbar.show();
    }

    public static int dp2px(Context context, float dp) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, context.getResources().getDisplayMetrics());
    }
}
