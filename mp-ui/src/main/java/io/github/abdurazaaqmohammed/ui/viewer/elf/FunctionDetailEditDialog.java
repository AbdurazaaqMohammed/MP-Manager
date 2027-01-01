package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.IOException;
import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.re.api.ElfPatch;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.domain.viewer.nativecode.ArmInstruction;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.Exceptions;

/**
 * Edit instructions dialog for FunctionDetailActivity.
 * Extracted from FunctionDetailActivity. W-13 pass 1 (R11).
 */
final class FunctionDetailEditDialog {

    void showEditInstructionsDialog(FunctionDetailActivity activity) {
        ArmInstruction target = null;
        if (activity.selectedInstructionVa > 0) {
            int idx = activity.findInstructionIndex(activity.selectedInstructionVa);
            if (idx >= 0) target = activity.instructions.get(idx);
        }
        if (target == null && !activity.instructions.isEmpty()) {
            target = activity.instructions.get(0);
        }
        showEditInstructionsDialog(activity, target);
    }

    void showEditInstructionsDialog(FunctionDetailActivity activity, ArmInstruction targetInst) {
        long targetVa = targetInst != null ? targetInst.address
                : (activity.selectedInstructionVa > 0 ? activity.selectedInstructionVa : activity.functionVa);
        long baseOff = activity.currentFunction != null ? activity.currentFunction.fileOffset : activity.functionOffset;
        long baseVa = activity.currentFunction != null ? activity.currentFunction.vaddr : activity.functionVa;
        long targetOff = (baseOff >= 0 && targetVa >= baseVa) ? (baseOff + (targetVa - baseVa)) : baseOff;
        final boolean arm64Mode = activity.isArm64;
        final boolean thumbEdit = !activity.isArm64 && activity.currentFunction != null && activity.currentFunction.isThumb;
        final int maxBytes = arm64Mode ? 4 : (targetInst != null && targetInst.rawBytes != null
                && targetInst.rawBytes.length > 0 ? targetInst.rawBytes.length
                : (thumbEdit ? 2 : 4));
        String initialAsm;
        if (arm64Mode) {
            initialAsm = targetInst != null && targetInst.fullAsm != null
                    && !targetInst.fullAsm.isEmpty()
                    ? activity.formatDartStyleAsm(targetInst.fullAsm, activity.functionIsDart)
                    : "nop";
        } else {
            initialAsm = formatDataFallbackInitial(targetInst, maxBytes);
        }
        final long editVa = targetVa;
        final long editOff = targetOff;

        MaterialAlertDialogBuilder b = BaseDialog.builder(activity);
        b.setTitle(activity.getString(R.string.so_editor_dialog_edit_title));
        String offsetText = editOff < 0 ? "n/a" : activity.formatHex(editOff);
        b.setMessage(activity.getString(R.string.so_editor_dialog_edit_subtitle) + "\n"
                + String.format(Locale.US, "VA %s · OFF %s", activity.formatHex(editVa), offsetText));

        Context dialogContext = b.getContext();
        LinearLayout body = new LinearLayout(dialogContext);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(activity.dp(18), activity.dp(6), activity.dp(18), activity.dp(4));

        TextInputLayout field = MpFields.outlinedText(dialogContext,
                activity.getString(R.string.so_editor_dialog_edit_field), null, false);
        TextInputEditText input = (TextInputEditText) field.getEditText();
        if (input != null) {
            input.setTypeface(Typeface.MONOSPACE);
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            input.setText(initialAsm);
            input.setSelection(initialAsm.length());
        }
        body.addView(field);

        final int normalHelpColor = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        final int errorColor = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorError, Color.TRANSPARENT);
        final int okColor = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        // Plain-language semantic description, or a validation error.
        TextView helperTv = new TextView(dialogContext);
        helperTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        helperTv.setTextColor(normalHelpColor);
        helperTv.setPadding(activity.dp(2), activity.dp(8), activity.dp(2), activity.dp(8));
        AppFont.applyTo(helperTv);
        body.addView(helperTv);

        // Checkbox "Fill remaining bytes with NOPs" + byte budget indicator on right.
        LinearLayout optsRow = new LinearLayout(dialogContext);
        optsRow.setOrientation(LinearLayout.HORIZONTAL);
        optsRow.setGravity(Gravity.CENTER_VERTICAL);

        MaterialCheckBox nopFill = MpFields.checkBox(dialogContext,
                activity.getString(R.string.so_editor_edit_fill_nops), true, null);
        nopFill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        nopFill.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView budgetTv = new TextView(dialogContext);
        budgetTv.setText(maxBytes + "/" + maxBytes + " B");
        budgetTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        budgetTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        budgetTv.setTextColor(okColor);
        optsRow.addView(nopFill);
        optsRow.addView(budgetTv);
        body.addView(optsRow);

        b.setView(body);

        final AlertDialog[] dialogRef = new AlertDialog[1];
        final boolean[] valid = new boolean[]{false};
        final Runnable updateState = () -> {
            String txt = input == null || input.getText() == null
                    ? "" : input.getText().toString().trim();
            byte[] assembled = null;
            String err = null;
            if (txt.isEmpty()) {
                err = activity.getString(R.string.so_editor_edit_empty);
            } else {
                try {
                    assembled = assembleEditBytes(txt, editVa, maxBytes,
                            nopFill.isChecked(), arm64Mode, thumbEdit);
                } catch (IOException e) {
                    err = e.getMessage();
                }
            }
            boolean fits = assembled != null;
            if (fits) {
                budgetTv.setText(assembled.length + "/" + maxBytes + " B");
                budgetTv.setTextColor(okColor);
                String help = arm64Mode ? activity.describeInstructionSemantics(txt)
                        : activity.getString(R.string.so_editor_edit_data_only);
                helperTv.setText(help);
                helperTv.setTextColor(normalHelpColor);
            } else {
                budgetTv.setText("?/" + maxBytes + " B");
                budgetTv.setTextColor(errorColor);
                helperTv.setText(err == null ? "" : err);
                helperTv.setTextColor(errorColor);
            }
            valid[0] = fits;
            AlertDialog dlg = dialogRef[0];
            if (dlg != null) {
                Button okBtn = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
                if (okBtn != null) okBtn.setEnabled(fits);
            }
        };

        b.setPositiveButton(activity.getString(R.string.so_editor_dialog_edit_ok), (d, w) -> {
            if (!valid[0]) return;
            if (editOff < 0 || activity.soPath == null) {
                MpFeedback.show(activity, activity.getString(R.string.so_editor_edit_no_offset), activity.bottomBar);
                return;
            }
            String instText = input == null || input.getText() == null
                    ? "" : input.getText().toString().trim();
            try {
                byte[] bytes = assembleEditBytes(instText, editVa, maxBytes,
                        nopFill.isChecked(), arm64Mode, thumbEdit);
                queueInstructionPatch(activity, editOff, bytes, instText);
                d.dismiss();
            } catch (Exception e) {
                MpFeedback.show(activity, Exceptions.briefMessage(e), activity.bottomBar);
            }
        });
        b.setNegativeButton(activity.getString(R.string.so_editor_dialog_edit_cancel),
                (d, w) -> d.dismiss());

        AlertDialog dialog = DialogUtil.showStyled(b, true);
        dialogRef[0] = dialog;
        updateState.run();

        nopFill.setOnCheckedChangeListener((buttonView, isChecked) -> updateState.run());
        if (input != null) {
            input.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    updateState.run();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
    }

    private static String formatDataFallbackInitial(ArmInstruction inst, int maxBytes) {
        if (inst != null && inst.rawBytes != null && inst.rawBytes.length > 0) {
            byte[] raw = inst.rawBytes;
            if (raw.length == 2) {
                int value = (raw[0] & 0xFF) | ((raw[1] & 0xFF) << 8);
                return String.format(Locale.US, ".hword 0x%04X", value);
            }
            if (raw.length == 4) {
                int value = (raw[0] & 0xFF) | ((raw[1] & 0xFF) << 8)
                        | ((raw[2] & 0xFF) << 16) | ((raw[3] & 0xFF) << 24);
                return String.format(Locale.US, ".word 0x%08X", value);
            }
            return FunctionDetailActivity.port().bytesToHex(raw);
        }
        return maxBytes == 2 ? ".hword 0x0000" : ".word 0x00000000";
    }

    /**
     * Assembles ARM64 instructions, or parses .word/.inst/raw hex bytes for
     * ARM32 and Thumb through the inspection port. Failures throw IOException
     * carrying the assembler diagnostic message.
     */
    private static byte[] assembleEditBytes(String text, long pc, int maxBytes, boolean nopFill,
                                            boolean arm64, boolean thumb)
            throws IOException {
        return FunctionDetailActivity.port().assembleInstructionBytes(text, pc, maxBytes, nopFill, arm64, thumb);
    }

    void queueInstructionPatch(FunctionDetailActivity activity, long offset, byte[] replacement, String instText)
            throws IOException {
        if (activity.soPath == null) throw new IOException("Source file is missing");
        File source = new File(activity.soPath);
        if (!source.isFile()) throw new IOException("Source file is missing");
        byte[] current = new byte[replacement.length];
        try (RandomAccessFile raf = new RandomAccessFile(source, "r")) {
            if (offset < 0 || offset > raf.length() - replacement.length) {
                throw new IOException("Patch exceeds end of file");
            }
            raf.seek(offset);
            raf.readFully(current);
        }
        long start = offset;
        long end = offset + replacement.length;
        List<ElfPatch> overlapping = new ArrayList<>();
        for (ElfPatch existing : activity.patchQueue.all()) {
            if (existing.offset < end && start < existing.endOffset()) {
                overlapping.add(existing);
            }
        }
        if (Arrays.equals(current, replacement)) {
            for (ElfPatch existing : overlapping) {
                activity.patchQueue.remove(existing.id);
                SOEditorShared.recordPatchRemove(activity.patchUndoStack, activity.patchRedoStack, existing);
            }
            activity.updateSaveButtonState();
            activity.updateOverlaySaveButton();
            if (activity.changesListContainer != null) activity.renderChangesList();
            MpFeedback.show(activity, activity.getString(R.string.so_editor_patch_no_change), activity.bottomBar);
            return;
        }
        for (ElfPatch existing : overlapping) {
            activity.patchQueue.remove(existing.id);
            SOEditorShared.recordPatchRemove(activity.patchUndoStack, activity.patchRedoStack, existing);
        }
        String oneLine = instText.replace('\n', ' ').replace('\r', ' ').trim();
        if (oneLine.length() > 64) oneLine = oneLine.substring(0, 61) + "...";
        String label = String.format(Locale.US, "0x%X · %s", offset, oneLine);
        ElfPatch added = activity.patchQueue.add(source, offset, replacement, label);
        SOEditorShared.recordPatchAdd(activity.patchUndoStack, activity.patchRedoStack, added);
        activity.updateSaveButtonState();
        activity.updateOverlaySaveButton();
        if (activity.changesListContainer != null) activity.renderChangesList();
        MpFeedback.show(activity, activity.getString(R.string.so_editor_patch_added, oneLine), activity.bottomBar);
    }
}
