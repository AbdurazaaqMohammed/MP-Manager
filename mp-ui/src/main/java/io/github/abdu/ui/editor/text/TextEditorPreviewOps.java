package io.github.abdu.ui.editor.text;

import android.view.View;

import androidx.annotation.Nullable;

import java.io.File;

import io.github.abdu.ui.editor.core.UnifiedEditorFragment;
import io.github.abdu.ui.webpreview.integration.GlobalEditorPreviewHelper;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.MPManager.R;

/** Web preview button and launch flow extracted from TextEditorActivity. */
final class TextEditorPreviewOps {

    private TextEditorPreviewOps() {}

    static String resolveTabEffectiveName(@Nullable TextEditorActivity.EditorTab tab) {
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

    static CharSequence resolveTabSample(@Nullable TextEditorActivity.EditorTab tab) {
        if (tab == null) return null;
        if (tab.document != null) return tab.document;
        return tab.content;
    }

    static void updateWebPreviewButtonVisibility(TextEditorActivity act) {
        if (act.btnWebPreview == null) return;
        final int token = ++act.previewCheckToken;
        final TextEditorActivity.EditorTab tab = act.getCurrentTab();
        if (tab == null) {
            act.btnWebPreview.setVisibility(View.GONE);
            return;
        }
        final String effectiveName = resolveTabEffectiveName(tab);
        if (!GlobalEditorPreviewHelper.isHtmlTabNameCandidate(
                effectiveName, tab.axml, tab.abx, tab.loadFailed)) {
            act.btnWebPreview.setVisibility(View.GONE);
            return;
        }
        final boolean hasUriFallback = tab.fileUri != null;
        final boolean loaded = tab.loaded;
        final CharSequence sample = loaded ? resolveTabSample(tab) : null;
        if (loaded && GlobalEditorPreviewHelper.containsBinaryNullByte(sample)) {
            act.btnWebPreview.setVisibility(View.GONE);
            return;
        }
        final File targetFile = tab.file;
        if (targetFile == null) {
            act.btnWebPreview.setVisibility(loaded && hasUriFallback ? View.VISIBLE : View.GONE);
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
            act.runOnUiThread(() -> {
                if (act.isFinishing() || act.isDestroyed() || act.btnWebPreview == null) return;
                if (act.previewCheckToken != token || act.getCurrentTab() != tab) return;
                act.btnWebPreview.setVisibility(eligible ? View.VISIBLE : View.GONE);
            });
        });
    }

    static void previewCurrentHtmlTab(TextEditorActivity act) {
        TextEditorActivity.EditorTab tab = act.getCurrentTab();
        if (tab == null) return;
        String effectiveName = resolveTabEffectiveName(tab);
        if (!GlobalEditorPreviewHelper.isHtmlTabNameCandidate(
                effectiveName, tab.axml, tab.abx, tab.loadFailed)) {
            updateWebPreviewButtonVisibility(act);
            return;
        }
        if (tab.modified && !tab.readOnly && (tab.file != null || tab.fileUri != null)) {
            TextEditorSaveOps.saveFile(act, () -> {
                if (act.isFinishing() || act.isDestroyed()) return;
                if (tab.zipFilePath != null && !tab.zipFilePath.isEmpty()
                        && tab.file != null && tab.file.isFile()
                        && new File(tab.zipFilePath).isFile()) {
                    tab.pendingArchiveUpdate = true;
                    act.persistSession();
                }
                launchWebPreviewForTab(act, tab);
            });
        } else {
            launchWebPreviewForTab(act, tab);
        }
    }

    static void launchWebPreviewForTab(TextEditorActivity act, TextEditorActivity.EditorTab tab) {
        if (tab == null || act.isFinishing() || act.isDestroyed()) return;
        final String effectiveName = resolveTabEffectiveName(tab);
        UnifiedEditorFragment f = act.getFragment();
        final String bufferText = (f != null && f.getEditor() != null && act.getCurrentTab() == tab)
                ? f.getEditor().getText().toString()
                : act.tabText(tab);
        final File targetFile = tab.file;
        final String zipFile = tab.zipFilePath;
        final String zipEntry = tab.zipEntryPath;
        final boolean archiveEdited = tab.pendingArchiveUpdate || tab.modified;

        AppExecutors.io().execute(() -> {
            GlobalEditorPreviewHelper.PreviewLaunchSpec spec =
                    GlobalEditorPreviewHelper.resolveLaunchSpec(
                            act,
                            targetFile,
                            effectiveName,
                            zipFile,
                            zipEntry,
                            archiveEdited,
                            bufferText);
            act.runOnUiThread(() -> {
                if (act.isFinishing() || act.isDestroyed()) return;
                if (spec == null) {
                    updateWebPreviewButtonVisibility(act);
                    act.feedback( act.getString(R.string.cannot_open_item));
                    return;
                }
                GlobalEditorPreviewHelper.launchPreview(act, spec);
            });
        });
    }
}