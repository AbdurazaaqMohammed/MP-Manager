package io.github.abdurazaaqmohammed.ui.apk.translation;

import io.github.abdurazaaqmohammed.re.api.ReGatewayHolder;
import io.github.abdurazaaqmohammed.re.api.TranslationExportService;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Dialog for exporting strings from an APK's strings.xml for translation.
 * Shows format selection (JSON/MTD) and performs the export.
 */
public class TranslationExportDialog {

    private final AppCompatActivity activity;
    private final DialogUtil dialogUtil;
    private final ActivityResultLauncher<Intent> dirPickerLauncher;
    private File selectedApkFile;
    private TranslationExportService.StringEntry[] entries;
    /** Set while the export dialog is open, so the picker can fill the right field. */
    private TextInputEditText outputPathTarget;

    public TranslationExportDialog(AppCompatActivity activity) {
        this.activity = activity;
        this.dialogUtil = new DialogUtil(activity);
        // Single launcher for directory picker; registered once
        this.dirPickerLauncher = activity.registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri treeUri = result.getData().getData();
                        if (treeUri != null && outputPathTarget != null) {
                            String path = getPathFromTreeUri(treeUri);
                            if (path != null) outputPathTarget.setText(path);
                        }
                    }
                });
    }

    // Anchored at the host bottom bar when the host has one; hosts
    // without one fall through to MpFeedback's unanchored path.
    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@StringRes int messageRes) {
        feedback(activity.getString(messageRes));
    }

    /**
     * Shows the translation export dialog.
     * @param apkFile The APK file to export strings from
     */
    public void show(File apkFile) {
        this.selectedApkFile = apkFile;

        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_translation_export, null);

        TextInputEditText outputPathInput = view.findViewById(R.id.translation_output_path);
        MaterialAutoCompleteTextView formatInput = view.findViewById(R.id.translation_format_spinner);
        Button browseButton = view.findViewById(R.id.translation_browse_button);
        outputPathTarget = outputPathInput;

        // Set default output path to Downloads/MP Manager
        File downloadsDir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), "MP Manager");
        if (!downloadsDir.exists()) downloadsDir.mkdirs();
        outputPathInput.setText(downloadsDir.getAbsolutePath());

        // Setup format selector
        String[] formats = {"JSON", "MTD"};
        formatInput.setSimpleItems(formats);
        formatInput.setText(formats[0], false); // Default to JSON

        // Browse button to pick output directory
        browseButton.setOnClickListener(v ->
                dialogUtil.pickDirectory(activity, outputPathInput, dirPickerLauncher));

        AlertDialog dialog = dialogUtil.getDialogBuilder()
                .setTitle(R.string.export_strings)
                .setView(view)
                .setPositiveButton(R.string.export, (dialogInterface, which) -> {
                    CharSequence outputCs = outputPathInput.getText();
                    String outputPath = outputCs == null ? "" : outputCs.toString().trim();
                    CharSequence formatCs = formatInput.getText();
                    String format = (formatCs == null || formatCs.toString().trim().isEmpty())
                            ? "json" : formatCs.toString().trim().toLowerCase(Locale.US);

                    if (outputPath.isEmpty()) {
                        feedback(R.string.invalid_file_path);
                        return;
                    }

                    File outputDir = new File(outputPath);
                    if (!outputDir.exists()) {
                        if (!outputDir.mkdirs()) {
                            feedback(R.string.cannot_create_directory);
                            return;
                        }
                    }

                    performExport(outputDir, format);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .setOnDismissListener(d -> outputPathTarget = null)
                .show();
        KeyboardUtil.resizeForIme(dialog);
    }

    /** Performs the actual export in a background thread. */
    private void performExport(File outputDir, String format) {
        AppExecutors.io().execute(() -> {
            try {
                TranslationExportService.ExportResult result =
                        ReGatewayHolder.gateway().translationExportService().exportStrings(
                                activity, selectedApkFile, format.toLowerCase(), outputDir);

                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (result.success) {
                        feedback(activity.getString(R.string.exported_x,
                                result.exportedFile.getAbsolutePath()));
                        outputPathTarget = null;
                    } else {
                        new ErrorUtil(activity).showError(new Exception(result.errorMessage));
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () -> new ErrorUtil(activity).showError(e));
            }
        });
    }

    /**
     * Creates a simple preview of the strings to be exported.
     */
    public void showPreviewDialog(File apkFile) {
        this.selectedApkFile = apkFile;

        AppExecutors.io().execute(() -> {
            try {
                List<TranslationExportService.StringEntry> entries =
                        extractStringsPreview(apkFile);
                this.entries = entries.toArray(new TranslationExportService.StringEntry[0]);

                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (this.entries == null || this.entries.length == 0) {
                        dialogUtil.getDialogBuilder()
                                .setTitle(R.string.export_strings)
                                .setMessage(R.string.nothing_to_export)
                                .setPositiveButton(android.R.string.ok, null)
                                .show();
                        return;
                    }

                    View view = LayoutInflater.from(activity).inflate(R.layout.dialog_translation_preview, null);
                    TextView previewText = view.findViewById(R.id.translation_preview_text);
                    TextView countText = view.findViewById(R.id.translation_count);

                    StringBuilder sb = new StringBuilder();
                    int maxLines = Math.min(this.entries.length, 50);
                    for (int i = 0; i < maxLines; i++) {
                        TranslationExportService.StringEntry entry = this.entries[i];
                        sb.append(entry.name).append(" = ").append(entry.value).append('\n');
                    }
                    if (this.entries.length > maxLines) {
                        sb.append("... ")
                                .append(activity.getString(R.string.x_more_strings,
                                        this.entries.length - maxLines));
                    }

                    previewText.setText(sb.toString());
                    countText.setText(activity.getString(R.string.x_strings_found, this.entries.length));

                    dialogUtil.getDialogBuilder()
                            .setTitle(R.string.export_strings)
                            .setMessage(R.string.exporting)
                            .setView(view)
                            .setPositiveButton(R.string.export, (dialog, which) -> show(selectedApkFile))
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(activity, () ->
                        new ErrorUtil(activity).showError(e));
            }
        });
    }

    private List<TranslationExportService.StringEntry> extractStringsPreview(File apkFile) throws Exception {
        return ReGatewayHolder.gateway().translationExportService().extractStringsFromApk(activity, apkFile);
    }

    /**
     * Best-effort conversion of a picked document tree to a filesystem path. SAF trees are not
     * paths, so when no volume can be mapped the primary volume root is used: the export only
     * needs a writable directory, and SAF-granted access is not required for one the user picks
     * by path in the field above.
     */
    private String getPathFromTreeUri(Uri treeUri) {
        String path = treeUri.getPath();
        if (path == null) return null;
        // content://com.android.externalstorage.documents/tree/primary:Download
        int marker = path.indexOf(':');
        if (marker >= 0 && marker < path.length() - 1) {
            String relative = path.substring(marker + 1);
            File primary = Environment.getExternalStorageDirectory();
            return primary == null ? null : new File(primary, relative).getAbsolutePath();
        }
        File doc = new File(path);
        return doc.getAbsolutePath();
    }
}
