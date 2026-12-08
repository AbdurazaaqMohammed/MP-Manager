/*
 *   Copyright (C) 2022 Ratul Hasan
 *
 *   This program is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU General Public License as published by
 *   the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 *
 *   This program is distributed in the hope that it will be useful,
 *   but WITHOUT ANY WARRANTY; without even the implied warranty of
 *   MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *   GNU General Public License for more details.
 *
 *   You should have received a copy of the GNU General Public License
 *   along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package io.github.ratul.topactivity.services;

import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.Pair;

import io.github.abdurazaaqmohammed.feature.system.DumpsysActivityParser;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.ratul.topactivity.repository.DataRepository;
import io.github.ratul.topactivity.repository.ServiceState;
import io.github.ratul.topactivity.utils.DatabaseUtil;

public class PackageMonitoringService extends Service {

    private static final long DUMPSYS_RETRY_INTERVAL_MS = 2000L;

    private final IBinder binder = new LocalBinder();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private HandlerThread workerThread;
    private Handler workerHandler;
    private UsageStatsManager usageStats;
    private volatile long scanSpeed = mapPreferenceToScanSpeed("2");
    private long lastDumpsysAttemptMs;

    private final Runnable observerTask = new Runnable() {
        @Override
        public void run() {
            ServiceState serviceState = DataRepository.getInstance().getAppState();

            if (!serviceState.isRunning()) {
                mainHandler.post(PackageMonitoringService.this::stopSelf);
                return;
            }

            Pair<String, String> foreground = getForegroundApp();

            String pkg = foreground.first;
            String cls = foreground.second;
            if (pkg != null && !pkg.isEmpty() && cls != null && !cls.isEmpty()) {
                mainHandler.post(() -> DataRepository.getInstance().updateData(pkg, cls));
            }
            workerHandler.postDelayed(this, scanSpeed);
        }
    };

    public class LocalBinder extends Binder {
        public PackageMonitoringService getService() {
            return PackageMonitoringService.this;
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            usageStats = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
        }
        workerThread = new HandlerThread("package-monitor");
        workerThread.start();
        workerHandler = new Handler(workerThread.getLooper());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        scanSpeed = mapPreferenceToScanSpeed(DatabaseUtil.getScanSpeed());
        workerHandler.removeCallbacks(observerTask);
        workerHandler.post(observerTask);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (workerHandler != null) {
            workerHandler.removeCallbacksAndMessages(null);
        }
        if (workerThread != null) {
            workerThread.quitSafely();
        }
        mainHandler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private long mapPreferenceToScanSpeed(String value) {
        return switch (value) {
            case "0" -> 50;
            case "1" -> 100;
            case "2" -> 200;
            default -> 500;
        };
    }

    private Pair<String, String> getForegroundApp() {
        Pair<String, String> fromUsageStats = queryUsageStats();
        if (fromUsageStats.first != null && !fromUsageStats.first.isEmpty()) {
            return fromUsageStats;
        }
        return queryDumpsys();
    }

    private Pair<String, String> queryUsageStats() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP || usageStats == null) {
            return new Pair<>(null, null);
        }
        try {
            long currentTime = System.currentTimeMillis();
            UsageEvents usageEvents = usageStats.queryEvents(currentTime - 5000, currentTime);
            if (usageEvents == null) return new Pair<>(null, null);
            String latestPackage = null;
            String latestClass = null;
            long latestTimestamp = 0;

            UsageEvents.Event event = new UsageEvents.Event();
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event);
                if (event.getEventType() == UsageEvents.Event.ACTIVITY_RESUMED
                        && event.getTimeStamp() > latestTimestamp) {
                    latestTimestamp = event.getTimeStamp();
                    latestPackage = event.getPackageName();
                    latestClass = event.getClassName();
                }
            }
            return new Pair<>(latestPackage, latestClass);
        } catch (SecurityException | IllegalStateException ignored) {
            return new Pair<>(null, null);
        }
    }

    /**
     * Root/Shizuku fallback for devices where UsageStats is unavailable or has
     * no recent event. Runs on the worker thread and is throttled so the shell
     * is not spawned on every scan.
     */
    private Pair<String, String> queryDumpsys() {
        long now = System.currentTimeMillis();
        if (now - lastDumpsysAttemptMs < DUMPSYS_RETRY_INTERVAL_MS) {
            return new Pair<>(null, null);
        }
        lastDumpsysAttemptMs = now;
        try {
            ShellSession shell = PrivilegeManager.shell();
            if (!shell.isGranted()) return new Pair<>(null, null);

            DumpsysActivityParser.Component component = parseShellOutput(
                    shell.exec("dumpsys activity activities", 3));
            if (component == null) {
                component = parseShellOutput(shell.exec("dumpsys window windows", 3));
            }
            if (component == null) return new Pair<>(null, null);
            return new Pair<>(component.packageName, component.activityName);
        } catch (Throwable ignored) {
            return new Pair<>(null, null);
        }
    }

    private static DumpsysActivityParser.Component parseShellOutput(ShellSession.Result result) {
        if (result == null || !result.success || result.stdout == null) return null;
        return DumpsysActivityParser.parse(result.stdout);
    }
}
