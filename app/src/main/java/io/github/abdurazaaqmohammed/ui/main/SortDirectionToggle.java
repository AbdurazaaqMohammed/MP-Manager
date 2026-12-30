package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.color.MaterialColors;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

public class SortDirectionToggle extends MaterialButtonToggleGroup {

    private final MaterialButton descendingButton;
    private final MaterialButton ascendingButton;
    private boolean descending = true;
    private boolean suppressHaptic = false;

    public SortDirectionToggle(@NonNull Context context) {
        this(context, null);
    }

    public SortDirectionToggle(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, com.google.android.material.R.attr.materialButtonToggleGroupStyle);
    }

    public SortDirectionToggle(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setSingleSelection(true);
        setSelectionRequired(true);

        descendingButton = createSegmentButton(
                context, R.string.descending, R.drawable.ic_arrow_downward_24);
        ascendingButton = createSegmentButton(
                context, R.string.ascending, R.drawable.ic_arrow_upward_24);

        LayoutParams segmentParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        addView(descendingButton, segmentParams);
        addView(ascendingButton, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            boolean nowDescending = checkedId == descendingButton.getId();
            boolean changed = this.descending != nowDescending;
            this.descending = nowDescending;
            updateLabelState(nowDescending);
            if (!suppressHaptic && changed) {
                Haptics.perform(group, Haptics.Event.SELECTION);
            }
        });

        setDescending(true);
    }

    private MaterialButton createSegmentButton(
            @NonNull Context context, @StringRes int labelRes, @DrawableRes int iconRes) {
        MaterialButton button = UiButtons.create(context, labelRes, iconRes, UiButtons.Variant.OUTLINED);
        float density = context.getResources().getDisplayMetrics().density;
        int minTouch = getResources().getDimensionPixelSize(R.dimen.mp_touch_target);
        int iconSize = getResources().getDimensionPixelSize(R.dimen.mp_icon_sm);
        int iconPadding = Math.round(6f * density);
        int horizontalPadding = getResources().getDimensionPixelSize(R.dimen.mp_space_sm);

        button.setId(View.generateViewId());
        button.setText(labelRes);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        button.setAllCaps(false);
        button.setMaxLines(1);
        button.setSingleLine(true);
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setIconResource(iconRes);
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconSize(iconSize);
        button.setIconPadding(iconPadding);
        button.setMinHeight(minTouch);
        button.setMinimumHeight(minTouch);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setPaddingRelative(horizontalPadding, 0, horizontalPadding, 0);
        return button;
    }

    public void refreshStyle() {
        updateLabelState(descending);
    }

    private void updateLabelState(boolean descending) {
        int activeIconTint = MaterialColors.getColor(
                this, androidx.appcompat.R.attr.colorPrimary, descendingButton.getCurrentTextColor());
        int activeTextColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnSurface, descendingButton.getCurrentTextColor());
        int inactiveColor = MaterialColors.getColor(
                this, com.google.android.material.R.attr.colorOnSurfaceVariant, descendingButton.getCurrentTextColor());

        styleSegment(descendingButton, descending, activeTextColor, activeIconTint, inactiveColor);
        styleSegment(ascendingButton, !descending, activeTextColor, activeIconTint, inactiveColor);
    }

    private static void styleSegment(
            MaterialButton button, boolean active,
            int activeTextColor, int activeIconTint, int inactiveColor) {
        // Derive the style from a clean base: Typeface.create cannot remove bold
        // from an already bold typeface, so reusing button.getTypeface() would
        // keep the inactive segment bold forever.
        Typeface base = AppFont.typeface(button.getContext());
        button.setTypeface(base != null ? base : Typeface.DEFAULT,
                active ? Typeface.BOLD : Typeface.NORMAL);
        button.setTextColor(active ? activeTextColor : inactiveColor);
        button.setIconTint(ColorStateList.valueOf(active ? activeIconTint : inactiveColor));
        button.setAlpha(1f);
        AppFont.applyTo(button);
    }

    public void setDescending(boolean descending) {
        this.descending = descending;
        suppressHaptic = true;
        try {
            int targetId = descending ? descendingButton.getId() : ascendingButton.getId();
            if (getCheckedButtonId() != targetId) {
                check(targetId);
            }
        } finally {
            suppressHaptic = false;
        }
        updateLabelState(descending);
    }

    public boolean isDescending() {
        return descending;
    }
}
