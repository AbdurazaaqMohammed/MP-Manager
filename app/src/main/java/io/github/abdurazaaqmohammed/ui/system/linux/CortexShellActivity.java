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
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.List;

/**
 * The interactive shells of the Cortex rootfs, one tab each.
 *
 * <p>The rootfs is installed once; afterwards every line typed here goes to a shell that stays
 * alive on a real terminal ({@link io.github.abdurazaaqmohammed.feature.system.linux.CortexPtySession}),
 * so {@code apt}, a prompt, a progress bar and a Ctrl-C all behave as they do on a desktop. The
 * screen is a {@link TextView}: the text is appended as it arrives, escape sequences are removed,
 * and nothing else is involved — no WebView, no JavaScript, no GPU — which is what keeps a long
 * session cheap and hard to break.
 *
 * <p>The sessions themselves are held by {@link CortexTerminalStore}, not by this screen: leaving
 * for the main app destroys the screen but not the shells, so coming back finds the terminals as
 * they were, including what was typed in them and the lines their history buttons recall. The tab
 * bar is a {@link ChipGroup}: a chip per terminal, its close icon ends that terminal, and the
 * {@code +} chip opens another one.
 *
 * <p>A full-screen program ({@code vim}, {@code top}, {@code less}) cannot be shown: a text view
 * has no cursor addressing, so its redraws arrive as text. Everything line oriented works.
 */
public final class CortexShellActivity extends BaseActivity implements CortexTerminalStore.Observer {

    /** Lines handed to the text view: laying out the whole scrollback is what costs time. */
    private static final int VIEW_LINES = 300;

    /** What a recreated screen puts back; a bundle is not a place for a huge scrollback. */
    private static final int MAX_SAVED_CHARS = 20_000;

    /** Bounds of the reported size: a wild value would only confuse the programs in the shell. */
    private static final int MIN_ROWS = 4;
    private static final int MAX_ROWS = 200;
    private static final int MIN_COLS = 20;
    private static final int MAX_COLS = 400;

    private static final String STATE_TRANSCRIPT = "cortex_transcript";
    private static final String STATE_HISTORY = "cortex_history";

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
    private ChipGroup tabsView;
    private MaterialButton installButton;
    private MaterialButton sendButton;
    private MaterialButton interruptButton;

    /** True while this screen is the one showing the terminals; false from onStop to onStart. */
    private boolean attached;

    /** Last install failure, kept so a status refresh cannot hide it behind a generic hint. */
    @Nullable
    private String installError;

    /** What the tab bar was last built for: rebuilding it for nothing makes the chips flicker. */
    private String tabsSignature;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cortex_shell);
        statusView = findViewById(R.id.cortex_status);
        outputView = findViewById(R.id.cortex_output);
        commandView = findViewById(R.id.cortex_command);
        outputScroll = findViewById(R.id.cortex_output_scroll);
        tabsView = findViewById(R.id.cortex_tabs);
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

        attached = true;
        store.attach(this, this);

        String savedTranscript = savedInstanceState == null
                ? null
                : savedInstanceState.getString(STATE_TRANSCRIPT);
        String savedHistory = savedInstanceState == null
                ? null
                : savedInstanceState.getString(STATE_HISTORY);
        if (store.sessionCount() == 0) {
            // No session survived, so this is a new process: what the bundle holds is all there is.
            CortexTerminalSession created = store.newSession();
            if (created != null) {
                if (savedTranscript != null) {
                    store.restoreTranscript(created, savedTranscript);
                }
                if (savedHistory != null) {
                    store.restoreHistory(created, savedHistory);
                }
                if (!created.hasContent() && !CortexRuntime.isRootfsInstalled(this)) {
                    store.appendText(created, getString(R.string.cortex_first_run_hint) + "\n\n");
                }
            }
        }

        rebuildTabs();
        renderActive();
        applyDraft();
        refreshStatus();
        if (rootfsManager.isRunning()) {
            // The install outlives this screen, so a recreated UI picks the progress back up.
            rootfsManager.install(this, installListener);
        }
        startActiveSession();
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
        saveDraft();
        store.detach(this);
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        saveDraft();
        CortexTerminalSession active = store.active();
        if (active != null) {
            state.putString(STATE_TRANSCRIPT, store.dumpTranscript(active, MAX_SAVED_CHARS));
            state.putString(STATE_HISTORY, store.dumpHistory(active));
        }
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
        rebuildTabs();
        renderActive();
        refreshStatus();
        applyTerminalSize();
    }

    @Override
    public void onOutputReady() {
        if (!attached) {
            return;
        }
        boolean follow = isAtBottom();
        renderActive();
        if (follow) {
            scrollToBottom();
        }
    }

    /** Opens the shell of the shown terminal, if it has none yet. */
    private void startActiveSession() {
        CortexTerminalSession active = store.active();
        if (active == null) {
            return;
        }
        // The size is recorded first: the shell is told it as soon as it exists.
        recordTerminalSize(active);
        store.open(active);
    }

    /** One chip per terminal, plus the one that opens another. */
    private void rebuildTabs() {
        if (tabsView == null) {
            return;
        }
        List<CortexTerminalSession> sessions = store.sessions();
        CortexTerminalSession active = store.active();
        String signature = tabsSignature(sessions, active);
        if (signature.equals(tabsSignature)) {
            // Same terminals with the same one shown: the chips on screen are still right, and
            // tearing them down would lose the press feedback of the tab that was just tapped.
            return;
        }
        tabsSignature = signature;
        tabsView.removeAllViews();
        for (final CortexTerminalSession session : sessions) {
            Chip chip = new Chip(this);
            chip.setId(View.generateViewId());
            chip.setText(String.valueOf(session.id));
            chip.setCheckable(true);
            chip.setChecked(session == active);
            chip.setCloseIconVisible(true);
            chip.setCloseIconContentDescription(getString(R.string.close));
            chip.setOnClickListener(view -> selectSession(session));
            chip.setOnCloseIconClickListener(view -> closeSession(session));
            tabsView.addView(chip);
        }
        final boolean full = sessions.size() >= CortexTerminalStore.MAX_SESSIONS;
        Chip add = new Chip(this);
        add.setId(View.generateViewId());
        add.setText(getString(R.string.cortex_term_new_tab));
        add.setContentDescription(getString(R.string.cortex_term_new_tab_hint));
        add.setCheckable(false);
        add.setEnabled(!full);
        add.setAlpha(full ? 0.4f : 1f);
        add.setOnClickListener(view -> openNewSession());
        tabsView.addView(add);
    }

    /** The terminals and the shown one, as one value the tab bar can be compared against. */
    private static String tabsSignature(List<CortexTerminalSession> sessions,
            CortexTerminalSession active) {
        StringBuilder builder = new StringBuilder();
        for (CortexTerminalSession session : sessions) {
            builder.append(session.id).append(',');
        }
        builder.append('|').append(active == null ? -1 : active.id);
        return builder.toString();
    }

    /** Shows another terminal: its transcript, its draft and the state of its shell. */
    private void selectSession(CortexTerminalSession target) {
        CortexTerminalSession previous = store.active();
        if (previous == target) {
            return;
        }
        saveDraft();
        store.activate(target);
        applyDraft();
        renderActive();
        rebuildTabs();
        refreshStatus();
        applyTerminalSize();
        if (target.pty == null && !target.opening) {
            startActiveSession();
        }
    }

    /** Opens another terminal, unless the tab bar is full. */
    private void openNewSession() {
        if (store.sessionCount() >= CortexTerminalStore.MAX_SESSIONS) {
            MpFeedback.show(this,
                    getString(R.string.cortex_term_limit, CortexTerminalStore.MAX_SESSIONS), null);
            return;
        }
        saveDraft();
        CortexTerminalSession created = store.newSession();
        if (created == null) {
            MpFeedback.show(this,
                    getString(R.string.cortex_term_limit, CortexTerminalStore.MAX_SESSIONS), null);
            return;
        }
        applyDraft();
        renderActive();
        rebuildTabs();
        refreshStatus();
        startActiveSession();
    }

    /** Ends one terminal; the screen goes away with the last of them. */
    private void closeSession(CortexTerminalSession target) {
        // Closing a tab that is not the shown one must not lose the line typed in the shown one.
        saveDraft();
        boolean remaining = store.closeSession(target);
        if (!remaining) {
            finish();
            return;
        }
        applyDraft();
        renderActive();
        rebuildTabs();
        refreshStatus();
        applyTerminalSize();
    }

    /** Keeps what was typed in the shown terminal, so switching tabs does not lose it. */
    private void saveDraft() {
        CortexTerminalSession active = store.active();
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
        CortexTerminalSession active = store.active();
        String draft = active == null ? "" : active.draft;
        commandView.setText(draft);
        commandView.setSelection(draft.length());
    }

    /** Puts the tail of the shown terminal's scrollback on screen. */
    private void renderActive() {
        CortexTerminalSession active = store.active();
        outputView.setText(active == null ? "" : store.render(active, VIEW_LINES));
    }

    /** Sends the typed line to the shown terminal, opening its shell first if it has ended. */
    private void submitCommand() {
        CortexTerminalSession active = store.active();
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
        if (active.pty == null) {
            // No shell yet: the line is kept and goes out the moment there is one.
            store.submit(active, command);
            if (active.opening) {
                MpFeedback.show(this, getString(R.string.cortex_term_opening), null);
            } else {
                store.open(active);
            }
            return;
        }
        store.submit(active, command);
    }

    private void interruptShell() {
        CortexTerminalSession active = store.active();
        if (active != null) {
            store.interrupt(active);
        }
    }

    /**
     * Sends one key from the bar under the transcript. A key pressed while the shell is still
     * opening waits in the same queue as a typed line and goes out in the order it was pressed.
     */
    private void sendKey(String sequence) {
        CortexTerminalSession active = store.active();
        if (active == null) {
            return;
        }
        if (active.pty == null) {
            if (!store.available()) {
                MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
                return;
            }
            if (active.opening) {
                store.sendKey(active, sequence);
            } else {
                // Whatever the key was meant to continue is gone with the shell, so it is dropped
                // and the terminal is reopened instead of sending a key nobody asked for.
                store.open(active);
            }
            return;
        }
        store.sendKey(active, sequence);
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

    /** Walks the typed lines of the shown terminal with the two arrow buttons. */
    private void recallHistory(int delta) {
        CortexTerminalSession active = store.active();
        if (active == null) {
            return;
        }
        String line = store.recall(active, delta);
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
                startActiveSession();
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
        CortexTerminalSession active = store.active();
        if (active == null) {
            return;
        }
        store.clear(active);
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
        CortexTerminalSession active = store.active();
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
        store.resize(target, size[0], size[1], size[2], size[3]);
    }

    private void applyTerminalSize() {
        CortexTerminalSession active = store.active();
        if (active == null || active.pty == null) {
            return;
        }
        int[] size = measureTerminalSize();
        if (size[2] <= 0 || size[3] <= 0) {
            return;
        }
        // The keyboard only takes height away, and resizing the shell for that makes it redraw
        // the prompt in the middle of the transcript. A rotation changes the width, or the
        // height by a lot, and that is worth telling the shell about.
        boolean columnsChanged = size[1] != active.cols;
        boolean heightChangedALot = Math.abs(size[0] - active.rows) * 10
                >= Math.max(active.rows, 1) * 3;
        if (!columnsChanged && !heightChangedALot) {
            return;
        }
        store.resize(active, size[0], size[1], size[2], size[3]);
    }

    private void refreshStatus() {
        boolean installed = CortexRuntime.isRootfsInstalled(this);
        boolean configured = CortexRuntime.isAptConfigured(this);
        boolean supported = CortexRuntime.isSupported();
        boolean shipped = CortexRuntime.isRuntimeShipped(this);
        boolean installing = rootfsManager.isRunning();
        CortexTerminalSession active = store.active();
        boolean opening = active != null && active.opening;
        boolean live = active != null && active.pty != null;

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
        } else if (!configured) {
            statusView.setText(installError != null
                    ? getString(R.string.cortex_install_failed, installError)
                    : getString(R.string.cortex_rootfs_incomplete));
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
        installButton.setVisibility(installed && configured ? View.GONE : View.VISIBLE);
        installButton.setEnabled(supported && shipped && !installing);
        sendButton.setEnabled(installed && !opening);
        interruptButton.setEnabled(live);
        commandView.setEnabled(installed && !opening);
    }
}
