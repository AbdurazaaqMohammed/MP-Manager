package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.editor.hex.HexEditorActivity;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.text.FileSize;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.rosemoe.sora.text.Content;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Same-package helpers extracted from {@link TextEditorActivity}. */
final class TextEditorMenuHelper {

    private TextEditorMenuHelper() {
    }

    private static void offerLargeFileWarning(final TextEditorActivity host,
                                              final TextEditorActivity.EditorTab tab,
                                              final int token) {
        if (host.isFinishing() || host.isDestroyed() || tab.loadToken != token || !host.tabs.contains(tab)) return;
        String path = tab.file != null ? tab.file.getAbsolutePath() : null;
        String message = host.getString(R.string.editor_large_file_warning,
                FileSize.getHumanReadableFileSize(tab.fileSize));
        boolean canOpenPaged = path != null && tab.zipFilePath == null && !tab.axml && !tab.abx;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(host)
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
                Intent i = new Intent(host, PagedTextEditorActivity.class)
                        .putExtra("path", path);
                if (tab.rootOriginalPath != null) {
                    i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                }
                host.startActivity(i);
                if (host.tabs.size() == 1) host.finish();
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
                loadTabContent(host, tab);
            });
            body.addView(textBtn, nextLp);

            LinearLayout.LayoutParams hexLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hexLp.topMargin = gap;
            MaterialButton hexBtn = UiButtons.create(ctx, R.string.hex_editor, UiButtons.Variant.OUTLINED);
            AppFont.applyTo(hexBtn);
            hexBtn.setOnClickListener(v -> {
                if (dialogRef[0] != null) dialogRef[0].dismiss();
                Intent i = new Intent(host, HexEditorActivity.class)
                        .putExtra("path", path);
                if (tab.rootOriginalPath != null) {
                    i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                }
                host.startActivity(i);
            });
            body.addView(hexBtn, hexLp);

            builder.setView(KeyboardUtil.boundedScroll(ctx, body, 0.85f));
        } else {
            builder.setMessage(message)
                    .setPositiveButton(R.string.editor_open_text_anyway, (d, w) -> {
                        tab.allowLargeText = true;
                        tab.loading = false;
                        loadTabContent(host, tab);
                    });
            if (path != null) {
                builder.setNeutralButton(R.string.hex_editor, (d, w) -> {
                    Intent i = new Intent(host, HexEditorActivity.class)
                            .putExtra("path", path);
                    if (tab.rootOriginalPath != null) {
                        i.putExtra("rootOriginalPath", tab.rootOriginalPath);
                    }
                    if (tab.zipFilePath != null) i.putExtra("zf", tab.zipFilePath);
                    if (tab.zipEntryPath != null) i.putExtra("zipEntryPath", tab.zipEntryPath);
                    host.startActivity(i);
                });
            }
        }

        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        dialogRef[0] = dialog;
        dialog.setOnDismissListener(d -> { if (tab.loadToken == token) tab.loading = false; });
        TextEditorActivity.applyDialogChrome(dialog);
    }

    static void loadTabContent(final TextEditorActivity host, final TextEditorActivity.EditorTab tab) {
        if (tab == null) return;
        tab.loading = true;
        tab.loadFailed = false;
        final int token = ++tab.loadToken;
        AppExecutors.io().execute(() -> {
            try {
                if (tab.pendingDecoded == null && (tab.file != null || tab.fileUri != null
                        || tab.rootOriginalPath != null) && !host.ensureReadableFile(tab)) {
                    host.markLoadFailed(tab, null, token);
                    return;
                }
                tab.fileSize = host.tabSize(tab);
                if (!tab.allowLargeText && tab.fileSize > TextEditorActivity.MAX_TEXT_OPEN_BYTES) {
                    AppExecutors.runOnUiIfAlive(host, () -> offerLargeFileWarning(host, tab, token));
                    return;
                }
                if (!tab.preserveReadOnlyOnRestore) {
                    tab.readOnly = tab.fileSize > 2L * 1024 * 1024;
                }
                tab.lightweight = tab.fileSize > 512L * 1024;
                if (tab.pendingDecoded != null) {
                    host.applyLoadedText(tab, tab.pendingDecoded, token);
                    return;
                }
                File cacheCandidate = tab.file != null
                        ? new File(host.getCacheDir(), tab.file.getPath().replace(File.separator, ".")) : null;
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
                    final Content fileText = host.readTabText(tab, token);
                    if (fileText == null) {
                        host.markLoadFailed(tab, null, token);
                        return;
                    }
                    AppExecutors.runOnUiIfAlive(host, () -> {
                        if (tab.loadToken != token) return;
                        TextEditorActivity.applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(host).setMessage(R.string.rest_chang).setTitle(R.string.unsaved_changes_found)
                                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                                    try {
                                        FileUtils.copyFile(cachedFile, tab.file);
                                    } catch (Exception e) {
                                        new ErrorUtil(host).showError(e);
                                    }
                                    AppExecutors.io().execute(() -> {
                                        Content text = host.readTabText(tab, token);
                                        if (text == null) host.markLoadFailed(tab, null, token);
                                        else host.applyLoadedText(tab, text, token);
                                    });
                                })
                                .setNegativeButton(android.R.string.cancel, (dialog, which) -> host.applyLoadedText(tab, fileText, token))));
                    });
                } else {
                    TextProgressiveLoader.ReadHeadResult headRes =
                            TextProgressiveLoader.readTabHead(host, tab, token, tab.readEncoding);
                    if (headRes == null) {
                        host.markLoadFailed(tab, null, token);
                        return;
                    }
                    // An empty read of a file the backend says is non-empty means
                    // the staged copy was stale or truncated. Take a fresh one.
                    if (headRes.head.length() == 0 && !headRes.hasMore
                            && tab.rootOriginalPath != null && host.originalSize(tab) > 0) {
                        boolean restaged = host.restage(tab);
                        if (restaged) {
                            TextProgressiveLoader.ReadHeadResult retry =
                                    TextProgressiveLoader.readTabHead(host, tab, token, tab.readEncoding);
                            if (retry != null) headRes = retry;
                        }
                    }
                    host.applyLoadedText(tab, headRes.head, token, headRes.hasMore ? headRes : null);
                }
            } catch (Throwable t) {
                host.markLoadFailed(tab, t, token);
            }
        });
    }

    /**
     * Opens the other text files in the same folder as silent tabs in the
     * left file list, so switching between e.g. a.md / b.txt / c.ini / d.json
     * is one tap. Runs once per folder per activity; elevated (root/Shizuku)
     * siblings are added as lazy root tabs and staged only when selected.
     */
    static void maybeAutoOpenSiblings(final TextEditorActivity host, final TextEditorActivity.EditorTab source) {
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
                if (PrivilegeManager.Staging.isStagingFile(host, source.file)) return;
            } catch (Exception ignored) {
                return;
            }
            logicalFile = source.file;
        }
        File parent = logicalFile.getParentFile();
        if (parent == null) return;
        String folderKey = (elevated ? "elevated:" : "plain:") + parent.getAbsolutePath();
        if (!host.siblingScannedFolders.add(folderKey)) return;

        final boolean isElevated = elevated;
        final String parentPath = parent.getAbsolutePath();
        final String sourceName = logicalFile.getName();
        final android.content.Context appCtx = host.getApplicationContext();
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
                    if (!regular || length > TextEditorActivity.MAX_TEXT_OPEN_BYTES) continue;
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
            AppExecutors.runOnUiIfAlive(host, () -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                int added = 0;
                for (TextEditorActivity.EditorTab t : siblings) {
                    // Re-check on the UI thread: a sibling may have been opened
                    // (or auto-added) while the scan was running.
                    if (t.rootOriginalPath != null) {
                        if (host.findExistingRootTab(t.rootOriginalPath) != null) continue;
                    } else if (host.findExistingTab(t.file, t.fileUri) != null) {
                        continue;
                    }
                    host.tabs.add(t);
                    added++;
                }
                if (added > 0) {
                    host.updateTabsList();
                    host.persistSession();
                }
            });
        });
    }
}
