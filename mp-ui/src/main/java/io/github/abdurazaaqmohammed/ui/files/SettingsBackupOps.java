package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.ui.files.BottomBarButtonPickerDialog;
import io.github.abdurazaaqmohammed.ui.files.SettingsPrefDialogHelper;
import io.github.abdurazaaqmohammed.ui.files.SettingsExtraPacksHelper;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.files.CacheCleanupRules;
import io.github.abdurazaaqmohammed.domain.files.OverflowMode;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.privilege.internal.InstallerConfig;
import io.github.abdurazaaqmohammed.i18n.LanguagePacks;
import io.github.abdurazaaqmohammed.ui.files.BottomBarButtonCatalog;
import io.github.abdurazaaqmohammed.ui.files.BottomBarButtonCatalog.BarScope;
import io.github.abdurazaaqmohammed.ui.files.BottomBarShortcutCatalog;
import io.github.abdurazaaqmohammed.feature.files.SettingsHost;
import io.github.abdurazaaqmohammed.ui.system.DeadManProtectedRulesDialog;
import io.github.abdurazaaqmohammed.plugins.ext.ExtensionRegistry;
import io.github.abdurazaaqmohammed.plugins.ext.SettingAction;
import io.github.abdurazaaqmohammed.plugins.ext.SettingToggle;
import io.github.abdurazaaqmohammed.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginTrust;
import io.github.abdurazaaqmohammed.plugins.themes.ThemePacks;
import io.github.abdurazaaqmohammed.privilege.api.DeadManProtectionManager;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.icon.FileIconArt;
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ExternalSettingLauncher;
import io.github.abdurazaaqmohammed.ui.common.theme.LauncherIconChoices;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeEditorDialog;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.UIHelper;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import androidx.annotation.Nullable;
import io.github.abdurazaaqmohammed.ui.common.util.ConfirmingSwitch;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.files.FileMenuCustomizer;
import io.github.abdurazaaqmohammed.ui.files.FileMenuOrder;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.files.PaneHighlightView;
import io.github.abdurazaaqmohammed.ui.files.settings.MainSettingsActivity;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.ui.common.util.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.CloudBackupParser;
import io.github.abdurazaaqmohammed.ui.editor.EditorTasks;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.util.misc.CloudBackupTrigger;
import io.github.abdurazaaqmohammed.util.misc.SettingsAutoBackupManager;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.ui.system.UpdateUtil;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.FileInputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import net.lingala.zip4j.model.enums.CompressionLevel;

import rikka.shizuku.Shizuku;
import io.github.abdurazaaqmohammed.domain.settings.LocaleTagRules;
import io.github.abdurazaaqmohammed.domain.settings.BarCardRules;
import io.github.abdurazaaqmohammed.domain.settings.AppearancePrefRules;
import io.github.abdurazaaqmohammed.domain.settings.BehaviorPageRules;
import io.github.abdurazaaqmohammed.domain.settings.BehaviorPageRules.DisplayMode;
import io.github.abdurazaaqmohammed.domain.settings.BehaviorPageRules.InstallInfoMode;
import io.github.abdurazaaqmohammed.domain.settings.BehaviorPageRules.MenuSide;
import io.github.abdurazaaqmohammed.domain.settings.AccessVisibilityRules;
import io.github.abdurazaaqmohammed.domain.settings.BackupIntervalRules;
import io.github.abdurazaaqmohammed.domain.settings.FontFolderSettingsRules;
import io.github.abdurazaaqmohammed.domain.settings.OtherPageRules;
import io.github.abdurazaaqmohammed.domain.settings.SettingsOptionsRules;

/** Cloud backup-now operations (pass 3). */
final class SettingsBackupOps {

    private SettingsBackupOps() {
    }

    static void performCloudBackupNow(SettingsController shell, BaseActivity activity, View button) {
        List<NetworkProfile> profiles = RemoteCloudBackupHelper.loadProfiles(activity);
        if (profiles.isEmpty()) {
            shell.performBmgrCloudBackupNow(button);
            return;
        }
        String[] options = new String[]{
                activity.getString(R.string.cloud_backup_now),
                activity.getString(R.string.cloud_backup_upload_remote),
                activity.getString(R.string.cloud_backup_restore_remote)
        };
        SettingsPrefDialogHelper.buildItemsDialog(activity,
                R.string.cloud_backup_now, options, (d, which) -> {
                    if (which == 0) {
                        shell.performBmgrCloudBackupNow(button);
                    } else {
                        shell.showRemoteCloudProfilePicker(profiles, which == 1);
                    }
                });
    }

    static void showRemoteCloudProfilePicker(SettingsController shell, BaseActivity activity, List<NetworkProfile> profiles, boolean upload) {
        String[] names = new String[profiles.size()];
        for (int i = 0; i < profiles.size(); i++) {
            NetworkProfile p = profiles.get(i);
            names[i] = p.name + " (" + p.protocol + ")";
        }
        SettingsPrefDialogHelper.buildItemsDialog(activity,
                upload ? R.string.cloud_backup_upload_title : R.string.cloud_backup_restore_title,
                names, (d, idx) -> {
                    NetworkProfile chosen = profiles.get(idx);
                    if (upload) {
                        shell.startRemoteCloudBackup(chosen, true);
                    } else {
                        // Restore replaces every preference. A profile tap
                        // must never do that without explicit confirmation,
                        // unlike the deliberate local file pick below.
                        SettingsPrefDialogHelper.buildConfirmDialog(activity,
                                activity.getString(R.string.cloud_backup_restore_title),
                                activity.getString(R.string.cloud_backup_restore_confirm),
                                activity.getString(android.R.string.ok),
                                () -> shell.startRemoteCloudBackup(chosen, false));
                    }
                });
    }

    static void startRemoteCloudBackup(SettingsController shell, BaseActivity activity, NetworkProfile chosen, boolean upload) {
        if (!shell.cloudBackupInFlight.compareAndSet(false, true)) return;
        AppExecutors.io().execute(() -> {
            try {
                if (upload) {
                    RemoteCloudBackupHelper.backupToProfile(
                            activity, chosen, RemoteCloudBackupHelper.DEFAULT_REMOTE_FILENAME);
                    shell.cloudBackupInFlight.set(false);
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            MpFeedback.show(activity,
                                    activity.getString(R.string.cloud_backup_now_success), null));
                } else {
                    String restoredLocales = RemoteCloudBackupHelper.restoreFromProfile(
                            activity, chosen, RemoteCloudBackupHelper.DEFAULT_REMOTE_FILENAME);
                    SettingsAutoBackupManager.onAppPathDirChanged(activity);
                    shell.cloudBackupInFlight.set(false);
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        MpFeedback.show(activity, activity.getString(R.string.settings_imported), null);
                        shell.updateAutoBackupPathText();
                        shell.refreshTheme();
                        AppFont.invalidate();
                        shell.refreshFileLists();
                        shell.refreshSidebar();
                        if (shell.refreshBottomBarsUi != null) shell.refreshBottomBarsUi.run();
                        boolean localeChanged = SettingsBackupHelper.applyAppLocalesIfNeeded(restoredLocales);
                        if (!localeChanged) {
                            if (shell.host != null && shell.host != activity && shell.host.uiAlive()) {
                                shell.host.recreate();
                            }
                            activity.recreate();
                        }
                    });
                }
            } catch (Throwable t) {
                shell.cloudBackupInFlight.set(false);
                String msg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                AppExecutors.runOnUiIfAlive(activity, () ->
                        MpFeedback.show(activity,
                                activity.getString(R.string.cloud_backup_now_failed, msg), null));
            }
        });
    }

    static void performBmgrCloudBackupNow(SettingsController shell, BaseActivity activity, View button) {
        if (!shell.cloudBackupInFlight.compareAndSet(false, true)) return;
        button.setEnabled(false);
        if (button instanceof TextView) {
            ((TextView) button).setText(R.string.cloud_backup_now_running);
        }
        AppExecutors.io().execute(() -> {
            CloudBackupParser.Outcome outcome;
            try {
                outcome = CloudBackupTrigger.triggerNow(activity);
            } catch (Throwable t) {
                outcome = new CloudBackupParser.Outcome(CloudBackupParser.Status.FAILED, t.getMessage());
            } finally {
                shell.cloudBackupInFlight.set(false);
            }
            final CloudBackupParser.Outcome finalOutcome = outcome;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                button.setEnabled(true);
                if (button instanceof TextView) {
                    ((TextView) button).setText(R.string.cloud_backup_now);
                }
                if (finalOutcome == null) return;
                switch (finalOutcome.status) {
                    case SUCCESS:
                        MpFeedback.show(activity, activity.getString(R.string.cloud_backup_now_success), null);
                        break;
                    case NO_PRIVILEGE:
                        shell.showCloudBackupSettingsPrompt(R.string.cloud_backup_now_no_privilege);
                        break;
                    case BACKUP_DISABLED:
                        shell.showCloudBackupSettingsPrompt(R.string.cloud_backup_now_disabled);
                        break;
                    case TRANSPORT_REJECTED:
                        MpFeedback.show(activity, activity.getString(R.string.cloud_backup_now_rejected), null);
                        break;
                    case QUOTA_EXCEEDED:
                        MpFeedback.show(activity, activity.getString(R.string.cloud_backup_now_quota), null);
                        break;
                    case TRANSPORT_ERROR:
                    case NOT_ALLOWED:
                    case FAILED:
                    default:
                        String detail = finalOutcome.detail.isEmpty()
                                ? finalOutcome.status.name()
                                : finalOutcome.detail;
                        MpFeedback.show(activity,
                                activity.getString(R.string.cloud_backup_now_failed, detail), null);
                        break;
                }
            });
        });
    }

    static void showCloudBackupSettingsPrompt(SettingsController shell, BaseActivity activity, int messageRes) {
        DialogUtil.showStyled(BaseDialog.builder(activity)
                .setTitle(R.string.cloud_backup_now)
                .setMessage(messageRes)
                .setPositiveButton(R.string.open_system_backup_settings, (d, w) -> shell.openSystemBackupSettings())
                .setNegativeButton(android.R.string.cancel, null));
    }

    static void openSystemBackupSettings(SettingsController shell, BaseActivity activity) {
        String[] actions = {
                "android.settings.BACKUP_AND_RESET_SETTINGS",
                Settings.ACTION_PRIVACY_SETTINGS,
                Settings.ACTION_SETTINGS
        };
        for (String action : actions) {
            try {
                activity.startActivity(new Intent(action));
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
            }
        }
    }

}
