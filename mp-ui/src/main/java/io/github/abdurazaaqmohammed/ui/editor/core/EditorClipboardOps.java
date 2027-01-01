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
