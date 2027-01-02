package io.github.abdurazaaqmohammed.feature.files;
import io.github.abdurazaaqmohammed.ui.system.adb.AdbSettingsRow;
import io.github.abdurazaaqmohammed.ui.files.BottomBarButtonPickerDialog;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.files.CacheCleanupRules;
import io.github.abdurazaaqmohammed.domain.settings.main.AppSettingsPrefsPort;
import io.github.abdurazaaqmohammed.privilege.internal.InstallerConfig;
import io.github.abdurazaaqmohammed.i18n.LanguagePacks;
import io.github.abdurazaaqmohammed.feature.files.BottomBarButtonCatalog.BarScope;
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
import io.github.abdurazaaqmohammed.ui.common.components.MpInfoExpand;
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
import androidx.appcompat.app.AlertDialog;
import androidx.annotation.Nullable;
import io.github.abdurazaaqmohammed.ui.common.util.ConfirmingSwitch;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.main.FileMenuCustomizer;
import io.github.abdurazaaqmohammed.ui.files.FileMenuOrder;
import io.github.abdurazaaqmohammed.ui.main.LauncherIcons;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.ui.main.PaneHighlightView;
import io.github.abdurazaaqmohammed.ui.files.settings.MainSettingsActivity;
import io.github.abdurazaaqmohammed.ui.signing.SignatureKeyDialog;
import io.github.abdurazaaqmohammed.util.archive.ArchiveStagingStore;
import io.github.abdurazaaqmohammed.util.archive.CompressionLevelLabels;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.RecycleBin;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.CloudBackupParser;
import io.github.abdurazaaqmohammed.util.misc.EditorTasks;
import io.github.abdurazaaqmohammed.feature.files.network.NetworkProfile;
import io.github.abdurazaaqmohammed.util.misc.CloudBackupTrigger;
import io.github.abdurazaaqmohammed.util.misc.SettingsAutoBackupManager;
import io.github.abdurazaaqmohammed.util.misc.SettingsBackupHelper;
import io.github.abdurazaaqmohammed.util.misc.UpdateUtil;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.text.PackageGuards;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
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
import android.widget.Filter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Space;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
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
import io.github.abdurazaaqmohammed.domain.settings.InstalledExtraPacks;
import io.github.abdurazaaqmohammed.domain.settings.LocaleTagRules;
import io.github.abdurazaaqmohammed.domain.settings.BarCardRules;
import io.github.abdurazaaqmohammed.domain.settings.AppearancePrefRules;
import io.github.abdurazaaqmohammed.domain.settings.BehaviorPageRules;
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

    private final AppCompatActivity activity;
    private final MainActivity host;
    private final ExternalSettingLauncher externalSettingLauncher;
    /** Listener feedback guard while channel switches are restored programmatically. */
    private final boolean[] suppressChannelListeners = {false};
    private final AtomicBoolean cloudBackupInFlight = new AtomicBoolean(false);
    private Runnable refreshBottomBarsUi;
    private static final String[] DATE_PRESETS = {
            "yy-MM-dd HH:mm",
            "yyyy-MM-dd HH:mm",
            "dd/MM/yyyy HH:mm",
            "MM-dd-yyyy hh:mm a",
            "EEE, dd MMM yyyy HH:mm"
    };
    private static final String ICON_STYLE_CLASSIC = "classic";
    private static final String ICON_STYLE_MODERN = "modern";
    private static final String ICON_STYLE_3D = "3d";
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

    private AppSettingsPrefsPort appPrefs() {
        return ServiceLocator.get().appSettingsPrefs();
    }

    /** Theme-editor launcher row: exposes the bundled alias choices without
     *  letting ui.common depend on ui.main. */
    private static LauncherIconChoices themeEditorLauncherIcons() {
        LauncherIcons.Choice[] choices = LauncherIcons.choices();
        List<LauncherIconChoices.Entry> entries = new ArrayList<>(choices.length);
        for (LauncherIcons.Choice choice : choices) {
            entries.add(new LauncherIconChoices.Entry(choice.id, choice.labelRes));
        }
        return () -> entries;
    }

    private void updateInstalledThemeButton(TextView valueView, ThemePacks.Snapshot pack) {
        // The row title carries the base label. The body shows only an
        // active theme pack name.
        CharSequence text = pack == null ? ""
                : activity.getString(R.string.installed_theme_current, pack.name);
        valueView.setText(text);
        if (valueView.getParent() instanceof View host) {
            host.setVisibility(TextUtils.isEmpty(text) ? View.GONE : View.VISIBLE);
        }
    }

    private void showInstalledThemes(View button, TextView valueView, MaterialButtonToggleGroup builtIns) {
        button.setEnabled(false);
        Context app = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            var entries = ThemePacks.discover(app);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                button.setEnabled(true);
                if (activity.isFinishing() || activity.isDestroyed()) return;
                var dialog = BaseDialog.builder(activity) .setTitle(R.string.installed_themes)
                        .setNegativeButton(android.R.string.cancel, null);
                if (entries.isEmpty()) {
                    dialog.setMessage(R.string.installed_themes_empty);
                    DialogUtil.applyAppFont(DialogUtil.showHorizontal(dialog));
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
                            updateInstalledThemeButton(valueView, ThemePacks.active(activity));
                            refreshTheme();
                        });
                    });
                }));
                DialogUtil.applyAppFont(themesDialog);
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
        AppSettingsPrefsPort settings = appPrefs();
        switch (pageIndex) {
            case 0 -> bindFilesPage(pageRoot, settings);
            case 1 -> bindRootPage(pageRoot, settings);
            case 2 -> bindGeneralPage(pageRoot, settings);
            case 3 -> bindBehaviorPage(pageRoot, settings);
            case 4 -> bindOtherPage(pageRoot, settings);
        }
    }

    private void bindFilesPage(ViewFinder root, AppSettingsPrefsPort settings) {
        MpFields.SettingsSection folders = attachFilesSection(
                root, R.id.sectionFoldersCard, R.string.folders, 0, settings);
        MpFields.SettingsSection fileOps = attachFilesSection(
                root, R.id.sectionFileOpsCard, R.string.file_operations, 1, settings);
        setupFolderSettings(folders, settings);
        setupFileOpsSettings(fileOps, settings);
    }

    private void bindRootPage(ViewFinder root, AppSettingsPrefsPort settings) {
        setupAccessSettings(root, settings);
    }

    private void bindGeneralPage(ViewFinder settingsDialog, AppSettingsPrefsPort settings) {
        MpFields.SettingsSection themeSection = attachGeneralSection(
                settingsDialog, R.id.sectionThemeCard, R.string.theme, 0, settings);
        // The theme header shows the theme pack label, like the old header.
        themeSection.titleView.setText(ThemeRegistry.packLabel(activity, "settings.theme",
                activity.getString(R.string.theme)));
        MpFields.SettingsSection appearanceSection = attachGeneralSection(
                settingsDialog, R.id.sectionAppearanceCard, R.string.appearance, 1, settings);
        MpFields.SettingsSection layoutSection = attachGeneralSection(
                settingsDialog, R.id.sectionLayoutCard, R.string.settings_layout, 2, settings);

        // Theme composites and rows, in display order. The accent row opens
        // the color scheme dialog; the value line lives in the row body.
        moveToSection(themeSection, settingsDialog.findViewById(R.id.themeToggleGroup));
        MaterialButtonToggleGroup themeButtons = settingsDialog.findViewById(R.id.themeToggleGroup);
        String currentThemeId = ThemeRegistry.getCurrentId(activity);
        ThemePacks.Snapshot activePack = ThemePacks.active(activity);
        MpFields.SettingsRow accentHolder = newRow(themeSection, R.id.accentColorRow,
                R.string.accent_color, R.drawable.ic_palette_wand);
        accentHolder.tailGroup.addView(mpChevron(accentHolder.root));
        TextView accentValue = mpPathText(accentHolder, R.id.accentColorValue);
        View.OnClickListener accentClick = v ->
                io.github.abdurazaaqmohammed.ui.common.theme.ColorSchemeDialog.show(
                        activity, this::refreshTheme);
        View accentRow = accentHolder.root;
        if (accentRow != null) {
            // The accent row stays enabled in the Pure Black theme: the scheme
            // recolors accent roles while surfaces remain black.
            accentRow.setOnClickListener(accentClick);
        }
        if (accentValue != null) {
            Runnable refreshAccent = () -> accentValue.setText( ThemeRegistry.currentAccentLabel(activity));
            refreshAccent.run();
            if (accentRow != null) {
                accentRow.setOnLongClickListener(v -> {
                    refreshAccent.run();
                    return true;
                });
            }
        }

        // Theme rows: the value line moves into the row body container.
        MpFields.SettingsRow installedRow = newRow(themeSection, R.id.installedThemesButton,
                R.string.installed_themes, R.drawable.ic_palette_wand);
        TextView installedValue = mpPathText(installedRow, R.id.installedThemesValue);
        installedRow.tailGroup.addView(mpChevron(installedRow.root));
        updateInstalledThemeButton(installedValue, activePack);
        installedRow.root.setOnClickListener(v ->
                showInstalledThemes(installedRow.root, installedValue, themeButtons));

        MpFields.SettingsRow myThemesRow = newRow(themeSection, R.id.myThemesButton,
                R.string.my_themes, R.drawable.edit_24px);
        myThemesRow.tailGroup.addView(mpChevron(myThemesRow.root));

        MpFields.SettingsRow appIconRow = newRow(themeSection, R.id.appIconButton,
                R.string.app_icon_title, R.drawable.ic_android_24);
        appIconRow.tailGroup.addView(mpChevron(appIconRow.root));

        MpFields.SettingsRow badgeRow = newRow(themeSection, R.id.shortcutAppBadgeRow,
                R.string.shortcut_app_badge, R.drawable.baseline_open_in_new_24);
        mpStaticBody(badgeRow, R.string.shortcut_app_badge_desc);
        MaterialSwitch shortcutAppBadgeToggle = mpSwitch(badgeRow,
                R.id.shortcutAppBadgeToggle, R.string.shortcut_app_badge);
        shortcutAppBadgeToggle.setChecked(
                io.github.abdurazaaqmohammed.ui.common.util.ShortcutIcons.showAppBadge(activity));
        shortcutAppBadgeToggle.setOnCheckedChangeListener((v, checked) -> {
            io.github.abdurazaaqmohammed.ui.common.util.ShortcutIcons.setShowAppBadge(activity, checked);
            io.github.abdurazaaqmohammed.ui.system.ToolShortcuts.refreshPinnedToolShortcuts(activity);
        });

        // Appearance composites and rows, in display order. The setup
        // methods below wire the rows by their stable ids.
        moveToSection(appearanceSection, settingsDialog.findViewById(R.id.fileSizeCard));
        moveToSection(appearanceSection, settingsDialog.findViewById(R.id.iconStyleCard));
        moveToSection(appearanceSection, settingsDialog.findViewById(R.id.fileLinesCard));
        newSelectRow(appearanceSection, R.id.fontSelect, R.string.app_font, R.drawable.ic_font_aa_24px);
        newSelectRow(appearanceSection, R.id.dateFormatSelect, R.string.date_format,
                R.drawable.ic_calendar_today_24);
        newSelectRow(appearanceSection, R.id.languageSelect, R.string.language, R.drawable.language_24px);
        moveToSection(appearanceSection, settingsDialog.findViewById(R.id.languagePackImportHint));
        moveToSection(appearanceSection, settingsDialog.findViewById(R.id.removeLanguagePackBtn));
        newSelectRow(appearanceSection, R.id.paneHighlightSelect, R.string.pane_highlight_style,
                R.drawable.ic_preview_monitor_24);
        MpFields.SettingsRow animateRow = newRow(appearanceSection, R.id.paneHighlightAnimateRow,
                R.string.pane_highlight_animate, R.drawable.ic_flash_on_24px);
        mpSwitch(animateRow, R.id.paneHighlightAnimateSwitch, R.string.pane_highlight_animate);
        newSelectRow(appearanceSection, R.id.folderAnimSelect, R.string.folder_transition,
                R.drawable.folder_24px);
        MpFields.SettingsRow tightFontRow = newRow(appearanceSection,
                R.id.smallerFontTightButtonsRow, R.string.smaller_font_tight_buttons,
                R.drawable.ic_size_select);
        mpInfoBody(tightFontRow, R.id.smallerFontTightButtonsInfo, R.string.smaller_font_tight_buttons_summary);
        mpSwitch(tightFontRow, R.id.smallerFontTightButtonsSwitch,
                R.string.smaller_font_tight_buttons);

        MpFields.SettingsRow unifiedRow = newRow(layoutSection, R.id.settingsLayoutUnifiedRow,
                R.string.settings_layout_unified, R.drawable.stacks_24px);
        mpInfoBody(unifiedRow, R.id.settingsLayoutUnifiedInfo,
                R.string.settings_layout_unified_summary);
        mpSwitch(unifiedRow, R.id.settingsLayoutToggle, R.string.settings_layout_unified);

        View myThemes = settingsDialog.findViewById(R.id.myThemesButton);
        if (myThemes != null) myThemes.setOnClickListener(v ->
                ThemeEditorDialog.show(
                        activity, externalSettingLauncher, themeEditorLauncherIcons(), () -> {
                            ThemePacks.Snapshot selectedPack = ThemePacks.active(activity);
                            themeButtons.setSelectionRequired(OtherPageRules.defaultInstance.isSelectionRequired(selectedPack != null));
                            if (selectedPack != null) themeButtons.clearChecked();
                            updateInstalledThemeButton(installedValue, selectedPack);
                            refreshTheme();
                        }));
        View appIcon = settingsDialog.findViewById(R.id.appIconButton);
        if (appIcon != null) appIcon.setOnClickListener(v ->
                io.github.abdurazaaqmohammed.ui.main.LauncherIconDialog.show(activity));
        themeButtons.setSelectionRequired(OtherPageRules.defaultInstance.isSelectionRequired(activePack != null));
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
                updateInstalledThemeButton(installedValue, null);
                applySystemThemeFlag(system);
                ThemeRegistry.setCurrentId(activity, pluginId);
                settings.setThemeStyle(ThemeRegistry.currentStyleRes(activity));
                refreshTheme();
            }
        });

        setupAppearanceSettings(settingsDialog, settings);
        setupPaneHighlightSettings(settingsDialog, settings);
        setupFontSettings(settingsDialog, settings);
        setupLanguageSettings(settingsDialog);
    }

    /** Fold bitset for the general page sections: bit set = folded. */
    private static final String GENERAL_FOLD_KEY = "settings_fold_general";

    /**
     * Attaches one general-page section include, restores the stable section
     * id, and wires the header fold toggle to the page fold bitset. The
     * section index is the declaration order: 0 theme, 1 appearance,
     * 2 settings layout.
     */
    private MpFields.SettingsSection attachGeneralSection(ViewFinder root, int sectionId,
                                                          int titleRes, int index,
                                                          AppSettingsPrefsPort settings) {
        MpFields.SettingsSection section = MpFields.attachSection(
                root.findViewById(sectionId), activity.getString(titleRes));
        // attachSection uniquifies the template ids; restore the include id
        // so findViewById(R.id.<sectionId>) keeps resolving.
        section.root.setId(sectionId);
        section.titleView.setTag("subsection_header");
        int bits = settings.getInt(GENERAL_FOLD_KEY, 0);
        section.setExpanded((bits >> index & 1) == 0);
        section.headerView.setOnClickListener(v -> {
            section.setExpanded(!section.isExpanded());
            int current = settings.getInt(GENERAL_FOLD_KEY, 0);
            current = section.isExpanded() ? current & ~(1 << index) : current | (1 << index);
            settings.putInt(GENERAL_FOLD_KEY, current);
        });
        return section;
    }

    /** Moves one XML-declared composite into its section content group. */
    private static void moveToSection(MpFields.SettingsSection section, View child) {
        if (section == null || child == null) return;
        detachFromParent(child);
        section.contentGroup.addView(child);
    }

    /**
     * Resolves one code-attached single-line select row by its stable root
     * id. attachSelectRow keeps the holder on the root tag.
     */
    private static MpFields.SettingsSelectRow selectRowOf(ViewFinder root, int rowId) {
        View rowRoot = root.findViewById(rowId);
        Object holder = rowRoot != null ? rowRoot.getTag(R.id.mp_settings_select_row_holder) : null;
        return holder instanceof MpFields.SettingsSelectRow
                ? (MpFields.SettingsSelectRow) holder : null;
    }

    /**
     * Wires one general-page single-line select row. The value line shows
     * the current option. The row click lists the options in a
     * single-choice dialog built through BaseDialog. The pick callback
     * writes the preference; the value text follows the picked option.
     */
    private void wireGeneralSelect(MpFields.SettingsSelectRow row, CharSequence[] options,
                                   int selected, MpFields.ValueListener<Integer> onPick) {
        int[] current = {selected >= 0 && selected < options.length ? selected : 0};
        row.valueView.setText(options[current[0]]);
        row.root.setOnClickListener(v -> {
            AlertDialog dialog = buildSingleChoiceDialog(activity,
                    row.title.getText(), options, current[0], (d, which) -> {
                        current[0] = which;
                        onPick.onChanged(which);
                        row.valueView.setText(options[which]);
                        d.dismiss();
                    });
            DialogUtil.applyAppFont(dialog);
        });
    }

    /**
     * Opens the custom date pattern dialog. The presets list covers the
     * common shapes; this keeps the free-form entry the old editable
     * dropdown had.
     */
    private void showDatePatternDialog(MpFields.SettingsSelectRow dateRow, Runnable onSaved) {
        AlertDialog dialog = buildDatePatternDialog(
                activity, appPrefs().datePattern(), value -> {
                    saveDateFormat(value);
                    dateRow.valueView.setText(appPrefs().datePattern());
                    onSaved.run();
                });
        DialogUtil.applyAppFont(dialog);
    }

    private void bindBehaviorPage(ViewFinder settingsDialog, AppSettingsPrefsPort settings) {
        wireBehaviorRows(settingsDialog);
        setupHaptics(settingsDialog, settings);

        CompoundButton logSwitch = settingsDialog.findViewById(R.id.logToggle);
        logSwitch.setChecked(isLogEnabled());
        logSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> setLogEnabled(isChecked));

        CompoundButton playerModeSwitch = settingsDialog.findViewById(R.id.playerModeToggle);
        playerModeSwitch.setChecked(settings.playerOpenInActivity());
        playerModeSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> settings.setPlayerOpenInActivity(isChecked));

        CompoundButton backNavigatesFoldersToggle = settingsDialog.findViewById(R.id.backNavigatesFoldersToggle);
        backNavigatesFoldersToggle.setChecked(settings.backNavigatesFolders());
        backNavigatesFoldersToggle.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.setBackNavigatesFolders(isChecked));

        CompoundButton independentWindowsToggle = settingsDialog.findViewById(R.id.independentWindowsToggle);
        if (independentWindowsToggle != null) {
            ConfirmingSwitch.Handle independentWindowsHandle = ConfirmingSwitch.attach(
                    independentWindowsToggle,
                    toggle -> BaseDialog.builder(activity)
                            .setTitle(R.string.multi_activity_windows_warning_title)
                            .setMessage(R.string.multi_activity_windows_warning_message),
                    R.string.multi_activity_windows_enable,
                    () -> {
                        appPrefs().setMultiWindow(true);
                        EditorTasks.updateRecentsVisibility(activity, true);
                    },
                    () -> {
                        // Cancel/dismiss of the confirmation dialog also runs this
                        // callback; only sync tasks when the setting actually changes.
                        if (appPrefs().multiWindow()) {
                            appPrefs().setMultiWindow(false);
                            EditorTasks.updateRecentsVisibility(activity, false);
                        }
                    });
            independentWindowsHandle.setCheckedQuietly(appPrefs().multiWindow());
        }

        CompoundButton askBookmarkTabToggle = settingsDialog.findViewById(R.id.askBookmarkTabToggle);
        askBookmarkTabToggle.setChecked(settings.getBoolean("ask_bookmark_tab", false));
        askBookmarkTabToggle.setOnCheckedChangeListener((buttonView, isChecked) -> settings.putBoolean("ask_bookmark_tab", isChecked));

        CompoundButton sidebarBookmarksToggle = settingsDialog.findViewById(R.id.sidebarBookmarksToggle);
        sidebarBookmarksToggle.setChecked(settings.getBoolean("sidebar_show_bookmarks", true));
        sidebarBookmarksToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.putBoolean("sidebar_show_bookmarks", isChecked);
            refreshSidebar();
        });

        CompoundButton sidebarBookmarkGroupsToggle = settingsDialog.findViewById(R.id.sidebarBookmarkGroupsToggle);
        sidebarBookmarkGroupsToggle.setChecked(settings.getBoolean("sidebar_show_bookmark_groups", false));
        sidebarBookmarkGroupsToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.putBoolean("sidebar_show_bookmark_groups", isChecked);
            refreshSidebar();
        });

        CompoundButton sidebarPluginsToggle = settingsDialog.findViewById(R.id.sidebarPluginsToggle);
        sidebarPluginsToggle.setChecked(settings.getBoolean("sidebar_show_plugins", false));
        sidebarPluginsToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.putBoolean("sidebar_show_plugins", isChecked);
            refreshSidebar();
        });

        CompoundButton sidebarHideHeadersToggle = settingsDialog.findViewById(R.id.sidebarHideHeadersToggle);
        if (sidebarHideHeadersToggle != null) {
            sidebarHideHeadersToggle.setChecked(settings.getBoolean("sidebar_hide_section_headers", false));
            sidebarHideHeadersToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                settings.putBoolean("sidebar_hide_section_headers", isChecked);
                refreshSidebar();
            });
        }

        CompoundButton rightMenuHideHeadersToggle = settingsDialog.findViewById(R.id.rightMenuHideHeadersToggle);
        if (rightMenuHideHeadersToggle != null) {
            rightMenuHideHeadersToggle.setChecked(settings.getBoolean("right_menu_hide_section_headers", false));
            rightMenuHideHeadersToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                settings.putBoolean("right_menu_hide_section_headers", isChecked);
                refreshRightMenu();
            });
        }

        EditText searchHistoryLimitEt = settingsDialog.findViewById(R.id.searchHistoryLimitEt);
        if (searchHistoryLimitEt != null) {
            int limit = settings.searchHistoryLimit();
            searchHistoryLimitEt.setText(String.valueOf(limit));
        }

        CompoundButton autosign = settingsDialog.findViewById(R.id.autosign);
        autosign.setChecked(settings.autosign());
        autosign.setOnCheckedChangeListener((buttonView, isChecked) -> settings.setAutosign(isChecked));
        // Signature options are embedded in the Signing card instead of the old
        // "Sign Settings" dialog button; every change persists immediately.
        View signingCard = settingsDialog.findViewById(R.id.sectionSigningCard);
        if (signingCard != null) SignatureKeyDialog.bindLive(activity, signingCard);
    }

    /**
     * Fold persistence for the behavior page sections. Bit i follows the
     * section declaration order; a set bit means the section is collapsed.
     * The default of 0 keeps every section expanded.
     */
    private static final String PREF_BEHAVIOR_FOLD = "settings_fold_behavior";

    /**
     * Builds the behavior page on the section-container architecture. Each
     * section include attaches once and keeps its stable root id; rows
     * inflate into the section content group and take the pre-existing row
     * or select id. The two composite widgets that cannot inflate from a
     * row template (the signature form and the search-history field) stay
     * declared in the page and reparent into their hosts. Call before the
     * switches bind; the moved views keep their ids, so later lookups still
     * resolve.
     */
    private void wireBehaviorRows(ViewFinder root) {
        MpFields.SettingsSection behavior = attachBehaviorSection(root,
                R.id.sectionHapticCard, R.string.behavior, 0);
        MpFields.SettingsSection signing = attachBehaviorSection(root,
                R.id.sectionSigningCard, R.string.signing_card, 1);
        if (signing != null) {
            wireSwitchRow(root, signing.contentGroup, R.id.autosignRow,
                    R.string.auto_sign, R.drawable.ic_certificate_seal_24px, R.id.autosign, 0, 0);
            // The signature form is a composite include, not a settings row:
            // it moves whole into the Signing section content, ids intact.
            View form = root.findViewById(R.id.signatureFieldsForm);
            if (form != null) {
                form.setVisibility(View.VISIBLE);
                detachFromParent(form);
                signing.contentGroup.addView(form);
            }
        }
        if (behavior == null) return;
        // The old behavior-group container id moves to the content group.
        behavior.contentGroup.setId(R.id.sectionBehaviorCard);
        ViewGroup content = behavior.contentGroup;

        // Pure-choice selects: single-line rows with an options dialog.
        String[] menuSides = {
                activity.getString(R.string.shortcut_cat_right),
                activity.getString(R.string.shortcut_cat_left)
        };
        wireSelectRow(root, content, R.id.minimizedProcessesMenuSelect,
                R.string.minimized_processes_menu_side, R.drawable.horizontal_align_right_24px,
                menuSides, BehaviorPageRules.defaultInstance.menuSideToIndex(appPrefs().minimizedProcessesMenuSide()),
                pos -> {
                    appPrefs().setMinimizedProcessesMenuSide(BehaviorPageRules.defaultInstance.menuSideFromIndex(pos));
                    if (host != null) host.refreshMinimizedProcessesUi();
                });

        String[] displayModes = {
                activity.getString(R.string.minimized_display_grouped),
                activity.getString(R.string.minimized_display_individual)
        };
        wireSelectRow(root, content, R.id.minimizedProcessesDisplaySelect,
                R.string.minimized_processes_display_mode, R.drawable.tab_inactive_24px,
                displayModes, BehaviorPageRules.defaultInstance.displayModeToIndex(appPrefs().minimizedProcessesIndividual()),
                pos -> {
                    appPrefs().setMinimizedProcessesIndividual(BehaviorPageRules.defaultInstance.displayModeFromIndex(pos));
                    if (host != null) host.refreshMinimizedProcessesUi();
                });

        String[] installInfoOptions = {
                activity.getString(R.string.install_info_when_differs),
                activity.getString(R.string.install_info_always),
                activity.getString(R.string.install_info_never)
        };
        String infoMode = InstallerConfig.getInstallInfoMode(activity);
        wireSelectRow(root, content, R.id.installInfoSelect, R.string.install_info_mode,
                R.drawable.apk_document_24px, installInfoOptions,
                BehaviorPageRules.defaultInstance.installInfoModeToIndex(infoMode),
                pos -> {
                    InstallerConfig.setInstallInfoMode(activity,
                            BehaviorPageRules.defaultInstance.installInfoModeFromIndex(pos));
                });

        // Search history limit: stacked row hosts the declared text field.
        MpFields.SettingsRow historyRow = inflateRow(root, content, R.id.searchHistoryLimitRow,
                R.string.search_history_limit, R.drawable.ic_history,
                R.layout.view_settings_row_stacked);
        if (historyRow != null) {
            View field = root.findViewById(R.id.searchHistoryLimitField);
            if (field != null) {
                field.setVisibility(View.VISIBLE);
                field.setLayoutParams(new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                detachFromParent(field);
                historyRow.bottomContainer.addView(field);
            }
        }

        // Switch rows; the two navigation rows carry a collapsible info body.
        wireSwitchRow(root, content, R.id.hapticsEnabledRow, R.string.haptics_enabled,
                R.drawable.ic_tune_24, R.id.hapticsEnabled, 0, 0);
        wireSwitchRow(root, content, R.id.hapticsSelectionRow, R.string.haptics_selection,
                R.drawable.baseline_select_all_24, R.id.hapticsSelection, 0, 0);
        wireSwitchRow(root, content, R.id.hapticsActionsRow, R.string.haptics_actions,
                R.drawable.ic_flash_on_24px, R.id.hapticsActions, 0, 0);
        wireSwitchRow(root, content, R.id.hapticsNavigationRow, R.string.haptics_navigation,
                R.drawable.ic_back, R.id.hapticsNavigation, 0, 0);
        wireSwitchRow(root, content, R.id.hapticsCompletionRow, R.string.haptics_completion,
                R.drawable.baseline_check_circle_24, R.id.hapticsCompletion, 0, 0);
        wireSwitchRow(root, content, R.id.backNavigatesFoldersRow, R.string.back_navigates_folders,
                R.drawable.ic_back, R.id.backNavigatesFoldersToggle, R.id.backNavigatesFoldersInfo,
                R.string.back_navigates_folders_summary);
        wireSwitchRow(root, content, R.id.independentWindowsRow, R.string.independent_windows,
                R.drawable.baseline_open_in_new_24, R.id.independentWindowsToggle,
                R.id.independentWindowsInfo, R.string.independent_windows_summary);
        wireSwitchRow(root, content, R.id.logToggleRow, R.string.enable_logs,
                R.drawable.baseline_text_snippet_24, R.id.logToggle, 0, 0);
        wireSwitchRow(root, content, R.id.playerModeToggleRow, R.string.open_player_as_act,
                R.drawable.play_24px, R.id.playerModeToggle, 0, 0);
        wireSwitchRow(root, content, R.id.askBookmarkTabRow, R.string.ask_bookmark_tab,
                R.drawable.baseline_bookmark_24, R.id.askBookmarkTabToggle, 0, 0);
        wireSwitchRow(root, content, R.id.sidebarBookmarksRow, R.string.show_bookmarks_sidebar,
                R.drawable.ic_bookmarks, R.id.sidebarBookmarksToggle, 0, 0);
        wireSwitchRow(root, content, R.id.sidebarBookmarkGroupsRow,
                R.string.include_bookmark_groups_sidebar,
                R.drawable.stacks_24px, R.id.sidebarBookmarkGroupsToggle, 0, 0);
        wireSwitchRow(root, content, R.id.sidebarPluginsRow, R.string.show_plugin_groups_sidebar,
                R.drawable.tools_24px, R.id.sidebarPluginsToggle, 0, 0);
        wireSwitchRow(root, content, R.id.sidebarHideHeadersRow, R.string.left_menu_hide_headers,
                R.drawable.visibility_off_24px, R.id.sidebarHideHeadersToggle, 0, 0);
        wireSwitchRow(root, content, R.id.rightMenuHideHeadersRow, R.string.right_menu_hide_headers,
                R.drawable.visibility_off_24px, R.id.rightMenuHideHeadersToggle, 0, 0);
    }

    /**
     * Attaches one behavior-page section include and restores its stable
     * root id. The header toggles the section and saves a fold bit: the bit
     * index is the section declaration order and a set bit means collapsed.
     * Returns null on re-bind, when the section holder is already attached.
     */
    @Nullable
    private MpFields.SettingsSection attachBehaviorSection(ViewFinder root, int sectionId,
                                                           int titleRes, int foldIndex) {
        View includeTag = root.findViewById(sectionId);
        if (includeTag == null
                || includeTag.getTag(R.id.mp_settings_section_holder) != null) return null;
        MpFields.SettingsSection section = MpFields.attachSection(
                includeTag, activity.getString(titleRes));
        section.root.setId(sectionId);
        section.titleView.setTag("subsection_header");
        AppSettingsPrefsPort settings = appPrefs();
        boolean folded = (settings.getInt(PREF_BEHAVIOR_FOLD, 0) & (1 << foldIndex)) != 0;
        section.setExpanded(!folded);
        section.headerView.setOnClickListener(v -> {
            section.setExpanded(!section.isExpanded());
            int bits = settings.getInt(PREF_BEHAVIOR_FOLD, 0);
            bits = section.isExpanded() ? bits & ~(1 << foldIndex) : bits | (1 << foldIndex);
            settings.putInt(PREF_BEHAVIOR_FOLD, bits);
        });
        return section;
    }

    /**
     * Inflates one settings row into a section content group and restores
     * the stable row id. Returns null on re-bind, when the row id already
     * resolves.
     */
    @Nullable
    private MpFields.SettingsRow inflateRow(ViewFinder root, ViewGroup content, int rowId,
                                            int titleRes, int iconRes, int rowLayout) {
        if (content == null || root.findViewById(rowId) != null) return null;
        View r = LayoutInflater.from(activity).inflate(rowLayout, content, false);
                content.addView(r);
        MpFields.SettingsRow row = MpFields.attachSettingsRow(r, activity.getString(titleRes));
        r.setId(rowId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /**
     * Wires one inline switch row. An infoId of 0 means the row has no
     * collapsible explanation; otherwise the explanation takes the first
     * tail position with an 8dp gap before the switch.
     */
    private void wireSwitchRow(ViewFinder root, ViewGroup content, int rowId, int titleRes,
                               int iconRes, int switchId, int infoId, int infoTextRes) {
        MpFields.SettingsRow row = inflateRow(root, content, rowId, titleRes, iconRes,
                R.layout.view_settings_row);
        if (row == null) return;
        if (infoId != 0) mpInfoBody(row, infoId, infoTextRes);
        mpSwitch(row, switchId, titleRes);
    }

    /**
     * Wires one single-line select row. The value text shows the current
     * choice; the row click opens an options dialog whose pick callback
     * writes the pref and refreshes the value. The row root keeps the
     * stable select id, so findViewById keeps resolving.
     */
    private void wireSelectRow(ViewFinder root, ViewGroup content, int rowId, int titleRes,
                               int iconRes, String[] options, int selectedIndex,
                               Consumer<Integer> onPick) {
        if (content == null || root.findViewById(rowId) != null) return;
        View r = LayoutInflater.from(activity).inflate(R.layout.view_settings_row_select, content, false);
        content.addView(r);
        MpFields.SettingsSelectRow row = MpFields.attachSelectRow(r, activity.getString(titleRes));
        r.setId(rowId);
        row.iconView.setImageResource(iconRes);
        int[] current = {selectedIndex >= 0 && selectedIndex < options.length ? selectedIndex : 0};
        row.valueView.setText(options[current[0]]);
        row.root.setOnClickListener(v -> {
            AlertDialog dialog = buildSingleChoiceDialog(activity,
                    activity.getString(titleRes), options, current[0], (d, which) -> {
                        current[0] = which;
                        onPick.accept(which);
                        row.valueView.setText(options[which]);
                        d.dismiss();
                    });
            DialogUtil.applyAppFont(dialog);
        });
    }

    /** Reparenting an inflated view requires leaving its XML parent first. */
    private static void detachFromParent(View child) {
        if (child.getParent() instanceof ViewGroup parent) {
            parent.removeView(child);
        }
    }

    /**
     * Fold persistence for the Other page sections. Bit i follows the
     * section declaration order; a set bit means the section is expanded.
     */
    private static final String PREF_FOLD_OTHER = "settings_fold_other";
    private static final int[] OTHER_SECTION_IDS = {
            R.id.sectionBottomBarCard, R.id.sectionSelectionBarCard, R.id.sectionUpdateCard,
            R.id.sectionPacksCard, R.id.sectionBackupCard, R.id.sectionSoEditorCard,
            R.id.sectionStorageCard};
    private static final int[] OTHER_SECTION_TITLES = {
            R.string.bottom_bar_buttons_title, R.string.selection_bar_buttons_title,
            R.string.update, R.string.packs_settings_title, R.string.backup_restore_settings,
            R.string.so_editor_settings_title, R.string.settings_storage_about};

    /**
     * Attaches the seven collapsible Other page sections and moves each
     * staged content group into its section content group. The section
     * include keeps its stable id, and the header click toggles the fold
     * bit in {@code settings_fold_other}.
     */
    private void attachOtherSections(ViewFinder root, AppSettingsPrefsPort settings) {
        ViewGroup staging = (ViewGroup) LayoutInflater.from(activity)
                .inflate(R.layout.settings_other_section_content, null, false);
        int[] foldBits = {settings.getInt(PREF_FOLD_OTHER, -1)};
        for (int i = 0; i < OTHER_SECTION_IDS.length; i++) {
            View tag = root.findViewById(OTHER_SECTION_IDS[i]);
            if (tag == null || staging.getChildCount() == 0) continue;
            MpFields.SettingsSection section = MpFields.attachSection(
                    tag, activity.getString(OTHER_SECTION_TITLES[i]));
            // attachSection uniquifies the template ids; restore the
            // include id so findViewById keeps resolving.
            section.root.setId(OTHER_SECTION_IDS[i]);
            section.titleView.setTag("subsection_header");
            ViewGroup block = (ViewGroup) staging.getChildAt(0);
            staging.removeView(block);
            while (block.getChildCount() > 0) {
                View child = block.getChildAt(0);
                block.removeView(child);
                section.contentGroup.addView(child);
            }
            section.setExpanded((foldBits[0] & (1 << i)) != 0);
            int index = i;
            section.headerView.setOnClickListener(v -> {
                boolean expanded = !section.isExpanded();
                section.setExpanded(expanded);
                foldBits[0] = expanded ? foldBits[0] | (1 << index)
                        : foldBits[0] & ~(1 << index);
                settings.putInt(PREF_FOLD_OTHER, foldBits[0]);
            });
        }
    }

    private void bindOtherPage(ViewFinder settingsDialog, AppSettingsPrefsPort settings) {
        attachOtherSections(settingsDialog, settings);
        // check for updates: switch row
        MpFields.SettingsRow updatesRow = mpRow(settingsDialog, R.id.checkUpdatesRow,
                R.string.check_for_updates, R.drawable.baseline_refresh_24);
        CompoundButton updateSwitch = mpSwitch(updatesRow, R.id.checkUpdatesToggle,
                R.string.check_for_updates);
        // check now: chevron row; the card keeps the stable id, the click,
        // and the update-switch visibility contract.
        MpFields.SettingsRow checkNowRow = mpRow(settingsDialog, R.id.checkUpdateNowRow,
                R.string.check_update_now, R.drawable.cloud_download_24px);
        checkNowRow.tailGroup.addView(mpChevron(checkNowRow.root));
        View checkUpdateNow = settingsDialog.findViewById(R.id.checkUpdateNow);
        boolean checkForUpdates = isCheckForUpdates();
        updateSwitch.setChecked(checkForUpdates);
        updateSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            setCheckForUpdates(isChecked);
            checkUpdateNow.setVisibility(isChecked ? View.GONE : View.VISIBLE);
        });
        checkUpdateNow.setVisibility(checkForUpdates ? View.GONE : View.VISIBLE);
        checkUpdateNow.setOnClickListener(v1 -> UpdateUtil.checkForUpdates(true, activity));

        // The auto backup row stays unmigrated: an instrumented test asserts
        // its summary id, text, and color role directly.
        CompoundButton autoBackupSwitch = settingsDialog.findViewById(R.id.autoBackupSettingsSwitch);
        autoBackupPathText = settingsDialog.findViewById(R.id.autoBackupPathText);
        updateAutoBackupPathText();
        if (autoBackupSwitch != null) {
            autoBackupSwitch.setOnCheckedChangeListener(null);
            autoBackupSwitch.setChecked(SettingsAutoBackupManager.isAutoBackupEnabled(activity));
            autoBackupSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                    SettingsAutoBackupManager.setAutoBackupEnabled(activity, isChecked));
        }

        // show extra SO editor columns: switch row with a static summary
        MpFields.SettingsRow soEditorRow = mpRow(settingsDialog, R.id.soEditorShowExtraRow,
                R.string.so_editor_show_extra, R.drawable.ic_tune_24);
        mpStaticBody(soEditorRow, R.string.so_editor_show_extra_summary,
                R.id.soEditorShowExtraSummary);
        CompoundButton soEditorExtraSwitch = mpSwitch(soEditorRow,
                R.id.soEditorShowExtraSwitch, R.string.so_editor_show_extra);
        soEditorExtraSwitch.setOnCheckedChangeListener(null);
        soEditorExtraSwitch.setChecked(settings.soEditorShowExtra());
        soEditorExtraSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.setSoEditorShowExtra(isChecked));

        // cloud backup now: chevron row with a static summary
        MpFields.SettingsRow cloudBackupRow = mpRow(settingsDialog, R.id.btn_cloud_backup_now,
                R.string.cloud_backup_now, R.drawable.cloud_upload_24px);
        mpStaticBody(cloudBackupRow, R.string.cloud_backup_now_summary,
                R.id.cloudBackupNowSummary);
        cloudBackupRow.tailGroup.addView(mpChevron(cloudBackupRow.root));
        cloudBackupRow.root.setOnClickListener(v -> performCloudBackupNow(v));

        // export settings: chevron row
        MpFields.SettingsRow exportRow = mpRow(settingsDialog, R.id.btn_export_settings,
                R.string.export_settings, R.drawable.baseline_share_24);
        exportRow.tailGroup.addView(mpChevron(exportRow.root));
        exportRow.root.setOnClickListener(v -> performExportSettings());

        // import settings: chevron row
        MpFields.SettingsRow importRow = mpRow(settingsDialog, R.id.btn_import_settings,
                R.string.import_settings, R.drawable.cloud_download_24px);
        importRow.tailGroup.addView(mpChevron(importRow.root));
        importRow.root.setOnClickListener(v -> performImportSettings());

        setupBottomAndSelectionBarSettings(settingsDialog);
        setupClearCache(settingsDialog);

        // about: chevron row
        MpFields.SettingsRow aboutRow = mpRow(settingsDialog, R.id.about,
                R.string.about, R.drawable.baseline_info_24);
        aboutRow.tailGroup.addView(mpChevron(aboutRow.root));
        aboutRow.root.setOnClickListener(v -> new UIHelper(activity).showAboutDialog());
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
            var items = ServiceLocator.get().bottomBarItems().load(scope == BarScope.SELECTION);
            container.removeAllViews();
            for (int i = 0; i < items.size(); i++) {
                final var item = items.get(i);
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

                setRowControlActive(up, BarCardRules.defaultInstance.canMoveUp(index));
                setRowControlActive(down, BarCardRules.defaultInstance.canMoveDown(index, items.size()));
                setRowControlActive(remove, items.size() > 1);

                row.setOnClickListener(v -> {
                    Set<String> unavailable = new HashSet<>();
                    for (var other : items) {
                        if (!other.equals(item)) unavailable.add(other.rawValue());
                    }
                    BottomBarButtonPickerDialog.showEdit(
                            activity,
                            scope,
                            item,
                            unavailable,
                            picked -> {
                                var updated = new ArrayList<>(items);
                                updated.set(index, picked);
                                ServiceLocator.get().bottomBarItems().save(scope == BarScope.SELECTION, updated);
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
                    var updated = new ArrayList<>(items);
                    updated.remove(index);
                    ServiceLocator.get().bottomBarItems().save(scope == BarScope.SELECTION, updated);
                    applyChange.run();
                });
                container.addView(row);
            }
            if (addButton != null) {
                addButton.setEnabled(items.size() < appPrefs().bottomBarMaxButtons());
            }
            if (resetButton != null) {
                boolean hasCustomShortcuts = scope == BarScope.NORMAL
                        ? ServiceLocator.get().bottomBarShortcuts().hasAnyCustom()
                        : ServiceLocator.get().bottomBarShortcuts().hasAnyCustomSelection();
                resetButton.setEnabled(!ServiceLocator.get().bottomBarItems().isDefault(scope == BarScope.SELECTION, items) || hasCustomShortcuts);
            }
        };

        if (addButton != null) {
            addButton.setOnClickListener(v -> {
                var items = ServiceLocator.get().bottomBarItems().load(scope == BarScope.SELECTION);
                if (items.size() >= appPrefs().bottomBarMaxButtons()) {
                    MpFeedback.show(activity, activity.getString(R.string.bottom_bar_max_reached), null);
                    return;
                }
                Set<String> unavailable = new HashSet<>();
                for (var item : items) unavailable.add(item.rawValue());
                BottomBarButtonPickerDialog.showAdd(activity, scope, unavailable, picked -> {
                    var updated = new ArrayList<>(items);
                    updated.add(picked);
                    ServiceLocator.get().bottomBarItems().save(scope == BarScope.SELECTION, updated);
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
                            ServiceLocator.get().bottomBarItems().reset(scope == BarScope.SELECTION);
                            applyChange.run();
                        })
                        .setNegativeButton(android.R.string.cancel, null));
                DialogUtil.applyAppFont(resetDialog);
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
            String mode = appPrefs().bottomBarOverflowMode();
            int targetId = switch (mode) {
                case "two_rows" -> R.id.overflowModeTwoRows;
                case "shrink" -> R.id.overflowModeShrink;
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
            String mode = "scroll";
            if (checkedId == R.id.overflowModeTwoRows) mode = "two_rows";
            else if (checkedId == R.id.overflowModeShrink) mode = "shrink";
            appPrefs().setBottomBarOverflowMode(mode);
            if (onHostRefresh != null) onHostRefresh.run();
        });
        return syncSelection;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void moveBarButton(BarScope scope, List items, int index, int delta,
                               Runnable applyChange) {
        int target = index + delta;
        if (target < 0 || target >= items.size()) return;
        List updated = new ArrayList(items);
        Object moved = updated.get(index);
        updated.set(index, updated.get(target));
        updated.set(target, moved);
        ServiceLocator.get().bottomBarItems().save(scope == BarScope.SELECTION, updated);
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
        // The date format row writes the pref at pick time, so no flush here.
        saveSearchHistoryLimit(root);
        refreshFileLists();
    }

    private void setupHaptics(ViewFinder root, AppSettingsPrefsPort settings) {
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

    private void setupPacksSection(ViewFinder root) {
        // The section header owns the collapse toggle now. The content ids
        // stay stable inside the section content group.
        View content = root.findViewById(R.id.packsContent);
        LinearLayout list = (LinearLayout) root.findViewById(R.id.packsListContainer);
        View downloadAll = root.findViewById(R.id.btnDownloadAllMissingPacks);
        if (content == null || list == null) return;

        Runnable refresh = new Runnable() {
            @Override
            public void run() {
                renderPacksList(list, downloadAll, this);
            }
        };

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
            addInstalledExtras(activity, ServiceLocator.get().installedExtraPacks(), refresh, this::confirmDeletePack, this::showPackDeleted, (n, s, d) -> rows.add(new PackRow(n, "", true, s, -1L, () -> {}, d)));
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
        return buildPackHeaderView(activity, row.name, padV);
    }

    private View buildPackRowView(PackRow row, int padV) {
        return buildPackRowView(activity, row.name, row.description,
                row.installed, row.size, row.downloadSize, padV,
                row.downloadAction, row.deleteAction);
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
        confirmDeletePack(activity, name, size, onConfirm);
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
            deleteFileOrDir(io.github.abdurazaaqmohammed.feature.apk.Aapt2BinaryManager.baseDir(app));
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
    private void setupPluginSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        List<SettingToggle> toggles = ExtensionRegistry.settingToggles();
        List<SettingAction> actions = ExtensionRegistry.settingActions();
        renderPluginSettingsCard(root, settings, toggles, actions, new ArrayList<>());
        final Context appCtx = activity.getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<ExternalActions.Entry> external = new ArrayList<>();
            try {
                external = ExternalActions.settingEntries(appCtx);
                for (ExternalActions.Entry e : external) {
                    if (e != null) ExternalActions.migrateSetting(appCtx, e,
                                ServiceLocator.get().uiStore().open(activity.getPackageName() + "_preferences"));
                }
            } catch (Exception ignored) {
            }
            if (external.isEmpty()) return;
            final List<ExternalActions.Entry> loaded = external;
            AppExecutors.runOnUiIfAlive(activity, () ->
                    renderPluginSettingsCard(root, settings, toggles, actions, loaded));
        });
    }

    private void renderPluginSettingsCard(ViewFinder root, AppSettingsPrefsPort settings,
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
        int padH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        int spaceSm = UiButtons.dimen(activity, R.dimen.mp_space_sm);
        int spaceXs = UiButtons.dimen(activity, R.dimen.mp_space_xs);
        int minTarget = UiButtons.dimen(activity, R.dimen.mp_touch_target);
        int onSurfaceColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurface, 0);
        int onSurfaceVariantColor = MaterialColors.getColor(
                activity, com.google.android.material.R.attr.colorOnSurfaceVariant, 0);

        View card = LayoutInflater.from(activity)
                .inflate(R.layout.view_settings_section, container, false);
        MpFields.SettingsSection section = MpFields.attachSection(
                card, activity.getString(R.string.plugins_section));
        card.setId(R.id.sectionPluginsCard);
        section.titleView.setTag("subsection_header");
        LinearLayout box = section.contentGroup;

        if (toggles != null) {
            for (SettingToggle toggle : toggles) {
                if (toggle == null || toggle.key() == null) continue;
                LinearLayout row = new LinearLayout(activity);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(UiButtons.dimen(activity, R.dimen.mp_list_row_min_height));
                row.setPaddingRelative(padH, spaceSm, padH, spaceSm);

                LinearLayout texts = new LinearLayout(activity);
                texts.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textsParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                textsParams.setMarginEnd(spaceSm);
                texts.setLayoutParams(textsParams);
                String toggleTitle = toggle.title() == null ? toggle.id() : toggle.title();
                TextView title = new TextView(activity);
                title.setText(toggleTitle);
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
                sw.setMinimumWidth(minTarget);
                sw.setMinimumHeight(minTarget);
                sw.setContentDescription(toggleTitle);
                sw.setChecked(settings.getBoolean(toggle.key(), toggle.defaultValue()));
                final String key = toggle.key();
                sw.setOnCheckedChangeListener((buttonView, isChecked) ->
                        settings.putBoolean(key, isChecked));
                row.addView(sw);
                android.util.TypedValue ripple = new android.util.TypedValue();
                if (activity.getTheme().resolveAttribute(
                        androidx.appcompat.R.attr.selectableItemBackground, ripple, true)
                        && ripple.resourceId != 0) {
                    row.setBackgroundResource(ripple.resourceId);
                }
                row.setOnClickListener(v -> {
                    if (sw.isEnabled()) sw.toggle();
                });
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
                    summary.setPaddingRelative(padH, spaceSm, padH, 0);
                    AppFont.applyTo(summary);
                    box.addView(summary);
                }
                MaterialButton btn = UiButtons.create(
                        activity,
                        action.buttonText() == null || action.buttonText().isEmpty()
                                ? (action.title() == null ? action.id() : action.title())
                                : action.buttonText(),
                        UiButtons.Variant.TONAL);
                AppFont.applyTo(btn);
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bp.setMarginStart(padH);
                bp.setMarginEnd(padH);
                bp.topMargin = spaceXs;
                bp.bottomMargin = spaceXs;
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
                    row.setMinimumHeight(UiButtons.dimen(activity, R.dimen.mp_list_row_min_height));
                    row.setPaddingRelative(padH, spaceSm, padH, spaceSm);
                    TextView title = new TextView(activity);
                    title.setText(tl);
                    title.setTextAppearance(R.style.TextAppearance_MPManager_BodyLarge);
                    title.setTextColor(onSurfaceColor);
                    AppFont.applyTo(title);
                    LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    titleParams.setMarginEnd(spaceSm);
                    title.setLayoutParams(titleParams);
                    row.addView(title);
                    MaterialSwitch sw = new MaterialSwitch(activity);
                    sw.setMinimumWidth(minTarget);
                    sw.setMinimumHeight(minTarget);
                    sw.setContentDescription(tl);
                    sw.setChecked(settings.getBoolean(key, false));
                    sw.setOnCheckedChangeListener((buttonView, isChecked) ->
                            settings.putBoolean(key, isChecked));
                    row.addView(sw);
                    box.addView(row);
                }
                MaterialButton setup = UiButtons.create(
                        activity,
                        isAction ? tl : activity.getString(R.string.setup),
                        UiButtons.Variant.TONAL);
                AppFont.applyTo(setup);
                LinearLayout.LayoutParams setupParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                setupParams.setMarginStart(padH);
                setupParams.setMarginEnd(padH);
                setupParams.topMargin = spaceXs;
                setupParams.bottomMargin = spaceXs;
                setup.setLayoutParams(setupParams);
                setup.setOnClickListener(v -> openExternalSetting(e, key, isAction, settings));
                box.addView(setup);
            }
        } catch (Exception ignored) {
        }

        container.addView(card);
    }

    /** Opens an external setting config screen after consent; persists booleans. */
    private void openExternalSetting(ExternalActions.Entry e, String key,
                                     boolean isAction, AppSettingsPrefsPort settings) {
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
                                settings.putBoolean(key, (Boolean) v);
                            } else if (v != null) {
                                settings.putString(key, String.valueOf(v));
                            }
                        } catch (Exception ignored) {
                        }
                    }));
        } catch (Exception ignored) {
        }
    }

    private void setupLanguageSettings(ViewFinder root) {
        String[] langTags = {"", "ar", "en", "es", "fa", "id", "ru", "th", "tr", "vi", "zh-CN",
                "de", "fr", "it", "pt", "ja", "ko", "hi", "uk"};
        String[] langLabels = {activity.getString(R.string.language_system), "العربية", "English",
                "Español", "فارسی", "Bahasa Indonesia", "Русский", "ภาษาไทย", "Türkçe",
                "Tiếng Việt", "中文 (简体)", "Deutsch", "Français", "Italiano", "Português",
                "日本語", "한국어", "हिन्दी", "Українська"};
        String current = AppCompatDelegate.getApplicationLocales().toLanguageTags();
        int selected = matchLocaleTagIndex(langTags, current);
        MpFields.SettingsSelectRow languageRow = selectRowOf(root, R.id.languageSelect);
        if (languageRow != null) {
            CharSequence[] options = Arrays.copyOf(langLabels, langLabels.length + 1);
            options[langLabels.length] = activity.getString(R.string.language_pack_import);
            int[] currentIndex = {selected >= 0 ? selected : 0};
            languageRow.valueView.setText(langLabels[currentIndex[0]]);
            languageRow.root.setOnClickListener(v -> {
                AlertDialog dialog = buildSingleChoiceDialog(activity,
                        languageRow.title.getText(), options, currentIndex[0], (d, which) -> {
                            if (which == langLabels.length) {
                                pickLanguagePack(root);
                            } else {
                                currentIndex[0] = which;
                                languageRow.valueView.setText(langLabels[which]);
                                handleLanguageTagChoice(langTags[which]);
                            }
                            d.dismiss();
                        });
                DialogUtil.applyAppFont(dialog);
            });
        }
        updateImportedPackControls(root);
        View removePackBtn = root.findViewById(R.id.removeLanguagePackBtn);
        if (removePackBtn != null) {
            removePackBtn.setOnClickListener(v -> confirmRemoveImportedPack(root));
        }
    }

    /** Applies the picked language tag, downloading its pack when missing. */
    private void handleLanguageTagChoice(String targetTag) {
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
        DialogUtil.applyAppFont(dialog);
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
        return LocaleTagRules.defaultInstance.matchLocaleTagIndex(langTags, current);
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
        return dropdownAdapter(activity, items);
    }

    private android.graphics.drawable.Drawable previewSampleDrawable(String sample) {
        if (sample == null) {
            return io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec.parentDrawable(activity);
        }
        if (sample.isEmpty()) {
            return io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec.FOLDER.drawable(activity);
        }
        return io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec.drawableForPath(activity, sample, false, 0);
    }

    private void setupAppearanceSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        TextView sizeLabel = root.findViewById(R.id.fileSizeLabel);
        SeekBar sizeSeek = root.findViewById(R.id.fileSizeSeek);
        TextView linesLabel = root.findViewById(R.id.fileLinesLabel);
        SeekBar linesSeek = root.findViewById(R.id.fileLinesSeek);
        MpFields.SettingsSelectRow dateRow = selectRowOf(root, R.id.dateFormatSelect);
        LinearLayout previewHolder = root.findViewById(R.id.fileSizePreview);
        View previewRow = LayoutInflater.from(activity).inflate(R.layout.list_file, previewHolder, false);
        TextView pvName = previewRow.findViewById(R.id.fileName);
        TextView pvDate = previewRow.findViewById(R.id.fileDate);
        ImageView pvIcon = previewRow.findViewById(R.id.fileIcon);
        String sampleName = activity.getString(R.string.preview_sample_name);
        pvName.setText(sampleName);
        pvIcon.setImageDrawable(io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec.drawableForPath(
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
            String currentStyle = appPrefs().fileIconStyle();
            int initialId = switch (currentStyle) {
                case ICON_STYLE_MODERN -> R.id.iconStyleModernButton;
                case ICON_STYLE_3D -> R.id.iconStyle3dButton;
                default -> R.id.iconStyleClassicButton;
            };
            iconStyleGroup.check(initialId);
            iconStyleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
                if (!isChecked) return;
                String chosen = checkedId == R.id.iconStyleModernButton
                        ? ICON_STYLE_MODERN
                        : (checkedId == R.id.iconStyle3dButton
                                ? ICON_STYLE_3D
                                : ICON_STYLE_CLASSIC);
                if (chosen.equals(appPrefs().fileIconStyle())) return;
                appPrefs().setFileIconStyle(chosen);
                FileIconArt.clearCache();
                Haptics.perform(group, Haptics.Event.SELECTION);
                pvIcon.setImageDrawable(io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec.drawableForPath(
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
                        float frac = defaultSizeProgress / (float) BackupIntervalRules.defaultInstance.positiveGuard(sizeSeek.getMax());
                        float x = sizeSeek.getPaddingStart() + trackW * frac - sizeTick.getWidth() / 2f;
                        boolean isRtl = sizeSeek.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                        sizeTick.setTranslationX(isRtl ? -x : x);
                    }
                });
            }
            if (linesTick != null) {
                linesSeek.post(() -> {
                    int trackW = linesSeek.getWidth() - linesSeek.getPaddingStart() - linesSeek.getPaddingEnd();
                    if (trackW > 0) {
                        float frac = defaultLinesProgress / (float) BackupIntervalRules.defaultInstance.positiveGuard(linesSeek.getMax());
                        float x = linesSeek.getPaddingStart() + trackW * frac - linesTick.getWidth() / 2f;
                        boolean isRtl = linesSeek.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
                        linesTick.setTranslationX(isRtl ? -x : x);
                    }
                });
            }
        };

        int scale = appPrefs().fileListScale();
        sizeSeek.setProgress(AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(scale));
        int lines = appPrefs().filenameMaxLines();
        linesSeek.setProgress(AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(lines));
        positionTicks.run();

        Runnable updatePreview = () -> {
            int sc = AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(sizeSeek.getProgress());
            int ln = AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(linesSeek.getProgress());
            sizeLabel.setText(activity.getString(R.string.file_list_size, sc));
            linesLabel.setText(activity.getString(R.string.filename_max_lines, ln));
            pvName.setTextSize(appPrefs().nameTextSize(sc));
            pvName.setMaxLines(ln);
            pvName.setEllipsize(TextUtils.TruncateAt.END);
            pvDate.setTextSize(appPrefs().dateTextSize(sc));
            String pattern = dateRow != null && dateRow.valueView.getText() != null
                    ? dateRow.valueView.getText().toString() : "";
            String dateText;
            try {
                dateText = new SimpleDateFormat(
                        pattern.isEmpty() ? DATE_PRESETS[0] : pattern,
                        Locale.getDefault()).format(new Date());
            } catch (Exception e) {
                dateText = appPrefs().formatDate(System.currentTimeMillis());
            }
            pvDate.setText(dateText + " 1.2 MB");
            int padV = appPrefs().rowPaddingVerticalPx(sc);
            previewRow.setPaddingRelative(previewRow.getPaddingStart(), padV, previewRow.getPaddingEnd(), padV);
            previewRow.setMinimumHeight(appPrefs().rowMinHeightPx(sc));
            int px = (int) (30f * sc / 100f * activity.getResources().getDisplayMetrics().density + 0.5f);
            ViewGroup.LayoutParams lp = pvIcon.getLayoutParams();
            if (lp != null) {
                lp.width = px;
                lp.height = px;
                pvIcon.setLayoutParams(lp);
            }
            int samplePx = BackupIntervalRules.defaultInstance.clampInRange(px, io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 20), io.github.abdurazaaqmohammed.ui.common.util.UiButtons.dp(activity, 40));
            for (ImageView iv : sampleIcons) {
                ViewGroup.LayoutParams ivLp = iv.getLayoutParams();
                if (ivLp != null && (ivLp.width != samplePx || ivLp.height != samplePx)) {
                    ivLp.width = samplePx;
                    ivLp.height = samplePx;
                    iv.setLayoutParams(ivLp);
                }
            }
            if (sizeBadge != null) {
                boolean isDefault = AppearancePrefRules.defaultInstance.isDefaultSizeProgress(sizeSeek.getProgress());
                sizeBadge.setText(isDefault ? R.string.def : R.string.reset);
                sizeBadge.setTextColor(isDefault ? primaryColor : onSurfaceColor);
                sizeBadge.setClickable(!isDefault);
                sizeBadge.setAlpha(isDefault ? 0.9f : 1.0f);
            }
            if (linesBadge != null) {
                boolean isDefault = AppearancePrefRules.defaultInstance.isDefaultLinesProgress(linesSeek.getProgress());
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
                if (AppearancePrefRules.defaultInstance.isDefaultSizeProgress(sizeSeek.getProgress())) return;
                sizeSeek.setProgress(defaultSizeProgress);
                lastSizeProgress[0] = defaultSizeProgress;
                settings.setFileListScale(AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(defaultSizeProgress));
                updatePreview.run();
                refreshFileLists();
                Haptics.perform(v, Haptics.Event.SELECTION);
            });
        }
        if (linesBadge != null) {
            linesBadge.setOnClickListener(v -> {
                if (AppearancePrefRules.defaultInstance.isDefaultLinesProgress(linesSeek.getProgress())) return;
                linesSeek.setProgress(defaultLinesProgress);
                lastLinesProgress[0] = defaultLinesProgress;
                settings.setFilenameMaxLines(AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(defaultLinesProgress));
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
                settings.setFileListScale(AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(s.getProgress()));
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
                settings.setFilenameMaxLines(AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(s.getProgress()));
                refreshFileLists();
            }
        });

        MpFields.SettingsSelectRow folderAnimRow = selectRowOf(root, R.id.folderAnimSelect);
        if (folderAnimRow != null) {
            String[] animValues = {"off", "slide", "slide_up", "fade", "slide_fade"};
            String[] animLabels = {
                    activity.getString(R.string.folder_anim_off),
                    activity.getString(R.string.folder_anim_slide),
                    activity.getString(R.string.folder_anim_slide_up),
                    activity.getString(R.string.folder_anim_fade),
                    activity.getString(R.string.folder_anim_slide_fade)};
            String currentAnim = appPrefs().folderAnim();
            int selected = AppearancePrefRules.defaultInstance.folderAnimValueToIndex(currentAnim);
            wireGeneralSelect(folderAnimRow, animLabels, selected, which ->
                    settings.setFolderAnim(animValues[which]));
        }

        if (dateRow != null) {
            String[] presets = SettingsOptionsRules.defaultInstance.datePatterns();
            dateRow.valueView.setText(appPrefs().datePattern());
            CharSequence[] options = Arrays.copyOf(presets, presets.length + 1);
            options[presets.length] = activity.getString(R.string.custom);
            dateRow.root.setOnClickListener(v -> {
                String currentPattern = appPrefs().datePattern();
                int checked = SettingsOptionsRules.defaultInstance.indexOfValue(presets, currentPattern, presets.length);
                AlertDialog dialog = buildSingleChoiceDialog(activity,
                        dateRow.title.getText(), options, checked, (d, which) -> {
                            if (which == presets.length) {
                                showDatePatternDialog(dateRow, updatePreview);
                            } else {
                                saveDateFormat(presets[which]);
                                dateRow.valueView.setText(appPrefs().datePattern());
                                updatePreview.run();
                            }
                            d.dismiss();
                        });
                DialogUtil.applyAppFont(dialog);
            });
        }
        updatePreview.run();
    }

    private void setupPaneHighlightSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        String[] values = {"none", "background", "underline", "border", "background_underline"};
        String[] labels = {
                activity.getString(R.string.highlight_none),
                activity.getString(R.string.highlight_background),
                activity.getString(R.string.highlight_underline),
                activity.getString(R.string.highlight_border),
                activity.getString(R.string.highlight_background_underline)};
        MpFields.SettingsSelectRow highlightRow = selectRowOf(root, R.id.paneHighlightSelect);
        if (highlightRow != null) {
            String current = settings.getString(PaneHighlightView.PREF_KEY, PaneHighlightView.DEFAULT_STYLE);
            int selected = 0;
            for (int i = 0; i < values.length; i++) {
                if (values[i].equals(current)) {
                    selected = i;
                    break;
                }
            }
            wireGeneralSelect(highlightRow, labels, selected, which -> {
                settings.setPaneHighlightStyle(values[which]);
                if (host != null) host.reloadPaneHighlight();
            });
        }

        MaterialSwitch animateSwitch = root.findViewById(R.id.paneHighlightAnimateSwitch);
        animateSwitch.setChecked(settings.paneHighlightAnimate());
        animateSwitch.setOnCheckedChangeListener((v, checked) -> {
            settings.setPaneHighlightAnimate(checked);
            if (host != null) host.reloadPaneHighlight();
        });

        MaterialSwitch tightFontSwitch = root.findViewById(R.id.smallerFontTightButtonsSwitch);
        if (tightFontSwitch != null) {
            tightFontSwitch.setChecked(settings.smallerFontInTightButtons());
            tightFontSwitch.setOnCheckedChangeListener((v, checked) ->
                    settings.setSmallerFontInTightButtons(checked));
        }
    }

    private void setupFontSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        MpFields.SettingsSelectRow fontRow = selectRowOf(root, R.id.fontSelect);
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

        // The option list builds at click time so the async system-font load
        // below is visible on the next row tap.
        if (fontRow != null) {
            setFontRowValue(fontRow, values, labels, settings);
            fontRow.root.setOnClickListener(v -> {
                CharSequence[] options = new CharSequence[labels.size() + 1];
                for (int i = 0; i < labels.size(); i++) options[i] = labels.get(i);
                options[labels.size()] = activity.getString(R.string.font_pick);
                String currentFont = settings.appFont();
                int checked = values.indexOf(currentFont);
                AlertDialog dialog = buildSingleChoiceDialog(activity,
                        fontRow.title.getText(), options, OtherPageRules.defaultInstance.fontIndexOrFirst(checked), (d, which) -> {
                            if (which == labels.size()) {
                                pickCustomFont(settings);
                            } else if (which >= 0 && which < values.size()) {
                                settings.setAppFont(values.get(which));
                                AppFont.invalidate();
                                activity.recreate();
                            }
                            d.dismiss();
                        });
                DialogUtil.applyAppFont(dialog);
            });
        }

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
                    if (fontRow != null) setFontRowValue(fontRow, values, labels, settings);
                });
            });
        }
    }

    /** Shows the current font name on the font select row. */
    private void setFontRowValue(MpFields.SettingsSelectRow fontRow, List<String> values,
                                 List<String> labels, AppSettingsPrefsPort settings) {
        String current = settings.appFont();
        int idx = values.indexOf(current);
        if (idx >= 0) fontRow.valueView.setText(labels.get(idx));
        else if (!current.isEmpty()) fontRow.valueView.setText(new File(current).getName());
        else fontRow.valueView.setText(labels.get(0));
    }

    private void pickCustomFont(AppSettingsPrefsPort settings) {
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
                settings.setAppFont(dst.getAbsolutePath());
                AppFont.invalidate();
                activity.recreate();
            } catch (Exception e) {
                MpFeedback.show(activity, activity.getString(R.string.font_load_failed), null);
            }
        });
        picker.show();
    }

    /** Validates and stores one date pattern; ignores invalid input. */
    private void saveDateFormat(String pattern) {
        try {
            if (pattern == null) return;
            pattern = pattern.trim();
            if (pattern.isEmpty()) return;
            new SimpleDateFormat(pattern, Locale.getDefault());
            appPrefs().setDatePattern(pattern);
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
            appPrefs().setSearchHistoryLimit(v);
        } catch (Exception ignored) {
        }
    }

    /**
     * Resolves one files-page settings-row include and attaches the
     * standard title and icon. The include tag keeps the row id, so
     * {@code findViewById} and tests keep working.
     */
    private MpFields.SettingsRow mpRow(ViewFinder root, int includeId,
                                       int titleRes, int iconRes) {
        MpFields.SettingsRow row = MpFields.attachSettingsRow(
                root.findViewById(includeId), activity.getString(titleRes));
        // attachSettingsRow uniquifies the template ids; restore the
        // include tag id so findViewById(R.id.<rowId>) keeps resolving.
        row.root.setId(includeId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /**
     * Adds a trailing switch to a row tail with the Standalone switch
     * style (48dp minimum target) and restores the stable id.
     */
    private MaterialSwitch mpSwitch(MpFields.SettingsRow row, int switchId, int labelRes) {
        MaterialSwitch switchView = new MaterialSwitch(activity);
        switchView.setId(switchId);
        switchView.setContentDescription(activity.getString(labelRes));
        switchView.setMinimumWidth(UiButtons.dimen(activity, R.dimen.mp_touch_target));
        switchView.setMinimumHeight(UiButtons.dimen(activity, R.dimen.mp_touch_target));
        row.tailGroup.addView(switchView);
        // Keep the legacy full-row click target: the pre-template rows were
        // wholly clickable. wireSwitchRowClicks only reaches the tail now.
        if (!row.root.hasOnClickListeners()) {
            row.root.setFocusable(true);
            row.root.setOnClickListener(v -> {
                if (switchView.isEnabled()) switchView.toggle();
            });
        }
        return switchView;
    }

    /**
     * Adds a trailing tonal button to a row tail and restores the stable
     * id. The tail holds the label, so the button keeps no own text.
     */
    private MaterialButton mpButton(MpFields.SettingsRow row, int buttonId, int labelRes) {
        return mpButton(row, buttonId, labelRes, labelRes);
    }

    private MaterialButton mpButton(MpFields.SettingsRow row, int buttonId,
                                    int buttonTextRes, int contentDescRes) {
        MaterialButton button = UiButtons.create(activity, buttonTextRes, UiButtons.Variant.TONAL);
        button.setId(buttonId);
        button.setContentDescription(activity.getString(contentDescRes));
        AppFont.applyTo(button);
        row.tailGroup.addView(button);
        return button;
    }

    /** Adds the 18dp chevron to a row tail. */
    private ImageView mpChevron(View anchor) {
        Context context = anchor.getContext();
        ImageView chevron = new ImageView(context);
        chevron.setImageResource(R.drawable.ic_chevron_right);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        chevron.setColorFilter(MaterialColors.getColor(chevron,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        int size = UiButtons.dimen(context, R.dimen.mp_icon_sm);
        chevron.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return chevron;
    }

    /** Start-ellipsized for path rows, end-ellipsized for label rows. */
    private TextView mpPathText(MpFields.SettingsRow row, int pathId) {
        TextView path = new TextView(row.root.getContext());
        path.setId(pathId);
        path.setSingleLine(true);
        boolean isPath = pathId != R.id.accentColorValue && pathId != R.id.installedThemesValue;
        path.setEllipsize(isPath ? TextUtils.TruncateAt.START : TextUtils.TruncateAt.END);
        if (isPath) path.setTextDirection(View.TEXT_DIRECTION_LTR);
        androidx.core.widget.TextViewCompat.setTextAppearance(path, R.style.TextAppearance_MPManager_BodySmall);
        path.setTextColor(MaterialColors.getColor(path, com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(path);
        row.bodyContainer.addView(path);
        row.bodyContainer.setVisibility(View.VISIBLE);
        return path;
    }

    /**
     * Hosts an MpInfoExpand explanation on a row: the body view moves to
     * the body container, and the component keeps only its toggle at the
     * tail front, per the documented tail order.
     */
    private void mpInfoBody(MpFields.SettingsRow row, int infoId, int textRes) {
        MpInfoExpand info = new MpInfoExpand(row.root.getContext());
        info.setId(infoId);
        info.setText(activity.getString(textRes));
        ViewGroup infoLayout = (ViewGroup) info.bodyView().getParent();
        infoLayout.removeView(info.bodyView());
        row.bodyContainer.addView(info.bodyView());
        row.bodyContainer.setVisibility(View.GONE);
        row.tailGroup.addView(info, 0);
        row.tailGroup.addView(mpTailGap(row.root.getContext()), 1);
    }

    /** Adds a static BodySmall explanation line to a row body. */
    private void mpStaticBody(MpFields.SettingsRow row, int textRes) {
        mpStaticBody(row, textRes, 0);
    }

    /**
     * Adds a static BodySmall explanation line to a row body and restores
     * a stable id when one is given, so findViewById keeps resolving.
     */
    private void mpStaticBody(MpFields.SettingsRow row, int textRes, int bodyId) {
        TextView body = new TextView(row.root.getContext());
        if (bodyId != 0) body.setId(bodyId);
        body.setText(activity.getString(textRes));
        androidx.core.widget.TextViewCompat.setTextAppearance(
                body, R.style.TextAppearance_MPManager_BodySmall);
        body.setTextColor(MaterialColors.getColor(body,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(body);
        row.bodyContainer.addView(body);
        row.bodyContainer.setVisibility(View.VISIBLE);
    }

    /** 2dp spacer between the info toggle hit box and the switch in a tail. */
    private View mpTailGap(Context context) {
        Space gap = new Space(context);
        gap.setLayoutParams(new LinearLayout.LayoutParams(
                UiButtons.dimen(context, R.dimen.mp_space_xxs), 0));
        return gap;
    }

    /**
     * Inflates the exposed-select template into a row bottom container
     * and attaches a plain dropdown (no embedded action).
     */
    private MpFields.ActionSelect mpBottomSelect(MpFields.SettingsRow row) {
        View tag = LayoutInflater.from(activity).inflate(R.layout.view_field_exposed_select_action, row.bottomContainer, false);
                row.bottomContainer.addView(tag);
        return MpFields.attachSelect(tag, null);
    }

    /**
     * Inflates the exposed-select template into a row bottom container
     * and attaches a dropdown with one embedded pick action.
     */
    private MpFields.ActionSelect mpBottomActionSelect(MpFields.SettingsRow row, int actionRes) {
        View tag = LayoutInflater.from(activity).inflate(R.layout.view_field_exposed_select_action, row.bottomContainer, false);
                row.bottomContainer.addView(tag);
        return MpFields.attachActionSelect(tag, null, activity.getString(actionRes));
    }

    /** Fold bitset for the files page sections: bit set = folded. */
    private static final String FILES_FOLD_KEY = "settings_fold_files";

    /**
     * Attaches one files-page section include, restores the stable section
     * id, and wires the header fold toggle to the page fold bitset. The
     * section index is the declaration order: 0 folders, 1 file operations.
     */
    private MpFields.SettingsSection attachFilesSection(ViewFinder root, int sectionId,
                                                        int titleRes, int index,
                                                        AppSettingsPrefsPort settings) {
        MpFields.SettingsSection section = MpFields.attachSection(
                root.findViewById(sectionId), activity.getString(titleRes));
        // attachSection uniquifies the template ids; restore the include id
        // so findViewById(R.id.<sectionId>) keeps resolving.
        section.root.setId(sectionId);
        section.titleView.setTag("subsection_header");
        int bits = settings.getInt(FILES_FOLD_KEY, 0);
        section.setExpanded((bits >> index & 1) == 0);
        section.headerView.setOnClickListener(v -> {
            section.setExpanded(!section.isExpanded());
            int current = settings.getInt(FILES_FOLD_KEY, 0);
            current = section.isExpanded() ? current & ~(1 << index) : current | (1 << index);
            settings.putInt(FILES_FOLD_KEY, current);
        });
        return section;
    }

    /** Inflates one inline settings row into a section content group. */
    private MpFields.SettingsRow newRow(MpFields.SettingsSection section, int rowId,
                                        int titleRes, int iconRes) {
        return inflateFilesRow(section, rowId, titleRes, iconRes, R.layout.view_settings_row);
    }

    /** Inflates one stacked settings row into a section content group. */
    private MpFields.SettingsRow newStackedRow(MpFields.SettingsSection section, int rowId,
                                               int titleRes, int iconRes) {
        return inflateFilesRow(section, rowId, titleRes, iconRes, R.layout.view_settings_row_stacked);
    }

    /**
     * Inflates one settings row into a section content group and attaches
     * the standard title and icon. The row root keeps the stable id, so
     * findViewById keeps resolving after the template ids are uniquified.
     */
    private MpFields.SettingsRow inflateFilesRow(MpFields.SettingsSection section, int rowId,
                                                 int titleRes, int iconRes, int layoutRes) {
        View rowRoot = LayoutInflater.from(activity).inflate(layoutRes, section.contentGroup, false);
                section.contentGroup.addView(rowRoot);
        MpFields.SettingsRow row = MpFields.attachSettingsRow(
                rowRoot, activity.getString(titleRes));
        if (rowId != 0) rowRoot.setId(rowId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /**
     * Inflates one single-line select row into a section content group and
     * restores the stable row id. Callers set the value text and the row
     * click action.
     */
    private MpFields.SettingsSelectRow newSelectRow(MpFields.SettingsSection section,
                                                    int rowId, int titleRes, int iconRes) {
        View rowRoot = LayoutInflater.from(activity).inflate(R.layout.view_settings_row_select, section.contentGroup, false);
                section.contentGroup.addView(rowRoot);
        MpFields.SettingsSelectRow row = MpFields.attachSelectRow(
                rowRoot, activity.getString(titleRes));
        rowRoot.setId(rowId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /**
     * Wires one single-line select row: the value line shows the current
     * option, and the row click lists the options in a single-choice
     * dialog. The pick callback writes the preference. The value text
     * follows the picked option.
     */
    private void wireSingleSelect(MpFields.SettingsSelectRow row, CharSequence[] options,
                                  int selected, MpFields.ValueListener<Integer> onPick) {
        int[] current = {selected >= 0 && selected < options.length ? selected : 0};
        row.valueView.setText(options[current[0]]);
        row.root.setOnClickListener(v -> {
            AlertDialog dialog = buildSingleChoiceDialog(activity,
                    row.title.getText(), options, current[0], (d, which) -> {
                        current[0] = which;
                        onPick.onChanged(which);
                        row.valueView.setText(options[which]);
                        d.dismiss();
                    });
            DialogUtil.applyAppFont(dialog);
        });
    }

    /** Fold bitset for the root page sections: bit set = folded. */
    private static final String ROOT_FOLD_KEY = "settings_fold_root";

    /**
     * Attaches one root-page section include, restores the stable section
     * id, and wires the header fold toggle to the page fold bitset. The
     * section index is the declaration order: 0 root, 1 dead man protection.
     */
    private MpFields.SettingsSection attachRootSection(ViewFinder root, int sectionId,
                                                       int titleRes, int index,
                                                       AppSettingsPrefsPort settings) {
        MpFields.SettingsSection section = MpFields.attachSection(
                root.findViewById(sectionId), activity.getString(titleRes));
        // attachSection uniquifies the template ids; restore the include id
        // so findViewById(R.id.<sectionId>) keeps resolving.
        section.root.setId(sectionId);
        section.titleView.setTag("subsection_header");
        section.setExpanded((settings.getInt(ROOT_FOLD_KEY, 0) >> index & 1) == 0);
        section.headerView.setOnClickListener(v -> {
            section.setExpanded(!section.isExpanded());
            int current = settings.getInt(ROOT_FOLD_KEY, 0);
            current = section.isExpanded() ? current & ~(1 << index) : current | (1 << index);
            settings.putInt(ROOT_FOLD_KEY, current);
        });
        return section;
    }

    /**
     * Inflates one inline settings row into a root-page group container and
     * attaches the standard title and icon. The row root keeps the stable
     * id, so findViewById keeps resolving after the template ids are
     * uniquified.
     */
    private MpFields.SettingsRow inflateRootRow(ViewGroup parent, int rowId,
                                                int titleRes, int iconRes) {
        View rowRoot = LayoutInflater.from(activity).inflate(R.layout.view_settings_row, parent, false);
                parent.addView(rowRoot);
        MpFields.SettingsRow row = MpFields.attachSettingsRow(
                rowRoot, activity.getString(titleRes));
        rowRoot.setId(rowId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /**
     * Inflates one single-line select row into a root-page group container
     * and restores the stable row id. Callers set the value text and the row
     * click action.
     */
    private MpFields.SettingsSelectRow inflateSelectRow(ViewGroup parent, int rowId,
                                                        int titleRes, int iconRes) {
        View rowRoot = LayoutInflater.from(activity).inflate(R.layout.view_settings_row_select, parent, false);
                parent.addView(rowRoot);
        MpFields.SettingsSelectRow row = MpFields.attachSelectRow(
                rowRoot, activity.getString(titleRes));
        rowRoot.setId(rowId);
        row.iconView.setImageResource(iconRes);
        return row;
    }

    /** Adds a hidden vertical group container with the stable id to a parent. */
    private LinearLayout rootGroup(ViewGroup parent, int id) {
        LinearLayout group = new LinearLayout(activity);
        group.setId(id);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setVisibility(View.GONE);
        parent.addView(group);
        return group;
    }

    /** Adds a BodySmall on-surface-variant status line with the stable id. */
    private TextView rootStatusLine(ViewGroup parent, int id) {
        TextView status = new TextView(activity);
        status.setId(id);
        int padH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        int padV = UiButtons.dimen(activity, R.dimen.mp_space_xs);
        status.setPaddingRelative(padH, padV, padH, padV);
        androidx.core.widget.TextViewCompat.setTextAppearance(
                status, R.style.TextAppearance_MPManager_BodySmall);
        status.setTextColor(MaterialColors.getColor(status,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(status);
        parent.addView(status);
        return status;
    }

    private void setupFolderSettings(MpFields.SettingsSection section, AppSettingsPrefsPort settings) {
        // Startup panes keep the stacked form: the wide dropdown carries
        // the pick-folder action button, so folder picking keeps working.
        MpFields.SettingsRow startupRow1 = newStackedRow(section, R.id.startupSelect1,
                R.string.startup_pane_1, R.drawable.baseline_home_24);
        MpFields.SettingsRow startupRow2 = newStackedRow(section, R.id.startupSelect2,
                R.string.startup_pane_2, R.drawable.baseline_home_24);
        MpFields.ActionSelect startupSelect1 = mpBottomActionSelect(
                startupRow1, R.string.pick_folder);
        MpFields.ActionSelect startupSelect2 = mpBottomActionSelect(
                startupRow2, R.string.pick_folder);
        AutoCompleteTextView startup1 = startupSelect1.input;
        AutoCompleteTextView startup2 = startupSelect2.input;
        // Popup geometry depends on laid-out widths: set it on every layout.
        startup1.getViewTreeObserver().addOnGlobalLayoutListener(
                () -> alignStartupDropdownPopup(startupSelect1));
        startup2.getViewTreeObserver().addOnGlobalLayoutListener(
                () -> alignStartupDropdownPopup(startupSelect2));
        startup1.setSingleLine(true);
        // Start ellipsize keeps the current folder tail visible, matching the
        // path rows below, and keeps the text clear of the pick-folder button.
        startup1.setEllipsize(TextUtils.TruncateAt.START);
        startup1.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        startup2.setSingleLine(true);
        startup2.setEllipsize(TextUtils.TruncateAt.START);
        startup2.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        // Option 0 is the pane home folder path; option 1 is last-opened.
        // The dropdown menu itself always shows the full real path.
        refreshStartupOptions(startup1, 1);
        refreshStartupOptions(startup2, 2);
        startup1.setOnItemClickListener((p, v, pos, id) ->
                settings.setStartupMode(true, FontFolderSettingsRules.defaultInstance.startupModeFromIndex(pos)));
        startup2.setOnItemClickListener((p, v, pos, id) ->
                settings.setStartupMode(false, FontFolderSettingsRules.defaultInstance.startupModeFromIndex(pos)));

        startupSelect1.actionButton.setOnClickListener(v ->
                pickDirInto(null, "settings_home_1", chosen -> {
                    settings.setHomeDir(true, chosen);
                    if (host != null) host.setHomeDir1(new File(chosen));
                    refreshStartupOptions(startup1, 1);
                }));
        startupSelect2.actionButton.setOnClickListener(v ->
                pickDirInto(null, "settings_home_2", chosen -> {
                    settings.setHomeDir(false, chosen);
                    if (host != null) host.setHomeDir2(new File(chosen));
                    refreshStartupOptions(startup2, 2);
                }));
        MpFields.SettingsRow appPathRow = newRow(section, R.id.pickAppPathBtn,
                R.string.app_path_dir, R.drawable.folder_24px);
        TextView appPathTv = mpPathText(appPathRow, R.id.appPathTv);
        appPathTv.setText(settings.appPathDir(settings.defaultAppDir()));
        appPathRow.tailGroup.addView(mpChevron(appPathRow.root));
        appPathRow.root.setOnClickListener(v ->
                pickDirInto(appPathTv, "settings_app_path", chosen -> {
                    settings.setAppPathDir(chosen);
                    updateAutoBackupPathText();
                    SettingsAutoBackupManager.onAppPathDirChanged(activity);
                }));

        MpFields.SettingsRow apkExtractRow = newRow(section, R.id.pickApkExtractPathBtn,
                R.string.apk_extract_dir, R.drawable.apk_document_24px);
        TextView apkExtractPathTv = mpPathText(apkExtractRow, R.id.apkExtractPathTv);
        apkExtractPathTv.setText(settings.apkExtractDir(settings.defaultApkExtractDir()));
        apkExtractRow.tailGroup.addView(mpChevron(apkExtractRow.root));
        apkExtractRow.root.setOnClickListener(v ->
                pickDirInto(apkExtractPathTv, "settings_apk_extract", chosen -> {
                    settings.setApkExtractDir(chosen);
                }));

        MpFields.SettingsRow logsRow = newRow(section, R.id.pickLogsPathBtn,
                R.string.logs_dir, R.drawable.baseline_text_snippet_24);
        TextView logsPathTv = mpPathText(logsRow, R.id.logsPathTv);
        logsPathTv.setText(settings.logsDir(new File(
                settings.appPathDir(settings.defaultAppDir()), "logs").getPath()));
        logsRow.tailGroup.addView(mpChevron(logsRow.root));
        logsRow.root.setOnClickListener(v ->
                pickDirInto(logsPathTv, "settings_logs_dir", chosen -> {
                    settings.setLogsDir(chosen);
                }));

        MpFields.SettingsRow recycleBinRow = newRow(section, R.id.pickRecycleBinBtn,
                R.string.recycle_bin_location, R.drawable.ic_dustbin);
        TextView recycleBinPathTv = mpPathText(recycleBinRow, R.id.recycleBinPathTv);
        recycleBinRow.tailGroup.addView(mpChevron(recycleBinRow.root));
        recycleBinPathTv.setText(RecycleBin.binDir(activity).getPath());
        recycleBinRow.root.setOnClickListener(v ->
                pickDirInto(recycleBinPathTv, "settings_recycle_bin", chosen -> {
                    RecycleBin.setBinDir(activity, chosen);
                    recycleBinPathTv.setText(RecycleBin.binDir(activity).getPath());
                }));
    }

    /**
     * Aligns the startup-folder dropdown popup with the field text and the
     * embedded action button. The popup left edge meets the path text start
     * inside the field, and the right edge reaches the action button end,
     * so long paths fit without truncation.
     */
    private void alignStartupDropdownPopup(MpFields.ActionSelect select) {
        AutoCompleteTextView tv = select.input;
        View root = select.root;
        if (tv.getWidth() == 0 || root.getWidth() == 0) return;
        int[] tvLoc = new int[2];
        int[] rootLoc = new int[2];
        tv.getLocationOnScreen(tvLoc);
        root.getLocationOnScreen(rootLoc);
        boolean isRtl = tv.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int popupLeft;
        int popupRight;
        int offset;
        if (isRtl) {
            int textEndPad = tv.getTotalPaddingRight();
            popupLeft = rootLoc[0];
            popupRight = tvLoc[0] + tv.getWidth() - textEndPad;
            offset = -textEndPad;
        } else {
            int textStart = tv.getTotalPaddingLeft();
            popupLeft = tvLoc[0] + textStart;
            popupRight = rootLoc[0] + root.getWidth();
            offset = textStart;
        }
        tv.setDropDownHorizontalOffset(offset);
        tv.setDropDownWidth(Math.max(0, popupRight - popupLeft));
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
        // Displayed value only: shorten the primary storage prefix to ~.
        // The dropdown menu lists the full real path from the adapter.
        // Popup geometry (alignment + width) comes from
        // alignStartupDropdownPopup, wired where the field is created.
        String shown = "last".equals(appPrefs().startupMode(pane == 1))
                ? options.get(1) : UIHelper.shortenHome(options.get(0));
        tv.setText(shown, false);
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

    private void setupFileOpsSettings(MpFields.SettingsSection section, AppSettingsPrefsPort settings) {
        MpFields.SettingsRow backupRow = newRow(section, 0,
                R.string.gen_backup, R.drawable.save_24px);
        MaterialSwitch backupSwitch = mpSwitch(backupRow, R.id.backupSwitch, R.string.gen_backup);
        backupSwitch.setChecked(settings.genBackup());
        backupSwitch.setOnCheckedChangeListener((v, checked) ->
                settings.setGenBackup(checked));

        // Sits right under the .bak-backup switch: the restore dialog is the
        // companion behavior for editor .bak files (moved from the behavior
        // page; same id and pref key, so behavior is unchanged).
        MpFields.SettingsRow restoreRow = newRow(section, 0,
                R.string.show_restore_dialog, R.drawable.undo_24px);
        MaterialSwitch showRestoreDialogToggle = mpSwitch(restoreRow,
                R.id.showRestoreDialogToggle, R.string.show_restore_dialog);
        mpInfoBody(restoreRow, R.id.showRestoreDialogInfo, R.string.show_restore_dialog_desc);
        showRestoreDialogToggle.setChecked(settings.showRestoreDialog());
        showRestoreDialogToggle.setOnCheckedChangeListener((v, checked) ->
                settings.setShowRestoreDialog(checked));

        MpFields.SettingsRow deferredRow = newRow(section, 0,
                R.string.deferred_archive_save, R.drawable.archive_24px);
        MaterialSwitch deferredArchiveSaveToggle = mpSwitch(deferredRow,
                R.id.deferredArchiveSaveToggle, R.string.deferred_archive_save);
        mpStaticBody(deferredRow, R.string.deferred_archive_save_desc);
        deferredArchiveSaveToggle.setChecked(settings.deferredArchiveSave());
        deferredArchiveSaveToggle.setOnCheckedChangeListener((v, checked) -> {
            settings.setDeferredArchiveSave(checked);
            if (activity instanceof MainActivity ma) {
                ma.updateArchiveSaveButtons();
            }
        });

        MpFields.SettingsRow confirmDeleteRow = newRow(section, 0,
                R.string.confirm_delete_dialog, R.drawable.baseline_delete_24);
        MaterialSwitch confirmDeleteToggle = mpSwitch(confirmDeleteRow,
                R.id.confirmDeleteToggle, R.string.confirm_delete_dialog);
        mpInfoBody(confirmDeleteRow, R.id.confirmDeleteDialogInfo, R.string.confirm_delete_dialog_desc);
        confirmDeleteToggle.setChecked(settings.confirmDelete());
        confirmDeleteToggle.setOnCheckedChangeListener((v, checked) ->
                settings.setConfirmDelete(checked));

        MpFields.SettingsSelectRow binModeRow = newSelectRow(section, R.id.recycleBinModeSelect,
                R.string.recycle_bin, R.drawable.ic_dustbin);
        CharSequence[] binModes = {activity.getString(R.string.ask),
                activity.getString(R.string.always), activity.getString(R.string.never)};
        String savedBinMode = RecycleBin.mode(activity);
        int binModeIdx = RecycleBin.MODE_ALWAYS.equals(savedBinMode) ? 1
                : RecycleBin.MODE_NEVER.equals(savedBinMode) ? 2 : 0;
        wireSingleSelect(binModeRow, binModes, binModeIdx,
                pos -> RecycleBin.setMode(activity, pos == 1 ? RecycleBin.MODE_ALWAYS
                        : pos == 2 ? RecycleBin.MODE_NEVER : RecycleBin.MODE_ASK));

        MpFields.SettingsSelectRow retentionRow = newSelectRow(section, R.id.recycleBinRetentionSelect,
                R.string.recycle_bin_retention, R.drawable.ic_history);
        int[] retentionChoices = {1, 7, 30, 0};
        CharSequence[] retentionLabels = new CharSequence[retentionChoices.length];
        for (int i = 0; i < retentionChoices.length; i++) {
            retentionLabels[i] = retentionChoices[i] == 0 ? activity.getString(R.string.forever)
                    : activity.getString(R.string.days_x, retentionChoices[i]);
        }
        int savedDays = RecycleBin.retentionDays(activity);
        int selected = 2;
        for (int i = 0; i < retentionChoices.length; i++) {
            if (retentionChoices[i] == savedDays) selected = i;
        }
        wireSingleSelect(retentionRow, retentionLabels, selected,
                pos -> RecycleBin.setRetentionDays(activity, retentionChoices[pos]));

        MpFields.SettingsRow floatingRow = newRow(section, 0,
                R.string.recycle_bin_floating, R.drawable.tab_inactive_24px);
        mpStaticBody(floatingRow, R.string.recycle_bin_floating_desc);
        MaterialSwitch recycleBinFloatingToggle = mpSwitch(floatingRow,
                R.id.recycleBinFloatingToggle, R.string.recycle_bin_floating);
        recycleBinFloatingToggle.setChecked(RecycleBin.isFloating(activity));
        recycleBinFloatingToggle.setOnCheckedChangeListener((v, checked) ->
                RecycleBin.setFloating(activity, checked));

        MpFields.SettingsSelectRow conflictRow = newSelectRow(section, R.id.conflictNamingStyleSelect,
                R.string.conflict_naming_style, R.drawable.baseline_drive_file_rename_outline_24);
        CharSequence[] conflictNamingLabels = {activity.getString(R.string.conflict_naming_underscore),
                activity.getString(R.string.conflict_naming_paren),
                activity.getString(R.string.conflict_naming_timestamp)};
        String savedNaming = settings.conflictNamingStyle();
        int namingIdx = "paren".equals(savedNaming) ? 1
                : "timestamp".equals(savedNaming) ? 2 : 0;
        wireSingleSelect(conflictRow, conflictNamingLabels, namingIdx,
                pos -> settings.setConflictNamingStyle(
                        pos == 1 ? "paren"
                                : pos == 2 ? "timestamp"
                                : "underscore"));

        MpFields.SettingsRow preserveRow = newRow(section, 0,
                R.string.preserve_mtime, R.drawable.ic_calendar_today_24);
        MaterialSwitch preserveSwitch = mpSwitch(preserveRow,
                R.id.preserveSwitch, R.string.preserve_mtime);
        preserveSwitch.setChecked(settings.preserveMtime());
        preserveSwitch.setOnCheckedChangeListener((v, checked) ->
                settings.setPreserveMtime(checked));

        MpFields.SettingsRow customizeRow = newRow(section, R.id.customizeMenuBtn,
                R.string.customize_file_menu, R.drawable.baseline_menu_24);
        customizeRow.tailGroup.addView(mpChevron(customizeRow.root));
        customizeRow.root.setOnClickListener(v -> FileMenuCustomizer.show(activity));

        MpFields.SettingsRow twoColumnRow = newRow(section, 0,
                R.string.two_column_file_menu, R.drawable.ic_grid);
        MaterialSwitch fileMenuTwoColumnSwitch = mpSwitch(twoColumnRow,
                R.id.fileMenuTwoColumnSwitch, R.string.two_column_file_menu);
        fileMenuTwoColumnSwitch.setChecked(FileMenuOrder.isTwoColumn(activity));
        fileMenuTwoColumnSwitch.setOnCheckedChangeListener((v, checked) ->
                FileMenuOrder.setTwoColumn(activity, checked));

        MpFields.SettingsRow permsRow = newRow(section, 0,
                R.string.show_file_permissions, R.drawable.lock_24px);
        MaterialSwitch filePermsSwitch = mpSwitch(permsRow,
                R.id.filePermsSwitch, R.string.show_file_permissions);
        filePermsSwitch.setChecked(settings.showFilePermissions());
        filePermsSwitch.setOnCheckedChangeListener((v, checked) -> {
            settings.setShowFilePermissions(checked);
            refreshFileLists();
        });

        MpFields.SettingsRow iconTapRow = newRow(section, 0,
                R.string.icon_tap_toggles_selection, R.drawable.baseline_select_all_24);
        MaterialSwitch iconTapToggle = mpSwitch(iconTapRow,
                R.id.iconTapToggle, R.string.icon_tap_toggles_selection);
        iconTapToggle.setChecked(settings.iconTapTogglesSelection());
        iconTapToggle.setOnCheckedChangeListener((v, checked) ->
                settings.setIconTapTogglesSelection(checked));

        MpFields.SettingsSelectRow compressRow = newSelectRow(section, R.id.compressLevelSelect,
                R.string.compression_level, R.drawable.baseline_compress_24);
        List<String> levels = CompressionLevelLabels.zipLevels();
        CharSequence[] labels = new CharSequence[levels.size()];
        for (int i = 0; i < levels.size(); i++) {
            labels[i] = CompressionLevelLabels.zipLabel(activity, levels.get(i));
        }
        String storedLevel = CompressionLevelLabels.normalizeZipLevel(
                settings.compressLevel(CompressionLevel.NO_COMPRESSION.name()));
        int storedIndex = levels.indexOf(storedLevel);
        wireSingleSelect(compressRow, labels, Math.max(0, storedIndex),
                pos -> settings.setCompressLevel(levels.get(pos)));
    }

    private void setupAccessSettings(ViewFinder root, AppSettingsPrefsPort settings) {
        // Root section: three privilege channels plus the shared elevated
        // install options. Rows and groups attach to the section content at
        // bind time; the section card owns all padding.
        MpFields.SettingsSection rootSection = attachRootSection(
                root, R.id.sectionRootCard, R.string.root, 0, settings);
        // Three privilege channels (Root > Dhizuku > Shizuku), each an
        // independent switch: off = everything below collapses (the
        // long-standing switch-then-features pattern), on = status line,
        // grant button when needed, then the channel's features. Channels
        // coexist; routing priority lives in the privilege layer.
        MaterialSwitch rootChannelToggle = mpSwitch(
                newRow(rootSection, R.id.rootChannelToggleRow,
                        R.string.root_channel, R.drawable.terminal_24px),
                R.id.rootChannelToggle, R.string.root_channel);
        MaterialSwitch dhizukuChannelToggle = mpSwitch(
                newRow(rootSection, R.id.dhizukuChannelRow,
                        R.string.dhizuku_mode, R.drawable.ic_shield_24),
                R.id.dhizukuChannelToggle, R.string.dhizuku_mode);
        MaterialSwitch shizukuChannelToggle = mpSwitch(
                newRow(rootSection, R.id.shizukuChannelRow,
                        R.string.shizuku_mode, R.drawable.ic_shell),
                R.id.shizukuChannelToggle, R.string.shizuku_mode);
        LinearLayout groupRootChannel = rootGroup(rootSection.contentGroup, R.id.groupRootChannel);
        LinearLayout groupDhizukuChannel = rootGroup(rootSection.contentGroup, R.id.groupDhizukuChannel);
        LinearLayout groupShizukuChannel = rootGroup(rootSection.contentGroup, R.id.groupShizukuChannel);
        AdbSettingsRow.attach(rootSection.contentGroup, activity); LinearLayout groupInstall = rootGroup(rootSection.contentGroup, R.id.groupInstall);
        TextView rootStatusTv = rootStatusLine(groupRootChannel, R.id.rootStatusTv);
        TextView dhizukuStatusTv = rootStatusLine(groupDhizukuChannel, R.id.dhizukuStatusTv);
        TextView shizukuStatusTv = rootStatusLine(groupShizukuChannel, R.id.shizukuStatusTv);
        MaterialButton grantShizukuBtn = mpButton(
                inflateRootRow(groupShizukuChannel, R.id.grantShizukuRow,
                        R.string.grant_shizuku, R.drawable.ic_shell),
                R.id.grantShizukuBtn, R.string.grant, R.string.grant_shizuku);
        MpFields.SettingsRow grantDhizukuRow = inflateRootRow(groupDhizukuChannel,
                R.id.grantDhizukuRow, R.string.grant_dhizuku, R.drawable.ic_shield_24);
        MaterialButton grantDhizukuBtn = mpButton(grantDhizukuRow,
                R.id.grantDhizukuBtn, R.string.grant, R.string.grant_dhizuku);
        // Static hint under the grant row; visible whenever the channel is on.
        mpStaticBody(grantDhizukuRow, R.string.dhizuku_channel_hint, R.id.dhizukuHintTv);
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
        MaterialSwitch silentInstallToggle = mpSwitch(
                inflateRootRow(groupRootChannel, R.id.silentInstallRow,
                        R.string.root_install, R.drawable.apk_document_24px),
                R.id.silentInstallToggle, R.string.root_install);
        MaterialSwitch shizukuSilentToggle = mpSwitch(
                inflateRootRow(groupShizukuChannel, R.id.shizukuSilentRow,
                        R.string.shizuku_silent_install, R.drawable.apk_document_24px),
                R.id.shizukuSilentToggle, R.string.shizuku_silent_install);
        MpFields.SettingsSelectRow installerSourceRow = inflateSelectRow(groupInstall,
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
        MaterialSwitch rootFileOpsToggle = mpSwitch(
                inflateRootRow(groupRootChannel, R.id.rootFileOpsRow,
                        R.string.root_file_operations, R.drawable.folder_24px),
                R.id.rootFileOpsToggle, R.string.root_file_operations);
        MaterialSwitch shizukuFileOpsToggle = mpSwitch(
                inflateRootRow(groupShizukuChannel, R.id.shizukuFileOpsRow,
                        R.string.shizuku_file_operations, R.drawable.folder_24px),
                R.id.shizukuFileOpsToggle, R.string.shizuku_file_operations);
        MaterialSwitch rootExtractorToggle = mpSwitch(
                inflateRootRow(groupRootChannel, R.id.rootExtractorRow,
                        R.string.root_extractor_features, R.drawable.archive_24px),
                R.id.rootExtractorToggle, R.string.root_extractor_features);
        MpFields.SettingsRow rebootMenuRow = inflateRootRow(groupRootChannel, R.id.rebootMenuRow,
                R.string.reboot_options, R.drawable.baseline_refresh_24);
        MaterialButton rebootMenuBtn = mpButton(rebootMenuRow,
                R.id.rebootMenuBtn, R.string.settings_action_open, R.string.reboot_options);
        suCommandEt.setText(settings.suCommand());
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
            appPrefs().setRootChannelEnabled(false);
            PrivilegeManager.invalidateRouting();
            appPrefs().refreshWorkingModeMirror();
        }};
        Runnable[] revertDhizuku = {() -> {
            suppressChannelListeners[0] = true;
            dhizukuChannelToggle.setChecked(false);
            suppressChannelListeners[0] = false;
            dhizukuChannelToggle.setEnabled(false);
            appPrefs().setDhizukuChannelEnabled(false);
            PrivilegeManager.invalidateRouting();
        }};
        Runnable[] revertShizuku = {() -> {
            suppressChannelListeners[0] = true;
            shizukuChannelToggle.setChecked(false);
            suppressChannelListeners[0] = false;
            shizukuChannelToggle.setEnabled(false);
            appPrefs().setShizukuChannelEnabled(false);
            PrivilegeManager.invalidateRouting();
            appPrefs().refreshWorkingModeMirror();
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
        wireSingleSelect(installerSourceRow,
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
            boolean rootOn = appPrefs().isRootChannelEnabled();
            boolean dhizukuOn = appPrefs().isDhizukuChannelEnabled();
            boolean shizukuOn = appPrefs().isShizukuChannelEnabled();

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
                rootChannelToggle.setEnabled(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(rootAvail, rootOn));
            }
            if (dhizukuAvail != null) {
                dhizukuChannelToggle.setEnabled(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(dhizukuAvail, dhizukuOn));
            }
            if (shizukuRunning != null) {
                shizukuChannelToggle.setEnabled(AccessVisibilityRules.defaultInstance.isChannelToggleEnabled(shizukuRunning || Build.VERSION.SDK_INT >= 30, shizukuOn));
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
            if (suppressChannelListeners[0]) return;
            appPrefs().setRootChannelEnabled(checked);
            PrivilegeManager.invalidateRouting();
            // Mirror the legacy string only — never toggle sibling channels.
            appPrefs().refreshWorkingModeMirror();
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
                        if (!appPrefs().isRootChannelEnabled()) {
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
            if (suppressChannelListeners[0]) return;
            appPrefs().setDhizukuChannelEnabled(checked);
            PrivilegeManager.invalidateRouting();
            applyChannelUi.run();
            if (checked) {
                final Context appCtx = activity.getApplicationContext();
                AppExecutors.io().execute(() -> {
                    boolean avail = PrivilegeManager.Dhizuku.isAvailable(appCtx);
                    boolean granted = avail && PrivilegeManager.Dhizuku.isPermissionGranted(appCtx);
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (!appPrefs().isDhizukuChannelEnabled()) {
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
            appPrefs().setShizukuChannelEnabled(checked);
            PrivilegeManager.invalidateRouting();
            appPrefs().refreshWorkingModeMirror();
            applyChannelUi.run();
            if (checked && Build.VERSION.SDK_INT >= 30) io.github.abdurazaaqmohammed.ui.system.adb.AdbAccessDialog.show(activity, applyChannelUi::run);
            else if (checked && Build.VERSION.SDK_INT >= 23) {
                final Context appCtx = activity.getApplicationContext();
                AppExecutors.io().execute(() -> {
                    boolean running = PrivilegeManager.Shizuku.isRunning();
                    boolean granted = running && PrivilegeManager.Shizuku.hasPermission();
                    if (granted) PrivilegeManager.Shizuku.warmUp(appCtx);
                    AppExecutors.runOnUiIfAlive(activity, () -> {
                        if (!appPrefs().isShizukuChannelEnabled()) {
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
        // Safety copy stays a plain always-visible TextView directly in the
        // section content: the section fold hides it behind one header tap,
        // never behind a per-row info toggle.
        MpFields.SettingsSection deadManSection = attachRootSection(
                root, R.id.cardDeadManProtection, R.string.dead_man_protection_title, 1,
                appPrefs());
        TextView descTv = rootStatusLine(deadManSection.contentGroup, R.id.deadManDescTv);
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
        statusTv.setTypeface(statusTv.getTypeface(), Typeface.BOLD);
        ((LinearLayout.LayoutParams) statusTv.getLayoutParams()).bottomMargin =
                UiButtons.dimen(activity, R.dimen.mp_space_xs);
        MaterialSwitch guardToggle = mpSwitch(
                newRow(deadManSection, R.id.deadManProtectionRow,
                        R.string.dead_man_protection_toggle, R.drawable.ic_shield_24),
                R.id.deadManProtectionToggle, R.string.dead_man_protection_toggle);
        MaterialSwitch scriptAuditToggle = mpSwitch(
                newRow(deadManSection, R.id.deadManScriptAuditRow,
                        R.string.dead_man_script_audit_toggle, R.drawable.terminal_24px),
                R.id.deadManScriptAuditToggle, R.string.dead_man_script_audit_toggle);
        MaterialButton rulesBtn = mpButton(
                newRow(deadManSection, R.id.deadManRulesRow,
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
                MpFeedback.show(activity, activity.getString(R.string.invalid_su_command_kept), null);
                return;
            }
            appPrefs().setSuCommand(cmd);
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
        return appPrefs().getBoolean("logEnabled", false);
    }

    private void setLogEnabled(boolean enabled) {
        if (host != null) {
            host.setLogEnabled(enabled);
            return;
        }
        appPrefs().putBoolean("logEnabled", enabled);
    }

    private boolean isCheckForUpdates() {
        if (host != null) return host.isCheckForUpdates();
        return appPrefs().getBoolean("checkForUpdates", true);
    }

    private void setCheckForUpdates(boolean enabled) {
        if (host != null) {
            host.setCheckForUpdates(enabled);
            return;
        }
        appPrefs().putBoolean("checkForUpdates", enabled);
    }

    private String homeDirPath(int pane) {
        if (host != null) {
            File dir = pane == 1 ? host.getHomeDir1() : host.getHomeDir2();
            return dir != null ? dir.getPath() : "";
        }
        String key = pane == 1 ? "home1" : "home2";
        String path = appPrefs().getString(key, null);
        return TextUtils.isEmpty(path) ? Environment.getExternalStorageDirectory().getPath() : path;
    }

    private void showRebootDialog() {
        if (!PrivilegeManager.Root.isRootMode(activity)) {
            MpFeedback.show(activity, activity.getString(R.string.root_mode_is_disabled), null);
            return;
        }

        String[] options = {activity.getString(R.string.reboot), activity.getString(R.string.reboot_recovery), activity.getString(R.string.reboot_bootloader), activity.getString(R.string.power_off)};

        AlertDialog rebootDialog = buildItemsDialog(activity,
                R.string.reboot_options, options, (dialog, which) -> {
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
                            MpFeedback.show(activity, activity.getString(R.string.rebooting), null);
                        } catch (Exception e) {
                            MpFeedback.show(activity,
                                    activity.getString(R.string.reboot_failed_fmt, String.valueOf(e.getMessage())),
                                    null);
                        }
                    };
                    if (DeadManProtectionManager.isEnabled(activity)) {
                        DeadManProtectionManager.RiskReport report = DeadManProtectionManager.assessFileOperation(
                                DeadManProtectionManager.OperationType.REBOOT_CRITICAL,
                                java.util.Collections.singletonList("/"), true);
                        DeadManWarningDialog.confirmReport(activity, report,
                                activity.getString(R.string.confirm), doReboot, null);
                    } else {
                        AlertDialog confirmDialog = buildConfirmDialog(
                                activity, options[which], message,
                                activity.getString(R.string.confirm), doReboot);
                        DialogUtil.applyAppFont(confirmDialog);
                    }
                });
        DialogUtil.applyAppFont(rebootDialog);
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
        AlertDialog chooser = buildItemsDialog(activity,
                R.string.cloud_backup_now, options, (d, which) -> {
                    if (which == 0) {
                        performBmgrCloudBackupNow(button);
                    } else {
                        showRemoteCloudProfilePicker(profiles, which == 1);
                    }
                });
        DialogUtil.applyAppFont(chooser);
    }

    private void showRemoteCloudProfilePicker(List<NetworkProfile> profiles, boolean upload) {
        String[] names = new String[profiles.size()];
        for (int i = 0; i < profiles.size(); i++) {
            NetworkProfile p = profiles.get(i);
            names[i] = p.name + " (" + p.protocol + ")";
        }
        AlertDialog picker = buildItemsDialog(activity,
                upload ? R.string.cloud_backup_upload_title : R.string.cloud_backup_restore_title,
                names, (d, idx) -> {
                    NetworkProfile chosen = profiles.get(idx);
                    if (upload) {
                        startRemoteCloudBackup(chosen, true);
                    } else {
                        // Restore replaces every preference. A profile tap
                        // must never do that without explicit confirmation,
                        // unlike the deliberate local file pick below.
                        AlertDialog confirm = buildConfirmDialog(activity,
                                activity.getString(R.string.cloud_backup_restore_title),
                                activity.getString(R.string.cloud_backup_restore_confirm),
                                activity.getString(android.R.string.ok),
                                () -> startRemoteCloudBackup(chosen, false));
                        DialogUtil.applyAppFont(confirm);
                    }
                });
        DialogUtil.applyAppFont(picker);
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
                    DialogUtil.applyAppFont(cacheDialog);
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
     * Delegates to {@link CacheCleanupRules#isProtectedCacheItem(File)}.
     * The protection list lives in the domain layer.
     */
    private static boolean isProtectedCacheItem(File file) {
        return CacheCleanupRules.isProtectedCacheItem(file);
    }
    private static long getCleanableDirectorySize(File dir) {
        return CacheCleanupRules.getCleanableDirectorySize(dir);
    }
    private static void deleteCleanableDirContents(File dir) {
        CacheCleanupRules.deleteCleanableDirContents(dir);
    }
    private void performClearCache(TextView cacheDesc) {
        AppExecutors.io().execute(() -> {
            long before = calculateTotalCacheBytes();
            try {
                deleteCleanableDirContents(activity.getCacheDir());
                deleteCleanableDirContents(activity.getExternalCacheDir());
                ArchiveStagingStore.pruneMissingFromDisk();
                // Failed privileged installs can leave install copies behind:
                // stale Shizuku staging dirs in the caches and APK copies in
                // /data/local/tmp. Sweep both here and on app start.
                io.github.abdurazaaqmohammed.util.io.InstallStagingCleanup
                        .sweepAppStaging(activity);
                io.github.abdurazaaqmohammed.util.io.InstallStagingCleanup
                        .sweepShellTmp(activity);
            } catch (Exception ignored) {
            }
            long after = calculateTotalCacheBytes();
            long freed = BackupIntervalRules.defaultInstance.clampFreedBytes(before, after);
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

    // ------------------------------------------------------------------
    // Settings preference dialogs and pack rows (merged from
    // ui/files/SettingsPrefDialogHelper and SettingsExtraPacksHelper).


    public interface ConfirmDelete {
        void confirm(String name, long size, Runnable onConfirm);
    }

    public interface ShowDeleted {
        void show(String name, boolean ok, Runnable refresh);
    }

    public interface RowAdder {
        void add(String name, long size, Runnable deleteAction);
    }

    public static void addInstalledExtras(Context activity, InstalledExtraPacks packs, Runnable refresh,
                                          ConfirmDelete confirmDelete, ShowDeleted showDeleted,
                                          RowAdder rowAdder) {
        for (InstalledExtraPacks.Entry entry : packs.installed()) {
            String label = activity.getString(entry.id == InstalledExtraPacks.Id.DJVU
                    ? R.string.packs_item_djvu : R.string.packs_item_native_re);
            rowAdder.add(label, entry.size, () -> confirmDelete.confirm(label, entry.size,
                    () -> showDeleted.show(label, packs.delete(entry.id), refresh)));
        }
    }



    /**
     * Builds the custom date pattern dialog. The positive button hands the
     * entered text to {@code onSave}. The caller applies the dialog chrome.
     */
    public static AlertDialog buildDatePatternDialog(Context activity, String initialPattern,
                                                     Consumer<String> onSave) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        int padH = UiButtons.dimen(dialogContext, R.dimen.mp_space_lg);
        int padT = UiButtons.dimen(dialogContext, R.dimen.mp_space_sm);
        container.setPaddingRelative(padH, padT, padH, 0);
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.date_format), "yyyy-MM-dd HH:mm", false);
        TextInputEditText input = (TextInputEditText) field.getEditText();
        if (input != null) {
            input.setSingleLine(true);
            input.setText(initialPattern);
        }
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return DialogUtil.showHorizontal(builder
                .setTitle(R.string.date_format)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (d, which) -> {
                    String value = input != null && input.getText() != null
                            ? input.getText().toString() : "";
                    onSave.accept(value);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Shows one items-list dialog with a cancel button. */
    public static AlertDialog buildItemsDialog(Context activity, int titleRes,
                                               CharSequence[] options,
                                               DialogInterface.OnClickListener listener) {
        return DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(titleRes)
                .setItems(options, listener)
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Shows one single-choice dialog. The caller applies the dialog chrome. */
    public static AlertDialog buildSingleChoiceDialog(Context activity, CharSequence title,
                                                      CharSequence[] options, int checked,
                                                      DialogInterface.OnClickListener listener) {
        return BaseDialog.builder(activity)
                .setTitle(title)
                .setSingleChoiceItems(options, checked, listener)
                .show();
    }

    /** Shows one title-plus-message confirm dialog with a cancel button. */
    public static AlertDialog buildConfirmDialog(Context activity, CharSequence title,
                                                 CharSequence message, CharSequence confirmLabel,
                                                 Runnable onConfirm) {
        return DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(confirmLabel, (d2, w2) -> onConfirm.run())
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Shows the pack delete confirmation and runs {@code onConfirm} on the IO pool. */
    public static void confirmDeletePack(Context activity, String name, long size,
                                         Runnable onConfirm) {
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

    /** Builds one pack section header row with a divider. */
    public static View buildPackHeaderView(Context activity, String name, int padV) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int topPad = UiButtons.dp(activity, 10);
        wrap.setPadding(0, topPad, 0, padV);

        View divider = new View(activity);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, UiButtons.dp(activity, 1)));
        divLp.bottomMargin = UiButtons.dp(activity, 8);
        divider.setLayoutParams(divLp);
        android.util.TypedValue tv = new android.util.TypedValue();
        int dividerColor = activity.getTheme().resolveAttribute(
                com.google.android.material.R.attr.colorOutlineVariant, tv, true) ? tv.data : 0x33888888;
        divider.setBackgroundColor(dividerColor);
        wrap.addView(divider);

        TextView title = new TextView(activity);
        title.setText(name);
        title.setTextAppearance(R.style.TextAppearance_MPManager_TitleSmall);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        AppFont.applyTo(title);
        int headerPadH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        title.setPaddingRelative(headerPadH, 0, headerPadH, 0);
        wrap.addView(title);
        return wrap;
    }

    /** Builds one pack row with the status line and the action button. */
    public static View buildPackRowView(Context activity, String name, String description,
                                        boolean installed, long size, long downloadSize, int padV,
                                        Runnable downloadAction, Runnable deleteAction) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, padV, 0, padV);

        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int padH = UiButtons.dimen(activity, R.dimen.mp_space_md);
        int rowPadV = UiButtons.dimen(activity, R.dimen.mp_space_xs);
        top.setPaddingRelative(padH, rowPadV, padH, rowPadV);

        LinearLayout textCol = new LinearLayout(activity);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textCol.setLayoutParams(textLp);

        TextView nameView = new TextView(activity);
        nameView.setText(name);
        nameView.setTextAppearance(R.style.TextAppearance_MPManager_BodyLarge);
        nameView.setTextColor(MaterialColors.getColor(nameView,
                com.google.android.material.R.attr.colorOnSurface, 0));
        AppFont.applyTo(nameView);
        textCol.addView(nameView);

        TextView status = new TextView(activity);
        String statusText;
        if (installed) {
            statusText = activity.getString(R.string.packs_installed_size,
                    android.text.format.Formatter.formatShortFileSize(activity, size));
        } else if (downloadSize > 0L) {
            statusText = activity.getString(R.string.packs_not_installed_size,
                    android.text.format.Formatter.formatShortFileSize(activity, downloadSize));
        } else {
            statusText = activity.getString(R.string.packs_not_installed);
        }
        if (description != null && !description.isEmpty()) {
            statusText = statusText + " - " + description;
        }
        status.setText(statusText);
        status.setTextAppearance(R.style.TextAppearance_MPManager_BodySmall);
        status.setTextColor(MaterialColors.getColor(status,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0));
        AppFont.applyTo(status);
        textCol.addView(status);

        top.addView(textCol);

        com.google.android.material.button.MaterialButton actionBtn = UiButtons.create(activity,
                installed ? R.string.packs_delete : R.string.packs_download,
                installed ? UiButtons.Variant.OUTLINED : UiButtons.Variant.TONAL);
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btnLp.setMarginStart(UiButtons.dp(activity, 8));
        actionBtn.setLayoutParams(btnLp);
        actionBtn.setOnClickListener(v -> {
            if (installed) {
                deleteAction.run();
            } else {
                downloadAction.run();
            }
        });
        top.addView(actionBtn);

        wrap.addView(top);
        return wrap;
    }

    /**
     * Exposed-dropdown adapter that never filters. A plain
     * {@link ArrayAdapter} filters its list by the current text, so once e.g.
     * "System default" is selected, tapping the field only offers that one
     * matching entry and the other languages vanish. These dropdowns are
     * pick-one lists, not search fields, so all items must always show.
     */
    public static ArrayAdapter<String> dropdownAdapter(Context activity, List<String> items) {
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
}
