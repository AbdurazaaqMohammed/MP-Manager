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

/** Language page operations for the settings screen. */
final class SettingsLanguagePageOps {

    private SettingsLanguagePageOps() {
    }

    static void setupLanguageSettings(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
        String[] langTags = {"", "ar", "en", "es", "fa", "id", "ru", "th", "tr", "vi", "zh-CN",
                "de", "fr", "it", "pt", "ja", "ko", "hi", "uk"};
        String[] langLabels = {activity.getString(R.string.language_system), "العربية", "English",
                "Español", "فارسی", "Bahasa Indonesia", "Русский", "ภาษาไทย", "Türkçe",
                "Tiếng Việt", "中文 (简体)", "Deutsch", "Français", "Italiano", "Português",
                "日本語", "한국어", "हिन्दी", "Українська"};
        String current = AppCompatDelegate.getApplicationLocales().toLanguageTags();
        int selected = matchLocaleTagIndex(langTags, current);
        MpFields.SettingsSelectRow languageRow = shell.selectRowOf(root, R.id.languageSelect);
        if (languageRow != null) {
            CharSequence[] options = Arrays.copyOf(langLabels, langLabels.length + 1);
            options[langLabels.length] = activity.getString(R.string.language_pack_import);
            int[] currentIndex = {selected >= 0 ? selected : 0};
            languageRow.valueView.setText(langLabels[currentIndex[0]]);
            languageRow.root.setOnClickListener(v -> {
                SettingsPrefDialogHelper.buildSingleChoiceDialog(activity,
                        languageRow.title.getText(), options, currentIndex[0], (d, which) -> {
                            if (which == langLabels.length) {
                                pickLanguagePack(shell, activity, root);
                            } else {
                                currentIndex[0] = which;
                                languageRow.valueView.setText(langLabels[which]);
                                handleLanguageTagChoice(shell, activity, langTags[which]);
                            }
                            d.dismiss();
                        });
            });
        }
        updateImportedPackControls(shell, activity, root);
        View removePackBtn = root.findViewById(R.id.removeLanguagePackBtn);
        if (removePackBtn != null) {
            removePackBtn.setOnClickListener(v -> confirmRemoveImportedPack(shell, activity, root));
        }
    }

    /** Applies the picked language tag, downloading its pack when missing. */
    static void handleLanguageTagChoice(SettingsController shell, BaseActivity activity, String targetTag) {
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
            downloadLanguagePackAndApply(shell, activity, targetTag, packTag);
            return;
        }
        applyLanguageChoice(shell, activity, targetTag, false);
    }

    static void updateImportedPackControls(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
        View removePackBtn = root.findViewById(R.id.removeLanguagePackBtn);
        if (removePackBtn == null) return;
        String activeTag = LanguagePacks.activeTag(activity);
        boolean hasCustom = LanguagePacks.customPackForTag(activity, activeTag) != null;
        removePackBtn.setVisibility(hasCustom ? View.VISIBLE : View.GONE);
    }

    static void pickLanguagePack(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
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
            importLanguagePack(shell, activity, new File(files[0]), root);
        });
        picker.show();
    }

    static void importLanguagePack(SettingsController shell, BaseActivity activity, File file, SettingsController.ViewFinder root) {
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
                updateImportedPackControls(shell, activity, root);
                MpFeedback.show(activity, activity.getString(
                        R.string.language_pack_import_success, imported), null);
                if (LanguagePacks.generation() != generationBefore
                        && !activity.isFinishing() && !activity.isDestroyed()) {
                    activity.recreate();
                }
            });
        });
    }

    static void confirmRemoveImportedPack(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root) {
        String activeTag = LanguagePacks.activeTag(activity);
        String packName = LanguagePacks.customPackForTag(activity, activeTag);
        if (packName == null) return;
        DialogUtil.showStyled(BaseDialog.builder(activity)
                .setTitle(R.string.language_pack_remove_imported)
                .setMessage(R.string.language_pack_remove_imported_confirm)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    int generationBefore = LanguagePacks.generation();
                    AppExecutors.io().execute(() -> {
                        LanguagePacks.removeCustomPack(activity.getApplicationContext(), packName);
                        AppExecutors.runOnUiIfAlive(activity, () -> {
                            updateImportedPackControls(shell, activity, root);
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
    }

    static void downloadLanguagePackAndApply(SettingsController shell, BaseActivity activity, String targetTag, String packTag) {
        var progress = BaseDialog.builder(activity)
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
                applyLanguageChoice(shell, activity, targetTag, true);
            } else {
                MpFeedback.show(activity, activity.getString(R.string.language_pack_download_failed), null);
            }
        });
    }

    static void applyLanguageChoice(SettingsController shell, BaseActivity activity, String targetTag, boolean forceRecreate) {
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
            Intent mainIntent = new Intent(activity, shell.host.mainActivityClass())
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
}
