package io.github.abdurazaaqmohammed.ui.editor.text;

import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.re.api.ManifestPermissionCommenter;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;

import android.content.Intent;
import android.net.Uri;

import androidx.annotation.Nullable;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.rosemoe.sora.text.Content;

import java.io.File;
import java.util.concurrent.Future;

/** Tab flow helpers extracted from {@link TextEditorActivity}. */
final class TextTabFlowOps {

    private TextTabFlowOps() {
    }

    static boolean isCurrentTabTailPending(TextEditorActivity host) {
        TextEditorActivity.EditorTab tab = host.getCurrentTab();
        return tab != null && (tab.tailLoading || tab.tailIncomplete);
    }

    static boolean isCurrentTabTailIncomplete(TextEditorActivity host) {
        TextEditorActivity.EditorTab tab = host.getCurrentTab();
        return tab != null && tab.tailIncomplete;
    }

    static void syncCurrentBinaryFlags(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        if (host.getCurrentTab() == tab) {
            host.abx = tab.abx;
            host.axml = tab.axml;
        }
    }

    static String annotateManifestXml(TextEditorActivity host, String xml, String entryName) {
        return ManifestPermissionCommenter.annotate(host, xml, entryName);
    }

    @Nullable
    static File getCurrentTabFile(TextEditorActivity host) {
        if (host.currentIndex >= 0 && host.currentIndex < host.tabs.size()) {
            return host.tabs.get(host.currentIndex).file;
        }
        return host.currentFile;
    }

    @Nullable
    static String getCurrentTabRootOriginalPath(TextEditorActivity host) {
        if (host.currentIndex >= 0 && host.currentIndex < host.tabs.size()) {
            return host.tabs.get(host.currentIndex).rootOriginalPath;
        }
        return null;
    }

    static void selectTab(TextEditorActivity host, int index) {
        if (index < 0 || index >= host.tabs.size()) return;
        UnifiedEditorFragment f = host.getFragment();

        if (host.currentIndex >= 0 && host.currentIndex < host.tabs.size() && host.currentIndex != index
                && f != null && f.getEditor() != null) {
            TextEditorActivity.EditorTab previous = host.tabs.get(host.currentIndex);
            previous.document = f.getEditor().getText();
            if (!previous.tailLoading && !previous.tailIncomplete) previous.readOnly = !f.getEditor().isEditable();
        }

        host.currentIndex = index;
        TextEditorActivity.EditorTab t = host.tabs.get(index);
        host.currentFile = t.file;
        host.currentFileUri = t.fileUri;
        host.axml = t.axml;
        host.abx = t.abx;
        host.resEntries = t.resEntries;
        if (f != null) f.setAxml(t.axml);
        String fname = t.rootOriginalPath != null ? new File(t.rootOriginalPath).getName()
                : (t.file != null ? t.file.getName() : t.title);
        if (f != null) {
            f.setLargeFileMode(t.lightweight, t.hasLongLine);
            f.setFileName(fname);
        }

        if (f != null && f.getEditor() != null && t.loaded) {
            EditorSession session = host.sessionFor(t);
            host.syncTabDirty(t);
            CharSequence viewText = t.document != null ? t.document
                    : session.document().text().region(0, session.document().text().length());
            f.attachSessionAndProject(session, viewText, true);
            t.document = f.getEditor().getText();
            f.getEditor().setEditable(!t.readOnly && !t.tailLoading && !t.tailIncomplete);
            t.content = null;
        } else if (f != null && f.getEditor() != null) {
            EditorSession session = host.sessionFor(t);
            CharSequence viewText = session.document().text().region(0, session.document().text().length());
            f.attachSessionAndProject(session, viewText, false);
            t.document = f.getEditor().getText();
            f.getEditor().setEditable(false);
        }
        // Content is fetched when the tab is actually shown, never up front for
        // every open tab. A tab whose load failed stays retryable because
        // markLoadFailed() clears the loading flag.
        if (!t.loaded && !t.loading) host.loadTabContent(t);
        if (f != null) f.refreshStatusStrip();
        TextEditorChrome.updateTitleBar(host);
        host.updateTabsList();
        host.updateWebPreviewButtonVisibility();
        host.tabsRecyclerView.scrollToPosition(index);
    }

    static void addTabAndOpen(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        host.tabs.add(tab);
        // selectTab() starts the load, so this tab is read exactly once.
        selectTab(host, host.tabs.size() - 1);
        host.persistSession();
    }

    static void closeTab(TextEditorActivity host, final int position) {
        if (position < 0 || position >= host.tabs.size()) return;
        final TextEditorActivity.EditorTab tab = host.tabs.get(position);
        if (!tab.modified) {
            removeTab(host, position);
            return;
        }
        if (tab.exportedCopyPath != null) {
            AlertDialog shownDialog = DialogUtil.showStyled(BaseDialog.builder(host)
                    .setTitle(R.string.changes_made)
                    .setMessage(R.string.confirm_save_exported_or_original)
                    .setPositiveButton(R.string.save_to_original, (dialog, which) -> {
                        if (position == host.currentIndex) host.saveFile(() -> removeTabRef(host, tab));
                        else host.saveTabText(tab, host.tabText(tab), () -> removeTabRef(host, tab));
                    })
                    .setNegativeButton(R.string.keep_exported_copy_only, (dialog, which) -> removeTab(host, position))
                    .setNeutralButton(android.R.string.cancel, null));
            DialogUtil.applyAppFont(shownDialog);
            return;
        }
        AlertDialog shownDialog = DialogUtil.showStyled(BaseDialog.builder(host).setTitle(R.string.changes_made)
                .setPositiveButton(R.string.save_and_exit, (dialog, which) -> {
                    if (position == host.currentIndex) host.saveFile(() -> removeTabRef(host, tab)); // editor holds the latest text
                    else host.saveTabText(tab, host.tabText(tab), () -> removeTabRef(host, tab));
                })
                .setNegativeButton(R.string.dont_save, (dialog, which) -> removeTab(host, position))
                .setNeutralButton(android.R.string.cancel, null)
                .setMessage(host.getString(R.string.confirm_save, tab.title)));
        DialogUtil.applyAppFont(shownDialog);
    }

    static void removeTabRef(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        int idx = host.tabs.indexOf(tab);
        if (idx >= 0) removeTab(host, idx);
    }

    /**
     * The user chose "don't save": drop the unsaved snapshot, otherwise
     * onStop() re-persists the tab with {@code modified: true} plus its stale
     * buffer and the next launch restores that instead of reading the file.
     */
    static void discardTabChanges(TextEditorActivity host, TextEditorActivity.EditorTab t) {
        if (t == null) return;
        EditorSession session = host.textSessions().sessions.remove(t.id);
        UnifiedEditorFragment f = host.getFragment();
        if (session != null && f != null && f.editorSession() == session) f.bindEditorSession(null);
        if (session != null) session.close();
        t.modified = false;
        t.dirtyHold = false;
        t.loaded = false;
        t.content = null;
        t.document = null;
        t.pendingDecoded = null;
    }

    static void removeTab(TextEditorActivity host, int position) {
        if (position < 0 || position >= host.tabs.size()) return;
        boolean closingCurrent = position == host.currentIndex;
        TextEditorActivity.EditorTab removed = host.tabs.remove(position);
        removed.loadToken++;
        removed.document = null;
        EditorSession removedSession = host.textSessions().sessions.remove(removed.id);

        if (host.tabs.isEmpty()) {
            host.currentIndex = -1;
            UnifiedEditorFragment f = host.getFragment();
            if (removedSession != null && f != null && f.editorSession() == removedSession) {
                f.bindEditorSession(null);
            }
            if (removedSession != null) removedSession.close();
            host.persistSession();
            host.finish();
            return;
        }

        int next = Math.min(position, host.tabs.size() - 1);
        if (closingCurrent) {
            selectTab(host, next);
        } else if (position < host.currentIndex) {
            host.currentIndex--;
        }
        if (removedSession != null) removedSession.close();
        TextEditorChrome.updateTitleBar(host);
        host.updateTabsList();
        host.persistSession();
    }

    static void updateUndoRedo(TextEditorActivity host, boolean canUndo, boolean canRedo) {
        host.btnUndo.setEnabled(canUndo);
        host.btnRedo.setEnabled(canRedo);
    }

    static void onContentModified(TextEditorActivity host, String className) {
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        if (t != null && !t.loaded) return;
        if (t != null) {
            UnifiedEditorFragment f = host.getFragment();
            if (f != null && f.editorSession() != null) {
                // Sora can dispatch this callback before the session listener commits.
                t.modified = true;
                if (host.tabAdapter != null) host.tabAdapter.notifyDataSetChanged();
            } else {
                t.modified = true;
                host.updateTabsList();
            }
        }
    }

    static void onUndoRedoChanged(TextEditorActivity host, boolean canUndo, boolean canRedo) {
        host.btnUndo.setEnabled(canUndo);
        host.btnRedo.setEnabled(canRedo);
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        if (t != null && t.loaded && !t.loading) {
            UnifiedEditorFragment f = host.getFragment();
            if (f != null && f.editorSession() != null) {
                boolean wasModified = t.modified;
                host.syncTabDirty(t);
                if (wasModified != t.modified) host.updateTabsList();
            }
        }
    }

    static boolean isAxmlMode(TextEditorActivity host) {
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        return t != null && t.axml;
    }

    static void onToggleAxmlMode(TextEditorActivity host) {
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        if (t == null || !t.loaded || t.loading || t.loadFailed) return;
        UnifiedEditorFragment f = host.getFragment();
        if (t.axml) {
            if (f == null || f.getEditor() == null) return;
            // Capture the decoded editor buffer now, not the archive temp file
            // or a tab's stale cached content when the picker completes.
            host.pickSaveCopyDir(t, f.getEditor().getText().toString(), true, true);
            return;
        }
        if (f == null || f.getEditor() == null) return;
        // Compile the live editor buffer directly to a new copy. Do not change
        // the tab's source format: Save must continue to preserve the original.
        host.pickSaveCopyDir(t, f.getEditor().getText().toString(), false, false, true);
    }

    static boolean isXmlFile(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        try {
            String name = null;
            if (tab.file != null) name = tab.file.getName();
            else if (tab.title != null) name = tab.title;
            if (name == null && host.currentFile != null) name = host.currentFile.getName();
            return name != null && name.toLowerCase().endsWith(".xml");
        } catch (Exception e) {
            return false;
        }
    }

    static boolean supportsCharset(TextEditorActivity host) {
        // Charset capability is now owned by the main TextFileEncoding model.
        return getTextFileEncoding(host) != null;
    }

    static void onCharsetChanged(TextEditorActivity host, String charset) {
        TextFileEncoding encoding = findEncoding(charset);
        if (encoding != null) changeTextFileEncoding(host, encoding, false);
    }

    static boolean supportsReload(TextEditorActivity host) {
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        return t != null && (t.file != null || t.fileUri != null);
    }

    static boolean supportsAxmlMode(TextEditorActivity host) {
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        return t != null && t.loaded && !t.loading && !t.loadFailed;
    }

    @Nullable
    private static TextFileEncoding findEncoding(@Nullable String charset) {
        if (charset == null || charset.isEmpty()) return null;
        for (TextFileEncoding candidate : TextFileEncoding.choices()) {
            if (candidate.charsetName().equalsIgnoreCase(charset)) return candidate;
        }
        return null;
    }

    static void onReloadWithCharset(TextEditorActivity host, String charset) {
        TextFileEncoding encoding = findEncoding(charset);
        if (encoding != null) changeTextFileEncoding(host, encoding, true);
        else onReloadRequested(host);
    }

    static void onReloadRequested(TextEditorActivity host) {
        reloadCurrentTab(host);
    }

    static void reloadCurrentTab(TextEditorActivity host) {
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        if (t == null || t.tailLoading || (t.file == null && t.fileUri == null)) return;
        Runnable perform = () -> {
            t.loaded = false;
            t.content = null;
            t.document = null;
            // A restored unsaved snapshot must not short-circuit the reload.
            t.pendingDecoded = null;
            t.loading = false;
            t.modified = false; // reloading discards the in-editor changes
            t.dirtyHold = false;
            host.loadTabContent(t);
            host.persistSession();
        };
        if (t.modified) {
            DialogUtil.showStyled(BaseDialog.builder(host)
                    .setTitle(R.string.unsaved_changes)
                    .setMessage(R.string.hex_discard_unsaved)
                    .setPositiveButton(R.string.reload_file, (d, w) -> perform.run())
                    .setNegativeButton(android.R.string.cancel, null));
        } else {
            perform.run();
        }
    }

    static void completeSaveAndExitResult(TextEditorActivity host, TextEditorActivity.EditorTab t) {
        host.manualFinish = true;
        Uri resultUri = t.fileUri != null ? t.fileUri
                : (t.file != null ? Uri.fromFile(t.file)
                : (host.currentFile != null ? Uri.fromFile(host.currentFile) : null));
        if (resultUri != null) {
            host.currentFileUri = resultUri;
            Intent resultIntent = new Intent();
            resultIntent.setData(resultUri);
            resultIntent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (t.zipFilePath != null) resultIntent.putExtra("zipFilePath", t.zipFilePath);
            if (t.zipEntryPath != null) resultIntent.putExtra("zipEntryPath", t.zipEntryPath);
            host.setEditorResult(757, resultIntent);
        }
        host.finish();
    }

    @Nullable
    static TextFileEncoding getTextFileEncoding(TextEditorActivity host) {
        TextEditorActivity.EditorTab tab = host.getCurrentTab();
        return tab == null || tab.axml || tab.abx || tab.loading || isCurrentTabTailPending(host) ? null : tab.textEncoding;
    }

    static void changeTextFileEncoding(TextEditorActivity host, TextFileEncoding encoding, boolean reload) {
        TextEditorActivity.EditorTab tab = host.getCurrentTab();
        if (tab == null || tab.axml || tab.abx || tab.loading || isCurrentTabTailPending(host)) return;
        if (!reload) {
            if (!tab.loaded || encoding.equals(tab.textEncoding)) return;
            tab.textEncoding = encoding;
            tab.dirtyHold = true;
            tab.modified = true;
            host.updateTabsList();
            host.persistSession();
            UnifiedEditorFragment f = host.getFragment();
            if (f != null) f.refreshStatusStrip();
            host.feedback(host.getString(R.string.encoding_set_to, encoding.displayName()));
            return;
        }
        if (tab.file == null && tab.fileUri == null) {
            host.feedback(R.string.editor_no_file);
            return;
        }
        Runnable action = () -> reloadWithEncoding(host, tab, encoding);
        if (tab.modified) {
            DialogUtil.showStyled(BaseDialog.builder(host)
                    .setTitle(R.string.reload_with_charset)
                    .setMessage(R.string.editor_encoding_reload_warning)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> action.run())
                    .setNegativeButton(android.R.string.cancel, null));
        } else action.run();
    }

    static void reloadWithEncoding(TextEditorActivity host, TextEditorActivity.EditorTab tab, TextFileEncoding encoding) {
        if (!host.tabs.contains(tab) || tab.loading || tab.tailLoading || tab.tailIncomplete) return;
        TextFileEncoding previous = tab.textEncoding;
        tab.loading = true;
        int token = ++tab.loadToken;
        ProgressManager progress = new ProgressManager(host, true)
                .setOperation(R.string.reload_file)
                .setText(host.getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            Content loadedText = null;
            try {
                loadedText = host.ensureReadableFile(tab) ? host.readTabText(tab, token, encoding) : null;
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
            final Content text = loadedText;
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (progress.isCancelling()) {
                    if (tab.loadToken == token && host.tabs.contains(tab)) {
                        tab.loading = false;
                        tab.textEncoding = previous;
                    }
                    return;
                }
                if (tab.loadToken != token || !host.tabs.contains(tab)) return;
                tab.loading = false;
                if (text == null) {
                    tab.textEncoding = previous;
                    host.feedback(R.string.editor_encoding_reload_failed);
                    return;
                }
                tab.modified = false;
                tab.dirtyHold = false;
                tab.readEncoding = encoding;
                host.applyLoadedText(tab, text, token);
                host.persistSession();
                host.feedback(host.getString(R.string.encoding_set_to, tab.textEncoding.displayName()));
            });
        });
        progress.bindFuture(future);
    }

    static void onCloseRequested(TextEditorActivity host) {
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        if (t != null && t.modified) {
            if (t.exportedCopyPath != null) {
                AlertDialog shownDialog = DialogUtil.showStyled(BaseDialog.builder(host)
                        .setTitle(R.string.changes_made)
                        .setMessage(R.string.confirm_save_exported_or_original)
                        .setPositiveButton(R.string.save_to_original, (dialog, which) ->
                                host.saveFile(() -> completeSaveAndExitResult(host, t)))
                        .setNegativeButton(R.string.keep_exported_copy_only, (dialog, which) -> {
                            discardTabChanges(host, t);
                            host.manualFinish = true;
                            host.finish();
                        })
                        .setNeutralButton(R.string.minimize, (dialog, which) ->
                                MinimizedEditors.minimize(host, R.string.text_editor, TextEditorChrome.getTabMinimizeTitle(host, t))));
                DialogUtil.applyAppFont(shownDialog);
                return;
            }
            AlertDialog shownDialog = DialogUtil.showStyled(BaseDialog.builder(host).setTitle(R.string.changes_made)
                    .setPositiveButton(R.string.save_and_exit, (dialog, which) ->
                            host.saveFile(() -> completeSaveAndExitResult(host, t)))
                    .setNegativeButton(R.string.dont_save, (dialog, which) -> {
                        discardTabChanges(host, t);
                        host.manualFinish = true;
                        host.finish();
                    })
                    .setNeutralButton(R.string.minimize, (dialog, which) ->
                            MinimizedEditors.minimize(host, R.string.text_editor, TextEditorChrome.getTabMinimizeTitle(host, t)))
                    .setMessage(host.getString(R.string.confirm_save, t.title)));
            DialogUtil.applyAppFont(shownDialog);
        } else if (!consumePendingArchiveUpdate(host, t)) {
            host.finish();
        }
    }

    static boolean consumePendingArchiveUpdate(TextEditorActivity host, TextEditorActivity.EditorTab t) {
        try {
            if (t == null || !t.pendingArchiveUpdate) return false;
            t.pendingArchiveUpdate = false;
            if (t.zipFilePath == null || t.zipFilePath.isEmpty()
                    || t.file == null || !t.file.isFile()
                    || !new File(t.zipFilePath).isFile()) {
                host.persistSession();
                return false;
            }
            host.persistSession();
            host.finishWithArchiveResult(t);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean interceptBackPress(TextEditorActivity host) {
        UnifiedEditorFragment f = host.getFragment();
        TextEditorActivity.EditorTab t = host.getCurrentTab();
        if (t != null && t.modified && f != null && f.getEditor() != null) {
            onCloseRequested(host);
            return true;
        }
        return !consumePendingArchiveUpdate(host, t);
}

    static MinimizedEditors.ParkedState createParkedStateForMinimize(TextEditorActivity host) {
        UnifiedEditorFragment f = host.getFragment();
        TextEditorActivity.EditorTab cur = host.getCurrentTab();
        if (f != null && f.getEditor() != null && cur != null) {
            cur.document = f.getEditor().getText();
            if (!cur.tailLoading && !cur.tailIncomplete) cur.readOnly = !f.getEditor().isEditable();
        }
        List<TextEditorActivity.EditorTab> parkedTabs = new ArrayList<>(host.tabs.size());
        for (TextEditorActivity.EditorTab t : host.tabs) {
            TextEditorActivity.EditorTab copy = new TextEditorActivity.EditorTab();
            copy.title = t.title;
            copy.file = t.file;
            copy.fileUri = t.fileUri;
            copy.rootOriginalPath = t.rootOriginalPath;
            copy.zipFilePath = t.zipFilePath;
            copy.zipEntryPath = t.zipEntryPath;
            copy.axml = t.axml;
            copy.abx = t.abx;
            copy.charset = t.charset;
            copy.resEntries = t.resEntries;
            copy.poolEncoding = t.poolEncoding;
            copy.textEncoding = t.textEncoding;
            copy.readEncoding = t.readEncoding;
            copy.allowLargeText = t.allowLargeText || t.loaded;
            copy.readOnly = t.readOnly;
            copy.preserveReadOnlyOnRestore = t.loaded && !t.tailLoading && !t.tailIncomplete;
            copy.lightweight = t.lightweight;
            copy.hasLongLine = t.hasLongLine;
            copy.fileSize = t.fileSize;
            copy.modified = t.modified;
            copy.pendingArchiveUpdate = t.pendingArchiveUpdate;
            copy.exportedCopyPath = t.exportedCopyPath;
            copy.pendingDecoded = (t.tailLoading || t.tailIncomplete) ? null
                    : (t.document != null ? t.document.toString() : (t.content != null ? t.content : t.pendingDecoded));
            parkedTabs.add(copy);
        }
        return new ParkedTextState(parkedTabs, host.currentIndex, host.sessionFile());
    }
    static final class ParkedTextState implements MinimizedEditors.ParkedState {
        final List<TextEditorActivity.EditorTab> tabs;
        final int currentIndex;
        final File sessionFile;

        ParkedTextState(List<TextEditorActivity.EditorTab> tabs, int currentIndex, File sessionFile) {
            this.tabs = tabs;
            this.currentIndex = currentIndex;
            this.sessionFile = sessionFile;
        }

        @Override
        public void discard() {
            tabs.clear();
            if (sessionFile != null && sessionFile.isFile()) {
                //noinspection ResultOfMethodCallIgnored
                sessionFile.delete();
            }
        }
    }
}
