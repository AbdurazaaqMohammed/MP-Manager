package io.github.abdurazaaqmohammed.ui.system.linux;

import android.graphics.Paint;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.Layout;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.widget.NestedScrollView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexBackupManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRootfsManager;
import io.github.abdurazaaqmohammed.feature.system.linux.CortexRuntime;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/** Displays the retained single terminal session. */
public final class CortexShellActivity extends BaseActivity implements CortexTerminalStore.Observer {
    private static final String STATE_TEXT = "cortex_terminal_text";
    private static final String STATE_DRAFT = "cortex_terminal_draft";
    /** Limits the transcript in saved state. */
    private static final int STATE_TEXT_LIMIT = 20_000;
    private static final String STATE_SELECTION_START = "cortex_terminal_selection_start";
    private static final String STATE_SELECTION_END = "cortex_terminal_selection_end";
    private static final String PREFS_TERMINAL = "cortex_terminal";
    private static final String PREF_FONT_SIZE = "cortex_terminal_font_size";
    /** Range of the text size slider, in scaled pixels. */
    private static final int FONT_MIN_SP = 10;
    private static final int FONT_MAX_SP = 18;
    private static final int FONT_DEFAULT_SP = 12;
    /** Storage access framework request codes for the backup document pickers. */
    private static final int REQUEST_BACKUP_DOCUMENT = 6010;
    private static final int REQUEST_RESTORE_DOCUMENT = 6011;
    private final CortexTerminalStore store = CortexTerminalStore.get();
    private final CortexRootfsManager rootfsManager = CortexRootfsManager.shared();
    private final CortexRootfsManager.Listener installListener = status ->
            AppExecutors.runOnUiIfAlive(this, () -> applyInstallStatus(status));
    private final CortexBackupManager backupManager = CortexBackupManager.shared();
    private final CortexBackupManager.Listener backupListener = status ->
            AppExecutors.runOnUiIfAlive(this, () -> applyBackupStatus(status));
    /** True while a restore runs; selects the restore wording for done and failed reports. */
    private boolean restoring;
    /** Progress text shown in the status bar while a backup or restore runs. */
    private String backupStatus;
    private TextView statusView;
    /** True while the status bar is showing a closed shell that a tap can reopen. */
    private boolean reconnectable;
    private TextView outputView;
    private EditText commandView;
    private NestedScrollView outputScroll;
    private PopupMenu menuPopup;
    private AlertDialog installPrompt;
    private AlertDialog pastePrompt;
    private AlertDialog fontPrompt;
    private String pendingPaste;
    private String installStatus;
    private int fontSizeSp;
    private boolean attached;
    /** Rows shown per frame. The transcript keeps more, so the user can still scroll up. */
    private static final int VIEW_LINES = 300;
    private boolean showsFrame;
    private final java.util.List<Runnable> repeatStops = new java.util.ArrayList<>();

    @Override protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        // Retain the terminal canvas: page scaffolds add an outer scroll container and form actions.
        // The terminal needs a weighted transcript and fixed keys above the keyboard.
        setContentView(R.layout.activity_cortex_shell);
        commandView = bindInput();
        bindButtons();
        statusView = findViewById(R.id.cortex_status);
        statusView.setOnClickListener(v -> {
            if (backupManager.isRunning()) backupManager.cancel();
            else if (reconnectable && attached && !isFinishing()) startSession();
        });
        outputView = findViewById(R.id.cortex_output);
        outputScroll = findViewById(R.id.cortex_output_scroll);
        tuneOutput(outputView);
        bindActions(commandView, outputScroll);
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
        backupManager.setListener(backupListener);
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
        backupManager.clearListener(backupListener);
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
        backupManager.clearListener(backupListener);
        dismissMenu();
        if (installPrompt != null) {
            installPrompt.setOnCancelListener(null);
            installPrompt.dismiss();
        }
        if (pastePrompt != null) pastePrompt.dismiss();
        if (fontPrompt != null) fontPrompt.dismiss();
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
        boolean follow = isAtBottom(outputScroll, outputView);
        renderActive();
        if (follow) scrollToBottom(outputScroll);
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
        int[] size = measureTerminalSize(outputScroll, outputView, active.rows, active.cols);
        if (shouldResizeTerminal(size, active.rows, active.cols)) {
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
            menu.add(0, 5, 4, R.string.cortex_term_menu_backup);
            menu.add(0, 6, 5, R.string.cortex_term_menu_restore);
        }, item -> {
            switch (item.getItemId()) {
                case 1:
                    clearCommandInput();
                    showsFrame = false;
                    store.restart();
                    refreshStatus();
                    break;
                case 2: scrollToBottom(outputScroll); break;
                case 3: clearTranscript(); break;
                case 4: showFontSizeDialog(); break;
                case 5: confirmBackup(); break;
                case 6: confirmRestore(); break;
                default: return false;
            }
            return true;
        });
    }

    private void dismissMenu() {
        if (menuPopup != null) menuPopup.dismiss();
        menuPopup = null;
    }
    private void showFontSizeDialog() {
        if (isFinishing()) return;
        int opened = fontSizeSp;
        AlertDialog.Builder builder = BaseDialog.builder(this);
        View box = getLayoutInflater().cloneInContext(builder.getContext())
                .inflate(R.layout.dialog_cortex_font_size, null);
        TextView value = box.findViewById(R.id.cortex_font_value);
        AppFont.applyTo(value);
        value.setText(getString(R.string.subtitle_size_value, fontSizeSp));
        ((ViewGroup) box.findViewById(R.id.cortex_font_slider)).addView(MpFields.integerSlider(
                builder.getContext(), FONT_MIN_SP, FONT_MAX_SP, fontSizeSp, size -> {
            setFontSize(size);
            value.setText(getString(R.string.subtitle_size_value, size));
        }));
        boolean[] committed = {false};
        AlertDialog dialog = builder.setTitle(R.string.cortex_term_font_size).setView(box)
                .setPositiveButton(R.string.done, (d, which) -> {
                    committed[0] = true;
                    commitFontSize();
                }).setNegativeButton(R.string.cancel, null).create();
        fontPrompt = dialog;
        dialog.setOnDismissListener(d -> {
            if (!committed[0]) setFontSize(opened);
            outputScroll.post(this::applyTerminalSize);
            fontPrompt = null;
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
    }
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

    /** Binds terminal controls without owning transcript or history state. */
    private EditText bindInput() {
        ViewGroup shell = findViewById(R.id.cortex_input_shell);
        shell.removeAllViews();
        TextInputLayout field = MpFields.outlinedText(this, getString(R.string.cortex_command_hint), null, true);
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

    private void bindButtons() {
        int[] ids = {R.id.cortex_interrupt, R.id.cortex_key_tab, R.id.cortex_key_escape,
                R.id.cortex_paste, R.id.cortex_clear, R.id.cortex_key_left, R.id.cortex_key_right,
                R.id.cortex_history_up, R.id.cortex_history_down, R.id.cortex_send};
        for (int id : ids) {
            MaterialButton old = findViewById(id);
            ViewGroup parent = (ViewGroup) old.getParent();
            MaterialButton button = UiButtons.create(this, old.getText(), id == R.id.cortex_send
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

    private void tuneOutput(TextView output) {
        output.setTypeface(Typeface.MONOSPACE); // Transcript text is terminal data.
        output.setIncludeFontPadding(false);
        output.setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE);
        output.setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE);
    }

    private void bindActions(EditText input, NestedScrollView scroll) {
        findViewById(R.id.cortex_back).setOnClickListener(v -> finish());
        findViewById(R.id.cortex_menu_more).setOnClickListener(v -> showTopMenu());
        findViewById(R.id.cortex_send).setOnClickListener(v -> submitCommand());
        findViewById(R.id.cortex_interrupt).setOnClickListener(v -> interruptShell());
        findViewById(R.id.cortex_clear).setOnClickListener(v -> clearCommandInput());
        findViewById(R.id.cortex_key_tab).setOnClickListener(v -> sendKey("\t"));
        findViewById(R.id.cortex_key_escape).setOnClickListener(v -> sendKey("\033"));
        findViewById(R.id.cortex_paste).setOnClickListener(v -> pasteClipboard(input));
        bindRepeat(findViewById(R.id.cortex_key_left), () -> moveCursor(input, -1));
        bindRepeat(findViewById(R.id.cortex_key_right), () -> moveCursor(input, 1));
        bindRepeat(findViewById(R.id.cortex_history_up), () -> recallHistory(-1));
        bindRepeat(findViewById(R.id.cortex_history_down), () -> recallHistory(1));
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) { }
            public void afterTextChanged(Editable text) { refreshClearKey(); }
        });
        input.setOnEditorActionListener((view, action, event) -> {
            boolean enter = event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && !event.isShiftPressed();
            if (action == EditorInfo.IME_ACTION_SEND || action == EditorInfo.IME_ACTION_GO
                    || action == EditorInfo.IME_ACTION_DONE || enter) {
                if (input.isEnabled() && (event == null || event.getAction() == KeyEvent.ACTION_DOWN)) submitCommand();
                return true;
            }
            return false;
        });
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> applyTerminalSize());
    }

    private void bindRepeat(View key, Runnable step) {
        Runnable[] repeat = new Runnable[1];
        repeat[0] = () -> {
            if (!isTerminalAttached()) return;
            step.run();
            AppExecutors.mainHandler().postDelayed(repeat[0], 80);
        };
        Runnable stop = () -> AppExecutors.mainHandler().removeCallbacks(repeat[0]);
        addRepeatStop(stop);
        key.setOnClickListener(v -> step.run());
        key.setOnLongClickListener(v -> {
            stop.run();
            if (isTerminalAttached()) {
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

    private void moveCursor(EditText input, int delta) {
        int start = Math.max(0, input.getSelectionStart());
        int end = Math.max(0, input.getSelectionEnd());
        input.requestFocus();
        int caret = start != end ? (delta < 0 ? Math.min(start, end) : Math.max(start, end))
                : Math.max(0, Math.min(input.length(), start + delta));
        input.setSelection(caret);
    }

    private void pasteClipboard(EditText input) {
        ClipboardManager manager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = manager == null ? null : manager.getPrimaryClip();
        CharSequence text = clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).coerceToText(this);
        String block = text == null ? "" : text.toString().replace("\r\n", "\n").replace('\r', '\n');
        while (block.endsWith("\n")) block = block.substring(0, block.length() - 1);
        if (block.trim().isEmpty()) {
            MpFeedback.show(this, getString(R.string.cortex_term_no_clipboard), null);
        } else if (block.indexOf('\n') >= 0) confirmPaste(block);
        else {
            int a = Math.max(0, input.getSelectionStart());
            int b = Math.max(0, input.getSelectionEnd());
            input.getText().replace(Math.min(a, b), Math.max(a, b), block);
        }
    }

    private void scrollToBottom(NestedScrollView scroll) {
        scroll.post(() -> { if (scroll.getChildCount() > 0) scroll.scrollTo(0, scroll.getChildAt(0).getHeight()); });
    }
    private boolean isAtBottom(NestedScrollView scroll, TextView output) {
        return scroll.getChildCount() == 0 || scroll.getHeight() <= 0
                || scroll.getChildAt(0).getHeight() - scroll.getScrollY() - scroll.getHeight() <= output.getLineHeight() * 3;
    }
    private int[] measureTerminalSize(NestedScrollView scroll, TextView output, int rows, int cols) {
        int width = scroll.getWidth() - scroll.getPaddingStart() - scroll.getPaddingEnd();
        int height = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
        float cell = output.getPaint().measureText("M");
        if (width <= 0 || height <= 0 || cell <= 0 || output.getLineHeight() <= 0) return new int[]{rows, cols, 0, 0};
        return new int[]{Math.max(4, Math.min(200, height / output.getLineHeight())),
                Math.max(20, Math.min(400, (int) (width / cell))), width, height};
    }
    private boolean shouldResizeTerminal(int[] size, int rows, int cols) {
        return size[2] > 0 && size[3] > 0 && (size[1] != cols
                || Math.abs(size[0] - rows) * 10 >= Math.max(rows, 1) * 6);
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
        if (supported && shipped && !rootfsManager.isRunning() && !backupManager.isRunning()) {
            builder.setPositiveButton(R.string.install, (dialog, which) -> startInstall());
            // A fresh install is not the only way in: a backup made on another device or
            // before a reinstall can bring the whole environment back without downloading.
            builder.setNeutralButton(R.string.cortex_term_import, (dialog, which) ->
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                            .addCategory(Intent.CATEGORY_OPENABLE)
                            .setType("*/*"), REQUEST_RESTORE_DOCUMENT));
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

    /** Confirms the backup, then opens the document picker that names the archive file. */
    private void confirmBackup() {
        if (backupManager.isRunning() || rootfsManager.isRunning()) {
            feedback(R.string.cortex_term_backup_busy);
            return;
        }
        if (!CortexRuntime.isRootfsInstalled(this)) {
            feedback(R.string.cortex_rootfs_missing);
            return;
        }
        if (isFinishing()) return;
        AlertDialog dialog = BaseDialog.builder(this)
                .setTitle(R.string.cortex_term_menu_backup)
                .setMessage(R.string.cortex_term_backup_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.done, (d, which) ->
                        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("application/gzip")
                                .putExtra(Intent.EXTRA_TITLE, backupFileName()),
                                REQUEST_BACKUP_DOCUMENT)).create();
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
    }

    /** Confirms the replace warning, then opens the picker for an existing backup file. */
    private void confirmRestore() {
        if (backupManager.isRunning() || rootfsManager.isRunning()) {
            feedback(R.string.cortex_term_backup_busy);
            return;
        }
        if (!CortexRuntime.isSupported() || !CortexRuntime.isRuntimeShipped(this)) {
            feedback(R.string.cortex_runtime_missing);
            return;
        }
        if (isFinishing()) return;
        AlertDialog dialog = BaseDialog.builder(this)
                .setTitle(R.string.cortex_term_menu_restore)
                .setMessage(R.string.cortex_term_restore_confirm)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.done, (d, which) ->
                        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                .addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("*/*"),
                                REQUEST_RESTORE_DOCUMENT)).create();
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        DialogUtil.applyAppFont(dialog);
    }

    private static String backupFileName() {
        String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",
                java.util.Locale.ROOT).format(new java.util.Date());
        return "cortex-backup-" + stamp + ".tar.gz";
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri picked = data.getData();
        if (requestCode == REQUEST_BACKUP_DOCUMENT) {
            restoring = false;
            startBackupJob(picked);
        } else if (requestCode == REQUEST_RESTORE_DOCUMENT) {
            restoring = true;
            startRestoreJob(picked);
        }
    }

    /** Closes the live session first so the tree is not changing while it is read. */
    private void startBackupJob(Uri picked) {
        store.shutdownSession();
        backupStatus = getString(R.string.cortex_term_backup_starting);
        refreshStatus();
        backupManager.backup(this, picked, backupListener);
    }

    /** Closes the live session first so the tree is not changing while it is replaced. */
    private void startRestoreJob(Uri picked) {
        store.shutdownSession();
        // The import entry on the install prompt must not stay up while its result runs.
        if (installPrompt != null) {
            installPrompt.setOnCancelListener(null);
            installPrompt.dismiss();
        }
        backupStatus = getString(R.string.cortex_term_restore_starting);
        refreshStatus();
        backupManager.restore(this, picked, backupListener);
    }

    private void applyBackupStatus(CortexBackupManager.Status status) {
        switch (status.phase) {
            case BACKING_UP:
                backupStatus = status.percent() >= 0
                        ? getString(R.string.cortex_term_backup_running, status.percent())
                        : getString(R.string.cortex_term_backup_progress,
                                status.progress / (1024L * 1024L));
                break;
            case RESTORING:
                backupStatus = status.percent() >= 0
                        ? getString(R.string.cortex_term_restore_percent, status.percent())
                        : getString(R.string.cortex_term_restore_running,
                                status.progress / (1024L * 1024L));
                break;
            case SWAPPING:
                backupStatus = getString(R.string.cortex_term_swapping);
                break;
            case DONE:
                backupStatus = null;
                feedbackText(getString(restoring
                        ? R.string.cortex_term_restore_done : R.string.cortex_term_backup_done));
                if (restoring) startSession();
                break;
            case FAILED:
            default:
                backupStatus = null;
                feedbackText(getString(restoring
                        ? R.string.cortex_term_restore_failed : R.string.cortex_term_backup_failed,
                        status.detail == null ? "" : status.detail));
                // An import that failed before anything was installed leaves the prompt
                // path open: offer install or import again instead of a dead end.
                if (restoring && attached && !CortexRuntime.isRootfsInstalled(this)) {
                    showInstallPrompt();
                }
                break;
        }
        refreshStatus();
    }

    private void feedbackText(String message) { MpFeedback.show(this, message, null); }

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
        String message = backupStatus != null ? backupStatus
                : !supported ? getString(R.string.cortex_unsupported)
                : !shipped ? getString(R.string.cortex_runtime_missing)
                : !installed ? (installStatus == null ? getString(R.string.cortex_term_need_install) : installStatus)
                : active.opening ? getString(R.string.cortex_term_opening)
                : !live ? getString(R.string.cortex_term_closed) : null;
        statusView.setText(message);
        statusView.setVisibility(message == null ? View.GONE : View.VISIBLE);
        boolean ready = installed && supported && shipped && !active.opening;
        // A closed shell is one tap away from a new one: underline the bar so it reads as a link.
        // While a backup runs the bar is the cancel button instead.
        reconnectable = ready && !live && backupStatus == null;
        statusView.setClickable(reconnectable || backupManager.isRunning());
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
