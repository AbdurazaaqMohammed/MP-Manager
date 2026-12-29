package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.Layout;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;


/**
 * The interactive shell of the Cortex rootfs.
 *
 * <p>The rootfs is installed once; afterwards every line typed here goes to a shell that stays
 * alive on a real terminal ({@link io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession}),
 * so {@code apt}, a prompt, a progress bar and a Ctrl-C all behave as they do on a desktop. The
 * screen is a {@link TextView}: the text is appended as it arrives, escape sequences are removed,
 * and nothing else is involved — no WebView, no JavaScript, no GPU — which is what keeps a long
 * session cheap and hard to break.
 *
 * <p>The shell and its scrollback are held by {@link CortexTerminalStore}, not by this screen:
 * leaving for the main app destroys the screen but not the shell, so coming back finds the
 * terminal as it was, including what was typed in it and the lines its history buttons recall.
 * One terminal, one shell, and a title bar that names it.
 *
 * <p>A full-screen program ({@code vim}, {@code top}, {@code less}) cannot be shown: a text view
 * has no cursor addressing, so its redraws arrive as text. Everything line oriented works.
 */
public final class CortexShellActivity extends BaseActivity implements CortexTerminalStore.Observer {

    /** Lines handed to the text view: laying out the whole scrollback is what costs time. */
    private static final int VIEW_LINES = 300;

    /** What the restored terminal keeps of its output, well inside what a bundle may hold. */
    private static final int RESTORED_CHARS = 2_000;

    /** Lines the command field grows to before it scrolls inside itself. */
    private static final int INPUT_MAX_LINES = 5;

    /**
     * How long a held key waits between steps. Fast enough to cross a long command or the whole
     * history in a second, slow enough that the caret can still be stopped where it is wanted.
     */
    private static final int REPEAT_MS = 80;

    /** Bounds of the reported size: a wild value would only confuse the programs in the shell. */
    private static final int MIN_ROWS = 4;
    private static final int MAX_ROWS = 200;
    private static final int MIN_COLS = 20;
    private static final int MAX_COLS = 400;

    /** What the terminal keeps in a bundle, so a killed process comes back where it was. */
    private static final String STATE_TEXT = "cortex_terminal_text";
    private static final String STATE_DRAFT = "cortex_terminal_draft";

    /** Where the chosen text size is kept, so it is the same size the next time. */
    private static final String PREFS_TERMINAL = "cortex_terminal";
    private static final String PREF_FONT_SIZE = "cortex_terminal_font_size";

    /** Where the two text size buttons stop: smaller is unreadable, larger shows a few words. */
    private static final int MIN_FONT_SP = 10;
    private static final int MAX_FONT_SP = 18;
    private static final int DEFAULT_FONT_SP = 12;


    /** The keys the on-screen bar sends: the software keyboard has no way to type them. */
    private static final String KEY_TAB = "\t";
    private static final String KEY_ESCAPE = "\033";
    private static final String KEY_EOF = "\004";

    private final CortexTerminalStore store = CortexTerminalStore.get();

    private final CortexRootfsManager rootfsManager = CortexRootfsManager.shared();

    private final CortexRootfsManager.Listener installListener = status ->
            AppExecutors.runOnUiIfAlive(CortexShellActivity.this, () -> applyStatus(status));

    private TextView statusView;
    private TextView outputView;
    private EditText commandView;
    private NestedScrollView outputScroll;
    private MaterialButton installButton;
    private MaterialButton sendButton;
    private MaterialButton interruptButton;
    private TextView fontSmallerButton;
    private TextView fontLargerButton;
    private MaterialButton keyTabButton;
    private MaterialButton keyEscapeButton;
    private MaterialButton keyEofButton;

    /** The text size the terminal is drawn at; both the output and what is typed use it. */
    private int fontSizeSp = DEFAULT_FONT_SP;

    /** True while this screen is the one showing the terminals; false from onStop to onStart. */
    private boolean attached;

    /**
     * What the output view already shows. A frame that only grew at its end is appended, so only
     * what is new gets laid out; anything else still replaces the view wholesale.
     */
    private String shownOutput;

    /** True once this screen has put the frame up, so a screen coming back takes the whole tail. */
    private boolean showsFrame;

    /** Last install failure, kept so a status refresh cannot hide it behind a generic hint. */
    @Nullable
    private String installError;

    /** How long a quiet shell still counts as writing for the dot in the title row. */
    private static final long RUNNING_MS = 1000L;
    private static final String STATE_KEYS_EXPANDED = "cortex_terminal_keys_expanded";
    private static final int COLOR_RUNNING = 0xFF34A853;
    private static final int COLOR_IDLE = 0xFF9E9E9E;
    private static final int COLOR_HANDLE = 0xFF9E9E9E;
    /** How far a press on the handle travels before it counts as a pull. */
    private static final int SWIPE_SLOP_DP = 6;

    /** The row of keys that waits above the keys a line is driven with, and the handle for it. */
    private View keysMore;
    private View keysHandle;
    private View keysHandleBar;
    private View stateDot;
    private boolean keysExpanded;
    private boolean running;
    private final Runnable stopRunning = () -> {
        running = false;
        paintStateDot();
    };


    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cortex_shell);
        statusView = findViewById(R.id.cortex_status);
        outputView = findViewById(R.id.cortex_output);
        tuneOutputLayout();
        commandView = findViewById(R.id.cortex_command);
        outputScroll = findViewById(R.id.cortex_output_scroll);
        installButton = findViewById(R.id.cortex_install);
        sendButton = findViewById(R.id.cortex_send);
        interruptButton = findViewById(R.id.cortex_interrupt);
        fontSmallerButton = findViewById(R.id.cortex_font_smaller);
        fontLargerButton = findViewById(R.id.cortex_font_larger);

        findViewById(R.id.cortex_back).setOnClickListener(view -> finish());
        bindRepeatingKey(findViewById(R.id.cortex_key_left), () -> moveCursor(-1));
        bindRepeatingKey(findViewById(R.id.cortex_key_right), () -> moveCursor(1));
        fontSmallerButton.setOnClickListener(view -> changeFontSize(-1));
        fontLargerButton.setOnClickListener(view -> changeFontSize(1));
        installButton.setOnClickListener(view -> startInstall());
        sendButton.setOnClickListener(view -> submitCommand());
        interruptButton.setOnClickListener(view -> interruptShell());
        findViewById(R.id.cortex_clear).setOnClickListener(view -> clearTranscript());
        findViewById(R.id.cortex_paste).setOnClickListener(view -> pasteClipboard());
        findViewById(R.id.cortex_term_home).setOnClickListener(view -> moveCaretToEdge(false));
        findViewById(R.id.cortex_term_end).setOnClickListener(view -> moveCaretToEdge(true));
        findViewById(R.id.cortex_term_page_up).setOnClickListener(view -> pageOutput(-1));
        findViewById(R.id.cortex_term_page_down).setOnClickListener(view -> pageOutput(1));
        bindRepeatingKey(findViewById(R.id.cortex_history_up), () -> recallHistory(-1));
        bindRepeatingKey(findViewById(R.id.cortex_history_down), () -> recallHistory(1));
        keyTabButton = findViewById(R.id.cortex_key_tab);
        keyTabButton.setOnClickListener(view -> sendKey(KEY_TAB));
        keyEscapeButton = findViewById(R.id.cortex_key_escape);
        keyEscapeButton.setOnClickListener(view -> sendKey(KEY_ESCAPE));
        keyEofButton = findViewById(R.id.cortex_key_eof);
        keyEofButton.setOnClickListener(view -> sendKey(KEY_EOF));
        // The shell is told the size it was given, and that size only exists after a layout.
        outputScroll.addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                        applyTerminalSize());

        attached = true;
        store.attach(this, this);
        loadFontSize();
        applyFontSize();

        CortexTerminalSession terminal = store.terminal();
        if (!terminal.hasContent()) {
            // Nothing is on screen, so this is a fresh process: the bundle holds what the last
            // one left behind, and without it the screen starts on an empty terminal.
            if (savedInstanceState != null) {
                restoreTranscript(savedInstanceState);
            }
            if (!terminal.hasContent() && !CortexRuntime.isRootfsInstalled(this)) {
                store.appendText(getString(R.string.cortex_first_run_hint) + "\n\n");
            }
        }

        renderActive();
        applyDraft();
        refreshStatus();
        bindKeysPanel();
        if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_KEYS_EXPANDED, false)) {
            setKeysExpanded(true);
        }
        if (rootfsManager.isRunning()) {
            // The install outlives this screen, so a recreated UI picks the progress back up.
            rootfsManager.install(this, installListener);
        }
        startSession();
    }

    @Override
    protected void onStart() {
        super.onStart();
        attached = true;
        store.attach(this, this);
        // Output that arrived while this screen was away was folded into the line model already,
        // so one render is all it takes to show it; a screen that was left scrolled up stays put.
        boolean follow = isAtBottom();
        applyDraft();
        renderActive();
        refreshStatus();
        if (follow) {
            scrollToBottom();
        }
    }

    @Override
    protected void onStop() {
        // Nothing is drawn from here on: the sessions keep their shells and keep collecting what
        // the shell writes, so coming back shows the whole of it instead of a stale tail.
        attached = false;
        markTerminalIdle();
        saveDraft();
        store.detach(this);
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        saveDraft();
        // The process may be killed while it is in the background: the tail of what the terminal
        // shows and the line that was typed but not sent are what it comes back to.
        state.putString(STATE_TEXT, store.dumpTranscript(RESTORED_CHARS));
        state.putString(STATE_DRAFT, store.terminal().draft);
        state.putBoolean(STATE_KEYS_EXPANDED, keysExpanded);
    }

    /**
     * Puts back the terminal the last process left: what it had on screen and what was typed but
     * not sent. Its shell ended with that process, so the terminal says so before it opens one.
     */
    private void restoreTranscript(Bundle state) {
        if (!store.restoreTranscript(state.getString(STATE_TEXT), state.getString(STATE_DRAFT))) {
            // A live terminal is already there, which is newer than anything the bundle holds.
            return;
        }
        store.appendText("\n[" + getString(R.string.cortex_term_closed) + "]\n");
    }

    /** Reads the chosen text size, falling back to the default when nothing was chosen yet. */
    private void loadFontSize() {
        SharedPreferences stored = getSharedPreferences(PREFS_TERMINAL, MODE_PRIVATE);
        int saved = stored.getInt(PREF_FONT_SIZE, DEFAULT_FONT_SP);
        fontSizeSp = Math.max(MIN_FONT_SP, Math.min(MAX_FONT_SP, saved));
    }

    /** Draws the terminal at the chosen size: what is read and what is typed are one size. */
    private void applyFontSize() {
        if (outputView != null) {
            outputView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp);
        }
        if (commandView != null) {
            commandView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp);
        }
        // These are plain text in the title row, so a size that cannot go any further is shown
        // by fading the key that would do nothing rather than by an outlined disabled button.
        if (fontSmallerButton != null) {
            boolean usable = fontSizeSp > MIN_FONT_SP;
            fontSmallerButton.setEnabled(usable);
            fontSmallerButton.setAlpha(usable ? 1f : 0.35f);
        }
        if (fontLargerButton != null) {
            boolean usable = fontSizeSp < MAX_FONT_SP;
            fontLargerButton.setEnabled(usable);
            fontLargerButton.setAlpha(usable ? 1f : 0.35f);
        }
    }

    /** Steps the text size, remembering the choice and telling the shell its new size. */
    private void changeFontSize(int delta) {
        int next = Math.max(MIN_FONT_SP, Math.min(MAX_FONT_SP, fontSizeSp + delta));
        if (next == fontSizeSp) {
            return;
        }
        fontSizeSp = next;
        getSharedPreferences(PREFS_TERMINAL, MODE_PRIVATE)
                .edit()
                .putInt(PREF_FONT_SIZE, fontSizeSp)
                .apply();
        applyFontSize();
        // Bigger text means fewer columns and rows, and the programs in the shell should know.
        applyTerminalSize();
    }

    /**
     * Moves the caret inside what is being typed, for fixing a typo before it is sent. It stays
     * inside the field: the cursor keys of a hardware keyboard are not what this sends, so no
     * escape sequence goes to the shell for it.
     */
    private void moveCursor(int delta) {
        if (commandView == null) {
            return;
        }
        int length = commandView.length();
        int start = Math.max(0, Math.min(length, commandView.getSelectionStart()));
        int end = Math.max(0, Math.min(length, commandView.getSelectionEnd()));
        // The focus went to the key that was just pressed, and a caret only shows in a field that
        // has it: without this the cursor moves and nothing on screen says so.
        commandView.requestFocus();
        if (start != end) {
            // A selection is where a left press means its start and a right press means its end.
            int caret = delta < 0 ? start : end;
            commandView.setSelection(caret);
            return;
        }
        int caret = Math.max(0, Math.min(length, start + delta));
        commandView.setSelection(caret);
    }

    /**
     * Sends the caret to one end of what is being typed. The cursor keys step a character at a
     * time and repeat while held, but a long line is still quicker to fix from either end.
     */
    private void moveCaretToEdge(boolean toEnd) {
        if (commandView == null) {
            return;
        }
        // A caret only shows in a field with focus, and the press went to the key.
        commandView.requestFocus();
        commandView.setSelection(toEnd ? commandView.length() : 0);
    }

    /**
     * Turns the output back or forward by about a screen. The output follows the shell only while
     * the newest line is in sight, so turning back is also how following is paused: the next line
     * the shell writes will not pull the view down again while it is read further up.
     */
    private void pageOutput(int direction) {
        if (outputScroll == null) {
            return;
        }
        int line = outputView == null ? 0 : outputView.getLineHeight();
        // Two lines of overlap, so the line that was at the edge is still there to read on.
        int page = Math.max(line * 2, outputScroll.getHeight() - line * 2);
        outputScroll.smoothScrollBy(0, direction * page);
    }

    /** Wires the second row of keys, the handle that opens it and the dot in the title row. */
    private void bindKeysPanel() {
        keysMore = findViewById(R.id.cortex_keyboard_more);
        keysHandle = findViewById(R.id.cortex_keys_handle);
        stateDot = findViewById(R.id.cortex_state_dot);
        keysHandleBar = findViewById(R.id.cortex_keys_handle_bar);
        paintRoundBar(keysHandleBar, COLOR_HANDLE);
        paintStateDot();
        keysHandle.setOnClickListener(view -> setKeysExpanded(!keysExpanded));
        // The pull is watched here rather than by a fling: a slow pull is the same gesture to the
        // hand as a quick one, and the click above still runs when there was no pull at all.
        keysHandle.setOnTouchListener(new View.OnTouchListener() {
            private float downX;
            private float downY;
            private boolean pulled;

            @Override
            public boolean onTouch(View view, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getX();
                        downY = event.getY();
                        pulled = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dy = event.getY() - downY;
                        float dx = event.getX() - downX;
                        if (!pulled && Math.abs(dy) >= dp(SWIPE_SLOP_DP)
                                && Math.abs(dy) > Math.abs(dx)) {
                            pulled = true;
                            setKeysExpanded(dy < 0);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!pulled) {
                            view.performClick();
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
    }

    /** Opens or closes the second row of keys: it slides up out of the handle above the keys. */
    private void setKeysExpanded(boolean expanded) {
        if (keysMore == null) {
            return;
        }
        keysExpanded = expanded;
        keysMore.animate().cancel();
        if (keysHandleBar != null) {
            // A dimmer bar says the second row is already out, so the pull that closes it is found.
            keysHandleBar.setAlpha(expanded ? 0.45f : 1f);
        }
        if (expanded) {
            keysMore.setVisibility(View.VISIBLE);
            keysMore.setAlpha(0f);
            keysMore.setTranslationY(dp(8));
            keysMore.animate().alpha(1f).translationY(0f).setDuration(120).start();
        } else {
            keysMore.setVisibility(View.GONE);
            keysMore.setAlpha(1f);
            keysMore.setTranslationY(0f);
        }
        // The output gave up a row of keys or took it back: keep the last line in sight if it was.
        if (isAtBottom()) {
            scrollToBottom();
        }
    }

    /** Marks the shell as writing: the dot stays green until the shell has been quiet a second. */
    private void markTerminalRunning() {
        Handler main = AppExecutors.mainHandler();
        main.removeCallbacks(stopRunning);
        if (!running) {
            running = true;
            paintStateDot();
        }
        main.postDelayed(stopRunning, RUNNING_MS);
    }

    /** Takes the dot back to idle, for when nothing is drawn any more. */
    private void markTerminalIdle() {
        AppExecutors.mainHandler().removeCallbacks(stopRunning);
        if (running) {
            running = false;
            paintStateDot();
        }
    }

    private void paintStateDot() {
        if (stateDot == null) {
            return;
        }
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(running ? COLOR_RUNNING : COLOR_IDLE);
        stateDot.setBackground(dot);
    }

    private void paintRoundBar(View bar, int color) {
        if (bar == null) {
            return;
        }
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(2));
        shape.setColor(color);
        bar.setBackground(shape);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                getResources().getDisplayMetrics()));
    }

    /**
     * Makes a key step while it is held: a press steps once, and holding on steps again every
     * {@link #REPEAT_MS} until the finger lifts. The two rows of keys only ever do one thing, so a
     * held key repeating itself is just the faster way of doing it, with no menu to open.
     *
     * <p>The long press that starts the run also consumes the release, so a held key does not step
     * once more on the way up. Releasing, cancelling and sliding off the key all stop the run: one
     * that kept stepping after the finger was gone would walk the caret or the history to the end
     * with nothing on screen to stop it. The run also ends by itself once the screen is no longer
     * attached, so a key held across a rotation cannot keep posting to a dead screen.
     */
    private void bindRepeatingKey(View view, Runnable step) {
        final Handler main = AppExecutors.mainHandler();
        final Runnable[] repeat = new Runnable[1];
        repeat[0] = () -> {
            if (!attached) {
                return;
            }
            step.run();
            main.postDelayed(repeat[0], REPEAT_MS);
        };
        view.setOnClickListener(pressed -> step.run());
        view.setOnLongClickListener(held -> {
            if (attached) {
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

    @Override
    protected void onDestroy() {
        // The terminals outlive this screen: leaving for the main app must not end a running
        // command, and coming back must find the same shell and the same transcript.
        store.detach(this);
        rootfsManager.clearListener(installListener);
        super.onDestroy();
    }

    @Override
    public void onActiveChanged() {
        if (!attached) {
            return;
        }
        renderActive();
        refreshStatus();
        applyTerminalSize();
    }

    @Override
    public void onOutputReady() {
        if (!attached) {
            return;
        }
        markTerminalRunning();
        boolean follow = isAtBottom();
        renderActive();
        if (follow) {
            scrollToBottom();
        }
    }

    /** Opens the shell of the shown terminal, if it has none yet. */
    private void startSession() {
        CortexTerminalSession active = store.terminal();
        if (active == null) {
            return;
        }
        // The size is recorded first: the shell is told it as soon as it exists.
        recordTerminalSize(active);
        store.open();
    }










    /** Keeps what was typed, so the screen going away does not lose it. */
    private void saveDraft() {
        CortexTerminalSession active = store.terminal();
        Editable text = commandView == null ? null : commandView.getText();
        if (active != null && text != null) {
            active.draft = text.toString();
        }
    }

    /** Puts back what was typed in the terminal that is now shown. */
    private void applyDraft() {
        if (commandView == null) {
            return;
        }
        CortexTerminalSession active = store.terminal();
        String draft = active == null ? "" : active.draft;
        commandView.setText(draft);
        commandView.setSelection(draft.length());
    }

    /**
     * Lays the output out the cheap way: it is monospaced terminal text, so neither the balanced
     * line breaker nor hyphenation earns its cost here, and the font padding around every line is
     * room the transcript would rather have.
     */
    private void tuneOutputLayout() {
        outputView.setIncludeFontPadding(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            outputView.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
            outputView.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
        }
    }

    /**
     * Puts the tail of the shown terminal's scrollback on screen.
     *
     * <p>While output runs the frame keeps growing at its end, so the view takes what is new
     * instead of the whole tail: laying out three hundred lines again is what makes a flooding
     * shell stutter. The text the view ends up with is the frame either way.
     */
    private void renderActive() {
        CortexTerminalSession active = store.terminal();
        if (active == null) {
            if (shownOutput == null || !shownOutput.isEmpty()) {
                outputView.setText("");
                shownOutput = "";
            }
            showsFrame = false;
            return;
        }
        // A screen that has just been put up holds nothing yet, whatever the terminal remembers.
        String tail = showsFrame ? store.renderDelta(VIEW_LINES) : null;
        if (tail != null) {
            if (!tail.isEmpty()) {
                outputView.append(tail);
            }
            // The view holds the frame, but its text was not kept here to compare against.
            shownOutput = null;
        } else {
            String text = store.render(VIEW_LINES);
            if (!text.equals(shownOutput)) {
                outputView.setText(text);
            }
            shownOutput = text;
        }
        showsFrame = true;
        store.markFrame();
    }

    /** Sends the typed line to the shown terminal, opening its shell first if it has ended. */
    private void submitCommand() {
        CortexTerminalSession active = store.terminal();
        if (active == null) {
            return;
        }
        if (active.pty == null && !store.available()) {
            // The line would have nowhere to go, so it stays in the field instead of vanishing.
            MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
            return;
        }
        Editable input = commandView.getText();
        String command = input == null ? "" : input.toString();
        if (input != null) {
            input.clear();
        }
        // The draft is what the field shows when this tab comes back: an emptied field with the
        // line still in it would return full of the command that was just sent.
        active.draft = "";
        if (active.pty == null) {
            // No shell yet: the line is kept and goes out the moment there is one.
            store.submit(command);
            if (active.opening) {
                MpFeedback.show(this, getString(R.string.cortex_term_opening), null);
            } else {
                store.open();
            }
            return;
        }
        store.submit(command);
    }

    private void interruptShell() {
        CortexTerminalSession active = store.terminal();
        if (active != null) {
            store.interrupt();
        }
    }

    /**
     * Sends one key from the bar under the transcript. A key pressed while the shell is still
     * opening waits in the same queue as a typed line and goes out in the order it was pressed.
     */
    private void sendKey(String sequence) {
        CortexTerminalSession active = store.terminal();
        if (active == null) {
            return;
        }
        if (active.pty == null) {
            if (!store.available()) {
                MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
                return;
            }
            if (active.opening) {
                store.sendKey(sequence);
            } else {
                // Whatever the key was meant to continue is gone with the shell, so it is dropped
                // and the terminal is reopened instead of sending a key nobody asked for.
                store.open();
            }
            return;
        }
        store.sendKey(sequence);
    }

    /**
     * Puts the clipboard on the command line, which is how a long path is retyped. One line goes
     * in at the caret, where it can be read over before it is sent. Several lines are asked about
     * first and then sent as the block they are: a block put into a field that sends on Enter
     * would run every one of its lines before anyone had read them.
     */
    private void pasteClipboard() {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = manager == null ? null : manager.getPrimaryClip();
        CharSequence text = clip == null || clip.getItemCount() == 0
                ? null
                : clip.getItemAt(0).coerceToText(this);
        String pasted = text == null ? "" : text.toString();
        if (pasted.trim().isEmpty()) {
            MpFeedback.show(this, getString(R.string.cortex_term_no_clipboard), null);
            return;
        }
        String block = pastedBlock(pasted);
        if (block.isEmpty()) {
            MpFeedback.show(this, getString(R.string.cortex_term_no_clipboard), null);
            return;
        }
        if (block.indexOf('\n') < 0) {
            // One line is a command being typed, not a script: it goes into the field as it is,
            // with no trailing newline to send it before it can be read.
            insertAtCaret(block);
            return;
        }
        confirmPaste(block);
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

    /** Offers a pasted block as commands, because running it silently is not a paste. */
    private void confirmPaste(String block) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.cortex_term_paste_confirm, countLines(block)))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok,
                        (dialog, which) -> sendPastedBlock(block))
                .show();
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

    /**
     * Sends a pasted block as one piece: the newlines become the return key and the whole text
     * goes out together, because a shell fed one line at a time never sees a block as a block.
     */
    private void sendPastedBlock(String block) {
        CortexTerminalSession active = store.terminal();
        if (active == null) {
            return;
        }
        if (active.pty == null && !store.available()) {
            MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
            return;
        }
        // Text handed over before the shell exists waits in its queue and goes out in this order.
        store.sendBlock(block.replace('\n', '\r') + "\r");
        if (active.pty == null) {
            if (active.opening) {
                MpFeedback.show(this, getString(R.string.cortex_term_opening), null);
            } else {
                store.open();
            }
        }
    }

    /** Puts text where the caret is, replacing a selection the way typing would. */
    private void insertAtCaret(String text) {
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

    /** Walks the typed lines of the shown terminal with the two arrow buttons. */
    private void recallHistory(int delta) {
        CortexTerminalSession active = store.terminal();
        if (active == null) {
            return;
        }
        String line = store.recall(delta);
        if (line == null) {
            return;
        }
        commandView.setText(line);
        commandView.setSelection(line.length());
    }

    private void startInstall() {
        boolean installed = CortexRuntime.isRootfsInstalled(this);
        boolean configured = CortexRuntime.isAptConfigured(this);
        if (rootfsManager.isRunning() || (installed && configured)) {
            return;
        }
        installError = null;
        statusView.setText(R.string.cortex_installing);
        installButton.setEnabled(false);
        rootfsManager.install(this, installListener);
    }

    private void applyStatus(CortexRootfsManager.Status status) {
        switch (status.phase) {
            case DOWNLOADING:
                statusView.setText(status.percent() >= 0
                        ? getString(R.string.cortex_downloading_percent, status.percent())
                        : getString(R.string.cortex_downloading));
                return;
            case VERIFYING:
                statusView.setText(R.string.cortex_verifying);
                return;
            case UNPACKING:
                statusView.setText(getString(R.string.cortex_unpacking, status.progress));
                return;
            case CONFIGURING:
                statusView.setText(R.string.cortex_configuring);
                return;
            case READY:
                installError = null;
                MpFeedback.show(this, getString(R.string.cortex_install_done), null);
                refreshStatus();
                startSession();
                return;
            case FAILED:
            default:
                // refreshStatus() runs first here on purpose: the failure text is written last,
                // otherwise the generic "install the rootfs first" hint would replace it and the
                // user would never see why the install failed.
                installError = status.detail == null ? "" : status.detail;
                refreshStatus();
                return;
        }
    }

    private void clearTranscript() {
        CortexTerminalSession active = store.terminal();
        if (active == null) {
            return;
        }
        store.clear();
        renderActive();
    }

    private void scrollToBottom() {
        if (outputScroll == null) {
            return;
        }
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
    private boolean isAtBottom() {
        View child = outputScroll.getChildAt(0);
        if (child == null || outputScroll.getHeight() <= 0) {
            // Before the first layout nothing is scrolled, so the newest line is what shows.
            return true;
        }
        int distance = child.getHeight() - outputScroll.getScrollY() - outputScroll.getHeight();
        return distance <= outputView.getLineHeight() * 3;
    }

    /** The size the terminal is told, in cells and in pixels, from the view that shows it. */
    private int[] measureTerminalSize() {
        int width = outputScroll.getWidth()
                - outputScroll.getPaddingLeft() - outputScroll.getPaddingRight();
        int height = outputScroll.getHeight()
                - outputScroll.getPaddingTop() - outputScroll.getPaddingBottom();
        float charWidth = outputView.getPaint().measureText("M");
        int lineHeight = outputView.getLineHeight();
        CortexTerminalSession active = store.terminal();
        int knownRows = active == null ? CortexTerminalStore.DEFAULT_ROWS : active.rows;
        int knownCols = active == null ? CortexTerminalStore.DEFAULT_COLS : active.cols;
        if (width <= 0 || height <= 0 || charWidth <= 0f || lineHeight <= 0) {
            return new int[]{knownRows, knownCols, 0, 0};
        }
        int cols = Math.max(MIN_COLS, Math.min(MAX_COLS, (int) (width / charWidth)));
        int rows = Math.max(MIN_ROWS, Math.min(MAX_ROWS, height / lineHeight));
        return new int[]{rows, cols, width, height};
    }

    /** Records the measured size for the shown terminal, before it has a shell to tell it to. */
    private void recordTerminalSize(CortexTerminalSession target) {
        int[] size = measureTerminalSize();
        if (size[2] <= 0 || size[3] <= 0) {
            return;
        }
        store.resize(size[0], size[1], size[2], size[3]);
    }

    private void applyTerminalSize() {
        CortexTerminalSession active = store.terminal();
        if (active == null || active.pty == null) {
            return;
        }
        int[] size = measureTerminalSize();
        if (size[2] <= 0 || size[3] <= 0) {
            return;
        }
        // The keyboard only takes height away, and resizing the shell for that makes it redraw
        // the prompt in the middle of the transcript. It takes about two fifths of the height, so
        // only a change well past that — a rotation — is worth telling the shell about.
        boolean columnsChanged = size[1] != active.cols;
        boolean heightChangedALot = Math.abs(size[0] - active.rows) * 10
                >= Math.max(active.rows, 1) * 6;
        if (!columnsChanged && !heightChangedALot) {
            return;
        }
        store.resize(size[0], size[1], size[2], size[3]);
    }

    private void refreshStatus() {
        boolean installed = CortexRuntime.isRootfsInstalled(this);
        boolean configured = CortexRuntime.isAptConfigured(this);
        boolean supported = CortexRuntime.isSupported();
        boolean shipped = CortexRuntime.isRuntimeShipped(this);
        boolean installing = rootfsManager.isRunning();
        CortexTerminalSession active = store.terminal();
        boolean opening = active != null && active.opening;
        boolean live = active != null && active.pty != null;

        String message;
        if (!supported) {
            message = getString(R.string.cortex_unsupported);
        } else if (!shipped) {
            message = getString(R.string.cortex_runtime_missing);
        } else if (installing) {
            message = getString(R.string.cortex_installing);
        } else if (!installed) {
            message = installError != null
                    ? getString(R.string.cortex_install_failed, installError)
                    : getString(R.string.cortex_rootfs_missing);
        } else if (!configured) {
            message = installError != null
                    ? getString(R.string.cortex_install_failed, installError)
                    : getString(R.string.cortex_rootfs_incomplete);
        } else if (opening) {
            message = getString(R.string.cortex_term_opening);
        } else if (!live) {
            message = getString(R.string.cortex_term_closed);
        } else {
            // A terminal that works says nothing: the line it would take is one more line of its
            // own output on a phone screen.
            message = null;
        }
        if (message == null) {
            statusView.setText(getString(R.string.cortex_shell_ready,
                    CortexRuntime.rootfsDir(this).getAbsolutePath()));
        } else {
            statusView.setText(message);
        }
        statusView.setVisibility(message == null ? View.GONE : View.VISIBLE);

        // Installing is a one-off: once the rootfs is there the button has nothing left to do and
        // would only take the place of the title.
        installButton.setVisibility(installed && configured ? View.GONE : View.VISIBLE);
        installButton.setEnabled(supported && shipped && !installing);
        sendButton.setEnabled(installed && !opening);
        interruptButton.setEnabled(live);
        commandView.setEnabled(installed && !opening);
        // These three keys have nothing to act on without a shell, and pressing one would only
        // reopen it: they say the same thing the interrupt button says.
        boolean keysEnabled = live && installed;
        if (keyTabButton != null) {
            keyTabButton.setEnabled(keysEnabled);
            keyEscapeButton.setEnabled(keysEnabled);
            keyEofButton.setEnabled(keysEnabled);
        }
    }
}
