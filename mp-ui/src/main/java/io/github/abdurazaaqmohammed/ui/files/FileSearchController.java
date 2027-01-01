package io.github.abdurazaaqmohammed.ui.files;
import io.github.abdurazaaqmohammed.privilege.api.PrivilegeManager;

import io.github.abdurazaaqmohammed.util.misc.ErrorUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.views.ResponsiveButtonBar;
import io.github.abdurazaaqmohammed.ui.common.views.FileNameTextView;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Parcelable;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.util.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.views.DialogScrollView;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.files.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.domain.files.ContentHit;
import io.github.abdurazaaqmohammed.domain.files.FileSearch;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.NameMatchMode;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.SearchCriteria;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.SizePreset;
import io.github.abdurazaaqmohammed.domain.files.FileSearch.TimePreset;
import io.github.abdurazaaqmohammed.domain.files.SizeFilter;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.editor.text.TextEditorActivity;
import io.github.abdurazaaqmohammed.util.io.ArchiveLocationDisplay;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafFile;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.files.FileGlobRules;
import io.github.abdurazaaqmohammed.domain.files.SizeUnit;
import io.github.abdurazaaqmohammed.domain.files.SizeUnitRules;
import io.github.abdurazaaqmohammed.domain.files.SearchHistoryRules;

/**
 * File search + find-in-files dialogs extracted from MainActivity.
 * Matching/scanning math lives in domain.files.FileSearch.
 */
public class FileSearchController {

    private static final String PREF_SEARCH_MODE = "file_search_mode";
    private static final String PREF_SEARCH_SUBFOLDERS = "file_search_subfolders";
    private static final String PREF_SEARCH_ADVANCED = "file_search_advanced";
    private static final String PREF_SEARCH_SIZE_PRESET = "file_search_size_preset";
    private static final String PREF_SEARCH_SIZE_MIN = "file_search_size_min";
    private static final String PREF_SEARCH_SIZE_MAX = "file_search_size_max";
    private static final String PREF_SEARCH_SIZE_EXCL = "file_search_size_excl";
    private static final String PREF_SEARCH_TIME_PRESET = "file_search_time_preset";
    private static final String PREF_SEARCH_TIME_MIN = "file_search_time_min";
    private static final String PREF_SEARCH_TIME_MAX = "file_search_time_max";
    private static final String PREF_SEARCH_CONTENT = "file_search_content";
    private static final String PREF_SEARCH_MATCH_CASE = "file_search_match_case";
    private static final String PREF_SEARCH_CONTENT_REGEX = "file_search_content_regex";

    final MainActivity activity;
    final FileSearchCriteriaDialogs criteriaDialogs;
    final FileSearchDialogChrome dialogChrome;
    final FileSearchResultsDialogs resultsDialogs;
    final FileSearchZipResultsDialogs zipResultsDialogs;
    private final FileSearchEngines engines;
    private final FileSearchFindInFilesDialogs findInFiles;
    List<File> lastSearchResults = null;
    File lastSearchStartDir = null;
    boolean lastSearchIsPane1 = true;
    Parcelable searchResultsScrollState = null;

    List<ZipEntryInfo> lastZipResults = null;
    File lastZipFile = null;
    String lastZipSubPath = null;

    List<ContentHit> lastXmlHits = null;
    String lastXmlQuery = null;
    private boolean lastXmlRegex = false;
    private boolean lastXmlMatchCase = false;
    private XmlSearchType lastXmlSearchType = XmlSearchType.XML;
    private boolean lastXmlId2Name = false;
    private boolean lastXmlSubfolders = true;
    enum SearchType { NONE, REGULAR, ZIP, XML }
    SearchType lastSearchType = SearchType.NONE;

    public boolean hasSearchResults() {
        return (lastSearchType == SearchType.REGULAR && lastSearchResults != null && !lastSearchResults.isEmpty())
                || (lastSearchType == SearchType.ZIP && lastZipResults != null && !lastZipResults.isEmpty())
                || (lastSearchType == SearchType.XML && lastXmlHits != null && !lastXmlHits.isEmpty());
    }

    public File getLastSearchStartDir() {
        return lastSearchStartDir != null ? lastSearchStartDir : lastZipFile;
    }

    AlertDialog activeSearchDialog = null;
    boolean shouldRestoreSearchDialogOnResume = false;

    public void onActivityResume() {
        if (shouldRestoreSearchDialogOnResume && hasSearchResults()) {
            if (activeSearchDialog == null || !activeSearchDialog.isShowing()) {
                showLastSearchResultsDialog();
            }
        }
    }

    public void clearLastSearchResults() {
        lastSearchResults = null;
        lastSearchStartDir = null;
        lastZipResults = null;
        lastZipFile = null;
        lastZipSubPath = null;
        lastXmlHits = null;
        lastXmlQuery = null;
        lastSearchType = SearchType.NONE;
        shouldRestoreSearchDialogOnResume = false;
        searchResultsScrollState = null;
        if (activeSearchDialog != null && activeSearchDialog.isShowing()) {
            try {
                activeSearchDialog.dismiss();
            } catch (Exception ignored) {}
        }
        activeSearchDialog = null;
    }

    public void showLastSearchResultsDialog() {
        if (lastSearchType == SearchType.XML && lastXmlHits != null && !lastXmlHits.isEmpty()) {
            showContentHitsDialog(lastXmlHits, lastXmlQuery, lastXmlRegex, lastXmlMatchCase);
        } else if (lastSearchType == SearchType.ZIP && lastZipResults != null && !lastZipResults.isEmpty()) {
            zipResultsDialogs.showZipSearchResultsDialog(lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchType == SearchType.REGULAR && lastSearchResults != null && !lastSearchResults.isEmpty()) {
            resultsDialogs.showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        } else if (lastXmlHits != null && !lastXmlHits.isEmpty()) {
            showContentHitsDialog(lastXmlHits, lastXmlQuery, lastXmlRegex, lastXmlMatchCase);
        } else if (lastZipResults != null && !lastZipResults.isEmpty()) {
            zipResultsDialogs.showZipSearchResultsDialog(lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchResults != null && !lastSearchResults.isEmpty()) {
            resultsDialogs.showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        }
    }

    public FileSearchController(MainActivity activity) {
        this.activity = activity;
        this.criteriaDialogs = new FileSearchCriteriaDialogs(this);
        this.dialogChrome = new FileSearchDialogChrome(this);
        this.resultsDialogs = new FileSearchResultsDialogs(this);
        this.zipResultsDialogs = new FileSearchZipResultsDialogs(this);
        this.engines = new FileSearchEngines(this);
        this.findInFiles = new FileSearchFindInFilesDialogs(this);
    }

    void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    // Build the field error text for an invalid regex pattern.
    static String invalidRegexMessage(Context context, PatternSyntaxException e) {
        return e.getIndex() >= 0
                ? context.getString(R.string.invalid_regex_at_index, e.getIndex())
                : context.getString(R.string.invalid_regex);
    }

    // Show the invalid regex error when no field is available.
    void feedbackInvalidRegex(PatternSyntaxException e) {
        feedback(invalidRegexMessage(activity, e));
        InvalidRegexDialog.show(activity, e);
    }

    /** Where a search runs: the current folder, the selection, or the folder minus the selection. */
    enum SearchScope { CURRENT, SELECTED, EXCLUDE_SELECTED }

    public void showSearchDialog() {
        List<File> selected = selectedSearchItems();
        if (selected.isEmpty()) {
            showSearchDialogUi(SearchScope.CURRENT, Collections.emptyList());
            return;
        }
        CharSequence[] options = {
                activity.getString(R.string.search_scope_selected),
                activity.getString(R.string.search_scope_exclude)
        };
        AlertDialog picker = DialogUtil.showStyled(BaseDialog.builder(activity)
                .setTitle(R.string.search_scope_title)
                .setSingleChoiceItems(options, 0, (d, which) -> {
                    d.dismiss();
                    showSearchDialogUi(which == 0 ? SearchScope.SELECTED : SearchScope.EXCLUDE_SELECTED,
                            selected);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Selected rows of the current pane, or an empty list when nothing is selected. */
    private List<File> selectedSearchItems() {
        RecyclerView pane = activity.getCurrentPane();
        RecyclerView.Adapter<?> rawAdapter = pane == null ? null : pane.getAdapter();
        if (!(rawAdapter instanceof MainFilesArrayAdapter adapter)
                || adapter.isInZip || !adapter.isMultiSelectMode()) {
            return Collections.emptyList();
        }
        List<File> out = new ArrayList<>();
        for (Object item : adapter.getSelectedFiles()) {
            if (item instanceof File file) out.add(file);
        }
        return out;
    }

    private void showSearchDialogUi(SearchScope scope, List<File> selected) {
        View dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_search_files, null);
        DialogScrollView scrollView = dialogView.findViewById(R.id.searchDialogScroll);
        TextView dialogTitle = dialogView.findViewById(R.id.searchDialogTitle);
        ImageButton lastResultsBtn = dialogView.findViewById(R.id.searchLastResultsBtn);
        ImageButton queryHistoryBtn = dialogView.findViewById(R.id.searchQueryHistoryBtn);
        LinearLayout modeTrigger = dialogView.findViewById(R.id.searchModeTrigger);
        TextView modeLabel = dialogView.findViewById(R.id.searchModeLabel);
        View searchQueryRow = dialogView.findViewById(R.id.searchQueryRow);
        AutoCompleteTextView searchQuery = dialogView.findViewById(R.id.searchQuery);
        ImageButton searchQueryClear = dialogView.findViewById(R.id.searchQueryClear);
        ImageView searchHistoryDropdown = dialogView.findViewById(R.id.searchHistoryDropdown);
        CheckBox searchSubfolders = dialogView.findViewById(R.id.searchSubfolders);
        CheckBox advancedSearchCheck = dialogView.findViewById(R.id.advancedSearchCheck);
        LinearLayout advancedSearchLayout = dialogView.findViewById(R.id.advancedSearchLayout);
        LinearLayout sizeFilterRow = dialogView.findViewById(R.id.searchSizeFilterRow);
        TextView sizeFilterTitle = dialogView.findViewById(R.id.searchSizeFilterTitle);
        TextView sizeFilterValue = dialogView.findViewById(R.id.searchSizeFilterValue);
        LinearLayout timeFilterRow = dialogView.findViewById(R.id.searchTimeFilterRow);
        TextView timeFilterTitle = dialogView.findViewById(R.id.searchTimeFilterTitle);
        TextView timeFilterValue = dialogView.findViewById(R.id.searchTimeFilterValue);
        TextView textInsideLabel = dialogView.findViewById(R.id.textInsideLabel);
        View textInsideRow = dialogView.findViewById(R.id.textInsideRow);
        EditText textInsideFile = dialogView.findViewById(R.id.textInsideFile);
        ImageButton textInsideClear = dialogView.findViewById(R.id.textInsideClear);
        ImageButton contentHistoryDropdown = dialogView.findViewById(R.id.contentHistoryDropdown);
        CheckBox matchCase = dialogView.findViewById(R.id.matchCase);
        CheckBox contentRegex = dialogView.findViewById(R.id.useRegex);

        AppFont.applyTo(dialogTitle);
        AppFont.applyTo(modeLabel);
        AppFont.applyTo(searchQuery);
        AppFont.applyTo(searchSubfolders);
        AppFont.applyTo(advancedSearchCheck);
        AppFont.applyTo(sizeFilterTitle);
        AppFont.applyTo(sizeFilterValue);
        AppFont.applyTo(timeFilterTitle);
        AppFont.applyTo(timeFilterValue);
        AppFont.applyTo(textInsideLabel);
        AppFont.applyTo(textInsideFile);
        AppFont.applyTo(matchCase);
        AppFont.applyTo(contentRegex);

        UiStorePort.Store prefs = UiPortsPrefs.uiStore().open(activity.getPackageName() + "_preferences");
        final NameMatchMode[] selectedMode = {NameMatchMode.fromKey(prefs.getString(PREF_SEARCH_MODE, null))};
        final SizePreset[] selectedSizePreset = {SizePreset.fromKey(prefs.getString(PREF_SEARCH_SIZE_PRESET, null))};
        final long[] customMinSize = {prefs.getLong(PREF_SEARCH_SIZE_MIN, -1L)};
        final long[] customMaxSize = {prefs.getLong(PREF_SEARCH_SIZE_MAX, -1L)};
        final boolean[] customMaxExcl = {prefs.getBoolean(PREF_SEARCH_SIZE_EXCL, false)};
        final TimePreset[] selectedTimePreset = {TimePreset.fromKey(prefs.getString(PREF_SEARCH_TIME_PRESET, null))};
        final long[] customMinTime = {prefs.getLong(PREF_SEARCH_TIME_MIN, -1L)};
        final long[] customMaxTime = {prefs.getLong(PREF_SEARCH_TIME_MAX, -1L)};

        modeLabel.setText(FileSearchCriteriaDialogs.nameModeHeaderRes(selectedMode[0]));
        searchSubfolders.setChecked(prefs.getBoolean(PREF_SEARCH_SUBFOLDERS, true));
        boolean savedAdvanced = prefs.getBoolean(PREF_SEARCH_ADVANCED, false);
        advancedSearchCheck.setChecked(savedAdvanced);
        advancedSearchLayout.setVisibility(savedAdvanced ? View.VISIBLE : View.GONE);
        sizeFilterValue.setText(criteriaDialogs.formatSizeSummary(selectedSizePreset[0],
                customMinSize[0], customMaxSize[0], customMaxExcl[0]));
        timeFilterValue.setText(criteriaDialogs.formatTimeSummary(selectedTimePreset[0],
                customMinTime[0], customMaxTime[0]));

        String savedContent = prefs.getString(PREF_SEARCH_CONTENT, "");
        if (savedContent != null && !savedContent.isEmpty()) {
            textInsideFile.setText(savedContent);
        }
        matchCase.setChecked(prefs.getBoolean(PREF_SEARCH_MATCH_CASE, false));
        contentRegex.setChecked(prefs.getBoolean(PREF_SEARCH_CONTENT_REGEX, false));

        String lastMain = UiPortsFiles.searchHistoryStore().lastQuery("search_history");
        if (searchQuery.length() == 0 && !lastMain.isEmpty()) {
            searchQuery.setText(lastMain);
            searchQuery.setSelection(lastMain.length());
        }
        FileSearchDialogChrome.bindCompactInputRow(searchQueryRow, searchQuery, searchQueryClear);
        FileSearchDialogChrome.bindCompactInputRow(textInsideRow, textInsideFile, textInsideClear);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_dropdown_item_1line,
                new ArrayList<>());
        searchQuery.setAdapter(adapter);

        Runnable saveSearchUiPrefs = () -> prefs.edit()
                .putString(PREF_SEARCH_MODE, selectedMode[0].key)
                .putBoolean(PREF_SEARCH_SUBFOLDERS, searchSubfolders.isChecked())
                .putBoolean(PREF_SEARCH_ADVANCED, advancedSearchCheck.isChecked())
                .putString(PREF_SEARCH_SIZE_PRESET, selectedSizePreset[0].key)
                .putLong(PREF_SEARCH_SIZE_MIN, customMinSize[0])
                .putLong(PREF_SEARCH_SIZE_MAX, customMaxSize[0])
                .putBoolean(PREF_SEARCH_SIZE_EXCL, customMaxExcl[0])
                .putString(PREF_SEARCH_TIME_PRESET, selectedTimePreset[0].key)
                .putLong(PREF_SEARCH_TIME_MIN, customMinTime[0])
                .putLong(PREF_SEARCH_TIME_MAX, customMaxTime[0])
                .putString(PREF_SEARCH_CONTENT, textInsideFile.getText() != null
                        ? textInsideFile.getText().toString() : "")
                .putBoolean(PREF_SEARCH_MATCH_CASE, matchCase.isChecked())
                .putBoolean(PREF_SEARCH_CONTENT_REGEX, contentRegex.isChecked())
                .apply();

        AlertDialog dialog = activity.dialogUtil.getDialogBuilder()
                .setView(dialogView)
                .setNegativeButton(android.R.string.cancel, (d, w) -> saveSearchUiPrefs.run())
                .setPositiveButton(activity.getString(android.R.string.search_go), null)
                .create();
        dialog.setOnCancelListener(d -> saveSearchUiPrefs.run());

        advancedSearchCheck.setOnCheckedChangeListener((btn, isChecked) -> {
            if (isChecked && scrollView != null) {
                // Scroll only after the newly visible section has been laid out so
                // getTop()/getBottom() reflect its real measured bounds.
                advancedSearchLayout.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                               int oldLeft, int oldTop, int oldRight, int oldBottom) {
                        v.removeOnLayoutChangeListener(this);
                        scrollView.post(() -> {
                            if (!advancedSearchCheck.isChecked()) return;
                            int viewport = scrollView.getHeight();
                            if (viewport <= 0) return;
                            int revealBottom = bottom - viewport;
                            if (revealBottom <= scrollView.getScrollY()) return;
                            int targetY = Math.max(0, Math.min(top, revealBottom));
                            scrollView.smoothScrollTo(0, targetY);
                        });
                    }
                });
            }
            advancedSearchLayout.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            dialogChrome.applySearchDialogWidth(dialog);
            if (scrollView != null) {
                scrollView.post(scrollView::requestLayout);
            }
        });

        modeTrigger.setOnClickListener(v -> criteriaDialogs.showNameModeSelector(selectedMode[0], mode -> {
            selectedMode[0] = mode;
            modeLabel.setText(FileSearchCriteriaDialogs.nameModeHeaderRes(mode));
            searchQuery.setError(null);
        }));

        sizeFilterRow.setOnClickListener(v -> criteriaDialogs.showSizeFilterSelector(
                selectedSizePreset[0], customMinSize[0], customMaxSize[0],
                (preset, minB, maxB, excl) -> {
                    selectedSizePreset[0] = preset;
                    customMinSize[0] = minB;
                    customMaxSize[0] = maxB;
                    customMaxExcl[0] = excl;
                    sizeFilterValue.setText(criteriaDialogs.formatSizeSummary(preset, minB, maxB, excl));
                }));

        timeFilterRow.setOnClickListener(v -> criteriaDialogs.showTimeFilterSelector(
                selectedTimePreset[0], customMinTime[0], customMaxTime[0],
                (preset, minT, maxT) -> {
                    selectedTimePreset[0] = preset;
                    customMinTime[0] = minT;
                    customMaxTime[0] = maxT;
                    timeFilterValue.setText(criteriaDialogs.formatTimeSummary(preset, minT, maxT));
                }));

        searchHistoryDropdown.setOnClickListener(v ->
                SearchHistoryDropdown.showForInput(activity, searchQuery, searchQuery,
                        "search_history", activity, dialog));

        contentHistoryDropdown.setOnClickListener(v ->
                SearchHistoryDropdown.showForInput(activity, textInsideFile, textInsideFile,
                        "search_content_history", activity, dialog));

        lastResultsBtn.setVisibility(hasSearchResults() ? View.VISIBLE : View.GONE);
        lastResultsBtn.setOnClickListener(v -> {
            saveSearchUiPrefs.run();
            dialog.dismiss();
            showLastSearchResultsDialog();
        });

        queryHistoryBtn.setOnClickListener(v ->
                SearchHistoryDropdown.showForInput(activity, searchQuery, searchQuery,
                        "search_history", activity, dialog));

        final android.graphics.Rect hostFrame = new android.graphics.Rect();
        final int[] lastHostHeight = {0};
        final View hostDecor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
        final ViewTreeObserver.OnGlobalLayoutListener imeRelayoutListener = (hostDecor != null && scrollView != null)
                ? () -> {
                    hostDecor.getWindowVisibleDisplayFrame(hostFrame);
                    int curHeight = hostFrame.height();
                    if (curHeight > 0 && curHeight != lastHostHeight[0]) {
                        lastHostHeight[0] = curHeight;
                        scrollView.post(scrollView::requestLayout);
                    }
                } : null;
        dialog.setOnDismissListener(d -> {
            if (hostDecor != null && imeRelayoutListener != null) {
                ViewTreeObserver vto = hostDecor.getViewTreeObserver();
                if (vto.isAlive()) vto.removeOnGlobalLayoutListener(imeRelayoutListener);
            }
        });

        dialog.setOnShowListener(d -> {
            dialogChrome.trimSearchDialogVerticalInsets(dialog);
            dialogChrome.applySearchDialogWidth(dialog);
            if (scrollView != null) {
                scrollView.post(scrollView::requestLayout);
            }
            searchQuery.requestFocus();
            try {
                if (dialog.getWindow() != null) {
                    dialog.getWindow().setSoftInputMode(
                            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                }
                if (hostDecor != null && imeRelayoutListener != null) {
                    hostDecor.getWindowVisibleDisplayFrame(hostFrame);
                    lastHostHeight[0] = hostFrame.height();
                    ViewTreeObserver vto = hostDecor.getViewTreeObserver();
                    if (vto.isAlive()) vto.addOnGlobalLayoutListener(imeRelayoutListener);
                }
                InputMethodManager imm =
                        (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(searchQuery, InputMethodManager.SHOW_IMPLICIT);
            } catch (Exception ignored) {
            }
            Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positiveButton.setOnClickListener(v -> {
                String query = searchQuery.getText() != null ? searchQuery.getText().toString() : "";
                boolean subfolders = searchSubfolders.isChecked();
                boolean advEnabled = advancedSearchCheck.isChecked();
                String textInside = advEnabled && textInsideFile.getText() != null
                        ? textInsideFile.getText().toString() : "";
                boolean mCase = advEnabled && matchCase.isChecked();
                boolean cRegex = advEnabled && contentRegex.isChecked();

                long minSize = -1L;
                long maxSize = -1L;
                boolean maxSizeExcl = false;
                long minMtime = -1L;
                long maxMtime = -1L;
                boolean maxMtimeExcl = true;

                if (advEnabled) {
                    SizePreset sPreset = selectedSizePreset[0];
                    if (sPreset == SizePreset.CUSTOM) {
                        minSize = customMinSize[0];
                        maxSize = customMaxSize[0];
                        maxSizeExcl = customMaxExcl[0];
                    } else if (sPreset != SizePreset.ANY) {
                        minSize = sPreset.minBytes;
                        maxSize = sPreset.maxBytes;
                        maxSizeExcl = sPreset.maxExclusive;
                    }

                    TimePreset tPreset = selectedTimePreset[0];
                    if (tPreset == TimePreset.CUSTOM) {
                        minMtime = customMinTime[0];
                        maxMtime = customMaxTime[0];
                        maxMtimeExcl = false;
                    } else if (tPreset != TimePreset.ANY) {
                        long[] range = FileSearch.computeTimeRange(
                                tPreset, System.currentTimeMillis(), TimeZone.getDefault(), Locale.getDefault());
                        minMtime = range[0];
                        maxMtime = range[1];
                        maxMtimeExcl = true;
                    }
                }

                SearchCriteria criteria = new SearchCriteria(
                        query, selectedMode[0], subfolders, mCase,
                        textInside, cRegex,
                        minSize, maxSize, maxSizeExcl,
                        minMtime, maxMtime, maxMtimeExcl,
                        FileSearch.MAX_HITS);

                searchQuery.setError(null);
                textInsideFile.setError(null);
                if (!criteria.hasAnyCriteria()) {
                    feedback(R.string.search_query_needed);
                    return;
                }
                if (selectedMode[0] == NameMatchMode.REGEX && !query.isEmpty()) {
                    try {
                        Pattern.compile(query, mCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
                    } catch (PatternSyntaxException e) {
                        searchQuery.setError(invalidRegexMessage(activity, e));
                        InvalidRegexDialog.show(activity, e);
                        return;
                    }
                }
                if (cRegex && !textInside.isEmpty()) {
                    try {
                        Pattern.compile(textInside, mCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
                    } catch (PatternSyntaxException e) {
                        textInsideFile.setError(invalidRegexMessage(activity, e));
                        InvalidRegexDialog.show(activity, e);
                        return;
                    }
                }

                if (!query.isEmpty()) {
                    UiPortsFiles.searchHistoryStore().push("search_history", query);
                }
                if (!textInside.isEmpty()) {
                    UiPortsFiles.searchHistoryStore().push("search_content_history", textInside);
                }
                saveSearchUiPrefs.run();
                dialog.dismiss();
                executeSearch(criteria, scope, selected);
            });
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    private void executeSearch(String query, boolean subfolders, boolean mCase, boolean regex,
            String textInside, long minSize, long maxSize) {
        NameMatchMode mode = regex ? NameMatchMode.REGEX
                : (query != null && (query.contains("*") || query.contains("?"))
                   ? NameMatchMode.WILDCARD : NameMatchMode.CONTAINS);
        executeSearch(new SearchCriteria(
                query, mode, subfolders, mCase, textInside, regex,
                minSize, maxSize, false, -1L, -1L, true, FileSearch.MAX_HITS),
                SearchScope.CURRENT, Collections.emptyList());
    }


    void executeSearch(SearchCriteria criteria, SearchScope scope, List<File> selected) {
        engines.executeSearch(criteria, scope, selected);
    }

    public void showFindInFilesDialog() {
        findInFiles.showFindInFilesDialog();
    }

    public void showXmlSearchDialog() {
        boolean isPane1 = activity.lastPaneSelected == 1;
        RecyclerView.Adapter a = activity.getCurrentPane().getAdapter();
        File targetFile = null;
        if (a instanceof MainFilesArrayAdapter adapter) {
            if (adapter.isInZip && adapter.values != null && adapter.values.length > 0 && adapter.values[0] instanceof ZipEntryInfo) {
                targetFile = ((ZipEntryInfo) adapter.values[0]).getZipFile();
            }
        }
        if (targetFile == null) {
            targetFile = isPane1 ? activity.pane1Folder : activity.pane2Folder;
        }

        File searchTarget = targetFile;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * activity.getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, pad / 2, pad, 0);

        TextInputLayout box = MpFields.outlinedText(dialogContext, activity.getString(R.string.xml_search_text_to_find), null, false);
        EditText queryInput = box.getEditText();
        MpFields.allowLongText(queryInput);
        if (lastXmlQuery != null && !lastXmlQuery.isEmpty()) {
            queryInput.setText(lastXmlQuery);
            queryInput.setSelection(lastXmlQuery.length());
        }
        root.addView(box);

        final XmlSearchType[] types = {
                XmlSearchType.XML,
                XmlSearchType.STRING,
                XmlSearchType.RESOURCE_ID,
                XmlSearchType.COLOR,
                XmlSearchType.INTEGER
        };
        final String[] typeLabels = {
                activity.getString(R.string.xml_search_type_xml),
                activity.getString(R.string.xml_search_type_string),
                activity.getString(R.string.xml_search_type_res_id),
                activity.getString(R.string.xml_search_type_color),
                activity.getString(R.string.xml_search_type_integer)
        };
        int initialTypeIndex = 0;
        for (int i = 0; i < types.length; i++) {
            if (types[i] == lastXmlSearchType) {
                initialTypeIndex = i;
                break;
            }
        }
        final int[] selectedTypeIndex = {initialTypeIndex};
        TextInputLayout typeLayout = MpFields.exposedSelect(dialogContext, activity.getString(R.string.search_type), typeLabels, initialTypeIndex, null);
        MaterialAutoCompleteTextView typeView = (MaterialAutoCompleteTextView) typeLayout.getEditText();
        LinearLayout.LayoutParams typeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        typeLp.topMargin = dp(8);
        root.addView(typeLayout, typeLp);

        LinearLayout optionsRow1 = new LinearLayout(dialogContext);
        optionsRow1.setOrientation(LinearLayout.HORIZONTAL);
        MaterialCheckBox cbId2Name = new MaterialCheckBox(dialogContext);
        cbId2Name.setText(R.string.xml_search_id2name);
        cbId2Name.setChecked(lastXmlId2Name);
        cbId2Name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(cbId2Name);

        MaterialCheckBox cbMatchCase = new MaterialCheckBox(dialogContext);
        cbMatchCase.setText(R.string.match_case);
        cbMatchCase.setChecked(lastXmlMatchCase);
        cbMatchCase.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(cbMatchCase);
        root.addView(optionsRow1);

        LinearLayout optionsRow2 = new LinearLayout(dialogContext);
        optionsRow2.setOrientation(LinearLayout.HORIZONTAL);
        MaterialCheckBox cbRegex = new MaterialCheckBox(dialogContext);
        cbRegex.setText(R.string.translation_regex);
        cbRegex.setChecked(lastXmlRegex);
        cbRegex.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow2.addView(cbRegex);

        MaterialCheckBox cbSubfolders = new MaterialCheckBox(dialogContext);
        cbSubfolders.setText(R.string.search_subfolders);
        cbSubfolders.setChecked(lastXmlSubfolders);
        cbSubfolders.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow2.addView(cbSubfolders);
        root.addView(optionsRow2);

        Runnable syncId2NameState = () -> {
            XmlSearchType t = types[selectedTypeIndex[0]];
            cbId2Name.setEnabled(t == XmlSearchType.XML || t == XmlSearchType.RESOURCE_ID);
        };
        syncId2NameState.run();
        MpFields.bindExposedSelect(typeLayout, typeView, typeLabels, initialTypeIndex, pos -> {
            selectedTypeIndex[0] = pos;
            syncId2NameState.run();
        });

        AlertDialog xmlDialog = builder
                .setTitle(activity.getString(R.string.xml_search))
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        KeyboardUtil.focusOnShow(xmlDialog, queryInput, false);
        xmlDialog.show();
        DialogUtil.keepButtonsHorizontal(xmlDialog);
        DialogUtil.applyAppFont(xmlDialog);
        xmlDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            box.setError(null);
            String q = queryInput.getText() == null ? "" : queryInput.getText().toString().trim();
            if (q.isEmpty()) {
                box.setError(activity.getString(R.string.search_query_needed));
                return;
            }
            boolean matchCase = cbMatchCase.isChecked();
            boolean regex = cbRegex.isChecked();
            if (regex) {
                try {
                    Pattern.compile(q, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException e) {
                    box.setError(invalidRegexMessage(activity, e));
                    InvalidRegexDialog.show(activity, e);
                    return;
                }
            }
            XmlSearchOptions options = new XmlSearchOptions(
                    types[selectedTypeIndex[0]],
                    cbSubfolders.isChecked(),
                    cbId2Name.isChecked(),
                    matchCase,
                    regex);
            // Persist the options only after the pattern passes validation.
            lastXmlSearchType = options.type;
            lastXmlId2Name = options.id2Name;
            lastXmlMatchCase = options.matchCase;
            lastXmlRegex = options.regex;
            lastXmlSubfolders = options.searchSubfolders;
            xmlDialog.dismiss();
            runXmlSearch(searchTarget, q, options);
        });
    }

    private void runXmlSearch(File searchTarget, String query, XmlSearchOptions options) {
        if (options.regex) {
            try {
                Pattern.compile(query, options.matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
                return;
            }
        }
        ProgressManager pm = new ProgressManager(activity, true)
                .setOperation(R.string.xml_search)
                .setControllable(true)
                .setConfirmCancel(false)
                .show();
        pm.setText(activity.rss.getString(R.string.searching));
        final TransferControl control = pm.control();
        final AtomicInteger totalXml = new AtomicInteger(-1);
        Future<?> future = AppExecutors.io().submit(() -> {
            List<ContentHit> hits;
            try {
                hits = FileSearch.searchInXmlFiles(searchTarget, query, options,
                        new FileSearch.Progress() {
                            @Override
                            public void onTotalKnown(int totalFiles) {
                                totalXml.set(totalFiles);
                                if (totalFiles > 0) pm.setTotal(totalFiles);
                            }

                            @Override
                            public void onProgress(int scanned) {
                                int total = totalXml.get();
                                if (total > 0) pm.setProgress(scanned, total);
                                else pm.setItems(scanned, 0);
                                if (scanned == 1 || scanned % 10 == 0 || (total > 0 && scanned == total)) {
                                    pm.setText(total > 0
                                            ? activity.getString(R.string.xml_search_progress_total, scanned, total)
                                            : activity.getString(R.string.xml_search_progress, scanned));
                                }
                            }

                            @Override
                            public boolean isCancelled() {
                                return control.isCancelled();
                            }

                            @Override
                            public void checkpoint() {
                                control.checkpoint();
                            }
                        });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            activity.handler.post(() -> {
                if (control.isCancelled()) {
                    feedback(R.string.xml_search_cancelled);
                    return;
                }
                if (hits.isEmpty()) {
                    feedback(R.string.no_files_found);
                    return;
                }
                lastXmlHits = hits;
                lastXmlQuery = query;
                lastXmlRegex = options.regex;
                lastXmlMatchCase = options.matchCase;
                lastSearchType = SearchType.XML;
                showContentHitsDialog(hits, query, options.regex, options.matchCase);
            });
        });
        pm.bindFuture(future);
    }

    static class XmlFileGroup {
        final String displayName;
        final String fileName;
        final String directoryPath;
        final List<ContentHit> hits = new ArrayList<>();

        XmlFileGroup(String displayName) {
            this.displayName = displayName;
            int lastSlash = displayName.lastIndexOf('/');
            if (lastSlash >= 0) {
                this.fileName = displayName.substring(lastSlash + 1);
                this.directoryPath = "/" + displayName.substring(0, lastSlash);
            } else {
                this.fileName = displayName;
                this.directoryPath = "/";
            }
        }
    }

    void showContentHitsDialog(List<ContentHit> hits, String query, boolean regex, boolean matchCase) {
        FileSearchFilterDialogHelper.showContentHitsDialog(this, hits, query, regex, matchCase);
    }

    void openContentHit(ContentHit hit, String query, boolean regex, boolean matchCase) {
        AppExecutors.io().execute(() -> {
            try {
                File target = hit.file();
                File readableTarget = PrivilegeManager.Staging.ensureReadable(activity, target);
                String entryPath = hit.displayPath();
                Intent intent = new Intent(activity, TextEditorActivity.class);
                String searchQuery = query;
                boolean isRegex = regex;
                if (!isRegex && (query.contains("*") || query.contains("?"))) {
                    Pattern p = FileSearch.compilePattern(query, matchCase, false);
                    if (p != null) {
                        searchQuery = p.pattern();
                        isRegex = true;
                    }
                }
                intent.putExtra("search", searchQuery);
                intent.putExtra("searchRegex", isRegex);
                intent.putExtra("searchMatchCase", matchCase);

                io.github.abdurazaaqmohammed.domain.files.FileGlobRules rules =
                        FileGlobRules.defaultInstance;
                boolean isArchive = readableTarget.isFile() && rules.isArchiveFileName(target.getName())
                        && rules.isDistinctEntryPath(entryPath, target.getName());

                if (isArchive) {
                    // ZipCompat resolves the entry by the browsed name with the
                    // archive's legacy charset applied; java.util.zip's decode
                    // would miss legacy Chinese entries entirely.
                    try {
                        File cacheDir = new File(activity.getCacheDir(), "xml_search_" + System.currentTimeMillis());
                        cacheDir.mkdirs();
                        String entryFileName = new File(entryPath).getName();
                        File tempFile = new File(cacheDir, entryFileName);
                        try (InputStream is = ZipCompat.openEntry(readableTarget, entryPath)) {
                            FileUtils.copyFile(is, tempFile);
                        }

                        intent.putExtra("path", tempFile.getAbsolutePath());
                        intent.putExtra("zf", target.getAbsolutePath());
                        intent.putExtra("zipEntryPath", entryPath);
                        boolean isAxml = false;
                        try (InputStream is = new FileInputStream(tempFile)) {
                            isAxml = FileUtils.isAxml(is);
                        }
                        if (isAxml) {
                            intent.putExtra("axml", true);
                            try {
                                File tmpRss = new File(cacheDir, "resources.arsc");
                                try (InputStream ris = ZipCompat.openEntry(readableTarget, "resources.arsc")) {
                                    FileUtils.copyFile(ris, tmpRss);
                                }
                                // rssPath alone is enough: the editor parses the
                                // resource table and decodes the entry itself.
                                intent.putExtra("rssPath", tmpRss.getAbsolutePath());
                            } catch (IOException ignored) {
                                // archives without resources.arsc still open
                            }
                        }
                    } catch (IOException e) {
                        return;
                    }
                } else {
                    File file = readableTarget;
                    intent.putExtra("path", file.getAbsolutePath());
                    if (!file.getAbsolutePath().equals(target.getAbsolutePath())) {
                        intent.putExtra("rootOriginalPath", target.getAbsolutePath());
                    }
                    boolean isAxml = false;
                    boolean isAbx = false;
                    try (InputStream is = FileUtils.getInputStream(file)) {
                        isAbx = FileUtils.isAbx(is);
                    } catch (Exception ignored) {}
                    if (!isAbx) {
                        try (InputStream is = FileUtils.getInputStream(file)) {
                            isAxml = FileUtils.isAxml(is);
                        } catch (Exception ignored) {}
                    }
                    // Flags only: the editor decodes ABX/AXML itself from the
                    // file; pre-decoded text can exceed the intent/binder size
                    // limit on big files (see FileOpener.handleFileClick).
                    if (isAbx) {
                        intent.putExtra("abx", true);
                    } else if (isAxml) {
                        intent.putExtra("axml", true);
                    }
                }
                AppExecutors.runOnUiIfAlive(activity, () -> activity.startActivityForResult(intent, 757));
            } catch (Exception e) {
                new ErrorUtil(activity).showError(e);
            }
        });
    }
    int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }
}
