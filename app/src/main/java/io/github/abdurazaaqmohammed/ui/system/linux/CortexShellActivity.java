package io.github.abdurazaaqmohammed.ui.system.linux;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatImageButton;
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

import java.util.ArrayList;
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

    /** What one restored tab keeps of its output, so four tabs stay well inside a bundle. */
    private static final int RESTORED_CHARS = 2_000;

    /** Lines the command field grows to before it scrolls inside itself. */
    private static final int INPUT_MAX_LINES = 5;

    /** Lines the expanded command field asks for; the pane is the real limit. */
    private static final int INPUT_EXPANDED_LINES = 60;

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

    private static final String STATE_TAB_IDS = "cortex_tab_ids";
    private static final String STATE_TAB_DRAFTS = "cortex_tab_drafts";
    private static final String STATE_TAB_TEXT = "cortex_tab_text";
    private static final String STATE_TAB_SELECTED = "cortex_tab_selected";

    private static final String STATE_INPUT_EXPANDED = "cortex_input_expanded";

    /** Where the chosen text size is kept, so it is the same size the next time. */
    private static final String PREFS_TERMINAL = "cortex_terminal";
    private static final String PREF_FONT_SIZE = "cortex_terminal_font_size";

    /** Where the two text size buttons stop: smaller is unreadable, larger shows a few words. */
    private static final int MIN_FONT_SP = 10;
    private static final int MAX_FONT_SP = 18;
    private static final int DEFAULT_FONT_SP = 12;

    /** The tab row is one line inside the title bar: a chip's height, text and close icon. */
    private static final int TAB_HEIGHT_DP = 30;
    private static final int TAB_TEXT_SP = 12;
    private static final int TAB_CLOSE_DP = 18;
    private static final int TAB_CLOSE_END_DP = 10;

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
    private View inputRow;
    private AppCompatImageButton expandButton;
    private NestedScrollView outputScroll;
    private ChipGroup tabsView;
    private MaterialButton installButton;
    private MaterialButton sendButton;
    private MaterialButton interruptButton;
    private MaterialButton fontSmallerButton;
    private MaterialButton fontLargerButton;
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

    /** Whether the command field owns the pane instead of one row above the keys. */
    private boolean inputExpanded;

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
        fontSmallerButton = findViewById(R.id.cortex_font_smaller);
        fontLargerButton = findViewById(R.id.cortex_font_larger);
        inputRow = findViewById(R.id.cortex_input_row);
        expandButton = findViewById(R.id.cortex_expand);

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
        bindRepeatingKey(findViewById(R.id.cortex_history_up), () -> recallHistory(-1));
        bindRepeatingKey(findViewById(R.id.cortex_history_down), () -> recallHistory(1));
        keyTabButton = findViewById(R.id.cortex_key_tab);
        keyTabButton.setOnClickListener(view -> sendKey(KEY_TAB));
        keyEscapeButton = findViewById(R.id.cortex_key_escape);
        keyEscapeButton.setOnClickListener(view -> sendKey(KEY_ESCAPE));
        keyEofButton = findViewById(R.id.cortex_key_eof);
        keyEofButton.setOnClickListener(view -> sendKey(KEY_EOF));
        // The field wraps now, so the enter key breaks the line and the key row sends instead.
        expandButton.setOnClickListener(view -> setInputExpanded(!inputExpanded));
        // The shell is told the size it was given, and that size only exists after a layout.
        outputScroll.addOnLayoutChangeListener(
                (view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) ->
                        applyTerminalSize());

        attached = true;
        store.attach(this, this);
        loadFontSize();
        applyFontSize();
        inputExpanded = savedInstanceState != null
                && savedInstanceState.getBoolean(STATE_INPUT_EXPANDED);
        applyInputExpanded();

        if (store.sessionCount() == 0) {
            // No terminal survived, so this is a new process: the bundle holds the tabs the last
            // one left behind, and without them the screen starts on one empty terminal.
            if (savedInstanceState != null) {
                restoreTabs(savedInstanceState);
            } else {
                store.newSession();
            }
            CortexTerminalSession active = store.active();
            if (active != null && !active.hasContent()
                    && !CortexRuntime.isRootfsInstalled(this)) {
                store.appendText(active, getString(R.string.cortex_first_run_hint) + "\n\n");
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

    /**
     * Grows the command field to the whole pane, or back to the single row above the keys.
     *
     * <p>The transcript is hidden rather than shrunk: a view that is gone is not measured, so the
     * shell keeps the size it was told and a long command cannot make it redraw the prompt
     * halfway through the output.
     */
    private void setInputExpanded(boolean expanded) {
        if (inputExpanded == expanded) {
            return;
        }
        inputExpanded = expanded;
        applyInputExpanded();
        if (!expanded) {
            // The transcript has its size back only after this layout, so ask again afterwards.
            outputScroll.post(this::applyTerminalSize);
        }
    }

    private void applyInputExpanded() {
        if (expandButton == null || inputRow == null) {
            return;
        }
        outputScroll.setVisibility(inputExpanded ? View.GONE : View.VISIBLE);
        commandView.setMaxLines(inputExpanded ? INPUT_EXPANDED_LINES : INPUT_MAX_LINES);
        expandButton.setImageResource(inputExpanded
                ? R.drawable.ic_cortex_fullscreen_exit
                : R.drawable.ic_cortex_fullscreen);
        expandButton.setContentDescription(getString(inputExpanded
                ? R.string.cortex_term_collapse_input
                : R.string.cortex_term_expand_input));
        ViewGroup.LayoutParams rowParams = inputRow.getLayoutParams();
        rowParams.height = inputExpanded ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT;
        if (rowParams instanceof LinearLayout.LayoutParams) {
            ((LinearLayout.LayoutParams) rowParams).weight = inputExpanded ? 1f : 0f;
        }
        inputRow.setLayoutParams(rowParams);
        ViewGroup.LayoutParams fieldParams = commandView.getLayoutParams();
        fieldParams.height = inputExpanded
                ? ViewGroup.LayoutParams.MATCH_PARENT
                : ViewGroup.LayoutParams.WRAP_CONTENT;
        commandView.setLayoutParams(fieldParams);
        if (inputExpanded) {
            commandView.requestFocus();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(STATE_INPUT_EXPANDED, inputExpanded);
        saveDraft();
        List<CortexTerminalSession> sessions = store.sessions();
        if (sessions.isEmpty()) {
            return;
        }
        // The whole group goes into the bundle, not just the shown tab: a process that is killed
        // in the background must come back to the tabs it had, not to one blank one.
        int[] ids = new int[sessions.size()];
        String[] drafts = new String[sessions.size()];
        String[] texts = new String[sessions.size()];
        for (int i = 0; i < sessions.size(); i++) {
            CortexTerminalSession session = sessions.get(i);
            ids[i] = session.id;
            drafts[i] = session.draft;
            texts[i] = store.dumpTranscript(session, RESTORED_CHARS);
        }
        CortexTerminalSession active = store.active();
        state.putIntArray(STATE_TAB_IDS, ids);
        state.putStringArray(STATE_TAB_DRAFTS, drafts);
        state.putStringArray(STATE_TAB_TEXT, texts);
        state.putInt(STATE_TAB_SELECTED, active == null ? 0 : Math.max(0,
                sessions.indexOf(active)));
    }

    /**
     * Puts back the tabs the last process left: the same tabs in the same order, each with its
     * draft and the tail of its output, and the same one selected. Their shells ended with that
     * process, so the selected tab says so before it opens a new one.
     */
    private void restoreTabs(Bundle state) {
        int[] ids = state.getIntArray(STATE_TAB_IDS);
        if (ids != null && ids.length > 0) {
            store.restoreGroup(ids,
                    state.getStringArray(STATE_TAB_DRAFTS),
                    state.getStringArray(STATE_TAB_TEXT),
                    state.getInt(STATE_TAB_SELECTED, 0));
        }
        if (store.sessionCount() == 0) {
            // Nothing usable was saved: one empty terminal is still a screen that works.
            store.newSession();
            return;
        }
        CortexTerminalSession active = store.active();
        if (active != null) {
            store.appendText(active, "\n[" + getString(R.string.cortex_term_closed) + "]\n");
        }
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
        if (fontSmallerButton != null) {
            fontSmallerButton.setEnabled(fontSizeSp > MIN_FONT_SP);
        }
        if (fontLargerButton != null) {
            fontLargerButton.setEnabled(fontSizeSp < MAX_FONT_SP);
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
        rebuildTabs();
        updateTabStates();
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
        String signature = tabsSignature(sessions);
        if (signature.equals(tabsSignature)) {
            // The same terminals are open: the chips on screen still name the right tabs, and
            // tearing them down would lose the press feedback of the tab that was just tapped.
            return;
        }
        tabsSignature = signature;
        final View tabScroll = tabsView.getParent() instanceof View
                ? (View) tabsView.getParent()
                : null;
        tabsView.removeAllViews();
        for (int i = 0; i < sessions.size(); i++) {
            final CortexTerminalSession session = sessions.get(i);
            Chip chip = new Chip(this);
            chip.setId(View.generateViewId());
            // A tab is named by where it sits, not by the id it was created with: closing the
            // second of three must not leave tabs called 1, 3 and 4.
            chip.setText(String.valueOf(i + 1));
            chip.setCheckable(true);
            chip.setChecked(session == active);
            chip.setCloseIconContentDescription(
                    getString(R.string.cortex_term_close_tab, i + 1));
            // The tab row shares its line with the back and install buttons, so a chip is kept
            // as small as a finger can still hit, and the close icon is drawn at a size that can
            // be hit without also changing the tab.
            chip.setChipMinHeight(dp(TAB_HEIGHT_DP));
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, TAB_TEXT_SP);
            chip.setCloseIconSize(dp(TAB_CLOSE_DP));
            chip.setChipStartPadding(dp(8));
            // Only the tab being watched carries the icon, and the room for it is kept either
            // way: a finger on the row switches tabs instead of killing a shell, and switching
            // does not shift the row sideways under that finger.
            applyTabState(chip, session == active);
            chip.setEnsureMinTouchTargetSize(false);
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
        // Same size as a tab, so the row stays one line whatever the tab count is.
        add.setChipMinHeight(dp(TAB_HEIGHT_DP));
        add.setTextSize(TypedValue.COMPLEX_UNIT_SP, TAB_TEXT_SP);
        add.setEnsureMinTouchTargetSize(false);
        add.setOnClickListener(view -> openNewSession());
        tabsView.addView(add);
        if (tabScroll != null) {
            // The row was rebuilt from nothing, so it sits at its first chip: the tab being shown
            // is scrolled back into sight, since that is the one the eye is on.
            tabScroll.post(() -> scrollToSelectedTab(tabScroll));
        }
    }

    /** Brings the tab of the shown terminal back into the row after the row was rebuilt. */
    private void scrollToSelectedTab(View tabScroll) {
        for (int i = 0; i < tabsView.getChildCount(); i++) {
            View child = tabsView.getChildAt(i);
            if (child instanceof Chip && ((Chip) child).isChecked()) {
                tabScroll.scrollTo(Math.max(0, child.getLeft() - dp(8)), 0);
                return;
            }
        }
    }

    /**
     * Marks a chip as the tab being watched, or as one to switch to. The room the close icon
     * takes is reserved whether or not it is drawn, so the row keeps its width as tabs change.
     */
    private void applyTabState(Chip chip, boolean shown) {
        chip.setCloseIconVisible(shown);
        chip.setChipEndPadding(dp(shown ? TAB_CLOSE_END_DP : TAB_CLOSE_END_DP + TAB_CLOSE_DP));
    }

    /** Points the close icon at the tab that is shown, without rebuilding the row. */
    private void updateTabStates() {
        if (tabsView == null) {
            return;
        }
        List<CortexTerminalSession> sessions = store.sessions();
        CortexTerminalSession active = store.active();
        int tabs = Math.min(sessions.size(), tabsView.getChildCount());
        Chip shownChip = null;
        for (int i = 0; i < tabs; i++) {
            View child = tabsView.getChildAt(i);
            if (!(child instanceof Chip)) {
                continue;
            }
            Chip chip = (Chip) child;
            boolean shown = sessions.get(i) == active;
            applyTabState(chip, shown);
            if (shown) {
                shownChip = chip;
            }
        }
        // The group holds one tab at a time: clearing the others first would make it put the
        // previous tab back, so the shown one is checked last and the group clears the rest.
        if (shownChip != null && !shownChip.isChecked()) {
            shownChip.setChecked(true);
        }
    }

    /** The terminals that are open, as one value the tab bar can be compared against. */
    private static String tabsSignature(List<CortexTerminalSession> sessions) {
        StringBuilder builder = new StringBuilder();
        for (CortexTerminalSession session : sessions) {
            builder.append(session.id).append(',');
        }
        return builder.toString();
    }

    /** Turns a size in dp into pixels, for the sizes a chip is measured in. */
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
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
        updateTabStates();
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

    /**
     * Ends one terminal; the screen goes away with the last of them. Only the tab being watched
     * draws a close icon, so reaching this already means the user was looking at that tab, and
     * the press is not asked about again.
     */
    private void closeSession(CortexTerminalSession target) {
        if (!store.sessions().contains(target)) {
            // The tab is already gone: closing it again would end whatever took its place.
            return;
        }
        // What was typed is kept before the store lets a terminal go.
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

    /**
     * Puts the tail of the shown terminal's scrollback on screen.
     *
     * <p>While output runs the frame keeps growing at its end, so the view takes what is new
     * instead of the whole tail: laying out three hundred lines again is what makes a flooding
     * shell stutter. The text the view ends up with is the frame either way.
     */
    private void renderActive() {
        CortexTerminalSession active = store.active();
        String text = active == null ? "" : store.render(active, VIEW_LINES);
        if (shownOutput != null && text.length() > shownOutput.length()
                && text.startsWith(shownOutput)) {
            outputView.append(text.substring(shownOutput.length()));
        } else if (!text.equals(shownOutput)) {
            outputView.setText(text);
        }
        shownOutput = text;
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
        // The draft is what the field shows when this tab comes back: an emptied field with the
        // line still in it would return full of the command that was just sent.
        active.draft = "";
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
        CortexTerminalSession active = store.active();
        if (active == null) {
            return;
        }
        if (active.pty == null && !store.available()) {
            MpFeedback.show(this, getString(R.string.cortex_rootfs_missing), null);
            return;
        }
        // Text handed over before the shell exists waits in its queue and goes out in this order.
        store.sendBlock(active, block.replace('\n', '\r') + "\r");
        if (active.pty == null) {
            if (active.opening) {
                MpFeedback.show(this, getString(R.string.cortex_term_opening), null);
            } else {
                store.open(active);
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
        // the prompt in the middle of the transcript. It takes about two fifths of the height, so
        // only a change well past that — a rotation — is worth telling the shell about.
        boolean columnsChanged = size[1] != active.cols;
        boolean heightChangedALot = Math.abs(size[0] - active.rows) * 10
                >= Math.max(active.rows, 1) * 6;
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
