package io.github.abdurazaaqmohammed.ui.system;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.crash.AppCrash;

/** Notification assembly for the logcat service, moved verbatim from LogcatService. */
final class LogcatServiceHelper {

    private static final int REQUEST_OPEN_LOGS = 0;
    private static final int REQUEST_STOP = 1;
    private static final int REQUEST_OPEN_CRASH = 2;

    static final String CHANNEL_ID = "LogcatChannel";
    private static final String CRASH_CHANNEL_ID = "LogcatCrashChannel";
    private static final int CRASH_NOTIFICATION_ID = 1002;

    private LogcatServiceHelper() {
    }

    /** Posts a LogFox-style crash notification the user can tap to open the crashes tab. */
    static void postCrashNotification(Context context, AppCrash crash) {
        createCrashNotificationChannel(context);
        Intent open = new Intent(context, LogcatActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra(LogcatService.EXTRA_TAB, 1); // crashes tab
        open.putExtra(LogcatService.EXTRA_CRASH_ID, crash.id);
        PendingIntent openPi = PendingIntent.getActivity(context, REQUEST_OPEN_CRASH, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new NotificationCompat.Builder(context, CRASH_CHANNEL_ID)
                .setContentTitle(context.getString(R.string.logcat_crash_detected, crash.packageName))
                .setContentText(crash.crashType.readableName)
                .setSmallIcon(R.drawable.terminal_24px)
                .setContentIntent(openPi)
                .setAutoCancel(true)
                .build();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(CRASH_NOTIFICATION_ID, notification);
    }

    static Notification buildNotification(Context context, boolean recording) {
        createNotificationChannel(context);
        Intent open = new Intent(context, LogcatActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openPi = PendingIntent.getActivity(context, REQUEST_OPEN_LOGS, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent stop = new Intent(context, LogcatService.class).setAction(LogcatService.ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(context, REQUEST_STOP, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(context.getString(R.string.sidebar_logcat))
                .setContentText(recording ? context.getString(R.string.logcat_recording)
                        : context.getString(R.string.logcat_service_running))
                .setSmallIcon(R.drawable.terminal_24px)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentIntent(openPi)
                .addAction(R.drawable.stop_circle_24px, context.getString(R.string.logcat_stop), stopPi)
                .build();
    }

    private static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, context.getString(R.string.notif_channel_background), NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private static void createCrashNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CRASH_CHANNEL_ID, context.getString(R.string.logcat_crash_channel), NotificationManager.IMPORTANCE_HIGH);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }
}
