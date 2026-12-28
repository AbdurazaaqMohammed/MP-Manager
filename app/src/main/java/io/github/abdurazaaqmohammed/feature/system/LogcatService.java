package io.github.abdurazaaqmohammed.feature.system;

import io.github.abdurazaaqmohammed.ui.system.LogcatActivity;
import io.github.abdurazaaqmohammed.util.misc.LogcatReader;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.domain.settings.main.PrivilegeChannelPrefsPort;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.AppLogs;
import io.github.abdurazaaqmohammed.util.misc.ForegroundServices;
import io.github.abdurazaaqmohammed.feature.system.crash.AppCrash;
import io.github.abdurazaaqmohammed.feature.system.crash.CrashDetector;
import io.github.abdurazaaqmohammed.feature.system.crash.CrashType;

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
    public static final String PREF_NOTIF_PROMPTED = "logcat_notif_prompted";
    public static final String PREF_CRASH_JAVA = "logcat_collect_java";
    public static final String PREF_CRASH_JNI = "logcat_collect_jni";
    public static final String PREF_CRASH_ANR = "logcat_collect_anr";
    public static final String ACTION_STOP = "io.github.abdurazaaqmohammed.MPManager.LOGCAT_STOP";

    /** Intent extra (int, 1 = crashes tab) shared by the service notifications and the activity. */
    public static final String EXTRA_TAB = "logcat_tab";
    /** Intent extra (long) carrying the crash id from a crash notification. */
    public static final String EXTRA_CRASH_ID = "logcat_crash_id";

    private static final int REQUEST_OPEN_LOGS = 0;
    private static final int REQUEST_STOP = 1;
    private static final int REQUEST_OPEN_CRASH = 2;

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
    private static volatile boolean notificationSuppressed;
    private boolean eofSent;

    /** Recording state; the file lives in MP Manager's logs directory. */
    private static volatile boolean recording;
    private static Writer recordingOut;
    private static volatile File recordingFile;
    private static final Object recordingLock = new Object();
    private static final List<RecordingListener> recordingListeners = new ArrayList<>();

    /** Single-thread recording writer; see the shortcut note above. */
    // shortcut: dedicated single-thread writer; batches must stay in
    // arrival order and a stop must enqueue its flush behind already
    // submitted batches. Shared cached pools can reorder. Upgrade when
    // AppExecutors offers a serial ordered queue.
    private static final ExecutorService recordingExecutor =
            Executors.newSingleThreadExecutor(r -> {
                // shortcut: factory thread of the FIFO recording pool above.
                Thread t = new Thread(r, "logcat-recording");
                t.setDaemon(true);
                return t;
            });

    /** Notified (on the recording thread) when a recording stops or fails. */
    public interface RecordingListener {
        void onRecordingStopped(File file, boolean failed, String error);
    }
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

    public static void addRecordingListener(RecordingListener l) {
        synchronized (recordingListeners) {
            if (l != null && !recordingListeners.contains(l)) recordingListeners.add(l);
        }
    }

    public static void removeRecordingListener(RecordingListener l) {
        synchronized (recordingListeners) {
            recordingListeners.remove(l);
        }
    }

    private static void notifyRecordingStopped(File file, boolean failed, String error) {
        List<RecordingListener> copy;
        synchronized (recordingListeners) {
            copy = new ArrayList<>(recordingListeners);
        }
        for (RecordingListener l : copy) {
            try {
                l.onRecordingStopped(file, failed, error);
            } catch (Exception ignored) {
            }
        }
    }

    private static String crashPrefKey(CrashType type) {
        return switch (type) {
            case JAVA -> PREF_CRASH_JAVA;
            case JNI -> PREF_CRASH_JNI;
            case ANR -> PREF_CRASH_ANR;
        };
    }

    /** Enabled crash types from stored prefs (all on by default). */
    public static EnumSet<CrashType> crashTypesFromPrefs(Context context) {
        AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
        EnumSet<CrashType> enabled = EnumSet.noneOf(CrashType.class);
        if (prefs.getBoolean(PREF_CRASH_JAVA, true)) enabled.add(CrashType.JAVA);
        if (prefs.getBoolean(PREF_CRASH_JNI, true)) enabled.add(CrashType.JNI);
        if (prefs.getBoolean(PREF_CRASH_ANR, true)) enabled.add(CrashType.ANR);
        return enabled;
    }

    /** Applies the stored per-type crash toggles to the detector. */
    public static void applyCrashTypePrefs(Context context) {
        crashDetector.setEnabledTypes(crashTypesFromPrefs(context));
    }

    /** Persists one crash-type toggle and applies it to the detector immediately. */
    public static void setCrashTypeEnabled(Context context, CrashType type, boolean enabled) {
        ServiceLocator.get().appSettingsPrefs().putBoolean(crashPrefKey(type), enabled);
        crashDetector.setTypeEnabled(type, enabled);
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

    /** Re-posts the foreground notification when capture is active (e.g. after permission grant). */
    public static void refreshNotification() {
        LogcatService service = instance;
        if (service != null && running) {
            service.updateNotification();
        }
    }

    /** True if the previous notification post occurred while OS/app/channel notifications were blocked. */
    public static boolean isNotificationSuppressed() {
        return notificationSuppressed;
    }

    /** True when runtime permission, app notifications, and the capture channel are all enabled. */
    public static boolean canPostNotifications(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
                && isNotificationChannelEnabled(context);
    }

    /** True unless the user disabled the foreground capture channel in system settings. */
    public static boolean isNotificationChannelEnabled(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                NotificationChannel channel = manager.getNotificationChannel(CHANNEL_ID);
                if (channel != null && channel.getImportance() == NotificationManager.IMPORTANCE_NONE) {
                    return false;
                }
            }
        }
        return true;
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
                recordingFile = file;
                recording = true;
            } catch (Exception e) {
                recording = false;
                recordingOut = null;
                recordingFile = null;
            }
        }
        if (instance != null) instance.updateNotification();
    }

    /** Current recording file, or null while not recording. */
    public static File recordingFile() {
        return recordingFile;
    }

    /**
     * Stops recording: batches already queued on the recording executor are
     * written first (single-thread FIFO), then the file is flushed/closed
     * there and {@link RecordingListener}s are notified with the saved file
     * (or the failure). No-op when not recording.
     */
    public static void stopRecording() {
        Writer outToClose;
        File fileToClose;
        synchronized (recordingLock) {
            if (!recording && recordingOut == null) return;
            recording = false;
            outToClose = recordingOut;
            fileToClose = recordingFile;
            recordingOut = null;
            recordingFile = null;
        }
        if (instance != null) instance.updateNotification();
        if (outToClose == null) return;
        recordingExecutor.execute(() -> closeRecording(outToClose, fileToClose, false, null));
    }

    /**
     * Auto-stop after a write failure on the recording thread: detaches the
     * broken writer (later batches for it are dropped) and queues its close
     * plus a failure notification instead of silently truncating the file.
     */
    private static void failRecording(Writer failedOut, File failedFile, Exception cause) {
        synchronized (recordingLock) {
            if (recordingOut != failedOut) return; // already stopped/replaced
            recording = false;
            recordingOut = null;
            recordingFile = null;
        }
        if (instance != null) instance.updateNotification();
        recordingExecutor.execute(() ->
                closeRecording(failedOut, failedFile, true, cause.getMessage()));
    }

    private static void closeRecording(Writer out, File file, boolean failed, String error) {
        boolean closeFailed = failed;
        String closeError = error;
        try {
            out.flush();
            out.close();
        } catch (Exception e) {
            closeFailed = true;
            if (closeError == null) closeError = e.getMessage();
            try {
                out.close();
            } catch (Exception ignored) {
            }
        }
        notifyRecordingStopped(file, closeFailed, closeError);
    }

    /** Same rule as the activity used to apply: channel switches decide. */
    public static LogcatReader.Mode determineMode(Context context) {
        try {
            // Root > Shizuku; Dhizuku has no logcat reader (device-owner
            // grants don't cover the log kernel buffer).
            if (ServiceLocator.get().privilegeChannelPrefs()
                    .enabled(PrivilegeChannelPrefsPort.Channel.ROOT)
                    && PrivilegeManager.Root.isRootAvailable(context)) {
                return LogcatReader.Mode.ROOT;
            }
            if (ServiceLocator.get().privilegeChannelPrefs()
                    .enabled(PrivilegeChannelPrefsPort.Channel.SHIZUKU)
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
        applyCrashTypePrefs(this);
        notificationSuppressed = !canPostNotifications(this);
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
        eofSent = true;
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
        Writer out;
        File file;
        synchronized (recordingLock) {
            if (!recording || recordingOut == null) return;
            out = recordingOut;
            file = recordingFile;
        }
        // Copy: the submitted batch must not be mutated by later capture.
        List<LogcatReader.LogLine> batch = new ArrayList<>(lines);
        recordingExecutor.execute(() -> {
            try {
                for (LogcatReader.LogLine line : batch) {
                    out.write(formatLine(line));
                    out.write("\n");
                }
                out.flush();
            } catch (Exception e) {
                failRecording(out, file, e);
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
        open.putExtra(EXTRA_TAB, 1); // crashes tab
        open.putExtra(EXTRA_CRASH_ID, crash.id);
        PendingIntent openPi = PendingIntent.getActivity(this, REQUEST_OPEN_CRASH, open,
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

    /** Re-posts the foreground notification so its recording state and visibility stay current. */
    private void updateNotification() {
        // startForeground must run on the main thread; startRecording/stopRecording/refreshNotification
        // are static and can be invoked from any thread.
        Runnable task = () -> {
            if (!running || instance != this) return;
            notificationSuppressed = !canPostNotifications(this);
            ForegroundServices.start(this, NOTIFICATION_ID, buildNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            AppExecutors.mainHandler().post(task);
        }
    }

    private Notification buildNotification() {
        createNotificationChannel();
        Intent open = new Intent(this, LogcatActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent openPi = PendingIntent.getActivity(this, REQUEST_OPEN_LOGS, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent stop = new Intent(this, LogcatService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, REQUEST_STOP, stop,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.sidebar_logcat))
                .setContentText(recording ? getString(R.string.logcat_recording)
                        : getString(R.string.logcat_service_running))
                .setSmallIcon(R.drawable.terminal_24px)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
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
        notificationSuppressed = false;
        stopRecording();
        if (!eofSent) {
            eofSent = true;
            for (LogcatReader.Listener l : new ArrayList<>(listeners)) {
                l.onEof(null);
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
