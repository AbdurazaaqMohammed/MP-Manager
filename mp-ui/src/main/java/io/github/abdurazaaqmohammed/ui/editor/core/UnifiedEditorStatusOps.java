package io.github.abdurazaaqmohammed.ui.editor.core;

import android.app.Activity;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.util.misc.TextFileEncoding;
import io.github.rosemoe.sora.text.LineSeparator;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/** Interactive status strip extracted from UnifiedEditorFragment (W-13 pass 2). */
final class UnifiedEditorStatusOps {

    private UnifiedEditorStatusOps() {
    }

    private static final String[] LINEBREAKS = { "LF (\\n)", "CRLF (\\r\\n)", "CR (\\r)" };

    static void setupInteractiveStatusStrip(UnifiedEditorFragment fragment, @NonNull View root) {
        fragment.statusCursorBtn = root.findViewById(R.id.status_cursor_btn);
        fragment.statusEolBtn = root.findViewById(R.id.status_eol_btn);
        fragment.statusCharsetBtn = root.findViewById(R.id.status_charset_btn);
        if (fragment.statusCursorBtn != null) {
            fragment.statusCursorBtn.setContentDescription(fragment.getString(R.string.editor_status_cursor_description));
            fragment.statusCursorBtn.setOnClickListener(v -> fragment.showJumpToLineDialog());
        }
        if (fragment.statusEolBtn != null) {
            fragment.statusEolBtn.setContentDescription(fragment.getString(R.string.editor_status_eol_description));
            fragment.statusEolBtn.setOnClickListener(v -> toggleLineEndings(fragment));
        }
        if (fragment.statusCharsetBtn != null) {
            fragment.statusCharsetBtn.setContentDescription(fragment.getString(R.string.editor_status_charset_description));
            // Reuse the encoding-aware dialog instead of a second charset list.
            // Smali/Java tabs have no TextFileEncoding and hide the control.
            fragment.statusCharsetBtn.setOnClickListener(v -> UnifiedEditorFragmentMergeHelper.showCharsetDialog(fragment.requireContext(), fragment.getActivity(), false));
            fragment.statusCharsetBtn.setOnLongClickListener(v -> {
                UnifiedEditorFragmentMergeHelper.showCharsetDialog(fragment.requireContext(), fragment.getActivity(), true);
                return true;
            });
        }
        updateInteractiveStatusStrip(fragment);
    }

    static String eolLabel(@NonNull LineSeparator separator) {
        return separator == LineSeparator.CRLF ? "CRLF"
                : separator == LineSeparator.CR ? "CR" : "LF";
    }

    static void updateInteractiveStatusStrip(UnifiedEditorFragment fragment) {
        if (fragment.editor == null) return;
        if (fragment.statusCursorBtn != null) {
            int line = fragment.editor.getCursor().getLeftLine();
            int col = fragment.editor.getCursor().getLeftColumn();
            fragment.statusCursorBtn.setText(EditorStatusHelper.formatCursorLabel(line, col));
        }
        if (fragment.statusEolBtn != null) {
            // O(1): Sora tracks the separator used when the file was loaded
            // (and updated by setLineSeparator), so cursor movement on this
            // path never scans the document.
            LineSeparator separator = fragment.editor.getLineSeparator();
            fragment.statusEolBtn.setText(eolLabel(separator != null ? separator : LineSeparator.LF));
        }
        if (fragment.statusCharsetBtn != null) {
            Activity activity = fragment.getActivity();
            TextFileEncoding encoding = !fragment.isSmali && fragment.type == UnifiedEditorFragment.TYPE_TEXT
                    && activity instanceof TextEditorActivity
                    ? ((TextEditorActivity) activity).getTextFileEncoding() : null;
            if (encoding == null) {
                fragment.statusCharsetBtn.setVisibility(View.GONE);
            } else {
                fragment.statusCharsetBtn.setVisibility(View.VISIBLE);
                fragment.statusCharsetBtn.setText(encoding.displayName());
            }
        }
    }

    static void toggleLineEndings(UnifiedEditorFragment fragment) {
        if (fragment.editor == null || !fragment.isAdded()) return;
        // Same mechanism as the existing linebreak menu (showLinebreakDialog):
        // Sora joins lines with its configured separator when the text is
        // saved, so switching it changes saved line endings without touching
        // the buffer — undo history and cursor position are preserved, and
        // no rescan or whole-document rewrite is needed.
        LineSeparator target = fragment.editor.getLineSeparator() == LineSeparator.CRLF
                ? LineSeparator.LF : LineSeparator.CRLF;
        fragment.editor.setLineSeparator(target);
        updateInteractiveStatusStrip(fragment);
        MpFeedback.show(fragment.requireActivity(),
                fragment.getString(R.string.linebreak_type_set_to, eolLabel(target)), null);
    }

    static void refreshStatusStrip(UnifiedEditorFragment fragment) {
        if (fragment.statusEolBtn != null && fragment.editor != null) {
            boolean editable = fragment.editor.isEditable();
            fragment.statusEolBtn.setEnabled(editable);
            fragment.statusEolBtn.setAlpha(editable ? 1.0f : 0.5f);
        }
        updateInteractiveStatusStrip(fragment);
    }

    static void showLinebreakDialog(UnifiedEditorFragment fragment) {
        DialogUtil.showStyled(BaseDialog.builder(fragment.requireContext())
                .setTitle(R.string.set_linebreak_type)
                .setItems(LINEBREAKS, (dialog, which) -> {
                    LineSeparator ls = which == 0 ? LineSeparator.LF : which == 1 ? LineSeparator.CRLF : LineSeparator.CR;
                    fragment.editor.setLineSeparator(ls);
                    refreshStatusStrip(fragment);
                    MpFeedback.show(fragment.requireActivity(),
                            fragment.getString(R.string.linebreak_type_set_to, LINEBREAKS[which]), null);
                }));
    }

}
