package io.github.abdurazaaqmohammed.ui.viewer.image;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.codehasan.colorpicker.extensions.Extensions;

/**
 * Dialog body helpers extracted from ImageViewerActivity.
 * Keeps the Activity state authoritative through explicit callbacks.
 */
public final class ImageViewerActivityMergeHelper {

    private ImageViewerActivityMergeHelper() {
    }

    /**
     * Continuous-mode options: fit width vs fit height and the gap between pages.
     * Changes are forwarded immediately to the host callbacks.
     */
    public static void showComicOptions(Context hostContext, boolean initialFitHeight,
                                        int initialSpacingDp, int maxSpacingDp,
                                        Consumer<Boolean> onFitChanged,
                                        IntConsumer onSpacingChanged) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(hostContext);
        Context context = builder.getContext();
        int pad = Math.round(16 * context.getResources().getDisplayMetrics().density);

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(pad, pad / 2, pad, 0);

        TextView hint = smallLabel(context);
        hint.setText(R.string.comic_options_hint);
        body.addView(hint);

        MaterialButtonToggleGroup fitGroup = new MaterialButtonToggleGroup(context);
        fitGroup.setId(View.generateViewId());
        hint.setLabelFor(fitGroup.getId());
        fitGroup.setSingleSelection(true);
        fitGroup.setSelectionRequired(true);
        MaterialButton fitWidth = UiButtons.create(context, R.string.comic_fit_width,
                UiButtons.Variant.OUTLINED);
        AppFont.applyTo(fitWidth);
        fitWidth.setId(View.generateViewId());
        MaterialButton fitHeight = UiButtons.create(context, R.string.comic_fit_height,
                UiButtons.Variant.OUTLINED);
        AppFont.applyTo(fitHeight);
        fitHeight.setId(View.generateViewId());
        fitGroup.addView(fitWidth);
        fitGroup.addView(fitHeight);
        fitGroup.check(initialFitHeight ? fitHeight.getId() : fitWidth.getId());
        LinearLayout.LayoutParams groupParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        groupParams.topMargin = pad / 2;
        body.addView(fitGroup, groupParams);

        TextView spacingLabel = smallLabel(context);
        spacingLabel.setPadding(0, pad, 0, 0);
        final Slider[] spacingHolder = new Slider[1];
        final int[] spacingValue = {initialSpacingDp};
        Runnable updateSpacingLabel = () -> {
            String label = context.getString(R.string.comic_spacing_value, spacingValue[0]);
            spacingLabel.setText(label);
            if (spacingHolder[0] != null) spacingHolder[0].setContentDescription(label);
        };
        body.addView(spacingLabel);

        Slider spacing = MpFields.integerSlider(context, 0, maxSpacingDp,
                initialSpacingDp, value -> {
                    spacingValue[0] = value;
                    updateSpacingLabel.run();
                    onSpacingChanged.accept(value);
                });
        spacing.setId(View.generateViewId());
        spacing.setMinimumHeight(UiButtons.dp(context, 48));
        spacingLabel.setLabelFor(spacing.getId());
        spacingHolder[0] = spacing;
        updateSpacingLabel.run();
        body.addView(spacing, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        fitGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            onFitChanged.accept(checkedId == fitHeight.getId());
        });

        NestedScrollView scroll = KeyboardUtil.boundedScroll(context, body);

        int backgroundInset = Extensions.dp2px(context, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog dialog = DialogUtil.showHorizontal(builder.setTitle(R.string.comic_options)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null));
        applyChrome(dialog);
    }



    private static TextView smallLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(label);
        return label;
    }

    public static void applyChrome(AlertDialog dialog) {
        DialogUtil.applyAppFont(dialog);
    }
}
