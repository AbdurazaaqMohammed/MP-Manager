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

/** Other page binding and bottom-bar card operations (pass 3). */
final class SettingsOtherPageOps {

    private SettingsOtherPageOps() {
    }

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
    static void attachOtherSections(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, AppSettingsPrefsPort settings) {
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

    static void bindOtherPage(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder settingsDialog, AppSettingsPrefsPort settings) {
        shell.attachOtherSections(settingsDialog, settings);
        // check for updates: switch row
        MpFields.SettingsRow updatesRow = SettingsDialogs.mpRow(activity, settingsDialog, R.id.checkUpdatesRow,
                R.string.check_for_updates, R.drawable.baseline_refresh_24);
        CompoundButton updateSwitch = SettingsDialogs.mpSwitch(activity, updatesRow, R.id.checkUpdatesToggle,
                R.string.check_for_updates);
        // check now: chevron row; the card keeps the stable id, the click,
        // and the update-switch visibility contract.
        MpFields.SettingsRow checkNowRow = SettingsDialogs.mpRow(activity, settingsDialog, R.id.checkUpdateNowRow,
                R.string.check_update_now, R.drawable.cloud_download_24px);
        checkNowRow.tailGroup.addView(SettingsDialogs.mpChevron(checkNowRow.root));
        View checkUpdateNow = settingsDialog.findViewById(R.id.checkUpdateNow);
        boolean checkForUpdates = shell.isCheckForUpdates();
        updateSwitch.setChecked(checkForUpdates);
        updateSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            shell.setCheckForUpdates(isChecked);
            checkUpdateNow.setVisibility(isChecked ? View.GONE : View.VISIBLE);
        });
        checkUpdateNow.setVisibility(checkForUpdates ? View.GONE : View.VISIBLE);
        checkUpdateNow.setOnClickListener(v1 -> UpdateUtil.checkForUpdates(true, activity));

        // The auto backup row stays unmigrated: an instrumented test asserts
        // its summary id, text, and color role directly.
        CompoundButton autoBackupSwitch = settingsDialog.findViewById(R.id.autoBackupSettingsSwitch);
        shell.autoBackupPathText = settingsDialog.findViewById(R.id.autoBackupPathText);
        shell.updateAutoBackupPathText();
        if (autoBackupSwitch != null) {
            autoBackupSwitch.setOnCheckedChangeListener(null);
            autoBackupSwitch.setChecked(SettingsAutoBackupManager.isAutoBackupEnabled(activity));
            autoBackupSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                    SettingsAutoBackupManager.setAutoBackupEnabled(activity, isChecked));
        }

        // show extra SO editor columns: switch row with a static summary
        MpFields.SettingsRow soEditorRow = SettingsDialogs.mpRow(activity, settingsDialog, R.id.soEditorShowExtraRow,
                R.string.so_editor_show_extra, R.drawable.ic_tune_24);
        SettingsDialogs.mpStaticBody(activity, soEditorRow, R.string.so_editor_show_extra_summary,
                R.id.soEditorShowExtraSummary);
        CompoundButton soEditorExtraSwitch = SettingsDialogs.mpSwitch(activity, soEditorRow,
                R.id.soEditorShowExtraSwitch, R.string.so_editor_show_extra);
        soEditorExtraSwitch.setOnCheckedChangeListener(null);
        soEditorExtraSwitch.setChecked(settings.soEditorShowExtra());
        soEditorExtraSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
                settings.setSoEditorShowExtra(isChecked));

        // cloud backup now: chevron row with a static summary
        MpFields.SettingsRow cloudBackupRow = SettingsDialogs.mpRow(activity, settingsDialog, R.id.btn_cloud_backup_now,
                R.string.cloud_backup_now, R.drawable.cloud_upload_24px);
        SettingsDialogs.mpStaticBody(activity, cloudBackupRow, R.string.cloud_backup_now_summary,
                R.id.cloudBackupNowSummary);
        cloudBackupRow.tailGroup.addView(SettingsDialogs.mpChevron(cloudBackupRow.root));
        cloudBackupRow.root.setOnClickListener(v -> shell.performCloudBackupNow(v));

        // export settings: chevron row
        MpFields.SettingsRow exportRow = SettingsDialogs.mpRow(activity, settingsDialog, R.id.btn_export_settings,
                R.string.export_settings, R.drawable.baseline_share_24);
        exportRow.tailGroup.addView(SettingsDialogs.mpChevron(exportRow.root));
        exportRow.root.setOnClickListener(v -> shell.performExportSettings());

        // import settings: chevron row
        MpFields.SettingsRow importRow = SettingsDialogs.mpRow(activity, settingsDialog, R.id.btn_import_settings,
                R.string.import_settings, R.drawable.cloud_download_24px);
        importRow.tailGroup.addView(SettingsDialogs.mpChevron(importRow.root));
        importRow.root.setOnClickListener(v -> shell.performImportSettings());

        shell.setupBottomAndSelectionBarSettings(settingsDialog);
        shell.setupClearCache(settingsDialog);

        // about: chevron row
        MpFields.SettingsRow aboutRow = SettingsDialogs.mpRow(activity, settingsDialog, R.id.about,
                R.string.about, R.drawable.baseline_info_24);
        aboutRow.tailGroup.addView(SettingsDialogs.mpChevron(aboutRow.root));
        aboutRow.root.setOnClickListener(v -> new UIHelper(activity).showAboutDialog());
        shell.setupPacksSection(settingsDialog);
        shell.setupPluginSettings(settingsDialog, settings);
    }

    static void setupBottomAndSelectionBarSettings(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
        Runnable onHostRefresh = () -> {
            if (shell.host != null) shell.host.refreshBottomBar();
        };

        Runnable refreshNormal = shell.bindConfigurableBarCard(
                root,
                BarScope.NORMAL,
                R.id.bottomBarButtonsContainer,
                R.id.btnAddBottomBarButton,
                R.id.btnResetBottomBarButtons,
                R.string.bottom_bar_reset_confirm,
                onHostRefresh
        );

        Runnable refreshSelection = shell.bindConfigurableBarCard(
                root,
                BarScope.SELECTION,
                R.id.selectionBarButtonsContainer,
                R.id.btnAddSelectionBarButton,
                R.id.btnResetSelectionBarButtons,
                R.string.selection_bar_reset_confirm,
                onHostRefresh
        );

        Runnable refreshOverflow = shell.setupOverflowModeSettings(root, onHostRefresh);

        shell.refreshBottomBarsUi = () -> {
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

    static Runnable bindConfigurableBarCard(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, BarScope scope,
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
            var items = UiPortsPrefs.bottomBarItems().load(scope == BarScope.SELECTION);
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

                shell.setRowControlActive(up, BarCardRules.defaultInstance.canMoveUp(index));
                shell.setRowControlActive(down, BarCardRules.defaultInstance.canMoveDown(index, items.size()));
                shell.setRowControlActive(remove, items.size() > 1);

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
                                UiPortsPrefs.bottomBarItems().save(scope == BarScope.SELECTION, updated);
                                applyChange.run();
                            },
                            applyChange
                    );
                });
                up.setOnClickListener(v -> {
                    if (index > 0) shell.moveBarButton(scope, items, index, -1, applyChange);
                });
                down.setOnClickListener(v -> {
                    if (index < items.size() - 1) shell.moveBarButton(scope, items, index, 1, applyChange);
                });
                remove.setOnClickListener(v -> {
                    if (items.size() <= 1) {
                        MpFeedback.show(activity, activity.getString(R.string.bottom_bar_min_buttons), null);
                        return;
                    }
                    var updated = new ArrayList<>(items);
                    updated.remove(index);
                    UiPortsPrefs.bottomBarItems().save(scope == BarScope.SELECTION, updated);
                    applyChange.run();
                });
                container.addView(row);
            }
            if (addButton != null) {
                addButton.setEnabled(items.size() < shell.appPrefs().bottomBarMaxButtons());
            }
            if (resetButton != null) {
                boolean hasCustomShortcuts = scope == BarScope.NORMAL
                        ? UiPortsPrefs.bottomBarShortcuts().hasAnyCustom()
                        : UiPortsPrefs.bottomBarShortcuts().hasAnyCustomSelection();
                resetButton.setEnabled(!UiPortsPrefs.bottomBarItems().isDefault(scope == BarScope.SELECTION, items) || hasCustomShortcuts);
            }
        };

        if (addButton != null) {
            addButton.setOnClickListener(v -> {
                var items = UiPortsPrefs.bottomBarItems().load(scope == BarScope.SELECTION);
                if (items.size() >= shell.appPrefs().bottomBarMaxButtons()) {
                    MpFeedback.show(activity, activity.getString(R.string.bottom_bar_max_reached), null);
                    return;
                }
                Set<String> unavailable = new HashSet<>();
                for (var item : items) unavailable.add(item.rawValue());
                BottomBarButtonPickerDialog.showAdd(activity, scope, unavailable, picked -> {
                    var updated = new ArrayList<>(items);
                    updated.add(picked);
                    UiPortsPrefs.bottomBarItems().save(scope == BarScope.SELECTION, updated);
                    applyChange.run();
                });
            });
        }

        if (resetButton != null) {
            resetButton.setOnClickListener(v -> {
                DialogUtil.showStyled(BaseDialog.builder(activity)
                        .setTitle(R.string.bottom_bar_reset)
                        .setMessage(resetConfirmRes)
                        .setPositiveButton(R.string.reset, (dialog, which) -> {
                            UiPortsPrefs.bottomBarItems().reset(scope == BarScope.SELECTION);
                            applyChange.run();
                        })
                        .setNegativeButton(android.R.string.cancel, null));
            });
        }

        refresh[0].run();
        return refresh[0];
    }

    static Runnable setupOverflowModeSettings(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, Runnable onHostRefresh) {
        RadioGroup group = root.findViewById(R.id.bottomBarOverflowGroup);
        if (group == null) return null;

        final boolean[] programmatic = {false};
        Runnable syncSelection = () -> {
            programmatic[0] = true;
            OverflowMode mode = OverflowMode.fromStored(shell.appPrefs().bottomBarOverflowMode());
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
            String mode = "scroll";
            if (checkedId == R.id.overflowModeTwoRows) mode = "two_rows";
            else if (checkedId == R.id.overflowModeShrink) mode = "shrink";
            shell.appPrefs().setBottomBarOverflowMode(mode);
            if (onHostRefresh != null) onHostRefresh.run();
        });
        return syncSelection;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void moveBarButton(SettingsController shell, BaseActivity activity, BarScope scope, List items, int index, int delta,
                               Runnable applyChange) {
        int target = index + delta;
        if (target < 0 || target >= items.size()) return;
        List updated = new ArrayList(items);
        Object moved = updated.get(index);
        updated.set(index, updated.get(target));
        updated.set(target, moved);
        UiPortsPrefs.bottomBarItems().save(scope == BarScope.SELECTION, updated);
        if (applyChange != null) applyChange.run();
    }

    static void setRowControlActive(SettingsController shell, BaseActivity activity, View view, boolean active) {
        if (view == null) return;
        // Keep the control clickable so a tap at a boundary never falls through
        // to the row's "replace action" handler; listeners guard the bounds.
        view.setAlpha(active ? 1f : 0.38f);
    }

    static void persist(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
        shell.saveSuCommand(root);
        // The date format row writes the pref at pick time, so no flush here.
        shell.saveSearchHistoryLimit(root);
        shell.refreshFileLists();
    }

    static boolean isLogEnabled(SettingsController shell, BaseActivity activity) {
        if (shell.host != null) return shell.host.isLogEnabled();
        return shell.appPrefs().getBoolean("logEnabled", false);
    }

    static void setLogEnabled(SettingsController shell, BaseActivity activity, boolean enabled) {
        if (shell.host != null) {
            shell.host.setLogEnabled(enabled);
            return;
        }
        shell.appPrefs().putBoolean("logEnabled", enabled);
    }

    static boolean isCheckForUpdates(SettingsController shell, BaseActivity activity) {
        if (shell.host != null) return shell.host.isCheckForUpdates();
        return shell.appPrefs().getBoolean("checkForUpdates", true);
    }

    static void setCheckForUpdates(SettingsController shell, BaseActivity activity, boolean enabled) {
        if (shell.host != null) {
            shell.host.setCheckForUpdates(enabled);
            return;
        }
        shell.appPrefs().putBoolean("checkForUpdates", enabled);
    }

    static String homeDirPath(SettingsController shell, BaseActivity activity, int pane) {
        if (shell.host != null) {
            File dir = pane == 1 ? shell.host.getHomeDir1() : shell.host.getHomeDir2();
            return dir != null ? dir.getPath() : "";
        }
        String key = pane == 1 ? "home1" : "home2";
        String path = shell.appPrefs().getString(key, null);
        return TextUtils.isEmpty(path) ? Environment.getExternalStorageDirectory().getPath() : path;
    }

    static void showRebootDialog(SettingsController shell, BaseActivity activity) {
        if (!PrivilegeManager.Root.isRootMode(activity)) {
            MpFeedback.show(activity, activity.getString(R.string.root_mode_is_disabled), null);
            return;
        }

        String[] options = {activity.getString(R.string.reboot), activity.getString(R.string.reboot_recovery), activity.getString(R.string.reboot_bootloader), activity.getString(R.string.power_off)};

        SettingsPrefDialogHelper.buildItemsDialog(activity,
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
                        SettingsPrefDialogHelper.buildConfirmDialog(
                                activity, options[which], message,
                                activity.getString(R.string.confirm), doReboot);
                    }
                });
    }

}
