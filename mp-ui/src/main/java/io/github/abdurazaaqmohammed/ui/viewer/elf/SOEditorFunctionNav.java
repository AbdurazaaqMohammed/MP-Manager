package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.Exceptions;

/**
 * Function navigation, context menu and metadata storage for SOEditorActivity.
 * Extracted from SOEditorActivity. W-13 pass 3.
 */
final class SOEditorFunctionNav {

    void showFunctionContextMenu(SOEditorActivity activity, SOEditorActivity.FunctionEntry fe) {
        if (fe == null) return;
        boolean bookmarked = "1".equals(getFunctionMeta(activity, "bm", fe.va));
        String[] labels = new String[] {
                "Disassembly",
                "Decompile",
                "Control flow",
                "Find xrefs",
                "──────────",
                bookmarked ? "Remove bookmark" : "Add bookmark",
                "Add note",
                "Function alias",
                "Copy VA",
                "Copy OFF"
        };
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        String alias = getFunctionMeta(activity, "alias", fe.va);
        b.setTitle((alias != null && !alias.isEmpty()) ? alias : fe.name);
        b.setItems(labels, (d, which) -> {
            d.dismiss();
            switch (which) {
                case 0: openFunctionDetail(activity, fe, FunctionDetailActivity.TAB_DISASSEMBLY, false); break;
                case 1: openFunctionDetail(activity, fe, FunctionDetailActivity.TAB_DECOMPILE, false); break;
                case 2: openFunctionDetail(activity, fe, FunctionDetailActivity.TAB_CONTROL_FLOW, false); break;
                case 3: openFunctionDetail(activity, fe, FunctionDetailActivity.TAB_DISASSEMBLY, true); break;
                case 5:
                    setFunctionMeta(activity, "bm", fe.va, bookmarked ? "" : "1");
                    if (activity.functionAdapter != null) activity.functionAdapter.notifyDataSetChanged();
                    MpFeedback.show(activity, bookmarked ? "Bookmark removed" : "Bookmark added", null);
                    break;
                case 6: showFunctionMetaInputDialog(activity, fe, "note", "Add note", "Note for " + activity.formatHex(fe.va)); break;
                case 7: showFunctionMetaInputDialog(activity, fe, "alias", "Function alias", "Custom name"); break;
                case 8:
                    copyTextToClipboard(activity, "0x" + Long.toHexString(fe.va).toUpperCase(Locale.US), "VA");
                    break;
                case 9:
                    copyTextToClipboard(activity, "0x" + Long.toHexString(fe.fileOffset).toUpperCase(Locale.US), "OFF");
                    break;
                default:
                    break;
            }
        });
        b.setNegativeButton(R.string.so_editor_close, (d, w) -> d.dismiss());
        activity.showDialog(b);
    }

    void showFunctionMetaInputDialog(SOEditorActivity activity, SOEditorActivity.FunctionEntry fe, String kind, String title, String hint) {
        String existing = getFunctionMeta(activity, kind, fe.va);
        com.google.android.material.textfield.TextInputLayout field = new com.google.android.material.textfield.TextInputLayout(activity);
        field.setHint(hint);
        com.google.android.material.textfield.TextInputEditText et = new com.google.android.material.textfield.TextInputEditText(activity);
        et.setText(existing);
        field.addView(et);
        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(title);
        b.setView(field);
        b.setPositiveButton(android.R.string.ok, (d, w) -> {
            String val = field.getEditText() != null ? field.getEditText().getText().toString().trim() : "";
            setFunctionMeta(activity, kind, fe.va, val);
            if (activity.functionAdapter != null) activity.functionAdapter.notifyDataSetChanged();
            MpFeedback.show(activity, val.isEmpty() ? "Cleared" : "Saved", null);
        });
        b.setNegativeButton(android.R.string.cancel, (d, w) -> d.dismiss());
        activity.showDialog(b);
    }

    String getFunctionMeta(SOEditorActivity activity, String kind, long va) {
        if (activity.soPath == null) return "";
        return activity.getSharedPreferences("so_editor_fn_meta", Context.MODE_PRIVATE)
                .getString(kind + ":" + activity.soPath + ":" + va, "");
    }

    void setFunctionMeta(SOEditorActivity activity, String kind, long va, String value) {
        if (activity.soPath == null) return;
        android.content.SharedPreferences.Editor ed =
                activity.getSharedPreferences("so_editor_fn_meta", Context.MODE_PRIVATE).edit();
        String key = kind + ":" + activity.soPath + ":" + va;
        if (value == null || value.isEmpty()) ed.remove(key);
        else ed.putString(key, value);
        ed.apply();
    }

    void copyTextToClipboard(SOEditorActivity activity, String text, String label) {
        ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            MpFeedback.show(activity, label + " copied: " + text, null);
        }
    }

    void openDisassemblyAt(SOEditorActivity activity, SOEditorActivity.FunctionEntry fe) {
        openFunctionDetail(activity, fe, FunctionDetailActivity.TAB_DISASSEMBLY, false);
    }

    void openFunctionDetail(SOEditorActivity activity, SOEditorActivity.FunctionEntry fe, int initialTab, boolean openXrefs) {
        if (activity.soPath == null || fe == null) return;
        String alias = getFunctionMeta(activity, "alias", fe.va);
        String nameToPass = (alias != null && !alias.isEmpty()) ? alias : fe.name;
        Intent intent = new Intent(activity, FunctionDetailActivity.class)
                .putExtra(FunctionDetailActivity.EXTRA_SO_PATH, activity.soPath)
                .putExtra(FunctionDetailActivity.EXTRA_ORIGINAL_PATH,
                        (activity.originalPath != null) ? activity.originalPath : activity.soPath)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_VA, fe.va)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_NAME, nameToPass)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_RAW_NAME, fe.rawName)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_DEMANGLED, fe.demangledName)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_LIBRARY, fe.library)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_SIZE, fe.size)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_OFFSET, fe.fileOffset)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_BIND, fe.bindName)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_ARM32, fe.isArm32)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_THUMB, fe.isThumb)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_HAS_SYMBOL, fe.hasSymbol)
                .putExtra(FunctionDetailActivity.EXTRA_FUNCTION_IS_DART, fe.isDart)
                .putExtra(FunctionDetailActivity.EXTRA_INITIAL_TAB, initialTab)
                .putExtra(FunctionDetailActivity.EXTRA_OPEN_XREFS, openXrefs);
        putWritebackMetadata(activity, intent);
        try {
            activity.startActivity(intent);
        } catch (Exception e) {
            MpFeedback.show(activity, Exceptions.briefMessage(e), null);
        }
    }

    void putWritebackMetadata(SOEditorActivity activity, Intent intent) {
        if (activity.zipFilePath != null) {
            intent.putExtra("zipFilePath", activity.zipFilePath);
            intent.putExtra("zf", activity.zipFilePath);
        }
        if (activity.zipEntryPath != null) {
            intent.putExtra("zipEntryPath", activity.zipEntryPath);
        }
        if (activity.originalPath != null && !activity.originalPath.equals(activity.soPath)) {
            intent.putExtra("rootOriginalPath", activity.originalPath);
        }
    }
}
