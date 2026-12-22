package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.materialswitch.MaterialSwitch;

import io.github.abdurazaaqmohammed.MPManager.R;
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
        int iconSize = Math.round(18f * density);
        int iconPad = Math.round(6f * density);

        ascendingLabel = new TextView(context);
        ascendingLabel.setText(R.string.ascending);
        ascendingLabel.setTextSize(14);
        ascendingLabel.setCompoundDrawablePadding(iconPad);
        Drawable upIcon = ContextCompat.getDrawable(context, R.drawable.ic_arrow_upward_24);
        if (upIcon != null) {
            upIcon = upIcon.mutate();
            upIcon.setBounds(0, 0, iconSize, iconSize);
            ascendingLabel.setCompoundDrawablesRelative(upIcon, null, null, null);
        }

        descendingLabel = new TextView(context);
        descendingLabel.setText(R.string.descending);
        descendingLabel.setTextSize(14);
        descendingLabel.setCompoundDrawablePadding(iconPad);
        Drawable downIcon = ContextCompat.getDrawable(context, R.drawable.ic_arrow_downward_24);
        if (downIcon != null) {
            downIcon = downIcon.mutate();
            downIcon.setBounds(0, 0, iconSize, iconSize);
            descendingLabel.setCompoundDrawablesRelative(downIcon, null, null, null);
        }

        switchView = new MaterialSwitch(context);
        LinearLayout.LayoutParams switchParams = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        switchParams.setMargins(24, 0, 24, 0);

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
        int activeTint = MaterialColors.getColor(this,
                androidx.appcompat.R.attr.colorPrimary, descendingLabel.getCurrentTextColor());
        int inactiveTint = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurfaceVariant, descendingLabel.getCurrentTextColor());
        if (descending) {
            ascendingLabel.setTypeface(null, Typeface.NORMAL);
            ascendingLabel.setAlpha(0.55f);
            TextViewCompat.setCompoundDrawableTintList(ascendingLabel, ColorStateList.valueOf(inactiveTint));
            descendingLabel.setTypeface(null, Typeface.BOLD);
            descendingLabel.setAlpha(1f);
            TextViewCompat.setCompoundDrawableTintList(descendingLabel, ColorStateList.valueOf(activeTint));
        } else {
            ascendingLabel.setTypeface(null, Typeface.BOLD);
            ascendingLabel.setAlpha(1f);
            TextViewCompat.setCompoundDrawableTintList(ascendingLabel, ColorStateList.valueOf(activeTint));
            descendingLabel.setTypeface(null, Typeface.NORMAL);
            descendingLabel.setAlpha(0.55f);
            TextViewCompat.setCompoundDrawableTintList(descendingLabel, ColorStateList.valueOf(inactiveTint));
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
