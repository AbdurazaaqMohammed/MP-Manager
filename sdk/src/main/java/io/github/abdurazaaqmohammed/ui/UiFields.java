package io.github.abdurazaaqmohammed.ui;

import android.content.Context;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

public final class UiFields {

    private UiFields() {
    }

    public static TextInputLayout box(Context context, String hint) {
        TextInputLayout layout = new TextInputLayout(
                context, null, com.google.android.material.R.attr.textInputOutlinedStyle);
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        if (hint != null) layout.setHint(hint);
        layout.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return layout;
    }

    public static TextInputLayout dropdownBox(Context context, String hint) {
        TextInputLayout layout = new TextInputLayout(
                context, null, com.google.android.material.R.attr.textInputOutlinedExposedDropdownMenuStyle);
        if (hint != null) layout.setHint(hint);
        layout.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return layout;
    }

    public static void ensureInputPadding(EditText edit) {
        if (edit == null || edit instanceof TextInputEditText) return;
        Context ctx = edit.getContext();
        int padH = dp(ctx, 16);
        int padV = dp(ctx, 14);
        if (edit.getPaddingStart() < dp(ctx, 8) || edit.getPaddingEnd() < dp(ctx, 8)) {
            edit.setPaddingRelative(
                    Math.max(edit.getPaddingStart(), padH),
                    Math.max(edit.getPaddingTop(), padV),
                    Math.max(edit.getPaddingEnd(), padH),
                    Math.max(edit.getPaddingBottom(), padV));
        }
    }

    /** Wraps a field in a horizontally padded container. Reconstructed shared helper. */
    public static android.view.View wrap(android.view.View view, int paddingDp) {
        int pad = dp(view.getContext(), paddingDp);
        LinearLayout layout = new LinearLayout(view.getContext());
        layout.setPadding(pad, 0, pad, 0);
        layout.addView(view, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return layout;
    }

    public static TextInputEditText field(TextInputLayout layout, int inputType) {
        TextInputEditText edit = new TextInputEditText(layout.getContext());
        if (inputType != 0) edit.setInputType(inputType);
        layout.addView(edit, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return edit;
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }
}
