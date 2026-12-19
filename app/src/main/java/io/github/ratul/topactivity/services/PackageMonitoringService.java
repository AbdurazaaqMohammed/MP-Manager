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
import io.github.abdurazaaqmohammed.feature.system.ForegroundStateTracker;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.api.ShellSession;
import io.github.ratul.topactivity.repository.DataRepository;
import io.github.ratul.topactivity.repository.ServiceState;
import io.github.ratul.topactivity.utils.DatabaseUtil;

public class PackageMonitoringService extends Service {

    private final IBinder binder = new LocalBinder();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private HandlerThread workerThread;
    private Handler workerHandler;
    private UsageStatsManager usageStats;
    private volatile long scanSpeed = mapPreferenceToScanSpeed("2");
    // Confined to the worker thread: observerTask is the only caller.
    private final ForegroundStateTracker foregroundTracker = new ForegroundStateTracker();

    private final Runnable observerTask = new Runnable() {
        @Override
        public void run() {
            ServiceState serviceState = DataRepository.getInstance().getAppState();

            if (!serviceState.isRunning()) {
                mainHandler.post(PackageMonitoringService.this::stopSelf);
                return;
            }

            // The accessibility service sends window changes. Skip redundant
            // polling and clear old state before a later fallback.
            if (AccessibilityMonitoringService.getInstance() != null) {
                foregroundTracker.reset();
                workerHandler.postDelayed(this, scanSpeed);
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
        long now = System.currentTimeMillis();
        queryUsageStats(now);
        // Steady state: a remembered UsageStats resume stays authoritative
        // long after it leaves the sliding query window, so a stationary
        // session never reaches dumpsys. Only a matching pause (or usage
        // access never having produced a resume) clears this state.
        DumpsysActivityParser.Component tracked = foregroundTracker.currentComponent();
        if (tracked != null) {
            return new Pair<>(tracked.packageName, tracked.activityName);
        }
        return queryDumpsys(now);
    }

    /**
     * Feeds every resume/pause event in the sliding window into the tracker
     * in delivery order; the tracker drops events replayed by overlapping
     * queries and applies transitions, so pauses are never missed just
     * because the matching resume aged out of the window.
     */
    private void queryUsageStats(long now) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP || usageStats == null) {
            return;
        }
        try {
            UsageEvents usageEvents = usageStats.queryEvents(now - 5000, now);
            if (usageEvents == null) return;

            UsageEvents.Event event = new UsageEvents.Event();
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event);
                int type = event.getEventType();
                if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                    foregroundTracker.onActivityResumed(
                            event.getPackageName(), event.getClassName(), event.getTimeStamp());
                } else if (type == UsageEvents.Event.ACTIVITY_PAUSED) {
                    foregroundTracker.onActivityPaused(
                            event.getPackageName(), event.getClassName(), event.getTimeStamp());
                }
            }
        } catch (SecurityException | IllegalStateException ignored) {
            // No trusted state change; the bounded dumpsys fallback applies.
        }
    }

    /**
     * Root/Shizuku fallback for devices where UsageStats has no trusted
     * foreground state. Runs on the worker thread and is gated by the
     * tracker's bounded backoff, so unchanged or failing results space out
     * (2s up to a 30s cap) instead of spawning a shell every two seconds
     * for the whole session.
     */
    private Pair<String, String> queryDumpsys(long now) {
        if (!foregroundTracker.isDumpsysDue(now)) {
            return new Pair<>(null, null);
        }
        DumpsysActivityParser.Component component = null;
        try {
            ShellSession shell = PrivilegeManager.shell();
            if (shell.isGranted()) {
                component = parseShellOutput(shell.exec("dumpsys activity activities", 3));
                if (component == null) {
                    component = parseShellOutput(shell.exec("dumpsys window windows", 3));
                }
            }
        } catch (Throwable ignored) {
            component = null;
        }
        foregroundTracker.recordDumpsysAttempt(now, component);
        if (component == null) return new Pair<>(null, null);
        return new Pair<>(component.packageName, component.activityName);
    }

    private static DumpsysActivityParser.Component parseShellOutput(ShellSession.Result result) {
        if (result == null || !result.success || result.stdout == null) return null;
        return DumpsysActivityParser.parse(result.stdout);
    }
}
