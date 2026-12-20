package io.github.abdurazaaqmohammed.ui.common.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.DimenRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;

import java.util.List;
import java.util.Locale;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;

/**
 * Factory and layout helpers for Material 3 buttons created in Java code.
 * Uses inflated M3 XML templates so theme tokens, state tints, corners, and
 * large system font scaling behave consistently across all app themes.
 */
public final class UiButtons {

    public enum Variant {
        PRIMARY,
        TONAL,
        OUTLINED,
        TEXT
    }

    public static final class MultiChoiceHeader {
        public final View root;
        public final TextView counterView;
        public final MaterialButton actionButton;

        MultiChoiceHeader(View root, TextView counterView, MaterialButton actionButton) {
            this.root = root;
            this.counterView = counterView;
            this.actionButton = actionButton;
        }

        public void updateCount(int selected, int total) {
            counterView.setText(String.format(Locale.getDefault(), "%d / %d", selected, total));
        }
    }

    private UiButtons() {
    }

    public static MaterialButton create(Context context, @StringRes int textRes, Variant variant) {
        return create(context, context.getText(textRes), 0, variant);
    }

    public static MaterialButton create(Context context, @StringRes int textRes,
                                        @DrawableRes int iconRes, Variant variant) {
        return create(context, context.getText(textRes), iconRes, variant);
    }

    public static MaterialButton create(Context context, CharSequence text, Variant variant) {
        return create(context, text, 0, variant);
    }

    public static MaterialButton create(Context context, CharSequence text,
                                        @DrawableRes int iconRes, Variant variant) {
        @LayoutRes int layoutRes;
        switch (variant) {
            case PRIMARY:
                layoutRes = R.layout.view_button_primary;
                break;
            case TONAL:
                layoutRes = R.layout.view_button_tonal;
                break;
            case OUTLINED:
                layoutRes = R.layout.view_button_outlined;
                break;
            case TEXT:
            default:
                layoutRes = R.layout.view_button_text;
                break;
        }
        MaterialButton button = (MaterialButton) LayoutInflater.from(context).inflate(layoutRes, null, false);
        // Preserve the themed visual insets while giving standard actions a
        // full touch target. Explicit compact-pill callers can still opt out.
        int touchTarget = dimen(context, R.dimen.mp_touch_target);
        button.setMinHeight(Math.max(button.getMinHeight(), touchTarget));
        button.setMinimumHeight(Math.max(button.getMinimumHeight(), touchTarget));
        button.setText(text);
        if (iconRes != 0) {
            button.setIconResource(iconRes);
            button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            button.setIconSize(dimen(context, R.dimen.mp_icon_sm));
            button.setIconPadding(dimen(context, R.dimen.mp_space_sm));
        }
        return button;
    }

    public static MaterialButton createIcon(Context context, @DrawableRes int iconRes,
                                            @StringRes int contentDescRes) {
        return createIcon(context, iconRes, context.getString(contentDescRes));
    }

    public static MaterialButton createIcon(Context context, @DrawableRes int iconRes,
                                            CharSequence contentDesc) {
        MaterialButton button = (MaterialButton) LayoutInflater.from(context)
                .inflate(R.layout.view_button_icon_tonal, null, false);
        int touchTarget = dimen(context, R.dimen.mp_touch_target);
        button.setMinHeight(Math.max(button.getMinHeight(), touchTarget));
        button.setMinimumHeight(Math.max(button.getMinimumHeight(), touchTarget));
        button.setMinWidth(Math.max(button.getMinWidth(), touchTarget));
        button.setMinimumWidth(Math.max(button.getMinimumWidth(), touchTarget));
        button.setIconResource(iconRes);
        button.setContentDescription(contentDesc);
        // An icon-only button has no text to align to. Center the icon in the
        // touch target. A stretched button must keep the icon centered too.
        button.setGravity(Gravity.CENTER);
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconPadding(0);
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setPadding(0, 0, 0, 0);
        return button;
    }

    public static void configureCompactPill(MaterialButton button) {
        Context ctx = button.getContext();
        button.setAllCaps(false);
        button.setCornerRadius(dimen(ctx, R.dimen.mp_radius_lg));
        // Opt-in compact pill height (dense toolbars and headers).
        button.setMinHeight(dp(ctx, 38));
        button.setMinimumHeight(dp(ctx, 38));
        button.setInsetTop(dp(ctx, 2));
        button.setInsetBottom(dp(ctx, 2));
        button.setPaddingRelative(dp(ctx, 14), dp(ctx, 6), dp(ctx, 14), dp(ctx, 6));
        button.setMaxLines(2);
        button.setEllipsize(TextUtils.TruncateAt.END);
    }

    public static void applyErrorStyle(MaterialButton button, boolean outlinedOrFilled) {
        int errorColor = MaterialColors.getColor(
                button, com.google.android.material.R.attr.colorError, 0xFFD32F2F);
        button.setTextColor(errorColor);
        button.setIconTint(ColorStateList.valueOf(errorColor));
        if (outlinedOrFilled && button.getStrokeWidth() > 0) {
            button.setStrokeColor(ColorStateList.valueOf(errorColor));
        }
    }

    public static ResponsiveButtonBar createResponsiveBar(Context context, boolean alignEnd) {
        ResponsiveButtonBar bar = new ResponsiveButtonBar(context);
        bar.setAlignEnd(alignEnd);
        int padH = dimen(context, R.dimen.mp_space_md_sm);
        bar.setPadding(padH, dp(context, 6), padH, dp(context, 6));
        return bar;
    }

    public static LinearLayout wrapWithMultiChoiceHeader(
            Context context, View listView, int selectedCount, int totalCount,
            CharSequence actionLabel, View.OnClickListener onAction) {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);

        MultiChoiceHeader header = createMultiChoiceHeader(context, actionLabel, onAction);
        header.updateCount(selectedCount, totalCount);
        container.addView(header.root, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(context);
        int divColor = MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOutlineVariant, Color.argb(48, 128, 128, 128));
        divider.setBackgroundColor(divColor);
        container.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

        container.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        container.setTag(header);
        return container;
    }

    public static MultiChoiceHeader createMultiChoiceHeader(
            Context context, CharSequence actionLabel, View.OnClickListener onAction) {
        ResponsiveButtonBar row = new ResponsiveButtonBar(context);
        row.setFillRowWidth(false);
        row.setAlignEnd(false);
        int padH = dimen(context, R.dimen.mp_space_md);
        int padV = dimen(context, R.dimen.mp_space_sm);
        row.setPadding(padH, padV, padH, padV);

        TextView counter = new TextView(context);
        counter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        counter.setTextColor(MaterialColors.getColor(
                context, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        counter.setGravity(Gravity.CENTER_VERTICAL);
        int padY = dimen(context, R.dimen.mp_space_xs);
        counter.setPaddingRelative(0, padY, padV, padY);
        row.addView(counter);

        MaterialButton actionBtn = create(context, actionLabel, R.drawable.baseline_select_all_24, Variant.TONAL);
        configureCompactPill(actionBtn);
        actionBtn.setOnClickListener(onAction);
        row.addView(actionBtn);

        return new MultiChoiceHeader(row, counter, actionBtn);
    }

    public static void applyTonalDividerBadge(View badge, Context context, int bgAttr, int strokeAttr) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dimen(context, R.dimen.mp_radius_md));
        d.setColor(MaterialColors.getColor(context, bgAttr, Color.TRANSPARENT));
        if (strokeAttr != 0) {
            d.setStroke(dimen(context, R.dimen.mp_stroke_thin),
                    MaterialColors.getColor(context, strokeAttr, Color.TRANSPARENT));
        }
        badge.setBackground(d);
    }

    public static int dimen(@NonNull Context context, @DimenRes int resId) {
        return context.getResources().getDimensionPixelSize(resId);
    }

    public static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }

    public static int countChecked(boolean[] checked) {
        if (checked == null) return 0;
        int n = 0;
        for (boolean b : checked) {
            if (b) n++;
        }
        return n;
    }

    public static LinearLayout createMultiChoicePanel(
            Context context,
            List<String> items,
            boolean[] selectedItems,
            CharSequence selectAllLabel,
            CharSequence invertLabel) {
        ListView list = new ListView(context);
        list.setDivider(null);
        LayoutInflater inflater = LayoutInflater.from(context);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(context, R.layout.aapt2_dropdown_item, items) {
            @NonNull
            @Override
            public View getView(int position, View convertView, @NonNull ViewGroup parent) {
                View row = convertView != null ? convertView : inflater.inflate(R.layout.aapt2_dropdown_item, parent, false);
                MaterialCheckBox check = row.findViewById(R.id.aapt2_dropdown_check);
                TextView label = row.findViewById(R.id.aapt2_dropdown_label);
                label.setText(getItem(position));
                check.setChecked(selectedItems[position]);
                return row;
            }
        };
        list.setAdapter(adapter);

        final MultiChoiceHeader[] headerRef = new MultiChoiceHeader[1];
        LinearLayout panel = wrapWithMultiChoiceHeader(
                context,
                list,
                countChecked(selectedItems),
                items.size(),
                selectAllLabel,
                v -> {
                    MultiChoiceHeader h = headerRef[0];
                    CharSequence current = h.actionButton.getText();
                    if (current != null && current.toString().equals(selectAllLabel.toString())) {
                        for (int i = 0; i < selectedItems.length; i++) selectedItems[i] = true;
                        if (invertLabel != null) h.actionButton.setText(invertLabel);
                    } else {
                        for (int i = 0; i < selectedItems.length; i++) selectedItems[i] = !selectedItems[i];
                    }
                    adapter.notifyDataSetChanged();
                    h.updateCount(countChecked(selectedItems), items.size());
                });
        headerRef[0] = (MultiChoiceHeader) panel.getTag();
        list.setOnItemClickListener((parent, row, position, id) -> {
            selectedItems[position] = !selectedItems[position];
            adapter.notifyDataSetChanged();
            headerRef[0].updateCount(countChecked(selectedItems), items.size());
        });
        return panel;
    }
}
