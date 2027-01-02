package io.github.abdu.ui.editor.text;

import android.content.Intent;
import android.net.Uri;

import androidx.appcompat.app.AlertDialog;

import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

import io.github.abdu.domain.editor.EditorSession;
import io.github.abdu.domain.editor.text.TextLineRules;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.MinimizedEditors;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.util.io.FileUtils;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.rosemoe.sora.text.ContentIO;

/** Tab close, exit result, and destroy release extracted from TextEditorActivity. */
final class TextEditorCloseOps {

    private TextEditorCloseOps() {}

    static void closeTab(TextEditorActivity act, final int position) {
        if (position < 0 || position >= act.tabs.size()) return;
        final TextEditorActivity.EditorTab tab = act.tabs.get(position);
        if (!tab.modified) {
            removeTab(act, position);
            return;
        }
        if (tab.exportedCopyPath != null) {
            AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(act)
                    .setTitle(R.string.changes_made)
                    .setMessage(R.string.confirm_save_exported_or_original)
                    .setPositiveButton(R.string.save_to_original, (dialog, which) -> {
                        if (position == act.currentIndex) TextEditorSaveOps.saveFile(act, () -> TextEditorCloseOps.removeTabRef(act, tab));
                        else TextEditorSaveOps.saveTabText(act, tab, act.tabText(tab), () -> TextEditorCloseOps.removeTabRef(act, tab));
                    })
                    .setNegativeButton(R.string.keep_exported_copy_only, (dialog, which) -> removeTab(act, position))
                    .setNeutralButton(android.R.string.cancel, null));
            TextEditorActivity.applyDialogChrome(shownDialog);
            return;
        }
        AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(act).setTitle(R.string.changes_made)
                .setPositiveButton(R.string.save_and_exit, (dialog, which) -> {
                    if (position == act.currentIndex) TextEditorSaveOps.saveFile(act, () -> TextEditorCloseOps.removeTabRef(act, tab)); // editor holds the latest text
                    else TextEditorSaveOps.saveTabText(act, tab, act.tabText(tab), () -> TextEditorCloseOps.removeTabRef(act, tab));
                })
                .setNegativeButton(R.string.dont_save, (dialog, which) -> removeTab(act, position))
                .setNeutralButton(android.R.string.cancel, null)
                .setMessage(act.getString(R.string.confirm_save, tab.title)));
        TextEditorActivity.applyDialogChrome(shownDialog);
    }

    static void removeTabRef(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        int idx = act.tabs.indexOf(tab);
        if (idx >= 0) removeTab(act, idx);
    }

    /**
     * The user chose "don't save": drop the unsaved snapshot, otherwise
     * onStop() re-persists the tab with {@code modified: true} plus its stale
     * buffer and the next launch restores that instead of reading the file.
     */
    static void discardTabChanges(TextEditorActivity act, TextEditorActivity.EditorTab t) {
        if (t == null) return;
        EditorSession session = act.textSessions().sessions.remove(t.id);
        UnifiedEditorFragment f = act.getFragment();
        if (session != null && f != null && f.editorSession() == session) f.bindEditorSession(null);
        if (session != null) session.close();
        t.modified = false;
        t.dirtyHold = false;
        t.loaded = false;
        t.content = null;
        t.document = null;
        t.pendingDecoded = null;
    }

    static void removeTab(TextEditorActivity act, int position) {
        if (position < 0 || position >= act.tabs.size()) return;
        boolean closingCurrent = position == act.currentIndex;
        TextEditorActivity.EditorTab removed = act.tabs.remove(position);
        removed.loadToken++;
        removed.document = null;
        EditorSession removedSession = act.textSessions().sessions.remove(removed.id);

        if (act.tabs.isEmpty()) {
            act.currentIndex = -1;
            UnifiedEditorFragment f = act.getFragment();
            if (removedSession != null && f != null && f.editorSession() == removedSession) {
                f.bindEditorSession(null);
            }
            if (removedSession != null) removedSession.close();
            act.persistSession();
            act.finish();
            return;
        }

        int next = Math.min(position, act.tabs.size() - 1);
        if (closingCurrent) {
            TextEditorTabOps.selectTab(act, next);
        } else if (position < act.currentIndex) {
            act.currentIndex--;
        }
        if (removedSession != null) removedSession.close();
        act.updateTitleBar();
        act.updateTabsList();
        act.persistSession();
    }

    static void completeSaveAndExitResult(TextEditorActivity act, TextEditorActivity.EditorTab t) {
        act.manualFinish = true;
        Uri resultUri = t.fileUri != null ? t.fileUri
                : (t.file != null ? Uri.fromFile(t.file)
                : (act.currentFile != null ? Uri.fromFile(act.currentFile) : null));
        if (resultUri != null) {
            act.currentFileUri = resultUri;
            Intent resultIntent = new Intent();
            resultIntent.setData(resultUri);
            resultIntent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (t.zipFilePath != null) resultIntent.putExtra("zipFilePath", t.zipFilePath);
            if (t.zipEntryPath != null) resultIntent.putExtra("zipEntryPath", t.zipEntryPath);
            act.setEditorResult(757, resultIntent);
        }
        act.finish();
    }

    static void finishWithArchiveResult(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        if (tab == null) return;
        act.manualFinish = true;
        Uri dataUri = tab.fileUri != null ? tab.fileUri
                : (tab.file != null ? Uri.fromFile(tab.file)
                : (act.currentFile != null ? Uri.fromFile(act.currentFile) : null));
        Intent resultIntent = new Intent();
        if (dataUri != null) {
            resultIntent.setData(dataUri);
            resultIntent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        if (tab.zipFilePath != null) resultIntent.putExtra("zipFilePath", tab.zipFilePath);
        if (tab.zipEntryPath != null) resultIntent.putExtra("zipEntryPath", tab.zipEntryPath);
        act.setEditorResult(757, resultIntent);
        act.finish();
    }

    static void onCloseRequested(TextEditorActivity act) {
        TextEditorActivity.EditorTab t = act.getCurrentTab();
        if (t != null && t.modified) {
            if (t.exportedCopyPath != null) {
                AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(act)
                        .setTitle(R.string.changes_made)
                        .setMessage(R.string.confirm_save_exported_or_original)
                        .setPositiveButton(R.string.save_to_original, (dialog, which) ->
                                TextEditorSaveOps.saveFile(act, () -> TextEditorCloseOps.completeSaveAndExitResult(act, t)))
                        .setNegativeButton(R.string.keep_exported_copy_only, (dialog, which) -> {
                            discardTabChanges(act, t);
                            act.manualFinish = true;
                            act.finish();
                        })
                        .setNeutralButton(R.string.minimize, (dialog, which) ->
                                MinimizedEditors.minimize(act, R.string.text_editor, TextEditorTabOps.getTabMinimizeTitle(t))));
                TextEditorActivity.applyDialogChrome(shownDialog);
                return;
            }
            AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(act).setTitle(R.string.changes_made)
                    .setPositiveButton(R.string.save_and_exit, (dialog, which) ->
                            TextEditorSaveOps.saveFile(act, () -> TextEditorCloseOps.completeSaveAndExitResult(act, t)))
                    .setNegativeButton(R.string.dont_save, (dialog, which) -> {
                        discardTabChanges(act, t);
                        act.manualFinish = true;
                        act.finish();
                    })
                    .setNeutralButton(R.string.minimize, (dialog, which) ->
                            MinimizedEditors.minimize(act, R.string.text_editor, TextEditorTabOps.getTabMinimizeTitle(t)))
                    .setMessage(act.getString(R.string.confirm_save, t.title)));
            TextEditorActivity.applyDialogChrome(shownDialog);
        } else if (!consumePendingArchiveUpdate(act, t)) {
            act.finish();
        }
    }

    static boolean consumePendingArchiveUpdate(TextEditorActivity act, TextEditorActivity.EditorTab t) {
        try {
            if (t == null || !t.pendingArchiveUpdate) return false;
            t.pendingArchiveUpdate = false;
            if (t.zipFilePath == null || t.zipFilePath.isEmpty()
                    || t.file == null || !t.file.isFile()
                    || !new File(t.zipFilePath).isFile()) {
                act.persistSession();
                return false;
            }
            act.persistSession();
            finishWithArchiveResult(act, t);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static void releaseEditorState(TextEditorActivity act) {
        act.sessionWriter.shutdown();
        UnifiedEditorFragment f = act.getFragment();
        if (f != null && f.getEditor() != null) {
            TextEditorActivity.EditorTab t = act.getCurrentTab();
            if (!act.manualFinish && !act.wasMinimizedFinishForOps() && t != null && t.modified && t.exportedCopyPath == null
                    && !t.tailLoading && !t.tailIncomplete) {
                boolean isFromFile = act.currentFile != null;
                if (isFromFile) {
                    // Write a temporary file before replacing the recovery cache.
                    // Do not let an interrupted write truncate the recovery cache.
                    File cache = new File(act.getCacheDir(),
                            TextLineRules.defaultInstance.pathToDotNotation(act.currentFile.getPath()));
                    File temporary = new File(cache.getPath() + ".tmp");
                    boolean written = false;
                    try (OutputStream os = FileUtils.getOutputStream(temporary)) {
                        // Recovery files must not replace the original with UTF-8 bytes.
                        if (t.axml || t.abx) {
                            ContentIO.writeTo(f.getEditor().getText(), os, StandardCharsets.UTF_8, false);
                        } else t.textEncoding.write(f.getEditor().getText(), os);
                        written = true;
                    } catch (Exception ignored) { }
                    if (written && !temporary.renameTo(cache)) {
                        written = false;
                        try {
                            FileUtils.copyFile(temporary, cache);
                            written = true;
                        } catch (Exception ignored) { }
                        //noinspection ResultOfMethodCallIgnored
                        temporary.delete();
                    } else if (!written) {
                        //noinspection ResultOfMethodCallIgnored
                        temporary.delete();
                    }
                }
            }
            f.getEditor().release();
        }
    }
}