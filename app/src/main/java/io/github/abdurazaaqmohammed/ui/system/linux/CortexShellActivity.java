package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.AnsiStripper;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ExecutorService;

/**
 * An interactive shell of the Cortex rootfs.
 *
 * <p>The rootfs is installed once; afterwards every line typed here goes to a shell that stays
 * alive on a real terminal ({@link CortexPtySession}), so {@code apt}, a prompt, a progress bar
 * and a Ctrl-C all behave as they do on a desktop. The screen is a {@link TextView}: the text is
 * appended as it arrives, escape sequences are removed, and nothing else is involved — no WebView,
 * no JavaScript, no GPU — which is what keeps a long session cheap and hard to break.
 *
 * <p>A full-screen program ({@code vim}, {@code top}, {@code less}) cannot be shown: a text view
 * has no cursor addressing, so its redraws arrive as text. Everything line oriented works.
 */
public final class CortexShellActivity extends BaseActivity {

    /** Lines kept in memory; a command that floods output must not exhaust memory. */
    private static final int MAX_LINES = 4000;

    /** Lines handed to the text view: laying out the whole scrollback is what costs time. */
    private static final int VIEW_LINES = 300;

    /** What a recreated screen puts back; a bundle is not a place for a huge scrollback. */
    private static final int MAX_SAVED_CHARS = 100_000;

    /** Output is folded into the TextView at most this often instead of once per read. */
    private static final long FLUSH_DELAY_MS = 60L;

    /** A shell flooding the screen is folded less often, which caps the layout cost. */
    private static final long FLUSH_BUSY_MS = 180L;

    /** Pending characters above this mean the shell is flooding. */
    private static final int BUSY_CHARS = 4000;

    /** How long a submitted line may stay unanswered before the screen says so. */
    private static final long SILENCE_MS = 1500L;

    /** Where a tab stops, in characters, which is the width the terminal itself uses. */
    private static final int TAB_WIDTH = 8;

    /** The terminal's size until the output view has been measured. */
    private static final int DEFAULT_ROWS = 24;
    private static final int DEFAULT_COLS = 80;

    /** Bounds of the reported size: a wild value would only confuse the programs in the shell. */
    private static final int MIN_ROWS = 4;
    private static final int MAX_ROWS = 200;
    private static final int MIN_COLS = 20;
    private static final int MAX_COLS = 400;

    private static final String STATE_TRANSCRIPT = "cortex_transcript";

    /** The keys the on-screen bar sends: the software keyboard has no way to type them. */
    private static final String KEY_TAB = "\t";
    private static final String KEY_ESCAPE = "\033";
    private static final String KEY_EOF = "\004";

    private final ExecutorService worker = AppExecutors.io();

    /** Finished lines, oldest first, bounded by {@link #MAX_LINES}. */
    private final ArrayDeque<String> lines = new ArrayDeque<>();

    /** The line the shell is still writing; a {@code \r} rewrites it in place. */
    private final StringBuilder currentLine = new StringBuilder();
    /** Where the next character lands inside {@link #currentLine}; a carriage return sets it to 0. */
    private int cursor;

    /** Lines typed here, oldest first, recalled by the history buttons. */
    private final List<String> history = new ArrayList<>();

    /** Where the history buttons sit: {@code history.size()} means the line being typed. */
    private int historyCursor;

    /** Output that was read but is not on screen yet; touched on the main thread only. */
    private final StringBuilder pending = new StringBuilder();



    /** True while the last submitted line has produced no output yet. */
    private boolean awaitingReply;

    /** Bumped per submitted line, so a stale silence report cannot fire. */
    private int watchdogToken;

    /** Lines typed while no shell was live yet; they go to the shell as soon as there is one. */
    private final StringBuilder queuedInput = new StringBuilder();

    private final CortexRootfsManager rootfsManager = CortexRootfsManager.shared();

    private TextView statusView;
    private TextView outputView;
    private EditText commandView;
    private NestedScrollView outputScroll;
    private MaterialButton installButton;
    private MaterialButton sendButton;
    private MaterialButton interruptButton;

    /** The live shell, or null while it is opening and after it has ended. */
    private volatile CortexPtySession session;

    private boolean opening;
    private boolean closing;
    private boolean flushScheduled;

    private int terminalRows = DEFAULT_ROWS;
    private int terminalCols = DEFAULT_COLS;

    /** Last install failure, kept so a status refresh cannot hide it behind a generic hint. */
    @Nullable
    private String installError;

    private final Runnable flushOutput = () -> {
        flushScheduled = false;
        if (isFinishing() || isDestroyed() || pending.length() == 0) {
            return;
        }
        boolean follow = isAtBottom();
        writePending();
        renderTranscript();
        if (follow) {
            scrollToBottom();
        }
    };

    private final CortexPtySession.Listener sessionListener = new CortexPtySession.Listener() {
        @Override
        public void onOutput(String text) {
            append(text);
        }

        @Override
        public void onExit(final int code) {
            AppExecutors.runOnUiIfAlive(CortexShellActivity.this, () -> {
                session = null;
                append("\n[" + getString(R.string.cortex_exit_code, code) + "]\n");
                refreshStatus();
            });
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cortex_shell);
        statusView = findViewById(R.id.cortex_status);
        outputView = findViewById(R.id.cortex_output);
        commandView = findViewById(R.id.cortex_command);
        outputScroll = findViewById(R.id.cortex_output_scroll);
        installButton = findViewById(R.id.cortex_install);
        sendButton = findViewById(R.id.cortex_send);
        interruptButton = findViewById(R.id.cortex_interrupt);

        findViewById(R.id.cortex_back).setOnClickListener(view -> finish());
        installButton.setOnClickListener(view -> startInstall());
        sendButton.setOnClickListener(view -> submitCommand());
        interruptButton.setOnClickListener(view -> interruptShell());
        findViewById(R.id.cortex_clear).setOnClickListener(view -> clearTranscript());
        findViewById(R.id.cortex_paste).setOnClickListener(view -> pasteClipboard());
        findViewById(R.id.cortex_history_up).setOnClickListener(view -> recallHistory(-1));
        findViewById(R.id.cortex_history_down).setOnClickListener(view -> recallHistory(1));
        findViewById(R.id.cortex_key_tab).setOnClickListener(view -> sendKey(KEY_TAB));
        findViewById(R.id.cortex_key_escape).setOnClickListener(view -> sendKey(KEY_ESCAPE));
        findViewById(R.id.cortex_key_eof).setOnClickListener(view -> sendKey(KEY_EOF));
        // imeOptions="actionSend" only shows the key; without this the key does nothing.
        commandView.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND
                    || actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE) {
                submitCommand();
                return true;
            }
            return false;
        });
        // The shell is told the size it was given, and that size only exists after a layout.
        outputScroll.addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                        applyTerminalSize());

        if (savedInstanceState != null) {
            String saved = savedInstanceState.getString(STATE_TRANSCRIPT);
            if (saved != null) {
                restoreTranscript(saved);
            }
        }
        if (lines.isEmpty() && currentLine.length() == 0
                && !CortexRuntime.isRootfsInstalled(this)) {
            append(getString(R.string.cortex_first_run_hint) + "\n\n");
        }

        refreshStatus();
        CortexRootfsManager.Status last = rootfsManager.lastStatus();
        if (rootfsManager.isRunning() && last != null) {
            // The install outlives this screen, so a recreated UI picks the progress back up.
            applyStatus(last);
        }
        startSession();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(STATE_TRANSCRIPT, dumpTranscript());
    }

    @Override
    protected void onDestroy() {
        AppExecutors.mainHandler().removeCallbacks(flushOutput);
        flushScheduled = false;
        // The shell belongs to this screen: its process group goes away with it, and the read
        // thread closes the descriptor once the read it is blocked in ends.
        closing = true;
        CortexPtySession current = session;
        session = null;
        if (current != null) {
            current.close();
        }
        super.onDestroy();
    }

    private void startSession() {
        if (session != null || opening || closing || !shellAvailable()) {
            return;
        }
        final int[] size = measureTerminalSize();
        opening = true;
        refreshStatus();
        // Starting a program in the rootfs touches the file system: never on the main thread.
        worker.execute(() -> {
            try {
                final CortexPtySession opened = CortexPtySession.open(
                        this, size[0], size[1], size[2], size[3], sessionListener);
                AppExecutors.runOnUiIfAlive(this, () -> {
                    opening = false;
                    if (closing || isFinishing() || isDestroyed()) {
                        // The read has to run once for the terminal to be released.
                        opened.start();
                        opened.close();
                        return;
                    }
                    session = opened;
                    // Started once this field points at it: the exit it reports clears the field.
                    opened.start();
                    applyTerminalSize();
                    sendQueued(opened);
                    refreshStatus();
                });
            } catch (final IOException error) {
                final String message = error.getMessage();
                AppExecutors.runOnUiIfAlive(this, () -> {
                    opening = false;
                    append("\n" + message + "\n");
                    refreshStatus();
                });
            }
        });
    }

    /** True when a shell can exist at all: the device, the libraries and the rootfs are there. */
    private boolean shellAvailable() {
        return CortexRuntime.isSupported()
                && CortexRuntime.isRuntimeShipped(this)
                && CortexRuntime.isRootfsInstalled(this);
    }

    /** Sends what was typed while the shell was still opening, instead of dropping it. */
    private void sendQueued(CortexPtySession target) {
        if (queuedInput.length() == 0) {
            return;
        }
        final String lines = queuedInput.toString();
        queuedInput.setLength(0);
        worker.execute(() -> target.write(lines));
    }

    /** Sends the typed line to the shell, opening a session first if the last one has ended. */
    private void submitCommand() {
        Editable input = commandView.getText();
        String command = input == null ? "" : input.toString();
        if (input != null) {
            input.clear();
        }
        remember(command);
        CortexPtySession current = session;
        if (current == null) {
            if (!shellAvailable()) {
                MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
                return;
            }
            // No shell yet: the line is kept and goes out the moment there is one.
            queuedInput.append(command).append('\r');
            if (opening) {
                MpFeedback.show(this, getString(R.string.cortex_term_opening), null);
            } else {
                startSession();
            }
            return;
        }
        // A terminal is sent a carriage return on Enter, the byte a keyboard would send. The
        // write happens off the main thread: a terminal whose buffer is full blocks until the
        // shell reads, which is not something the UI thread may do.
        final String line = command + "\r";
        awaitingReply = !command.trim().isEmpty();
        armSilenceReport();
        worker.execute(() -> {
            if (!current.write(line)) {
                reportWriteFailure();
            }
        });
    }

    private void interruptShell() {
        final CortexPtySession current = session;
        if (current != null) {
            // Typing into a terminal whose buffer is full blocks, so not on the main thread.
            worker.execute(current::interrupt);
        }
    }

    /**
     * Sends one key from the bar under the transcript. The shell echoes what it receives, so
     * nothing is written into the transcript from here; a key pressed while the shell is still
     * opening waits in the same queue as a typed line and goes out in the order it was pressed.
     */
    private void sendKey(String sequence) {
        final CortexPtySession current = session;
        if (current == null) {
            if (!shellAvailable()) {
                MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
                return;
            }
            if (opening) {
                queuedInput.append(sequence);
            } else {
                // Whatever the key was meant to continue is gone with the shell, so it is dropped
                // and the terminal is reopened instead of sending a key nobody asked for.
                startSession();
            }
            return;
        }
        // A terminal whose buffer is full blocks the write, so not on the main thread.
        worker.execute(() -> {
            if (!current.write(sequence)) {
                reportWriteFailure();
            }
        });
    }

    /** Puts the clipboard on the command line, which is how a long path is retyped. */
    private void pasteClipboard() {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = manager == null ? null : manager.getPrimaryClip();
        CharSequence text = clip == null || clip.getItemCount() == 0
                ? null
                : clip.getItemAt(0).coerceToText(this);
        String pasted = text == null
                ? ""
                : text.toString().replace('\n', ' ').replace('\r', ' ');
        if (pasted.isEmpty()) {
            MpFeedback.show(this, getString(R.string.cortex_term_no_clipboard), null);
            return;
        }
        Editable editable = commandView.getText();
        if (editable == null) {
            return;
        }
        int at = Math.max(0, commandView.getSelectionStart());
        editable.replace(at, at, pasted);
    }

    /** Keeps a typed line so the history buttons can bring it back. */
    private void remember(String command) {
        if (command.trim().isEmpty()) {
            return;
        }
        if (history.isEmpty() || !history.get(history.size() - 1).equals(command)) {
            history.add(command);
            if (history.size() > 100) {
                history.remove(0);
            }
        }
        historyCursor = history.size();
    }

    /** Walks the typed lines: -1 goes back in time, 1 comes forward to the line being typed. */
    private void recallHistory(int delta) {
        if (history.isEmpty()) {
            return;
        }
        int next = Math.max(0, Math.min(history.size(), historyCursor + delta));
        if (next == historyCursor) {
            return;
        }
        historyCursor = next;
        String line = next == history.size() ? "" : history.get(next);
        commandView.setText(line);
        commandView.setSelection(line.length());
    }

    /**
     * Reports a line that produced no output at all. Without this a terminal that took the
     * bytes but never answered looks exactly like one that ignored them.
     */
    private void armSilenceReport() {
        final int token = ++watchdogToken;
        AppExecutors.mainHandler().postDelayed(() -> {
            if (token != watchdogToken || !awaitingReply || isFinishing() || isDestroyed()) {
                return;
            }
            awaitingReply = false;
            append("\n[" + getString(R.string.cortex_term_silent) + "]\n");
        }, SILENCE_MS);
    }

    private void reportWriteFailure() {
        AppExecutors.runOnUiIfAlive(this, () -> {
            awaitingReply = false;
            append("\n[" + getString(R.string.cortex_term_write_failed) + "]\n");
        });
    }

    private void startInstall() {
        if (rootfsManager.isRunning() || CortexRuntime.isRootfsInstalled(this)) {
            return;
        }
        installError = null;
        statusView.setText(R.string.cortex_installing);
        installButton.setEnabled(false);
        rootfsManager.install(this, status -> AppExecutors.runOnUiIfAlive(
                CortexShellActivity.this, () -> applyStatus(status)));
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
        AppExecutors.mainHandler().removeCallbacks(flushOutput);
        flushScheduled = false;
        pending.setLength(0);
        lines.clear();
        currentLine.setLength(0);
        outputView.setText("");
            cursor = 0;
    }

    /**
     * Moves what was read into the transcript. A {@code \r} is not kept: it means the line it
     * stands on is drawn again from its start, so that line is dropped first and the text that
     * follows replaces it. A tab is widened to the next stop, and a backspace takes away the
     * character before it, which is what a {@code \b} that arrived in an earlier read means.
     */
    /**
     * Turns what the shell wrote into lines. A carriage return rewrites the line being written,
     * which is how a progress bar stays one line; a tab stops every {@link #TAB_WIDTH} columns;
     * a backspace removes the character before it.
     */
        /**
     * Turns what the shell wrote into lines. A carriage return only goes back to the start of the
     * line being written and the following characters overwrite what is under the cursor: the
     * echo of a command arrives as {@code ls\r\n}, so wiping the line on every carriage return
     * left the screen with nothing but prompts. A tab stops every {@link #TAB_WIDTH} columns and a
     * backspace steps back over one character.
     */
    private void writePending() {
        int length = pending.length();
        for (int i = 0; i < length; i++) {
            char c = pending.charAt(i);
            if (c == '\r') {
                cursor = 0;
            } else if (c == '\n') {
                pushLine(currentLine.toString());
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
                    writeChar(' ');
                }
            } else if (c >= ' ') {
                writeChar(c);
            }
        }
        pending.setLength(0);
    }

    /** Puts one character at the cursor, over whatever a carriage return left there. */
    private void writeChar(char c) {
        if (cursor < currentLine.length()) {
            currentLine.setCharAt(cursor, c);
        } else {
            currentLine.append(c);
        }
        cursor++;
    }

    private void pushLine(String line) {
        lines.addLast(line);
        while (lines.size() > MAX_LINES) {
            lines.removeFirst();
        }
    }

    /** Puts the tail of the scrollback on screen; older lines stay in memory only. */
    private void renderTranscript() {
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
        outputView.setText(view.toString());
    }

    private String dumpTranscript() {
        StringBuilder all = new StringBuilder();
        for (String line : lines) {
            all.append(line).append('\n');
        }
        all.append(currentLine);
        int overflow = all.length() - MAX_SAVED_CHARS;
        return overflow > 0 ? all.substring(overflow) : all.toString();
    }

    /** Rebuilds the scrollback after the screen was recreated, so a rotation keeps the session. */
    private void restoreTranscript(String saved) {
        lines.clear();
        currentLine.setLength(0);
        int start = 0;
        while (true) {
            int end = saved.indexOf('\n', start);
            if (end < 0) {
                currentLine.append(saved, start, saved.length());
                break;
            }
            pushLine(saved.substring(start, end));
            start = end + 1;
        }
        cursor = currentLine.length();
        renderTranscript();
    }

    private void scrollToBottom() {
        outputScroll.post(() -> {
            View child = outputScroll.getChildAt(0);
            if (child != null) {
                outputScroll.scrollTo(0, child.getHeight());
            }
        });
    }


    private void append(final String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        AppExecutors.runOnUiIfAlive(this, () -> {
            awaitingReply = false;
            pending.append(text);
            if (flushScheduled) {
                return;
            }
            flushScheduled = true;
            long delay = pending.length() >= BUSY_CHARS ? FLUSH_BUSY_MS : FLUSH_DELAY_MS;
            AppExecutors.mainHandler().postDelayed(flushOutput, delay);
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
        if (width <= 0 || height <= 0 || charWidth <= 0f || lineHeight <= 0) {
            return new int[]{terminalRows, terminalCols, 0, 0};
        }
        int cols = Math.max(MIN_COLS, Math.min(MAX_COLS, (int) (width / charWidth)));
        int rows = Math.max(MIN_ROWS, Math.min(MAX_ROWS, height / lineHeight));
        return new int[]{rows, cols, width, height};
    }

    private void applyTerminalSize() {
        CortexPtySession current = session;
        if (current == null) {
            return;
        }
        int[] size = measureTerminalSize();
        if (size[2] <= 0 || size[3] <= 0) {
            return;
        }
        // The keyboard only takes height away, and resizing the shell for that makes it redraw
        // the prompt in the middle of the transcript. A rotation changes the width, or the
        // height by a lot, and that is worth telling the shell about.
        boolean columnsChanged = size[1] != terminalCols;
        boolean heightChangedALot = Math.abs(size[0] - terminalRows) * 10
                >= Math.max(terminalRows, 1) * 3;
        if (!columnsChanged && !heightChangedALot) {
            return;
        }
        terminalRows = size[0];
        terminalCols = size[1];
        current.resize(size[0], size[1], size[2], size[3]);
    }

    private void refreshStatus() {
        boolean installed = CortexRuntime.isRootfsInstalled(this);
        boolean supported = CortexRuntime.isSupported();
        boolean shipped = CortexRuntime.isRuntimeShipped(this);
        boolean installing = rootfsManager.isRunning();
        boolean live = session != null;

        if (!supported) {
            statusView.setText(R.string.cortex_unsupported);
        } else if (!shipped) {
            statusView.setText(R.string.cortex_runtime_missing);
        } else if (installing) {
            statusView.setText(R.string.cortex_installing);
        } else if (!installed) {
            statusView.setText(installError != null
                    ? getString(R.string.cortex_install_failed, installError)
                    : getString(R.string.cortex_rootfs_missing));
        } else if (opening) {
            statusView.setText(R.string.cortex_term_opening);
        } else if (!live) {
            statusView.setText(R.string.cortex_term_closed);
        } else {
            statusView.setText(getString(R.string.cortex_shell_ready,
                    CortexRuntime.rootfsDir(this).getAbsolutePath()));
        }

        // Installing is a one-off: once the rootfs is there the button has nothing left to do and
        // would only take the place of the title.
        installButton.setVisibility(installed ? View.GONE : View.VISIBLE);
        installButton.setEnabled(supported && shipped && !installing);
        sendButton.setEnabled(installed && !opening);
        interruptButton.setEnabled(live);
        commandView.setEnabled(installed && !opening);
    }
}