package io.github.abdurazaaqmohammed.ui.viewer.compare;

import android.content.Context;
import android.view.View;

import com.google.android.material.chip.Chip;

import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.codehasan.colorpicker.extensions.Extensions;

/** Mechanical view builders shared by the archive compare dialogs. These
 * methods came from {@link CompareZipDialog}. The bodies did not change.
 * They hold no state. The owner stays in {@link CompareZipDialog}.
 */
public final class CompareZipDialogHelper {

    private CompareZipDialogHelper() {
    }

    public static Chip makeFilterChip(Context ctx, String text, boolean checked) {
        Chip chip = new Chip(ctx);
        chip.setId(View.generateViewId());
        chip.setText(text);
        chip.setCheckable(true);
        chip.setChecked(checked);
        // >=48dp touch target; no other chip styling changes.
        int min48 = Extensions.dp2px(ctx, 48);
        chip.setMinimumHeight(min48);
        chip.setChipMinHeight(min48);
        AppFont.applyTo(chip);
        return chip;
    }
}