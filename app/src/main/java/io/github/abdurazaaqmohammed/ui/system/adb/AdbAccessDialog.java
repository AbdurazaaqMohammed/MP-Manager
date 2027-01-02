package io.github.abdurazaaqmohammed.ui.system.adb;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.adb.AdbLink;
import io.github.abdurazaaqmohammed.privilege.api.AdbAccess;
import io.github.abdurazaaqmohammed.privilege.api.AdbDiagnostics;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Status, pairing and retry for the built-in ADB connection. */
public final class AdbAccessDialog {

    private static final int PERMISSION_CODE = 7311;

    private AdbAccessDialog() {
    }

    /**
     * @param onConnected runs once on the main thread after a connection, or null
     */
    public static void show(Activity activity, @Nullable Runnable onConnected) {
        View root = BaseDialog.inflate(activity, R.layout.dialog_adb_access);
        TextView status = root.findViewById(R.id.adbStatus);
        boolean supported = AdbAccess.supported();

        AlertDialog dialog = BaseDialog.builder(activity)
                .setTitle(R.string.adb_title)
                .setView(root)
                .setPositiveButton(supported ? R.string.tool_retry : android.R.string.ok, null)
                .setNegativeButton(R.string.close, null)
                .create();

        View pairing = root.findViewById(R.id.adbPairing);
        LinearLayout paired = root.findViewById(R.id.adbPaired);
        LinearLayout developer = root.findViewById(R.id.adbStep1);
        LinearLayout wireless = root.findViewById(R.id.adbStep2);
        LinearLayout pair = root.findViewById(R.id.adbStep3);
        // A paired device needs no developer setup again, only the switch.
        new AdbSetupSteps(root, AdbAccess.state() == AdbLink.State.DISCONNECTED ? 1 : 0);

        addButton(developer, R.string.adb_open_about_phone, () -> openAboutPhone(activity));
        addButton(wireless, R.string.adb_open_developer_options, () -> openDeveloperOptions(activity));
        // True while the user still has to allow notifications.
        boolean[] waiting = {false};
        boolean[] openAfter = {false};
        Runnable sendNotification = () -> {
            waiting[0] = false;
            AdbPairingReceiver.notifyWaiting(activity);
            if (openAfter[0]) openDeveloperOptions(activity);
        };
        addButton(pair, R.string.adb_pair_notification, () -> {
            boolean askedBefore = openAfter[0];
            openAfter[0] = true;
            if (requestPermissions(activity) && notificationsEnabled(activity)) {
                sendNotification.run();
                return;
            }
            waiting[0] = true;
            status.setText(R.string.adb_notification_denied);
            status.getParent().requestChildFocus(status, status);
            // The system asks only a few times; after that only Settings can allow it.
            if (askedBefore) openNotificationSettings(activity);
        });
        LinearLayout manual = new LinearLayout(pair.getContext());
        manual.setOrientation(LinearLayout.VERTICAL);
        manual.setVisibility(View.GONE);
        addButton(pair, R.string.adb_pair_manual, () -> manual.setVisibility(View.VISIBLE));
        pair.addView(manual);
        TextInputLayout code = field(manual, R.string.adb_pair_code);
        TextInputLayout port = field(manual, R.string.adb_pair_port);
        addButton(manual, R.string.adb_pair_action, () -> {
            requestPermissions(activity);
            String digits = text(code);
            if (digits.length() != 6) {
                code.setError(activity.getString(R.string.adb_pair_code));
                return;
            }
            code.setError(null);
            int number = parsePort(text(port));
            AppExecutors.io().execute(() -> AdbAccess.pair(number, digits));
        });
        addButton(paired, R.string.adb_disconnect,
                () -> AppExecutors.io().execute(AdbAccess::disconnect));
        addButton(paired, R.string.adb_forget,
                () -> AppExecutors.io().execute(AdbAccess::forget));

        MaterialButton keep = addButton((LinearLayout) paired.getParent(), R.string.adb_keep_on, () -> { });

        addButton((LinearLayout) paired.getParent(), R.string.adb_check, () -> showReport(activity));

        boolean[] notified = {AdbAccess.connected()};
        Runnable render = () -> {
            AdbLink.State state = AdbAccess.state();
            String readError = AdbAccess.readError();
            if (state == AdbLink.State.CONNECTED && readError != null) {
                status.setText(activity.getString(R.string.adb_read_failed, readError));
            } else {
                status.setText(statusText(state, AdbAccess.failure()));
            }
            boolean connected = state == AdbLink.State.CONNECTED;
            pairing.setVisibility(supported && !connected ? View.VISIBLE : View.GONE);
            paired.setVisibility(connected ? View.VISIBLE : View.GONE);
            boolean keeping = AdbAccess.keepsWirelessOn();
            keep.setText(keeping ? R.string.adb_keep_off : R.string.adb_keep_on);
            keep.setVisibility(connected || keeping ? View.VISIBLE : View.GONE);
            View retry = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (retry != null && supported) retry.setEnabled(state != AdbLink.State.CONNECTING);
            if (connected && !notified[0]) {
                notified[0] = true;
                if (onConnected != null) {
                    dialog.dismiss();
                    onConnected.run();
                }
            }
        };
        keep.setOnClickListener(v -> AppExecutors.io().execute(() -> {
            boolean done = AdbAccess.setKeepWirelessOn(!AdbAccess.keepsWirelessOn());
            AppExecutors.runOnUiIfAlive(activity, () -> {
                render.run();
                if (!done) status.setText(R.string.adb_keep_failed);
            });
        }));
        AdbLink.Listener listener = state -> AppExecutors.runOnUiIfAlive(activity, render);
        AdbAccess.addListener(listener);
        dialog.setOnDismissListener(d -> AdbAccess.removeListener(listener));
        dialog.show();
        DialogUtil.applyAppFont(dialog);
        // Send the notification as soon as the user returns from allowing it.
        root.getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
            if (focused && waiting[0] && notificationsEnabled(activity)) sendNotification.run();
        });
        if (supported) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                requestPermissions(activity);
                AppExecutors.io().execute(() -> {
                    boolean reread = AdbAccess.readError() != null;
                    boolean connected = AdbAccess.retry();
                    // The state may be unchanged; redraw so the failure reason is current.
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        render.run();
                        if (connected && reread && onConnected != null) {
                            dialog.dismiss();
                            onConnected.run();
                        }
                    });
                });
            });
        }
        render.run();
        // Pairing needs the notification, so ask for it and post it at once.
        AdbLink.State first = AdbAccess.state();
        if (first == AdbLink.State.NOT_PAIRED || first == AdbLink.State.PAIRING_REQUIRED) {
            if (requestPermissions(activity) && notificationsEnabled(activity)) {
                sendNotification.run();
            } else {
                waiting[0] = true;
            }
        }
        // A paired device may only need the switch turned on again.
        AdbAccess.reconnectAsync();
    }

    @StringRes
    private static int statusText(AdbLink.State state, AdbLink.Failure failure) {
        if (failure == AdbLink.Failure.SERVICE_NOT_FOUND) return R.string.adb_failure_not_found;
        if (failure == AdbLink.Failure.PAIRING_FAILED) return R.string.adb_failure_pairing;
        if (failure == AdbLink.Failure.CONNECTION_FAILED) return R.string.adb_failure_connection;
        switch (state) {
            case CONNECTED:
                return R.string.adb_state_connected;
            case CONNECTING:
                return R.string.adb_state_connecting;
            case DISCONNECTED:
                return R.string.adb_state_disconnected;
            case UNSUPPORTED:
                return R.string.adb_unsupported;
            default:
                return R.string.adb_state_pairing_required;
        }
    }

    private static MaterialButton addButton(LinearLayout parent, @StringRes int label,
                                            Runnable action) {
        MaterialButton button = UiButtons.create(parent.getContext(), label, UiButtons.Variant.TONAL);
        button.setOnClickListener(v -> action.run());
        parent.addView(button, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return button;
    }

    private static TextInputLayout field(LinearLayout parent, @StringRes int label) {
        TextInputLayout layout = MpFields.outlinedText(parent.getContext(),
                parent.getContext().getText(label), null, false);
        EditText input = layout.getEditText();
        if (input != null) input.setInputType(InputType.TYPE_CLASS_NUMBER);
        parent.addView(layout);
        return layout;
    }

    private static String text(TextInputLayout layout) {
        EditText input = layout.getEditText();
        return input == null ? "" : input.getText().toString().trim();
    }

    private static int parsePort(String value) {
        try {
            int port = Integer.parseInt(value);
            return port > 0 && port <= 65535 ? port : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Returns false while notifications are not allowed yet. */
    private static boolean requestPermissions(Activity activity) {
        boolean localNetwork = Build.VERSION.SDK_INT < 37 || activity.checkSelfPermission(
                "android.permission.ACCESS_LOCAL_NETWORK") == PackageManager.PERMISSION_GRANTED;
        boolean notifications = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (!localNetwork || !notifications)) {
            activity.requestPermissions(Build.VERSION.SDK_INT >= 37
                    ? new String[]{"android.permission.ACCESS_LOCAL_NETWORK",
                    Manifest.permission.POST_NOTIFICATIONS}
                    : new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERMISSION_CODE);
        }
        return notifications;
    }

    private static void showReport(Activity activity) {
        AppExecutors.io().execute(() -> {
            String report = AdbDiagnostics.report(activity);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                TextView text = new TextView(activity);
                text.setText(report);
                text.setTextIsSelectable(true);
                int pad = activity.getResources().getDimensionPixelSize(R.dimen.mp_space_lg);
                text.setPadding(pad, pad, pad, pad);
                ScrollView scroll = new ScrollView(activity);
                scroll.addView(text);
                AlertDialog shown = BaseDialog.builder(activity)
                        .setTitle(R.string.adb_check)
                        .setView(scroll)
                        .setPositiveButton(android.R.string.copy, (d, w) -> activity
                                .getSystemService(ClipboardManager.class)
                                .setPrimaryClip(ClipData.newPlainText("ADB report", report)))
                        .setNegativeButton(R.string.close, null)
                        .show();
                DialogUtil.applyAppFont(shown);
            });
        });
    }

    private static boolean notificationsEnabled(Activity activity) {
        return activity.getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    private static void openNotificationSettings(Activity activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        activity.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName()));
    }

    private static void openAboutPhone(Activity activity) {
        try {
            activity.startActivity(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS));
        } catch (Exception unavailable) {
            activity.startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private static void openDeveloperOptions(Activity activity) {
        // Its own task, so reopening the app does not land on a Settings page.
        try {
            activity.startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception unavailable) {
            activity.startActivity(new Intent(Settings.ACTION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }
}
