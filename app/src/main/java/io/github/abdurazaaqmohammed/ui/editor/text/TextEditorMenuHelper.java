package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.net.Uri;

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
                    AppExecutors.runOnUiIfAlive(host, () -> host.offerLargeFileWarning(tab, token));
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
