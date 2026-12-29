package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.AnsiStripper;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.List;

/**
 * UI wiring, transcript rendering, and terminal sizing helpers for {@link CortexShellActivity}.
 * Static page structure stays in {@code activity_cortex_shell.xml}. These methods only bind
 * existing views, forward events, and compute display state. Data layer types are never used.
 */
public final class CortexShellUiHelper {

    /** Lines kept in memory; a command that floods output must not exhaust memory. */
    private static final int MAX_LINES = 4000;

    /** Lines handed to the text view: laying out the whole scrollback is what costs time. */
    private static final int VIEW_LINES = 300;

    /** What a recreated screen puts back; a bundle is not a place for a huge scrollback. */
    private static final int MAX_SAVED_CHARS = 100_000;

    /** Where a tab stops, in characters, which is the width the terminal itself uses. */
    private static final int TAB_WIDTH = 8;

    /** Bounds of the reported size: a wild value would only confuse the programs in the shell. */
    private static final int MIN_ROWS = 4;
    private static final int MAX_ROWS = 200;
    private static final int MIN_COLS = 20;
    private static final int MAX_COLS = 400;

    /** The keys the on-screen bar sends: the software keyboard has no way to type them. */
    private static final String KEY_TAB = "\t";
    private static final String KEY_ESCAPE = "\033";

    /** How often a key that is held down steps again. */
    private static final int REPEAT_MS = 80;

    private CortexShellUiHelper() {
    }

    /** Binds the toolbar, the dots menu, the command row, and the two rows of keys. */
    public static void bindActions(CortexShellActivity host, EditText commandView,
            NestedScrollView outputScroll) {
        host.findViewById(R.id.cortex_back).setOnClickListener(view -> host.finish());
        host.findViewById(R.id.cortex_menu_more).setOnClickListener(view -> host.toggleMenu());
        host.findViewById(R.id.cortex_send).setOnClickListener(view -> host.submitCommand());
        host.findViewById(R.id.cortex_interrupt)
                .setOnClickListener(view -> host.interruptShell());
        final MaterialButton clearButton = host.findViewById(R.id.cortex_clear);
        clearButton.setOnClickListener(view -> clearCommandInput(commandView));
        host.findViewById(R.id.cortex_paste)
                .setOnClickListener(view -> pasteClipboard(host, commandView));
        host.findViewById(R.id.cortex_key_tab).setOnClickListener(view -> host.sendKey(KEY_TAB));
        host.findViewById(R.id.cortex_key_escape)
                .setOnClickListener(view -> host.sendKey(KEY_ESCAPE));
        // The four keys that walk something step once per tap, and keep walking while held: a
        // caret on a long line is moved by holding, not by tapping forty times.
        bindRepeatingKey(host.findViewById(R.id.cortex_history_up), () -> host.recallHistory(-1));
        bindRepeatingKey(host.findViewById(R.id.cortex_history_down), () -> host.recallHistory(1));
        bindRepeatingKey(host.findViewById(R.id.cortex_key_left), () -> moveCaret(commandView, -1));
        bindRepeatingKey(host.findViewById(R.id.cortex_key_right), () -> moveCaret(commandView, 1));
        // imeOptions="actionSend" only shows the key; without this the key does nothing.
        commandView.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND
                    || actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE) {
                host.submitCommand();
                return true;
            }
            return false;
        });
        // An empty line has nothing to clear, so the key says so instead of doing nothing.
        commandView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable text) {
                refreshClearKey(clearButton, commandView);
            }
        });
        // The shell is told the size it was given, and that size only exists after a layout.
        outputScroll.addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                        host.applyTerminalSize());
    }

    /**
     * Makes a key step while it is held: a press steps once, and holding on steps again every
     * {@link #REPEAT_MS} until the finger lifts.
     *
     * <p>The long press that starts the run also consumes the release, so a held key does not step
     * once more on the way up. Releasing, cancelling and sliding off the key all stop the run: one
     * that kept stepping after the finger was gone would walk the caret or the history to the end
     * with nothing on screen to stop it. A key held across a rotation stops by itself, because a
     * view that is no longer attached to a window steps no further.
     */
    private static void bindRepeatingKey(View view, Runnable step) {
        final Handler main = AppExecutors.mainHandler();
        final Runnable[] repeat = new Runnable[1];
        repeat[0] = () -> {
            if (!view.isAttachedToWindow()) {
                return;
            }
            step.run();
            main.postDelayed(repeat[0], REPEAT_MS);
        };
        view.setOnClickListener(pressed -> step.run());
        view.setOnLongClickListener(held -> {
            if (view.isAttachedToWindow()) {
                // The press already stepped once; the run picks up from here.
                main.postDelayed(repeat[0], REPEAT_MS);
            }
            return true;
        });
        // The touch is not consumed, so the key keeps its own pressed look and its click: this
        // only watches for the end of the press, which is the one thing the key cannot report.
        view.setOnTouchListener((touched, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                main.removeCallbacks(repeat[0]);
            }
            return false;
        });
    }

    /** Empties the line that is being typed, leaving the shell and the history alone. */
    static void clearCommandInput(EditText commandView) {
        if (commandView == null) {
            return;
        }
        commandView.setText("");
        commandView.requestFocus();
    }

    /** An empty line has nothing to clear, so the key says so instead of doing nothing. */
    static void refreshClearKey(MaterialButton clearButton, EditText commandView) {
        if (clearButton == null || commandView == null) {
            return;
        }
        clearButton.setEnabled(commandView.isEnabled() && commandView.length() > 0);
    }

    /**
     * Moves the caret inside what is being typed, for fixing a typo before it is sent. It stays
     * inside the field: the cursor keys of a hardware keyboard are not what this sends, so no
     * escape sequence goes to the shell for it.
     */
    static void moveCaret(EditText commandView, int delta) {
        if (commandView == null) {
            return;
        }
        int length = commandView.length();
        int start = Math.max(0, Math.min(length, commandView.getSelectionStart()));
        int end = Math.max(0, Math.min(length, commandView.getSelectionEnd()));
        // The focus went to the key that was just pressed, and a caret only shows in a field that
        // has it: without this the caret moves and nothing on screen says so.
        commandView.requestFocus();
        if (start != end) {
            // A selection is where a left press means its start and a right press means its end.
            commandView.setSelection(delta < 0 ? start : end);
            return;
        }
        commandView.setSelection(Math.max(0, Math.min(length, start + delta)));
    }

    /**
     * Puts the clipboard on the command line, which is how a long path is retyped. One line goes
     * in at the caret, where it can be read over before it is sent. Several lines are asked about
     * first and then sent as the block they are: a block put into a field that sends on Enter
     * would run every one of its lines before anyone had read them.
     */
    public static void pasteClipboard(CortexShellActivity activity, EditText commandView) {
        ClipboardManager manager =
                (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = manager == null ? null : manager.getPrimaryClip();
        CharSequence text = clip == null || clip.getItemCount() == 0
                ? null
                : clip.getItemAt(0).coerceToText(activity);
        String block = text == null ? "" : pastedBlock(text.toString());
        if (block.isEmpty()) {
            MpFeedback.show(activity, activity.getString(R.string.cortex_term_no_clipboard), null);
            return;
        }
        if (block.indexOf('\n') < 0) {
            insertAtCaret(activity, commandView, block);
            return;
        }
        BaseDialog.builder(activity)
                .setMessage(activity.getString(R.string.cortex_term_paste_confirm,
                        countLines(block)))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok,
                        (dialog, which) -> activity.sendKey(block.replace('\n', '\r') + "\r"))
                .show();
    }

    /** The pasted text as it was copied: blank lines are content, so none of them is dropped. */
    private static String pastedBlock(String pasted) {
        String normalised = pasted.replace("\r\n", "\n").replace('\r', '\n');
        int end = normalised.length();
        while (end > 0 && normalised.charAt(end - 1) == '\n') {
            end--;
        }
        return normalised.substring(0, end);
    }

    /** The number of lines the dialog is about to speak for. */
    private static int countLines(String block) {
        int count = 1;
        for (int i = 0; i < block.length(); i++) {
            if (block.charAt(i) == '\n') {
                count++;
            }
        }
        return count;
    }

    /** Puts text where the caret is, replacing a selection the way typing would. */
    private static void insertAtCaret(CortexShellActivity activity, EditText commandView,
            String text) {
        Editable editable = commandView == null ? null : commandView.getText();
        if (editable == null || text.isEmpty()) {
            return;
        }
        int start = Math.max(0, Math.min(editable.length(), commandView.getSelectionStart()));
        int end = Math.max(0, Math.min(editable.length(), commandView.getSelectionEnd()));
        if (start > end) {
            int swap = start;
            start = end;
            end = swap;
        }
        editable.replace(start, end, text);
    }

    /** Keeps a typed line and returns the new position inside the command history. */
    public static int remember(List<String> history, String command, int historyCursor) {
        if (command.trim().isEmpty()) {
            return historyCursor;
        }
        if (history.isEmpty() || !history.get(history.size() - 1).equals(command)) {
            history.add(command);
            if (history.size() > 100) {
                history.remove(0);
            }
        }
        return history.size();
    }

    /** Walks the typed lines: -1 goes back in time, 1 comes forward to the line being typed. */
    public static int recallHistory(List<String> history, int historyCursor, int delta,
            EditText commandView) {
        if (history.isEmpty()) {
            return historyCursor;
        }
        int next = Math.max(0, Math.min(history.size(), historyCursor + delta));
        if (next == historyCursor) {
            return historyCursor;
        }
        String line = next == history.size() ? "" : history.get(next);
        commandView.setText(line);
        commandView.setSelection(line.length());
        return next;
    }

    /**
     * Turns what the shell wrote into lines and returns the cursor inside the current line.
     * A carriage return only goes back to the start of the line being written and the following
     * characters overwrite what is under the cursor: the echo of a command arrives as
     * {@code ls\r\n}, so wiping the line on every carriage return left the screen with nothing
     * but prompts. A tab stops every {@link #TAB_WIDTH} columns and a backspace steps back over
     * one character.
     */
    public static int writePending(ArrayDeque<String> lines, StringBuilder currentLine,
            int cursor, StringBuilder pending) {
        int length = pending.length();
        for (int i = 0; i < length; i++) {
            char c = pending.charAt(i);
            if (c == '\r') {
                cursor = 0;
            } else if (c == '\n') {
                pushLine(lines, currentLine.toString());
                currentLine.setLength(0);
                cursor = 0;
            } else if (c == '\b') {
                if (cursor > 0) {
                    currentLine.deleteCharAt(cursor - 1);
                    cursor--;
                }
            } else if (c == AnsiStripper.CLEAR_TO_END) {
                if (cursor < currentLine.length()) {
                    currentLine.setLength(cursor);
                }
            } else if (c == '\t') {
                int stop = (cursor / TAB_WIDTH + 1) * TAB_WIDTH;
                while (cursor < stop) {
                    cursor = writeChar(currentLine, cursor, ' ');
                }
            } else if (c >= ' ') {
                cursor = writeChar(currentLine, cursor, c);
            }
        }
        pending.setLength(0);
        return cursor;
    }

    /** Puts one character at the cursor, over whatever a carriage return left there. */
    private static int writeChar(StringBuilder currentLine, int cursor, char c) {
        if (cursor < currentLine.length()) {
            currentLine.setCharAt(cursor, c);
        } else {
            currentLine.append(c);
        }
        return cursor + 1;
    }

    private static void pushLine(ArrayDeque<String> lines, String line) {
        lines.addLast(line);
        while (lines.size() > MAX_LINES) {
            lines.removeFirst();
        }
    }

    /** Builds the tail of the scrollback; older lines stay in memory only. */
    public static String renderTranscript(ArrayDeque<String> lines, StringBuilder currentLine) {
        int skip = Math.max(0, lines.size() - VIEW_LINES);
        StringBuilder view = new StringBuilder();
        Iterator<String> iterator = lines.iterator();
        for (int i = 0; i < skip && iterator.hasNext(); i++) {
            iterator.next();
        }
        while (iterator.hasNext()) {
            view.append(iterator.next()).append('\n');
        }
        view.append(currentLine);
        return view.toString();
    }

    /** Builds the bounded transcript text saved when the screen is recreated. */
    public static String dumpTranscript(ArrayDeque<String> lines, StringBuilder currentLine) {
        StringBuilder all = new StringBuilder();
        for (String line : lines) {
            all.append(line).append('\n');
        }
        all.append(currentLine);
        int overflow = all.length() - MAX_SAVED_CHARS;
        return overflow > 0 ? all.substring(overflow) : all.toString();
    }

    /** Rebuilds the scrollback from saved text and returns the cursor at the end of it. */
    public static int restoreTranscript(ArrayDeque<String> lines, StringBuilder currentLine,
            String saved) {
        lines.clear();
        currentLine.setLength(0);
        int start = 0;
        while (true) {
            int end = saved.indexOf('\n', start);
            if (end < 0) {
                currentLine.append(saved, start, saved.length());
                break;
            }
            pushLine(lines, saved.substring(start, end));
            start = end + 1;
        }
        return currentLine.length();
    }

    public static void scrollToBottom(NestedScrollView outputScroll) {
        outputScroll.post(() -> {
            View child = outputScroll.getChildAt(0);
            if (child != null) {
                outputScroll.scrollTo(0, child.getHeight());
            }
        });
    }

    /**
     * True when the newest line is visible, which is when the screen may follow the output;
     * scrolling up to read something must not be undone by the next line the shell writes.
     */
    public static boolean isAtBottom(NestedScrollView outputScroll, TextView outputView) {
        View child = outputScroll.getChildAt(0);
        if (child == null || outputScroll.getHeight() <= 0) {
            // Before the first layout nothing is scrolled, so the newest line is what shows.
            return true;
        }
        int distance = child.getHeight() - outputScroll.getScrollY() - outputScroll.getHeight();
        return distance <= outputView.getLineHeight() * 3;
    }

    /** The size the terminal is told, in cells and in pixels, from the view that shows it. */
    public static int[] measureTerminalSize(NestedScrollView outputScroll, TextView outputView,
            int terminalRows, int terminalCols) {
        int width = outputScroll.getWidth()
                - outputScroll.getPaddingLeft() - outputScroll.getPaddingRight();
        int height = outputScroll.getHeight()
                - outputScroll.getPaddingTop() - outputScroll.getPaddingBottom();
        float charWidth = outputView.getPaint().measureText("M");
        int lineHeight = outputView.getLineHeight();
        if (width <= 0 || height <= 0 || charWidth <= 0f || lineHeight <= 0) {
            return new int[]{terminalRows, terminalCols, 0, 0};
        }
        int cols = Math.max(MIN_COLS, Math.min(MAX_COLS, (int) (width / charWidth)));
        int rows = Math.max(MIN_ROWS, Math.min(MAX_ROWS, height / lineHeight));
        return new int[]{rows, cols, width, height};
    }

    /** True when a measured size should be reported to the shell. */
    public static boolean shouldResizeTerminal(int[] size, int terminalRows, int terminalCols) {
        if (size[2] <= 0 || size[3] <= 0) {
            return false;
        }
        // The keyboard only takes height away, and resizing the shell for that makes it redraw
        // the prompt in the middle of the transcript. A rotation changes the width, or the
        // height by a lot, and that is worth telling the shell about.
        boolean columnsChanged = size[1] != terminalCols;
        boolean heightChangedALot = Math.abs(size[0] - terminalRows) * 10
                >= Math.max(terminalRows, 1) * 3;
        return columnsChanged || heightChangedALot;
    }

    /** Binds runtime state to the status line and the keys that drive the line being typed. */
    public static void refreshStatus(CortexShellActivity activity, TextView statusView,
            MaterialButton sendButton, MaterialButton interruptButton,
            MaterialButton clearButton, EditText commandView, boolean installing, boolean opening,
            boolean live, @Nullable String installError) {
        boolean installed = CortexRuntime.isRootfsInstalled(activity);
        boolean configured = CortexRuntime.isAptConfigured(activity);
        boolean supported = CortexRuntime.isSupported();
        boolean shipped = CortexRuntime.isRuntimeShipped(activity);

        if (!supported) {
            statusView.setText(R.string.cortex_unsupported);
        } else if (!shipped) {
            statusView.setText(R.string.cortex_runtime_missing);
        } else if (installing) {
            statusView.setText(R.string.cortex_installing);
        } else if (!installed) {
            statusView.setText(installError != null
                    ? activity.getString(R.string.cortex_install_failed, installError)
                    : activity.getString(R.string.cortex_rootfs_missing));
        } else if (!configured) {
            statusView.setText(installError != null
                    ? activity.getString(R.string.cortex_install_failed, installError)
                    : activity.getString(R.string.cortex_rootfs_incomplete));
        } else if (opening) {
            statusView.setText(R.string.cortex_term_opening);
        } else if (!live) {
            statusView.setText(R.string.cortex_term_closed);
        } else {
            statusView.setText(activity.getString(R.string.cortex_shell_ready,
                    CortexRuntime.rootfsDir(activity).getAbsolutePath()));
        }

        // Installing is a one-off that the install window owns: the keys of the line have nothing
        // to do until there is a shell to send it to.
        sendButton.setEnabled(installed && !opening);
        interruptButton.setEnabled(live);
        commandView.setEnabled(installed && !opening);
        // An empty line has nothing to clear, and a disabled one has nothing to type either.
        refreshClearKey(clearButton, commandView);
    }
}
