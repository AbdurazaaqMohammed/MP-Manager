package io.github.abdu.ui.editor.text;

import android.os.Looper;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.apk.axml.aXMLEncoder;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdu.app.UiPortsEditor;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.editor.DocumentRepository;
import io.github.abdu.domain.editor.DocumentSnapshot;
import io.github.abdu.domain.editor.EditorSession;
import io.github.abdu.domain.editor.SaveResult;
import io.github.abdu.domain.editor.text.TextCharsetRules;
import io.github.abdu.domain.editor.text.TextLineRules;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DeadManWarningDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.io.TransferControl;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.misc.TextFileEncoding;
import io.github.abdu.util.text.AbxUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Future;

/** Tab write engine and payload encode helpers extracted from TextEditorActivity. */
final class TextEditorWriteOps {
    private TextEditorWriteOps() {}

    static void writeTabText(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        // Compiling a multi-megabyte manifest into binary XML (and the backup
        // copy that precedes it) takes seconds; doing it inline froze the UI and
        // could take the process down with it on very large files.
        if (requiresBackgroundWrite(tab, text)) {
            runWriteAsync(act, tab, text, onDone);
            return;
        }
        doWriteTabText(act, tab, text, onDone);
    }

    static boolean requiresBackgroundWrite(TextEditorActivity.EditorTab tab, String text) {
        return text == null || text.length() > BACKGROUND_WRITE_CHARS
                || tab.axml || tab.abx;
    }

    static final int BACKGROUND_WRITE_CHARS = 64 * 1024;

    private static void runWriteAsync(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        if (act.isFinishing() || act.isDestroyed()) return;
        ProgressManager pm = new ProgressManager(act, true)
                .setOperation(R.string.saving)
                .setText(act.getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                doWriteTabText(act, tab, text, onDone, pm);
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private static void doWriteTabText(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        doWriteTabText(act, tab, text, onDone, null);
    }

    private static void doWriteTabText(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone, @Nullable ProgressManager pm) {
        if (!AppExecutors.isActivityAlive(act)) return;
        TextFileEncoding encoding = tab.textEncoding;
        if (!tab.axml && !tab.abx && !canEncode(act, encoding, text)) return;
        EditorSession plainSession = !tab.axml && !tab.abx && tab.file != null && tab.rootOriginalPath == null
                ? act.existingSessionFor(tab) : null;
        if (plainSession != null) {
            DocumentSnapshot repoSnapshot = plainSession.document().snapshot();
            // Small plain saves move off the main thread; completion updates dirty and callbacks.
            if (Looper.myLooper() == Looper.getMainLooper()) {
                AppExecutors.io().execute(() -> runPlainRepoSave(act, tab, plainSession, repoSnapshot, encoding, text, onDone, null));
            } else {
                runPlainRepoSave(act, tab, plainSession, repoSnapshot, encoding, text, onDone,
                        pm != null ? pm.control() : null);
            }
            return;
        }
        File tempStage = null;
        try {
            if (pm != null) pm.control().checkpoint();
            TextEditorSaveOps.backupForSave(act, tab.file, null);
            if (pm != null) pm.control().checkpoint();
            if (tab.file != null) {
                File parent = tab.file.getParentFile();
                if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                    tempStage = File.createTempFile("." + tab.file.getName() + ".", ".mp.tmp", parent);
                }
            }
            if (tempStage != null) {
                try (OutputStream os = FileUtils.getOutputStream(tempStage)) {
                    writeTabPayload(act, tab, text, os, encoding);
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
                        ? act.getContentResolver().openOutputStream(tab.fileUri, "wt")
                        : FileUtils.getOutputStream(tab.file))) {
                    writeTabPayload(act, tab, text, os, encoding);
                }
            }
            if (pm != null) pm.control().checkpoint();
            tab.content = text;
            tab.dirtyHold = !encoding.equals(tab.textEncoding);
            if (!tab.axml && !tab.abx) tab.readEncoding = encoding;
            tab.exportedCopyPath = null;
            AppExecutors.runOnUiIfAlive(act, () -> {
                markSessionSavedForText(act, tab, text);
                act.updateTabsList();
                act.feedback( act.getString(R.string.saved));
                if (onDone != null && !tab.modified) onDone.run();
            });
        } catch (Exception e) {
            tab.dirtyHold = true;
            tab.modified = true;
            if (TransferCancelledException.isCancellation(e) || (pm != null && pm.isCancelling())) {
                AppExecutors.runOnUiIfAlive(act, () -> act.feedback(act.getString(R.string.cancelled)));
                return;
            }
            if (handleSaveFailureElevated(act, tab, text, onDone, e)) return;
            AppExecutors.runOnUiIfAlive(act, () -> showSaveFallbackDialog(act, tab, text, onDone, e));
        } finally {
            if (tempStage != null && tempStage.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tempStage.delete();
            }
        }
    }

    private static void runPlainRepoSave(TextEditorActivity act, TextEditorActivity.EditorTab tab, EditorSession session, DocumentSnapshot snapshot,
            TextFileEncoding encoding, String text, Runnable onDone, @Nullable TransferControl control) {
        try {
            if (control != null) control.checkpoint();
            DocumentRepository repository = UiPortsEditor.textDocumentRepository(
                    tab.file.toPath(), () -> tab.textEncoding,
                    () -> UiPortsPrefs.genBackup(), control);
            SaveResult result = repository.save(snapshot).get();
            if (result.status() == SaveResult.Status.FAILED) {
                Throwable failure = result.failure();
                throw failure instanceof Exception ? (Exception) failure : new Exception(failure);
            }
            if (result.status() == SaveResult.Status.CANCELLED) {
                AppExecutors.runOnUiIfAlive(act, () -> {
                    if (!act.isDestroyed()) act.feedback(act.getString(R.string.cancelled));
                });
                return;
            }
            AppExecutors.runOnUiIfAlive(act, () -> {
                applyPlainRepoSaveResultUi(act, tab, session, result, encoding);
                tab.content = text;
                if (act.isDestroyed()) return;
                act.updateTabsList();
                act.persistSession();
                act.feedback(act.getString(R.string.saved));
                if (onDone != null && !tab.modified) onDone.run();
            });
        } catch (Exception e) {
            if (TransferCancelledException.isCancellation(e)
                    || (control != null && control.isCancelled())) {
                AppExecutors.runOnUiIfAlive(act, () -> {
                    if (!act.isDestroyed()) act.feedback(act.getString(R.string.cancelled));
                });
                return;
            }
            if (handleSaveFailureElevated(act, tab, text, onDone, e)) return;
            AppExecutors.runOnUiIfAlive(act, () -> {
                if (act.isDestroyed()) return;
                tab.dirtyHold = true;
                act.updateTabsList();
                showSaveFallbackDialog(act, tab, text, onDone, e);
            });
        }
    }

    static void applyPlainRepoSaveResultUi(TextEditorActivity act, TextEditorActivity.EditorTab tab, EditorSession session, SaveResult result,
            TextFileEncoding encoding) {
        // Revision mismatch during save keeps session dirty; failure never reaches here.
        if (session.document().revision() == result.submittedRevision()) {
            session.markSaved(result.persistedRevision());
        }
        tab.dirtyHold = !encoding.equals(tab.textEncoding);
        if (!tab.axml && !tab.abx) tab.readEncoding = encoding;
        tab.exportedCopyPath = null;
        act.syncTabDirty(tab);
    }

    static void markSessionSavedForText(TextEditorActivity act, TextEditorActivity.EditorTab tab, String savedText) {
        EditorSession session = act.existingSessionFor(tab);
        if (session != null) {
            DocumentSnapshot current = session.document().snapshot();
            if (current.length() == savedText.length()
                    && current.region(0, current.length()).toString().contentEquals(savedText)) {
                session.markSaved(session.document().revision());
            }
            act.syncTabDirty(tab);
        }
    }

    /**
     * The direct write failed (read-only grant from a sharing app, or a
     * storage volume that denies writes). When an elevated backend is active
     * and the tab maps to a real path, retry the write through it before
     * showing the fallback dialog.
     *
     * @return true when the elevated write succeeded
     */
    private static boolean handleSaveFailureElevated(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone, Exception cause) {
        if (!AppExecutors.isActivityAlive(act) || tab.file == null || !PrivilegeManager.Files.fileOpsOn(act)) return false;
        try {
            File tmp = new File(act.getCacheDir(), "editor_save_" + System.currentTimeMillis() + ".tmp");
            try (OutputStream os = FileUtils.getOutputStream(tmp)) {
                writeTabPayload(act, tab, text, os);
            }
            try {
                PrivilegeManager.Files.copyFile(act, tmp.getPath(), tab.file.getAbsolutePath(), true);
                if (!PrivilegeManager.Files.exists(act, tab.file.getAbsolutePath())) throw new IOException("copy failed");
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            tab.content = text;
            tab.dirtyHold = false;
            tab.modified = false;
            if (!tab.axml && !tab.abx) tab.readEncoding = tab.textEncoding;
            tab.exportedCopyPath = null;
            AppExecutors.runOnUiIfAlive(act, () -> {
                markSessionSavedForText(act, tab, text);
                act.updateTabsList();
                act.feedback( act.getString(R.string.saved_elevated));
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
    static void showSaveFallbackDialog(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone, Exception cause) {
        if (act.isFinishing() || act.isDestroyed()) return;
        boolean readOnlyProvider = tab.file == null && tab.fileUri != null;
        String reason = readOnlyProvider
                ? act.getString(R.string.save_read_only_reason)
                : act.getString(R.string.save_denied_reason);
        String detail = TextLineRules.defaultInstance.extractExceptionCauseMessage(cause);

        boolean rootAvailable = false;
        try {
            rootAvailable = PrivilegeManager.Root.isRootMode(act)
                    && PrivilegeManager.Root.isRootAvailable(act) && tab.file != null;
        } catch (Exception ignored) {
        }
        boolean shizukuUsable = PrivilegeManager.shizuku().isGranted()
                && tab.file != null
                && PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(tab.file);

        MaterialAlertDialogBuilder b = BaseDialog.builder(act)
                .setTitle(R.string.save_denied_title)
                .setMessage(detail + reason)
                .setPositiveButton(R.string.save_copy, (d, w) -> TextEditorSaveOps.pickSaveCopyDir(act, tab, text))
                .setNegativeButton(android.R.string.cancel, null);
        if (rootAvailable || shizukuUsable) {
            b.setNeutralButton(R.string.save_elevated, (d, w) -> {
                if (!handleSaveFailureElevated(act, tab, text, onDone, cause)) {
                    new ErrorUtil(act).showError(cause);
                }
            });
        }
        AlertDialog dialog = DialogUtil.showHorizontal(b);
        TextEditorActivity.applyDialogChrome(dialog);
    }

    static Charset resolveTabCharset(@Nullable TextEditorActivity.EditorTab tab) {
        if (tab == null) {
            return StandardCharsets.UTF_8;
        }
        return Charset.forName(TextCharsetRules.defaultInstance.fallbackCharset(tab.charset));
    }

    private static byte[] encodeTabPayload(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text) throws Exception {
        if (tab.axml) return new aXMLEncoder().encodeString(text, act, tab.resEntries, tab.poolEncoding);
        if (tab.abx) return AbxUtil.encodeString(text);
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        tab.textEncoding.write(text, output);
        return output.toByteArray();
    }

    static void writeTabPayload(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, OutputStream output) throws Exception {
        writeTabPayload(act, tab, text, output, tab.textEncoding);
    }

    private static void writeTabPayload(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, OutputStream output, TextFileEncoding encoding) throws Exception {
        if (tab.axml || tab.abx) output.write(encodeTabPayload(act, tab, text));
        else encoding.write(text, output);
    }

    static boolean canEncode(TextEditorActivity act, TextEditorActivity.EditorTab tab, CharSequence text) {
        if (tab.axml || tab.abx) return true;
        return canEncode(act, tab.textEncoding, text);
    }

    static boolean canEncode(TextEditorActivity act, TextFileEncoding encoding, CharSequence text) {
        try {
            encoding.validate(text);
            return true;
        } catch (IOException error) {
            AppExecutors.runOnUiIfAlive(act, () -> act.feedback(
                    act.getString(R.string.editor_encoding_unrepresentable, encoding.displayName())));
            return false;
        }
    }

    private static void saveTabTextRoot(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text) {
        saveTabTextRoot(act, tab, text, null);
    }

    static void saveTabTextRoot(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        if (requiresBackgroundWrite(tab, text)) {
            if (act.isFinishing() || act.isDestroyed()) return;
            ProgressManager pm = new ProgressManager(act, true)
                    .setOperation(R.string.saving)
                    .setText(act.getString(R.string.saving))
                    .setCancellable(true)
                    .setHideable(false)
                    .show();
            Future<?> future = AppExecutors.io().submit(() -> {
                try {
                    saveTabTextRootInline(act, tab, text, onDone, pm);
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
            return;
        }
        saveTabTextRootInline(act, tab, text, onDone, null);
    }

    private static void saveTabTextRootInline(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        saveTabTextRootInline(act, tab, text, onDone, null);
    }

    private static void saveTabTextRootInline(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone, @Nullable ProgressManager pm) {
        if (!canEncode(act, tab, text)) return;
        File tempStage = null;
        try {
            if (pm != null) pm.control().checkpoint();
            TextEditorSaveOps.backupForSave(act, tab.file, tab.rootOriginalPath);
            if (pm != null) pm.control().checkpoint();
            File parent = tab.file != null ? tab.file.getParentFile() : null;
            if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                tempStage = File.createTempFile("." + tab.file.getName() + ".", ".mp.tmp", parent);
                try (OutputStream os = FileUtils.getOutputStream(tempStage)) {
                    writeTabPayload(act, tab, text, os);
                }
                if (pm != null) pm.control().checkpoint();
                if (!tempStage.renameTo(tab.file)) {
                    try (OutputStream os = FileUtils.getOutputStream(tab.file)) {
                        writeTabPayload(act, tab, text, os);
                    }
                }
            } else {
                try (OutputStream os = FileUtils.getOutputStream(tab.file)) {
                    writeTabPayload(act, tab, text, os);
                }
            }
            if (pm != null) pm.control().checkpoint();
        } catch (Exception e) {
            tab.dirtyHold = true;
            tab.modified = true;
            if (TransferCancelledException.isCancellation(e) || (pm != null && pm.isCancelling())) {
                AppExecutors.runOnUiIfAlive(act, () -> act.feedback(act.getString(R.string.cancelled)));
            } else {
                AppExecutors.runOnUiIfAlive(act, () -> new ErrorUtil(act).showError(e));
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
        AppExecutors.runOnUiIfAlive(act, () -> act.feedback( act.getString(R.string.editor_writing_root)));
        AppExecutors.io().execute(() -> {
            try {
                if (text.isEmpty() && originalKnownNonEmpty(act, tab)) {
                    String target = tab.rootOriginalPath;
                    AppExecutors.runOnUiIfAlive(act, () -> TextEditorActivity.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(act)
                            .setTitle(act.getString(R.string.editor_overwrite_empty))
                            .setMessage(act.getString(R.string.editor_overwrite_empty_msg, target))
                            .setPositiveButton(act.getString(R.string.editor_overwrite), (d, w) -> AppExecutors.io().execute(() -> doRootWriteBack(act, tab, text, onDone)))
                            .setNegativeButton(android.R.string.cancel, null))));
                    return;
                }
                doRootWriteBack(act, tab, text, onDone);
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(act, () -> new ErrorUtil(act).showError(e));
            }
        });
    }

    private static boolean originalKnownNonEmpty(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        try {
            if (tab.rootOriginalPath == null) {
                File f = tab.file;
                return f != null && f.isFile() && f.length() > 0;
            }
            return PrivilegeManager.Files.getSize(act, tab.rootOriginalPath) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private static void doRootWriteBack(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text) {
        doRootWriteBack(act, tab, text, null);
    }

    private static void doRootWriteBack(TextEditorActivity act, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        try {
            PrivilegeManager.Staging.writeBack(act, tab.file, tab.rootOriginalPath);
            AppExecutors.runOnUiIfAlive(act, () -> {
                tab.dirtyHold = false;
                markSessionSavedForText(act, tab, text);
                tab.modified = false;
                act.syncTabDirty(tab);
                tab.exportedCopyPath = null;
                act.updateTabsList();
                act.persistSession();
                act.feedback( act.getString(R.string.editor_saved_root));
                if (onDone != null && !tab.modified) onDone.run();
            });
        } catch (Exception e) {
            AppExecutors.runOnUiIfAlive(act, () -> new ErrorUtil(act).showError(e));
        }
    }
}