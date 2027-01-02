package io.github.abdu.ui.editor.hex;

// HexEditorActivity Inspector panel build, update, dp conversion, unsigned read. Bodies move verbatim from HexEditorActivity.

import android.graphics.Color;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;

public final class HexEditorInspectorOps {

    private HexEditorInspectorOps() {
    }

    static void setupInspector(HexEditorActivity host) {
        host.inspectorRawHex = host.inspectorPanel.findViewById(R.id.inspectorRawHex);
        LinearLayout rows = host.inspectorPanel.findViewById(R.id.inspectorRows);
        host.inspectorBigEndian = host.inspectorPanel.findViewById(R.id.inspectorBigEndian);
        host.inspectorBigEndian.setOnCheckedChangeListener((b, checked) -> updateInspector(host));

        String[] labels = {"Int8 (Signed)", "UInt8 (Unsigned)", "Int16", "UInt16", "Int16 LE",
                "Int32", "UInt32", "Int32 LE", "Int64", "UInt64", "Float32", "Double", "Binary (8-bit)", "ASCII"};
        host.inspectorValues = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView label = new TextView(host);
            label.setText(labels[i]);
            label.setTextColor(MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurface, Color.WHITE));
            label.setTextSize(16);
            label.setPadding(0, dp(host, 8), 0, dp(host, 2));
            rows.addView(label);

            TextView value = new TextView(host);
            value.setTextColor(MaterialColors.getColor(host, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
            value.setTextDirection(View.TEXT_DIRECTION_LTR);
            value.setTextSize(14);
            value.setTextIsSelectable(true);
            value.setPadding(0, 0, 0, dp(host, 4));
            rows.addView(value);
            host.inspectorValues[i] = value;
        }
    }

    public static int dp(HexEditorActivity host, int v) {
        return (int) (v * host.getResources().getDisplayMetrics().density + 0.5f);
    }

    static void updateInspector(HexEditorActivity host) {
        if (host.inspectorValues == null || host.inspectorPanel == null || host.inspectorPanel.getVisibility() != View.VISIBLE) return;
        boolean be = host.inspectorBigEndian.isChecked();
        int[] b = new int[8];
        for (int i = 0; i < 8; i++) b[i] = HexEditorContentModelOps.readByte(host, host.cursorPos + i);

        HexDataDecoder.DecodedValues d = HexDataDecoder.decode(host.cursorPos, b, be);
        host.inspectorRawHex.setText(d.offsetHexAndDec);
        setInspectorValue(host, 0, d.int8);
        setInspectorValue(host, 1, d.uint8);
        setInspectorValue(host, 2, d.int16);
        setInspectorValue(host, 3, d.uint16);
        setInspectorValue(host, 4, d.int16Le);
        setInspectorValue(host, 5, d.int32);
        setInspectorValue(host, 6, d.uint32);
        setInspectorValue(host, 7, d.int32Le);
        setInspectorValue(host, 8, d.int64);
        setInspectorValue(host, 9, d.uint64);
        setInspectorValue(host, 10, d.float32);
        setInspectorValue(host, 11, d.float64);
        setInspectorValue(host, 12, d.binary8);
        setInspectorValue(host, 13, d.ascii);
    }

    static void setInspectorValue(HexEditorActivity host, int index, String value) {
        host.inspectorValues[index].setText(value != null ? value : "—");
    }

    static long unsigned(int[] b, int off, int len, boolean bigEndian) {
        long v = 0;
        for (int i = 0; i < len; i++) {
            int by = b[off + i];
            if (by < 0) return v;
            v |= (by & 0xFFL) << (8 * (bigEndian ? len - 1 - i : i));
        }
        return v;
    }
}
