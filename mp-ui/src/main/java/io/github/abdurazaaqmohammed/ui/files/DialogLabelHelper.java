package io.github.abdurazaaqmohammed.ui.files;

import android.content.Context;
import android.widget.TextView;

import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.ui.common.util.AppFont;

/** Builds the shared small body label used by dialog helpers. */
public final class DialogLabelHelper {

    private DialogLabelHelper() {
    }

    public static TextView smallLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(label);
        return label;
    }
}