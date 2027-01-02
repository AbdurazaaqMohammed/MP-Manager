package io.github.abdu.ui.editor.text;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.apk.axml.aXMLDecoder;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdu.privilege.api.PrivilegeManager;
import io.github.abdu.re.api.ManifestPermissionCommenter;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.ui.editor.hex.HexEditorActivity;
import io.github.abdu.util.io.FileUtils;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.misc.TextFileEncoding;
import io.github.abdu.util.text.AbxUtil;
import io.github.abdu.util.text.FileSize;
import io.github.abdurazaaqmohammed.MPManager.R;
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
import java.util.concurrent.Future;

/** Tab content load and read helpers extracted from TextEditorActivity. */
final class TextEditorLoadOps {
    private TextEditorLoadOps() {}

    static void offerLargeFileWarning(TextEditorActivity act, TextEditorActivity.EditorTab tab,
                                       final int token) {
        if (act.isFinishing() || act.isDestroyed() || tab.loadToken != token || !act.tabs.contains(tab)) return;
        String path = tab.file != null ? tab.file.getAbsolutePath() : null;
        String message = act.getString(R.string.editor_large_file_warning,
                FileSize.getHumanReadableFileSize(tab.fileSize));
        boolean canOpenPaged = path != null && tab.zipFilePath == null && !tab.axml && !tab.abx;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(act)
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
                Intent i = new Intent(act, PagedTextEditorActivity.class)
                        .putExtra("path", path);
                if (tab.rootOriginalPath != null) {
                    i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                }
                act.startActivity(i);
                if (act.tabs.size() == 1) act.finish();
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
                TextEditorLoadOps.loadTabContent(act, tab);
            });
            body.addView(textBtn, nextLp);

            LinearLayout.LayoutParams hexLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hexLp.topMargin = gap;
            MaterialButton hexBtn = UiButtons.create(ctx, R.string.hex_editor, UiButtons.Variant.OUTLINED);
            AppFont.applyTo(hexBtn);
            hexBtn.setOnClickListener(v -> {
                if (dialogRef[0] != null) dialogRef[0].dismiss();
                Intent i = new Intent(act, HexEditorActivity.class)
                        .putExtra("path", path);
                if (tab.rootOriginalPath != null) {
                    i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                }
                act.startActivity(i);
            });
            body.addView(hexBtn, hexLp);

            builder.setView(KeyboardUtil.boundedScroll(ctx, body, 0.85f));
        } else {
            builder.setMessage(message)
                    .setPositiveButton(R.string.editor_open_text_anyway, (d, w) -> {
                        tab.allowLargeText = true;
                        tab.loading = false;
                        TextEditorLoadOps.loadTabContent(act, tab);
                    });
            if (path != null) {
                builder.setNeutralButton(R.string.hex_editor, (d, w) -> {
                    Intent i = new Intent(act, HexEditorActivity.class)
                            .putExtra("path", path);
                    if (tab.rootOriginalPath != null) {
                        i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                    }
                    if (tab.zipFilePath != null) i.putExtra("zf", tab.zipFilePath);
                    if (tab.zipEntryPath != null) i.putExtra("zipEntryPath", tab.zipEntryPath);
                    act.startActivity(i);
                });
            }
        }

        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        dialogRef[0] = dialog;
        dialog.setOnDismissListener(d -> { if (tab.loadToken == token) tab.loading = false; });
        TextEditorActivity.applyDialogChrome(dialog);
    }

    static void loadTabContent(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        if (tab == null) return;
        tab.loading = true;
        tab.loadFailed = false;
        final int token = ++tab.loadToken;
        AppExecutors.io().execute(() -> {
            try {
                if (tab.pendingDecoded == null && (tab.file != null || tab.fileUri != null
                        || tab.rootOriginalPath != null) && !ensureReadableFile(act, tab)) {
                    markLoadFailed(act, tab, null, token);
                    return;
                }
                tab.fileSize = tabSize(act, tab);
                if (!tab.allowLargeText && tab.fileSize > MAX_TEXT_OPEN_BYTES) {
                    AppExecutors.runOnUiIfAlive(act, () -> offerLargeFileWarning(act, tab, token));
                    return;
                }
                if (!tab.preserveReadOnlyOnRestore) {
                    tab.readOnly = tab.fileSize > 2L * 1024 * 1024;
                }
                tab.lightweight = tab.fileSize > 512L * 1024;
                if (tab.pendingDecoded != null) {
                    applyLoadedText(act, tab, tab.pendingDecoded, token);
                    return;
                }
                File cacheCandidate = tab.file != null
                        ? new File(act.getCacheDir(), tab.file.getPath().replace(File.separator, ".")) : null;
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
                    final Content fileText = readTabText(act, tab, token);
                    if (fileText == null) {
                        markLoadFailed(act, tab, null, token);
                        return;
                    }
                    AppExecutors.runOnUiIfAlive(act, () -> {
                        if (tab.loadToken != token) return;
                        TextEditorActivity.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(act).setMessage(R.string.rest_chang).setTitle(R.string.unsaved_changes_found)
                                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                                    try {
                                        FileUtils.copyFile(cachedFile, tab.file);
                                    } catch (Exception e) {
                                        new ErrorUtil(act).showError(e);
                                    }
                                    AppExecutors.io().execute(() -> {
                                        Content text = readTabText(act, tab, token);
                                        if (text == null) markLoadFailed(act, tab, null, token);
                                        else applyLoadedText(act, tab, text, token);
                                    });
                                })
                                .setNegativeButton(android.R.string.cancel, (dialog, which) -> applyLoadedText(act, tab, fileText, token))));
                    });
                } else {
                    TextProgressiveLoader.ReadHeadResult headRes =
                            TextProgressiveLoader.readTabHead(act, tab, token, tab.readEncoding);
                    if (headRes == null) {
                        markLoadFailed(act, tab, null, token);
                        return;
                    }
                    // An empty read of a file the backend says is non-empty means
                    // the staged copy was stale or truncated. Take a fresh one.
                    if (headRes.head.length() == 0 && !headRes.hasMore
                            && tab.rootOriginalPath != null && originalSize(act, tab) > 0) {
                        boolean restaged = restage(act, tab);
                        if (restaged) {
                            TextProgressiveLoader.ReadHeadResult retry =
                                    TextProgressiveLoader.readTabHead(act, tab, token, tab.readEncoding);
                            if (retry != null) headRes = retry;
                        }
                    }
                    applyLoadedText(act, tab, headRes.head, token, headRes.hasMore ? headRes : null);
                }
            } catch (Throwable t) {
                markLoadFailed(act, tab, t, token);
            }
        });
    }

    /** Warning threshold, not a hard limit. */
    static final long MAX_TEXT_OPEN_BYTES = 10L * 1024 * 1024;

    static long tabSize(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        if (tab.file != null) return tab.file.length();
        if (tab.fileUri != null) {
            try {
                if ("file".equals(tab.fileUri.getScheme())) return new File(tab.fileUri.getPath()).length();
                try (Cursor cursor = act.getContentResolver().query(tab.fileUri,
                        new String[]{OpenableColumns.SIZE}, null, null, null)) {
                    if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getLong(0);
                }
            } catch (Exception ignored) {
            }
            if (tab.fileSize > 0) return tab.fileSize;
        }
        if (tab.pendingDecoded != null) return tab.pendingDecoded.getBytes(TextEditorWriteOps.resolveTabCharset(tab)).length;
        return 0;
    }

    /**
     * Makes sure {@code tab.file} still points at something readable.
     *
     * <p>Root and Shizuku tabs read from a disposable staged copy in the app
     * cache. That copy can be gone by the time the tab is opened again (the
     * session is restored from disk pointing at the previous run's path), and
     * reusing it produced a blank editor.
     */
    static boolean ensureReadableFile(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        boolean stagedCopyGone = tab.file == null || !tab.file.isFile();
        if (!stagedCopyGone && tab.rootOriginalPath != null && tab.file.length() == 0
                && originalSize(act, tab) > 0) {
            stagedCopyGone = true;
        }
        if (stagedCopyGone && tab.rootOriginalPath != null) {
            return restage(act, tab);
        }
        if (tab.file != null) return tab.file.isFile() && tab.file.canRead();
        return tab.fileUri != null;
    }

    static boolean restage(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        try {
            File staged = PrivilegeManager.Staging.stageForRead(act, tab.rootOriginalPath);
            if (staged == null || !staged.isFile()) return false;
            tab.file = staged;
            tab.fileUri = Uri.fromFile(staged);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    static long originalSize(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        try {
            return PrivilegeManager.Files.getSize(act, tab.rootOriginalPath);
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * @return the tab's text, or null when it could not be read. A null result
     *         never becomes an empty-but-loaded tab, which is what left the
     *         editor blank until the tab was closed and recreated.
     */
    static Content readTabText(TextEditorActivity act, TextEditorActivity.EditorTab tab, int token) {
        return readTabText(act, tab, token, tab.readEncoding);
    }

    static Content readTabText(TextEditorActivity act, TextEditorActivity.EditorTab tab, int token, @Nullable TextFileEncoding forcedEncoding) {
        if (tab.file == null && tab.fileUri == null) return new Content("");
        // Binary axml must be decoded, not read as UTF-8 text
        if (tab.axml) {
            try (InputStream is = tab.file != null ? FileUtils.getInputStream(tab.file)
                    : act.getContentResolver().openInputStream(tab.fileUri)) {
                aXMLDecoder decoder = new aXMLDecoder(is, tab.resEntries);
                String text = ManifestPermissionCommenter.annotate(
                        act, decoder.decodeAsString(),
                        tab.zipEntryPath != null ? tab.zipEntryPath : tab.title);
                tab.poolEncoding = decoder.getPoolEncoding();
                return new Content(text);
            } catch (Exception e) {
                return null;
            }
        }
        boolean isFromFile = tab.file != null;
        try (InputStream raw = isFromFile ? FileUtils.getInputStream(tab.file) : act.getContentResolver().openInputStream(tab.fileUri);
             BufferedInputStream bis = raw instanceof BufferedInputStream
                     ? (BufferedInputStream) raw : new BufferedInputStream(raw, 65536)) {
            if (!tab.abx && AbxUtil.isAbxStream(bis)) {
                tab.abx = true;
                if (act.getCurrentTab() == tab) act.abx = true;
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
                if (act.getCurrentTab() == tab) act.axml = true;
                try {
                    aXMLDecoder decoder = new aXMLDecoder(bis, tab.resEntries);
                    String text = ManifestPermissionCommenter.annotate(
                            act, decoder.decodeAsString(),
                            tab.zipEntryPath != null ? tab.zipEntryPath : tab.title);
                    tab.poolEncoding = decoder.getPoolEncoding();
                    return new Content(text);
                } catch (Exception e) {
                    return null;
                }
            }
            TextFileEncoding encoding = forcedEncoding != null ? forcedEncoding : TextFileEncoding.detect(bis);
            try {
                return readStreamAsContent(act, bis, encoding, true, tab, token);
            } catch (CharacterCodingException strictFailure) {
                if (forcedEncoding != null) return null;
                try (InputStream rawRetry = isFromFile ? FileUtils.getInputStream(tab.file)
                        : act.getContentResolver().openInputStream(tab.fileUri);
                     BufferedInputStream bisRetry = rawRetry instanceof BufferedInputStream
                             ? (BufferedInputStream) rawRetry : new BufferedInputStream(rawRetry, 65536)) {
                    return readStreamAsContent(act, bisRetry, encoding, false, tab, token);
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

    private static Content readStreamAsContent(TextEditorActivity act, BufferedInputStream bis, TextFileEncoding encoding,
            boolean strict, TextEditorActivity.EditorTab tab, int token) throws IOException {
        try (Reader reader = new FilterReader(encoding.reader(bis, strict)) {
            @Override public int read(char[] buffer, int offset, int count) throws IOException {
                if (tab.loadToken != token || act.isDestroyed()) throw new InterruptedIOException();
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
    static void markLoadFailed(TextEditorActivity act, TextEditorActivity.EditorTab tab, Throwable error, int token) {
        AppExecutors.runOnUiIfAlive(act, () -> {
            if (tab.loadToken != token || !act.tabs.contains(tab) || act.isDestroyed()) return;
            tab.loading = false;
            tab.loadFailed = true;
            tab.loaded = false;
            tab.content = null;
            tab.document = null;
            // The buffer is gone; keeping a stale modified flag would make the
            // session persist an empty snapshot for a tab with no content.
            tab.modified = false;
            tab.dirtyHold = false;
            act.updateTabsList();
            act.updateWebPreviewButtonVisibility();
            if (act.getCurrentTab() != tab) return;
            String message = error == null || error.getMessage() == null
                    ? act.getString(R.string.cannot_open_item) : error.getMessage();
            act.feedback( message);
        });
    }

    static void applyLoadedText(TextEditorActivity act, TextEditorActivity.EditorTab tab, CharSequence text, int token) {
        TextProgressiveLoader.applyLoadedText(act, tab, text, token, null);
    }

    static void applyLoadedText(TextEditorActivity act, TextEditorActivity.EditorTab tab, CharSequence text, int token,
                         @Nullable TextProgressiveLoader.ReadHeadResult tailSpec) {
        TextProgressiveLoader.applyLoadedText(act, tab, text, token, tailSpec);
    }

    @Nullable
    public static TextFileEncoding getTextFileEncoding(TextEditorActivity act) {
        TextEditorActivity.EditorTab tab = act.getCurrentTab();
        return tab == null || tab.axml || tab.abx || tab.loading || act.isCurrentTabTailPending() ? null : tab.textEncoding;
    }

    public static void changeTextFileEncoding(TextEditorActivity act, TextFileEncoding encoding, boolean reload) {
        TextEditorActivity.EditorTab tab = act.getCurrentTab();
        if (tab == null || tab.axml || tab.abx || tab.loading || act.isCurrentTabTailPending()) return;
        if (!reload) {
            if (!tab.loaded || encoding.equals(tab.textEncoding)) return;
            tab.textEncoding = encoding;
            tab.dirtyHold = true;
            tab.modified = true;
            act.updateTabsList();
            act.persistSession();
            UnifiedEditorFragment f = act.getFragment();
            if (f != null) f.refreshStatusStrip();
            act.feedback( act.getString(R.string.encoding_set_to, encoding.displayName()));
            return;
        }
        if (tab.file == null && tab.fileUri == null) {
            act.feedback( R.string.editor_no_file);
            return;
        }
        Runnable action = () -> reloadWithEncoding(act, tab, encoding);
        if (tab.modified) {
            TextEditorActivity.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(act)
                    .setTitle(R.string.reload_with_charset)
                    .setMessage(R.string.editor_encoding_reload_warning)
                    .setPositiveButton(android.R.string.ok, (dialog, which) -> action.run())
                    .setNegativeButton(android.R.string.cancel, null)));
        } else action.run();
    }

    private static void reloadWithEncoding(TextEditorActivity act, TextEditorActivity.EditorTab tab, TextFileEncoding encoding) {
        if (!act.tabs.contains(tab) || tab.loading || tab.tailLoading || tab.tailIncomplete) return;
        TextFileEncoding previous = tab.textEncoding;
        tab.loading = true;
        int token = ++tab.loadToken;
        ProgressManager progress = new ProgressManager(act, true)
                .setOperation(R.string.reload_file)
                .setText(act.getString(R.string.loading))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            Content loadedText = null;
            try {
                loadedText = ensureReadableFile(act, tab) ? readTabText(act, tab, token, encoding) : null;
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
            final Content text = loadedText;
            AppExecutors.runOnUiIfAlive(act, () -> {
                if (progress.isCancelling()) {
                    if (tab.loadToken == token && act.tabs.contains(tab)) {
                        tab.loading = false;
                        tab.textEncoding = previous;
                    }
                    return;
                }
                if (tab.loadToken != token || !act.tabs.contains(tab)) return;
                tab.loading = false;
                if (text == null) {
                    tab.textEncoding = previous;
                    act.feedback( R.string.editor_encoding_reload_failed);
                    return;
                }
                tab.modified = false;
                tab.dirtyHold = false;
                tab.readEncoding = encoding;
                applyLoadedText(act, tab, text, token);
                act.persistSession();
                act.feedback( act.getString(R.string.encoding_set_to, tab.textEncoding.displayName()));
            });
        });
        progress.bindFuture(future);
    }
}