package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.DocumentId;
import io.github.abdurazaaqmohammed.domain.editor.DocumentRepository;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditBatch;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.domain.editor.TextEdit;
import io.github.abdurazaaqmohammed.domain.editor.text.SaveRetryPolicy;
import io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRecord;
import io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRepository;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.ui.webpreview.integration.GlobalEditorPreviewHelper;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.api.ManifestPermissionCommenter;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.abdurazaaqmohammed.util.text.AbxUtil;
import io.github.abdurazaaqmohammed.util.text.FileSize;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;


import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.apk.axml.ResourceTableParser;
import com.apk.axml.aXMLDecoder;
import com.apk.axml.aXMLEncoder;
import com.apk.axml.aXMLUtils.StringPoolChunk;
import com.apk.axml.serializableItems.ResEntry;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.util.concurrent.Future;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.FilterReader;
import java.io.Reader;
import java.io.InterruptedIOException;
import android.provider.OpenableColumns;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentIO;

import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicLong;

import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.domain.editor.text.TextCharsetRules;
import io.github.abdurazaaqmohammed.domain.editor.text.TextLineRules;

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
        return TextTabFlowOps.isCurrentTabTailPending(this);
    }

    public boolean isCurrentTabTailIncomplete() {
        return TextTabFlowOps.isCurrentTabTailIncomplete(this);
    }

    void syncCurrentBinaryFlags(EditorTab tab) {
        TextTabFlowOps.syncCurrentBinaryFlags(this, tab);
    }

    String annotateManifestXml(String xml, String entryName) {
        return TextTabFlowOps.annotateManifestXml(this, xml, entryName);
    }

    @Nullable
    public File getCurrentTabFile() {
        return TextTabFlowOps.getCurrentTabFile(this);
    }

    @Nullable
    public String getCurrentTabRootOriginalPath() {
        return TextTabFlowOps.getCurrentTabRootOriginalPath(this);
    }

    /** Folders already scanned for auto-opened sibling text files (once per activity). */
    final Set<String> siblingScannedFolders = new HashSet<>();
    static final int MAX_AUTO_SIBLINGS = 50;

    UnifiedEditorFragment editorFragment;
    TextSessionController.TextSessionsHolder textSessionsHolder;

    TextSessionController.TextSessionsHolder textSessions() {
        return TextSessionController.textSessions(this);
    }

    EditorSession sessionFor(EditorTab tab) {
        return TextSessionController.sessionFor(this, tab);
    }

    void alignSessionText(EditorSession session, CharSequence text) {
        TextSessionController.alignSessionText(session, text);
    }

    private EditorSession existingSessionFor(EditorTab tab) {
        return TextSessionController.existingSessionFor(this, tab);
    }

    void syncTabDirty(EditorTab tab) {
        TextSessionController.syncTabDirty(this, tab);
    }

    private void syncAllTabDirty() {
        TextSessionController.syncAllTabDirty(this);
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
            int target = Math.max(0, Math.min(parked.currentIndex, tabs.size() - 1));
            if (!tabs.isEmpty()) {
                selectTab(target);
                updateTabsList();
            } else {
                handleIntent(getIntent());
            }
        } else {
            restoreSession();
            // handleIntent() is what selects and loads the tab for whatever was
            // requested. Selecting the restored tab here as well started a read for
            // it even when the user was opening something else, which surfaced that
            // tab's failure (a gone share-menu file, a revoked permission) as an
            // error next to the file actually being opened.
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
        io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.applyInPlace(this);
        io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry.applyEditorChrome(this);
        UnifiedEditorFragment fragment = getFragment();
        if (fragment != null) fragment.applyThemeInPlace();
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.text_editor, getTabMinimizeTitle(getCurrentTab()));
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        UnifiedEditorFragment f = getFragment();
        EditorTab cur = getCurrentTab();
        if (f != null && f.getEditor() != null && cur != null) {
            cur.document = f.getEditor().getText();
            if (!cur.tailLoading && !cur.tailIncomplete) cur.readOnly = !f.getEditor().isEditable();
        }
        List<EditorTab> parkedTabs = new ArrayList<>(tabs.size());
        for (EditorTab t : tabs) {
            EditorTab copy = new EditorTab();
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
        return new ParkedTextState(parkedTabs, currentIndex, sessionFile());
    }

    private static final class ParkedTextState implements MinimizedEditors.ParkedState {
        final List<EditorTab> tabs;
        final int currentIndex;
        final File sessionFile;

        ParkedTextState(List<EditorTab> tabs, int currentIndex, File sessionFile) {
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
        return TextSessionController.sessionFile(this);
    }

    void persistSession() {
        TextSessionController.persistSession(this);
    }

    private void restoreSession() {
        TextSessionController.restoreSession(this);
    }


    private void initViews() {
        TextEditorChrome.initViews(this);
    }

    private void initEditorFragment() {
        TextEditorChrome.initEditorFragment(this);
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
        TextEditorChrome.setupListeners(this);
    }

    private String getTabMinimizeTitle(EditorTab t) {
        return TextEditorChrome.getTabMinimizeTitle(this, t);
    }


    void updateTabsList() {
        syncAllTabDirty();
        if (tabAdapter != null) tabAdapter.notifyDataSetChanged();
    }


    private void updateTitleBar() {
        TextEditorChrome.updateTitleBar(this);
    }

    void selectTab(int index) {
        TextTabFlowOps.selectTab(this, index);
    }

    void addTabAndOpen(EditorTab tab) {
        TextTabFlowOps.addTabAndOpen(this, tab);
    }

    void maybeAutoOpenSiblings(EditorTab source) {
        TextEditorMenuHelper.maybeAutoOpenSiblings(this, source);
    }

    private void handleIntent(Intent intent) {
        TextIntentOps.handleIntent(this, intent);
    }

    EditorTab findExistingTab(File file, Uri uri) {
        return TextIntentOps.findExistingTab(this, file, uri);
    }

    EditorTab findExistingRootTab(String rootOriginalPath) {
        return TextIntentOps.findExistingRootTab(this, rootOriginalPath);
    }


    void loadTabContent(EditorTab tab) {
        TextEditorMenuHelper.loadTabContent(this, tab);
    }

    /**
     * Makes sure {@code tab.file} still points at something readable.
     *
     * <p>Root and Shizuku tabs read from a disposable staged copy in the app
     * cache. That copy can be gone by the time the tab is opened again (the
     * session is restored from disk pointing at the previous run's path), and
     * reusing it produced a blank editor.
     */
    /** Warning threshold, not a hard limit. */
    static final long MAX_TEXT_OPEN_BYTES = 10L * 1024 * 1024;

    long tabSize(EditorTab tab) {
        return TextTabReader.tabSize(this, tab);
    }

    void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    void offerLargeFileWarning(EditorTab tab, int token) {
        TextTabReader.offerLargeFileWarning(this, tab, token);
    }

    boolean ensureReadableFile(EditorTab tab) {
        return TextTabReader.ensureReadableFile(this, tab);
    }

    boolean restage(EditorTab tab) {
        return TextTabReader.restage(this, tab);
    }

    long originalSize(EditorTab tab) {
        return TextTabReader.originalSize(this, tab);
    }

    Content readTabText(EditorTab tab, int token) {
        return TextTabReader.readTabText(this, tab, token);
    }

    Content readTabText(EditorTab tab, int token, @Nullable TextFileEncoding forcedEncoding) {
        return TextTabReader.readTabText(this, tab, token, forcedEncoding);
    }

    void markLoadFailed(EditorTab tab, Throwable error, int token) {
        TextTabReader.markLoadFailed(this, tab, error, token);
    }

    void applyLoadedText(EditorTab tab, CharSequence text, int token) {
        TextTabReader.applyLoadedText(this, tab, text, token);
    }

    void applyLoadedText(EditorTab tab, CharSequence text, int token,
                         @Nullable TextProgressiveLoader.ReadHeadResult tailSpec) {
        TextTabReader.applyLoadedText(this, tab, text, token, tailSpec);
    }


    private void saveTabText(EditorTab tab, String text) {
        saveTabText(tab, text, null);
    }

    void saveTabText(EditorTab tab, String text, Runnable onDone) {
        TextSaveController.saveTabText(this, tab, text, onDone);
    }

    private boolean guardTabWrite(EditorTab tab, Runnable onProceed) {
        return TextSaveController.guardTabWrite(this, tab, onProceed);
    }





    void pickSaveCopyDir(EditorTab tab, String text) {
        TextSaveCopyDialog.pickSaveCopyDir(this, tab, text);
    }

    void pickSaveCopyDir(EditorTab tab, String text, boolean isExportCopy) {
        TextSaveCopyDialog.pickSaveCopyDir(this, tab, text, isExportCopy);
    }

    void pickSaveCopyDir(EditorTab tab, String text, boolean isExportCopy, boolean plainXml) {
        TextSaveCopyDialog.pickSaveCopyDir(this, tab, text, isExportCopy, plainXml);
    }

    void pickSaveCopyDir(EditorTab tab, String text, boolean isExportCopy,
                                 boolean plainXml, boolean compiledAxml) {
        TextSaveCopyDialog.pickSaveCopyDir(this, tab, text, isExportCopy, plainXml, compiledAxml);
    }




    public void updateUndoRedo(boolean canUndo, boolean canRedo) {
        TextTabFlowOps.updateUndoRedo(this, canUndo, canRedo);
    }

    @Override
    public void onContentModified(String className) {
        TextTabFlowOps.onContentModified(this, className);
    }

    @Override
    public void onUndoRedoChanged(boolean canUndo, boolean canRedo) {
        TextTabFlowOps.onUndoRedoChanged(this, canUndo, canRedo);
    }

    @Override
    public boolean isAxmlMode() {
        return TextTabFlowOps.isAxmlMode(this);
    }

    @Override
    public void onToggleAxmlMode() {
        TextTabFlowOps.onToggleAxmlMode(this);
    }

    boolean isXmlFile(EditorTab tab) {
        return TextTabFlowOps.isXmlFile(this, tab);
    }

    @Override
    public boolean supportsCharset() {
        return TextTabFlowOps.supportsCharset(this);
    }

    @Override
    public void onCharsetChanged(String charset) {
        TextTabFlowOps.onCharsetChanged(this, charset);
    }

    @Override
    public boolean supportsReload() {
        return TextTabFlowOps.supportsReload(this);
    }

    @Override
    public boolean supportsAxmlMode() {
        return TextTabFlowOps.supportsAxmlMode(this);
    }

    @Override
    public void onReloadWithCharset(String charset) {
        TextTabFlowOps.onReloadWithCharset(this, charset);
    }

    @Override
    public void onReloadRequested() {
        TextTabFlowOps.onReloadRequested(this);
    }

    @Nullable
    public TextFileEncoding getTextFileEncoding() {
        return TextTabFlowOps.getTextFileEncoding(this);
    }

    public void changeTextFileEncoding(TextFileEncoding encoding, boolean reload) {
        TextTabFlowOps.changeTextFileEncoding(this, encoding, reload);
    }

    @Override
    public void onCloseRequested() {
        TextTabFlowOps.onCloseRequested(this);
    }


    @Override
    public void onPreferencesRequested() {
        startActivity(new Intent(this, EditorSettingsActivity.class));
    }

    @Override
    protected void onDestroy() {
        TextSessionController.writeRecoveryCache(this);
        super.onDestroy();
    }

    // Package-private bridge: wasMinimizedFinish() is protected final in a
    // foreign package; satellites may not call it through the host reference.
    boolean wasMinimizedFinishForOps() {
        return wasMinimizedFinish();
    }

    @Override
    public void onBackPressed() {
        if (TextTabFlowOps.interceptBackPress(this)) return;
        super.onBackPressed();
    }

    void saveFile() {
        TextSaveController.saveFile(this);
    }

    void saveButtonFlow() {
        TextSaveController.saveButtonFlow(this);
    }

    void finishWithArchiveResult(EditorTab tab) {
        TextSaveController.finishWithArchiveResult(this, tab);
    }

    void saveFile(Runnable onDone) {
        TextSaveController.saveFile(this, onDone);
    }

    String tabText(EditorTab tab) {
        return TextSaveController.tabText(tab);
    }


    void updateWebPreviewButtonVisibility() {
        TextWebPreviewOps.updateWebPreviewButtonVisibility(this);
    }


}
