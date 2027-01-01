package io.github.abdurazaaqmohammed.util.misc;

import android.app.Notification;
import android.app.Service;
import android.os.Build;

/**
 * Compatibility helper for starting foreground services with explicit service types
 * on Android 14+ (API 34+) and safe fallback on older builds.
 */
public final class ForegroundServices {

    private ForegroundServices() {
    }

    public static void start(Service service, int notificationId, Notification notification, int foregroundServiceType) {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                service.startForeground(notificationId, notification, foregroundServiceType);
                return;
            } catch (Exception ignored) {
            }
        }
        service.startForeground(notificationId, notification);
    }
}
