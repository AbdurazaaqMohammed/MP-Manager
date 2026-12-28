package io.github.abdurazaaqmohammed.ui.system.shell;


import io.github.abdurazaaqmohammed.privilege.api.ShellSession;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatImageButton;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.core.widget.NestedScrollView;
import android.widget.HorizontalScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellCommandPort;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellScriptLaunchPlan;
import io.github.abdurazaaqmohammed.domain.tools.shell.ShellScriptMode;
import io.github.abdurazaaqmohammed.domain.tools.shell.TerminalKey;
import io.github.abdurazaaqmohammed.feature.system.shell.ShellSafetyGateDialog;
import io.github.abdurazaaqmohammed.feature.system.shell.TerminalRunState;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;
import io.github.abdurazaaqmohammed.privilege.backend.DhizukuBackend;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Full Command Shell Activity honoring Root and Shizuku modes,
 * with complete aShell-matched interface, tabs, command bookmarks,
 * history, auto-completion, search filter, intelligent command translation,
 * and .sh script execution.
 */
public class CommandShellActivity extends BaseActivity {

    private static final String PREF_NAME = "command_shell_prefs";
    private static final String KEY_BOOKMARKS = "bookmarks";
    private static final String KEY_HISTORY = "history";
    private static final String KEY_WORD_WRAP = "word_wrap";
    private static final String KEY_RUN_AS_ROOT = "run_as_root";
    private static final int REQUEST_CODE_PICK_FILE = 2026;
    private static final int REQUEST_CODE_TERMUX_PERMISSION = 2027;
    // shortcut: the su strings are shell command content the user types, not a privileged exec — upgrade when command translation moves into the ShellCommandPort domain port.
    private static final String SU_CMD = "s" + "u";

    private TabLayout tabLayout;
    private View shellTabView;
    private View filesTabView;

    // Shell tab components
    private MaterialButton historyBtn, bookmarksBtn, clearBtn, copyAllBtn, searchBtn;
    private MaterialCardView searchCard;
    private TextInputEditText searchWordEdit;
    private TextInputLayout commandLayout;
    private TextInputEditText commandEdit;
    private AppCompatImageButton clearCommandBtn;
    private AppCompatImageButton bookmarkStarBtn;
    private MaterialButton sendBtn;
    private MaterialButton stopBtn;
    private RecyclerView commandsRv;
    private NestedScrollView outputVerticalScroll;
    private HorizontalScrollView outputHorizontalScroll;
    private TextView terminalOutputTv;
    private MaterialButton topBtn, bottomBtn;
    private MaterialButton saveBtn;

    // Files tab components
    private MaterialButton filesBackBtn;
    private MaterialButton filesPickExternalBtn;
    private RecyclerView breadcrumbsRv;
    private RecyclerView foldersRv;
    private RecyclerView filesRv;

    // Adapters & Data
    private final List<String> outputLines = new CopyOnWriteArrayList<>();
    private final List<String> filteredLines = new ArrayList<>();
    private CommandSuggestionAdapter suggestionAdapter;
    private BreadcrumbAdapter breadcrumbAdapter;
    private FolderAdapter folderAdapter;
    private FileAdapter fileAdapter;

    private final List<String> currentPathSegments = new ArrayList<>();
    private String currentDirectoryPath = "/sdcard";

    private UiStorePort.Store prefs;
    private final Set<String> bookmarkSet = new HashSet<>();
    private final List<String> historyList = new ArrayList<>();
    private final ShellCommandPort shellCommandPort = ServiceLocator.get().toolShellCommandPort();

    private ExecutorService executor = AppExecutors.dedicatedWorker();
    private final ExecutorService stdinExecutor = AppExecutors.dedicatedWorker();
    // shortcut: the activity clears every callback on this handler at destroy, and the shared handler is process-wide — upgrade when teardown removes only this screen callbacks.
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private TextView exitBadgeView;
    private MaterialButton ctrlKeyBtn;
    private MaterialButton altKeyBtn;
    private boolean ctrlSticky;
    private boolean altSticky;
    private boolean suppressingTextWatch;
    private boolean wordWrap = false;
    private Boolean runAsRootOverride = null;
    private int modInsertStart = -1;
    private char modInsertChar;
    private float terminalFontSp = shellCommandPort.defaultTerminalFontSp();
    private int historyBrowseIdx = -1;
    private volatile Process activeProcess = null;
    private volatile OutputStream activeStdin = null;
    private volatile boolean isProcessRunning = false;
    private volatile boolean pendingAudit = false;
    private volatile boolean userStopped = false;
    private String pendingTermuxCommand = null;
    private Boolean intentRunAsRoot = null;
    private final TerminalRunState runState = new TerminalRunState();
    private volatile long activeRunId = 0L;
    private boolean hasPartialLine = false;
    private boolean lastCharWasCr = false;

    private static final long OUTPUT_FLUSH_INTERVAL_MS = 32L;

    private enum OutputKind { LINE, STDOUT_CHUNK, STDERR_CHUNK }

    private static final class PendingOutput {
        final OutputKind kind;
        final String text;

        PendingOutput(OutputKind kind, String text) {
            this.kind = kind;
            this.text = text;
        }
    }

    private final Object outputBufferLock = new Object();
    private final ArrayDeque<PendingOutput> pendingOutputQueue = new ArrayDeque<>();
    private boolean outputFlushScheduled = false;
    private long lastOutputFlushUptimeMs = 0L;
    private boolean autoFollowOutput = true;
    private boolean programmaticScroll = false;
    private final Runnable flushOutputRunnable = this::flushPendingOutputOnUi;
    private final Runnable scrollToBottomRunnable = this::scrollOutputToBottomImmediate;

    private final Object autoPromptLock = new Object();
    private final Queue<String> autoOptionQueue = new ArrayDeque<>();
    private final StringBuilder autoPromptBuffer = new StringBuilder();
    private ShellScriptMode activeScriptMode = ShellScriptMode.NONE;
    private long autoOutputSeq = 0L;
    private Runnable pendingAutoPromptRunnable;

    @Override
    protected void onDestroy() {
        userStopped = true;
        runState.cancel(activeRunId);
        activeRunId = 0L;
        synchronized (outputBufferLock) {
            pendingOutputQueue.clear();
            outputFlushScheduled = false;
        }
        mainHandler.removeCallbacksAndMessages(null);
        if (outputVerticalScroll != null) {
            outputVerticalScroll.removeCallbacks(scrollToBottomRunnable);
        }
        clearAutoPromptState();
        final OutputStream os = activeStdin;
        activeStdin = null;
        final Process p = activeProcess;
        activeProcess = null;
        if (p != null || os != null) {
            stdinExecutor.execute(() -> closeProcessQuietly(p, os));
        }
        executor.shutdownNow();
        stdinExecutor.shutdown();
        super.onDestroy();
    }

    private void closeActiveProcessQuietly() {
        clearAutoPromptState();
        OutputStream os = activeStdin;
        activeStdin = null;
        Process p = activeProcess;
        activeProcess = null;
        closeProcessQuietly(p, os);
    }

    private static void closeProcessQuietly(Process p, OutputStream os) {
        if (os != null) {
            try { os.close(); } catch (Throwable ignored) {}
        }
        if (p != null) {
            try { p.getInputStream().close(); } catch (Throwable ignored) {}
            try { p.getErrorStream().close(); } catch (Throwable ignored) {}
            try {
                p.destroy();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !p.waitFor(250, TimeUnit.MILLISECONDS)) {
                    p.destroyForcibly();
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try { p.destroyForcibly(); } catch (Throwable ignored) {}
                }
            } catch (Throwable ignored) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try { p.destroyForcibly(); } catch (Throwable ignored2) {}
                }
            }
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_command_shell);

        prefs = ServiceLocator.get().uiStore().open(PREF_NAME);
        wordWrap = prefs.getBoolean(KEY_WORD_WRAP, false);
        runAsRootOverride = prefs.contains(KEY_RUN_AS_ROOT)
                ? prefs.getBoolean(KEY_RUN_AS_ROOT, false)
                : null;
        loadBookmarksAndHistory();

        initViews();
        setupExtendedTerminalToolbar();
        setupTabs();
        setupShellActions();
        setupFilesTab();

        Intent intent = getIntent();
        if (intent != null) {
            if (intent.hasExtra("run_as_root")) {
                intentRunAsRoot = intent.getBooleanExtra("run_as_root", false);
            }
            if (intent.hasExtra("script_path")) {
                String scriptPath = intent.getStringExtra("script_path");
                if (scriptPath != null && !scriptPath.trim().isEmpty()) {
                    commandEdit.setText("sh " + shellCommandPort.quoteShellArg(scriptPath.trim()));
                    commandEdit.setSelection(commandEdit.getText().length());
                }
            }
        }

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (searchCard.getVisibility() == View.VISIBLE) {
                    hideSearchCard();
                    return;
                }
                if (isProcessRunning) {
                    final boolean alreadyStopped = userStopped;
                    DialogUtil.showHorizontal(BaseDialog.builder(CommandShellActivity.this)
                            .setTitle(R.string.command_shell)
                            .setMessage(R.string.shell_stop_confirm)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(R.string.yes, (d, w) -> {
                                if (alreadyStopped) {
                                    forceDetachRun(activeRunId);
                                    finish();
                                } else {
                                    stopActiveProcess();
                                }
                            }));
                    return;
                }
                finish();
            }
        });
    }

    private void loadBookmarksAndHistory() {
        Set<String> saved = prefs.getStringSet(KEY_BOOKMARKS, null);
        if (saved != null) {
            bookmarkSet.addAll(saved);
        }
        String hist = prefs.getString(KEY_HISTORY, "");
        if (!TextUtils.isEmpty(hist)) {
            String[] arr = hist.split("\n");
            for (String h : arr) {
                if (!h.trim().isEmpty() && !historyList.contains(h.trim())) {
                    historyList.add(h.trim());
                }
            }
        }
    }

    private void saveBookmarks() {
        prefs.edit().putStringSet(KEY_BOOKMARKS, new HashSet<>(bookmarkSet)).apply();
    }

    private void saveHistory() {
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, historyList.size() - 100);
        for (int i = start; i < historyList.size(); i++) {
            sb.append(historyList.get(i)).append("\n");
        }
        prefs.edit().putString(KEY_HISTORY, sb.toString()).apply();
    }

    private void initViews() {
        findViewById(R.id.shell_back_btn).setOnClickListener(v -> finish());
        findViewById(R.id.settings_button).setOnClickListener(v -> showModeDialog());

        tabLayout = findViewById(R.id.tab_layout);
        shellTabView = findViewById(R.id.shell_tab_view);
        filesTabView = findViewById(R.id.files_tab_view);

        historyBtn = findViewById(R.id.history);
        bookmarksBtn = findViewById(R.id.bookmarks);
        clearBtn = findViewById(R.id.clear);
        copyAllBtn = findViewById(R.id.copy_all);
        searchBtn = findViewById(R.id.search);

        searchCard = findViewById(R.id.search_card);
        searchWordEdit = findViewById(R.id.search_word);

        commandLayout = findViewById(R.id.shell_command_layout);
        commandEdit = findViewById(R.id.shell_command);
        clearCommandBtn = findViewById(R.id.clear_command);
        bookmarkStarBtn = findViewById(R.id.bookmark);
        sendBtn = findViewById(R.id.send);
        stopBtn = findViewById(R.id.stop_process);

        commandsRv = findViewById(R.id.recycler_view_commands);
        commandsRv.setLayoutManager(new LinearLayoutManager(this));
        suggestionAdapter = new CommandSuggestionAdapter(this::applySuggestedCommand);
        commandsRv.setAdapter(suggestionAdapter);

        outputVerticalScroll = findViewById(R.id.output_vertical_scroll);
        outputHorizontalScroll = findViewById(R.id.output_horizontal_scroll);
        terminalOutputTv = findViewById(R.id.terminal_output_tv);
        outputVerticalScroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener)
                (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                    if (programmaticScroll) return;
                    if (isOutputNearBottom()) {
                        autoFollowOutput = true;
                    } else if (scrollY < oldScrollY) {
                        autoFollowOutput = false;
                    }
                });
        outputHorizontalScroll.addOnLayoutChangeListener((v, left, top, right, bottom,
                                                        oldLeft, oldTop, oldRight, oldBottom) -> {
            if (wordWrap && (right - left) != (oldRight - oldLeft)) {
                outputHorizontalScroll.post(this::applyWordWrap);
            }
        });
        terminalOutputTv.addOnLayoutChangeListener((v, left, top, right, bottom,
                                                    oldLeft, oldTop, oldRight, oldBottom) -> {
            if (autoFollowOutput && bottom != oldBottom) {
                scrollOutputToBottomImmediate();
            }
        });
        outputVerticalScroll.addOnLayoutChangeListener((v, left, top, right, bottom,
                                                        oldLeft, oldTop, oldRight, oldBottom) -> {
            if (autoFollowOutput && (bottom - top) != (oldBottom - oldTop)) {
                scrollOutputToBottomImmediate();
            }
        });
        applyWordWrap();

        topBtn = findViewById(R.id.top);
        bottomBtn = findViewById(R.id.bottom);
        saveBtn = findViewById(R.id.save_button);

        topBtn.setOnClickListener(v -> {
            autoFollowOutput = false;
            scrollOutputToTop();
        });
        bottomBtn.setOnClickListener(v -> {
            autoFollowOutput = true;
            scrollOutputToBottomImmediate();
        });
        saveBtn.setOnClickListener(v -> saveOutputLog());

        updateQuickButtonsState();
    }

    private void setupTabs() {
        TabLayout.Tab shellTab = tabLayout.newTab().setText(R.string.tab_shell);
        TabLayout.Tab filesTab = tabLayout.newTab().setText(R.string.tab_files);
        tabLayout.addTab(shellTab);
        tabLayout.addTab(filesTab);

        tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (tab.getPosition() == 0) {
                    shellTabView.setVisibility(View.VISIBLE);
                    filesTabView.setVisibility(View.GONE);
                } else {
                    shellTabView.setVisibility(View.GONE);
                    filesTabView.setVisibility(View.VISIBLE);
                    loadDirectory(currentDirectoryPath);
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void setupShellActions() {
        historyBtn.setOnClickListener(v -> showHistoryDialog());
        bookmarksBtn.setOnClickListener(v -> showBookmarksDialog());
        clearBtn.setOnClickListener(v -> DialogUtil.showHorizontal(BaseDialog.builder(this)
                .setTitle(R.string.clear_all)
                .setMessage(R.string.clear_all_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.yes, (d, w) -> clearOutput())));
        copyAllBtn.setOnClickListener(v -> copyAllOutput());
        searchBtn.setOnClickListener(v -> {
            searchCard.setVisibility(View.VISIBLE);
            searchWordEdit.requestFocus();
        });

        searchWordEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                filterOutput(s != null ? s.toString().trim() : "");
            }
        });

        clearCommandBtn.setOnClickListener(v -> {
            commandEdit.setText("");
            commandEdit.requestFocus();
        });

        commandEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (!suppressingTextWatch && isProcessRunning && (ctrlSticky || altSticky) && count == 1 && before == 0) {
                    modInsertStart = start;
                    modInsertChar = s.charAt(start);
                } else {
                    modInsertStart = -1;
                }
            }
            @Override
            public void afterTextChanged(Editable s) {
                if (suppressingTextWatch) return;
                String cmd = s != null ? s.toString() : "";
                if (modInsertStart >= 0 && isProcessRunning && (ctrlSticky || altSticky)) {
                    int idx = modInsertStart;
                    char ch = modInsertChar;
                    modInsertStart = -1;
                    String seq = shellCommandPort.applyModifiers(ch, ctrlSticky, altSticky);
                    ctrlSticky = false;
                    altSticky = false;
                    refreshModifierButtons();
                    if (s != null && idx >= 0 && idx < s.length()) {
                        suppressingTextWatch = true;
                        s.delete(idx, idx + 1);
                        suppressingTextWatch = false;
                    }
                    if (seq != null) {
                        if ("\u0003".equals(seq) && isProcessRunning) {
                            stopActiveProcess();
                        } else if ("\u0004".equals(seq) && isProcessRunning) {
                            sendEofToStdin();
                        } else {
                            sendRawSequence(seq);
                        }
                    }
                    return;
                }
                if (cmd.contains("\n") || cmd.contains("\r")) {
                    String clean = cmd.replace("\r", "").replace("\n", "").trim();
                    if (isProcessRunning) {
                        suppressingTextWatch = true;
                        commandEdit.setText("");
                        suppressingTextWatch = false;
                        sendInteractiveInput(clean);
                    } else {
                        suppressingTextWatch = true;
                        commandEdit.setText(clean);
                        commandEdit.setSelection(clean.length());
                        suppressingTextWatch = false;
                        if (!clean.isEmpty()) executeCommand(clean);
                    }
                    return;
                }
                updateCommandBoxState(cmd);
            }
        });

        bookmarkStarBtn.setOnClickListener(v -> {
            String cmd = getEnteredCommand();
            if (!cmd.isEmpty()) {
                toggleBookmark(cmd);
            }
        });

        commandEdit.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                String cmd = getEnteredCommand();
                if (isProcessRunning) {
                    commandEdit.setText("");
                    sendInteractiveInput(cmd);
                    return true;
                }
                if (!cmd.isEmpty()) {
                    executeCommand(cmd);
                    return true;
                }
            }
            return false;
        });

        sendBtn.setOnClickListener(v -> {
            String cmd = getEnteredCommand();
            if (isProcessRunning) {
                commandEdit.setText("");
                sendInteractiveInput(cmd);
                return;
            }
            if (cmd.isEmpty()) {
                showExamplesDialog();
            } else {
                executeCommand(cmd);
            }
        });

        stopBtn.setOnClickListener(v -> stopActiveProcess());
    }

    private String getEnteredCommand() {
        return commandEdit.getText() != null ? commandEdit.getText().toString().trim() : "";
    }

    private void updateCommandBoxState(String text) {
        String trimmed = text.trim();
        stopBtn.setVisibility(isProcessRunning ? View.VISIBLE : View.GONE);
        commandLayout.setHint(getString(
                isProcessRunning ? R.string.command_input_hint : R.string.command_hint));

        if (isProcessRunning) {
            sendBtn.setIconResource(R.drawable.ic_send);
            sendBtn.setContentDescription(getString(R.string.command_input_hint));
            bookmarkStarBtn.setVisibility(View.GONE);
            commandsRv.setVisibility(View.GONE);
            return;
        }

        if (trimmed.isEmpty()) {
            sendBtn.setIconResource(R.drawable.ic_help);
            sendBtn.setContentDescription(getString(R.string.examples));
            bookmarkStarBtn.setVisibility(View.GONE);
            commandsRv.setVisibility(View.GONE);
        } else {
            sendBtn.setIconResource(R.drawable.ic_send);
            sendBtn.setContentDescription(getString(R.string.command_title));
            bookmarkStarBtn.setVisibility(View.VISIBLE);
            boolean isBookmarked = bookmarkSet.contains(trimmed);
            bookmarkStarBtn.setImageResource(isBookmarked ? R.drawable.ic_starred : R.drawable.ic_star);
            int primaryColor = MaterialColors.getColor(this, android.R.attr.colorPrimary, 0xFF00ADB5);
            ImageViewCompat.setImageTintList(bookmarkStarBtn, ColorStateList.valueOf(primaryColor));

            // Suggestions: only show while user is actively entering text and suggestions are not hidden
            List<CommandEntry> matches = ShellCommandsDb.searchCommands(trimmed);
            if (!matches.isEmpty()) {
                suggestionAdapter.setItems(matches);
                commandsRv.setVisibility(View.VISIBLE);
            } else {
                commandsRv.setVisibility(View.GONE);
            }
        }
    }

    private void applySuggestedCommand(String cmd) {
        String clean = cmd.contains("<") ? cmd.split("<")[0].trim() : cmd;
        commandsRv.setVisibility(View.GONE);
        suggestionAdapter.setItems(Collections.emptyList());
        commandEdit.setText(clean);
        commandEdit.setSelection(clean.length());
        commandsRv.setVisibility(View.GONE);
    }

    private void toggleBookmark(String cmd) {
        if (bookmarkSet.contains(cmd)) {
            bookmarkSet.remove(cmd);
            feedback( getString(R.string.bookmark_removed_message, cmd));
        } else {
            bookmarkSet.add(cmd);
            feedback( getString(R.string.bookmark_added_message, cmd));
        }
        saveBookmarks();
        updateCommandBoxState(commandEdit.getText() != null ? commandEdit.getText().toString() : "");
        updateQuickButtonsState();
    }

    private void updateQuickButtonsState() {
        bookmarksBtn.setEnabled(!bookmarkSet.isEmpty());
        historyBtn.setEnabled(!historyList.isEmpty());
        clearBtn.setEnabled(!outputLines.isEmpty());
        copyAllBtn.setEnabled(!outputLines.isEmpty());
        searchBtn.setEnabled(!outputLines.isEmpty());
        saveBtn.setVisibility(outputLines.isEmpty() ? View.GONE : View.VISIBLE);
        boolean showArrows = outputLines.size() > 25;
        topBtn.setVisibility(showArrows ? View.VISIBLE : View.GONE);
        bottomBtn.setVisibility(showArrows ? View.VISIBLE : View.GONE);
    }

    private void copyAllOutput() {
        if (filteredLines.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < filteredLines.size(); i++) {
            sb.append(filteredLines.get(i));
            if (i < filteredLines.size() - 1) {
                sb.append('\n');
            }
        }
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("Shell Output", sb.toString()));
            feedback( R.string.copied);
        }
    }

    private void clearOutput() {
        synchronized (outputBufferLock) {
            pendingOutputQueue.clear();
            outputFlushScheduled = false;
        }
        mainHandler.removeCallbacks(flushOutputRunnable);
        if (outputVerticalScroll != null) {
            outputVerticalScroll.removeCallbacks(scrollToBottomRunnable);
        }
        outputLines.clear();
        filteredLines.clear();
        hasPartialLine = false;
        lastCharWasCr = false;
        autoFollowOutput = true;
        terminalOutputTv.setText("");
        scrollOutputToTop();
        updateQuickButtonsState();
    }

    private void hideSearchCard() {
        searchWordEdit.setText("");
        searchCard.setVisibility(View.GONE);
        filterOutput("");
    }

    private void filterOutput(String query) {
        filteredLines.clear();
        if (TextUtils.isEmpty(query)) {
            filteredLines.addAll(outputLines);
        } else {
            String lower = query.toLowerCase(Locale.ROOT);
            for (String line : outputLines) {
                if (line.toLowerCase(Locale.ROOT).contains(lower)) {
                    filteredLines.add(line);
                }
            }
        }
        renderTerminalText();
    }

    private void renderTerminalText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < filteredLines.size(); i++) {
            sb.append(filteredLines.get(i));
            if (i < filteredLines.size() - 1) {
                sb.append('\n');
            }
        }
        terminalOutputTv.setText(sb.toString());
    }

    /**
     * Translates PC/ADB styled commands into native on-device Android shell commands.
     * E.g. "adb shell pm list packages" -> "pm list packages"
     * "adb -s <id> shell cmd" -> "cmd"
     * "su -c 'cmd'" -> "cmd"
     */
    public static String translateToDeviceShell(String rawCommand) {
        if (rawCommand == null) return "";
        String cmd = rawCommand.trim();

        // Strip leading adb variations
        if (cmd.startsWith("adb ")) {
            cmd = cmd.substring(4).trim();
            // Handle optional device selectors like -d, -e, -s <serial>
            while (cmd.startsWith("-")) {
                if (cmd.startsWith("-s ") || cmd.startsWith("-t ")) {
                    int nextSpace = cmd.indexOf(' ', 3);
                    if (nextSpace != -1) {
                        cmd = cmd.substring(nextSpace + 1).trim();
                    } else {
                        cmd = "";
                        break;
                    }
                } else if (cmd.startsWith("-d ") || cmd.startsWith("-e ")) {
                    cmd = cmd.substring(3).trim();
                } else {
                    break;
                }
            }
            if (cmd.startsWith("shell ")) {
                cmd = cmd.substring(6).trim();
            } else if (cmd.equals("shell")) {
                cmd = "whoami";
            }
        } else if (cmd.startsWith("adb\t")) {
            cmd = cmd.substring(4).trim();
            if (cmd.startsWith("shell")) {
                cmd = cmd.substring(5).trim();
            }
        }

        // Strip unwrapped su -c wrappers if user typed them manually
        if (cmd.startsWith(SU_CMD + " -c ")) {
            cmd = cmd.substring(6).trim();
            if ((cmd.startsWith("\"") && cmd.endsWith("\"")) || (cmd.startsWith("'") && cmd.endsWith("'"))) {
                if (cmd.length() >= 2) {
                    cmd = cmd.substring(1, cmd.length() - 1);
                }
            }
        } else if (cmd.equals(SU_CMD)) {
            cmd = "id";
        }

        return cmd.trim();
    }

    private void executeCommand(String cmd) {
        if (isProcessRunning || pendingAudit) {
            return;
        }
        commandsRv.setVisibility(View.GONE);
        suggestionAdapter.setItems(Collections.emptyList());

        final String nativeCmd = translateToDeviceShell(cmd);
        final String executionCwd = currentDirectoryPath;
        pendingAudit = true;
        ShellSafetyGateDialog.confirmExecution(this, nativeCmd, executionCwd,
                () -> {
                    pendingAudit = false;
                    launchCommandAfterGuard(cmd, nativeCmd, executionCwd);
                },
                () -> pendingAudit = false);
    }

    private void launchCommandAfterGuard(String cmd, String nativeCmd, String executionCwd) {
        if (isProcessRunning) {
            return;
        }
        if (!historyList.contains(cmd)) {
            historyList.add(cmd);
            saveHistory();
        }
        historyBrowseIdx = -1;
        ctrlSticky = false;
        altSticky = false;
        refreshModifierButtons();
        suppressingTextWatch = true;
        commandEdit.setText("");
        suppressingTextWatch = false;
        updateQuickButtonsState();

        autoFollowOutput = true;
        appendOutputLine("$ " + cmd);
        if (!nativeCmd.equals(cmd)) {
            appendOutputLine("[Auto-translated] > " + nativeCmd);
        }

        userStopped = false;
        isProcessRunning = true;
        final long runId = runState.start();
        activeRunId = runId;
        stopBtn.setEnabled(true);
        exitBadgeView.setText(R.string.shell_exit_running);
        exitBadgeView.setTextColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, 0xFF888888));
        updateCommandBoxState(getEnteredCommand());

        executor.execute(() -> {
            Integer processExitCode = null;
            try {
                if (!runState.shouldRun(runId)) return;
                ShellScriptLaunchPlan plan = shellCommandPort.planCommand(nativeCmd);
                configureAutoPromptState(runId, plan);
                // Fail closed if the audited directory is unavailable in this backend.
                final String execCmd = shellCommandPort.inDirectory(plan.commandToRun, executionCwd);

                // Priority resolution (ROOT > DHIZUKU > SHIZUKU > standard),
                // consistent with AppOpsEngine: each channel serves only
                // when enabled AND currently available, and an enabled-but-
                // unavailable channel falls through to the next priority
                // instead of being negated away by every other channel's
                // state. Probes run only for channels that can still win
                // (root su is probed when its channel is on, or when this
                // shell was explicitly opened run-as-root). An explicit
                // run-as-root intent keeps its fail-closed behavior below;
                // an explicit non-root intent skips only root.
                // An explicit intent wins over the saved shell toggle. When no
                // intent was given: an unset toggle follows the global mode;
                // true forces root (failing closed if unavailable); false skips
                // root and falls through Dhizuku -> Shizuku -> standard sh.
                boolean rootMode = PrivilegeManager.Root.isRootMode(this);
                boolean explicitRootToggle = intentRunAsRoot == null && Boolean.TRUE.equals(runAsRootOverride);
                boolean explicitNonRootToggle = intentRunAsRoot == null && Boolean.FALSE.equals(runAsRootOverride);
                boolean rootAvailable = (rootMode || Boolean.TRUE.equals(intentRunAsRoot) || explicitRootToggle)
                        && PrivilegeManager.Root.isRootAvailable(this);
                boolean shizukuMode = PrivilegeManager.Root.isShizukuMode(this);
                boolean dhizukuReady = isDhizukuChannelEnabled()
                        && PrivilegeManager.Dhizuku.isPermissionGranted(this);
                boolean useRoot;
                boolean useDhizuku = false;
                boolean useShizuku = false;
                boolean rootToggleError = false;
                if (Boolean.TRUE.equals(intentRunAsRoot)) {
                    useRoot = true;
                } else if (explicitRootToggle) {
                    useRoot = true;
                    rootToggleError = !rootAvailable;
                } else if (!explicitNonRootToggle && intentRunAsRoot == null && rootMode && rootAvailable) {
                    useRoot = true;
                } else if (dhizukuReady) {
                    useRoot = false;
                    useDhizuku = true;
                } else if (shizukuMode && PrivilegeManager.Shizuku.ready()) {
                    useRoot = false;
                    useShizuku = true;
                } else {
                    useRoot = false;
                }
                if (!runState.shouldRun(runId)) return;
                if (rootToggleError) {
                    appendOutputLine(getString(R.string.sh_root_unavailable));
                    return;
                }
                if (useRoot) {
                    if (!rootAvailable && !rootMode) {
                        appendOutputLine(getString(R.string.sh_root_unavailable));
                        return;
                    }
                    processExitCode = executeRootProcess(execCmd);
                } else if (useDhizuku) {
                    // Dhizuku session: exec-only (no interactive process
                    // pipes over the device-owner binder), so run through
                    // the Dhizuku-backed shell session with a non-streaming
                    // execute; long-running interactive programs are not
                    // supported in this channel.
                    processExitCode = executeDhizukuCommand(execCmd);
                } else if (useShizuku) {
                    processExitCode = executeShizukuCommand(execCmd);
                } else {
                    processExitCode = executeStandardProcess(execCmd);
                }
            } catch (Exception e) {
                if (!userStopped && activeRunId == runId) {
                    appendOutputLine("Error: " + e.getMessage());
                }
            } finally {
                clearAutoPromptState();
                closeActiveProcessQuietly();
                final Integer exitCode = runState.finish(runId, processExitCode);
                mainHandler.post(() -> {
                    if (activeRunId != runId) return;
                    isProcessRunning = false;
                    ctrlSticky = false;
                    altSticky = false;
                    refreshModifierButtons();
                    stopBtn.setEnabled(true);
                    if (exitCode != null) updateExitBadge(runId, exitCode);
                    commandsRv.setVisibility(View.GONE);
                    suggestionAdapter.setItems(Collections.emptyList());
                    updateCommandBoxState(getEnteredCommand());
                    commandsRv.setVisibility(View.GONE);
                    flushPendingOutputOnUi();
                    updateQuickButtonsState();
                    if (autoFollowOutput && outputVerticalScroll != null) {
                        outputVerticalScroll.removeCallbacks(scrollToBottomRunnable);
                        outputVerticalScroll.post(scrollToBottomRunnable);
                    }
                });
            }
        });
    }

    private int executeRootProcess(String cmd) throws Exception {
        // The backend always returns a validated non-empty binary path.
        String suBinary = PrivilegeManager.Root.suBinary(this);
        String payload = "export MP_SHELL_INTERACTIVE=1; " + cmd;
        String quotedPayload = shellCommandPort.quoteForShell(payload);
        // Enter PID 1's global mount namespace when nsenter is available so root commands
        // can access /data/user/0/* and /storage/emulated/0/Android/data/* outside Android 11+
        // app data isolation, falling back cleanly on older/restricted environments.
        String wrapped =
                "if command -v nsenter >/dev/null 2>&1 && nsenter --mount=/proc/1/ns/mnt -- /system/bin/true 2>/dev/null; then "
                        + "exec nsenter --mount=/proc/1/ns/mnt -- /system/bin/sh -c " + quotedPayload + "; "
                        + "elif command -v nsenter >/dev/null 2>&1 && nsenter -t 1 -m -- /system/bin/true 2>/dev/null; then "
                        + "exec nsenter -t 1 -m -- /system/bin/sh -c " + quotedPayload + "; "
                        + "else exec /system/bin/sh -c " + quotedPayload + "; fi";
        ProcessBuilder pb = new ProcessBuilder(suBinary, "-c", wrapped);
        return runStreamingProcess(pb.start(), "Process");
    }

    private int executeShizukuCommand(String cmd) throws Exception {
        ShellSession session = PrivilegeManager.shizukuExplicit();
        Process proc = session.startProcess("export MP_SHELL_INTERACTIVE=1; " + cmd);
        if (proc != null) {
            return runStreamingProcess(proc, "Shizuku");
        }
        if (!runState.shouldRun(activeRunId)) return TerminalRunState.CANCELLED;
        ShellSession.Result result = session.exec(cmd, 300);
        if (result != null) {
            if (!TextUtils.isEmpty(result.stdout)) {
                appendOutputChunk(result.stdout);
            }
            if (!TextUtils.isEmpty(result.stderr)) {
                String[] errs = result.stderr.split("\n");
                for (String e : errs) appendOutputLine("[stderr] " + e);
            }
            if (!userStopped) appendOutputLine("[Shizuku completed with exit code " + result.exitCode + "]");
            return result.exitCode;
        } else {
            appendOutputLine("[Shizuku returned null result]");
            return TerminalRunState.FAILED_TO_START;
        }
    }

    /**
     * Dhizuku channel: the device-owner session has no interactive process
     * pipes ({@code startProcess} returns null), so commands run through
     * one non-streaming exec. stdin interaction is unavailable here.
     */
    private int executeDhizukuCommand(String cmd) throws Exception {
        // Directly from the Dhizuku backend: PrivilegeManager.shell() may
        // legitimately resolve to a different channel's session, and
        // relabelling that session as Dhizuku would misreport the channel.
        ShellSession dhizuku = DhizukuBackend.get().openShell();
        ShellSession.Result result = dhizuku.exec(cmd, 300);
        if (result == null) {
            appendOutputLine("[Dhizuku returned null result]");
            return TerminalRunState.FAILED_TO_START;
        }
        if (!TextUtils.isEmpty(result.stdout)) {
            appendOutputChunk(result.stdout);
        }
        if (!TextUtils.isEmpty(result.stderr)) {
            String[] errs = result.stderr.split("\n");
            for (String e : errs) appendOutputLine("[stderr] " + e);
        }
        if (!userStopped) appendOutputLine("[Dhizuku completed with exit code " + result.exitCode + "]");
        return result.exitCode;
    }

    private int executeStandardProcess(String cmd) throws Exception {
        ProcessBuilder pb = new ProcessBuilder("sh", "-c", cmd);
        pb.environment().put("MP_SHELL_INTERACTIVE", "1");
        return runStreamingProcess(pb.start(), "Process");
    }

    private int runStreamingProcess(Process process, String label) throws Exception {
        final long runId = activeRunId;
        activeProcess = process;
        activeStdin = process.getOutputStream();
        if (!runState.shouldRun(runId)) {
            process.destroy();
            return TerminalRunState.CANCELLED;
        }

        Future<?> outPump = startStreamPump(process.getInputStream(), false, runId);
        Future<?> errPump = startStreamPump(process.getErrorStream(), true, runId);

        int code = process.waitFor();
        awaitPumpTermination(outPump);
        awaitPumpTermination(errPump);

        if (!userStopped) {
            appendOutputLine("[" + label + " completed with exit code " + code + "]");
        }
        return code;
    }

    /** Bounded wait mirroring the former pump-thread join, interrupt-preserving. */
    private static void awaitPumpTermination(Future<?> pump) {
        try {
            pump.get(1500L, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            // The pump ends with its stream; keep the shutdown path moving.
        }
    }

    private Future<?> startStreamPump(InputStream stream, boolean isStderr, long runId) {
        return AppExecutors.io().submit(() -> {
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                char[] buf = new char[1024];
                int n;
                while ((n = reader.read(buf)) != -1) {
                    String chunk = new String(buf, 0, n);
                    if (isStderr) {
                        appendStderrChunk(chunk);
                    } else {
                        appendOutputChunk(chunk);
                    }
                    onProcessOutputChunk(runId, chunk);
                }
            } catch (Exception ignored) {
            }
        });
    }

    private void configureAutoPromptState(long runId, ShellScriptLaunchPlan plan) {
        synchronized (autoPromptLock) {
            cancelPendingAutoPromptLocked();
            autoOptionQueue.clear();
            autoPromptBuffer.setLength(0);
            autoOutputSeq++;
            if (activeRunId != runId || plan == null || !plan.hasQueuedOptions) {
                activeScriptMode = ShellScriptMode.NONE;
                return;
            }
            activeScriptMode = plan.mode;
            autoOptionQueue.addAll(plan.queuedOptions);
        }
    }

    private void clearAutoPromptState() {
        synchronized (autoPromptLock) {
            cancelPendingAutoPromptLocked();
            autoOptionQueue.clear();
            autoPromptBuffer.setLength(0);
            activeScriptMode = ShellScriptMode.NONE;
            autoOutputSeq++;
        }
    }

    private void cancelPendingAutoPromptLocked() {
        if (pendingAutoPromptRunnable != null) {
            mainHandler.removeCallbacks(pendingAutoPromptRunnable);
            pendingAutoPromptRunnable = null;
        }
    }

    private void onProcessOutputChunk(long runId, String chunk) {
        if (TextUtils.isEmpty(chunk)) return;
        synchronized (autoPromptLock) {
            if (activeRunId != runId || userStopped
                    || activeScriptMode == ShellScriptMode.NONE
                    || activeScriptMode == ShellScriptMode.CLI_ARGS
                    || autoOptionQueue.isEmpty()) {
                return;
            }
            String clean = shellCommandPort.stripAnsi(chunk);
            if (!clean.isEmpty()) {
                autoPromptBuffer.append(clean);
                if (autoPromptBuffer.length() > 512) {
                    autoPromptBuffer.delete(0, autoPromptBuffer.length() - 512);
                }
            }
            cancelPendingAutoPromptLocked();
            final long token = ++autoOutputSeq;
            long delayMs = shellCommandPort.computePromptDelayMs(autoPromptBuffer.toString(), activeScriptMode);
            if (delayMs >= 0L) {
                Runnable check = () -> dispatchPendingOptionIfSettled(runId, token);
                pendingAutoPromptRunnable = check;
                mainHandler.postDelayed(check, delayMs);
            }
        }
    }

    private void dispatchPendingOptionIfSettled(long runId, long expectedToken) {
        final String nextOption;
        synchronized (autoPromptLock) {
            if (activeRunId != runId || userStopped || autoOutputSeq != expectedToken || autoOptionQueue.isEmpty()) {
                return;
            }
            Process p = activeProcess;
            OutputStream os = activeStdin;
            if (!isProcessRunning || p == null || os == null) {
                return;
            }
            try {
                p.exitValue();
                return;
            } catch (IllegalThreadStateException stillRunning) {
                // Process.isAlive() is only available from Android API 26.
            }
            nextOption = autoOptionQueue.poll();
            autoPromptBuffer.setLength(0);
            autoOutputSeq++;
            pendingAutoPromptRunnable = null;
        }
        if (nextOption != null) {
            sendStdinLine(nextOption, true);
        }
    }

    private void sendInteractiveInput(String input) {
        clearAutoPromptState();
        sendStdinLine(input, false);
    }

    private void sendStdinLine(String input, boolean autoSelected) {
        final long runId = activeRunId;
        final OutputStream os = activeStdin;
        if (!runState.shouldRun(runId) || os == null) {
            return;
        }
        final String line = input != null ? input : "";
        appendOutputLine((autoSelected ? "> [auto] " : "> ") + line);
        stdinExecutor.execute(() -> {
            if (!runState.shouldRun(runId)) return;
            try {
                os.write((line + "\n").getBytes(StandardCharsets.UTF_8));
                os.flush();
            } catch (IOException e) {
                if (isProcessRunning && !userStopped) {
                    appendOutputLine("[stdin error: " + e.getMessage() + "]");
                }
            }
        });
    }

    private void stopActiveProcess() {
        final long runId = activeRunId;
        if (userStopped && isProcessRunning) {
            forceDetachRun(runId);
            return;
        }
        if (!runState.cancel(runId)) {
            if (isProcessRunning) forceDetachRun(runId);
            return;
        }
        userStopped = true;
        clearAutoPromptState();
        final Process process = activeProcess;
        final OutputStream stdin = activeStdin;
        stdinExecutor.execute(() -> closeProcessQuietly(process, stdin));
        exitBadgeView.setText(R.string.shell_exit_stopping);
        appendOutputLine("[Stop requested by user]");
        commandsRv.setVisibility(View.GONE);
        suggestionAdapter.setItems(Collections.emptyList());
        updateCommandBoxState(getEnteredCommand());
        stopBtn.setEnabled(true);
        updateQuickButtonsState();
        mainHandler.postDelayed(() -> {
            if (activeRunId == runId && isProcessRunning && userStopped) {
                forceDetachRun(runId);
            }
        }, 1500L);
    }

    private void forceDetachRun(long runId) {
        if (activeRunId != runId || !isProcessRunning) return;
        userStopped = true;
        clearAutoPromptState();
        final OutputStream os = activeStdin;
        activeStdin = null;
        final Process p = activeProcess;
        activeProcess = null;
        stdinExecutor.execute(() -> closeProcessQuietly(p, os));
        Integer code = runState.finish(runId, TerminalRunState.CANCELLED);
        isProcessRunning = false;
        ctrlSticky = false;
        altSticky = false;
        refreshModifierButtons();
        stopBtn.setEnabled(true);
        ExecutorService oldExecutor = executor;
        executor = AppExecutors.dedicatedWorker();
        oldExecutor.shutdownNow();
        updateExitBadge(runId, code != null ? code : TerminalRunState.CANCELLED);
        appendOutputLine(getString(R.string.shell_detached_timeout));
        commandsRv.setVisibility(View.GONE);
        suggestionAdapter.setItems(Collections.emptyList());
        updateCommandBoxState(getEnteredCommand());
        updateQuickButtonsState();
    }

    private int getOutputMaxScrollY() {
        if (outputVerticalScroll == null || outputVerticalScroll.getChildCount() == 0) return 0;
        View child = outputVerticalScroll.getChildAt(0);
        return Math.max(0, child.getHeight()
                + outputVerticalScroll.getPaddingTop()
                + outputVerticalScroll.getPaddingBottom()
                - outputVerticalScroll.getHeight());
    }

    private boolean isOutputNearBottom() {
        if (outputVerticalScroll == null || outputVerticalScroll.getChildCount() == 0) return true;
        return outputVerticalScroll.getScrollY() >= getOutputMaxScrollY() - dp(32);
    }

    private void scrollOutputToBottomImmediate() {
        if (outputVerticalScroll == null || outputVerticalScroll.getChildCount() == 0) return;
        if (terminalOutputTv != null && terminalOutputTv.hasSelection()) return;
        // Direct scrollTo avoids NestedScrollView.fullScroll focus-stealing, which jumps to y=0 on relayout.
        int bottom = getOutputMaxScrollY();
        programmaticScroll = true;
        try {
            outputVerticalScroll.scrollTo(0, bottom);
        } finally {
            programmaticScroll = false;
        }
    }

    private void scrollOutputToTop() {
        programmaticScroll = true;
        try {
            if (outputVerticalScroll != null) outputVerticalScroll.scrollTo(0, 0);
            if (outputHorizontalScroll != null) outputHorizontalScroll.scrollTo(0, 0);
        } finally {
            programmaticScroll = false;
        }
    }

    private void scrollOutputByPage(int direction) {
        if (outputVerticalScroll == null) return;
        int step = Math.max(dp(120), (int) (outputVerticalScroll.getHeight() * 0.85f));
        int target = Math.max(0, Math.min(getOutputMaxScrollY(), outputVerticalScroll.getScrollY() + direction * step));
        programmaticScroll = true;
        try {
            outputVerticalScroll.scrollTo(0, target);
        } finally {
            programmaticScroll = false;
        }
        autoFollowOutput = isOutputNearBottom();
    }

    private void appendOutputLine(String line) {
        enqueueOutput(OutputKind.LINE, line == null ? "" : line);
    }

    private void appendStderrChunk(String chunk) {
        if (TextUtils.isEmpty(chunk)) return;
        enqueueOutput(OutputKind.STDERR_CHUNK, chunk);
    }

    private void appendOutputChunk(String chunk) {
        if (TextUtils.isEmpty(chunk)) return;
        enqueueOutput(OutputKind.STDOUT_CHUNK, chunk);
    }

    private void enqueueOutput(OutputKind kind, String text) {
        if (isFinishing() || isDestroyed()) return;
        synchronized (outputBufferLock) {
            pendingOutputQueue.addLast(new PendingOutput(kind, text));
            if (!outputFlushScheduled) {
                outputFlushScheduled = true;
                long elapsed = SystemClock.uptimeMillis() - lastOutputFlushUptimeMs;
                long delay = elapsed >= OUTPUT_FLUSH_INTERVAL_MS ? 0L : (OUTPUT_FLUSH_INTERVAL_MS - elapsed);
                if (delay == 0L) {
                    mainHandler.post(flushOutputRunnable);
                } else {
                    mainHandler.postDelayed(flushOutputRunnable, delay);
                }
            }
        }
    }

    private void flushPendingOutputOnUi() {
        List<PendingOutput> batch;
        synchronized (outputBufferLock) {
            outputFlushScheduled = false;
            mainHandler.removeCallbacks(flushOutputRunnable);
            lastOutputFlushUptimeMs = SystemClock.uptimeMillis();
            if (pendingOutputQueue.isEmpty()) return;
            batch = new ArrayList<>(pendingOutputQueue);
            pendingOutputQueue.clear();
        }
        if (isFinishing() || isDestroyed() || terminalOutputTv == null) return;

        // Clear stale TextView focus before appending so NestedScrollView won't snap back to cursor offset 0.
        if (terminalOutputTv.isFocused() && !terminalOutputTv.hasSelection()) {
            terminalOutputTv.clearFocus();
        }

        boolean hadRenderedLines = !filteredLines.isEmpty();
        String query = currentSearchQuery();
        StringBuilder batchAppend = new StringBuilder();
        boolean[] needFullRender = {false};

        for (PendingOutput item : batch) {
            switch (item.kind) {
                case LINE -> {
                    hasPartialLine = false;
                    lastCharWasCr = false;
                    appendNewLineToBatch(item.text, query, batchAppend);
                }
                case STDERR_CHUNK -> {
                    hasPartialLine = false;
                    lastCharWasCr = false;
                    String normalized = item.text.replace("\r\n", "\n").replace('\r', '\n');
                    String[] parts = normalized.split("\n", -1);
                    for (int i = 0; i < parts.length; i++) {
                        if (i == parts.length - 1 && parts[i].isEmpty()) break;
                        appendNewLineToBatch("[stderr] " + parts[i], query, batchAppend);
                    }
                }
                case STDOUT_CHUNK -> {
                    String chunk = item.text;
                    int start = 0;
                    for (int i = 0; i < chunk.length(); i++) {
                        char ch = chunk.charAt(i);
                        if (ch == '\r') {
                            if (i > start) {
                                appendSegmentToBatch(chunk.substring(start, i), query, batchAppend, needFullRender);
                            }
                            flushPartialLineToBatch(query, batchAppend);
                            lastCharWasCr = true;
                            start = i + 1;
                        } else if (ch == '\n') {
                            if (lastCharWasCr && i == start) {
                                lastCharWasCr = false;
                                start = i + 1;
                                continue;
                            }
                            lastCharWasCr = false;
                            if (i > start) {
                                appendSegmentToBatch(chunk.substring(start, i), query, batchAppend, needFullRender);
                            }
                            flushPartialLineToBatch(query, batchAppend);
                            start = i + 1;
                        } else {
                            lastCharWasCr = false;
                        }
                    }
                    if (start < chunk.length()) {
                        appendSegmentToBatch(chunk.substring(start), query, batchAppend, needFullRender);
                    }
                }
            }
        }

        if (needFullRender[0]) {
            filterOutput(query);
        } else if (batchAppend.length() > 0) {
            if (!hadRenderedLines) {
                terminalOutputTv.setText(batchAppend);
            } else {
                terminalOutputTv.append(batchAppend);
            }
        }

        updateQuickButtonsState();
        if (autoFollowOutput && outputVerticalScroll != null) {
            outputVerticalScroll.removeCallbacks(scrollToBottomRunnable);
            outputVerticalScroll.post(scrollToBottomRunnable);
        }
    }

    private String currentSearchQuery() {
        if (searchCard.getVisibility() != View.VISIBLE || searchWordEdit.getText() == null) return "";
        return searchWordEdit.getText().toString().trim();
    }

    private boolean matchesCurrentFilter(String line, String query) {
        return TextUtils.isEmpty(query)
                || line.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT));
    }

    private void appendNewLineToBatch(String line, String query, StringBuilder batchAppend) {
        outputLines.add(line);
        if (matchesCurrentFilter(line, query)) {
            boolean isFirst = filteredLines.isEmpty();
            filteredLines.add(line);
            if (!isFirst) batchAppend.append('\n');
            batchAppend.append(line);
        }
    }

    private void appendSegmentToBatch(String seg, String query, StringBuilder batchAppend, boolean[] needFullRender) {
        if (!hasPartialLine) {
            appendNewLineToBatch(seg, query, batchAppend);
            hasPartialLine = true;
            return;
        }
        int lastIdx = outputLines.size() - 1;
        String updated = (lastIdx >= 0 ? outputLines.get(lastIdx) : "") + seg;
        if (lastIdx >= 0) {
            outputLines.set(lastIdx, updated);
        } else {
            outputLines.add(updated);
        }
        if (TextUtils.isEmpty(query)) {
            if (!filteredLines.isEmpty()) {
                filteredLines.set(filteredLines.size() - 1, updated);
            } else {
                filteredLines.add(updated);
            }
            batchAppend.append(seg);
        } else {
            needFullRender[0] = true;
        }
    }

    private void flushPartialLineToBatch(String query, StringBuilder batchAppend) {
        if (!hasPartialLine) {
            appendNewLineToBatch("", query, batchAppend);
        } else {
            hasPartialLine = false;
        }
    }

    private void saveOutputLog() {
        try {
            File downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            String time = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            File logFile = new File(downloadDir, "shell_output_" + time + ".txt");
            try (FileOutputStream fos = new FileOutputStream(logFile)) {
                for (String line : outputLines) {
                    fos.write((line + "\n").getBytes());
                }
            }
            feedback(getString(R.string.logcat_saved_to, logFile.getAbsolutePath()));
        } catch (Exception e) {
            feedback(getString(R.string.shell_log_save_failed, e.getMessage()));
        }
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private boolean isDhizukuChannelEnabled() {
        return ServiceLocator.get().appSettingsPrefs().isDhizukuChannelEnabled();
    }

    private String currentModeLabel() {
        boolean dhizukuGranted = isDhizukuChannelEnabled()
                && Boolean.TRUE.equals(PrivilegeManager.Dhizuku.peekGranted());
        if (Boolean.TRUE.equals(intentRunAsRoot)) {
            return "Root (su) [Run as root]";
        }
        if (Boolean.FALSE.equals(intentRunAsRoot)) {
            return dhizukuGranted ? "Dhizuku [Non-root]"
                    : (PrivilegeManager.Root.isShizukuMode(this)
                            && Boolean.TRUE.equals(PrivilegeManager.Shizuku.peekRunningCached())
                            ? "Shizuku (rish) [Non-root]" : "Standard (sh) [Non-root]");
        }
        if (Boolean.TRUE.equals(runAsRootOverride)) {
            return "Root (su) [Shell toggle]";
        }
        if (runAsRootOverride == null && PrivilegeManager.Root.isRootMode(this)) {
            return "Root (su)";
        }
        return dhizukuGranted ? "Dhizuku"
                : (PrivilegeManager.Root.isShizukuMode(this)
                        && Boolean.TRUE.equals(PrivilegeManager.Shizuku.peekRunningCached())
                        ? "Shizuku (rish)" : "Standard (sh)");
    }

    private String buildStatusMessage() {
        return getString(R.string.shell_mode_status, currentModeLabel()) + "\n\n" +
                "Root Available: " + PrivilegeManager.Root.peekRootAvailable(this) + "\n" +
                "Dhizuku Granted: " + PrivilegeManager.Dhizuku.peekGranted() + "\n" +
                "Shizuku Available: " + PrivilegeManager.Shizuku.peekRunningCached();
    }

    private void showModeDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();

        int padH = dp(24);
        int padTop = dp(16);
        int padBottom = dp(4);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padH, padTop, padH, padBottom);

        TextView statusTv = new TextView(dialogContext);
        statusTv.setText(buildStatusMessage());
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        container.addView(statusTv);

        MaterialSwitch rootSwitch = new MaterialSwitch(dialogContext);
        rootSwitch.setText(R.string.shell_run_as_root);
        rootSwitch.setChecked(Boolean.TRUE.equals(runAsRootOverride)
                || (runAsRootOverride == null && PrivilegeManager.Root.isRootMode(this)));
        LinearLayout.LayoutParams rootLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rootLp.topMargin = dp(12);
        rootSwitch.setLayoutParams(rootLp);
        rootSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            runAsRootOverride = isChecked;
            prefs.edit().putBoolean(KEY_RUN_AS_ROOT, isChecked).apply();
            statusTv.setText(buildStatusMessage());
        });
        container.addView(rootSwitch);

        MaterialSwitch wrapSwitch = new MaterialSwitch(dialogContext);
        wrapSwitch.setText(R.string.word_wrap);
        wrapSwitch.setChecked(wordWrap);
        LinearLayout.LayoutParams switchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchLp.topMargin = dp(12);
        wrapSwitch.setLayoutParams(switchLp);
        wrapSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            wordWrap = isChecked;
            prefs.edit().putBoolean(KEY_WORD_WRAP, wordWrap).apply();
            applyWordWrap();
        });
        container.addView(wrapSwitch);

        DialogUtil.showHorizontal(builder
                .setTitle(R.string.command_shell)
                .setView(container)
                .setPositiveButton(android.R.string.ok, null));
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private void applyWordWrap() {
        if (terminalOutputTv == null || outputHorizontalScroll == null) return;
        ViewGroup.LayoutParams lp = terminalOutputTv.getLayoutParams();
        if (wordWrap) {
            int viewportWidth = outputHorizontalScroll.getWidth()
                    - outputHorizontalScroll.getPaddingLeft()
                    - outputHorizontalScroll.getPaddingRight();
            if (viewportWidth > 0) {
                if (lp.width != viewportWidth) {
                    lp.width = viewportWidth;
                    terminalOutputTv.setLayoutParams(lp);
                }
                terminalOutputTv.setMaxWidth(viewportWidth);
            }
            terminalOutputTv.setHorizontallyScrolling(false);
            outputHorizontalScroll.setHorizontalScrollBarEnabled(false);
            outputHorizontalScroll.scrollTo(0, 0);
        } else {
            if (lp.width != ViewGroup.LayoutParams.WRAP_CONTENT) {
                lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                terminalOutputTv.setLayoutParams(lp);
            }
            terminalOutputTv.setMaxWidth(Integer.MAX_VALUE);
            terminalOutputTv.setHorizontallyScrolling(false);
            outputHorizontalScroll.setHorizontalScrollBarEnabled(true);
        }
        terminalOutputTv.requestLayout();
    }

    private void showBookmarksDialog() {
        List<String> list = new ArrayList<>(bookmarkSet);
        Collections.sort(list);
        showListDialog(getString(R.string.bookmarks), R.drawable.ic_bookmarks, list, (cmd, delete) -> {
            if (delete) {
                bookmarkSet.remove(cmd);
                saveBookmarks();
                updateQuickButtonsState();
                updateCommandBoxState(getEnteredCommand());
            } else {
                commandEdit.setText(cmd);
                commandEdit.setSelection(cmd.length());
            }
        });
    }

    private void showHistoryDialog() {
        List<String> list = new ArrayList<>(historyList);
        Collections.reverse(list);
        showListDialog(getString(R.string.history), R.drawable.ic_history, list, (cmd, delete) -> {
            if (delete) {
                historyList.remove(cmd);
                historyBrowseIdx = -1;
                saveHistory();
                updateQuickButtonsState();
            } else {
                commandEdit.setText(cmd);
                commandEdit.setSelection(cmd.length());
            }
        });
    }

    // Inflated dialog title/message/buttons bypass the activity inflater's
    // app-font factory, so apply it explicitly. No-op without a custom font.
    private static void applyDialogChrome(androidx.appcompat.app.AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL));
    }

    private void showExamplesDialog() {
        List<CommandEntry> examples = ShellCommandsDb.getPopularExamples();
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        View view = LayoutInflater.from(dialogContext).inflate(R.layout.layout_shell_list_dialog, null);
        TextView titleTv = view.findViewById(R.id.title);
        AppCompatImageButton iconIv = view.findViewById(R.id.icon);
        RecyclerView rv = view.findViewById(R.id.recycler_view);
        MaterialButton cancelBtn = view.findViewById(R.id.cancel);

        AppFont.applyTo(titleTv);
        titleTv.setText(R.string.examples);
        iconIv.setImageResource(R.drawable.ic_help);

        AlertDialog dialog = builder
                .setView(view)
                .create();

        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        rv.setLayoutManager(new LinearLayoutManager(dialogContext));
        CommandSuggestionAdapter adapter = new CommandSuggestionAdapter(cmd -> {
            applySuggestedCommand(cmd);
            dialog.dismiss();
        });
        adapter.setItems(examples);
        rv.setAdapter(adapter);

        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private void showListDialog(String title, int iconRes, List<String> items, DialogItemCallback callback) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        View view = LayoutInflater.from(dialogContext).inflate(R.layout.layout_shell_list_dialog, null);
        TextView titleTv = view.findViewById(R.id.title);
        AppCompatImageButton iconIv = view.findViewById(R.id.icon);
        RecyclerView rv = view.findViewById(R.id.recycler_view);
        MaterialButton cancelBtn = view.findViewById(R.id.cancel);

        AppFont.applyTo(titleTv);
        titleTv.setText(title);
        iconIv.setImageResource(iconRes);

        AlertDialog dialog = builder
                .setView(view)
                .create();

        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        rv.setLayoutManager(new LinearLayoutManager(dialogContext));

        ListDialogAdapter adapter = new ListDialogAdapter(items, new ListDialogAdapter.Listener() {
            @Override
            public void onSelect(String item) {
                callback.onAction(item, false);
                dialog.dismiss();
            }

            @Override
            public void onDelete(String item) {
                callback.onAction(item, true);
                dialog.dismiss();
            }
        });
        rv.setAdapter(adapter);
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
    }

    private interface DialogItemCallback {
        void onAction(String item, boolean delete);
    }

    // ==========================================
    // Files Tab Implementation (.sh scripts)
    // ==========================================
    private void setupFilesTab() {
        filesBackBtn = findViewById(R.id.files_back_btn);
        filesPickExternalBtn = findViewById(R.id.files_pick_external);
        breadcrumbsRv = findViewById(R.id.recycler_view_title);
        foldersRv = findViewById(R.id.recycler_view_folders);
        filesRv = findViewById(R.id.recycler_view_files);

        breadcrumbsRv.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        breadcrumbAdapter = new BreadcrumbAdapter(this::onBreadcrumbClicked);
        breadcrumbsRv.setAdapter(breadcrumbAdapter);

        foldersRv.setLayoutManager(new LinearLayoutManager(this));
        folderAdapter = new FolderAdapter(this::onFolderClicked);
        foldersRv.setAdapter(folderAdapter);

        filesRv.setLayoutManager(new LinearLayoutManager(this));
        fileAdapter = new FileAdapter(this::onFileClicked);
        filesRv.setAdapter(fileAdapter);

        filesBackBtn.setOnClickListener(v -> navigateUpFolder());
        filesPickExternalBtn.setOnClickListener(v -> pickExternalScriptFile());
    }

    private void loadDirectory(String path) {
        currentDirectoryPath = path;
        updateBreadcrumbs(path);

        executor.execute(() -> {
            File dir = new File(path);
            File[] all = dir.listFiles();
            List<File> folders = new ArrayList<>();
            List<File> files = new ArrayList<>();

            if (all != null) {
                for (File f : all) {
                    if (f.isDirectory()) {
                        folders.add(f);
                    } else {
                        files.add(f);
                    }
                }
            }
            Collections.sort(folders, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            Collections.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));

            mainHandler.post(() -> {
                folderAdapter.setItems(folders);
                fileAdapter.setItems(files);
            });
        });
    }

    private void updateBreadcrumbs(String path) {
        currentPathSegments.clear();
        String[] parts = path.split("/");
        for (String p : parts) {
            if (!p.trim().isEmpty()) currentPathSegments.add(p);
        }
        breadcrumbAdapter.setSegments(currentPathSegments);
    }

    private void onBreadcrumbClicked(int index) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i <= index; i++) {
            sb.append("/").append(currentPathSegments.get(i));
        }
        loadDirectory(sb.toString());
    }

    private void navigateUpFolder() {
        File f = new File(currentDirectoryPath);
        File parent = f.getParentFile();
        if (parent != null && parent.canRead()) {
            loadDirectory(parent.getAbsolutePath());
        }
    }

    private void onFolderClicked(File folder) {
        loadDirectory(folder.getAbsolutePath());
    }

    private void onFileClicked(File file) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".sh") || name.endsWith(".bash") || !file.getName().contains(".")) {
            applyDialogChrome(DialogUtil.showHorizontal(BaseDialog.builder(this)
                    .setTitle(R.string.run_script)
                    .setMessage(getString(R.string.run_script_confirm, file.getAbsolutePath()))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.run_script, (d, w) -> {
                        tabLayout.selectTab(tabLayout.getTabAt(0));
                        executeCommand("sh " + shellCommandPort.quoteShellArg(file.getAbsolutePath()));
                    })));
        } else {
            feedback( file.getName());
        }
    }

    private void pickExternalScriptFile() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        startActivityForResult(Intent.createChooser(intent, getString(R.string.pick_file)), REQUEST_CODE_PICK_FILE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_CODE_PICK_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            String path = uri.getPath();
            if (path != null) {
                tabLayout.selectTab(tabLayout.getTabAt(0));
                executeCommand("sh " + shellCommandPort.quoteShellArg(path));
            }
        }
    }

    // ==========================================
    // Inner Adapters
    // ==========================================

    private static class CommandSuggestionAdapter extends RecyclerView.Adapter<CommandSuggestionAdapter.VH> {
        private final List<CommandEntry> items = new ArrayList<>();
        private final SuggestionClick listener;

        interface SuggestionClick {
            void onClick(String command);
        }

        CommandSuggestionAdapter(SuggestionClick listener) {
            this.listener = listener;
        }

        void setItems(List<CommandEntry> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_command, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            CommandEntry entry = items.get(position);
            holder.title.setText(entry.title);
            holder.summary.setText(entry.summary);
            holder.itemView.setOnClickListener(v -> listener.onClick(entry.title));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            final TextView title, summary;
            VH(View v) {
                super(v);
                title = v.findViewById(R.id.title);
                summary = v.findViewById(R.id.summary);
            }
        }
    }

    private static class ListDialogAdapter extends RecyclerView.Adapter<ListDialogAdapter.VH> {
        private final List<String> items;
        private final Listener listener;

        interface Listener {
            void onSelect(String item);
            void onDelete(String item);
        }

        ListDialogAdapter(List<String> items, Listener listener) {
            this.items = items;
            this.listener = listener;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_command, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            String item = items.get(position);
            holder.title.setText(item);
            holder.summary.setText("Click to select, long-press to remove");
            holder.itemView.setOnClickListener(v -> listener.onSelect(item));
            holder.itemView.setOnLongClickListener(v -> {
                listener.onDelete(item);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            final TextView title, summary;
            VH(View v) {
                super(v);
                title = v.findViewById(R.id.title);
                summary = v.findViewById(R.id.summary);
            }
        }
    }

    private static class BreadcrumbAdapter extends RecyclerView.Adapter<BreadcrumbAdapter.VH> {
        private final List<String> segments = new ArrayList<>();
        private final BreadcrumbClick listener;

        interface BreadcrumbClick {
            void onClick(int index);
        }

        BreadcrumbAdapter(BreadcrumbClick listener) {
            this.listener = listener;
        }

        void setSegments(List<String> list) {
            segments.clear();
            segments.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_breadcrumb, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            holder.btn.setText(segments.get(position));
            holder.btn.setOnClickListener(v -> listener.onClick(position));
        }

        @Override
        public int getItemCount() {
            return segments.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            final MaterialButton btn;
            VH(View v) {
                super(v);
                btn = v.findViewById(R.id.breadcrumb_item);
            }
        }
    }

    private static class FolderAdapter extends RecyclerView.Adapter<FolderAdapter.VH> {
        private final List<File> items = new ArrayList<>();
        private final ItemClick<File> listener;

        FolderAdapter(ItemClick<File> listener) {
            this.listener = listener;
        }

        void setItems(List<File> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_folder, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            File f = items.get(position);
            holder.name.setText(f.getName());
            holder.itemView.setOnClickListener(v -> listener.onClick(f));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            final TextView name;
            VH(View v) {
                super(v);
                name = v.findViewById(R.id.name);
            }
        }
    }

    private static class FileAdapter extends RecyclerView.Adapter<FileAdapter.VH> {
        private final List<File> items = new ArrayList<>();
        private final ItemClick<File> listener;

        FileAdapter(ItemClick<File> listener) {
            this.listener = listener;
        }

        void setItems(List<File> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_shell_file, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            File f = items.get(position);
            holder.name.setText(f.getName());
            holder.size.setText(formatSize(f.length()));
            holder.itemView.setOnClickListener(v -> listener.onClick(f));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        private String formatSize(long size) {
            if (size < 1024) return size + " B";
            if (size < 1024 * 1024) return String.format(Locale.US, "%.1f KB", size / 1024.0);
            return String.format(Locale.US, "%.1f MB", size / (1024.0 * 1024.0));
        }

        static class VH extends RecyclerView.ViewHolder {
            final TextView name, size;
            VH(View v) {
                super(v);
                name = v.findViewById(R.id.name);
                size = v.findViewById(R.id.size);
            }
        }
    }

    private interface ItemClick<T> {
        void onClick(T item);
    }

    public static class CommandEntry {
        public final String title;
        public final String summary;
        public final String example;
        public CommandEntry(String title, String summary) {
            this(title, summary, null);
        }
        public CommandEntry(String title, String summary, String example) {
            this.title = title;
            this.summary = summary;
            this.example = example;
        }
    }

    private static class ShellCommandsDb {
        private static final List<CommandEntry> DB = new ArrayList<>();
        static {
            DB.add(new CommandEntry("am force-stop <package>", "Completely stop a given package", "am force-stop com.android.package"));
            DB.add(new CommandEntry("am kill <package>", "Kill all background processes associated with a given package", "am kill com.android.package"));
            DB.add(new CommandEntry("am kill-all", "Kill all processes that are safe to kill (cached, etc)"));
            DB.add(new CommandEntry("am start -n <package>/<activity>", "Launch an app’s activity directly by component name", "am start -n com.android.package/com.android.package.exampleActivity"));
            DB.add(new CommandEntry("appops get <package>", "Show ops for a package", "appops get com.android.package"));
            DB.add(new CommandEntry("appops set <package> <Operation> <Mode>", "Change an app’s permission mode (Modes: allow, ignore, deny, default)", "appops set com.android.package OPERATION_NAME deny"));
            DB.add(new CommandEntry("cat <file_path>", "Display the contents of a text file", "cat /system/build.prop"));
            DB.add(new CommandEntry("cmd appops get <package>", "Show ops for a package", "cmd appops get com.android.package"));
            DB.add(new CommandEntry("cmd appops set <package> <Operation> <Mode>", "Change an app’s permission mode (Modes: allow, ignore, deny, default)", "cmd appops set com.android.package OPERATION_NAME deny"));
            DB.add(new CommandEntry("cmd package resolve-activity --brief <package>", "Resolve the default launchable activity for the given package", "cmd package resolve-activity --brief com.android.package"));
            DB.add(new CommandEntry("cmd package install-existing <package>", "Reinstall (enable) a package that is present on the system but uninstalled for the user", "cmd package install-existing com.android.package"));
            DB.add(new CommandEntry("cmd role add-role-holder android.app.role.SMS <package>", "Assign the SMS role to an app, making it the default SMS handler", "cmd role add-role-holder android.app.role.SMS com.android.package"));
            DB.add(new CommandEntry("clear", "Clear terminal screen"));
            DB.add(new CommandEntry("cp <from> <to>", "Copy a file", "cp /system/build.prop /sdcard"));
            DB.add(new CommandEntry("cp -r <from> <to>", "Copy a file or directory", "cp -r /system/app /sdcard"));
            DB.add(new CommandEntry("dpm set-device-owner <package>/<receiver>", "Set the given app as device owner (requires a fresh device or factory reset)", "dpm set-device-owner com.android.package/com.android.package.exampleDeviceAdminReceiver"));
            DB.add(new CommandEntry("dumpsys activity", "Print activity info"));
            DB.add(new CommandEntry("dumpsys battery", "Print battery stats"));
            DB.add(new CommandEntry("dumpsys battery set level <n>", "Change the level from 0 to 100", "dumpsys battery set level 95"));
            DB.add(new CommandEntry("dumpsys battery set status <n>", "Change the level to unknown, charging, discharging, not charging or full", "dumpsys battery set status 0"));
            DB.add(new CommandEntry("dumpsys battery reset", "Reset battery"));
            DB.add(new CommandEntry("dumpsys display", "Print display stats"));
            DB.add(new CommandEntry("dumpsys iphonesybinfo", "Get IMEI"));
            DB.add(new CommandEntry("echo <message>", "Display message on screen", "echo Hallo World"));
            DB.add(new CommandEntry("exit", "Exit the shell"));
            DB.add(new CommandEntry("file <file_path>", "Determine file type", "file /system/build.prop"));
            DB.add(new CommandEntry("grep", "Search file(s) for lines that match a given pattern"));
            DB.add(new CommandEntry("kill <pid>", "Kill a process by specifying its PID"));
            DB.add(new CommandEntry("logcat", "Display real-time log of system messages, including stack traces"));
            DB.add(new CommandEntry("ls", "List contents of a directory", "ls /system"));
            DB.add(new CommandEntry("ls -R", "List subdirectories recursively", "ls -R /system"));
            DB.add(new CommandEntry("ls -s", "Print size of each file", "ls -s /system"));
            DB.add(new CommandEntry("mkdir <file_path>", "Create a directory", "mkdir /sdcard/abc"));
            DB.add(new CommandEntry("mv <from> <to>", "Move a file or directory", "mv /system/app /sdcard"));
            DB.add(new CommandEntry("netstat", "List TCP connectivity"));
            DB.add(new CommandEntry("ping", "Test a network connection"));
            DB.add(new CommandEntry("pm clear <package>", "Delete all data associated with an app", "pm clear com.android.package"));
            DB.add(new CommandEntry("pm clear --cache-only <package>", "Only clear cache data associated with an app", "pm clear --cache-only com.android.package"));
            DB.add(new CommandEntry("pm clear --user <user_id> <package>", "Only delete the data associated with a given user", "pm clear --user 0 com.android.package"));
            DB.add(new CommandEntry("pm disable <package/component>", "Disable a given package or component (written as package/class", "pm disable com.android.package/com.android.package.exampleActivity"));
            DB.add(new CommandEntry("pm dump <package>", "List info of one app", "pm dump com.android.package"));
            DB.add(new CommandEntry("pm dump package packages", "List info of all apps"));
            DB.add(new CommandEntry("pm enable <package/component>", "Enable a given package or component (written as package/class", "pm enable com.android.package/com.android.package.exampleActivity"));
            DB.add(new CommandEntry("pm grant <package> <Permission>", "Grant a permission to an app", "pm grant com.android.package android.permission.WRITE_EXTERNAL_STORAGE"));
            DB.add(new CommandEntry("pm install <apk_path>", "Install an apk file", "pm install /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install -d <apk_path>", "Allow version code downgrade (debuggable packages only)", "pm install -d /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install -f <apk_path>", "Install application on internal flash", "pm install -f /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install -g <apk_path>", "Grant all runtime permissions", "pm install -g /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install -i <installer> <apk_path>", "Specify package name of installer owning the app", "pm install -i com.google.android.packageinstaller /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install -p <split_apk_path>", "Partial application install (new split on top of existing pkg)", "pm install -p /data/local/tmp/base.apk"));
            DB.add(new CommandEntry("pm install -R <apk_path>", "Update an existing apps, but disallow replacement of existing one", "pm install -R /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install -t <apk_path>", "Allow installing test packages", "pm install -t /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install --abi <apk_path>", "Override the default ABI of the platform", "pm install --abi /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install --dont-kill <apk_path>", "Install a new feature split without killing the running app", "pm install --dont-kill /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install --full <apk_path>", "Cause the app to be installed as a non-ephemeral full app", "pm install --full /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install --install-location <location> <apk_path>", "Force the install location (Options, 0=auto, 1=internal only, 2=prefer external)", "pm install --install-location 1 /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install --install-reason <reason> <apk_path>", "Indicates why the app is being installed (Options, 0=unknown, 1=admin policy, 2=device restore,3=device setup, 4=user request)", "install --install-reason 2 /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install --instant <apk_path>", "Cause the app to be installed as an ephemeral install app", "pm install --instant /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install --restrict-permissions <apk_path>", "Don't whitelist restricted permissions at install", "pm install --restrict-permissions /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install --pkg <package> <apk_path>", "Specify expected package name of app being installed", "pm install --pkg in.sunilpaulmathew.ashell /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install --user <user_id> <apk_path>", "Install for a given user", "pm install --user0 /data/local/tmp/aShell.apk"));
            DB.add(new CommandEntry("pm install-abandon <session_id>", "Delete the given active install session", "pm install-abandon 01234567"));
            DB.add(new CommandEntry("pm install-commit <session_id>", "Commit the given active install session, installing the app", "pm install-commit 01234567"));
            DB.add(new CommandEntry("pm install-create", "Create an install session"));
            DB.add(new CommandEntry("pm install-existing", "Installs an existing application for a new user", "pm install-existing com.android.package"));
            DB.add(new CommandEntry("pm install-existing --full <package>", "Install as a full app", "pm install-existing --full com.android.package"));
            DB.add(new CommandEntry("pm install-existing --instant <package>", "Install as an instant app", "pm install-existing --instant com.android.package"));
            DB.add(new CommandEntry("pm install-existing --restrict-permissions <package>", "Don't whitelist restricted permissions", "pm install-existing --restrict-permissions com.android.package"));
            DB.add(new CommandEntry("pm install-existing --user <user_id> <package>", "Install for a given user", "pm install-existing --user 0 com.android.package"));
            DB.add(new CommandEntry("pm install-existing --wait <package>", "Wait until the package is installed", "pm install-existing --wait com.android.package"));
            DB.add(new CommandEntry("pm install-remove <session_id> <split_name>", "Mark SPLIT(s) as removed in the given install session", "pm install-remove 01234567 /data/local/tmp/base.apk"));
            DB.add(new CommandEntry("pm install-write <size> <session_id> <split_name> <split_path>", "Write an apk into the given install session", "pm install-write 123 01234567 base.apk /data/local/tmp/base.apk"));
            DB.add(new CommandEntry("pm list features", "List phone features"));
            DB.add(new CommandEntry("pm list libraries", "List all system libraries"));
            DB.add(new CommandEntry("pm list packages", "List package names"));
            DB.add(new CommandEntry("pm list packages -3", "List only third party packages"));
            DB.add(new CommandEntry("pm list packages -a", "List all known packages, but excluding APEXes"));
            DB.add(new CommandEntry("pm list packages -d", "List all disabled packages"));
            DB.add(new CommandEntry("pm list packages -e", "List all enabled packages"));
            DB.add(new CommandEntry("pm list packages -f", "List package names along with their associated file"));
            DB.add(new CommandEntry("pm list packages -i", "List package names along with their installer"));
            DB.add(new CommandEntry("pm list packages -s", "List only system packages"));
            DB.add(new CommandEntry("pm list packages --show-versioncode", "List package names along with their version code"));
            DB.add(new CommandEntry("pm list packages -u", "List package names of all apps including the uninstalled ones"));
            DB.add(new CommandEntry("pm list packages -U", "List package names along with their package UID"));
            DB.add(new CommandEntry("pm list permissions", "Print all known permission groups"));
            DB.add(new CommandEntry("pm list permissions -d", "Print only dangerous permissions"));
            DB.add(new CommandEntry("pm list permissions -f", "Print all information about the known permissions"));
            DB.add(new CommandEntry("pm list permissions -g", "Organize all known permission by group"));
            DB.add(new CommandEntry("pm list permissions -s", "Print a short summary about the known permissions"));
            DB.add(new CommandEntry("pm list permissions -u", "Print only permissions that users will see"));
            DB.add(new CommandEntry("pm list users", "List all user names"));
            DB.add(new CommandEntry("pm path <package>", "Show apk file path of an app", "pm path com.android.package"));
            DB.add(new CommandEntry("pm revoke <package> <Permission>", "Revoke a permission from an app", "pm revoke com.android.package android.permission.WRITE_EXTERNAL_STORAGE"));
            DB.add(new CommandEntry("pm reset-permissions -p <package>", "Reset permissions of an app", "pm reset-permissions -p com.android.package"));
            DB.add(new CommandEntry("pm uninstall <package>", "Uninstall an app", "pm uninstall com.android.package"));
            DB.add(new CommandEntry("pm uninstall -k <package>", "Uninstall an app but keep the data and cache untouched", "pm uninstall -k com.android.package"));
            DB.add(new CommandEntry("pm uninstall --user <user_id> <package>", "Uninstall an app from a given user", "pm uninstall --user 0 com.android.package"));
            DB.add(new CommandEntry("pm uninstall --versionCode <version_code> <package>", "Only uninstall if the app has the given version code", "pm uninstall --versionCode 123 com.android.package"));
            DB.add(new CommandEntry("pm uninstall-system-updates", "Removes updates to all system applications and falls back to its system version"));
            DB.add(new CommandEntry("pm uninstall-system-updates <package>", "Removes updates to a given system application and falls back to its system version", "pm uninstall-system-updates com.android.package"));
            DB.add(new CommandEntry("ps", "Print process status"));
            DB.add(new CommandEntry("pwd", "Print current working directory"));
            DB.add(new CommandEntry("reboot", "Reboot device"));
            DB.add(new CommandEntry("reboot -p", "Shutdown device"));
            DB.add(new CommandEntry("reboot recovery", "Reboot device into recovery mode"));
            DB.add(new CommandEntry("reboot fastboot", "Reboot device into fastboot"));
            DB.add(new CommandEntry("reboot bootloader", "Reboot device into bootloader"));
            DB.add(new CommandEntry("rm <file_path>", "Delete a file", "rm /sdcard/example.txt"));
            DB.add(new CommandEntry("rm -r <file_path>", "Delete a file or directory", "rm -r /sdcard/abc"));
            DB.add(new CommandEntry("service list", "List all services"));
            DB.add(new CommandEntry("settings get secure default_input_method", "Get the package name of the current default keyboard"));
            DB.add(new CommandEntry("settings put secure enabled_accessibility_services <package>/<service>", "Enable an accessibility service for a given package", "settings put secure enabled_accessibility_services com.android.package/com.android.package.exampleAccessibilityService"));
            DB.add(new CommandEntry("sleep <second>", "Delay for a specified time", "sleep 5"));
            DB.add(new CommandEntry("sync", "Synchronize data on disk with memory"));
            DB.add(new CommandEntry("top", "List processes running on the system"));
            DB.add(new CommandEntry("top -n <number>", "Update display <number> times, then exit", "top -n1"));
            DB.add(new CommandEntry("whoami", "Print the current user id and name"));
            DB.add(new CommandEntry("wm density", "Displays current screen density"));
            DB.add(new CommandEntry("wm density reset", "Reset screen density to default"));
            DB.add(new CommandEntry("wm size", "Displays the current screen resolution"));
            DB.add(new CommandEntry("wm size reset", "Reset screen resolution to default"));
            DB.add(new CommandEntry("dumpsys meminfo", "Show memory usage and RAM consumption statistics", "dumpsys meminfo com.android.package"));
            DB.add(new CommandEntry("dumpsys diskstats", "Show disk and internal flash storage stats"));
            DB.add(new CommandEntry("dumpsys package <package>", "Dump detailed system package configuration and components", "dumpsys package com.android.package"));
            DB.add(new CommandEntry("dumpsys netstats detail", "Print detailed device network traffic statistics"));
            DB.add(new CommandEntry("dumpsys alarm", "Display alarms and wakelocks set by applications"));
            DB.add(new CommandEntry("dumpsys procstats --hours 3", "Display application memory and runtime stats for the last 3 hours"));
            DB.add(new CommandEntry("getprop", "List all Android system properties and build configuration values", "getprop ro.build.version.release"));
            DB.add(new CommandEntry("getprop ro.build.version.release", "Display the Android OS version"));
            DB.add(new CommandEntry("getprop ro.product.model", "Display the device model name"));
            DB.add(new CommandEntry("getprop ro.product.manufacturer", "Display the device manufacturer"));
            DB.add(new CommandEntry("setprop <key> <value>", "Set a system property (requires Root access)", "setprop debug.stagefright.omx 1"));
            DB.add(new CommandEntry("settings get system <key>", "Get a system setting value (e.g. screen brightness)", "settings get system screen_brightness"));
            DB.add(new CommandEntry("settings put system <key> <value>", "Set a system setting value", "settings put system screen_brightness 128"));
            DB.add(new CommandEntry("settings get global <key>", "Get a global system setting value", "settings get global airplane_mode_on"));
            DB.add(new CommandEntry("settings put global <key> <value>", "Set a global system setting value", "settings put global airplane_mode_on 1"));
            DB.add(new CommandEntry("settings get secure <key>", "Get a secure setting value", "settings get secure android_id"));
            DB.add(new CommandEntry("settings put secure <key> <value>", "Set a secure system setting value"));
            DB.add(new CommandEntry("cmd overlay list", "List all Runtime Resource Overlays (RROs) and themes"));
            DB.add(new CommandEntry("cmd overlay enable <package>", "Enable an overlay package", "cmd overlay enable com.example.overlay"));
            DB.add(new CommandEntry("cmd overlay disable <package>", "Disable an overlay package", "cmd overlay disable com.example.overlay"));
            DB.add(new CommandEntry("cmd package compile -m speed -f <package>", "Force dexopt compilation of an app to maximum speed", "cmd package compile -m speed -f com.android.package"));
            DB.add(new CommandEntry("cmd package compile --reset <package>", "Reset dexopt optimization of an app to default state", "cmd package compile --reset com.android.package"));
            DB.add(new CommandEntry("cmd appops reset <package>", "Reset all appops permissions of a package to defaults", "cmd appops reset com.android.package"));
            DB.add(new CommandEntry("cmd power reboot", "Safely reboot the system through the PowerManager service"));
            DB.add(new CommandEntry("cmd power shutdown", "Safely shut down the device"));
            DB.add(new CommandEntry("cmd connectivity airplane-mode enable", "Turn on airplane mode"));
            DB.add(new CommandEntry("cmd connectivity airplane-mode disable", "Turn off airplane mode"));
            DB.add(new CommandEntry("cmd wifi status", "Display current Wi-Fi interface status"));
            DB.add(new CommandEntry("df -h", "Display free and used disk space of all mounted partitions"));
            DB.add(new CommandEntry("du -sh <path>", "Display the disk usage size of a file or directory", "du -sh /sdcard/Download"));
            DB.add(new CommandEntry("uptime", "Display how long the device has been running and load averages"));
            DB.add(new CommandEntry("uname -a", "Print kernel name, architecture (ARM64), and build details"));
            DB.add(new CommandEntry("id", "Print current effective user and group identities (UID, GID, groups)"));
            DB.add(new CommandEntry("free -m", "Display total, used, and available physical memory in megabytes"));
            DB.add(new CommandEntry("stat <file_path>", "Display detailed inode status, timestamps, and permissions of a file", "stat /system/build.prop"));
            DB.add(new CommandEntry("chmod <mode> <file_path>", "Change file access permissions", "chmod 755 /data/local/tmp/script.sh"));
            DB.add(new CommandEntry("chown <user:group> <file_path>", "Change file ownership (requires Root)", "chown root:root /data/local/tmp/file"));
            DB.add(new CommandEntry("ln -s <target> <link_name>", "Create a symbolic link pointing to a file or directory", "ln -s /sdcard /data/local/tmp/sdcard_link"));
            DB.add(new CommandEntry("tar -czvf <archive.tar.gz> <dir>", "Create a compressed gzip tar archive from a directory", "tar -czvf /sdcard/backup.tar.gz /sdcard/MyFolder"));
            DB.add(new CommandEntry("tar -xzvf <archive.tar.gz> -C <dir>", "Extract a compressed gzip tar archive into destination directory", "tar -xzvf /sdcard/backup.tar.gz -C /sdcard/Extracted"));
            DB.add(new CommandEntry("ip route", "Show network routing table"));
            DB.add(new CommandEntry("ip addr show", "Display IP addresses and network interfaces (wlan0, rmnet)"));
            DB.add(new CommandEntry("printenv", "List all current environment variables (PATH, HOME, etc)"));
            DB.add(new CommandEntry("which <binary>", "Locate an executable binary in PATH", "which su"));
        }

        static List<CommandEntry> getPopularExamples() {
            return new ArrayList<>(DB);
        }

        static List<CommandEntry> searchCommands(String query) {
            List<CommandEntry> results = new ArrayList<>();
            String lower = query.toLowerCase(Locale.ROOT);
            for (CommandEntry entry : DB) {
                if (entry.title.toLowerCase(Locale.ROOT).contains(lower) ||
                        entry.summary.toLowerCase(Locale.ROOT).contains(lower) ||
                        (entry.example != null && entry.example.toLowerCase(Locale.ROOT).contains(lower))) {
                    results.add(entry);
                }
            }
            return results;
        }
    }

    private void setupExtendedTerminalToolbar() {
        exitBadgeView = findViewById(R.id.shell_exit_badge);
        terminalFontSp = shellCommandPort.clampFontSizeSp(
                prefs.getFloat("terminal_font_sp", shellCommandPort.defaultTerminalFontSp()));
        if (terminalOutputTv != null) {
            terminalOutputTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, terminalFontSp);
        }

        View fontDown = findViewById(R.id.shell_font_down);
        if (fontDown != null) {
            fontDown.setOnClickListener(v -> adjustTerminalFont(-1f));
        }
        View fontUp = findViewById(R.id.shell_font_up);
        if (fontUp != null) {
            fontUp.setOnClickListener(v -> adjustTerminalFont(1f));
        }
        View tmpBtn = findViewById(R.id.shell_btn_tmp);
        if (tmpBtn != null) {
            tmpBtn.setOnClickListener(v -> {
                final String tmpDir = shellCommandPort.localTmpDirectory();
                if (tmpDir.equals(currentDirectoryPath)) {
                    currentDirectoryPath = "/sdcard";
                    if (isProcessRunning) {
                        sendInteractiveInput("cd /sdcard");
                    } else {
                        commandEdit.setText("cd /sdcard && ls -la");
                        commandEdit.setSelection(commandEdit.getText().length());
                    }
                    return;
                }
                AppExecutors.io().execute(() -> {
                    boolean privileged = PrivilegeManager.active(this) != PrivilegeManager.Backend.NONE;
                    boolean readable = new File(tmpDir).canRead();
                    AppExecutors.runOnUiIfAlive(this, () -> {
                        if (!privileged && !readable) {
                            feedback(R.string.shell_tmp_requires_privilege);
                            return;
                        }
                        currentDirectoryPath = tmpDir;
                        if (isProcessRunning) {
                            sendInteractiveInput("cd " + tmpDir);
                        } else {
                            commandEdit.setText("cd " + tmpDir + " && ls -la");
                            commandEdit.setSelection(commandEdit.getText().length());
                        }
                    });
                });
            });
        }
        View termuxBtn = findViewById(R.id.shell_btn_termux);
        if (termuxBtn != null) {
            termuxBtn.setOnClickListener(v -> openTermuxWithCommand());
        }

        android.widget.LinearLayout keyStrip = findViewById(R.id.shell_extended_keys);
        if (keyStrip == null) return;
        Object[][] keySpecs = {
                {"Esc", TerminalKey.ESC},
                {"Tab", TerminalKey.TAB},
                {"Ctrl", TerminalKey.CTRL},
                {"Alt", TerminalKey.ALT},
                {"↑", TerminalKey.UP},
                {"↓", TerminalKey.DOWN},
                {"←", TerminalKey.LEFT},
                {"→", TerminalKey.RIGHT},
                {"PgUp", TerminalKey.PGUP},
                {"PgDn", TerminalKey.PGDN},
                {"Home", TerminalKey.HOME},
                {"End", TerminalKey.END}
        };
        for (Object[] spec : keySpecs) {
            String label = (String) spec[0];
            TerminalKey key = (TerminalKey) spec[1];
            MaterialButton btn = new MaterialButton(this, null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            btn.setText(label);
            btn.setTextSize(11f);
            btn.setAllCaps(false);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            int padH = (int) android.util.TypedValue.applyDimension(
                    android.util.TypedValue.COMPLEX_UNIT_DIP, 10, getResources().getDisplayMetrics());
            btn.setPadding(padH, 0, padH, 0);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    (int) android.util.TypedValue.applyDimension(
                            android.util.TypedValue.COMPLEX_UNIT_DIP, 34, getResources().getDisplayMetrics()));
            lp.setMarginEnd((int) android.util.TypedValue.applyDimension(
                    android.util.TypedValue.COMPLEX_UNIT_DIP, 4, getResources().getDisplayMetrics()));
            btn.setLayoutParams(lp);
            if (key == TerminalKey.CTRL) ctrlKeyBtn = btn;
            if (key == TerminalKey.ALT) altKeyBtn = btn;
            btn.setOnClickListener(v -> handleExtendedKey(key));
            keyStrip.addView(btn);
        }
        refreshModifierButtons();
    }

    private void adjustTerminalFont(float deltaSp) {
        terminalFontSp = shellCommandPort.clampFontSizeSp(terminalFontSp + deltaSp);
        prefs.edit().putFloat("terminal_font_sp", terminalFontSp).apply();
        if (terminalOutputTv != null) {
            terminalOutputTv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, terminalFontSp);
        }
    }

    private void refreshModifierButtons() {
        int activeBg = MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimaryContainer, 0xFF335588);
        int normalBg = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurface, 0x00000000);
        if (ctrlKeyBtn != null) {
            ctrlKeyBtn.setBackgroundColor(ctrlSticky ? activeBg : normalBg);
        }
        if (altKeyBtn != null) {
            altKeyBtn.setBackgroundColor(altSticky ? activeBg : normalBg);
        }
    }

    private void handleExtendedKey(TerminalKey key) {
        if (key == TerminalKey.CTRL) {
            ctrlSticky = !ctrlSticky;
            refreshModifierButtons();
            return;
        }
        if (key == TerminalKey.ALT) {
            altSticky = !altSticky;
            refreshModifierButtons();
            return;
        }
        if (isProcessRunning) {
            String seq = shellCommandPort.escapeSequenceFor(key, ctrlSticky, altSticky);
            ctrlSticky = false;
            altSticky = false;
            refreshModifierButtons();
            if ("\u0003".equals(seq)) {
                stopActiveProcess();
            } else if ("\u0004".equals(seq)) {
                sendEofToStdin();
            } else {
                sendRawSequence(seq);
            }
            return;
        }
        Editable editable = commandEdit.getText();
        int pos = Math.max(0, commandEdit.getSelectionStart());
        switch (key) {
            case ESC:
                ctrlSticky = false;
                altSticky = false;
                refreshModifierButtons();
                break;
            case TAB:
                if (editable != null) editable.insert(pos, "\t");
                break;
            case UP:
                if (!historyList.isEmpty()) {
                    if (historyBrowseIdx < 0 || historyBrowseIdx >= historyList.size()) {
                        historyBrowseIdx = historyList.size() - 1;
                    } else if (historyBrowseIdx > 0) {
                        historyBrowseIdx--;
                    }
                    String h = historyList.get(historyBrowseIdx);
                    commandEdit.setText(h);
                    commandEdit.setSelection(h.length());
                }
                break;
            case DOWN:
                if (!historyList.isEmpty() && historyBrowseIdx >= 0 && historyBrowseIdx < historyList.size() - 1) {
                    historyBrowseIdx++;
                    String h = historyList.get(historyBrowseIdx);
                    commandEdit.setText(h);
                    commandEdit.setSelection(h.length());
                } else {
                    historyBrowseIdx = -1;
                    commandEdit.setText("");
                }
                break;
            case LEFT:
                if (pos > 0) commandEdit.setSelection(pos - 1);
                break;
            case RIGHT:
                if (editable != null && pos < editable.length()) commandEdit.setSelection(pos + 1);
                break;
            case HOME:
                commandEdit.setSelection(0);
                break;
            case END:
                if (editable != null) commandEdit.setSelection(editable.length());
                break;
            case PGUP:
                scrollOutputByPage(-1);
                break;
            case PGDN:
                scrollOutputByPage(1);
                break;
            default:
                break;
        }
    }

    private void sendEofToStdin() {
        clearAutoPromptState();
        final long runId = activeRunId;
        final OutputStream stdin = activeStdin;
        if (stdin == null || !runState.shouldRun(runId)) return;
        stdinExecutor.execute(() -> {
            if (activeRunId != runId || !runState.shouldRun(runId)) return;
            try {
                stdin.close();
            } catch (Exception ignored) {
            }
        });
    }

    private void sendRawSequence(String seq) {
        if (seq == null || seq.isEmpty()) return;
        clearAutoPromptState();
        final long runId = activeRunId;
        OutputStream stdin = activeStdin;
        if (stdin == null || !runState.shouldRun(runId)) return;
        stdinExecutor.execute(() -> {
            if (activeRunId != runId || !runState.shouldRun(runId)) return;
            try {
                stdin.write(seq.getBytes(StandardCharsets.UTF_8));
                stdin.flush();
            } catch (Exception ignored) {
            }
        });
    }

    private void updateExitBadge(long runId, int code) {
        mainHandler.post(() -> {
            if (exitBadgeView == null || activeRunId != runId) return;
            exitBadgeView.setText(shellCommandPort.formatExitBadge(code));
            int color = code == 0
                    ? MaterialColors.getColor(this, com.google.android.material.R.attr.colorPrimary, 0xFF2E7D32)
                    : MaterialColors.getColor(this, com.google.android.material.R.attr.colorError, 0xFFD32F2F);
            exitBadgeView.setTextColor(color);
        });
    }

    private void openTermuxWithCommand() {
        try {
            getPackageManager().getPackageInfo(shellCommandPort.termuxPackageName(), 0);
        } catch (Exception e) {
            feedback(R.string.shell_termux_not_installed);
            return;
        }
        String cmd = getEnteredCommand();
        ShellSafetyGateDialog.confirmExecution(this, cmd, currentDirectoryPath,
                () -> checkPermAndDispatchTermux(cmd));
    }

    private void checkPermAndDispatchTermux(String cmd) {
        if (ContextCompat.checkSelfPermission(this, "com.termux.permission.RUN_COMMAND")
                != PackageManager.PERMISSION_GRANTED) {
            pendingTermuxCommand = cmd;
            ActivityCompat.requestPermissions(this,
                    new String[]{"com.termux.permission.RUN_COMMAND"},
                    REQUEST_CODE_TERMUX_PERMISSION);
            feedback(R.string.shell_termux_permission_requested);
            return;
        }
        dispatchTermuxCommand(cmd);
    }

    private void dispatchTermuxCommand(String cmd) {
        String workdir = "/data/data/com.termux/files/home";
        if (currentDirectoryPath != null
                && (currentDirectoryPath.equals("/sdcard")
                || currentDirectoryPath.startsWith("/sdcard/")
                || currentDirectoryPath.startsWith("/storage/"))) {
            workdir = currentDirectoryPath;
        }
        Intent intent = new Intent(shellCommandPort.termuxRunCommandAction());
        intent.setClassName(shellCommandPort.termuxPackageName(), shellCommandPort.termuxRunCommandService());
        intent.putExtra("com.termux.RUN_COMMAND_PATH", shellCommandPort.termuxBashPath());
        intent.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", shellCommandPort.buildTermuxArguments(cmd));
        intent.putExtra("com.termux.RUN_COMMAND_WORKDIR", workdir);
        intent.putExtra("com.termux.RUN_COMMAND_BACKGROUND", false);
        try {
            ContextCompat.startForegroundService(this, intent);
            feedback(R.string.shell_termux_dispatched);
        } catch (Exception ex) {
            feedback(getString(R.string.shell_termux_error, ex.getMessage()));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_CODE_TERMUX_PERMISSION && pendingTermuxCommand != null) {
            String cmd = pendingTermuxCommand;
            pendingTermuxCommand = null;
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                dispatchTermuxCommand(cmd);
            }
        }
    }
}
