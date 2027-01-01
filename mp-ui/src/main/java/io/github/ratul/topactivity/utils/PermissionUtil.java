package io.github.ratul.topactivity.utils;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import io.github.abdurazaaqmohammed.privilege.internal.RootPermissionHelper;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.ratul.topactivity.extensions.ActivityExtensions;

public class PermissionUtil {
    @FunctionalInterface
    public interface NotificationPermissionRequest {
        void request(Runnable onResult);
    }

    public static boolean requestMissingPermissions(AppCompatActivity c, NotificationPermissionRequest notificationPermissionRequest) {
        boolean needsOverlay = DatabaseUtil.getServiceMode().equals("0") && !ActivityExtensions.isSystemOverlayGranted(c);

        List<Request> requests = new ArrayList<>();
        if (!ActivityExtensions.isUsageStatsGranted(c)) {
            requests.add(onDone -> requestUsageStatsPermission(c, onDone));
        }
        if (needsOverlay) {
            requests.add(onDone -> requestSystemOverlayPermission(c, onDone));
        }
        if (!ActivityExtensions.isNotificationGranted(c)) {
            requests.add(notificationPermissionRequest::request);
        }
        if (ActivityExtensions.isAccessibilityNotStarted()) {
            requests.add(onDone -> requestAccessibilityPermission(c, onDone));
        }

        if (requests.isEmpty()) return true;
        runSequentially(requests, 0);
        return false;
    }

    private interface Request {
        void show(Runnable onDone);
    }

    private static void runSequentially(List<Request> requests, int index) {
        if (index >= requests.size()) return;
        requests.get(index).show(() -> runSequentially(requests, index + 1));
    }

    public static void requestSystemOverlayPermission(AppCompatActivity c) {
        requestSystemOverlayPermission(c, null);
    }

    public static void requestSystemOverlayPermission(AppCompatActivity c, Runnable onDismiss) {
        showPermissionDialog(
                R.string.system_overlay_title,
                String.format(c.getString(R.string.system_overlay_description), c.getString(R.string.app_name)),
                () -> {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                            .setData(Uri.parse("package:" + c.getPackageName()));
                    c.startActivity(intent);
                }, onDismiss, c
        );
    }

    public static void requestAccessibilityPermission(AppCompatActivity c) {
        requestAccessibilityPermission(c, null);
    }

    public static void requestAccessibilityPermission(AppCompatActivity c, Runnable onDismiss) {
        showPermissionDialog(
                R.string.accessibility_permission_title,
                String.format(c.getString(R.string.accessibility_permission_description), c.getString(R.string.app_name)),
                () -> c.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)), onDismiss, c
        );
    }

    public static void requestUsageStatsPermission(AppCompatActivity c) {
        requestUsageStatsPermission(c, null);
    }

    public static void requestUsageStatsPermission(AppCompatActivity c, Runnable onDismiss) {
        showPermissionDialog(
                R.string.usage_access_title,
                String.format(c.getString(R.string.usage_access_description), c.getString(R.string.app_name)),
                () -> c.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)), onDismiss, c
        );
    }

    /** Root/shizuku grant first, then the settings-screen fallback. Moved from privilege.internal.RootPermissionHelper. */
    public static boolean ensureUsageAccess(AppCompatActivity activity) {
        if (RootPermissionHelper.hasUsageAccess(activity)) return true;
        if (RootPermissionHelper.grantUsageAccessViaRoot(activity) && RootPermissionHelper.hasUsageAccess(activity)) return true;
        try {
            requestUsageStatsPermission(activity);
        } catch (Exception ignored) {
        }
        return false;
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    // shortcut: local copy of DialogUtil.applyAppFont. This package must not
    // import the ui layer. Upgrade path: move this helper to a ui package.
    private static void applyDialogChrome(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL));
    }

    public static void showPermissionDialog(@StringRes int titleRes, String message, Runnable onSettings, Runnable onDismiss, Context c) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(c)
                .setTitle(titleRes)
                .setMessage(message)
                .setPositiveButton(R.string.settings, (dialog, which) -> {
                    dialog.dismiss();
                    onSettings.run();
                })
                .setNeutralButton(android.R.string.cancel, (dialog, which) -> dialog.dismiss());
        if (onDismiss != null) {
            builder.setOnDismissListener(dialog -> onDismiss.run());
        }
        applyDialogChrome(DialogUtil.showStyled(builder));
    }

}
