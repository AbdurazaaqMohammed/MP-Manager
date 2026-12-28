package io.github.abdurazaaqmohammed.re.compare;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.core.LineFilterMode;
import io.github.abdurazaaqmohammed.domain.compare.core.LineIgnoreMode;
import io.github.abdurazaaqmohammed.domain.compare.rules.CompareRules;
import io.github.abdurazaaqmohammed.domain.compare.text.LoadedText;
import io.github.abdurazaaqmohammed.domain.compare.text.TextComparePort;
import io.github.abdurazaaqmohammed.domain.compare.text.TextDiffHunk;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffColumnSelection;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffHorizontalScrollController;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffMinimapScrollerView;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffSelectionOverlayView;
import io.github.abdurazaaqmohammed.ui.editor.diff.DualDiffCanvasView;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.util.text.TextDiffEngine;


import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.difflib.text.DiffRow;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Future;

import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;

/**
 * Compares two text files (or zip entries) line by line. It uses the same diff
 * UI as {@link CompareDexActivity}: line numbers, side by side / unified layout,
 * difference navigation, search and jump to line, plus a show filter (all /
 * differences only / matches only) and export of the differences as a
 * conventional unified {@code .diff} file through the system save picker.
 */
public class CompareTextActivity extends BaseActivity {

    private static final int BG_DELETED = 0x33F44336;
    private static final int BG_INSERTED = 0x3334A853;

    private static final int REQUEST_EXPORT_DIFF = 4201;
    private static final String PREF_FILE = "compare_text_prefs";
    private static final String PREF_VIEW_MODE = "view_mode";
    private static final String PREF_WORD_WRAP = "word_wrap";
    private static final String PREF_ZOOM_SCALE = "zoom_scale";

    private static final String KEY_FILTER = "textcmp_filter";
    private static final String KEY_IGNORE = "textcmp_ignore";
    private static final String KEY_SCROLL_POS = "textcmp_scroll_pos";
    private static final String KEY_SCROLL_OFFSET = "textcmp_scroll_offset";
    private static final String KEY_HUNK_CURSOR = "textcmp_hunk_cursor";

    /** Layout used by the diff view. */
    private enum ViewMode {AUTO, SIDE_BY_SIDE, UNIFIED}

    private final TextComparePort textCompare = ServiceLocator.get().compareTextDiff();
    private final CompareRules compareRules = ServiceLocator.get().compareRules();

    private final List<LineDiff> diffLines = new ArrayList<>();
    /** The rows the current {@link LineFilterMode} shows. */
    private final List<LineDiff> visibleLines = new ArrayList<>();
    /** Positions inside {@link #visibleLines} that are actual differences. */
    private final List<Integer> diffPositions = new ArrayList<>();
    private final List<TextDiffHunk> visibleHunks = new ArrayList<>();
    private final List<Integer> diffHunkIndices = new ArrayList<>();
    private final List<String> rawLeftPaneLines = new ArrayList<>();
    private final List<String> rawRightPaneLines = new ArrayList<>();
    private int currentDiffHunkCursor = -1;

    private LineIgnoreMode ignoreMode = LineIgnoreMode.NONE;
    private LineFilterMode filterMode = LineFilterMode.ALL;
    private int pendingScrollPos = -1;
    private int pendingScrollOffset;
    private int pendingHunkCursor = -1;
    private boolean matchCase = true;
    private boolean wordWrap = true;
    private float zoomScale = 1f;
    private int maxUnifiedLineNumber = 1;
    private ViewMode viewMode = ViewMode.SIDE_BY_SIDE;

    private int lastSearchIndex = -1;
    private String activeSearchQuery = "";
    private String names1 = "";
    private String names2 = "";
    /** Raw contents of both sides (plus whether they end with a newline), kept so
     * option changes rebuild without re-reading and so the exported .diff stays
     * contiguous even when rows were skipped. */
    private LoadedText textLeft;
    private LoadedText textRight;
    /** Suggested file name of the .diff the save picker was opened for. */
    private String pendingExportName;

    private MaterialToolbar toolbar;
    private View diffContainer;
    private ProgressBar progressBar;
    private DualDiffCanvasView diffCanvasView;
    private View diffListWrap;
    private RecyclerView diffListView;
    private DiffMinimapScrollerView diffMinimapView;
    private DiffSelectionOverlayView selectionOverlay;
    private int selectionHighlightColor = 0x668C7BB8;
    private DiffHorizontalScrollController diffScroll;
    private TextView emptyView;
    private DiffAdapter diffAdapter;
    private View searchBar;
    private EditText searchInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            String savedFilter = savedInstanceState.getString(KEY_FILTER);
            filterMode = compareRules.parseLineFilterMode(savedFilter, filterMode);
            String savedIgnore = savedInstanceState.getString(KEY_IGNORE);
            ignoreMode = compareRules.parseLineIgnoreMode(savedIgnore, ignoreMode);
            pendingScrollPos = savedInstanceState.getInt(KEY_SCROLL_POS, -1);
            pendingScrollOffset = savedInstanceState.getInt(KEY_SCROLL_OFFSET, 0);
            pendingHunkCursor = savedInstanceState.getInt(KEY_HUNK_CURSOR, -1);
        }
        setContentView(R.layout.activity_compare_text);

        toolbar = findViewById(R.id.compare_text_toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        diffContainer = findViewById(R.id.text_diff_container);
        progressBar = findViewById(R.id.text_compare_progress);
        diffCanvasView = findViewById(R.id.text_diff_canvas);
        SharedPreferences textPrefs = getSharedPreferences(PREF_FILE, MODE_PRIVATE);
        String savedMode = textPrefs.getString(PREF_VIEW_MODE, ViewMode.SIDE_BY_SIDE.name());
        try {
            viewMode = ViewMode.valueOf(savedMode);
        } catch (Exception ignored) {
            viewMode = ViewMode.SIDE_BY_SIDE;
        }
        wordWrap = textPrefs.getBoolean(PREF_WORD_WRAP, true);
        zoomScale = DiffHorizontalScrollController.clampZoom(
                textPrefs.getFloat(PREF_ZOOM_SCALE, 1f));
        diffCanvasView.setWordWrap(wordWrap);
        diffCanvasView.setZoomScale(zoomScale);
        diffCanvasView.setOnZoomChangeListener((scale, finished) -> {
            zoomScale = scale;
            if (diffScroll != null) diffScroll.setZoomScale(scale);
            if (finished) {
                persistZoomScale(scale);
            }
        });
        diffCanvasView.setOnLineLongPressListener(this::showSideLineActionsDialog);
        diffListWrap = findViewById(R.id.text_diff_list_wrap);
        diffListView = findViewById(R.id.text_diff_list);
        diffMinimapView = findViewById(R.id.text_diff_minimap);
        if (diffMinimapView != null && diffListView != null) {
            diffMinimapView.attach(diffListView);
        }
        TypedValue highlightTv = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.textColorHighlight, highlightTv, true)) {
            if (highlightTv.resourceId != 0) {
                selectionHighlightColor = ContextCompat.getColor(this, highlightTv.resourceId);
            } else if (highlightTv.data != 0) {
                selectionHighlightColor = highlightTv.data;
            }
        }
        selectionOverlay = findViewById(R.id.text_diff_selection_overlay);
        if (selectionOverlay != null) {
            selectionOverlay.attach(diffListView, createSelectionHost());
        }
        emptyView = findViewById(R.id.text_diff_empty);
        searchBar = findViewById(R.id.text_search_bar);
        searchInput = findViewById(R.id.text_search_input);

        diffAdapter = new DiffAdapter();
        diffAdapter.setUnified(isUnified());
        diffListView.setLayoutManager(new LinearLayoutManager(this));
        diffListView.setAdapter(diffAdapter);
        diffScroll = new DiffHorizontalScrollController(this, diffListView, true,
                new DiffHorizontalScrollController.Host() {
                    @Override
                    public void applyScrollToHolder(@NonNull RecyclerView.ViewHolder holder, int scrollX) {
                        if (holder instanceof DiffAdapter.UnifiedHolder unified) {
                            if (unified.textOld.getScrollX() != scrollX) unified.textOld.scrollTo(scrollX, 0);
                            if (unified.textNew.getScrollX() != scrollX) unified.textNew.scrollTo(scrollX, 0);
                        }
                    }

                    @Override
                    public boolean isDraggingSelection() {
                        return selectionOverlay != null && selectionOverlay.isDragging();
                    }

                    @Override
                    public void cancelSelectionGesture() {
                        if (selectionOverlay != null) selectionOverlay.cancelPendingGesture();
                    }

                    @Override
                    public void hideSelectionActionMode() {
                        if (selectionOverlay != null) selectionOverlay.hideActionModeTemporarily(2500);
                    }

                    @Override
                    public void revealSelectionActionMode() {
                        if (selectionOverlay != null && !selectionOverlay.isDragging()) {
                            selectionOverlay.revealActionMode();
                        }
                    }

                    @Override
                    public void onAfterScrollApplied() {
                        if (selectionOverlay != null) selectionOverlay.invalidate();
                    }

                    @Override
                    public void onZoomChanged(float scale, boolean finished) {
                        zoomScale = scale;
                        diffCanvasView.setZoomScale(scale);
                        applyZoomToVisibleUnifiedRows(scale);
                        if (selectionOverlay != null) selectionOverlay.invalidate();
                        if (finished) {
                            persistZoomScale(scale);
                            if (diffListView != null) diffListView.requestLayout();
                        }
                    }
                });
        diffScroll.setUnified(true);
        diffScroll.setZoomScale(zoomScale);
        diffScroll.setWordWrap(wordWrap);

        setupSearchBar();

        names1 = labelOf(getIntent(), "label1", getIntent().getStringExtra("file1"));
        names2 = labelOf(getIntent(), "label2", getIntent().getStringExtra("file2"));
        ActionBar bar = getSupportActionBar();
        if (bar != null) {
            bar.setTitle(R.string.compare_text);
            String subtitle = names1;
            if (names2 != null && !names2.isEmpty()) subtitle = names1 + "  ⟷  " + names2;
            bar.setSubtitle(subtitle);
        }
        ParkedCompareTextState parked = takeParkedState(ParkedCompareTextState.class);
        if (parked != null && parked.textLeft != null && parked.textRight != null) {
            textLeft = parked.textLeft;
            textRight = parked.textRight;
            ignoreMode = parked.ignoreMode;
            filterMode = parked.filterMode;
            matchCase = parked.matchCase;
            viewMode = parked.viewMode;
            wordWrap = parked.wordWrap;
            diffCanvasView.setWordWrap(wordWrap);
            if (diffScroll != null) diffScroll.setWordWrap(wordWrap);
            diffLines.clear();
            diffLines.addAll(parked.diffLines);
            applyFilter();
            activeSearchQuery = parked.activeSearchQuery != null ? parked.activeSearchQuery : "";
            lastSearchIndex = parked.lastSearchIndex;
            diffCanvasView.setSearchQuery(activeSearchQuery, matchCase);
            if (parked.searchBarVisible && searchBar != null && searchInput != null) {
                searchBar.setVisibility(View.VISIBLE);
                if (parked.searchInputText != null) searchInput.setText(parked.searchInputText);
            }
            progressBar.setVisibility(View.GONE);
            diffContainer.setVisibility(View.VISIBLE);
            if (parked.scrollPos >= 0 && isUnified() && parked.scrollPos < visibleLines.size()) {
                scrollToDiffLine(parked.scrollPos);
            } else if (parked.hunkCursor >= 0 && !isUnified() && parked.hunkCursor < diffHunkIndices.size()) {
                currentDiffHunkCursor = parked.hunkCursor;
                diffCanvasView.scrollToHunk(diffHunkIndices.get(currentDiffHunkCursor));
                updateDiffCounterSubtitle();
            }
            return;
        }
        startCompare();
    }

    /** The file or zip-entry name shown in the toolbar subtitle. */
    private static String nameOf(String path) {
        if (path == null) return "";
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    /**
     * Subtitle label for one side. Callers that compare decoded cache files can
     * pass a short label (for example the source APK name) so the subtitle does
     * not ellipsize before reaching the second side.
     */
    private static String labelOf(Intent intent, String extra, String path) {
        String label = intent.getStringExtra(extra);
        return label != null && !label.isEmpty() ? label : nameOf(path);
    }

    // ==========================================
    // Loading
    // ==========================================

    private void startCompare() {
        Intent intent = getIntent();
        String path1 = intent.getStringExtra("file1");
        String path2 = intent.getStringExtra("file2");
        boolean isZip1 = intent.getBooleanExtra("isZip1", false);
        boolean isZip2 = intent.getBooleanExtra("isZip2", false);
        String zip1 = intent.getStringExtra("zip1");
        String zip2 = intent.getStringExtra("zip2");

        progressBar.setVisibility(View.VISIBLE);
        ProgressManager pm = new ProgressManager(this, false)
                .setCancellable(true)
                .setOperation(getString(R.string.compare_text));
        pm.setText(getString(R.string.dex_comparing));
        pm.setProgress(0, 100);
        pm.show();

        Future<?> future = AppExecutors.io().submit(() -> {
            try {
                // Read straight into line lists: buffering a multi-megabyte file
                // into one String and re-splitting it duplicates the whole file
                // in memory and was a large part of the compare time on phones.
                textLeft = textCompare.loadText(path1, isZip1, zip1);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                pm.setProgress(30, 100);
                textRight = textCompare.loadText(path2, isZip2, zip2);
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                pm.setProgress(60, 100);
                final List<LineDiff> built = buildDiff();
                if (pm.isCancelling() || Thread.currentThread().isInterrupted()) return;
                pm.setProgress(100, 100);
                AppExecutors.runOnUiIfAlive(CompareTextActivity.this, () -> {
                    if (pm.isCancelling()) return;
                    diffLines.clear();
                    diffLines.addAll(built);
                    applyFilter();
                    progressBar.setVisibility(View.GONE);
                    diffContainer.setVisibility(View.VISIBLE);
                    EditorLongPressHints.showMinimizeOnlyHint(
                            CompareTextActivity.this, "compare_text", R.string.compare_text);
                    applyPendingRestoredScroll();
                });
            } catch (Exception e) {
                if (TransferCancelledException.isCancellation(e)
                        || pm.isCancelling()
                        || Thread.currentThread().isInterrupted()) {
                    AppExecutors.runOnUiIfAlive(CompareTextActivity.this, () -> {
                        progressBar.setVisibility(View.GONE);
                        finish();
                    });
                    return;
                }
                AppExecutors.runOnUiIfAlive(CompareTextActivity.this, () -> {
                    progressBar.setVisibility(View.GONE);
                    new ErrorUtil(CompareTextActivity.this).showError(e);
                });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
        });
        pm.onCancel(() -> {
            if (!isFinishing() && !isDestroyed()) finish();
        });
        pm.bindFuture(future);
    }

    /** Applies the bundle-restored scroll/hunk position once, after the fresh
     * install has applied the restored filter. Parked (minimize) launches never
     * reach here: they restore synchronously in onCreate and return early. */
    private void applyPendingRestoredScroll() {
        int scrollPos = pendingScrollPos;
        int scrollOffset = pendingScrollOffset;
        int hunkCursor = pendingHunkCursor;
        pendingScrollPos = -1;
        pendingScrollOffset = 0;
        pendingHunkCursor = -1;
        if (isUnified()) {
            if (scrollPos >= 0 && scrollPos < visibleLines.size()) {
                scrollToDiffLine(scrollPos);
                if (scrollOffset != 0 && diffListView != null
                        && diffListView.getLayoutManager() instanceof LinearLayoutManager lm) {
                    lm.scrollToPositionWithOffset(scrollPos, scrollOffset);
                }
            }
        } else if (hunkCursor >= 0 && hunkCursor < diffHunkIndices.size()) {
            currentDiffHunkCursor = hunkCursor;
            diffCanvasView.scrollToHunk(diffHunkIndices.get(currentDiffHunkCursor));
            updateDiffCounterSubtitle();
        }
    }

    // ==========================================
    // Diff building
    // ==========================================

    private boolean isUnified() {
        if (viewMode == ViewMode.UNIFIED) return true;
        if (viewMode == ViewMode.SIDE_BY_SIDE) return false;
        return getResources().getConfiguration().screenWidthDp < 600;
    }

    private List<LineDiff> buildDiff() {
        return textCompare.buildDiff(textLeft.lines, textLeft.endsWithNewline,
                textRight.lines, textRight.endsWithNewline, ignoreMode, matchCase);
    }

    /** Recomputes the visible rows, difference positions and empty state for the current filter. */
    private void applyFilter() {
        visibleLines.clear();
        visibleLines.addAll(textCompare.filter(diffLines, filterMode));
        if (selectionOverlay != null) selectionOverlay.clearSelection();
        diffPositions.clear();
        visibleHunks.clear();
        diffHunkIndices.clear();
        rawLeftPaneLines.clear();
        rawRightPaneLines.clear();
        currentDiffHunkCursor = -1;

        List<DualDiffCanvasView.PaneLine> leftPane = new ArrayList<>();
        List<DualDiffCanvasView.PaneLine> rightPane = new ArrayList<>();
        List<DiffRow.Tag> unifiedTags = new ArrayList<>(visibleLines.size());
        int maxUnifiedLen = 0;
        int maxLineNum = 1;
        for (int i = 0; i < visibleLines.size(); i++) {
            LineDiff line = visibleLines.get(i);
            unifiedTags.add(line.tag);
            if (line.tag != DiffRow.Tag.EQUAL) diffPositions.add(i);
            if (line.oldNumber > 0) {
                rawLeftPaneLines.add(line.oldLine == null ? "" : line.oldLine);
                leftPane.add(new DualDiffCanvasView.PaneLine(line.oldLine, line.oldNumber));
                if (line.oldNumber > maxLineNum) maxLineNum = line.oldNumber;
                int len = DualDiffCanvasView.sanitizeDisplayText(line.oldLine).length();
                if (len > maxUnifiedLen) maxUnifiedLen = len;
            }
            if (line.newNumber > 0) {
                rawRightPaneLines.add(line.newLine == null ? "" : line.newLine);
                rightPane.add(new DualDiffCanvasView.PaneLine(line.newLine, line.newNumber));
                if (line.newNumber > maxLineNum) maxLineNum = line.newNumber;
                int len = DualDiffCanvasView.sanitizeDisplayText(line.newLine).length();
                if (len > maxUnifiedLen) maxUnifiedLen = len;
            }
        }
        maxUnifiedLineNumber = maxLineNum;
        visibleHunks.addAll(textCompare.buildHunks(visibleLines));
        for (int i = 0; i < visibleHunks.size(); i++) {
            if (visibleHunks.get(i).tag != DiffRow.Tag.EQUAL) {
                diffHunkIndices.add(i);
            }
        }

        diffCanvasView.setData(leftPane, rightPane, toCanvasHunks(visibleHunks));
        if (diffMinimapView != null) {
            diffMinimapView.setDiffTags(unifiedTags);
        }
        if (diffScroll != null) {
            diffScroll.setMaxLineLength(maxUnifiedLen);
            diffScroll.setMaxLineNumber(maxUnifiedLineNumber);
            diffScroll.resetScroll();
        }
        diffAdapter.setUnified(isUnified());
        diffAdapter.notifyDataSetChanged();
        syncActiveViewVisibility();

        lastSearchIndex = -1;
        activeSearchQuery = "";
        diffCanvasView.setSearchQuery("", matchCase);
        invalidateOptionsMenu();
    }

    /** Projects domain hunks into the parameter type of DualDiffCanvasView.setData. */
    private static List<TextDiffEngine.DiffHunk> toCanvasHunks(List<TextDiffHunk> hunks) {
        List<TextDiffEngine.DiffHunk> out = new ArrayList<>(hunks.size());
        for (TextDiffHunk hunk : hunks) {
            out.add(new TextDiffEngine.DiffHunk(hunk.tag, hunk.leftStart, hunk.leftEnd,
                    hunk.rightStart, hunk.rightEnd, hunk.firstDiffIndex));
        }
        return out;
    }

    private void syncActiveViewVisibility() {
        boolean empty = visibleLines.isEmpty();
        boolean unified = isUnified();
        if ((empty || !unified) && selectionOverlay != null) {
            selectionOverlay.clearSelection();
        }
        diffCanvasView.setVisibility(!empty && !unified ? View.VISIBLE : View.GONE);
        if (diffListWrap != null) {
            diffListWrap.setVisibility(!empty && unified ? View.VISIBLE : View.GONE);
        } else {
            diffListView.setVisibility(!empty && unified ? View.VISIBLE : View.GONE);
        }
        emptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            emptyView.setText(filterMode == LineFilterMode.DIFFERENT
                    ? R.string.compare_text_no_differences
                    : R.string.compare_text_filter_empty);
        }
    }

    // ==========================================
    // Search / jump
    // ==========================================

    private void setupSearchBar() {
        findViewById(R.id.text_search_next).setOnClickListener(v -> stepSearch(1));
        findViewById(R.id.text_search_prev).setOnClickListener(v -> stepSearch(-1));
        findViewById(R.id.text_search_close).setOnClickListener(v -> closeSearchBar());
        findViewById(R.id.text_search_history).setOnClickListener(v -> showSearchHistory(v));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            stepSearch(1);
            return true;
        });
    }

    /** Shows the search bar, pre-filled with the last searched string. */
    private void openSearchBar() {
        searchBar.setVisibility(View.VISIBLE);
        List<SearchHistoryStore.Item> history =
                ServiceLocator.get().searchHistoryStore().load(SearchHistoryStore.KEY_COMPARE_TEXT);
        String last = history.isEmpty() ? "" : history.get(0).query;
        searchInput.setText(last);
        searchInput.setSelection(last.length());
        searchInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
    }

    private void closeSearchBar() {
        searchBar.setVisibility(View.GONE);
        lastSearchIndex = -1;
        activeSearchQuery = "";
        diffCanvasView.setSearchQuery("", matchCase);
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
    }

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
    }

    private void showSearchHistory(View anchor) {
        List<SearchHistoryStore.Item> history =
                ServiceLocator.get().searchHistoryStore().load(SearchHistoryStore.KEY_COMPARE_TEXT);
        if (history.isEmpty()) {
            feedback(R.string.history);
            return;
        }
        SearchHistoryDropdown.show(this, anchor, history, new SearchHistoryDropdown.Listener() {
            @Override
            public void onSelect(String query) {
                searchInput.setText(query);
                searchInput.setSelection(query.length());
                stepSearch(1);
            }

            @Override
            public void onChanged(List<SearchHistoryStore.Item> items) {
                ServiceLocator.get().searchHistoryStore().save(
                        SearchHistoryStore.KEY_COMPARE_TEXT, items);
            }
        });
    }

    /** Moves to the next ({@code direction} &gt; 0) or previous match, wrapping around. */
    private void stepSearch(int direction) {
        String query = searchInput.getText() == null ? "" : searchInput.getText().toString().trim();
        if (TextUtils.isEmpty(query) || visibleLines.isEmpty()) {
            feedback(R.string.no_matches_found);
            return;
        }
        if (!query.equals(activeSearchQuery)) {
            activeSearchQuery = query;
            lastSearchIndex = direction > 0 ? -1 : visibleLines.size();
            diffCanvasView.setSearchQuery(query, matchCase);
            ServiceLocator.get().searchHistoryStore().push(SearchHistoryStore.KEY_COMPARE_TEXT, query);
        }
        String needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        int size = visibleLines.size();
        int found = -1;
        for (int offset = 0; offset < size; offset++) {
            int index = direction > 0
                    ? Math.floorMod(lastSearchIndex + 1 + offset, size)
                    : Math.floorMod(lastSearchIndex - 1 - offset, size);
            LineDiff line = visibleLines.get(index);
            if (contains(line.oldLine, needle) || contains(line.newLine, needle)) {
                found = index;
                break;
            }
        }
        if (found < 0) {
            feedback(R.string.no_matches_found);
            return;
        }
        lastSearchIndex = found;
        scrollToDiffLine(found);
    }

    private boolean contains(String text, String needle) {
        if (text == null) return false;
        return (matchCase ? text : text.toLowerCase(Locale.ROOT)).contains(needle);
    }

    private void showJumpDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.enter_line_to_jump_to),
                "1…" + visibleLines.size(), false);
        final TextInputEditText input = (TextInputEditText) field.getEditText();
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        AppFont.applyTo(input);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        LinearLayout container = new LinearLayout(dialogContext);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle(R.string.jump_to_line)
                .setView(container)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null);
        AlertDialog dialog = DialogUtil.showHorizontal(builder);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            CharSequence text = input.getText();
            if (TextUtils.isEmpty(text)) {
                field.setError(getString(R.string.enter_line_to_jump_to));
                return;
            }
            try {
                int line = Integer.parseInt(text.toString().trim());
                if (line < 1 || line > visibleLines.size()) throw new NumberFormatException();
                scrollToDiffLine(line - 1);
                dialog.dismiss();
            } catch (NumberFormatException e) {
                field.setError(getString(R.string.value_is_out_of_range));
            }
        });
    }

    private void scrollToDiffLine(int index) {
        if (index < 0 || index >= visibleLines.size()) return;
        if (!isUnified()) {
            LineDiff row = visibleLines.get(index);
            int targetNum = row.oldNumber > 0 ? row.oldNumber : row.newNumber;
            if (targetNum > 0) {
                diffCanvasView.scrollToLineNumber(targetNum);
            }
            return;
        }
        if (diffListView.getLayoutManager() instanceof LinearLayoutManager lm) {
            lm.scrollToPositionWithOffset(index, 0);
        } else {
            diffListView.scrollToPosition(index);
        }
    }

    // ==========================================
    // Difference navigation
    // ==========================================

    /** Scrolls to the first difference below the top of the view, wrapping to the start. */
    private void gotoNextDifference() {
        if (!isUnified()) {
            if (diffHunkIndices.isEmpty()) return;
            currentDiffHunkCursor = (currentDiffHunkCursor + 1) % diffHunkIndices.size();
            diffCanvasView.scrollToHunk(diffHunkIndices.get(currentDiffHunkCursor));
            updateDiffCounterSubtitle();
            return;
        }
        if (diffPositions.isEmpty()) return;
        int first = firstVisibleDiffLine();
        for (int position : diffPositions) {
            if (position > first) {
                scrollToDiffLine(position);
                return;
            }
        }
        scrollToDiffLine(diffPositions.get(0));
    }

    /** Scrolls to the last difference above the top of the view, wrapping to the end. */
    private void gotoPreviousDifference() {
        if (!isUnified()) {
            if (diffHunkIndices.isEmpty()) return;
            currentDiffHunkCursor = currentDiffHunkCursor <= 0
                    ? diffHunkIndices.size() - 1
                    : currentDiffHunkCursor - 1;
            diffCanvasView.scrollToHunk(diffHunkIndices.get(currentDiffHunkCursor));
            updateDiffCounterSubtitle();
            return;
        }
        if (diffPositions.isEmpty()) return;
        int first = firstVisibleDiffLine();
        for (int i = diffPositions.size() - 1; i >= 0; i--) {
            int position = diffPositions.get(i);
            if (position < first) {
                scrollToDiffLine(position);
                return;
            }
        }
        scrollToDiffLine(diffPositions.get(diffPositions.size() - 1));
    }

    private void updateDiffCounterSubtitle() {
        ActionBar bar = getSupportActionBar();
        if (bar == null) return;
        String base = (names2 != null && !names2.isEmpty()) ? (names1 + " ⟷ " + names2) : names1;
        if (currentDiffHunkCursor >= 0 && !diffHunkIndices.isEmpty()) {
            bar.setSubtitle("[" + (currentDiffHunkCursor + 1) + "/" + diffHunkIndices.size() + "]  " + base);
        } else {
            bar.setSubtitle(base);
        }
    }

    private int firstVisibleDiffLine() {
        if (diffListView.getLayoutManager() instanceof LinearLayoutManager lm) {
            return lm.findFirstVisibleItemPosition();
        }
        return 0;
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // Explicit keys because install is async and the unified scroll
        // position lives in filtered space; viewMode/wordWrap are
        // prefs-persisted and deliberately not bundled.
        outState.putString(KEY_FILTER,
                filterMode != null ? filterMode.name() : LineFilterMode.ALL.name());
        outState.putString(KEY_IGNORE,
                ignoreMode != null ? ignoreMode.name() : LineIgnoreMode.NONE.name());
        int scrollPos = isUnified() ? firstVisibleDiffLine() : -1;
        outState.putInt(KEY_SCROLL_POS, scrollPos);
        int offset = 0;
        if (scrollPos >= 0 && diffListView != null
                && diffListView.getLayoutManager() instanceof LinearLayoutManager lm
                && lm.getChildAt(0) != null) {
            offset = lm.getChildAt(0).getTop() - diffListView.getPaddingTop();
        }
        outState.putInt(KEY_SCROLL_OFFSET, offset);
        outState.putInt(KEY_HUNK_CURSOR, currentDiffHunkCursor);
    }

    // ==========================================
    // Export
    // ==========================================

    /** Opens the system save picker for a unified .diff of the current comparison. */
    private void exportDiff() {
        if (textLeft == null || textRight == null || !hasDifferences()) {
            feedback(R.string.nothing_to_export);
            return;
        }
        pendingExportName = suggestedDiffName();
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, pendingExportName);
        startActivityForResult(intent, REQUEST_EXPORT_DIFF);
    }

    private boolean hasDifferences() {
        for (LineDiff line : diffLines) {
            if (line.tag != DiffRow.Tag.EQUAL) return true;
        }
        return false;
    }

    private String suggestedDiffName() {
        return compareRules.suggestedTextDiffName(names1, names2);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_EXPORT_DIFF || resultCode != RESULT_OK
                || data == null || data.getData() == null) return;
        android.net.Uri target = data.getData();
        List<LineDiff> rows = new ArrayList<>(diffLines);
        List<String> left = textLeft.lines;
        List<String> right = textRight.lines;
        Intent intent = getIntent();
        String oldName = intent.getStringExtra("file1");
        String newName = intent.getStringExtra("file2");
        progressBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            try {
                String diff = textCompare.toUnifiedDiff(rows, left, right, oldName, newName,
                        textLeft.endsWithNewline, textRight.endsWithNewline);
                try (OutputStream out = getContentResolver().openOutputStream(target)) {
                    if (out == null) throw new java.io.IOException("Provider returned no output stream");
                    out.write(diff.getBytes(StandardCharsets.UTF_8));
                }
                AppExecutors.runOnUiIfAlive(CompareTextActivity.this, () -> {
                    progressBar.setVisibility(View.GONE);
                    feedback(getString(R.string.exported_to_X, pendingExportName));
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(CompareTextActivity.this, () -> {
                    progressBar.setVisibility(View.GONE);
                    new ErrorUtil(CompareTextActivity.this).showError(e);
                });
            }
        });
    }

    // ==========================================
    // Menu
    // ==========================================

    @Override
    protected String getMinimizeTitle() {
        String detail = toolbar != null && toolbar.getSubtitle() != null
                ? toolbar.getSubtitle().toString()
                : MinimizedEditors.formatTitle(names1, names2);
        return MinimizedEditors.composeLabel(this, R.string.compare_text, detail);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        if (textLeft == null || textRight == null) return null;
        int scrollPos = isUnified() ? firstVisibleDiffLine() : -1;
        boolean searchVisible = searchBar != null && searchBar.getVisibility() == View.VISIBLE;
        String searchText = searchInput != null && searchInput.getText() != null
                ? searchInput.getText().toString() : "";
        return new ParkedCompareTextState(
                textLeft,
                textRight,
                new ArrayList<>(diffLines),
                ignoreMode,
                filterMode,
                matchCase,
                viewMode,
                wordWrap,
                activeSearchQuery,
                lastSearchIndex,
                scrollPos,
                currentDiffHunkCursor,
                searchVisible,
                searchText);
    }

    private static final class ParkedCompareTextState implements MinimizedEditors.ParkedState {
        final LoadedText textLeft;
        final LoadedText textRight;
        final List<LineDiff> diffLines;
        final LineIgnoreMode ignoreMode;
        final LineFilterMode filterMode;
        final boolean matchCase;
        final ViewMode viewMode;
        final boolean wordWrap;
        final String activeSearchQuery;
        final int lastSearchIndex;
        final int scrollPos;
        final int hunkCursor;
        final boolean searchBarVisible;
        final String searchInputText;

        ParkedCompareTextState(LoadedText textLeft,
                               LoadedText textRight,
                               List<LineDiff> diffLines,
                               LineIgnoreMode ignoreMode,
                               LineFilterMode filterMode,
                               boolean matchCase,
                               ViewMode viewMode,
                               boolean wordWrap,
                               String activeSearchQuery,
                               int lastSearchIndex,
                               int scrollPos,
                               int hunkCursor,
                               boolean searchBarVisible,
                               String searchInputText) {
            this.textLeft = textLeft;
            this.textRight = textRight;
            this.diffLines = diffLines;
            this.ignoreMode = ignoreMode;
            this.filterMode = filterMode;
            this.matchCase = matchCase;
            this.viewMode = viewMode;
            this.wordWrap = wordWrap;
            this.activeSearchQuery = activeSearchQuery;
            this.lastSearchIndex = lastSearchIndex;
            this.scrollPos = scrollPos;
            this.hunkCursor = hunkCursor;
            this.searchBarVisible = searchBarVisible;
            this.searchInputText = searchInputText;
        }

        @Override
        public void discard() {
            diffLines.clear();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_compare_text, menu);
        if (toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(toolbar,
                    () -> MinimizedEditors.minimize(this, getMinimizeTitle()));
        }
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem auto = menu.findItem(R.id.action_view_auto);
        MenuItem side = menu.findItem(R.id.action_view_side);
        MenuItem unified = menu.findItem(R.id.action_view_unified);
        if (auto != null) auto.setChecked(viewMode == ViewMode.AUTO);
        if (side != null) side.setChecked(viewMode == ViewMode.SIDE_BY_SIDE);
        if (unified != null) unified.setChecked(viewMode == ViewMode.UNIFIED);

        MenuItem ignoreNone = menu.findItem(R.id.action_ignore_none);
        MenuItem ignoreTrim = menu.findItem(R.id.action_ignore_trim);
        MenuItem ignoreWs = menu.findItem(R.id.action_ignore_whitespace);
        MenuItem ignoreWsEmpty = menu.findItem(R.id.action_ignore_whitespace_empty);
        if (ignoreNone != null) ignoreNone.setChecked(ignoreMode == LineIgnoreMode.NONE);
        if (ignoreTrim != null) ignoreTrim.setChecked(ignoreMode == LineIgnoreMode.TRIM);
        if (ignoreWs != null) ignoreWs.setChecked(ignoreMode == LineIgnoreMode.WHITESPACE);
        if (ignoreWsEmpty != null) ignoreWsEmpty.setChecked(ignoreMode == LineIgnoreMode.WHITESPACE_EMPTY);

        MenuItem filterAll = menu.findItem(R.id.action_filter_all);
        MenuItem filterDiff = menu.findItem(R.id.action_filter_differences);
        MenuItem filterSame = menu.findItem(R.id.action_filter_same);
        if (filterAll != null) filterAll.setChecked(filterMode == LineFilterMode.ALL);
        if (filterDiff != null) filterDiff.setChecked(filterMode == LineFilterMode.DIFFERENT);
        if (filterSame != null) filterSame.setChecked(filterMode == LineFilterMode.SAME);

        MenuItem match = menu.findItem(R.id.action_match_case);
        if (match != null) match.setChecked(matchCase);
        MenuItem wrap = menu.findItem(R.id.action_word_wrap);
        if (wrap != null) wrap.setChecked(wordWrap);

        MenuItem prevDiff = menu.findItem(R.id.action_prev_diff);
        MenuItem nextDiff = menu.findItem(R.id.action_next_diff);
        if (prevDiff != null) prevDiff.setEnabled(!diffPositions.isEmpty());
        if (nextDiff != null) nextDiff.setEnabled(!diffPositions.isEmpty());
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            finish();
            return true;
        }
        if (id == R.id.action_compare_text_exit) {
            finish();
            return true;
        }
        if (id == R.id.action_view_auto) {
            item.setChecked(true);
            setViewMode(ViewMode.AUTO);
            return true;
        }
        if (id == R.id.action_view_side) {
            item.setChecked(true);
            setViewMode(ViewMode.SIDE_BY_SIDE);
            return true;
        }
        if (id == R.id.action_view_unified) {
            item.setChecked(true);
            setViewMode(ViewMode.UNIFIED);
            return true;
        }
        if (id == R.id.action_ignore_none) {
            item.setChecked(true);
            setIgnoreMode(LineIgnoreMode.NONE);
            return true;
        }
        if (id == R.id.action_ignore_trim) {
            item.setChecked(true);
            setIgnoreMode(LineIgnoreMode.TRIM);
            return true;
        }
        if (id == R.id.action_ignore_whitespace) {
            item.setChecked(true);
            setIgnoreMode(LineIgnoreMode.WHITESPACE);
            return true;
        }
        if (id == R.id.action_ignore_whitespace_empty) {
            item.setChecked(true);
            setIgnoreMode(LineIgnoreMode.WHITESPACE_EMPTY);
            return true;
        }
        if (id == R.id.action_match_case) {
            matchCase = !matchCase;
            item.setChecked(matchCase);
            rebuildDiff();
            return true;
        }
        if (id == R.id.action_word_wrap) {
            wordWrap = !wordWrap;
            item.setChecked(wordWrap);
            getSharedPreferences(PREF_FILE, MODE_PRIVATE).edit()
                    .putBoolean(PREF_WORD_WRAP, wordWrap).apply();
            if (selectionOverlay != null) selectionOverlay.clearSelection();
            diffCanvasView.setWordWrap(wordWrap);
            if (diffScroll != null) diffScroll.setWordWrap(wordWrap);
            diffAdapter.notifyDataSetChanged();
            return true;
        }
        if (id == R.id.action_filter_all) {
            item.setChecked(true);
            setFilterMode(LineFilterMode.ALL);
            return true;
        }
        if (id == R.id.action_filter_differences) {
            item.setChecked(true);
            setFilterMode(LineFilterMode.DIFFERENT);
            return true;
        }
        if (id == R.id.action_filter_same) {
            item.setChecked(true);
            setFilterMode(LineFilterMode.SAME);
            return true;
        }
        if (id == R.id.action_export_diff) {
            exportDiff();
            return true;
        }
        if (id == R.id.action_diff_search) {
            openSearchBar();
            return true;
        }
        if (id == R.id.action_diff_jump) {
            showJumpDialog();
            return true;
        }
        if (id == R.id.action_prev_diff) {
            gotoPreviousDifference();
            return true;
        }
        if (id == R.id.action_next_diff) {
            gotoNextDifference();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void setViewMode(ViewMode mode) {
        viewMode = mode;
        getSharedPreferences(PREF_FILE, MODE_PRIVATE).edit()
                .putString(PREF_VIEW_MODE, mode.name()).apply();
        if (selectionOverlay != null) selectionOverlay.clearSelection();
        diffAdapter.setUnified(isUnified());
        if (diffScroll != null) {
            diffScroll.resetScroll();
        }
        diffAdapter.notifyDataSetChanged();
        syncActiveViewVisibility();
        invalidateOptionsMenu();
    }

    private void setIgnoreMode(LineIgnoreMode mode) {
        ignoreMode = mode;
        if (selectionOverlay != null) selectionOverlay.clearSelection();
        invalidateOptionsMenu();
        rebuildDiff();
    }

    private void setFilterMode(LineFilterMode mode) {
        filterMode = mode;
        if (selectionOverlay != null) selectionOverlay.clearSelection();
        invalidateOptionsMenu();
        applyFilter();
    }

    private void rebuildDiff() {
        if (textLeft == null || textRight == null) return;
        if (selectionOverlay != null) selectionOverlay.clearSelection();
        progressBar.setVisibility(View.VISIBLE);
        diffCanvasView.setVisibility(View.GONE);
        if (diffListWrap != null) diffListWrap.setVisibility(View.GONE);
        else diffListView.setVisibility(View.GONE);
        AppExecutors.io().execute(() -> {
            try {
                // Only the engine options change here, so the raw text is reused.
                final List<LineDiff> built = buildDiff();
                AppExecutors.runOnUiIfAlive(CompareTextActivity.this, () -> {
                    diffLines.clear();
                    diffLines.addAll(built);
                    applyFilter();
                    progressBar.setVisibility(View.GONE);
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(CompareTextActivity.this, () -> {
                    progressBar.setVisibility(View.GONE);
                    syncActiveViewVisibility();
                    new ErrorUtil(CompareTextActivity.this).showError(e);
                });
            }
        });
    }

    // ==========================================
    // Adapter
    // ==========================================

    private final class DiffAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

        private static final int TYPE_SIDE = 0;
        private static final int TYPE_UNIFIED = 1;
        private boolean unified;

        void setUnified(boolean unified) {
            this.unified = unified;
        }

        @Override
        public int getItemViewType(int position) {
            return unified ? TYPE_UNIFIED : TYPE_SIDE;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == TYPE_UNIFIED) {
                return new UnifiedHolder(inflater.inflate(R.layout.item_dex_diff_unified, parent, false));
            }
            return new SideHolder(inflater.inflate(R.layout.item_dex_diff_side, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            LineDiff line = visibleLines.get(position);
            if (holder instanceof SideHolder side) {
                side.numOld.setText(line.oldNumber == 0 ? "" : String.valueOf(line.oldNumber));
                side.numNew.setText(line.newNumber == 0 ? "" : String.valueOf(line.newNumber));
                side.old.setText(DualDiffCanvasView.sanitizeDisplayText(line.oldLine));
                side.newText.setText(DualDiffCanvasView.sanitizeDisplayText(line.newLine));
                side.old.setBackgroundColor(backgroundColor(line.tag, true));
                side.newText.setBackgroundColor(backgroundColor(line.tag, false));
                side.old.setHorizontallyScrolling(!wordWrap);
                side.newText.setHorizontallyScrolling(!wordWrap);
            } else if (holder instanceof UnifiedHolder unifiedHolder) {
                bindUnified(unifiedHolder, line, position);
                int containerW = diffListView != null ? diffListView.getWidth() : 0;
                DiffHorizontalScrollController.applyUnifiedZoom(
                        unifiedHolder.numOld, unifiedHolder.markerOld, unifiedHolder.textOld,
                        unifiedHolder.numNew, unifiedHolder.markerNew, unifiedHolder.textNew,
                        zoomScale, containerW, maxUnifiedLineNumber);
                unifiedHolder.textOld.setHorizontallyScrolling(!wordWrap);
                unifiedHolder.textNew.setHorizontallyScrolling(!wordWrap);
                int scrollX = diffScroll != null ? diffScroll.getScrollX() : 0;
                if (unifiedHolder.textOld.getScrollX() != scrollX) unifiedHolder.textOld.scrollTo(scrollX, 0);
                if (unifiedHolder.textNew.getScrollX() != scrollX) unifiedHolder.textNew.scrollTo(scrollX, 0);
            }
        }

        void refreshVisibleSelection(@NonNull RecyclerView rv) {
            for (int i = 0; i < rv.getChildCount(); i++) {
                RecyclerView.ViewHolder holder = rv.getChildViewHolder(rv.getChildAt(i));
                int position = holder.getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION || position >= visibleLines.size()) continue;
                LineDiff line = visibleLines.get(position);
                if (holder instanceof UnifiedHolder unifiedHolder) {
                    if (unifiedHolder.rowOld.getVisibility() == View.VISIBLE) {
                        applyLineSelection(unifiedHolder.textOld, line.oldLine, position, 0);
                    }
                    if (unifiedHolder.rowNew.getVisibility() == View.VISIBLE) {
                        applyLineSelection(unifiedHolder.textNew, line.newLine, position, 1);
                    }
                }
            }
        }

        private void applyLineSelection(TextView tv, String rawText, int row, int subLine) {
            String text = DualDiffCanvasView.sanitizeDisplayText(rawText);
            int[] range = selectionOverlay == null
                    ? null
                    : selectionOverlay.getLineSelectionRange(
                            row, DiffColumnSelection.SIDE_UNIFIED, subLine, text.length());
            if (range == null || range[0] >= range[1]) {
                if (tv.getText() instanceof Spannable || !TextUtils.equals(tv.getText(), text)) {
                    tv.setText(text);
                }
                return;
            }
            SpannableString ss = new SpannableString(text);
            ss.setSpan(new BackgroundColorSpan(selectionHighlightColor), range[0], range[1],
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tv.setText(ss, TextView.BufferType.SPANNABLE);
        }

        private int backgroundColor(DiffRow.Tag tag, boolean oldSide) {
            switch (tag) {
                case DELETE -> {
                    return oldSide ? BG_DELETED : 0;
                }
                case INSERT -> {
                    return oldSide ? 0 : BG_INSERTED;
                }
                case CHANGE -> {
                    return oldSide ? BG_DELETED : BG_INSERTED;
                }
                default -> {
                    return 0;
                }
            }
        }

        private void bindUnified(UnifiedHolder holder, LineDiff line, int position) {
            switch (line.tag) {
                case EQUAL -> {
                    showOld(holder, line, position, "", 0);
                    holder.rowNew.setVisibility(View.GONE);
                }
                case DELETE -> {
                    showOld(holder, line, position, "-", BG_DELETED);
                    holder.rowNew.setVisibility(View.GONE);
                }
                case INSERT -> {
                    holder.rowOld.setVisibility(View.GONE);
                    showNew(holder, line, position, "+", BG_INSERTED);
                }
                default -> {
                    showOld(holder, line, position, "-", BG_DELETED);
                    showNew(holder, line, position, "+", BG_INSERTED);
                }
            }
        }

        private void showOld(UnifiedHolder holder, LineDiff line, int position, String marker, int background) {
            holder.rowOld.setVisibility(View.VISIBLE);
            holder.numOld.setText(line.oldNumber == 0 ? "" : String.valueOf(line.oldNumber));
            holder.markerOld.setText(marker);
            applyLineSelection(holder.textOld, line.oldLine, position, 0);
            holder.rowOld.setBackgroundColor(background);
        }

        private void showNew(UnifiedHolder holder, LineDiff line, int position, String marker, int background) {
            holder.rowNew.setVisibility(View.VISIBLE);
            holder.numNew.setText(line.newNumber == 0 ? "" : String.valueOf(line.newNumber));
            holder.markerNew.setText(marker);
            applyLineSelection(holder.textNew, line.newLine, position, 1);
            holder.rowNew.setBackgroundColor(background);
        }

        @Override
        public int getItemCount() {
            return visibleLines.size();
        }

        class SideHolder extends RecyclerView.ViewHolder {
            final TextView numOld;
            final TextView old;
            final TextView numNew;
            final TextView newText;

            SideHolder(View view) {
                super(view);
                numOld = view.findViewById(R.id.side_num_old);
                old = view.findViewById(R.id.side_old);
                numNew = view.findViewById(R.id.side_num_new);
                newText = view.findViewById(R.id.side_new);
            }
        }

        class UnifiedHolder extends RecyclerView.ViewHolder {
            final View rowOld;
            final View rowNew;
            final TextView numOld;
            final TextView markerOld;
            final TextView textOld;
            final TextView numNew;
            final TextView markerNew;
            final TextView textNew;

            UnifiedHolder(View view) {
                super(view);
                rowOld = view.findViewById(R.id.unified_row_old);
                rowNew = view.findViewById(R.id.unified_row_new);
                numOld = view.findViewById(R.id.unified_num_old);
                markerOld = view.findViewById(R.id.unified_marker_old);
                textOld = view.findViewById(R.id.unified_text_old);
                numNew = view.findViewById(R.id.unified_num_new);
                markerNew = view.findViewById(R.id.unified_marker_new);
                textNew = view.findViewById(R.id.unified_text_new);
            }
        }
    }

    private DiffSelectionOverlayView.Host createSelectionHost() {
        return new DiffSelectionOverlayView.Host() {
            @Override
            public int getRowCount() {
                return visibleLines.size();
            }

            @Override
            public boolean isUnifiedMode() {
                return true;
            }

            @Override
            public boolean isLineAvailable(int row, int side, int subLine) {
                if (row < 0 || row >= visibleLines.size() || side != DiffColumnSelection.SIDE_UNIFIED) {
                    return false;
                }
                DiffRow.Tag tag = visibleLines.get(row).tag;
                if (tag == DiffRow.Tag.EQUAL || tag == DiffRow.Tag.DELETE) return subLine == 0;
                if (tag == DiffRow.Tag.INSERT) return subLine == 1;
                return subLine == 0 || subLine == 1;
            }

            @NonNull
            @Override
            public String getLineText(int row, int side, int subLine) {
                if (row < 0 || row >= visibleLines.size()) return "";
                LineDiff line = visibleLines.get(row);
                String txt = subLine == 1 ? line.newLine : line.oldLine;
                return DualDiffCanvasView.sanitizeDisplayText(txt);
            }

            @Nullable
            @Override
            public TextView findRowTextView(@NonNull RecyclerView.ViewHolder holder, int side, int subLine) {
                if (holder instanceof DiffAdapter.UnifiedHolder u) {
                    return subLine == 1 ? u.textNew : u.textOld;
                }
                return null;
            }

            @Override
            public int detectSideAt(@NonNull RecyclerView.ViewHolder holder, float xInRecycler) {
                return DiffColumnSelection.SIDE_UNIFIED;
            }

            @Override
            public int detectSubLineAt(@NonNull RecyclerView.ViewHolder holder, int side, float yInRecycler) {
                if (holder instanceof DiffAdapter.UnifiedHolder u) {
                    if (u.rowNew.getVisibility() != View.VISIBLE) return 0;
                    if (u.rowOld.getVisibility() != View.VISIBLE) return 1;
                    float splitY = u.itemView.getTop() + u.rowOld.getBottom();
                    return yInRecycler <= splitY ? 0 : 1;
                }
                return 0;
            }

            @Override
            public void refreshVisibleSelection() {
                diffAdapter.refreshVisibleSelection(diffListView);
            }

            @Override
            public void onCopySelected(@NonNull String text) {
                copyTextWithNotice(text, getString(R.string.copied_to_clipboard, getString(android.R.string.copy)));
            }

            @Override
            public void onShareSelected(@NonNull String text) {
                Intent share = new Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, text);
                startActivity(Intent.createChooser(share, getString(R.string.share)));
            }
        };
    }

    private void showSideLineActionsDialog(boolean leftPane, int lineIndex, int lineNumber,
                                           @NonNull String sanitizedLine, int hunkIndex) {
        if (isFinishing() || isDestroyed()) return;
        List<String> sideLines = leftPane ? rawLeftPaneLines : rawRightPaneLines;
        String exactLine = (lineIndex >= 0 && lineIndex < sideLines.size())
                ? sideLines.get(lineIndex) : sanitizedLine;
        TextDiffHunk hunk = (hunkIndex >= 0 && hunkIndex < visibleHunks.size())
                ? visibleHunks.get(hunkIndex) : null;
        boolean hasDiffBlock = hunk != null && hunk.tag != DiffRow.Tag.EQUAL;
        String blockText = exactLine;
        if (hasDiffBlock) {
            int start = Math.max(0, leftPane ? hunk.leftStart : hunk.rightStart);
            int end = Math.min(sideLines.size(), leftPane ? hunk.leftEnd : hunk.rightEnd);
            if (end > start) {
                StringBuilder sb = new StringBuilder();
                for (int i = start; i < end; i++) {
                    if (i > start) sb.append('\n');
                    sb.append(sideLines.get(i));
                }
                blockText = sb.toString();
            } else {
                hasDiffBlock = false;
            }
        }
        String sideLabel = leftPane ? names1 : names2;
        String title = TextUtils.isEmpty(sideLabel) ? getString(R.string.compare_text) : sideLabel;
        final boolean showBlockOption = hasDiffBlock;
        final String finalBlockText = blockText;
        List<String> labels = new ArrayList<>(3);
        labels.add(getString(R.string.copy_line));
        if (showBlockOption) {
            labels.add(getString(R.string.copy_diff));
        }
        labels.add(getString(R.string.select_copy_text));

        AlertDialog dialog = BaseDialog.builder(this)
                .setTitle(title)
                .setItems(labels.toArray(new CharSequence[0]), (d, which) -> {
                    if (which == 0) {
                        copyTextWithNotice(exactLine,
                                getString(R.string.copied_to_clipboard, getString(R.string.copy_line)));
                    } else if (showBlockOption && which == 1) {
                        copyTextWithNotice(finalBlockText,
                                getString(R.string.copied_to_clipboard, getString(R.string.copy_diff)));
                    } else {
                        showSelectableTextDialog(showBlockOption ? finalBlockText : exactLine, title);
                    }
                })
                .show();
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
    }

    private void showSelectableTextDialog(@NonNull String content, @NonNull String title) {
        if (isFinishing() || isDestroyed()) return;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        TextView tv = new TextView(dialogContext);
        int pad = Math.round(12 * getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad, pad, pad);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(11f);
        tv.setTextColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, 0xFFFFFFFF));
        tv.setTextIsSelectable(true);
        tv.setText(new SpannableString(content), TextView.BufferType.SPANNABLE);

        HorizontalScrollView hScroll = new HorizontalScrollView(dialogContext);
        hScroll.setFillViewport(true);
        hScroll.addView(tv);
        ScrollView vScroll = new ScrollView(dialogContext);
        vScroll.addView(hScroll);

        AlertDialog dialog = builder
                .setTitle(title)
                .setView(vScroll)
                .setNeutralButton(R.string.translation_select_all, null)
                .setPositiveButton(android.R.string.copy, (d, w) -> {
                    int start = tv.getSelectionStart();
                    int end = tv.getSelectionEnd();
                    CharSequence text = tv.getText();
                    String toCopy = (start >= 0 && end > start && text != null)
                            ? text.subSequence(start, end).toString()
                            : (text != null ? text.toString() : "");
                    copyTextWithNotice(toCopy,
                            getString(R.string.copied_to_clipboard, getString(android.R.string.copy)));
                })
                .setNegativeButton(R.string.close, null)
                .show();
        DialogUtil.keepButtonsHorizontal(dialog);
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            tv.requestFocus();
            CharSequence text = tv.getText();
            if (text instanceof Spannable sp) {
                Selection.selectAll(sp);
            }
        });
    }

    private void copyTextWithNotice(@NonNull String text, @NonNull String notice) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("text_compare", text));
        }
        feedback(notice);
    }

    @Override
    public void onBackPressed() {
        if (selectionOverlay != null && selectionOverlay.hasActiveSelection()) {
            selectionOverlay.clearSelection();
            return;
        }
        super.onBackPressed();
    }

    private void persistZoomScale(float scale) {
        getSharedPreferences(PREF_FILE, MODE_PRIVATE).edit()
                .putFloat(PREF_ZOOM_SCALE, scale).apply();
    }

    private void applyZoomToVisibleUnifiedRows(float scale) {
        if (diffListView == null) return;
        int containerW = diffListView.getWidth();
        int count = diffListView.getChildCount();
        for (int i = 0; i < count; i++) {
            RecyclerView.ViewHolder holder = diffListView.getChildViewHolder(diffListView.getChildAt(i));
            if (holder instanceof DiffAdapter.UnifiedHolder u) {
                DiffHorizontalScrollController.applyUnifiedZoom(
                        u.numOld, u.markerOld, u.textOld,
                        u.numNew, u.markerNew, u.textNew,
                        scale, containerW, maxUnifiedLineNumber);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (diffScroll != null) diffScroll.destroy();
    }
}
