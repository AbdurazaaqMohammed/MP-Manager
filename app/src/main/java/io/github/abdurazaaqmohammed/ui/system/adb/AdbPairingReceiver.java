package io.github.abdurazaaqmohammed.ui.system.adb;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;

import androidx.annotation.RequiresApi;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.AdbAccess;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Takes the pairing code from a notification reply. The system pairing dialog
 * closes when the user leaves it, so the code cannot be typed in the app.
 */
public final class AdbPairingReceiver extends BroadcastReceiver {

    private static final String CHANNEL = "adb_pairing";
    private static final String KEY_CODE = "code";
    private static final int ID = 7311;

    @RequiresApi(Build.VERSION_CODES.R)
    private static Notification.Builder base(Context context, CharSequence text) {
        context.getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL,
                        context.getString(R.string.adb_notification_channel),
                        NotificationManager.IMPORTANCE_HIGH));
        return new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle(context.getString(R.string.adb_title))
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text));
    }

    static void notifyWaiting(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        // Remote input requires a mutable intent; it stays explicit to this receiver.
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31
                ? PendingIntent.FLAG_MUTABLE : 0);
        PendingIntent reply = PendingIntent.getBroadcast(context, ID,
                new Intent(context, AdbPairingReceiver.class), flags);
        Notification.Action action = new Notification.Action.Builder(null,
                context.getString(R.string.adb_notification_reply), reply)
                .addRemoteInput(new RemoteInput.Builder(KEY_CODE)
                        .setLabel(context.getString(R.string.adb_pair_code)).build())
                .build();
        context.getSystemService(NotificationManager.class).notify(ID,
                base(context, context.getString(R.string.adb_notification_text))
                        .addAction(action).build());
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return;
        Bundle input = RemoteInput.getResultsFromIntent(intent);
        CharSequence code = input == null ? null : input.getCharSequence(KEY_CODE);
        if (code == null) return;
        Context app = context.getApplicationContext();
        NotificationManager manager = app.getSystemService(NotificationManager.class);
        manager.notify(ID, base(app, app.getString(R.string.adb_state_connecting)).build());
        PendingResult pending = goAsync();
        AppExecutors.io().execute(() -> {
            try {
                boolean connected = AdbAccess.pair(0, code.toString().trim());
                if (connected) {
                    manager.notify(ID,
                            base(app, app.getString(R.string.adb_state_connected)).build());
                } else {
                    notifyWaiting(app);
                }
            } finally {
                pending.finish();
            }
        });
    }
}
