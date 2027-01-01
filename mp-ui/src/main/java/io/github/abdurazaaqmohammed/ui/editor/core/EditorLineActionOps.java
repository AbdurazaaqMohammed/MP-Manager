package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.domain.editor.DocumentTransformRules;
import io.github.abdurazaaqmohammed.domain.editor.EditActionRules;
import io.github.abdurazaaqmohammed.domain.editor.EditorModeRules;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.EditFloatingMenusActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;

/** Edit menu and document transform actions extracted from UnifiedEditorFragment (W-13 pass 2). */
final class EditorLineActionOps {

    private EditorLineActionOps() {
    }
    static void showEditMenu(UnifiedEditorFragment fragment, View anchor) {
        PopupMenus.show(anchor, menu -> {
            String[] baseOptions = { fragment.getString(R.string.copy_line), fragment.getString(R.string.cut_line), fragment.getString(R.string.delete_line), fragment.getString(R.string.empty_line), fragment.getString(R.string.replace_line_with_clipboard),
                    fragment.getString(R.string.duplicate_line), fragment.getString(R.string.convert_to_uppercase), fragment.getString(R.string.convert_to_lowercase), fragment.getString(R.string.convert_to_sentence_case),
                    fragment.getString(R.string.convert_to_camelcase), fragment.getString(R.string.increase_indent), fragment.getString(R.string.decrease_indent) };
            int[] baseIcons = {
                    R.drawable.baseline_content_copy_24, R.drawable.baseline_content_cut_24,
                    R.drawable.baseline_delete_24, R.drawable.baseline_remove_circle_24,
                    R.drawable.reset_focus_24px, R.drawable.control_point_duplicate_24px,
                    R.drawable.uppercase_24px, R.drawable.lowercase_24px,
                    R.drawable.match_case_24px, R.drawable.match_case_off_24px,
                    R.drawable.horizontal_align_right_24px, R.drawable.horizontal_align_left_24px };
            for (int i = 0; i < baseOptions.length; i++) {
                menu.add(0, i, 0, baseOptions[i]).setIcon(baseIcons[i]);
            }
            menu.add(0, EDIT_ACTION_TOGGLE_COMMENT, 0, R.string.toggle_comment).setIcon(R.drawable.ic_hash_mt);
            menu.add(0, EDIT_ACTION_COMPRESS_CODE, 0, R.string.compress_code).setIcon(R.drawable.ic_compress_code_mt);
            menu.add(0, EDIT_ACTION_FORMAT_CODE, 0, R.string.format_code).setIcon(R.drawable.ic_format_code_mt);
            menu.add(0, EDIT_ACTION_CUSTOMIZE, 0, R.string.customize).setIcon(R.drawable.ic_setting_mt);
        }, item -> {
            executeEditAction(fragment, item.getItemId());
            return true;
        });
    }

    static final int EDIT_ACTION_TOGGLE_COMMENT = 12;
    static final int EDIT_ACTION_COMPRESS_CODE = 13;
    static final int EDIT_ACTION_FORMAT_CODE = 14;
    static final int EDIT_ACTION_CUSTOMIZE = 15;

    static void executeEditAction(UnifiedEditorFragment fragment, int which) {
        if (fragment.editor == null) return;
        if (!EditActionRules.defaultInstance.canRunEditAction(fragment.editor.isEditable(), which, EDIT_ACTION_CUSTOMIZE)) return;
        Cursor cursor = fragment.editor.getCursor();
        int line = cursor.getLeftLine();
        int rightLine = cursor.getRightLine();
        Content content = fragment.editor.getText();
        String lineText = content.getLineString(line);
        switch (which) {
            case 0: fragment.setClipboard(lineText); break;
            case 1:
                fragment.setClipboard(lineText);
                content.delete(line, 0, line, content.getColumnCount(line));
                break;
            case 2:
                content.delete(line, 0, line, content.getColumnCount(line));
                if (line < content.getLineCount() - 1)
                    content.delete(line, content.getColumnCount(line), line + 1, 0);
                break;
            case 3: content.delete(line, 0, line, content.getColumnCount(line)); break;
            case 4:
                CharSequence clip = fragment.getClipboard();
                if (clip != null) content.replace(line, 0, line, content.getColumnCount(line), clip);
                break;
            case 5: content.insert(line, content.getColumnCount(line), "\n" + lineText); break;
            case 6:
                if (line == rightLine) content.replace(line, 0, line, content.getColumnCount(line), lineText.toUpperCase());
                else content.replace(line, cursor.getLeftColumn(), rightLine, cursor.getRightColumn(),
                        content.subContent(line, cursor.getLeftColumn(), rightLine, cursor.getRightColumn()).toString().toUpperCase());
                break;
            case 7:
                if (line == rightLine) content.replace(line, 0, line, content.getColumnCount(line), lineText.toLowerCase());
                else content.replace(line, cursor.getLeftColumn(), rightLine, cursor.getRightColumn(),
                        content.subContent(line, cursor.getLeftColumn(), rightLine, cursor.getRightColumn()).toString().toLowerCase());
                break;
            case 8:
                if (!lineText.isEmpty()) content.replace(line, 0, line, content.getColumnCount(line),
                        lineText.substring(0, 1).toUpperCase() + lineText.substring(1).toLowerCase());
                break;
            case 9:
                StringBuilder camel = new StringBuilder();
                boolean nextUpper = false;
                for (char c : lineText.toCharArray()) {
                    if (c == ' ' || c == '_' || c == '-') nextUpper = true;
                    else { camel.append(nextUpper ? Character.toUpperCase(c) : Character.toLowerCase(c)); nextUpper = false; }
                }
                content.replace(line, 0, line, content.getColumnCount(line), camel);
                break;
            case 10:
                if (line == rightLine) content.insert(line, 0, "    ");
                else { content.beginBatchEdit(); for (int i = line; i <= rightLine; i++) content.insert(i, 0, "    "); content.endBatchEdit(); }
                break;
            case 11:
                if (line == rightLine) decreaseIndent(content, line);
                else { content.beginBatchEdit(); for (int i = line; i <= rightLine; i++) decreaseIndent(content, i); content.endBatchEdit(); }
                break;
            case EDIT_ACTION_TOGGLE_COMMENT:
                toggleComment(fragment);
                break;
            case EDIT_ACTION_COMPRESS_CODE:
                compressCurrentDocument(fragment);
                break;
            case EDIT_ACTION_FORMAT_CODE:
                formatCurrentDocument(fragment);
                break;
            case EDIT_ACTION_CUSTOMIZE:
                fragment.startActivity(new Intent(fragment.requireContext(), EditFloatingMenusActivity.class));
                break;
            default:
                if (which == R.id.compress_code) compressCurrentDocument(fragment);
                else if (which == R.id.format_code) formatCurrentDocument(fragment);
                break;
        }
    }

    static void formatCurrentDocument(UnifiedEditorFragment fragment) {
        transformCurrentDocument(fragment, false);
    }

    /** Runs the Smali control-flow cleanup pass as one undoable batch edit. */
    static void cleanControlFlow(UnifiedEditorFragment fragment) {
        if (fragment.editor == null || !fragment.isSmali || !fragment.isAdded()) return;
        String original = fragment.editor.getText().toString();
        Activity activity = fragment.getActivity();
        AppExecutors.io().execute(() -> {
            String cleaned = io.github.abdurazaaqmohammed.re.api.DexControlFlowHolder
                    .getDefault().cleanSmaliControlFlow(original);
            AppExecutors.runOnUiIfAlive(activity, () -> {
                if (!fragment.isAdded() || fragment.editor == null
                        || !fragment.editor.isAttachedToWindow()
                        || !fragment.editor.getText().toString().equals(original)) {
                    MpFeedback.show(activity, activity.getString(R.string.clean_control_flow_stale), null);
                    return;
                }
                if (cleaned.equals(original)) {
                    MpFeedback.show(activity, activity.getString(R.string.clean_control_flow_none), null);
                    return;
                }
                Content content = fragment.editor.getText();
                int lastLine = content.getLineCount() - 1;
                int lastColumn = content.getColumnCount(lastLine);
                content.beginBatchEdit();
                try {
                    content.replace(0, 0, lastLine, lastColumn, cleaned);
                } finally {
                    content.endBatchEdit();
                }
                MpFeedback.show(activity, activity.getString(R.string.clean_control_flow_applied), null);
            });
        });
    }

    static void compressCurrentDocument(UnifiedEditorFragment fragment) {
        transformCurrentDocument(fragment, true);
    }

    static void transformCurrentDocument(UnifiedEditorFragment fragment, boolean compress) {
        if (fragment.editor == null) return;
        Activity act = fragment.getActivity();
        if (!fragment.editor.isEditable()) {
            if (act != null) MpFeedback.show(act, fragment.getString(R.string.read_only), null);
            return;
        }
        if (fragment.loadingProgress != null) fragment.loadingProgress.setVisibility(View.VISIBLE);
        if (act != null) {
            MpFeedback.show(act, fragment.getString(compress ? R.string.compressing_code : R.string.formatting_code), null);
        }

        final String code = fragment.getCode();
        Context ctx = fragment.getContext();
        final String currentScope = ctx != null ? fragment.currentEffectiveScope(ctx) : null;
        final String name = fragment.fileName != null ? fragment.fileName : fragment.title;
        int tabSize = 4;
        if (!compress && ctx != null) {
            try {
                tabSize = Integer.parseInt(UiPortsPrefs.uiStore().open("editor_prefs")
                        .getString("pref_tab_size", "4"));
            } catch (Exception ignored) {}
        }
        final String indent = DocumentTransformRules.DEFAULT_INSTANCE.buildIndent(tabSize);

        AppExecutors.io().execute(() -> {
            try {
                String result = compress
                        ? CodeFormatter.compress(code, name, currentScope)
                        : CodeFormatter.format(code, name, currentScope, indent);
                AppExecutors.runOnUiIfAlive(act, () -> {
                    if (fragment.loadingProgress != null) fragment.loadingProgress.setVisibility(View.GONE);
                    if (fragment.editor == null || !fragment.isAdded()) return;
                    if (DocumentTransformRules.DEFAULT_INSTANCE.hasChanges(code, result)) {
                        Content content = fragment.editor.getText();
                        content.beginBatchEdit();
                        try {
                            int lastLine = content.getLineCount() - 1;
                            int lastCol = content.getColumnCount(lastLine);
                            content.replace(0, 0, lastLine, lastCol, result);
                        } finally {
                            content.endBatchEdit();
                        }
                    }
                    if (act != null) {
                        MpFeedback.show(act, fragment.getString(compress ? R.string.code_compressed : R.string.code_formatted), null);
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(act, () -> {
                    if (fragment.loadingProgress != null) fragment.loadingProgress.setVisibility(View.GONE);
                    if (act != null && fragment.isAdded()) {
                        String msg = Exceptions.briefMessage(e);
                        MpFeedback.show(act, fragment.getString(R.string.format_failed, msg), null);
                    }
                });
            }
        });
    }

    static void toggleComment(UnifiedEditorFragment fragment) {
        Content content = fragment.editor.getText();
        Cursor cursor = fragment.editor.getCursor();
        int line = cursor.getLeftLine();
        int rightLine = cursor.getRightLine();
        String commentPrefix = fragment.isSmali ? "#" : "//";
        String targetName = (fragment.fileName != null ? fragment.fileName : fragment.title);
        if (targetName != null
                && EditorModeRules.defaultInstance
                        .usesHashComment(targetName)) {
            commentPrefix = "#";
        }
        content.beginBatchEdit();
        try {
            for (int i = line; i <= rightLine; i++) {
                String lt = content.getLineString(i);
                String trimmed = lt.trim();
                if (trimmed.startsWith("#")) {
                    int idx = lt.indexOf('#');
                    int delLen = (idx + 1 < lt.length() && lt.charAt(idx + 1) == ' ') ? 2 : 1;
                    content.delete(i, idx, i, idx + delLen);
                } else if (trimmed.startsWith("//")) {
                    int idx = lt.indexOf("//");
                    int delLen = (idx + 2 < lt.length() && lt.charAt(idx + 2) == ' ') ? 3 : 2;
                    content.delete(i, idx, i, idx + delLen);
                } else {
                    int indent = lt.length() - trimmed.length();
                    content.insert(i, Math.max(indent, 0), commentPrefix + " ");
                }
            }
        } finally {
            content.endBatchEdit();
        }
    }

    static void decreaseIndent(Content content, int line) {
        String lt = content.getLineString(line);
        if (lt.startsWith("    ")) content.delete(line, 0, line, 4);
        else if (lt.startsWith("\t")) content.delete(line, 0, line, 1);
    }
}
