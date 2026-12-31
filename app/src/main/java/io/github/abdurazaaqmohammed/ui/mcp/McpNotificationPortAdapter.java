package io.github.abdurazaaqmohammed.ui.mcp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.mcp.McpServerService;
import io.github.abdurazaaqmohammed.mcp.McpStopReceiver;
import io.github.abdurazaaqmohammed.mcp.api.McpNotificationPort;

/**
 * UI adapter that owns the MCP foreground notification: the channel, the
 * notification builder, and the PendingIntents. Bodies moved verbatim from
 * McpServerService; the service keeps only the channel-id and timing contract.
 */
public class McpNotificationPortAdapter implements McpNotificationPort<Service> {

    private static final String CHANNEL_ID = "McpChannel";

    private final Context context;

    public McpNotificationPortAdapter(Context context) {
        this.context = context;
    }

    @Override
    public void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, context.getString(R.string.mcp_channel_name), NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public void startForeground(Service service, int notificationId) {
        service.startForeground(notificationId, build());
    }

    @Override
    public void startForeground(Service service, int notificationId, int foregroundServiceType) {
        service.startForeground(notificationId, build(), foregroundServiceType);
    }

    @Override
    public void update(Service service, int notificationId) {
        Notification notification = build();
        NotificationManager nm = service.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.notify(notificationId, notification);
        }
    }

    private Notification build() {
        String url = "http://" + McpServerService.currentUrl(context);
        Intent stopIntent = new Intent(context, McpStopReceiver.class);
        PendingIntent stopPendingIntent = PendingIntent.getBroadcast(context, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE);
        Intent openIntent = new Intent(context, McpServerActivity.class);
        PendingIntent openPendingIntent = PendingIntent.getActivity(context, 0, openIntent,
                PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(context.getString(R.string.mcp_notification_title))
                .setContentText(context.getString(R.string.mcp_notification_text, url))
                .setStyle(new NotificationCompat.BigTextStyle()
                        .bigText(context.getString(R.string.mcp_notification_text, url)))
                .setSmallIcon(R.drawable.cloud_upload_24px)
                .setOngoing(true)
                .setContentIntent(openPendingIntent)
                .addAction(R.drawable.stop_circle_24px, context.getString(R.string.mcp_stop), stopPendingIntent)
                .build();
    }
}