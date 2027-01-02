package io.github.abdurazaaqmohammed.ui.main;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.codehasan.colorpicker.services.ColorPickerService;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;



import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.IBinder;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;




import java.io.File;


public final class MainLifecycleOps {
    private final MainActivity main;

    MainLifecycleOps(MainActivity activity) {
        this.main = activity;
        notificationPermissionLauncher =
                main.registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                    Runnable continuation = notificationPermissionContinuation;
                    notificationPermissionContinuation = null;
                    if (continuation != null) continuation.run();
                });
        colorPickerLauncher = main.registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() == main.RESULT_OK) {
                Intent serviceIntent = new Intent(main, ColorPickerService.class)
                .putExtra(ColorPickerService.EXTRA_RESULT_CODE, result.getResultCode())
                .putExtra(ColorPickerService.EXTRA_RESULT_DATA, result.getData());
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) main.startForegroundService(serviceIntent);
                else main.startService(serviceIntent);
            } else {
                MpFeedback.show(main, main.rss.getString(R.string.screen_capture_permission_needed_for_color_picker), main.findViewById(R.id.bottomBar));
            }});
    }

    Runnable notificationPermissionContinuation;

    final ActivityResultLauncher<String> notificationPermissionLauncher;

    boolean isServiceBound = false;

    final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            isServiceBound = true;
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            // Keep the binding flag until unbindService runs.
        }
    };

    final ActivityResultLauncher<Intent> colorPickerLauncher;

    public void offerOuterUpdate(File zipFile, boolean pane1) {
        try {
            main.apkResults.offerOuterUpdate(zipFile, pane1);
        } catch (Exception ignored) {
        }
    }
}
