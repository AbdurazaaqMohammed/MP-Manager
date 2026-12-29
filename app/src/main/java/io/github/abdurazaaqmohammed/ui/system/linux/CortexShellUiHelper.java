package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.Layout;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.core.widget.NestedScrollView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Binds terminal controls without owning transcript or history state. */
public final class CortexShellUiHelper {
    private CortexShellUiHelper() { }

    public static EditText bindInput(CortexShellActivity host) {
        ViewGroup shell = host.findViewById(R.id.cortex_input_shell);
        shell.removeAllViews();
        TextInputLayout field = MpFields.outlinedText(host, host.getString(R.string.cortex_command_hint), null, true);
        field.setId(R.id.cortex_input_field);
        EditText input = field.getEditText();
        input.setId(R.id.cortex_command);
        input.setMinLines(1);
        input.setMaxLines(5);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        if (android.os.Build.VERSION.SDK_INT >= 26) input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setTypeface(Typeface.MONOSPACE); // Command text is terminal data.
        shell.addView(field, new ViewGroup.LayoutParams(-1, -2));
        return input;
    }

    public static void bindButtons(CortexShellActivity host) {
        int[] ids = {R.id.cortex_interrupt, R.id.cortex_key_tab, R.id.cortex_key_escape,
                R.id.cortex_paste, R.id.cortex_clear, R.id.cortex_key_left, R.id.cortex_key_right,
                R.id.cortex_history_up, R.id.cortex_history_down, R.id.cortex_send};
        for (int id : ids) {
            MaterialButton old = host.findViewById(id);
            ViewGroup parent = (ViewGroup) old.getParent();
            MaterialButton button = UiButtons.create(host, old.getText(), id == R.id.cortex_send
                    ? UiButtons.Variant.PRIMARY : UiButtons.Variant.OUTLINED);
            button.setId(id);
            button.setContentDescription(old.getContentDescription());
            button.setTextSize(12);
            button.setMinWidth(0);
            button.setMinimumWidth(0);
            button.setPaddingRelative(4, 0, 4, 0);
            AppFont.applyTo(button);
            int index = parent.indexOfChild(old);
            ViewGroup.LayoutParams params = old.getLayoutParams();
            parent.removeViewAt(index);
            parent.addView(button, index, params);
        }
    }

    public static void tuneOutput(TextView output) {
        output.setTypeface(Typeface.MONOSPACE); // Transcript text is terminal data.
        output.setIncludeFontPadding(false);
        output.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        output.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
    }

    public static void bindActions(CortexShellActivity host, EditText input, NestedScrollView scroll) {
        host.findViewById(R.id.cortex_back).setOnClickListener(v -> host.finish());
        host.findViewById(R.id.cortex_menu_more).setOnClickListener(v -> host.showTopMenu());
        host.findViewById(R.id.cortex_send).setOnClickListener(v -> host.submitCommand());
        host.findViewById(R.id.cortex_interrupt).setOnClickListener(v -> host.interruptShell());
        host.findViewById(R.id.cortex_clear).setOnClickListener(v -> host.clearCommandInput());
        host.findViewById(R.id.cortex_key_tab).setOnClickListener(v -> host.sendKey("\t"));
        host.findViewById(R.id.cortex_key_escape).setOnClickListener(v -> host.sendKey("\033"));
        host.findViewById(R.id.cortex_paste).setOnClickListener(v -> pasteClipboard(host, input));
        bindRepeat(host, host.findViewById(R.id.cortex_key_left), () -> moveCursor(input, -1));
        bindRepeat(host, host.findViewById(R.id.cortex_key_right), () -> moveCursor(input, 1));
        bindRepeat(host, host.findViewById(R.id.cortex_history_up), () -> host.recallHistory(-1));
        bindRepeat(host, host.findViewById(R.id.cortex_history_down), () -> host.recallHistory(1));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) { }
            public void afterTextChanged(Editable text) { host.refreshClearKey(); }
        });
        input.setOnEditorActionListener((view, action, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && !event.isShiftPressed();
            if (action == EditorInfo.IME_ACTION_SEND || action == EditorInfo.IME_ACTION_GO
                    || action == EditorInfo.IME_ACTION_DONE || enter) {
                if (input.isEnabled() && (event == null || event.getAction() == KeyEvent.ACTION_DOWN)) host.submitCommand();
                return true;
            }
            return false;
        });
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> host.applyTerminalSize());
    }

    static void bindRepeat(CortexShellActivity host, View key, Runnable step) {
        Runnable[] repeat = new Runnable[1];
        repeat[0] = () -> {
            if (!host.isTerminalAttached()) return;
            step.run();
            AppExecutors.mainHandler().postDelayed(repeat[0], 80);
        };
        Runnable stop = () -> AppExecutors.mainHandler().removeCallbacks(repeat[0]);
        host.addRepeatStop(stop);
        key.setOnClickListener(v -> step.run());
        key.setOnLongClickListener(v -> {
            stop.run();
            if (host.isTerminalAttached()) {
                step.run();
                AppExecutors.mainHandler().postDelayed(repeat[0], 80);
            }
            return true;
        });
        key.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL
                    || event.getX() < 0 || event.getX() >= v.getWidth()
                    || event.getY() < 0 || event.getY() >= v.getHeight()) stop.run();
            return false;
        });
    }

    private static void moveCursor(EditText input, int delta) {
        int start = Math.max(0, input.getSelectionStart());
        int end = Math.max(0, input.getSelectionEnd());
        input.requestFocus();
        int caret = start != end ? (delta < 0 ? Math.min(start, end) : Math.max(start, end))
                : Math.max(0, Math.min(input.length(), start + delta));
        input.setSelection(caret);
    }

    public static void pasteClipboard(CortexShellActivity host, EditText input) {
        ClipboardManager manager = (ClipboardManager) host.getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = manager == null ? null : manager.getPrimaryClip();
        CharSequence text = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).coerceToText(host);
        String block = text == null ? "" : text.toString().replace("\r\n", "\n").replace('\r', '\n');
        while (block.endsWith("\n")) block = block.substring(0, block.length() - 1);
        if (block.trim().isEmpty()) {
            MpFeedback.show(host, host.getString(R.string.cortex_term_no_clipboard), null);
        } else if (block.indexOf('\n') >= 0) host.confirmPaste(block);
        else {
            int a = Math.max(0, input.getSelectionStart());
            int b = Math.max(0, input.getSelectionEnd());
            input.getText().replace(Math.min(a, b), Math.max(a, b), block);
        }
    }

    public static void scrollToBottom(NestedScrollView scroll) {
        scroll.post(() -> { if (scroll.getChildCount() > 0) scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); });
    }
    public static boolean isAtBottom(NestedScrollView scroll, TextView output) {
        return scroll.getChildCount() == 0 || scroll.getHeight() <= 0
                || scroll.getChildAt(0).getHeight() - scroll.getScrollY() - scroll.getHeight() <= output.getLineHeight() * 3;
    }
    public static int[] measureTerminalSize(NestedScrollView scroll, TextView output, int rows, int cols) {
        int width = scroll.getWidth() - scroll.getPaddingStart() - scroll.getPaddingEnd();
        int height = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
        float cell = output.getPaint().measureText("M");
        if (width <= 0 || height <= 0 || cell <= 0 || output.getLineHeight() <= 0) return new int[]{rows, cols, 0, 0};
        return new int[]{Math.max(4, Math.min(200, height / output.getLineHeight())),
                Math.max(20, Math.min(400, (int) (width / cell))), width, height};
    }
    public static boolean shouldResizeTerminal(int[] size, int rows, int cols) {
        return size[2] > 0 && size[3] > 0 && (size[1] != cols
                || Math.abs(size[0] - rows) * 10 >= Math.max(rows, 1) * 6);
    }
}
