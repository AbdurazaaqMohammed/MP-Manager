package io.github.abdu.ui.files;
import io.github.abdu.ui.files.BottomBarButtonPickerDialog;
import io.github.abdu.ui.files.SettingsPrefDialogHelper;
import io.github.abdu.ui.files.SettingsExtraPacksHelper;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.files.CacheCleanupRules;
import io.github.abdu.domain.files.OverflowMode;
import io.github.abdu.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdu.privilege.internal.InstallerConfig;
import io.github.abdu.i18n.LanguagePacks;
import io.github.abdu.ui.files.BottomBarButtonCatalog;
import io.github.abdu.ui.files.BottomBarButtonCatalog.BarScope;
import io.github.abdu.ui.files.BottomBarShortcutCatalog;
import io.github.abdu.feature.files.SettingsHost;
import io.github.abdu.ui.system.DeadManProtectedRulesDialog;
import io.github.abdu.plugins.ipc.ExternalActions;
import io.github.abdurazaaqmohammed.plugins.ipc.PluginContracts;
import io.github.abdu.plugins.ipc.PluginTrust;
import io.github.abdu.plugins.themes.ThemePacks;
import io.github.abdu.privilege.api.DeadManProtectionManager;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.icon.FileIconArt;
import io.github.abdu.ui.common.theme.BuiltInThemes;
import io.github.abdu.ui.common.theme.ExternalSettingLauncher;
import io.github.abdu.ui.common.theme.LauncherIconChoices;
import io.github.abdu.ui.common.theme.ThemeEditorDialog;
import io.github.abdu.ui.common.theme.ThemeRegistry;
import io.github.abdu.ui.common.util.UIHelper;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.common.util.DeadManWarningDialog;
import androidx.annotation.Nullable;
import io.github.abdu.ui.common.util.ConfirmingSwitch;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.Haptics;
import io.github.abdu.ui.editor.core.FilePickerDialog;
import io.github.abdu.ui.files.FileMenuCustomizer;
import io.github.abdu.ui.files.FileMenuOrder;
import io.github.abdu.ui.main.LauncherIcons;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.ui.files.PaneHighlightView;
import io.github.abdu.ui.files.settings.MainSettingsActivity;
import io.github.abdu.ui.signing.SignatureKeyDialog;
import io.github.abdu.util.archive.ArchiveStagingStore;
import io.github.abdu.ui.common.util.CompressionLevelLabels;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.RecycleBin;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.CloudBackupParser;
import io.github.abdu.ui.editor.EditorTasks;
import io.github.abdu.feature.files.network.NetworkProfile;
import io.github.abdu.util.misc.CloudBackupTrigger;
import io.github.abdu.util.misc.SettingsAutoBackupManager;
import io.github.abdu.util.misc.SettingsBackupHelper;
import io.github.abdu.ui.system.UpdateUtil;
import io.github.abdu.util.text.FileSize;
import io.github.abdu.util.text.PackageGuards;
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
import io.github.abdu.domain.settings.LocaleTagRules;
import io.github.abdu.domain.settings.BarCardRules;
import io.github.abdu.domain.settings.AppearancePrefRules;
import io.github.abdu.domain.settings.BehaviorPageRules;
import io.github.abdu.domain.settings.BehaviorPageRules.DisplayMode;
import io.github.abdu.domain.settings.BehaviorPageRules.InstallInfoMode;
import io.github.abdu.domain.settings.BehaviorPageRules.MenuSide;
import io.github.abdu.domain.settings.AccessVisibilityRules;
import io.github.abdu.domain.settings.BackupIntervalRules;
import io.github.abdu.domain.settings.FontFolderSettingsRules;
import io.github.abdu.domain.settings.OtherPageRules;
import io.github.abdu.domain.settings.SettingsOptionsRules;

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
