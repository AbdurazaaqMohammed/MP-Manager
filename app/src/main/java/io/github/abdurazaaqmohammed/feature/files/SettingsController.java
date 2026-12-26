package io.github.abdurazaaqmohammed.feature.files;


import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarItems;
import io.github.abdurazaaqmohammed.data.prefs.BottomBarOverflowMode;
import io.github.abdurazaaqmohammed.data.prefs.PrivilegeChannelPrefs;
import io.github.abdurazaaqmohammed.data.prefs.UiPrefs;
import io.github.abdurazaaqmohammed.data.prefs.WorkingModePrefs;
import io.github.abdurazaaqmohammed.feature.apk.InstallerConfig;
import io.github.abdurazaaqmohammed.i18n.LanguagePacks;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog.BarScope;
import io.github.abdurazaaqmohammed.feature.system.DeadManProtectedRulesDialog;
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
import io.github.abdurazaaqmohammed.ui.common.theme.BuiltInThemes;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import androidx.appcompat.app.AlertDialog;
import io.github.abdurazaaqmohammed.ui.common.util.ConfirmingSwitch;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.editor.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.main.FileMenuCustomizer;
import io.github.abdurazaaqmohammed.ui.main.FileMenuOrder;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.PaneHighlightView;
import io.github.abdurazaaqmohammed.ui.main.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.ui.main.UIHelper;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.CloudBackupParser;
import io.github.abdurazaaqmohammed.util.misc.EditorTasks;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.util.misc.CloudBackupTrigger;
import io.github.abdurazaaqmohammed.util.misc.RemoteCloudBackupHelper;
import io.github.abdurazaaqmohammed.util.misc.SettingsAutoBackupManager;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.util.misc.UpdateUtil;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;


import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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
import android.widget.Filter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResult;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;
import androidx.preference.PreferenceManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;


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

public class SettingsController {

    public interface ExternalSettingLauncher {
        void launch(Intent intent, Consumer<ActivityResult> callback);
    }

    /**
     * Minimal lookup surface for the settings UI. The sections live on
     * separate ViewPager2 pages, so the controller looks views up through
     * this instead of a single inflated layout.
     */
    public interface ViewFinder {
        <T extends View> T findViewById(int id);
    }

    private final AppCompatActivity activity;
    private final MainActivity host;
    private final ExternalSettingLauncher externalSettingLauncher;
    /** Listener feedback guard while channel switches are restored programmatically. */
    private final boolean[] suppressChannelListeners = {false};
    private final AtomicBoolean cloudBackupInFlight = new AtomicBoolean(false);
    private Runnable refreshBottomBarsUi;
    private TextView autoBackupPathText;

    public SettingsController(MainActivity activity) {
        this(activity, activity, activity::launchExternalSetting);
    }

    public SettingsController(AppCompatActivity activity, MainActivity host,
                              ExternalSettingLauncher externalSettingLauncher) {
        this.activity = activity;
        this.host = host;
        this.externalSettingLauncher = externalSettingLauncher;
    }

    private void refreshTheme() {
        ThemeRegistry.reload(activity);
    }

    private void updateInstalledThemeButton(MaterialButton button, ThemePacks.Snapshot pack) {
        button.setText(pack == null ? activity.getString(R.string.installed_themes)
                : activity.getString(R.string.installed_theme_current, pack.name));
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyChrome(AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }

    private void showInstalledThemes(MaterialButton button, MaterialButtonToggleGroup builtIns) {
        button.setEnabled(false);
        Context app = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            var entries = ThemePacks.discover(app);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                button.setEnabled(true);
                if (activity.isFinishing() || activity.isDestroyed()) return;
                var dialog = BaseDialog.builder(activity)
                        .setTitle(R.string.installed_themes)
                        .setNegativeButton(android.R.string.cancel, null);
                if (entries.isEmpty()) {
                    dialog.setMessage(R.string.installed_themes_empty);
                    applyChrome(DialogUtil.showHorizontal(dialog));
                    return;
                }
                ThemePacks.Snapshot active = ThemePacks.active(activity);
                var adapter = new ArrayAdapter<ThemePacks.Entry>(activity,
                        android.R.layout.simple_list_item_1, entries) {
                    @Override
                    public View getView(int position, View convertView, ViewGroup parent) {
                        TextView row = (TextView) super.getView(position, convertView, parent);
                        ThemePacks.Entry entry = getItem(position);
                        boolean selected = active != null && active.packageName.equals(entry.packageName);
                        row.setText(selected ? activity.getString(R.string.installed_theme_selected, entry.label)
                                : entry.label);
                        row.setContentDescription(activity.getString(R.string.installed_theme_description,
                                row.getText(), entry.packageName));
                        int size = Math.round(24 * row.getResources().getDisplayMetrics().density);
                        var icon = entry.icon;
                        if (icon != null) icon.setBounds(0, 0, size, size);
                        row.setCompoundDrawablesRelative(icon, null, null, null);
                        row.setCompoundDrawablePadding(size / 2);
                        return row;
                    }
                };
                AlertDialog themesDialog = DialogUtil.showHorizontal(dialog.setAdapter(adapter, (d, index) -> {
                    button.setEnabled(false);
                    builtIns.setSelectionRequired(false);
                    for (int i = 0; i < builtIns.getChildCount(); i++) builtIns.getChildAt(i).setEnabled(false);
                    AppExecutors.io().execute(() -> {
                        boolean imported = ThemePacks.importAndSelect(app, entries.get(index));
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            if (activity.isFinishing() || activity.isDestroyed()) return;
                            button.setEnabled(true);
                            for (int i = 0; i < builtIns.getChildCount(); i++) builtIns.getChildAt(i).setEnabled(true);
                            if (!imported) {
                                builtIns.setSelectionRequired(ThemePacks.active(activity) == null);
                                MpFeedback.show(activity, activity.getString(R.string.installed_theme_import_failed), null);
                                return;
                            }
                            builtIns.clearChecked();
                            updateInstalledThemeButton(button, ThemePacks.active(activity));
                            refreshTheme();
                        });
                    });
                }));
                applyChrome(themesDialog);
            });
        });
    }

    public void attach(ViewFinder settingsDialog) {
        for (int i = 0; i < 5; i++) {
            attachPage(i, settingsDialog);
        }
    }

    public void attachPage(int pageIndex, ViewFinder pageRoot) {
        if (pageRoot == null) return;
        SharedPreferences settings = PreferenceManager.getDefaultSharedPreferences(activity);
        switch (pageIndex) {
            case 0 -> bindFilesPage(pageRoot, settings);
            case 1 -> bindRootPage(pageRoot, settings);
            case 2 -> bindGeneralPage(pageRoot, settings);
            case 3 -> bindBehaviorPage(pageRoot, settings);
            case 4 -> bindOtherPage(pageRoot, settings);
        }
    }

    private void bindFilesPage(ViewFinder root, SharedPreferences settings) {
        setupFolderSettings(root, settings);
        setupFileOpsSettings(root, settings);
    }

    private void bindRootPage(ViewFinder root, SharedPreferences settings) {
        setupAccessSettings(root, settings);
    }

    private void bindGeneralPage(ViewFinder settingsDialog, SharedPreferences settings) {
        // Choose the color scheme: Automatic or one of five fixed M3 seeds.
        // The scheme marker is applied through one static overlay path, shared
        // by the theme manager and the accent setting.
        View accentRow = settingsDialog.findViewById(R.id.accentColorRow);
        TextView accentValue = settingsDialog.findViewById(R.id.accentColorValue);
        boolean pureBlack = ThemeRegistry.isPureBlackTheme(activity);
        View.OnClickListener accentClick = v ->
                io.github.abdurazaaqmohammed.ui.common.theme.ColorSchemeDialog.show(
                        activity, this::refreshTheme);
        if (accentRow != null) {
            accentRow.setEnabled(!pureBlack);
            accentRow.setClickable(!pureBlack);
            accentRow.setAlpha(pureBlack ? 0.5f : 1.0f);
            accentRow.setOnClickListener(pureBlack ? null : accentClick);
        }
        if (accentValue != null) {
            Runnable refreshAccent = () -> accentValue.setText(
                    ThemeRegistry.currentAccentLabel(activity));
            refreshAccent.run();
            if (accentRow != null && !pureBlack) {
                accentRow.setOnLongClickListener(v -> {
                    refreshAccent.run();
                    return true;
                });
            }
        }

        MaterialButtonToggleGroup themeButtons = settingsDialog.findViewById(R.id.themeToggleGroup);
        String currentThemeId = ThemeRegistry.getCurrentId(activity);
        MaterialButton installedThemes = settingsDialog.findViewById(R.id.installedThemesButton);
        TextView themeTitle = settingsDialog.findViewById(R.id.themeCardTitle);
        themeTitle.setText(ThemeRegistry.packLabel(activity, "settings.theme", themeTitle.getText()));
        ThemePacks.Snapshot activePack = ThemePacks.active(activity);
        updateInstalledThemeButton(installedThemes, activePack);
        installedThemes.setOnClickListener(v -> showInstalledThemes(installedThemes, themeButtons));
        View myThemes = settingsDialog.findViewById(R.id.myThemesButton);
        if (myThemes != null) myThemes.setOnClickListener(v ->
                io.github.abdurazaaqmohammed.ui.common.theme.ThemeEditorDialog.show(
                        activity, externalSettingLauncher, () -> {
                            ThemePacks.Snapshot selectedPack = ThemePacks.active(activity);
                            themeButtons.setSelectionRequired(selectedPack == null);
                            if (selectedPack != null) themeButtons.clearChecked();
                            updateInstalledThemeButton(installedThemes, selectedPack);
                            refreshTheme();
                        }));
        View appIcon = settingsDialog.findViewById(R.id.appIconButton);
        if (appIcon != null) appIcon.setOnClickListener(v ->
                io.github.abdurazaaqmohammed.ui.main.LauncherIconDialog.show(activity));
        CompoundButton shortcutAppBadgeToggle = settingsDialog.findViewById(R.id.shortcutAppBadgeToggle);
        if (shortcutAppBadgeToggle != null) {
            shortcutAppBadgeToggle.setChecked(
                    io.github.abdurazaaqmohammed.ui.common.util.ShortcutIcons.showAppBadge(activity));
            shortcutAppBadgeToggle.setOnCheckedChangeListener((v, checked) -> {
                io.github.abdurazaaqmohammed.ui.common.util.ShortcutIcons.setShowAppBadge(activity, checked);
                io.github.abdurazaaqmohammed.feature.system.ToolShortcuts.refreshPinnedToolShortcuts(activity);
            });
        }
        themeButtons.setSelectionRequired(activePack == null);
        if (activePack != null) {
            themeButtons.clearChecked();
        } else if (BuiltInThemes.LIGHT_ID.equals(currentThemeId)) {
            themeButtons.check(R.id.lightThemeButton);
        } else if (BuiltInThemes.DARK_ID.equals(currentThemeId)) {
            themeButtons.check(R.id.darkThemeButton);
        } else if (BuiltInThemes.BLACK_ID.equals(currentThemeId)) {
            themeButtons.check(R.id.blackThemeButton);
        } else {
            themeButtons.check(R.id.systemThemeButton);
        }
        for (int i = 0; i < themeButtons.getChildCount(); i++) {
            View child = themeButtons.getChildAt(i);
            if (child instanceof MaterialButton) {
                child.setOnLongClickListener(v3 -> {
                    int buttonId = v3.getId();
                    if (buttonId == R.id.lightThemeButton) {
                        MpFeedback.show(activity, activity.getString(R.string.light_theme), null);
                    } else if (buttonId == R.id.darkThemeButton) {
                        MpFeedback.show(activity, activity.getString(R.string.dark_theme), null);
                    } else if (buttonId == R.id.blackThemeButton) {
                        MpFeedback.show(activity, activity.getString(R.string.black_theme), null);
                    } else if (buttonId == R.id.systemThemeButton) {
                        MpFeedback.show(activity, activity.getString(R.string.system_theme), null);
                    }
                    return true;
                });
            }
        }

        themeButtons.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                String pluginId;
                boolean system = false;
                if (checkedId == R.id.lightThemeButton) {
                    themeButtons.check(R.id.lightThemeButton);
                    pluginId = BuiltInThemes.LIGHT_ID;
                } else if (checkedId == R.id.darkThemeButton) {
                    themeButtons.check(R.id.darkThemeButton);
                    pluginId = BuiltInThemes.DARK_ID;
                } else if (checkedId == R.id.blackThemeButton) {
                    themeButtons.check(R.id.blackThemeButton);
                    pluginId = BuiltInThemes.BLACK_ID;
                } else {
                    system = true;
                    themeButtons.check(R.id.systemThemeButton);
                    pluginId = BuiltInThemes.SYSTEM_DEFAULT_ID;
                }
                ThemePacks.deactivate(activity);
                group.setSelectionRequired(true);
                updateInstalledThemeButton(installedThemes, null);
                applySystemThemeFlag(system);
                ThemeRegistry.setCurrentId(activity, pluginId);
                settings.edit().putInt("theme", ThemeRegistry.currentStyleRes(activity)).apply();
                refreshTheme();
            }
        });

        setupAppearanceSettings(settingsDialog, settings);
        setupPaneHighlightSettings(settingsDialog, settings);
        setupFontSettings(settingsDialog, settings);
        setupLanguageSettings(settingsDialog);
    }

    private void bindBehaviorPage(ViewFinder settingsDialog, SharedPreferences settings) {
        setupHaptics(settingsDialog, settings);

        CompoundButton logSwitch = settingsDialog.findViewById(R.id.logToggle);
        logSwitch.setChecked(isLogEnabled());
        logSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> setLogEnabled(isChecked));

        CompoundButton playerModeSwitch = settingsDialog.findViewById(R.id.playerModeToggle);
        playerModeSwitch.setChecked(settings.getBoolean("player_open_activity", false));
        playerModeSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("player_open_activity", isChecked).apply());

        CompoundButton backNavigatesFoldersToggle = settingsDialog.findViewById(R.id.backNavigatesFoldersToggle);
        backNavigatesFoldersToggle.setChecked(settings.getBoolean("back_navigates_folders", true));
        backNavigatesFoldersToggle.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.edit().putBoolean("back_navigates_folders", isChecked).apply());

        CompoundButton independentWindowsToggle = settingsDialog.findViewById(R.id.independentWindowsToggle);
        if (independentWindowsToggle != null) {
            ConfirmingSwitch.Handle independentWindowsHandle = ConfirmingSwitch.attach(
                    independentWindowsToggle,
                    toggle -> BaseDialog.builder(activity)
                            .setTitle(R.string.multi_activity_windows_warning_title)
                            .setMessage(R.string.multi_activity_windows_warning_message),
                    R.string.multi_activity_windows_enable,
                    () -> {
                        UiPrefs.setMultiWindow(activity, true);
                        EditorTasks.updateRecentsVisibility(activity, true);
                    },
                    () -> {
                        // Cancel/dismiss of the confirmation dialog also runs this
                        // callback; only sync tasks when the setting actually changes.
                        if (UiPrefs.isMultiWindow(activity)) {
                            UiPrefs.setMultiWindow(activity, false);
                            EditorTasks.updateRecentsVisibility(activity, false);
                        }
                    });
            independentWindowsHandle.setCheckedQuietly(UiPrefs.isMultiWindow(activity));
        }

        CompoundButton askBookmarkTabToggle = settingsDialog.findViewById(R.id.askBookmarkTabToggle);
        askBookmarkTabToggle.setChecked(settings.getBoolean("ask_bookmark_tab", false));
        askBookmarkTabToggle.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("ask_bookmark_tab", isChecked).apply());

        CompoundButton sidebarBookmarksToggle = settingsDialog.findViewById(R.id.sidebarBookmarksToggle);
        sidebarBookmarksToggle.setChecked(settings.getBoolean("sidebar_show_bookmarks", true));
        sidebarBookmarksToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.edit().putBoolean("sidebar_show_bookmarks", isChecked).apply();
            refreshSidebar();
        });

        CompoundButton sidebarBookmarkGroupsToggle = settingsDialog.findViewById(R.id.sidebarBookmarkGroupsToggle);
        sidebarBookmarkGroupsToggle.setChecked(settings.getBoolean("sidebar_show_bookmark_groups", false));
        sidebarBookmarkGroupsToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.edit().putBoolean("sidebar_show_bookmark_groups", isChecked).apply();
            refreshSidebar();
        });

        CompoundButton sidebarPluginsToggle = settingsDialog.findViewById(R.id.sidebarPluginsToggle);
        sidebarPluginsToggle.setChecked(settings.getBoolean("sidebar_show_plugins", false));
        sidebarPluginsToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.edit().putBoolean("sidebar_show_plugins", isChecked).apply();
            refreshSidebar();
        });

        CompoundButton sidebarHideHeadersToggle = settingsDialog.findViewById(R.id.sidebarHideHeadersToggle);
        if (sidebarHideHeadersToggle != null) {
            sidebarHideHeadersToggle.setChecked(settings.getBoolean("sidebar_hide_section_headers", false));
            sidebarHideHeadersToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                settings.edit().putBoolean("sidebar_hide_section_headers", isChecked).apply();
                refreshSidebar();
            });
        }

        CompoundButton rightMenuHideHeadersToggle = settingsDialog.findViewById(R.id.rightMenuHideHeadersToggle);
        if (rightMenuHideHeadersToggle != null) {
            rightMenuHideHeadersToggle.setChecked(settings.getBoolean("right_menu_hide_section_headers", false));
            rightMenuHideHeadersToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                settings.edit().putBoolean("right_menu_hide_section_headers", isChecked).apply();
                refreshRightMenu();
            });
        }

        View minimizedMenuRoot = settingsDialog.findViewById(R.id.minimizedProcessesMenuSelect);
        if (minimizedMenuRoot != null) {
            String[] menuSides = {
                    activity.getString(R.string.shortcut_cat_right),
                    activity.getString(R.string.shortcut_cat_left)
            };
            AutoCompleteTextView minimizedMenuTv = MpFields.attachSelect(minimizedMenuRoot,
                    activity.getString(R.string.minimized_processes_menu_side)).input;
            minimizedMenuTv.setAdapter(dropdownAdapter(menuSides));
            minimizedMenuTv.setText(menuSides[UiPrefs.isMinimizedProcessesInLeftMenu(activity) ? 1 : 0], false);
            minimizedMenuTv.setOnItemClickListener((p, v, pos, id) -> {
                UiPrefs.setMinimizedProcessesMenuSide(activity,
                        pos == 1 ? UiPrefs.MINIMIZED_MENU_LEFT : UiPrefs.MINIMIZED_MENU_RIGHT);
                if (host != null) host.refreshMinimizedProcessesUi();
            });
        }

        View minimizedDisplayRoot = settingsDialog.findViewById(R.id.minimizedProcessesDisplaySelect);
        if (minimizedDisplayRoot != null) {
            String[] displayModes = {
                    activity.getString(R.string.minimized_display_grouped),
                    activity.getString(R.string.minimized_display_individual)
            };
            AutoCompleteTextView minimizedDisplayTv = MpFields.attachSelect(minimizedDisplayRoot,
                    activity.getString(R.string.minimized_processes_display_mode)).input;
            minimizedDisplayTv.setAdapter(dropdownAdapter(displayModes));
            minimizedDisplayTv.setText(displayModes[UiPrefs.isMinimizedProcessesIndividual(activity) ? 1 : 0], false);
            minimizedDisplayTv.setOnItemClickListener((p, v, pos, id) -> {
                UiPrefs.setMinimizedProcessesDisplayMode(activity,
                        pos == 1 ? UiPrefs.MINIMIZED_DISPLAY_INDIVIDUAL : UiPrefs.MINIMIZED_DISPLAY_GROUPED);
                if (host != null) host.refreshMinimizedProcessesUi();
            });
        }

        EditText searchHistoryLimitEt = settingsDialog.findViewById(R.id.searchHistoryLimitEt);
        if (searchHistoryLimitEt != null) {
            int limit = settings.getInt("search_history_limit", 50);
            searchHistoryLimitEt.setText(String.valueOf(limit));
        }

        setupInstallInfoSetting(settingsDialog);

        CompoundButton autosign = settingsDialog.findViewById(R.id.autosign);
        autosign.setChecked(settings.getBoolean("autosign", true));
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.edit().putBoolean("autosign", isChecked).apply());
        // Signature options are embedded in the Signing card instead of the old
        // "Sign Settings" dialog button; every change persists immediately.
        View signingCard = settingsDialog.findViewById(R.id.sectionSigningCard);
        if (signingCard != null) SignatureKeyDialog.bindLive(activity, signingCard);
    }

    private void bindOtherPage(ViewFinder settingsDialog, SharedPreferences settings) {
        View checkUpdateNow = settingsDialog.findViewById(R.id.checkUpdateNow);
        CompoundButton updateSwitch = settingsDialog.findViewById(R.id.checkUpdatesToggle);
        boolean checkForUpdates = isCheckForUpdates();
        updateSwitch.setChecked(checkForUpdates);
        updateSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            setCheckForUpdates(isChecked);
            checkUpdateNow.setVisibility(isChecked ? View.GONE : View.VISIBLE);
        });
        checkUpdateNow.setVisibility(checkForUpdates ? View.GONE : View.VISIBLE);
        checkUpdateNow.setOnClickListener(v1 -> UpdateUtil.checkForUpdates(true, activity));

        CompoundButton autoBackupSwitch = settingsDialog.findViewById(R.id.autoBackupSettingsSwitch);
        autoBackupPathText = settingsDialog.findViewById(R.id.autoBackupPathText);
        updateAutoBackupPathText();
        if (autoBackupSwitch != null) {
            autoBackupSwitch.setOnCheckedChangeListener(null);
            autoBackupSwitch.setChecked(SettingsAutoBackupManager.isAutoBackupEnabled(activity));
            autoBackupSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                    SettingsAutoBackupManager.setAutoBackupEnabled(activity, isChecked));
        }

        CompoundButton soEditorExtraSwitch = settingsDialog.findViewById(R.id.soEditorShowExtraSwitch);
        if (soEditorExtraSwitch != null) {
            soEditorExtraSwitch.setOnCheckedChangeListener(null);
            soEditorExtraSwitch.setChecked(UiPrefs.soEditorShowExtra(activity));
            soEditorExtraSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                    UiPrefs.setSoEditorShowExtra(activity, isChecked));
        }

        View btnCloudBackupNow = settingsDialog.findViewById(R.id.btn_cloud_backup_now);
        if (btnCloudBackupNow != null) {
            btnCloudBackupNow.setOnClickListener(v -> performCloudBackupNow(v));
        }

        View btnExport = settingsDialog.findViewById(R.id.btn_export_settings);
        if (btnExport != null) btnExport.setOnClickListener(v -> performExportSettings());
        View btnImport = settingsDialog.findViewById(R.id.btn_import_settings);
        if (btnImport != null) btnImport.setOnClickListener(v -> performImportSettings());

        setupBottomAndSelectionBarSettings(settingsDialog);
        setupClearCache(settingsDialog);

        settingsDialog.findViewById(R.id.about).setOnClickListener(v -> new UIHelper(activity).showAboutDialog());
        setupPacksSection(settingsDialog);
        setupPluginSettings(settingsDialog, settings);
    }

    private void setupBottomAndSelectionBarSettings(ViewFinder root) {
        Runnable onHostRefresh = () -> {
            if (host != null) host.refreshBottomBar();
        };

        Runnable refreshNormal = bindConfigurableBarCard(
                root,
                BarScope.NORMAL,
                R.id.bottomBarButtonsContainer,
                R.id.btnAddBottomBarButton,
                R.id.btnResetBottomBarButtons,
                R.string.bottom_bar_reset_confirm,
                onHostRefresh
        );

        Runnable refreshSelection = bindConfigurableBarCard(
                root,
                BarScope.SELECTION,
                R.id.selectionBarButtonsContainer,
                R.id.btnAddSelectionBarButton,
                R.id.btnResetSelectionBarButtons,
                R.string.selection_bar_reset_confirm,
                onHostRefresh
        );

        Runnable refreshOverflow = setupOverflowModeSettings(root, onHostRefresh);

        refreshBottomBarsUi = () -> {
            if (refreshNormal != null) refreshNormal.run();
            if (refreshSelection != null) refreshSelection.run();
            if (refreshOverflow != null) refreshOverflow.run();
            onHostRefresh.run();
        };

        if (BottomBarShortcutCatalog.peekCachedActions() == null) {
            final Context appCtx = activity.getApplicationContext();
            AppExecutors.io().execute(() -> {
                BottomBarShortcutCatalog.getActionsCached(appCtx);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (refreshNormal != null) refreshNormal.run();
                });
            });
        }
    }

    private Runnable bindConfigurableBarCard(ViewFinder root, BarScope scope,
                                             int containerId, int addBtnId, int resetBtnId,
                                             int resetConfirmRes, Runnable onHostRefresh) {
        LinearLayout container = root.findViewById(containerId);
        MaterialButton addButton = root.findViewById(addBtnId);
        MaterialButton resetButton = root.findViewById(resetBtnId);
        if (container == null) return null;

        LayoutInflater inflater = LayoutInflater.from(activity);
        Runnable[] refresh = new Runnable[1];
        Runnable applyChange = () -> {
            if (refresh[0] != null) refresh[0].run();
            if (onHostRefresh != null) onHostRefresh.run();
        };

        refresh[0] = () -> {
            List<BottomBarItems.Item> items = BottomBarButtonCatalog.load(activity, scope);
            container.removeAllViews();
            for (int i = 0; i < items.size(); i++) {
                final BottomBarItems.Item item = items.get(i);
                final int index = i;
                View row = inflater.inflate(R.layout.item_bottom_bar_button_row, container, false);
                ImageView icon = row.findViewById(R.id.bottomBarButtonIcon);
                TextView title = row.findViewById(R.id.bottomBarButtonTitle);
                TextView summary = row.findViewById(R.id.bottomBarButtonSummary);
                View up = row.findViewById(R.id.bottomBarButtonUp);
                View down = row.findViewById(R.id.bottomBarButtonDown);
                View remove = row.findViewById(R.id.bottomBarButtonRemove);

                icon.setImageResource(BottomBarButtonCatalog.iconForItem(activity, item));
                title.setText(BottomBarButtonCatalog.titleForItem(activity, item));
                summary.setText(BottomBarButtonCatalog.summaryForItem(activity, scope, item));

                setRowControlActive(up, index > 0);
                setRowControlActive(down, index < items.size() - 1);
                setRowControlActive(remove, items.size() > 1);

                row.setOnClickListener(v -> {
                    Set<String> unavailable = new HashSet<>();
                    for (BottomBarItems.Item other : items) {
                        if (!other.equals(item)) unavailable.add(other.rawValue());
                    }
                    BottomBarButtonPickerDialog.showEdit(
                            activity,
                            scope,
                            item,
                            unavailable,
                            picked -> {
                                List<BottomBarItems.Item> updated = new ArrayList<>(items);
                                updated.set(index, picked);
                                BottomBarButtonCatalog.save(activity, scope, updated);
                                applyChange.run();
                            },
                            applyChange
                    );
                });
                up.setOnClickListener(v -> {
                    if (index > 0) moveBarButton(scope, items, index, -1, applyChange);
                });
                down.setOnClickListener(v -> {
                    if (index < items.size() - 1) moveBarButton(scope, items, index, 1, applyChange);
                });
                remove.setOnClickListener(v -> {
                    if (items.size() <= 1) {
                        MpFeedback.show(activity, activity.getString(R.string.bottom_bar_min_buttons), null);
                        return;
                    }
                    List<BottomBarItems.Item> updated = new ArrayList<>(items);
                    updated.remove(index);
                    BottomBarButtonCatalog.save(activity, scope, updated);
                    applyChange.run();
                });
                container.addView(row);
            }
            if (addButton != null) {
                addButton.setEnabled(items.size() < BottomBarItems.MAX_BUTTONS);
            }
            if (resetButton != null) {
                boolean hasCustomShortcuts = scope == BarScope.NORMAL
                        ? BottomBarShortcutCatalog.hasAnyCustom(activity)
                        : BottomBarShortcutCatalog.hasAnyCustomSelection(activity);
                resetButton.setEnabled(!BottomBarButtonCatalog.isDefault(scope, items) || hasCustomShortcuts);
            }
        };

        if (addButton != null) {
            addButton.setOnClickListener(v -> {
                List<BottomBarItems.Item> items = BottomBarButtonCatalog.load(activity, scope);
                if (items.size() >= BottomBarItems.MAX_BUTTONS) {
                    MpFeedback.show(activity, activity.getString(R.string.bottom_bar_max_reached), null);
                    return;
                }
                Set<String> unavailable = new HashSet<>();
                for (BottomBarItems.Item item : items) unavailable.add(item.rawValue());
                BottomBarButtonPickerDialog.showAdd(activity, scope, unavailable, picked -> {
                    List<BottomBarItems.Item> updated = new ArrayList<>(items);
                    updated.add(picked);
                    BottomBarButtonCatalog.save(activity, scope, updated);
                    applyChange.run();
                });
            });
        }

        if (resetButton != null) {
            resetButton.setOnClickListener(v -> {
                AlertDialog resetDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                        .setTitle(R.string.bottom_bar_reset)
                        .setMessage(resetConfirmRes)
                        .setPositiveButton(R.string.reset, (dialog, which) -> {
                            BottomBarButtonCatalog.reset(activity, scope);
                            applyChange.run();
                        })
                        .setNegativeButton(android.R.string.cancel, null));
                applyChrome(resetDialog);
            });
        }

        refresh[0].run();
        return refresh[0];
    }

    private Runnable setupOverflowModeSettings(ViewFinder root, Runnable onHostRefresh) {
        RadioGroup group = root.findViewById(R.id.bottomBarOverflowGroup);
        if (group == null) return null;

        final boolean[] programmatic = {false};
        Runnable syncSelection = () -> {
            programmatic[0] = true;
            BottomBarOverflowMode mode = BottomBarButtonCatalog.loadOverflowMode(activity);
            int targetId = switch (mode) {
                case TWO_ROWS -> R.id.overflowModeTwoRows;
                case SHRINK -> R.id.overflowModeShrink;
                default -> R.id.overflowModeScroll;
            };
            if (group.getCheckedRadioButtonId() != targetId) {
                group.check(targetId);
            }
            programmatic[0] = false;
        };

        syncSelection.run();
        group.setOnCheckedChangeListener((g, checkedId) -> {
            if (programmatic[0]) return;
            BottomBarOverflowMode mode = BottomBarOverflowMode.SCROLL;
            if (checkedId == R.id.overflowModeTwoRows) mode = BottomBarOverflowMode.TWO_ROWS;
            else if (checkedId == R.id.overflowModeShrink) mode = BottomBarOverflowMode.SHRINK;
            BottomBarButtonCatalog.saveOverflowMode(activity, mode);
            if (onHostRefresh != null) onHostRefresh.run();
        });
        return syncSelection;
    }

    private void moveBarButton(BarScope scope, List<BottomBarItems.Item> items, int index, int delta,
                               Runnable applyChange) {
        int target = index + delta;
        if (target < 0 || target >= items.size()) return;
        List<BottomBarItems.Item> updated = new ArrayList<>(items);
        BottomBarItems.Item moved = updated.get(index);
        updated.set(index, updated.get(target));
        updated.set(target, moved);
        BottomBarButtonCatalog.save(activity, scope, updated);
        if (applyChange != null) applyChange.run();
    }

    private static void setRowControlActive(View view, boolean active) {
        if (view == null) return;
        // Keep the control clickable so a tap at a boundary never falls through
        // to the row's "replace action" handler; listeners guard the bounds.
        view.setAlpha(active ? 1f : 0.38f);
    }

    public void persist(ViewFinder root) {
        saveSuCommand(root);
        View dateSelect = root.findViewById(R.id.dateFormatSelect);
        if (dateSelect != null) {
            saveDateFormat(MpFields.resolveSelect(dateSelect).input);
        }
        saveSearchHistoryLimit(root);
        refreshFileLists();
    }

    private void setupHaptics(ViewFinder root, SharedPreferences settings) {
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
                settings.edit().putBoolean(key, checked).apply();
                if (checked) Haptics.perform(button,
                        Haptics.Event.ACTION);
            });
        }
    }

    private void setupPacksSection(ViewFinder root) {
        View headerRow = root.findViewById(R.id.packsHeaderRow);
        View content = root.findViewById(R.id.packsContent);
        ImageView expandIcon = (ImageView) root.findViewById(R.id.packsExpandIcon);
        LinearLayout list = (LinearLayout) root.findViewById(R.id.packsListContainer);
        View downloadAll = root.findViewById(R.id.btnDownloadAllMissingPacks);
        if (headerRow == null || content == null || list == null) return;

        Runnable refresh = new Runnable() {
            @Override
            public void run() {
                renderPacksList(list, downloadAll, this);
            }
        };

        headerRow.setOnClickListener(v -> {
            boolean expanded = content.getVisibility() == View.VISIBLE;
            content.setVisibility(expanded ? View.GONE : View.VISIBLE);
            if (expandIcon != null) {
                expandIcon.setRotation(expanded ? 0f : 90f);
            }
            if (!expanded) {
                refresh.run();
            }
        });

        if (downloadAll != null) {
            downloadAll.setOnClickListener(v -> {
                io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.showDownloadSelector(activity, () -> refresh.run());
            });
        }
        refresh.run();
    }

    private void renderPacksList(LinearLayout container, View downloadAllButton, Runnable refresh) {
        final Context app = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            java.util.ArrayList<PackRow> rows = new java.util.ArrayList<>();

            // Tool packs from catalog.
            java.util.HashSet<String> hiddenToolPacks = new java.util.HashSet<>(
                    java.util.Arrays.asList("media", "device", "network", "math", "text", "notes", "random"));
            for (io.github.abdurazaaqmohammed.plugins.packs.PackDescriptor pack
                    : io.github.abdurazaaqmohammed.plugins.packs.PackCatalog.load(app)) {
                if (pack == null || !pack.supportsDevice()) continue;
                if (pack.id != null && hiddenToolPacks.contains(pack.id)) continue;
                boolean installed = io.github.abdurazaaqmohammed.plugins.packs.PackManager.isInstalled(app, pack.id);
                long size = installed ? fileSize(io.github.abdurazaaqmohammed.plugins.packs.PackManager.packFile(app, pack.id)) : 0L;
                String name = (pack.title != null && !pack.title.isEmpty()) ? pack.title : pack.id;
                rows.add(new PackRow(name, pack.description, installed, size, -1L, () -> {
                    io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleToolPack(activity, pack, refresh);
                }, () -> {
                    confirmDeletePack(name, size, () -> {
                        io.github.abdurazaaqmohammed.plugins.packs.PackManager.uninstallPack(app, pack.id);
                        showPackDeleted(name, true, refresh);
                    });
                }));
            }

            // MuPDF reader pack.
            boolean mupdfInstalled = io.github.abdurazaaqmohammed.feature.reader.MupdfPack.isInstalled(app);
            long mupdfSize = mupdfInstalled ? fileSize(io.github.abdurazaaqmohammed.feature.reader.MupdfPack.libraryFile(app)) : 0L;
            rows.add(new PackRow(activity.getString(R.string.packs_item_mupdf),
                    "",
                    mupdfInstalled, mupdfSize, io.github.abdurazaaqmohammed.feature.reader.MupdfPack.AAR_SIZE,
                    () -> io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleMupdf(activity, refresh),
                    () -> confirmDeletePack(activity.getString(R.string.packs_item_mupdf), mupdfSize, () -> {
                        deleteFileOrDir(io.github.abdurazaaqmohammed.feature.reader.MupdfPack.libraryFile(app).getParentFile());
                        showPackDeleted(activity.getString(R.string.packs_item_mupdf), true, refresh);
                    })));

            // AAPT2 binary.
            boolean aapt2Installed = io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager.isDownloaded(app);
            java.io.File aapt2File = io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager.binary(app);
            long aapt2Size = aapt2File != null ? fileSize(aapt2File) : 0L;
            rows.add(new PackRow(activity.getString(R.string.packs_item_aapt2),
                    activity.getString(R.string.build_res_engine_aapt2),
                    aapt2Installed, aapt2Size, -1L,
                    () -> io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleAapt2(activity, refresh),
                    () -> confirmDeletePack(activity.getString(R.string.packs_item_aapt2), aapt2Size, () -> {
                        deleteAapt2(app);
                        showPackDeleted(activity.getString(R.string.packs_item_aapt2), true, refresh);
                    })));

            // Video codec pack.
            boolean codecInstalled = io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.isInstalled(app);
            long codecSize = codecInstalled ? dirSize(io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.directory(app)) : 0L;
            rows.add(new PackRow(activity.getString(R.string.packs_item_codec),
                    "",
                    codecInstalled, codecSize, io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.archiveBytes(),
                    () -> io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleCodec(activity, refresh),
                    () -> confirmDeletePack(activity.getString(R.string.packs_item_codec), codecSize, () -> {
                        deleteFileOrDir(io.github.abdurazaaqmohammed.ui.viewer.CodecPackManager.directory(app));
                        showPackDeleted(activity.getString(R.string.packs_item_codec), true, refresh);
                    })));

            // Language packs.
            rows.add(PackRow.header(activity.getString(R.string.packs_section_languages)));
            for (String packName : io.github.abdurazaaqmohammed.i18n.LanguagePacks.availablePackNames()) {
                boolean installed = io.github.abdurazaaqmohammed.i18n.LanguagePacks.isInstalled(app, packName);
                java.io.File lf = io.github.abdurazaaqmohammed.i18n.LanguagePacks.packFile(app, packName);
                long size = installed ? fileSize(lf) : 0L;
                String label = languagePackLabel(packName);
                rows.add(new PackRow(label, "", installed, size, -1L,
                        () -> io.github.abdurazaaqmohammed.plugins.packs.PackDownloadHelper.downloadSingleLanguage(activity, packName, refresh),
                        () -> confirmDeletePack(label, size, () -> {
                            boolean ok = deleteLanguagePack(app, packName);
                            showPackDeleted(label, ok, refresh);
                        })));
            }

            AppExecutors.runOnUiIfAlive(activity, () -> {
                container.removeAllViews();
                int padV = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 6);
                for (PackRow row : rows) {
                    if (row.isHeader) {
                        container.addView(buildPackHeaderView(row, padV));
                    } else {
                        container.addView(buildPackRowView(row, padV));
                    }
                }
                if (downloadAllButton != null) {
                    boolean anyMissing = false;
                    for (PackRow row : rows) { if (!row.isHeader && !row.installed) { anyMissing = true; break; } }
                    downloadAllButton.setEnabled(anyMissing);
                }
            });
        });
    }

    private View buildPackHeaderView(PackRow row, int padV) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int topPad = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 10);
        wrap.setPadding(0, topPad, 0, padV);

        View divider = new View(activity);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 1)));
        divLp.bottomMargin = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 8);
        divider.setLayoutParams(divLp);
        android.util.TypedValue tv = new android.util.TypedValue();
        int dividerColor = activity.getTheme().resolveAttribute(
                com.google.android.material.R.attr.colorOutlineVariant, tv, true) ? tv.data : 0x33888888;
        divider.setBackgroundColor(dividerColor);
        wrap.addView(divider);

        TextView title = new TextView(activity);
        title.setText(row.name);
        title.setTextAppearance(R.style.TextAppearance_MPManager_TitleSmall);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        AppFont.applyTo(title);
        wrap.addView(title);
        return wrap;
    }

    private View buildPackRowView(PackRow row, int padV) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, padV, 0, padV);

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textCol.setLayoutParams(textLp);

        TextView name = new TextView(activity);
        name.setText(row.name);
        name.setTextAppearance(R.style.TextAppearance_MPManager_BodyLarge);
        AppFont.applyTo(name);
        textCol.addView(name);

        TextView status = new TextView(activity);
        String statusText;
        if (row.installed) {
            statusText = activity.getString(R.string.packs_installed_size,
                    android.text.format.Formatter.formatShortFileSize(activity, row.size));
        } else if (row.downloadSize > 0L) {
            statusText = activity.getString(R.string.packs_not_installed_size,
                    android.text.format.Formatter.formatShortFileSize(activity, row.downloadSize));
        } else {
            statusText = activity.getString(R.string.packs_not_installed);
        }
        if (row.description != null && !row.description.isEmpty()) {
            statusText = statusText + " - " + row.description;
        }
        status.setText(statusText);
        status.setTextAppearance(R.style.TextAppearance_MPManager_BodySmall);
        AppFont.applyTo(status);
        textCol.addView(status);

        top.addView(textCol);

        com.google.android.material.button.MaterialButton actionBtn = UiButtons.create(activity,
                row.installed ? R.string.packs_delete : R.string.packs_download,
                row.installed ? UiButtons.Variant.OUTLINED : UiButtons.Variant.TONAL);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.setMarginStart(io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 8));
        actionBtn.setLayoutParams(btnLp);
        actionBtn.setOnClickListener(v -> {
            if (row.installed) {
                row.deleteAction.run();
            } else {
                row.downloadAction.run();
            }
        });
        top.addView(actionBtn);

        wrap.addView(top);
        return wrap;
    }

    private static final class PackRow {
        final String name;
        final String description;
        final boolean installed;
        final long size;
        final long downloadSize;
        final boolean isHeader;
        final Runnable downloadAction;
        final Runnable deleteAction;

        PackRow(String name, String description, boolean installed, long size, long downloadSize,
                Runnable downloadAction, Runnable deleteAction) {
            this.name = name;
            this.description = description;
            this.installed = installed;
            this.size = size;
            this.downloadSize = downloadSize;
            this.isHeader = false;
            this.downloadAction = downloadAction;
            this.deleteAction = deleteAction;
        }

        static PackRow header(String name) {
            PackRow r = new PackRow(name, "", false, 0L, -1L, null, null);
            return new PackRow(name, "", false, 0L, -1L, null, null, true);
        }

        private PackRow(String name, String description, boolean installed, long size, long downloadSize,
                Runnable downloadAction, Runnable deleteAction, boolean isHeader) {
            this.name = name;
            this.description = description;
            this.installed = installed;
            this.size = size;
            this.downloadSize = downloadSize;
            this.isHeader = isHeader;
            this.downloadAction = downloadAction;
            this.deleteAction = deleteAction;
        }
    }

    private void confirmDeletePack(String name, long size, Runnable onConfirm) {
        String sizeText = android.text.format.Formatter.formatShortFileSize(activity, Math.max(0L, size));
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.packs_delete)
                .setMessage(activity.getString(R.string.packs_delete_confirm, name, sizeText))
                .setPositiveButton(R.string.packs_delete, (d, w) -> AppExecutors.io().execute(onConfirm))
                .setNegativeButton(android.R.string.cancel, null));
        // Keep fonts consistent with the rest of the app.
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    private void showPackDeleted(String name, boolean ok, Runnable refresh) {
        AppExecutors.runOnUiIfAlive(activity, () -> {
            MpFeedback.show(activity, activity.getString(ok ? R.string.packs_deleted_name : R.string.packs_delete_failed_name, name), null);
            refresh.run();
        });
    }

    private static long fileSize(java.io.File file) {
        if (file == null || !file.exists() || !file.isFile()) return 0L;
        return Math.max(0L, file.length());
    }

    private static long dirSize(java.io.File dir) {
        if (dir == null || !dir.exists()) return 0L;
        if (dir.isFile()) return Math.max(0L, dir.length());
        long total = 0L;
        java.io.File[] children = dir.listFiles();
        if (children == null) return 0L;
        for (java.io.File child : children) {
            total += child.isDirectory() ? dirSize(child) : Math.max(0L, child.length());
        }
        return total;
    }

    private static void deleteFileOrDir(java.io.File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            java.io.File[] children = file.listFiles();
            if (children != null) {
                for (java.io.File child : children) deleteFileOrDir(child);
            }
        }
        try { file.delete(); } catch (Exception ignored) {}
    }

    private static void deleteAapt2(Context app) {
        java.io.File bin = io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager.binary(app);
        if (bin != null) {
            deleteFileOrDir(bin.getParentFile());
        } else {
            // Fallback: remove the whole aapt2 cache dir.
            deleteFileOrDir(new java.io.File(app.getNoBackupFilesDir(), "aapt2"));
        }
    }

    private static boolean deleteLanguagePack(Context app, String packName) {
        java.io.File file = io.github.abdurazaaqmohammed.i18n.LanguagePacks.packFile(app, packName);
        boolean deleted = !file.exists() || file.delete();
        try {
            // Clear in-memory cache by reloading active pack; simplest safe nudge.
            io.github.abdurazaaqmohammed.i18n.LanguagePacks.clearCache(packName);
        } catch (Throwable ignored) {
            // If no clearCache method, ignore; file deletion is the source of truth.
        }
        return deleted;
    }

    private static String languagePackLabel(String packName) {
        String tag = io.github.abdurazaaqmohammed.i18n.LanguagePacks.tagForPackName(packName);
        if (tag == null) return packName;
        java.util.Locale locale = java.util.Locale.forLanguageTag(tag);
        String name = locale.getDisplayName(java.util.Locale.getDefault());
        if (name == null || name.isEmpty() || name.equalsIgnoreCase(tag)) {
            name = locale.getDisplayName(java.util.Locale.ENGLISH);
        }
        if (name == null || name.isEmpty()) return tag;
        return name + " (" + tag + ")";
    }

    /**
     * Appends the third-party "Plugins" section: one switch per
     * {@link SettingToggle} (persisted in DefaultSharedPreferences under the
     * key the plugin declares) and one button per {@link SettingAction}.
     * No section is added when no plugin contributes settings.
     */
    private void setupPluginSettings(ViewFinder root, SharedPreferences settings) {
        List<SettingToggle> toggles = ExtensionRegistry.settingToggles();
        List<SettingAction> actions = ExtensionRegistry.settingActions();
        renderPluginSettingsCard(root, settings, toggles, actions, new ArrayList<>());
        final Context appCtx = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<ExternalActions.Entry> external = new ArrayList<>();
            try {
                external = ExternalActions.settingEntries(appCtx);
                for (ExternalActions.Entry e : external) {
                    if (e != null) ExternalActions.migrateSetting(appCtx, e, settings);
                }
            } catch (Exception ignored) {
            }
            if (external.isEmpty()) return;
            final List<ExternalActions.Entry> loaded = external;
            AppExecutors.runOnUiIfAlive(activity, () ->
                    renderPluginSettingsCard(root, settings, toggles, actions, loaded));
        });
    }

    private void renderPluginSettingsCard(ViewFinder root, SharedPreferences settings,
                                          List<SettingToggle> toggles,
                                          List<SettingAction> actions,
                                          List<ExternalActions.Entry> external) {
        if ((toggles == null || toggles.isEmpty())
                && (actions == null || actions.isEmpty())
                && (external == null || external.isEmpty())) return;
        View rootView = root.findViewById(R.id.settingsRoot);
        if (!(rootView instanceof ViewGroup container)) return;
        View existingCard = root.findViewById(R.id.sectionPluginsCard);
        if (existingCard != null) container.removeView(existingCard);
        int pad = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dimen(
                activity, R.dimen.mp_card_padding);
        int spaceSm = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dimen(
                activity, R.dimen.mp_space_sm);
        int spaceXs = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dimen(
                activity, R.dimen.mp_space_xs);
        int radiusLg = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dimen(
                activity, R.dimen.mp_radius_lg);
        int surfaceColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorSurfaceContainer, 0);
        int onSurfaceColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, 0);
        int onSurfaceVariantColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurfaceVariant, 0);
        int primaryColor = MaterialColors.getColor(
                activity, androidx.appcompat.R.attr.colorPrimary, onSurfaceColor);

        MaterialCardView card = new MaterialCardView(activity);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = spaceSm;
        cardParams.bottomMargin = spaceSm;
        card.setLayoutParams(cardParams);
        card.setRadius(radiusLg);
        card.setCardBackgroundColor(surfaceColor);
        card.setStrokeWidth(0);
        card.setCardElevation(0);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        card.addView(box);

        TextView header = new TextView(activity);
        header.setText(activity.getString(R.string.plugins_section));
        header.setTextAppearance(R.style.TextAppearance_MPManager_SectionHeader);
        header.setTextColor(primaryColor);
        AppFont.applyTo(header);
        box.addView(header);

        if (toggles != null) {
            for (SettingToggle toggle : toggles) {
                if (toggle == null || toggle.key() == null) continue;
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowParams.topMargin = spaceSm;
                row.setLayoutParams(rowParams);

                LinearLayout texts = new LinearLayout(activity);
                texts.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textsParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                texts.setLayoutParams(textsParams);
                TextView title = new TextView(activity);
                title.setText(toggle.title() == null ? toggle.id() : toggle.title());
                title.setTextAppearance(R.style.TextAppearance_MPManager_BodyLarge);
                title.setTextColor(onSurfaceColor);
                AppFont.applyTo(title);
                texts.addView(title);
                if (toggle.summary() != null && !toggle.summary().isEmpty()) {
                    TextView summary = new TextView(activity);
                    summary.setText(toggle.summary());
                    summary.setTextAppearance(R.style.TextAppearance_MPManager_BodySmall);
                    summary.setTextColor(onSurfaceVariantColor);
                    AppFont.applyTo(summary);
                    texts.addView(summary);
                }
                row.addView(texts);

                MaterialSwitch sw = new MaterialSwitch(activity);
                sw.setChecked(settings.getBoolean(toggle.key(), toggle.defaultValue()));
                final String key = toggle.key();
                sw.setOnCheckedChangeListener((buttonView, isChecked) ->
                        settings.edit().putBoolean(key, isChecked).apply());
                row.addView(sw);
                box.addView(row);
            }
        }

        if (actions != null) {
            for (SettingAction action : actions) {
                if (action == null) continue;
                if (action.summary() != null && !action.summary().isEmpty()) {
                    TextView summary = new TextView(activity);
                    summary.setText(action.title() + "\n" + action.summary());
                    summary.setTextAppearance(R.style.TextAppearance_MPManager_BodySmall);
                    summary.setTextColor(onSurfaceVariantColor);
                    AppFont.applyTo(summary);
                    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    sp.topMargin = spaceSm;
                    summary.setLayoutParams(sp);
                    box.addView(summary);
                }
                MaterialButton btn = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.create(
                        activity,
                        action.buttonText() == null || action.buttonText().isEmpty()
                                ? (action.title() == null ? action.id() : action.title())
                                : action.buttonText(),
                        io.github.abdurazaaqmohammed.ui.common.util.UiButtons.Variant.TONAL);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bp.topMargin = spaceXs;
                btn.setLayoutParams(bp);
                btn.setOnClickListener(v -> {
                    try {
                        action.run(activity);
                    } catch (Exception ignored) {
                    }
                });
                box.addView(btn);
            }
        }

        // External (out-of-process) setting entries discovered by intent.
        try {
            for (ExternalActions.Entry e : external) {
                if (e == null) continue;
                final String key = ExternalActions.settingKey(e);
                final boolean isAction = ExternalActions.settingIsAction(e);
                String tl = TextUtils.isEmpty(e.title) ? e.id : e.title;
                if (!isAction) {
                    LinearLayout row = new LinearLayout(activity);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rowParams.topMargin = spaceSm;
                    row.setLayoutParams(rowParams);
                    TextView title = new TextView(activity);
                    title.setText(tl);
                    title.setTextAppearance(R.style.TextAppearance_MPManager_BodyLarge);
                    title.setTextColor(onSurfaceColor);
                    AppFont.applyTo(title);
                    LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    title.setLayoutParams(titleParams);
                    row.addView(title);
                    MaterialSwitch sw = new MaterialSwitch(activity);
                    sw.setChecked(settings.getBoolean(key, false));
                    sw.setOnCheckedChangeListener((buttonView, isChecked) ->
                            settings.edit().putBoolean(key, isChecked).apply());
                    row.addView(sw);
                    box.addView(row);
                }
                MaterialButton setup = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.create(
                        activity,
                        isAction ? tl : activity.getString(R.string.setup),
                        io.github.abdurazaaqmohammed.ui.common.util.UiButtons.Variant.TONAL);
                LinearLayout.LayoutParams setupParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                setupParams.topMargin = spaceXs;
                setup.setLayoutParams(setupParams);
                setup.setOnClickListener(v -> openExternalSetting(e, key, isAction, settings));
                box.addView(setup);
            }
        } catch (Exception ignored) {
        }

        container.addView(card);
        card.setId(R.id.sectionPluginsCard);
    }

    /** Opens an external setting config screen after consent; persists booleans. */
    private void openExternalSetting(ExternalActions.Entry e, String key,
                                     boolean isAction, SharedPreferences settings) {
        try {
            Intent intent = ExternalActions.intent(activity, e,
                    PluginContracts.ACTION_SETTING_CONFIG);
            intent.putExtra(PluginContracts.EXTRA_PLUGIN_ID, e.plugin.pluginId);
            intent.putExtra(PluginContracts.EXTRA_KEY, key);
            if (!isAction) {
                intent.putExtra(PluginContracts.EXTRA_VALUE, settings.getBoolean(key, false));
            }
            PluginTrust.ensureTrusted(activity, e.plugin, () ->
                    externalSettingLauncher.launch(intent, result -> {
                        try {
                            if (result.getResultCode() != Activity.RESULT_OK
                                    || result.getData() == null) return;
                            io.github.abdurazaaqmohammed.plugins.ipc.PluginThemeRequests
                                    .handle(activity, e, result.getData());
                            if (isAction) return;
                            Bundle extras = result.getData().getExtras();
                            if (extras == null || !extras.containsKey(PluginContracts.EXTRA_VALUE)) return;
                            Object v = extras.get(PluginContracts.EXTRA_VALUE);
                            if (v instanceof Boolean) {
                                settings.edit().putBoolean(key, (Boolean) v).apply();
                            } else if (v != null) {
                                settings.edit().putString(key, String.valueOf(v)).apply();
                            }
                        } catch (Exception ignored) {
                        }
                    }));
        } catch (Exception ignored) {
        }
    }

    private void setupLanguageSettings(ViewFinder root) {
        MpFields.ActionSelect languageSelect = MpFields.attachActionSelect(
                root.findViewById(R.id.languageSelect),
                activity.getString(R.string.language),
                activity.getString(R.string.language_pack_import));
        AutoCompleteTextView languageTv = languageSelect.input;
        String[] langTags = {"", "ar", "en", "es", "fa", "id", "ru", "th", "tr", "vi", "zh-CN",
                "de", "fr", "it", "pt", "ja", "ko", "hi"};
        String[] langLabels = {activity.getString(R.string.language_system), "العربية", "English",
                "Español", "فارسی", "Bahasa Indonesia", "Русский", "ภาษาไทย", "Türkçe",
                "Tiếng Việt", "中文 (简体)", "Deutsch", "Français", "Italiano", "Português",
                "日本語", "한국어", "हिन्दी"};
        languageTv.setAdapter(dropdownAdapter(langLabels));
        String current = AppCompatDelegate.getApplicationLocales().toLanguageTags();
        int selected = matchLocaleTagIndex(langTags, current);
        languageTv.setText(langLabels[selected], false);
        updateImportedPackControls(root);
        View importPackBtn = languageSelect.actionButton;
        importPackBtn.setOnClickListener(v -> pickLanguagePack(root));
        View removePackBtn = root.findViewById(R.id.removeLanguagePackBtn);
        if (removePackBtn != null) {
            removePackBtn.setOnClickListener(v -> confirmRemoveImportedPack(root));
        }
        languageTv.setOnItemClickListener((p, v, pos, id) -> {
            String targetTag = langTags[pos];
            LocaleListCompat targetLocales = targetTag.isEmpty()
                    ? LocaleListCompat.getEmptyLocaleList()
                    : LocaleListCompat.forLanguageTags(targetTag);
            String packTag = targetTag.isEmpty() ? LanguagePacks.systemLocaleTag() : targetTag;
            String packName = LanguagePacks.packNameForTag(packTag);
            boolean packMissing = packName != null && !LanguagePacks.isPackReady(activity, packName);
            if (targetLocales.equals(AppCompatDelegate.getApplicationLocales())
                    && !packMissing
                    && (packName == null || LanguagePacks.activePack() != null)) {
                return;
            }
            if (packMissing) {
                downloadLanguagePackAndApply(targetTag, packTag);
                return;
            }
            applyLanguageChoice(targetTag, false);
        });
    }

    private void updateImportedPackControls(ViewFinder root) {
        View removePackBtn = root.findViewById(R.id.removeLanguagePackBtn);
        if (removePackBtn == null) return;
        String activeTag = LanguagePacks.activeTag(activity);
        boolean hasCustom = LanguagePacks.customPackForTag(activity, activeTag) != null;
        removePackBtn.setVisibility(hasCustom ? View.VISIBLE : View.GONE);
    }

    private void pickLanguagePack(ViewFinder root) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.extensions = new String[]{"json"};
        props.preferenceKey = "settings_language_pack_import";
        FilePickerDialog picker = new FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.language_pack_import));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            importLanguagePack(new File(files[0]), root);
        });
        picker.show();
    }

    private void importLanguagePack(File file, ViewFinder root) {
        int generationBefore = LanguagePacks.generation();
        AppExecutors.io().execute(() -> {
            String packName;
            try {
                packName = LanguagePacks.importPack(activity.getApplicationContext(), file);
            } catch (Exception e) {
                String detail = e.getMessage() == null ? e.toString() : e.getMessage();
                AppExecutors.runOnUiIfAlive(activity, () -> MpFeedback.show(activity,
                        activity.getString(R.string.language_pack_import_failed, detail), null));
                return;
            }
            final String imported = packName;
            AppExecutors.runOnUiIfAlive(activity, () -> {
                updateImportedPackControls(root);
                MpFeedback.show(activity, activity.getString(
                        R.string.language_pack_import_success, imported), null);
                if (LanguagePacks.generation() != generationBefore
                        && !activity.isFinishing() && !activity.isDestroyed()) {
                    activity.recreate();
                }
            });
        });
    }

    private void confirmRemoveImportedPack(ViewFinder root) {
        String activeTag = LanguagePacks.activeTag(activity);
        String packName = LanguagePacks.customPackForTag(activity, activeTag);
        if (packName == null) return;
        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.language_pack_remove_imported)
                .setMessage(R.string.language_pack_remove_imported_confirm)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    int generationBefore = LanguagePacks.generation();
                    AppExecutors.io().execute(() -> {
                        LanguagePacks.removeCustomPack(activity.getApplicationContext(), packName);
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            updateImportedPackControls(root);
                            MpFeedback.show(activity, activity.getString(
                                    R.string.language_pack_remove_imported_done), null);
                            if (LanguagePacks.generation() != generationBefore
                                    && !activity.isFinishing() && !activity.isDestroyed()) {
                                activity.recreate();
                            }
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(dialog);
    }

    private void downloadLanguagePackAndApply(String targetTag, String packTag) {
        AlertDialog progress = BaseDialog.builder(activity)
                .setMessage(R.string.language_pack_downloading)
                .setCancelable(false)
                .create();
        progress.show();
        LanguagePacks.downloadPack(activity, packTag, success -> {
            try {
                if (progress.isShowing()) progress.dismiss();
            } catch (Exception ignored) {
            }
            if (activity.isFinishing() || activity.isDestroyed()) return;
            if (success) {
                LanguagePacks.sync(activity);
                applyLanguageChoice(targetTag, true);
            } else {
                MpFeedback.show(activity, activity.getString(R.string.language_pack_download_failed), null);
            }
        });
    }

    private void applyLanguageChoice(String targetTag, boolean forceRecreate) {
        LocaleListCompat targetLocales = targetTag.isEmpty()
                ? LocaleListCompat.getEmptyLocaleList()
                : LocaleListCompat.forLanguageTags(targetTag);
        boolean localesUnchanged = targetLocales.equals(AppCompatDelegate.getApplicationLocales());
        int oldDir = activity.getResources().getConfiguration().getLayoutDirection();
        Locale targetLocale = targetTag.isEmpty()
                ? resolveSystemLocale()
                : Locale.forLanguageTag(targetTag);
        int newDir = TextUtils.getLayoutDirectionFromLocale(targetLocale);

        AppCompatDelegate.setApplicationLocales(targetLocales);
        LanguagePacks.sync(activity);
        SettingsAutoBackupManager.scheduleAutoBackup();

        if (oldDir != newDir) {
            Intent mainIntent = new Intent(activity, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            if (activity instanceof MainSettingsActivity) {
                Intent settingsIntent = new Intent(activity, MainSettingsActivity.class);
                activity.startActivities(new Intent[]{mainIntent, settingsIntent});
            } else {
                activity.startActivity(mainIntent);
            }
            activity.overridePendingTransition(0, 0);
        } else if ((forceRecreate || localesUnchanged) && !activity.isFinishing() && !activity.isDestroyed()) {
            activity.recreate();
        }
    }

    private static Locale resolveSystemLocale() {
        android.content.res.Configuration sysCfg =
                android.content.res.Resources.getSystem().getConfiguration();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            return sysCfg.getLocales().isEmpty() ? Locale.getDefault() : sysCfg.getLocales().get(0);
        }
        //noinspection deprecation
        return sysCfg.locale != null ? sysCfg.locale : Locale.getDefault();
    }

    private static int matchLocaleTagIndex(String[] langTags, String current) {
        if (current == null || current.trim().isEmpty()) return 0;
        String first = current.split(",", -1)[0].trim().replace('_', '-');
        if (first.isEmpty()) return 0;
        String lower = first.toLowerCase(java.util.Locale.US);
        if (lower.startsWith("zh-hans") || "zh-cn".equals(lower) || "zh-sg".equals(lower)) {
            first = "zh-CN";
        } else if ("in".equals(lower) || lower.startsWith("in-")) {
            first = "id";
        }
        for (int i = 1; i < langTags.length; i++) {
            if (langTags[i].equalsIgnoreCase(first)) return i;
        }
        String primary = first.split("-", -1)[0];
        if ("in".equalsIgnoreCase(primary)) primary = "id";
        for (int i = 1; i < langTags.length; i++) {
            if (langTags[i].equalsIgnoreCase(primary)) return i;
        }
        return 0;
    }

    /**
     * Exposed-dropdown adapter that never filters. A plain
     * {@link ArrayAdapter} filters its list by the current text, so once e.g.
     * "System default" is selected, tapping the field only offers that one
     * matching entry and the other languages vanish. These dropdowns are
     * pick-one lists, not search fields, so all items must always show.
     */
    private ArrayAdapter<String> dropdownAdapter(String[] items) {
        return dropdownAdapter(new ArrayList<>(Arrays.asList(items)));
    }

    private ArrayAdapter<String> dropdownAdapter(List<String> items) {
        List<String> all = new ArrayList<>(items);
        return new ArrayAdapter<>(activity,
                R.layout.dropdownitem, new ArrayList<>(all)) {
            @Override
            public Filter getFilter() {
                return new Filter() {
                    @Override
                    protected FilterResults performFiltering(CharSequence constraint) {
                        FilterResults r = new FilterResults();
                        r.values = new ArrayList<>(all);
                        r.count = all.size();
                        return r;
                    }

                    @Override
                    @SuppressWarnings("unchecked")
                    protected void publishResults(CharSequence constraint, FilterResults results) {
                        clear();
                        if (results != null && results.values instanceof List) {
                            for (Object o : (List<?>) results.values) add((String) o);
                        }
                        notifyDataSetChanged();
                    }
                };
            }
        };
    }

    private android.graphics.drawable.Drawable previewSampleDrawable(String sample) {
        if (sample == null) {
            return io.github.abdurazaaqmohammed.ui.main.FileIconSpec.parentDrawable(activity);
        }
        if (sample.isEmpty()) {
            return io.github.abdurazaaqmohammed.ui.main.FileIconSpec.FOLDER.drawable(activity);
        }
        return io.github.abdurazaaqmohammed.ui.main.FileIconSpec.drawableForPath(activity, sample, false, 0);
    }

    private void setupAppearanceSettings(ViewFinder root, SharedPreferences settings) {
        TextView sizeLabel = root.findViewById(R.id.fileSizeLabel);
        SeekBar sizeSeek = root.findViewById(R.id.fileSizeSeek);
        TextView linesLabel = root.findViewById(R.id.fileLinesLabel);
        SeekBar linesSeek = root.findViewById(R.id.fileLinesSeek);
        AutoCompleteTextView dateTv = MpFields.attachSelect(
                root.findViewById(R.id.dateFormatSelect),
                activity.getString(R.string.date_format)).input;
        LinearLayout previewHolder = root.findViewById(R.id.fileSizePreview);
        View previewRow = LayoutInflater.from(activity).inflate(R.layout.list_file, previewHolder, false);
        TextView pvName = previewRow.findViewById(R.id.fileName);
        TextView pvDate = previewRow.findViewById(R.id.fileDate);
        ImageView pvIcon = previewRow.findViewById(R.id.fileIcon);
        String sampleName = activity.getString(R.string.preview_sample_name);
        pvName.setText(sampleName);
        pvIcon.setImageDrawable(io.github.abdurazaaqmohammed.ui.main.FileIconSpec.drawableForPath(
                activity, sampleName, false, 0));
        previewHolder.addView(previewRow);

        // Add a six-type icon strip so Classic, Modern, and 3D contrast clearly.
        View stripDivider = new View(activity);
        int outlineColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOutlineVariant, 0);
        int primaryColor = MaterialColors.getColor(
                activity, androidx.appcompat.R.attr.colorPrimary, 0);
        int onSurfaceColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, 0);
        int spaceXs = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dimen(
                activity, R.dimen.mp_space_xs);
        int spaceSm = io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dimen(
                activity, R.dimen.mp_space_sm);
        LinearLayout.LayoutParams divParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dimen(
                        activity, R.dimen.mp_stroke_thin));
        divParams.topMargin = spaceSm;
        divParams.bottomMargin = spaceSm;
        stripDivider.setBackgroundColor(outlineColor);
        previewHolder.addView(stripDivider, divParams);

        String[] previewSamples = {null, "", "doc.pdf", "Main.kt", "archive.zip", "setup.exe"};
        LinearLayout iconStrip = new LinearLayout(activity);
        iconStrip.setOrientation(LinearLayout.HORIZONTAL);
        iconStrip.setGravity(Gravity.CENTER_VERTICAL);
        iconStrip.setPadding(0, spaceXs, 0, spaceXs);
        ImageView[] sampleIcons = new ImageView[previewSamples.length];
        for (int i = 0; i < previewSamples.length; i++) {
            android.widget.FrameLayout cell = new android.widget.FrameLayout(activity);
            ImageView iv = new ImageView(activity);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            iv.setImageDrawable(previewSampleDrawable(previewSamples[i]));
            android.widget.FrameLayout.LayoutParams ivLp = new android.widget.FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER);
            cell.addView(iv, ivLp);
            iconStrip.addView(cell, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sampleIcons[i] = iv;
        }
        previewHolder.addView(iconStrip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        MaterialButtonToggleGroup iconStyleGroup = root.findViewById(R.id.iconStyleToggleGroup);
        if (iconStyleGroup != null) {
            String currentStyle = UiPrefs.fileIconStyle(activity);
            int initialId = switch (currentStyle) {
                case UiPrefs.ICON_STYLE_MODERN -> R.id.iconStyleModernButton;
                case UiPrefs.ICON_STYLE_3D -> R.id.iconStyle3dButton;
                default -> R.id.iconStyleClassicButton;
            };
            iconStyleGroup.check(initialId);
            iconStyleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
                if (!isChecked) return;
                String chosen = checkedId == R.id.iconStyleModernButton
                        ? UiPrefs.ICON_STYLE_MODERN
                        : (checkedId == R.id.iconStyle3dButton
                                ? UiPrefs.ICON_STYLE_3D
                                : UiPrefs.ICON_STYLE_CLASSIC);
                if (chosen.equals(UiPrefs.fileIconStyle(activity))) return;
                UiPrefs.setFileIconStyle(activity, chosen);
                io.github.abdurazaaqmohammed.ui.main.FileIconArt.clearCache();
                Haptics.perform(group, Haptics.Event.SELECTION);
                pvIcon.setImageDrawable(io.github.abdurazaaqmohammed.ui.main.FileIconSpec.drawableForPath(
                        activity, sampleName, false, 0));
                for (int i = 0; i < previewSamples.length; i++) {
                    sampleIcons[i].setImageDrawable(previewSampleDrawable(previewSamples[i]));
                }
                refreshFileLists();
            });
        }

        final int defaultSizeProgress = 40;
        final int defaultLinesProgress = 1;
        TextView sizeBadge = root.findViewById(R.id.fileSizeDefaultBadge);
        TextView linesBadge = root.findViewById(R.id.fileLinesDefaultBadge);
        View sizeTick = root.findViewById(R.id.fileSizeDefaultTick);
        View linesTick = root.findViewById(R.id.fileLinesDefaultTick);

        Runnable positionTicks = () -> {
            if (sizeTick != null) {
                sizeSeek.post(() -> {
                    int trackW = sizeSeek.getWidth() - sizeSeek.getPaddingStart() - sizeSeek.getPaddingEnd();
                    if (trackW > 0) {
                        float frac = defaultSizeProgress / (float) Math.max(1, sizeSeek.getMax());
                        float x = sizeSeek.getPaddingStart() + trackW * frac - sizeTick.getWidth() / 2f;
                        sizeTick.setTranslationX(x);
                    }
                });
            }
            if (linesTick != null) {
                linesSeek.post(() -> {
                    int trackW = linesSeek.getWidth() - linesSeek.getPaddingStart() - linesSeek.getPaddingEnd();
                    if (trackW > 0) {
                        float frac = defaultLinesProgress / (float) Math.max(1, linesSeek.getMax());
                        float x = linesSeek.getPaddingStart() + trackW * frac - linesTick.getWidth() / 2f;
                        linesTick.setTranslationX(x);
                    }
                });
            }
        };

        int scale = UiPrefs.getScale(activity);
        sizeSeek.setProgress(scale - 60);
        int lines = UiPrefs.getMaxLines(activity);
        linesSeek.setProgress(lines - 1);
        positionTicks.run();

        Runnable updatePreview = () -> {
            int sc = 60 + sizeSeek.getProgress();
            int ln = 1 + linesSeek.getProgress();
            sizeLabel.setText(activity.getString(R.string.file_list_size, sc));
            linesLabel.setText(activity.getString(R.string.filename_max_lines, ln));
            pvName.setTextSize(UiPrefs.nameSize(sc));
            pvName.setMaxLines(ln);
            pvName.setEllipsize(TextUtils.TruncateAt.END);
            pvDate.setTextSize(UiPrefs.dateSize(sc));
            String pattern = dateTv.getText() != null ? dateTv.getText().toString() : "";
            String dateText;
            try {
                dateText = new SimpleDateFormat(
                        pattern.isEmpty() ? UiPrefs.DATE_PRESETS[0] : pattern,
                        Locale.getDefault()).format(new Date());
            } catch (Exception e) {
                dateText = UiPrefs.formatDate(activity, System.currentTimeMillis());
            }
            pvDate.setText(dateText + " 1.2 MB");
            int px = UiPrefs.iconDp(activity, sc);
            ViewGroup.LayoutParams lp = pvIcon.getLayoutParams();
            if (lp != null) {
                lp.width = px;
                lp.height = px;
                pvIcon.setLayoutParams(lp);
            }
            int samplePx = Math.max(
                    io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 20),
                    Math.min(px, io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 40)));
            for (ImageView iv : sampleIcons) {
                ViewGroup.LayoutParams ivLp = iv.getLayoutParams();
                if (ivLp != null && (ivLp.width != samplePx || ivLp.height != samplePx)) {
                    ivLp.width = samplePx;
                    ivLp.height = samplePx;
                    iv.setLayoutParams(ivLp);
                }
            }
            if (sizeBadge != null) {
                boolean isDefault = sizeSeek.getProgress() == defaultSizeProgress;
                sizeBadge.setText(isDefault ? R.string.def : R.string.reset);
                sizeBadge.setTextColor(isDefault ? primaryColor : onSurfaceColor);
                sizeBadge.setClickable(!isDefault);
                sizeBadge.setAlpha(isDefault ? 0.9f : 1.0f);
            }
            if (linesBadge != null) {
                boolean isDefault = linesSeek.getProgress() == defaultLinesProgress;
                linesBadge.setText(isDefault ? R.string.def : R.string.reset);
                linesBadge.setTextColor(isDefault ? primaryColor : onSurfaceColor);
                linesBadge.setClickable(!isDefault);
                linesBadge.setAlpha(isDefault ? 0.9f : 1.0f);
            }
        };

        final int[] lastSizeProgress = {sizeSeek.getProgress()};
        final int[] lastLinesProgress = {linesSeek.getProgress()};

        if (sizeBadge != null) {
            sizeBadge.setOnClickListener(v -> {
                if (sizeSeek.getProgress() == defaultSizeProgress) return;
                sizeSeek.setProgress(defaultSizeProgress);
                lastSizeProgress[0] = defaultSizeProgress;
                settings.edit().putInt("file_list_scale", 60 + defaultSizeProgress).apply();
                updatePreview.run();
                refreshFileLists();
                Haptics.perform(v, Haptics.Event.SELECTION);
            });
        }
        if (linesBadge != null) {
            linesBadge.setOnClickListener(v -> {
                if (linesSeek.getProgress() == defaultLinesProgress) return;
                linesSeek.setProgress(defaultLinesProgress);
                lastLinesProgress[0] = defaultLinesProgress;
                settings.edit().putInt("filename_max_lines", 1 + defaultLinesProgress).apply();
                updatePreview.run();
                refreshFileLists();
                Haptics.perform(v, Haptics.Event.SELECTION);
            });
        }

        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) {
                    int prev = lastSizeProgress[0];
                    boolean hitDefault = (p == defaultSizeProgress && prev != defaultSizeProgress)
                            || (prev < defaultSizeProgress && p > defaultSizeProgress)
                            || (prev > defaultSizeProgress && p < defaultSizeProgress);
                    if (hitDefault) {
                        Haptics.perform(s, Haptics.Event.SELECTION);
                    }
                    lastSizeProgress[0] = p;
                }
                updatePreview.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                settings.edit().putInt("file_list_scale", 60 + s.getProgress()).apply();
                refreshFileLists();
            }
        });
        linesSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) {
                    int prev = lastLinesProgress[0];
                    boolean hitDefault = (p == defaultLinesProgress && prev != defaultLinesProgress)
                            || (prev < defaultLinesProgress && p > defaultLinesProgress)
                            || (prev > defaultLinesProgress && p < defaultLinesProgress);
                    if (hitDefault) {
                        Haptics.perform(s, Haptics.Event.SELECTION);
                    }
                    lastLinesProgress[0] = p;
                }
                updatePreview.run();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                settings.edit().putInt("filename_max_lines", 1 + s.getProgress()).apply();
                refreshFileLists();
            }
        });

        View folderAnimRoot = root.findViewById(R.id.folderAnimSelect);
        if (folderAnimRoot != null) {
            AutoCompleteTextView folderAnimTv = MpFields.attachSelect(folderAnimRoot,
                    activity.getString(R.string.folder_transition)).input;
            String[] animValues = {UiPrefs.FOLDER_ANIM_OFF, UiPrefs.FOLDER_ANIM_SLIDE, UiPrefs.FOLDER_ANIM_SLIDE_UP, UiPrefs.FOLDER_ANIM_FADE, UiPrefs.FOLDER_ANIM_SLIDE_FADE};
            String[] animLabels = {
                    activity.getString(R.string.folder_anim_off),
                    activity.getString(R.string.folder_anim_slide),
                    activity.getString(R.string.folder_anim_slide_up),
                    activity.getString(R.string.folder_anim_fade),
                    activity.getString(R.string.folder_anim_slide_fade)};
            folderAnimTv.setAdapter(dropdownAdapter(animLabels));
            String currentAnim = UiPrefs.folderAnim(activity);
            for (int i = 0; i < animValues.length; i++) {
                if (animValues[i].equals(currentAnim)) {
                    folderAnimTv.setText(animLabels[i], false);
                    break;
                }
            }
            folderAnimTv.setOnItemClickListener((p, v, pos, id) ->
                    settings.edit().putString(UiPrefs.FOLDER_ANIM_KEY, animValues[pos]).apply());
        }

        ArrayAdapter<String> dateAdapter = dropdownAdapter(UiPrefs.DATE_PRESETS);
        dateTv.setAdapter(dateAdapter);
        dateTv.setText(UiPrefs.getDatePattern(activity), false);
        dateTv.setOnItemClickListener((p, v, pos, id) -> saveDateFormat(dateTv));
        dateTv.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                updatePreview.run();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        updatePreview.run();
    }

    private void setupPaneHighlightSettings(ViewFinder root, SharedPreferences settings) {
        AutoCompleteTextView highlightTv = MpFields.attachSelect(
                root.findViewById(R.id.paneHighlightSelect),
                activity.getString(R.string.pane_highlight_style)).input;
        String[] values = {"none", "background", "underline", "border", "background_underline"};
        String[] labels = {
                activity.getString(R.string.highlight_none),
                activity.getString(R.string.highlight_background),
                activity.getString(R.string.highlight_underline),
                activity.getString(R.string.highlight_border),
                activity.getString(R.string.highlight_background_underline)};
        highlightTv.setAdapter(dropdownAdapter(labels));
        String current = settings.getString(PaneHighlightView.PREF_KEY, PaneHighlightView.DEFAULT_STYLE);
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) {
                highlightTv.setText(labels[i], false);
                break;
            }
        }
        highlightTv.setOnItemClickListener((p, v, pos, id) -> {
            settings.edit().putString(PaneHighlightView.PREF_KEY, values[pos]).apply();
            if (host != null) host.reloadPaneHighlight();
        });

        MaterialSwitch animateSwitch = root.findViewById(R.id.paneHighlightAnimateSwitch);
        animateSwitch.setChecked(settings.getBoolean(PaneHighlightController.ANIMATE_PREF_KEY, true));
        animateSwitch.setOnCheckedChangeListener((v, checked) -> {
            settings.edit().putBoolean(PaneHighlightController.ANIMATE_PREF_KEY, checked).apply();
            if (host != null) host.reloadPaneHighlight();
        });

        MaterialSwitch tightFontSwitch = root.findViewById(R.id.smallerFontTightButtonsSwitch);
        if (tightFontSwitch != null) {
            tightFontSwitch.setChecked(UiPrefs.smallerFontInTightButtons(activity));
            tightFontSwitch.setOnCheckedChangeListener((v, checked) ->
                    UiPrefs.setSmallerFontInTightButtons(activity, checked));
        }
    }

    private void setupFontSettings(ViewFinder root, SharedPreferences settings) {
        MpFields.ActionSelect fontSelect = MpFields.attachActionSelect(
                root.findViewById(R.id.fontSelect),
                activity.getString(R.string.app_font),
                activity.getString(R.string.font_pick));
        AutoCompleteTextView fontTv = fontSelect.input;
        List<String> values = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        final String defaultLabel = activity.getString(R.string.font_default_label);
        values.add("");
        labels.add(defaultLabel);

        List<File> cachedFonts = AppFont.peekSystemFontsCached();
        if (cachedFonts != null) {
            for (File font : cachedFonts) {
                values.add(font.getAbsolutePath());
                labels.add(AppFont.displayName(font));
            }
        }

        // Each entry previews in its own font (loaded asynchronously on cache miss).
        // Like every dropdown here, the adapter must not filter: see dropdownAdapter().
        final List<String> fontLabels = new ArrayList<>(labels);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity,
                R.layout.dropdownitem, new ArrayList<>(labels)) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = super.getView(position, convertView, parent);
                TextView tv = (TextView) v;
                String path = position >= 0 && position < values.size() ? values.get(position) : "";
                if (path == null || path.isEmpty()) {
                    tv.setTag(null);
                    tv.setTypeface(null);
                } else {
                    Typeface cached = AppFont.peekPreviewTypeface(path);
                    if (cached != null) {
                        tv.setTag(null);
                        tv.setTypeface(cached);
                    } else {
                        tv.setTag(path);
                        tv.setTypeface(null);
                        AppExecutors.io().execute(() -> {
                            Typeface loaded = AppFont.previewTypefaceCached(path);
                            if (loaded != null) {
                                AppExecutors.runOnUiIfAlive(activity, () -> {
                                    if (path.equals(tv.getTag())) {
                                        tv.setTypeface(loaded);
                                    }
                                });
                            }
                        });
                    }
                }
                return v;
            }

            @Override
            public Filter getFilter() {
                return new Filter() {
                    @Override
                    protected FilterResults performFiltering(CharSequence constraint) {
                        FilterResults r = new FilterResults();
                        synchronized (fontLabels) {
                            r.values = new ArrayList<>(fontLabels);
                            r.count = fontLabels.size();
                        }
                        return r;
                    }

                    @Override
                    protected void publishResults(CharSequence constraint, FilterResults results) {
                        clear();
                        if (results != null && results.values instanceof List) {
                            for (Object o : (List<?>) results.values) add((String) o);
                        }
                        notifyDataSetChanged();
                    }
                };
            }
        };
        fontTv.setAdapter(adapter);

        String current = settings.getString(AppFont.PREF_KEY, "");
        int currentIdx = values.indexOf(current);
        if (currentIdx >= 0) fontTv.setText(labels.get(currentIdx), false);
        else if (!current.isEmpty()) fontTv.setText(new File(current).getName(), false);
        else fontTv.setText(labels.get(0), false);

        fontTv.setOnItemClickListener((p, v, pos, id) -> {
            if (pos < 0 || pos >= values.size()) return;
            settings.edit().putString(AppFont.PREF_KEY, values.get(pos)).apply();
            AppFont.invalidate();
            activity.recreate();
        });

        fontSelect.actionButton.setOnClickListener(v -> pickCustomFont(settings));

        if (cachedFonts == null) {
            AppExecutors.io().execute(() -> {
                List<File> systemFonts = AppFont.systemFonts();
                List<String> freshValues = new ArrayList<>();
                List<String> freshLabels = new ArrayList<>();
                freshValues.add("");
                freshLabels.add(defaultLabel);
                for (File font : systemFonts) {
                    freshValues.add(font.getAbsolutePath());
                    freshLabels.add(AppFont.displayName(font));
                }
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    values.clear();
                    values.addAll(freshValues);
                    labels.clear();
                    labels.addAll(freshLabels);
                    synchronized (fontLabels) {
                        fontLabels.clear();
                        fontLabels.addAll(freshLabels);
                    }
                    adapter.clear();
                    adapter.addAll(freshLabels);
                    adapter.notifyDataSetChanged();
                    String cur = settings.getString(AppFont.PREF_KEY, "");
                    int idx = values.indexOf(cur);
                    if (idx >= 0) fontTv.setText(labels.get(idx), false);
                });
            });
        }
    }

    private void pickCustomFont(SharedPreferences settings) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.FILE_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.extensions = new String[]{"ttf", "otf"};
        props.preferenceKey = "settings_custom_font";
        FilePickerDialog picker = new FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.app_font));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            try {
                File src = new File(files[0]);
                File dir = new File(activity.getFilesDir(), "fonts");
                dir.mkdirs();
                File dst = new File(dir, src.getName());
                if (dst.exists()) dst.delete();
                FileUtils.copyFile(new FileInputStream(src), dst);
                // Fail fast on corrupt/unsupported files instead of breaking the app.
                Typeface.createFromFile(dst);
                settings.edit().putString(AppFont.PREF_KEY, dst.getAbsolutePath()).apply();
                AppFont.invalidate();
                activity.recreate();
            } catch (Exception e) {
                MpFeedback.show(activity, activity.getString(R.string.font_load_failed), null);
            }
        });
        picker.show();
    }

    private void saveDateFormat(AutoCompleteTextView dateTv) {
        try {
            if (dateTv == null) return;
            String pattern = dateTv.getText() != null ? dateTv.getText().toString().trim() : "";
            if (pattern.isEmpty()) return;
            new SimpleDateFormat(pattern, Locale.getDefault());
            PreferenceManager.getDefaultSharedPreferences(activity).edit()
                    .putString("date_format", pattern).apply();
        } catch (Exception ignored) {
        }
    }

    private void saveSearchHistoryLimit(ViewFinder root) {
        try {
            EditText et = root.findViewById(R.id.searchHistoryLimitEt);
            if (et == null || et.getText() == null) return;
            String s = et.getText().toString().trim();
            if (s.isEmpty()) return;
            int v = Integer.parseInt(s);
            if (v < 5) v = 5;
            if (v > 500) v = 500;
            PreferenceManager.getDefaultSharedPreferences(activity).edit().putInt("search_history_limit", v).apply();
        } catch (Exception ignored) {
        }
    }

    private void setupFolderSettings(ViewFinder root, SharedPreferences settings) {
        MpFields.ActionSelect startupSelect1 = MpFields.attachActionSelect(
                root.findViewById(R.id.startupSelect1),
                activity.getString(R.string.startup_pane_1),
                activity.getString(R.string.pick_folder));
        MpFields.ActionSelect startupSelect2 = MpFields.attachActionSelect(
                root.findViewById(R.id.startupSelect2),
                activity.getString(R.string.startup_pane_2),
                activity.getString(R.string.pick_folder));
        AutoCompleteTextView startup1 = startupSelect1.input;
        AutoCompleteTextView startup2 = startupSelect2.input;
        startup1.setSingleLine(true);
        // Middle ellipsize keeps the head and the current folder tail visible
        // in the same style as the path rows below, and keeps the text clear
        // of the embedded pick-folder button on long paths.
        startup1.setEllipsize(TextUtils.TruncateAt.START);
        startup1.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        startup2.setSingleLine(true);
        startup2.setEllipsize(TextUtils.TruncateAt.START);
        startup2.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        // Option 0 is the pane home folder path; option 1 is last-opened.
        refreshStartupOptions(startup1, 1);
        refreshStartupOptions(startup2, 2);
        startup1.setOnItemClickListener((p, v, pos, id) ->
                settings.edit().putString("startup_1", pos == 1 ? "last" : "home").apply());
        startup2.setOnItemClickListener((p, v, pos, id) ->
                settings.edit().putString("startup_2", pos == 1 ? "last" : "home").apply());

        startupSelect1.actionButton.setOnClickListener(v ->
                pickDirInto(null, "settings_home_1", chosen -> {
                    settings.edit().putString("home1", chosen).apply();
                    if (host != null) host.setHomeDir1(new File(chosen));
                    refreshStartupOptions(startup1, 1);
                }));
        startupSelect2.actionButton.setOnClickListener(v ->
                pickDirInto(null, "settings_home_2", chosen -> {
                    settings.edit().putString("home2", chosen).apply();
                    if (host != null) host.setHomeDir2(new File(chosen));
                    refreshStartupOptions(startup2, 2);
                }));
        TextView appPathTv = root.findViewById(R.id.appPathTv);
        appPathTv.setText(UiPrefs.appPathDir(activity, UiPrefs.defaultAppDir()));
        root.findViewById(R.id.pickAppPathBtn).setOnClickListener(v ->
                pickDirInto(appPathTv, "settings_app_path", chosen -> {
                    settings.edit().putString("app_path_dir", chosen).apply();
                    updateAutoBackupPathText();
                    SettingsAutoBackupManager.onAppPathDirChanged(activity);
                }));

        TextView apkExtractPathTv = root.findViewById(R.id.apkExtractPathTv);
        apkExtractPathTv.setText(UiPrefs.apkExtractDir(activity, UiPrefs.defaultApkExtractDir(activity)));
        root.findViewById(R.id.pickApkExtractPathBtn).setOnClickListener(v ->
                pickDirInto(apkExtractPathTv, "settings_apk_extract", chosen -> {
                    settings.edit().putString("apk_extract_dir", chosen).apply();
                }));

        TextView logsPathTv = root.findViewById(R.id.logsPathTv);
        logsPathTv.setText(UiPrefs.logsDir(activity, new File(
                UiPrefs.appPathDir(activity, UiPrefs.defaultAppDir()), "logs").getPath()));
        root.findViewById(R.id.pickLogsPathBtn).setOnClickListener(v ->
                pickDirInto(logsPathTv, "settings_logs_dir", chosen -> {
                    settings.edit().putString("logs_dir", chosen).apply();
                }));
    }

    /**
     * Rebuilds the startup-folder dropdown of one pane. Option 0 shows the
     * pane home folder full path. Option 1 shows the last-opened label. The
     * displayed text follows the pane current startup mode. Call this after
     * the pane home folder changes.
     */
    private void refreshStartupOptions(AutoCompleteTextView tv, int pane) {
        List<String> options = new ArrayList<>();
        options.add(homeDirPath(pane));
        options.add(activity.getString(R.string.opt_last_opened));
        tv.setAdapter(dropdownAdapter(options));
        tv.setText("last".equals(UiPrefs.startupMode(activity, pane == 1))
                ? options.get(1) : options.get(0), false);
    }

    public interface DirPicked {
        void onPicked(String path);
    }

    private void pickDirInto(TextView label, String preferenceKey, DirPicked cb) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.preferenceKey = preferenceKey;
        FilePickerDialog picker = new FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.pick_folder));
        picker.setDialogSelectionListener(files -> {
            if (files != null && files.length > 0 && files[0] != null) {
                if (label != null) label.setText(files[0]);
                cb.onPicked(files[0]);
            }
        });
        picker.show();
    }

    private void setupFileOpsSettings(ViewFinder root, SharedPreferences settings) {
        CompoundButton backupSwitch = root.findViewById(R.id.backupSwitch);
        backupSwitch.setChecked(settings.getBoolean("gen_backup", true));
        backupSwitch.setOnCheckedChangeListener((v, checked) ->
                settings.edit().putBoolean("gen_backup", checked).apply());

        // Sits right under the .bak-backup switch: the restore dialog is the
        // companion behavior for editor .bak files (moved from the behavior
        // page; same id and pref key, so behavior is unchanged).
        CompoundButton showRestoreDialogToggle = root.findViewById(R.id.showRestoreDialogToggle);
        showRestoreDialogToggle.setChecked(UiPrefs.showRestoreDialog(activity));
        showRestoreDialogToggle.setOnCheckedChangeListener((v, checked) ->
                settings.edit().putBoolean(UiPrefs.SHOW_RESTORE_DIALOG_KEY, checked).apply());

        CompoundButton deferredArchiveSaveToggle = root.findViewById(R.id.deferredArchiveSaveToggle);
        if (deferredArchiveSaveToggle != null) {
            deferredArchiveSaveToggle.setChecked(UiPrefs.deferredArchiveSave(activity));
            deferredArchiveSaveToggle.setOnCheckedChangeListener((v, checked) -> {
                settings.edit().putBoolean(UiPrefs.DEFERRED_ARCHIVE_SAVE_KEY, checked).apply();
                if (activity instanceof MainActivity ma) {
                    ma.updateArchiveSaveButtons();
                }
            });
        }

        CompoundButton confirmDeleteToggle = root.findViewById(R.id.confirmDeleteToggle);
        if (confirmDeleteToggle != null) {
            confirmDeleteToggle.setChecked(UiPrefs.confirmDelete(activity));
            confirmDeleteToggle.setOnCheckedChangeListener((v, checked) ->
                    settings.edit().putBoolean(UiPrefs.CONFIRM_DELETE_KEY, checked).apply());
        }

        AutoCompleteTextView recycleBinModeTv = MpFields.attachSelect(
                root.findViewById(R.id.recycleBinModeSelect),
                activity.getString(R.string.recycle_bin)).input;
        List<String> binModes = new ArrayList<>();
        binModes.add(activity.getString(R.string.ask));
        binModes.add(activity.getString(R.string.always));
        binModes.add(activity.getString(R.string.never));
        recycleBinModeTv.setAdapter(dropdownAdapter(binModes));
        String savedBinMode = RecycleBin.mode(activity);
        int binModeIdx = RecycleBin.MODE_ALWAYS.equals(savedBinMode) ? 1
                : RecycleBin.MODE_NEVER.equals(savedBinMode) ? 2 : 0;
        recycleBinModeTv.setText(binModes.get(binModeIdx), false);
        recycleBinModeTv.setOnItemClickListener((p, v, pos, id) ->
                RecycleBin.setMode(activity, pos == 1 ? RecycleBin.MODE_ALWAYS
                        : pos == 2 ? RecycleBin.MODE_NEVER : RecycleBin.MODE_ASK));

        AutoCompleteTextView retentionTv = MpFields.attachSelect(
                root.findViewById(R.id.recycleBinRetentionSelect),
                activity.getString(R.string.recycle_bin_retention)).input;
        int[] retentionChoices = {1, 7, 30, 0};
        List<String> retentionLabels = new ArrayList<>();
        for (int d : retentionChoices) {
            retentionLabels.add(d == 0 ? activity.getString(R.string.forever)
                    : activity.getString(R.string.days_x, d));
        }
        retentionTv.setAdapter(dropdownAdapter(retentionLabels));
        int savedDays = RecycleBin.retentionDays(activity);
        int selected = 2;
        for (int i = 0; i < retentionChoices.length; i++) {
            if (retentionChoices[i] == savedDays) selected = i;
        }
        retentionTv.setText(retentionLabels.get(selected), false);
        retentionTv.setOnItemClickListener((p, v, pos, id) ->
                RecycleBin.setRetentionDays(activity, retentionChoices[pos]));

        CompoundButton recycleBinFloatingToggle = root.findViewById(R.id.recycleBinFloatingToggle);
        if (recycleBinFloatingToggle != null) {
            recycleBinFloatingToggle.setChecked(RecycleBin.isFloating(activity));
            recycleBinFloatingToggle.setOnCheckedChangeListener((v, checked) ->
                    RecycleBin.setFloating(activity, checked));
        }

        AutoCompleteTextView conflictNamingTv = MpFields.attachSelect(
                root.findViewById(R.id.conflictNamingStyleSelect),
                activity.getString(R.string.conflict_naming_style)).input;
        List<String> conflictNamingLabels = new ArrayList<>();
        conflictNamingLabels.add(activity.getString(R.string.conflict_naming_underscore));
        conflictNamingLabels.add(activity.getString(R.string.conflict_naming_paren));
        conflictNamingLabels.add(activity.getString(R.string.conflict_naming_timestamp));
        conflictNamingTv.setAdapter(dropdownAdapter(conflictNamingLabels));
        String savedNaming = settings.getString(
                UiPrefs.CONFLICT_NAMING_KEY, UiPrefs.CONFLICT_NAMING_DEFAULT);
        int namingIdx = UiPrefs.CONFLICT_NAMING_PAREN.equals(savedNaming) ? 1
                : UiPrefs.CONFLICT_NAMING_TIMESTAMP.equals(savedNaming) ? 2 : 0;
        conflictNamingTv.setText(conflictNamingLabels.get(namingIdx), false);
        conflictNamingTv.setOnItemClickListener((p, v, pos, id) ->
                settings.edit().putString(UiPrefs.CONFLICT_NAMING_KEY,
                        pos == 1 ? UiPrefs.CONFLICT_NAMING_PAREN
                                : pos == 2 ? UiPrefs.CONFLICT_NAMING_TIMESTAMP
                                : UiPrefs.CONFLICT_NAMING_UNDERSCORE).apply());

        TextView recycleBinPathTv = root.findViewById(R.id.recycleBinPathTv);
        recycleBinPathTv.setText(RecycleBin.binDir(activity).getPath());
        root.findViewById(R.id.pickRecycleBinBtn).setOnClickListener(v ->
                pickDirInto(recycleBinPathTv, "settings_recycle_bin", chosen -> {
                    RecycleBin.setBinDir(activity, chosen);
                    recycleBinPathTv.setText(RecycleBin.binDir(activity).getPath());
                }));

        CompoundButton preserveSwitch = root.findViewById(R.id.preserveSwitch);
        preserveSwitch.setChecked(settings.getBoolean("preserve_mtime", true));
        preserveSwitch.setOnCheckedChangeListener((v, checked) ->
                settings.edit().putBoolean("preserve_mtime", checked).apply());

        View customizeMenuBtn = root.findViewById(R.id.customizeMenuBtn);
        customizeMenuBtn.setOnClickListener(v -> FileMenuCustomizer.show(activity));

        CompoundButton fileMenuTwoColumnSwitch = root.findViewById(R.id.fileMenuTwoColumnSwitch);
        fileMenuTwoColumnSwitch.setChecked(FileMenuOrder.isTwoColumn(activity));
        fileMenuTwoColumnSwitch.setOnCheckedChangeListener((v, checked) ->
                FileMenuOrder.setTwoColumn(activity, checked));

        CompoundButton filePermsSwitch = root.findViewById(R.id.filePermsSwitch);
        filePermsSwitch.setChecked(UiPrefs.showFilePermissions(activity));
        filePermsSwitch.setOnCheckedChangeListener((v, checked) -> {
            UiPrefs.setShowFilePermissions(activity, checked);
            refreshFileLists();
        });

        CompoundButton iconTapToggle = root.findViewById(R.id.iconTapToggle);
        iconTapToggle.setChecked(UiPrefs.iconTapTogglesSelection(activity));
        iconTapToggle.setOnCheckedChangeListener((v, checked) ->
                UiPrefs.setIconTapTogglesSelection(activity, checked));

        AutoCompleteTextView compressTv = MpFields.attachSelect(
                root.findViewById(R.id.compressLevelSelect),
                activity.getString(R.string.compression_level)).input;
        List<String> levels = new ArrayList<>();
        for (CompressionLevel cl : CompressionLevel.values()) {
            levels.add(cl.name());
        }
        List<String> labels = new ArrayList<>();
        for (String level : levels) {
            labels.add(CompressionLevelLabels.label(activity, level));
        }
        compressTv.setAdapter(dropdownAdapter(labels));
        String storedLevel = settings.getString("compressLevel",
                CompressionLevel.NO_COMPRESSION.name());
        int storedIndex = levels.indexOf(storedLevel);
        compressTv.setText(labels.get(storedIndex >= 0 ? storedIndex
                : levels.indexOf(CompressionLevel.NO_COMPRESSION.name())), false);
        compressTv.setOnItemClickListener((p, v, pos, id) ->
                settings.edit().putString("compressLevel", levels.get(pos)).apply());
    }

    private void setupAccessSettings(ViewFinder root, SharedPreferences settings) {
        // Three privilege channels (Root > Dhizuku > Shizuku), each an
        // independent switch: off = everything below collapses (the
        // long-standing switch-then-features pattern), on = status line,
        // grant button when needed, then the channel's features. Channels
        // coexist; routing priority lives in the privilege layer.
        MaterialSwitch rootChannelToggle = root.findViewById(R.id.rootChannelToggle);
        MaterialSwitch dhizukuChannelToggle = root.findViewById(R.id.dhizukuChannelToggle);
        MaterialSwitch shizukuChannelToggle = root.findViewById(R.id.shizukuChannelToggle);
        View groupRootChannel = root.findViewById(R.id.groupRootChannel);
        View groupDhizukuChannel = root.findViewById(R.id.groupDhizukuChannel);
        View groupShizukuChannel = root.findViewById(R.id.groupShizukuChannel);
        View groupInstall = root.findViewById(R.id.groupInstall);
        TextView rootStatusTv = root.findViewById(R.id.rootStatusTv);
        TextView dhizukuStatusTv = root.findViewById(R.id.dhizukuStatusTv);
        TextView shizukuStatusTv = root.findViewById(R.id.shizukuStatusTv);
        MaterialButton grantShizukuBtn = root.findViewById(R.id.grantShizukuBtn);
        MaterialButton grantDhizukuBtn = root.findViewById(R.id.grantDhizukuBtn);
        MaterialSwitch silentInstallToggle = root.findViewById(R.id.silentInstallToggle);
        MaterialSwitch shizukuSilentToggle = root.findViewById(R.id.shizukuSilentToggle);
        AutoCompleteTextView installerSourceTv = MpFields.attachSelect(
                root.findViewById(R.id.installerSourceSelect),
                activity.getString(R.string.installer_source)).input;
        View installerCustomPkgLayout = root.findViewById(R.id.installerCustomPkgLayout);
        TextInputEditText installerCustomPkgEt = root.findViewById(R.id.installerCustomPkgEt);
        MaterialSwitch rootFileOpsToggle = root.findViewById(R.id.rootFileOpsToggle);
        MaterialSwitch shizukuFileOpsToggle = root.findViewById(R.id.shizukuFileOpsToggle);
        MaterialSwitch rootExtractorToggle = root.findViewById(R.id.rootExtractorToggle);
        MaterialButton rebootMenuBtn = root.findViewById(R.id.rebootMenuBtn);
        TextInputEditText suCommandEt = root.findViewById(R.id.suCommandEt);
        suCommandEt.setText(settings.getString("su_command", ""));
        // The listener feedback guard is the suppressChannelListeners field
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
            suppressChannelListeners[0] = true;
            rootChannelToggle.setChecked(false);
            suppressChannelListeners[0] = false;
            rootChannelToggle.setEnabled(false);
            PrivilegeChannelPrefs.setEnabled(activity, PrivilegeChannelPrefs.Channel.ROOT, false);
            PrivilegeManager.invalidateRouting();
            WorkingModePrefs.refreshMirror(activity);
        }};
        Runnable[] revertDhizuku = {() -> {
            suppressChannelListeners[0] = true;
            dhizukuChannelToggle.setChecked(false);
            suppressChannelListeners[0] = false;
            dhizukuChannelToggle.setEnabled(false);
            PrivilegeChannelPrefs.setEnabled(activity, PrivilegeChannelPrefs.Channel.DHIZUKU, false);
            PrivilegeManager.invalidateRouting();
        }};
        Runnable[] revertShizuku = {() -> {
            suppressChannelListeners[0] = true;
            shizukuChannelToggle.setChecked(false);
            suppressChannelListeners[0] = false;
            shizukuChannelToggle.setEnabled(false);
            PrivilegeChannelPrefs.setEnabled(activity, PrivilegeChannelPrefs.Channel.SHIZUKU, false);
            PrivilegeManager.invalidateRouting();
            WorkingModePrefs.refreshMirror(activity);
        }};

        // ---- Shared elevated-install options (unchanged behavior) ----
        String labelSelf = activity.getString(R.string.installer_source_self);
        String labelInitiator = activity.getString(R.string.installer_source_initiator);
        String labelPlay = activity.getString(R.string.installer_source_play);
        String labelShell = activity.getString(R.string.installer_source_shell);
        String labelCustom = activity.getString(R.string.installer_source_custom);
        List<String> sourceLabels = new ArrayList<>();
        sourceLabels.add(labelSelf);
        sourceLabels.add(labelInitiator);
        sourceLabels.add(labelPlay);
        sourceLabels.add(labelShell);
        sourceLabels.add(labelCustom);
        installerSourceTv.setAdapter(dropdownAdapter(sourceLabels));
        String currentSource = InstallerConfig.getMode(activity);
        if (InstallerConfig.MODE_PLAY.equals(currentSource)) installerSourceTv.setText(labelPlay, false);
        else if (InstallerConfig.MODE_SHELL.equals(currentSource)) installerSourceTv.setText(labelShell, false);
        else if (InstallerConfig.MODE_CUSTOM.equals(currentSource)) installerSourceTv.setText(labelCustom, false);
        else if (InstallerConfig.MODE_INITIATOR.equals(currentSource)) installerSourceTv.setText(labelInitiator, false);
        else installerSourceTv.setText(labelSelf, false);
        Runnable refreshCustomPkg = () -> installerCustomPkgLayout.setVisibility(
                InstallerConfig.MODE_CUSTOM.equals(InstallerConfig.getMode(activity))
                        ? View.VISIBLE : View.GONE);
        refreshCustomPkg.run();
        installerSourceTv.setOnItemClickListener((parent, view, position, id) -> {
            String picked = sourceLabels.get(position);
            if (picked.equals(labelPlay)) InstallerConfig.setMode(activity, InstallerConfig.MODE_PLAY);
            else if (picked.equals(labelShell)) InstallerConfig.setMode(activity, InstallerConfig.MODE_SHELL);
            else if (picked.equals(labelCustom)) InstallerConfig.setMode(activity, InstallerConfig.MODE_CUSTOM);
            else if (picked.equals(labelInitiator)) InstallerConfig.setMode(activity, InstallerConfig.MODE_INITIATOR);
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
                    installerCustomPkgEt.setError("Invalid package name");
                    return;
                }
                settings.edit().putString("installer_custom_pkg", v).apply();
            }
        });

        // ---- Per-channel feature switches (keys unchanged) ----
        silentInstallToggle.setChecked(settings.getBoolean("silent_install", false));
        silentInstallToggle.setOnCheckedChangeListener((v, checked) -> settings.edit().putBoolean("silent_install", checked).apply());

        shizukuSilentToggle.setChecked(settings.getBoolean("shizuku_silent_install", false));
        shizukuSilentToggle.setOnCheckedChangeListener((v, checked) -> {
            settings.edit().putBoolean("shizuku_silent_install", checked).apply();
            if (checked) {
                final Context appCtx = activity.getApplicationContext();
                AppExecutors.io().execute(() -> PrivilegeManager.Shizuku.warmUp(appCtx));
            }
        });

        rootFileOpsToggle.setChecked(settings.getBoolean("root_file_ops",
                !settings.contains("root_file_ops")));
        rootFileOpsToggle.setOnCheckedChangeListener((v, checked) -> settings.edit().putBoolean("root_file_ops", checked).apply());

        shizukuFileOpsToggle.setChecked(settings.getBoolean("shizuku_file_ops", false));
        shizukuFileOpsToggle.setOnCheckedChangeListener((v, checked) -> {
            settings.edit().putBoolean("shizuku_file_ops", checked).apply();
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
        rootExtractorToggle.setOnCheckedChangeListener((v, checked) -> settings.edit().putBoolean("root_extractor", checked).apply());

        // ---- Channel switches + status rendering ----
        String labelChecking = activity.getString(R.string.channel_checking);
        String labelUnavailable = activity.getString(R.string.channel_unavailable);
        String labelDhizukuNotInstalled = activity.getString(R.string.dhizuku_not_installed);
        String labelDhizukuPending = activity.getString(R.string.dhizuku_pending);
        String labelDhizukuGranted = activity.getString(R.string.dhizuku_granted);

        // One render pass for all three channel cards; called on the UI
        // thread only. Probe results arrive async and re-render.
        Runnable applyChannelUi = () -> {
            boolean rootOn = PrivilegeChannelPrefs.enabled(activity, PrivilegeChannelPrefs.Channel.ROOT);
            boolean dhizukuOn = PrivilegeChannelPrefs.enabled(activity, PrivilegeChannelPrefs.Channel.DHIZUKU);
            boolean shizukuOn = PrivilegeChannelPrefs.enabled(activity, PrivilegeChannelPrefs.Channel.SHIZUKU);

            // Suppress listener feedback while restoring switch states.
            suppressChannelListeners[0] = true;
            rootChannelToggle.setChecked(rootOn);
            dhizukuChannelToggle.setChecked(dhizukuOn);
            shizukuChannelToggle.setChecked(shizukuOn);
            suppressChannelListeners[0] = false;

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
            suppressChannelListeners[0] = true;
            if (rootAvail != null) {
                rootChannelToggle.setEnabled(rootAvail || rootOn);
            }
            if (dhizukuAvail != null) {
                dhizukuChannelToggle.setEnabled(dhizukuAvail || dhizukuOn);
            }
            if (shizukuRunning != null) {
                shizukuChannelToggle.setEnabled(shizukuRunning || shizukuOn);
            }
            suppressChannelListeners[0] = false;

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
            groupInstall.setVisibility(rootReady || shizukuReady ? View.VISIBLE : View.GONE);
            silentInstallToggle.setEnabled(rootReady);
            rootFileOpsToggle.setEnabled(rootReady);
            rootExtractorToggle.setEnabled(rootReady);
            rebootMenuBtn.setVisibility(rootReady ? View.VISIBLE : View.GONE);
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
                        : activity.getString(R.string.dhizuku_pending).length() > 0
                            ? activity.getString(R.string.shizuku_running_no_perm)
                            : labelUnavailable);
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
            if (suppressChannelListeners[0]) return;
            PrivilegeChannelPrefs.setEnabled(activity, PrivilegeChannelPrefs.Channel.ROOT, checked);
            PrivilegeManager.invalidateRouting();
            // Mirror the legacy string only — never toggle sibling channels.
            WorkingModePrefs.refreshMirror(activity);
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
                        if (!PrivilegeChannelPrefs.enabled(activity, PrivilegeChannelPrefs.Channel.ROOT)) {
                            applyChannelUi.run();
                            return;
                        }
                        if (ok && !settings.contains("root_file_ops")) {
                            settings.edit().putBoolean("root_file_ops", true).apply();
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
            if (suppressChannelListeners[0]) return;
            PrivilegeChannelPrefs.setEnabled(activity, PrivilegeChannelPrefs.Channel.DHIZUKU, checked);
            PrivilegeManager.invalidateRouting();
            applyChannelUi.run();
            if (checked) {
                final Context appCtx = activity.getApplicationContext();
                AppExecutors.io().execute(() -> {
                    boolean avail = PrivilegeManager.Dhizuku.isAvailable(appCtx);
                    boolean granted = avail && PrivilegeManager.Dhizuku.isPermissionGranted(appCtx);
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (!PrivilegeChannelPrefs.enabled(activity, PrivilegeChannelPrefs.Channel.DHIZUKU)) {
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
                            requestDhizukuPerm(applyChannelUi::run);
                        }
                    });
                });
            }
        });

        shizukuChannelToggle.setOnCheckedChangeListener((btn, checked) -> {
            if (suppressChannelListeners[0]) return;
            PrivilegeChannelPrefs.setEnabled(activity, PrivilegeChannelPrefs.Channel.SHIZUKU, checked);
            PrivilegeManager.invalidateRouting();
            WorkingModePrefs.refreshMirror(activity);
            applyChannelUi.run();
            if (checked && Build.VERSION.SDK_INT >= 23) {
                final Context appCtx = activity.getApplicationContext();
                AppExecutors.io().execute(() -> {
                    boolean running = PrivilegeManager.Shizuku.isRunning();
                    boolean granted = running && PrivilegeManager.Shizuku.hasPermission();
                    if (granted) PrivilegeManager.Shizuku.warmUp(appCtx);
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (!PrivilegeChannelPrefs.enabled(activity, PrivilegeChannelPrefs.Channel.SHIZUKU)) {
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
                            requestShizukuPerm(applyChannelUi::run);
                        }
                    });
                });
            }
        });

        grantShizukuBtn.setOnClickListener(v -> requestShizukuPerm(applyChannelUi::run));
        grantDhizukuBtn.setOnClickListener(v -> requestDhizukuPerm(applyChannelUi::run));

        rebootMenuBtn.setOnClickListener(v -> showRebootDialog());

        setupDeadManProtectionCard(root);
    }

    private void setupDeadManProtectionCard(ViewFinder root) {
        TextView statusTv = root.findViewById(R.id.deadManStatusTv);
        MaterialSwitch guardToggle = root.findViewById(R.id.deadManProtectionToggle);
        MaterialSwitch scriptAuditToggle = root.findViewById(R.id.deadManScriptAuditToggle);
        MaterialButton rulesBtn = root.findViewById(R.id.deadManRulesBtn);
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

    private void setupInstallInfoSetting(ViewFinder root) {
        View installInfoRoot = root.findViewById(R.id.installInfoSelect);
        if (installInfoRoot == null) return;
        AutoCompleteTextView installInfoTv = MpFields.attachSelect(installInfoRoot,
                activity.getString(R.string.install_info_mode)).input;
        String labelNever = activity.getString(R.string.install_info_never);
        String labelWhenDiffers = activity.getString(R.string.install_info_when_differs);
        String labelAlways = activity.getString(R.string.install_info_always);
        List<String> installInfoLabels = new ArrayList<>();
        installInfoLabels.add(labelWhenDiffers);
        installInfoLabels.add(labelAlways);
        installInfoLabels.add(labelNever);
        installInfoTv.setAdapter(dropdownAdapter(installInfoLabels));
        String infoMode = InstallerConfig.getInstallInfoMode(activity);
        if (InstallerConfig.INFO_MODE_ALWAYS.equals(infoMode)) installInfoTv.setText(labelAlways, false);
        else if (InstallerConfig.INFO_MODE_NEVER.equals(infoMode)) installInfoTv.setText(labelNever, false);
        else installInfoTv.setText(labelWhenDiffers, false);
        installInfoTv.setOnItemClickListener((parent, view, position, id) -> {
            String picked = installInfoLabels.get(position);
            if (picked.equals(labelAlways)) InstallerConfig.setInstallInfoMode(activity, InstallerConfig.INFO_MODE_ALWAYS);
            else if (picked.equals(labelNever)) InstallerConfig.setInstallInfoMode(activity, InstallerConfig.INFO_MODE_NEVER);
            else InstallerConfig.setInstallInfoMode(activity, InstallerConfig.INFO_MODE_WHEN_SIGNATURE_DIFFERS);
        });
    }

    private void requestShizukuPerm(Runnable onResult) {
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

    private void requestDhizukuPerm(Runnable onResult) {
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

    private void saveSuCommand(ViewFinder root) {
        try {
            TextInputEditText suCommandEt = root.findViewById(R.id.suCommandEt);
            if (suCommandEt == null) return;
            String cmd = suCommandEt.getText() != null ? suCommandEt.getText().toString().trim() : "";
            if (!cmd.isEmpty() && !cmd.matches("^[A-Za-z0-9_./-]+$")) {
                MpFeedback.show(activity, "Invalid su command, keeping previous", null);
                return;
            }
            PreferenceManager.getDefaultSharedPreferences(activity).edit()
                    .putString("su_command", cmd).apply();
            PrivilegeManager.Root.refreshRootCache(activity);
        } catch (Exception ignored) {
        }
    }

    private void refreshFileLists() {
        if (host == null) return;
        try {
            host.refreshVisibleFileLists();
        } catch (Exception ignored) {
        }
    }

    private void refreshSidebar() {
        if (host == null) return;
        try {
            host.refreshSidebarAsync(host.getSidebarSectionOrder());
        } catch (Exception ignored) {
        }
    }

    private void refreshRightMenu() {
        if (host == null) return;
        try {
            host.refreshRightMenuDrawer();
        } catch (Exception ignored) {
        }
    }

    private void applySystemThemeFlag(boolean system) {
        if (host != null) host.setSystemTheme(system);
    }

    private boolean isLogEnabled() {
        if (host != null) return host.isLogEnabled();
        return PreferenceManager.getDefaultSharedPreferences(activity)
                .getBoolean("logEnabled", false);
    }

    private void setLogEnabled(boolean enabled) {
        if (host != null) {
            host.setLogEnabled(enabled);
            return;
        }
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
                .putBoolean("logEnabled", enabled).apply();
    }

    private boolean isCheckForUpdates() {
        if (host != null) return host.isCheckForUpdates();
        return PreferenceManager.getDefaultSharedPreferences(activity)
                .getBoolean("checkForUpdates", true);
    }

    private void setCheckForUpdates(boolean enabled) {
        if (host != null) {
            host.setCheckForUpdates(enabled);
            return;
        }
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
                .putBoolean("checkForUpdates", enabled).apply();
    }

    private String homeDirPath(int pane) {
        if (host != null) {
            File dir = pane == 1 ? host.getHomeDir1() : host.getHomeDir2();
            return dir != null ? dir.getPath() : "";
        }
        String key = pane == 1 ? "home1" : "home2";
        String path = PreferenceManager.getDefaultSharedPreferences(activity).getString(key, null);
        return TextUtils.isEmpty(path) ? Environment.getExternalStorageDirectory().getPath() : path;
    }

    private void showRebootDialog() {
        if (!PrivilegeManager.Root.isRootMode(activity)) {
            MpFeedback.show(activity, activity.getString(R.string.root_mode_is_disabled), null);
            return;
        }

        String[] options = {activity.getString(R.string.reboot), activity.getString(R.string.reboot_recovery), activity.getString(R.string.reboot_bootloader), activity.getString(R.string.power_off)};

        AlertDialog rebootDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.reboot_options)
                .setItems(options, (dialog, which) -> {
                    String message;
                    switch (which) {
                        case 0: message = activity.getString(R.string.reboot_the_device_now); break;
                        case 1: message = activity.getString(R.string.reboot_into_recovery_mode); break;
                        case 2: message = activity.getString(R.string.reboot_into_bootloader_fastboot); break;
                        case 3: message = activity.getString(R.string.power_off_the_device); break;
                        default: return;
                    }
                    Runnable doReboot = () -> {
                        try {
                            switch (which) {
                                case 0: PrivilegeManager.Root.reboot(activity, null); break;
                                case 1: PrivilegeManager.Root.reboot(activity, "recovery"); break;
                                case 2: PrivilegeManager.Root.reboot(activity, "bootloader"); break;
                                case 3: PrivilegeManager.Root.reboot(activity, "-p"); break;
                            }
                            MpFeedback.show(activity, "Rebooting...", null);
                        } catch (Exception e) {
                            MpFeedback.show(activity, "Reboot failed: " + e.getMessage(), null);
                        }
                    };
                    if (DeadManProtectionManager.isEnabled(activity)) {
                        DeadManProtectionManager.RiskReport report = DeadManProtectionManager.assessFileOperation(
                                DeadManProtectionManager.OperationType.REBOOT_CRITICAL,
                                java.util.Collections.singletonList("/"), true);
                        DeadManWarningDialog.confirmReport(activity, report,
                                activity.getString(R.string.confirm), doReboot, null);
                    } else {
                        AlertDialog confirmDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                                .setTitle(options[which])
                                .setMessage(message)
                                .setPositiveButton(activity.getString(R.string.confirm), (d2, w2) -> doReboot.run())
                                .setNegativeButton(android.R.string.cancel, null));
                        applyChrome(confirmDialog);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(rebootDialog);
    }

    private void performCloudBackupNow(View button) {
        List<NetworkProfile> profiles = RemoteCloudBackupHelper.loadProfiles(activity);
        if (profiles.isEmpty()) {
            performBmgrCloudBackupNow(button);
            return;
        }
        String[] options = new String[]{
                activity.getString(R.string.cloud_backup_now),
                activity.getString(R.string.cloud_backup_upload_remote),
                activity.getString(R.string.cloud_backup_restore_remote)
        };
        AlertDialog chooser = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.cloud_backup_now)
                .setItems(options, (d, which) -> {
                    if (which == 0) {
                        performBmgrCloudBackupNow(button);
                    } else {
                        showRemoteCloudProfilePicker(profiles, which == 1);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(chooser);
    }

    private void showRemoteCloudProfilePicker(List<NetworkProfile> profiles, boolean upload) {
        String[] names = new String[profiles.size()];
        for (int i = 0; i < profiles.size(); i++) {
            NetworkProfile p = profiles.get(i);
            names[i] = p.name + " (" + p.protocol + ")";
        }
        AlertDialog picker = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(upload ? R.string.cloud_backup_upload_title : R.string.cloud_backup_restore_title)
                .setItems(names, (d, idx) -> {
                    NetworkProfile chosen = profiles.get(idx);
                    if (upload) {
                        startRemoteCloudBackup(chosen, true);
                    } else {
                        // Restore replaces every preference. A profile tap
                        // must never do that without explicit confirmation,
                        // unlike the deliberate local file pick below.
                        AlertDialog confirm = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                                .setTitle(R.string.cloud_backup_restore_title)
                                .setMessage(R.string.cloud_backup_restore_confirm)
                                .setPositiveButton(android.R.string.ok,
                                        (dd, w) -> startRemoteCloudBackup(chosen, false))
                                .setNegativeButton(android.R.string.cancel, null));
                        applyChrome(confirm);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(picker);
    }

    private void startRemoteCloudBackup(NetworkProfile chosen, boolean upload) {
        if (!cloudBackupInFlight.compareAndSet(false, true)) return;
        AppExecutors.io().execute(() -> {
            try {
                if (upload) {
                    RemoteCloudBackupHelper.backupToProfile(
                            activity, chosen, RemoteCloudBackupHelper.DEFAULT_REMOTE_FILENAME);
                    cloudBackupInFlight.set(false);
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            MpFeedback.show(activity,
                                    activity.getString(R.string.cloud_backup_now_success), null));
                } else {
                    String restoredLocales = RemoteCloudBackupHelper.restoreFromProfile(
                            activity, chosen, RemoteCloudBackupHelper.DEFAULT_REMOTE_FILENAME);
                    SettingsAutoBackupManager.onAppPathDirChanged(activity);
                    cloudBackupInFlight.set(false);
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
                            if (host != null && host != activity && !host.isFinishing() && !host.isDestroyed()) {
                                host.recreate();
                            }
                            activity.recreate();
                        }
                    });
                }
            } catch (Throwable t) {
                cloudBackupInFlight.set(false);
                String msg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                AppExecutors.runOnUiIfAlive(activity, () ->
                        MpFeedback.show(activity,
                                activity.getString(R.string.cloud_backup_now_failed, msg), null));
            }
        });
    }

    private void performBmgrCloudBackupNow(View button) {
        if (!cloudBackupInFlight.compareAndSet(false, true)) return;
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
                cloudBackupInFlight.set(false);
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
                        showCloudBackupSettingsPrompt(R.string.cloud_backup_now_no_privilege);
                        break;
                    case BACKUP_DISABLED:
                        showCloudBackupSettingsPrompt(R.string.cloud_backup_now_disabled);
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

    private void showCloudBackupSettingsPrompt(int messageRes) {
        DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.cloud_backup_now)
                .setMessage(messageRes)
                .setPositiveButton(R.string.open_system_backup_settings, (d, w) -> openSystemBackupSettings())
                .setNegativeButton(android.R.string.cancel, null));
    }

    private void openSystemBackupSettings() {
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

    private void updateAutoBackupPathText() {
        if (autoBackupPathText == null) return;
        autoBackupPathText.setText(activity.getString(R.string.auto_backup_path_label,
                SettingsAutoBackupManager.getAutoBackupFile(activity).getAbsolutePath()));
    }

    private void performExportSettings() {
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

    private void performImportSettings() {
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
                                if (host != null && host != activity && !host.isFinishing() && !host.isDestroyed()) {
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

    private void setupClearCache(ViewFinder root) {
        View btnClear = root.findViewById(R.id.btnClearCache);
        TextView cacheDesc = root.findViewById(R.id.cacheSizeText);
        if (btnClear == null) return;

        updateCacheSizeDisplay(cacheDesc);

        btnClear.setOnClickListener(v -> {
            AppExecutors.io().execute(() -> {
                long totalBytes = calculateTotalCacheBytes();
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (totalBytes <= 0) {
                        MpFeedback.show(activity, activity.getString(R.string.clear_cache_empty), null);
                        return;
                    }
                    String formatted = FileSize.getHumanReadableFileSize(totalBytes);
                    AlertDialog cacheDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.clear_cache_confirm_title)
                            .setMessage(activity.getString(R.string.clear_cache_confirm_msg, formatted))
                            .setPositiveButton(R.string.clear_cache, (dialog, which) -> performClearCache(cacheDesc))
                            .setNegativeButton(android.R.string.cancel, null));
                    applyChrome(cacheDialog);
                });
            });
        });
    }

    private void updateCacheSizeDisplay(TextView cacheDesc) {
        if (cacheDesc == null) return;
        AppExecutors.io().execute(() -> {
            long totalBytes = calculateTotalCacheBytes();
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (totalBytes > 0) {
                    cacheDesc.setText(activity.getString(R.string.clear_cache_desc) + " (" + FileSize.getHumanReadableFileSize(totalBytes) + ")");
                } else {
                    cacheDesc.setText(R.string.clear_cache_desc);
                }
            });
        });
    }

    private long calculateTotalCacheBytes() {
        long total = 0L;
        try {
            File internal = activity.getCacheDir();
            if (internal != null && internal.exists()) total += getCleanableDirectorySize(internal);
            File external = activity.getExternalCacheDir();
            if (external != null && external.exists()) total += getCleanableDirectorySize(external);
        } catch (Exception ignored) {
        }
        return total;
    }

    /**
     * Preserves high-value caches that are lightweight but expensive to regenerate:
     * - apk_icon_cache / extractor_icons / apk_icon_tmp: App thumbnails & icons (prevents laggy reloads)
     * - oat_primary / code_cache: Pre-compiled runtime JIT/AOT code
     * - text_editor_session_*.json: Unsaved text editor drafts & sessions
     * - xposed-user-key.jks: User signing keystores
     */
    private static boolean isProtectedCacheItem(File file) {
        if (file == null) return false;
        String name = file.getName();
        if ("apk_icon_cache".equals(name) || "extractor_icons".equals(name) || "apk_icon_tmp".equals(name)) return true;
        if ("oat_primary".equals(name) || "code_cache".equals(name)) return true;
        String lower = name.toLowerCase(Locale.ROOT);
        if (name.startsWith("text_editor_session_") && lower.endsWith(".json")) return true;
        if (lower.endsWith(".jks") || lower.endsWith(".bks") || lower.endsWith(".keystore")) return true;
        return false;
    }

    private static long getCleanableDirectorySize(File dir) {
        if (dir == null || !dir.exists()) return 0L;
        long bytes = 0L;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (isProtectedCacheItem(child)) continue;
                if (child.isDirectory()) bytes += getCleanableDirectorySize(child);
                else bytes += child.length();
            }
        }
        return bytes;
    }

    private static void deleteCleanableDirContents(File dir) {
        if (dir == null || !dir.exists()) return;
        File[] children = dir.listFiles();
        if (children != null) {
            for (File child : children) {
                if (isProtectedCacheItem(child)) continue;
                if (child.isDirectory()) {
                    deleteCleanableDirContents(child);
                    //noinspection ResultOfMethodCallIgnored
                    child.delete();
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    child.delete();
                }
            }
        }
    }

    private void performClearCache(TextView cacheDesc) {
        AppExecutors.io().execute(() -> {
            long before = calculateTotalCacheBytes();
            try {
                deleteCleanableDirContents(activity.getCacheDir());
                deleteCleanableDirContents(activity.getExternalCacheDir());
                ArchiveStagingStore.pruneMissingFromDisk();
            } catch (Exception ignored) {
            }
            long after = calculateTotalCacheBytes();
            long freed = Math.max(0L, before - after);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                String freedStr = FileSize.getHumanReadableFileSize(freed > 0 ? freed : before);
                MpFeedback.show(activity, activity.getString(R.string.clear_cache_success, freedStr), null);
                updateCacheSizeDisplay(cacheDesc);
                if (activity instanceof MainActivity ma) {
                    ma.updateArchiveSaveButtons();
                }
            });
        });
    }
}
