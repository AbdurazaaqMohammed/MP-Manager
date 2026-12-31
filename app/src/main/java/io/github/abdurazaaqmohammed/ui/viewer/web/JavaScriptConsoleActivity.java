package io.github.abdurazaaqmohammed.ui.viewer.web;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.viewer.web.ConsoleLogEntry;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewConsolePort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebPreviewPort;
import io.github.abdurazaaqmohammed.domain.viewer.web.WebProject;
import io.github.abdurazaaqmohammed.ui.common.components.ListPageScaffold;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.feature.webpreview.WebPreviewManager;
import io.github.abdurazaaqmohammed.feature.webpreview.engine.WebViewEngine;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.ui.webpreview.ui.WebPreviewUiHelper;

/**
 * Tool C: JavaScript Console — independent developer console capturing console.log/warn/error,
 * JS exceptions, rendering errors, and failed resource requests with filtering, search,
 * timestamps, and expandable details.
 */
public class JavaScriptConsoleActivity extends BaseActivity {

    @Override
    protected boolean shouldAutoMinimize() {
        return false;
    }

    private static final String KEY_LOG_IDS = "js_console_log_ids";
    private static final String KEY_LOG_TIMESTAMPS = "js_console_log_timestamps";
    private static final String KEY_LOG_LEVELS = "js_console_log_levels";
    private static final String KEY_LOG_MESSAGES = "js_console_log_messages";
    private static final String KEY_LOG_SOURCES = "js_console_log_sources";
    private static final String KEY_LOG_LINES = "js_console_log_lines";
    private static final String KEY_LOG_STACKS = "js_console_log_stacks";
    private static final String KEY_LOG_TYPES = "js_console_log_types";
    private static final String KEY_LOG_STATUSES = "js_console_log_statuses";
    private static final String KEY_LEVEL_FILTER = "js_console_level_filter";
    private static final String KEY_SEARCH_QUERY = "js_console_search_query";
    private static final String KEY_SCROLL_STATE = "js_console_scroll_state";
    private static final String KEY_SCROLL_POS = "js_console_scroll_pos";
    // Saved scrollback caps stay well under the binder transaction limit.
    private static final int MAX_SAVED_ENTRIES = 200;
    private static final int MAX_SAVED_CHARS = 100_000;

    private final WebPreviewConsolePort console = ServiceLocator.get().webPreviewConsolePort();
    private final WebPreviewPort webPreviewPort = ServiceLocator.get().webPreviewPort();
    private WebViewEngine engine;
    private WebProject currentProject;

    private ListPageScaffold scaffold;
    private MaterialToolbar toolbar;
    private ProgressBar progressBar;
    private FrameLayout previewContainer;
    private TextView previewEmpty;
    private TextView consoleEmpty;
    private ChipGroup filters;
    private TextInputEditText searchInput;
    private ConsoleAdapter adapter;

    private ConsoleLogEntry.LogLevel activeLevelFilter = null;
    private String activeSearchQuery = "";
    private RecyclerView logList;
    private List<ConsoleLogEntry> pendingEntries;
    private ConsoleLogEntry.LogLevel pendingLevelFilter;
    private String pendingSearchQuery;
    private android.os.Parcelable pendingScrollState;
    private int pendingScrollPosition = -1;

    private final WebPreviewConsolePort.Listener consoleListener = () -> runOnUiThread(this::refreshLogs);

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingEntries = decodeSavedEntries(savedInstanceState);
            String levelName = savedInstanceState.getString(KEY_LEVEL_FILTER);
            if (levelName != null) {
                try {
                    pendingLevelFilter = ConsoleLogEntry.LogLevel.valueOf(levelName);
                } catch (IllegalArgumentException ignored) {
                    pendingLevelFilter = null;
                }
            }
            pendingSearchQuery = savedInstanceState.getString(KEY_SEARCH_QUERY);
            pendingScrollState = savedInstanceState.getParcelable(KEY_SCROLL_STATE);
            pendingScrollPosition = savedInstanceState.getInt(KEY_SCROLL_POS, -1);
        }
        scaffold = ListPageScaffold.bind(this, getString(R.string.tool_web_console_title));
        scaffold.setOnUp(this::finish);

        toolbar = scaffold.toolbar();
        toolbar.setId(R.id.jc_toolbar);
        toolbar.getMenu().add(0, 1, 0, R.string.wp_lr_manual_refresh)
                .setIcon(R.drawable.ic_refresh).setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM);
        toolbar.getMenu().add(0, 2, 1, R.string.wp_jc_toggle_preview).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, 3, 2, R.string.wp_switch_project).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, 4, 3, R.string.web_preview_studio_title).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.getMenu().add(0, 5, 4, R.string.minimize).setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        toolbar.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1 -> {
                    if (currentProject != null) engine.loadEntry(engine.getCurrentRelativePath());
                    return true;
                }
                case 2 -> {
                    previewContainer.setVisibility(previewContainer.getVisibility() == View.VISIBLE
                            ? View.GONE : View.VISIBLE);
                    return true;
                }
                case 3 -> {
                    WebPreviewUiHelper.showProjectSwitcher(this, p -> loadProject(p));
                    return true;
                }
                case 4 -> {
                    WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.STUDIO, currentProject);
                    return true;
                }
                case 5 -> {
                    MinimizedEditors.minimize(this, getMinimizeTitle());
                    return true;
                }
            }
            return false;
        });
        PopupMenus.installOverflowButtonLongClick(toolbar,
                () -> MinimizedEditors.minimize(this, getMinimizeTitle()));

        WebView webView = buildHeader();
        engine = new WebViewEngine(this, webView, null);
        console.bindSharedConsole(engine.getConsole());
        engine.setCallbacks(new WebViewEngine.EngineCallbacks() {
            @Override
            public void onPageProgress(int progress) {
                progressBar.setProgress(progress);
                progressBar.setVisibility(progress < 100 ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onExternalNavigationBlocked(Uri uri) {
                WebPreviewUiHelper.confirmExternalNavigation(JavaScriptConsoleActivity.this, uri);
            }
        });

        consoleEmpty = scaffold.emptyView();
        consoleEmpty.setId(R.id.jc_empty);
        scaffold.setEmptyText(getString(R.string.wp_jc_empty));
        consoleEmpty.setVisibility(View.GONE);

        logList = scaffold.list();
        logList.setId(R.id.jc_log_list);
        // The screen manages its own empty state inside refreshLogs(), so
        // pin the scaffold's empty/content defaults to the list-visible shape.
        logList.setVisibility(View.VISIBLE);
        logList.setPaddingRelative(dp(10), 0, dp(10), dp(12));
        adapter = new ConsoleAdapter(this::showEntryDetailsDialog);
        logList.setAdapter(adapter);

        previewEmpty.setOnClickListener(v ->
                WebPreviewManager.launchTool(this, WebPreviewManager.ToolTarget.STUDIO, null));

        EditorLongPressHints.showMinimizeOnlyHint(this, "js_console", R.string.tool_web_console_title);
        JavaScriptConsoleState.ParkedConsoleState parked = takeParkedState(JavaScriptConsoleState.ParkedConsoleState.class);
        console.addListener(consoleListener);
        if (parked != null) {
            activeLevelFilter = parked.levelFilter;
            if (parked.searchQuery != null && !parked.searchQuery.isEmpty()) {
                activeSearchQuery = parked.searchQuery;
                searchInput.setText(parked.searchQuery);
            }
            previewContainer.setVisibility(parked.previewVisible ? View.VISIBLE : View.GONE);
            refreshLogs();
            loadProject(parked.project != null
                    ? parked.project : resolveInitialProjectFromIntent());
            return;
        }
        if (pendingEntries != null) {
            console.restoreAll(pendingEntries);
            pendingEntries = null;
        }
        if (pendingSearchQuery != null && !pendingSearchQuery.isEmpty()) {
            // Fires the watcher, which sets the query and refreshes.
            searchInput.setText(pendingSearchQuery);
        }
        pendingSearchQuery = null;
        if (pendingLevelFilter != null) {
            activeLevelFilter = pendingLevelFilter;
            filters.check(switch (pendingLevelFilter) {
                case LOG -> R.id.jc_chip_log;
                case WARN -> R.id.jc_chip_warn;
                case ERROR -> R.id.jc_chip_error;
                case NETWORK -> R.id.jc_chip_network;
            });
            pendingLevelFilter = null;
        }
        refreshLogs();
        loadProject(resolveInitialProjectFromIntent());
    }

    /** Programmatic replacement for the above-list part of the old layout. */
    private WebView buildHeader() {
        LinearLayout header = scaffold.header();
        header.setVisibility(View.VISIBLE);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setId(R.id.jc_progress);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        header.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        previewContainer = new FrameLayout(this);
        previewContainer.setId(R.id.jc_preview_container);
        WebView webView = new WebView(this);
        webView.setId(R.id.jc_webview);
        previewContainer.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        previewEmpty = new TextView(new ContextThemeWrapper(this, R.style.Widget_MPManager_EmptyState));
        previewEmpty.setId(R.id.jc_preview_empty);
        previewEmpty.setText(R.string.wp_no_project_selected);
        previewEmpty.setVisibility(View.GONE);
        previewContainer.addView(previewEmpty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        // The old layout gave the preview 45% of the page below the toolbar;
        // the scaffold header has no weighted slot, so pin the same ratio
        // against the screen height.
        int previewHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.45f);
        header.addView(previewContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, previewHeight));

        View divider = new View(this);
        divider.setBackgroundColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        header.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setGravity(Gravity.CENTER_VERTICAL);
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setVerticalScrollBarEnabled(false);
        ContextThemeWrapper chipTheme =
                new ContextThemeWrapper(this, R.style.Widget_MPManager_Chip_Filter);
        filters = new ChipGroup(this);
        filters.setId(R.id.jc_filter_chips);
        filters.setSingleSelection(true);
        filters.setSelectionRequired(true);
        filters.setSingleLine(true);
        filters.addView(createFilterChip(chipTheme, R.id.jc_chip_all, R.string.wp_jc_filter_all, true));
        filters.addView(createFilterChip(chipTheme, R.id.jc_chip_log, R.string.wp_jc_filter_log, false));
        filters.addView(createFilterChip(chipTheme, R.id.jc_chip_warn, R.string.wp_jc_filter_warn, false));
        filters.addView(createFilterChip(chipTheme, R.id.jc_chip_error, R.string.wp_jc_filter_error, false));
        filters.addView(createFilterChip(chipTheme, R.id.jc_chip_network, R.string.wp_jc_filter_network, false));
        chipScroll.addView(filters, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        chipRow.addView(chipScroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialButton clearButton =
                UiButtons.create(this, R.string.wp_jc_clear, UiButtons.Variant.TEXT);
        clearButton.setTextColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorError, Color.TRANSPARENT));
        clearButton.setMinWidth(0);
        clearButton.setOnClickListener(v -> console.clear());
        chipRow.addView(clearButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        header.addView(chipRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // MpFields.searchField inflates the same Widget.MPManager.SearchField
        // template the raw construction styled: start search icon and clear action.
        TextInputLayout searchLayout = MpFields.searchField(
                this, getString(R.string.wp_jc_search_hint), null);
        searchInput = (TextInputEditText) searchLayout.getEditText();
        // The instrumented tests find this field by its fixed identifier.
        searchInput.setId(R.id.jc_search_input);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        searchInput.setSingleLine(true);
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        int sideMargin = getResources().getDimensionPixelSize(R.dimen.mp_space_md_sm);
        int rowMargin = getResources().getDimensionPixelSize(R.dimen.mp_space_xs);
        searchLp.setMargins(sideMargin, rowMargin, sideMargin, rowMargin);
        header.addView(searchLayout, searchLp);

        filters.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.jc_chip_log) activeLevelFilter = ConsoleLogEntry.LogLevel.LOG;
            else if (id == R.id.jc_chip_warn) activeLevelFilter = ConsoleLogEntry.LogLevel.WARN;
            else if (id == R.id.jc_chip_error) activeLevelFilter = ConsoleLogEntry.LogLevel.ERROR;
            else if (id == R.id.jc_chip_network) activeLevelFilter = ConsoleLogEntry.LogLevel.NETWORK;
            else activeLevelFilter = null;
            refreshLogs();
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                activeSearchQuery = s == null ? "" : s.toString();
                refreshLogs();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        return webView;
    }

    private Chip createFilterChip(@NonNull ContextThemeWrapper themed,
                                  int id, @StringRes int labelRes, boolean checked) {
        Chip chip = new Chip(themed);
        chip.setId(id);
        chip.setText(labelRes);
        chip.setCheckable(true);
        chip.setChecked(checked);
        return chip;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        List<ConsoleLogEntry> all = console.snapshot();
        List<ConsoleLogEntry> tail = new ArrayList<>();
        int chars = 0;
        for (int i = all.size() - 1; i >= 0 && tail.size() < MAX_SAVED_ENTRIES; i--) {
            ConsoleLogEntry entry = all.get(i);
            int len = entry.message.length() + entry.stackTrace.length()
                    + entry.sourceUrl.length() + entry.requestType.length();
            if (!tail.isEmpty() && chars + len > MAX_SAVED_CHARS) break;
            chars += len;
            tail.add(entry);
        }
        Collections.reverse(tail);
        long[] ids = new long[tail.size()];
        long[] timestamps = new long[tail.size()];
        ArrayList<String> levels = new ArrayList<>(tail.size());
        ArrayList<String> messages = new ArrayList<>(tail.size());
        ArrayList<String> sources = new ArrayList<>(tail.size());
        ArrayList<Integer> lines = new ArrayList<>(tail.size());
        ArrayList<String> stacks = new ArrayList<>(tail.size());
        ArrayList<String> types = new ArrayList<>(tail.size());
        ArrayList<Integer> statuses = new ArrayList<>(tail.size());
        for (int i = 0; i < tail.size(); i++) {
            ConsoleLogEntry entry = tail.get(i);
            ids[i] = entry.id;
            timestamps[i] = entry.timestampMs;
            levels.add(entry.level == null ? "" : entry.level.name());
            messages.add(entry.message);
            sources.add(entry.sourceUrl);
            lines.add(entry.lineNumber);
            stacks.add(entry.stackTrace);
            types.add(entry.requestType);
            statuses.add(entry.httpStatus);
        }
        outState.putLongArray(KEY_LOG_IDS, ids);
        outState.putLongArray(KEY_LOG_TIMESTAMPS, timestamps);
        outState.putStringArrayList(KEY_LOG_LEVELS, levels);
        outState.putStringArrayList(KEY_LOG_MESSAGES, messages);
        outState.putStringArrayList(KEY_LOG_SOURCES, sources);
        outState.putIntegerArrayList(KEY_LOG_LINES, lines);
        outState.putStringArrayList(KEY_LOG_STACKS, stacks);
        outState.putStringArrayList(KEY_LOG_TYPES, types);
        outState.putIntegerArrayList(KEY_LOG_STATUSES, statuses);
        if (activeLevelFilter != null) {
            outState.putString(KEY_LEVEL_FILTER, activeLevelFilter.name());
        }
        outState.putString(KEY_SEARCH_QUERY, activeSearchQuery);
        if (logList != null && logList.getLayoutManager() instanceof LinearLayoutManager manager) {
            outState.putParcelable(KEY_SCROLL_STATE, manager.onSaveInstanceState());
            outState.putInt(KEY_SCROLL_POS, manager.findFirstVisibleItemPosition());
        }
    }

    private static List<ConsoleLogEntry> decodeSavedEntries(Bundle state) {
        ArrayList<String> messages = state.getStringArrayList(KEY_LOG_MESSAGES);
        if (messages == null || messages.isEmpty()) return null;
        long[] ids = state.getLongArray(KEY_LOG_IDS);
        long[] timestamps = state.getLongArray(KEY_LOG_TIMESTAMPS);
        ArrayList<String> levels = state.getStringArrayList(KEY_LOG_LEVELS);
        ArrayList<String> sources = state.getStringArrayList(KEY_LOG_SOURCES);
        ArrayList<Integer> lines = state.getIntegerArrayList(KEY_LOG_LINES);
        ArrayList<String> stacks = state.getStringArrayList(KEY_LOG_STACKS);
        ArrayList<String> types = state.getStringArrayList(KEY_LOG_TYPES);
        ArrayList<Integer> statuses = state.getIntegerArrayList(KEY_LOG_STATUSES);
        List<ConsoleLogEntry> out = new ArrayList<>(messages.size());
        for (int i = 0; i < messages.size(); i++) {
            ConsoleLogEntry.LogLevel level = ConsoleLogEntry.LogLevel.LOG;
            if (levels != null && i < levels.size() && levels.get(i) != null) {
                try {
                    level = ConsoleLogEntry.LogLevel.valueOf(levels.get(i));
                } catch (IllegalArgumentException ignored) {
                }
            }
            out.add(new ConsoleLogEntry(
                    ids != null && i < ids.length ? ids[i] : i + 1L,
                    timestamps != null && i < timestamps.length ? timestamps[i] : 0L,
                    level,
                    messages.get(i),
                    sources != null && i < sources.size() ? sources.get(i) : "",
                    lines != null && i < lines.size() ? lines.get(i) : 0,
                    stacks != null && i < stacks.size() ? stacks.get(i) : "",
                    types != null && i < types.size() ? types.get(i) : "",
                    statuses != null && i < statuses.size() ? statuses.get(i) : 0));
        }
        return out;
    }

    @Override
    protected String getMinimizeTitle() {
        return MinimizedEditors.composeLabel(this, R.string.tool_web_console_title,
                currentProject != null ? currentProject.displayName : null);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        return new JavaScriptConsoleState.ParkedConsoleState(
                currentProject,
                activeLevelFilter,
                activeSearchQuery,
                previewContainer != null && previewContainer.getVisibility() == View.VISIBLE);
    }

    private void loadProject(@Nullable WebProject project) {
        currentProject = project;
        if (project == null) {
            previewEmpty.setVisibility(View.VISIBLE);
            return;
        }
        previewEmpty.setVisibility(View.GONE);
        toolbar.setSubtitle(project.displayName + " · " + project.safeEntryPath());
        webPreviewPort.markProjectPreviewed(project.id);
        console.clear();

        AppExecutors.io().execute(() -> {
            try {
                File root = webPreviewPort.prepareWorkspaceRoot(project);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    engine.bindProject(project, root);
                    engine.loadEntry(project.safeEntryPath());
                });
            } catch (Exception e) {
                runOnUiThread(() -> feedback(e.getMessage()));
            }
        });
    }

    private WebProject resolveInitialProjectFromIntent() {
        String projectId = getIntent() != null
                ? getIntent().getStringExtra(WebPreviewPort.EXTRA_PROJECT_ID) : null;
        return webPreviewPort.resolveInitialProject(projectId);
    }



    // This layout has no bottom bar, so feedback is unanchored. A null
    // message (exception without one) shows nothing, matching the former
    // blank-Toast outcome without a null-text Snackbar.
    private void feedback(@Nullable CharSequence message) {
        if (message == null || isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, null);
    }

    private void feedback(@StringRes int messageRes) {
        feedback(getString(messageRes));
    }

    private void refreshLogs() {
        List<ConsoleLogEntry> filtered = console.filter(activeLevelFilter, activeSearchQuery);
        adapter.submit(filtered);
        consoleEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        if (pendingScrollState != null && pendingScrollPosition >= 0
                && filtered.size() > pendingScrollPosition
                && logList != null && logList.getLayoutManager() != null) {
            // Same reasoning as the other programmatic lists: a scroll set
            // in the frame of the synchronous notify is discarded, so
            // restore through the LayoutManager saved state once a
            // populate can reach the saved position.
            logList.getLayoutManager().onRestoreInstanceState(pendingScrollState);
            pendingScrollState = null;
            pendingScrollPosition = -1;
            logList.requestLayout();
        }
    }

    private void showEntryDetailsDialog(ConsoleLogEntry entry) {
        StringBuilder details = new StringBuilder();
        details.append("Level: ").append(entry.level.name()).append("\n");
        details.append("Time: ").append(ConsoleAdapter.TIME_FMT.format(new Date(entry.timestampMs))).append("\n");
        if (!entry.sourceUrl.isEmpty()) {
            details.append("Source: ").append(entry.sourceUrl);
            if (entry.lineNumber > 0) details.append(":").append(entry.lineNumber);
            details.append("\n");
        }
        if (entry.httpStatus != 0) {
            details.append("Status: ").append(entry.httpStatus).append("\n");
        }
        details.append("\nMessage:\n").append(entry.message);
        if (!entry.stackTrace.isEmpty()) {
            details.append("\n\nStack Trace:\n").append(entry.stackTrace);
        }
        String text = details.toString();
        AlertDialog dialog = DialogUtil.showStyled(BaseDialog.builder(this)
                .setTitle(R.string.wp_jc_details_title)
                .setMessage(text)
                .setPositiveButton(R.string.wp_jc_copy_details, (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("console_log", text));
                        feedback(R.string.wp_jc_copied);
                    }
                })
                .setNegativeButton(android.R.string.ok, null));
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (engine != null) engine.onResume();
    }

    @Override
    protected void onPause() {
        if (engine != null) engine.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        console.removeListener(consoleListener);
        if (engine != null) engine.destroy();
        super.onDestroy();
    }
}
