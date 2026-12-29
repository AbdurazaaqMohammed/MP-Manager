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

/**
 * An interactive shell of the Cortex rootfs.
 *
 * <p>The rootfs is installed once; afterwards every line typed here goes to a shell that stays
 * alive on a real terminal ({@link CortexPtySession}), so {@code apt}, a prompt, a progress bar
 * and a Ctrl-C all behave as they do on a desktop. The screen is a {@link TextView}: the text is
 * appended as it arrives, escape sequences are removed, and nothing else is involved — no WebView,
 * no JavaScript, no GPU — which is what keeps a long session cheap and hard to break.
 *
 * <p>The shell belongs to the process, not to this screen: it is held by
 * {@link CortexTerminalStore}, which this screen attaches to while it is in front. Leaving for
 * another app, or turning the device, therefore closes nothing: the shell, the scrollback and the
 * line being typed are all still here on the way back. Only the menu's new-session key and the
 * shell ending on its own end it.
 *
 * <p>A full-screen program ({@code vim}, {@code top}, {@code less}) cannot be shown: a text view
 * has no cursor addressing, so its redraws arrive as text. Everything line oriented works.
 */
public final class CortexShellActivity extends BaseActivity {

    /** The terminal's size until the output view has been measured. */
    private static final int DEFAULT_ROWS = 24;
    private static final int DEFAULT_COLS = 80;

    private static final String STATE_TRANSCRIPT = "cortex_transcript";
    private static final String STATE_DRAFT = "cortex_draft";

    /** The shell and its transcript, which outlive every screen that shows them. */
    private final CortexTerminalStore store = CortexTerminalStore.shared();

    private final CortexRootfsManager rootfsManager = CortexRootfsManager.shared();

    private final CortexRootfsManager.Listener installListener = status ->
            AppExecutors.runOnUiIfAlive(CortexShellActivity.this, () -> applyStatus(status));

    /** What the store calls when the transcript has to be drawn, or the shell has something to say. */
    private final CortexTerminalStore.Host host = new CortexTerminalStore.Host() {
        @Override
        public void renderTranscript() {
            render();
        }

        @Override
        public void onTerminalStateChanged() {
            refreshStatus();
            applyTerminalSize();
        }
    };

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

    private int terminalRows = DEFAULT_ROWS;
    private int terminalCols = DEFAULT_COLS;

    /** Last install failure, kept so a status refresh cannot hide it behind a generic hint. */
    @Nullable
    private String installError;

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
            // The store is what a recreated screen finds its transcript in. The bundle is only for
            // the other case, where the process was killed and the store went with it.
            if (!store.hasTranscript()) {
                String saved = savedInstanceState.getString(STATE_TRANSCRIPT);
                if (saved != null) {
                    store.restore(saved);
                }
            }
            if (store.draft().isEmpty()) {
                store.saveDraft(savedInstanceState.getString(STATE_DRAFT));
            }
        }
        if (!store.hasTranscript() && !CortexRuntime.isRootfsInstalled(this)) {
            store.append(getString(R.string.cortex_first_run_hint) + "\n\n");
        }

        store.attach(this, host);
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
    protected void onStart() {
        super.onStart();
        // Output written while this screen was away folded into the store without being drawn.
        store.attach(this, host);
        String typed = store.draft();
        if (commandView.getText().length() == 0 && !typed.isEmpty()) {
            commandView.setText(typed);
            commandView.setSelection(typed.length());
        }
    }

    @Override
    protected void onStop() {
        // The line being typed belongs to the terminal: it is kept before this screen lets go.
        store.saveDraft(textOf(commandView));
        store.detach(host);
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(STATE_TRANSCRIPT,
                CortexShellUiHelper.dumpTranscript(store.lines, store.currentLine));
        state.putString(STATE_DRAFT, textOf(commandView));
    }

    @Override
    protected void onDestroy() {
        // Nothing is closed here: the shell belongs to the process, so going back to the app list
        // and returning finds the same terminal instead of a fresh shell that has forgotten.
        store.saveDraft(textOf(commandView));
        store.detach(host);
        if (menu != null) {
            menu.dismiss();
        }
        if (installPrompt != null) {
            installPrompt.setOnCancelListener(null);
            installPrompt.dismiss();
            installPrompt = null;
        }
        rootfsManager.clearListener(installListener);
        super.onDestroy();
    }

    /** Draws the transcript the store holds, following its tail unless the screen was scrolled up. */
    private void render() {
        boolean follow = CortexShellUiHelper.isAtBottom(outputScroll, outputView);
        outputView.setText(CortexShellUiHelper.renderTranscript(store.lines, store.currentLine));
        if (follow) {
            CortexShellUiHelper.scrollToBottom(outputScroll);
        }
    }

    private static String textOf(@Nullable EditText view) {
        Editable text = view == null ? null : view.getText();
        return text == null ? "" : text.toString();
    }

    private int[] terminalSize() {
        return CortexShellUiHelper.measureTerminalSize(
                outputScroll, outputView, terminalRows, terminalCols);
    }

    private void startSession() {
        if (!shellAvailable()) {
            return;
        }
        store.open(terminalSize());
    }

    /** True when a shell can exist at all: the device, the libraries and the rootfs are there. */
    private boolean shellAvailable() {
        return CortexRuntime.isSupported()
                && CortexRuntime.isRuntimeShipped(this)
                && CortexRuntime.isRootfsInstalled(this);
    }

    /** Sends the typed line to the shell, opening a session first if the last one has ended. */
    void submitCommand() {
        Editable input = commandView.getText();
        String command = input == null ? "" : input.toString();
        if (input != null) {
            input.clear();
        }
        store.saveDraft("");
        store.historyCursor = CortexShellUiHelper.remember(
                store.history, command, store.historyCursor);
        if (!store.isLive()) {
            if (!shellAvailable()) {
                MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
                return;
            }
            // No shell yet: the line is kept and goes out the moment there is one.
            store.queue(command + "\r");
            if (store.isOpening()) {
                MpFeedback.show(this, getString(R.string.cortex_term_opening), null);
            } else {
                startSession();
            }
            return;
        }
        // A terminal is sent a carriage return on Enter, the byte a keyboard would send.
        store.send(command + "\r", !command.trim().isEmpty());
    }

    void interruptShell() {
        store.interrupt();
    }

    /**
     * Sends one key from the bar under the transcript. The shell echoes what it receives, so
     * nothing is written into the transcript from here; a key pressed while the shell is still
     * opening waits in the same queue as a typed line and goes out in the order it was pressed.
     */
    void sendKey(String sequence) {
        if (!store.isLive()) {
            if (!shellAvailable()) {
                MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
                return;
            }
            if (store.isOpening()) {
                store.queue(sequence);
            } else {
                // Whatever the key was meant to continue is gone with the shell, so it is dropped
                // and the terminal is reopened instead of sending a key nobody asked for.
                startSession();
            }
            return;
        }
        store.send(sequence, false);
    }

    void recallHistory(int delta) {
        store.historyCursor = CortexShellUiHelper.recallHistory(
                store.history, store.historyCursor, delta, commandView);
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
        store.clear();
    }

    void applyTerminalSize() {
        if (!store.isLive()) {
            return;
        }
        int[] size = terminalSize();
        if (!CortexShellUiHelper.shouldResizeTerminal(size, terminalRows, terminalCols)) {
            return;
        }
        terminalRows = size[0];
        terminalCols = size[1];
        store.resize(size);
    }

    /** Opens or closes the dots menu: what is set once lives there, not in the working row. */
    void toggleMenu() {
        menu.toggle();
    }

    /** Ends the shell and starts a new one: the transcript of the old one goes with it. */
    void newSession() {
        store.restart(terminalSize());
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
        // A shell that refused to start says why it refused; that outranks the generic hint, but
        // an install that failed is still the more specific reason of the two.
        String failure = installError != null ? installError : store.openError();
        CortexShellUiHelper.refreshStatus(this, statusView, sendButton, interruptButton,
                clearButton, commandView, rootfsManager.isRunning(), store.isOpening(),
                store.isLive(), failure);
    }
}