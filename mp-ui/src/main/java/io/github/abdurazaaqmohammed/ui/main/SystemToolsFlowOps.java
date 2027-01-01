package io.github.abdurazaaqmohammed.ui.main;

import android.Manifest;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.codehasan.colorpicker.PreferencesDialogFragment;
import io.github.codehasan.colorpicker.ServiceState;
import io.github.ratul.topactivity.extensions.ActivityExtensions;
import io.github.ratul.topactivity.manager.ServiceManager;
import io.github.ratul.topactivity.repository.DataRepository;
import io.github.ratul.topactivity.services.PackageMonitoringService;
import io.github.ratul.topactivity.ui.UiAnalysisFlow;
import io.github.ratul.topactivity.utils.PermissionUtil;

/**
 * W-13 pass 2 (R11): color picker and layout inspector service flows
 * extracted from MainActivity. Bodies byte-identical; instance access via
 * {@code main}.
 */
final class SystemToolsFlowOps {
    private SystemToolsFlowOps() {
    }

    /** Sidebar shortcut: screen color picker service. Called by SidebarController. */
    static void openColorPickerTool(MainActivity main) {
        if (Build.VERSION.SDK_INT < 24) return;
        PreferencesDialogFragment dialogFragment = new PreferencesDialogFragment();
        dialogFragment.show(main.getSupportFragmentManager(), "preferences_dialog");
        main.handler.post(() -> {
            if (main.isFinishing() || main.isDestroyed() || !dialogFragment.isAdded()) return;
            android.app.Dialog raw = dialogFragment.getDialog();
            if (!(raw instanceof AlertDialog ad)) return;
            Toolbar topAppBar = ad.findViewById(R.id.topAppBar);
            if (topAppBar != null) {
                topAppBar.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == R.id.menu_github) {
                        try {
                            main.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/codehasan/ScreenColorPicker")));
                        } catch (Exception e) {
                            new ErrorUtil(main).showError(e);
                        }
                        return true;
                    }
                    return false;
                });
            }
            boolean isRunning = ServiceState.getInstance().isRunning();
            TextView button = ad.getButton(DialogInterface.BUTTON_POSITIVE);
            if (button == null) return;
            button.setText(isRunning ? main.getString(R.string.color_stop) : main.getString(R.string.color_start));
            button.setOnClickListener(v -> {
                ad.dismiss();
                if (isRunning) ServiceState.getInstance().stopColorPickerService(main);
                else {
                    if (!Settings.canDrawOverlays(main)) {
                        PermissionUtil.requestSystemOverlayPermission(main);
                        return;
                    }
                    if (!ActivityExtensions.isNotificationGranted(main)) {
                        requestNotificationPermission(main, () -> {
                            if (!main.isFinishing() && !main.isDestroyed()) {
                                main.lifecycleOps.colorPickerLauncher.launch(main.mediaProjectionManager.createScreenCaptureIntent());
                            }
                        });
                        return;
                    }
                    main.lifecycleOps.colorPickerLauncher.launch(main.mediaProjectionManager.createScreenCaptureIntent());
                }
            });
        });
    }

    /** Sidebar shortcut: layout inspector service. Called by SidebarController. */
    static void openLayoutInspectorTool(MainActivity main) {
        if (Build.VERSION.SDK_INT < 20) return;
        uiAnalysisFlow(main).open();
    }

    static UiAnalysisFlow uiAnalysisFlow(MainActivity main) {
        if (main.uiAnalysisFlow == null) {
            main.uiAnalysisFlow = new UiAnalysisFlow(main, new UiAnalysisFlow.Host() {
                @Override
                public void startUiAnalysisService() {
                    startUiAnalysisServiceInternal(main);
                }

                @Override
                public void stopUiAnalysisService() {
                    stopUiAnalysisServiceInternal(main);
                }
                @Override
                public void requestNotificationPermission() {
                    SystemToolsFlowOps.requestNotificationPermission(main, null);
                }

                @Override
                public void feedback(CharSequence message) {
                    if (main.isFinishing() || main.isDestroyed()) return;
                    MpFeedback.show(main, message, main.findViewById(R.id.bottomBar));
                }
            });
        }
        return main.uiAnalysisFlow;
    }

    static void startUiAnalysisServiceInternal(MainActivity main) {
        boolean alreadyRunning = DataRepository.getInstance().getAppState().isRunning();
        DataRepository.getInstance().updateStatus(true);
        Intent intent = new Intent(main, PackageMonitoringService.class);
        main.startService(intent);
        if (!main.lifecycleOps.isServiceBound) {
            main.lifecycleOps.isServiceBound = main.bindService(intent, main.lifecycleOps.serviceConnection, Context.BIND_AUTO_CREATE);
        }
        if (!alreadyRunning) new ServiceManager(main).show();
        DataRepository.getInstance().updateData(main.getPackageName(), main.getClass().getName());
    }

    static void stopUiAnalysisServiceInternal(MainActivity main) {
        DataRepository.getInstance().updateStatus(false);
        try {
            main.stopService(new Intent(main, PackageMonitoringService.class));
        } catch (RuntimeException ignored) {
        }
        if (main.lifecycleOps.isServiceBound) {
            try {
                main.unbindService(main.lifecycleOps.serviceConnection);
            } catch (RuntimeException ignored) {
            }
            main.lifecycleOps.isServiceBound = false;
        }
    }

    static void requestNotificationPermission(MainActivity main, Runnable onResult) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            if (onResult != null) onResult.run();
            return;
        }
        main.lifecycleOps.notificationPermissionContinuation = onResult;
        main.lifecycleOps.notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
    }
}
