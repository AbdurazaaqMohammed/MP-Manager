package io.github.abdu.ui.editor.text;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.text.TextUtils;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdu.domain.editor.EditorSession;
import io.github.abdu.domain.files.FileSorting;
import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.re.api.ManifestPermissionCommenter;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.MinimizedEditors;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLUtils.StringPoolChunk;
import com.apk.axml.serializableItems.ResEntry;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Tab selection, intent handling, and minimize parking extracted from TextEditorActivity. */
final class TextEditorTabOps {

    private TextEditorTabOps() {}

    static void setupListeners(TextEditorActivity act) {
        act.btnUndo.setOnClickListener(v -> {
            UnifiedEditorFragment f = act.getFragment();
            if (f == null) return;
            if (f.editorSession() != null) {
                f.undoFromBusiness();
                act.updateUndoRedo(f.canUndoFromBusiness(), f.canRedoFromBusiness());
            } else if (f.getEditor() != null) {
                if (f.getEditor().canUndo()) f.getEditor().undo();
                act.updateUndoRedo(f.getEditor().canUndo(), f.getEditor().canRedo());
            }
        });

        act.btnRedo.setOnClickListener(v -> {
            UnifiedEditorFragment f = act.getFragment();
            if (f == null) return;
            if (f.editorSession() != null) {
                f.redoFromBusiness();
                act.updateUndoRedo(f.canUndoFromBusiness(), f.canRedoFromBusiness());
            } else if (f.getEditor() != null) {
                if (f.getEditor().canRedo()) f.getEditor().redo();
                act.updateUndoRedo(f.getEditor().canUndo(), f.getEditor().canRedo());
            }
        });

        act.btnSave.setOnClickListener(v -> act.saveButtonFlow());
        act.btnSave.setOnLongClickListener(v -> {
            TextEditorActivity.EditorTab tab = act.getCurrentTab();
            if (tab == null) return true;
            UnifiedEditorFragment f = act.getFragment();
            String text = f != null && f.getEditor() != null ? f.getEditor().getText().toString() : act.tabText(tab);
            TextEditorSaveOps.pickSaveCopyDir(act, tab, text != null ? text : "", true);
            return true;
        });

        if (act.btnWebPreview != null) {
            act.btnWebPreview.setOnClickListener(v -> TextEditorPreviewOps.previewCurrentHtmlTab(act));
        }

        act.btnEdit.setOnClickListener(v -> {
            UnifiedEditorFragment f = act.getFragment();
            if (f != null) f.showEditMenu(act.btnEdit);
        });

        act.btnFile.setOnClickListener(v -> {
            UnifiedEditorFragment f = act.getFragment();
            if (f != null) f.showFileMenu(act.btnFile);
        });

        act.btnFile.setOnLongClickListener(v -> {
            TextEditorActivity.EditorTab t = act.getCurrentTab();
            MinimizedEditors.minimize(act, R.string.text_editor, getTabMinimizeTitle(t));
            return true;
        });
    }

    static String getTabMinimizeTitle(TextEditorActivity.EditorTab t) {
        if (t == null) return null;
        String baseName = t.title != null ? t.title : (t.file != null ? t.file.getName() : null);
        String parentName = null;
        if (t.zipFilePath != null && !t.zipFilePath.isEmpty()) {
            parentName = new File(t.zipFilePath).getName();
        } else if (t.rootOriginalPath != null && !t.rootOriginalPath.isEmpty()) {
            File parent = new File(t.rootOriginalPath).getParentFile();
            if (parent != null && !TextUtils.isEmpty(parent.getName())) {
                parentName = parent.getName();
            }
        } else if (t.file != null && t.file.getParentFile() != null) {
            String pName = t.file.getParentFile().getName();
            if (!TextUtils.isEmpty(pName)) parentName = pName;
        }
        return MinimizedEditors.formatTitle(baseName, parentName);
    }

    static void selectTab(TextEditorActivity act, int index) {
        if (index < 0 || index >= act.tabs.size()) return;
        UnifiedEditorFragment f = act.getFragment();

        if (act.currentIndex >= 0 && act.currentIndex < act.tabs.size() && act.currentIndex != index
                && f != null && f.getEditor() != null) {
            TextEditorActivity.EditorTab previous = act.tabs.get(act.currentIndex);
            previous.document = f.getEditor().getText();
            if (!previous.tailLoading && !previous.tailIncomplete) previous.readOnly = !f.getEditor().isEditable();
        }

        act.currentIndex = index;
        TextEditorActivity.EditorTab t = act.tabs.get(index);
        act.currentFile = t.file;
        act.currentFileUri = t.fileUri;
        act.axml = t.axml;
        act.abx = t.abx;
        act.resEntries = t.resEntries;
        if (f != null) f.setAxml(t.axml);
        String fname = t.rootOriginalPath != null ? new File(t.rootOriginalPath).getName()
                : (t.file != null ? t.file.getName() : t.title);
        if (f != null) {
            f.setLargeFileMode(t.lightweight, t.hasLongLine);
            f.setFileName(fname);
        }

        if (f != null && f.getEditor() != null && t.loaded) {
            EditorSession session = act.sessionFor(t);
            act.syncTabDirty(t);
            CharSequence viewText = t.document != null ? t.document
                    : session.document().text().region(0, session.document().text().length());
            f.attachSessionAndProject(session, viewText, true);
            t.document = f.getEditor().getText();
            f.getEditor().setEditable(!t.readOnly && !t.tailLoading && !t.tailIncomplete);
            t.content = null;
        } else if (f != null && f.getEditor() != null) {
            EditorSession session = act.sessionFor(t);
            CharSequence viewText = session.document().text().region(0, session.document().text().length());
            f.attachSessionAndProject(session, viewText, false);
            t.document = f.getEditor().getText();
            f.getEditor().setEditable(false);
        }
        // Content is fetched when the tab is actually shown, never up front for
        // every open tab. A tab whose load failed stays retryable because
        // markLoadFailed() clears the loading flag.
        if (!t.loaded && !t.loading) TextEditorLoadOps.loadTabContent(act, t);
        if (f != null) f.refreshStatusStrip();
        act.updateTitleBar();
        act.updateTabsList();
        act.updateWebPreviewButtonVisibility();
        act.tabsRecyclerView.scrollToPosition(index);
    }

    static void addTabAndOpen(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        act.tabs.add(tab);
        // selectTab() starts the load, so this tab is read exactly once.
        selectTab(act, act.tabs.size() - 1);
        act.persistSession();
    }

    /**
     * Opens the other text files in the same folder as silent tabs in the
     * left file list, so switching between e.g. a.md / b.txt / c.ini / d.json
     * is one tap. Runs once per folder per activity; elevated (root/Shizuku)
     * siblings are added as lazy root tabs and staged only when selected.
     */
    static void maybeAutoOpenSiblings(final TextEditorActivity act, final TextEditorActivity.EditorTab source) {
        if (source == null || source.axml || source.abx || source.pendingDecoded != null) return;
        if (source.zipFilePath != null && !source.zipFilePath.isEmpty()) return;
        boolean elevated = source.rootOriginalPath != null && !source.rootOriginalPath.isEmpty()
                && source.rootOriginalPath.startsWith("/");
        File logicalFile;
        if (elevated) {
            logicalFile = new File(source.rootOriginalPath);
        } else {
            if (source.file == null) return;
            try {
                if (PrivilegeManager.Staging.isStagingFile(act, source.file)) return;
            } catch (Exception ignored) {
                return;
            }
            logicalFile = source.file;
        }
        File parent = logicalFile.getParentFile();
        if (parent == null) return;
        String folderKey = (elevated ? "elevated:" : "plain:") + parent.getAbsolutePath();
        if (!act.siblingScannedFolders.add(folderKey)) return;

        final boolean isElevated = elevated;
        final String parentPath = parent.getAbsolutePath();
        final String sourceName = logicalFile.getName();
        final android.content.Context appCtx = act.getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<TextEditorActivity.EditorTab> siblings = new ArrayList<>();
            try {
                File[] kids = isElevated
                        ? PrivilegeManager.Files.listWithStat(appCtx, parentPath)
                        : new File(parentPath).listFiles();
                if (kids == null || kids.length == 0) return;
                Arrays.sort(kids, (a, b) -> FileSorting.compareNaturalIgnoreCase(a.getName(), b.getName()));
                for (File kid : kids) {
                    if (siblings.size() >= TextEditorActivity.MAX_AUTO_SIBLINGS) break;
                    if (kid == null || kid.getName().equals(sourceName)) continue;
                    String lowerName = kid.getName().toLowerCase(Locale.ROOT);
                    int dot = lowerName.lastIndexOf('.');
                    if (dot < 0 || !FileUtils.matchExt(lowerName.substring(dot), FileUtils.TEXT_EXTS)) continue;
                    boolean regular;
                    long length;
                    try {
                        regular = kid.isFile();
                        length = kid.length();
                    } catch (Exception ignored) {
                        continue;
                    }
                    if (!regular || length > TextEditorLoadOps.MAX_TEXT_OPEN_BYTES) continue;
                    TextEditorActivity.EditorTab t = new TextEditorActivity.EditorTab();
                    if (isElevated) {
                        t.rootOriginalPath = kid.getAbsolutePath();
                        t.title = kid.getName() + " (root)";
                    } else {
                        t.file = kid;
                        t.fileUri = Uri.fromFile(kid);
                        t.title = kid.getName();
                    }
                    siblings.add(t);
                }
            } catch (Exception ignored) {
                return;
            }
            if (siblings.isEmpty()) return;
            AppExecutors.runOnUiIfAlive(act, () -> {
                if (act.isFinishing() || act.isDestroyed()) return;
                int added = 0;
                for (TextEditorActivity.EditorTab t : siblings) {
                    // Re-check on the UI thread: a sibling may have been opened
                    // (or auto-added) while the scan was running.
                    if (t.rootOriginalPath != null) {
                        if (findExistingRootTab(act, t.rootOriginalPath) != null) continue;
                    } else if (findExistingTab(act, t.file, t.fileUri) != null) {
                        continue;
                    }
                    act.tabs.add(t);
                    added++;
                }
                if (added > 0) {
                    act.updateTabsList();
                    act.persistSession();
                }
            });
        });
    }

    static void handleIntent(TextEditorActivity act, Intent intent) {
        String action = intent.getAction();
        UnifiedEditorFragment f = act.getFragment();
        if (f == null) return;

        Uri uri = null;
        File file = null;
        boolean isAxml = false;
        boolean isAbx = false;
        List<ResEntry> entries = null;
        StringPoolChunk.Encoding axmlEncoding = null;
        String extraText = null;

        if (intent.hasExtra("abx")) {
            isAbx = true;
            if (intent.hasExtra(Intent.EXTRA_TEXT)) {
                extraText = intent.getStringExtra(Intent.EXTRA_TEXT);
            }
            file = new File(intent.getStringExtra("path"));
            uri = Uri.fromFile(file);
        } else if (intent.hasExtra("axml")) {
            isAxml = true;
            if (intent.hasExtra(Intent.EXTRA_TEXT)) {
                extraText = intent.getStringExtra(Intent.EXTRA_TEXT);
            }
            if (intent.hasExtra("poolEncoding")) {
                String enc = intent.getStringExtra("poolEncoding");
                axmlEncoding = "UTF8".equals(enc) ? StringPoolChunk.Encoding.UTF8 : StringPoolChunk.Encoding.UNICODE;
            }
            if (intent.hasExtra("resEntries")) {
                //noinspection unchecked
                entries = (List<ResEntry>) intent.getSerializableExtra("resEntries");
            } else if (intent.hasExtra("rssPath")) {
                try(InputStream is = FileUtils.getInputStream(intent.getStringExtra("rssPath")); InputStream is2 = FileUtils.getInputStream(intent.getStringExtra("path"))) {
                    ResourceTableParser rtp = new ResourceTableParser(is);
                    entries = rtp.parse();
                    aXMLDecoder decoder = new aXMLDecoder(is2, entries);
                    extraText = ManifestPermissionCommenter.annotate(
                            act, decoder.decodeAsString(), intent.getStringExtra("path"));
                    axmlEncoding = decoder.getPoolEncoding();
                } catch (Exception e) { new ErrorUtil(act).showError(e); }
            }
            file = new File(intent.getStringExtra("path"));
            uri = Uri.fromFile(file);
        } else if (Intent.ACTION_VIEW.equals(action) || Intent.ACTION_EDIT.equals(action)
                || Intent.ACTION_SEND.equals(action)) {
            uri = intent.getData();
            if (uri == null && intent.hasExtra(Intent.EXTRA_STREAM)) {
                uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            }
            if (uri != null) {
                if ("file".equals(uri.getScheme())) file = new File(uri.getPath());
            } else if (intent.hasExtra("path")) {
                file = new File(intent.getStringExtra("path"));
                uri = Uri.fromFile(file);
            } else if (intent.hasExtra(Intent.EXTRA_TEXT)) {
                extraText = intent.getStringExtra(Intent.EXTRA_TEXT);
            }
        } else if (intent.hasExtra("path")) {
            file = new File(intent.getStringExtra("path"));
            uri = Uri.fromFile(file);
        }

        TextEditorActivity.EditorTab existing = findExistingTab(act, file, uri);
        String earlyRootOriginal = intent.getStringExtra("rootOriginalPath");
        if (existing == null && earlyRootOriginal != null && !earlyRootOriginal.isEmpty()) {
            existing = findExistingRootTab(act, earlyRootOriginal);
        }
        if (existing != null) {
            if (!existing.modified && file != null && existing.file != null
                    && !file.getAbsolutePath().equals(existing.file.getAbsolutePath())
                    && earlyRootOriginal != null && !earlyRootOriginal.isEmpty()
                    && earlyRootOriginal.equals(existing.rootOriginalPath)) {
                existing.file = file;
                existing.fileUri = uri;
                existing.loaded = false;
                existing.content = null;
                existing.document = null;
                existing.loadFailed = false;
                // Supersede a read still in flight against the old staged copy,
                // otherwise it lands afterwards and re-marks the tab loaded.
                existing.loadToken++;
                existing.loading = false;
            } else if (existing.loadFailed) {
                // Retryable: a failed read must not leave a blank tab behind.
                existing.loaded = false;
                existing.content = null;
            }
            String existingZipFile = intent.getStringExtra("zf");
            String existingZipEntry = intent.getStringExtra("zipEntryPath");
            if ((existing.zipFilePath == null || existing.zipFilePath.isEmpty()) && existingZipFile != null && !existingZipFile.isEmpty()) {
                existing.zipFilePath = existingZipFile;
            }
            if ((existing.zipEntryPath == null || existing.zipEntryPath.isEmpty()) && existingZipEntry != null && !existingZipEntry.isEmpty()) {
                existing.zipEntryPath = existingZipEntry;
            }
            int idx = act.tabs.indexOf(existing);
            selectTab(act, idx);
            act.updateTabsList();
            if (intent.hasExtra("search")) {
                existing.pendingSearch = intent.getStringExtra("search");
                existing.pendingSearchRegex = intent.getBooleanExtra("searchRegex", false);
                existing.pendingSearchMatchCase = intent.getBooleanExtra("searchMatchCase", false);
                if (existing.loaded) {
                    UnifiedEditorFragment f2 = act.getFragment();
                    if (f2 != null) {
                        f2.searchFor(existing.pendingSearch, existing.pendingSearchRegex, existing.pendingSearchMatchCase);
                        existing.pendingSearch = null;
                    }
                }
            }
            return;
        }

        if (file == null && uri == null && extraText == null && !act.tabs.isEmpty()) {
            // Bare launch with a restored session: keep the previously open tabs
            // and show the one that was active, loading only that one.
            if (act.currentIndex < 0 || act.currentIndex >= act.tabs.size()) act.currentIndex = 0;
            selectTab(act, act.currentIndex);
            return;
        }

        TextEditorActivity.EditorTab tab = new TextEditorActivity.EditorTab();
        tab.file = file;
        tab.fileUri = uri;
        tab.axml = isAxml;
        tab.abx = isAbx;
        tab.resEntries = entries;
        tab.poolEncoding = axmlEncoding;
        String zipFileExtra = intent.getStringExtra("zf");
        String zipEntryExtra = intent.getStringExtra("zipEntryPath");
        if (zipFileExtra != null && !zipFileExtra.isEmpty()) tab.zipFilePath = zipFileExtra;
        if (zipEntryExtra != null && !zipEntryExtra.isEmpty()) tab.zipEntryPath = zipEntryExtra;
        if (intent.hasExtra("search")) {
            tab.pendingSearch = intent.getStringExtra("search");
            tab.pendingSearchRegex = intent.getBooleanExtra("searchRegex", false);
            tab.pendingSearchMatchCase = intent.getBooleanExtra("searchMatchCase", false);
        }
        String rootOriginal = intent.getStringExtra("rootOriginalPath");
        if (rootOriginal != null && !rootOriginal.isEmpty() && file != null
                && !rootOriginal.equals(file.getAbsolutePath())) {
            tab.rootOriginalPath = rootOriginal;
        }
        tab.title = tab.rootOriginalPath != null
                ? new File(tab.rootOriginalPath).getName() + " (root)"
                : resolveTitle(act, file, uri);
        // Decoded axml / shared text is applied asynchronously via loadTabContent, exactly
        // like regular files — setting editor text synchronously during onCreate gets wiped
        // by the fragment's deferred initialization. If no text arrived with the intent
        // (e.g. zip flow without rssPath decode), readTabText decodes the binary on disk.
        if (extraText != null && !extraText.isEmpty() && (isAxml || isAbx || (file == null && uri == null))) {
            tab.pendingDecoded = extraText;
        }
        addTabAndOpen(act, tab);
        maybeAutoOpenSiblings(act, tab);
    }

    private static String resolveTitle(TextEditorActivity act, File file, Uri uri) {
        if (file != null) return file.getName();
        if (uri != null) {
            String last = uri.getLastPathSegment();
            if (last != null && !last.isEmpty()) {
                int slash = last.lastIndexOf('/');
                return slash >= 0 ? last.substring(slash + 1) : last;
            }
            return uri.toString();
        }
        return act.getString(android.R.string.untitled);
    }

    static TextEditorActivity.EditorTab findExistingTab(TextEditorActivity act, File file, Uri uri) {
        for (TextEditorActivity.EditorTab tab : act.tabs) {
            if (file != null && file.equals(tab.file)) return tab;
            if (file == null && uri != null && uri.equals(tab.fileUri) && tab.file == null) return tab;
        }
        return null;
    }

    static TextEditorActivity.EditorTab findExistingRootTab(TextEditorActivity act, String rootOriginalPath) {
        if (rootOriginalPath == null || rootOriginalPath.isEmpty()) return null;
        for (TextEditorActivity.EditorTab tab : act.tabs) {
            if (rootOriginalPath.equals(tab.rootOriginalPath)) return tab;
        }
        return null;
    }

    static MinimizedEditors.ParkedState createParkedStateForMinimize(TextEditorActivity act) {
        UnifiedEditorFragment f = act.getFragment();
        TextEditorActivity.EditorTab cur = act.getCurrentTab();
        if (f != null && f.getEditor() != null && cur != null) {
            cur.document = f.getEditor().getText();
            if (!cur.tailLoading && !cur.tailIncomplete) cur.readOnly = !f.getEditor().isEditable();
        }
        List<TextEditorActivity.EditorTab> parkedTabs = new ArrayList<>(act.tabs.size());
        Map<Long, EditorSession> parkedSessions = new HashMap<>();
        for (TextEditorActivity.EditorTab t : act.tabs) {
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
            EditorSession session = act.textSessions().sessions.remove(t.id);
            if (session != null) parkedSessions.put(copy.id, session);
            parkedTabs.add(copy);
        }
        return new ParkedTextState(parkedTabs, act.currentIndex, act.sessionFile(), parkedSessions);
    }
}