package io.github.abdurazaaqmohammed.ui.files.network;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.os.Handler;

import androidx.core.app.NotificationCompat;

import java.io.File;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.network.sftp.SftpServerConfig;
import io.github.abdurazaaqmohammed.feature.files.network.SftpServer;
import io.github.abdurazaaqmohammed.ui.network.sftp.SftpServerActivity;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** User-controlled foreground service that keeps the SFTP listener alive while the app is backgrounded. */
public final class SftpServerService extends Service {
    public static final String ACTION_STOP = "io.github.abdurazaaqmohammed.MPManager.SFTP_STOP";

    private static final String CHANNEL_ID = "SftpServerChannel";
    private static final int NOTIFICATION_ID = 38;
    private static final String EXTRA_PORT = "port";
    private static final String EXTRA_USERNAME = "username";
    private static final String EXTRA_PASSWORD = "password";
    private static final String EXTRA_ROOT = "root";
    private static final String PREFS = "sftp_server_settings";
    private static final String PREF_CONFIRMED_SHARED_ROOT = "confirmed_shared_root";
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

    private static volatile SftpServerService owner;
    private SftpServer activeServer; // All server lifecycle work runs on STARTER.
    private static volatile String state = "stopped";
    private static volatile String lastError = "";
    private static volatile String activeUsername = "";
    private static volatile String activeRoot = "";
    private static volatile int activePort = 2222;
    private volatile boolean stopRequested;
    private boolean startRequested;

    public static boolean isActive() {
        return "starting".equals(state) || "running".equals(state) || "stopping".equals(state);
    }

    public static boolean isRunning() { return "running".equals(state); }
    public static boolean isStarting() { return "starting".equals(state); }
    public static String getState() { return state; }
    public static String getLastError() { return lastError; }
    public static String getActiveUsername() { return activeUsername; }
    public static String getActiveRoot() { return activeRoot; }
    public static int getActivePort() { return activePort; }

    public static Intent startIntent(Context context, SftpServerConfig config) {
        return new Intent(context, SftpServerService.class)
                .putExtra(EXTRA_PORT, config.port)
                .putExtra(EXTRA_USERNAME, config.username)
                .putExtra(EXTRA_PASSWORD, config.password)
                .putExtra(EXTRA_ROOT, config.root.getAbsolutePath());
    }

    /** True when the folder exposes device-shared storage outside app-private directories. */
    public static boolean isSharedStorageRoot(Context context, File root) {
        try {
            File canonical = root.getCanonicalFile();
            File shared = Environment.getExternalStorageDirectory().getCanonicalFile();
            File appExternal = context.getExternalFilesDir(null);
            File appSpecific = appExternal == null ? null : appExternal.getCanonicalFile();
            return canonical.equals(shared) || (canonical.toPath().startsWith(shared.toPath())
                    && (appSpecific == null || !canonical.toPath().startsWith(appSpecific.toPath())));
        } catch (Exception ignored) {
            return false;
        }
    }

    /** The shared-storage warning is shown once per root until the user confirms it. */
    public static boolean needsSharedRootConfirmation(Context context, File root) {
        if (!isSharedStorageRoot(context, root)) return false;
        try {
            return !root.getCanonicalFile().getAbsolutePath().equals(ServiceLocator.get().uiStore()
                    .open(PREFS).getString(PREF_CONFIRMED_SHARED_ROOT, ""));
        } catch (Exception ignored) {
            return true;
        }
    }

    public static void markSharedRootConfirmed(Context context, File root) {
        try {
            ServiceLocator.get().uiStore().open(PREFS).edit()
                    .putString(PREF_CONFIRMED_SHARED_ROOT, root.getCanonicalFile().getAbsolutePath())
                    .apply();
        } catch (Exception ignored) {
        }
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
            if (intent != null) intent.removeExtra(EXTRA_PASSWORD);
            return START_NOT_STICKY;
        }
        startRequested = true;
        owner = this;
        activePort = intent == null ? 2222 : intent.getIntExtra(EXTRA_PORT, 2222);
        state = "starting";
        try {
            startAsForeground(buildNotification());
        } catch (Exception e) {
            if (intent != null) intent.removeExtra(EXTRA_PASSWORD);
            failStart(e);
            return START_NOT_STICKY;
        }
        if (intent == null || !intent.hasExtra(EXTRA_PORT)) {
            failStart(new IllegalArgumentException("Missing server settings"));
            return START_NOT_STICKY;
        }

        activeUsername = intent.getStringExtra(EXTRA_USERNAME);
        String password = intent.getStringExtra(EXTRA_PASSWORD);
        intent.removeExtra(EXTRA_PASSWORD);
        activeRoot = intent.getStringExtra(EXTRA_ROOT);
        lastError = "";
        stopRequested = false;

        final SftpServerConfig config;
        try {
            config = new SftpServerConfig(activePort, activeUsername, password,
                    activeRoot == null ? null : new File(activeRoot));
        } catch (Exception e) {
            failStart(e);
            return START_NOT_STICKY;
        }

        executeSerial(() -> startServer(config));
        return START_NOT_STICKY;
    }

    private void startServer(SftpServerConfig config) {
        if (stopRequested || owner != this) return;
            SftpServer candidate = null;
            try {
                candidate = new SftpServer(config, new File(getFilesDir(), "sftp-host-key"));
                candidate.start();
                synchronized (SERVER_LOCK) {
                    if (stopRequested || owner != this) {
                        candidate.close();
                        return;
                    }
                    activeServer = candidate;
                    state = "running";
                }
                updateNotification(buildNotification());
            } catch (Exception | LinkageError e) {
                // Initializer/library failures (e.g. ExceptionInInitializerError,
                // NoClassDefFoundError) are LinkageErrors, not Exceptions. Catch them so a
                // failed async start surfaces through the error state instead of taking
                // down the process. Other fatal VM errors remain unhandled.
                if (candidate != null) {
                    try { candidate.close(); } catch (Exception ignored) {}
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
        }
        executeSerial(() -> {
            SftpServer server = activeServer;
            activeServer = null;
            if (server != null) {
                try { server.close(); }
                catch (Exception e) {
                    if (owner == this)
                        lastError = Exceptions.briefMessage(e);
                }
            }
            synchronized (SERVER_LOCK) {
                if (owner == this && !"error".equals(state)) state = "stopped";
            }
        });
    }

    private void startAsForeground(Notification notification) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private Notification buildNotification() {
        Intent stop = new Intent(this, SftpServerService.class).setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(this, 38, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent open = PendingIntent.getActivity(this, 38,
                new Intent(this, SftpServerActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.sftp_server))
                .setContentText(isStarting() ? getString(R.string.sftp_server_status_starting)
                        : getString(R.string.sftp_server_notification_text, activePort))
                .setContentIntent(open)
                .setSmallIcon(R.drawable.cloud_upload_24px)
                .setOngoing(true)
                .addAction(R.drawable.stop_circle_24px,
                        getString(R.string.sftp_server_notification_stop), stopPending)
                .build();
    }

    private void updateNotification(Notification notification) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(NOTIFICATION_ID, notification);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                    getString(R.string.sftp_server_notification_channel), NotificationManager.IMPORTANCE_LOW);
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
