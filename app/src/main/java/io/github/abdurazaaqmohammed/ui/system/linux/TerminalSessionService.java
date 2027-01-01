package io.github.abdurazaaqmohammed.ui.system.linux;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.misc.ForegroundServices;

/** Keeps the terminal process active while a shell remains open. */
public final class TerminalSessionService extends Service {
    private static final int ID = 991;
    private static final String CHANNEL = "terminal_sessions";
    private static boolean requested;
    private static TerminalSessionService active;

    static void acquire(Context context) {
        if (context == null) return;
        requested = true;
        try {
            ContextCompat.startForegroundService(context, new Intent(context, TerminalSessionService.class));
        } catch (RuntimeException ignored) {
            requested = false;
        }
    }

    static void release(Context context) {
        if (context == null) return;
        requested = false;
        if (active != null) active.stopSelf();
    }

    @Override public void onCreate() {
        super.onCreate();
        active = this;
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && manager != null)
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                    getString(R.string.notif_channel_background), NotificationManager.IMPORTANCE_LOW));
        Intent restore = new Intent(this, CortexShellActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        PendingIntent pending = PendingIntent.getActivity(this, ID, restore,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(getString(R.string.cortex_shell_title))
                .setContentText(getString(R.string.progress_working))
                .setContentIntent(pending).setOnlyAlertOnce(true).setOngoing(true).build();
        ForegroundServices.start(this, ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (!requested) stopSelf(startId);
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        if (active == this) {
            active = null;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
