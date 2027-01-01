package io.github.abdurazaaqmohammed.ui.apk;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.theme.ThemeRegistry;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

public class PermissionsEditorHelper {

    private final Context context;

    private MaterialCheckBox ownerRead, ownerWrite, ownerExec;
    private MaterialCheckBox groupRead, groupWrite, groupExec;
    private MaterialCheckBox otherRead, otherWrite, otherExec;
    private MaterialCheckBox setUid, setGid, sticky;
    private TextView symbolicPreview;
    private EditText numericInput;

    public PermissionsEditorHelper(Context context) {
        this.context = context;
    }


    public String getSymbolicString() {
        StringBuilder sb = new StringBuilder();
        sb.append(ownerRead.isChecked() ? 'r' : '-');
        sb.append(ownerWrite.isChecked() ? 'w' : '-');
        if (setUid.isChecked() && ownerExec.isChecked()) sb.append('s');
        else if (ownerExec.isChecked()) sb.append('x');
        else sb.append(setUid.isChecked() ? 'S' : '-');

        sb.append(groupRead.isChecked() ? 'r' : '-');
        sb.append(groupWrite.isChecked() ? 'w' : '-');
        if (setGid.isChecked() && groupExec.isChecked()) sb.append('s');
        else if (groupExec.isChecked()) sb.append('x');
        else sb.append(setGid.isChecked() ? 'S' : '-');

        sb.append(otherRead.isChecked() ? 'r' : '-');
        sb.append(otherWrite.isChecked() ? 'w' : '-');
        if (sticky.isChecked() && otherExec.isChecked()) sb.append('t');
        else if (otherExec.isChecked()) sb.append('x');
        else sb.append(sticky.isChecked() ? 'T' : '-');

        return sb.toString();
    }

    public int getNumericValue() {
        int owner = (ownerRead.isChecked() ? 4 : 0) | (ownerWrite.isChecked() ? 2 : 0) | (ownerExec.isChecked() ? 1 : 0);
        int group = (groupRead.isChecked() ? 4 : 0) | (groupWrite.isChecked() ? 2 : 0) | (groupExec.isChecked() ? 1 : 0);
        int other = (otherRead.isChecked() ? 4 : 0) | (otherWrite.isChecked() ? 2 : 0) | (otherExec.isChecked() ? 1 : 0);
        int special = (setUid.isChecked() ? 4 : 0) | (setGid.isChecked() ? 2 : 0) | (sticky.isChecked() ? 1 : 0);
        return special * 1000 + owner * 100 + group * 10 + other;
    }

    public static String numericToSymbolic(String perms) {
        int[] bits = parseNumericPerms(perms);
        StringBuilder sb = new StringBuilder();
        sb.append((bits[0] & 4) != 0 ? 'r' : '-');
        sb.append((bits[0] & 2) != 0 ? 'w' : '-');
        if ((bits[3] & 4) != 0 && (bits[0] & 1) != 0) sb.append('s');
        else if ((bits[0] & 1) != 0) sb.append('x');
        else sb.append((bits[3] & 4) != 0 ? 'S' : '-');

        sb.append((bits[1] & 4) != 0 ? 'r' : '-');
        sb.append((bits[1] & 2) != 0 ? 'w' : '-');
        if ((bits[3] & 2) != 0 && (bits[1] & 1) != 0) sb.append('s');
        else if ((bits[1] & 1) != 0) sb.append('x');
        else sb.append((bits[3] & 2) != 0 ? 'S' : '-');

        sb.append((bits[2] & 4) != 0 ? 'r' : '-');
        sb.append((bits[2] & 2) != 0 ? 'w' : '-');
        if ((bits[3] & 1) != 0 && (bits[2] & 1) != 0) sb.append('t');
        else if ((bits[2] & 1) != 0) sb.append('x');
        else sb.append((bits[3] & 1) != 0 ? 'T' : '-');

        return sb.toString();
    }

    public static int[] parseNumericPerms(String perms) {
        int[] bits = new int[5];
        if (perms == null) return bits;
        String clean = perms.trim().replace(" ", "");
        // Index of the first digit that maps to the owner octal. A 4-digit mode
        // has a leading special-bits digit that must not be read as a digit group.
        int offset;
        if (clean.length() == 3) offset = 0;
        else if (clean.length() == 4) offset = 1;
        else return bits;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (c < '0' || c > '7') return new int[5];
            int target = i - offset;
            if (target < 0) {
                bits[3] = c - '0';
            } else if (target <= 2) {
                bits[target] = c - '0';
            } else {
                return new int[5];
            }
        }
        bits[4] = bits[3] * 1000 + bits[0] * 100 + bits[1] * 10 + bits[2];
        return bits;
    }

    private void setCheckboxesFromBits(int[] bits) {
        ownerRead.setChecked((bits[0] & 4) != 0);
        ownerWrite.setChecked((bits[0] & 2) != 0);
        ownerExec.setChecked((bits[0] & 1) != 0);
        groupRead.setChecked((bits[1] & 4) != 0);
        groupWrite.setChecked((bits[1] & 2) != 0);
        groupExec.setChecked((bits[1] & 1) != 0);
        otherRead.setChecked((bits[2] & 4) != 0);
        otherWrite.setChecked((bits[2] & 2) != 0);
        otherExec.setChecked((bits[2] & 1) != 0);
        setUid.setChecked((bits[3] & 4) != 0);
        setGid.setChecked((bits[3] & 2) != 0);
        sticky.setChecked((bits[3] & 1) != 0);
    }

    private MaterialCheckBox createPermCheckbox(int checkedBit) {
        MaterialCheckBox cb = MpFields.checkBox(context, null, checkedBit != 0, null);
        cb.setMinWidth(0);
        cb.setMinimumWidth(0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(54), ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        cb.setLayoutParams(lp);
        return cb;
    }

    private LinearLayout createPermRow(String label, MaterialCheckBox read, MaterialCheckBox write,
                                       MaterialCheckBox exec) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(2), 0, dp(2));

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextSize(13);
        AppFont.applyTo(labelView);
        labelView.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurfaceVariant, labelView.getCurrentTextColor()));
        labelView.setPadding(dp(8), 0, dp(4), 0);
        labelView.setLayoutParams(new LinearLayout.LayoutParams(dp(70), ViewGroup.LayoutParams.WRAP_CONTENT));

        read.setContentDescription(label + " Read");
        write.setContentDescription(label + " Write");
        exec.setContentDescription(label + " Exec");

        row.addView(labelView);
        row.addView(read);
        row.addView(write);
        row.addView(exec);
        return row;
    }

    private int dp(int dp) {
        return (int) (dp * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * Keeps the numeric field to octal digits. Character.getNumericValue returns
     * -1 for anything else, so typing a non-digit used to flip random checkboxes.
     */
    private static InputFilter octalOnly() {
        return (source, start, end, dest, dstart, dend) -> {
            StringBuilder out = new StringBuilder(end - start);
            for (int i = start; i < end; i++) {
                char c = source.charAt(i);
                if (c >= '0' && c <= '7') out.append(c);
            }
            return out;
        };
    }

    /** Rebinds the checkboxes to a mode read from disk after the editor is built. */

    public boolean isReady() {
        return ownerRead != null;
    }
}
