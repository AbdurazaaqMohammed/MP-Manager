package io.github.abdurazaaqmohammed.ui.main;

import androidx.appcompat.app.AlertDialog;

import java.io.File;
import java.lang.ref.WeakReference;
import java.text.DateFormat;
import java.util.Date;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.SettingsAutoBackupManager;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;

/**
 * Handles the first-run flow on fresh installs once storage permission is granted:
 * silently checks the default external MP Manager folder for an existing automatic
 * preferences backup and, only when one is found, offers to restore it. There is
 * no folder-choice prompt; when nothing is found the flow simply completes, which
 * also releases the gate that holds automatic backups during first run.
 */
public final class FirstRunSetupHelper {

    private static boolean flowActive;
    private static WeakReference<MainActivity> activeActivity;
    private static AlertDialog activeDialog;

    private FirstRunSetupHelper() {
    }

    public static void maybeRun(MainActivity activity) {
        if (!isAlive(activity)) return;
        if (!SettingsAutoBackupManager.shouldRunFirstStartFlow(activity)) return;

        if (flowActive) {
            if (activeActivity != null && activeActivity.get() == activity) {
                return;
            }
            dismissActiveDialog();
        }

        flowActive = true;
        activeActivity = new WeakReference<>(activity);
        checkForBackupAndPrompt(activity);
    }

    public static boolean isFlowActive() {
        return flowActive;
    }

    public static void onHostDestroyed(MainActivity activity) {
        if (activeActivity != null && activeActivity.get() == activity) {
            dismissActiveDialog();
            clearState();
        }
    }

    private static void dismissActiveDialog() {
        try {
            if (activeDialog != null && activeDialog.isShowing()) {
                activeDialog.dismiss();
            }
        } catch (Exception ignored) {
        }
        activeDialog = null;
    }

    private static void clearState() {
        activeDialog = null;
        activeActivity = null;
        flowActive = false;
    }

    private static boolean isAlive(MainActivity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private static boolean isCurrentHostAlive(MainActivity activity) {
        return isAlive(activity) && flowActive
                && activeActivity != null && activeActivity.get() == activity;
    }

    private static void checkForBackupAndPrompt(MainActivity activity) {
        AppExecutors.io().execute(() -> {
            File primary = SettingsAutoBackupManager.getDefaultAutoBackupFile();
            final SettingsBackupHelper.BackupMetadata found =
                    SettingsBackupHelper.inspectBackupFile(primary);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!isCurrentHostAlive(activity)) return;
                if (found == null) {
                    SettingsAutoBackupManager.markFirstRunHandled(activity, false);
                    clearState();
                    return;
                }
                showRestoreDialog(activity, found);
            });
        });
    }

    private static void showRestoreDialog(MainActivity activity,
                                          SettingsBackupHelper.BackupMetadata meta) {
        if (!isCurrentHostAlive(activity)) return;
        dismissActiveDialog();
        String formattedTime = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(new Date(meta.timestamp));
        String message = activity.getString(R.string.first_run_restore_message,
                meta.file.getAbsolutePath(), formattedTime);

        activeDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.first_run_restore_title)
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton(R.string.first_run_restore_action, (d, w) ->
                        applyRestore(activity, meta))
                .setNegativeButton(R.string.first_run_skip_action, (d, w) -> {
                    SettingsAutoBackupManager.markFirstRunHandled(activity, true);
                    clearState();
                }));
    }

    private static void applyRestore(MainActivity activity,
                                     SettingsBackupHelper.BackupMetadata meta) {
        AppExecutors.io().execute(() -> {
            try {
                SettingsAutoBackupManager.beginSuppress();
                final String locales;
                try {
                    locales = SettingsBackupHelper.importFromFileReturningLocales(activity, meta.file);
                    SettingsAutoBackupManager.markFirstRunHandled(activity, false);
                    SettingsAutoBackupManager.syncBaselineFromCurrent(activity);
                } finally {
                    SettingsAutoBackupManager.endSuppress();
                }
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    clearState();
                    MpFeedback.show(activity, activity.getString(R.string.settings_imported), null);
                    ThemeRegistry.reload(activity);
                    AppFont.invalidate();
                    boolean localeChanged = SettingsBackupHelper.applyAppLocalesIfNeeded(locales);
                    if (!localeChanged && isAlive(activity)) {
                        activity.recreate();
                    }
                });
            } catch (Exception e) {
                SettingsAutoBackupManager.markFirstRunHandled(activity, true);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    clearState();
                    MpFeedback.show(activity,
                            activity.getString(R.string.import_settings_failed) + ": " + e.getMessage(), null);
                });
            }
        });
    }
}
