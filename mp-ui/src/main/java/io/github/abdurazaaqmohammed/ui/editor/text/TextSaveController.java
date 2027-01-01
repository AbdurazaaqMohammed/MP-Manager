package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.DocumentRepository;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.domain.editor.text.SaveRetryPolicy;
import io.github.abdurazaaqmohammed.domain.editor.text.TextCharsetRules;
import io.github.abdurazaaqmohammed.domain.editor.text.TextLineRules;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.abdurazaaqmohammed.util.text.AbxUtil;

import android.content.Intent;
import android.net.Uri;
import android.os.Looper;

import androidx.annotation.Nullable;

import androidx.appcompat.app.AlertDialog;

import com.apk.axml.aXMLEncoder;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.rosemoe.sora.text.Content;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Future;

/** Same-package helpers extracted from {@link TextEditorActivity}. */
final class TextSaveController {

    private TextSaveController() {
    }

    static void saveTabText(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text) {
        saveTabText(host, tab, text, null);
    }

    static void saveTabText(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        if (tab.tailLoading || tab.tailIncomplete) {
            host.feedback(host.getString(tab.tailIncomplete ? R.string.cannot_open_item : R.string.loading));
            return;
        }
        if (tab.fileUri == null && tab.file == null) {
            host.feedback( host.getString(R.string.editor_no_file));
            return;
        }
        if (guardTabWrite(host, tab, () -> saveTabTextAuthorized(host, tab, text, onDone))) return;
        saveTabTextAuthorized(host, tab, text, onDone);
    }

    static boolean guardTabWrite(TextEditorActivity host, TextEditorActivity.EditorTab tab, Runnable onProceed) {
        String target = tab.rootOriginalPath != null ? tab.rootOriginalPath
                : (tab.file != null ? tab.file.getAbsolutePath() : null);
        boolean needsConfirm = tab.rootOriginalPath != null
                && PrivilegeManager.Staging.needsWriteConfirm(tab.rootOriginalPath);
        return DeadManWarningDialog.guardSystemWrite(host, target, needsConfirm, onProceed);
    }

    /** One approval covers this save's backup, direct write, and elevated retry to the same target. */
    static void saveTabTextAuthorized(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        if (!AppExecutors.isActivityAlive(host)) return;
        if (tab.file != null && tab.rootOriginalPath != null) {
            saveTabTextRoot(host, tab, text, onDone);
            return;
        }
        // Plain .xml that looks like Android XML: offer to compile as AXML on save.
        if (!tab.axml && !tab.abx && host.isXmlFile(tab) && FileUtils.looksLikeAxmlText(text)) {
            AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(host)
                    .setTitle(host.getString(R.string.compile_axml_title))
                    .setMessage(host.getString(R.string.compile_axml_msg))
                    .setPositiveButton(host.getString(R.string.save_axml), (d, w) -> {
                        tab.axml = true;
                        if (host.getCurrentTab() == tab) {
                            host.axml = true;
                            UnifiedEditorFragment f = host.getFragment();
                            if (f != null) f.setAxml(true);
                        }
                        saveTabTextAuthorized(host, tab, text, onDone);
                    })
                    .setNegativeButton(host.getString(R.string.save_plain), (d, w) -> writeTabText(host, tab, text, onDone))
                    .setNeutralButton(android.R.string.cancel, (d, w) -> {
                        if (onDone != null) { /* keep modified flag, don't close */ }
                    }));
            DialogUtil.applyAppFont(dialog);
            return;
        }
        writeTabText(host, tab, text, onDone);
    }

    static void writeTabText(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        // Compiling a multi-megabyte manifest into binary XML (and the backup
        // copy that precedes it) takes seconds; doing it inline froze the UI and
        // could take the process down with it on very large files.
        if (requiresBackgroundWrite(tab, text)) {
            runWriteAsync(host, tab, text, onDone);
            return;
        }
        doWriteTabText(host, tab, text, onDone);
    }

    static boolean requiresBackgroundWrite(TextEditorActivity.EditorTab tab, String text) {
        return text == null || text.length() > BACKGROUND_WRITE_CHARS
                || tab.axml || tab.abx;
    }

    private static final int BACKGROUND_WRITE_CHARS = 64 * 1024;

    static void runWriteAsync(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        if (host.isFinishing() || host.isDestroyed()) return;
        ProgressManager pm = new ProgressManager(host, true)
                .setOperation(R.string.saving)
                .setText(host.getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                doWriteTabText(host, tab, text, onDone, pm);
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    static void doWriteTabText(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        doWriteTabText(host, tab, text, onDone, null);
    }

    static void doWriteTabText(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone, @Nullable ProgressManager pm) {
        if (!AppExecutors.isActivityAlive(host)) return;
        TextFileEncoding encoding = tab.textEncoding;
        if (!tab.axml && !tab.abx && !canEncode(host, encoding, text)) return;
        EditorSession plainSession = !tab.axml && !tab.abx && tab.file != null && tab.rootOriginalPath == null
                ? TextSessionController.existingSessionFor(host, tab) : null;
        if (plainSession != null) {
            DocumentSnapshot repoSnapshot = plainSession.document().snapshot();
            // Small plain saves move off the main thread; completion updates dirty and callbacks.
            if (Looper.myLooper() == Looper.getMainLooper()) {
                AppExecutors.io().execute(() -> runPlainRepoSave(host, tab, plainSession, repoSnapshot, encoding, text, onDone, null));
            } else {
                runPlainRepoSave(host, tab, plainSession, repoSnapshot, encoding, text, onDone,
                        pm != null ? pm.control() : null);
            }
            return;
        }
        File tempStage = null;
        try {
            if (pm != null) pm.control().checkpoint();
            backupForSave(host, tab.file, null);
            if (pm != null) pm.control().checkpoint();
            if (tab.file != null) {
                File parent = tab.file.getParentFile();
                if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                    tempStage = File.createTempFile("." + tab.file.getName() + ".", ".mp.tmp", parent);
                }
            }
            if (tempStage != null) {
                try (OutputStream os = FileUtils.getOutputStream(tempStage)) {
                    writeTabPayload(host, tab, text, os, encoding);
                }
                if (pm != null) pm.control().checkpoint();
                if (!tempStage.renameTo(tab.file)) {
                    try (java.io.InputStream in = new java.io.FileInputStream(tempStage);
                         OutputStream os = FileUtils.getOutputStream(tab.file)) {
                        byte[] buf = new byte[16 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            if (pm != null) pm.control().checkpoint();
                            os.write(buf, 0, n);
                        }
                    }
                }
            } else {
                if (pm != null) pm.control().checkpoint();
                try (OutputStream os = (tab.file == null
                        ? host.getContentResolver().openOutputStream(tab.fileUri, "wt")
                        : FileUtils.getOutputStream(tab.file))) {
                    writeTabPayload(host, tab, text, os, encoding);
                }
            }
            if (pm != null) pm.control().checkpoint();
            tab.content = text;
            tab.dirtyHold = !encoding.equals(tab.textEncoding);
            if (!tab.axml && !tab.abx) tab.readEncoding = encoding;
            tab.exportedCopyPath = null;
            AppExecutors.runOnUiIfAlive(host, () -> {
                markSessionSavedForText(host, tab, text);
                host.updateTabsList();
                host.feedback( host.getString(R.string.saved));
                if (onDone != null && !tab.modified) onDone.run();
            });
        } catch (Exception e) {
            tab.dirtyHold = true;
            tab.modified = true;
            if (TransferCancelledException.isCancellation(e) || (pm != null && pm.isCancelling())) {
                AppExecutors.runOnUiIfAlive(host, () -> host.feedback(host.getString(R.string.cancelled)));
                return;
            }
            if (handleSaveFailureElevated(host, tab, text, onDone, e)) return;
            AppExecutors.runOnUiIfAlive(host, () -> showSaveFallbackDialog(host, tab, text, onDone, e));
        } finally {
            if (tempStage != null && tempStage.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tempStage.delete();
            }
        }
    }

    static void runPlainRepoSave(TextEditorActivity host, TextEditorActivity.EditorTab tab, EditorSession session, DocumentSnapshot snapshot,
            TextFileEncoding encoding, String text, Runnable onDone, @Nullable TransferControl control) {
        try {
            if (control != null) control.checkpoint();
            DocumentRepository repository = UiPortsEditor.textDocumentRepository(
                    tab.file.toPath(), () -> tab.textEncoding,
                    () -> UiPortsPrefs.uiPrefs().genBackup(), control);
            SaveResult result = repository.save(snapshot).get();
            if (result.status() == SaveResult.Status.FAILED) {
                Throwable failure = result.failure();
                throw failure instanceof Exception ? (Exception) failure : new Exception(failure);
            }
            if (result.status() == SaveResult.Status.CANCELLED) {
                AppExecutors.runOnUiIfAlive(host, () -> {
                    if (!host.isDestroyed()) host.feedback(host.getString(R.string.cancelled));
                });
                return;
            }
            AppExecutors.runOnUiIfAlive(host, () -> {
                applyPlainRepoSaveResultUi(host, tab, session, result, encoding);
                tab.content = text;
                if (host.isDestroyed()) return;
                host.updateTabsList();
                host.persistSession();
                host.feedback(host.getString(R.string.saved));
                if (onDone != null && !tab.modified) onDone.run();
            });
        } catch (Exception e) {
            if (TransferCancelledException.isCancellation(e)
                    || (control != null && control.isCancelled())) {
                AppExecutors.runOnUiIfAlive(host, () -> {
                    if (!host.isDestroyed()) host.feedback(host.getString(R.string.cancelled));
                });
                return;
            }
            if (handleSaveFailureElevated(host, tab, text, onDone, e)) return;
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (host.isDestroyed()) return;
                tab.dirtyHold = true;
                host.updateTabsList();
                showSaveFallbackDialog(host, tab, text, onDone, e);
            });
        }
    }

    static void applyPlainRepoSaveResultUi(TextEditorActivity host, TextEditorActivity.EditorTab tab, EditorSession session, SaveResult result,
            TextFileEncoding encoding) {
        // Revision mismatch during save keeps session dirty; failure never reaches here.
        if (session.document().revision() == result.submittedRevision()) {
            session.markSaved(result.persistedRevision());
        }
        tab.dirtyHold = !encoding.equals(tab.textEncoding);
        if (!tab.axml && !tab.abx) tab.readEncoding = encoding;
        tab.exportedCopyPath = null;
        TextSessionController.syncTabDirty(host, tab);
    }

    static void markSessionSavedForText(TextEditorActivity host, TextEditorActivity.EditorTab tab, String savedText) {
        EditorSession session = TextSessionController.existingSessionFor(host, tab);
        if (session != null) {
            DocumentSnapshot current = session.document().snapshot();
            if (current.length() == savedText.length()
                    && current.region(0, current.length()).toString().contentEquals(savedText)) {
                session.markSaved(session.document().revision());
            }
            TextSessionController.syncTabDirty(host, tab);
        }
    }

    /** Retries a failed save through the elevated backend. See {@link SaveRetryPolicy}. */
    static boolean handleSaveFailureElevated(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone, Exception cause) {
        if (SaveRetryPolicy.decide(AppExecutors.isActivityAlive(host), tab.file != null,
                PrivilegeManager.Files.fileOpsOn(host)) != SaveRetryPolicy.Outcome.ESCALATE) return false;
        try {
            File tmp = new File(host.getCacheDir(), "editor_save_" + System.currentTimeMillis() + ".tmp");
            try (OutputStream os = FileUtils.getOutputStream(tmp)) {
                writeTabPayload(host, tab, text, os);
            }
            try {
                PrivilegeManager.Files.copyFile(host, tmp.getPath(), tab.file.getAbsolutePath(), true);
                if (!SaveRetryPolicy.copyVerified(PrivilegeManager.Files.exists(host, tab.file.getAbsolutePath()))) throw new IOException("copy failed");
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            tab.content = text;
            tab.dirtyHold = false;
            tab.modified = false;
            if (!tab.axml && !tab.abx) tab.readEncoding = tab.textEncoding;
            tab.exportedCopyPath = null;
            AppExecutors.runOnUiIfAlive(host, () -> {
                markSessionSavedForText(host, tab, text);
                host.updateTabsList();
                host.feedback( host.getString(R.string.saved_elevated));
                if (onDone != null && !tab.modified) onDone.run();
            });
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * Explains why a direct save is impossible and offers ways out: save a
     * copy anywhere via the folder picker, or an elevated write when root or
     * Shizuku can reach the location (Shizuku only for app-data areas, per
     * its backend rules).
     */
    static void showSaveFallbackDialog(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone, Exception cause) {
        if (host.isFinishing() || host.isDestroyed()) return;
        boolean readOnlyProvider = SaveRetryPolicy.isReadOnlyProvider(tab.file == null, tab.fileUri != null);
        String reason = readOnlyProvider
                ? host.getString(R.string.save_read_only_reason)
                : host.getString(R.string.save_denied_reason);
        String detail = TextLineRules.defaultInstance.extractExceptionCauseMessage(cause);

        boolean rootAvailable = false;
        try {
            rootAvailable = PrivilegeManager.Root.isRootMode(host)
                    && PrivilegeManager.Root.isRootAvailable(host) && tab.file != null;
        } catch (Exception ignored) {
        }
        boolean shizukuUsable = PrivilegeManager.shizuku().isGranted()
                && tab.file != null
                && PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(tab.file);

        MaterialAlertDialogBuilder b = BaseDialog.builder(host)
                .setTitle(R.string.save_denied_title)
                .setMessage(detail + reason)
                .setPositiveButton(R.string.save_copy, (d, w) -> TextSaveCopyDialog.pickSaveCopyDir(host, tab, text))
                .setNegativeButton(android.R.string.cancel, null);
        if (rootAvailable || shizukuUsable) {
            b.setNeutralButton(R.string.save_elevated, (d, w) -> {
                if (!handleSaveFailureElevated(host, tab, text, onDone, cause)) {
                    new ErrorUtil(host).showError(cause);
                }
            });
        }
        AlertDialog dialog = DialogUtil.showStyled(b);
    }

    static Charset resolveTabCharset(@Nullable TextEditorActivity.EditorTab tab) {
        if (tab == null) {
            return StandardCharsets.UTF_8;
        }
        return Charset.forName(TextCharsetRules.defaultInstance.fallbackCharset(tab.charset));
    }

    static byte[] encodeTabPayload(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text) throws Exception {
        if (tab.axml) return new aXMLEncoder().encodeString(text, host, tab.resEntries, tab.poolEncoding);
        if (tab.abx) return AbxUtil.encodeString(text);
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        tab.textEncoding.write(text, output);
        return output.toByteArray();
    }

    static String tabText(TextEditorActivity.EditorTab tab) {
        return tab.document != null ? tab.document.toString() : (tab.content == null ? "" : tab.content);
    }

    static void writeTabPayload(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, OutputStream output) throws Exception {
        writeTabPayload(host, tab, text, output, tab.textEncoding);
    }

    static void writeTabPayload(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, OutputStream output, TextFileEncoding encoding) throws Exception {
        if (tab.axml || tab.abx) output.write(encodeTabPayload(host, tab, text));
        else encoding.write(text, output);
    }

    static boolean canEncode(TextEditorActivity host, TextEditorActivity.EditorTab tab, CharSequence text) {
        if (tab.axml || tab.abx) return true;
        return canEncode(host, tab.textEncoding, text);
    }

    static boolean canEncode(TextEditorActivity host, TextFileEncoding encoding, CharSequence text) {
        try {
            encoding.validate(text);
            return true;
        } catch (IOException error) {
            AppExecutors.runOnUiIfAlive(host, () -> host.feedback(
                    host.getString(R.string.editor_encoding_unrepresentable, encoding.displayName())));
            return false;
        }
    }

    static void saveTabTextRoot(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text) {
        saveTabTextRoot(host, tab, text, null);
    }

    static void saveTabTextRoot(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        if (requiresBackgroundWrite(tab, text)) {
            if (host.isFinishing() || host.isDestroyed()) return;
            ProgressManager pm = new ProgressManager(host, true)
                    .setOperation(R.string.saving)
                    .setText(host.getString(R.string.saving))
                    .setCancellable(true)
                    .setHideable(false)
                    .show();
            Future<?> future = AppExecutors.io().submit(() -> {
                try {
                    saveTabTextRootInline(host, tab, text, onDone, pm);
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
            return;
        }
        saveTabTextRootInline(host, tab, text, onDone, null);
    }

    static void saveTabTextRootInline(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        saveTabTextRootInline(host, tab, text, onDone, null);
    }

    static void saveTabTextRootInline(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone, @Nullable ProgressManager pm) {
        if (!canEncode(host, tab, text)) return;
        File tempStage = null;
        try {
            if (pm != null) pm.control().checkpoint();
            backupForSave(host, tab.file, tab.rootOriginalPath);
            if (pm != null) pm.control().checkpoint();
            File parent = tab.file != null ? tab.file.getParentFile() : null;
            if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                tempStage = File.createTempFile("." + tab.file.getName() + ".", ".mp.tmp", parent);
                try (OutputStream os = FileUtils.getOutputStream(tempStage)) {
                    writeTabPayload(host, tab, text, os);
                }
                if (pm != null) pm.control().checkpoint();
                if (!tempStage.renameTo(tab.file)) {
                    try (OutputStream os = FileUtils.getOutputStream(tab.file)) {
                        writeTabPayload(host, tab, text, os);
                    }
                }
            } else {
                try (OutputStream os = FileUtils.getOutputStream(tab.file)) {
                    writeTabPayload(host, tab, text, os);
                }
            }
            if (pm != null) pm.control().checkpoint();
        } catch (Exception e) {
            tab.dirtyHold = true;
            tab.modified = true;
            if (TransferCancelledException.isCancellation(e) || (pm != null && pm.isCancelling())) {
                AppExecutors.runOnUiIfAlive(host, () -> host.feedback(host.getString(R.string.cancelled)));
            } else {
                AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
            }
            return;
        } finally {
            if (tempStage != null && tempStage.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tempStage.delete();
            }
        }
        tab.content = text;
        if (!tab.axml && !tab.abx) tab.readEncoding = tab.textEncoding;
        AppExecutors.runOnUiIfAlive(host, () -> host.feedback( host.getString(R.string.editor_writing_root)));
        AppExecutors.io().execute(() -> {
            try {
                if (text.isEmpty() && originalKnownNonEmpty(host, tab)) {
                    String target = tab.rootOriginalPath;
                    AppExecutors.runOnUiIfAlive(host, () -> DialogUtil.showStyled(BaseDialog.builder(host)
                            .setTitle(host.getString(R.string.editor_overwrite_empty))
                            .setMessage(host.getString(R.string.editor_overwrite_empty_msg, target))
                            .setPositiveButton(host.getString(R.string.editor_overwrite), (d, w) -> AppExecutors.io().execute(() -> doRootWriteBack(host, tab, text, onDone)))
                            .setNegativeButton(android.R.string.cancel, null)));
                    return;
                }
                doRootWriteBack(host, tab, text, onDone);
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
            }
        });
    }

    static boolean originalKnownNonEmpty(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        try {
            if (tab.rootOriginalPath == null) {
                File f = tab.file;
                return f != null && f.isFile() && f.length() > 0;
            }
            return PrivilegeManager.Files.getSize(host, tab.rootOriginalPath) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    static void doRootWriteBack(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text) {
        doRootWriteBack(host, tab, text, null);
    }

    static void doRootWriteBack(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        try {
            PrivilegeManager.Staging.writeBack(host, tab.file, tab.rootOriginalPath);
            AppExecutors.runOnUiIfAlive(host, () -> {
                tab.dirtyHold = false;
                markSessionSavedForText(host, tab, text);
                tab.modified = false;
                TextSessionController.syncTabDirty(host, tab);
                tab.exportedCopyPath = null;
                host.updateTabsList();
                host.persistSession();
                host.feedback( host.getString(R.string.editor_saved_root));
                if (onDone != null && !tab.modified) onDone.run();
            });
        } catch (Exception e) {
            AppExecutors.runOnUiIfAlive(host, () -> new ErrorUtil(host).showError(e));
        }
    }

    static void backupForSave(TextEditorActivity host, File directFile, String rootOriginal) {
        try {
            if (!UiPortsPrefs.uiPrefs().genBackup()) return;
            if (rootOriginal != null) {
                if (PrivilegeManager.Files.fileOpsOn(host) && PrivilegeManager.Files.exists(host, rootOriginal)) {
                    File bak = new File(rootOriginal + ".bak");
                    if (!bak.exists() && !PrivilegeManager.Files.exists(host, rootOriginal + ".bak")) {
                        PrivilegeManager.Files.copyFile(host, rootOriginal, rootOriginal + ".bak", true);
                        PrivilegeManager.Files.preserveTime(host, rootOriginal, rootOriginal + ".bak");
                    }
                }
            } else if (directFile != null && directFile.isFile()) {
                FileUtils.backupOnce(directFile);
            }
        } catch (Exception ignored) {
        }
    }

    static void saveFile(TextEditorActivity host) {
        UnifiedEditorFragment f = host.getFragment();
        if (f == null || f.getEditor() == null) return;
        TextEditorActivity.EditorTab tab = host.getCurrentTab();
        if (tab == null) return;
        saveFile(host, null);
    }

    static void saveButtonFlow(TextEditorActivity host) {
        UnifiedEditorFragment f = host.getFragment();
        TextEditorActivity.EditorTab tab = host.getCurrentTab();
        if (f == null || f.getEditor() == null || tab == null) return;
        saveFile(host, () -> {
            try {
                if (host.isFinishing() || host.isDestroyed()) return;
                if (tab.zipFilePath == null || tab.zipFilePath.isEmpty()) return;
                if (tab.file == null || !tab.file.isFile()) return;
                if (!new File(tab.zipFilePath).isFile()) return;
                tab.pendingArchiveUpdate = true;
                host.persistSession();
            } catch (Exception ignored) {}
        });
    }

    static void finishWithArchiveResult(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        if (tab == null) return;
        host.manualFinish = true;
        Uri dataUri = tab.fileUri != null ? tab.fileUri
                : (tab.file != null ? Uri.fromFile(tab.file)
                : (host.currentFile != null ? Uri.fromFile(host.currentFile) : null));
        Intent resultIntent = new Intent();
        if (dataUri != null) {
            resultIntent.setData(dataUri);
            resultIntent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        if (tab.zipFilePath != null) resultIntent.putExtra("zipFilePath", tab.zipFilePath);
        if (tab.zipEntryPath != null) resultIntent.putExtra("zipEntryPath", tab.zipEntryPath);
        host.setEditorResult(757, resultIntent);
        host.finish();
    }

    static void saveFile(TextEditorActivity host, Runnable onDone) {
        UnifiedEditorFragment f = host.getFragment();
        if (f == null || f.getEditor() == null) {
            if (onDone != null) onDone.run();
            return;
        }
        TextEditorActivity.EditorTab tab = host.getCurrentTab();
        if (tab == null) {
            if (onDone != null) onDone.run();
            return;
        }
        if (!tab.loaded || tab.loading || tab.loadFailed) return;
        if (tab.tailLoading || tab.tailIncomplete) {
            host.feedback(host.getString(tab.tailIncomplete ? R.string.cannot_open_item : R.string.loading));
            return;
        }
        Content document = f.getEditor().getText();
        if (document.length() > BACKGROUND_WRITE_CHARS && !tab.axml && !tab.abx
                && !host.isXmlFile(tab) && tab.rootOriginalPath == null) {
            savePlainDocument(host, tab, document, onDone);
        } else saveTabText(host, tab, document.toString(), onDone);
        host.updateTabsList();
        host.persistSession();
    }

    /** Shallow COW snapshot + streaming encoded output: no full-file String or byte array. */
    static void savePlainDocument(TextEditorActivity host, TextEditorActivity.EditorTab tab, Content document, Runnable onDone) {
        if (tab.file == null && tab.fileUri == null) { host.feedback( R.string.editor_no_file); return; }
        if (guardTabWrite(host, tab, () -> savePlainDocumentAuthorized(host, tab, document, onDone))) return;
        savePlainDocumentAuthorized(host, tab, document, onDone);
    }

    static void savePlainDocumentAuthorized(TextEditorActivity host, TextEditorActivity.EditorTab tab, Content document, Runnable onDone) {
        if (!AppExecutors.isActivityAlive(host)) return;
        Content snapshot = document.copyTextShallow();
        TextFileEncoding encoding = tab.textEncoding;
        long version = document.getDocumentVersion();
        EditorSession plainSession = tab.file != null && tab.rootOriginalPath == null
                ? TextSessionController.existingSessionFor(host, tab) : null;
        final DocumentSnapshot repoSnapshot = plainSession != null
                ? plainSession.document().snapshot() : null;
        ProgressManager progress = new ProgressManager(host, true)
                .setOperation(R.string.saving)
                .setText(host.getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tempStage = null;
            try {
                // Validate before a provider or FileOutputStream can truncate the file.
                if (!AppExecutors.isActivityAlive(host)) return;
                progress.control().checkpoint();
                if (!canEncode(host, encoding, snapshot)) {
                    return;
                }
                if (plainSession != null && repoSnapshot != null) {
                    SaveResult result = UiPortsEditor.textDocumentRepository(
                            tab.file.toPath(), () -> tab.textEncoding,
                            () -> UiPortsPrefs.uiPrefs().genBackup(), progress.control())
                            .save(repoSnapshot).get();
                    if (result.status() == SaveResult.Status.FAILED) {
                        tab.dirtyHold = true;
                        Throwable failure = result.failure();
                        throw failure instanceof Exception ? (Exception) failure : new Exception(failure);
                    }
                    if (result.status() == SaveResult.Status.CANCELLED || progress.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(host, () -> {
                            if (!host.isDestroyed()) host.feedback(R.string.cancelled);
                        });
                        return;
                    }
                    AppExecutors.runOnUiIfAlive(host, () -> {
                        applyPlainRepoSaveResultUi(host, tab, plainSession, result, encoding);
                        if (host.isDestroyed()) return;
                        host.updateTabsList();
                        host.persistSession();
                        host.feedback(R.string.saved);
                        if (onDone != null && !tab.modified) onDone.run();
                    });
                    return;
                }
                backupForSave(host, tab.file, null);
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
                            : host.getContentResolver().openOutputStream(tab.fileUri, "wt")) {
                        encoding.write(snapshot, output);
                    }
                }
                progress.control().checkpoint();
                AppExecutors.runOnUiIfAlive(host, () -> {
                    tab.dirtyHold = document.getDocumentVersion() != version || !encoding.equals(tab.textEncoding);
                    markSessionSavedForText(host, tab, snapshot.toString());
                    if (host.isDestroyed()) return;
                    tab.readEncoding = encoding;
                    tab.exportedCopyPath = null;
                    host.updateTabsList();
                    host.persistSession();
                    host.feedback( R.string.saved);
                    if (onDone != null && !tab.modified) onDone.run();
                });
            } catch (Exception error) {
                if (TransferCancelledException.isCancellation(error) || progress.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(host, () -> {
                        if (!host.isDestroyed()) host.feedback(R.string.cancelled);
                    });
                } else {
                    AppExecutors.runOnUiIfAlive(host, () -> {
                        if (host.isDestroyed()) return;
                        tab.dirtyHold = true;
                        host.updateTabsList();
                        showSaveFallbackDialog(host, tab, snapshot.toString(), onDone, error);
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
