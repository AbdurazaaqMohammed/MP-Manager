package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.re.api.ManifestPermissionCommenter;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.text.FileSize;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.abdurazaaqmohammed.util.text.AbxUtil;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.annotation.Nullable;

import androidx.appcompat.app.AlertDialog;

import com.apk.axml.aXMLDecoder;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentIO;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FilterReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.Reader;

import java.nio.charset.CharacterCodingException;

/** Same-package helpers extracted from {@link TextEditorActivity}. */
final class TextTabReader {

    private TextTabReader() {
    }

    static long tabSize(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        if (tab.file != null) return tab.file.length();
        if (tab.fileUri != null) {
            try {
                if ("file".equals(tab.fileUri.getScheme())) return new File(tab.fileUri.getPath()).length();
                try (Cursor cursor = host.getContentResolver().query(tab.fileUri,
                        new String[]{OpenableColumns.SIZE}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getLong(0);
                }
            } catch (Exception ignored) {
            }
            if (tab.fileSize > 0) return tab.fileSize;
        }
        if (tab.pendingDecoded != null) return tab.pendingDecoded.getBytes(TextSaveController.resolveTabCharset(tab)).length;
        return 0;
    }

    static void offerLargeFileWarning(TextEditorActivity host, TextEditorActivity.EditorTab tab, int token) {
        if (host.isFinishing() || host.isDestroyed() || tab.loadToken != token || !host.tabs.contains(tab)) return;
        String path = tab.file != null ? tab.file.getAbsolutePath() : null;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host)
                .setTitle(R.string.editor_large_file_title)
                .setMessage(host.getString(R.string.editor_large_file_warning,
                        FileSize.getHumanReadableFileSize(tab.fileSize)))
                .setPositiveButton(R.string.editor_open_text_anyway, (d, w) -> {
                    tab.allowLargeText = true;
                    tab.loading = false;
                    host.loadTabContent(tab);
                })
                .setNegativeButton(android.R.string.cancel, null);
        if (path != null) builder.setNeutralButton(R.string.hex_editor, (d, w) -> {
                    if (path == null) return;
                    Intent i = new Intent(host, HexEditorActivity.class)
                            .putExtra("path", path);
                    if (tab.rootOriginalPath != null) {
                        i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                    }
                    if (tab.zipFilePath != null) i.putExtra("zf", tab.zipFilePath);
                    if (tab.zipEntryPath != null) i.putExtra("zipEntryPath", tab.zipEntryPath);
                    host.startActivity(i);
                });
        AlertDialog dialog = DialogUtil.showStyled(builder);
        dialog.setOnDismissListener(d -> { if (tab.loadToken == token) tab.loading = false; });
        DialogUtil.applyAppFont(dialog);
    }

    static boolean ensureReadableFile(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        boolean stagedCopyGone = tab.file == null || !tab.file.isFile();
        if (!stagedCopyGone && tab.rootOriginalPath != null && tab.file.length() == 0
                && originalSize(host, tab) > 0) {
            stagedCopyGone = true;
        }
        if (stagedCopyGone && tab.rootOriginalPath != null) {
            return restage(host, tab);
        }
        if (tab.file != null) return tab.file.isFile() && tab.file.canRead();
        return tab.fileUri != null;
    }

    static boolean restage(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        try {
            File staged = PrivilegeManager.Staging.stageForRead(host, tab.rootOriginalPath);
            if (staged == null || !staged.isFile()) return false;
            tab.file = staged;
            tab.fileUri = Uri.fromFile(staged);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static long originalSize(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        try {
            return PrivilegeManager.Files.getSize(host, tab.rootOriginalPath);
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * @return the tab's text, or null when it could not be read. A null result
     *         never becomes an empty-but-loaded tab, which is what left the
     *         editor blank until the tab was closed and recreated.
     */
    static Content readTabText(TextEditorActivity host, TextEditorActivity.EditorTab tab, int token) {
        return readTabText(host, tab, token, tab.readEncoding);
    }

    static Content readTabText(TextEditorActivity host, TextEditorActivity.EditorTab tab, int token, @Nullable TextFileEncoding forcedEncoding) {
        if (tab.file == null && tab.fileUri == null) return new Content("");
        // Binary axml must be decoded, not read as UTF-8 text
        if (tab.axml) {
            try (InputStream is = tab.file != null ? FileUtils.getInputStream(tab.file)
                    : host.getContentResolver().openInputStream(tab.fileUri)) {
                aXMLDecoder decoder = new aXMLDecoder(is, tab.resEntries);
                String text = ManifestPermissionCommenter.annotate(
                        host, decoder.decodeAsString(),
                        tab.zipEntryPath != null ? tab.zipEntryPath : tab.title);
                tab.poolEncoding = decoder.getPoolEncoding();
                return new Content(text);
            } catch (Exception e) {
                return null;
            }
        }
        boolean isFromFile = tab.file != null;
        try (InputStream raw = isFromFile ? FileUtils.getInputStream(tab.file) : host.getContentResolver().openInputStream(tab.fileUri);
             BufferedInputStream bis = raw instanceof BufferedInputStream
                     ? (BufferedInputStream) raw : new BufferedInputStream(raw, 65536)) {
            if (!tab.abx && AbxUtil.isAbxStream(bis)) {
                tab.abx = true;
                if (host.getCurrentTab() == tab) host.abx = true;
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
                if (host.getCurrentTab() == tab) host.axml = true;
                try {
                    aXMLDecoder decoder = new aXMLDecoder(bis, tab.resEntries);
                    String text = ManifestPermissionCommenter.annotate(
                            host, decoder.decodeAsString(),
                            tab.zipEntryPath != null ? tab.zipEntryPath : tab.title);
                    tab.poolEncoding = decoder.getPoolEncoding();
                    return new Content(text);
                } catch (Exception e) {
                    return null;
                }
            }
            TextFileEncoding encoding = forcedEncoding != null ? forcedEncoding : TextFileEncoding.detect(bis);
            try {
                return readStreamAsContent(host, bis, encoding, true, tab, token);
            } catch (CharacterCodingException strictFailure) {
                if (forcedEncoding != null) return null;
                try (InputStream rawRetry = isFromFile ? FileUtils.getInputStream(tab.file)
                        : host.getContentResolver().openInputStream(tab.fileUri);
                     BufferedInputStream bisRetry = rawRetry instanceof BufferedInputStream
                             ? (BufferedInputStream) rawRetry : new BufferedInputStream(rawRetry, 65536)) {
                    return readStreamAsContent(host, bisRetry, encoding, false, tab, token);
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

    static Content readStreamAsContent(TextEditorActivity host, BufferedInputStream bis, TextFileEncoding encoding,
            boolean strict, TextEditorActivity.EditorTab tab, int token) throws IOException {
        try (Reader reader = new FilterReader(encoding.reader(bis, strict)) {
            @Override public int read(char[] buffer, int offset, int count) throws IOException {
                if (tab.loadToken != token || host.isDestroyed()) throw new InterruptedIOException();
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
    static void markLoadFailed(TextEditorActivity host, TextEditorActivity.EditorTab tab, Throwable error, int token) {
        AppExecutors.runOnUiIfAlive(host, () -> {
            if (tab.loadToken != token || !host.tabs.contains(tab) || host.isDestroyed()) return;
            tab.loading = false;
            tab.loadFailed = true;
            tab.loaded = false;
            tab.content = null;
            tab.document = null;
            // The buffer is gone; keeping a stale modified flag would make the
            // session persist an empty snapshot for a tab with no content.
            tab.modified = false;
            tab.dirtyHold = false;
            host.updateTabsList();
            host.updateWebPreviewButtonVisibility();
            if (host.getCurrentTab() != tab) return;
            String message = error == null || error.getMessage() == null
                    ? host.getString(R.string.cannot_open_item) : error.getMessage();
            host.feedback( message);
        });
    }

    static void applyLoadedText(TextEditorActivity host, TextEditorActivity.EditorTab tab, CharSequence text, int token) {
        TextProgressiveLoader.applyLoadedText(host, tab, text, token, null);
    }

    static void applyLoadedText(TextEditorActivity host, TextEditorActivity.EditorTab tab, CharSequence text, int token,
                         @Nullable TextProgressiveLoader.ReadHeadResult tailSpec) {
        TextProgressiveLoader.applyLoadedText(host, tab, text, token, tailSpec);
    }
}
