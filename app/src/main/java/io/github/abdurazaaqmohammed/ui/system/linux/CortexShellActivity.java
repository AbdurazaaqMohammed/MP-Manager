package io.github.abdurazaaqmohammed.ui.system.linux;

import android.os.Bundle;
import android.text.Editable;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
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

    /** Output is folded into the TextView at most this often instead of once per read. */
    private static final long FLUSH_DELAY_MS = 60L;

    /** A shell flooding the screen is folded less often, which caps the layout cost. */
    private static final long FLUSH_BUSY_MS = 180L;

    /** Pending characters above this mean the shell is flooding. */
    private static final int BUSY_CHARS = 4000;

    /** How long a submitted line may stay unanswered before the screen says so. */
    private static final long SILENCE_MS = 1500L;

    /** The terminal's size until the output view has been measured. */
    private static final int DEFAULT_ROWS = 24;
    private static final int DEFAULT_COLS = 80;

    private static final String STATE_TRANSCRIPT = "cortex_transcript";

    private final ExecutorService worker = AppExecutors.io();

    /** Finished lines, oldest first, bounded by the {@link CortexShellUiHelper} line cap. */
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

    private final CortexRootfsManager.Listener installListener = status ->
            AppExecutors.runOnUiIfAlive(CortexShellActivity.this, () -> applyStatus(status));

    private TextView statusView;
    private TextView outputView;
    private EditText commandView;
    private NestedScrollView outputScroll;
    private MaterialButton sendButton;
    private MaterialButton interruptButton;
    private MaterialButton clearButton;

    /** The dots the menu hangs from, and the menu itself, which owns nothing but its sheet. */
    private View menuAnchor;
    private CortexShellMenuHelper menu;

    /** The window that says the rootfs is missing, while it is on screen. */
    @Nullable
    private AlertDialog installPrompt;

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
        boolean follow = CortexShellUiHelper.isAtBottom(outputScroll, outputView);
        cursor = CortexShellUiHelper.writePending(lines, currentLine, cursor, pending);
        outputView.setText(CortexShellUiHelper.renderTranscript(lines, currentLine));
        if (follow) {
            CortexShellUiHelper.scrollToBottom(outputScroll);
        }
    };

    /** Bumped whenever a session is replaced, so the exit of an ended one changes nothing. */
    private int sessionGeneration;

    /**
     * The listener of one session. A session that was replaced by a new one still reports the exit
     * it was closed with; that report belongs to a shell nobody is looking at any more, and taking
     * it for the end of the new one would leave the screen waiting on a shell that is running.
     */
    private CortexPtySession.Listener sessionListener(final int generation) {
        return new CortexPtySession.Listener() {
            @Override
            public void onOutput(String text) {
                append(text);
            }

            @Override
            public void onExit(final int code) {
                AppExecutors.runOnUiIfAlive(CortexShellActivity.this, () -> {
                    if (generation != sessionGeneration) {
                        return;
                    }
                    session = null;
                    append("\n[" + getString(R.string.cortex_exit_code, code) + "]\n");
                    refreshStatus();
                });
            }
        };
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cortex_shell);
        statusView = findViewById(R.id.cortex_status);
        outputView = findViewById(R.id.cortex_output);
        commandView = findViewById(R.id.cortex_command);
        outputScroll = findViewById(R.id.cortex_output_scroll);
        sendButton = findViewById(R.id.cortex_send);
        interruptButton = findViewById(R.id.cortex_interrupt);
        clearButton = findViewById(R.id.cortex_clear);
        menuAnchor = findViewById(R.id.cortex_menu_more);

        CortexShellUiHelper.bindActions(this, commandView, outputScroll);
        menu = new CortexShellMenuHelper(this, commandView, outputView, outputScroll, menuAnchor);
        menu.applyFontSize();

        if (savedInstanceState != null) {
            String saved = savedInstanceState.getString(STATE_TRANSCRIPT);
            if (saved != null) {
                cursor = CortexShellUiHelper.restoreTranscript(lines, currentLine, saved);
                outputView.setText(CortexShellUiHelper.renderTranscript(lines, currentLine));
            }
        }
        if (lines.isEmpty() && currentLine.length() == 0
                && !CortexRuntime.isRootfsInstalled(this)) {
            append(getString(R.string.cortex_first_run_hint) + "\n\n");
        }

        refreshStatus();
        if (rootfsManager.isRunning()) {
            // The install outlives this screen, so a recreated UI picks the progress back up.
            rootfsManager.install(this, installListener);
        }
        startSession();
        if (!shellAvailable()) {
            // A terminal without the rootfs has no shell to drive: the screen asks once.
            showInstallPrompt();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(STATE_TRANSCRIPT, CortexShellUiHelper.dumpTranscript(lines, currentLine));
    }

    @Override
    protected void onDestroy() {
        AppExecutors.mainHandler().removeCallbacks(flushOutput);
        flushScheduled = false;
        // The shell belongs to this screen: its process group goes away with it, and the read
        // thread closes the descriptor once the read it is blocked in ends.
        closing = true;
        if (menu != null) {
            menu.dismiss();
        }
        if (installPrompt != null) {
            installPrompt.setOnCancelListener(null);
            installPrompt.dismiss();
            installPrompt = null;
        }
        rootfsManager.clearListener(installListener);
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
        final int[] size = CortexShellUiHelper.measureTerminalSize(
                outputScroll, outputView, terminalRows, terminalCols);
        opening = true;
        final int generation = ++sessionGeneration;
        refreshStatus();
        // Starting a program in the rootfs touches the file system: never on the main thread.
        worker.execute(() -> {
            try {
                final CortexPtySession opened = CortexPtySession.open(
                        this, size[0], size[1], size[2], size[3], sessionListener(generation));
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
    void submitCommand() {
        Editable input = commandView.getText();
        String command = input == null ? "" : input.toString();
        if (input != null) {
            input.clear();
        }
        historyCursor = CortexShellUiHelper.remember(history, command, historyCursor);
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

    void interruptShell() {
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
    void sendKey(String sequence) {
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

    void recallHistory(int delta) {
        historyCursor = CortexShellUiHelper.recallHistory(
                history, historyCursor, delta, commandView);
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

    void startInstall() {
        boolean installed = CortexRuntime.isRootfsInstalled(this);
        boolean configured = CortexRuntime.isAptConfigured(this);
        if (rootfsManager.isRunning() || (installed && configured)) {
            return;
        }
        installError = null;
        statusView.setText(R.string.cortex_installing);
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
                if (installPrompt != null) {
                    installPrompt.dismiss();
                    installPrompt = null;
                }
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
                // The window comes back for a retry, with the reason on its message.
                showInstallPrompt();
                return;
        }
    }

    void clearTranscript() {
        AppExecutors.mainHandler().removeCallbacks(flushOutput);
        flushScheduled = false;
        pending.setLength(0);
        lines.clear();
        currentLine.setLength(0);
        outputView.setText("");
        cursor = 0;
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

    void applyTerminalSize() {
        CortexPtySession current = session;
        if (current == null) {
            return;
        }
        int[] size = CortexShellUiHelper.measureTerminalSize(
                outputScroll, outputView, terminalRows, terminalCols);
        if (!CortexShellUiHelper.shouldResizeTerminal(size, terminalRows, terminalCols)) {
            return;
        }
        terminalRows = size[0];
        terminalCols = size[1];
        current.resize(size[0], size[1], size[2], size[3]);
    }

    /** Opens or closes the dots menu: what is set once lives there, not in the working row. */
    void toggleMenu() {
        menu.toggle();
    }

    /** Ends the shell and starts a new one: the transcript of the old one goes with it. */
    void newSession() {
        if (opening) {
            // A shell that is still opening has not run a line yet: there is nothing to restart.
            return;
        }
        clearTranscript();
        // The shell being left must not report its exit as the end of the one that replaces it.
        sessionGeneration++;
        CortexPtySession current = session;
        session = null;
        if (current != null) {
            // Off the main thread: closing a terminal waits for the read it is blocked in.
            worker.execute(current::close);
        }
        startSession();
        refreshStatus();
    }

    /**
     * The install window. A terminal without the rootfs has no shell to drive, so the screen asks
     * once: installing stays here, declining leaves the terminal, and there is no third way in.
     */
    private void showInstallPrompt() {
        if (installPrompt != null) {
            return;
        }
        boolean installable = CortexRuntime.isSupported() && CortexRuntime.isRuntimeShipped(this)
                && !rootfsManager.isRunning();
        String message;
        if (!CortexRuntime.isSupported()) {
            message = getString(R.string.cortex_unsupported);
        } else if (!CortexRuntime.isRuntimeShipped(this)) {
            message = getString(R.string.cortex_runtime_missing);
        } else if (installError != null) {
            message = getString(R.string.cortex_install_failed, installError);
        } else if (rootfsManager.isRunning()) {
            // An install started from an earlier visit is still going: say so instead of asking
            // for one that would only be refused.
            message = getString(R.string.cortex_installing);
        } else {
            message = getString(R.string.cortex_rootfs_missing);
        }
        AlertDialog.Builder builder = BaseDialog.builder(this)
                .setTitle(R.string.cortex_term_need_install)
                .setMessage(message)
                .setNegativeButton(R.string.cancel, (dialog, which) -> finish());
        if (installable) {
            builder.setPositiveButton(R.string.install, (dialog, which) -> startInstall());
        }
        AlertDialog dialog = builder.create();
        dialog.setCanceledOnTouchOutside(false);
        // Turning the window down is turning the terminal down: it cannot run without the rootfs.
        dialog.setOnCancelListener(leaving -> finish());
        dialog.setOnDismissListener(dismissed -> {
            if (installPrompt == dismissed) {
                installPrompt = null;
            }
        });
        installPrompt = dialog;
        dialog.show();
    }

    private void refreshStatus() {
        CortexShellUiHelper.refreshStatus(this, statusView, sendButton, interruptButton,
                clearButton, commandView, rootfsManager.isRunning(), opening, session != null,
                installError);
    }
}
