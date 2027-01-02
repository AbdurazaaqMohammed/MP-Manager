package io.github.abdu.ui.editor.hex;

// HexEditorActivity Undo/redo history and byte write/replace edits. Bodies move verbatim from HexEditorActivity.

import io.github.abdu.domain.editor.hex.HexHistory;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class HexEditorEditOps {

    private HexEditorEditOps() {
    }

    static void undo(HexEditorActivity host) {
        if (host.readOnly || host.busy || !host.history.canUndo()) return;
        HexHistory.EditOp e = host.history.undo();
        HexEditorContentModelOps.splice(host, e.pos(), e.after().length, e.before());
        if (host.searchController != null) host.searchController.onDocumentChanged();
        if (!host.history.canUndo() && !host.pendingRootWrite) HexEditorContentModelOps.resetChunks(host);
        host.nibbleHigh = true;
        if (host.adapter != null) host.adapter.notifyDataSetChanged();
        HexEditorSelectionOps.setCursor(host, e.pos(), true);
    }

    static void redo(HexEditorActivity host) {
        if (host.readOnly || host.busy || !host.history.canRedo()) return;
        HexHistory.EditOp e = host.history.redo();
        HexEditorContentModelOps.splice(host, e.pos(), e.before().length, e.after());
        if (host.searchController != null) host.searchController.onDocumentChanged();
        host.nibbleHigh = true;
        if (host.adapter != null) host.adapter.notifyDataSetChanged();
        HexEditorSelectionOps.setCursor(host, e.pos(), true);
    }

    /**
     * Replaces the bytes starting at {@code pos} with {@code data} of any length:
     * shorter data shrinks the file, longer data grows it. The change is undoable
     * as a single operation.
     */
    static void writeBytesAt(HexEditorActivity host, long pos, byte[] data, Runnable extraUndoAction) {
        replaceBytesAt(host, pos, Math.min(data.length, Math.max(0, host.size - pos)), data);
    }

    public static void replaceBytesAt(HexEditorActivity host, long pos, long oldLength, byte[] data) {
        if (host.readOnly || host.busy) { HexEditorSetupOps.feedback(host, R.string.hex_read_only); return; }
        if (data.length > host.MAX_MENU_BYTES || oldLength > host.MAX_MENU_BYTES) {
            HexEditorSetupOps.feedback(host, host.getString(R.string.hex_selection_too_large, host.MAX_MENU_BYTES / (1024 * 1024)));
            return;
        }
        if (data.length == 0 && oldLength == 0) return;
        pos = Math.max(0, Math.min(pos, host.size));
        byte[] before = HexEditorContentModelOps.readRange(host, pos, pos + oldLength);
        HexEditorContentModelOps.splice(host, pos, before.length, data);
        if (host.searchController != null) host.searchController.onDocumentChanged();
        host.history.push(pos, before, data);
        host.nibbleHigh = true;
        if (host.adapter != null) {
            if (before.length != data.length) {
                host.adapter.notifyDataSetChanged();
            } else {
                HexEditorSelectionOps.refreshRange(host, pos, pos + data.length - 1, -1, -1);
            }
        }
        HexEditorSelectionOps.setCursor(host, Math.min(pos + data.length, Math.max(0, host.size - 1)), false);
        HexEditorSelectionOps.updateStatus(host);
    }
}
