package io.github.abdurazaaqmohammed.ui.editor.core;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliCursorUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliInstructionHelper;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliLabelDialog;
import java.util.List;
import io.github.abdurazaaqmohammed.ui.editor.dex.views.SmaliInstructionsDialog;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Smali navigation entry points extracted from UnifiedEditorFragment (W-13 pass 2). */
final class UnifiedEditorSmaliNavOps {

    private UnifiedEditorSmaliNavOps() {
    }

    static void showMethodFieldList(UnifiedEditorFragment fragment) {
        if (!fragment.isSmali) return;
        AppExecutors.mainHandler().post(() -> {
            if (fragment.getActivity() instanceof DexEditorActivity activity)
                activity.showSmaliNavigationForClass(fragment.className, fragment.title, fragment.editor.getCursor().getLeftLine());
        });
    }

    static void updateEditorLineNumber(UnifiedEditorFragment fragment, String lineNumber) {
        if (lineNumber == null || lineNumber.isEmpty()) return;
        try {
            int lineNum = (int) Math.floor(Double.parseDouble(lineNumber));
            fragment.navigateTo(lineNum, null);
        } catch (Exception e) {
            MpFeedback.show(fragment.requireActivity(), fragment.getString(R.string.invalid_line_number, lineNumber), null);
        }
    }

    static void smali2java(UnifiedEditorFragment fragment) {
        android.app.Activity act = fragment.getActivity();
        if (act instanceof DexEditorActivity) {
            ((DexEditorActivity) act).smali2java(fragment);
        }
    }

    static void showInstructionsQuery(UnifiedEditorFragment fragment) {
        String instruction = fragment.getCurrentLineSmaliInstruction();
        if (instruction != null) {
            new SmaliInstructionsDialog(fragment.requireContext(), "smali_instructions.txt", instruction).show();
        } else {
            new SmaliInstructionsDialog(fragment.requireContext(), "smali_instructions.txt").show();
        }
    }

    static String extractProto(String signature) {
        if (signature == null) return "()V";
        int p = signature.indexOf('(');
        return p != -1 ? signature.substring(p).trim() : "()V";
    }

    static void showLabelsCompletion(UnifiedEditorFragment fragment, final String query) {
        int editorLineNumber = fragment.editor.getCursor().getLeftLine();
        List<String> labelList = SmaliCursorUtils.extractAllLabelLines(fragment.editor.getText(), fragment.currentMethodInfo);
        if (labelList.isEmpty()) labelList = SmaliCursorUtils.extractAllLabelLines(fragment.editor.getText(), editorLineNumber);
        SmaliLabelDialog dialog = new SmaliLabelDialog(fragment.requireContext(), labelList, query, editorLineNumber);
        dialog.setOnLabelClickListener(selectedLabel -> {
            int lineNumber = Integer.parseInt(selectedLabel.substring(1, selectedLabel.indexOf(']'))) - 1;
            String lineContent = fragment.editor.getText().getLineString(lineNumber);
            int columnPos = lineContent.indexOf(query);
            if (columnPos >= 0) {
                fragment.editor.setSelection(lineNumber, columnPos);
                fragment.editor.ensurePositionVisible(lineNumber, columnPos);
            }
            dialog.dismiss();
        });
        dialog.show();
    }

    static String getCurrentLineSmaliInstruction(UnifiedEditorFragment fragment) {
        if (!fragment.isSmali) return null;
        Cursor cursor = fragment.editor.getCursor();
        Content content = fragment.editor.getText();
        int line = cursor.getLeftLine();
        String lineText = content.getLineString(line);
        String trimmed = lineText.trim();
        if (trimmed.isEmpty()) return null;
        int endOfFirstWord = 0;
        while (endOfFirstWord < trimmed.length()) {
            char c = trimmed.charAt(endOfFirstWord);
            if (Character.isWhitespace(c) || c == '{' || c == '}' || c == ';') break;
            endOfFirstWord++;
        }
        String firstWord = trimmed.substring(0, endOfFirstWord);
        return SmaliInstructionHelper.isSmaliInstruction(firstWord) ? firstWord : null;
    }

}
