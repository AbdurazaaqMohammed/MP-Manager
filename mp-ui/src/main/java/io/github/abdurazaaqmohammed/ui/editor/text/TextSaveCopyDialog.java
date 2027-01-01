package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.view.ViewGroup;

import androidx.appcompat.app.AlertDialog;

import com.apk.axml.aXMLEncoder;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

/** Same-package helpers extracted from {@link TextEditorActivity}. */
final class TextSaveCopyDialog {

    private TextSaveCopyDialog() {
    }

    /** "Save a copy": pick a destination folder and write the buffer there. */
    static void pickSaveCopyDir(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text) {
        pickSaveCopyDir(host, tab, text, false);
    }

    static void pickSaveCopyDir(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, boolean isExportCopy) {
        pickSaveCopyDir(host, tab, text, isExportCopy, false);
    }

    static void pickSaveCopyDir(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, boolean isExportCopy, boolean plainXml) {
        pickSaveCopyDir(host, tab, text, isExportCopy, plainXml, false);
    }

    static void pickSaveCopyDir(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, boolean isExportCopy,
                                 boolean plainXml, boolean compiledAxml) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.preferenceKey = "text_editor_save_copy";
        FilePickerDialog picker =
                new FilePickerDialog(host, props);
        picker.setTitle(host.getString(R.string.save_copy));
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || files[0] == null) return;
            File targetDir = new File(files[0]);
            String initialName = tab.file != null ? tab.file.getName()
                    : (tab.title != null ? tab.title : "untitled.txt");
            if (initialName.endsWith(" (root)")) {
                initialName = initialName.substring(0, initialName.length() - 7);
            }
            if ((plainXml || compiledAxml)
                    && !initialName.toLowerCase(java.util.Locale.ROOT).endsWith(".xml")) {
                initialName += ".xml";
            }

            final String defaultName = initialName;
            MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
            Context dialogContext = builder.getContext();
            final TextInputLayout nameBox = MpFields.outlinedText(dialogContext, null, null, false);
            final EditText input = nameBox.getEditText();
            input.setText(defaultName);
            input.setSelection(defaultName.length());

            int pad = (int) (18 * host.getResources().getDisplayMetrics().density);
            FrameLayout container = new FrameLayout(dialogContext);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(pad);
            lp.setMarginEnd(pad);
            input.setLayoutParams(lp);
            container.addView(input);

            AlertDialog shownDialog = DialogUtil.showStyled(builder
                    .setTitle(R.string.save_copy)
                    .setMessage(targetDir.getAbsolutePath())
                    .setView(container)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                        String chosenName = input.getText().toString().trim();
                        if (chosenName.isEmpty()) chosenName = defaultName;
                        final String finalName = chosenName;
                        AppExecutors.io().execute(() -> {
                            try {
                                File dest = FileUtils.getUnusedFile(new File(targetDir, finalName));
                                if (!plainXml && !compiledAxml && !TextSaveController.canEncode(host, tab, text)) return;
                                try (OutputStream os = FileUtils.getOutputStream(dest)) {
                                    // An explicit export must not consult the source format,
                                    // even after switching tabs.
                                    if (plainXml) {
                                        OutputStreamWriter writer = new OutputStreamWriter(os, StandardCharsets.UTF_8);
                                        writer.write(text);
                                        writer.flush();
                                    } else if (compiledAxml) {
                                        os.write(new aXMLEncoder().encodeString(
                                                text, host,
                                                tab.resEntries, tab.poolEncoding));
                                    } else {
                                        TextSaveController.writeTabPayload(host, tab, text, os);
                                    }
                                }
                                // Format exports do not save changes to the source tab.
                                if (!plainXml && !compiledAxml) {
                                    tab.content = text;
                                    if (isExportCopy) {
                                        tab.exportedCopyPath = dest.getAbsolutePath();
                                        tab.modified = true;
                                    } else {
                                        tab.modified = false;
                                    }
                                }
                                AppExecutors.runOnUiIfAlive(host, () -> {
                                    host.updateTabsList();
                                    host.feedback(
                                            host.getString(R.string.saved_to_x, dest.getAbsolutePath()));
                                });
                            } catch (Exception e) {
                                AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
                            }
                        });
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            DialogUtil.applyAppFont(shownDialog);
        });
        picker.show();
    }
}
