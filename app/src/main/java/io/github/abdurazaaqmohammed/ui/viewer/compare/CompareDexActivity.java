package io.github.abdurazaaqmohammed.ui.viewer.compare;

import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;


import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.text.Selection;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.OverScroller;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.difflib.text.DiffRow;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.util.MinimizedEditors;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffColumnSelection;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffMinimapScrollerView;
import io.github.abdurazaaqmohammed.ui.editor.diff.DiffSelectionOverlayView;
import io.github.abdurazaaqmohammed.ui.common.base.BaseActivity;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;
import io.github.abdurazaaqmohammed.ui.editor.core.EditorLongPressHints;
import io.github.abdurazaaqmohammed.ui.editor.core.FilePickerDialog;
import io.github.abdurazaaqmohammed.domain.files.FileSorting;
import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscCompareOptions;
import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscCompareSession;
import io.github.abdurazaaqmohammed.domain.compare.arsc.ArscComparedEntry;
import io.github.abdurazaaqmohammed.domain.compare.core.CompareProgress;
import io.github.abdurazaaqmohammed.domain.compare.core.EntryTextSource;
import io.github.abdurazaaqmohammed.domain.compare.core.LineDiff;
import io.github.abdurazaaqmohammed.domain.compare.core.LineIgnoreMode;
import io.github.abdurazaaqmohammed.domain.compare.dex.ComparedClass;
import io.github.abdurazaaqmohammed.domain.compare.dex.DexCompareOptions;
import io.github.abdurazaaqmohammed.domain.compare.dex.DexCompareSession;
import io.github.abdurazaaqmohammed.domain.compare.dex.MtcrExportRequest;
import io.github.abdurazaaqmohammed.domain.compare.dex.MtcrSession;
import io.github.abdurazaaqmohammed.domain.compare.dex.PendingSaveExport;
import io.github.abdurazaaqmohammed.re.apk.ArscCompareEngine;
import io.github.abdurazaaqmohammed.re.dex.DexCompareEngine;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Compares two sets of APK/DEX files at the smali level. The first screen lists
 * the classes that were added, removed or changed; tapping one opens a side by
 * side or unified diff of its smali.
 */
public class CompareDexActivity extends BaseActivity {

    private void feedback(CharSequence message) {
        if (isFinishing() || isDestroyed()) return;
        MpFeedback.show(this, message, findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(getString(resId));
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

    public static final String EXTRA_FILES1 = "files1";
    public static final String EXTRA_FILES2 = "files2";
    public static final String EXTRA_NAMES1 = "names1";
    public static final String EXTRA_NAMES2 = "names2";
    public static final String EXTRA_IGNORE_DEBUG = "ignore_debug_info";
    public static final String EXTRA_IGNORE_OPTIMIZATIONS = "ignore_optimizations";
    public static final String EXTRA_IGNORE_REGISTERS = "ignore_register_count";
    public static final String EXTRA_IGNORE_NOP = "ignore_nop_instructions";
    public static final String EXTRA_MTCR_FILE = "mtcr_file";
    public static final String EXTRA_MODE = "compare_mode";
    public static final String EXTRA_ARSC_IGNORE_IDS = "arsc_ignore_resource_ids";
    public static final String EXTRA_ARSC_INCLUDE_TYPE_INFO = "arsc_include_type_info";
    public static final String EXTRA_ARSC_INCLUDE_STRING_POOL = "arsc_include_string_pool";

    private enum Mode {DEX, ARSC}

    private String mtcrFilePath;
    private volatile MtcrSession mtcrSession;

    private static final int FALLBACK_DIFF_ADDED = 0xFF4CAF50;
    private static final int FALLBACK_DIFF_REMOVED = 0xFFF44336;

    private int diffAddedColor;
    private int diffRemovedColor;
    private int bgDeletedColor;
    private int bgInsertedColor;

    /** Layout used by the diff view. */
    private enum ViewMode {AUTO, SIDE_BY_SIDE, UNIFIED}

    private volatile Mode mode = Mode.DEX;
    private DexCompareSession engine = ServiceLocator.get().compareDexDiff().createSession();
    private ArscCompareSession arscEngine;
    private final List<ComparedClass> allClasses = new ArrayList<>();
    private final List<ComparedClass> shownClasses = new ArrayList<>();
    private final List<LineDiff> diffLines = new ArrayList<>();
    /** Positions inside {@link #diffLines} that are actual differences. */
    private final List<Integer> diffPositions = new ArrayList<>();
    private DexCompareOptions compareOptions = new DexCompareOptions();
    private ArscCompareOptions arscOptions = new ArscCompareOptions();

    private static final String PREF_FILE = "compare_dex_prefs";
    private static final String PREF_VIEW_MODE = "view_mode";
    private static final String PREF_WORD_WRAP = "word_wrap";
    private static final String PREF_HIDE_ADDED = "hide_added";
    private static final String PREF_HIDE_REMOVED = "hide_removed";
    private static final String PREF_HIDE_CHANGED = "hide_changed";
    private static final String PREF_IGNORE_MODE = "ignore_mode";
    private static final String PREF_MATCH_CASE = "match_case";

    private static final String KEY_MODE = "dexcmp_mode";

    private static final String KEY_HIDE_ADDED = "dexcmp_hide_added";
    private static final String KEY_HIDE_REMOVED = "dexcmp_hide_removed";
    private static final String KEY_HIDE_CHANGED = "dexcmp_hide_changed";
    private static final String KEY_IGNORE = "dexcmp_ignore";
    private static final String KEY_MATCH_CASE = "dexcmp_match_case";
    private static final String KEY_DIFF_SCREEN = "dexcmp_diff_screen";
    private static final String KEY_CURRENT_TYPE = "dexcmp_current_type";
    private static final String KEY_SCROLL_POS = "dexcmp_scroll_pos";
    private static final String KEY_SCROLL_OFFSET = "dexcmp_scroll_offset";

    private boolean hideAdded;
    private boolean hideRemoved;
    private boolean hideChanged;
    private LineIgnoreMode ignoreMode = LineIgnoreMode.NONE;
    private boolean matchCase = true;
    private ViewMode viewMode = ViewMode.SIDE_BY_SIDE;
    private boolean wordWrap = true;
    private boolean restoredFromSavedState;
    private int horizontalScrollX = 0;
    private int maxLineLength = 0;
    private final Paint textMeasurePaint = new Paint();
    private OverScroller horizontalScroller;

    private final Runnable horizontalFlingRunnable = new Runnable() {
        @Override
        public void run() {
            if (horizontalScroller != null && horizontalScroller.computeScrollOffset()) {
                applyHorizontalScroll(horizontalScroller.getCurrX());
                if (diffListView != null) diffListView.postOnAnimation(this);
            } else if (selectionOverlay != null && !selectionOverlay.isDragging()) {
                selectionOverlay.revealActionMode();
            }
        }
    };

    private boolean diffScreen;
    private String currentType;
    private boolean pendingDiffScreen;
    private String pendingCurrentType;
    private int pendingScrollPos = -1;
    private int pendingScrollOffset;
    private String currentLeftSmali = "";
    private String currentRightSmali = "";
    private int lastSearchIndex = -1;

    private MaterialToolbar toolbar;
    private View listContainer;
    private View diffContainer;
    private TextView summaryView;
    private ProgressBar progressBar;
    private RecyclerView classListView;
    private RecyclerView diffListView;
    private DiffSelectionOverlayView selectionOverlay;
    private DiffMinimapScrollerView diffMinimapView;
    private int selectionHighlightColor = 0x668C7BB8;
    private TreeAdapter treeAdapter;
    private DiffAdapter diffAdapter;
    private View searchBar;
    private EditText searchInput;
    private String activeSearchQuery = "";
    private String names1 = "";
    private String names2 = "";

    public static Intent intent(Context context, List<File> files1, List<File> files2) {
        ArrayList<String> paths1 = new ArrayList<>();
        ArrayList<String> paths2 = new ArrayList<>();
        ArrayList<String> names1 = new ArrayList<>();
        ArrayList<String> names2 = new ArrayList<>();
        for (File file : files1) {
            paths1.add(file.getAbsolutePath());
            names1.add(file.getName());
        }
        for (File file : files2) {
            paths2.add(file.getAbsolutePath());
            names2.add(file.getName());
        }
        return new Intent(context, CompareDexActivity.class)
                .putStringArrayListExtra(EXTRA_FILES1, paths1)
                .putStringArrayListExtra(EXTRA_FILES2, paths2)
                .putStringArrayListExtra(EXTRA_NAMES1, names1)
                .putStringArrayListExtra(EXTRA_NAMES2, names2);
    }

    public static Intent intentForDiffFile(Context context, File file) {
        return new Intent(context, CompareDexActivity.class)
                .putExtra(EXTRA_MTCR_FILE, file.getAbsolutePath());
    }

    /** Same as {@link #intent(Context, List, List)} plus the ignore options. */
    public static Intent intent(Context context, List<File> files1, List<File> files2,
                                DexCompareEngine.Options options) {
        DexCompareOptions domainOptions = options == null ? null : new DexCompareOptions(
                options.ignoreDebugInfo, options.ignoreOptimizations,
                options.ignoreRegisterCount, options.ignoreNopInstructions);
        return intentWithOptions(context, files1, files2, domainOptions);
    }

    public static Intent intentWithOptions(Context context, List<File> files1, List<File> files2,
                                    DexCompareOptions options) {
        Intent intent = intent(context, files1, files2);
        if (options != null) {
            intent.putExtra(EXTRA_IGNORE_DEBUG, options.ignoreDebugInfo)
                    .putExtra(EXTRA_IGNORE_OPTIMIZATIONS, options.ignoreOptimizations)
                    .putExtra(EXTRA_IGNORE_REGISTERS, options.ignoreRegisterCount)
                    .putExtra(EXTRA_IGNORE_NOP, options.ignoreNopInstructions);
        }
        return intent;
    }

    /** Launches the comparator in ARSC mode for two compiled {@code .arsc} or APK/ZIP files. */
    public static Intent intentForArsc(Context context, File file1, File file2,
                                       @Nullable String label1, @Nullable String label2,
                                       @Nullable ArscCompareEngine.Options options) {
        ArrayList<String> paths1 = new ArrayList<>();
        ArrayList<String> paths2 = new ArrayList<>();
        ArrayList<String> names1 = new ArrayList<>();
        ArrayList<String> names2 = new ArrayList<>();
        paths1.add(file1.getAbsolutePath());
        paths2.add(file2.getAbsolutePath());
        names1.add(TextUtils.isEmpty(label1) ? file1.getName() : label1);
        names2.add(TextUtils.isEmpty(label2) ? file2.getName() : label2);
        Intent intent = new Intent(context, CompareDexActivity.class)
                .putExtra(EXTRA_MODE, "arsc")
                .putStringArrayListExtra(EXTRA_FILES1, paths1)
                .putStringArrayListExtra(EXTRA_FILES2, paths2)
                .putStringArrayListExtra(EXTRA_NAMES1, names1)
                .putStringArrayListExtra(EXTRA_NAMES2, names2);
        if (options != null) {
            intent.putExtra(EXTRA_ARSC_IGNORE_IDS, options.ignoreResourceIds)
                    .putExtra(EXTRA_ARSC_INCLUDE_TYPE_INFO, options.includeTypeInfo)
                    .putExtra(EXTRA_ARSC_INCLUDE_STRING_POOL, options.includeStringPool);
        }
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        diffAddedColor = MaterialColors.getColor(this, R.attr.diffAdded, FALLBACK_DIFF_ADDED);
        diffRemovedColor = MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorError, FALLBACK_DIFF_REMOVED);
        bgDeletedColor = ColorUtils.setAlphaComponent(diffRemovedColor, 0x33);
        bgInsertedColor = ColorUtils.setAlphaComponent(diffAddedColor, 0x33);
        String rawMode = savedInstanceState != null
                ? savedInstanceState.getString(KEY_MODE)
                : getIntent().getStringExtra(EXTRA_MODE);
        if ("arsc".equalsIgnoreCase(rawMode)) {
            mode = Mode.ARSC;
        } else if (rawMode != null) {
            try {
                mode = Mode.valueOf(rawMode);
            } catch (Exception ignored) {
                mode = Mode.DEX;
            }
        }
        restoredFromSavedState = savedInstanceState != null;
        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open(PREF_FILE);
        loadFilterPrefsForCurrentMode();
        matchCase = prefs.getBoolean(PREF_MATCH_CASE, true);
        String savedIgnorePref = prefs.getString(PREF_IGNORE_MODE, LineIgnoreMode.NONE.name());
        ignoreMode = ServiceLocator.get().compareRules()
                .parseLineIgnoreMode(savedIgnorePref, LineIgnoreMode.NONE);
        String savedMode = prefs.getString(PREF_VIEW_MODE, ViewMode.SIDE_BY_SIDE.name());
        try {
            viewMode = ViewMode.valueOf(savedMode);
        } catch (Exception ignored) {
            viewMode = ViewMode.SIDE_BY_SIDE;
        }
        wordWrap = prefs.getBoolean(PREF_WORD_WRAP, true);
        if (savedInstanceState != null) {
            hideAdded = savedInstanceState.getBoolean(KEY_HIDE_ADDED, hideAdded);
            hideRemoved = savedInstanceState.getBoolean(KEY_HIDE_REMOVED, hideRemoved);
            hideChanged = savedInstanceState.getBoolean(KEY_HIDE_CHANGED, hideChanged);
            String savedIgnore = savedInstanceState.getString(KEY_IGNORE);
            if (savedIgnore != null) {
                ignoreMode = ServiceLocator.get().compareRules()
                        .parseLineIgnoreMode(savedIgnore, ignoreMode);
            }
            matchCase = savedInstanceState.getBoolean(KEY_MATCH_CASE, matchCase);
            pendingDiffScreen = savedInstanceState.getBoolean(KEY_DIFF_SCREEN, false);
            pendingCurrentType = savedInstanceState.getString(KEY_CURRENT_TYPE);
            pendingScrollPos = savedInstanceState.getInt(KEY_SCROLL_POS, -1);
            pendingScrollOffset = savedInstanceState.getInt(KEY_SCROLL_OFFSET, 0);
        }
        setContentView(R.layout.activity_compare_dex);

        toolbar = findViewById(R.id.compare_dex_toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setHomeAsUpIndicator(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
        }
        toolbar.setNavigationOnClickListener(v -> handleBack());

        listContainer = findViewById(R.id.dex_list_container);
        diffContainer = findViewById(R.id.dex_diff_container);
        summaryView = findViewById(R.id.dex_list_summary);
        progressBar = findViewById(R.id.dex_compare_progress);
        classListView = findViewById(R.id.dex_class_list);
        diffListView = findViewById(R.id.dex_diff_list);
        searchBar = findViewById(R.id.dex_search_bar);
        searchInput = findViewById(R.id.dex_search_input);

        compareOptions = new DexCompareOptions(
                getIntent().getBooleanExtra(EXTRA_IGNORE_DEBUG, false),
                getIntent().getBooleanExtra(EXTRA_IGNORE_OPTIMIZATIONS, false),
                getIntent().getBooleanExtra(EXTRA_IGNORE_REGISTERS, false),
                getIntent().getBooleanExtra(EXTRA_IGNORE_NOP, false));
        engine.setOptions(compareOptions);
        arscOptions = new ArscCompareOptions(
                getIntent().getBooleanExtra(EXTRA_ARSC_IGNORE_IDS, true),
                getIntent().getBooleanExtra(EXTRA_ARSC_INCLUDE_TYPE_INFO, true),
                getIntent().getBooleanExtra(EXTRA_ARSC_INCLUDE_STRING_POOL, false));

        treeAdapter = new TreeAdapter();
        classListView.setLayoutManager(new LinearLayoutManager(this));
        classListView.setAdapter(treeAdapter);

        textMeasurePaint.setTypeface(Typeface.MONOSPACE);
        textMeasurePaint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 11f, getResources().getDisplayMetrics()));
        horizontalScroller = new OverScroller(this);

        diffAdapter = new DiffAdapter();
        diffAdapter.setUnified(isUnified());
        diffListView.setLayoutManager(new LinearLayoutManager(this));
        diffListView.setAdapter(diffAdapter);
        setupHorizontalScroll();

        TypedValue highlightTv = new TypedValue();
        if (getTheme().resolveAttribute(android.R.attr.textColorHighlight, highlightTv, true)) {
            if (highlightTv.resourceId != 0) {
                selectionHighlightColor = androidx.core.content.ContextCompat.getColor(this, highlightTv.resourceId);
            } else if (highlightTv.data != 0) {
                selectionHighlightColor = highlightTv.data;
            }
        }
        selectionOverlay = findViewById(R.id.dex_diff_selection_overlay);
        if (selectionOverlay != null) {
            selectionOverlay.attach(diffListView, createSelectionHost());
        }
        diffMinimapView = findViewById(R.id.dex_diff_minimap);
        if (diffMinimapView != null && diffListView != null) {
            diffMinimapView.attach(diffListView);
        }

        setupSearchBar();

        names1 = joinNames(getIntent().getStringArrayListExtra(EXTRA_NAMES1));
        names2 = joinNames(getIntent().getStringArrayListExtra(EXTRA_NAMES2));
        updateListSubtitle();
        ParkedCompareDexState parked = takeParkedState(ParkedCompareDexState.class);
        if (parked != null) {
            if (parked.mode != null) mode = parked.mode;
            if (parked.engine != null) engine = parked.engine;
            engine.setOptions(compareOptions);
            arscEngine = parked.arscEngine;
            if (parked.arscOptions != null) arscOptions = parked.arscOptions;
            mtcrFilePath = parked.mtcrFilePath;
            mtcrSession = parked.mtcrSession;
            if (parked.names1 != null) names1 = parked.names1;
            if (parked.names2 != null) names2 = parked.names2;
            hideAdded = parked.hideAdded;
            hideRemoved = parked.hideRemoved;
            hideChanged = parked.hideChanged;
            ignoreMode = parked.ignoreMode;
            matchCase = parked.matchCase;
            viewMode = parked.viewMode;
            wordWrap = parked.wordWrap;
            allClasses.clear();
            allClasses.addAll(parked.allClasses);
            updateListSubtitle();
            applyFilter();
            progressBar.setVisibility(View.GONE);
            if (parked.diffScreen && parked.currentType != null) {
                diffScreen = true;
                currentType = parked.currentType;
                currentLeftSmali = parked.currentLeftSmali != null ? parked.currentLeftSmali : "";
                currentRightSmali = parked.currentRightSmali != null ? parked.currentRightSmali : "";
                diffLines.clear();
                diffLines.addAll(parked.diffLines);
                maxLineLength = 0;
                for (LineDiff l : diffLines) {
                    if (l.oldLine != null && l.oldLine.length() > maxLineLength) maxLineLength = l.oldLine.length();
                    if (l.newLine != null && l.newLine.length() > maxLineLength) maxLineLength = l.newLine.length();
                }
                diffPositions.clear();
                List<DiffRow.Tag> tags = new ArrayList<>(diffLines.size());
                for (int i = 0; i < diffLines.size(); i++) {
                    DiffRow.Tag tag = diffLines.get(i).tag;
                    tags.add(tag);
                    if (tag != DiffRow.Tag.EQUAL) diffPositions.add(i);
                }
                if (diffMinimapView != null) diffMinimapView.setDiffTags(tags);
                diffAdapter.setUnified(isUnified());
                diffAdapter.notifyDataSetChanged();
                listContainer.setVisibility(View.GONE);
                diffContainer.setVisibility(View.VISIBLE);
                diffListView.setVisibility(View.VISIBLE);
                if (actionBar != null) {
                    actionBar.setTitle(entryDisplayName(currentType));
                    actionBar.setSubtitle(null);
                }
                activeSearchQuery = parked.activeSearchQuery != null ? parked.activeSearchQuery : "";
                lastSearchIndex = parked.lastSearchIndex;
                if (parked.searchBarVisible && searchBar != null && searchInput != null) {
                    searchBar.setVisibility(View.VISIBLE);
                    if (parked.searchInputText != null) searchInput.setText(parked.searchInputText);
                }
                if (parked.scrollPos >= 0 && parked.scrollPos < diffLines.size()) {
                    scrollToLineDiff(parked.scrollPos);
                }
                invalidateOptionsMenu();
            } else if (parked.scrollPos >= 0 && parked.scrollPos < treeAdapter.getItemCount()) {
                classListView.scrollToPosition(parked.scrollPos);
            }
            return;
        }
        startCompare();
    }

    // ==========================================
    // Horizontal scrolling & word wrap
    // ==========================================

    private void applyHorizontalScroll(int scrollX) {
        horizontalScrollX = scrollX;
        if (diffListView == null) return;
        int childCount = diffListView.getChildCount();
        for (int i = 0; i < childCount; i++) {
            View child = diffListView.getChildAt(i);
            RecyclerView.ViewHolder holder = diffListView.getChildViewHolder(child);
            if (holder instanceof DiffAdapter.SideHolder side) {
                if (side.old.getScrollX() != scrollX) side.old.scrollTo(scrollX, 0);
                if (side.newText.getScrollX() != scrollX) side.newText.scrollTo(scrollX, 0);
            } else if (holder instanceof DiffAdapter.UnifiedHolder unified) {
                if (unified.textOld.getScrollX() != scrollX) unified.textOld.scrollTo(scrollX, 0);
                if (unified.textNew.getScrollX() != scrollX) unified.textNew.scrollTo(scrollX, 0);
            }
        }
        if (selectionOverlay != null) {
            selectionOverlay.invalidate();
        }
    }

    private int computeMaxScrollX() {
        if (wordWrap || maxLineLength <= 0 || diffListView == null) return 0;
        int viewWidth = diffListView.getWidth();
        if (viewWidth <= 0) return 0;
        float density = getResources().getDisplayMetrics().density;
        float charW = textMeasurePaint.measureText("M");
        float maxTextPx = maxLineLength * charW;
        int contentWidth;
        if (isUnified()) {
            contentWidth = Math.max(1, viewWidth - Math.round(54f * density));
        } else {
            contentWidth = Math.max(1, (viewWidth - Math.round(70f * density)) / 2);
        }
        int margin = Math.round(48f * density);
        return Math.max(0, Math.round(maxTextPx - contentWidth + margin));
    }

    private void setWordWrap(boolean wrap) {
        wordWrap = wrap;
        ServiceLocator.get().uiStore().open(PREF_FILE).edit()
                .putBoolean(PREF_WORD_WRAP, wordWrap).apply();
        if (wordWrap) {
            horizontalScrollX = 0;
            if (horizontalScroller != null) horizontalScroller.abortAnimation();
            if (diffListView != null) diffListView.removeCallbacks(horizontalFlingRunnable);
            applyHorizontalScroll(0);
        } else {
            horizontalScrollX = Math.min(horizontalScrollX, computeMaxScrollX());
            applyHorizontalScroll(horizontalScrollX);
        }
        diffAdapter.notifyDataSetChanged();
    }

    private void setupHorizontalScroll() {
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        final int minFlingVelocity = ViewConfiguration.get(this).getScaledMinimumFlingVelocity();
        final int maxFlingVelocity = ViewConfiguration.get(this).getScaledMaximumFlingVelocity();

        diffListView.addOnItemTouchListener(new RecyclerView.OnItemTouchListener() {
            private float downX;
            private float downY;
            private float lastX;
            private boolean isDraggingHorizontal;
            private VelocityTracker velocityTracker;

            private void recycleTracker() {
                if (velocityTracker != null) {
                    velocityTracker.recycle();
                    velocityTracker = null;
                }
            }

            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
                if (wordWrap) return false;
                if (selectionOverlay != null && selectionOverlay.isDragging()) {
                    return false;
                }

                if (velocityTracker == null) {
                    velocityTracker = VelocityTracker.obtain();
                }
                velocityTracker.addMovement(e);

                int action = e.getActionMasked();
                switch (action) {
                    case MotionEvent.ACTION_DOWN -> {
                        downX = e.getX();
                        downY = e.getY();
                        lastX = downX;
                        isDraggingHorizontal = false;
                        if (horizontalScroller != null && !horizontalScroller.isFinished()) {
                            horizontalScroller.abortAnimation();
                            rv.removeCallbacks(horizontalFlingRunnable);
                            isDraggingHorizontal = true;
                            if (selectionOverlay != null) {
                                selectionOverlay.cancelPendingGesture();
                                selectionOverlay.hideActionModeTemporarily(2500);
                            }
                            if (rv.getParent() != null) {
                                rv.getParent().requestDisallowInterceptTouchEvent(true);
                            }
                            return true;
                        }
                    }
                    case MotionEvent.ACTION_MOVE -> {
                        float dx = e.getX() - downX;
                        float dy = e.getY() - downY;
                        if (!isDraggingHorizontal) {
                            if (selectionOverlay != null && Math.hypot(dx, dy) > touchSlop * 0.5f) {
                                selectionOverlay.cancelPendingGesture();
                            }
                            if (computeMaxScrollX() > 0 && Math.abs(dx) > touchSlop * 0.75f && Math.abs(dx) > Math.abs(dy)) {
                                isDraggingHorizontal = true;
                                lastX = e.getX();
                                if (selectionOverlay != null) {
                                    selectionOverlay.cancelPendingGesture();
                                    selectionOverlay.hideActionModeTemporarily(2500);
                                }
                                if (rv.getParent() != null) {
                                    rv.getParent().requestDisallowInterceptTouchEvent(true);
                                }
                                return true;
                            }
                        }
                    }
                    case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        isDraggingHorizontal = false;
                        recycleTracker();
                    }
                }
                return isDraggingHorizontal;
            }

            @Override
            public void onTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
                if (wordWrap) return;
                if (velocityTracker == null) {
                    velocityTracker = VelocityTracker.obtain();
                }
                velocityTracker.addMovement(e);

                int action = e.getActionMasked();
                switch (action) {
                    case MotionEvent.ACTION_MOVE -> {
                        float curX = e.getX();
                        float deltaX = lastX - curX;
                        lastX = curX;
                        if (isDraggingHorizontal) {
                            int maxScroll = computeMaxScrollX();
                            int targetScroll = Math.max(0, Math.min(maxScroll, horizontalScrollX + Math.round(deltaX)));
                            if (targetScroll != horizontalScrollX) {
                                applyHorizontalScroll(targetScroll);
                            }
                        }
                    }
                    case MotionEvent.ACTION_UP -> {
                        boolean flinging = false;
                        if (isDraggingHorizontal) {
                            velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity);
                            float vx = velocityTracker.getXVelocity();
                            if (Math.abs(vx) > minFlingVelocity) {
                                int maxScroll = computeMaxScrollX();
                                horizontalScroller.fling(horizontalScrollX, 0, (int) -vx, 0, 0, maxScroll, 0, 0);
                                rv.postOnAnimation(horizontalFlingRunnable);
                                flinging = true;
                            }
                        }
                        if (!flinging && selectionOverlay != null && !selectionOverlay.isDragging()) {
                            selectionOverlay.revealActionMode();
                        }
                        isDraggingHorizontal = false;
                        recycleTracker();
                    }
                    case MotionEvent.ACTION_CANCEL -> {
                        if (selectionOverlay != null && !selectionOverlay.isDragging()) {
                            selectionOverlay.revealActionMode();
                        }
                        isDraggingHorizontal = false;
                        recycleTracker();
                    }
                }
            }

            @Override
            public void onRequestDisallowInterceptTouchEvent(boolean disallowIntercept) {
            }
        });

        diffListView.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (!wordWrap && (right - left != oldRight - oldLeft)) {
                int maxScroll = computeMaxScrollX();
                if (horizontalScrollX > maxScroll) {
                    applyHorizontalScroll(maxScroll);
                }
            }
        });
    }

    // ==========================================
    // Bottom search bar
    // ==========================================

    private void setupSearchBar() {
        findViewById(R.id.dex_search_next).setOnClickListener(v -> stepSearch(1));
        findViewById(R.id.dex_search_prev).setOnClickListener(v -> stepSearch(-1));
        findViewById(R.id.dex_search_close).setOnClickListener(v -> closeSearchBar());
        findViewById(R.id.dex_search_history).setOnClickListener(v -> showSearchHistory(v));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            stepSearch(1);
            return true;
        });
    }

    /** Shows the search bar, pre-filled with the last searched string. */
    private void openSearchBar() {
        searchBar.setVisibility(View.VISIBLE);
        List<SearchHistoryStore.Item> history =
                ServiceLocator.get().searchHistoryStore().load(SearchHistoryStore.KEY_COMPARE_DEX);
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
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
    }

    private void showSearchHistory(View anchor) {
        List<SearchHistoryStore.Item> history =
                ServiceLocator.get().searchHistoryStore().load(SearchHistoryStore.KEY_COMPARE_DEX);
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
                        SearchHistoryStore.KEY_COMPARE_DEX, items);
            }
        });
    }

    /** Moves to the next ({@code direction} &gt; 0) or previous match, wrapping around. */
    private void stepSearch(int direction) {
        String query = searchInput.getText() == null ? "" : searchInput.getText().toString().trim();
        if (TextUtils.isEmpty(query) || diffLines.isEmpty()) {
            feedback(R.string.no_matches_found);
            return;
        }
        if (!query.equals(activeSearchQuery)) {
            activeSearchQuery = query;
            lastSearchIndex = direction > 0 ? -1 : diffLines.size();
            ServiceLocator.get().searchHistoryStore().push(SearchHistoryStore.KEY_COMPARE_DEX, query);
        }
        String needle = matchCase ? query : query.toLowerCase(Locale.ROOT);
        int size = diffLines.size();
        int found = -1;
        for (int offset = 0; offset < size; offset++) {
            int index = direction > 0
                    ? Math.floorMod(lastSearchIndex + 1 + offset, size)
                    : Math.floorMod(lastSearchIndex - 1 - offset, size);
            LineDiff line = diffLines.get(index);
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
        scrollToLineDiff(found);
    }

    private static String joinNames(List<String> names) {
        if (names == null || names.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String name : names) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(name);
        }
        return sb.toString();
    }

    private boolean isArscMode() {
        return mode == Mode.ARSC;
    }

    private String filterPrefKey(String base) {
        return isArscMode() ? ("arsc_" + base) : base;
    }

    private void loadFilterPrefsForCurrentMode() {
        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open(PREF_FILE);
        hideAdded = prefs.getBoolean(filterPrefKey(PREF_HIDE_ADDED), false);
        hideRemoved = prefs.getBoolean(filterPrefKey(PREF_HIDE_REMOVED), false);
        hideChanged = prefs.getBoolean(filterPrefKey(PREF_HIDE_CHANGED), false);
    }

    private String entryDisplayName(@Nullable String type) {
        if (type == null) return "";
        return isArscMode() ? type : ServiceLocator.get().compareDexDiff().displayName(type);
    }

    private void updateListSubtitle() {
        ActionBar actionBar = getSupportActionBar();
        if (actionBar == null) return;
        actionBar.setTitle(isArscMode() ? R.string.compare_arsc : R.string.compare_dex);
        String subtitle = names1;
        if (names2 != null && !names2.isEmpty()) subtitle = names1 + "  ⟷  " + names2;
        actionBar.setSubtitle(subtitle);
    }

    // ==========================================
    // Loading
    // ==========================================

    private void startCompare() {
        if (getIntent().hasExtra(EXTRA_MTCR_FILE)) {
            mtcrFilePath = getIntent().getStringExtra(EXTRA_MTCR_FILE);
        } else if (getIntent().getData() != null && getIntent().getData().getPath() != null) {
            String path = getIntent().getData().getPath();
            String lower = path.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".mtcr") || lower.endsWith(".dexdiff")) {
                mtcrFilePath = path;
            }
        }
        if (mtcrFilePath != null) {
            loadFromMtcr(new File(mtcrFilePath));
            return;
        }

        List<String> paths1 = getIntent().getStringArrayListExtra(EXTRA_FILES1);
        List<String> paths2 = getIntent().getStringArrayListExtra(EXTRA_FILES2);
        if (paths1 == null || paths1.isEmpty() || paths2 == null || paths2.isEmpty()) {
            feedback(isArscMode() ? R.string.arsc_no_files_selected : R.string.dex_no_classes_selected);
            finish();
            return;
        }
        if (isArscMode()) {
            startArscCompare(new File(paths1.get(0)), new File(paths2.get(0)));
            return;
        }
        summaryView.setText(R.string.dex_comparing);
        progressBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            try {
                File cacheDir = new File(getCacheDir(), "dexcompare");
                // both sides are independent; load them concurrently
                Exception[] loadError = new Exception[1];
                Future<?> leftFuture = AppExecutors.io().submit(() -> {
                    try {
                        engine.loadLeft(toFiles(paths1), cacheDir, (done, total) ->
                                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () ->
                                        summaryView.setText(getString(R.string.dex_comparing_loading, names1))));
                    } catch (Exception e) {
                        loadError[0] = e;
                    }
                });
                Future<?> rightFuture = AppExecutors.io().submit(() -> {
                    try {
                        engine.loadRight(toFiles(paths2), cacheDir, (done, total) ->
                                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () ->
                                        summaryView.setText(getString(R.string.dex_comparing_loading, names2))));
                    } catch (Exception e) {
                        loadError[0] = e;
                    }
                });
                leftFuture.get();
                rightFuture.get();
                if (loadError[0] != null) throw loadError[0];
                List<ComparedClass> differences = engine.computeDifferences((done, total) ->
                        AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> summaryView.setText(getString(R.string.dex_compare_progress,
                                total <= 0 ? 100 : done * 100 / total))));
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    allClasses.clear();
                    allClasses.addAll(differences);
                    applyFilter();
                    progressBar.setVisibility(View.GONE);
                    showLongPressHints();
                    applyPendingRestoredState();
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    progressBar.setVisibility(View.GONE);
                    new ErrorUtil(CompareDexActivity.this).showError(e);
                });
            }
        });
    }

    private void loadFromMtcr(File file) {
        summaryView.setText(R.string.loading);
        progressBar.setVisibility(View.VISIBLE);
        AppExecutors.io().execute(() -> {
            try {
                MtcrSession session = ServiceLocator.get().compareDexExport()
                        .openMtcr(file, isArscMode(), names1, names2);
                mtcrSession = session;
                if (session.isArscMode()) mode = Mode.ARSC;
                if (session.getArscOptions() != null) arscOptions = session.getArscOptions();
                names1 = session.getLabel1();
                names2 = session.getLabel2();
                List<ComparedClass> list = session.differences();

                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    if (!restoredFromSavedState) {
                        loadFilterPrefsForCurrentMode();
                    }
                    updateListSubtitle();
                    invalidateOptionsMenu();
                    allClasses.clear();
                    allClasses.addAll(list);
                    applyFilter();
                    progressBar.setVisibility(View.GONE);
                    showLongPressHints();
                    applyPendingRestoredState();
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    progressBar.setVisibility(View.GONE);
                    new ErrorUtil(CompareDexActivity.this).showError(e);
                });
            }
        });
    }

    private void startArscCompare(File leftFile, File rightFile) {
        summaryView.setText(R.string.dex_comparing);
        progressBar.setVisibility(View.VISIBLE);
        final ArscCompareSession localEngine =
                ServiceLocator.get().compareArscDiff().createSession(arscOptions);
        this.arscEngine = localEngine;
        AppExecutors.io().execute(() -> {
            try {
                AtomicReference<Exception> loadError = new AtomicReference<>();
                Future<?> leftFuture = AppExecutors.io().submit(() -> {
                    try {
                        localEngine.loadLeft(leftFile, (done, total) ->
                                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () ->
                                        summaryView.setText(getString(R.string.dex_comparing_loading, names1))));
                    } catch (Exception e) {
                        loadError.compareAndSet(null, e);
                    }
                });
                Future<?> rightFuture = AppExecutors.io().submit(() -> {
                    try {
                        localEngine.loadRight(rightFile, (done, total) ->
                                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () ->
                                        summaryView.setText(getString(R.string.dex_comparing_loading, names2))));
                    } catch (Exception e) {
                        loadError.compareAndSet(null, e);
                    }
                });
                leftFuture.get();
                rightFuture.get();
                if (loadError.get() != null) throw loadError.get();
                if (isFinishing() || isDestroyed()) return;

                List<ArscComparedEntry> diffs = localEngine.computeDifferences((done, total) ->
                        AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () ->
                                summaryView.setText(getString(R.string.dex_compare_progress,
                                        total <= 0 ? 100 : done * 100 / total))));
                List<ComparedClass> converted = new ArrayList<>(diffs.size());
                for (ArscComparedEntry entry : diffs) {
                    converted.add(new ComparedClass(entry.path, mapArscStatus(entry.status)));
                }
                converted.sort((c1, c2) -> FileSorting.compareNaturalIgnoreCase(c1.type, c2.type));

                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    allClasses.clear();
                    allClasses.addAll(converted);
                    applyFilter();
                    progressBar.setVisibility(View.GONE);
                    showLongPressHints();
                    applyPendingRestoredState();
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    progressBar.setVisibility(View.GONE);
                    new ErrorUtil(CompareDexActivity.this).showError(e);
                });
            }
        });
    }

    private static ComparedClass.Status mapArscStatus(ArscComparedEntry.Status status) {
        return switch (status) {
            case ADDED -> ComparedClass.Status.ADDED;
            case REMOVED -> ComparedClass.Status.REMOVED;
            case CHANGED -> ComparedClass.Status.CHANGED;
        };
    }

    private void showLongPressHints() {
        if (isArscMode()) {
            EditorLongPressHints.showIfNeeded(CompareDexActivity.this, "compare_arsc", R.string.compare_arsc,
                    EditorLongPressHints.minimizeHint(),
                    EditorLongPressHints.hint(R.string.lp_target_export_compare, R.string.lp_action_export_saf),
                    EditorLongPressHints.hint(R.string.lp_target_compare_arsc_row, R.string.lp_action_compare_arsc_copy));
        } else {
            EditorLongPressHints.showIfNeeded(CompareDexActivity.this, "compare_dex", R.string.compare_dex,
                    EditorLongPressHints.minimizeHint(),
                    EditorLongPressHints.hint(R.string.lp_target_export_compare, R.string.lp_action_export_saf),
                    EditorLongPressHints.hint(R.string.lp_target_compare_dex_row, R.string.lp_action_compare_dex_copy));
        }
    }

    private static List<File> toFiles(List<String> paths) {
        List<File> files = new ArrayList<>();
        for (String path : paths) files.add(new File(path));
        return files;
    }

    private void applyFilter() {
        shownClasses.clear();
        int added = 0, removed = 0, changed = 0;
        for (ComparedClass item : allClasses) {
            switch (item.status) {
                case ADDED -> added++;
                case REMOVED -> removed++;
                case CHANGED -> changed++;
            }
            if (item.status == ComparedClass.Status.ADDED && hideAdded) continue;
            if (item.status == ComparedClass.Status.REMOVED && hideRemoved) continue;
            if (item.status == ComparedClass.Status.CHANGED && hideChanged) continue;
            shownClasses.add(item);
        }
        if (allClasses.isEmpty()) {
            summaryView.setText(R.string.no_differences_found);
        } else {
            summaryView.setText(getString(R.string.dex_compare_summary, added, removed, changed));
        }
        buildTree();
        treeAdapter.notifyDataSetChanged();
    }

    /** Reopens the bundle-restored diff screen (or restores the class-list
     * scroll) once, after the fresh class install. When a diff entry is
     * reopened, the pending scroll stays armed and is applied by the
     * rebuildDiff completion that installs its diff lines; the list scroll
     * is consumed here. Parked (minimize) launches never reach here. */
    private void applyPendingRestoredState() {
        if (pendingDiffScreen && pendingCurrentType != null) {
            ComparedClass entry = null;
            for (ComparedClass item : allClasses) {
                if (pendingCurrentType.equals(item.type)) {
                    entry = item;
                    break;
                }
            }
            pendingDiffScreen = false;
            pendingCurrentType = null;
            if (entry != null) {
                openDiff(entry);
                return;
            }
        } else {
            pendingDiffScreen = false;
            pendingCurrentType = null;
        }
        if (pendingScrollPos >= 0 && classListView != null) {
            int count = treeAdapter != null ? treeAdapter.getItemCount() : 0;
            if (count > 0) {
                int pos = Math.min(pendingScrollPos, count - 1);
                if (classListView.getLayoutManager() instanceof LinearLayoutManager lm) {
                    lm.scrollToPositionWithOffset(pos, pendingScrollOffset);
                } else {
                    classListView.scrollToPosition(pos);
                }
            }
        }
        pendingScrollPos = -1;
        pendingScrollOffset = 0;
    }

    // ==========================================
    // Diff view
    // ==========================================

    private void openDiff(ComparedClass item) {
        currentType = item.type;
        currentLeftSmali = "";
        currentRightSmali = "";
        diffScreen = true;
        lastSearchIndex = -1;
        activeSearchQuery = "";
        closeSearchBar();
        listContainer.setVisibility(View.GONE);
        diffContainer.setVisibility(View.VISIBLE);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setTitle(entryDisplayName(item.type));
            actionBar.setSubtitle(null);
        }
        invalidateOptionsMenu();
        rebuildDiff();
    }

    private void rebuildDiff() {
        if (currentType == null) return;
        if (selectionOverlay != null) selectionOverlay.clearSelection();
        progressBar.setVisibility(View.VISIBLE);
        diffListView.setVisibility(View.GONE);
        final String type = currentType;
        AppExecutors.io().execute(() -> {
            try {
                String left;
                String right;
                final MtcrSession archive = mtcrSession;
                if (archive != null) {
                    left = archive.leftText(type);
                    right = archive.rightText(type);
                } else if (isArscMode()) {
                    left = arscEngine != null ? arscEngine.leftText(type) : "";
                    right = arscEngine != null ? arscEngine.rightText(type) : "";
                } else {
                    left = engine.smaliLeft(type);
                    right = engine.smaliRight(type);
                }
                final String loadedLeft = left == null ? "" : left;
                final String loadedRight = right == null ? "" : right;
                final List<LineDiff> built = buildDiff(loadedLeft, loadedRight);
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    if (!type.equals(currentType)) return;
                    currentLeftSmali = loadedLeft;
                    currentRightSmali = loadedRight;
                    diffLines.clear();
                    diffLines.addAll(built);
                    maxLineLength = 0;
                    for (LineDiff l : built) {
                        if (l.oldLine != null && l.oldLine.length() > maxLineLength) maxLineLength = l.oldLine.length();
                        if (l.newLine != null && l.newLine.length() > maxLineLength) maxLineLength = l.newLine.length();
                    }
                    horizontalScrollX = 0;
                    applyHorizontalScroll(0);
                    diffPositions.clear();
                    List<DiffRow.Tag> tags = new ArrayList<>(diffLines.size());
                    for (int i = 0; i < diffLines.size(); i++) {
                        DiffRow.Tag tag = diffLines.get(i).tag;
                        tags.add(tag);
                        if (tag != DiffRow.Tag.EQUAL) diffPositions.add(i);
                    }
                    if (diffMinimapView != null) {
                        diffMinimapView.setDiffTags(tags);
                    }
                    diffAdapter.setUnified(isUnified());
                    diffAdapter.notifyDataSetChanged();
                    invalidateOptionsMenu();
                    progressBar.setVisibility(View.GONE);
                    diffListView.setVisibility(View.VISIBLE);
                    lastSearchIndex = -1;
                    activeSearchQuery = "";
                    if (pendingScrollPos >= 0) {
                        int pendingPos = pendingScrollPos;
                        int pendingOffset = pendingScrollOffset;
                        pendingScrollPos = -1;
                        pendingScrollOffset = 0;
                        if (pendingPos < diffLines.size()) {
                            scrollToLineDiff(pendingPos);
                            if (pendingOffset != 0
                                    && diffListView.getLayoutManager() instanceof LinearLayoutManager lm) {
                                lm.scrollToPositionWithOffset(pendingPos, pendingOffset);
                            }
                        }
                    }
                });
            } catch (Exception e) {
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    progressBar.setVisibility(View.GONE);
                    new ErrorUtil(CompareDexActivity.this).showError(e);
                });
            }
        });
    }

    private boolean isUnified() {
        if (viewMode == ViewMode.UNIFIED) return true;
        if (viewMode == ViewMode.SIDE_BY_SIDE) return false;
        return getResources().getConfiguration().screenWidthDp < 600;
    }

    private List<LineDiff> buildDiff(String left, String right) {
        return ServiceLocator.get().compareDexDiff().buildDiffLines(
                left, right, compareOptions, isArscMode(),
                ignoreMode != null ? ignoreMode : LineIgnoreMode.NONE, matchCase);
    }

    // ==========================================
    // Search / jump
    // ==========================================

    private boolean contains(String text, String needle) {
        if (text == null) return false;
        return (matchCase ? text : text.toLowerCase(Locale.ROOT)).contains(needle);
    }

    private void showJumpDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        Context dialogContext = builder.getContext();
        TextInputLayout field = MpFields.outlinedText(dialogContext,
                getString(R.string.enter_line_to_jump_to),
                "1…" + diffLines.size(), false);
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
                if (line < 1 || line > diffLines.size()) throw new NumberFormatException();
                scrollToLineDiff(line - 1);
                dialog.dismiss();
            } catch (NumberFormatException e) {
                field.setError(getString(R.string.value_is_out_of_range));
            }
        });
    }

    private void scrollToLineDiff(int index) {
        if (index < 0 || index >= diffLines.size()) return;
        if (diffListView.getLayoutManager() instanceof LinearLayoutManager lm) {
            lm.scrollToPositionWithOffset(index, 0);
        } else {
            diffListView.scrollToPosition(index);
        }
    }

    // ==========================================
    // Difference navigation (app bar arrows)
    // ==========================================

    /** Scrolls to the first difference below the top of the view, wrapping to the start. */
    private void gotoNextDifference() {
        if (diffPositions.isEmpty()) return;
        int first = firstVisibleLineDiff();
        for (int position : diffPositions) {
            if (position > first) {
                scrollToLineDiff(position);
                return;
            }
        }
        scrollToLineDiff(diffPositions.get(0));
    }

    /** Scrolls to the last difference above the top of the view, wrapping to the end. */
    private void gotoPreviousDifference() {
        if (diffPositions.isEmpty()) return;
        int first = firstVisibleLineDiff();
        for (int i = diffPositions.size() - 1; i >= 0; i--) {
            int position = diffPositions.get(i);
            if (position < first) {
                scrollToLineDiff(position);
                return;
            }
        }
        scrollToLineDiff(diffPositions.get(diffPositions.size() - 1));
    }

    private int firstVisibleLineDiff() {
        if (diffListView.getLayoutManager() instanceof LinearLayoutManager lm) {
            return lm.findFirstVisibleItemPosition();
        }
        return 0;
    }

    // ==========================================
    // Navigation / menu
    // ==========================================

    private void handleBack() {
        if (diffScreen) {
            if (selectionOverlay != null && selectionOverlay.hasActiveSelection()) {
                selectionOverlay.clearSelection();
                return;
            }
            diffScreen = false;
            closeSearchBar();
            diffContainer.setVisibility(View.GONE);
            listContainer.setVisibility(View.VISIBLE);
            updateListSubtitle();
            invalidateOptionsMenu();
        } else {
            finish();
        }
    }

    @Override
    public void onBackPressed() {
        handleBack();
    }

    @Override
    protected String getMinimizeTitle() {
        String detail = null;
        if (toolbar != null && toolbar.getSubtitle() != null) {
            detail = toolbar.getSubtitle().toString();
        } else if (!TextUtils.isEmpty(names1)) {
            detail = !TextUtils.isEmpty(names2) ? (names1 + "  ⟷  " + names2) : names1;
        }
        return MinimizedEditors.composeLabel(
                this, isArscMode() ? R.string.compare_arsc : R.string.compare_dex, detail);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        // Explicit keys because the class install and the diff rebuild are
        // async; the engine/diff lines themselves are recomputed on restore.
        // viewMode/wordWrap are prefs-persisted and deliberately not bundled.
        outState.putString(KEY_MODE, mode.name());
        outState.putBoolean(KEY_HIDE_ADDED, hideAdded);
        outState.putBoolean(KEY_HIDE_REMOVED, hideRemoved);
        outState.putBoolean(KEY_HIDE_CHANGED, hideChanged);
        outState.putString(KEY_IGNORE,
                ignoreMode != null ? ignoreMode.name() : LineIgnoreMode.NONE.name());
        outState.putBoolean(KEY_MATCH_CASE, matchCase);
        outState.putBoolean(KEY_DIFF_SCREEN, diffScreen);
        outState.putString(KEY_CURRENT_TYPE, currentType);
        RecyclerView activeList = diffScreen ? diffListView : classListView;
        int scrollPos = -1;
        int offset = 0;
        if (activeList != null
                && activeList.getLayoutManager() instanceof LinearLayoutManager lm) {
            scrollPos = lm.findFirstVisibleItemPosition();
            if (scrollPos >= 0 && lm.getChildAt(0) != null) {
                offset = lm.getChildAt(0).getTop() - activeList.getPaddingTop();
            }
        }
        outState.putInt(KEY_SCROLL_POS, scrollPos);
        outState.putInt(KEY_SCROLL_OFFSET, offset);
    }

    @Override
    public MinimizedEditors.ParkedState createParkedStateForMinimize() {
        int scrollPos = 0;
        RecyclerView activeList = diffScreen ? diffListView : classListView;
        if (activeList != null && activeList.getLayoutManager() instanceof LinearLayoutManager lm) {
            scrollPos = Math.max(0, lm.findFirstVisibleItemPosition());
        }
        boolean searchVisible = searchBar != null && searchBar.getVisibility() == View.VISIBLE;
        String searchText = searchInput != null && searchInput.getText() != null
                ? searchInput.getText().toString() : "";
        return new ParkedCompareDexState(
                mode,
                engine,
                arscEngine,
                arscOptions,
                mtcrSession,
                mtcrFilePath,
                names1,
                names2,
                new ArrayList<>(allClasses),
                hideAdded,
                hideRemoved,
                hideChanged,
                ignoreMode,
                matchCase,
                viewMode,
                wordWrap,
                diffScreen,
                currentType,
                currentLeftSmali,
                currentRightSmali,
                new ArrayList<>(diffLines),
                lastSearchIndex,
                activeSearchQuery,
                scrollPos,
                searchVisible,
                searchText);
    }

    private static final class ParkedCompareDexState implements MinimizedEditors.ParkedState {
        final Mode mode;
        final DexCompareSession engine;
        final ArscCompareSession arscEngine;
        final ArscCompareOptions arscOptions;
        final MtcrSession mtcrSession;
        final String mtcrFilePath;
        final String names1;
        final String names2;
        final List<ComparedClass> allClasses;
        final boolean hideAdded;
        final boolean hideRemoved;
        final boolean hideChanged;
        final LineIgnoreMode ignoreMode;
        final boolean matchCase;
        final ViewMode viewMode;
        final boolean wordWrap;
        final boolean diffScreen;
        final String currentType;
        final String currentLeftSmali;
        final String currentRightSmali;
        final List<LineDiff> diffLines;
        final int lastSearchIndex;
        final String activeSearchQuery;
        final int scrollPos;
        final boolean searchBarVisible;
        final String searchInputText;

        ParkedCompareDexState(Mode mode, DexCompareSession engine,
                              ArscCompareSession arscEngine,
                              ArscCompareOptions arscOptions,
                              MtcrSession mtcrSession, String mtcrFilePath,
                              String names1, String names2,
                              List<ComparedClass> allClasses,
                              boolean hideAdded, boolean hideRemoved, boolean hideChanged,
                              LineIgnoreMode ignoreMode, boolean matchCase, ViewMode viewMode,
                              boolean wordWrap, boolean diffScreen, String currentType,
                              String currentLeftSmali, String currentRightSmali,
                              List<LineDiff> diffLines, int lastSearchIndex,
                              String activeSearchQuery, int scrollPos,
                              boolean searchBarVisible, String searchInputText) {
            this.mode = mode;
            this.engine = engine;
            this.arscEngine = arscEngine;
            this.arscOptions = arscOptions;
            this.mtcrSession = mtcrSession;
            this.mtcrFilePath = mtcrFilePath;
            this.names1 = names1;
            this.names2 = names2;
            this.allClasses = allClasses;
            this.hideAdded = hideAdded;
            this.hideRemoved = hideRemoved;
            this.hideChanged = hideChanged;
            this.ignoreMode = ignoreMode;
            this.matchCase = matchCase;
            this.viewMode = viewMode;
            this.wordWrap = wordWrap;
            this.diffScreen = diffScreen;
            this.currentType = currentType;
            this.currentLeftSmali = currentLeftSmali;
            this.currentRightSmali = currentRightSmali;
            this.diffLines = diffLines;
            this.lastSearchIndex = lastSearchIndex;
            this.activeSearchQuery = activeSearchQuery;
            this.scrollPos = scrollPos;
            this.searchBarVisible = searchBarVisible;
            this.searchInputText = searchInputText;
        }

        @Override
        public void discard() {
            allClasses.clear();
            diffLines.clear();
            if (arscEngine != null) {
                arscEngine.release();
            }
            if (engine != null) {
                engine.close();
            }
            if (mtcrSession != null) {
                mtcrSession.close();
            }
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(diffScreen ? R.menu.menu_compare_dex_diff : R.menu.menu_compare_dex_list, menu);
        if (toolbar != null) {
            PopupMenus.installOverflowButtonLongClick(toolbar,
                    () -> MinimizedEditors.minimize(this, getMinimizeTitle()));
            if (!diffScreen) {
                toolbar.post(() -> PopupMenus.installOverflowItemLongClick(
                        toolbar, R.id.action_export_compare_result, this::exportMtcrWithPicker));
            }
        }
        return true;
    }

    @Override
    public boolean onMenuOpened(int featureId, Menu menu) {
        if (!diffScreen && toolbar != null) {
            toolbar.post(() -> PopupMenus.attachOpenOverflowItemLongClick(
                    toolbar, R.id.action_export_compare_result, this::exportMtcrWithPicker));
        }
        return super.onMenuOpened(featureId, menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        if (diffScreen) {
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

            MenuItem match = menu.findItem(R.id.action_match_case);
            if (match != null) match.setChecked(matchCase);

            MenuItem wrap = menu.findItem(R.id.action_word_wrap);
            if (wrap != null) wrap.setChecked(wordWrap);

            MenuItem prevDiff = menu.findItem(R.id.action_prev_diff);
            MenuItem nextDiff = menu.findItem(R.id.action_next_diff);
            if (prevDiff != null) prevDiff.setEnabled(!diffPositions.isEmpty());
            if (nextDiff != null) nextDiff.setEnabled(!diffPositions.isEmpty());

            MenuItem copyDiff = menu.findItem(R.id.action_copy_diff);
            MenuItem selectText = menu.findItem(R.id.action_copy_select_text);
            MenuItem copyOld = menu.findItem(R.id.action_copy_old);
            MenuItem copyNew = menu.findItem(R.id.action_copy_new);
            boolean hasLines = !diffLines.isEmpty();
            if (copyDiff != null) copyDiff.setEnabled(hasLines);
            if (selectText != null) selectText.setEnabled(hasLines);
            if (copyOld != null) copyOld.setEnabled(!TextUtils.isEmpty(currentLeftSmali));
            if (copyNew != null) copyNew.setEnabled(!TextUtils.isEmpty(currentRightSmali));
        } else {
            MenuItem added = menu.findItem(R.id.action_hide_added);
            MenuItem removed = menu.findItem(R.id.action_hide_removed);
            MenuItem changed = menu.findItem(R.id.action_hide_changed);
            boolean arsc = isArscMode();
            if (added != null) {
                added.setTitle(arsc ? R.string.hide_added_resources : R.string.hide_added_classes);
                added.setChecked(hideAdded);
            }
            if (removed != null) {
                removed.setTitle(arsc ? R.string.hide_removed_resources : R.string.hide_removed_classes);
                removed.setChecked(hideRemoved);
            }
            if (changed != null) {
                changed.setTitle(arsc ? R.string.hide_changed_resources : R.string.hide_changed_classes);
                changed.setChecked(hideChanged);
            }
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            handleBack();
            return true;
        }
        if (id == R.id.action_compare_dex_exit) {
            finish();
            return true;
        }
        if (id == R.id.action_export_compare_result) {
            exportMtcr();
            return true;
        }
        if (id == R.id.action_hide_added) {
            hideAdded = !hideAdded;
            item.setChecked(hideAdded);
            ServiceLocator.get().uiStore().open(PREF_FILE).edit()
                    .putBoolean(filterPrefKey(PREF_HIDE_ADDED), hideAdded).apply();
            applyFilter();
            return true;
        }
        if (id == R.id.action_hide_removed) {
            hideRemoved = !hideRemoved;
            item.setChecked(hideRemoved);
            ServiceLocator.get().uiStore().open(PREF_FILE).edit()
                    .putBoolean(filterPrefKey(PREF_HIDE_REMOVED), hideRemoved).apply();
            applyFilter();
            return true;
        }
        if (id == R.id.action_hide_changed) {
            hideChanged = !hideChanged;
            item.setChecked(hideChanged);
            ServiceLocator.get().uiStore().open(PREF_FILE).edit()
                    .putBoolean(filterPrefKey(PREF_HIDE_CHANGED), hideChanged).apply();
            applyFilter();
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
            ServiceLocator.get().uiStore().open(PREF_FILE).edit()
                    .putBoolean(PREF_MATCH_CASE, matchCase).apply();
            rebuildDiff();
            return true;
        }
        if (id == R.id.action_word_wrap) {
            setWordWrap(!wordWrap);
            item.setChecked(wordWrap);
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
        if (id == R.id.action_copy_select_text) {
            showSelectableDiffDialog();
            return true;
        }
        if (id == R.id.action_copy_diff) {
            copyTextWithNotice(buildDiffClipboardText(), getString(R.string.copied_to_clipboard, getString(R.string.copy_diff)));
            return true;
        }
        if (id == R.id.action_copy_old) {
            if (!TextUtils.isEmpty(currentLeftSmali)) {
                copyTextWithNotice(currentLeftSmali, getString(R.string.copied_to_clipboard, getString(R.string.copy_old_smali)));
            }
            return true;
        }
        if (id == R.id.action_copy_new) {
            if (!TextUtils.isEmpty(currentRightSmali)) {
                copyTextWithNotice(currentRightSmali, getString(R.string.copied_to_clipboard, getString(R.string.copy_new_smali)));
            }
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

    private void copyTextWithNotice(@NonNull String text, @NonNull String notice) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("dex_compare", text));
        }
        feedback(notice);
    }

    @NonNull
    private String buildDiffClipboardText() {
        return ServiceLocator.get().compareRules().buildDiffPlainText(diffLines);
    }

    private void showSelectableDiffDialog() {
        if (diffLines.isEmpty()) return;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (LineDiff line : diffLines) {
            switch (line.tag) {
                case DELETE -> appendDiffSpanLine(sb, "- " + line.oldLine, bgDeletedColor);
                case INSERT -> appendDiffSpanLine(sb, "+ " + line.newLine, bgInsertedColor);
                case CHANGE -> {
                    appendDiffSpanLine(sb, "- " + line.oldLine, bgDeletedColor);
                    appendDiffSpanLine(sb, "+ " + line.newLine, bgInsertedColor);
                }
                default -> appendDiffSpanLine(sb, "  " + line.oldLine, 0);
            }
        }
        MaterialAlertDialogBuilder builder = BaseDialog.builder(this);
        android.content.Context dialogContext = builder.getContext();
        TextView tv = new TextView(dialogContext);
        int pad = Math.round(12 * getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad, pad, pad);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(11f);
        tv.setTextColor(MaterialColors.getColor(this,
                com.google.android.material.R.attr.colorOnSurface, 0xFFFFFFFF));
        tv.setTextIsSelectable(true);
        tv.setText(sb, TextView.BufferType.SPANNABLE);

        HorizontalScrollView hScroll = new HorizontalScrollView(dialogContext);
        hScroll.setFillViewport(true);
        hScroll.addView(tv);
        ScrollView vScroll = new ScrollView(dialogContext);
        vScroll.addView(hScroll);

        String title = currentType != null
                ? entryDisplayName(currentType)
                : getString(R.string.select_copy_text);

        AlertDialog dialog = builder
                .setTitle(title)
                .setView(vScroll)
                .setNeutralButton(R.string.translation_select_all, null)
                .setPositiveButton(android.R.string.copy, (d, w) -> {
                    int start = tv.getSelectionStart();
                    int end = tv.getSelectionEnd();
                    CharSequence content = tv.getText();
                    String toCopy = (start >= 0 && end > start && content != null)
                            ? content.subSequence(start, end).toString()
                            : (content != null ? content.toString() : "");
                    copyTextWithNotice(toCopy, getString(R.string.copied_to_clipboard, getString(android.R.string.copy)));
                })
                .setNegativeButton(R.string.close, null)
                .show();
        DialogUtil.keepButtonsHorizontal(dialog);
        applyDialogChrome(dialog);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            tv.requestFocus();
            CharSequence content = tv.getText();
            if (content instanceof Spannable sp) {
                Selection.selectAll(sp);
            }
        });
    }

    private static void appendDiffSpanLine(SpannableStringBuilder sb, String line, int bgColor) {
        int start = sb.length();
        sb.append(line).append('\n');
        if (bgColor != 0) {
            sb.setSpan(new BackgroundColorSpan(bgColor), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private void setViewMode(ViewMode mode) {
        if (selectionOverlay != null) selectionOverlay.clearSelection();
        viewMode = mode;
        ServiceLocator.get().uiStore().open(PREF_FILE).edit()
                .putString(PREF_VIEW_MODE, mode.name()).apply();
        diffAdapter.setUnified(isUnified());
        if (!wordWrap) {
            horizontalScrollX = Math.min(horizontalScrollX, computeMaxScrollX());
            applyHorizontalScroll(horizontalScrollX);
        }
        diffAdapter.notifyDataSetChanged();
        invalidateOptionsMenu();
    }

    private DiffSelectionOverlayView.Host createSelectionHost() {
        return new DiffSelectionOverlayView.Host() {
            @Override
            public int getRowCount() {
                return diffLines.size();
            }

            @Override
            public boolean isUnifiedMode() {
                return isUnified();
            }

            @Override
            public boolean isLineAvailable(int row, int side, int subLine) {
                if (row < 0 || row >= diffLines.size()) return false;
                LineDiff line = diffLines.get(row);
                if (side == DiffColumnSelection.SIDE_LEFT) {
                    return line.tag != DiffRow.Tag.INSERT;
                }
                if (side == DiffColumnSelection.SIDE_RIGHT) {
                    return line.tag != DiffRow.Tag.DELETE;
                }
                if (side == DiffColumnSelection.SIDE_UNIFIED) {
                    if (line.tag == DiffRow.Tag.EQUAL || line.tag == DiffRow.Tag.DELETE) return subLine == 0;
                    if (line.tag == DiffRow.Tag.INSERT) return subLine == 1;
                    return subLine == 0 || subLine == 1;
                }
                return false;
            }

            @NonNull
            @Override
            public String getLineText(int row, int side, int subLine) {
                if (row < 0 || row >= diffLines.size()) return "";
                LineDiff line = diffLines.get(row);
                if (side == DiffColumnSelection.SIDE_LEFT) {
                    return line.oldLine == null ? "" : line.oldLine;
                }
                if (side == DiffColumnSelection.SIDE_RIGHT) {
                    return line.newLine == null ? "" : line.newLine;
                }
                String txt = subLine == 1 ? line.newLine : line.oldLine;
                return txt == null ? "" : txt;
            }

            @Nullable
            @Override
            public TextView findRowTextView(@NonNull RecyclerView.ViewHolder holder, int side, int subLine) {
                if (holder instanceof DiffAdapter.SideHolder sideHolder) {
                    return side == DiffColumnSelection.SIDE_RIGHT ? sideHolder.newText : sideHolder.old;
                }
                if (holder instanceof DiffAdapter.UnifiedHolder unifiedHolder) {
                    return subLine == 1 ? unifiedHolder.textNew : unifiedHolder.textOld;
                }
                return null;
            }

            @Override
            public int detectSideAt(@NonNull RecyclerView.ViewHolder holder, float xInRecycler) {
                if (isUnified()) return DiffColumnSelection.SIDE_UNIFIED;
                if (holder instanceof DiffAdapter.SideHolder sideHolder) {
                    float dividerX = sideHolder.old.getWidth() > 0
                            ? sideHolder.itemView.getLeft() + sideHolder.old.getRight()
                            : holder.itemView.getLeft() + holder.itemView.getWidth() * 0.5f;
                    return xInRecycler <= dividerX
                            ? DiffColumnSelection.SIDE_LEFT
                            : DiffColumnSelection.SIDE_RIGHT;
                }
                return DiffColumnSelection.SIDE_NONE;
            }

            @Override
            public int detectSubLineAt(@NonNull RecyclerView.ViewHolder holder, int side, float yInRecycler) {
                if (!isUnified()) return 0;
                if (holder instanceof DiffAdapter.UnifiedHolder unifiedHolder) {
                    if (unifiedHolder.rowNew.getVisibility() != View.VISIBLE) return 0;
                    if (unifiedHolder.rowOld.getVisibility() != View.VISIBLE) return 1;
                    float splitY = unifiedHolder.itemView.getTop() + unifiedHolder.rowOld.getBottom();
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

    private void setIgnoreMode(LineIgnoreMode mode) {
        ignoreMode = mode;
        ServiceLocator.get().uiStore().open(PREF_FILE).edit()
                .putString(PREF_IGNORE_MODE, mode.name()).apply();
        invalidateOptionsMenu();
        rebuildDiff();
    }

    // ==========================================
    // Adapters
    // ==========================================

    // ==========================================
    // Class tree (folders for the class path)
    // ==========================================

    /** One row of the tree: either a package folder or a compared class. */
    private static final class Node {
        String name;
        boolean dir;
        boolean expanded;
        int depth;
        Node parent;
        ComparedClass item;
        List<Node> children = new ArrayList<>();
    }

    private final List<Node> treeRoots = new ArrayList<>();
    private final List<Node> visibleNodes = new ArrayList<>();

    /** Rebuilds the collapsible folder tree from the entries that pass the filter. */
    private void buildTree() {
        Map<String, Node> all = new HashMap<>();
        treeRoots.clear();
        boolean arsc = isArscMode();
        for (ComparedClass item : shownClasses) {
            String[] parts = entryDisplayName(item.type).split("/");
            Node parent = null;
            String path = "";
            for (int i = 0; i < parts.length; i++) {
                boolean last = i == parts.length - 1;
                path = path.isEmpty() ? parts[i] : path + "/" + parts[i];
                Node node = all.get(path);
                if (node == null) {
                    node = new Node();
                    node.name = parts[i];
                    node.dir = !last;
                    all.put(path, node);
                    if (parent == null) {
                        treeRoots.add(node);
                    } else {
                        node.parent = parent;
                        parent.children.add(node);
                    }
                } else if (!last) {
                    node.dir = true;
                }
                parent = node;
            }
            Node leaf = all.get(path);
            if (leaf != null && !leaf.dir) leaf.item = item;
        }
        sortNodes(treeRoots, arsc);
        if (!arsc) {
            compactTree(treeRoots);
        } else {
            int dirRootCount = 0;
            Node singleRoot = null;
            for (Node root : treeRoots) {
                if (root.dir) {
                    dirRootCount++;
                    singleRoot = root;
                }
            }
            if (dirRootCount == 1 && singleRoot != null) {
                singleRoot.expanded = true;
            }
        }
        visibleNodes.clear();
        addVisibleNodes(treeRoots, 0);
    }

    /** Same ordering as the DexEditor/ARSC trees: folders first, then case-insensitive. */
    private static void sortNodes(List<Node> nodes, boolean arscMode) {
        Collections.sort(nodes, (a, b) -> {
            if (a.dir != b.dir) return a.dir ? -1 : 1;
            if (arscMode && !a.dir) {
                boolean aTypeInfo = "type-info".equals(a.name);
                boolean bTypeInfo = "type-info".equals(b.name);
                if (aTypeInfo != bTypeInfo) return aTypeInfo ? 1 : -1;
            }
            return a.name.compareToIgnoreCase(b.name);
        });
        for (Node node : nodes) sortNodes(node.children, arscMode);
    }

    /** Merges chains of single folders (a/b/c → a.b.c) like the DexEditor tree does. */
    private static void compactTree(List<Node> nodes) {
        for (Node node : nodes) {
            if (!node.dir) continue;
            List<Node> children = node.children;
            while (children.size() == 1 && children.get(0).dir) {
                Node single = children.get(0);
                node.name = node.name + "." + single.name;
                node.children = new ArrayList<>(single.children);
                for (Node child : node.children) child.parent = node;
                children = node.children;
            }
            compactTree(children);
        }
    }

    private void addVisibleNodes(List<Node> nodes, int depth) {
        for (Node node : nodes) {
            node.depth = depth;
            visibleNodes.add(node);
            if (node.dir && node.expanded) addVisibleNodes(node.children, depth + 1);
        }
    }

    private static void collectVisible(List<Node> nodes, int depth, List<Node> into) {
        for (Node node : nodes) {
            node.depth = depth;
            into.add(node);
            if (node.dir && node.expanded) collectVisible(node.children, depth + 1, into);
        }
    }

    private static boolean isDescendant(Node parent, Node node) {
        Node current = node.parent;
        while (current != null) {
            if (current == parent) return true;
            current = current.parent;
        }
        return false;
    }

    private void toggleNode(Node node, int position) {
        node.expanded = !node.expanded;
        if (node.expanded) {
            List<Node> added = new ArrayList<>();
            collectVisible(node.children, node.depth + 1, added);
            if (!added.isEmpty()) {
                visibleNodes.addAll(position + 1, added);
                treeAdapter.notifyItemRangeInserted(position + 1, added.size());
            }
        } else {
            int removed = 0;
            int next = position + 1;
            while (next < visibleNodes.size() && isDescendant(node, visibleNodes.get(next))) {
                visibleNodes.remove(next);
                removed++;
            }
            if (removed > 0) treeAdapter.notifyItemRangeRemoved(position + 1, removed);
        }
        treeAdapter.notifyItemChanged(position);
    }

    /** Folder/class list in the DexEditor style: collapsible folders for the class path. */
    private final class TreeAdapter extends RecyclerView.Adapter<TreeAdapter.Holder> {

        private static final int TYPE_DIR = 0;
        private static final int TYPE_CLASS = 1;

        private GradientDrawable classBg;

        private void ensureDrawables(float density) {
            if (classBg == null) {
                classBg = new GradientDrawable();
                classBg.setCornerRadius(100 * density);
                classBg.setColor(0xFF3860AF);
            }
        }

        class Holder extends RecyclerView.ViewHolder {
            final View row;
            final View arrow;
            final View iconBg;
            final ImageView icon;
            final TextView symbol;
            final TextView name;

            Holder(View view) {
                super(view);
                row = view;
                arrow = view.findViewById(R.id.node_arrow);
                iconBg = view.findViewById(R.id.node_icon_bg);
                icon = view.findViewById(R.id.node_icon);
                symbol = view.findViewById(R.id.node_symbol);
                name = view.findViewById(R.id.node_name);
            }
        }

        @Override
        public int getItemViewType(int position) {
            return visibleNodes.get(position).dir ? TYPE_DIR : TYPE_CLASS;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_dex_compare_node, parent, false);
            Holder holder = new Holder(view);
            holder.itemView.setOnClickListener(v -> {
                int position = holder.getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION) return;
                Node node = visibleNodes.get(position);
                if (node.dir) {
                    toggleNode(node, position);
                } else if (node.item != null) {
                    openDiff(node.item);
                }
            });
            holder.itemView.setOnLongClickListener(v -> {
                int position = holder.getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION) return false;
                Node node = visibleNodes.get(position);
                if (!node.dir && node.item != null) {
                    if (isArscMode()) {
                        copyTextWithNotice(entryDisplayName(node.item.type),
                                getString(R.string.arsc_path_copied));
                    } else {
                        String fullName = node.item.displayName().replace('/', '.');
                        copyTextWithNotice(fullName, getString(R.string.full_class_name_copied));
                    }
                    return true;
                } else if (node.dir) {
                    String pkgName = buildNodePackageName(node);
                    if (!pkgName.isEmpty()) {
                        copyTextWithNotice(pkgName, getString(R.string.copied_to_clipboard, pkgName));
                        return true;
                    }
                }
                return false;
            });
            return holder;
        }

        @NonNull
        private String buildNodePackageName(@NonNull Node node) {
            StringBuilder sb = new StringBuilder();
            String sep = isArscMode() ? "/" : ".";
            for (Node cur = node; cur != null; cur = cur.parent) {
                if (!TextUtils.isEmpty(cur.name)) {
                    if (sb.length() > 0) sb.insert(0, sep);
                    sb.insert(0, cur.name);
                }
            }
            return sb.toString();
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            Node node = visibleNodes.get(position);
            float density = getResources().getDisplayMetrics().density;
            ensureDrawables(density);

            int left = (int) ((4 + node.depth * 24) * density);
            int vert = (int) (4 * density);
            holder.row.setPadding(left, vert, (int) (16 * density), vert);

            if (node.dir) {
                holder.arrow.setVisibility(View.VISIBLE);
                holder.arrow.setRotation(node.expanded ? 45f : 0f);
                holder.icon.setVisibility(View.VISIBLE);
                ViewGroup.LayoutParams lp = holder.icon.getLayoutParams();
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                holder.icon.setLayoutParams(lp);
                holder.icon.setImageDrawable(FileIconSpec.FOLDER.drawable(CompareDexActivity.this));
                holder.symbol.setVisibility(View.GONE);
                holder.iconBg.setVisibility(View.VISIBLE);
                holder.iconBg.setBackground(null);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    holder.iconBg.setElevation(0f);
                }
                holder.name.setTextColor(MaterialColors.getColor(
                        CompareDexActivity.this, com.google.android.material.R.attr.colorOnSurface,
                        0xFFFFFFFF));
                holder.name.setText(node.name);
                return;
            }

            holder.arrow.setVisibility(View.GONE);
            holder.icon.setVisibility(View.GONE);
            holder.symbol.setVisibility(View.VISIBLE);
            if (isArscMode()) {
                holder.symbol.setText("<>");
                holder.symbol.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            } else {
                holder.symbol.setText("C");
                holder.symbol.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            }
            holder.symbol.setTypeface(Typeface.MONOSPACE);
            holder.iconBg.setVisibility(View.VISIBLE);
            holder.iconBg.setBackground(classBg);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                holder.iconBg.setElevation(5 * density);
            }
            int color;
            if (node.item != null && node.item.status == ComparedClass.Status.ADDED) {
                color = diffAddedColor;
            } else if (node.item != null && node.item.status == ComparedClass.Status.REMOVED) {
                color = diffRemovedColor;
            } else {
                color = MaterialColors.getColor(CompareDexActivity.this,
                        com.google.android.material.R.attr.colorOnSurface, 0xFFFFFFFF);
            }
            holder.name.setTextColor(color);
            holder.name.setText(node.name);
        }

        @Override
        public int getItemCount() {
            return visibleNodes.size();
        }
    }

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
            LineDiff line = diffLines.get(position);
            int scrollX = wordWrap ? 0 : horizontalScrollX;
            if (holder instanceof SideHolder side) {
                side.numOld.setText(line.oldNumber == 0 ? "" : String.valueOf(line.oldNumber));
                side.numNew.setText(line.newNumber == 0 ? "" : String.valueOf(line.newNumber));
                applyLineSelection(side.old, line.oldLine, position, DiffColumnSelection.SIDE_LEFT, 0);
                applyLineSelection(side.newText, line.newLine, position, DiffColumnSelection.SIDE_RIGHT, 0);
                side.old.setBackgroundColor(backgroundColor(line.tag, true));
                side.newText.setBackgroundColor(backgroundColor(line.tag, false));

                side.old.setHorizontallyScrolling(!wordWrap);
                side.newText.setHorizontallyScrolling(!wordWrap);
                if (side.old.getScrollX() != scrollX) side.old.scrollTo(scrollX, 0);
                if (side.newText.getScrollX() != scrollX) side.newText.scrollTo(scrollX, 0);
            } else if (holder instanceof UnifiedHolder unifiedHolder) {
                bindUnified(unifiedHolder, line, position);
                unifiedHolder.textOld.setHorizontallyScrolling(!wordWrap);
                unifiedHolder.textNew.setHorizontallyScrolling(!wordWrap);
                if (unifiedHolder.textOld.getScrollX() != scrollX) unifiedHolder.textOld.scrollTo(scrollX, 0);
                if (unifiedHolder.textNew.getScrollX() != scrollX) unifiedHolder.textNew.scrollTo(scrollX, 0);
            }
        }

        void refreshVisibleSelection(@NonNull RecyclerView rv) {
            for (int i = 0; i < rv.getChildCount(); i++) {
                RecyclerView.ViewHolder holder = rv.getChildViewHolder(rv.getChildAt(i));
                int position = holder.getBindingAdapterPosition();
                if (position == RecyclerView.NO_POSITION || position >= diffLines.size()) continue;
                LineDiff line = diffLines.get(position);
                if (holder instanceof SideHolder side) {
                    applyLineSelection(side.old, line.oldLine, position, DiffColumnSelection.SIDE_LEFT, 0);
                    applyLineSelection(side.newText, line.newLine, position, DiffColumnSelection.SIDE_RIGHT, 0);
                } else if (holder instanceof UnifiedHolder unifiedHolder) {
                    if (unifiedHolder.rowOld.getVisibility() == View.VISIBLE) {
                        applyLineSelection(unifiedHolder.textOld, line.oldLine, position,
                                DiffColumnSelection.SIDE_UNIFIED, 0);
                    }
                    if (unifiedHolder.rowNew.getVisibility() == View.VISIBLE) {
                        applyLineSelection(unifiedHolder.textNew, line.newLine, position,
                                DiffColumnSelection.SIDE_UNIFIED, 1);
                    }
                }
            }
        }

        private void applyLineSelection(TextView tv, String rawText, int row, int side, int subLine) {
            String text = rawText == null ? "" : rawText;
            int[] range = selectionOverlay == null
                    ? null : selectionOverlay.getLineSelectionRange(row, side, subLine, text.length());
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
                    return oldSide ? bgDeletedColor : 0;
                }
                case INSERT -> {
                    return oldSide ? 0 : bgInsertedColor;
                }
                case CHANGE -> {
                    return oldSide ? bgDeletedColor : bgInsertedColor;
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
                    showOld(holder, line, position, "-", bgDeletedColor);
                    holder.rowNew.setVisibility(View.GONE);
                }
                case INSERT -> {
                    holder.rowOld.setVisibility(View.GONE);
                    showNew(holder, line, position, "+", bgInsertedColor);
                }
                default -> {
                    showOld(holder, line, position, "-", bgDeletedColor);
                    showNew(holder, line, position, "+", bgInsertedColor);
                }
            }
        }

        private void showOld(UnifiedHolder holder, LineDiff line, int position, String marker, int background) {
            holder.rowOld.setVisibility(View.VISIBLE);
            holder.numOld.setText(line.oldNumber == 0 ? "" : String.valueOf(line.oldNumber));
            holder.markerOld.setText(marker);
            applyLineSelection(holder.textOld, line.oldLine, position, DiffColumnSelection.SIDE_UNIFIED, 0);
            holder.rowOld.setBackgroundColor(background);
        }

        private void showNew(UnifiedHolder holder, LineDiff line, int position, String marker, int background) {
            holder.rowNew.setVisibility(View.VISIBLE);
            holder.numNew.setText(line.newNumber == 0 ? "" : String.valueOf(line.newNumber));
            holder.markerNew.setText(marker);
            applyLineSelection(holder.textNew, line.newLine, position, DiffColumnSelection.SIDE_UNIFIED, 1);
            holder.rowNew.setBackgroundColor(background);
        }

        @Override
        public int getItemCount() {
            return diffLines.size();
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

    private void exportMtcr() {
        if (allClasses.isEmpty()) {
            feedback(R.string.nothing_to_export);
            return;
        }
        String outFileName = ServiceLocator.get().compareRules().suggestedMtcrName(isArscMode());
        File downloadDir = new File("/storage/emulated/0/Download");
        if (!downloadDir.exists()) downloadDir.mkdirs();
        File outFile = new File(downloadDir, outFileName);

        final String exportingLabel = getString(R.string.exporting);
        final ProgressManager progress = new ProgressManager(this, false)
                .setCancellable(true)
                .setOperation(getString(R.string.export))
                .setFile(outFile.getName());
        progress.setText(exportingLabel);
        progress.show();

        final List<ComparedClass> snapshot = new ArrayList<>(allClasses);
        java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
            try {
                writeMtcrArchive(outFile, snapshot, progress::isCancelling, (doneCount, total) -> {
                    progress.setProgress(doneCount, total);
                    progress.setItems(doneCount, total);
                });
                if (progress.isCancelling()) {
                    ServiceLocator.get().compareDexExport().deleteQuietly(outFile);
                    AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> feedback(R.string.cancelled));
                    return;
                }
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () ->
                        feedback(getString(R.string.exported_to_X, outFile.getAbsolutePath())));
            } catch (Exception e) {
                ServiceLocator.get().compareDexExport().deleteQuietly(outFile);
                if (progress.isCancelling()) {
                    AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> feedback(R.string.cancelled));
                    return;
                }
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () ->
                        new ErrorUtil(CompareDexActivity.this).showError(e));
            } finally {
                progress.onFinished();
                progress.dismiss();
            }
        });
        progress.bindFuture(future);
    }

    /**
     * Long-press export: begins generating the `.mtcr` file in internal cache immediately while
     * letting the user choose destination folder and filename (remembering its own last folder).
     */
    private void exportMtcrWithPicker() {
        if (allClasses.isEmpty()) {
            feedback(R.string.nothing_to_export);
            return;
        }
        String exportKey = ServiceLocator.get().compareRules().exportPreferenceKey(isArscMode());
        String defaultName = ServiceLocator.get().compareRules().suggestedMtcrName(isArscMode());
        File cacheDir = ServiceLocator.get().compareRules()
                .exportCacheDir(getCacheDir(), isArscMode());
        ServiceLocator.get().compareDexExport().cleanupStaleExportCache(cacheDir);
        cacheDir.mkdirs();
        File cacheFile = new File(cacheDir,
                ServiceLocator.get().compareRules().pendingExportFileName());

        final List<ComparedClass> snapshot = new ArrayList<>(allClasses);
        final PendingSaveExport state =
                ServiceLocator.get().compareDexExport().newPendingSave(cacheFile);
        final AtomicReference<ProgressManager> waitPmRef = new AtomicReference<>();

        AppExecutors.io().execute(() -> {
            Throwable err = null;
            try {
                writeMtcrArchive(cacheFile, snapshot, state::isCancelled, (doneCount, total) -> {
                    ProgressManager wp = waitPmRef.get();
                    if (wp != null) {
                        wp.setProgress(doneCount, total);
                        wp.setItems(doneCount, total);
                    }
                });
            } catch (Throwable t) {
                err = t;
            }
            PendingSaveExport.Action action = state.onCacheGenerated(err);
            handlePendingSaveAction(state, action);
        });

        FilePickerDialog.Properties props = new FilePickerDialog.Properties();
        props.selection_mode = FilePickerDialog.SINGLE_MODE;
        props.selection_type = FilePickerDialog.DIR_SELECT;
        props.root = Environment.getExternalStorageDirectory();
        props.preferenceKey = exportKey;
        props.allowFileNameInput = true;
        props.defaultFileName = defaultName;
        props.requiredExtension = ".mtcr";
        FilePickerDialog picker = new FilePickerDialog(this, props);
        picker.setTitle(getString(R.string.export));
        picker.setOnCancelListener(() -> {
            PendingSaveExport.Action action = state.onUserCancelled();
            if (action == PendingSaveExport.Action.CLEANUP_CACHE) {
                ServiceLocator.get().compareDexExport().deleteQuietly(cacheFile);
            }
        });
        picker.setDialogSelectionListener(files -> {
            if (files == null || files.length == 0 || TextUtils.isEmpty(files[0])) return;
            File target = new File(files[0]);
            PendingSaveExport.Action action = state.onTargetChosen(target);
            if (action == PendingSaveExport.Action.WAIT_FOR_CACHE) {
                ProgressManager waitProgress = new ProgressManager(this, false)
                        .setCancellable(true)
                        .setOperation(getString(R.string.export))
                        .setFile(target.getName());
                waitProgress.setText(getString(R.string.preparing_file));
                waitProgress.onCancel(() -> {
                    waitPmRef.set(null);
                    PendingSaveExport.Action cancelAction = state.onWaitingCancelled();
                    if (cancelAction == PendingSaveExport.Action.CLEANUP_CACHE) {
                        ServiceLocator.get().compareDexExport().deleteQuietly(cacheFile);
                    }
                    waitProgress.onFinished();
                    waitProgress.dismiss();
                    feedback(R.string.cancelled);
                });
                waitPmRef.set(waitProgress);
                if (state.attachWaitingDismiss(() -> {
                    waitPmRef.set(null);
                    waitProgress.onFinished();
                    waitProgress.dismiss();
                })) {
                    waitProgress.show();
                } else {
                    waitPmRef.set(null);
                }
            } else {
                AppExecutors.io().execute(() -> handlePendingSaveAction(state, action));
            }
        });
        picker.show();
    }

    private void handlePendingSaveAction(
            PendingSaveExport state, PendingSaveExport.Action action) {
        File cacheFile = state.getCacheFile();
        if (action == PendingSaveExport.Action.NONE) return;
        if (action == PendingSaveExport.Action.CLEANUP_CACHE) {
            ServiceLocator.get().compareDexExport().deleteQuietly(cacheFile);
            return;
        }
        if (action == PendingSaveExport.Action.SHOW_ERROR) {
            ServiceLocator.get().compareDexExport().deleteQuietly(cacheFile);
            final Throwable err = state.getError();
            AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                state.dismissWaiting();
                new ErrorUtil(CompareDexActivity.this).showError(err);
            });
            return;
        }
        if (action == PendingSaveExport.Action.MOVE_TO_TARGET) {
            File target = state.getChosenTarget();
            try {
                ServiceLocator.get().compareDexExport().moveExportFile(cacheFile, target);
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    state.dismissWaiting();
                    feedback(R.string.comparison_file_saved);
                });
            } catch (Exception e) {
                ServiceLocator.get().compareDexExport().deleteQuietly(cacheFile);
                AppExecutors.runOnUiIfAlive(CompareDexActivity.this, () -> {
                    state.dismissWaiting();
                    new ErrorUtil(CompareDexActivity.this).showError(e);
                });
            }
        }
    }

    private void writeMtcrArchive(File outFile,
                                  List<ComparedClass> snapshot,
                                  BooleanSupplier cancelled,
                                  @Nullable CompareProgress onProgress) throws Exception {
        final boolean arsc = isArscMode();
        MtcrExportRequest request = new MtcrExportRequest(
                outFile, arsc, snapshot, compareOptions, arscOptions,
                getIntent().getStringArrayListExtra(EXTRA_FILES1),
                getIntent().getStringArrayListExtra(EXTRA_FILES2),
                names1, names2);
        ServiceLocator.get().compareDexExport().writeMtcr(
                request, createEntrySource(arsc), cancelled, onProgress);
    }

    private EntryTextSource createEntrySource(boolean arsc) {
        final MtcrSession archive = mtcrSession;
        final ArscCompareSession arscSession = arscEngine;
        final DexCompareSession dexSession = engine;
        return new EntryTextSource() {
            @Override
            public String leftText(String key) throws Exception {
                if (archive != null) return archive.leftText(key);
                if (arsc) return arscSession != null ? arscSession.leftText(key) : "";
                return dexSession != null ? dexSession.smaliLeft(key) : "";
            }

            @Override
            public String rightText(String key) throws Exception {
                if (archive != null) return archive.rightText(key);
                if (arsc) return arscSession != null ? arscSession.rightText(key) : "";
                return dexSession != null ? dexSession.smaliRight(key) : "";
            }
        };
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (diffListView != null) diffListView.removeCallbacks(horizontalFlingRunnable);
        if (horizontalScroller != null) horizontalScroller.abortAnimation();
        if (!wasMinimizedFinish()) {
            if (mtcrSession != null) {
                mtcrSession.close();
            }
            if (arscEngine != null) {
                arscEngine.release();
            }
            if (engine != null) {
                engine.close();
            }
        }
    }
}
