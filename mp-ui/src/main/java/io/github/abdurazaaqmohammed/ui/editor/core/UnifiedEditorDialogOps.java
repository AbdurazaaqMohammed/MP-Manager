package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

/** Editor info dialogs extracted from UnifiedEditorFragment (W-13 UEF siege). */
final class UnifiedEditorDialogOps {
    private UnifiedEditorDialogOps() { }

    public static void showJumpToLineDialog(UnifiedEditorFragment fragment) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(fragment.requireContext());
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                fragment.getString(R.string.jump_to_line), null, false);
        final TextInputEditText input = (TextInputEditText) field.getEditText();
        // Keep TYPE_CLASS_TEXT (not number): EditorStatusHelper.parseJumpTarget
        // also accepts "line:col" targets such as "15:8".
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        AppFont.applyTo(input);
        int pad = (int) (20 * fragment.getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(R.string.jump_to_line)
                .setView(container)
                .setPositiveButton(R.string.go, (dialog, which) -> {
                    int[] target = EditorStatusHelper.parseJumpTarget(
                            input.getText().toString(), fragment.editor.getLineCount());
                    if (target == null) return;
                    int col = Math.min(target[1], fragment.editor.getText().getColumnCount(target[0]));
                    UnifiedEditorNavigationOps.recordPosition(fragment, fragment.editor.getCursor().getLeftLine(), fragment.editor.getCursor().getLeftColumn());
                    fragment.editor.setSelection(target[0], col, true);
                    fragment.editor.ensureSelectionVisible();
                })
                .setNegativeButton(android.R.string.cancel, null);
        DialogUtil.showStyled(builder);
    }

    public static void showStatistics(UnifiedEditorFragment fragment) {
        String text = fragment.editor.getText().toString();
        int bytes = text.getBytes().length;
        int chars = text.length();
        int words = text.isEmpty() ? 0 : text.trim().split("\\s+").length;
        int lines = fragment.editor.getLineCount();
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(fragment.requireContext())
                .setTitle(R.string.stats)
                .setMessage(fragment.getString(R.string.statss, bytes, chars, words, lines))
                .setPositiveButton(android.R.string.ok, null));
    }
}