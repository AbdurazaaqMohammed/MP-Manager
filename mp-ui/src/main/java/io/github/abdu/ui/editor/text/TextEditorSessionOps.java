package io.github.abdu.ui.editor.text;

import android.content.Intent;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.github.abdu.app.UiPortsEditor;
import io.github.abdu.domain.editor.text.TextCharsetRules;
import io.github.abdu.domain.editor.text.TextSessionRecord;
import io.github.abdu.domain.editor.text.TextSessionRepository;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.TextFileEncoding;
import io.github.rosemoe.sora.text.Content;

/** Session persist, restore, and legacy migration extracted from TextEditorActivity. */
final class TextEditorSessionOps {

    private TextEditorSessionOps() {}

    static String sessionSource(TextEditorActivity act) {
        Intent intent = act.getIntent();
        String source = intent.getStringExtra("rootOriginalPath");
        if (source == null) source = intent.getStringExtra("path");
        if (source == null && intent.getData() != null) source = intent.getData().toString();
        return source;
    }

    static String sessionSourceKey(TextEditorActivity act) {
        String source = sessionSource(act);
        return source != null ? source : "default";
    }

    static File sessionFile(TextEditorActivity act) {
        String source = sessionSource(act);
        return new File(act.getCacheDir(), source == null ? "text_editor_session.json"
                : "text_editor_session_" + Integer.toHexString(source.hashCode()) + ".json");
    }

    private static TextSessionRepository sessionStore(TextEditorActivity act) {
        return UiPortsEditor.textSessionStore(act.getCacheDir(), sessionSourceKey(act));
    }

    static void persistSession(TextEditorActivity act) {
        try {
            act.syncAllTabDirty();
            UnifiedEditorFragment f = act.getFragment();
            List<TextSessionRecord.Tab> baseTabs = new ArrayList<>();
            List<Integer> snapshotIndices = new ArrayList<>();
            List<Content> snapshots = new ArrayList<>();
            int savedCurrent = 0;
            for (int i = 0; i < act.tabs.size(); i++) {
                TextEditorActivity.EditorTab t = act.tabs.get(i);
                if (t.axml || t.abx) continue;
                String inlineContent = null;
                boolean untitledWithText = t.file == null && t.fileUri == null && t.loaded
                        && (t.document != null ? t.document.length() > 0 : t.content != null && !t.content.isEmpty());
                if ((t.modified || untitledWithText) && !t.tailLoading && !t.tailIncomplete) {
                    Content content = i == act.currentIndex && f != null && f.getEditor() != null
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
                if (i == act.currentIndex) savedCurrent = baseTabs.size();
                baseTabs.add(recordTab);
            }
            File legacyFile = sessionFile(act);
            TextSessionRepository store = sessionStore(act);
            final int finalCurrent = savedCurrent;
            act.sessionWriter.execute(() -> {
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

    static void restoreSession(TextEditorActivity act) {
        // Adapter restore waits on its worker; legacy restore also read here.
        TextSessionRecord record = sessionStore(act).restore(sessionSourceKey(act)).orElse(null);
        if (record != null) {
            final File legacyFile = sessionFile(act);
            if (legacyFile.isFile()) AppExecutors.io().execute(legacyFile::delete);
            applySessionRecord(act, record);
            return;
        }
        // Read-only compatibility for pre-adapter session files; next persist migrates.
        TextSessionRecord legacy = readLegacySession(sessionFile(act));
        if (legacy != null) applySessionRecord(act, legacy);
    }

    private static TextSessionRecord readLegacySession(File file) {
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

    static void applySessionRecord(TextEditorActivity act, TextSessionRecord record) {
        for (TextSessionRecord.Tab tab : record.tabs) {
            TextEditorActivity.EditorTab t = new TextEditorActivity.EditorTab();
            t.title = tab.title != null ? tab.title : act.getString(android.R.string.untitled);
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
            act.tabs.add(t);
        }
        if (!act.tabs.isEmpty()) {
            act.currentIndex = Math.max(0, Math.min(record.currentIndex, act.tabs.size() - 1));
            act.updateTabsList();
        }
    }
}