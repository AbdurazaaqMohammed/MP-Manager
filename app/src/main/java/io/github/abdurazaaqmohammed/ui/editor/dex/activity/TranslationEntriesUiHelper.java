package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesCodec;
import io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesMatcher;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Export and import dialog controller for {@link TranslationModeActivity}.
 */
final class TranslationEntriesUiHelper {

    static final int REQUEST_EXPORT_ENTRIES = 4243;
    static final int REQUEST_IMPORT_ENTRIES = 4244;
    private static final String PREF_LAST_EXPORT_DIR = "last_entries_export_dir";

    private final AppCompatActivity activity;
    private final Supplier<List<String>> originalsSupplier;
    private final Supplier<Map<String, String>> baselineSupplier;
    private final Supplier<Map<String, String>> modifiedSupplier;
    private final Supplier<File> dictDirSupplier;
    private final Supplier<String> baseNameSupplier;
    private final Supplier<String> languageSupplier;
    private final Consumer<Map<String, String>> applyUpdates;
    private final IntSupplier onSurfaceColor;
    private final IntConsumer toastRes;
    private final Consumer<String> showError;

    private TranslationEntriesCodec.Format pendingExportFormat = TranslationEntriesCodec.Format.MTD;
    private boolean pendingExportIncludeUntranslated = true;
    private boolean pendingExportOnlyUntranslated;
    private Uri pendingImportUri;
    private String pendingImportFileName;
    private boolean launchingImportPicker;
    private AlertDialog activeImportDialog;
    private TextView activeImportFileNameView;
    private TextView activeImportFormatView;

    TranslationEntriesUiHelper(AppCompatActivity activity,
                               Supplier<List<String>> originalsSupplier,
                               Supplier<Map<String, String>> baselineSupplier,
                               Supplier<Map<String, String>> modifiedSupplier,
                               Supplier<File> dictDirSupplier,
                               Supplier<String> baseNameSupplier,
                               Supplier<String> languageSupplier,
                               Consumer<Map<String, String>> applyUpdates,
                               IntSupplier onSurfaceColor,
                               IntConsumer toastRes,
                               Consumer<String> showError) {
        this.activity = activity;
        this.originalsSupplier = originalsSupplier;
        this.baselineSupplier = baselineSupplier;
        this.modifiedSupplier = modifiedSupplier;
        this.dictDirSupplier = dictDirSupplier;
        this.baseNameSupplier = baseNameSupplier;
        this.languageSupplier = languageSupplier;
        this.applyUpdates = applyUpdates;
        this.onSurfaceColor = onSurfaceColor;
        this.toastRes = toastRes;
        this.showError = showError;
    }

    boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_EXPORT_ENTRIES) {
            if (resultCode == AppCompatActivity.RESULT_OK && data != null && data.getData() != null) {
                List<TranslationEntriesCodec.Entry> filtered = snapshotFiltered(
                        pendingExportIncludeUntranslated, pendingExportOnlyUntranslated);
                if (filtered.isEmpty()) {
                    toastRes.accept(R.string.translation_nothing_to_save);
                } else {
                    String defName = defaultBaseName() + pendingExportFormat.extension;
                    TranslationEntriesIoHelper.exportToUri(
                            activity, data.getData(), defName, pendingExportFormat, filtered, showError);
                }
            }
            return true;
        }
        if (requestCode == REQUEST_IMPORT_ENTRIES) {
            launchingImportPicker = false;
            if (resultCode == AppCompatActivity.RESULT_OK && data != null && data.getData() != null) {
                onImportFileSelected(data.getData());
            }
            return true;
        }
        return false;
    }

    void onDestroy() {
        activeImportDialog = null;
        activeImportFileNameView = null;
        activeImportFormatView = null;
    }

    private String defaultBaseName() {
        return baseNameSupplier.get() + "_" + languageSupplier.get();
    }

    private File defaultExportDir() {
        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open("translation_prefs");
        String saved = prefs.getString(PREF_LAST_EXPORT_DIR, null);
        if (saved != null && !saved.trim().isEmpty()) {
            File savedDir = new File(saved.trim());
            if (savedDir.isDirectory() || savedDir.getParentFile() != null) return savedDir;
        }
        File dictDir = dictDirSupplier.get();
        if (dictDir != null) return dictDir;
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        return downloads != null ? downloads : activity.getFilesDir();
    }

    private void rememberExportDir(File dir) {
        if (dir == null) return;
        ServiceLocator.get().uiStore().open("translation_prefs").edit()
                .putString(PREF_LAST_EXPORT_DIR, dir.getAbsolutePath())
                .apply();
    }

    private String resolveExportPathInput(String rawInput, String defaultDir, String baseName,
                                          TranslationEntriesCodec.Format format) {
        String trimmed = rawInput == null ? "" : rawInput.trim();
        while (trimmed.length() >= 2
                && ((trimmed.startsWith("\"") && trimmed.endsWith("\""))
                || (trimmed.startsWith("'") && trimmed.endsWith("'")))) {
            trimmed = trimmed.substring(1, trimmed.length() - 1).trim();
        }
        boolean isDir = !trimmed.isEmpty() && new File(trimmed).isDirectory();
        return TranslationEntriesMatcher.resolveExportPath(rawInput, defaultDir, baseName, format, isDir);
    }

    private List<TranslationEntriesCodec.Entry> snapshotAll() {
        return TranslationEntriesIoHelper.snapshotAllEntries(
                originalsSupplier.get(), baselineSupplier.get(), modifiedSupplier.get());
    }

    private List<TranslationEntriesCodec.Entry> snapshotFiltered(boolean inc, boolean only) {
        return TranslationEntriesMatcher.filterForExport(snapshotAll(), inc, only);
    }

    private static TranslationEntriesCodec.Format selectedFormat(
            RadioGroup group, TranslationEntriesCodec.Format[] formats) {
        int checkedId = group.getCheckedRadioButtonId();
        for (int i = 0; i < group.getChildCount(); i++) {
            if (group.getChildAt(i).getId() == checkedId) return formats[i];
        }
        return TranslationEntriesCodec.Format.MTD;
    }

    void showExportDialog() {
        if (originalsSupplier.get().isEmpty()) {
            toastRes.accept(R.string.translation_no_strings);
            return;
        }
        TranslationEntriesCodec.Format[] formats = {
                TranslationEntriesCodec.Format.MTD,
                TranslationEntriesCodec.Format.JSON,
                TranslationEntriesCodec.Format.CSV,
                TranslationEntriesCodec.Format.TXT
        };
        String[] labels = {"MTD (*.mtd)", "JSON (*.json)", "CSV (*.csv)", "TXT (*.txt)"};
        final String defaultDir = defaultExportDir().getAbsolutePath();
        final String defaultBase = defaultBaseName();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();
        int pad = Extensions.dp2px(ctx, 16);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, Extensions.dp2px(ctx, 8), pad, 0);

        TextView formatLabel = new TextView(ctx);
        formatLabel.setText(R.string.translation_export_format);
        formatLabel.setTextColor(onSurfaceColor.getAsInt());
        AppFont.applyTo(formatLabel);
        root.addView(formatLabel);

        RadioGroup radioGroup = new RadioGroup(ctx);
        radioGroup.setOrientation(LinearLayout.VERTICAL);
        int selectedIdx = 0;
        for (int i = 0; i < formats.length; i++) {
            RadioButton rb = new RadioButton(ctx);
            rb.setId(View.generateViewId());
            rb.setText(labels[i]);
            rb.setTextColor(onSurfaceColor.getAsInt());
            AppFont.applyTo(rb);
            radioGroup.addView(rb);
            if (formats[i] == pendingExportFormat) selectedIdx = i;
        }
        ((RadioButton) radioGroup.getChildAt(selectedIdx)).setChecked(true);
        root.addView(radioGroup);

        TextInputLayout pathLayout = MpFields.outlinedText(
                ctx, activity.getString(R.string.translation_export_path_hint), null, false);
        TextInputEditText pathInput = (TextInputEditText) pathLayout.getEditText();
        pathInput.setSingleLine(true);
        pathInput.setText(TranslationEntriesMatcher.resolveExportPath(
                "", defaultDir, defaultBase, pendingExportFormat, false));
        AppFont.applyTo(pathInput);
        LinearLayout.LayoutParams pathLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pathLp.topMargin = Extensions.dp2px(ctx, 8);
        root.addView(pathLayout, pathLp);

        MaterialButton chooseFolderBtn = UiButtons.create(
                ctx, R.string.translation_export_choose_folder, UiButtons.Variant.OUTLINED);
        AppFont.applyTo(chooseFolderBtn);
        LinearLayout.LayoutParams chooseFolderLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chooseFolderLp.topMargin = Extensions.dp2px(ctx, 6);
        chooseFolderLp.bottomMargin = Extensions.dp2px(ctx, 4);
        root.addView(chooseFolderBtn, chooseFolderLp);

        radioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            TranslationEntriesCodec.Format chosen = selectedFormat(group, formats);
            String currentRaw = pathInput.getText() == null ? "" : pathInput.getText().toString();
            String updated = resolveExportPathInput(currentRaw, defaultDir, defaultBase, chosen);
            pathInput.setText(updated);
            pathInput.setSelection(updated.length());
        });

        chooseFolderBtn.setOnClickListener(v -> showFolderPicker(
                radioGroup, formats, pathInput, defaultDir, defaultBase));

        MaterialCheckBox includeUntranslated = new MaterialCheckBox(ctx);
        includeUntranslated.setText(R.string.translation_export_include_untranslated);
        includeUntranslated.setChecked(pendingExportIncludeUntranslated);
        AppFont.applyTo(includeUntranslated);
        root.addView(includeUntranslated);

        MaterialCheckBox onlyUntranslated = new MaterialCheckBox(ctx);
        onlyUntranslated.setText(R.string.translation_export_only_untranslated);
        onlyUntranslated.setChecked(pendingExportOnlyUntranslated);
        AppFont.applyTo(onlyUntranslated);
        root.addView(onlyUntranslated);

        if (onlyUntranslated.isChecked()) {
            includeUntranslated.setChecked(true);
            includeUntranslated.setEnabled(false);
        }
        onlyUntranslated.setOnCheckedChangeListener((buttonView, checked) -> {
            if (checked) includeUntranslated.setChecked(true);
            includeUntranslated.setEnabled(!checked);
        });

        NestedScrollView scroll = new NestedScrollView(ctx);
        scroll.addView(root);

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.translation_export_entries)
                .setView(scroll)
                .setPositiveButton(R.string.translation_export_action, (d, w) -> {
                    TranslationEntriesCodec.Format chosen = selectedFormat(radioGroup, formats);
                    boolean inc = includeUntranslated.isChecked();
                    boolean only = onlyUntranslated.isChecked();
                    List<TranslationEntriesCodec.Entry> filtered = snapshotFiltered(inc, only);
                    if (filtered.isEmpty()) {
                        toastRes.accept(R.string.translation_nothing_to_save);
                        return;
                    }
                    pendingExportFormat = chosen;
                    pendingExportIncludeUntranslated = inc;
                    pendingExportOnlyUntranslated = only;
                    String rawPath = pathInput.getText() == null ? "" : pathInput.getText().toString();
                    File targetFile = new File(resolveExportPathInput(rawPath, defaultDir, defaultBase, chosen));
                    confirmOrExportFile(targetFile, chosen, filtered);
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(dialog);
    }

    private void showFolderPicker(RadioGroup radioGroup,
                                  TranslationEntriesCodec.Format[] formats,
                                  TextInputEditText pathInput,
                                  String defaultDir,
                                  String defaultBase) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.preferenceKey = PREF_LAST_EXPORT_DIR;
        FilePickerDialog picker = new FilePickerDialog(activity, props);
        picker.setTitle(activity.getString(R.string.translation_export_choose_folder));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null || files[0].isEmpty()) return;
            File pickedDir = new File(files[0]);
            rememberExportDir(pickedDir);
            TranslationEntriesCodec.Format chosen = selectedFormat(radioGroup, formats);
            String currentRaw = pathInput.getText() == null ? "" : pathInput.getText().toString();
            String existingResolved = resolveExportPathInput(currentRaw, defaultDir, defaultBase, chosen);
            String updated = TranslationEntriesMatcher.resolveExportPath(
                    pickedDir.getAbsolutePath() + "/" + new File(existingResolved).getName(),
                    pickedDir.getAbsolutePath(), defaultBase, chosen, false);
            pathInput.setText(updated);
            pathInput.setSelection(updated.length());
        });
        picker.show();
    }

    private void confirmOrExportFile(File targetFile,
                                     TranslationEntriesCodec.Format chosen,
                                     List<TranslationEntriesCodec.Entry> filtered) {
        Runnable runExport = () -> TranslationEntriesIoHelper.exportToFile(
                activity, targetFile, chosen, filtered, this::rememberExportDir,
                () -> launchExportSystemPicker(chosen, targetFile.getName()));
        if (targetFile.exists() && targetFile.isFile()) {
            AlertDialog confirm = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                    .setTitle(R.string.translation_export_overwrite_title)
                    .setMessage(activity.getString(R.string.translation_export_overwrite_msg, targetFile.getName()))
                    .setPositiveButton(R.string.translation_export_action, (cd, cw) -> runExport.run())
                    .setNegativeButton(android.R.string.cancel, null));
            DialogUtil.applyAppFont(confirm);
            return;
        }
        runExport.run();
    }

    private void launchExportSystemPicker(TranslationEntriesCodec.Format format, String suggestedName) {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(format.mimeType)
                .putExtra(Intent.EXTRA_TITLE, suggestedName);
        try {
            activity.startActivityForResult(intent, REQUEST_EXPORT_ENTRIES);
        } catch (ActivityNotFoundException e) {
            showError.accept(String.valueOf(e.getMessage()));
        }
    }

    void showImportDialog() {
        if (originalsSupplier.get().isEmpty()) {
            toastRes.accept(R.string.translation_no_strings);
            return;
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();
        int pad = Extensions.dp2px(ctx, 16);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, Extensions.dp2px(ctx, 8), pad, 0);

        TextView fileNameView = new TextView(ctx);
        fileNameView.setTextColor(onSurfaceColor.getAsInt());
        fileNameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        AppFont.applyTo(fileNameView);
        root.addView(fileNameView);

        TextView formatView = new TextView(ctx);
        formatView.setTextColor(MaterialColors.getColor(
                ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF666666));
        formatView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        AppFont.applyTo(formatView);
        LinearLayout.LayoutParams formatLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        formatLp.topMargin = Extensions.dp2px(ctx, 2);
        root.addView(formatView, formatLp);

        MaterialButton chooseFileBtn = UiButtons.create(ctx, R.string.translation_import_choose_file,
                R.drawable.ic_so_import, UiButtons.Variant.TONAL);
        AppFont.applyTo(chooseFileBtn);
        LinearLayout.LayoutParams chooseLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chooseLp.topMargin = Extensions.dp2px(ctx, 8);
        chooseLp.bottomMargin = Extensions.dp2px(ctx, 8);
        chooseFileBtn.setOnClickListener(v -> startImportEntriesPicker());
        root.addView(chooseFileBtn, chooseLp);

        MaterialCheckBox onlyFillEmpty = new MaterialCheckBox(ctx);
        onlyFillEmpty.setText(R.string.translation_import_only_fill_empty);
        onlyFillEmpty.setChecked(true);
        AppFont.applyTo(onlyFillEmpty);
        root.addView(onlyFillEmpty);

        MaterialCheckBox overwriteExisting = new MaterialCheckBox(ctx);
        overwriteExisting.setText(R.string.translation_import_overwrite_existing);
        overwriteExisting.setChecked(false);
        AppFont.applyTo(overwriteExisting);
        root.addView(overwriteExisting);

        MaterialCheckBox skipEmpty = new MaterialCheckBox(ctx);
        skipEmpty.setText(R.string.translation_import_skip_empty);
        skipEmpty.setChecked(true);
        AppFont.applyTo(skipEmpty);
        root.addView(skipEmpty);

        onlyFillEmpty.setOnCheckedChangeListener((btn, checked) -> {
            if (checked && overwriteExisting.isChecked()) overwriteExisting.setChecked(false);
            else if (!checked && !overwriteExisting.isChecked()) overwriteExisting.setChecked(true);
        });
        overwriteExisting.setOnCheckedChangeListener((btn, checked) -> {
            if (checked && onlyFillEmpty.isChecked()) onlyFillEmpty.setChecked(false);
            else if (!checked && !onlyFillEmpty.isChecked()) onlyFillEmpty.setChecked(true);
        });

        NestedScrollView scroll = new NestedScrollView(ctx);
        scroll.addView(root);

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.translation_import_entries)
                .setView(scroll)
                .setPositiveButton(R.string.translation_import_action, (d, w) -> {
                    Uri chosenUri = pendingImportUri;
                    if (chosenUri == null) return;
                    TranslationEntriesMatcher.ImportOptions options =
                            new TranslationEntriesMatcher.ImportOptions(
                                    overwriteExisting.isChecked(), skipEmpty.isChecked());
                    TranslationEntriesIoHelper.importFromUri(
                            activity, chosenUri, pendingImportFileName,
                            new ArrayList<>(originalsSupplier.get()), snapshotAll(),
                            options, applyUpdates, showError);
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(dialog);

        activeImportDialog = dialog;
        activeImportFileNameView = fileNameView;
        activeImportFormatView = formatView;
        updateImportDialogFileUi();
        dialog.setOnDismissListener(d -> {
            if (activeImportDialog == dialog) {
                activeImportDialog = null;
                activeImportFileNameView = null;
                activeImportFormatView = null;
                if (!launchingImportPicker) {
                    pendingImportUri = null;
                    pendingImportFileName = null;
                }
            }
        });
    }

    private void onImportFileSelected(Uri uri) {
        pendingImportUri = uri;
        pendingImportFileName = TranslationEntriesIoHelper.queryDisplayName(activity, uri);
        if (activeImportDialog != null && activeImportDialog.isShowing()) {
            updateImportDialogFileUi();
        } else {
            showImportDialog();
        }
    }

    private void updateImportDialogFileUi() {
        if (activeImportDialog == null) return;
        Button importBtn = activeImportDialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (pendingImportUri == null) {
            if (activeImportFileNameView != null) {
                activeImportFileNameView.setText(R.string.native_re_no_file_selected);
            }
            if (activeImportFormatView != null) {
                activeImportFormatView.setText(R.string.translation_import_supported_hint);
            }
            if (importBtn != null) importBtn.setEnabled(false);
            return;
        }
        String name = pendingImportFileName == null || pendingImportFileName.isEmpty()
                ? activity.getString(R.string.native_re_no_file_selected) : pendingImportFileName;
        if (activeImportFileNameView != null) activeImportFileNameView.setText(name);
        if (activeImportFormatView != null) {
            activeImportFormatView.setText(activity.getString(R.string.translation_import_detected_format,
                    TranslationEntriesIoHelper.formatDisplayName(
                            TranslationEntriesCodec.detectFormat(pendingImportFileName, ""))));
        }
        if (importBtn != null) importBtn.setEnabled(true);
    }

    private void startImportEntriesPicker() {
        if (originalsSupplier.get().isEmpty()) {
            toastRes.accept(R.string.translation_no_strings);
            return;
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                        "application/json", "text/csv", "text/plain", "application/octet-stream"
                });
        try {
            launchingImportPicker = true;
            activity.startActivityForResult(intent, REQUEST_IMPORT_ENTRIES);
        } catch (ActivityNotFoundException e) {
            launchingImportPicker = false;
            showError.accept(String.valueOf(e.getMessage()));
        }
    }
}
