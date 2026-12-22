package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.Haptics;

public class SortDirectionToggle extends LinearLayout {

    private final TextView ascendingLabel;
    private final TextView descendingLabel;
    private final MaterialSwitch switchView;

    public SortDirectionToggle(Context context) {
        super(context);
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(16, 8, 16, 8);

        float density = context.getResources().getDisplayMetrics().density;
        int iconSize = Math.round(16f * density);
        int iconPad = Math.round(4f * density);
        int minTouch = Math.round(48f * density);
        int switchMargin = Math.round(4f * density);

        ascendingLabel = new TextView(context);
        ascendingLabel.setText(R.string.ascending);
        ascendingLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        ascendingLabel.setMaxLines(1);
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                ascendingLabel, 10, 13, 1, TypedValue.COMPLEX_UNIT_SP);
        ascendingLabel.setGravity(Gravity.CENTER);
        ascendingLabel.setMinimumHeight(minTouch);
        ascendingLabel.setCompoundDrawablePadding(iconPad);
        Drawable upIcon = ContextCompat.getDrawable(context, R.drawable.ic_arrow_upward_24);
        if (upIcon != null) {
            upIcon = upIcon.mutate();
            upIcon.setBounds(0, 0, iconSize, iconSize);
            ascendingLabel.setCompoundDrawablesRelative(null, null, upIcon, null);
        }

        descendingLabel = new TextView(context);
        descendingLabel.setText(R.string.descending);
        descendingLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        descendingLabel.setMaxLines(1);
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                descendingLabel, 10, 13, 1, TypedValue.COMPLEX_UNIT_SP);
        descendingLabel.setGravity(Gravity.CENTER);
        descendingLabel.setMinimumHeight(minTouch);
        descendingLabel.setCompoundDrawablePadding(iconPad);
        Drawable downIcon = ContextCompat.getDrawable(context, R.drawable.ic_arrow_downward_24);
        if (downIcon != null) {
            downIcon = downIcon.mutate();
            downIcon.setBounds(0, 0, iconSize, iconSize);
            descendingLabel.setCompoundDrawablesRelative(downIcon, null, null, null);
        }

        switchView = new MaterialSwitch(context);
        LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        switchParams.setMarginStart(switchMargin);
        switchParams.setMarginEnd(switchMargin);

        addView(descendingLabel);
        addView(switchView, switchParams);
        addView(ascendingLabel);

        descendingLabel.setOnClickListener(v -> {
            setDescending(true);
            Haptics.perform(v, Haptics.Event.SELECTION);
        });
        ascendingLabel.setOnClickListener(v -> {
            setDescending(false);
            Haptics.perform(v, Haptics.Event.SELECTION);
        });

        setDescending(true);
        switchView.setOnCheckedChangeListener((buttonView, isChecked) -> {
            updateLabelState(!isChecked);
            if (buttonView.isPressed()) {
                Haptics.perform(buttonView, Haptics.Event.SELECTION);
            }
        });
    }

    private void updateLabelState(boolean descending) {
        int activeIconTint = MaterialColors.getColor(this,
                androidx.appcompat.R.attr.colorPrimary, descendingLabel.getCurrentTextColor());
        int activeTextColor = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, descendingLabel.getCurrentTextColor());
        int inactiveColor = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, descendingLabel.getCurrentTextColor());
        if (descending) {
            descendingLabel.setTypeface(descendingLabel.getTypeface(), Typeface.BOLD);
            descendingLabel.setTextColor(activeTextColor);
            descendingLabel.setAlpha(1f);
            TextViewCompat.setCompoundDrawableTintList(descendingLabel, ColorStateList.valueOf(activeIconTint));
            AppFont.applyTo(descendingLabel);

            ascendingLabel.setTypeface(ascendingLabel.getTypeface(), Typeface.NORMAL);
            ascendingLabel.setTextColor(inactiveColor);
            ascendingLabel.setAlpha(1f);
            TextViewCompat.setCompoundDrawableTintList(ascendingLabel, ColorStateList.valueOf(inactiveColor));
            AppFont.applyTo(ascendingLabel);
        } else {
            ascendingLabel.setTypeface(ascendingLabel.getTypeface(), Typeface.BOLD);
            ascendingLabel.setTextColor(activeTextColor);
            ascendingLabel.setAlpha(1f);
            TextViewCompat.setCompoundDrawableTintList(ascendingLabel, ColorStateList.valueOf(activeIconTint));
            AppFont.applyTo(ascendingLabel);

            descendingLabel.setTypeface(descendingLabel.getTypeface(), Typeface.NORMAL);
            descendingLabel.setTextColor(inactiveColor);
            descendingLabel.setAlpha(1f);
            TextViewCompat.setCompoundDrawableTintList(descendingLabel, ColorStateList.valueOf(inactiveColor));
            AppFont.applyTo(descendingLabel);
        }
    }

    public void setDescending(boolean descending) {
        switchView.setChecked(!descending);
        updateLabelState(descending);
    }

    public boolean isDescending() {
        return !switchView.isChecked();
    }
}
