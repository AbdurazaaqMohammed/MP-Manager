package io.github.abdu.ui.editor.hex;

import android.content.Intent;
import android.net.Uri;
import androidx.appcompat.app.AlertDialog;
import io.github.abdu.app.UiPortsEditor;
import io.github.abdu.domain.editor.hex.HexFileStore;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.DeadManWarningDialog;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.editor.core.EditorSaveState;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferCancelledException;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.util.misc.ErrorUtil;
import io.github.abdu.util.misc.HexPageCache;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// HexEditorActivity Save flow: dirty checks, root/file write confirmation, save observer, progress dismissal, revert. Bodies move verbatim from HexEditorActivity.
public final class HexEditorSaveOps {
    private HexEditorSaveOps() {}

    static void saveChanges(HexEditorActivity host) {
        saveChanges(host, false);
    }

    static void saveChanges(HexEditorActivity host, boolean finishAfterSave) {
        if (host.busy) return;
        if (!hasUnsavedChanges(host)) {
            if (finishAfterSave) host.finish();
            return;
        }
        if (host.readOnly) {
            if (!finishAfterSave) HexEditorSetupOps.feedback(host, host.getString(R.string.hex_read_only));
            else host.finish();
            return;
        }
        boolean needsConfirm = UiPortsEditor.hexFileStore().needsWriteConfirm(host.rootOriginalPath);
        String target = host.rootOriginalPath != null ? host.rootOriginalPath
                : (host.file != null ? host.file.getAbsolutePath() : null);
        if (DeadManWarningDialog.guardSystemWrite(host, target, needsConfirm,
                () -> saveChangesRoot(host, null, finishAfterSave))) {
            return;
        }
        saveChangesRoot(host, null, finishAfterSave);
    }

    static boolean hasUnsavedChanges(HexEditorActivity host) {
        return !host.mods.isEmpty() || host.structural || host.pendingRootWrite;
    }

    static void saveChangesRoot(HexEditorActivity host, Runnable onSaved) {
        saveChangesRoot(host, onSaved, false);
    }

    static void saveChangesRoot(HexEditorActivity host, Runnable onSaved, boolean finishAfterSave) {
        if (host.busy || !AppExecutors.isActivityAlive(host)) return;
        HexEditorActivity.SaveState owner = host.saveState;
        ParkedHexState document = (ParkedHexState) host.createParkedStateForMinimize();
        owner.document = document;
        owner.localCommitted = false;
        HexFileStore store = UiPortsEditor.hexFileStore();
        File target = host.file;
        String original = host.rootOriginalPath;
        Intent result = new Intent().setData(Uri.fromFile(target));
        String archive = host.getIntent().getStringExtra("zipFilePath");
        if (archive == null) archive = host.getIntent().getStringExtra("zf");
        String entry = host.getIntent().getStringExtra("zipEntryPath");
        if (archive != null) result.putExtra("zipFilePath", archive);
        if (entry != null) result.putExtra("zipEntryPath", entry);
        owner.start(() -> {
            if (owner.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw new TransferCancelledException("Hex save cancelled");
            }
            store.backupForSave(target, original);
            if (owner.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw new TransferCancelledException("Hex save cancelled");
            }
            if (document.structural) {
                int count = document.chunks.size();
                List<Long> sourceOffsets = new ArrayList<>(count);
                List<Long> lengths = new ArrayList<>(count);
                List<byte[]> memoryBlocks = new ArrayList<>(count);
                List<Integer> memoryOffsets = new ArrayList<>(count);
                for (Chunk c : document.chunks) {
                    sourceOffsets.add(c.memory ? 0L : c.origOffset);
                    lengths.add(c.length);
                    memoryBlocks.add(c.memory ? c.data : null);
                    memoryOffsets.add(c.memory ? c.dataOffset : 0);
                }
                store.rebuildFile(target, sourceOffsets, lengths, memoryBlocks, memoryOffsets);
            } else {
                List<Long> offsets = new ArrayList<>(document.mods.size());
                byte[] values = new byte[document.mods.size()];
                int i = 0;
                for (Map.Entry<Long, Integer> change : document.mods.entrySet()) {
                    offsets.add(change.getKey());
                    values[i++] = (byte) (change.getValue() & 0xFF);
                }
                store.writeBytes(target, offsets, values);
            }
            if (owner.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw new TransferCancelledException("Hex save cancelled");
            }
            owner.localCommitted = true;
            store.writeBack(target, original);
            return result;
        }, onSaved, finishAfterSave);
    }

    static void onSaveChanged(HexEditorActivity host) {
        if (!AppExecutors.isActivityAlive(host)) return;
        if (host.saveState.result() != null) host.setEditorResult(757, host.saveState.result());
        if (host.saveState.isSaving()) {
            host.busy = true;
            if (host.activeSaveProgress == null) {
                host.activeSaveProgress = new ProgressManager(host, true)
                        .setOperation(R.string.saving)
                        .setText(host.getString(R.string.saving))
                        .setCancellable(true)
                        .onCancel(host.saveState::cancel)
                        .setHideable(false)
                        .show();
            }
            return;
        }
        EditorSaveState.Completion completion = host.saveState.takeCompletion();
        if (completion == null) return;
        host.busy = false;
        dismissSaveProgress(host, host.activeSaveProgress);
        try {
            if (completion.error == null || host.saveState.localCommitted) {
                // Structural saves replace the inode; the recreated editor may
                // have opened its read handle before the worker committed it.
                if (host.raf != null) host.raf.close();
                host.raf = new RandomAccessFile(host.file, host.writable ? "rw" : "r");
                host.pageCache = new HexPageCache(host.raf.getChannel());
                host.originalSize = host.raf.length();
                HexEditorContentModelOps.resetChunks(host);
                if (host.searchController != null) host.searchController.onDocumentChanged();
                host.pendingRootWrite = completion.error != null && host.rootOriginalPath != null;
                host.history.clear();
            }
            if (host.adapter != null) host.adapter.notifyDataSetChanged();
            HexEditorSelectionOps.updateStatus(host);
            if (completion.error != null) {
                if (TransferCancelledException.isCancellation(completion.error)) {
                    HexEditorSetupOps.feedback(host, R.string.cancelled);
                } else {
                    new ErrorUtil(host).showError(completion.error);
                }
            } else {
                HexEditorSetupOps.feedback(host, R.string.saved);
                completion.notifySaved();
                if (completion.finishAfterSave) host.finish();
            }
        } catch (IOException error) {
            new ErrorUtil(host).showError(error);
        }
        host.saveState.document = null;
    }

    static void dismissSaveProgress(HexEditorActivity host, ProgressManager pm) {
        if (host.activeSaveProgress == pm) host.activeSaveProgress = null;
        if (pm != null) {
            try {
                pm.onFinished();
                pm.dismiss();
            } catch (Throwable ignored) {
            }
        }
    }

    static void revertChanges(HexEditorActivity host) {
        if (host.busy) return;
        if (!hasUnsavedChanges(host)) return;
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(host.getString(R.string.hex_revert))
                .setMessage(host.getString(R.string.hex_revert_msg))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    HexEditorContentModelOps.resetChunks(host);
                    if (host.searchController != null) host.searchController.onDocumentChanged();
                    host.history.clear();
                    host.nibbleHigh = true;
                    HexEditorSelectionOps.clearSelection(host);
                    if (host.adapter != null) host.adapter.notifyDataSetChanged();
                    HexEditorSelectionOps.setCursor(host, Math.min(host.cursorPos, Math.max(0, host.size - 1)), false);
                    HexEditorSelectionOps.updateStatus(host);
                }));
    }
}
