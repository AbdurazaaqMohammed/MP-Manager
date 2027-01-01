package io.github.ratul.topactivity.utils;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.Toast;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

public final class ClipboardFeedback {

    private ClipboardFeedback() {}

    public static void copyString(Context context, String str, String msg) {
        // Background clipboard writes are silently dropped on Android 10+
        // unless the app is focused or is the default IME. Callers run from
        // overlays and receivers, so route those through ClipboardActivity,
        // which gains focus and performs the write. Fall back to a direct
        // write if the launch is blocked.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            writeClip(context, str);
        } else {
            try {
                context.startActivity(new Intent(context, io.github.ratul.topactivity.ui.ClipboardActivity.class)
                        .putExtra(Intent.EXTRA_TEXT, str)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) {
                writeClip(context, str);
            }
        }
        showToast(context, msg);
    }

    public static void showToast(Context context, String message) {
        try {
            feedback((Activity) context, message);
        } catch (Exception ignored) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
        }
    }

    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void writeClip(Context context, String str) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            try { cm.setPrimaryClip(android.content.ClipData.newPlainText(context.getString(R.string.app_name), str)); } catch (RuntimeException ignored) {}
        }
    }
}