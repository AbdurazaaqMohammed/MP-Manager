package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;

/** Inline search bar for the Hex and Disassembly tabs of a function view. */
final class FunctionSearchBar extends LinearLayout {

    interface Listener {
        void onQueryChanged(String query);

        void onPrevious();

        void onNext();
    }

    private final TextInputLayout field;
    private final EditText input;
    private final MaterialButton prevButton;
    private final MaterialButton nextButton;
    private final TextView statusView;

    FunctionSearchBar(@NonNull Context context, @NonNull Listener listener) {
        super(context);
        setOrientation(VERTICAL);
        setBackgroundColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorSurfaceContainerLow, 0));
        int padH = dp(context, 12);
        setPadding(padH, dp(context, 4), padH, dp(context, 4));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 48));

        field = MpFields.searchField(context, null, null);
        input = field.getEditText();
        LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(field, fieldLp);

        prevButton = UiButtons.createIcon(context, R.drawable.ic_arrow_up_mt,
                R.string.previous);
        LinearLayout.LayoutParams prevLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prevLp.setMarginStart(dp(context, 2));
        row.addView(prevButton, prevLp);

        nextButton = UiButtons.createIcon(context, R.drawable.ic_arrow_down_mt,
                R.string.next);
        LinearLayout.LayoutParams nextLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nextLp.setMarginStart(dp(context, 2));
        row.addView(nextButton, nextLp);

        addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        statusView = new TextView(context);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        statusView.setTextColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorOnSurfaceVariant, 0xFF808080));
        statusView.setPadding(dp(context, 4), 0, dp(context, 4), dp(context, 2));
        AppFont.applyTo(statusView);
        statusView.setVisibility(GONE);
        addView(statusView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        prevButton.setOnClickListener(v -> listener.onPrevious());
        nextButton.setOnClickListener(v -> listener.onNext());
        setNavigationEnabled(false);

        if (input != null) {
            input.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    listener.onQueryChanged(s == null ? "" : s.toString());
                }
            });
            input.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEARCH
                        || actionId == EditorInfo.IME_ACTION_DONE
                        || actionId == EditorInfo.IME_ACTION_GO) {
                    listener.onNext();
                    return true;
                }
                return false;
            });
        }
    }

    void setHint(int stringRes) {
        if (field != null) field.setHint(getContext().getString(stringRes));
    }

    String getQuery() {
        if (input == null) return "";
        Editable text = input.getText();
        return text == null ? "" : text.toString();
    }

    void setStatus(CharSequence text) {
        if (statusView == null) return;
        boolean empty = TextUtils.isEmpty(text);
        statusView.setText(empty ? "" : text);
        statusView.setVisibility(empty ? GONE : VISIBLE);
    }

    void setNavigationEnabled(boolean enabled) {
        prevButton.setEnabled(enabled);
        nextButton.setEnabled(enabled);
        prevButton.setAlpha(enabled ? 1f : 0.38f);
        nextButton.setAlpha(enabled ? 1f : 0.38f);
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }
}
