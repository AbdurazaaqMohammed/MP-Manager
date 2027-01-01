package io.github.abdurazaaqmohammed.ui.network;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.pm.ServiceInfo;
import android.os.Build;

import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Shared foreground-service plumbing for the network server services. Callers keep
 * their own serial lock so each server lifecycle stays serialized independently.
 */
public final class NetServiceOps {

    private NetServiceOps() {}

    /** Runs the task on the IO executor while holding the caller's own serial lock. */
    public static void executeSerial(Object lock, Runnable task) {
        AppExecutors.io().execute(() -> {
            synchronized (lock) {
                task.run();
            }
        });
    }

    public static void startAsForeground(Service service, int notificationId, Notification notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            service.startForeground(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            service.startForeground(notificationId, notification);
        }
    }

    public static void updateNotification(Context context, int notificationId, Notification notification) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(notificationId, notification);
    }

    public static void createNotificationChannel(Context context, String channelId, int nameRes) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(channelId,
                    context.getString(nameRes), NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }
}
