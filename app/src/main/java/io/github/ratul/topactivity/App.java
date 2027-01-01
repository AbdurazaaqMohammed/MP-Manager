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
package io.github.ratul.topactivity;

import android.app.Activity;
import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.view.LayoutInflater;
import android.widget.Toast;

import io.github.abdurazaaqmohammed.plugins.packs.PackManager;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.backend.DhizukuBackend;
import io.github.abdurazaaqmohammed.privilege.backend.RootBackend;
import io.github.abdurazaaqmohammed.privilege.backend.ShizukuBackend;
import io.github.abdurazaaqmohammed.privilege.internal.Registry;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

import androidx.core.app.NotificationManagerCompat;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.i18n.LanguagePacks;
import io.github.abdurazaaqmohammed.i18n.LocalizedResources;
import io.github.abdurazaaqmohammed.i18n.LocalizingLayoutInflater;
import io.github.abdurazaaqmohammed.data.DexWorkspaceStore;
import io.github.abdurazaaqmohammed.re.api.EditorNavigationHolder;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DefaultEditorNavigation;
import io.github.abdurazaaqmohammed.util.misc.AppLogs;
import io.github.ratul.topactivity.manager.NotificationUiManager;
import io.github.ratul.topactivity.ui.ClipboardActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

public class App extends Application {

    private static App instance;

    public static final String REPO = "codehasan/Current-Activity";
    public static final String REPO_URL = "https://github.com/" + REPO;

    private ClipboardManager clipboardManager;
    private volatile Resources localizedResources;
    private volatile LayoutInflater localizedInflater;

    public ClipboardManager getClipboardManager() {
        return clipboardManager;
    }

    @Override
    public Resources getResources() {
        Resources base = super.getResources();
        if (base instanceof LocalizedResources) return base;
        Resources wrapped = localizedResources;
        if (wrapped instanceof LocalizedResources lr && lr.getBase() == base) return wrapped;
        synchronized (this) {
            if (!(localizedResources instanceof LocalizedResources lr) || lr.getBase() != base) {
                localizedResources = new LocalizedResources(base);
            }
            return localizedResources;
        }
    }

    @Override
    public Object getSystemService(String name) {
        Object service = super.getSystemService(name);
        if (LAYOUT_INFLATER_SERVICE.equals(name) && service instanceof LayoutInflater inflater) {
            LayoutInflater wrapped = localizedInflater;
            if (wrapped == null || wrapped.getContext() != this) {
                wrapped = LocalizingLayoutInflater.wrap(inflater, this);
                localizedInflater = wrapped;
            }
            return wrapped;
        }
        return service;
    }

    public static App getInstance() {
        return instance;
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        instance = this;
        AppLogs.install(base);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        io.github.abdurazaaqmohammed.util.misc.AppContextHolder.bind(this);
        instance = this;
        AppExecutors.io().execute(() ->
                io.github.abdurazaaqmohammed.util.misc.AddonsDir.migrateAllLegacy(this));
        LanguagePacks.sync(this);
        io.github.abdurazaaqmohammed.util.misc.SettingsAutoBackupManager.init(this);
        ServiceLocator.init(this);
        io.github.abdurazaaqmohammed.app.ServiceBridge.bind(ServiceLocator.get());
        // Reverse-engineering domain: bind the in-module gateway before any
        // activity can route a file open into the domain.
        io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.bind(
                io.github.abdurazaaqmohammed.re.impl.ReBinder.newGateway());
        io.github.abdurazaaqmohammed.util.misc.CorePortsHolder.bind(ServiceLocator.get().appSettingsPrefs(), ServiceLocator.get().privilegeChannelPrefs());
        io.github.abdurazaaqmohammed.util.misc.CorePortsHolder.bindWorkingMode(ServiceLocator.get().workingModePrefs());
        io.github.abdurazaaqmohammed.feature.system.ToolIconPorts.bind(
                io.github.abdurazaaqmohammed.ui.system.ToolIcons.ICON_RES,
                io.github.abdurazaaqmohammed.ui.system.ToolIcons.CATEGORY_RES,
                io.github.abdurazaaqmohammed.ui.system.ToolIcons.TITLE_RES,
                io.github.abdurazaaqmohammed.ui.system.ToolIcons.SUBTITLE_RES);
        io.github.abdurazaaqmohammed.util.misc.CorePortsHolder.bindApkExternalActions(
                new io.github.abdurazaaqmohammed.plugins.ipc.ExternalActionsEntriesAdapter());
        io.github.abdurazaaqmohammed.util.misc.CorePortsHolder.bindConfig(io.github.abdurazaaqmohammed.MPManager.BuildConfig.VERSION_CODE, io.github.abdurazaaqmohammed.MPManager.BuildConfig.APPLICATION_ID, io.github.abdurazaaqmohammed.MPManager.BuildConfig.DEBUG);
        io.github.abdurazaaqmohammed.util.io.ProgressPorts.bind(
                (activity, indeterminate) -> new io.github.abdurazaaqmohammed.util.io.ProgressManager(activity, indeterminate),
                new io.github.abdurazaaqmohammed.util.io.ProgressPorts.Controls() {
                    @Override public void togglePauseActive() { io.github.abdurazaaqmohammed.util.io.ProgressManager.togglePauseActive(); }
                    @Override public void togglePause(int notificationId) { io.github.abdurazaaqmohammed.util.io.ProgressManager.togglePause(notificationId); }
                    @Override public void cancel(int notificationId) { io.github.abdurazaaqmohammed.util.io.ProgressManager.cancel(notificationId); }
                    @Override public void cancelActive() { io.github.abdurazaaqmohammed.util.io.ProgressManager.cancelActive(); }
                });
        io.github.abdurazaaqmohammed.plugins.packs.PackManager.bindSidebar(() -> {
            io.github.abdurazaaqmohammed.ui.main.MainActivity activity =
                    io.github.abdurazaaqmohammed.ui.main.MainActivity.current();
            if (activity != null) {
                activity.refreshSidebarAsync(activity.getSidebarSectionOrder());
            }
        });

        io.github.abdurazaaqmohammed.ui.common.util.UtilPortBindings.bind();
        EditorNavigationHolder.bind(new DefaultEditorNavigation());
        bindMinimizedEditorsHost();
        // APK tools can be opened directly without starting MainActivity first.
        io.github.abdurazaaqmohammed.data.prefs.UiPrefs.frameworkDir(this);
        io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector.initAsync(this);
        try {
            DexWorkspaceStore.initialize(getFilesDir());
        } catch (java.io.IOException ignored) {
        }
        // Privilege layer (M3/M4): register the available backends. Selection
        // order lives in Registry: DHIZUKU > SHIZUKU > ROOT > NONE.
        Registry.register(DhizukuBackend.get());
        Registry.register(ShizukuBackend.get());
        Registry.register(RootBackend.get());
        // Signature probe lives above the privilege layer (feature.apk);
        // inject it so privilege/ stays free of upward imports.
        io.github.abdurazaaqmohammed.privilege.internal.PrivilegedInstaller.setSignatureMismatchProbe(
                (context, apkFile) -> io.github.abdurazaaqmohammed.ui.apk.ApkInstallAnalysis
                        .analyze(context, apkFile).isDifferentSigner());
        // Cold-start optimization: each pack costs an asset read, a signature
        // check (PackageManager IPC), a resources.arsc parse and a
        // DexClassLoader dexopt. None of it is needed before first paint;
        // ToolsHub rebuilds its list in onResume, so late arrival is picked up.
        AppExecutors.io().execute(() -> {
            try {
                // Tools (except a few built-ins like Storage Manager) ship as
                // downloadable packs now; load whatever the user installed.
                // Accent colors come from static M3 overlays selected in
                // ColorSchemeDialog, not from bundled local theme packs.
                PackManager.loadInstalledPacks(this);
            } catch (Exception ignored) {
            }
        });
        AppExecutors.io().execute(() -> {
            try {
                // Allow a restored task to claim its existing workspace before orphan cleanup.
                Thread.sleep(60_000);
                DexWorkspaceStore.cleanup(getFilesDir(), getCacheDir());
                PrivilegeManager.Staging.cleanup(this, 60L * 60L * 1000L);
                io.github.abdurazaaqmohammed.util.io.InstallStagingCleanup.sweepAppStaging(this);
                io.github.abdurazaaqmohammed.util.io.InstallStagingCleanup.sweepShellTmp(this);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        clipboardManager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    NotificationUiManager.CHANNEL_ID,
                    getString(R.string.notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(getString(R.string.notification_channel_description));
            NotificationManagerCompat.from(this).createNotificationChannel(channel);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        LanguagePacks.sync(this);
    }

    private void bindMinimizedEditorsHost() {
        io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors.bindHost(
                new io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors.Host() {
            @Override
            public Class<? extends Activity> mainActivityClass() {
                return io.github.abdurazaaqmohammed.ui.main.MainActivity.class;
            }

            @Override
            public java.io.File archiveForStagedFile(String stagedPath) {
                return io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway()
                        .archiveForStagedFile(stagedPath);
            }

            @Override
            public void discardDetachedSession(Intent intent, java.io.File dexWorkspace) {
                io.github.abdurazaaqmohammed.re.api.ReGatewayHolder.gateway()
                        .discardMinimizedSession(intent);
                if (dexWorkspace != null) {
                    ServiceLocator.get().dexWorkspaceRepository()
                            .deleteWhenUnused(dexWorkspace);
                }
            }

            @Override
            public void refreshMinimizedProcessesUi(Activity activity) {
                try {
                    if (activity instanceof io.github.abdurazaaqmohammed.ui.main.MainActivity main) {
                        main.refreshMinimizedProcessesUi();
                    }
                } catch (Exception ignored) {
                }
            }
        });
    }

    public static void copyString(Context context, String str, String msg) {
        // Background clipboard writes are silently dropped on Android 10+
        // unless the app is focused or is the default IME. Callers run from
        // overlays and receivers, so route those through ClipboardActivity,
        // which gains focus and performs the write. Fall back to a direct
        // write if the launch is blocked.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            writeClip(context, str);
        } else {
            try {
                context.startActivity(new Intent(context, ClipboardActivity.class)
                        .putExtra(Intent.EXTRA_TEXT, str)
                        .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (RuntimeException e) {
                writeClip(context, str);
            }
        }
        showToast(context, msg);
    }

    private static void writeClip(Context context, String str) {
        if (instance != null && instance.clipboardManager != null) {
            try {
                instance.clipboardManager.setPrimaryClip(ClipData.newPlainText(
                        context.getString(R.string.app_name), str));
            } catch (RuntimeException ignored) {
            }
        }
    }

    private static void feedback(Activity activity, CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    public static void showToast(Context context, String message) {
        try {
            feedback((Activity) context, message);
        } catch (Exception ignored) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
        }
    }
}
