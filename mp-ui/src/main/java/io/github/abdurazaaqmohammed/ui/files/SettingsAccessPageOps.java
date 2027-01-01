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

/** Access settings page: privilege channels and install options (pass 3). */
final class SettingsAccessPageOps {

    private SettingsAccessPageOps() {
    }

    static void setupAccessSettings(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, AppSettingsPrefsPort settings) {
        // Root section: three privilege channels plus the shared elevated
        // install options. Rows and groups attach to the section content at
        // bind time; the section card owns all padding.
        MpFields.SettingsSection rootSection = shell.attachRootSection(
                root, R.id.sectionRootCard, R.string.root, 0, settings);
        // Three privilege channels (Root > Dhizuku > Shizuku), each an
        // independent switch: off = everything below collapses (the
        // long-standing switch-then-features pattern), on = status line,
        // grant button when needed, then the channel's features. Channels
        // coexist; routing priority lives in the privilege layer.
        MaterialSwitch rootChannelToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.newRow(activity, rootSection, R.id.rootChannelToggleRow,
                        R.string.root_channel, R.drawable.terminal_24px),
                R.id.rootChannelToggle, R.string.root_channel);
        MaterialSwitch dhizukuChannelToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.newRow(activity, rootSection, R.id.dhizukuChannelRow,
                        R.string.dhizuku_mode, R.drawable.ic_shield_24),
                R.id.dhizukuChannelToggle, R.string.dhizuku_mode);
        MaterialSwitch shizukuChannelToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.newRow(activity, rootSection, R.id.shizukuChannelRow,
                        R.string.shizuku_mode, R.drawable.ic_shell),
                R.id.shizukuChannelToggle, R.string.shizuku_mode);
        LinearLayout groupRootChannel = SettingsDialogs.rootGroup(activity, rootSection.contentGroup, R.id.groupRootChannel);
        LinearLayout groupDhizukuChannel = SettingsDialogs.rootGroup(activity, rootSection.contentGroup, R.id.groupDhizukuChannel);
        LinearLayout groupShizukuChannel = SettingsDialogs.rootGroup(activity, rootSection.contentGroup, R.id.groupShizukuChannel);
        LinearLayout groupInstall = SettingsDialogs.rootGroup(activity, rootSection.contentGroup, R.id.groupInstall);
        TextView rootStatusTv = SettingsDialogs.rootStatusLine(activity, groupRootChannel, R.id.rootStatusTv);
        TextView dhizukuStatusTv = SettingsDialogs.rootStatusLine(activity, groupDhizukuChannel, R.id.dhizukuStatusTv);
        TextView shizukuStatusTv = SettingsDialogs.rootStatusLine(activity, groupShizukuChannel, R.id.shizukuStatusTv);
        MaterialButton grantShizukuBtn = SettingsDialogs.mpButton(activity, 
                SettingsDialogs.inflateRootRow(activity, groupShizukuChannel, R.id.grantShizukuRow,
                        R.string.grant_shizuku, R.drawable.ic_shell),
                R.id.grantShizukuBtn, R.string.grant, R.string.grant_shizuku);
        MpFields.SettingsRow grantDhizukuRow = SettingsDialogs.inflateRootRow(activity, groupDhizukuChannel,
                R.id.grantDhizukuRow, R.string.grant_dhizuku, R.drawable.ic_shield_24);
        MaterialButton grantDhizukuBtn = SettingsDialogs.mpButton(activity, grantDhizukuRow,
                R.id.grantDhizukuBtn, R.string.grant, R.string.grant_dhizuku);
        // Static hint under the grant row; visible whenever the channel is on.
        SettingsDialogs.mpStaticBody(activity, grantDhizukuRow, R.string.dhizuku_channel_hint, R.id.dhizukuHintTv);
        TextInputLayout suCommandLayout = MpFields.outlinedText(activity,
                activity.getString(R.string.su_command), null, false);
        TextInputEditText suCommandEt = (TextInputEditText) suCommandLayout.getEditText();
        suCommandEt.setId(R.id.suCommandEt);
        LinearLayout.LayoutParams suLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int fieldH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        int fieldTop = UiButtons.dimen(activity, R.dimen.mp_space_xs);
        int fieldBottom = UiButtons.dimen(activity, R.dimen.mp_space_sm);
        suLp.setMarginStart(fieldH);
        suLp.setMarginEnd(fieldH);
        suLp.topMargin = fieldTop;
        suLp.bottomMargin = fieldBottom;
        groupRootChannel.addView(suCommandLayout, suLp);
        MaterialSwitch silentInstallToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.inflateRootRow(activity, groupRootChannel, R.id.silentInstallRow,
                        R.string.root_install, R.drawable.apk_document_24px),
                R.id.silentInstallToggle, R.string.root_install);
        MaterialSwitch shizukuSilentToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.inflateRootRow(activity, groupShizukuChannel, R.id.shizukuSilentRow,
                        R.string.shizuku_silent_install, R.drawable.apk_document_24px),
                R.id.shizukuSilentToggle, R.string.shizuku_silent_install);
        MpFields.SettingsSelectRow installerSourceRow = SettingsDialogs.inflateSelectRow(activity, groupInstall,
                R.id.installerSourceSelect, R.string.installer_source, R.drawable.ic_package);
        TextInputLayout installerCustomPkgLayout = MpFields.outlinedText(activity,
                activity.getString(R.string.installer_custom_pkg), null, false);
        installerCustomPkgLayout.setId(R.id.installerCustomPkgLayout);
        TextInputEditText installerCustomPkgEt =
                (TextInputEditText) installerCustomPkgLayout.getEditText();
        installerCustomPkgEt.setId(R.id.installerCustomPkgEt);
        LinearLayout.LayoutParams pkgLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pkgLp.setMarginStart(fieldH);
        pkgLp.setMarginEnd(fieldH);
        pkgLp.topMargin = fieldTop;
        pkgLp.bottomMargin = fieldBottom;
        groupInstall.addView(installerCustomPkgLayout, pkgLp);
        MaterialSwitch rootFileOpsToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.inflateRootRow(activity, groupRootChannel, R.id.rootFileOpsRow,
                        R.string.root_file_operations, R.drawable.folder_24px),
                R.id.rootFileOpsToggle, R.string.root_file_operations);
        MaterialSwitch shizukuFileOpsToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.inflateRootRow(activity, groupShizukuChannel, R.id.shizukuFileOpsRow,
                        R.string.shizuku_file_operations, R.drawable.folder_24px),
                R.id.shizukuFileOpsToggle, R.string.shizuku_file_operations);
        MaterialSwitch rootExtractorToggle = SettingsDialogs.mpSwitch(activity, 
                SettingsDialogs.inflateRootRow(activity, groupRootChannel, R.id.rootExtractorRow,
                        R.string.root_extractor_features, R.drawable.archive_24px),
                R.id.rootExtractorToggle, R.string.root_extractor_features);
        MpFields.SettingsRow rebootMenuRow = SettingsDialogs.inflateRootRow(activity, groupRootChannel, R.id.rebootMenuRow,
                R.string.reboot_options, R.drawable.baseline_refresh_24);
        MaterialButton rebootMenuBtn = SettingsDialogs.mpButton(activity, rebootMenuRow,
                R.id.rebootMenuBtn, R.string.settings_action_open, R.string.reboot_options);
        suCommandEt.setText(settings.suCommand());
        // The listener feedback guard is the shell.suppressChannelListeners field
        // (shared with revertChannel).

        // Full rollback for an explicitly toggled-on channel whose probe
        // fails: the switch springs back to OFF and greys out (cannot be
        // switched on), the group collapses, and the pref is written off
        // so the next render agrees with the visual state. Render alone
        // never rolls back (see applyChannelUi) — a displayed screen must
        // not persist a preference off because a probe transiently fails;
        // only this explicit toggle-on path may revert. Self-healing
        // stays: when the environment recovers, applyChannelUi re-enables
        // the greyed switch and the user simply flips it on again.
        Runnable[] revertRoot = {() -> {
            shell.suppressChannelListeners[0] = true;
            rootChannelToggle.setChecked(false);
            shell.suppressChannelListeners[0] = false;
            rootChannelToggle.setEnabled(false);
            shell.appPrefs().setRootChannelEnabled(false);
            PrivilegeManager.invalidateRouting();
            shell.appPrefs().refreshWorkingModeMirror();
        }};
        Runnable[] revertDhizuku = {() -> {
            shell.suppressChannelListeners[0] = true;
            dhizukuChannelToggle.setChecked(false);
            shell.suppressChannelListeners[0] = false;
            dhizukuChannelToggle.setEnabled(false);
            shell.appPrefs().setDhizukuChannelEnabled(false);
            PrivilegeManager.invalidateRouting();
        }};
        Runnable[] revertShizuku = {() -> {
            shell.suppressChannelListeners[0] = true;
            shizukuChannelToggle.setChecked(false);
            shell.suppressChannelListeners[0] = false;
            shizukuChannelToggle.setEnabled(false);
            shell.appPrefs().setShizukuChannelEnabled(false);
            PrivilegeManager.invalidateRouting();
            shell.appPrefs().refreshWorkingModeMirror();
        }};

        // ---- Shared elevated-install options (unchanged behavior) ----
        String labelSelf = activity.getString(R.string.installer_source_self);
        String labelInitiator = activity.getString(R.string.installer_source_initiator);
        String labelPlay = activity.getString(R.string.installer_source_play);
        String labelShell = activity.getString(R.string.installer_source_shell);
        String labelCustom = activity.getString(R.string.installer_source_custom);
        Runnable refreshCustomPkg = () -> installerCustomPkgLayout.setVisibility(
                AccessVisibilityRules.defaultInstance.isCustomPackageFieldVisible(InstallerConfig.getMode(activity))
                        ? View.VISIBLE : View.GONE);
        refreshCustomPkg.run();
        String currentSource = InstallerConfig.getMode(activity);
        int sourceIndex = AccessVisibilityRules.defaultInstance.installerSourceIndex(currentSource);
        // Pure-choice select: the value line shows the current mode, and the
        // row click lists the five source options in a single-choice dialog.
        shell.wireSingleSelect(activity, installerSourceRow,
                new CharSequence[]{labelSelf, labelInitiator, labelPlay, labelShell, labelCustom},
                sourceIndex, position -> {
                    if (position == 2) InstallerConfig.setMode(activity, InstallerConfig.MODE_PLAY);
                    else if (position == 3) InstallerConfig.setMode(activity, InstallerConfig.MODE_SHELL);
                    else if (position == 4) InstallerConfig.setMode(activity, InstallerConfig.MODE_CUSTOM);
                    else if (position == 1) InstallerConfig.setMode(activity, InstallerConfig.MODE_INITIATOR);
                    else InstallerConfig.setMode(activity, InstallerConfig.MODE_SELF);
                    refreshCustomPkg.run();
                });
        installerCustomPkgEt.setText(InstallerConfig.getCustomPackage(activity));
        installerCustomPkgEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String v = s == null ? "" : s.toString().trim();
                if (!v.isEmpty() && !PackageGuards.isPackageNameValid(v)) {
                    installerCustomPkgEt.setError(
                            activity.getString(R.string.invalid_pkg_name));
                    return;
                }
                settings.setInstallerCustomPackage(v);
            }
        });

        // ---- Per-channel feature switches (keys unchanged) ----
        silentInstallToggle.setChecked(settings.silentInstall());
        silentInstallToggle.setOnCheckedChangeListener((v, checked) -> settings.setSilentInstall(checked));

        shizukuSilentToggle.setChecked(settings.shizukuSilentInstall());
        shizukuSilentToggle.setOnCheckedChangeListener((v, checked) -> {
            settings.setShizukuSilentInstall(checked);
            if (checked) {
                final Context appCtx = activity.getApplicationContext();
                AppExecutors.io().execute(() -> PrivilegeManager.Shizuku.warmUp(appCtx));
            }
        });

        rootFileOpsToggle.setChecked(settings.getBoolean("root_file_ops",
                AccessVisibilityRules.defaultInstance.isRootFileOpsDefaultOn(settings.contains("root_file_ops"))));
        rootFileOpsToggle.setOnCheckedChangeListener((v, checked) -> settings.putBoolean("root_file_ops", checked));

        shizukuFileOpsToggle.setChecked(settings.getBoolean("shizuku_file_ops", false));
        shizukuFileOpsToggle.setOnCheckedChangeListener((v, checked) -> {
            settings.putBoolean("shizuku_file_ops", checked);
            final Context app = activity.getApplicationContext();
            AppExecutors.io().execute(() -> {
                // Read the latest value so rapid toggle changes cannot leave a
                // service running after the user has disabled file operations.
                synchronized (shizukuFileOpsToggle) {
                    if (settings.getBoolean("shizuku_file_ops", false)) {
                        PrivilegeManager.Shizuku.warmUp(app);
                    } else {
                        PrivilegeManager.Shizuku.stopFileService(app);
                    }
                }
                app.getContentResolver().notifyChange(
                        android.provider.DocumentsContract.buildRootsUri(
                                app.getPackageName() + ".documents"), null);
            });
        });

        rootExtractorToggle.setChecked(settings.getBoolean("root_extractor", false));
        rootExtractorToggle.setOnCheckedChangeListener((v, checked) -> settings.putBoolean("root_extractor", checked));

        // ---- Channel switches + status rendering ----
        String labelChecking = activity.getString(R.string.channel_checking);
        String labelUnavailable = activity.getString(R.string.channel_unavailable);
        String labelDhizukuNotInstalled = activity.getString(R.string.dhizuku_not_installed);
        String labelDhizukuPending = activity.getString(R.string.dhizuku_pending);
        String labelDhizukuGranted = activity.getString(R.string.dhizuku_granted);

        // One render pass for all three channel cards; called on the UI
        // thread only. Probe results arrive async and re-render.
        Runnable applyChannelUi = () -> {
            boolean rootOn = shell.appPrefs().isRootChannelEnabled();
            boolean dhizukuOn = shell.appPrefs().isDhizukuChannelEnabled();
            boolean shizukuOn = shell.appPrefs().isShizukuChannelEnabled();

            // Suppress listener feedback while restoring switch states.
            shell.suppressChannelListeners[0] = true;
            rootChannelToggle.setChecked(rootOn);
            dhizukuChannelToggle.setChecked(dhizukuOn);
            shizukuChannelToggle.setChecked(shizukuOn);
            shell.suppressChannelListeners[0] = false;

            // Preference is user intent, availability is current state —
            // shown separately, never conflated on the render path. A
            // displayed screen must NEVER persist a channel preference off
            // (or flip a checked switch off) because a probe transiently
            // fails or a backend is currently unavailable: the switch
            // checked state above follows the stored preference even then,
            // and unavailability is conveyed by the status line plus the
            // disabled feature controls below. Writability: a confirmed
            // unusable channel greys out only while OFF (it cannot be
            // switched on — the toggle-on probe would revert it anyway);
            // a switch left ON stays interactable so the user can turn it
            // off themselves. An unknown (still-probing / transiently
            // failed) peek keeps the current writability and pref so an
            // in-flight probe is never raced by this render. Only an
            // explicit user toggle-ON whose probe fails reverts, via the
            // revert* runnables in the toggle listeners.
            Boolean rootAvail = PrivilegeManager.Root.peekRootAvailable(activity);
            Boolean shizukuRunning = PrivilegeManager.Shizuku.peekRunningCached();
            Boolean dhizukuAvail = PrivilegeManager.Dhizuku.peekAvailable();
            shell.suppressChannelListeners[0] = true;
            if (rootAvail != null) {
                rootChannelToggle.setEnabled(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(rootAvail, rootOn));
            }
            if (dhizukuAvail != null) {
                dhizukuChannelToggle.setEnabled(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(dhizukuAvail, dhizukuOn));
            }
            if (shizukuRunning != null) {
                shizukuChannelToggle.setEnabled(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(shizukuRunning, shizukuOn));
            }
            shell.suppressChannelListeners[0] = false;

            groupRootChannel.setVisibility(rootOn ? View.VISIBLE : View.GONE);
            groupDhizukuChannel.setVisibility(dhizukuOn ? View.VISIBLE : View.GONE);
            groupShizukuChannel.setVisibility(shizukuOn ? View.VISIBLE : View.GONE);

            boolean rootReady = rootOn && PrivilegeManager.Root.peekRootAvailable(activity) == Boolean.TRUE;
            boolean shizukuReady = shizukuOn
                    && PrivilegeManager.Shizuku.peekRunningCached() == Boolean.TRUE
                    && PrivilegeManager.Shizuku.peekPermissionCached() == Boolean.TRUE;
            Boolean dhizukuGranted = PrivilegeManager.Dhizuku.peekGranted();

            // Feature groups + shared install options light up only when the
            // channel is ready; grant buttons appear when online-but-unauthorized.
            groupInstall.setVisibility(AccessVisibilityRules.defaultInstance.isInstallGroupVisible(rootReady, shizukuReady) ? View.VISIBLE : View.GONE);
            silentInstallToggle.setEnabled(rootReady);
            rootFileOpsToggle.setEnabled(rootReady);
            rootExtractorToggle.setEnabled(rootReady);
            // The whole reboot row carries the include's gone state; showing
            // only the tail button would leave it inside a hidden row.
            rebootMenuRow.root.setVisibility(rootReady ? View.VISIBLE : View.GONE);
            shizukuFileOpsToggle.setEnabled(shizukuReady);
            shizukuSilentToggle.setEnabled(shizukuReady);
            grantShizukuBtn.setVisibility(shizukuOn && PrivilegeManager.Shizuku.peekRunningCached() == Boolean.TRUE
                    && !shizukuReady ? View.VISIBLE : View.GONE);

            if (rootOn) rootStatusTv.setText(
                    PrivilegeManager.Root.peekRootAvailable(activity) == null
                            ? labelChecking
                            : (rootReady ? activity.getString(R.string.root_channel) + " - " + activity.getString(R.string.elevated_status_available)
                                         : activity.getString(R.string.root_channel) + " - " + labelUnavailable));
            if (dhizukuOn) {
                if (dhizukuAvail == null) dhizukuStatusTv.setText(labelChecking);
                else if (!dhizukuAvail) dhizukuStatusTv.setText(labelDhizukuNotInstalled);
                else if (dhizukuGranted == null) dhizukuStatusTv.setText(labelDhizukuPending);
                else dhizukuStatusTv.setText(Boolean.TRUE.equals(dhizukuGranted) ? labelDhizukuGranted : labelDhizukuPending);
                grantDhizukuBtn.setVisibility(Boolean.TRUE.equals(dhizukuAvail)
                        && !Boolean.TRUE.equals(dhizukuGranted) ? View.VISIBLE : View.GONE);
            }
            if (shizukuOn) {
                Boolean running = PrivilegeManager.Shizuku.peekRunningCached();
                if (running == null) shizukuStatusTv.setText(labelChecking);
                else if (!running) shizukuStatusTv.setText(labelUnavailable);
                else shizukuStatusTv.setText(shizukuReady
                        ? activity.getString(R.string.shizuku_ready)
                        : activity.getString(R.string.shizuku_running_no_perm));
            }
        };

        // Async tri-state probes per channel on the IO pool: definitive
        // results populate the peeks applyChannelUi reads, transient
        // failures leave them null (unknown) for the next probe — never a
        // cached false, and never a pref write. Root is probed only when
        // its channel is on: su may prompt, and a user who never picked
        // Root must not get a probe (or a prompt) from opening Settings.
        Runnable probeChannels = () -> AppExecutors.io().execute(() -> {
            final Context appCtx = activity.getApplicationContext();
            if (PrivilegeManager.Root.isRootMode(appCtx)) {
                PrivilegeManager.Root.probeRootAvailable(appCtx);
            }
            PrivilegeManager.Dhizuku.probeAvailable(appCtx);
            PrivilegeManager.Dhizuku.probePermissionGranted(appCtx);
            PrivilegeManager.Shizuku.probeRunning();
            PrivilegeManager.Shizuku.probePermission();
            AppExecutors.runOnUiIfAlive(activity, applyChannelUi::run);
        });
        applyChannelUi.run();
        probeChannels.run();

        rootChannelToggle.setOnCheckedChangeListener((btn, checked) -> {
            if (shell.suppressChannelListeners[0]) return;
            shell.appPrefs().setRootChannelEnabled(checked);
            PrivilegeManager.invalidateRouting();
            // Mirror the legacy string only — never toggle sibling channels.
            shell.appPrefs().refreshWorkingModeMirror();
            if (checked) {
                // Explicit user pick: probe su now (may prompt). This
                // toggle-on probe is the only path allowed to revert a
                // channel pref: on failure the switch springs back OFF and
                // locks closed (see revertRoot below). Render alone never
                // reverts a pre-existing preference.
                MpFeedback.show(activity, activity.getString(R.string.channel_checking), null);
                final Context appCtx = activity.getApplicationContext();
                AppExecutors.io().execute(() -> {
                    boolean ok = PrivilegeManager.Root.isRootAvailable(appCtx);
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (!shell.appPrefs().isRootChannelEnabled()) {
                            applyChannelUi.run();
                            return;
                        }
                        if (ok && !settings.contains("root_file_ops")) {
                            settings.putBoolean("root_file_ops", true);
                            rootFileOpsToggle.setChecked(true);
                        }
                        if (!ok) {
                            // Probe confirmed no su: full rollback — the
                            // switch springs back OFF and locks closed, the
                            // group collapses, the pref is written off.
                            revertRoot[0].run();
                            MpFeedback.show(activity, activity.getString(R.string.root_denied_msg), null);
                        }
                        applyChannelUi.run();
                    });
                });
            } else {
                applyChannelUi.run();
            }
        });

        dhizukuChannelToggle.setOnCheckedChangeListener((btn, checked) -> {
            if (shell.suppressChannelListeners[0]) return;
            shell.appPrefs().setDhizukuChannelEnabled(checked);
            PrivilegeManager.invalidateRouting();
            applyChannelUi.run();
            if (checked) {
                final Context appCtx = activity.getApplicationContext();
                AppExecutors.io().execute(() -> {
                    boolean avail = PrivilegeManager.Dhizuku.isAvailable(appCtx);
                    boolean granted = avail && PrivilegeManager.Dhizuku.isPermissionGranted(appCtx);
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (!shell.appPrefs().isDhizukuChannelEnabled()) {
                            applyChannelUi.run();
                            return;
                        }
                        applyChannelUi.run();
                        if (!avail) {
                            // Dhizuku app absent: full rollback — spring
                            // back OFF, lock closed, pref off, then re-render
                            // so the group collapses in the same frame.
                            revertDhizuku[0].run();
                            MpFeedback.show(activity, activity.getString(R.string.dhizuku_not_installed), null);
                            applyChannelUi.run();
                        } else if (!granted) {
                            shell.requestDhizukuPerm(applyChannelUi::run);
                        }
                    });
                });
            }
        });

        shizukuChannelToggle.setOnCheckedChangeListener((btn, checked) -> {
            if (shell.suppressChannelListeners[0]) return;
            shell.appPrefs().setShizukuChannelEnabled(checked);
            PrivilegeManager.invalidateRouting();
            shell.appPrefs().refreshWorkingModeMirror();
            applyChannelUi.run();
            if (checked && Build.VERSION.SDK_INT >= 23) {
                final Context appCtx = activity.getApplicationContext();
                AppExecutors.io().execute(() -> {
                    boolean running = PrivilegeManager.Shizuku.isRunning();
                    boolean granted = running && PrivilegeManager.Shizuku.hasPermission();
                    if (granted) PrivilegeManager.Shizuku.warmUp(appCtx);
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (!shell.appPrefs().isShizukuChannelEnabled()) {
                            applyChannelUi.run();
                            return;
                        }
                        if (!running) {
                            // Shizuku not running: full rollback — spring
                            // back OFF, lock closed, pref off.
                            revertShizuku[0].run();
                            MpFeedback.show(activity, activity.getString(R.string.shizuku_not_running), null);
                            applyChannelUi.run();
                            return;
                        }
                        applyChannelUi.run();
                        if (!granted) {
                            shell.requestShizukuPerm(applyChannelUi::run);
                        }
                    });
                });
            }
        });

        grantShizukuBtn.setOnClickListener(v -> shell.requestShizukuPerm(applyChannelUi::run));
        grantDhizukuBtn.setOnClickListener(v -> shell.requestDhizukuPerm(applyChannelUi::run));

        rebootMenuBtn.setOnClickListener(v -> shell.showRebootDialog());

        shell.setupDeadManProtectionCard(root);
    }

}
