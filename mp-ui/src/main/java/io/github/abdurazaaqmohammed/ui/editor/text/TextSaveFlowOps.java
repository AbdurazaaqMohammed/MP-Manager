package io.github.abdurazaaqmohammed.ui.editor.text;

import io.github.abdurazaaqmohammed.MPManager.R;


import androidx.annotation.Nullable;






import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/** Save flow helpers extracted from {@link TextEditorActivity}. */
final class TextSaveFlowOps {

    private TextSaveFlowOps() {
    }

    static void feedback(TextEditorActivity host, CharSequence message) {
        if (host.isFinishing() || host.isDestroyed()) return;
        MpFeedback.show(host, message, host.findViewById(R.id.bottomBar));
    }

    static void feedback(TextEditorActivity host, @androidx.annotation.StringRes int resId) {
        feedback(host, host.getString(resId));
    }

    static void offerLargeFileWarning(TextEditorActivity host, TextEditorActivity.EditorTab tab, int token) {
        TextTabReader.offerLargeFileWarning(host, tab, token);
    }

    static boolean ensureReadableFile(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        return TextTabReader.ensureReadableFile(host, tab);
    }

    static boolean restage(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        return TextTabReader.restage(host, tab);
    }

    static void markLoadFailed(TextEditorActivity host, TextEditorActivity.EditorTab tab, Throwable error, int token) {
        TextTabReader.markLoadFailed(host, tab, error, token);
    }

    static void applyLoadedText(TextEditorActivity host, TextEditorActivity.EditorTab tab, CharSequence text, int token) {
        TextTabReader.applyLoadedText(host, tab, text, token);
    }

    static void applyLoadedText(TextEditorActivity host, TextEditorActivity.EditorTab tab, CharSequence text, int token,
                         @Nullable TextProgressiveLoader.ReadHeadResult tailSpec) {
        TextTabReader.applyLoadedText(host, tab, text, token, tailSpec);
    }

    static void saveTabText(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text) {
        saveTabText(host, tab, text, null);
    }

    static void saveTabText(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, Runnable onDone) {
        TextSaveController.saveTabText(host, tab, text, onDone);
    }

    static boolean guardTabWrite(TextEditorActivity host, TextEditorActivity.EditorTab tab, Runnable onProceed) {
        return TextSaveController.guardTabWrite(host, tab, onProceed);
    }

    static void pickSaveCopyDir(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text) {
        TextSaveCopyDialog.pickSaveCopyDir(host, tab, text);
    }

    static void pickSaveCopyDir(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, boolean isExportCopy) {
        TextSaveCopyDialog.pickSaveCopyDir(host, tab, text, isExportCopy);
    }

    static void pickSaveCopyDir(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, boolean isExportCopy, boolean plainXml) {
        TextSaveCopyDialog.pickSaveCopyDir(host, tab, text, isExportCopy, plainXml);
    }

    static void pickSaveCopyDir(TextEditorActivity host, TextEditorActivity.EditorTab tab, String text, boolean isExportCopy,
                                 boolean plainXml, boolean compiledAxml) {
        TextSaveCopyDialog.pickSaveCopyDir(host, tab, text, isExportCopy, plainXml, compiledAxml);
    }

    static void saveFile(TextEditorActivity host) {
        TextSaveController.saveFile(host);
    }

    static void saveButtonFlow(TextEditorActivity host) {
        TextSaveController.saveButtonFlow(host);
    }

    static void finishWithArchiveResult(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        TextSaveController.finishWithArchiveResult(host, tab);
    }

    static void saveFile(TextEditorActivity host, Runnable onDone) {
        TextSaveController.saveFile(host, onDone);
    }

    static String tabText(TextEditorActivity host, TextEditorActivity.EditorTab tab) {
        return TextSaveController.tabText(tab);
    }

    static void updateWebPreviewButtonVisibility(TextEditorActivity host) {
        TextWebPreviewOps.updateWebPreviewButtonVisibility(host);
    }
}