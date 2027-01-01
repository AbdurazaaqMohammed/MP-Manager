package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.EditorMergeDecisionRules;
import io.github.abdurazaaqmohammed.domain.editor.FileMenuRules;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.feature.editor.JsonEditorModePolicy;
import io.github.abdurazaaqmohammed.feature.editor.XmlEditorModePolicy;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.TranslationModeActivity;
import io.github.abdurazaaqmohammed.ui.editor.markdown.MarkdownPreviewActivity;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.text.MarkdownHtmlRenderer;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;

/** File menu cluster extracted from UnifiedEditorFragment (W-13 pass 3). */
final class UnifiedEditorFileMenuOps {

    private UnifiedEditorFileMenuOps() {
    }

    static final int FILE_MENU_FILE = 0;
    static final int FILE_MENU_SEARCH = 1;
    static final int FILE_MENU_SYNTAX = 2;
    static final int FILE_MENU_TRANSLATE_JSON = 3;
    static final int FILE_MENU_PREV_POS = 4;
    static final int FILE_MENU_NEXT_POS = 5;
    static final int FILE_MENU_JUMP_LINE = 6;
    static final int FILE_MENU_LINE_START = 7;
    static final int FILE_MENU_LINE_END = 8;
    static final int FILE_MENU_WORD_WRAP = 9;
    static final int FILE_MENU_READ_ONLY = 10;
    static final int FILE_MENU_SMALI_JAVA = 11;
    static final int FILE_MENU_INSTRUCTIONS = 12;
    static final int FILE_MENU_METHODS = 13;
    static final int FILE_MENU_PREFS = 14;
    static final int FILE_MENU_CLOSE = 15;
    static final int FILE_MENU_PREVIEW_MARKDOWN = 16;

    static void showFileMenu(UnifiedEditorFragment fragment, View anchor) {
        PopupMenus.show(anchor, menu -> {
            menu.add(0, FILE_MENU_FILE, 0, R.string.file).setIcon(R.drawable.baseline_insert_drive_file_24);
            menu.add(0, FILE_MENU_SEARCH, 0, R.string.search).setIcon(R.drawable.baseline_search_24);
            if (isMarkdownEditorMode(fragment)) {
                menu.add(0, FILE_MENU_PREVIEW_MARKDOWN, 0, R.string.markdown_preview).setIcon(R.drawable.language_24px);
            }
            menu.add(0, FILE_MENU_SYNTAX, 0, R.string.syntax).setIcon(R.drawable.baseline_text_snippet_24);
            if (isJsonEditorMode(fragment) || isXmlEditorMode(fragment)) {
                menu.add(0, FILE_MENU_TRANSLATE_JSON, 0, R.string.translation_mode).setIcon(R.drawable.ic_translate_mt);
            }
            menu.add(0, FILE_MENU_PREV_POS, 0, R.string.previous_position)
                    .setIcon(R.drawable.keyboard_double_arrow_left_24px)
                    .setEnabled(fragment.canGoBack());
            menu.add(0, FILE_MENU_NEXT_POS, 0, R.string.next_position)
                    .setIcon(R.drawable.keyboard_double_arrow_right_24px)
                    .setEnabled(fragment.canGoForward());
            menu.add(0, FILE_MENU_JUMP_LINE, 0, R.string.jump_to_line).setIcon(R.drawable.jump_to_element_24px);
            menu.add(0, FILE_MENU_LINE_START, 0, R.string.start_of_line).setIcon(R.drawable.text_select_jump_to_beginning_24px);
            menu.add(0, FILE_MENU_LINE_END, 0, R.string.end_of_line).setIcon(R.drawable.text_select_jump_to_end_24px);
            menu.add(0, FILE_MENU_WORD_WRAP, 0, R.string.word_wrap)
                    .setIcon(R.drawable.wrap_text_24px)
                    .setCheckable(true)
                    .setChecked(fragment.editor.isWordwrap());
            if (FileMenuRules.defaultInstance.showsReadOnlyToggle(fragment.type, UnifiedEditorFragment.TYPE_JAVA)) {
                menu.add(0, FILE_MENU_READ_ONLY, 0,
                        fragment.largeFileMode && !fragment.editor.isEditable() ? R.string.editor_enable_editing : R.string.read_only)
                        .setIcon(R.drawable.edit_off_24px)
                        .setCheckable(true)
                        .setChecked(!fragment.editor.isEditable());
            }
            if (fragment.isSmali) {
                menu.add(0, FILE_MENU_SMALI_JAVA, 0, R.string.smali_to_java).setIcon(R.drawable.ic_java_mt);
                menu.add(0, FILE_MENU_INSTRUCTIONS, 0, R.string.instructions_query).setIcon(R.drawable.ic_instruction_query_mt);
                menu.add(0, FILE_MENU_METHODS, 0, R.string.method_field_list).setIcon(R.drawable.ic_navigation);
            }
            menu.add(0, FILE_MENU_PREFS, 0, R.string.preferences).setIcon(R.drawable.baseline_settings_24);
            menu.add(0, FILE_MENU_CLOSE, 0, R.string.close_file).setIcon(R.drawable.baseline_exit_to_app_24);
        }, clicked -> {
            switch (clicked.getItemId()) {
                case FILE_MENU_FILE -> showSubFileMenu(fragment, anchor);
                case FILE_MENU_SEARCH -> fragment.searchPanel.setVisibility(View.VISIBLE);
                case FILE_MENU_PREVIEW_MARKDOWN -> openMarkdownPreview(fragment);
                case FILE_MENU_SYNTAX -> fragment.showSyntaxDialog();
                case FILE_MENU_TRANSLATE_JSON -> openJsonTranslationMode(fragment);
                case FILE_MENU_PREV_POS -> UnifiedEditorNavigationOps.navigateHistory(fragment, false);
                case FILE_MENU_NEXT_POS -> UnifiedEditorNavigationOps.navigateHistory(fragment, true);
                case FILE_MENU_JUMP_LINE -> fragment.showJumpToLineDialog();
                case FILE_MENU_LINE_START -> {
                    Cursor c = fragment.editor.getCursor();
                    UnifiedEditorNavigationOps.recordPosition(fragment, c.getLeftLine(), c.getLeftColumn());
                    fragment.editor.setSelection(c.getLeftLine(), 0);
                }
                case FILE_MENU_LINE_END -> {
                    Cursor c2 = fragment.editor.getCursor();
                    UnifiedEditorNavigationOps.recordPosition(fragment, c2.getLeftLine(), c2.getLeftColumn());
                    fragment.editor.setSelection(c2.getLeftLine(), fragment.editor.getText().getColumnCount(c2.getLeftLine()));
                }
                case FILE_MENU_WORD_WRAP -> {
                    boolean antiWordBreak = fragment.editorPrefs == null
                            || fragment.editorPrefs.getBoolean("pref_wrap_without_splitting_words", true);
                    boolean ww = !fragment.editor.isWordwrap();
                    fragment.sessionWordWrapOverride = ww;
                    fragment.lastObservedPrefWordWrap = ww;
                    fragment.editor.setWordwrap(ww, antiWordBreak, true);
                    UiStorePort.Store prefs = UiPortsPrefs.uiStore().open("editor_prefs");
                    prefs.edit()
                            .putBoolean("wrap_text", ww)
                            .putBoolean("pref_word_wrap", ww)
                            .apply();
                    fragment.editorPrefs = prefs;
                }
                case FILE_MENU_READ_ONLY -> {
                    if (!fragment.editor.isEditable()
                            && fragment.getActivity() instanceof TextEditorActivity textActivity
                            && textActivity.isCurrentTabTailPending()) {
                        MpFeedback.show(fragment.requireContext(), fragment.getString(
                                textActivity.isCurrentTabTailIncomplete()
                                        ? R.string.cannot_open_item : R.string.loading), null);
                    } else if (fragment.largeFileMode && !fragment.editor.isEditable()) {
                        AlertDialog dialog = DialogUtil.showHorizontal(BaseDialog.builder(fragment.requireContext())
                                .setTitle(R.string.editor_enable_editing)
                                .setMessage(R.string.editor_enable_large_editing_warning)
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(android.R.string.ok, (d, w) -> {
                                    fragment.editor.setEditable(true);
                                    if (fragment.getActivity() instanceof DexEditorActivity dexActivity) {
                                        dexActivity.syncCurrentTabReadOnly(false);
                                    }
                                }));
                    } else {
                        boolean newEditable = !fragment.editor.isEditable();
                        fragment.editor.setEditable(newEditable);
                        if (fragment.getActivity() instanceof DexEditorActivity dexActivity) {
                            dexActivity.syncCurrentTabReadOnly(!newEditable);
                        }
                    }
                }
                case FILE_MENU_SMALI_JAVA -> UnifiedEditorSmaliNavOps.smali2java(fragment);
                case FILE_MENU_INSTRUCTIONS -> UnifiedEditorSmaliNavOps.showInstructionsQuery(fragment);
                case FILE_MENU_METHODS -> fragment.showMethodFieldList();
                case FILE_MENU_PREFS -> {
                    if (fragment.callback != null) {
                        fragment.callback.onPreferencesRequested();
                    } else {
                        Activity act = fragment.getActivity();
                        if (act != null) {
                            Intent settingsIntent = new Intent(act, EditorSettingsActivity.class);
                            if (fragment.isSmali) settingsIntent.putExtra("from_dex", true);
                            act.startActivity(settingsIntent);
                        }
                    }
                }
                case FILE_MENU_CLOSE -> {
                    if (fragment.callback != null) fragment.callback.onCloseRequested();
                    else if (fragment.getActivity() instanceof DexEditorActivity dexActivity) dexActivity.closeCurrentTab();
                }
            }
            return true;
        });
    }

    static boolean isMarkdownEditorMode(UnifiedEditorFragment fragment) {
        if (fragment.isSmali || fragment.axml) return false;
        if ("text.html.markdown".equals(fragment.syntaxPolicy.requestedScope())) return true;
        return MarkdownHtmlRenderer.isMarkdownName(fragment.fileName)
                || MarkdownHtmlRenderer.isMarkdownName(fragment.title);
    }

    static void openMarkdownPreview(UnifiedEditorFragment fragment) {
        Context ctx = fragment.getContext();
        if (ctx == null || fragment.editor == null) return;
        final String text = fragment.editor.getText().toString();
        final String displayTitle = FileMenuRules.defaultInstance.resolveViewTitle(fragment.fileName, fragment.title);
        String origPath = null;
        String baseDir = null;
        Activity host = fragment.getActivity();
        if (host instanceof TextEditorActivity tea) {
            String rootOrig = tea.getCurrentTabRootOriginalPath();
            java.io.File tabFile = tea.getCurrentTabFile();
            if (rootOrig != null && !rootOrig.isEmpty()) {
                origPath = rootOrig;
                java.io.File parent = new java.io.File(rootOrig).getParentFile();
                if (parent != null) baseDir = parent.getAbsolutePath();
            } else if (tabFile != null) {
                origPath = tabFile.getAbsolutePath();
                java.io.File parent = tabFile.getParentFile();
                if (parent != null) baseDir = parent.getAbsolutePath();
            }
        }
        final String finalOrigPath = origPath;
        final String finalBaseDir = baseDir;
        final Context appCtx = ctx.getApplicationContext();
        AppExecutors.io().execute(() -> {
            try {
                java.io.File staged = new java.io.File(appCtx.getCacheDir(),
                        "md_preview_" + System.currentTimeMillis() + ".md");
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(staged)) {
                    fos.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                Activity act = fragment.getActivity();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    AppExecutors.runOnUiIfAlive(act, () -> {
                        Intent intent = new Intent(act, MarkdownPreviewActivity.class)
                                .putExtra(MarkdownPreviewActivity.EXTRA_PATH, staged.getAbsolutePath())
                                .putExtra(MarkdownPreviewActivity.EXTRA_NAME, displayTitle)
                                .putExtra(MarkdownPreviewActivity.EXTRA_FROM_EDITOR, true)
                                .putExtra(MarkdownPreviewActivity.EXTRA_DELETE_TEMP_ON_DESTROY, true);
                        if (finalOrigPath != null) {
                            intent.putExtra(MarkdownPreviewActivity.EXTRA_ORIGINAL_PATH, finalOrigPath);
                        }
                        if (finalBaseDir != null) {
                            intent.putExtra(MarkdownPreviewActivity.EXTRA_BASE_DIR, finalBaseDir);
                        }
                        act.startActivity(intent);
                    });
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    staged.delete();
                }
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Failed launching Markdown preview", e);
                Activity act = fragment.getActivity();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    AppExecutors.runOnUiIfAlive(act, () ->
                            MpFeedback.show(act, String.valueOf(e.getMessage()), null));
                }
            }
        });
    }

    static boolean isJsonEditorMode(UnifiedEditorFragment fragment) {
        // Content sniffing keeps the entry available when highlighting fell
        // back to plain text (large/single-line JSON) or the file has no
        // .json name (content-provider ids). Only the head is read.
        CharSequence head = fragment.editor != null ? fragment.editor.getText() : null;
        return JsonEditorModePolicy.isJson(fragment.isSmali, fragment.axml, fragment.syntaxPolicy.requestedScope(),
                fragment.fileName, fragment.title, head);
    }

    static boolean isXmlEditorMode(UnifiedEditorFragment fragment) {
        CharSequence head = fragment.editor != null ? fragment.editor.getText() : null;
        return XmlEditorModePolicy.isTranslatableXml(fragment.isSmali, fragment.axml, fragment.syntaxPolicy.requestedScope(),
                fragment.fileName, fragment.title, head);
    }

    static void openJsonTranslationMode(UnifiedEditorFragment fragment) {
        Context ctx = fragment.getContext();
        if (ctx == null || fragment.editor == null) return;
        final EditorMergeDecisionRules rules = EditorMergeDecisionRules.defaultInstance;
        final boolean xmlMode = rules.isXmlTranslationMode(isJsonEditorMode(fragment), isXmlEditorMode(fragment));
        final String text = fragment.editor.getText().toString();
        final String displayTitle = rules.translationDisplayTitle(xmlMode, fragment.fileName, fragment.title);
        final Context appCtx = ctx.getApplicationContext();
        AppExecutors.io().execute(() -> {
            try {
                java.io.File staged = new java.io.File(appCtx.getCacheDir(),
                        rules.translationStagingFileName(xmlMode, System.currentTimeMillis()));
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(staged)) {
                    fos.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                Activity act = fragment.getActivity();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    AppExecutors.runOnUiIfAlive(act, () -> {
                        fragment.pendingJsonTranslationFile = staged;
                        Intent intent = new Intent(act, TranslationModeActivity.class);
                        intent.putExtra(TranslationModeActivity.EXTRA_JSON_FILE, staged.getAbsolutePath());
                        intent.putExtra(TranslationModeActivity.EXTRA_JSON_TITLE, displayTitle);
                        fragment.jsonTranslationLauncher.launch(intent);
                    });
                } else {
                    staged.delete();
                }
            } catch (Exception e) {
                Log.e("UnifiedEditor", "Failed launching JSON translation mode", e);
                Activity act = fragment.getActivity();
                if (act != null && !act.isFinishing() && !act.isDestroyed()) {
                    AppExecutors.runOnUiIfAlive(act, () ->
                            MpFeedback.show(act, String.valueOf(e.getMessage()), null));
                }
            }
        });
    }

    static String readUtf8File(@NonNull java.io.File file) throws Exception {
        try (java.io.FileInputStream fis = new java.io.FileInputStream(file);
             java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream(
                     (int) Math.max(256, file.length()))) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) baos.write(buf, 0, n);
            return new String(baos.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    static void showSubFileMenu(UnifiedEditorFragment fragment, View anchor) {
        final int subReload = 0;
        final int subReloadCharset = 1;
        final int subSetEncoding = 2;
        final int subLinebreak = 3;
        final int subStats = 4;
        final int subAxml = 5;

        // Main builds the menu from parallel label/icon lists so item ids stay
        // stable even when encoding-aware entries are hidden.
        List<String> opts = new ArrayList<>();
        List<Integer> icns = new ArrayList<>();
        opts.add(fragment.getString(R.string.reload_file)); icns.add(R.drawable.baseline_refresh_24);
        opts.add(fragment.getString(R.string.reload_with_charset)); icns.add(R.drawable.baseline_refresh_24);
        opts.add(fragment.getString(R.string.set_encoding)); icns.add(R.drawable.baseline_settings_24);
        opts.add(fragment.getString(R.string.set_linebreak_type)); icns.add(R.drawable.baseline_swap_horiz_24);
        opts.add(fragment.getString(R.string.stats)); icns.add(R.drawable.baseline_info_24);
        boolean canReload = fragment.callback == null
                ? fragment.getActivity() instanceof DexEditorActivity
                : fragment.callback.supportsReload();
        if (fragment.callback != null && fragment.callback.supportsAxmlMode()) {
            opts.add(fragment.callback.isAxmlMode()
                    ? fragment.getString(R.string.save_as_plain_xml) : fragment.getString(R.string.save_as_axml));
            icns.add(R.drawable.baseline_text_snippet_24);
        }
        PopupMenus.show(anchor, menu -> {
            for (int i = 0; i < opts.size(); i++) {
                // PR reload capability gating + main's encoding-aware guard.
                if ((i == subReload || i == subReloadCharset) && !canReload) continue;
                if ((i == subReloadCharset || i == subSetEncoding)
                        && (!(fragment.getActivity() instanceof TextEditorActivity)
                        || ((TextEditorActivity) fragment.getActivity()).getTextFileEncoding() == null)) continue;
                menu.add(0, i, 0, opts.get(i)).setIcon(icns.get(i));
            }
        }, item -> {
            switch (item.getItemId()) {
                case subReload:
                    if (fragment.callback != null) fragment.callback.onReloadRequested();
                    else if (fragment.getActivity() instanceof DexEditorActivity dexActivity) dexActivity.reloadCurrentTab();
                    break;
                case subReloadCharset: UnifiedEditorFragmentMergeHelper.showCharsetDialog(fragment.requireContext(), fragment.getActivity(), true); break;
                case subSetEncoding: UnifiedEditorFragmentMergeHelper.showCharsetDialog(fragment.requireContext(), fragment.getActivity(), false); break;
                case subLinebreak: UnifiedEditorStatusOps.showLinebreakDialog(fragment); break;
                case subStats: UnifiedEditorDialogOps.showStatistics(fragment); break;
                case subAxml: if (fragment.callback != null) fragment.callback.onToggleAxmlMode(); break;
            }
            return true;
        });
    }
}
