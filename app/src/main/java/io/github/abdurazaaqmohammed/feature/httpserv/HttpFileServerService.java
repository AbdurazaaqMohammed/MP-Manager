package io.github.abdurazaaqmohammed.feature.httpserv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.network.http.HttpServerConfig;
import io.github.abdurazaaqmohammed.ui.network.http.HttpFileServerActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** User-started foreground service that keeps the HTTP file server alive. */
public final class HttpFileServerService extends Service {
    public static final String ACTION_STOP = "io.github.abdurazaaqmohammed.MPManager.HTTP_FILE_SERVER_STOP";

    private static final String CHANNEL_ID = "HttpFileServerChannel";
    private static final int NOTIFICATION_ID = 39;
    private static final String EXTRA_PORT = "port";
    private static final String EXTRA_PIN = "pin";
    private static final String EXTRA_ROOT = "root";
    private static final String EXTRA_WRITABLE = "writable";
    private static final Object SERVER_LOCK = new Object();
    private static final Handler MAIN = AppExecutors.mainHandler();
    // Serializes server lifecycle: the single-thread executor this replaced
    // guaranteed start/stop operations never overlapped.
    private static final Object SERIAL_LOCK = new Object();

    private static void executeSerial(Runnable task) {
        AppExecutors.io().execute(() -> {
            synchronized (SERIAL_LOCK) {
                task.run();
            }
        });
    }

    private static volatile HttpFileServerService owner;
    private FileHttpServer activeServer; // Guarded by SERVER_LOCK.
    private static volatile String state = "stopped";
    private static volatile String lastError = "";
    private static volatile String activeRoot = "";
    private static volatile int activePort = HttpServerConfig.DEFAULT_PORT;
    private static volatile boolean activeWritable;
    private volatile boolean stopRequested;
    private boolean startRequested;

    public static boolean isActive() {
        return "starting".equals(state) || "running".equals(state) || "stopping".equals(state);
    }

    public static String getState() { return state; }
    public static String getLastError() { return lastError; }
    public static String getActiveRoot() { return activeRoot; }
    public static int getActivePort() { return activePort; }
    public static boolean isWritable() { return activeWritable; }

    public static Intent startIntent(Context context, HttpServerConfig config) {
        return new Intent(context, HttpFileServerService.class)
                .putExtra(EXTRA_PORT, config.port)
                .putExtra(EXTRA_PIN, config.pin)
                .putExtra(EXTRA_ROOT, config.root.getAbsolutePath())
                .putExtra(EXTRA_WRITABLE, config.writable);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        createNotificationChannel();
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopServer();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (startRequested) {
            if (intent != null) intent.removeExtra(EXTRA_PIN);
            return START_NOT_STICKY;
        }
        startRequested = true;
        owner = this;
        activePort = intent == null ? HttpServerConfig.DEFAULT_PORT
                : intent.getIntExtra(EXTRA_PORT, HttpServerConfig.DEFAULT_PORT);
        activeWritable = intent != null && intent.getBooleanExtra(EXTRA_WRITABLE, false);
        state = "starting";
        try {
            startAsForeground(buildNotification());
        } catch (Exception e) {
            if (intent != null) intent.removeExtra(EXTRA_PIN);
            failStart(e);
            return START_NOT_STICKY;
        }
        if (intent == null || !intent.hasExtra(EXTRA_PORT)) {
            failStart(new IllegalArgumentException("Missing server settings"));
            return START_NOT_STICKY;
        }

        String pin = intent.getStringExtra(EXTRA_PIN);
        intent.removeExtra(EXTRA_PIN);
        activeRoot = intent.getStringExtra(EXTRA_ROOT);
        lastError = "";
        stopRequested = false;

        final HttpServerConfig config;
        try {
            config = new HttpServerConfig(activePort, pin,
                    activeRoot == null ? null : new File(activeRoot), activeWritable);
        } catch (Exception e) {
            failStart(e);
            return START_NOT_STICKY;
        }
        executeSerial(() -> startServer(config));
        return START_NOT_STICKY;
    }

    private void startServer(HttpServerConfig config) {
        if (stopRequested || owner != this) return;
        FileHttpServer candidate = null;
        try {
            candidate = new FileHttpServer(config.port, config.pin, config.root, config.writable);
            synchronized (SERVER_LOCK) {
                if (stopRequested || owner != this) {
                    candidate.close();
                    return;
                }
                candidate.start();
                activeServer = candidate;
                state = "running";
                updateNotification(buildNotification());
            }
        } catch (Exception | LinkageError e) {
            if (candidate != null) {
                try {
                    candidate.close();
                } catch (Exception ignored) {
                }
            }
            if (!stopRequested && owner == this) failStart(e);
        }
    }

    private void failStart(Throwable error) {
        if (owner != this) return;
        lastError = Exceptions.briefMessage(error);
        state = "error";
        MAIN.post(() -> {
            if (owner != this) return;
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        });
    }

    private void stopServer() {
        synchronized (SERVER_LOCK) {
            stopRequested = true;
            if (owner == this && !"error".equals(state)) state = "stopping";
            FileHttpServer server = activeServer;
            activeServer = null;
            if (server != null) {
                try {
                    server.close();
                } catch (Exception e) {
                    if (owner == this) {
                        lastError = Exceptions.briefMessage(e);
                    }
                }
            }
            if (owner == this && !"error".equals(state)) state = "stopped";
        }
    }

    private void startAsForeground(Notification notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildNotification() {
        Intent stop = new Intent(this, HttpFileServerService.class).setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(this, 39, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent open = PendingIntent.getActivity(this, 39,
                new Intent(this, HttpFileServerActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.http_file_server))
                .setContentText(getString(activeWritable
                        ? R.string.http_server_notification_writable
                        : R.string.http_server_notification_text, activePort))
                .setContentIntent(open)
                .setSmallIcon(R.drawable.cloud_upload_24px)
                .setOngoing(true)
                .addAction(R.drawable.stop_circle_24px,
                        getString(R.string.http_server_notification_stop), stopPending)
                .build();
    }

    private void updateNotification(Notification notification) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(NOTIFICATION_ID, notification);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    getString(R.string.http_file_server),
                    NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override
    public void onDestroy() {
        stopServer();
        synchronized (SERVER_LOCK) {
            if (owner == this) {
                owner = null;
                if (!"error".equals(state)) state = "stopped";
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
