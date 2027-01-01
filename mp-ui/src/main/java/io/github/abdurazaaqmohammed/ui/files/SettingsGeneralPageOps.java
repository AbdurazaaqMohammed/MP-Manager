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

/** General page binding for the settings screen (part 1). */
final class SettingsGeneralPageOps {

    private SettingsGeneralPageOps() {
    }

    static void bindFilesPage(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, AppSettingsPrefsPort settings) {
        MpFields.SettingsSection folders = shell.attachFilesSection(
                root, R.id.sectionFoldersCard, R.string.folders, 0, settings);
        MpFields.SettingsSection fileOps = shell.attachFilesSection(
                root, R.id.sectionFileOpsCard, R.string.file_operations, 1, settings);
        shell.setupFolderSettings(folders, settings);
        shell.setupFileOpsSettings(fileOps, settings);
    }

    static void bindRootPage(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, AppSettingsPrefsPort settings) {
        shell.setupAccessSettings(root, settings);
    }

    private static final String GENERAL_FOLD_KEY = "settings_fold_general";

    /**
     * Attaches one general-page section include, restores the stable section
     * id, and wires the header fold toggle to the page fold bitset. The
     * section index is the declaration order: 0 theme, 1 appearance,
     * 2 settings layout.
     */
    static MpFields.SettingsSection attachGeneralSection(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, int sectionId,
                                                          int titleRes, int index,
                                                          AppSettingsPrefsPort settings) {
        MpFields.SettingsSection section = MpFields.attachSection(
                root.findViewById(sectionId), shell.activity.getString(titleRes));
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
        SettingsBehaviorPageOps.detachFromParent(child);
        section.contentGroup.addView(child);
    }

    /**
     * Resolves one code-attached single-line select row by its stable root
     * id. attachSelectRow keeps the holder on the root tag.
     */
    static MpFields.SettingsSelectRow selectRowOf(SettingsController.ViewFinder root, int rowId) {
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
    static void wireGeneralSelect(SettingsController shell, BaseActivity activity, MpFields.SettingsSelectRow row, CharSequence[] options,
                                   int selected, MpFields.ValueListener<Integer> onPick) {
        int[] current = {selected >= 0 && selected < options.length ? selected : 0};
        row.valueView.setText(options[current[0]]);
        row.root.setOnClickListener(v -> {
            SettingsPrefDialogHelper.buildSingleChoiceDialog(activity,
                    row.title.getText(), options, current[0], (d, which) -> {
                        current[0] = which;
                        onPick.onChanged(which);
                        row.valueView.setText(options[which]);
                        d.dismiss();
                    });
        });
    }

    /**
     * Opens the custom date pattern dialog. The presets list covers the
     * common shapes; this keeps the free-form entry the old editable
     * dropdown had.
     */
    static void showDatePatternDialog(SettingsController shell, BaseActivity activity, MpFields.SettingsSelectRow dateRow, Runnable onSaved) {
        SettingsPrefDialogHelper.buildDatePatternDialog(
                activity, shell.appPrefs().datePattern(), value -> {
                    shell.saveDateFormat(value);
                    dateRow.valueView.setText(shell.appPrefs().datePattern());
                    onSaved.run();
                });
    }
    static void bindGeneralPage(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder settingsDialog, AppSettingsPrefsPort settings) {
        MpFields.SettingsSection themeSection = attachGeneralSection(shell, activity,
                settingsDialog, R.id.sectionThemeCard, R.string.theme, 0, settings);
        // The theme header shows the theme pack label, like the old header.
        themeSection.titleView.setText(ThemeRegistry.packLabel(activity, "settings.theme",
                activity.getString(R.string.theme)));
        MpFields.SettingsSection appearanceSection = attachGeneralSection(shell, activity,
                settingsDialog, R.id.sectionAppearanceCard, R.string.appearance, 1, settings);
        MpFields.SettingsSection layoutSection = attachGeneralSection(shell, activity,
                settingsDialog, R.id.sectionLayoutCard, R.string.settings_layout, 2, settings);

        // Theme composites and rows, in display order. The accent row opens
        // the color scheme dialog; the value line lives in the row body.
        moveToSection(themeSection, settingsDialog.findViewById(R.id.themeToggleGroup));
        MaterialButtonToggleGroup themeButtons = settingsDialog.findViewById(R.id.themeToggleGroup);
        String currentThemeId = ThemeRegistry.getCurrentId(activity);
        ThemePacks.Snapshot activePack = ThemePacks.active(activity);
        MpFields.SettingsRow accentHolder = SettingsDialogs.newRow(activity, themeSection, R.id.accentColorRow,
                R.string.accent_color, R.drawable.ic_palette_wand);
        accentHolder.tailGroup.addView(SettingsDialogs.mpChevron(accentHolder.root));
        TextView accentValue = SettingsDialogs.mpPathText(accentHolder, R.id.accentColorValue);
        boolean pureBlack = ThemeRegistry.isPureBlackTheme(activity);
        View.OnClickListener accentClick = v ->
                io.github.abdurazaaqmohammed.ui.common.theme.ColorSchemeDialog.show(
                        activity, () -> shell.refreshTheme());
        View accentRow = accentHolder.root;
        if (accentRow != null) {
            accentRow.setEnabled(OtherPageRules.defaultInstance.isAccentRowEnabled(pureBlack));
            accentRow.setClickable(OtherPageRules.defaultInstance.isAccentRowEnabled(pureBlack));
            accentRow.setAlpha(pureBlack ? 0.5f : 1.0f);
            accentRow.setOnClickListener(pureBlack ? null : accentClick);
        }
        if (accentValue != null) {
            Runnable refreshAccent = () -> accentValue.setText( ThemeRegistry.currentAccentLabel(activity));
            refreshAccent.run();
            if (accentRow != null && !pureBlack) {
                accentRow.setOnLongClickListener(v -> {
                    refreshAccent.run();
                    return true;
                });
            }
        }

        // Theme rows: the value line moves into the row body container.
        MpFields.SettingsRow installedRow = SettingsDialogs.newRow(activity, themeSection, R.id.installedThemesButton,
                R.string.installed_themes, R.drawable.ic_palette_wand);
        TextView installedValue = SettingsDialogs.mpPathText(installedRow, R.id.installedThemesValue);
        installedRow.tailGroup.addView(SettingsDialogs.mpChevron(installedRow.root));
        shell.updateInstalledThemeButton(installedValue, activePack);
        installedRow.root.setOnClickListener(v ->
                shell.showInstalledThemes(installedRow.root, installedValue, themeButtons));

        MpFields.SettingsRow myThemesRow = SettingsDialogs.newRow(activity, themeSection, R.id.myThemesButton,
                R.string.my_themes, R.drawable.edit_24px);
        myThemesRow.tailGroup.addView(SettingsDialogs.mpChevron(myThemesRow.root));

        MpFields.SettingsRow appIconRow = SettingsDialogs.newRow(activity, themeSection, R.id.appIconButton,
                R.string.app_icon_title, R.drawable.ic_android_24);
        appIconRow.tailGroup.addView(SettingsDialogs.mpChevron(appIconRow.root));

        MpFields.SettingsRow badgeRow = SettingsDialogs.newRow(activity, themeSection, R.id.shortcutAppBadgeRow,
                R.string.shortcut_app_badge, R.drawable.baseline_open_in_new_24);
        SettingsDialogs.mpStaticBody(activity, badgeRow, R.string.shortcut_app_badge_desc);
        MaterialSwitch shortcutAppBadgeToggle = SettingsDialogs.mpSwitch(activity, badgeRow,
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
        SettingsDialogs.newSelectRow(activity, appearanceSection, R.id.fontSelect, R.string.app_font, R.drawable.ic_font_aa_24px);
        SettingsDialogs.newSelectRow(activity, appearanceSection, R.id.dateFormatSelect, R.string.date_format,
                R.drawable.ic_calendar_today_24);
        SettingsDialogs.newSelectRow(activity, appearanceSection, R.id.languageSelect, R.string.language, R.drawable.language_24px);
        moveToSection(appearanceSection, settingsDialog.findViewById(R.id.languagePackImportHint));
        moveToSection(appearanceSection, settingsDialog.findViewById(R.id.removeLanguagePackBtn));
        SettingsDialogs.newSelectRow(activity, appearanceSection, R.id.paneHighlightSelect, R.string.pane_highlight_style,
                R.drawable.ic_preview_monitor_24);
        MpFields.SettingsRow animateRow = SettingsDialogs.newRow(activity, appearanceSection, R.id.paneHighlightAnimateRow,
                R.string.pane_highlight_animate, R.drawable.ic_flash_on_24px);
        SettingsDialogs.mpSwitch(activity, animateRow, R.id.paneHighlightAnimateSwitch, R.string.pane_highlight_animate);
        SettingsDialogs.newSelectRow(activity, appearanceSection, R.id.folderAnimSelect, R.string.folder_transition,
                R.drawable.folder_24px);
        MpFields.SettingsRow tightFontRow = SettingsDialogs.newRow(activity, appearanceSection,
                R.id.smallerFontTightButtonsRow, R.string.smaller_font_tight_buttons,
                R.drawable.ic_size_select);
        SettingsDialogs.mpInfoBody(activity, tightFontRow, R.id.smallerFontTightButtonsInfo, R.string.smaller_font_tight_buttons_summary);
        SettingsDialogs.mpSwitch(activity, tightFontRow, R.id.smallerFontTightButtonsSwitch,
                R.string.smaller_font_tight_buttons);

        MpFields.SettingsRow unifiedRow = SettingsDialogs.newRow(activity, layoutSection, R.id.settingsLayoutUnifiedRow,
                R.string.settings_layout_unified, R.drawable.stacks_24px);
        SettingsDialogs.mpInfoBody(activity, unifiedRow, R.id.settingsLayoutUnifiedInfo,
                R.string.settings_layout_unified_summary);
        SettingsDialogs.mpSwitch(activity, unifiedRow, R.id.settingsLayoutToggle, R.string.settings_layout_unified);

        View myThemes = settingsDialog.findViewById(R.id.myThemesButton);
        if (myThemes != null) myThemes.setOnClickListener(v ->
                ThemeEditorDialog.show(
                        activity, shell.externalSettingLauncher, shell.themeEditorLauncherIcons(), () -> {
                            ThemePacks.Snapshot selectedPack = ThemePacks.active(activity);
                            themeButtons.setSelectionRequired(OtherPageRules.defaultInstance.isSelectionRequired(selectedPack != null));
                            if (selectedPack != null) themeButtons.clearChecked();
                            shell.updateInstalledThemeButton(installedValue, selectedPack);
                            shell.refreshTheme();
                        }));
        View appIcon = settingsDialog.findViewById(R.id.appIconButton);
        if (appIcon != null) appIcon.setOnClickListener(v ->
                io.github.abdurazaaqmohammed.ui.files.LauncherIconDialog.show(activity));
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
                shell.updateInstalledThemeButton(installedValue, null);
                shell.applySystemThemeFlag(system);
                ThemeRegistry.setCurrentId(activity, pluginId);
                settings.setThemeStyle(ThemeRegistry.currentStyleRes(activity));
                shell.refreshTheme();
            }
        });

        shell.setupAppearanceSettings(settingsDialog, settings);
        shell.setupPaneHighlightSettings(settingsDialog, settings);
        shell.setupFontSettings(settingsDialog, settings);
        shell.setupLanguageSettings(settingsDialog);
    }

    /** Fold bitset for the general page sections: bit set = folded. */
}
