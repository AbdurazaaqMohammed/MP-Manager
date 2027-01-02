package io.github.abdu.ui.editor.text;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;

import androidx.appcompat.app.AlertDialog;

import com.apk.axml.aXMLEncoder;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdu.app.UiPortsEditor;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.editor.DocumentSnapshot;
import io.github.abdu.domain.editor.EditorSession;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DeadManWarningDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.editor.core.FilePickerDialog;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.misc.TextFileEncoding;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Future;

import io.github.rosemoe.sora.text.Content;

/** Save orchestration and save-a-copy flows extracted from TextEditorActivity. */
final class TextEditorSaveOps {

    private TextEditorSaveOps() {}

    static void saveTabText(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text) {
        saveTabText(act, tab, text, null);
    }

    static void saveTabText(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        if (tab.tailLoading || tab.tailIncomplete) {
            act.feedback(act.getString(tab.tailIncomplete ? R.string.cannot_open_item : R.string.loading));
            return;
        }
        if (tab.fileUri == null && tab.file == null) {
            act.feedback( act.getString(R.string.editor_no_file));
            return;
        }
        if (guardTabWrite(act, tab, () -> saveTabTextAuthorized(act, tab, text, onDone))) return;
        saveTabTextAuthorized(act, tab, text, onDone);
    }

    static boolean guardTabWrite(TextEditorActivity act, TextEditorActivity.EditorTab tab, Runnable onProceed) {
        String target = tab.rootOriginalPath != null ? tab.rootOriginalPath
                : (tab.file != null ? tab.file.getAbsolutePath() : null);
        boolean needsConfirm = tab.rootOriginalPath != null
                && PrivilegeManager.Staging.needsWriteConfirm(tab.rootOriginalPath);
        return DeadManWarningDialog.guardSystemWrite(act, target, needsConfirm, onProceed);
    }

    /** One approval covers this save's backup, direct write, and elevated retry to the same target. */
    private static void saveTabTextAuthorized(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        if (!AppExecutors.isActivityAlive(act)) return;
        if (tab.file != null && tab.rootOriginalPath != null) {
            TextEditorWriteOps.saveTabTextRoot(act, tab, text, onDone);
            return;
        }
        // Plain .xml that looks like Android XML: offer to compile as AXML on save.
        if (!tab.axml && !tab.abx && isXmlFile(act, tab) && FileUtils.looksLikeAxmlText(text)) {
            AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(act)
                    .setTitle(act.getString(R.string.compile_axml_title))
                    .setMessage(act.getString(R.string.compile_axml_msg))
                    .setPositiveButton(act.getString(R.string.save_axml), (d, w) -> {
                        tab.axml = true;
                        if (act.getCurrentTab() == tab) {
                            act.axml = true;
                            UnifiedEditorFragment f = act.getFragment();
                            if (f != null) f.setAxml(true);
                        }
                        saveTabTextAuthorized(act, tab, text, onDone);
                    })
                    .setNegativeButton(act.getString(R.string.save_plain), (d, w) -> TextEditorWriteOps.writeTabText(act, tab, text, onDone))
                    .setNeutralButton(android.R.string.cancel, (d, w) -> {
                        if (onDone != null) { /* keep modified flag, don't close */ }
                    }));
            TextEditorActivity.applyDialogChrome(dialog);
            return;
        }
        TextEditorWriteOps.writeTabText(act, tab, text, onDone);
    }

    static boolean isXmlFile(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        try {
            String name = null;
            if (tab.file != null) name = tab.file.getName();
            else if (tab.title != null) name = tab.title;
            if (name == null && act.currentFile != null) name = act.currentFile.getName();
            return name != null && name.toLowerCase().endsWith(".xml");
        } catch (Exception e) {
            return false;
        }
    }

    static void backupForSave(TextEditorActivity act, File directFile, String rootOriginal) {
        try {
            if (!UiPortsPrefs.genBackup()) return;
            if (rootOriginal != null) {
                if (PrivilegeManager.Files.fileOpsOn(act) && PrivilegeManager.Files.exists(act, rootOriginal)) {
                    File bak = new File(rootOriginal + ".bak");
                    if (!bak.exists() && !PrivilegeManager.Files.exists(act, rootOriginal + ".bak")) {
                        PrivilegeManager.Files.copyFile(act, rootOriginal, rootOriginal + ".bak", true);
                        PrivilegeManager.Files.preserveTime(act, rootOriginal, rootOriginal + ".bak");
                    }
                }
            } else if (directFile != null && directFile.isFile()) {
                FileUtils.backupOnce(directFile);
            }
        } catch (Exception ignored) {
        }
    }

    /** "Save a copy": pick a destination folder and write the buffer there. */
    static void pickSaveCopyDir(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text) {
        pickSaveCopyDir(act, tab, text, false);
    }

    static void pickSaveCopyDir(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, boolean isExportCopy) {
        pickSaveCopyDir(act, tab, text, isExportCopy, false);
    }

    static void pickSaveCopyDir(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, boolean isExportCopy, boolean plainXml) {
        pickSaveCopyDir(act, tab, text, isExportCopy, plainXml, false);
    }

    static void pickSaveCopyDir(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, boolean isExportCopy,
                                 boolean plainXml, boolean compiledAxml) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.preferenceKey = "text_editor_save_copy";
        FilePickerDialog picker =
                new FilePickerDialog(act, props);
        picker.setTitle(act.getString(R.string.save_copy));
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
            MaterialAlertDialogBuilder builder = BaseDialog.builder(act);
            Context dialogContext = builder.getContext();
            final EditText input = new EditText(dialogContext);
            input.setText(defaultName);
            input.setSelection(defaultName.length());
            AppFont.applyTo(input);

            int pad = (int) (18 * act.getResources().getDisplayMetrics().density);
            FrameLayout container = new FrameLayout(dialogContext);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = pad;
            lp.rightMargin = pad;
            input.setLayoutParams(lp);
            container.addView(input);

            AlertDialog shownDialog = DialogUtil.showHorizontal(builder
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
                                if (!plainXml && !compiledAxml && !TextEditorWriteOps.canEncode(act, tab, text)) return;
                                try (OutputStream os = FileUtils.getOutputStream(dest)) {
                                    // An explicit export must not consult the source format,
                                    // even after switching tabs.
                                    if (plainXml) {
                                        OutputStreamWriter writer = new OutputStreamWriter(os, StandardCharsets.UTF_8);
                                        writer.write(text);
                                        writer.flush();
                                    } else if (compiledAxml) {
                                        os.write(new aXMLEncoder().encodeString(
                                                text, act,
                                                tab.resEntries, tab.poolEncoding));
                                    } else {
                                        TextEditorWriteOps.writeTabPayload(act, tab, text, os);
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
                                AppExecutors.runOnUiIfAlive(act, () -> {
                                    act.updateTabsList();
                                    act.feedback(
                                            act.getString(R.string.saved_to_x, dest.getAbsolutePath()));
                                });
                            } catch (Exception e) {
                                AppExecutors.runOnUiIfAlive(act, () -> new ErrorUtil(act).showError(e));
                            }
                        });
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            TextEditorActivity.applyDialogChrome(shownDialog);
        });
        picker.show();
    }

    static void saveFile(TextEditorActivity act, Runnable onDone) {
        UnifiedEditorFragment f = act.getFragment();
        if (f == null || f.getEditor() == null) {
            if (onDone != null) onDone.run();
            return;
        }
        TextEditorActivity.EditorTab tab = act.getCurrentTab();
        if (tab == null) {
            if (onDone != null) onDone.run();
            return;
        }
        if (!tab.loaded || tab.loading || tab.loadFailed) return;
        if (tab.tailLoading || tab.tailIncomplete) {
            act.feedback(act.getString(tab.tailIncomplete ? R.string.cannot_open_item : R.string.loading));
            return;
        }
        Content document = f.getEditor().getText();
        if (document.length() > TextEditorWriteOps.BACKGROUND_WRITE_CHARS && !tab.axml && !tab.abx
                && !isXmlFile(act, tab) && tab.rootOriginalPath == null) {
            savePlainDocument(act, tab, document, onDone);
        } else saveTabText(act, tab, document.toString(), onDone);
        act.updateTabsList();
        act.persistSession();
    }

    /** Shallow COW snapshot + streaming encoded output: no full-file String or byte array. */
    private static void savePlainDocument(TextEditorActivity act, TextEditorActivity.EditorTab tab, Content document, Runnable onDone) {
        if (tab.file == null && tab.fileUri == null) { act.feedback( R.string.editor_no_file); return; }
        if (guardTabWrite(act, tab, () -> savePlainDocumentAuthorized(act, tab, document, onDone))) return;
        savePlainDocumentAuthorized(act, tab, document, onDone);
    }

    private static void savePlainDocumentAuthorized(TextEditorActivity act, TextEditorActivity.EditorTab tab, Content document, Runnable onDone) {
        if (!AppExecutors.isActivityAlive(act)) return;
        Content snapshot = document.copyTextShallow();
        TextFileEncoding encoding = tab.textEncoding;
        long version = document.getDocumentVersion();
        EditorSession plainSession = tab.file != null && tab.rootOriginalPath == null
                ? act.existingSessionFor(tab) : null;
        final DocumentSnapshot repoSnapshot = plainSession != null
                ? plainSession.document().snapshot() : null;
        ProgressManager progress = new ProgressManager(act, true)
                .setOperation(R.string.saving)
                .setText(act.getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tempStage = null;
            try {
                // Validate before a provider or FileOutputStream can truncate the file.
                if (!AppExecutors.isActivityAlive(act)) return;
                progress.control().checkpoint();
                if (!TextEditorWriteOps.canEncode(act, encoding, snapshot)) {
                    return;
                }
                if (plainSession != null && repoSnapshot != null) {
                    SaveResult result = UiPortsEditor.textDocumentRepository(
                            tab.file.toPath(), () -> tab.textEncoding,
                            () -> UiPortsPrefs.genBackup(), progress.control())
                            .save(repoSnapshot).get();
                    if (result.status() == SaveResult.Status.FAILED) {
                        tab.dirtyHold = true;
                        Throwable failure = result.failure();
                        throw failure instanceof Exception ? (Exception) failure : new Exception(failure);
                    }
                    if (result.status() == SaveResult.Status.CANCELLED || progress.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(act, () -> {
                            if (!act.isDestroyed()) act.feedback(R.string.cancelled);
                        });
                        return;
                    }
                    AppExecutors.runOnUiIfAlive(act, () -> {
                        TextEditorWriteOps.applyPlainRepoSaveResultUi(act, tab, plainSession, result, encoding);
                        if (act.isDestroyed()) return;
                        act.updateTabsList();
                        act.persistSession();
                        act.feedback(R.string.saved);
                        if (onDone != null && !tab.modified) onDone.run();
                    });
                    return;
                }
                backupForSave(act, tab.file, null);
                progress.control().checkpoint();
                if (tab.file != null) {
                    File parent = tab.file.getParentFile();
                    if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                        tempStage = File.createTempFile("." + tab.file.getName() + ".", ".mp.tmp", parent);
                    }
                }
                if (tempStage != null) {
                    try (OutputStream output = FileUtils.getOutputStream(tempStage)) {
                        encoding.write(snapshot, output);
                    }
                    progress.control().checkpoint();
                    if (!tempStage.renameTo(tab.file)) {
                        try (java.io.InputStream in = new java.io.FileInputStream(tempStage);
                             OutputStream output = FileUtils.getOutputStream(tab.file)) {
                            byte[] buf = new byte[16 * 1024];
                            int n;
                            while ((n = in.read(buf)) > 0) {
                                progress.control().checkpoint();
                                output.write(buf, 0, n);
                            }
                        }
                    }
                } else {
                    progress.control().checkpoint();
                    try (OutputStream output = tab.file != null ? FileUtils.getOutputStream(tab.file)
                            : act.getContentResolver().openOutputStream(tab.fileUri, "wt")) {
                        encoding.write(snapshot, output);
                    }
                }
                progress.control().checkpoint();
                AppExecutors.runOnUiIfAlive(act, () -> {
                    tab.dirtyHold = document.getDocumentVersion() != version || !encoding.equals(tab.textEncoding);
                    TextEditorWriteOps.markSessionSavedForText(act, tab, snapshot.toString());
                    if (act.isDestroyed()) return;
                    tab.readEncoding = encoding;
                    tab.exportedCopyPath = null;
                    act.updateTabsList();
                    act.persistSession();
                    act.feedback( R.string.saved);
                    if (onDone != null && !tab.modified) onDone.run();
                });
            } catch (Exception error) {
                if (TransferCancelledException.isCancellation(error) || progress.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(act, () -> {
                        if (!act.isDestroyed()) act.feedback(R.string.cancelled);
                    });
                } else {
                    AppExecutors.runOnUiIfAlive(act, () -> {
                        if (act.isDestroyed()) return;
                        tab.dirtyHold = true;
                        act.updateTabsList();
                        TextEditorWriteOps.showSaveFallbackDialog(act, tab, snapshot.toString(), onDone, error);
                    });
                }
            } finally {
                if (tempStage != null && tempStage.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tempStage.delete();
                }
                progress.onFinished();
                progress.dismiss();
            }
        });
        progress.bindFuture(future);
    }
}