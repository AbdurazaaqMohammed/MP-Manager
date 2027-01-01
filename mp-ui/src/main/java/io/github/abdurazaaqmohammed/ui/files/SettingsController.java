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

public class SettingsController {
    /**
     * Minimal lookup surface for the settings UI. The sections live on
     * separate ViewPager2 pages, so the controller looks views up through
     * this instead of a single inflated layout.
     */
    public interface ViewFinder {
        <T extends View> T findViewById(int id);
    }
    final BaseActivity activity;
    final SettingsHost host;
    final ExternalSettingLauncher externalSettingLauncher;
    /** Listener feedback guard while channel switches are restored programmatically. */
    final boolean[] suppressChannelListeners = {false};
    final AtomicBoolean cloudBackupInFlight = new AtomicBoolean(false);
    Runnable refreshBottomBarsUi;
    // android.app.Activity.RESULT_OK
    static final int RESULT_OK = -1;
    TextView autoBackupPathText;
    public SettingsController(SettingsHost host) {
        this((BaseActivity) host, host, host::launchExternalSetting);
    }

    public SettingsController(BaseActivity activity, SettingsHost host,
                              ExternalSettingLauncher externalSettingLauncher) {
        this.activity = activity;
        this.host = host;
        this.externalSettingLauncher = externalSettingLauncher;
    }

    void refreshTheme() {
        ThemeRegistry.reload(activity);
    }

    AppSettingsPrefsPort appPrefs() {
        return UiPortsPrefs.appSettingsPrefs();
    }

    // Pass-1 leaf satellites: one-line shell delegates.
    static LauncherIconChoices themeEditorLauncherIcons() {
        return SettingsThemePackDialogOps.themeEditorLauncherIcons();
    }

    void updateInstalledThemeButton(TextView valueView, ThemePacks.Snapshot pack) {
        SettingsThemePackDialogOps.updateInstalledThemeButton(activity, valueView, pack);
    }

    void showInstalledThemes(View button, TextView valueView, MaterialButtonToggleGroup builtIns) {
        SettingsThemePackDialogOps.showInstalledThemes(activity, button, valueView, builtIns, () -> refreshTheme());
    }

    void setupClearCache(ViewFinder root) {
        SettingsCacheOps.setupClearCache(activity, host, root);
    }

    private void performClearCache(TextView cacheDesc) {
        SettingsCacheOps.performClearCache(activity, host, cacheDesc);
    }

    void setupPacksSection(ViewFinder root) {
        SettingsPacksOps.setupPacksSection(activity, root);
    }

    private void renderPacksList(LinearLayout container, View downloadAllButton, Runnable refresh) {
        SettingsPacksOps.renderPacksList(activity, container, downloadAllButton, refresh);
    }

    private View buildPackHeaderView(SettingsPacksOps.PackRow row, int padV) {
        return SettingsPacksOps.buildPackHeaderView(activity, row, padV);
    }

    private View buildPackRowView(SettingsPacksOps.PackRow row, int padV) {
        return SettingsPacksOps.buildPackRowView(activity, row, padV);
    }

    private void confirmDeletePack(String name, long size, Runnable onConfirm) {
        SettingsPacksOps.confirmDeletePack(activity, name, size, onConfirm);
    }

    private void showPackDeleted(String name, boolean ok, Runnable refresh) {
        SettingsPacksOps.showPackDeleted(activity, name, ok, refresh);
    }

    void setupPluginSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        SettingsPluginSectionOps.setupPluginSettings(activity, externalSettingLauncher, root, settings);
    }

    private void openExternalSetting(ExternalActions.Entry e, String key, boolean isAction, AppSettingsPrefsPort settings) {
        SettingsPluginSectionOps.openExternalSetting(activity, externalSettingLauncher, e, key, isAction, settings);
    }

    private void renderPluginSettingsCard(ViewFinder root, AppSettingsPrefsPort settings,
            List<SettingToggle> toggles, List<SettingAction> actions, List<ExternalActions.Entry> external) {
        SettingsPluginSectionOps.renderPluginSettingsCard(activity, externalSettingLauncher, root, settings, toggles, actions, external);
    }

    static void wireSingleSelect(Context activity,
            MpFields.SettingsSelectRow row, CharSequence[] options,
            int selected, MpFields.ValueListener<Integer> onPick) {
        SettingsSelectRowOps.wireSingleSelect(activity, row, options, selected, onPick);
    }

    public void attach(ViewFinder settingsDialog) {
        for (int i = 0; i < 5; i++) {
            attachPage(i, settingsDialog);
        }
    }

    public void attachPage(int pageIndex, ViewFinder pageRoot) {
        if (pageRoot == null) return;
        AppSettingsPrefsPort settings = appPrefs();
        switch (pageIndex) {
            case 0 -> bindFilesPage(pageRoot, settings);
            case 1 -> bindRootPage(pageRoot, settings);
            case 2 -> bindGeneralPage(pageRoot, settings);
            case 3 -> bindBehaviorPage(pageRoot, settings);
            case 4 -> bindOtherPage(pageRoot, settings);
        }
    }

    void setupHaptics(ViewFinder root, AppSettingsPrefsPort settings) {
        int[] ids = {R.id.hapticsEnabled, R.id.hapticsSelection, R.id.hapticsActions,
                R.id.hapticsNavigation, R.id.hapticsCompletion};
        String[] keys = {Haptics.ENABLED, "haptics_selection",
                "haptics_actions", "haptics_navigation", "haptics_completion"};
        for (int i = 0; i < ids.length; i++) {
            CompoundButton toggle = root.findViewById(ids[i]);
            if (toggle == null) continue;
            String key = keys[i];
            toggle.setChecked(settings.getBoolean(key, i < 3));
            toggle.setOnCheckedChangeListener((button, checked) -> {
                settings.putBoolean(key, checked);
                if (checked) Haptics.perform(button,
                        Haptics.Event.ACTION);
            });
        }
    }

    void refreshFileLists() {
        if (host == null) return;
        try {
            host.refreshVisibleFileLists();
        } catch (Exception ignored) {
        }
    }

    void refreshSidebar() {
        if (host == null) return;
        try {
            host.refreshSidebarAsync(host.getSidebarSectionOrder());
        } catch (Exception ignored) {
        }
    }

    void refreshRightMenu() {
        if (host == null) return;
        try {
            host.refreshRightMenuDrawer();
        } catch (Exception ignored) {
        }
    }

    void applySystemThemeFlag(boolean system) {
        if (host != null) host.setSystemTheme(system);
    }

    void updateAutoBackupPathText() {
        if (autoBackupPathText == null) return;
        autoBackupPathText.setText(activity.getString(R.string.auto_backup_path_label,
                SettingsAutoBackupManager.getAutoBackupFile(activity).getAbsolutePath()));
    }

    void performExportSettings() {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_AND_DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.preferenceKey = "settings_export_backup";
        FilePickerDialog picker = new FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.export_settings));
        picker.setDialogSelectionListener(files -> {
            if (files != null && files.length > 0 && files[0] != null) {
                File selected = new File(files[0]);
                File target;
                if (selected.isDirectory()) {
                    String timeStamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
                    target = new File(selected, "MPManager_Settings_Backup_" + timeStamp + ".json");
                } else {
                    target = selected;
                }
                AppExecutors.io().execute(() -> {
                    try {
                        SettingsBackupHelper.exportToFile(activity, target);
                        AppExecutors.runOnUiIfAlive(activity, () ->
                                MpFeedback.show(activity, activity.getString(R.string.settings_exported) + ": " + target.getName(), null));
                    } catch (Exception e) {
                        AppExecutors.runOnUiIfAlive(activity, () ->
                                MpFeedback.show(activity, activity.getString(R.string.export_settings_failed) + ": " + e.getMessage(), null));
                    }
                });
            }
        });
        picker.show();
    }

    void performImportSettings() {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        props.extensions = new String[]{"json"};
        props.root = Environment.getExternalStorageDirectory();
        props.preferenceKey = "settings_import_backup";
        FilePickerDialog picker = new FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.import_settings));
        picker.setDialogSelectionListener(files -> {
            if (files != null && files.length > 0 && files[0] != null) {
                File source = new File(files[0]);
                AppExecutors.io().execute(() -> {
                    try {
                        String restoredLocales = SettingsBackupHelper.importFromFileReturningLocales(activity, source);
                        SettingsAutoBackupManager.onAppPathDirChanged(activity);
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            MpFeedback.show(activity, activity.getString(R.string.settings_imported), null);
                            updateAutoBackupPathText();
                            refreshTheme();
                            AppFont.invalidate();
                            refreshFileLists();
                            refreshSidebar();
                            if (refreshBottomBarsUi != null) refreshBottomBarsUi.run();
                            boolean localeChanged = SettingsBackupHelper.applyAppLocalesIfNeeded(restoredLocales);
                            if (!localeChanged) {
                                if (host != null && host != activity && host.uiAlive()) {
                                    host.recreate();
                                }
                                activity.recreate();
                            }
                        });
                    } catch (Exception e) {
                        AppExecutors.runOnUiIfAlive(activity, () ->
                                MpFeedback.show(activity, activity.getString(R.string.import_settings_failed) + ": " + e.getMessage(), null));
                    }
                });
            }
        });
        picker.show();
    }
    void bindFilesPage(ViewFinder root, AppSettingsPrefsPort settings) {
        SettingsGeneralPageOps.bindFilesPage(this, activity, root, settings);
    }

    void bindRootPage(ViewFinder root, AppSettingsPrefsPort settings) {
        SettingsGeneralPageOps.bindRootPage(this, activity, root, settings);
    }

    void bindGeneralPage(ViewFinder settingsDialog, AppSettingsPrefsPort settings) {
        SettingsGeneralPageOps.bindGeneralPage(this, activity, settingsDialog, settings);
    }

    void bindBehaviorPage(ViewFinder settingsDialog, AppSettingsPrefsPort settings) {
        SettingsBehaviorPageOps.bindBehaviorPage(this, activity, settingsDialog, settings);
    }

    void bindOtherPage(ViewFinder settingsDialog, AppSettingsPrefsPort settings) {
        SettingsOtherPageOps.bindOtherPage(this, activity, settingsDialog, settings);
    }

    void attachOtherSections(ViewFinder root, AppSettingsPrefsPort settings) {
        SettingsOtherPageOps.attachOtherSections(this, activity, root, settings);
    }

    public void persist(ViewFinder root) {
        SettingsOtherPageOps.persist(this, activity, root);
    }

    void setupBottomAndSelectionBarSettings(ViewFinder root) {
        SettingsOtherPageOps.setupBottomAndSelectionBarSettings(this, activity, root);
    }

    Runnable bindConfigurableBarCard(ViewFinder root, BarScope scope,
                                     int containerId, int addBtnId, int resetBtnId,
                                     int resetConfirmRes, Runnable onHostRefresh) {
        return SettingsOtherPageOps.bindConfigurableBarCard(this, activity, root, scope,
                containerId, addBtnId, resetBtnId, resetConfirmRes, onHostRefresh);
    }

    Runnable setupOverflowModeSettings(ViewFinder root, Runnable onHostRefresh) {
        return SettingsOtherPageOps.setupOverflowModeSettings(this, activity, root, onHostRefresh);
    }

    void moveBarButton(BarScope scope, List items, int index, int delta,
                       Runnable applyChange) {
        SettingsOtherPageOps.moveBarButton(this, activity, scope, items, index, delta, applyChange);
    }

    void setRowControlActive(View view, boolean active) {
        SettingsOtherPageOps.setRowControlActive(this, activity, view, active);
    }

    boolean isLogEnabled() {
        return SettingsOtherPageOps.isLogEnabled(this, activity);
    }

    void setLogEnabled(boolean enabled) {
        SettingsOtherPageOps.setLogEnabled(this, activity, enabled);
    }

    boolean isCheckForUpdates() {
        return SettingsOtherPageOps.isCheckForUpdates(this, activity);
    }

    void setCheckForUpdates(boolean enabled) {
        SettingsOtherPageOps.setCheckForUpdates(this, activity, enabled);
    }

    void showRebootDialog() {
        SettingsOtherPageOps.showRebootDialog(this, activity);
    }

    void setupAccessSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        SettingsAccessPageOps.setupAccessSettings(this, activity, root, settings);
    }

    void setupDeadManProtectionCard(ViewFinder root) {
        SettingsDeadManOps.setupDeadManProtectionCard(this, activity, root);
    }

    void requestShizukuPerm(Runnable onResult) {
        SettingsDeadManOps.requestShizukuPerm(this, activity, onResult);
    }

    void requestDhizukuPerm(Runnable onResult) {
        SettingsDeadManOps.requestDhizukuPerm(this, activity, onResult);
    }

    void saveSuCommand(ViewFinder root) {
        SettingsDeadManOps.saveSuCommand(this, activity, root);
    }

    void performCloudBackupNow(View button) {
        SettingsBackupOps.performCloudBackupNow(this, activity, button);
    }

    void showRemoteCloudProfilePicker(List<NetworkProfile> profiles, boolean upload) {
        SettingsBackupOps.showRemoteCloudProfilePicker(this, activity, profiles, upload);
    }

    void startRemoteCloudBackup(NetworkProfile chosen, boolean upload) {
        SettingsBackupOps.startRemoteCloudBackup(this, activity, chosen, upload);
    }

    void performBmgrCloudBackupNow(View button) {
        SettingsBackupOps.performBmgrCloudBackupNow(this, activity, button);
    }

    void showCloudBackupSettingsPrompt(int messageRes) {
        SettingsBackupOps.showCloudBackupSettingsPrompt(this, activity, messageRes);
    }

    void openSystemBackupSettings() {
        SettingsBackupOps.openSystemBackupSettings(this, activity);
    }

    MpFields.SettingsSection attachFilesSection(ViewFinder root, int sectionId,
                                                int titleRes, int index,
                                                AppSettingsPrefsPort settings) {
        return SettingsFoldersOps.attachFilesSection(this, root, sectionId, titleRes, index, settings);
    }

    MpFields.SettingsSection attachRootSection(ViewFinder root, int sectionId,
                                               int titleRes, int index,
                                               AppSettingsPrefsPort settings) {
        return SettingsFoldersOps.attachRootSection(this, root, sectionId, titleRes, index, settings);
    }

    void saveDateFormat(String pattern) {
        SettingsFoldersOps.saveDateFormat(this, pattern);
    }

    void saveSearchHistoryLimit(ViewFinder root) {
        SettingsFoldersOps.saveSearchHistoryLimit(this, activity, root);
    }

    void setupFolderSettings(MpFields.SettingsSection section, AppSettingsPrefsPort settings) {
        SettingsFoldersOps.setupFolderSettings(this, activity, section, settings);
    }

    void setupFileOpsSettings(MpFields.SettingsSection section, AppSettingsPrefsPort settings) {
        SettingsFoldersOps.setupFileOpsSettings(this, activity, section, settings);
    }

    void pickDirInto(TextView label, String preferenceKey, SettingsFoldersOps.DirPicked cb) {
        SettingsFoldersOps.pickDirInto(this, activity, label, preferenceKey, cb);
    }

    void refreshStartupOptions(AutoCompleteTextView tv, int pane) {
        SettingsFoldersOps.refreshStartupOptions(this, activity, tv, pane);
    }

    void alignStartupDropdownPopup(MpFields.ActionSelect select) {
        SettingsFoldersOps.alignStartupDropdownPopup(this, activity, select);
    }

    void setupLanguageSettings(ViewFinder root) {
        SettingsLanguagePageOps.setupLanguageSettings(this, activity, root);
    }

    void setupAppearanceSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        SettingsAppearanceOps.setupAppearanceSettings(this, activity, root, settings);
    }

    void setupPaneHighlightSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        SettingsPaneFontOps.setupPaneHighlightSettings(this, activity, root, settings);
    }

    void setupFontSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        SettingsPaneFontOps.setupFontSettings(this, activity, root, settings);
    }

    void wireGeneralSelect(MpFields.SettingsSelectRow row, CharSequence[] options,
                           int selected, MpFields.ValueListener<Integer> onPick) {
        SettingsGeneralPageOps.wireGeneralSelect(this, activity, row, options, selected, onPick);
    }

    void showDatePatternDialog(MpFields.SettingsSelectRow dateRow, Runnable onSaved) {
        SettingsGeneralPageOps.showDatePatternDialog(this, activity, dateRow, onSaved);
    }

    static MpFields.SettingsSelectRow selectRowOf(ViewFinder root, int rowId) {
        return SettingsGeneralPageOps.selectRowOf(root, rowId);
    }

    static void detachFromParent(View child) {
        SettingsBehaviorPageOps.detachFromParent(child);
    }

    String homeDirPath(int pane) {
        return SettingsOtherPageOps.homeDirPath(this, activity, pane);
    }
}
