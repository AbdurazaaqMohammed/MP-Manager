package io.github.abdurazaaqmohammed.feature.system;

import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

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
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefs;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.AppLogs;
import io.github.abdurazaaqmohammed.util.misc.ForegroundServices;
import io.github.abdurazaaqmohammed.feature.system.crash.AppCrash;
import io.github.abdurazaaqmohammed.feature.system.crash.CrashDetector;

/**
 * Owns the logcat capture so it can outlive {@link LogcatActivity}: while
 * this foreground service runs, MP Manager's own log lines keep being
 * captured even when no activity is on screen (its own uid only, unless
 * Root/Shizuku is active). The activity is just a view over
 * {@link #BUFFER}; the buffer and the reader are confined to the main
 * thread (the reader reports on the main looper).
 *
 * <p>The service also runs a lite LogFox-style crash detector over the
 * captured lines (Java, JNI and ANR crashes) and can record the live stream
 * to disk while capture runs.
 */
public class LogcatService extends Service implements LogcatReader.Listener, CrashDetector.Listener {

    public static final String PREF_KEEP_RUNNING = "logcat_keep_running";
    public static final String PREF_AUTO_START = "logcat_auto_start";
    public static final String ACTION_STOP = "io.github.abdurazaaqmohammed.MPManager.LOGCAT_STOP";

    /** Same default display limit as LogFox's logs buffer. */
    public static final int MAX_LINES = 10_000;

    /** Bounded crash history, same spirit as LogFox's crashes section. */
    public static final int MAX_CRASHES = 500;

    private static final String CHANNEL_ID = "LogcatChannel";
    private static final String CRASH_CHANNEL_ID = "LogcatCrashChannel";
    private static final int NOTIFICATION_ID = 1001;
    private static final int CRASH_NOTIFICATION_ID = 1002;

    /** Lines captured so far (bounded). Main-thread confined. */
    private static final ArrayDeque<LogcatReader.LogLine> BUFFER = new ArrayDeque<>();
    private static final List<LogcatReader.Listener> listeners = new ArrayList<>();
    /** Detected crashes (bounded). Main-thread confined. */
    private static final ArrayDeque<AppCrash> CRASHES = new ArrayDeque<>();
    private static final List<CrashListener> crashListeners = new ArrayList<>();
    private static LogcatReader reader;
    private static volatile LogcatReader.Mode mode;
    private static volatile boolean running;
    private static final CrashDetector crashDetector = new CrashDetector();

    /** Service instance, so static record toggles can refresh the notification. */
    private static LogcatService instance;

    /** Recording state; the file lives in MP Manager's logs directory. */
    private static volatile boolean recording;
    private static OutputStream recordingOut;
    private static final Object recordingLock = new Object();
    /**
     * Thread-safe date formatter: SimpleDateFormat is not thread-safe, and
     * {@link #formatLine(LogcatReader.LogLine)} is called from the IO thread
     * (recording) while the notification may read state on the main thread.
     */
    private static final ThreadLocal<SimpleDateFormat> recordTimeFormat =
            new ThreadLocal<SimpleDateFormat>() {
                @Override
                protected SimpleDateFormat initialValue() {
                    return new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US);
                }
            };

    public interface CrashListener {
        void onCrash(AppCrash crash);
    }

    public static boolean isRunning() {
        return running;
    }

    public static boolean isRecording() {
        return recording;
    }

    public static LogcatReader.Mode mode() {
        return mode;
    }

    public static List<LogcatReader.LogLine> snapshotBuffer() {
        return new ArrayList<>(BUFFER);
    }

    public static List<AppCrash> snapshotCrashes() {
        return new ArrayList<>(CRASHES);
    }

    public static void clearBuffer() {
        BUFFER.clear();
    }

    public static void clearCrashes() {
        CRASHES.clear();
    }

    public static void removeCrash(AppCrash crash) {
        Iterator<AppCrash> it = CRASHES.iterator();
        while (it.hasNext()) {
            if (it.next().id == crash.id) {
                it.remove();
                break;
            }
        }
    }

    public static void addListener(LogcatReader.Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    public static void removeListener(LogcatReader.Listener l) {
        listeners.remove(l);
    }

    public static void addCrashListener(CrashListener l) {
        if (l != null && !crashListeners.contains(l)) crashListeners.add(l);
    }

    public static void removeCrashListener(CrashListener l) {
        crashListeners.remove(l);
    }

    /** Starts the capture service; no-op while it already runs. */
    public static void start(Context context) {
        if (running) return;
        Intent i = new Intent(context, LogcatService.class);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i);
        else context.startService(i);
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, LogcatService.class));
    }

    /**
     * Starts recording the live stream to a dated file under MP Manager's
     * logs directory; no-op while already recording. Auto-starts capture if
     * it is not already running.
     */
    public static void startRecording(Context context) {
        if (recording) return;
        // Ensure capture is running so the recording actually gets data.
        if (!running) start(context);
        synchronized (recordingLock) {
            if (recording) return;
            try {
                File dir = new File(AppLogs.getLogsDir(), "recordings");
                if (!dir.exists() && !dir.mkdirs()) {
                    throw new IOException("cannot create recordings dir");
                }
                File file = new File(dir, "mpmanager_log_"
                        + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())
                        + ".txt");
                recordingOut = new BufferedWriter(new OutputStreamWriter(
                        new FileOutputStream(file), StandardCharsets.UTF_8));
                recording = true;
            } catch (Exception e) {
                recording = false;
                recordingOut = null;
            }
        }
        if (instance != null) instance.updateNotification();
    }

    /** Stops recording and closes the file. */
    public static void stopRecording() {
        synchronized (recordingLock) {
            recording = false;
            if (recordingOut != null) {
                try {
                    recordingOut.flush();
                    recordingOut.close();
                } catch (Exception ignored) {
                }
                recordingOut = null;
            }
        }
        if (instance != null) instance.updateNotification();
    }

    /** Same rule as the activity used to apply: channel switches decide. */
    public static LogcatReader.Mode determineMode(Context context) {
        try {
            // Root > Shizuku; Dhizuku has no logcat reader (device-owner
            // grants don't cover the log kernel buffer).
            if (PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.ROOT)
                    && PrivilegeManager.Root.isRootAvailable(context)) {
                return LogcatReader.Mode.ROOT;
            }
            if (PrivilegeChannelPrefs.enabled(context, PrivilegeChannelPrefs.Channel.SHIZUKU)
                    && PrivilegeManager.Shizuku.ready()) {
                return LogcatReader.Mode.SHIZUKU;
            }
        } catch (Exception ignored) {
        }
        return LogcatReader.Mode.OWN_APP;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        running = true;
        // Clear the static buffer on service start so a restarted reader
        // (whose nextId resets to 0) won't have its new lines filtered out
        // by a stale lastSeenId from the previous capture session. Crash
        // history is intentionally preserved across restarts.
        BUFFER.clear();
        ForegroundServices.start(this, NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        mode = determineMode(this);
        reader = new LogcatReader(this, mode);
        crashDetector.addListener(this);
        AppExecutors.io().execute(() -> {
            try {
                reader.start(LogcatService.this);
            } catch (Exception e) {
                AppExecutors.mainHandler().post(() -> onEof(e.getMessage()));
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override
    public void onLines(List<LogcatReader.LogLine> lines) {
        for (LogcatReader.LogLine line : lines) {
            BUFFER.addLast(line);
            while (BUFFER.size() > MAX_LINES) BUFFER.pollFirst();
            crashDetector.process(line);
        }
        appendRecording(lines);
        for (LogcatReader.Listener l : new ArrayList<>(listeners)) {
            l.onLines(lines);
        }
    }

    @Override
    public void onCrash(AppCrash crash) {
        CRASHES.addLast(crash);
        while (CRASHES.size() > MAX_CRASHES) CRASHES.pollFirst();
        postCrashNotification(crash);
        for (CrashListener l : new ArrayList<>(crashListeners)) {
            l.onCrash(crash);
        }
    }

    @Override
    public void onEof(String error) {
        crashDetector.flush();
        stopRecording();
        for (LogcatReader.Listener l : new ArrayList<>(listeners)) {
            l.onEof(error);
        }
        // The reader is dead (process killed, su revoked, ...); release the
        // notification so the next start() spins up a fresh capture.
        stopSelf();
    }

    private void appendRecording(List<LogcatReader.LogLine> lines) {
        AppExecutors.io().execute(() -> {
            synchronized (recordingLock) {
                if (!recording || recordingOut == null) return;
                try {
                    for (LogcatReader.LogLine line : lines) {
                        recordingOut.write((formatLine(line) + "\n").getBytes(StandardCharsets.UTF_8));
                    }
                    recordingOut.flush();
                } catch (Exception ignored) {
                }
            }
        });
    }

    private String formatLine(LogcatReader.LogLine line) {
        return recordTimeFormat.get().format(new Date(line.timeMs)) + " "
                + line.level + "/" + (line.packageName != null ? line.packageName : line.uid)
                + " " + line.pid + " " + line.tid + " " + line.tag + ": " + line.content;
    }

    /** Posts a LogFox-style crash notification the user can tap to open the crashes tab. */
    private void postCrashNotification(AppCrash crash) {
        createCrashNotificationChannel();
        Intent open = new Intent(this, LogcatActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra("logcat_tab", 1); // crashes tab
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new NotificationCompat.Builder(this, CRASH_CHANNEL_ID)
                .setContentTitle(getString(R.string.logcat_crash_detected, crash.packageName))
                .setContentText(crash.crashType.readableName)
                .setSmallIcon(R.drawable.terminal_24px)
                .setContentIntent(openPi)
                .setAutoCancel(true)
                .build();
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) manager.notify(CRASH_NOTIFICATION_ID, notification);
    }

    /** Re-posts the foreground notification so its recording state stays current. */
    private void updateNotification() {
        // startForeground must run on the main thread; startRecording/stopRecording
        // are static and can be invoked from any thread.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            startForeground(NOTIFICATION_ID, buildNotification());
        } else {
            new Handler(Looper.getMainLooper())
                    .post(() -> startForeground(NOTIFICATION_ID, buildNotification()));
        }
    }

    private Notification buildNotification() {
        createNotificationChannel();
        Intent open = new Intent(this, LogcatActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent stop = new Intent(this, LogcatService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.sidebar_logcat))
                .setContentText(recording ? getString(R.string.logcat_recording)
                        : getString(R.string.logcat_service_running))
                .setSmallIcon(R.drawable.terminal_24px)
                .setOngoing(true)
                .setContentIntent(openPi)
                .addAction(R.drawable.stop_circle_24px, getString(R.string.logcat_stop), stopPi)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, getString(R.string.notif_channel_background), NotificationManager.IMPORTANCE_LOW);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private void createCrashNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CRASH_CHANNEL_ID, getString(R.string.logcat_crash_channel), NotificationManager.IMPORTANCE_HIGH);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override
    public void onDestroy() {
        instance = null;
        running = false;
        synchronized (recordingLock) {
            recording = false;
            if (recordingOut != null) {
                try { recordingOut.close(); } catch (Exception ignored) {}
                recordingOut = null;
            }
        }
        listeners.clear();
        crashListeners.clear();
        crashDetector.removeListener(this);
        if (reader != null) {
            reader.stop();
            reader = null;
        }
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
