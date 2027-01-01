package io.github.abdurazaaqmohammed.ui.editor.core;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;

import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.Cursor;
import io.github.rosemoe.sora.widget.CodeEditor;

/** Clipboard helpers extracted from UnifiedEditorFragment (W-13 pass 2). */
final class EditorClipboardOps {

    private EditorClipboardOps() {
    }

    static void copySelection(CodeEditor editor, Context context) {
        Cursor cursor = editor.getCursor();
        if (cursor.isSelected()) {
            Content text = editor.getText();
            StringBuilder sb = new StringBuilder();
            int startLine = cursor.getLeftLine(), startCol = cursor.getLeftColumn();
            int endLine = cursor.getRightLine(), endCol = cursor.getRightColumn();
            for (int i = startLine; i <= endLine; i++) {
                String lineStr = text.getLineString(i);
                if (startLine == endLine) sb.append(lineStr.substring(startCol, endCol));
                else if (i == startLine) sb.append(lineStr.substring(startCol)).append('\n');
                else if (i == endLine) sb.append(lineStr.substring(0, endCol));
                else sb.append(lineStr).append('\n');
            }
            setClipboard(context, sb);
        }
    }

    static void cutSelection(CodeEditor editor, Context context) {
        Cursor cursor = editor.getCursor();
        if (cursor.isSelected()) {
            Content text = editor.getText();
            StringBuilder sb = new StringBuilder();
            int startLine = cursor.getLeftLine(), startCol = cursor.getLeftColumn();
            int endLine = cursor.getRightLine(), endCol = cursor.getRightColumn();
            for (int i = startLine; i <= endLine; i++) {
                String lineStr = text.getLineString(i);
                if (startLine == endLine) sb.append(lineStr.substring(startCol, endCol));
                else if (i == startLine) sb.append(lineStr.substring(startCol)).append('\n');
                else if (i == endLine) sb.append(lineStr.substring(0, endCol));
                else sb.append(lineStr).append('\n');
            }
            setClipboard(context, sb);
            text.delete(startLine, startCol, endLine, endCol);
        }
    }

    static void pasteSelection(CodeEditor editor, Context context) {
        CharSequence clip = getClipboard(context);
        if (clip != null) {
            Cursor cursor = editor.getCursor();
            Content text = editor.getText();
            if (cursor.isSelected())
                text.replace(cursor.getLeftLine(), cursor.getLeftColumn(), cursor.getRightLine(), cursor.getRightColumn(), clip);
            else text.insert(cursor.getLeftLine(), cursor.getLeftColumn(), clip);
        }
    }

    static void setClipboard(Context context, CharSequence text) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("editor_text", text));
    }

    static CharSequence getClipboard(Context context) {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard.hasPrimaryClip() && clipboard.getPrimaryClip().getItemCount() > 0)
            return clipboard.getPrimaryClip().getItemAt(0).getText();
        return null;
    }
}
