package io.github.abdurazaaqmohammed.util.misc;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.FileObserver;
import android.os.Handler;
import android.util.Log;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.util.io.FileUtils;

/**
 * Coordinates automatic background backups of user preferences whenever any
 * tracked SharedPreferences file changes, while protecting pre-existing external
 * backups on fresh installs until the first-run prompt completes.
 */
public final class SettingsAutoBackupManager {

    private static final String TAG = "SettingsAutoBackup";
    private static final String KEY_SEEN_INIT = "auto_backup_init_seen";
    private static final String KEY_FIRST_RUN_HANDLED = "first_run_handled";
    private static final String KEY_PRESERVE_PREV_NEXT_WRITE = "preserve_prev_next_write";
    private static final long DEBOUNCE_MS = 600L;

    private static volatile Context appContext;
    private static volatile boolean firstRunPending;
    private static volatile boolean pendingWrite;
    private static volatile boolean lifecycleRegistered;
    private static final AtomicInteger suppressDepth = new AtomicInteger(0);
    private static final Object LOCK = new Object();
    private static final Object WRITE_LOCK = new Object();

    // Keep strong references to SharedPreferences instances because Android backs listeners with WeakHashMap.
    private static final Map<String, SharedPreferences> registeredPrefs = new HashMap<>();
    private static SharedPreferences.OnSharedPreferenceChangeListener prefListener;
    private static FileObserver sharedPrefsObserver;

    private static final Handler mainHandler = AppExecutors.mainHandler();
    private static final Runnable debouncedWrite = () -> AppExecutors.io().execute(SettingsAutoBackupManager::performWriteInternal);

    private static String lastWrittenTargetPath;
    private static String lastWrittenPayload;

    private SettingsAutoBackupManager() {
    }

    public static void init(Context context) {
        if (context == null || appContext != null) return;
        appContext = context.getApplicationContext();

        SharedPreferences internal = appContext.getSharedPreferences(
                SettingsBackupHelper.INTERNAL_STATE_PREF, Context.MODE_PRIVATE);
        if (internal.getBoolean(KEY_FIRST_RUN_HANDLED, false)) {
            firstRunPending = false;
        } else if (!internal.getBoolean(KEY_SEEN_INIT, false)) {
            boolean upgradedInstall = hasExistingUserPrefs(appContext);
            internal.edit()
                    .putBoolean(KEY_SEEN_INIT, true)
                    .putBoolean(KEY_FIRST_RUN_HANDLED, upgradedInstall)
                    .commit();
            firstRunPending = !upgradedInstall;
        } else {
            // Seen init before without finishing the first-run flow (e.g. app killed before granting storage permission).
            firstRunPending = true;
        }

        prefListener = (sp, key) -> {
            if (key == null) return;
            scheduleAutoBackup();
        };

        attachAllKnownListeners();
        startSharedPrefsObserver();
        registerLifecycleFlush();
    }

    private static void registerLifecycleFlush() {
        if (lifecycleRegistered || !(appContext instanceof Application app)) return;
        lifecycleRegistered = true;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {}
            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityResumed(Activity activity) {}
            @Override public void onActivityPaused(Activity activity) { flushIfPending(); }
            @Override public void onActivityStopped(Activity activity) { flushIfPending(); }
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
    }

    private static boolean hasExistingUserPrefs(Context context) {
        try {
            SharedPreferences def = PreferenceManager.getDefaultSharedPreferences(context);
            if (!def.getAll().isEmpty()) return true;

            File dataDir = new File(context.getApplicationInfo().dataDir);
            File prefsDir = new File(dataDir, "shared_prefs");
            File[] files = prefsDir.listFiles();
            if (files == null) return false;
            for (File f : files) {
                if (f == null || !f.isFile()) continue;
                String name = f.getName();
                if (!name.toLowerCase(java.util.Locale.ROOT).endsWith(".xml")) continue;
                String prefName = name.substring(0, name.length() - 4);
                if (SettingsBackupHelper.isExcludedPrefFile(prefName)) continue;
                SharedPreferences sp = context.getSharedPreferences(prefName, Context.MODE_PRIVATE);
                if (!sp.getAll().isEmpty()) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static boolean isAutoBackupEnabled(Context context) {
        if (context == null) return true;
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(SettingsBackupHelper.PREF_AUTO_BACKUP_ENABLED, true);
        } catch (Exception ignored) {
            return true;
        }
    }

    public static void setAutoBackupEnabled(Context context, boolean enabled) {
        if (context == null) return;
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putBoolean(SettingsBackupHelper.PREF_AUTO_BACKUP_ENABLED, enabled)
                .apply();
        if (enabled) {
            backupNowAsync(true);
        } else {
            mainHandler.removeCallbacks(debouncedWrite);
        }
    }

    public static void onAppPathDirChanged(Context context) {
        synchronized (WRITE_LOCK) {
            lastWrittenTargetPath = null;
            lastWrittenPayload = null;
        }
        if (context != null && isAutoBackupEnabled(context) && !firstRunPending && !isSuppressed()) {
            backupNowAsync(true);
        }
    }

    /** Records the current preferences payload as already matching the on-disk backup file. */
    public static void syncBaselineFromCurrent(Context context) {
        if (context == null) return;
        synchronized (WRITE_LOCK) {
            try {
                File target = getAutoBackupFile(context);
                if (target.isFile()) {
                    lastWrittenTargetPath = target.getAbsolutePath();
                    lastWrittenPayload = SettingsBackupHelper.exportComparablePayload(context);
                }
            } catch (Exception ignored) {
            }
        }
    }

    public static File getAutoBackupFile(Context context) {
        AppSettingsPrefsPort prefs = ServiceLocator.get().appSettingsPrefs();
        return new File(new File(prefs.appPathDir(prefs.defaultAppDir())),
                SettingsBackupHelper.AUTO_BACKUP_FILENAME);
    }

    public static File getDefaultAutoBackupFile() {
        return new File(new File(ServiceLocator.get().appSettingsPrefs().defaultAppDir()), SettingsBackupHelper.AUTO_BACKUP_FILENAME);
    }

    public static boolean isFirstRunHandled(Context context) {
        if (context == null) return true;
        return context.getSharedPreferences(SettingsBackupHelper.INTERNAL_STATE_PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY_FIRST_RUN_HANDLED, false);
    }

    public static boolean shouldRunFirstStartFlow(Context context) {
        if (context == null) return false;
        return firstRunPending
                && !isFirstRunHandled(context)
                && !FileUtils.doesNotHaveStoragePerm(context);
    }

    public static void markFirstRunHandled(Context context, boolean preserveExistingBackupBeforeNextWrite) {
        if (context == null) return;
        SharedPreferences internal = context.getSharedPreferences(
                SettingsBackupHelper.INTERNAL_STATE_PREF, Context.MODE_PRIVATE);
        internal.edit()
                .putBoolean(KEY_FIRST_RUN_HANDLED, true)
                .putBoolean(KEY_PRESERVE_PREV_NEXT_WRITE, preserveExistingBackupBeforeNextWrite)
                .commit();
        firstRunPending = false;
        attachAllKnownListeners();
    }

    public static void beginSuppress() {
        suppressDepth.incrementAndGet();
        mainHandler.removeCallbacks(debouncedWrite);
    }

    public static void endSuppress() {
        suppressDepth.updateAndGet(v -> Math.max(0, v - 1));
    }

    public static boolean isSuppressed() {
        return suppressDepth.get() > 0;
    }

    public static void scheduleAutoBackup() {
        Context ctx = appContext;
        if (ctx == null || isSuppressed() || firstRunPending || !isAutoBackupEnabled(ctx)) return;
        pendingWrite = true;
        mainHandler.removeCallbacks(debouncedWrite);
        mainHandler.postDelayed(debouncedWrite, DEBOUNCE_MS);
    }

    public static void flushIfPending() {
        Context ctx = appContext;
        if (!pendingWrite || ctx == null || isSuppressed() || firstRunPending || !isAutoBackupEnabled(ctx)) {
            return;
        }
        mainHandler.removeCallbacks(debouncedWrite);
        AppExecutors.io().execute(() -> performWriteInternal(false));
    }

    public static void backupNowAsync(boolean forceWrite) {
        Context ctx = appContext;
        if (ctx == null || isSuppressed() || firstRunPending || !isAutoBackupEnabled(ctx)) return;
        mainHandler.removeCallbacks(debouncedWrite);
        AppExecutors.io().execute(() -> performWriteInternal(forceWrite));
    }

    private static void performWriteInternal() {
        performWriteInternal(false);
    }

    private static void performWriteInternal(boolean forceWrite) {
        synchronized (WRITE_LOCK) {
            Context ctx = appContext;
            if (ctx == null || isSuppressed() || firstRunPending || !isAutoBackupEnabled(ctx)) return;
            if (FileUtils.doesNotHaveStoragePerm(ctx)) return;
            pendingWrite = false;

            try {
                File target = getAutoBackupFile(ctx);
                String payload = SettingsBackupHelper.exportComparablePayload(ctx);
                if (!forceWrite
                        && target.isFile()
                        && target.getAbsolutePath().equals(lastWrittenTargetPath)
                        && payload.equals(lastWrittenPayload)) {
                    return;
                }

                SharedPreferences internal = ctx.getSharedPreferences(
                        SettingsBackupHelper.INTERNAL_STATE_PREF, Context.MODE_PRIVATE);
                if (internal.getBoolean(KEY_PRESERVE_PREV_NEXT_WRITE, false)) {
                    preserveExistingBackup(target);
                    internal.edit().putBoolean(KEY_PRESERVE_PREV_NEXT_WRITE, false).commit();
                }

                SettingsBackupHelper.exportToFile(ctx, target);
                lastWrittenTargetPath = target.getAbsolutePath();
                lastWrittenPayload = payload;
            } catch (Exception e) {
                pendingWrite = true;
                Log.w(TAG, "Auto settings backup failed", e);
            }
        }
    }

    private static void preserveExistingBackup(File target) {
        if (target == null || !target.isFile() || target.length() <= 0L) return;
        File parent = target.getParentFile();
        if (parent == null) return;
        File prev = new File(parent, SettingsBackupHelper.AUTO_BACKUP_PREV_FILENAME);
        try {
            if (prev.exists()) {
                //noinspection ResultOfMethodCallIgnored
                prev.delete();
            }
            if (!target.renameTo(prev)) {
                copyFile(target, prev);
            }
        } catch (Exception e) {
            Log.w(TAG, "Failed to preserve previous auto backup", e);
        }
    }

    private static void copyFile(File src, File dst) throws IOException {
        try (FileInputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int read;
            while ((read = in.read(buf)) >= 0) {
                if (read > 0) out.write(buf, 0, read);
            }
            out.flush();
            out.getFD().sync();
        }
    }

    public static void attachAllKnownListeners() {
        Context ctx = appContext;
        if (ctx == null || prefListener == null) return;
        synchronized (LOCK) {
            Set<String> names = SettingsBackupHelper.discoverAllPrefNames(ctx);
            String defaultName = ctx.getPackageName() + "_preferences";
            for (String prefName : names) {
                attachSingleListenerLocked(ctx, prefName, defaultName);
            }
        }
    }

    private static void attachSingleListenerLocked(Context ctx, String prefName, String defaultName) {
        if (SettingsBackupHelper.isExcludedPrefFile(prefName)) return;
        String canonical = defaultName.equals(prefName) ? defaultName : prefName;
        if (registeredPrefs.containsKey(canonical)) return;
        try {
            SharedPreferences sp = defaultName.equals(prefName)
                    ? PreferenceManager.getDefaultSharedPreferences(ctx)
                    : ctx.getSharedPreferences(prefName, Context.MODE_PRIVATE);
            sp.registerOnSharedPreferenceChangeListener(prefListener);
            registeredPrefs.put(canonical, sp);
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private static void startSharedPrefsObserver() {
        Context ctx = appContext;
        if (ctx == null) return;
        try {
            File dataDir = new File(ctx.getApplicationInfo().dataDir);
            File prefsDir = new File(dataDir, "shared_prefs");
            if (!prefsDir.exists()) {
                //noinspection ResultOfMethodCallIgnored
                prefsDir.mkdirs();
            }
            if (!prefsDir.isDirectory()) return;

            int mask = FileObserver.CLOSE_WRITE | FileObserver.MOVED_TO;
            FileObserver observer;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                observer = new FileObserver(prefsDir, mask) {
                    @Override
                    public void onEvent(int event, String path) {
                        handleObservedPrefFile(path);
                    }
                };
            } else {
                observer = new FileObserver(prefsDir.getAbsolutePath(), mask) {
                    @Override
                    public void onEvent(int event, String path) {
                        handleObservedPrefFile(path);
                    }
                };
            }
            observer.startWatching();
            sharedPrefsObserver = observer;
        } catch (Exception e) {
            Log.w(TAG, "Failed to watch shared_prefs directory", e);
        }
    }

    private static void handleObservedPrefFile(String path) {
        Context ctx = appContext;
        if (ctx == null || path == null || !path.toLowerCase(java.util.Locale.ROOT).endsWith(".xml")) return;
        String prefName = path.substring(0, path.length() - 4);
        if (SettingsBackupHelper.isExcludedPrefFile(prefName)) return;
        synchronized (LOCK) {
            attachSingleListenerLocked(ctx, prefName, ctx.getPackageName() + "_preferences");
        }
        scheduleAutoBackup();
    }
}
