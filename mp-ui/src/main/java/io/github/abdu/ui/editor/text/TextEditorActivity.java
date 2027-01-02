package io.github.abdu.ui.editor.text;
import io.github.abdu.app.UiPortsEditor;


import io.github.abdu.ui.editor.core.EditorSettingsActivity;
import io.github.abdu.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.ui.common.util.MinimizedEditors;
import io.github.abdu.domain.editor.DocumentId;
import io.github.abdu.domain.editor.EditBatch;
import io.github.abdu.domain.editor.EditorSession;
import io.github.abdu.domain.editor.TextEdit;
import io.github.abdu.feature.webpreview.detector.WebProjectDetector;
import io.github.abdu.re.api.ManifestPermissionCommenter;
import io.github.abdu.ui.common.base.BaseActivity;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.TextFileEncoding;


import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageButton;

import androidx.annotation.Nullable;


import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.drawerlayout.widget.DrawerLayout;

import com.apk.axml.aXMLUtils.StringPoolChunk;
import com.apk.axml.serializableItems.ResEntry;


import java.io.File;
import io.github.rosemoe.sora.text.Content;

import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.widget.FastScrollerRecyclerView;

public class TextEditorActivity extends BaseActivity implements UnifiedEditorFragment.EditorCallback {

    private static final AtomicLong NEXT_TAB_ID = new AtomicLong();

    static class EditorTab {
        final long id = NEXT_TAB_ID.incrementAndGet();
        String title;
        Uri fileUri;
        File file;
        String pendingSearch;
        boolean pendingSearchRegex;
        boolean pendingSearchMatchCase;
        String rootOriginalPath;
        String zipFilePath;
        String zipEntryPath;
        boolean axml;
        boolean abx;
        String charset = "UTF-8";
        List<ResEntry> resEntries;
        StringPoolChunk.Encoding poolEncoding;
        String pendingDecoded;
        String content;
        Content document;
        volatile TextFileEncoding textEncoding = TextFileEncoding.UTF8;
        volatile TextFileEncoding readEncoding;
        boolean allowLargeText;
        boolean readOnly;
        boolean preserveReadOnlyOnRestore;
        boolean lightweight;
        boolean hasLongLine;
        long fileSize;
        /** Written by loader threads, read by the UI thread. */
        volatile boolean loaded;
        volatile boolean loading;
        volatile boolean loadFailed;
        volatile boolean tailLoading;
        volatile boolean tailIncomplete;
        boolean modified;
        /** Dirty state outside session revisions: encoding-only change or failed save. */
        volatile boolean dirtyHold;
        boolean pendingArchiveUpdate;
        String exportedCopyPath;
        /**
         * Bumped whenever a load is started or superseded. A background read from
         * an earlier attempt compares against it before touching the tab, so a
         * stale staged copy cannot overwrite a newer one with stale content.
         */
        volatile int loadToken;
    }

    DrawerLayout drawerLayout;
    FastScrollerRecyclerView tabsRecyclerView;
    TextTabAdapter tabAdapter;
    ImageButton btnUndo, btnRedo, btnSave, btnWebPreview, btnEdit, btnFile;
    int previewCheckToken = 0;

    Uri currentFileUri;
    File currentFile;
    boolean axml;
    boolean abx;
    boolean manualFinish;
    List<ResEntry> resEntries;

    final List<EditorTab> tabs = new ArrayList<>();
    int currentIndex = -1;

    public boolean isCurrentTabTailPending() {
        EditorTab tab = getCurrentTab();
        return tab != null && (tab.tailLoading || tab.tailIncomplete);
    }

    public boolean isCurrentTabTailIncomplete() {
        EditorTab tab = getCurrentTab();
        return tab != null && tab.tailIncomplete;
    }

    void syncCurrentBinaryFlags(EditorTab tab) {
        if (getCurrentTab() == tab) {
            abx = tab.abx;
            axml = tab.axml;
        }
    }

    String annotateManifestXml(String xml, String entryName) {
        return ManifestPermissionCommenter.annotate(this, xml, entryName);
    }

    @Nullable
    public File getCurrentTabFile() {
        if (currentIndex >= 0 && currentIndex < tabs.size()) {
            return tabs.get(currentIndex).file;
        }
        return currentFile;
    }

    @Nullable
    public String getCurrentTabRootOriginalPath() {
        if (currentIndex >= 0 && currentIndex < tabs.size()) {
            return tabs.get(currentIndex).rootOriginalPath;
        }
        return null;
    }

    /** Folders already scanned for auto-opened sibling text files (once per activity). */
    final Set<String> siblingScannedFolders = new HashSet<>();
    static final int MAX_AUTO_SIBLINGS = 50;

    UnifiedEditorFragment editorFragment;
    // shortcut: session snapshot writes need single-thread FIFO order; upgrade when AppExecutors adds a serial executor.
    final ExecutorService sessionWriter = Executors.newSingleThreadExecutor();
    TextSessionController.TextSessionsHolder textSessionsHolder;

    TextSessionController.TextSessionsHolder textSessions() {
        if (textSessionsHolder == null) {
            textSessionsHolder = new ViewModelProvider(this)
                    .get(TextSessionController.TextSessionsHolder.class);
        }
        return textSessionsHolder;
    }

    boolean wasMinimizedFinishForOps() {
        return wasMinimizedFinish();
    }

    EditorSession sessionFor(EditorTab tab) {
        Map<Long, EditorSession> sessions = textSessions().sessions;
        EditorSession existing = sessions.get(tab.id);
        if (existing != null) return existing;
        DocumentId docId = new DocumentId("text:" + (tab.file != null ? tab.file.getPath() : String.valueOf(tab.id)));
        CharSequence initial = tab.document != null ? tab.document
                : (tab.content != null ? tab.content
                : (tab.pendingDecoded != null ? tab.pendingDecoded : ""));
        EditorSession session = UiPortsEditor.editorSessionFactory()
                .create(docId, initial.toString());
        sessions.put(tab.id, session);
        return session;
    }

    void alignSessionText(EditorSession session, CharSequence text) {
        long length = session.document().text().length();
        CharSequence current = session.document().text().region(0, length);
        if (length == text.length() && current.toString().contentEquals(text)) return;
        session.suppressRecording(true);
        try {
            session.apply(EditBatch.of(session.document().revision(), Collections.singletonList(
                    TextEdit.replace(0, length, text))));
        } finally {
            session.suppressRecording(false);
        }
    }

    EditorSession existingSessionFor(EditorTab tab) {
        UnifiedEditorFragment f = getFragment();
        if (getCurrentTab() == tab && f != null && f.editorSession() != null) {
            return f.editorSession();
        }
        return textSessions().sessions.get(tab.id);
    }

    void syncTabDirty(EditorTab tab) {
        EditorSession session = textSessions().sessions.get(tab.id);
        if (session != null && tab.loaded && !tab.loading) {
            tab.modified = session.document().isDirty() || tab.dirtyHold;
        }
    }

    void syncAllTabDirty() {
        for (EditorTab tab : tabs) syncTabDirty(tab);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_editor);

        initViews();
        WebProjectDetector.init(this);
        setupListeners();
        initEditorFragment();
        ParkedTextState parked = takeParkedState(ParkedTextState.class);
        if (parked != null) {
            tabs.clear();
            tabs.addAll(parked.tabs);
            parked.adoptSessions(textSessions().sessions);
            int target = Math.max(0, Math.min(parked.currentIndex, tabs.size() - 1));
            if (!tabs.isEmpty()) {
                selectTab(target);
                updateTabsList();
            } else {
                handleIntent(getIntent());
            }
        } else {
            restoreSession();
            handleIntent(getIntent());
        }
        EditorLongPressHints.showIfNeeded(this, "text_editor", R.string.text_editor,
                EditorLongPressHints.minimizeHint(),
                EditorLongPressHints.hint(R.string.lp_target_save, R.string.lp_action_save_copy),
                EditorLongPressHints.translateHint());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        ParkedTextState parked = takeParkedState(ParkedTextState.class);
        if (parked != null && !parked.tabs.isEmpty()) {
            tabs.clear();
            tabs.addAll(parked.tabs);
            parked.adoptSessions(textSessions().sessions);
            int target = Math.max(0, Math.min(parked.currentIndex, tabs.size() - 1));
            selectTab(target);
            updateTabsList();
            return;
        }
        handleIntent(intent);
    }


    @Override
    protected void onThemeChanged() {
        // Keep the live tabs and their unsaved buffers; rebuilding the activity reloads them.
        io.github.abdu.ui.common.theme.ThemeRegistry.applyInPlace(this);
        io.github.abdu.ui.common.theme.ThemeRegistry.applyEditorChrome(this);
        UnifiedEditorFragment fragment = getFragment();
        if (fragment != null) fragment.applyThemeInPlace();
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.text_editor, getTabMinimizeTitle(getCurrentTab()));
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return TextEditorTabOps.createParkedStateForMinimize(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (editorFragment != null) {
            editorFragment.loadBottomBarFunctions();
        }
        updateWebPreviewButtonVisibility();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (wasMinimizedFinish()) return;
        UnifiedEditorFragment f = getFragment();
        EditorTab t = getCurrentTab();
        if (f != null && f.getEditor() != null && t != null) {
            t.document = f.getEditor().getText();
            if (!t.tailLoading && !t.tailIncomplete) t.readOnly = !f.getEditor().isEditable();
        }
        persistSession();
    }

    File sessionFile() {
        return TextEditorSessionOps.sessionFile(this);
    }

    void persistSession() {
        TextEditorSessionOps.persistSession(this);
    }

    private void restoreSession() {
        TextEditorSessionOps.restoreSession(this);
    }

    private void initViews() {
        TextEditorChromeOps.initViews(this);
    }

    private void initEditorFragment() {
        TextEditorChromeOps.initEditorFragment(this);
    }

    UnifiedEditorFragment getFragment() {
        if (editorFragment == null) {
            editorFragment = (UnifiedEditorFragment) getSupportFragmentManager()
                    .findFragmentById(R.id.editor_container);
        }
        return editorFragment;
    }

    EditorTab getCurrentTab() {
        if (currentIndex >= 0 && currentIndex < tabs.size()) return tabs.get(currentIndex);
        return null;
    }

    private void setupListeners() {
        TextEditorTabOps.setupListeners(this);
    }

    private String getTabMinimizeTitle(EditorTab t) {
        return TextEditorTabOps.getTabMinimizeTitle(t);
    }

    void updateTabsList() {
        syncAllTabDirty();
        if (tabAdapter != null) tabAdapter.notifyDataSetChanged();
    }

    private String getTabLabel(EditorTab tab) {
        return (tab.modified ? "\u25CF " : "") + tab.title;
    }

    void updateTitleBar() {
        TextEditorChromeOps.updateTitleBar(this);
    }

    void selectTab(int index) {
        TextEditorTabOps.selectTab(this, index);
    }

    private void handleIntent(Intent intent) {
        TextEditorTabOps.handleIntent(this, intent);
    }

    void loadTabContent(EditorTab tab) {
        TextEditorLoadOps.loadTabContent(this, tab);
    }

    void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    static void applyDialogChrome(AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }

    /**
     * @return the tab's text, or null when it could not be read. A null result
     *         never becomes an empty-but-loaded tab, which is what left the
     *         editor blank until the tab was closed and recreated.
     */
    Content readTabText(EditorTab tab, int token, @Nullable TextFileEncoding forcedEncoding) {
        return TextEditorLoadOps.readTabText(this, tab, token, forcedEncoding);
    }

    void saveTabText(EditorTab tab, String text, Runnable onDone) {
        TextEditorSaveOps.saveTabText(this, tab, text, onDone);
    }

    void pickSaveCopyDir(EditorTab tab, String text, boolean isExportCopy) {
        TextEditorSaveOps.pickSaveCopyDir(this, tab, text, isExportCopy);
    }

    void pickSaveCopyDir(EditorTab tab, String text, boolean isExportCopy, boolean plainXml) {
        TextEditorSaveOps.pickSaveCopyDir(this, tab, text, isExportCopy, plainXml);
    }

    void pickSaveCopyDir(EditorTab tab, String text, boolean isExportCopy, boolean plainXml, boolean compiledAxml) {
        TextEditorSaveOps.pickSaveCopyDir(this, tab, text, isExportCopy, plainXml, compiledAxml);
    }

    String tabText(EditorTab tab) {
        return tab.document != null ? tab.document.toString() : (tab.content == null ? "" : tab.content);
    }

    public void updateUndoRedo(boolean canUndo, boolean canRedo) {
        btnUndo.setEnabled(canUndo);
        btnRedo.setEnabled(canRedo);
    }

    @Override
    public void onContentModified(String className) {
        EditorTab t = getCurrentTab();
        if (t != null && !t.loaded) return;
        if (t != null) {
            UnifiedEditorFragment f = getFragment();
            if (f != null && f.editorSession() != null) {
                // Sora can dispatch this callback before the session listener commits.
                t.modified = true;
                if (tabAdapter != null) tabAdapter.notifyDataSetChanged();
            } else {
                t.modified = true;
                updateTabsList();
            }
        }
    }

    @Override
    public void onUndoRedoChanged(boolean canUndo, boolean canRedo) {
        btnUndo.setEnabled(canUndo);
        btnRedo.setEnabled(canRedo);
        EditorTab t = getCurrentTab();
        if (t != null && t.loaded && !t.loading) {
            UnifiedEditorFragment f = getFragment();
            if (f != null && f.editorSession() != null) {
                boolean wasModified = t.modified;
                syncTabDirty(t);
                if (wasModified != t.modified) updateTabsList();
            }
        }
    }

    @Override
    public boolean isAxmlMode() {
        EditorTab t = getCurrentTab();
        return t != null && t.axml;
    }

    @Override
    public void onToggleAxmlMode() {
        TextEditorChromeOps.onToggleAxmlMode(this);
    }

    boolean isXmlFile(EditorTab tab) {
        return TextEditorSaveOps.isXmlFile(this, tab);
    }
    @Override
    public boolean supportsCharset() {
        // Charset capability is now owned by the main TextFileEncoding model.
        return getTextFileEncoding() != null;
    }

    @Override
    public void onCharsetChanged(String charset) {
        TextFileEncoding encoding = findEncoding(charset);
        if (encoding != null) changeTextFileEncoding(encoding, false);
    }

    @Override
    public boolean supportsReload() {
        EditorTab t = getCurrentTab();
        return t != null && (t.file != null || t.fileUri != null);
    }

    @Override
    public boolean supportsAxmlMode() {
        EditorTab t = getCurrentTab();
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

    @Override
    public void onReloadWithCharset(String charset) {
        TextFileEncoding encoding = findEncoding(charset);
        if (encoding != null) changeTextFileEncoding(encoding, true);
        else onReloadRequested();
    }

    @Override
    public void onReloadRequested() {
        reloadCurrentTab();
    }

    private void reloadCurrentTab() {
        TextEditorChromeOps.reloadCurrentTab(this);
    }

    @Nullable
    public TextFileEncoding getTextFileEncoding() {
        return TextEditorLoadOps.getTextFileEncoding(this);
    }

    public void changeTextFileEncoding(TextFileEncoding encoding, boolean reload) {
        TextEditorLoadOps.changeTextFileEncoding(this, encoding, reload);
    }

    @Override
    public void onCloseRequested() {
        TextEditorCloseOps.onCloseRequested(this);
    }

    @Override
    public void onPreferencesRequested() {
        startActivity(new Intent(this, EditorSettingsActivity.class));
    }

    @Override
    protected void onDestroy() {
        TextEditorCloseOps.releaseEditorState(this);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        UnifiedEditorFragment f = getFragment();
        EditorTab t = getCurrentTab();
        if (t != null && t.modified && f != null && f.getEditor() != null) {
            onCloseRequested();
        } else if (!TextEditorCloseOps.consumePendingArchiveUpdate(this, t)) super.onBackPressed();
    }

    void saveFile() {
        UnifiedEditorFragment f = getFragment();
        if (f == null || f.getEditor() == null) return;
        EditorTab tab = getCurrentTab();
        if (tab == null) return;
        saveFile(null);
    }

    void saveButtonFlow() {
        TextEditorChromeOps.saveButtonFlow(this);
    }

    void finishWithArchiveResult(EditorTab tab) {
        TextEditorCloseOps.finishWithArchiveResult(this, tab);
    }

    void saveFile(Runnable onDone) {
        TextEditorSaveOps.saveFile(this, onDone);
    }

    void updateWebPreviewButtonVisibility() {
        TextEditorPreviewOps.updateWebPreviewButtonVisibility(this);
    }
}
