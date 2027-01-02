package io.github.abdu.ui.editor.hex;

// HexEditorActivity Long-press cell menu and its copy, paste, delete actions. Bodies move verbatim from HexEditorActivity.

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;

import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class HexEditorCellMenuOps {

    private HexEditorCellMenuOps() {
    }

    /** Long-press menu: copy, copy-as formats, delete, paste and the range dialog. */
    static void showCellMenu(HexEditorActivity host) {
        boolean hasSelection = host.selStart >= 0;
        List<String> items = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        items.add(host.getString(hasSelection ? R.string.hex_copy_selection : R.string.hex_copy));
        actions.add(() -> copySelectionOrByte(host));
        items.add(host.getString(R.string.hex_copy_as));
        actions.add(() -> showCopyAsDialog(host));
        items.add(host.getString(R.string.hex_paste));
        actions.add(() -> pasteClipboardHex(host));
        items.add(host.getString(R.string.delete));
        actions.add(() -> deleteSelectionOrByte(host));
        items.add(host.getString(R.string.select));
        actions.add(() -> HexEditorRangeDialogOps.showSelectRangeDialog(host));
        if (hasSelection) {
            items.add(host.getString(R.string.hex_clear_selection));
            actions.add(() -> HexEditorSelectionOps.clearSelection(host));
        }
        CharSequence[] labels = items.toArray(new CharSequence[0]);
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(host.getString(R.string.select))
                .setItems(labels, (d, w) -> actions.get(w).run()));
    }

    /** Start of the byte range the cell menu operates on. */
    static long menuRangeStart(HexEditorActivity host) {
        return host.selStart >= 0 ? host.selStart : (host.menuAnchorByte >= 0 ? host.menuAnchorByte : host.cursorPos);
    }

    static long menuRangeEnd(HexEditorActivity host) {
        return host.selStart >= 0 ? host.selEnd : menuRangeStart(host);
    }

    /** Reads the menu range; null (with a message) when it exceeds the copy cap. */
    static byte[] readMenuRangeBytes(HexEditorActivity host) {
        long start = menuRangeStart(host);
        long end = menuRangeEnd(host);
        if (end - start + 1 > host.MAX_MENU_BYTES) {
            HexEditorSetupOps.feedback(host, host.getString(R.string.hex_selection_too_large, host.MAX_MENU_BYTES / (1024 * 1024)));
            return null;
        }
        byte[] out = HexEditorContentModelOps.readRange(host, start, end + 1);
        return out.length == 0 ? null : out;
    }

    static void copySelectionOrByte(HexEditorActivity host) {
        byte[] data = readMenuRangeBytes(host);
        if (data == null || data.length == 0) return;
        HexEditorPasteOps.copyFormatted(host, data, 0);
    }

    static void showCopyAsDialog(HexEditorActivity host) {
        byte[] data = readMenuRangeBytes(host);
        if (data == null || data.length == 0) return;
        String[] formats = {
                host.getString(R.string.hex_copy_hex),
                host.getString(R.string.hex_copy_dec),
                host.getString(R.string.hex_copy_bin),
                host.getString(R.string.hex_copy_ascii),
                host.getString(R.string.hex_copy_b64),
                host.getString(R.string.hex_copy_sha1),
                host.getString(R.string.hex_copy_md5),
                host.getString(R.string.hex_copy_crc32)
        };
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(host.getString(R.string.hex_copy_as))
                .setItems(formats, (d, w) -> {
                    HexEditorPasteOps.copyFormatted(host, data, w);
                }));
    }

    static void pasteClipboardHex(HexEditorActivity host) {
        if (host.readOnly || host.busy) {
            HexEditorSetupOps.feedback(host, host.getString(R.string.hex_read_only));
            return;
        }
        byte[] data;
        try {
            data = HexEditorPasteOps.parsePastedBytes(host, 0, getClipboardText(host));
        } catch (IllegalArgumentException e) {
            HexEditorSetupOps.feedback(host, e.getMessage());
            return;
        }
        if (data == null || data.length == 0) {
            HexEditorSetupOps.feedback(host, host.getString(R.string.hex_nothing_to_paste));
            return;
        }
        HexEditorEditOps.writeBytesAt(host, menuRangeStart(host), data, null);
        HexEditorSelectionOps.clearSelection(host);
        HexEditorSetupOps.feedback(host, host.getString(R.string.hex_pasted_n, data.length));
    }

    /**
     * Removes the menu range from the file entirely: the file shrinks by the
     * deleted byte count and everything after shifts forward. Undoable.
     */
    static void deleteSelectionOrByte(HexEditorActivity host) {
        if (host.readOnly || host.busy) {
            HexEditorSetupOps.feedback(host, host.getString(R.string.hex_read_only));
            return;
        }
        long start = menuRangeStart(host);
        long count = menuRangeEnd(host) - start + 1;
        if (count <= 0) return;
        if (count > host.MAX_MENU_BYTES) {
            HexEditorSetupOps.feedback(host, host.getString(R.string.hex_selection_too_large, host.MAX_MENU_BYTES / (1024 * 1024)));
            return;
        }
        byte[] before = HexEditorContentModelOps.readRange(host, start, start + count);
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(host.getString(R.string.delete))
                .setMessage(host.getString(R.string.hex_delete_selection_msg, (int) count))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    HexEditorContentModelOps.splice(host, start, count, new byte[0]);
                    if (host.searchController != null) host.searchController.onDocumentChanged();
                    host.history.push(start, before, new byte[0]);
                    host.nibbleHigh = true;
                    HexEditorSelectionOps.clearSelection(host);
                    if (host.adapter != null) host.adapter.notifyDataSetChanged();
                    HexEditorSelectionOps.setCursor(host, Math.min(start, Math.max(0, host.size - 1)), false);
                    HexEditorSelectionOps.updateStatus(host);
                }));
    }

    static boolean copyToClipboard(HexEditorActivity host, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return false;
            cm.setPrimaryClip(ClipData.newPlainText("hex", text));
            return true;
        } catch (RuntimeException e) {
            new ErrorUtil(host).showError(e);
            return false;
        }
    }

    static void showPasteFromDialog(HexEditorActivity host) {
        if (host.readOnly) {
            HexEditorSetupOps.feedback(host, host.getString(R.string.hex_read_only));
            return;
        }
        String[] options = {host.getString(R.string.hex_paste_hex), host.getString(R.string.hex_paste_dec), host.getString(R.string.hex_paste_bin),
                host.getString(R.string.hex_paste_ascii), host.getString(R.string.hex_paste_b64)};
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(host.getString(R.string.hex_paste_from))
                .setItems(options, (d, w) -> promptPasteInput(host, w))
                .setNegativeButton(android.R.string.cancel, null));
    }

    static void promptPasteInput(HexEditorActivity host, int formatIndex) {
        String[] formats = {"hex", "decimal", "binary", "ASCII", "Base64"};
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dc = builder.getContext();
        TextInputLayout pasteField = MpFields.outlinedText(dc,
                host.getString(R.string.hex_paste_bytes), null, true);
        EditText input = pasteField.getEditText();
        input.setText(getClipboardText(host));
        DialogUtil.showStyled(builder
                .setTitle(host.getString(R.string.hex_paste_from_x, formats[formatIndex]))
                .setView(pasteField)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        CharSequence pastedCs = input.getText();
                        byte[] data = HexEditorPasteOps.parsePastedBytes(host, formatIndex, pastedCs == null ? "" : pastedCs.toString());
                        if (data == null || data.length == 0) {
                            HexEditorSetupOps.feedback(host, host.getString(R.string.hex_nothing_to_paste));
                            return;
                        }
                        HexEditorEditOps.writeBytesAt(host, host.cursorPos, data, null);
                        HexEditorSetupOps.feedback(host, host.getString(R.string.hex_pasted_n, data.length));
                    } catch (IllegalArgumentException e) {
                        HexEditorSetupOps.feedback(host, e.getMessage());
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    static String getClipboardText(HexEditorActivity host) {
        ClipboardManager cm = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData cd = cm != null ? cm.getPrimaryClip() : null;
        return cd != null && cd.getItemCount() > 0 && cd.getItemAt(0).getText() != null
                ? String.valueOf(cd.getItemAt(0).getText()) : "";
    }
}
