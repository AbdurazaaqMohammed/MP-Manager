package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.DocumentRepository;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.domain.editor.text.SaveRetryPolicy;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;

import android.os.Looper;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.concurrent.Future;

/** Low-level save write engine extracted from {@link TextSaveController}. */
final class TextSaveIoOps {

    private TextSaveIoOps() {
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

    static final int BACKGROUND_WRITE_CHARS = 64 * 1024;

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
        if (!tab.axml && !tab.abx && !TextSaveController.canEncode(host, encoding, text)) return;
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
            TextSaveController.backupForSave(host, tab.file, null);
            if (pm != null) pm.control().checkpoint();
            if (tab.file != null) {
                File parent = tab.file.getParentFile();
                if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                    tempStage = File.createTempFile("." + tab.file.getName() + ".", ".mp.tmp", parent);
                }
            }
            if (tempStage != null) {
                try (OutputStream os = FileUtils.getOutputStream(tempStage)) {
                    TextSaveController.writeTabPayload(host, tab, text, os, encoding);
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
                    TextSaveController.writeTabPayload(host, tab, text, os, encoding);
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
            AppExecutors.runOnUiIfAlive(host, () -> TextSaveController.showSaveFallbackDialog(host, tab, text, onDone, e));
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
                TextSaveController.showSaveFallbackDialog(host, tab, text, onDone, e);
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
                TextSaveController.writeTabPayload(host, tab, text, os);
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
}
