package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.google.android.material.checkbox.MaterialCheckBox;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.re.api.ElfPatch;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.util.Exceptions;

/**
 * Pending patch queue, changes overlay and save flow for FunctionDetailActivity.
 * Extracted from FunctionDetailActivity. W-13 pass 3.
 */
final class FunctionDetailPatchOps {

    static void undoLastPatchChange(FunctionDetailActivity activity) {
        SOEditorShared.undoLastPatchChange(activity.soPath, activity.patchQueue, activity.patchUndoStack, activity.patchRedoStack,
                msg -> MpFeedback.show(activity, msg, activity.bottomBar),
                activity.getString(R.string.so_editor_undo_done),
                e -> activity.getString(R.string.so_editor_undo_failed, Exceptions.briefMessage(e)),
                () -> {
                    updateSaveButtonState(activity);
                    updateOverlaySaveButton(activity);
                    renderChangesList(activity);
                });
    }

    static void redoLastPatchChange(FunctionDetailActivity activity) {
        SOEditorShared.redoLastPatchChange(activity.soPath, activity.patchQueue, activity.patchUndoStack, activity.patchRedoStack,
                msg -> MpFeedback.show(activity, msg, activity.bottomBar),
                activity.getString(R.string.so_editor_redo_done),
                e -> activity.getString(R.string.so_editor_redo_failed, Exceptions.briefMessage(e)),
                () -> {
                    updateSaveButtonState(activity);
                    updateOverlaySaveButton(activity);
                    renderChangesList(activity);
                });
    }

    static void updateSaveButtonState(FunctionDetailActivity activity) {
        SOEditorShared.updateSaveButtonState(activity, activity.saveBtn, activity.savingPatches, activity.patchQueue);
    }

    static void updateOverlaySaveButton(FunctionDetailActivity activity) {
        SOEditorShared.updateOverlaySaveButton(activity, activity.overlaySaveBtn, activity.savingPatches, activity.patchQueue);
    }

    static void showDetailOverflowMenu(FunctionDetailActivity activity, View anchor) {
        PopupMenus.show(anchor, menu -> {
            MenuItem undo = menu.add(0, 20, 0, activity.getString(R.string.so_editor_action_undo))
                    .setIcon(R.drawable.hex_undo_24px);
            undo.setEnabled(!activity.patchUndoStack.isEmpty());
            MenuItem redo = menu.add(0, 21, 1, activity.getString(R.string.so_editor_action_redo))
                    .setIcon(R.drawable.hex_redo_24px);
            redo.setEnabled(!activity.patchRedoStack.isEmpty());
            String changesLabel = activity.getString(R.string.so_editor_action_changes);
            if (activity.patchQueue.size() > 0) changesLabel += " (" + activity.patchQueue.size() + ")";
            menu.add(0, 22, 2, changesLabel).setIcon(R.drawable.ic_history);
        }, item -> {
            switch (item.getItemId()) {
                case 20:
                    undoLastPatchChange(activity);
                    return true;
                case 21:
                    redoLastPatchChange(activity);
                    return true;
                case 22:
                    openChangesScreen(activity);
                    return true;
                default:
                    return false;
            }
        });
    }

    static void showChangesOverflowMenu(FunctionDetailActivity activity, View anchor) {
        PopupMenus.show(anchor, menu -> {
            MenuItem undo = menu.add(0, 20, 0, activity.getString(R.string.so_editor_action_undo))
                    .setIcon(R.drawable.hex_undo_24px);
            undo.setEnabled(!activity.patchUndoStack.isEmpty());
            MenuItem redo = menu.add(0, 21, 1, activity.getString(R.string.so_editor_action_redo))
                    .setIcon(R.drawable.hex_redo_24px);
            redo.setEnabled(!activity.patchRedoStack.isEmpty());
        }, item -> {
            switch (item.getItemId()) {
                case 20:
                    undoLastPatchChange(activity);
                    return true;
                case 21:
                    redoLastPatchChange(activity);
                    return true;
                default:
                    return false;
            }
        });
    }

    // ---- Changes overlay screen ----

    static LinearLayout createOverlayScaffold(FunctionDetailActivity activity, String sectionTitle, boolean useChangesMenu) {
        closeOverlayScreen(activity);
        LinearLayout screen = SOEditorShared.createOverlayScaffold(activity, sectionTitle,
                activity.soPath, 48, () -> closeOverlayScreen(activity),
                v -> {
                    if (useChangesMenu) showChangesOverflowMenu(activity, v);
                    else showDetailOverflowMenu(activity, v);
                },
                () -> confirmApplyPatches(activity),
                btn -> {
                    activity.overlaySaveBtn = btn;
                    updateOverlaySaveButton(activity);
                });
        activity.overlayScreenView = screen;
        return screen;
    }

    static void closeOverlayScreen(FunctionDetailActivity activity) {
        if (activity.overlayScreenView != null
                && activity.overlayScreenView.getParent() instanceof ViewGroup) {
            ((ViewGroup) activity.overlayScreenView.getParent()).removeView(activity.overlayScreenView);
        }
        activity.overlayScreenView = null;
        activity.changesListContainer = null;
        activity.changesEmptyView = null;
        activity.overlaySaveBtn = null;
    }

    static void openChangesScreen(FunctionDetailActivity activity) {
        LinearLayout screen = createOverlayScaffold(activity, activity.getString(R.string.so_editor_action_changes), true);
        SOEditorShared.openChangesScreen(activity, screen,
                activity.getString(R.string.so_editor_action_changes), activity.getString(R.string.so_editor_patch_empty),
                c -> activity.changesListContainer = c, v -> activity.changesEmptyView = v, () -> renderChangesList(activity));
    }

    static void renderChangesList(FunctionDetailActivity activity) {
        if (activity.changesListContainer == null) return;
        activity.changesListContainer.removeAllViews();
        List<ElfPatch> patches = activity.patchQueue.all();
        if (patches.isEmpty()) {
            if (activity.changesEmptyView != null) {
                activity.changesEmptyView.setText(R.string.so_editor_patch_empty);
                activity.changesListContainer.addView(activity.changesEmptyView);
            }
            return;
        }
        for (ElfPatch patch : patches) {
            MaterialCheckBox cb = MpFields.checkBox(activity, null, patch.enabled,
                    isChecked -> {
                        boolean prev = patch.enabled;
                        if (prev != isChecked) {
                            activity.patchQueue.setEnabled(patch.id, isChecked);
                            SOEditorShared.recordPatchToggle(activity.patchUndoStack, activity.patchRedoStack, patch, prev, isChecked);
                            updateSaveButtonState(activity);
                            updateOverlaySaveButton(activity);
                        }
                    });
            cb.setContentDescription(patch.label);

            activity.changesListContainer.addView(SOEditorShared.buildPatchRow(activity, cb,
                    activity.getString(R.string.so_editor_edited_message,
                            patch.label != null && !patch.label.isEmpty() ? patch.label : "Patch"),
                    String.format(Locale.US, "OFF %08X · %s",
                            patch.offset & 0xFFFFFFFFL, FunctionDetailActivity.port().bytesToHex(patch.replacement)),
                    activity.getString(R.string.so_editor_patch_delete), 48, v -> {
                        activity.patchQueue.remove(patch.id);
                        SOEditorShared.recordPatchRemove(activity.patchUndoStack, activity.patchRedoStack, patch);
                        updateSaveButtonState(activity);
                        updateOverlaySaveButton(activity);
                        renderChangesList(activity);
                    }));
        }
    }

    // ---- Save pending patches ----

    static void confirmApplyPatches(FunctionDetailActivity activity) {
        SOEditorShared.confirmApplyPatches(activity, activity.savingPatches, activity.patchQueue, activity.soPath, activity.bottomBar,
                () -> applyPatches(activity), DialogUtil::showStyled);
    }

    static void applyPatches(FunctionDetailActivity activity) {
        if (activity.savingPatches || activity.soPath == null) return;
        activity.savingPatches = true;
        updateSaveButtonState(activity);
        updateOverlaySaveButton(activity);
        final File target = new File(activity.soPath);
        final String rootOriginal = activity.originalPath;
        final List<ElfPatch> patches = new ArrayList<>(activity.patchQueue.enabled());
        MpFeedback.show(activity, activity.getString(R.string.saving), activity.bottomBar);
        SOEditorShared.savePatchesAsync(activity, target, rootOriginal, patches,
                (writeBackSource, patchesToVerify) ->
                        verifyPatchesOnDisk(writeBackSource, patchesToVerify),
                saved -> {
                    if (saved.localSaved()) {
                        verifyPatchesOnDisk(target, patches);
                    }
                    if (saved.rootDifferent()) {
                        File written = new File(rootOriginal);
                        if (written.isFile() && written.canRead()) {
                            verifyPatchesOnDisk(written, patches);
                        }
                    }
                },
                outcome -> {
                    activity.savingPatches = false;
                    if (outcome.error() != null) {
                        updateSaveButtonState(activity);
                        updateOverlaySaveButton(activity);
                        MpFeedback.show(activity,
                                activity.getString(R.string.so_editor_save_failed, outcome.error()), activity.bottomBar);
                    } else {
                        activity.patchQueue.clear();
                        activity.patchUndoStack.clear();
                        activity.patchRedoStack.clear();
                        activity.decompileCache.clear();
                        updateSaveButtonState(activity);
                        updateOverlaySaveButton(activity);
                        closeOverlayScreen(activity);
                        MpFeedback.show(activity, activity.getString(R.string.so_editor_saved_with_backup,
                                outcome.backupPath() == null ? "-" : outcome.backupPath()), activity.bottomBar);
                        if (activity.currentFunction != null) {
                            activity.loadFunctionCode(activity.currentFunction);
                        } else {
                            activity.startAnalysis();
                        }
                    }
                });
    }

    static void verifyPatchesOnDisk(File file, List<ElfPatch> patches)
            throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            for (ElfPatch p : patches) {
                byte[] actual = new byte[p.replacement.length];
                raf.seek(p.offset);
                raf.readFully(actual);
                if (!Arrays.equals(actual, p.replacement)) {
                    throw new IOException("Saved bytes do not match at 0x"
                            + Long.toHexString(p.offset));
                }
            }
        }
    }
}
