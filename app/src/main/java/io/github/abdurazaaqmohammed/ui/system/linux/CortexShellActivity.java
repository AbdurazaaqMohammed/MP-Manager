package io.github.abdurazaaqmohammed.ui.system.linux;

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
import io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.IOException;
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

    /** Keeps the transcript bounded; a command that floods output must not exhaust memory. */
    private static final int MAX_TRANSCRIPT_CHARS = 200_000;

    /** Output is folded into the TextView at most this often instead of once per read. */
    private static final long FLUSH_DELAY_MS = 120L;

    /** The terminal's size until the output view has been measured. */
    private static final int DEFAULT_ROWS = 24;
    private static final int DEFAULT_COLS = 80;

    /** Bounds of the reported size: a wild value would only confuse the programs in the shell. */
    private static final int MIN_ROWS = 4;
    private static final int MAX_ROWS = 200;
    private static final int MIN_COLS = 20;
    private static final int MAX_COLS = 400;

    private static final String STATE_TRANSCRIPT = "cortex_transcript";

    private final ExecutorService worker = AppExecutors.io();

    private final StringBuilder transcript = new StringBuilder();

    /** Output that was read but is not on screen yet; touched on the main thread only. */
    private final StringBuilder pending = new StringBuilder();

    /**
     * Where the line being written starts in {@link #transcript}. A {@code \r} rewrites from here,
     * which is how a progress bar that redraws itself stays one line.
     */
    private int lineStart;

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
        trimTranscript();
        outputView.setText(transcript);
        if (follow) {
            outputScroll.fullScroll(View.FOCUS_DOWN);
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
                transcript.append(saved);
                lineStart = lineStartInTranscript();
                outputView.setText(transcript);
            }
        }
        if (transcript.length() == 0 && !CortexRuntime.isRootfsInstalled(this)) {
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
        state.putString(STATE_TRANSCRIPT, transcript.toString() + pending);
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
        if (session != null || opening || closing) {
            return;
        }
        if (!CortexRuntime.isSupported()
                || !CortexRuntime.isRuntimeShipped(this)
                || !CortexRuntime.isRootfsInstalled(this)) {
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
                        opened.close();
                        return;
                    }
                    session = opened;
                    applyTerminalSize();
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

    /** Sends the typed line to the shell, opening a session first if the last one has ended. */
    private void submitCommand() {
        CortexPtySession current = session;
        if (current == null) {
            if (opening) {
                MpFeedback.show(this, getString(R.string.cortex_term_opening), null);
            } else {
                startSession();
            }
            return;
        }
        Editable input = commandView.getText();
        String command = input == null ? "" : input.toString();
        if (input != null) {
            input.clear();
        }
        // A terminal is sent a carriage return on Enter, the byte a keyboard would send. The
        // write happens off the main thread: a terminal whose buffer is full blocks until the
        // shell reads, which is not something the UI thread may do.
        final String line = command + "\r";
        worker.execute(() -> current.write(line));
    }

    private void interruptShell() {
        CortexPtySession current = session;
        if (current != null) {
            current.interrupt();
        }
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
        refreshStatus();
    }

    private void clearTranscript() {
        AppExecutors.mainHandler().removeCallbacks(flushOutput);
        flushScheduled = false;
        pending.setLength(0);
        transcript.setLength(0);
        lineStart = 0;
        outputView.setText("");
    }

    /**
     * Moves what was read into the transcript. A {@code \r} is not kept: it means the line it
     * stands on is drawn again from its start, so that line is dropped first and the text that
     * follows replaces it.
     */
    private void writePending() {
        int length = pending.length();
        int start = 0;
        while (start < length) {
            int carriageReturn = pending.indexOf("\r", start);
            int end = carriageReturn < 0 ? length : carriageReturn;
            if (end > start) {
                transcript.append(pending, start, end);
                lineStart = lineStartInTranscript();
            }
            if (carriageReturn < 0) {
                break;
            }
            if (lineStart >= 0 && lineStart <= transcript.length()) {
                transcript.setLength(lineStart);
            }
            start = carriageReturn + 1;
        }
        pending.setLength(0);
    }

    private int lineStartInTranscript() {
        return transcript.lastIndexOf("\n") + 1;
    }

    /** Drops whole lines only, so the transcript never starts mid-line or mid-character. */
    private void trimTranscript() {
        int overflow = transcript.length() - MAX_TRANSCRIPT_CHARS;
        if (overflow <= 0) {
            return;
        }
        int newline = transcript.indexOf("\n", overflow);
        int cut = newline < 0 ? overflow : newline + 1;
        transcript.delete(0, cut);
        lineStart = Math.max(0, lineStart - cut);
    }

    private void append(final String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        AppExecutors.runOnUiIfAlive(this, () -> {
            pending.append(text);
            if (flushScheduled) {
                return;
            }
            flushScheduled = true;
            AppExecutors.mainHandler().postDelayed(flushOutput, FLUSH_DELAY_MS);
        });
    }

    /**
     * True when the newest line is visible, which is when the transcript may follow the output;
     * scrolling up to read something must not be undone by the next line the shell writes.
     */
    private boolean isAtBottom() {
        View child = outputScroll.getChildAt(0);
        if (child == null) {
            return true;
        }
        int distance = child.getBottom() - outputScroll.getScrollY() - outputScroll.getHeight();
        return distance <= outputView.getLineHeight();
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