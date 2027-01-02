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

/** Dead-man protection card and privilege-permission requests (pass 3). */
final class SettingsDeadManOps {

    private SettingsDeadManOps() {
    }

    static void setupDeadManProtectionCard(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
        // Safety copy stays a plain always-visible TextView directly in the
        // section content: the section fold hides it behind one header tap,
        // never behind a per-row info toggle.
        MpFields.SettingsSection deadManSection = shell.attachRootSection(
                root, R.id.cardDeadManProtection, R.string.dead_man_protection_title, 1,
                shell.appPrefs());
        TextView descTv = SettingsDialogs.rootStatusLine(activity, deadManSection.contentGroup, R.id.deadManDescTv);
        descTv.setText(R.string.dead_man_protection_desc);
        ((LinearLayout.LayoutParams) descTv.getLayoutParams()).bottomMargin =
                UiButtons.dimen(activity, R.dimen.mp_space_sm);
        TextView statusTv = new TextView(activity);
        statusTv.setId(R.id.deadManStatusTv);
        int statusPadH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        int statusPadV = UiButtons.dimen(activity, R.dimen.mp_space_xs);
        statusTv.setPaddingRelative(statusPadH, statusPadV, statusPadH, statusPadV);
        androidx.core.widget.TextViewCompat.setTextAppearance(
                statusTv, R.style.TextAppearance_MPManager_LabelMedium);
        AppFont.applyTo(statusTv);
        deadManSection.contentGroup.addView(statusTv);
        AppFont.bold(statusTv);
        ((LinearLayout.LayoutParams) statusTv.getLayoutParams()).bottomMargin =
                UiButtons.dimen(activity, R.dimen.mp_space_xs);
        MaterialSwitch guardToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.newRow(activity, deadManSection, R.id.deadManProtectionRow,
                        R.string.dead_man_protection_toggle, R.drawable.ic_shield_24),
                R.id.deadManProtectionToggle, R.string.dead_man_protection_toggle);
        MaterialSwitch scriptAuditToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.newRow(activity, deadManSection, R.id.deadManScriptAuditRow,
                        R.string.dead_man_script_audit_toggle, R.drawable.terminal_24px),
                R.id.deadManScriptAuditToggle, R.string.dead_man_script_audit_toggle);
        MaterialButton rulesBtn = SettingsDialogs.mpButton(activity, 
                SettingsDialogs.newRow(activity, deadManSection, R.id.deadManRulesRow,
                        R.string.dead_man_rules_button, R.drawable.ic_shield_24),
                R.id.deadManRulesBtn, R.string.view, R.string.dead_man_rules_button);
        if (guardToggle == null) return;

        Runnable refreshStatus = () -> {
            boolean enabled = DeadManProtectionManager.isEnabled(activity);
            if (scriptAuditToggle != null) {
                scriptAuditToggle.setEnabled(enabled);
            }
            AppExecutors.io().execute(() -> {
                DeadManProtectionManager.EnvironmentState env =
                        DeadManProtectionManager.inspectEnvironmentCached();
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (statusTv == null) return;
                    int msgRes = !enabled
                            ? R.string.dead_man_status_disabled
                            : (env.dfrootAtRisk ? R.string.dead_man_status_enabled_dfroot : R.string.dead_man_status_enabled);
                    statusTv.setText(msgRes);
                    int attr = (!enabled || env.dfrootAtRisk)
                            ? com.google.android.material.R.attr.colorError
                            : com.google.android.material.R.attr.colorPrimary;
                    int fallback = (!enabled || env.dfrootAtRisk) ? 0xFFFF5252 : 0xFF4CAF50;
                    statusTv.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                            statusTv, attr, fallback));
                });
            });
        };

        final boolean[] suppressGuardChange = {false};
        guardToggle.setChecked(DeadManProtectionManager.isEnabled(activity));
        guardToggle.setOnCheckedChangeListener((btn, checked) -> {
            if (suppressGuardChange[0]) return;
            if (checked) {
                DeadManProtectionManager.setEnabled(activity, true);
                refreshStatus.run();
            } else {
                DeadManWarningDialog.confirmDisableProtection(activity,
                        () -> {
                            DeadManProtectionManager.setEnabled(activity, false);
                            refreshStatus.run();
                        },
                        () -> {
                            suppressGuardChange[0] = true;
                            guardToggle.setChecked(true);
                            suppressGuardChange[0] = false;
                            refreshStatus.run();
                        });
            }
        });

        if (scriptAuditToggle != null) {
            final boolean[] suppressAuditChange = {false};
            scriptAuditToggle.setChecked(DeadManProtectionManager.isScriptAuditEnabled(activity));
            scriptAuditToggle.setOnCheckedChangeListener((btn, checked) -> {
                if (suppressAuditChange[0]) return;
                if (checked) {
                    DeadManProtectionManager.setScriptAuditEnabled(activity, true);
                } else {
                    DeadManWarningDialog.confirmDisableProtection(activity,
                            () -> DeadManProtectionManager.setScriptAuditEnabled(activity, false),
                            () -> {
                                suppressAuditChange[0] = true;
                                scriptAuditToggle.setChecked(true);
                                suppressAuditChange[0] = false;
                            });
                }
            });
        }

        if (rulesBtn != null) {
            rulesBtn.setOnClickListener(v -> DeadManProtectedRulesDialog.show(activity));
        }

        refreshStatus.run();
    }

    static void requestShizukuPerm(SettingsController shell, BaseActivity activity, Runnable onResult) {
        if (!AppExecutors.isActivityAlive(activity)) return;
        final Context appCtx = activity.getApplicationContext();
        final Shizuku.OnRequestPermissionResultListener[] holder =
                new Shizuku.OnRequestPermissionResultListener[1];
        holder[0] = (code, result) -> {
            PrivilegeManager.Shizuku.removePermissionListener(holder[0]);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (result == PackageManager.PERMISSION_GRANTED) {
                    // Refresh the tri-state peeks, then drop any shell
                    // session cached before the grant so the pre-grant
                    // legacy fallback cannot survive it. (Grant buttons
                    // funnel through here as well.)
                    AppExecutors.io().execute(() -> {
                        PrivilegeManager.Shizuku.probeRunning();
                        PrivilegeManager.Shizuku.probePermission();
                        PrivilegeManager.Shizuku.warmUp(appCtx);
                        PrivilegeManager.invalidateRouting();
                        AppExecutors.runOnUiIfAlive(activity, onResult);
                    });
                } else {
                    MpFeedback.show(activity, activity.getString(R.string.shizuku_running_no_perm), null);
                    onResult.run();
                }
            });
        };
        PrivilegeManager.Shizuku.requestPermission(activity, holder[0]);
    }

    static void requestDhizukuPerm(SettingsController shell, BaseActivity activity, Runnable onResult) {
        if (!AppExecutors.isActivityAlive(activity)) return;
        final Context appCtx = activity.getApplicationContext();
        PrivilegeManager.Dhizuku.requestPermission(grantResult ->
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (grantResult != PackageManager.PERMISSION_GRANTED) {
                        MpFeedback.show(activity, activity.getString(R.string.dhizuku_denied), null);
                        onResult.run();
                    } else {
                        // Refresh the tri-state peeks, then drop any shell
                        // session cached before the grant so the pre-grant
                        // legacy fallback cannot survive it. (Grant
                        // buttons funnel through here as well.)
                        AppExecutors.io().execute(() -> {
                            PrivilegeManager.Dhizuku.probeAvailable(appCtx);
                            PrivilegeManager.Dhizuku.probePermissionGranted(appCtx);
                            PrivilegeManager.invalidateRouting();
                            AppExecutors.runOnUiIfAlive(activity, onResult);
                        });
                    }
                }));
    }

    static void saveSuCommand(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
        try {
            TextInputEditText suCommandEt = root.findViewById(R.id.suCommandEt);
            if (suCommandEt == null) return;
            String cmd = suCommandEt.getText() != null ? suCommandEt.getText().toString().trim() : "";
            if (!cmd.isEmpty() && !cmd.matches("^[A-Za-z0-9_./-]+$")) {
                MpFeedback.show(activity, activity.getString(R.string.invalid_su_command_kept), null);
                return;
            }
            shell.appPrefs().setSuCommand(cmd);
            PrivilegeManager.Root.refreshRootCache(activity);
        } catch (Exception ignored) {
        }
    }

}
