package io.github.abdurazaaqmohammed.ui.editor.dex.activity;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesCodec;
import io.github.abdurazaaqmohammed.domain.editor.text.TranslationEntriesMatcher;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.domain.translation.SavedDictionaryHelper;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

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
    private final BooleanSupplier countEmptyAsTranslated;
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
    private boolean importOverwrite;
    private boolean importSkipEmpty = true;
    private boolean restoreImportDialog;
    private AlertDialog activeExportDialog;
    private FilePickerDialog exportPicker;
    private String exportPathDraft;
    private boolean restoreExportDialog;
    private Uri pendingExportUri;

    void saveState(Bundle out) {
        Bundle state = new Bundle();
        state.putString("format", pendingExportFormat.name());
        state.putBoolean("include", pendingExportIncludeUntranslated);
        state.putBoolean("only", pendingExportOnlyUntranslated);
        state.putParcelable("uri", pendingImportUri);
        state.putString("name", pendingImportFileName);
        state.putBoolean("picker", launchingImportPicker);
        state.putBoolean("overwrite", importOverwrite);
        state.putBoolean("skip", importSkipEmpty);
        state.putBoolean("dialog", activeImportDialog != null || restoreImportDialog);
        state.putString("export_path", exportPathDraft);
        state.putBoolean("export_dialog", activeExportDialog != null || restoreExportDialog);
        state.putParcelable("export_uri", pendingExportUri);
        out.putBundle("translation_entries", state);
    }

    void restoreState(Bundle in) {
        Bundle state = in.getBundle("translation_entries");
        if (state == null) return;
        try { pendingExportFormat = TranslationEntriesCodec.Format.valueOf(state.getString("format", "MTD")); }
        catch (IllegalArgumentException ignored) { }
        pendingExportIncludeUntranslated = state.getBoolean("include", true);
        pendingExportOnlyUntranslated = state.getBoolean("only");
        pendingImportUri = state.getParcelable("uri");
        pendingImportFileName = state.getString("name");
        launchingImportPicker = state.getBoolean("picker");
        importOverwrite = state.getBoolean("overwrite");
        importSkipEmpty = state.getBoolean("skip", true);
        restoreImportDialog = state.getBoolean("dialog");
        exportPathDraft = state.getString("export_path");
        restoreExportDialog = state.getBoolean("export_dialog");
        pendingExportUri = state.getParcelable("export_uri");
    }

    void restoreDialogWhenReady() {
        if (originalsSupplier.get().isEmpty()) return;
        if (pendingExportUri != null) {
            Uri uri = pendingExportUri;
            pendingExportUri = null;
            restoreExportDialog = false;
            if (activeExportDialog != null) activeExportDialog.dismiss();
            List<TranslationEntriesCodec.Entry> filtered = snapshotFiltered(
                    pendingExportIncludeUntranslated, pendingExportOnlyUntranslated);
            if (filtered.isEmpty()) toastRes.accept(R.string.translation_nothing_to_save);
            else exportToUri(activity, uri,
                    defaultBaseName() + pendingExportFormat.extension, pendingExportFormat, filtered, showError);
            return;
        }
        if (restoreImportDialog && !launchingImportPicker) {
            restoreImportDialog = false;
            showImportDialog();
        }
        if (restoreExportDialog && !launchingImportPicker && activeImportDialog == null) {
            restoreExportDialog = false;
            showExportDialog();
        }
    }

    TranslationEntriesUiHelper(AppCompatActivity activity,
                               Supplier<List<String>> originalsSupplier,
                               Supplier<Map<String, String>> baselineSupplier,
                               Supplier<Map<String, String>> modifiedSupplier,
                               Supplier<File> dictDirSupplier,
                               Supplier<String> baseNameSupplier,
                               Supplier<String> languageSupplier,
                               Consumer<Map<String, String>> applyUpdates,
                               BooleanSupplier countEmptyAsTranslated,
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
        this.countEmptyAsTranslated = countEmptyAsTranslated;
        this.toastRes = toastRes;
        this.showError = showError;
    }

    boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_EXPORT_ENTRIES) {
            if (resultCode == AppCompatActivity.RESULT_OK && data != null && data.getData() != null) {
                pendingExportUri = data.getData();
                restoreExportDialog = false;
                restoreDialogWhenReady();
            }
            return true;
        }
        if (requestCode == REQUEST_IMPORT_ENTRIES) {
            launchingImportPicker = false;
            if (resultCode == AppCompatActivity.RESULT_OK && data != null && data.getData() != null) {
                onImportFileSelected(data.getData());
            } else {
                restoreDialogWhenReady();
            }
            return true;
        }
        return false;
    }

    void onDestroy() {
        if (exportPicker != null) exportPicker.dismiss();
        exportPicker = null;
        if (activeExportDialog != null) activeExportDialog.dismiss();
        if (activeImportDialog != null) activeImportDialog.dismiss();
        activeExportDialog = null;
        activeImportDialog = null;
        activeImportFileNameView = null;
        activeImportFormatView = null;
    }

    private static CharSequence stripNewlines(CharSequence source, int start, int end) {
        if (source == null) return null;
        String raw = source.subSequence(start, end).toString();
        String clean = raw.replace("\r", "").replace("\n", "");
        return clean.equals(raw) ? null : clean;
    }

    private String defaultBaseName() {
        return baseNameSupplier.get() + "_" + languageSupplier.get();
    }

    private File defaultExportDir() {
        UiStorePort.Store prefs = UiPortsPrefs.uiStore().open("translation_prefs");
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
        UiPortsPrefs.uiStore().open("translation_prefs").edit()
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
        return snapshotAllEntries(
                originalsSupplier.get(), baselineSupplier.get(), modifiedSupplier.get(), countEmptyAsTranslated.getAsBoolean());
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
        final String defaultDir = defaultExportDir().getAbsolutePath();
        final String defaultBase = defaultBaseName();

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();
        View root = LayoutInflater.from(ctx).inflate(
                R.layout.editor_translation_entries_export, null, false);
        TextView formatLabel = root.findViewById(R.id.entries_export_format_label);
        AppFont.applyTo(formatLabel);
        RadioGroup radioGroup = root.findViewById(R.id.entries_export_formats);
        int selectedIdx = 0;
        for (int i = 0; i < formats.length; i++) {
            RadioButton rb = (RadioButton) radioGroup.getChildAt(i);
            AppFont.applyTo(rb);
            if (formats[i] == pendingExportFormat) selectedIdx = i;
        }
        ((RadioButton) radioGroup.getChildAt(selectedIdx)).setChecked(true);

        TextInputLayout pathLayout = MpFields.outlinedText(
                ctx, activity.getString(R.string.translation_export_path_hint), null, false);
        TextInputEditText pathInput = (TextInputEditText) pathLayout.getEditText();
        // Wrap long paths across multiple lines without allowing newlines.
        pathInput.setSingleLine(false);
        pathInput.setHorizontallyScrolling(false);
        pathInput.setMaxLines(4);
        pathInput.setRawInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        pathInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        pathInput.setTextDirection(View.TEXT_DIRECTION_LTR);
        pathInput.setFilters(new InputFilter[]{(source, start, end, dest, dstart, dend) ->
                stripNewlines(source, start, end)});
        pathInput.setText(exportPathDraft != null ? exportPathDraft
                : TranslationEntriesMatcher.resolveExportPath(
                        "", defaultDir, defaultBase, pendingExportFormat, false));
        exportPathDraft = pathInput.getText().toString();
        pathInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                exportPathDraft = s.toString();
            }
            @Override public void afterTextChanged(Editable value) { }
        });
        AppFont.applyTo(pathInput);
        bindControl(root, R.id.entries_export_path_host, pathLayout);

        MaterialButton chooseFolderBtn = UiButtons.create(
                ctx, R.string.translation_export_choose_folder, UiButtons.Variant.OUTLINED);
        AppFont.applyTo(chooseFolderBtn);
        bindControl(root, R.id.entries_export_folder_host, chooseFolderBtn);

        radioGroup.setOnCheckedChangeListener((group, checkedId) -> {
            TranslationEntriesCodec.Format chosen = selectedFormat(group, formats);
            pendingExportFormat = chosen;
            String currentRaw = pathInput.getText() == null ? "" : pathInput.getText().toString();
            String updated = resolveExportPathInput(currentRaw, defaultDir, defaultBase, chosen);
            pathInput.setText(updated);
            pathInput.setSelection(pathInput.length());
        });

        chooseFolderBtn.setOnClickListener(v -> showFolderPicker(
                radioGroup, formats, pathInput, defaultDir, defaultBase));

        MaterialCheckBox includeUntranslated = MpFields.checkBox(ctx,
                ctx.getString(R.string.translation_export_include_untranslated),
                pendingExportIncludeUntranslated, null);
        bindControl(root, R.id.entries_export_include_host, includeUntranslated);

        MaterialCheckBox onlyUntranslated = MpFields.checkBox(ctx,
                ctx.getString(R.string.translation_export_only_untranslated),
                pendingExportOnlyUntranslated, null);
        bindControl(root, R.id.entries_export_only_host, onlyUntranslated);

        if (onlyUntranslated.isChecked()) {
            includeUntranslated.setChecked(true);
            includeUntranslated.setEnabled(false);
        }
        includeUntranslated.setOnCheckedChangeListener((buttonView, checked) ->
                pendingExportIncludeUntranslated = checked);
        onlyUntranslated.setOnCheckedChangeListener((buttonView, checked) -> {
            pendingExportOnlyUntranslated = checked;
            if (checked) includeUntranslated.setChecked(true);
            includeUntranslated.setEnabled(!checked);
        });

        AlertDialog dialog = builder.setTitle(R.string.translation_export_entries)
                .setView(root)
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
                .setNegativeButton(android.R.string.cancel, null).create();
        KeyboardUtil.resizeForIme(dialog);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
        activeExportDialog = dialog;
        if (activity instanceof BaseActivity host) host.setDialogOwnsIme(true);
        dialog.setOnDismissListener(d -> {
            if (activeExportDialog == dialog) {
                activeExportDialog = null;
                if (activity instanceof BaseActivity host) host.setDialogOwnsIme(false);
                if (!activity.isChangingConfigurations()) exportPathDraft = null;
            }
        });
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
        exportPicker = picker;
        picker.setOnCancelListener(() -> exportPicker = null);
        picker.setTitle(activity.getString(R.string.translation_export_choose_folder));
        picker.setDialogSelectionListener(files -> {
            exportPicker = null;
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
            pathInput.setSelection(pathInput.length());
        });
        picker.show();
    }

    private void confirmOrExportFile(File targetFile,
                                     TranslationEntriesCodec.Format chosen,
                                     List<TranslationEntriesCodec.Entry> filtered) {
        Runnable runExport = () -> exportToFile(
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
        View root = LayoutInflater.from(ctx).inflate(
                R.layout.editor_translation_entries_import, null, false);
        TextView fileNameView = root.findViewById(R.id.entries_import_file_name);
        AppFont.applyTo(fileNameView);
        TextView formatView = root.findViewById(R.id.entries_import_format);
        AppFont.applyTo(formatView);

        MaterialButton chooseFileBtn = UiButtons.create(ctx, R.string.translation_import_choose_file,
                R.drawable.ic_so_import, UiButtons.Variant.TONAL);
        AppFont.applyTo(chooseFileBtn);
        chooseFileBtn.setOnClickListener(v -> startImportEntriesPicker());
        bindControl(root, R.id.entries_import_file_host, chooseFileBtn);

        MaterialCheckBox onlyFillEmpty = MpFields.checkBox(ctx,
                ctx.getString(R.string.translation_import_only_fill_empty), !importOverwrite, null);
        bindControl(root, R.id.entries_import_fill_host, onlyFillEmpty);

        MaterialCheckBox overwriteExisting = MpFields.checkBox(ctx,
                ctx.getString(R.string.translation_import_overwrite_existing), importOverwrite, null);
        bindControl(root, R.id.entries_import_overwrite_host, overwriteExisting);

        MaterialCheckBox skipEmpty = MpFields.checkBox(ctx,
                ctx.getString(R.string.translation_import_skip_empty), importSkipEmpty,
                checked -> importSkipEmpty = checked);
        bindControl(root, R.id.entries_import_skip_host, skipEmpty);

        onlyFillEmpty.setOnCheckedChangeListener((btn, checked) -> {
            if (checked && overwriteExisting.isChecked()) overwriteExisting.setChecked(false);
            else if (!checked && !overwriteExisting.isChecked()) overwriteExisting.setChecked(true);
        });
        overwriteExisting.setOnCheckedChangeListener((btn, checked) -> {
            importOverwrite = checked;
            if (checked && onlyFillEmpty.isChecked()) onlyFillEmpty.setChecked(false);
            else if (!checked && !onlyFillEmpty.isChecked()) onlyFillEmpty.setChecked(true);
        });

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.translation_import_entries)
                .setView(root)
                .setPositiveButton(R.string.translation_import_action, (d, w) -> {
                    Uri chosenUri = pendingImportUri;
                    if (chosenUri == null) return;
                    TranslationEntriesMatcher.ImportOptions options =
                            new TranslationEntriesMatcher.ImportOptions(
                                    overwriteExisting.isChecked(), skipEmpty.isChecked());
                    importFromUri(
                            activity, chosenUri, pendingImportFileName,
                            originalsSupplier, this::snapshotAll,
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

    private static void bindControl(View root, int hostId, View control) {
        ViewGroup host = root.findViewById(hostId);
        host.addView(control, new ViewGroup.LayoutParams(
                host.getLayoutParams().width, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void onImportFileSelected(Uri uri) {
        pendingImportUri = uri;
        pendingImportFileName = queryDisplayName(activity, uri);
        if (originalsSupplier.get().isEmpty()) {
            restoreImportDialog = true;
            return;
        }
        restoreImportDialog = false;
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
                    formatDisplayName(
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

    /**
     * Background snapshot, encode, file/SAF export, and import I/O helpers
     * merged from TranslationEntriesIoHelper.
     */

    static List<TranslationEntriesCodec.Entry> snapshotAllEntries(
            List<String> originals,
            Map<String, String> baseline,
            Map<String, String> modified) {
        return snapshotAllEntries(originals, baseline, modified, true);
    }

    static List<TranslationEntriesCodec.Entry> snapshotAllEntries(
            List<String> originals, Map<String, String> baseline,
            Map<String, String> modified, boolean countEmptyAsTranslated) {
        List<TranslationEntriesCodec.Entry> list = new ArrayList<>(originals.size());
        for (int i = 0; i < originals.size(); i++) {
            String src = originals.get(i);
            if (src == null) continue;
            String tr;
            String status;
            if (modified.containsKey(src)) {
                String val = modified.get(src);
                tr = val == null ? "" : val;
                status = tr.isEmpty() && !countEmptyAsTranslated
                        ? TranslationEntriesCodec.STATUS_UNTRANSLATED : TranslationEntriesCodec.STATUS_MODIFIED;
            } else {
                String base = baseline.get(src);
                if (base != null && !base.isEmpty()) {
                    tr = base;
                    status = TranslationEntriesCodec.STATUS_TRANSLATED;
                } else {
                    tr = "";
                    status = TranslationEntriesCodec.STATUS_UNTRANSLATED;
                }
            }
            list.add(new TranslationEntriesCodec.Entry(String.valueOf(i + 1), src, tr, status));
        }
        return list;
    }

    static String formatDisplayName(TranslationEntriesCodec.Format format) {
        return format.name() + " (" + format.extension + ")";
    }

    static String encodeEntriesPayload(
            List<TranslationEntriesCodec.Entry> snapshot,
            TranslationEntriesCodec.Format format) throws IOException {
        if (format == TranslationEntriesCodec.Format.MTD) {
            StringBuilder sb = new StringBuilder();
            for (TranslationEntriesCodec.Entry entry : snapshot) {
                SavedDictionaryHelper.appendMtdBlock(sb, entry.source, entry.translation);
            }
            return sb.toString();
        }
        if (format == TranslationEntriesCodec.Format.CSV) {
            return TranslationEntriesCodec.encodeCsv(snapshot);
        }
        if (format == TranslationEntriesCodec.Format.TXT) {
            return TranslationEntriesCodec.encodeTxt(snapshot);
        }
        return TranslationEntriesCodec.encodeJson(snapshot);
    }

    static void exportToFile(AppCompatActivity activity,
                             File outFile,
                             TranslationEntriesCodec.Format format,
                             List<TranslationEntriesCodec.Entry> snapshot,
                             Consumer<File> rememberDir,
                             Runnable onFallbackPicker) {
        AppExecutors.io().execute(() -> {
            try {
                File parent = outFile.getParentFile();
                String payload = encodeEntriesPayload(snapshot, format);
                UiPortsEditor.translationEntriesStore().writeFile(outFile.getAbsolutePath(), payload);
                rememberDir.accept(parent);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    AlertDialog summary = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.translation_export_complete_title)
                            .setMessage(activity.getString(R.string.translation_export_complete_msg,
                                    formatDisplayName(format), snapshot.size(), outFile.getAbsolutePath()))
                            .setPositiveButton(android.R.string.ok, null));
                    DialogUtil.applyAppFont(summary);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    AlertDialog fallback = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.translation_export_entries)
                            .setMessage(String.valueOf(e.getMessage()))
                            .setPositiveButton(R.string.translation_export_fallback_picker,
                                    (d, w) -> onFallbackPicker.run())
                            .setNegativeButton(android.R.string.cancel, null));
                    DialogUtil.applyAppFont(fallback);
                });
            }
        });
    }

    static void exportToUri(AppCompatActivity activity,
                            Uri uri,
                            String defaultFileName,
                            TranslationEntriesCodec.Format format,
                            List<TranslationEntriesCodec.Entry> snapshot,
                            Consumer<String> showError) {
        AppExecutors.io().execute(() -> {
            try {
                String displayName = queryDisplayName(activity, uri);
                String payload = encodeEntriesPayload(snapshot, format);
                UiPortsEditor.translationEntriesStore().writeUri(uri.toString(), payload);
                String fileLabel = displayName != null && !displayName.isEmpty() ? displayName : defaultFileName;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    AlertDialog summary = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.translation_export_complete_title)
                            .setMessage(activity.getString(R.string.translation_export_complete_msg,
                                    formatDisplayName(format), snapshot.size(), fileLabel))
                            .setPositiveButton(android.R.string.ok, null));
                    DialogUtil.applyAppFont(summary);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> showError.accept(String.valueOf(e.getMessage())));
            }
        });
    }

    static void importFromUri(AppCompatActivity activity,
                              Uri uri,
                              String chosenName,
                              Supplier<List<String>> originalsSupplier,
                              Supplier<List<TranslationEntriesCodec.Entry>> currentSupplier,
                              TranslationEntriesMatcher.ImportOptions options,
                              Consumer<Map<String, String>> onApplyUpdates,
                              Consumer<String> showError) {
        AppExecutors.io().execute(() -> {
            try {
                String displayName = chosenName != null ? chosenName : queryDisplayName(activity, uri);
                String content = UiPortsEditor.translationEntriesStore().readUri(uri.toString());
                TranslationEntriesCodec.Format format =
                        TranslationEntriesCodec.detectFormat(displayName, content);
                List<TranslationEntriesCodec.Entry> parsed;
                if (format == TranslationEntriesCodec.Format.MTD) {
                    Map<String, String> dict = SavedDictionaryHelper.parseMtd(content);
                    parsed = new ArrayList<>(dict.size());
                    for (Map.Entry<String, String> e : dict.entrySet()) {
                        parsed.add(new TranslationEntriesCodec.Entry(
                                "", e.getKey(), e.getValue(), TranslationEntriesCodec.STATUS_TRANSLATED));
                    }
                } else if (format == TranslationEntriesCodec.Format.CSV) {
                    parsed = TranslationEntriesCodec.decodeCsv(content);
                } else if (format == TranslationEntriesCodec.Format.TXT) {
                    parsed = TranslationEntriesCodec.decodeTxt(content);
                } else {
                    parsed = TranslationEntriesCodec.decodeJson(content);
                }
                if (parsed.isEmpty()) {
                    AppExecutors.runOnUiIfAlive(activity, () ->
                            showError.accept(activity.getString(R.string.translation_import_invalid_file)));
                    return;
                }
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    Map<String, String> existingValues = new LinkedHashMap<>();
                    for (TranslationEntriesCodec.Entry entry : currentSupplier.get()) {
                        existingValues.put(entry.source, entry.translation);
                    }
                    TranslationEntriesMatcher.ImportResult result =
                            TranslationEntriesMatcher.matchEntriesWithStats(
                                    originalsSupplier.get(), existingValues, parsed, options);
                    if (!result.updates.isEmpty()) {
                        onApplyUpdates.accept(result.updates);
                    }
                    AlertDialog summary = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                            .setTitle(R.string.translation_import_complete_title)
                            .setMessage(activity.getString(R.string.translation_import_complete_msg,
                                    formatDisplayName(format),
                                    result.matchedCount, result.updatedCount, result.skippedCount))
                            .setPositiveButton(android.R.string.ok, null));
                    DialogUtil.applyAppFont(summary);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> showError.accept(String.valueOf(e.getMessage())));
            }
        });
    }

    static String queryDisplayName(Context context, Uri uri) {
        return UiPortsEditor.translationEntriesStore().displayName(uri.toString());
    }
}
