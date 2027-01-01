package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.app.UiPortsEditor;
import io.github.abdurazaaqmohammed.domain.editor.DocumentId;
import io.github.abdurazaaqmohammed.domain.editor.EditBatch;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.TextEdit;
import io.github.abdurazaaqmohammed.domain.editor.text.TextCharsetRules;
import io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRecord;
import io.github.abdurazaaqmohammed.domain.editor.text.TextSessionRepository;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.abdurazaaqmohammed.domain.editor.text.TextLineRules;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentIO;

import android.content.Intent;
import android.net.Uri;

import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Same-package helpers extracted from {@link TextEditorActivity}. */
final class TextSessionController {

    private TextSessionController() {
    }

    private static final java.util.concurrent.ExecutorService SESSION_WRITER = AppExecutors.dedicatedWorker();

    /** Holds one business session per open tab across configuration recreation. */
    static final class TextSessionsHolder extends ViewModel {
        final Map<Long, EditorSession> sessions = new HashMap<>();

        @Override
        protected void onCleared() {
            for (EditorSession session : sessions.values()) {
                session.close();
            }
            sessions.clear();
        }
    }

    static TextSessionsHolder textSessions(TextEditorActivity host) {
        if (host.textSessionsHolder == null) {
            host.textSessionsHolder = new ViewModelProvider(host).get(TextSessionsHolder.class);
        }
        return host.textSessionsHolder;
    }

    static EditorSession sessionFor(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        Map<Long, EditorSession> sessions = textSessions(host).sessions;
        EditorSession existing = sessions.get(tab.id);
        if (existing != null) return existing;
        // Recreated tabs get new ids, so their undo history restarts from restored text.
        DocumentId docId = new DocumentId("text:" + (tab.file != null ? tab.file.getPath() : String.valueOf(tab.id)));
        CharSequence initial = tab.document != null ? tab.document
                : (tab.content != null ? tab.content
                : (tab.pendingDecoded != null ? tab.pendingDecoded : ""));
        EditorSession session = UiPortsEditor.editorSessionFactory()
                .create(docId, initial.toString());
        sessions.put(tab.id, session);
        return session;
    }

    static void alignSessionText(EditorSession session, CharSequence text) {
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

    static EditorSession existingSessionFor(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        UnifiedEditorFragment f = host.getFragment();
        if (host.getCurrentTab() == tab && f != null && f.editorSession() != null) {
            return f.editorSession();
        }
        return textSessions(host).sessions.get(tab.id);
    }

    static void syncTabDirty(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        EditorSession session = textSessions(host).sessions.get(tab.id);
        if (session != null && tab.loaded && !tab.loading) {
            tab.modified = session.document().isDirty() || tab.dirtyHold;
        }
    }

    static void syncAllTabDirty(TextEditorActivity host) {
        for (TextEditorActivity.EditorTab tab : host.tabs) syncTabDirty(host, tab);
    }

    static String sessionSource(TextEditorActivity host) {
        Intent intent = host.getIntent();
        String source = intent.getStringExtra("rootOriginalPath");
        if (source == null) source = intent.getStringExtra("path");
        if (source == null && intent.getData() != null) source = intent.getData().toString();
        return source;
    }

    static String sessionSourceKey(TextEditorActivity host) {
        String source = sessionSource(host);
        return source != null ? source : "default";
    }

    static File sessionFile(TextEditorActivity host) {
        String source = sessionSource(host);
        return new File(host.getCacheDir(), source == null ? "text_editor_session.json"
                : "text_editor_session_" + Integer.toHexString(source.hashCode()) + ".json");
    }

    static TextSessionRepository sessionStore(TextEditorActivity host) {
        return UiPortsEditor.textSessionStore(host.getCacheDir(), sessionSourceKey(host));
    }

    static void persistSession(TextEditorActivity host) {
        try {
            syncAllTabDirty(host);
            UnifiedEditorFragment f = host.getFragment();
            List<TextSessionRecord.Tab> baseTabs = new ArrayList<>();
            List<Integer> snapshotIndices = new ArrayList<>();
            List<Content> snapshots = new ArrayList<>();
            int savedCurrent = 0;
            for (int i = 0; i < host.tabs.size(); i++) {
                TextEditorActivity.EditorTab t = host.tabs.get(i);
                if (t.axml || t.abx) continue;
                String inlineContent = null;
                boolean untitledWithText = t.file == null && t.fileUri == null && t.loaded
                        && (t.document != null ? t.document.length() > 0 : t.content != null && !t.content.isEmpty());
                if ((t.modified || untitledWithText) && !t.tailLoading && !t.tailIncomplete) {
                    Content content = i == host.currentIndex && f != null && f.getEditor() != null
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
                if (i == host.currentIndex) savedCurrent = baseTabs.size();
                baseTabs.add(recordTab);
            }
            File legacyFile = sessionFile(host);
            TextSessionRepository store = sessionStore(host);
            final int finalCurrent = savedCurrent;
            SESSION_WRITER.execute(() -> {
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

    static TextSessionRecord.Tab withContent(TextSessionRecord.Tab t, String content) {
        return new TextSessionRecord.Tab(t.title, t.path, t.uri, t.rootOriginal,
                t.zipFile, t.zipEntry, t.modified, t.textCharset, t.textBom,
                t.readCharset, t.readBom, t.readOnly, t.lightweight, t.hasLongLine,
                t.charset, t.pendingArchive, content);
    }

    static void restoreSession(TextEditorActivity host) {
        // Adapter restore waits on its worker; legacy restore also read here.
        TextSessionRecord record = sessionStore(host).restore(sessionSourceKey(host)).orElse(null);
        if (record != null) {
            final File legacyFile = sessionFile(host);
            if (legacyFile.isFile()) AppExecutors.io().execute(legacyFile::delete);
            applySessionRecord(host, record);
            return;
        }
        // Read-only compatibility for pre-adapter session files; next persist migrates.
        TextSessionRecord legacy = readLegacySession(sessionFile(host));
        if (legacy != null) applySessionRecord(host, legacy);
    }

    static TextSessionRecord readLegacySession(File file) {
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

    static void applySessionRecord(TextEditorActivity host, TextSessionRecord record) {
        for (TextSessionRecord.Tab tab : record.tabs) {
            TextEditorActivity.EditorTab t = new TextEditorActivity.EditorTab();
            t.title = tab.title != null ? tab.title : host.getString(android.R.string.untitled);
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
            host.tabs.add(t);
        }
        if (!host.tabs.isEmpty()) {
            host.currentIndex = Math.max(0, Math.min(record.currentIndex, host.tabs.size() - 1));
            host.updateTabsList();
        }
    }

    /**
     * Failure-safe crash recovery: shut the session writer down, then stage the
     * current buffer into the recovery cache via a temporary file so an
     * interrupted write cannot truncate the cache.
     */
    static void writeRecoveryCache(TextEditorActivity host) {
        SESSION_WRITER.shutdown();
        UnifiedEditorFragment f = host.getFragment();
        if (f != null && f.getEditor() != null) {
            TextEditorActivity.EditorTab t = host.getCurrentTab();
            if (!host.manualFinish && !host.wasMinimizedFinishForOps() && t != null && t.modified && t.exportedCopyPath == null
                    && !t.tailLoading && !t.tailIncomplete) {
                boolean isFromFile = host.currentFile != null;
                if (isFromFile) {
                    // Write a temporary file before replacing the recovery cache.
                    // Do not let an interrupted write truncate the recovery cache.
                    File cache = new File(host.getCacheDir(),
                            TextLineRules.defaultInstance.pathToDotNotation(host.currentFile.getPath()));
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
