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

        NestedScrollView scroll = boundedScroll(context, body);

        int backgroundInset = Extensions.dp2px(context, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog dialog = DialogUtil.showHorizontal(builder.setTitle(R.string.comic_options)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null));
        applyChrome(dialog);
    }

    /**
     * Bounded-scroll precedent (48dp minimum viewport, 55% cap): AppCompat
     * replaces custom-view LayoutParams during attachment, so measurement
     * is bounded instead, respecting the space left by title/actions.
     */
    private static NestedScrollView boundedScroll(Context context, View body) {
        NestedScrollView scroll = new NestedScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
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
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }
}
