package io.github.abdurazaaqmohammed.ui.system.linux;

import android.graphics.Paint;
import android.os.Bundle;
import android.text.Editable;
import android.util.TypedValue;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.widget.NestedScrollView;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Displays the retained single terminal session. */
public final class CortexShellActivity extends BaseActivity implements CortexTerminalStore.Observer {
    private static final String STATE_TEXT = "cortex_terminal_text";
    private static final String STATE_DRAFT = "cortex_terminal_draft";
    /**
     * Saved state goes through a transaction the system has to carry, so it keeps the last few
     * screens only: a hundred thousand characters could not be restored at all.
     */
    private static final int STATE_TEXT_LIMIT = 20_000;
    private static final String STATE_SELECTION_START = "cortex_terminal_selection_start";
    private static final String STATE_SELECTION_END = "cortex_terminal_selection_end";
    private static final String PREFS_TERMINAL = "cortex_terminal";
    private static final String PREF_FONT_SIZE = "cortex_terminal_font_size";
    /** Range of the text size slider, in scaled pixels. */
    private static final int FONT_MIN_SP = 10;
    private static final int FONT_MAX_SP = 18;
    private static final int FONT_DEFAULT_SP = 12;
    private final CortexTerminalStore store = CortexTerminalStore.get();
    private final CortexRootfsManager rootfsManager = CortexRootfsManager.shared();
    private final CortexRootfsManager.Listener installListener = status ->
            AppExecutors.runOnUiIfAlive(this, () -> applyInstallStatus(status));
    private TextView statusView;
    /** True while the status bar is showing a closed shell that a tap can reopen. */
    private boolean reconnectable;
    private TextView outputView;
    private EditText commandView;
    private NestedScrollView outputScroll;
    private PopupMenu menuPopup;
    private AlertDialog installPrompt;
    private AlertDialog pastePrompt;
    private String pendingPaste;
    private String installStatus;
    private int fontSizeSp;
    private boolean attached;
    /** Rows shown per frame. The transcript keeps more, so the user can still scroll up. */
    private static final int VIEW_LINES = 300;
    /** Output frames skipped while the user reads scrollback, before one frame is drawn. */
    private static final int IDLE_FRAMES = 4;
    private boolean showsFrame;
    private int skippedFrames;
    private final java.util.List<Runnable> repeatStops = new java.util.ArrayList<>();

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        // Retain the terminal canvas: page scaffolds add an outer scroll container and form actions.
        // The terminal needs a weighted transcript and fixed keys above the keyboard.
        setContentView(R.layout.activity_cortex_shell);
        commandView = CortexShellUiHelper.bindInput(this);
        CortexShellUiHelper.bindButtons(this);
        statusView = findViewById(R.id.cortex_status);
        statusView.setOnClickListener(v -> {
            if (reconnectable && attached && !isFinishing()) startSession();
        });
        outputView = findViewById(R.id.cortex_output);
        outputScroll = findViewById(R.id.cortex_output_scroll);
        CortexShellUiHelper.tuneOutput(outputView);
        CortexShellUiHelper.bindActions(this, commandView, outputScroll);
        fontSizeSp = Math.max(FONT_MIN_SP, Math.min(FONT_MAX_SP,
                getSharedPreferences(PREFS_TERMINAL, MODE_PRIVATE)
                .getInt(PREF_FONT_SIZE, FONT_DEFAULT_SP)));
        applyFontSize();
        attached = true;
        store.attach(this, this);
        if (state != null) {
            String transcript = state.getString(STATE_TEXT);
            String draft = state.getString(STATE_DRAFT);
            if (transcript == null) transcript = state.getString("cortex_transcript");
            if (draft == null) draft = state.getString("cortex_draft");
            if (store.restoreTranscript(transcript, draft)) {
                store.appendText("\n[" + getString(R.string.cortex_term_closed) + "]\n");
            }
            pendingPaste = state.getString("cortex_pending_paste");
            installStatus = state.getString("cortex_install_status");
        }
        applyDraft();
        renderActive();
        refreshStatus();
        if (CortexRuntime.isRootfsInstalled(this)) startSession();
        else {
            showInstallPrompt();
            if (rootfsManager.isRunning()) rootfsManager.install(this, installListener);
        }
        if (pendingPaste != null) confirmPaste(pendingPaste);
    }

    @Override protected void onStart() {
        super.onStart();
        attached = true;
        store.attach(this, this);
        rootfsManager.setListener(installListener);
        CortexRootfsManager.Status status = rootfsManager.lastStatus();
        if (status != null && (rootfsManager.isRunning() || installStatus != null)) applyInstallStatus(status);
        applyDraft();
        renderActive();
        refreshStatus();
    }

    @Override protected void onStop() {
        attached = false;
        for (Runnable stop : repeatStops) stop.run();
        dismissMenu();
        saveDraft();
        store.detach(this);
        rootfsManager.clearListener(installListener);
        super.onStop();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        saveDraft();
        state.putString(STATE_TEXT, store.dumpTranscript(STATE_TEXT_LIMIT));
        state.putString(STATE_DRAFT, store.terminal().draft);
        state.putInt(STATE_SELECTION_START, commandView.getSelectionStart());
        state.putInt(STATE_SELECTION_END, commandView.getSelectionEnd());
        state.putString("cortex_pending_paste", pendingPaste);
        state.putString("cortex_install_status", installStatus);
        super.onSaveInstanceState(state);
    }

    @Override protected void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state);
        int length = commandView.length();
        int start = state.getInt(STATE_SELECTION_START, length);
        int end = state.getInt(STATE_SELECTION_END, start);
        commandView.setSelection(Math.max(0, Math.min(length, start)),
                Math.max(0, Math.min(length, end)));
    }

    @Override protected void onDestroy() {
        store.detach(this);
        rootfsManager.clearListener(installListener);
        dismissMenu();
        if (installPrompt != null) {
            installPrompt.setOnCancelListener(null);
            installPrompt.dismiss();
        }
        if (pastePrompt != null) pastePrompt.dismiss();
        super.onDestroy();
    }

    boolean isTerminalAttached() { return attached; }
    void addRepeatStop(Runnable stop) { repeatStops.add(stop); }
    void saveDraft() { store.terminal().draft = commandView.getText().toString(); }
    private void applyDraft() {
        String draft = store.terminal().draft;
        if (!draft.contentEquals(commandView.getText())) {
            commandView.setText(draft);
            commandView.setSelection(draft.length());
        }
    }

    @Override public void onActiveChanged() {
        if (!attached) return;
        renderActive();
        refreshStatus();
        outputScroll.post(this::applyTerminalSize);
    }

    @Override public void onOutputReady() {
        if (!attached) return;
        boolean follow = CortexShellUiHelper.isAtBottom(outputScroll, outputView);
        if (!follow && skippedFrames < IDLE_FRAMES) {
            // The user reads scrollback, so the frame would not be visible. Skip it to
            // keep the layout work and the scroll position steady. A later frame catches up.
            skippedFrames++;
            return;
        }
        skippedFrames = 0;
        renderActive();
        if (follow) CortexShellUiHelper.scrollToBottom(outputScroll);
    }

    private void renderActive() {
        String delta = showsFrame ? store.renderDelta(VIEW_LINES) : null;
        if (delta != null) {
            if (!delta.isEmpty()) outputView.append(delta);
        } else {
            outputView.setText(store.render(VIEW_LINES));
        }
        showsFrame = true;
        store.markFrame();
    }

    private void startSession() {
        applyTerminalSize();
        store.open();
    }

    void submitCommand() {
        CortexTerminalSession active = store.terminal();
        if (active.pty == null && !store.available()) {
            feedback(R.string.cortex_rootfs_missing);
            return;
        }
        String command = commandView.getText().toString();
        commandView.setText("");
        active.draft = "";
        store.submit(command);
        if (active.pty == null && !active.opening) store.open();
    }

    void interruptShell() { store.interrupt(); }
    void sendKey(String key) {
        CortexTerminalSession active = store.terminal();
        if (active.pty != null || active.opening) store.sendKey(key);
        else if (store.available()) store.open();
        else feedback(R.string.cortex_rootfs_missing);
    }

    void recallHistory(int delta) {
        saveDraft();
        String line = store.recall(delta);
        if (line == null) return;
        commandView.setText(line);
        commandView.setSelection(line.length());
    }

    void clearCommandInput() {
        commandView.setText("");
        saveDraft();
        commandView.requestFocus();
    }

    void refreshClearKey() {
        findViewById(R.id.cortex_clear).setEnabled(commandView.isEnabled() && commandView.length() > 0);
    }

    void clearTranscript() {
        store.clear();
        showsFrame = false;
        skippedFrames = 0;
        renderActive();
    }

    void confirmPaste(String block) {
        pendingPaste = block;
        int lines = block.split("\n", -1).length;
        AlertDialog.Builder builder = BaseDialog.builder(this)
                .setMessage(getString(R.string.cortex_term_paste_confirm, lines))
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> pendingPaste = null)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    pendingPaste = null;
                    sendPastedBlock(block);
                });
        pastePrompt = builder.create();
        pastePrompt.setOnCancelListener(dialog -> pendingPaste = null);
        pastePrompt.show();
        DialogUtil.keepButtonsHorizontal(pastePrompt);
        DialogUtil.applyAppFont(pastePrompt);
    }

    private void sendPastedBlock(String block) {
        CortexTerminalSession active = store.terminal();
        if (active.pty == null && !store.available()) {
            feedback(R.string.cortex_rootfs_missing);
            return;
        }
        store.sendBlock(block.replace('\n', '\r') + "\r");
        if (active.pty == null && !active.opening) store.open();
    }

    void applyTerminalSize() {
        CortexTerminalSession active = store.terminal();
        int[] size = CortexShellUiHelper.measureTerminalSize(outputScroll, outputView, active.rows, active.cols);
        if (CortexShellUiHelper.shouldResizeTerminal(size, active.rows, active.cols)) {
            store.resize(size[0], size[1], size[2], size[3]);
        }
    }

    void showTopMenu() {
        dismissMenu();
        menuPopup = PopupMenus.show(findViewById(R.id.cortex_menu_more), menu -> {
            menu.add(0, 1, 0, R.string.cortex_term_menu_new);
            menu.add(0, 2, 1, R.string.cortex_term_menu_bottom);
            menu.add(0, 3, 2, R.string.cortex_term_menu_clear_screen);
            menu.add(0, 4, 3, R.string.cortex_term_font_size);
        }, item -> {
            switch (item.getItemId()) {
                case 1:
                    clearCommandInput();
                    showsFrame = false;
                    store.restart();
                    refreshStatus();
                    break;
                case 2: CortexShellUiHelper.scrollToBottom(outputScroll); break;
                case 3: clearTranscript(); break;
                case 4: showFontSizeDialog(); break;
                default: return false;
            }
            return true;
        });
    }

    private void dismissMenu() {
        if (menuPopup != null) menuPopup.dismiss();
        menuPopup = null;
    }
    /** Shows one slider, so the operator sets the text size without repeated menu taps. */
    private void showFontSizeDialog() {
        if (isFinishing()) return;
        int opened = fontSizeSp;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int side = UiButtons.dp(this, 24);
        box.setPadding(side, UiButtons.dp(this, 8), side, 0);
        TextView value = new TextView(this);
        AppFont.applyTo(value);
        value.setText(getString(R.string.subtitle_size_value, fontSizeSp));
        box.addView(value);
        box.addView(MpFields.integerSlider(this, FONT_MIN_SP, FONT_MAX_SP, fontSizeSp, size -> {
            setFontSize(size);
            value.setText(getString(R.string.subtitle_size_value, size));
        }));
        AlertDialog dialog = BaseDialog.builder(this)
                .setTitle(R.string.cortex_term_font_size)
                .setView(box)
                .setPositiveButton(R.string.done, (d, which) -> commitFontSize())
                .setNegativeButton(R.string.cancel, (d, which) -> {
                    setFontSize(opened);
                    commitFontSize();
                })
                .create();
        dialog.setOnCancelListener(d -> {
            setFontSize(opened);
            commitFontSize();
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
    }
    /** Changes only the visible text. The column count is measured again on close. */
    private void setFontSize(int size) {
        fontSizeSp = Math.max(FONT_MIN_SP, Math.min(FONT_MAX_SP, size));
        applyFontSize();
    }
    private void commitFontSize() {
        getSharedPreferences(PREFS_TERMINAL, MODE_PRIVATE).edit().putInt(PREF_FONT_SIZE, fontSizeSp).apply();
        outputScroll.post(this::applyTerminalSize);
    }
    private void applyFontSize() {
        outputView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp);
        commandView.setTextSize(TypedValue.COMPLEX_UNIT_SP, fontSizeSp);
    }

    private void showInstallPrompt() {
        if (installPrompt != null || isFinishing()) return;
        boolean supported = CortexRuntime.isSupported();
        boolean shipped = CortexRuntime.isRuntimeShipped(this);
        String message = !supported ? getString(R.string.cortex_unsupported)
                : !shipped ? getString(R.string.cortex_runtime_missing)
                : installStatus != null ? installStatus
                : getString(rootfsManager.isRunning() ? R.string.cortex_installing : R.string.cortex_rootfs_missing);
        AlertDialog.Builder builder = BaseDialog.builder(this)
                .setTitle(R.string.cortex_term_need_install).setMessage(message)
                .setNegativeButton(R.string.cancel, (dialog, which) -> finish());
        if (supported && shipped && !rootfsManager.isRunning()) {
            builder.setPositiveButton(R.string.install, (dialog, which) -> startInstall());
        }
        installPrompt = builder.create();
        installPrompt.setCanceledOnTouchOutside(false);
        installPrompt.setOnCancelListener(dialog -> finish());
        installPrompt.setOnDismissListener(dialog -> installPrompt = null);
        installPrompt.show();
        DialogUtil.keepButtonsHorizontal(installPrompt);
        DialogUtil.applyAppFont(installPrompt);
    }

    private void startInstall() {
        if (rootfsManager.isRunning()) return;
        installStatus = getString(R.string.cortex_installing);
        refreshStatus();
        rootfsManager.install(this, installListener);
    }
    private void applyInstallStatus(CortexRootfsManager.Status status) {
        switch (status.phase) {
            case DOWNLOADING:
                installStatus = status.percent() >= 0
                        ? getString(R.string.cortex_downloading_percent, status.percent())
                        : getString(R.string.cortex_downloading); break;
            case VERIFYING: installStatus = getString(R.string.cortex_verifying); break;
            case UNPACKING: installStatus = getString(R.string.cortex_unpacking, status.progress); break;
            case CONFIGURING: installStatus = getString(R.string.cortex_configuring); break;
            case READY:
                installStatus = null;
                if (installPrompt != null) installPrompt.dismiss();
                feedback(R.string.cortex_install_done);
                startSession(); break;
            case FAILED:
            default:
                installStatus = getString(R.string.cortex_install_failed, status.detail == null ? "" : status.detail);
                if (attached) showInstallPrompt(); break;
        }
        refreshStatus();
    }
    private void feedback(int message) { MpFeedback.show(this, getString(message), null); }
    private void refreshStatus() {
        boolean installed = CortexRuntime.isRootfsInstalled(this);
        boolean supported = CortexRuntime.isSupported();
        boolean shipped = CortexRuntime.isRuntimeShipped(this);
        CortexTerminalSession active = store.terminal();
        boolean live = active.pty != null;
        String message = !supported ? getString(R.string.cortex_unsupported)
                : !shipped ? getString(R.string.cortex_runtime_missing)
                : !installed ? (installStatus == null ? getString(R.string.cortex_term_need_install) : installStatus)
                : active.opening ? getString(R.string.cortex_term_opening)
                : !live ? getString(R.string.cortex_term_closed) : null;
        statusView.setText(message);
        statusView.setVisibility(message == null ? View.GONE : View.VISIBLE);
        boolean ready = installed && supported && shipped && !active.opening;
        // A closed shell is one tap away from a new one: underline the bar so it reads as a link.
        reconnectable = ready && !live;
        statusView.setClickable(reconnectable);
        statusView.setFocusable(reconnectable);
        int paintFlags = statusView.getPaintFlags();
        statusView.setPaintFlags(reconnectable
                ? (paintFlags | Paint.UNDERLINE_TEXT_FLAG)
                : (paintFlags & ~Paint.UNDERLINE_TEXT_FLAG));
        // Keep draft editing available when the terminal cannot accept commands.
        commandView.setEnabled(true);
        findViewById(R.id.cortex_send).setEnabled(ready);
        findViewById(R.id.cortex_interrupt).setEnabled(live);
        findViewById(R.id.cortex_key_tab).setEnabled(live && installed);
        findViewById(R.id.cortex_key_escape).setEnabled(live && installed);
        refreshClearKey();
    }
}
