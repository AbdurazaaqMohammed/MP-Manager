package io.github.abdurazaaqmohammed.ui.editor.text;

import androidx.annotation.Nullable;

import com.apk.axml.aXMLDecoder;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FilterReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.Reader;
import java.nio.charset.CharacterCodingException;
import java.util.Collections;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.editor.EditBatch;
import io.github.abdurazaaqmohammed.domain.editor.EditorSession;
import io.github.abdurazaaqmohammed.domain.editor.TextEdit;
import io.github.abdurazaaqmohammed.feature.editor.CustomSyntaxManager;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.abdurazaaqmohammed.util.text.AbxUtil;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Progressive head-first text loader and background tail swapper for {@link TextEditorActivity}.
 */
final class TextProgressiveLoader {

    /** Fixed initial slice shown immediately; files within it load completely in one pass. */
    static final int INITIAL_LOAD_CHARS = 256 * 1024;
    private static final int TAIL_READ_BUFFER_CHARS = 32 * 1024;

    static final class ReadHeadResult {
        final Content head;
        final boolean hasMore;
        final boolean strict;
        final long charsRead;
        final TextFileEncoding encoding;

        ReadHeadResult(Content head, boolean hasMore, boolean strict, long charsRead, TextFileEncoding encoding) {
            this.head = head;
            this.hasMore = hasMore;
            this.strict = strict;
            this.charsRead = charsRead;
            this.encoding = encoding;
        }
    }

    private TextProgressiveLoader() {
    }

    static boolean detectLongLine(Content document, int maxLineCols) {
        int lineCount = document.getLineCount();
        for (int line = 0; line < lineCount; line++) {
            if (document.getColumnCount(line) > maxLineCols) return true;
        }
        return false;
    }

    static ReadHeadResult readTabHead(TextEditorActivity host, TextEditorActivity.EditorTab tab,
                                      int token, @Nullable TextFileEncoding forcedEncoding) {
        CustomSyntaxManager.listCustomSyntaxes(host.getApplicationContext());
        if (tab.file == null && tab.fileUri == null) {
            return new ReadHeadResult(new Content(""), false, true, 0L, tab.textEncoding);
        }
        if (tab.axml || tab.abx) {
            Content decoded = host.readTabText(tab, token, forcedEncoding);
            return decoded == null ? null
                    : new ReadHeadResult(decoded, false, true, decoded.length(), tab.textEncoding);
        }
        boolean isFromFile = tab.file != null;
        try (InputStream raw = isFromFile ? FileUtils.getInputStream(tab.file)
                : host.getContentResolver().openInputStream(tab.fileUri);
             BufferedInputStream bis = raw instanceof BufferedInputStream
                     ? (BufferedInputStream) raw : new BufferedInputStream(raw, 65536)) {
            if (!tab.abx && AbxUtil.isAbxStream(bis)) {
                tab.abx = true;
                host.syncCurrentBinaryFlags(tab);
                Content decoded = new Content(AbxUtil.decodeToString(bis));
                return new ReadHeadResult(decoded, false, true, decoded.length(), tab.textEncoding);
            }
            if (!tab.axml && FileUtils.isAxml(bis)) {
                tab.axml = true;
                host.syncCurrentBinaryFlags(tab);
                aXMLDecoder decoder = new aXMLDecoder(bis, tab.resEntries);
                String text = host.annotateManifestXml(
                        decoder.decodeAsString(),
                        tab.zipEntryPath != null ? tab.zipEntryPath : tab.title);
                tab.poolEncoding = decoder.getPoolEncoding();
                Content decoded = new Content(text);
                return new ReadHeadResult(decoded, false, true, decoded.length(), tab.textEncoding);
            }
            TextFileEncoding encoding = forcedEncoding != null ? forcedEncoding : TextFileEncoding.detect(bis);
            try {
                return readHeadFromStream(host, bis, encoding, true, tab, token);
            } catch (CharacterCodingException strictFailure) {
                if (forcedEncoding != null) return null;
                try (InputStream rawRetry = isFromFile ? FileUtils.getInputStream(tab.file)
                        : host.getContentResolver().openInputStream(tab.fileUri);
                     BufferedInputStream bisRetry = rawRetry instanceof BufferedInputStream
                             ? (BufferedInputStream) rawRetry : new BufferedInputStream(rawRetry, 65536)) {
                    return readHeadFromStream(host, bisRetry, encoding, false, tab, token);
                } catch (Exception ignored) {
                    return null;
                }
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static ReadHeadResult readHeadFromStream(TextEditorActivity host, BufferedInputStream bis,
            TextFileEncoding encoding, boolean strict, TextEditorActivity.EditorTab tab, int token)
            throws IOException {
        try (Reader reader = new FilterReader(encoding.reader(bis, strict)) {
            @Override public int read(char[] buffer, int offset, int count) throws IOException {
                if (tab.loadToken != token || host.isDestroyed()) throw new InterruptedIOException();
                return super.read(buffer, offset, count);
            }
        }) {
            char[] buf = new char[TAIL_READ_BUFFER_CHARS];
            StringBuilder sb = new StringBuilder(Math.min(INITIAL_LOAD_CHARS + 1, 65536));
            int limit = INITIAL_LOAD_CHARS + 1;
            int total = 0;
            while (total < limit) {
                int toRead = Math.min(buf.length, limit - total);
                int n = reader.read(buf, 0, toRead);
                if (n < 0) break;
                sb.append(buf, 0, n);
                total += n;
            }
            if (tab.loadToken != token) return null;
            tab.textEncoding = encoding;
            if (total <= INITIAL_LOAD_CHARS) {
                return new ReadHeadResult(new Content(sb), false, strict, total, encoding);
            }
            int cut = INITIAL_LOAD_CHARS;
            int lastNl = sb.lastIndexOf("\n", cut - 1);
            if (lastNl >= 0) {
                cut = lastNl + 1;
            } else {
                if (cut > 1 && Character.isHighSurrogate(sb.charAt(cut - 1))) cut--;
                if (cut > 1 && sb.charAt(cut - 1) == '\r') cut--;
            }
            return new ReadHeadResult(new Content(sb.subSequence(0, cut)), true, strict, cut, encoding);
        }
    }

    static void applyLoadedText(TextEditorActivity host, TextEditorActivity.EditorTab tab,
                                CharSequence text, int token, @Nullable ReadHeadResult tailSpec) {
        Content document = text instanceof Content ? (Content) text : new Content(text == null ? "" : text);
        final boolean detectedLongLine = detectLongLine(document, 16384);
        final int docLength = document.length();
        final ReadHeadResult activeTail = tailSpec != null && tailSpec.hasMore ? tailSpec : null;
        final boolean hasTail = activeTail != null;
        AppExecutors.runOnUiIfAlive(host, () -> {
            if (tab.loadToken != token || !host.tabs.contains(tab) || host.isFinishing() || host.isDestroyed()) return;
            final boolean wasModified = tab.modified || tab.dirtyHold;
            final EditorSession session = host.sessionFor(tab);
            if (!hasTail && docLength > 512 * 1024) {
                AppExecutors.io().execute(() -> {
                    if (tab.loadToken != token || host.isDestroyed()) return;
                    host.alignSessionText(session, document);
                    if (wasModified) {
                        if (!session.document().isDirty()) session.document().noteOutOfHistoryChange();
                    } else {
                        session.markSaved(session.document().revision());
                    }
                    AppExecutors.runOnUiIfAlive(host, () -> finishAttachLoadedDocument(
                            host, tab, token, document, session, detectedLongLine, docLength, null));
                });
                return;
            }
            host.alignSessionText(session, document);
            if (wasModified) {
                if (!session.document().isDirty()) session.document().noteOutOfHistoryChange();
            } else {
                session.markSaved(session.document().revision());
            }
            finishAttachLoadedDocument(host, tab, token, document, session, detectedLongLine, docLength, activeTail);
        });
    }

    static void finishAttachLoadedDocument(TextEditorActivity host, TextEditorActivity.EditorTab tab,
                                           int token, Content document, EditorSession session,
                                           boolean detectedLongLine, int docLength,
                                           @Nullable ReadHeadResult tailSpec) {
        final boolean hasTail = tailSpec != null && tailSpec.hasMore;
        if (tab.loadToken != token || !host.tabs.contains(tab) || host.isFinishing() || host.isDestroyed()) return;
        tab.loading = false;
        tab.loadFailed = false;
        tab.loaded = true;
        tab.tailLoading = hasTail;
        tab.tailIncomplete = false;
        tab.document = document;
        tab.content = null;
        tab.pendingDecoded = null;
        tab.hasLongLine |= detectedLongLine;
        tab.lightweight |= docLength > 512 * 1024 || detectedLongLine;
        if (!tab.preserveReadOnlyOnRestore) tab.readOnly |= docLength > 2 * 1024 * 1024;
        tab.preserveReadOnlyOnRestore = false;
        tab.dirtyHold = false;
        if (host.getCurrentTab() == tab) {
            UnifiedEditorFragment f = host.getFragment();
            if (f != null) {
                String fname = tab.rootOriginalPath != null ? new File(tab.rootOriginalPath).getName()
                        : (tab.file != null ? tab.file.getName() : tab.title);
                f.setLargeFileMode(tab.lightweight, tab.hasLongLine);
                f.setFileName(fname);
                f.attachSessionAndProject(session, document, true);
                if (f.getEditor() != null) {
                    tab.document = f.getEditor().getText();
                    f.getEditor().setEditable(!tab.readOnly && !tab.tailLoading);
                }
                if (!hasTail && tab.pendingSearch != null && !tab.pendingSearch.isEmpty()) {
                    f.searchFor(tab.pendingSearch, tab.pendingSearchRegex, tab.pendingSearchMatchCase);
                    tab.pendingSearch = null;
                }
            }
        }
        host.syncTabDirty(tab);
        host.updateTabsList();
        if (host.getCurrentTab() == tab) {
            host.updateWebPreviewButtonVisibility();
            UnifiedEditorFragment f = host.getFragment();
            if (f != null) f.refreshStatusStrip();
        }
        if (hasTail) startTailLoad(host, tab, token, session, document.copyTextShallow(), tailSpec);
    }

    static void startTailLoad(TextEditorActivity host, TextEditorActivity.EditorTab tab,
                              int token, EditorSession session, Content headSnapshot,
                              ReadHeadResult tailSpec) {
        final TextFileEncoding forcedEncoding = tab.readEncoding;
        AppExecutors.io().execute(() -> {
            try {
                // Read only the unread tail past charsRead instead of re-decoding the head.
                String tailText = readTailOnly(host, tab, token, tailSpec);
                if (tab.loadToken != token || host.isDestroyed()) return;
                Content fullDoc;
                int headLen = headSnapshot.length();
                if (tailText != null) {
                    fullDoc = headSnapshot;
                    int lastLine = fullDoc.getLineCount() - 1;
                    fullDoc.insert(lastLine, fullDoc.getColumnCount(lastLine), tailText);
                } else {
                    fullDoc = host.readTabText(tab, token, forcedEncoding);
                }
                if (tab.loadToken != token || host.isDestroyed()) return;
                if (fullDoc == null) throw new IOException(host.getString(R.string.cannot_open_item));
                final boolean tailLongLine = detectLongLine(fullDoc, 16384);
                if (session != null && tab.loadToken == token && !host.isDestroyed()) {
                    session.suppressRecording(true);
                    try {
                        if (tailText != null && session.document().text().length() == headLen) {
                            session.apply(EditBatch.of(session.document().revision(),
                                    Collections.singletonList(TextEdit.replace(headLen, headLen, tailText))));
                        } else {
                            host.alignSessionText(session, fullDoc);
                        }
                        session.markSaved(session.document().revision());
                    } finally {
                        session.suppressRecording(false);
                    }
                }
                AppExecutors.runOnUiIfAlive(host,
                        () -> applyFullDocument(host, tab, token, fullDoc, session, tailLongLine));
            } catch (Throwable error) {
                if (tab.loadToken != token || host.isDestroyed()) return;
                AppExecutors.runOnUiIfAlive(host, () -> {
                    if (tab.loadToken != token || !host.tabs.contains(tab) || host.isDestroyed()) return;
                    tab.tailLoading = false;
                    tab.tailIncomplete = true;
                    if (host.getCurrentTab() == tab) {
                        UnifiedEditorFragment f = host.getFragment();
                        if (f != null && f.getEditor() != null) f.getEditor().setEditable(false);
                    }
                    String message = error == null || error.getMessage() == null
                            ? host.getString(R.string.cannot_open_item) : error.getMessage();
                    host.feedback(message);
                });
            }
        });
    }

    @Nullable
    private static String readTailOnly(TextEditorActivity host, TextEditorActivity.EditorTab tab,
                                       int token, ReadHeadResult spec) {
        if (spec == null || spec.encoding == null || spec.charsRead < 0) return null;
        if (tab.file == null && tab.fileUri == null) return null;
        try (InputStream raw = tab.file != null ? FileUtils.getInputStream(tab.file)
                : host.getContentResolver().openInputStream(tab.fileUri);
             BufferedInputStream bis = raw instanceof BufferedInputStream
                     ? (BufferedInputStream) raw : new BufferedInputStream(raw, 65536);
             Reader reader = new FilterReader(spec.encoding.reader(bis, spec.strict)) {
                 @Override public int read(char[] buffer, int offset, int count) throws IOException {
                     if (tab.loadToken != token || host.isDestroyed()) throw new InterruptedIOException();
                     return super.read(buffer, offset, count);
                 }
             }) {
            long remaining = spec.charsRead;
            char[] buf = new char[TAIL_READ_BUFFER_CHARS];
            while (remaining > 0) {
                long skipped = reader.skip(remaining);
                if (skipped > 0) {
                    remaining -= skipped;
                } else {
                    int n = reader.read(buf, 0, (int) Math.min(buf.length, remaining));
                    if (n < 0) return null;
                    remaining -= n;
                }
            }
            StringBuilder sb = new StringBuilder(TAIL_READ_BUFFER_CHARS);
            int n;
            while ((n = reader.read(buf, 0, buf.length)) >= 0) {
                sb.append(buf, 0, n);
            }
            return sb.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void applyFullDocument(TextEditorActivity host, TextEditorActivity.EditorTab tab,
                                          int token, Content fullDoc, EditorSession session,
                                          boolean fullHasLongLine) {
        if (tab.loadToken != token || !host.tabs.contains(tab) || host.isFinishing() || host.isDestroyed()) return;
        tab.tailLoading = false;
        tab.tailIncomplete = false;
        boolean prevLight = tab.lightweight;
        tab.hasLongLine |= fullHasLongLine;
        tab.lightweight |= fullDoc.length() > 512 * 1024 || fullHasLongLine;
        tab.readOnly |= fullDoc.length() > 2 * 1024 * 1024;
        tab.document = fullDoc;
        boolean isCurrent = host.getCurrentTab() == tab;
        UnifiedEditorFragment f = isCurrent ? host.getFragment() : null;
        if (isCurrent && f != null && f.getEditor() != null) {
            CodeEditor ed = f.getEditor();
            int savedScrollX = ed.getOffsetX();
            int savedScrollY = ed.getOffsetY();
            if (fullHasLongLine || tab.lightweight != prevLight) {
                f.setLargeFileMode(tab.lightweight, tab.hasLongLine);
            }
            EditorSession activeSession = session != null ? session : host.sessionFor(tab);
            f.attachSessionAndProject(activeSession, fullDoc, true);
            tab.document = ed.getText();
            ed.setEditable(!tab.readOnly);
            if (savedScrollX != 0 || savedScrollY != 0) {
                ed.post(() -> {
                    if (host.isFinishing() || host.isDestroyed() || host.getCurrentTab() != tab
                            || ed.getEventHandler() == null) return;
                    ed.getEventHandler().scrollBy(
                            savedScrollX - ed.getOffsetX(),
                            savedScrollY - ed.getOffsetY());
                });
            }
            if (tab.pendingSearch != null && !tab.pendingSearch.isEmpty()) {
                f.searchFor(tab.pendingSearch, tab.pendingSearchRegex, tab.pendingSearchMatchCase);
                tab.pendingSearch = null;
            }
            f.refreshStatusStrip();
        }
        host.syncTabDirty(tab);
        host.updateTabsList();
    }
}
