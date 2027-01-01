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

/** Behavior page binding for the settings screen. */
final class SettingsBehaviorPageOps {

    private SettingsBehaviorPageOps() {
    }

    static void bindBehaviorPage(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder settingsDialog, AppSettingsPrefsPort settings) {
        wireBehaviorRows(shell, activity, settingsDialog);
        shell.setupHaptics(settingsDialog, settings);

        CompoundButton logSwitch = settingsDialog.findViewById(R.id.logToggle);
        logSwitch.setChecked(shell.isLogEnabled());
        logSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> shell.setLogEnabled(isChecked));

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
                        shell.appPrefs().setMultiWindow(true);
                        EditorTasks.updateRecentsVisibility(activity, true);
                    },
                    () -> {
                        // Cancel/dismiss of the confirmation dialog also runs this
                        // callback; only sync tasks when the setting actually changes.
                        if (shell.appPrefs().multiWindow()) {
                            shell.appPrefs().setMultiWindow(false);
                            EditorTasks.updateRecentsVisibility(activity, false);
                        }
                    });
            independentWindowsHandle.setCheckedQuietly(shell.appPrefs().multiWindow());
        }

        CompoundButton askBookmarkTabToggle = settingsDialog.findViewById(R.id.askBookmarkTabToggle);
        askBookmarkTabToggle.setChecked(settings.getBoolean("ask_bookmark_tab", false));
        askBookmarkTabToggle.setOnCheckedChangeListener((buttonView, isChecked) -> settings.putBoolean("ask_bookmark_tab", isChecked));

        CompoundButton sidebarBookmarksToggle = settingsDialog.findViewById(R.id.sidebarBookmarksToggle);
        sidebarBookmarksToggle.setChecked(settings.getBoolean("sidebar_show_bookmarks", true));
        sidebarBookmarksToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.putBoolean("sidebar_show_bookmarks", isChecked);
            shell.refreshSidebar();
        });

        CompoundButton sidebarBookmarkGroupsToggle = settingsDialog.findViewById(R.id.sidebarBookmarkGroupsToggle);
        sidebarBookmarkGroupsToggle.setChecked(settings.getBoolean("sidebar_show_bookmark_groups", false));
        sidebarBookmarkGroupsToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.putBoolean("sidebar_show_bookmark_groups", isChecked);
            shell.refreshSidebar();
        });

        CompoundButton sidebarPluginsToggle = settingsDialog.findViewById(R.id.sidebarPluginsToggle);
        sidebarPluginsToggle.setChecked(settings.getBoolean("sidebar_show_plugins", false));
        sidebarPluginsToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            settings.putBoolean("sidebar_show_plugins", isChecked);
            shell.refreshSidebar();
        });

        CompoundButton sidebarHideHeadersToggle = settingsDialog.findViewById(R.id.sidebarHideHeadersToggle);
        if (sidebarHideHeadersToggle != null) {
            sidebarHideHeadersToggle.setChecked(settings.getBoolean("sidebar_hide_section_headers", false));
            sidebarHideHeadersToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                settings.putBoolean("sidebar_hide_section_headers", isChecked);
                shell.refreshSidebar();
            });
        }

        CompoundButton rightMenuHideHeadersToggle = settingsDialog.findViewById(R.id.rightMenuHideHeadersToggle);
        if (rightMenuHideHeadersToggle != null) {
            rightMenuHideHeadersToggle.setChecked(settings.getBoolean("right_menu_hide_section_headers", false));
            rightMenuHideHeadersToggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
                settings.putBoolean("right_menu_hide_section_headers", isChecked);
                shell.refreshRightMenu();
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
    static void wireBehaviorRows(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
        MpFields.SettingsSection behavior = attachBehaviorSection(shell, root,
                R.id.sectionHapticCard, R.string.behavior, 0);
        MpFields.SettingsSection signing = attachBehaviorSection(shell, root,
                R.id.sectionSigningCard, R.string.signing_card, 1);
        if (signing != null) {
            wireSwitchRow(shell, activity, root, signing.contentGroup, R.id.autosignRow,
                    R.string.auto_sign, R.drawable.ic_certificate_seal_24px, R.id.autosign, 0, 0);
            // The signature form is a composite include, not a settings row:
            // it moves whole into the Signing section content, ids intact.
            View form = root.findViewById(R.id.signatureFieldsForm);
            if (form != null) {
                form.setVisibility(View.VISIBLE);
                shell.detachFromParent(form);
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
        wireSelectRow(shell, activity, root, content, R.id.minimizedProcessesMenuSelect,
                R.string.minimized_processes_menu_side, R.drawable.horizontal_align_right_24px,
                menuSides, BehaviorPageRules.defaultInstance.menuSideToIndex(MenuSide.fromStored(shell.appPrefs().minimizedProcessesMenuSide())),
                pos -> {
                    shell.appPrefs().setMinimizedProcessesMenuSide(BehaviorPageRules.defaultInstance.menuSideFromIndex(pos).storedValue());
                    if (shell.host != null) shell.host.refreshMinimizedProcessesUi();
                });
        String[] displayModes = {
                activity.getString(R.string.minimized_display_grouped),
                activity.getString(R.string.minimized_display_individual)
        };
        wireSelectRow(shell, activity, root, content, R.id.minimizedProcessesDisplaySelect,
                R.string.minimized_processes_display_mode, R.drawable.tab_inactive_24px,
                displayModes, BehaviorPageRules.defaultInstance.displayModeToIndex(DisplayMode.fromFlag(shell.appPrefs().minimizedProcessesIndividual())),
                pos -> {
                    shell.appPrefs().setMinimizedProcessesIndividual(BehaviorPageRules.defaultInstance.displayModeFromIndex(pos).asFlag());
                    if (shell.host != null) shell.host.refreshMinimizedProcessesUi();
                });
        String[] installInfoOptions = {
                activity.getString(R.string.install_info_when_differs),
                activity.getString(R.string.install_info_always),
                activity.getString(R.string.install_info_never)
        };
        String infoMode = InstallerConfig.getInstallInfoMode(activity);
        wireSelectRow(shell, activity, root, content, R.id.installInfoSelect, R.string.install_info_mode,
                R.drawable.apk_document_24px, installInfoOptions,
                BehaviorPageRules.defaultInstance.installInfoModeToIndex(InstallInfoMode.fromStored(infoMode)),
                pos -> {
                    InstallerConfig.setInstallInfoMode(activity,
                            BehaviorPageRules.defaultInstance.installInfoModeFromIndex(pos).storedValue());
                });

        // Search history limit: stacked row hosts the declared text field.
        MpFields.SettingsRow historyRow = inflateRow(shell, activity, root, content, R.id.searchHistoryLimitRow,
                R.string.search_history_limit, R.drawable.ic_history,
                R.layout.view_settings_row_stacked);
        if (historyRow != null) {
            View field = root.findViewById(R.id.searchHistoryLimitField);
            if (field != null) {
                field.setVisibility(View.VISIBLE);
                field.setLayoutParams(new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));
                shell.detachFromParent(field);
                historyRow.bottomContainer.addView(field);
            }
        }

        // Switch rows; the two navigation rows carry a collapsible info body.
        wireSwitchRow(shell, activity, root, content, R.id.hapticsEnabledRow, R.string.haptics_enabled,
                R.drawable.ic_tune_24, R.id.hapticsEnabled, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.hapticsSelectionRow, R.string.haptics_selection,
                R.drawable.baseline_select_all_24, R.id.hapticsSelection, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.hapticsActionsRow, R.string.haptics_actions,
                R.drawable.ic_flash_on_24px, R.id.hapticsActions, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.hapticsNavigationRow, R.string.haptics_navigation,
                R.drawable.ic_back, R.id.hapticsNavigation, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.hapticsCompletionRow, R.string.haptics_completion,
                R.drawable.baseline_check_circle_24, R.id.hapticsCompletion, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.backNavigatesFoldersRow, R.string.back_navigates_folders,
                R.drawable.ic_back, R.id.backNavigatesFoldersToggle, R.id.backNavigatesFoldersInfo,
                R.string.back_navigates_folders_summary);
        wireSwitchRow(shell, activity, root, content, R.id.independentWindowsRow, R.string.independent_windows,
                R.drawable.baseline_open_in_new_24, R.id.independentWindowsToggle,
                R.id.independentWindowsInfo, R.string.independent_windows_summary);
        wireSwitchRow(shell, activity, root, content, R.id.logToggleRow, R.string.enable_logs,
                R.drawable.baseline_text_snippet_24, R.id.logToggle, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.playerModeToggleRow, R.string.open_player_as_act,
                R.drawable.play_24px, R.id.playerModeToggle, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.askBookmarkTabRow, R.string.ask_bookmark_tab,
                R.drawable.baseline_bookmark_24, R.id.askBookmarkTabToggle, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.sidebarBookmarksRow, R.string.show_bookmarks_sidebar,
                R.drawable.ic_bookmarks, R.id.sidebarBookmarksToggle, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.sidebarBookmarkGroupsRow,
                R.string.include_bookmark_groups_sidebar,
                R.drawable.stacks_24px, R.id.sidebarBookmarkGroupsToggle, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.sidebarPluginsRow, R.string.show_plugin_groups_sidebar,
                R.drawable.tools_24px, R.id.sidebarPluginsToggle, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.sidebarHideHeadersRow, R.string.left_menu_hide_headers,
                R.drawable.visibility_off_24px, R.id.sidebarHideHeadersToggle, 0, 0);
        wireSwitchRow(shell, activity, root, content, R.id.rightMenuHideHeadersRow, R.string.right_menu_hide_headers,
                R.drawable.visibility_off_24px, R.id.rightMenuHideHeadersToggle, 0, 0);
    }

    /**
     * Attaches one behavior-page section include and restores its stable
     * root id. The header toggles the section and saves a fold bit: the bit
     * index is the section declaration order and a set bit means collapsed.
     * Returns null on re-bind, when the section holder is already attached.
     */
    @Nullable
    static MpFields.SettingsSection attachBehaviorSection(SettingsController shell, SettingsController.ViewFinder root, int sectionId,
                                                           int titleRes, int foldIndex) {
        View includeTag = root.findViewById(sectionId);
        if (includeTag == null
                || includeTag.getTag(R.id.mp_settings_section_holder) != null) return null;
        MpFields.SettingsSection section = MpFields.attachSection(
                includeTag, shell.activity.getString(titleRes));
        section.root.setId(sectionId);
        section.titleView.setTag("subsection_header");
        AppSettingsPrefsPort settings = shell.appPrefs();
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
    static MpFields.SettingsRow inflateRow(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, ViewGroup content, int rowId,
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
    static void wireSwitchRow(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, ViewGroup content, int rowId, int titleRes,
                               int iconRes, int switchId, int infoId, int infoTextRes) {
        MpFields.SettingsRow row = inflateRow(shell, activity, root, content, rowId, titleRes, iconRes,
                R.layout.view_settings_row);
        if (row == null) return;
        if (infoId != 0) SettingsDialogs.mpInfoBody(activity, row, infoId, infoTextRes);
        SettingsDialogs.mpSwitch(activity, row, switchId, titleRes);
    }

    /**
     * Wires one single-line select row. The value text shows the current
     * choice; the row click opens an options dialog whose pick callback
     * writes the pref and refreshes the value. The row root keeps the
     * stable select id, so findViewById keeps resolving.
     */
    static void wireSelectRow(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, ViewGroup content, int rowId, int titleRes,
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
            SettingsPrefDialogHelper.buildSingleChoiceDialog(activity,
                    activity.getString(titleRes), options, current[0], (d, which) -> {
                        current[0] = which;
                        onPick.accept(which);
                        row.valueView.setText(options[which]);
                        d.dismiss();
                    });
        });
    }

    /** Reparenting an inflated view requires leaving its XML parent first. */
    static void detachFromParent(View child) {
        if (child.getParent() instanceof ViewGroup parent) {
            parent.removeView(child);
        }
    }

    /**
     * Fold persistence for the Other page sections. Bit i follows the
     * section declaration order; a set bit means the section is expanded.
     */
}
