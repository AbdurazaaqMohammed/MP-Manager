package io.github.abdurazaaqmohammed.feature.ftp;

import io.github.abdurazaaqmohammed.ui.main.StopReceiver;
import io.github.abdurazaaqmohammed.ui.main.CopyReceiver;
import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import androidx.core.app.NotificationCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.util.misc.ForegroundServices;

public class FtpForegroundService extends Service {
    private static final String CHANNEL_ID = "TaskChannel";
    private static final int NOTIFICATION_ID = 1;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        createNotificationChannel();

        Intent stopIntent = new Intent(this, StopReceiver.class);
        PendingIntent stopPendingIntent = PendingIntent.getBroadcast(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE);

        String ip = intent.getStringExtra("io.github.abdurazaaqmohammed.MPManager.ip");
        if (ip == null) ip = "";

        Intent copyIntent = new Intent(this, CopyReceiver.class);
        copyIntent.putExtra("io.github.abdurazaaqmohammed.MPManager.ip", ip);
        PendingIntent copyPendingIntent = PendingIntent.getBroadcast(this, 1, copyIntent, PendingIntent.FLAG_IMMUTABLE);


        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.ftp_server))
                .setContentText(getString(R.string.ftp_running_at, ip))
                .setSmallIcon(R.drawable.cloud_upload_24px)
                .setOngoing(true)
                .addAction(R.drawable.stop_circle_24px, getString(R.string.ftp_stop), stopPendingIntent)
                .addAction(R.drawable.baseline_content_copy_24, getString(R.string.ftp_copy_ip), copyPendingIntent)
                .build();

        ForegroundServices.start(this, NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);

        return START_NOT_STICKY;
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, getString(R.string.notif_channel_background), NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
