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

/** Appearance settings operations (styles, previews, date format). */
final class SettingsAppearanceOps {

    private SettingsAppearanceOps() {
    }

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
    static ArrayAdapter<String> dropdownAdapter(SettingsController shell, BaseActivity activity, String[] items) {
        return dropdownAdapter(shell, activity, new ArrayList<>(Arrays.asList(items)));
    }

    static ArrayAdapter<String> dropdownAdapter(SettingsController shell, BaseActivity activity, List<String> items) {
        return SettingsPrefDialogHelper.dropdownAdapter(activity, items);
    }

    static android.graphics.drawable.Drawable previewSampleDrawable(SettingsController shell, BaseActivity activity, String sample) {
        if (sample == null) {
            return io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec.parentDrawable(activity);
        }
        if (sample.isEmpty()) {
            return io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec.FOLDER.drawable(activity);
        }
        return io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec.drawableForPath(activity, sample, false, 0);
    }

    static void setupAppearanceSettings(SettingsController shell, BaseActivity activity, SettingsController.ViewFinder root, AppSettingsPrefsPort settings) {
        TextView sizeLabel = root.findViewById(R.id.fileSizeLabel);
        SeekBar sizeSeek = root.findViewById(R.id.fileSizeSeek);
        TextView linesLabel = root.findViewById(R.id.fileLinesLabel);
        SeekBar linesSeek = root.findViewById(R.id.fileLinesSeek);
        MpFields.SettingsSelectRow dateRow = shell.selectRowOf(root, R.id.dateFormatSelect);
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
            iv.setImageDrawable(previewSampleDrawable(shell, activity, previewSamples[i]));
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
            String currentStyle = shell.appPrefs().fileIconStyle();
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
                if (chosen.equals(shell.appPrefs().fileIconStyle())) return;
                shell.appPrefs().setFileIconStyle(chosen);
                FileIconArt.clearCache();
                Haptics.perform(group, Haptics.Event.SELECTION);
                pvIcon.setImageDrawable(io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec.drawableForPath(
                        activity, sampleName, false, 0));
                for (int i = 0; i < previewSamples.length; i++) {
                    sampleIcons[i].setImageDrawable(previewSampleDrawable(shell, activity, previewSamples[i]));
                }
                shell.refreshFileLists();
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

        int scale = shell.appPrefs().fileListScale();
        sizeSeek.setProgress(AppearancePrefRules.defaultInstance.sizeProgressFromStoredValue(scale));
        int lines = shell.appPrefs().filenameMaxLines();
        linesSeek.setProgress(AppearancePrefRules.defaultInstance.linesProgressFromStoredValue(lines));
        positionTicks.run();

        Runnable updatePreview = () -> {
            int sc = AppearancePrefRules.defaultInstance.storedValueFromSizeProgress(sizeSeek.getProgress());
            int ln = AppearancePrefRules.defaultInstance.storedValueFromLinesProgress(linesSeek.getProgress());
            sizeLabel.setText(activity.getString(R.string.file_list_size, sc));
            linesLabel.setText(activity.getString(R.string.filename_max_lines, ln));
            pvName.setTextSize(shell.appPrefs().nameTextSize(sc));
            pvName.setMaxLines(ln);
            pvName.setEllipsize(TextUtils.TruncateAt.END);
            pvDate.setTextSize(shell.appPrefs().dateTextSize(sc));
            String pattern = dateRow != null && dateRow.valueView.getText() != null
                    ? dateRow.valueView.getText().toString() : "";
            String dateText;
            try {
                dateText = new SimpleDateFormat(
                        pattern.isEmpty() ? DATE_PRESETS[0] : pattern,
                        Locale.getDefault()).format(new Date());
            } catch (Exception e) {
                dateText = shell.appPrefs().formatDate(System.currentTimeMillis());
            }
            pvDate.setText(dateText + " 1.2 MB");
            int padV = shell.appPrefs().rowPaddingVerticalPx(sc);
            previewRow.setPaddingRelative(previewRow.getPaddingStart(), padV, previewRow.getPaddingEnd(), padV);
            previewRow.setMinimumHeight(shell.appPrefs().rowMinHeightPx(sc));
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
                shell.refreshFileLists();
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
                shell.refreshFileLists();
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
                shell.refreshFileLists();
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
                shell.refreshFileLists();
            }
        });

        MpFields.SettingsSelectRow folderAnimRow = shell.selectRowOf(root, R.id.folderAnimSelect);
        if (folderAnimRow != null) {
            String[] animValues = {"off", "slide", "slide_up", "fade", "slide_fade"};
            String[] animLabels = {
                    activity.getString(R.string.folder_anim_off),
                    activity.getString(R.string.folder_anim_slide),
                    activity.getString(R.string.folder_anim_slide_up),
                    activity.getString(R.string.folder_anim_fade),
                    activity.getString(R.string.folder_anim_slide_fade)};
            String currentAnim = shell.appPrefs().folderAnim();
            int selected = AppearancePrefRules.defaultInstance.folderAnimValueToIndex(currentAnim);
            shell.wireGeneralSelect(folderAnimRow, animLabels, selected, which ->
                    settings.setFolderAnim(animValues[which]));
        }

        if (dateRow != null) {
            String[] presets = SettingsOptionsRules.defaultInstance.datePatterns();
            dateRow.valueView.setText(shell.appPrefs().datePattern());
            CharSequence[] options = Arrays.copyOf(presets, presets.length + 1);
            options[presets.length] = activity.getString(R.string.custom);
            dateRow.root.setOnClickListener(v -> {
                String currentPattern = shell.appPrefs().datePattern();
                int checked = SettingsOptionsRules.defaultInstance.indexOfValue(presets, currentPattern, presets.length);
                SettingsPrefDialogHelper.buildSingleChoiceDialog(activity,
                        dateRow.title.getText(), options, checked, (d, which) -> {
                            if (which == presets.length) {
                                shell.showDatePatternDialog(dateRow, updatePreview);
                            } else {
                                shell.saveDateFormat(presets[which]);
                                dateRow.valueView.setText(shell.appPrefs().datePattern());
                                updatePreview.run();
                            }
                            d.dismiss();
                        });
            });
        }
        updatePreview.run();
    }

}
