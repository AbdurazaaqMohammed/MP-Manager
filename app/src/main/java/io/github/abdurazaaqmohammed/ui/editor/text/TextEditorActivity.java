package io.github.abdurazaaqmohammed.ui.editor.text;


import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorSettingsActivity;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.DocumentId;
import io.github.abdurazaaqmohammed.domain.editor.DocumentRepository;
import io.github.abdurazaaqmohammed.domain.editor.DocumentSnapshot;
import io.github.abdurazaaqmohammed.domain.editor.EditBatch;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.SaveResult;
import io.github.abdurazaaqmohammed.domain.editor.TextEdit;
import io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRecord;
import io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRepository;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.feature.webpreview.detector.WebProjectDetector;
import io.github.abdurazaaqmohammed.feature.webpreview.integration.GlobalEditorPreviewHelper;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.apk.ManifestPermissionCommenter;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DeadManWarningDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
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
import android.widget.LinearLayout;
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
import com.google.android.material.button.MaterialButton;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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

    private DrawerLayout drawerLayout;
    private FastScrollerRecyclerView tabsRecyclerView;
    private TabRowAdapter tabAdapter;
    private ImageButton btnUndo, btnRedo, btnSave, btnWebPreview, btnEdit, btnFile;
    private int previewCheckToken = 0;

    private Uri currentFileUri;
    private File currentFile;
    private boolean axml;
    private boolean abx;
    private boolean manualFinish;
    private List<ResEntry> resEntries;

    final List<EditorTab> tabs = new ArrayList<>();
    private int currentIndex = -1;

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

    private UnifiedEditorFragment editorFragment;
    // shortcut: session snapshot writes need single-thread FIFO order; upgrade when AppExecutors adds a serial executor.
    private final ExecutorService sessionWriter = Executors.newSingleThreadExecutor();
    private TextSessionsHolder textSessionsHolder;

    /** Holds one business session per open tab across configuration recreation. */
    public static final class TextSessionsHolder extends ViewModel {
        final Map<Long, EditorSession> sessions = new HashMap<>();

        @Override
        protected void onCleared() {
            for (EditorSession session : sessions.values()) {
                session.close();
            }
            sessions.clear();
        }
    }

    private TextSessionsHolder textSessions() {
        if (textSessionsHolder == null) {
            textSessionsHolder = new ViewModelProvider(this).get(TextSessionsHolder.class);
        }
        return textSessionsHolder;
    }

    EditorSession sessionFor(EditorTab tab) {
        Map<Long, EditorSession> sessions = textSessions().sessions;
        EditorSession existing = sessions.get(tab.id);
        if (existing != null) return existing;
        DocumentId docId = new DocumentId("text:" + (tab.file != null ? tab.file.getPath() : String.valueOf(tab.id)));
        CharSequence initial = tab.document != null ? tab.document
                : (tab.content != null ? tab.content
                : (tab.pendingDecoded != null ? tab.pendingDecoded : ""));
        EditorSession session = ServiceLocator.get().editorSessionFactory()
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

    private EditorSession existingSessionFor(EditorTab tab) {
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

    private void syncAllTabDirty() {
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
        Map<Long, EditorSession> parkedSessions = new HashMap<>();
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
            EditorSession session = textSessions().sessions.remove(t.id);
            if (session != null) parkedSessions.put(copy.id, session);
            parkedTabs.add(copy);
        }
        return new ParkedTextState(parkedTabs, currentIndex, sessionFile(), parkedSessions);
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

    private String sessionSource() {
        Intent intent = getIntent();
        String source = intent.getStringExtra("rootOriginalPath");
        if (source == null) source = intent.getStringExtra("path");
        if (source == null && intent.getData() != null) source = intent.getData().toString();
        return source;
    }

    private String sessionSourceKey() {
        String source = sessionSource();
        return source != null ? source : "default";
    }

    private File sessionFile() {
        String source = sessionSource();
        return new File(getCacheDir(), source == null ? "text_editor_session.json"
                : "text_editor_session_" + Integer.toHexString(source.hashCode()) + ".json");
    }

    private TextSessionRepository sessionStore() {
        return ServiceLocator.get().textSessionStore(getCacheDir(), sessionSourceKey());
    }

    void persistSession() {
        try {
            syncAllTabDirty();
            UnifiedEditorFragment f = getFragment();
            List<TextSessionRecord.Tab> baseTabs = new ArrayList<>();
            List<Integer> snapshotIndices = new ArrayList<>();
            List<Content> snapshots = new ArrayList<>();
            int savedCurrent = 0;
            for (int i = 0; i < tabs.size(); i++) {
                EditorTab t = tabs.get(i);
                if (t.axml || t.abx) continue;
                String inlineContent = null;
                boolean untitledWithText = t.file == null && t.fileUri == null && t.loaded
                        && (t.document != null ? t.document.length() > 0 : t.content != null && !t.content.isEmpty());
                if ((t.modified || untitledWithText) && !t.tailLoading && !t.tailIncomplete) {
                    Content content = i == currentIndex && f != null && f.getEditor() != null
                            ? f.getEditor().getText() : t.document;
                    if (content == null && t.pendingDecoded != null) content = new Content(t.pendingDecoded);
                    // Persist only loaded buffers or non-empty captures as content.
                    if (content != null && (t.loaded || content.length() > 0)) {
                        snapshotIndices.add(baseTabs.size());
                        snapshots.add(content.copyTextShallow());
                    } else if (t.content != null && !t.content.isEmpty()) {
                        inlineContent = t.content;
                    }
                }
                TextSessionRecord.Tab recordTab = new TextSessionRecord.Tab(
                        t.title,
                        t.file != null ? t.file.getPath() : null,
                        t.file == null && t.fileUri != null ? t.fileUri.toString() : null,
                        t.rootOriginalPath != null && !t.rootOriginalPath.isEmpty() ? t.rootOriginalPath : null,
                        t.zipFilePath != null && !t.zipFilePath.isEmpty() ? t.zipFilePath : null,
                        t.zipEntryPath != null && !t.zipEntryPath.isEmpty() ? t.zipEntryPath : null,
                        t.modified,
                        t.textEncoding.charsetName(),
                        t.textEncoding.hasBom(),
                        t.readEncoding != null ? t.readEncoding.charsetName() : null,
                        t.readEncoding != null && t.readEncoding.hasBom(),
                        t.readOnly,
                        t.lightweight,
                        t.hasLongLine,
                        TextCharsetRules.defaultInstance.normalizeCharset(t.charset),
                        t.pendingArchiveUpdate,
                        inlineContent);
                if (i == currentIndex) savedCurrent = baseTabs.size();
                baseTabs.add(recordTab);
            }
            File legacyFile = sessionFile();
            TextSessionRepository store = sessionStore();
            final int finalCurrent = savedCurrent;
            sessionWriter.execute(() -> {
                try {
                    Map<Integer, String> textByIndex = new HashMap<>();
                    for (int i = 0; i < snapshots.size(); i++) {
                        textByIndex.put(snapshotIndices.get(i), snapshots.get(i).toString());
                    }
                    List<TextSessionRecord.Tab> finalTabs = new ArrayList<>(baseTabs.size());
                    for (int i = 0; i < baseTabs.size(); i++) {
                        TextSessionRecord.Tab tab = baseTabs.get(i);
                        String content = textByIndex.get(i);
                        finalTabs.add(content != null ? withContent(tab, content) : tab);
                    }
                    store.persist(new TextSessionRecord(finalTabs, finalCurrent)).get();
                    // Drop the legacy file so fallback never resurrects a stale session.
                    if (legacyFile.isFile()) legacyFile.delete();
                } catch (Exception ignored) {}
            });
        } catch (Exception ignored) { }
    }

    private static TextSessionRecord.Tab withContent(TextSessionRecord.Tab t, String content) {
        return new TextSessionRecord.Tab(t.title, t.path, t.uri, t.rootOriginal,
                t.zipFile, t.zipEntry, t.modified, t.textCharset, t.textBom,
                t.readCharset, t.readBom, t.readOnly, t.lightweight, t.hasLongLine,
                t.charset, t.pendingArchive, content);
    }

    private void restoreSession() {
        // Adapter restore waits on its worker; legacy restore also read here.
        TextSessionRecord record = sessionStore().restore(sessionSourceKey()).orElse(null);
        if (record != null) {
            final File legacyFile = sessionFile();
            if (legacyFile.isFile()) AppExecutors.io().execute(legacyFile::delete);
            applySessionRecord(record);
            return;
        }
        // Read-only compatibility for pre-adapter session files; next persist migrates.
        TextSessionRecord legacy = readLegacySession(sessionFile());
        if (legacy != null) applySessionRecord(legacy);
    }

    private TextSessionRecord readLegacySession(File file) {
        if (!file.isFile()) return null;
        try (InputStream is = FileUtils.getInputStream(file);
             BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line).append('\n');
            JSONObject root = new JSONObject(sb.toString());
            JSONArray arr = root.optJSONArray("tabs");
            if (arr == null || arr.length() == 0) return null;
            List<TextSessionRecord.Tab> records = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                records.add(new TextSessionRecord.Tab(
                        o.optString("title", null),
                        o.has("file") ? o.optString("file", null) : null,
                        o.optString("uri", null),
                        o.optString("rootOriginal", null),
                        o.optString("zipFile", null),
                        o.optString("zipEntry", null),
                        o.optBoolean("modified", false),
                        o.optString("textCharset", "UTF-8"),
                        o.optBoolean("textBom", false),
                        o.has("readCharset") ? o.optString("readCharset", null) : null,
                        o.optBoolean("readBom", false),
                        o.optBoolean("readOnly", false),
                        o.optBoolean("lightweight", false),
                        o.optBoolean("hasLongLine", false),
                        o.optString("charset", "UTF-8"),
                        o.optBoolean("pendingArchive", false),
                        o.optString("content", null)));
            }
            return new TextSessionRecord(records, root.optInt("current", 0));
        } catch (Exception e) {
            // Corrupt legacy session cache: start fresh instead of blocking the editor.
            file.delete();
            return null;
        }
    }

    private void applySessionRecord(TextSessionRecord record) {
        for (TextSessionRecord.Tab tab : record.tabs) {
            EditorTab t = new EditorTab();
            t.title = tab.title != null ? tab.title : getString(android.R.string.untitled);
            if (tab.path != null) {
                t.file = new File(tab.path);
                t.fileUri = Uri.fromFile(t.file);
            } else if (tab.uri != null) {
                t.fileUri = Uri.parse(tab.uri);
            }
            if (tab.rootOriginal != null && !tab.rootOriginal.isEmpty()) {
                t.rootOriginalPath = tab.rootOriginal;
                if (!t.title.endsWith(" (root)")) {
                    t.title = new File(tab.rootOriginal).getName() + " (root)";
                }
            }
            if (tab.zipFile != null && !tab.zipFile.isEmpty()) t.zipFilePath = tab.zipFile;
            if (tab.zipEntry != null && !tab.zipEntry.isEmpty()) t.zipEntryPath = tab.zipEntry;
            t.modified = tab.modified;
            try {
                t.textEncoding = new TextFileEncoding(tab.textCharset != null ? tab.textCharset : "UTF-8", tab.textBom);
                if (tab.readCharset != null) {
                    t.readEncoding = new TextFileEncoding(tab.readCharset, tab.readBom);
                }
            } catch (IllegalArgumentException ignored) { }
            t.readOnly = tab.readOnly;
            t.lightweight = tab.lightweight;
            t.hasLongLine = tab.hasLongLine;
            t.charset = tab.charset != null ? tab.charset : "UTF-8";
            t.pendingArchiveUpdate = tab.pendingArchive;
            String savedContent = tab.content;
            if (savedContent != null && !savedContent.isEmpty()) {
                // Replay unsaved text through the normal async load after the editor exists.
                t.pendingDecoded = savedContent;
            } else if (t.file == null && t.fileUri == null && t.rootOriginalPath == null) {
                continue;
            }
            tabs.add(t);
        }
        if (!tabs.isEmpty()) {
            currentIndex = Math.max(0, Math.min(record.currentIndex, tabs.size() - 1));
            updateTabsList();
        }
    }

    private void initViews() {
        drawerLayout = findViewById(R.id.drawer_layout);
        btnUndo = findViewById(R.id.btn_undo);
        btnRedo = findViewById(R.id.btn_redo);
        btnSave = findViewById(R.id.btn_save);
        btnWebPreview = findViewById(R.id.btn_web_preview);
        btnEdit = findViewById(R.id.btn_edit);
        btnFile = findViewById(R.id.btn_file);
        if (btnWebPreview != null) {
            TooltipCompat.setTooltipText(btnWebPreview, getString(R.string.wp_action_open_preview));
        }

        tabsRecyclerView = findViewById(R.id.tabs_recycler_view);
        tabsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        tabAdapter = new TabRowAdapter();
        tabsRecyclerView.setAdapter(tabAdapter);

        Toolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationContentDescription(getString(R.string.navigation_drawer_open));
        toolbar.setNavigationOnClickListener(v -> drawerLayout.openDrawer(GravityCompat.START));
    }

    private void initEditorFragment() {
        FragmentManager fm = getSupportFragmentManager();
        editorFragment = (UnifiedEditorFragment) fm.findFragmentById(R.id.editor_container);
        if (editorFragment == null) {
            // Pass null (not "") for content: a non-null initialContentText makes the fragment's
            // posted init runnable wipe whatever text we set synchronously (e.g. decoded axml)
            editorFragment = UnifiedEditorFragment.newInstance(null, "Editor", null, UnifiedEditorFragment.TYPE_TEXT);
            fm.beginTransaction().replace(R.id.editor_container, editorFragment).commit();
            fm.executePendingTransactions();
        }
        editorFragment.setCallback(this);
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
        btnUndo.setOnClickListener(v -> {
            UnifiedEditorFragment f = getFragment();
            if (f == null) return;
            if (f.editorSession() != null) {
                f.undoFromBusiness();
                updateUndoRedo(f.canUndoFromBusiness(), f.canRedoFromBusiness());
            } else if (f.getEditor() != null) {
                if (f.getEditor().canUndo()) f.getEditor().undo();
                updateUndoRedo(f.getEditor().canUndo(), f.getEditor().canRedo());
            }
        });

        btnRedo.setOnClickListener(v -> {
            UnifiedEditorFragment f = getFragment();
            if (f == null) return;
            if (f.editorSession() != null) {
                f.redoFromBusiness();
                updateUndoRedo(f.canUndoFromBusiness(), f.canRedoFromBusiness());
            } else if (f.getEditor() != null) {
                if (f.getEditor().canRedo()) f.getEditor().redo();
                updateUndoRedo(f.getEditor().canUndo(), f.getEditor().canRedo());
            }
        });

        btnSave.setOnClickListener(v -> saveButtonFlow());
        btnSave.setOnLongClickListener(v -> {
            EditorTab tab = getCurrentTab();
            if (tab == null) return true;
            UnifiedEditorFragment f = getFragment();
            String text = f != null && f.getEditor() != null ? f.getEditor().getText().toString() : tabText(tab);
            pickSaveCopyDir(tab, text != null ? text : "", true);
            return true;
        });

        if (btnWebPreview != null) {
            btnWebPreview.setOnClickListener(v -> previewCurrentHtmlTab());
        }

        btnEdit.setOnClickListener(v -> {
            UnifiedEditorFragment f = getFragment();
            if (f != null) f.showEditMenu(btnEdit);
        });

        btnFile.setOnClickListener(v -> {
            UnifiedEditorFragment f = getFragment();
            if (f != null) f.showFileMenu(btnFile);
        });

        btnFile.setOnLongClickListener(v -> {
            EditorTab t = getCurrentTab();
            MinimizedEditors.minimize(this, R.string.text_editor, getTabMinimizeTitle(t));
            return true;
        });
    }

    private String getTabMinimizeTitle(EditorTab t) {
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

    private class TabRowAdapter extends RecyclerView.Adapter<TabRowAdapter.TabVH> {

        private static class TabVH extends RecyclerView.ViewHolder {
            final TextView title;
            final View close;

            TabVH(@NonNull View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.tab_title);
                close = itemView.findViewById(R.id.tab_close);
            }
        }

        @NonNull
        @Override
        public TabVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new TabVH(getLayoutInflater().inflate(R.layout.editor_tab_item, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull TabVH holder, int position) {
            EditorTab tab = tabs.get(position);
            holder.title.setText(getTabLabel(tab));
            holder.title.setTextColor(position == currentIndex
                    ? MaterialColors.getColor(holder.title, android.R.attr.colorPrimary, Color.BLUE)
                    : MaterialColors.getColor(holder.title, com.google.android.material.R.attr.colorOnSurface, Color.BLACK));
            holder.close.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos >= 0) closeTab(pos);
            });
            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getBindingAdapterPosition();
                if (pos >= 0) {
                    selectTab(pos);
                    drawerLayout.closeDrawer(GravityCompat.START);
                }
            });
        }

        @Override
        public int getItemCount() {
            return tabs.size();
        }
    }

    void updateTabsList() {
        syncAllTabDirty();
        if (tabAdapter != null) tabAdapter.notifyDataSetChanged();
        UnifiedEditorFragment f = getFragment();
        if (f != null) f.updateHeaderTitle();
    }

    public boolean isCurrentTabModified() {
        EditorTab t = getCurrentTab();
        return t != null && t.modified;
    }

    private String getTabLabel(EditorTab tab) {
        return (tab.modified ? "\u25CF " : "") + tab.title;
    }

    private void updateTitleBar() {
        EditorTab t = getCurrentTab();
        Toolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setTitle(null);
        toolbar.setSubtitle(null);
        UnifiedEditorFragment f = getFragment();
        if (f != null) {
            f.setHeaderTitle(t != null ? displayTabName(t) : null);
        }
    }

    private String displayTabName(EditorTab t) {
        if (!TextUtils.isEmpty(t.rootOriginalPath)) return new File(t.rootOriginalPath).getName();
        return t.file != null ? t.file.getName() : t.title;
    }

    public CharSequence getFullTitlePopupText() {
        EditorTab t = getCurrentTab();
        if (t == null) return null;
        String name = displayTabName(t);
        String fullPath = !TextUtils.isEmpty(t.rootOriginalPath) ? t.rootOriginalPath
                : (t.zipFilePath != null && t.zipEntryPath != null) ? t.zipFilePath + "!" + t.zipEntryPath
                : t.file != null ? t.file.getAbsolutePath()
                : t.fileUri != null ? t.fileUri.toString() : null;
        return !TextUtils.isEmpty(fullPath) && !fullPath.equals(name)
                ? (name != null ? name : "") + "\n" + fullPath : name;
    }

    private void selectTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        UnifiedEditorFragment f = getFragment();

        if (currentIndex >= 0 && currentIndex < tabs.size() && currentIndex != index
                && f != null && f.getEditor() != null) {
            EditorTab previous = tabs.get(currentIndex);
            previous.document = f.getEditor().getText();
            if (!previous.tailLoading && !previous.tailIncomplete) previous.readOnly = !f.getEditor().isEditable();
        }

        currentIndex = index;
        EditorTab t = tabs.get(index);
        currentFile = t.file;
        currentFileUri = t.fileUri;
        axml = t.axml;
        abx = t.abx;
        resEntries = t.resEntries;
        if (f != null) f.setAxml(t.axml);
        String fname = t.rootOriginalPath != null ? new File(t.rootOriginalPath).getName()
                : (t.file != null ? t.file.getName() : t.title);
        if (f != null) {
            f.setLargeFileMode(t.lightweight, t.hasLongLine);
            f.setFileName(fname);
        }

        if (f != null && f.getEditor() != null && t.loaded) {
            EditorSession session = sessionFor(t);
            syncTabDirty(t);
            CharSequence viewText = t.document != null ? t.document
                    : session.document().text().region(0, session.document().text().length());
            f.attachSessionAndProject(session, viewText, true);
            t.document = f.getEditor().getText();
            f.getEditor().setEditable(!t.readOnly && !t.tailLoading && !t.tailIncomplete);
            t.content = null;
        } else if (f != null && f.getEditor() != null) {
            EditorSession session = sessionFor(t);
            CharSequence viewText = session.document().text().region(0, session.document().text().length());
            f.attachSessionAndProject(session, viewText, false);
            t.document = f.getEditor().getText();
            f.getEditor().setEditable(false);
        }
        // Content is fetched when the tab is actually shown, never up front for
        // every open tab. A tab whose load failed stays retryable because
        // markLoadFailed() clears the loading flag.
        if (!t.loaded && !t.loading) loadTabContent(t);
        if (f != null) f.refreshStatusStrip();
        updateTitleBar();
        updateTabsList();
        updateWebPreviewButtonVisibility();
        tabsRecyclerView.scrollToPosition(index);
    }

    private void addTabAndOpen(EditorTab tab) {
        tabs.add(tab);
        // selectTab() starts the load, so this tab is read exactly once.
        selectTab(tabs.size() - 1);
        persistSession();
    }

    /**
     * Opens the other text files in the same folder as silent tabs in the
     * left file list, so switching between e.g. a.md / b.txt / c.ini / d.json
     * is one tap. Runs once per folder per activity; elevated (root/Shizuku)
     * siblings are added as lazy root tabs and staged only when selected.
     */
    private void maybeAutoOpenSiblings(final EditorTab source) {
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
                if (PrivilegeManager.Staging.isStagingFile(this, source.file)) return;
            } catch (Exception ignored) {
                return;
            }
            logicalFile = source.file;
        }
        File parent = logicalFile.getParentFile();
        if (parent == null) return;
        String folderKey = (elevated ? "elevated:" : "plain:") + parent.getAbsolutePath();
        if (!siblingScannedFolders.add(folderKey)) return;

        final boolean isElevated = elevated;
        final String parentPath = parent.getAbsolutePath();
        final String sourceName = logicalFile.getName();
        final android.content.Context appCtx = getApplicationContext();
        AppExecutors.io().execute(() -> {
            List<EditorTab> siblings = new ArrayList<>();
            try {
                File[] kids = isElevated
                        ? PrivilegeManager.Files.listWithStat(appCtx, parentPath)
                        : new File(parentPath).listFiles();
                if (kids == null || kids.length == 0) return;
                Arrays.sort(kids, (a, b) -> FileSorting.compareNaturalIgnoreCase(a.getName(), b.getName()));
                for (File kid : kids) {
                    if (siblings.size() >= MAX_AUTO_SIBLINGS) break;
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
                    if (!regular || length > MAX_TEXT_OPEN_BYTES) continue;
                    EditorTab t = new EditorTab();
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
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (isFinishing() || isDestroyed()) return;
                int added = 0;
                for (EditorTab t : siblings) {
                    // Re-check on the UI thread: a sibling may have been opened
                    // (or auto-added) while the scan was running.
                    if (t.rootOriginalPath != null) {
                        if (findExistingRootTab(t.rootOriginalPath) != null) continue;
                    } else if (findExistingTab(t.file, t.fileUri) != null) {
                        continue;
                    }
                    tabs.add(t);
                    added++;
                }
                if (added > 0) {
                    updateTabsList();
                    persistSession();
                }
            });
        });
    }

    private void handleIntent(Intent intent) {
        String action = intent.getAction();
        UnifiedEditorFragment f = getFragment();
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
                            this, decoder.decodeAsString(), intent.getStringExtra("path"));
                    axmlEncoding = decoder.getPoolEncoding();
                } catch (Exception e) { new ErrorUtil(this).showError(e); }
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

        EditorTab existing = findExistingTab(file, uri);
        String earlyRootOriginal = intent.getStringExtra("rootOriginalPath");
        if (existing == null && earlyRootOriginal != null && !earlyRootOriginal.isEmpty()) {
            existing = findExistingRootTab(earlyRootOriginal);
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
            int idx = tabs.indexOf(existing);
            selectTab(idx);
            updateTabsList();
            if (intent.hasExtra("search")) {
                existing.pendingSearch = intent.getStringExtra("search");
                existing.pendingSearchRegex = intent.getBooleanExtra("searchRegex", false);
                existing.pendingSearchMatchCase = intent.getBooleanExtra("searchMatchCase", false);
                if (existing.loaded) {
                    UnifiedEditorFragment f2 = getFragment();
                    if (f2 != null) {
                        f2.searchFor(existing.pendingSearch, existing.pendingSearchRegex, existing.pendingSearchMatchCase);
                        existing.pendingSearch = null;
                    }
                }
            }
            return;
        }

        if (file == null && uri == null && extraText == null && !tabs.isEmpty()) {
            // Bare launch with a restored session: keep the previously open tabs
            // and show the one that was active, loading only that one.
            if (currentIndex < 0 || currentIndex >= tabs.size()) currentIndex = 0;
            selectTab(currentIndex);
            return;
        }

        EditorTab tab = new EditorTab();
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
                : resolveTitle(file, uri);
        // Decoded axml / shared text is applied asynchronously via loadTabContent, exactly
        // like regular files — setting editor text synchronously during onCreate gets wiped
        // by the fragment's deferred initialization. If no text arrived with the intent
        // (e.g. zip flow without rssPath decode), readTabText decodes the binary on disk.
        if (extraText != null && !extraText.isEmpty() && (isAxml || isAbx || (file == null && uri == null))) {
            tab.pendingDecoded = extraText;
        }
        addTabAndOpen(tab);
        maybeAutoOpenSiblings(tab);
    }

    private String resolveTitle(File file, Uri uri) {
        if (file != null) return file.getName();
        if (uri != null) {
            String last = uri.getLastPathSegment();
            if (last != null && !last.isEmpty()) {
                int slash = last.lastIndexOf('/');
                return slash >= 0 ? last.substring(slash + 1) : last;
            }
            return uri.toString();
        }
        return getString(android.R.string.untitled);
    }

    EditorTab findExistingTab(File file, Uri uri) {
        for (EditorTab tab : tabs) {
            if (file != null && file.equals(tab.file)) return tab;
            if (file == null && uri != null && uri.equals(tab.fileUri) && tab.file == null) return tab;
        }
        return null;
    }

    EditorTab findExistingRootTab(String rootOriginalPath) {
        if (rootOriginalPath == null || rootOriginalPath.isEmpty()) return null;
        for (EditorTab tab : tabs) {
            if (rootOriginalPath.equals(tab.rootOriginalPath)) return tab;
        }
        return null;
    }

    private void offerLargeFileWarning(final EditorTab tab,
                                       final int token) {
        if (isFinishing() || isDestroyed() || tab.loadToken != token || !tabs.contains(tab)) return;
        String path = tab.file != null ? tab.file.getAbsolutePath() : null;
        String message = getString(R.string.editor_large_file_warning,
                FileSize.getHumanReadableFileSize(tab.fileSize));
        boolean canOpenPaged = path != null && tab.zipFilePath == null && !tab.axml && !tab.abx;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(this)
                .setTitle(R.string.editor_large_file_title)
                .setNegativeButton(android.R.string.cancel, null);

        final AlertDialog[] dialogRef = new AlertDialog[1];
        if (canOpenPaged) {
            Context ctx = builder.getContext();
            int padH = KeyboardUtil.dp(ctx, 24);
            int padTop = KeyboardUtil.dp(ctx, 12);
            int padBot = KeyboardUtil.dp(ctx, 4);
            int gap = KeyboardUtil.dp(ctx, 8);
            LinearLayout body = new LinearLayout(ctx);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(padH, padTop, padH, padBot);

            TextView msg = new TextView(ctx);
            msg.setText(message);
            msg.setTextSize(14f);
            msg.setTextColor(MaterialColors.getColor(
                    ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
            AppFont.applyTo(msg);
            body.addView(msg, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout.LayoutParams firstLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            firstLp.topMargin = KeyboardUtil.dp(ctx, 16);
            MaterialButton pagedBtn = UiButtons.create(ctx, R.string.paged_editor_title, UiButtons.Variant.PRIMARY);
            AppFont.applyTo(pagedBtn);
            pagedBtn.setOnClickListener(v -> {
                if (dialogRef[0] != null) dialogRef[0].dismiss();
                Intent i = new Intent(this, PagedTextEditorActivity.class)
                        .putExtra("path", path);
                if (tab.rootOriginalPath != null) {
                    i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                }
                startActivity(i);
                if (tabs.size() == 1) finish();
            });
            body.addView(pagedBtn, firstLp);

            LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nextLp.topMargin = gap;
            MaterialButton textBtn = UiButtons.create(ctx, R.string.editor_open_text_anyway, UiButtons.Variant.OUTLINED);
            AppFont.applyTo(textBtn);
            textBtn.setOnClickListener(v -> {
                if (dialogRef[0] != null) dialogRef[0].dismiss();
                tab.allowLargeText = true;
                tab.loading = false;
                loadTabContent(tab);
            });
            body.addView(textBtn, nextLp);

            LinearLayout.LayoutParams hexLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hexLp.topMargin = gap;
            MaterialButton hexBtn = UiButtons.create(ctx, R.string.hex_editor, UiButtons.Variant.OUTLINED);
            AppFont.applyTo(hexBtn);
            hexBtn.setOnClickListener(v -> {
                if (dialogRef[0] != null) dialogRef[0].dismiss();
                Intent i = new Intent(this, HexEditorActivity.class)
                        .putExtra("path", path);
                if (tab.rootOriginalPath != null) {
                    i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                }
                startActivity(i);
            });
            body.addView(hexBtn, hexLp);

            builder.setView(KeyboardUtil.boundedScroll(ctx, body, 0.85f));
        } else {
            builder.setMessage(message)
                    .setPositiveButton(R.string.editor_open_text_anyway, (d, w) -> {
                        tab.allowLargeText = true;
                        tab.loading = false;
                        loadTabContent(tab);
                    });
            if (path != null) {
                builder.setNeutralButton(R.string.hex_editor, (d, w) -> {
                    Intent i = new Intent(this, HexEditorActivity.class)
                            .putExtra("path", path);
                    if (tab.rootOriginalPath != null) {
                        i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                    }
                    if (tab.zipFilePath != null) i.putExtra("zf", tab.zipFilePath);
                    if (tab.zipEntryPath != null) i.putExtra("zipEntryPath", tab.zipEntryPath);
                    startActivity(i);
                });
            }
        }

        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        dialogRef[0] = dialog;
        dialog.setOnDismissListener(d -> { if (tab.loadToken == token) tab.loading = false; });
        applyDialogChrome(dialog);
    }

    private void loadTabContent(EditorTab tab) {
        if (tab == null) return;
        tab.loading = true;
        tab.loadFailed = false;
        final int token = ++tab.loadToken;
        AppExecutors.io().execute(() -> {
            try {
                if (tab.pendingDecoded == null && (tab.file != null || tab.fileUri != null
                        || tab.rootOriginalPath != null) && !ensureReadableFile(tab)) {
                    markLoadFailed(tab, null, token);
                    return;
                }
                tab.fileSize = tabSize(tab);
                if (!tab.allowLargeText && tab.fileSize > MAX_TEXT_OPEN_BYTES) {
                    AppExecutors.runOnUiIfAlive(this, () -> offerLargeFileWarning(tab, token));
                    return;
                }
                if (!tab.preserveReadOnlyOnRestore) {
                    tab.readOnly = tab.fileSize > 2L * 1024 * 1024;
                }
                tab.lightweight = tab.fileSize > 512L * 1024;
                if (tab.pendingDecoded != null) {
                    applyLoadedText(tab, tab.pendingDecoded, token);
                    return;
                }
                File cacheCandidate = tab.file != null
                        ? new File(getCacheDir(), tab.file.getPath().replace(File.separator, ".")) : null;
                // A recovery write that failed midway leaves a 0-byte cache;
                // accepting the restore dialog's OK used to overwrite the real
                // file with it. Drop such a cache and read the file instead.
                if (cacheCandidate != null && cacheCandidate.exists() && cacheCandidate.length() == 0) {
                    //noinspection ResultOfMethodCallIgnored
                    cacheCandidate.delete();
                    cacheCandidate = null;
                }
                final File cachedFile = cacheCandidate != null && cacheCandidate.exists()
                        && cacheCandidate.length() != tab.file.length() ? cacheCandidate : null;
                if (cachedFile != null) {
                    final Content fileText = readTabText(tab, token);
                    if (fileText == null) {
                        markLoadFailed(tab, null, token);
                        return;
                    }
                    AppExecutors.runOnUiIfAlive(this, () -> {
                        if (tab.loadToken != token) return;
                        applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this).setMessage(R.string.rest_chang).setTitle(R.string.unsaved_changes_found)
                                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                                    try {
                                        FileUtils.copyFile(cachedFile, tab.file);
                                    } catch (Exception e) {
                                        new ErrorUtil(this).showError(e);
                                    }
                                    AppExecutors.io().execute(() -> {
                                        Content text = readTabText(tab, token);
                                        if (text == null) markLoadFailed(tab, null, token);
                                        else applyLoadedText(tab, text, token);
                                    });
                                })
                                .setNegativeButton(android.R.string.cancel, (dialog, which) -> applyLoadedText(tab, fileText, token))));
                    });
                } else {
                    TextProgressiveLoader.ReadHeadResult headRes =
                            TextProgressiveLoader.readTabHead(this, tab, token, tab.readEncoding);
                    if (headRes == null) {
                        markLoadFailed(tab, null, token);
                        return;
                    }
                    // An empty read of a file the backend says is non-empty means
                    // the staged copy was stale or truncated. Take a fresh one.
                    if (headRes.head.length() == 0 && !headRes.hasMore
                            && tab.rootOriginalPath != null && originalSize(tab) > 0) {
                        boolean restaged = restage(tab);
                        if (restaged) {
                            TextProgressiveLoader.ReadHeadResult retry =
                                    TextProgressiveLoader.readTabHead(this, tab, token, tab.readEncoding);
                            if (retry != null) headRes = retry;
                        }
                    }
                    applyLoadedText(tab, headRes.head, token, headRes.hasMore ? headRes : null);
                }
            } catch (Throwable t) {
                markLoadFailed(tab, t, token);
            }
        });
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
        if (tab.file != null) return tab.file.length();
        if (tab.fileUri != null) {
            try {
                if ("file".equals(tab.fileUri.getScheme())) return new File(tab.fileUri.getPath()).length();
                try (Cursor cursor = getContentResolver().query(tab.fileUri,
                        new String[]{OpenableColumns.SIZE}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getLong(0);
                }
            } catch (Exception ignored) {
            }
            if (tab.fileSize > 0) return tab.fileSize;
        }
        if (tab.pendingDecoded != null) return tab.pendingDecoded.getBytes(resolveTabCharset(tab)).length;
        return 0;
    }

    void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    static void applyDialogChrome(AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }

    boolean ensureReadableFile(EditorTab tab) {
        boolean stagedCopyGone = tab.file == null || !tab.file.isFile();
        if (!stagedCopyGone && tab.rootOriginalPath != null && tab.file.length() == 0
                && originalSize(tab) > 0) {
            stagedCopyGone = true;
        }
        if (stagedCopyGone && tab.rootOriginalPath != null) {
            return restage(tab);
        }
        if (tab.file != null) return tab.file.isFile() && tab.file.canRead();
        return tab.fileUri != null;
    }

    boolean restage(EditorTab tab) {
        try {
            File staged = PrivilegeManager.Staging.stageForRead(TextEditorActivity.this, tab.rootOriginalPath);
            if (staged == null || !staged.isFile()) return false;
            tab.file = staged;
            tab.fileUri = Uri.fromFile(staged);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    long originalSize(EditorTab tab) {
        try {
            return PrivilegeManager.Files.getSize(this, tab.rootOriginalPath);
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * @return the tab's text, or null when it could not be read. A null result
     *         never becomes an empty-but-loaded tab, which is what left the
     *         editor blank until the tab was closed and recreated.
     */
    Content readTabText(EditorTab tab, int token) {
        return readTabText(tab, token, tab.readEncoding);
    }

    Content readTabText(EditorTab tab, int token, @Nullable TextFileEncoding forcedEncoding) {
        if (tab.file == null && tab.fileUri == null) return new Content("");
        // Binary axml must be decoded, not read as UTF-8 text
        if (tab.axml) {
            try (InputStream is = tab.file != null ? FileUtils.getInputStream(tab.file)
                    : getContentResolver().openInputStream(tab.fileUri)) {
                aXMLDecoder decoder = new aXMLDecoder(is, tab.resEntries);
                String text = ManifestPermissionCommenter.annotate(
                        this, decoder.decodeAsString(),
                        tab.zipEntryPath != null ? tab.zipEntryPath : tab.title);
                tab.poolEncoding = decoder.getPoolEncoding();
                return new Content(text);
            } catch (Exception e) {
                return null;
            }
        }
        boolean isFromFile = tab.file != null;
        try (InputStream raw = isFromFile ? FileUtils.getInputStream(tab.file) : getContentResolver().openInputStream(tab.fileUri);
             BufferedInputStream bis = raw instanceof BufferedInputStream
                     ? (BufferedInputStream) raw : new BufferedInputStream(raw, 65536)) {
            if (!tab.abx && AbxUtil.isAbxStream(bis)) {
                tab.abx = true;
                if (getCurrentTab() == tab) abx = true;
            }
            if (tab.abx) {
                try {
                    return new Content(AbxUtil.decodeToString(bis));
                } catch (Exception e) {
                    return null;
                }
            }
            if (!tab.axml && FileUtils.isAxml(bis)) {
                tab.axml = true;
                if (getCurrentTab() == tab) axml = true;
                try {
                    aXMLDecoder decoder = new aXMLDecoder(bis, tab.resEntries);
                    String text = ManifestPermissionCommenter.annotate(
                            this, decoder.decodeAsString(),
                            tab.zipEntryPath != null ? tab.zipEntryPath : tab.title);
                    tab.poolEncoding = decoder.getPoolEncoding();
                    return new Content(text);
                } catch (Exception e) {
                    return null;
                }
            }
            TextFileEncoding encoding = forcedEncoding != null ? forcedEncoding : TextFileEncoding.detect(bis);
            try {
                return readStreamAsContent(bis, encoding, true, tab, token);
            } catch (CharacterCodingException strictFailure) {
                if (forcedEncoding != null) return null;
                try (InputStream rawRetry = isFromFile ? FileUtils.getInputStream(tab.file)
                        : getContentResolver().openInputStream(tab.fileUri);
                     BufferedInputStream bisRetry = rawRetry instanceof BufferedInputStream
                             ? (BufferedInputStream) rawRetry : new BufferedInputStream(rawRetry, 65536)) {
                    return readStreamAsContent(bisRetry, encoding, false, tab, token);
                } catch (Exception ignored) {
                    return null;
                }
            } catch (Exception e) {
                return null;
            }
        } catch (Exception e) {
            return null;
        }
    }

    private Content readStreamAsContent(BufferedInputStream bis, TextFileEncoding encoding,
            boolean strict, EditorTab tab, int token) throws IOException {
        try (Reader reader = new FilterReader(encoding.reader(bis, strict)) {
            @Override public int read(char[] buffer, int offset, int count) throws IOException {
                if (tab.loadToken != token || isDestroyed()) throw new InterruptedIOException();
                return super.read(buffer, offset, count);
            }
        }) {
            // Sora's streaming reader preserves CRLF/CR/LF and the final newline,
            // builds the line model off-thread, and avoids a second full-file String.
            Content result = ContentIO.createFrom(reader);
            if (tab.loadToken != token) return null;
            tab.textEncoding = encoding;
            return result;
        }
    }

    /**
     * Records a failed load without marking the tab loaded, so selecting it again
     * retries instead of showing an editor permanently stuck on empty text. The
     * message is only surfaced when the failing tab is the one on screen.
     */
    void markLoadFailed(EditorTab tab, Throwable error, int token) {
        AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
            if (tab.loadToken != token || !tabs.contains(tab) || isDestroyed()) return;
            tab.loading = false;
            tab.loadFailed = true;
            tab.loaded = false;
            tab.content = null;
            tab.document = null;
            // The buffer is gone; keeping a stale modified flag would make the
            // session persist an empty snapshot for a tab with no content.
            tab.modified = false;
            tab.dirtyHold = false;
            updateTabsList();
            updateWebPreviewButtonVisibility();
            if (getCurrentTab() != tab) return;
            String message = error == null || error.getMessage() == null
                    ? getString(R.string.cannot_open_item) : error.getMessage();
            feedback( message);
        });
    }

    void applyLoadedText(EditorTab tab, CharSequence text, int token) {
        TextProgressiveLoader.applyLoadedText(this, tab, text, token, null);
    }

    void applyLoadedText(EditorTab tab, CharSequence text, int token,
                         @Nullable TextProgressiveLoader.ReadHeadResult tailSpec) {
        TextProgressiveLoader.applyLoadedText(this, tab, text, token, tailSpec);
    }

    private void closeTab(final int position) {
        if (position < 0 || position >= tabs.size()) return;
        final EditorTab tab = tabs.get(position);
        if (!tab.modified) {
            removeTab(position);
            return;
        }
        if (tab.exportedCopyPath != null) {
            AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.changes_made)
                    .setMessage(R.string.confirm_save_exported_or_original)
                    .setPositiveButton(R.string.save_to_original, (dialog, which) -> {
                        if (position == currentIndex) saveFile(() -> removeTabRef(tab));
                        else saveTabText(tab, tabText(tab), () -> removeTabRef(tab));
                    })
                    .setNegativeButton(R.string.keep_exported_copy_only, (dialog, which) -> removeTab(position))
                    .setNeutralButton(android.R.string.cancel, null));
            applyDialogChrome(shownDialog);
            return;
        }
        AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(this).setTitle(R.string.changes_made)
                .setPositiveButton(R.string.save_and_exit, (dialog, which) -> {
                    if (position == currentIndex) saveFile(() -> removeTabRef(tab)); // editor holds the latest text
                    else saveTabText(tab, tabText(tab), () -> removeTabRef(tab));
                })
                .setNegativeButton(R.string.dont_save, (dialog, which) -> removeTab(position))
                .setNeutralButton(android.R.string.cancel, null)
                .setMessage(getString(R.string.confirm_save, tab.title)));
        applyDialogChrome(shownDialog);
    }

    private void saveTabText(EditorTab tab, String text) {
        saveTabText(tab, text, null);
    }

    private void saveTabText(EditorTab tab, String text, Runnable onDone) {
        if (tab.tailLoading || tab.tailIncomplete) {
            feedback(getString(tab.tailIncomplete ? R.string.cannot_open_item : R.string.loading));
            return;
        }
        if (tab.fileUri == null && tab.file == null) {
            feedback( getString(R.string.editor_no_file));
            return;
        }
        if (guardTabWrite(tab, () -> saveTabTextAuthorized(tab, text, onDone))) return;
        saveTabTextAuthorized(tab, text, onDone);
    }

    private boolean guardTabWrite(EditorTab tab, Runnable onProceed) {
        String target = tab.rootOriginalPath != null ? tab.rootOriginalPath
                : (tab.file != null ? tab.file.getAbsolutePath() : null);
        boolean needsConfirm = tab.rootOriginalPath != null
                && PrivilegeManager.Staging.needsWriteConfirm(tab.rootOriginalPath);
        return DeadManWarningDialog.guardSystemWrite(this, target, needsConfirm, onProceed);
    }

    /** One approval covers this save's backup, direct write, and elevated retry to the same target. */
    private void saveTabTextAuthorized(EditorTab tab, String text, Runnable onDone) {
        if (!AppExecutors.isActivityAlive(this)) return;
        if (tab.file != null && tab.rootOriginalPath != null) {
            saveTabTextRoot(tab, text, onDone);
            return;
        }
        // Plain .xml that looks like Android XML: offer to compile as AXML on save.
        if (!tab.axml && !tab.abx && isXmlFile(tab) && FileUtils.looksLikeAxmlText(text)) {
            AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(getString(R.string.compile_axml_title))
                    .setMessage(getString(R.string.compile_axml_msg))
                    .setPositiveButton(getString(R.string.save_axml), (d, w) -> {
                        tab.axml = true;
                        if (getCurrentTab() == tab) {
                            axml = true;
                            UnifiedEditorFragment f = getFragment();
                            if (f != null) f.setAxml(true);
                        }
                        saveTabTextAuthorized(tab, text, onDone);
                    })
                    .setNegativeButton(getString(R.string.save_plain), (d, w) -> writeTabText(tab, text, onDone))
                    .setNeutralButton(android.R.string.cancel, (d, w) -> {
                        if (onDone != null) { /* keep modified flag, don't close */ }
                    }));
            applyDialogChrome(dialog);
            return;
        }
        writeTabText(tab, text, onDone);
    }

    private void writeTabText(EditorTab tab, String text, Runnable onDone) {
        // Compiling a multi-megabyte manifest into binary XML (and the backup
        // copy that precedes it) takes seconds; doing it inline froze the UI and
        // could take the process down with it on very large files.
        if (requiresBackgroundWrite(tab, text)) {
            runWriteAsync(tab, text, onDone);
            return;
        }
        doWriteTabText(tab, text, onDone);
    }

    private boolean requiresBackgroundWrite(EditorTab tab, String text) {
        return text == null || text.length() > BACKGROUND_WRITE_CHARS
                || tab.axml || tab.abx;
    }

    private static final int BACKGROUND_WRITE_CHARS = 64 * 1024;

    private void runWriteAsync(EditorTab tab, String text, Runnable onDone) {
        if (isFinishing() || isDestroyed()) return;
        ProgressManager pm = new ProgressManager(this, true)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                doWriteTabText(tab, text, onDone, pm);
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.bindFuture(future);
    }

    private void doWriteTabText(EditorTab tab, String text, Runnable onDone) {
        doWriteTabText(tab, text, onDone, null);
    }

    private void doWriteTabText(EditorTab tab, String text, Runnable onDone, @Nullable ProgressManager pm) {
        if (!AppExecutors.isActivityAlive(this)) return;
        TextFileEncoding encoding = tab.textEncoding;
        if (!tab.axml && !tab.abx && !canEncode(encoding, text)) return;
        EditorSession plainSession = !tab.axml && !tab.abx && tab.file != null && tab.rootOriginalPath == null
                ? existingSessionFor(tab) : null;
        if (plainSession != null) {
            DocumentSnapshot repoSnapshot = plainSession.document().snapshot();
            // Small plain saves move off the main thread; completion updates dirty and callbacks.
            if (Looper.myLooper() == Looper.getMainLooper()) {
                AppExecutors.io().execute(() -> runPlainRepoSave(tab, plainSession, repoSnapshot, encoding, text, onDone, null));
            } else {
                runPlainRepoSave(tab, plainSession, repoSnapshot, encoding, text, onDone,
                        pm != null ? pm.control() : null);
            }
            return;
        }
        File tempStage = null;
        try {
            if (pm != null) pm.control().checkpoint();
            backupForSave(tab.file, null);
            if (pm != null) pm.control().checkpoint();
            if (tab.file != null) {
                File parent = tab.file.getParentFile();
                if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                    tempStage = File.createTempFile("." + tab.file.getName() + ".", ".mp.tmp", parent);
                }
            }
            if (tempStage != null) {
                try (OutputStream os = FileUtils.getOutputStream(tempStage)) {
                    writeTabPayload(tab, text, os, encoding);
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
                        ? getContentResolver().openOutputStream(tab.fileUri, "wt")
                        : FileUtils.getOutputStream(tab.file))) {
                    writeTabPayload(tab, text, os, encoding);
                }
            }
            if (pm != null) pm.control().checkpoint();
            tab.content = text;
            tab.dirtyHold = !encoding.equals(tab.textEncoding);
            if (!tab.axml && !tab.abx) tab.readEncoding = encoding;
            tab.exportedCopyPath = null;
            AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                markSessionSavedForText(tab, text);
                updateTabsList();
                feedback( getString(R.string.saved));
                if (onDone != null && !tab.modified) onDone.run();
            });
        } catch (Exception e) {
            tab.dirtyHold = true;
            tab.modified = true;
            if (TransferCancelledException.isCancellation(e) || (pm != null && pm.isCancelling())) {
                AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> feedback(getString(R.string.cancelled)));
                return;
            }
            if (handleSaveFailureElevated(tab, text, onDone, e)) return;
            AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> showSaveFallbackDialog(tab, text, onDone, e));
        } finally {
            if (tempStage != null && tempStage.exists()) {
                //noinspection ResultOfMethodCallIgnored
                tempStage.delete();
            }
        }
    }

    private void runPlainRepoSave(EditorTab tab, EditorSession session, DocumentSnapshot snapshot,
            TextFileEncoding encoding, String text, Runnable onDone, @Nullable TransferControl control) {
        try {
            if (control != null) control.checkpoint();
            DocumentRepository repository = ServiceLocator.get().textDocumentRepository(
                    tab.file.toPath(), () -> tab.textEncoding,
                    () -> ServiceLocator.get().genBackup(), control);
            SaveResult result = repository.save(snapshot).get();
            if (result.status() == SaveResult.Status.FAILED) {
                Throwable failure = result.failure();
                throw failure instanceof Exception ? (Exception) failure : new Exception(failure);
            }
            if (result.status() == SaveResult.Status.CANCELLED) {
                AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                    if (!isDestroyed()) feedback(getString(R.string.cancelled));
                });
                return;
            }
            AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                applyPlainRepoSaveResultUi(tab, session, result, encoding);
                tab.content = text;
                if (isDestroyed()) return;
                updateTabsList();
                persistSession();
                feedback(getString(R.string.saved));
                if (onDone != null && !tab.modified) onDone.run();
            });
        } catch (Exception e) {
            if (TransferCancelledException.isCancellation(e)
                    || (control != null && control.isCancelled())) {
                AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                    if (!isDestroyed()) feedback(getString(R.string.cancelled));
                });
                return;
            }
            if (handleSaveFailureElevated(tab, text, onDone, e)) return;
            AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                if (isDestroyed()) return;
                tab.dirtyHold = true;
                updateTabsList();
                showSaveFallbackDialog(tab, text, onDone, e);
            });
        }
    }

    private void applyPlainRepoSaveResultUi(EditorTab tab, EditorSession session, SaveResult result,
            TextFileEncoding encoding) {
        // Revision mismatch during save keeps session dirty; failure never reaches here.
        if (session.document().revision() == result.submittedRevision()) {
            session.markSaved(result.persistedRevision());
        }
        tab.dirtyHold = !encoding.equals(tab.textEncoding);
        if (!tab.axml && !tab.abx) tab.readEncoding = encoding;
        tab.exportedCopyPath = null;
        syncTabDirty(tab);
    }

    private void markSessionSavedForText(EditorTab tab, String savedText) {
        EditorSession session = existingSessionFor(tab);
        if (session != null) {
            DocumentSnapshot current = session.document().snapshot();
            if (current.length() == savedText.length()
                    && current.region(0, current.length()).toString().contentEquals(savedText)) {
                session.markSaved(session.document().revision());
            }
            syncTabDirty(tab);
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
    private boolean handleSaveFailureElevated(EditorTab tab, String text, Runnable onDone, Exception cause) {
        if (!AppExecutors.isActivityAlive(this) || tab.file == null || !PrivilegeManager.Files.fileOpsOn(this)) return false;
        try {
            File tmp = new File(getCacheDir(), "editor_save_" + System.currentTimeMillis() + ".tmp");
            try (OutputStream os = FileUtils.getOutputStream(tmp)) {
                writeTabPayload(tab, text, os);
            }
            try {
                PrivilegeManager.Files.copyFile(this, tmp.getPath(), tab.file.getAbsolutePath(), true);
                if (!PrivilegeManager.Files.exists(this, tab.file.getAbsolutePath())) throw new IOException("copy failed");
            } finally {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
            }
            tab.content = text;
            tab.dirtyHold = false;
            tab.modified = false;
            if (!tab.axml && !tab.abx) tab.readEncoding = tab.textEncoding;
            tab.exportedCopyPath = null;
            AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                markSessionSavedForText(tab, text);
                updateTabsList();
                feedback( getString(R.string.saved_elevated));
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
    private void showSaveFallbackDialog(EditorTab tab, String text, Runnable onDone, Exception cause) {
        if (isFinishing() || isDestroyed()) return;
        boolean readOnlyProvider = tab.file == null && tab.fileUri != null;
        String reason = readOnlyProvider
                ? getString(R.string.save_read_only_reason)
                : getString(R.string.save_denied_reason);
        String detail = TextLineRules.defaultInstance.extractExceptionCauseMessage(cause);

        boolean rootAvailable = false;
        try {
            rootAvailable = PrivilegeManager.Root.isRootMode(this)
                    && PrivilegeManager.Root.isRootAvailable(this) && tab.file != null;
        } catch (Exception ignored) {
        }
        boolean shizukuUsable = PrivilegeManager.shizuku().isGranted()
                && tab.file != null
                && PrivilegeManager.Shizuku.isRestrictedAndroidDataPath(tab.file);

        MaterialAlertDialogBuilder b = BaseDialog.builder(this)
                .setTitle(R.string.save_denied_title)
                .setMessage(detail + reason)
                .setPositiveButton(R.string.save_copy, (d, w) -> pickSaveCopyDir(tab, text))
                .setNegativeButton(android.R.string.cancel, null);
        if (rootAvailable || shizukuUsable) {
            b.setNeutralButton(R.string.save_elevated, (d, w) -> {
                if (!handleSaveFailureElevated(tab, text, onDone, cause)) {
                    new ErrorUtil(this).showError(cause);
                }
            });
        }
        AlertDialog dialog = DialogUtil.showHorizontal(b);
        applyDialogChrome(dialog);
    }

    /** "Save a copy": pick a destination folder and write the buffer there. */
    private void pickSaveCopyDir(EditorTab tab, String text) {
        pickSaveCopyDir(tab, text, false);
    }

    private void pickSaveCopyDir(EditorTab tab, String text, boolean isExportCopy) {
        pickSaveCopyDir(tab, text, isExportCopy, false);
    }

    private void pickSaveCopyDir(EditorTab tab, String text, boolean isExportCopy, boolean plainXml) {
        pickSaveCopyDir(tab, text, isExportCopy, plainXml, false);
    }

    private void pickSaveCopyDir(EditorTab tab, String text, boolean isExportCopy,
                                 boolean plainXml, boolean compiledAxml) {
        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.preferenceKey = "text_editor_save_copy";
        FilePickerDialog picker =
                new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.save_copy));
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
            MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
            Context dialogContext = builder.getContext();
            final EditText input = new EditText(dialogContext);
            input.setText(defaultName);
            input.setSelection(defaultName.length());
            AppFont.applyTo(input);

            int pad = (int) (18 * getResources().getDisplayMetrics().density);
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
                                if (!plainXml && !compiledAxml && !canEncode(tab, text)) return;
                                try (OutputStream os = FileUtils.getOutputStream(dest)) {
                                    // An explicit export must not consult the source format,
                                    // even after switching tabs.
                                    if (plainXml) {
                                        OutputStreamWriter writer = new OutputStreamWriter(os, StandardCharsets.UTF_8);
                                        writer.write(text);
                                        writer.flush();
                                    } else if (compiledAxml) {
                                        os.write(new aXMLEncoder().encodeString(
                                                text, TextEditorActivity.this,
                                                tab.resEntries, tab.poolEncoding));
                                    } else {
                                        writeTabPayload(tab, text, os);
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
                                AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                                    updateTabsList();
                                    feedback(
                                            getString(R.string.saved_to_x, dest.getAbsolutePath()));
                                });
                            } catch (Exception e) {
                                AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> new ErrorUtil(this).showError(e));
                            }
                        });
                    })
                    .setNegativeButton(android.R.string.cancel, null));
            applyDialogChrome(shownDialog);
        });
        picker.show();
    }

    private static Charset resolveTabCharset(@Nullable EditorTab tab) {
        if (tab == null) {
            return StandardCharsets.UTF_8;
        }
        return Charset.forName(TextCharsetRules.defaultInstance.fallbackCharset(tab.charset));
    }

    private byte[] encodeTabPayload(EditorTab tab, String text) throws Exception {
        if (tab.axml) return new aXMLEncoder().encodeString(text, this, tab.resEntries, tab.poolEncoding);
        if (tab.abx) return AbxUtil.encodeString(text);
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        tab.textEncoding.write(text, output);
        return output.toByteArray();
    }

    private String tabText(EditorTab tab) {
        return tab.document != null ? tab.document.toString() : (tab.content == null ? "" : tab.content);
    }

    private void writeTabPayload(EditorTab tab, String text, OutputStream output) throws Exception {
        writeTabPayload(tab, text, output, tab.textEncoding);
    }

    private void writeTabPayload(EditorTab tab, String text, OutputStream output, TextFileEncoding encoding) throws Exception {
        if (tab.axml || tab.abx) output.write(encodeTabPayload(tab, text));
        else encoding.write(text, output);
    }

    private boolean canEncode(EditorTab tab, CharSequence text) {
        if (tab.axml || tab.abx) return true;
        return canEncode(tab.textEncoding, text);
    }

    private boolean canEncode(TextFileEncoding encoding, CharSequence text) {
        try {
            encoding.validate(text);
            return true;
        } catch (IOException error) {
            AppExecutors.runOnUiIfAlive(this, () -> feedback(
                    getString(R.string.editor_encoding_unrepresentable, encoding.displayName())));
            return false;
        }
    }

    private void saveTabTextRoot(EditorTab tab, String text) {
        saveTabTextRoot(tab, text, null);
    }

    private void saveTabTextRoot(EditorTab tab, String text, Runnable onDone) {
        if (requiresBackgroundWrite(tab, text)) {
            if (isFinishing() || isDestroyed()) return;
            ProgressManager pm = new ProgressManager(this, true)
                    .setOperation(R.string.saving)
                    .setText(getString(R.string.saving))
                    .setCancellable(true)
                    .setHideable(false)
                    .show();
            Future<?> future = AppExecutors.io().submit(() -> {
                try {
                    saveTabTextRootInline(tab, text, onDone, pm);
                } finally {
                    pm.onFinished();
                    pm.dismiss();
                }
            });
            pm.bindFuture(future);
            return;
        }
        saveTabTextRootInline(tab, text, onDone, null);
    }

    private void saveTabTextRootInline(EditorTab tab, String text, Runnable onDone) {
        saveTabTextRootInline(tab, text, onDone, null);
    }

    private void saveTabTextRootInline(EditorTab tab, String text, Runnable onDone, @Nullable ProgressManager pm) {
        if (!canEncode(tab, text)) return;
        File tempStage = null;
        try {
            if (pm != null) pm.control().checkpoint();
            backupForSave(tab.file, tab.rootOriginalPath);
            if (pm != null) pm.control().checkpoint();
            File parent = tab.file != null ? tab.file.getParentFile() : null;
            if (parent != null && (parent.isDirectory() || parent.mkdirs())) {
                tempStage = File.createTempFile("." + tab.file.getName() + ".", ".mp.tmp", parent);
                try (OutputStream os = FileUtils.getOutputStream(tempStage)) {
                    writeTabPayload(tab, text, os);
                }
                if (pm != null) pm.control().checkpoint();
                if (!tempStage.renameTo(tab.file)) {
                    try (OutputStream os = FileUtils.getOutputStream(tab.file)) {
                        writeTabPayload(tab, text, os);
                    }
                }
            } else {
                try (OutputStream os = FileUtils.getOutputStream(tab.file)) {
                    writeTabPayload(tab, text, os);
                }
            }
            if (pm != null) pm.control().checkpoint();
        } catch (Exception e) {
            tab.dirtyHold = true;
            tab.modified = true;
            if (TransferCancelledException.isCancellation(e) || (pm != null && pm.isCancelling())) {
                AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> feedback(getString(R.string.cancelled)));
            } else {
                AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> new ErrorUtil(this).showError(e));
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
        AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> feedback( getString(R.string.editor_writing_root)));
        AppExecutors.io().execute(() -> {
            try {
                if (text.isEmpty() && originalKnownNonEmpty(tab)) {
                    String target = tab.rootOriginalPath;
                    AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                            .setTitle(getString(R.string.editor_overwrite_empty))
                            .setMessage(getString(R.string.editor_overwrite_empty_msg, target))
                            .setPositiveButton(getString(R.string.editor_overwrite), (d, w) -> AppExecutors.io().execute(() -> doRootWriteBack(tab, text, onDone)))
                            .setNegativeButton(android.R.string.cancel, null))));
                    return;
                }
                doRootWriteBack(tab, text, onDone);
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> new ErrorUtil(this).showError(e));
            }
        });
    }

    private boolean originalKnownNonEmpty(EditorTab tab) {
        try {
            if (tab.rootOriginalPath == null) {
                File f = tab.file;
                return f != null && f.isFile() && f.length() > 0;
            }
            return PrivilegeManager.Files.getSize(this, tab.rootOriginalPath) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    private void doRootWriteBack(EditorTab tab, String text) {
        doRootWriteBack(tab, text, null);
    }

    private void doRootWriteBack(EditorTab tab, String text, Runnable onDone) {
        try {
            PrivilegeManager.Staging.writeBack(this, tab.file, tab.rootOriginalPath);
            AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                tab.dirtyHold = false;
                markSessionSavedForText(tab, text);
                tab.modified = false;
                syncTabDirty(tab);
                tab.exportedCopyPath = null;
                updateTabsList();
                persistSession();
                feedback( getString(R.string.editor_saved_root));
                if (onDone != null && !tab.modified) onDone.run();
            });
        } catch (Exception e) {
            AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> new ErrorUtil(this).showError(e));
        }
    }

    private void removeTabRef(EditorTab tab) {
        int idx = tabs.indexOf(tab);
        if (idx >= 0) removeTab(idx);
    }

    /**
     * The user chose "don't save": drop the unsaved snapshot, otherwise
     * onStop() re-persists the tab with {@code modified: true} plus its stale
     * buffer and the next launch restores that instead of reading the file.
     */
    private void discardTabChanges(EditorTab t) {
        if (t == null) return;
        EditorSession session = textSessions().sessions.remove(t.id);
        UnifiedEditorFragment f = getFragment();
        if (session != null && f != null && f.editorSession() == session) f.bindEditorSession(null);
        if (session != null) session.close();
        t.modified = false;
        t.dirtyHold = false;
        t.loaded = false;
        t.content = null;
        t.document = null;
        t.pendingDecoded = null;
    }

    private void removeTab(int position) {
        if (position < 0 || position >= tabs.size()) return;
        boolean closingCurrent = position == currentIndex;
        EditorTab removed = tabs.remove(position);
        removed.loadToken++;
        removed.document = null;
        EditorSession removedSession = textSessions().sessions.remove(removed.id);

        if (tabs.isEmpty()) {
            currentIndex = -1;
            UnifiedEditorFragment f = getFragment();
            if (removedSession != null && f != null && f.editorSession() == removedSession) {
                f.bindEditorSession(null);
            }
            if (removedSession != null) removedSession.close();
            persistSession();
            finish();
            return;
        }

        int next = Math.min(position, tabs.size() - 1);
        if (closingCurrent) {
            selectTab(next);
        } else if (position < currentIndex) {
            currentIndex--;
        }
        if (removedSession != null) removedSession.close();
        updateTitleBar();
        updateTabsList();
        persistSession();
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
        EditorTab t = getCurrentTab();
        if (t == null || !t.loaded || t.loading || t.loadFailed) return;
        UnifiedEditorFragment f = getFragment();
        if (t.axml) {
            if (f == null || f.getEditor() == null) return;
            // Capture the decoded editor buffer now, not the archive temp file
            // or a tab's stale cached content when the picker completes.
            pickSaveCopyDir(t, f.getEditor().getText().toString(), true, true);
            return;
        }
        if (f == null || f.getEditor() == null) return;
        // Compile the live editor buffer directly to a new copy. Do not change
        // the tab's source format: Save must continue to preserve the original.
        pickSaveCopyDir(t, f.getEditor().getText().toString(), false, false, true);
    }

    private boolean isXmlFile(EditorTab tab) {
        try {
            String name = null;
            if (tab.file != null) name = tab.file.getName();
            else if (tab.title != null) name = tab.title;
            if (name == null && currentFile != null) name = currentFile.getName();
            return name != null && name.toLowerCase().endsWith(".xml");
        } catch (Exception e) {
            return false;
        }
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
        EditorTab t = getCurrentTab();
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
            loadTabContent(t);
            persistSession();
        };
        if (t.modified) {
            applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.unsaved_changes)
                    .setMessage(R.string.hex_discard_unsaved)
                    .setPositiveButton(R.string.reload_file, (d, w) -> perform.run())
                    .setNegativeButton(android.R.string.cancel, null)));
        } else {
            perform.run();
        }
    }

    private void completeSaveAndExitResult(EditorTab t) {
        manualFinish = true;
        Uri resultUri = t.fileUri != null ? t.fileUri
                : (t.file != null ? Uri.fromFile(t.file)
                : (currentFile != null ? Uri.fromFile(currentFile) : null));
        if (resultUri != null) {
            currentFileUri = resultUri;
            Intent resultIntent = new Intent();
            resultIntent.setData(resultUri);
            resultIntent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (t.zipFilePath != null) resultIntent.putExtra("zipFilePath", t.zipFilePath);
            if (t.zipEntryPath != null) resultIntent.putExtra("zipEntryPath", t.zipEntryPath);
            setEditorResult(757, resultIntent);
        }
        finish();
    }

    @Nullable
    public TextFileEncoding getTextFileEncoding() {
        EditorTab tab = getCurrentTab();
        return tab == null || tab.axml || tab.abx || tab.loading || isCurrentTabTailPending() ? null : tab.textEncoding;
    }

    public void changeTextFileEncoding(TextFileEncoding encoding, boolean reload) {
        EditorTab tab = getCurrentTab();
        if (tab == null || tab.axml || tab.abx || tab.loading || isCurrentTabTailPending()) return;
        if (!reload) {
            if (!tab.loaded || encoding.equals(tab.textEncoding)) return;
            tab.textEncoding = encoding;
            tab.dirtyHold = true;
            tab.modified = true;
            updateTabsList();
            persistSession();
            UnifiedEditorFragment f = getFragment();
            if (f != null) f.refreshStatusStrip();
            feedback( getString(R.string.encoding_set_to, encoding.displayName()));
            return;
        }
        if (tab.file == null && tab.fileUri == null) {
            feedback( R.string.editor_no_file);
            return;
        }
        Runnable action = () -> reloadWithEncoding(tab, encoding);
        if (tab.modified) {
            applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.reload_with_charset)
                    .setMessage(R.string.editor_encoding_reload_warning)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> action.run())
                    .setNegativeButton(android.R.string.cancel, null)));
        } else action.run();
    }

    private void reloadWithEncoding(EditorTab tab, TextFileEncoding encoding) {
        if (!tabs.contains(tab) || tab.loading || tab.tailLoading || tab.tailIncomplete) return;
        TextFileEncoding previous = tab.textEncoding;
        tab.loading = true;
        int token = ++tab.loadToken;
        ProgressManager progress = new ProgressManager(this, true)
                .setOperation(R.string.reload_file)
                .setText(getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            Content loadedText = null;
            try {
                loadedText = ensureReadableFile(tab) ? readTabText(tab, token, encoding) : null;
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
            final Content text = loadedText;
            AppExecutors.runOnUiIfAlive(this, () -> {
                if (progress.isCancelling()) {
                    if (tab.loadToken == token && tabs.contains(tab)) {
                        tab.loading = false;
                        tab.textEncoding = previous;
                    }
                    return;
                }
                if (tab.loadToken != token || !tabs.contains(tab)) return;
                tab.loading = false;
                if (text == null) {
                    tab.textEncoding = previous;
                    feedback( R.string.editor_encoding_reload_failed);
                    return;
                }
                tab.modified = false;
                tab.dirtyHold = false;
                tab.readEncoding = encoding;
                applyLoadedText(tab, text, token);
                persistSession();
                feedback( getString(R.string.encoding_set_to, tab.textEncoding.displayName()));
            });
        });
        progress.bindFuture(future);
    }

    @Override
    public void onCloseRequested() {
        EditorTab t = getCurrentTab();
        if (t != null && t.modified) {
            if (t.exportedCopyPath != null) {
                AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(this)
                        .setTitle(R.string.changes_made)
                        .setMessage(R.string.confirm_save_exported_or_original)
                        .setPositiveButton(R.string.save_to_original, (dialog, which) ->
                                saveFile(() -> completeSaveAndExitResult(t)))
                        .setNegativeButton(R.string.keep_exported_copy_only, (dialog, which) -> {
                            discardTabChanges(t);
                            manualFinish = true;
                            finish();
                        })
                        .setNeutralButton(R.string.minimize, (dialog, which) ->
                                MinimizedEditors.minimize(this, R.string.text_editor, getTabMinimizeTitle(t))));
                applyDialogChrome(shownDialog);
                return;
            }
            AlertDialog shownDialog = DialogUtil.showHorizontal(BaseDialog.builder(this).setTitle(R.string.changes_made)
                    .setPositiveButton(R.string.save_and_exit, (dialog, which) ->
                            saveFile(() -> completeSaveAndExitResult(t)))
                    .setNegativeButton(R.string.dont_save, (dialog, which) -> {
                        discardTabChanges(t);
                        manualFinish = true;
                        finish();
                    })
                    .setNeutralButton(R.string.minimize, (dialog, which) ->
                            MinimizedEditors.minimize(this, R.string.text_editor, getTabMinimizeTitle(t)))
                    .setMessage(getString(R.string.confirm_save, t.title)));
            applyDialogChrome(shownDialog);
        } else if (!consumePendingArchiveUpdate(t)) {
            finish();
        }
    }

    private boolean consumePendingArchiveUpdate(EditorTab t) {
        try {
            if (t == null || !t.pendingArchiveUpdate) return false;
            t.pendingArchiveUpdate = false;
            if (t.zipFilePath == null || t.zipFilePath.isEmpty()
                    || t.file == null || !t.file.isFile()
                    || !new File(t.zipFilePath).isFile()) {
                persistSession();
                return false;
            }
            persistSession();
            finishWithArchiveResult(t);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void onPreferencesRequested() {
        startActivity(new Intent(this, EditorSettingsActivity.class));
    }

    @Override
    protected void onDestroy() {
        sessionWriter.shutdown();
        UnifiedEditorFragment f = getFragment();
        if (f != null && f.getEditor() != null) {
            EditorTab t = getCurrentTab();
            if (!manualFinish && !wasMinimizedFinish() && t != null && t.modified && t.exportedCopyPath == null
                    && !t.tailLoading && !t.tailIncomplete) {
                boolean isFromFile = currentFile != null;
                if (isFromFile) {
                    // Write a temporary file before replacing the recovery cache.
                    // Do not let an interrupted write truncate the recovery cache.
                    File cache = new File(getCacheDir(),
                            TextLineRules.defaultInstance.pathToDotNotation(currentFile.getPath()));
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
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        UnifiedEditorFragment f = getFragment();
        EditorTab t = getCurrentTab();
        if (t != null && t.modified && f != null && f.getEditor() != null) {
            onCloseRequested();
        } else if (!consumePendingArchiveUpdate(t)) super.onBackPressed();
    }

    private void backupForSave(File directFile, String rootOriginal) {
        try {
            if (!ServiceLocator.get().genBackup()) return;
            if (rootOriginal != null) {
                if (PrivilegeManager.Files.fileOpsOn(this) && PrivilegeManager.Files.exists(this, rootOriginal)) {
                    File bak = new File(rootOriginal + ".bak");
                    if (!bak.exists() && !PrivilegeManager.Files.exists(this, rootOriginal + ".bak")) {
                        PrivilegeManager.Files.copyFile(this, rootOriginal, rootOriginal + ".bak", true);
                        PrivilegeManager.Files.preserveTime(this, rootOriginal, rootOriginal + ".bak");
                    }
                }
            } else if (directFile != null && directFile.isFile()) {
                FileUtils.backupOnce(directFile);
            }
        } catch (Exception ignored) {
        }
    }

    private void saveFile() {
        UnifiedEditorFragment f = getFragment();
        if (f == null || f.getEditor() == null) return;
        EditorTab tab = getCurrentTab();
        if (tab == null) return;
        saveFile(null);
    }

    private void saveButtonFlow() {
        UnifiedEditorFragment f = getFragment();
        EditorTab tab = getCurrentTab();
        if (f == null || f.getEditor() == null || tab == null) return;
        saveFile(() -> {
            try {
                if (isFinishing() || isDestroyed()) return;
                if (tab.zipFilePath == null || tab.zipFilePath.isEmpty()) return;
                if (tab.file == null || !tab.file.isFile()) return;
                if (!new File(tab.zipFilePath).isFile()) return;
                tab.pendingArchiveUpdate = true;
                persistSession();
            } catch (Exception ignored) {}
        });
    }

    private void finishWithArchiveResult(EditorTab tab) {
        if (tab == null) return;
        manualFinish = true;
        Uri dataUri = tab.fileUri != null ? tab.fileUri
                : (tab.file != null ? Uri.fromFile(tab.file)
                : (currentFile != null ? Uri.fromFile(currentFile) : null));
        Intent resultIntent = new Intent();
        if (dataUri != null) {
            resultIntent.setData(dataUri);
            resultIntent.setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        if (tab.zipFilePath != null) resultIntent.putExtra("zipFilePath", tab.zipFilePath);
        if (tab.zipEntryPath != null) resultIntent.putExtra("zipEntryPath", tab.zipEntryPath);
        setEditorResult(757, resultIntent);
        finish();
    }

    private void saveFile(Runnable onDone) {
        UnifiedEditorFragment f = getFragment();
        if (f == null || f.getEditor() == null) {
            if (onDone != null) onDone.run();
            return;
        }
        EditorTab tab = getCurrentTab();
        if (tab == null) {
            if (onDone != null) onDone.run();
            return;
        }
        if (!tab.loaded || tab.loading || tab.loadFailed) return;
        if (tab.tailLoading || tab.tailIncomplete) {
            feedback(getString(tab.tailIncomplete ? R.string.cannot_open_item : R.string.loading));
            return;
        }
        Content document = f.getEditor().getText();
        if (document.length() > BACKGROUND_WRITE_CHARS && !tab.axml && !tab.abx
                && !isXmlFile(tab) && tab.rootOriginalPath == null) {
            savePlainDocument(tab, document, onDone);
        } else saveTabText(tab, document.toString(), onDone);
        updateTabsList();
        persistSession();
    }

    /** Shallow COW snapshot + streaming encoded output: no full-file String or byte array. */
    private void savePlainDocument(EditorTab tab, Content document, Runnable onDone) {
        if (tab.file == null && tab.fileUri == null) { feedback( R.string.editor_no_file); return; }
        if (guardTabWrite(tab, () -> savePlainDocumentAuthorized(tab, document, onDone))) return;
        savePlainDocumentAuthorized(tab, document, onDone);
    }

    private void savePlainDocumentAuthorized(EditorTab tab, Content document, Runnable onDone) {
        if (!AppExecutors.isActivityAlive(this)) return;
        Content snapshot = document.copyTextShallow();
        TextFileEncoding encoding = tab.textEncoding;
        long version = document.getDocumentVersion();
        EditorSession plainSession = tab.file != null && tab.rootOriginalPath == null
                ? existingSessionFor(tab) : null;
        final DocumentSnapshot repoSnapshot = plainSession != null
                ? plainSession.document().snapshot() : null;
        ProgressManager progress = new ProgressManager(this, true)
                .setOperation(R.string.saving)
                .setText(getString(R.string.saving))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            File tempStage = null;
            try {
                // Validate before a provider or FileOutputStream can truncate the file.
                if (!AppExecutors.isActivityAlive(this)) return;
                progress.control().checkpoint();
                if (!canEncode(encoding, snapshot)) {
                    return;
                }
                if (plainSession != null && repoSnapshot != null) {
                    SaveResult result = ServiceLocator.get().textDocumentRepository(
                            tab.file.toPath(), () -> tab.textEncoding,
                            () -> ServiceLocator.get().genBackup(), progress.control())
                            .save(repoSnapshot).get();
                    if (result.status() == SaveResult.Status.FAILED) {
                        tab.dirtyHold = true;
                        Throwable failure = result.failure();
                        throw failure instanceof Exception ? (Exception) failure : new Exception(failure);
                    }
                    if (result.status() == SaveResult.Status.CANCELLED || progress.isCancelling()) {
                        AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                            if (!isDestroyed()) feedback(R.string.cancelled);
                        });
                        return;
                    }
                    AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                        applyPlainRepoSaveResultUi(tab, plainSession, result, encoding);
                        if (isDestroyed()) return;
                        updateTabsList();
                        persistSession();
                        feedback(R.string.saved);
                        if (onDone != null && !tab.modified) onDone.run();
                    });
                    return;
                }
                backupForSave(tab.file, null);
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
                            : getContentResolver().openOutputStream(tab.fileUri, "wt")) {
                        encoding.write(snapshot, output);
                    }
                }
                progress.control().checkpoint();
                AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                    tab.dirtyHold = document.getDocumentVersion() != version || !encoding.equals(tab.textEncoding);
                    markSessionSavedForText(tab, snapshot.toString());
                    if (isDestroyed()) return;
                    tab.readEncoding = encoding;
                    tab.exportedCopyPath = null;
                    updateTabsList();
                    persistSession();
                    feedback( R.string.saved);
                    if (onDone != null && !tab.modified) onDone.run();
                });
            } catch (Exception error) {
                if (TransferCancelledException.isCancellation(error) || progress.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                        if (!isDestroyed()) feedback(R.string.cancelled);
                    });
                } else {
                    AppExecutors.runOnUiIfAlive(TextEditorActivity.this, () -> {
                        if (isDestroyed()) return;
                        tab.dirtyHold = true;
                        updateTabsList();
                        showSaveFallbackDialog(tab, snapshot.toString(), onDone, error);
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

    private String resolveTabEffectiveName(@Nullable EditorTab tab) {
        if (tab == null) return "";
        if (tab.zipEntryPath != null && !tab.zipEntryPath.isEmpty()) {
            return new File(tab.zipEntryPath).getName();
        }
        if (tab.rootOriginalPath != null && !tab.rootOriginalPath.isEmpty()) {
            return new File(tab.rootOriginalPath).getName();
        }
        if (tab.file != null) {
            return tab.file.getName();
        }
        return tab.title != null ? tab.title : "";
    }

    private CharSequence resolveTabSample(@Nullable EditorTab tab) {
        if (tab == null) return null;
        if (tab.document != null) return tab.document;
        return tab.content;
    }

    void updateWebPreviewButtonVisibility() {
        if (btnWebPreview == null) return;
        final int token = ++previewCheckToken;
        final EditorTab tab = getCurrentTab();
        if (tab == null) {
            btnWebPreview.setVisibility(View.GONE);
            return;
        }
        final String effectiveName = resolveTabEffectiveName(tab);
        if (!GlobalEditorPreviewHelper.isHtmlTabNameCandidate(
                effectiveName, tab.axml, tab.abx, tab.loadFailed)) {
            btnWebPreview.setVisibility(View.GONE);
            return;
        }
        final boolean hasUriFallback = tab.fileUri != null;
        final boolean loaded = tab.loaded;
        final CharSequence sample = loaded ? resolveTabSample(tab) : null;
        if (loaded && GlobalEditorPreviewHelper.containsBinaryNullByte(sample)) {
            btnWebPreview.setVisibility(View.GONE);
            return;
        }
        final File targetFile = tab.file;
        if (targetFile == null) {
            btnWebPreview.setVisibility(loaded && hasUriFallback ? View.VISIBLE : View.GONE);
            return;
        }
        AppExecutors.io().execute(() -> {
            boolean eligible = GlobalEditorPreviewHelper.isTabPreviewEligibleSync(
                    effectiveName,
                    targetFile,
                    hasUriFallback,
                    loaded,
                    sample,
                    tab.axml,
                    tab.abx,
                    tab.loadFailed);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || btnWebPreview == null) return;
                if (previewCheckToken != token || getCurrentTab() != tab) return;
                btnWebPreview.setVisibility(eligible ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void previewCurrentHtmlTab() {
        EditorTab tab = getCurrentTab();
        if (tab == null) return;
        String effectiveName = resolveTabEffectiveName(tab);
        if (!GlobalEditorPreviewHelper.isHtmlTabNameCandidate(
                effectiveName, tab.axml, tab.abx, tab.loadFailed)) {
            updateWebPreviewButtonVisibility();
            return;
        }
        if (tab.modified && !tab.readOnly && (tab.file != null || tab.fileUri != null)) {
            saveFile(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (tab.zipFilePath != null && !tab.zipFilePath.isEmpty()
                        && tab.file != null && tab.file.isFile()
                        && new File(tab.zipFilePath).isFile()) {
                    tab.pendingArchiveUpdate = true;
                    persistSession();
                }
                launchWebPreviewForTab(tab);
            });
        } else {
            launchWebPreviewForTab(tab);
        }
    }

    private void launchWebPreviewForTab(EditorTab tab) {
        if (tab == null || isFinishing() || isDestroyed()) return;
        final String effectiveName = resolveTabEffectiveName(tab);
        UnifiedEditorFragment f = getFragment();
        final String bufferText = (f != null && f.getEditor() != null && getCurrentTab() == tab)
                ? f.getEditor().getText().toString()
                : tabText(tab);
        final File targetFile = tab.file;
        final String zipFile = tab.zipFilePath;
        final String zipEntry = tab.zipEntryPath;
        final boolean archiveEdited = tab.pendingArchiveUpdate || tab.modified;

        AppExecutors.io().execute(() -> {
            GlobalEditorPreviewHelper.PreviewLaunchSpec spec =
                    GlobalEditorPreviewHelper.resolveLaunchSpec(
                            this,
                            targetFile,
                            effectiveName,
                            zipFile,
                            zipEntry,
                            archiveEdited,
                            bufferText);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (spec == null) {
                    updateWebPreviewButtonVisibility();
                    feedback( getString(R.string.cannot_open_item));
                    return;
                }
                GlobalEditorPreviewHelper.launchPreview(this, spec);
            });
        });
    }
}
