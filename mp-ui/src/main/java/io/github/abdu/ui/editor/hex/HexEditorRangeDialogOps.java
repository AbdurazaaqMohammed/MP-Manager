package io.github.abdu.ui.editor.hex;

import android.content.Context;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import io.github.abdu.domain.editor.hex.HexFormatRules;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.UiFields;

// HexEditorActivity Select-range dialog and offset format/parse helpers. Bodies move verbatim from HexEditorActivity.
public final class HexEditorRangeDialogOps {
    private HexEditorRangeDialogOps() {}

    /**
     * MT-style quick select: start address plus either a length or an end
     * address ("Use Start address + Length" unchecked switches the field),
     * each field interpreted in hex or decimal.
     */
    static void showSelectRangeDialog(HexEditorActivity host) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        Context dc = builder.getContext();
        LinearLayout container = new LinearLayout(dc);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = HexEditorInspectorOps.dp(host, 16);
        container.setPadding(pad, pad, pad, 0);

        final EditText etStart = new EditText(dc);
        etStart.setHint(host.getString(R.string.hex_start_offset));
        AppFont.applyTo(etStart);
        final EditText etLength = new EditText(dc);
        etLength.setHint(host.getString(R.string.hex_length));
        AppFont.applyTo(etLength);

        final CheckBox cbStartLen = new CheckBox(dc);
        cbStartLen.setText(R.string.hex_use_start_plus_length);
        cbStartLen.setChecked(true);
        final CheckBox cbHex = new CheckBox(dc);
        cbHex.setText(R.string.hex_hexadecimal);
        cbHex.setChecked(true);

        container.addView(UiFields.wrap(etStart, 0));
        container.addView(UiFields.wrap(etLength, 0));
        container.addView(cbStartLen);
        container.addView(cbHex);

        final boolean[] reformatting = {false};
        etStart.setText(formatOffset(host.cursorPos, true));
        etLength.setText("1");

        // Reformat both fields when the number base changes so a half-typed
        // address survives the toggle.
        cbHex.setOnCheckedChangeListener((b, hex) -> {
            if (reformatting[0]) return;
            try {
                long start = parseOffset(etStart.getText().toString(), !hex);
                long len = parseOffset(etLength.getText().toString(), !hex);
                reformatting[0] = true;
                etStart.setText(formatOffset(start, hex));
                etLength.setText(formatOffset(len, hex));
                reformatting[0] = false;
            } catch (Exception ignored) {
            }
        });

        // Switching between length and end converts the value so the visible
        // range stays the same (start=100, len=8 becomes end=107).
        cbStartLen.setOnCheckedChangeListener((b, useLength) -> {
            if (reformatting[0]) return;
            try {
                boolean hex = cbHex.isChecked();
                long start = parseOffset(etStart.getText().toString(), hex);
                long value = parseOffset(etLength.getText().toString(), hex);
                long converted = useLength ? value - start + 1 : start + value - 1;
                if (converted < 0) converted = 0;
                reformatting[0] = true;
                etLength.setText(formatOffset(converted, hex));
                etLength.setHint(host.getString(useLength ? R.string.hex_length : R.string.hex_end_offset));
                reformatting[0] = false;
            } catch (Exception ignored) {
            }
        });

        AlertDialog dialog = DialogUtil.showHorizontal(builder
                .setTitle(host.getString(R.string.hex_select_range))
                .setView(container)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    try {
                        boolean hex = cbHex.isChecked();
                        long start = parseOffset(etStart.getText().toString(), hex);
                        long end = cbStartLen.isChecked()
                                ? start + parseOffset(etLength.getText().toString(), hex) - 1
                                : parseOffset(etLength.getText().toString(), hex);
                        if (start < 0 || end < start) {
                            HexEditorSetupOps.feedback(host, host.getString(R.string.hex_invalid_range));
                            return;
                        }
                        HexEditorSelectionOps.setSelectionRange(host, start, end);
                        HexEditorSelectionOps.setCursor(host, start, true);
                    } catch (Exception e) {
                        HexEditorSetupOps.feedback(host, host.getString(R.string.hex_invalid_range));
                    }
                }));
        HexEditorSetupOps.applyDialogChrome(dialog);
    }

    public static String formatOffset(long value, boolean hex) {
        return hex ? HexFormatRules.defaultInstance.formatOffsetHex(value) : String.valueOf(value);
    }

    public static long parseOffset(String text, boolean hex) throws NumberFormatException {
        String t = text == null ? "" : text.trim();
        if (t.isEmpty()) throw new NumberFormatException("empty");
        return hex ? Long.parseLong(t, 16) : Long.parseLong(t);
    }
}
