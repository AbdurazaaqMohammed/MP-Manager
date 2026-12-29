package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;

import android.app.Activity;
import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;

/**
 * Static UI helper methods extracted from {@link UnifiedEditorFragment}.
 * Callers pass context, activity, and editor instances as explicit parameters.
 */
public final class UnifiedEditorFragmentMergeHelper {

    private UnifiedEditorFragmentMergeHelper() {
    }

    public static void performFindAndReplace(Fragment fragment, CodeEditor editor, String findText,
            String replaceWith, String options, Consumer<PatternSyntaxException> invalidRegexHandler) {
        if (TextUtils.isEmpty(findText)) return;
        Cursor cursor = editor.getCursor();
        Content content = editor.getText();
        boolean regex = options != null && options.indexOf('r') >= 0;
        boolean matchCase = options != null && options.indexOf('c') >= 0;
        boolean replaceAll = options != null && options.indexOf('a') >= 0;

        String allText = content.toString();
        try {
            String pattern = regex ? findText : Pattern.quote(findText);
            int flags = Pattern.MULTILINE | (matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            Matcher m = Pattern.compile(pattern, flags).matcher(allText);
            String replacementSource = replaceWith == null ? "" : replaceWith;

            if (replaceAll) {
                StringBuffer sb = new StringBuffer();
                int count = 0;
                while (m.find()) {
                    m.appendReplacement(sb, regex ? replacementSource : Matcher.quoteReplacement(replacementSource));
                    count++;
                }
                if (count == 0) {
                    MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.no_matches_found), null);
                    return;
                }
                m.appendTail(sb);
                int lastLine = content.getLineCount() - 1;
                content.beginBatchEdit();
                content.replace(0, 0, lastLine, content.getColumnCount(lastLine), sb.toString());
                content.endBatchEdit();
                // jumpToLine moves the caret to (line, 0); always re-apply the
                // exact caret AFTER it or the position is silently lost.
                editor.jumpToLine(0);
                editor.setSelection(0, 0);
                MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.symbol_replaced_matches, count), null);
                return;
            }

            // Replace next: the caret is left at the END of the previous replacement, and the
            // next search starts from there, so a replacement that still matches the pattern
            // (e.g. const/4 v0 -> const/4 v0, 0x1#) is never re-matched on the same spot.
            int from = Math.min(cursor.getRight(), allText.length());
            boolean found = m.find(from);
            if (!found && from > 0) found = m.find(0); // wrap around to the start once
            if (!found) {
                MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.no_matches_found), null);
                return;
            }
            String replacement;
            if (regex) {
                StringBuffer sb = new StringBuffer();
                m.appendReplacement(sb, replacementSource);
                replacement = sb.substring(m.start()); // strip the untouched prefix
            } else {
                replacement = replacementSource;
            }
            CharPosition start = content.getIndexer().getCharPosition(m.start());
            CharPosition end = content.getIndexer().getCharPosition(m.end());
            content.beginBatchEdit();
            content.replace(start.line, start.column, end.line, end.column, replacement);
            content.endBatchEdit();
            // Caret after the replacement + scroll there, so repeated taps walk forward.
            // Select the replacement exactly like EditorSearcher.gotoNext() selects a
            // match (position 6 = caret at the region end): identical snap/scroll
            // animation to the regular search arrows, and cursor.getRight() — the
            // anchor of the next search below — lands at the END of the replacement
            // so the next press continues after it instead of re-replacing this one.
            CharPosition newEnd = content.getIndexer().getCharPosition(
                    m.start() + replacement.length());
            editor.setSelectionRegion(start.line, start.column, newEnd.line, newEnd.column, 6);
        } catch (PatternSyntaxException e) {
            invalidRegexHandler.accept(e);
        } catch (Exception e) {
            new ErrorUtil(fragment.getActivity()).showError(e);
        }
    }

    public static void showCharsetDialog(Context context, Activity hostActivity, boolean reload) {
        if (!(hostActivity instanceof TextEditorActivity)) return;
        TextEditorActivity activity = (TextEditorActivity) hostActivity;
        io.github.abdurazaaqmohammed.util.misc.TextFileEncoding current = activity.getTextFileEncoding();
        if (current == null) return;
        List<io.github.abdurazaaqmohammed.util.misc.TextFileEncoding> encodings =
                io.github.abdurazaaqmohammed.util.misc.TextFileEncoding.choices();
        if (!encodings.contains(current)) encodings.add(0, current);
        String[] labels = new String[encodings.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = encodings.get(i).displayName();
        final MaterialAlertDialogBuilder builder = BaseDialog.builder(context);
        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(context.getString(reload ? R.string.reload_with_charset : R.string.set_encoding))
                .setSingleChoiceItems(labels, encodings.indexOf(current), (d, which) -> {
                    d.dismiss();
                    activity.changeTextFileEncoding(encodings.get(which), reload);
                })
                .setNeutralButton(R.string.info, (d, which) -> DialogUtil.showHorizontal(
                        BaseDialog.builder(builder.getContext())
                                .setMessage(R.string.editor_encoding_detection_hint)
                                .setPositiveButton(android.R.string.ok, null)))
                .setNegativeButton(android.R.string.cancel, null));
        applyFontToListRows(dialog);
    }

    public static void applyFontToListRows(AlertDialog dialog) {
        ListView list = dialog.getListView();
        if (list == null) return;
        list.post(() -> applyAppFontToTextViews(list));
    }

    public static void applyAppFontToTextViews(View view) {
        if (view instanceof TextView textView) {
            AppFont.applyTo(textView);
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyAppFontToTextViews(group.getChildAt(i));
            }
        }
    }
}
