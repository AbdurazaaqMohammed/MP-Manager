package io.github.abdurazaaqmohammed.ui.main;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.text.ClipboardManager;

import androidx.appcompat.app.AppCompatActivity;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

public class CopyReceiver extends BroadcastReceiver {

    private static void feedback(android.app.Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private static void feedback(android.app.Activity activity,
                                 @androidx.annotation.StringRes int resId) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity, activity.getString(resId));
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String ip = intent.getStringExtra("io.github.abdurazaaqmohammed.MPManager.ip");
        ((ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE)).setText(ip);
        feedback((AppCompatActivity) context, R.string.copied);
    }
}
