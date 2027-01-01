package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.ui.webpreview.integration.GlobalEditorPreviewHelper;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import android.view.View;

import java.io.File;

/** Web-preview helpers extracted from {@link TextEditorActivity}. */
final class TextWebPreviewOps {

    private TextWebPreviewOps() {
    }

    static String resolveTabEffectiveName(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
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

    static CharSequence resolveTabSample(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        if (tab == null) return null;
        if (tab.document != null) return tab.document;
        return tab.content;
    }

    static void updateWebPreviewButtonVisibility(TextEditorActivity host) {
        if (host.btnWebPreview == null) return;
        final int token = ++host.previewCheckToken;
        final TextEditorActivity.EditorTab tab = host.getCurrentTab();
        if (tab == null) {
            host.btnWebPreview.setVisibility(View.GONE);
            return;
        }
        final String effectiveName = resolveTabEffectiveName(host, tab);
        if (!GlobalEditorPreviewHelper.isHtmlTabNameCandidate(
                effectiveName, tab.axml, tab.abx, tab.loadFailed)) {
            host.btnWebPreview.setVisibility(View.GONE);
            return;
        }
        final boolean hasUriFallback = tab.fileUri != null;
        final boolean loaded = tab.loaded;
        final CharSequence sample = loaded ? resolveTabSample(host, tab) : null;
        if (loaded && GlobalEditorPreviewHelper.containsBinaryNullByte(sample)) {
            host.btnWebPreview.setVisibility(View.GONE);
            return;
        }
        final File targetFile = tab.file;
        if (targetFile == null) {
            host.btnWebPreview.setVisibility(loaded && hasUriFallback ? View.VISIBLE : View.GONE);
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
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed() || host.btnWebPreview == null) return;
                if (host.previewCheckToken != token || host.getCurrentTab() != tab) return;
                host.btnWebPreview.setVisibility(eligible ? View.VISIBLE : View.GONE);
            });
        });
    }

    static void previewCurrentHtmlTab(TextEditorActivity host) {
        TextEditorActivity.EditorTab tab = host.getCurrentTab();
        if (tab == null) return;
        String effectiveName = resolveTabEffectiveName(host, tab);
        if (!GlobalEditorPreviewHelper.isHtmlTabNameCandidate(
                effectiveName, tab.axml, tab.abx, tab.loadFailed)) {
            updateWebPreviewButtonVisibility(host);
            return;
        }
        if (tab.modified && !tab.readOnly && (tab.file != null || tab.fileUri != null)) {
            host.saveFile(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                if (tab.zipFilePath != null && !tab.zipFilePath.isEmpty()
                        && tab.file != null && tab.file.isFile()
                        && new File(tab.zipFilePath).isFile()) {
                    tab.pendingArchiveUpdate = true;
                    host.persistSession();
                }
                launchWebPreviewForTab(host, tab);
            });
        } else {
            launchWebPreviewForTab(host, tab);
        }
    }

    static void launchWebPreviewForTab(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        if (tab == null || host.isFinishing() || host.isDestroyed()) return;
        final String effectiveName = resolveTabEffectiveName(host, tab);
        UnifiedEditorFragment f = host.getFragment();
        final String bufferText = (f != null && f.getEditor() != null && host.getCurrentTab() == tab)
                ? f.getEditor().getText().toString()
                : host.tabText(tab);
        final File targetFile = tab.file;
        final String zipFile = tab.zipFilePath;
        final String zipEntry = tab.zipEntryPath;
        final boolean archiveEdited = tab.pendingArchiveUpdate || tab.modified;

        AppExecutors.io().execute(() -> {
            GlobalEditorPreviewHelper.PreviewLaunchSpec spec =
                    GlobalEditorPreviewHelper.resolveLaunchSpec(
                            host,
                            targetFile,
                            effectiveName,
                            zipFile,
                            zipEntry,
                            archiveEdited,
                            bufferText);
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                if (spec == null) {
                    updateWebPreviewButtonVisibility(host);
                    host.feedback(host.getString(io.github.abdurazaaqmohammed.MPManager.R.string.cannot_open_item));
                    return;
                }
                GlobalEditorPreviewHelper.launchPreview(host, spec);
            });
        });
    }
}
