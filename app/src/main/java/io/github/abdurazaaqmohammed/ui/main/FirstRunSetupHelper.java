package io.github.abdurazaaqmohammed.ui.main;

import android.content.SharedPreferences;
import android.os.Environment;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.File;
import java.lang.ref.WeakReference;
import java.text.DateFormat;
import java.util.Date;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.feature.files.MainSettingsActivity;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.editor.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.SettingsAutoBackupManager;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Handles the first-run flow on fresh installs once storage permission is granted:
 * asks whether to use the default or a custom external MP Manager folder, searches for
 * an existing automatic backup (chosen folder first, falling back to default), and
 * offers to restore the previous preferences.
 */
public final class FirstRunSetupHelper {

    private static boolean flowActive;
    private static WeakReference<MainActivity> activeActivity;
    private static AlertDialog activeDialog;
    private static FilePickerDialog activePicker;
    private static boolean selectedUnifiedLayout = true;
    private static boolean layoutExplicitlyChanged;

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
        selectedUnifiedLayout = PreferenceManager.getDefaultSharedPreferences(activity)
                .getBoolean(MainSettingsActivity.PREF_UNIFIED_LAYOUT, true);
        layoutExplicitlyChanged = false;
        showFolderChoiceDialog(activity);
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
        try {
            if (activePicker != null) {
                activePicker.dismiss();
            }
        } catch (Exception ignored) {
        }
        activePicker = null;
    }

    private static void clearState() {
        activeDialog = null;
        activePicker = null;
        activeActivity = null;
        flowActive = false;
        selectedUnifiedLayout = true;
        layoutExplicitlyChanged = false;
    }

    private static boolean isAlive(MainActivity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private static boolean isCurrentHostAlive(MainActivity activity) {
        return isAlive(activity) && flowActive
                && activeActivity != null && activeActivity.get() == activity;
    }

    private static void showFolderChoiceDialog(MainActivity activity) {
        if (!isCurrentHostAlive(activity)) return;
        dismissActiveDialog();
        String defaultDir = UiPrefs.defaultAppDir();
        View content = LayoutInflater.from(activity).inflate(R.layout.dialog_first_run_setup, null);
        TextView folderMessage = content.findViewById(R.id.firstRunFolderMessage);
        MaterialButtonToggleGroup toggleGroup = content.findViewById(R.id.firstRunLayoutToggleGroup);
        TextView layoutDesc = content.findViewById(R.id.firstRunLayoutDescription);

        folderMessage.setText(activity.getString(R.string.first_run_folder_message, defaultDir));
        toggleGroup.check(selectedUnifiedLayout
                ? R.id.firstRunLayoutUnifiedButton
                : R.id.firstRunLayoutTabsButton);
        layoutDesc.setText(selectedUnifiedLayout
                ? R.string.first_run_settings_layout_unified_desc
                : R.string.first_run_settings_layout_tabs_desc);
        toggleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            boolean nextUnified = checkedId == R.id.firstRunLayoutUnifiedButton;
            if (nextUnified != selectedUnifiedLayout) {
                selectedUnifiedLayout = nextUnified;
                layoutExplicitlyChanged = true;
            }
            layoutDesc.setText(selectedUnifiedLayout
                    ? R.string.first_run_settings_layout_unified_desc
                    : R.string.first_run_settings_layout_tabs_desc);
        });

        activeDialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.first_run_folder_title)
                .setView(content)
                .setCancelable(false)
                .setPositiveButton(R.string.first_run_choose_folder, (d, w) -> {
                    persistSelectedLayout(activity);
                    showCustomFolderPicker(activity);
                })
                .setNegativeButton(R.string.first_run_keep_default, (d, w) -> {
                    persistSelectedLayout(activity);
                    checkForBackupAndPrompt(activity, defaultDir, false);
                })
                .show();
    }

    private static void persistSelectedLayout(MainActivity activity) {
        PreferenceManager.getDefaultSharedPreferences(activity)
                .edit()
                .putBoolean(MainSettingsActivity.PREF_UNIFIED_LAYOUT, selectedUnifiedLayout)
                .apply();
    }

    private static void showCustomFolderPicker(MainActivity activity) {
        if (!isCurrentHostAlive(activity)) return;
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.restoreLastPath = false;
        props.preferenceKey = "first_run_app_path";

        FilePickerDialog picker = new FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.first_run_folder_title));
        activePicker = picker;
        picker.setDialogSelectionListener(files -> {
            activePicker = null;
            if (!isCurrentHostAlive(activity)) return;
            if (files != null && files.length > 0 && files[0] != null && !files[0].trim().isEmpty()) {
                String chosen = files[0].trim();
                PreferenceManager.getDefaultSharedPreferences(activity)
                        .edit()
                        .putString("app_path_dir", chosen)
                        .apply();
                checkForBackupAndPrompt(activity, chosen, true);
            } else {
                showFolderChoiceDialog(activity);
            }
        });
        picker.setOnCancelListener(() -> {
            activePicker = null;
            if (isCurrentHostAlive(activity)) {
                showFolderChoiceDialog(activity);
            }
        });
        picker.show();
    }

    private static void checkForBackupAndPrompt(MainActivity activity, String selectedDir, boolean customFolderChosen) {
        AppExecutors.io().execute(() -> {
            File primary = new File(new File(selectedDir), SettingsBackupHelper.AUTO_BACKUP_FILENAME);
            SettingsBackupHelper.BackupMetadata found = SettingsBackupHelper.inspectBackupFile(primary);
            boolean fromFallbackDefault = false;
            if (found == null && customFolderChosen) {
                File fallback = SettingsAutoBackupManager.getDefaultAutoBackupFile();
                if (!samePath(primary, fallback)) {
                    found = SettingsBackupHelper.inspectBackupFile(fallback);
                    fromFallbackDefault = found != null;
                }
            }

            final SettingsBackupHelper.BackupMetadata resolved = found;
            final boolean usedFallback = fromFallbackDefault;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!isCurrentHostAlive(activity)) return;
                if (resolved == null) {
                    SettingsAutoBackupManager.markFirstRunHandled(activity, false);
                    clearState();
                    if (customFolderChosen) {
                        SettingsAutoBackupManager.onAppPathDirChanged(activity);
                    }
                    return;
                }
                showRestoreDialog(activity, resolved, selectedDir, customFolderChosen, usedFallback);
            });
        });
    }

    private static void showRestoreDialog(MainActivity activity,
                                          SettingsBackupHelper.BackupMetadata meta,
                                          String selectedDir,
                                          boolean customFolderChosen,
                                          boolean fromFallbackDefault) {
        if (!isCurrentHostAlive(activity)) return;
        dismissActiveDialog();
        String formattedTime = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(new Date(meta.timestamp));
        String message = activity.getString(R.string.first_run_restore_message,
                meta.file.getAbsolutePath(), formattedTime);

        activeDialog = new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.first_run_restore_title)
                .setMessage(message)
                .setCancelable(false)
                .setPositiveButton(R.string.first_run_restore_action, (d, w) ->
                        applyRestore(activity, meta, selectedDir, customFolderChosen, fromFallbackDefault))
                .setNegativeButton(R.string.first_run_skip_action, (d, w) -> {
                    SettingsAutoBackupManager.markFirstRunHandled(activity, true);
                    clearState();
                })
                .show();
    }

    private static void applyRestore(MainActivity activity,
                                     SettingsBackupHelper.BackupMetadata meta,
                                     String selectedDir,
                                     boolean customFolderChosen,
                                     boolean fromFallbackDefault) {
        final boolean chosenUnified = selectedUnifiedLayout;
        final boolean keepChosenLayout = layoutExplicitlyChanged;
        AppExecutors.io().execute(() -> {
            try {
                String locales = SettingsBackupHelper.importFromFileReturningLocales(activity, meta.file);
                SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(activity);
                boolean writeCustomDir = customFolderChosen && selectedDir != null && !selectedDir.trim().isEmpty();
                boolean writeLayout = keepChosenLayout || !sp.contains(MainSettingsActivity.PREF_UNIFIED_LAYOUT);
                if (writeCustomDir || writeLayout) {
                    SettingsAutoBackupManager.beginSuppress();
                    try {
                        SharedPreferences.Editor editor = sp.edit();
                        if (writeCustomDir) editor.putString("app_path_dir", selectedDir.trim());
                        if (writeLayout) editor.putBoolean(MainSettingsActivity.PREF_UNIFIED_LAYOUT, chosenUnified);
                        editor.commit();
                    } finally {
                        SettingsAutoBackupManager.endSuppress();
                    }
                }
                SettingsAutoBackupManager.markFirstRunHandled(activity, false);
                if (fromFallbackDefault && customFolderChosen) {
                    SettingsAutoBackupManager.onAppPathDirChanged(activity);
                } else {
                    SettingsAutoBackupManager.syncBaselineFromCurrent(activity);
                }

                AppExecutors.runOnUiIfAlive(activity, () -> {
                    clearState();
                    Extensions.showMessage(activity, activity.getString(R.string.settings_imported));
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
                    Extensions.showMessage(activity,
                            activity.getString(R.string.import_settings_failed) + ": " + e.getMessage());
                });
            }
        });
    }

    private static boolean samePath(File a, File b) {
        try {
            return a.getCanonicalPath().equals(b.getCanonicalPath());
        } catch (Exception ignored) {
            return a.getAbsolutePath().equals(b.getAbsolutePath());
        }
    }
}
