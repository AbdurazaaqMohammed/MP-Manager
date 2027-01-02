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

/** Pane highlight and font settings operations. */
final class SettingsPaneFontOps {

    private SettingsPaneFontOps() {
    }

    static void setupPaneHighlightSettings(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, AppSettingsPrefsPort settings) {
        String[] values = {"none", "background", "underline", "border", "background_underline"};
        String[] labels = {
                activity.getString(R.string.highlight_none),
                activity.getString(R.string.highlight_background),
                activity.getString(R.string.highlight_underline),
                activity.getString(R.string.highlight_border),
                activity.getString(R.string.highlight_background_underline)};
        MpFields.SettingsSelectRow highlightRow = shell.selectRowOf(root, R.id.paneHighlightSelect);
        if (highlightRow != null) {
            String current = settings.getString(PaneHighlightView.PREF_KEY, PaneHighlightView.DEFAULT_STYLE);
            int selected = 0;
            for (int i = 0; i < values.length; i++) {
                if (values[i].equals(current)) {
                    selected = i;
                    break;
                }
            }
            shell.wireGeneralSelect(highlightRow, labels, selected, which -> {
                settings.setPaneHighlightStyle(values[which]);
                if (shell.host != null) shell.host.reloadPaneHighlight();
            });
        }

        MaterialSwitch animateSwitch = root.findViewById(R.id.paneHighlightAnimateSwitch);
        animateSwitch.setChecked(settings.paneHighlightAnimate());
        animateSwitch.setOnCheckedChangeListener((v, checked) -> {
            settings.setPaneHighlightAnimate(checked);
            if (shell.host != null) shell.host.reloadPaneHighlight();
        });

        MaterialSwitch tightFontSwitch = root.findViewById(R.id.smallerFontTightButtonsSwitch);
        if (tightFontSwitch != null) {
            tightFontSwitch.setChecked(settings.smallerFontInTightButtons());
            tightFontSwitch.setOnCheckedChangeListener((v, checked) ->
                    settings.setSmallerFontInTightButtons(checked));
        }
    }

    static void setupFontSettings(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, AppSettingsPrefsPort settings) {
        MpFields.SettingsSelectRow fontRow = shell.selectRowOf(root, R.id.fontSelect);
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
            setFontRowValue(shell, fontRow, values, labels, settings);
            fontRow.root.setOnClickListener(v -> {
                CharSequence[] options = new CharSequence[labels.size() + 1];
                for (int i = 0; i < labels.size(); i++) options[i] = labels.get(i);
                options[labels.size()] = activity.getString(R.string.font_pick);
                String currentFont = settings.appFont();
                int checked = values.indexOf(currentFont);
                SettingsPrefDialogHelper.buildSingleChoiceDialog(activity,
                        fontRow.title.getText(), options, OtherPageRules.defaultInstance.fontIndexOrFirst(checked), (d, which) -> {
                            if (which == labels.size()) {
                                pickCustomFont(shell, activity, settings);
                            } else if (which >= 0 && which < values.size()) {
                                settings.setAppFont(values.get(which));
                                AppFont.invalidate();
                                activity.recreate();
                            }
                            d.dismiss();
                        });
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
                    if (fontRow != null) setFontRowValue(shell, fontRow, values, labels, settings);
                });
            });
        }
    }

    /** Shows the current font name on the font select row. */
    static void setFontRowValue(SettingsController shell, MpFields.SettingsSelectRow fontRow, List<String> values,
                                 List<String> labels, AppSettingsPrefsPort settings) {
        String current = settings.appFont();
        int idx = values.indexOf(current);
        if (idx >= 0) fontRow.valueView.setText(labels.get(idx));
        else if (!current.isEmpty()) fontRow.valueView.setText(new File(current).getName());
        else fontRow.valueView.setText(labels.get(0));
    }

    static void pickCustomFont(SettingsController shell, BaseActivity activity, AppSettingsPrefsPort settings) {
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
}
