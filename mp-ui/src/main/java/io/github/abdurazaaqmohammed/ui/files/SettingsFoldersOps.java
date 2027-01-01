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

/** Folder settings operations (fold sections, dir pickers, file-ops). */
final class SettingsFoldersOps {

    private SettingsFoldersOps() {
    }

    static void saveDateFormat(SettingsController shell, String pattern) {
        try {
            if (pattern == null) return;
            pattern = pattern.trim();
            if (pattern.isEmpty()) return;
            new SimpleDateFormat(pattern, Locale.getDefault());
            shell.appPrefs().setDatePattern(pattern);
        } catch (Exception ignored) {
        }
    }

    static void saveSearchHistoryLimit(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
        try {
            EditText et = root.findViewById(R.id.searchHistoryLimitEt);
            if (et == null || et.getText() == null) return;
            String s = et.getText().toString().trim();
            if (s.isEmpty()) return;
            int v = Integer.parseInt(s);
            if (v < 5) v = 5;
            if (v > 500) v = 500;
            shell.appPrefs().setSearchHistoryLimit(v);
        } catch (Exception ignored) {
        }
    }

    /** Fold bitset for the files page sections: bit set = folded. */
    private static final String FILES_FOLD_KEY = "settings_fold_files";

    /**
     * Attaches one files-page section include, restores the stable section
     * id, and wires the header fold toggle to the page fold bitset. The
     * section index is the declaration order: 0 folders, 1 file operations.
     */
    static MpFields.SettingsSection attachFilesSection(SettingsController shell, SettingsController.ViewFinder root, int sectionId,
                                                        int titleRes, int index,
                                                        AppSettingsPrefsPort settings) {
        MpFields.SettingsSection section = MpFields.attachSection(
                root.findViewById(sectionId), shell.activity.getString(titleRes));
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

    /** Fold bitset for the root page sections: bit set = folded. */
    private static final String ROOT_FOLD_KEY = "settings_fold_root";

    /**
     * Attaches one root-page section include, restores the stable section
     * id, and wires the header fold toggle to the page fold bitset. The
     * section index is the declaration order: 0 root, 1 dead man protection.
     */
    static MpFields.SettingsSection attachRootSection(SettingsController shell, SettingsController.ViewFinder root, int sectionId,
                                                       int titleRes, int index,
                                                       AppSettingsPrefsPort settings) {
        MpFields.SettingsSection section = MpFields.attachSection(
                root.findViewById(sectionId), shell.activity.getString(titleRes));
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

    static void setupFolderSettings(SettingsController shell, BaseActivity activity, MpFields.SettingsSection section, AppSettingsPrefsPort settings) {
        // Startup panes keep the stacked form: the wide dropdown carries
        // the pick-folder action button, so folder picking keeps working.
        MpFields.SettingsRow startupRow1 = SettingsDialogs.newStackedRow(activity, section, R.id.startupSelect1,
                R.string.startup_pane_1, R.drawable.baseline_home_24);
        MpFields.SettingsRow startupRow2 = SettingsDialogs.newStackedRow(activity, section, R.id.startupSelect2,
                R.string.startup_pane_2, R.drawable.baseline_home_24);
        MpFields.ActionSelect startupSelect1 = SettingsDialogs.mpBottomActionSelect(activity, 
                startupRow1, R.string.pick_folder);
        MpFields.ActionSelect startupSelect2 = SettingsDialogs.mpBottomActionSelect(activity, 
                startupRow2, R.string.pick_folder);
        AutoCompleteTextView startup1 = startupSelect1.input;
        AutoCompleteTextView startup2 = startupSelect2.input;
        // Popup geometry depends on laid-out widths: set it on every layout.
        startup1.getViewTreeObserver().addOnGlobalLayoutListener(
                () -> alignStartupDropdownPopup(shell, activity, startupSelect1));
        startup2.getViewTreeObserver().addOnGlobalLayoutListener(
                () -> alignStartupDropdownPopup(shell, activity, startupSelect2));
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
        refreshStartupOptions(shell, activity, startup1, 1);
        refreshStartupOptions(shell, activity, startup2, 2);
        startup1.setOnItemClickListener((p, v, pos, id) ->
                settings.setStartupMode(true, FontFolderSettingsRules.defaultInstance.startupModeFromIndex(pos)));
        startup2.setOnItemClickListener((p, v, pos, id) ->
                settings.setStartupMode(false, FontFolderSettingsRules.defaultInstance.startupModeFromIndex(pos)));

        startupSelect1.actionButton.setOnClickListener(v ->
                pickDirInto(shell, activity, null, "settings_home_1", chosen -> {
                    settings.setHomeDir(true, chosen);
                    if (shell.host != null) shell.host.setHomeDir1(new File(chosen));
                    refreshStartupOptions(shell, activity, startup1, 1);
                }));
        startupSelect2.actionButton.setOnClickListener(v ->
                pickDirInto(shell, activity, null, "settings_home_2", chosen -> {
                    settings.setHomeDir(false, chosen);
                    if (shell.host != null) shell.host.setHomeDir2(new File(chosen));
                    refreshStartupOptions(shell, activity, startup2, 2);
                }));
        MpFields.SettingsRow appPathRow = SettingsDialogs.newRow(activity, section, R.id.pickAppPathBtn,
                R.string.app_path_dir, R.drawable.folder_24px);
        TextView appPathTv = SettingsDialogs.mpPathText(appPathRow, R.id.appPathTv);
        appPathTv.setText(settings.appPathDir(settings.defaultAppDir()));
        appPathRow.tailGroup.addView(SettingsDialogs.mpChevron(appPathRow.root));
        appPathRow.root.setOnClickListener(v ->
                pickDirInto(shell, activity, appPathTv, "settings_app_path", chosen -> {
                    settings.setAppPathDir(chosen);
                    shell.updateAutoBackupPathText();
                    SettingsAutoBackupManager.onAppPathDirChanged(activity);
                }));

        MpFields.SettingsRow apkExtractRow = SettingsDialogs.newRow(activity, section, R.id.pickApkExtractPathBtn,
                R.string.apk_extract_dir, R.drawable.apk_document_24px);
        TextView apkExtractPathTv = SettingsDialogs.mpPathText(apkExtractRow, R.id.apkExtractPathTv);
        apkExtractPathTv.setText(settings.apkExtractDir(settings.defaultApkExtractDir()));
        apkExtractRow.tailGroup.addView(SettingsDialogs.mpChevron(apkExtractRow.root));
        apkExtractRow.root.setOnClickListener(v ->
                pickDirInto(shell, activity, apkExtractPathTv, "settings_apk_extract", chosen -> {
                    settings.setApkExtractDir(chosen);
                }));

        MpFields.SettingsRow logsRow = SettingsDialogs.newRow(activity, section, R.id.pickLogsPathBtn,
                R.string.logs_dir, R.drawable.baseline_text_snippet_24);
        TextView logsPathTv = SettingsDialogs.mpPathText(logsRow, R.id.logsPathTv);
        logsPathTv.setText(settings.logsDir(new File(
                settings.appPathDir(settings.defaultAppDir()), "logs").getPath()));
        logsRow.tailGroup.addView(SettingsDialogs.mpChevron(logsRow.root));
        logsRow.root.setOnClickListener(v ->
                pickDirInto(shell, activity, logsPathTv, "settings_logs_dir", chosen -> {
                    settings.setLogsDir(chosen);
                }));

        MpFields.SettingsRow recycleBinRow = SettingsDialogs.newRow(activity, section, R.id.pickRecycleBinBtn,
                R.string.recycle_bin_location, R.drawable.ic_dustbin);
        TextView recycleBinPathTv = SettingsDialogs.mpPathText(recycleBinRow, R.id.recycleBinPathTv);
        recycleBinRow.tailGroup.addView(SettingsDialogs.mpChevron(recycleBinRow.root));
        recycleBinPathTv.setText(RecycleBin.binDir(activity).getPath());
        recycleBinRow.root.setOnClickListener(v ->
                pickDirInto(shell, activity, recycleBinPathTv, "settings_recycle_bin", chosen -> {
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
    static void alignStartupDropdownPopup(SettingsController shell, BaseActivity activity, MpFields.ActionSelect select) {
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
    static void refreshStartupOptions(SettingsController shell, BaseActivity activity, AutoCompleteTextView tv, int pane) {
        List<String> options = new ArrayList<>();
        options.add(shell.homeDirPath(pane));
        options.add(activity.getString(R.string.opt_last_opened));
        tv.setAdapter(SettingsAppearanceOps.dropdownAdapter(shell, activity, options));
        // Displayed value only: shorten the primary storage prefix to ~.
        // The dropdown menu lists the full real path from the adapter.
        // Popup geometry (alignment + width) comes from
        // alignStartupDropdownPopup, wired where the field is created.
        String shown = "last".equals(shell.appPrefs().startupMode(pane == 1))
                ? options.get(1) : UIHelper.shortenHome(options.get(0));
        tv.setText(shown, false);
    }

    public interface DirPicked {
        void onPicked(String path);
    }

    static void pickDirInto(SettingsController shell, BaseActivity activity, TextView label, String preferenceKey, DirPicked cb) {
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

    static void setupFileOpsSettings(SettingsController shell, BaseActivity activity, MpFields.SettingsSection section, AppSettingsPrefsPort settings) {
        MpFields.SettingsRow backupRow = SettingsDialogs.newRow(activity, section, 0,
                R.string.gen_backup, R.drawable.save_24px);
        MaterialSwitch backupSwitch = SettingsDialogs.mpSwitch(activity, backupRow, R.id.backupSwitch, R.string.gen_backup);
        backupSwitch.setChecked(settings.genBackup());
        backupSwitch.setOnCheckedChangeListener((v, checked) ->
                settings.setGenBackup(checked));

        // Sits right under the .bak-backup switch: the restore dialog is the
        // companion behavior for editor .bak files (moved from the behavior
        // page; same id and pref key, so behavior is unchanged).
        MpFields.SettingsRow restoreRow = SettingsDialogs.newRow(activity, section, 0,
                R.string.show_restore_dialog, R.drawable.undo_24px);
        MaterialSwitch showRestoreDialogToggle = SettingsDialogs.mpSwitch(activity, restoreRow,
                R.id.showRestoreDialogToggle, R.string.show_restore_dialog);
        SettingsDialogs.mpInfoBody(activity, restoreRow, R.id.showRestoreDialogInfo, R.string.show_restore_dialog_desc);
        showRestoreDialogToggle.setChecked(settings.showRestoreDialog());
        showRestoreDialogToggle.setOnCheckedChangeListener((v, checked) ->
                settings.setShowRestoreDialog(checked));

        MpFields.SettingsRow deferredRow = SettingsDialogs.newRow(activity, section, 0,
                R.string.deferred_archive_save, R.drawable.archive_24px);
        MaterialSwitch deferredArchiveSaveToggle = SettingsDialogs.mpSwitch(activity, deferredRow,
                R.id.deferredArchiveSaveToggle, R.string.deferred_archive_save);
        SettingsDialogs.mpStaticBody(activity, deferredRow, R.string.deferred_archive_save_desc);
        deferredArchiveSaveToggle.setChecked(settings.deferredArchiveSave());
        deferredArchiveSaveToggle.setOnCheckedChangeListener((v, checked) -> {
            settings.setDeferredArchiveSave(checked);
            if (shell.host == activity) {
                shell.host.updateArchiveSaveButtons();
            }
        });

        MpFields.SettingsRow confirmDeleteRow = SettingsDialogs.newRow(activity, section, 0,
                R.string.confirm_delete_dialog, R.drawable.baseline_delete_24);
        MaterialSwitch confirmDeleteToggle = SettingsDialogs.mpSwitch(activity, confirmDeleteRow,
                R.id.confirmDeleteToggle, R.string.confirm_delete_dialog);
        SettingsDialogs.mpInfoBody(activity, confirmDeleteRow, R.id.confirmDeleteDialogInfo, R.string.confirm_delete_dialog_desc);
        confirmDeleteToggle.setChecked(settings.confirmDelete());
        confirmDeleteToggle.setOnCheckedChangeListener((v, checked) ->
                settings.setConfirmDelete(checked));

        MpFields.SettingsSelectRow binModeRow = SettingsDialogs.newSelectRow(activity, section, R.id.recycleBinModeSelect,
                R.string.recycle_bin, R.drawable.ic_dustbin);
        CharSequence[] binModes = {activity.getString(R.string.ask),
                activity.getString(R.string.always), activity.getString(R.string.never)};
        String savedBinMode = RecycleBin.mode(activity);
        int binModeIdx = RecycleBin.MODE_ALWAYS.equals(savedBinMode) ? 1
                : RecycleBin.MODE_NEVER.equals(savedBinMode) ? 2 : 0;
        shell.wireSingleSelect(activity, binModeRow, binModes, binModeIdx,
                pos -> RecycleBin.setMode(activity, pos == 1 ? RecycleBin.MODE_ALWAYS
                        : pos == 2 ? RecycleBin.MODE_NEVER : RecycleBin.MODE_ASK));

        MpFields.SettingsSelectRow retentionRow = SettingsDialogs.newSelectRow(activity, section, R.id.recycleBinRetentionSelect,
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
        shell.wireSingleSelect(activity, retentionRow, retentionLabels, selected,
                pos -> RecycleBin.setRetentionDays(activity, retentionChoices[pos]));

        MpFields.SettingsRow floatingRow = SettingsDialogs.newRow(activity, section, 0,
                R.string.recycle_bin_floating, R.drawable.tab_inactive_24px);
        SettingsDialogs.mpStaticBody(activity, floatingRow, R.string.recycle_bin_floating_desc);
        MaterialSwitch recycleBinFloatingToggle = SettingsDialogs.mpSwitch(activity, floatingRow,
                R.id.recycleBinFloatingToggle, R.string.recycle_bin_floating);
        recycleBinFloatingToggle.setChecked(RecycleBin.isFloating(activity));
        recycleBinFloatingToggle.setOnCheckedChangeListener((v, checked) ->
                RecycleBin.setFloating(activity, checked));

        MpFields.SettingsSelectRow conflictRow = SettingsDialogs.newSelectRow(activity, section, R.id.conflictNamingStyleSelect,
                R.string.conflict_naming_style, R.drawable.baseline_drive_file_rename_outline_24);
        CharSequence[] conflictNamingLabels = {activity.getString(R.string.conflict_naming_underscore),
                activity.getString(R.string.conflict_naming_paren),
                activity.getString(R.string.conflict_naming_timestamp)};
        String savedNaming = settings.conflictNamingStyle();
        int namingIdx = "paren".equals(savedNaming) ? 1
                : "timestamp".equals(savedNaming) ? 2 : 0;
        shell.wireSingleSelect(activity, conflictRow, conflictNamingLabels, namingIdx,
                pos -> settings.setConflictNamingStyle(
                        pos == 1 ? "paren"
                                : pos == 2 ? "timestamp"
                                : "underscore"));

        MpFields.SettingsRow preserveRow = SettingsDialogs.newRow(activity, section, 0,
                R.string.preserve_mtime, R.drawable.ic_calendar_today_24);
        MaterialSwitch preserveSwitch = SettingsDialogs.mpSwitch(activity, preserveRow,
                R.id.preserveSwitch, R.string.preserve_mtime);
        preserveSwitch.setChecked(settings.preserveMtime());
        preserveSwitch.setOnCheckedChangeListener((v, checked) ->
                settings.setPreserveMtime(checked));

        MpFields.SettingsRow customizeRow = SettingsDialogs.newRow(activity, section, R.id.customizeMenuBtn,
                R.string.customize_file_menu, R.drawable.baseline_menu_24);
        customizeRow.tailGroup.addView(SettingsDialogs.mpChevron(customizeRow.root));
        customizeRow.root.setOnClickListener(v -> FileMenuCustomizer.show(activity));

        MpFields.SettingsRow twoColumnRow = SettingsDialogs.newRow(activity, section, 0,
                R.string.two_column_file_menu, R.drawable.ic_grid);
        MaterialSwitch fileMenuTwoColumnSwitch = SettingsDialogs.mpSwitch(activity, twoColumnRow,
                R.id.fileMenuTwoColumnSwitch, R.string.two_column_file_menu);
        fileMenuTwoColumnSwitch.setChecked(FileMenuOrder.isTwoColumn(activity));
        fileMenuTwoColumnSwitch.setOnCheckedChangeListener((v, checked) ->
                FileMenuOrder.setTwoColumn(activity, checked));

        MpFields.SettingsRow permsRow = SettingsDialogs.newRow(activity, section, 0,
                R.string.show_file_permissions, R.drawable.lock_24px);
        MaterialSwitch filePermsSwitch = SettingsDialogs.mpSwitch(activity, permsRow,
                R.id.filePermsSwitch, R.string.show_file_permissions);
        filePermsSwitch.setChecked(settings.showFilePermissions());
        filePermsSwitch.setOnCheckedChangeListener((v, checked) -> {
            settings.setShowFilePermissions(checked);
            shell.refreshFileLists();
        });

        MpFields.SettingsRow iconTapRow = SettingsDialogs.newRow(activity, section, 0,
                R.string.icon_tap_toggles_selection, R.drawable.baseline_select_all_24);
        MaterialSwitch iconTapToggle = SettingsDialogs.mpSwitch(activity, iconTapRow,
                R.id.iconTapToggle, R.string.icon_tap_toggles_selection);
        iconTapToggle.setChecked(settings.iconTapTogglesSelection());
        iconTapToggle.setOnCheckedChangeListener((v, checked) ->
                settings.setIconTapTogglesSelection(checked));

        MpFields.SettingsSelectRow compressRow = SettingsDialogs.newSelectRow(activity, section, R.id.compressLevelSelect,
                R.string.compression_level, R.drawable.baseline_compress_24);
        List<String> levels = new ArrayList<>();
        for (CompressionLevel cl : CompressionLevel.values()) {
            levels.add(cl.name());
        }
        CharSequence[] labels = new CharSequence[levels.size()];
        for (int i = 0; i < levels.size(); i++) {
            labels[i] = CompressionLevelLabels.label(activity, levels.get(i));
        }
        String storedLevel = settings.compressLevel(CompressionLevel.NO_COMPRESSION.name());
        int storedIndex = levels.indexOf(storedLevel);
        shell.wireSingleSelect(activity, compressRow, labels,
                storedIndex >= 0 ? storedIndex
                        : levels.indexOf(CompressionLevel.NO_COMPRESSION.name()),
                pos -> settings.setCompressLevel(levels.get(pos)));
    }

}
