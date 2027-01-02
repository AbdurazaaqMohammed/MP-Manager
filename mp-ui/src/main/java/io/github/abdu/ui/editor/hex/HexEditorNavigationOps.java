// HexEditorActivity Goto dialog, discard-and-finish confirmation, minimize title, back handling, enable editing, parked-document restore, search accessors and jump, highlight and primary theme color lookups. Bodies move verbatim from HexEditorActivity.
package io.github.abdu.ui.editor.hex;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.io.File;
import java.util.Locale;

public final class HexEditorNavigationOps {

    private HexEditorNavigationOps() {
    }

    static void showGotoDialog(HexEditorActivity host) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dialogContext = builder.getContext();
        TextInputLayout gotoField = MpFields.outlinedText(dialogContext,
                host.getString(R.string.hex_offset_hint), null, false);
        EditText input = gotoField.getEditText();
        input.setText(String.format(Locale.US, "%X", host.cursorPos));
        DialogUtil.showStyled(builder
                .setTitle(host.getString(R.string.hex_go_offset))
                .setView(gotoField)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        long target = Long.parseLong(input.getText().toString().trim(), 16);
                        HexEditorSelectionOps.setCursor(host, Math.min(target, Math.max(0, host.size - 1)), true);
                    } catch (NumberFormatException ignored) {
                        HexEditorSetupOps.feedback(host, host.getString(R.string.hex_invalid_offset));
                    }
                }));
    }

    static void confirmDiscardAndFinish(HexEditorActivity host) {
        if (host.busy) return;
        if (!HexEditorSaveOps.hasUnsavedChanges(host)) {
            host.finish();
            return;
        }
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(host.getString(R.string.hex_unsaved))
                .setMessage(host.getString(R.string.hex_discard_unsaved))
                .setNegativeButton(R.string.minimize, (d, w) ->
                        MinimizedEditors.minimize(host, R.string.hex_editor, getHexMinimizeTitle(host)))
                .setPositiveButton(R.string.save, (d, w) -> HexEditorSaveOps.saveChanges(host, true))
                .setNeutralButton(R.string.delete, (d, w) -> host.finish()));
    }

    static String getHexMinimizeTitle(HexEditorActivity host) {
        if (host.file == null) return null;
        String name = host.file.getName();
        String parent = null;
        Intent intent = host.getIntent();
        if (intent != null) {
            String zf = intent.getStringExtra("zf");
            if (zf == null) zf = intent.getStringExtra("zipFilePath");
            if (zf == null) zf = intent.getStringExtra("apkPath");
            if (zf != null && !zf.isEmpty()) parent = new File(zf).getName();
        }
        if (parent == null) {
            if (host.rootOriginalPath != null && !host.rootOriginalPath.isEmpty()) {
                File rParent = new File(host.rootOriginalPath).getParentFile();
                if (rParent != null && !TextUtils.isEmpty(rParent.getName())) parent = rParent.getName();
            } else if (host.file.getParentFile() != null && !TextUtils.isEmpty(host.file.getParentFile().getName())) {
                parent = host.file.getParentFile().getName();
            }
        }
        return MinimizedEditors.formatTitle(name, parent);
    }

    /** Shared by the toolbar up-arrow and the system back gesture. */
    static void handleBack(HexEditorActivity host) {
        host.onBackPressed();
    }

    static void enableEditing(HexEditorActivity host) {
        if (host.busy) return;
        if (!host.writable) { HexEditorSetupOps.feedback(host, R.string.hex_read_only); return; }
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(host)
                .setTitle(R.string.editor_enable_editing)
                .setMessage(R.string.editor_enable_large_editing_warning)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    host.readOnly = false;
                    HexEditorSetupOps.setupKeypad(host);
                    host.findViewById(R.id.hexKeypad).setVisibility(View.VISIBLE);
                    host.invalidateOptionsMenu();
                    HexEditorSelectionOps.updateStatus(host);
                }));
    }

    static void restoreDocument(HexEditorActivity host, ParkedHexState parked) {
        host.mods.clear();
        host.mods.putAll(parked.mods);
        host.structural = parked.structural;
        host.originalSize = parked.originalSize;
        host.size = parked.size;
        host.chunks.clear();
        host.chunks.addAll(parked.chunks);
        if (host.structural) HexEditorContentModelOps.rebuildIndex(host);
        host.history.restore(parked.history);
        host.cursorPos = parked.cursorPos;
        host.nibbleHigh = parked.nibbleHigh;
        host.selStart = parked.selStart;
        host.selEnd = parked.selEnd;
        host.pendingRootWrite = parked.pendingRootWrite;
        host.readOnly = parked.readOnly;
        host.viewport.resize(host.size);
    }

    public static long searchDocumentSize(HexEditorActivity host) {
        return host.size;
    }

    public static long searchCursor(HexEditorActivity host) {
        return host.cursorPos;
    }

    public static boolean searchReadOnly(HexEditorActivity host) {
        return host.readOnly;
    }

    public static boolean searchBusy(HexEditorActivity host) {
        return host.busy;
    }

    public static void notifySearchHighlightsChanged(HexEditorActivity host) {
        if (host.adapter != null) host.adapter.notifyDataSetChanged();
    }

    public static void searchJumpTo(HexEditorActivity host, long pos) {
        long old = host.cursorPos;
        host.cursorPos = Math.max(0, Math.min(pos, Math.max(0, host.size - 1)));
        host.nibbleHigh = true;
        boolean windowChanged = host.viewport.ensureVisible(host.cursorPos);
        if (windowChanged) {
            if (host.adapter != null) host.adapter.notifyDataSetChanged();
            host.layoutManager.scrollToPositionWithOffset(host.viewport.position(host.cursorPos),
                    (int) (host.getResources().getDisplayMetrics().density * 80));
        } else {
            HexEditorSelectionOps.refreshRows(host, old, host.cursorPos);
            if (host.recycler != null) host.recycler.smoothScrollToPosition(host.viewport.position(host.cursorPos));
        }
        HexEditorSelectionOps.updateStatus(host);
        notifySearchHighlightsChanged(host);
    }

    static int getSearchMatchColor(HexEditorActivity host) {
        return MaterialColors.getColor(host,
                com.google.android.material.R.attr.colorTertiaryContainer, 0xFFFFF59D);
    }

    static int getOnSearchMatchColor(HexEditorActivity host) {
        return MaterialColors.getColor(host,
                com.google.android.material.R.attr.colorOnTertiaryContainer, Color.BLACK);
    }

    static int getPrimaryColor(HexEditorActivity host) {
        return MaterialColors.getColor(host, android.R.attr.colorPrimary, Color.BLUE);
    }

    static int getOnPrimaryColor(HexEditorActivity host) {
        return MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnPrimary, Color.WHITE);
    }

    static int getPrimaryContainerColor(HexEditorActivity host) {
        return MaterialColors.getColor(host, com.google.android.material.R.attr.colorPrimaryContainer, Color.LTGRAY);
    }
}
