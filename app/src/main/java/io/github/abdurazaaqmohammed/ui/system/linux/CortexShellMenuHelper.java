package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;

import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * The menu behind the dots of the terminal, and the text size that menu sets.
 *
 * <p>What is set once and then left alone lives here: a new session, the bottom of the output, an
 * empty screen and the text size. Everything that happens per line stays in the activity, so this
 * class only builds a sheet, remembers one number, and puts it on the two views that draw text.
 */
public final class CortexShellMenuHelper {

    /** The range the text size may move in: below this the prompt cannot be read, above it a line
     * wraps into a paragraph. */
    private static final int MIN_FONT_SP = 10;
    private static final int MAX_FONT_SP = 18;
    private static final int DEFAULT_FONT_SP = 12;

    /** Where the chosen size is kept: one terminal, one size, remembered across visits. */
    private static final String PREFS_TERMINAL = "cortex_terminal";
    private static final String PREF_FONT_SIZE = "cortex_terminal_font_size";

    /** The sheet: as wide as a menu, rounded, and lifted off the dark pane it covers. */
    private static final int PANEL_WIDTH_DP = 210;
    private static final int CORNER_DP = 14;
    private static final int STROKE_DP = 1;
    private static final int ELEVATION_DP = 6;
    private static final int PANEL_PADDING_DP = 6;

    private final CortexShellActivity host;
    private final EditText commandView;
    private final TextView outputView;
    private final NestedScrollView outputScroll;
    private final View anchor;

    private int fontSizeSp;

    @Nullable
    private PopupWindow popup;
    @Nullable
    private TextView fontValue;
    @Nullable
    private TextView fontSmaller;
    @Nullable
    private TextView fontLarger;

    CortexShellMenuHelper(CortexShellActivity host, EditText commandView, TextView outputView,
            NestedScrollView outputScroll, View anchor) {
        this.host = host;
        this.commandView = commandView;
        this.outputView = outputView;
        this.outputScroll = outputScroll;
        this.anchor = anchor;
        SharedPreferences stored = host.getSharedPreferences(PREFS_TERMINAL, Context.MODE_PRIVATE);
        int saved = stored.getInt(PREF_FONT_SIZE, DEFAULT_FONT_SP);
        fontSizeSp = Math.max(MIN_FONT_SP, Math.min(MAX_FONT_SP, saved));
    }

    /** Opens the sheet under the dots, or closes it when it is already open. */
    void toggle() {
        if (popup != null && popup.isShowing()) {
            popup.dismiss();
            return;
        }
        LinearLayout panel = new LinearLayout(host);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, dp(PANEL_PADDING_DP), 0, dp(PANEL_PADDING_DP));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(ContextCompat.getColor(host, R.color.cortex_input_surface));
        shape.setCornerRadius(dp(CORNER_DP));
        shape.setStroke(dp(STROKE_DP), ContextCompat.getColor(host, R.color.cortex_input_border));
        panel.setBackground(shape);
        panel.setElevation(dp(ELEVATION_DP));
        panel.addView(item(host.getString(R.string.cortex_term_menu_new), host::newSession));
        panel.addView(item(host.getString(R.string.cortex_term_menu_bottom),
                () -> CortexShellUiHelper.scrollToBottom(outputScroll)));
        panel.addView(item(host.getString(R.string.cortex_term_menu_clear_screen),
                host::clearTranscript));
        panel.addView(fontRow());

        int width = dp(PANEL_WIDTH_DP);
        PopupWindow sheet =
                new PopupWindow(panel, width, LinearLayout.LayoutParams.WRAP_CONTENT, true);
        // A transparent background is what lets a tap outside the sheet close it.
        sheet.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        sheet.setOutsideTouchable(true);
        sheet.setOnDismissListener(() -> {
            popup = null;
            fontValue = null;
            fontSmaller = null;
            fontLarger = null;
        });
        popup = sheet;
        applyFontSize();
        sheet.showAsDropDown(anchor, anchor.getWidth() - width, dp(2));
    }

    /** Closes the sheet, if it is open: the screen going away must not leave one behind. */
    void dismiss() {
        if (popup != null && popup.isShowing()) {
            popup.dismiss();
        }
        popup = null;
    }

    /** Draws the terminal at the chosen size: what is read and what is typed are one size. */
    void applyFontSize() {
        outputView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp);
        commandView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp);
        if (fontValue != null) {
            fontValue.setText(fontSizeSp + "sp");
        }
        // A size that cannot go any further is shown by fading the step that would do nothing.
        applyStep(fontSmaller, fontSizeSp > MIN_FONT_SP);
        applyStep(fontLarger, fontSizeSp < MAX_FONT_SP);
    }

    private void applyStep(@Nullable TextView step, boolean usable) {
        if (step == null) {
            return;
        }
        step.setEnabled(usable);
        step.setAlpha(usable ? 1f : 0.35f);
    }

    /** Steps the text size, remembering the choice and telling the shell its new size. */
    private void changeFontSize(int delta) {
        int next = Math.max(MIN_FONT_SP, Math.min(MAX_FONT_SP, fontSizeSp + delta));
        if (next == fontSizeSp) {
            return;
        }
        fontSizeSp = next;
        host.getSharedPreferences(PREFS_TERMINAL, Context.MODE_PRIVATE)
                .edit()
                .putInt(PREF_FONT_SIZE, fontSizeSp)
                .apply();
        applyFontSize();
        // Bigger text means fewer columns and rows, and the programs in the shell should know.
        host.applyTerminalSize();
    }

    private TextView item(String label, Runnable action) {
        TextView item = new TextView(host);
        item.setText(label);
        item.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        item.setTextColor(ContextCompat.getColor(host, R.color.cortex_menu_text));
        item.setPadding(dp(16), dp(13), dp(16), dp(13));
        item.setOnClickListener(view -> {
            dismiss();
            action.run();
        });
        return item;
    }

    private LinearLayout fontRow() {
        LinearLayout row = new LinearLayout(host);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(4), dp(8), dp(4));

        TextView label = new TextView(host);
        label.setText(R.string.subtitle_size);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        label.setTextColor(ContextCompat.getColor(host, R.color.cortex_menu_text));
        label.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(label);

        fontSmaller = step(host.getString(R.string.shell_font_smaller), -1);
        row.addView(fontSmaller);

        fontValue = new TextView(host);
        fontValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        fontValue.setTextColor(ContextCompat.getColor(host, R.color.cortex_menu_text));
        fontValue.setGravity(Gravity.CENTER);
        fontValue.setMinWidth(dp(44));
        row.addView(fontValue);

        fontLarger = step(host.getString(R.string.shell_font_larger), 1);
        row.addView(fontLarger);
        return row;
    }

    private TextView step(String label, int delta) {
        TextView step = new TextView(host);
        step.setText(label);
        step.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        step.setTextColor(ContextCompat.getColor(host, R.color.cortex_menu_accent));
        step.setGravity(Gravity.CENTER);
        step.setPadding(dp(12), dp(10), dp(12), dp(10));
        step.setOnClickListener(view -> changeFontSize(delta));
        return step;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                host.getResources().getDisplayMetrics()));
    }
}