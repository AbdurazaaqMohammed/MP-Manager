package io.github.abdurazaaqmohammed.feature.files;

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
import io.github.abdurazaaqmohammed.app.ServiceLocator;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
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
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.widget.NestedScrollView;
import androidx.preference.PreferenceManager;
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
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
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
import io.github.abdurazaaqmohammed.ui.UiFields;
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
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * File search + find-in-files dialogs extracted from MainActivity.
 * Matching/scanning math lives in domain.files.FileSearch.
 */
public class FileSearchController {

    private enum SearchScope { CURRENT_PATH, SELECTED_ITEMS }

    /** Snapshot of the pane's selected items, taken when Search is tapped. */
    private static final class SelectionSnapshot {
        final List<File> files;
        final List<ZipEntryInfo> zipEntries;

        SelectionSnapshot(List<File> files, List<ZipEntryInfo> zipEntries) {
            this.files = files;
            this.zipEntries = zipEntries;
        }

        boolean isEmpty() {
            return files.isEmpty() && zipEntries.isEmpty();
        }
    }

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

    private final MainActivity activity;
    private List<File> lastSearchResults = null;
    private File lastSearchStartDir = null;
    private boolean lastSearchIsPane1 = true;
    private Parcelable searchResultsScrollState = null;

    private List<ZipEntryInfo> lastZipResults = null;
    private File lastZipFile = null;
    private String lastZipSubPath = null;

    private List<ContentHit> lastXmlHits = null;
    private String lastXmlQuery = null;
    private boolean lastXmlRegex = false;
    private boolean lastXmlMatchCase = false;
    private XmlSearchType lastXmlSearchType = XmlSearchType.XML;
    private boolean lastXmlId2Name = false;
    private boolean lastXmlSubfolders = true;
    private enum SearchType { NONE, REGULAR, ZIP, XML }
    private SearchType lastSearchType = SearchType.NONE;

    public boolean hasSearchResults() {
        return (lastSearchType == SearchType.REGULAR && lastSearchResults != null && !lastSearchResults.isEmpty())
                || (lastSearchType == SearchType.ZIP && lastZipResults != null && !lastZipResults.isEmpty())
                || (lastSearchType == SearchType.XML && lastXmlHits != null && !lastXmlHits.isEmpty());
    }

    public File getLastSearchStartDir() {
        return lastSearchStartDir != null ? lastSearchStartDir : lastZipFile;
    }

    private AlertDialog activeSearchDialog = null;
    private boolean shouldRestoreSearchDialogOnResume = false;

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
            showZipSearchResultsDialog(lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchType == SearchType.REGULAR && lastSearchResults != null && !lastSearchResults.isEmpty()) {
            showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        } else if (lastXmlHits != null && !lastXmlHits.isEmpty()) {
            showContentHitsDialog(lastXmlHits, lastXmlQuery, lastXmlRegex, lastXmlMatchCase);
        } else if (lastZipResults != null && !lastZipResults.isEmpty()) {
            showZipSearchResultsDialog(lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchResults != null && !lastSearchResults.isEmpty()) {
            showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        }
    }

    public FileSearchController(MainActivity activity) {
        this.activity = activity;
    }

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    // Build the field error text for an invalid regex pattern.
    private static String invalidRegexMessage(Context context, PatternSyntaxException e) {
        return e.getIndex() >= 0
                ? context.getString(R.string.invalid_regex_at_index, e.getIndex())
                : context.getString(R.string.invalid_regex);
    }

    // Show the invalid regex error when no field is available.
    private void feedbackInvalidRegex(PatternSyntaxException e) {
        feedback(invalidRegexMessage(activity, e));
        InvalidRegexDialog.show(activity, e);
    }

    public void showSearchDialog() {
        SelectionSnapshot selection = snapshotCurrentSelection();
        if (selection.isEmpty()) {
            showSearchDialog(SearchScope.CURRENT_PATH, selection);
        } else {
            showSearchScopeDialog(selection);
        }
    }

    private void showSearchScopeDialog(SelectionSnapshot selection) {
        CharSequence[] options = new CharSequence[]{
                activity.getString(R.string.search_in_current_path),
                activity.getString(R.string.search_in_selected_items)
        };
        AlertDialog scopeDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.search)
                .setSingleChoiceItems(options, -1, (d, which) -> {
                    d.dismiss();
                    showSearchDialog(which == 0 ? SearchScope.CURRENT_PATH : SearchScope.SELECTED_ITEMS,
                            selection);
                }));
        applyChrome(scopeDialog);
        applyScopeChoiceFont(scopeDialog);
    }

    private static void applyScopeChoiceFont(AlertDialog dialog) {
        ListView list = dialog.getListView();
        if (list == null) return;
        list.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override
            public void onChildViewAdded(View parent, View child) {
                applyFontToTextViews(child);
            }

            @Override
            public void onChildViewRemoved(View parent, View child) {
            }
        });
        for (int i = 0; i < list.getChildCount(); i++) {
            applyFontToTextViews(list.getChildAt(i));
        }
    }

    private static void applyFontToTextViews(View view) {
        if (view == null) return;
        if (view instanceof TextView text) AppFont.applyTo(text);
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                applyFontToTextViews(group.getChildAt(i));
            }
        }
    }

    private SelectionSnapshot snapshotCurrentSelection() {
        RecyclerView pane = activity.getCurrentPane();
        if (pane == null || !(pane.getAdapter() instanceof MainFilesArrayAdapter adapter)
                || adapter.selectedPositions.isEmpty()) {
            return new SelectionSnapshot(Collections.emptyList(), Collections.emptyList());
        }
        List<Integer> positions = new ArrayList<>(adapter.selectedPositions);
        Collections.sort(positions);
        List<File> files = new ArrayList<>();
        List<ZipEntryInfo> zipEntries = new ArrayList<>();
        for (int position : positions) {
            // Row 0 is always the synthetic ".." entry, in archives too.
            if (position <= 0 || position >= adapter.values.length) continue;
            Object item = adapter.values[position];
            if (adapter.isInZip) {
                if (item instanceof ZipEntryInfo entry && entry.getFullPath() != null
                        && !entry.getFullPath().isEmpty()) {
                    zipEntries.add(entry);
                }
            } else if (item instanceof File file) {
                if (!"..".equals(file.getName())) files.add(file);
            }
        }
        return new SelectionSnapshot(Collections.unmodifiableList(files),
                Collections.unmodifiableList(zipEntries));
    }

    private void showSearchDialog(SearchScope scope, SelectionSnapshot selection) {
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

        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(activity);
        final NameMatchMode[] selectedMode = {NameMatchMode.fromKey(prefs.getString(PREF_SEARCH_MODE, null))};
        final SizePreset[] selectedSizePreset = {SizePreset.fromKey(prefs.getString(PREF_SEARCH_SIZE_PRESET, null))};
        final long[] customMinSize = {prefs.getLong(PREF_SEARCH_SIZE_MIN, -1L)};
        final long[] customMaxSize = {prefs.getLong(PREF_SEARCH_SIZE_MAX, -1L)};
        final boolean[] customMaxExcl = {prefs.getBoolean(PREF_SEARCH_SIZE_EXCL, false)};
        final TimePreset[] selectedTimePreset = {TimePreset.fromKey(prefs.getString(PREF_SEARCH_TIME_PRESET, null))};
        final long[] customMinTime = {prefs.getLong(PREF_SEARCH_TIME_MIN, -1L)};
        final long[] customMaxTime = {prefs.getLong(PREF_SEARCH_TIME_MAX, -1L)};

        modeLabel.setText(nameModeHeaderRes(selectedMode[0]));
        searchSubfolders.setChecked(prefs.getBoolean(PREF_SEARCH_SUBFOLDERS, true));
        boolean savedAdvanced = prefs.getBoolean(PREF_SEARCH_ADVANCED, false);
        advancedSearchCheck.setChecked(savedAdvanced);
        advancedSearchLayout.setVisibility(savedAdvanced ? View.VISIBLE : View.GONE);
        sizeFilterValue.setText(formatSizeSummary(selectedSizePreset[0],
                customMinSize[0], customMaxSize[0], customMaxExcl[0]));
        timeFilterValue.setText(formatTimeSummary(selectedTimePreset[0],
                customMinTime[0], customMaxTime[0]));

        String savedContent = prefs.getString(PREF_SEARCH_CONTENT, "");
        if (savedContent != null && !savedContent.isEmpty()) {
            textInsideFile.setText(savedContent);
        }
        matchCase.setChecked(prefs.getBoolean(PREF_SEARCH_MATCH_CASE, false));
        contentRegex.setChecked(prefs.getBoolean(PREF_SEARCH_CONTENT_REGEX, false));

        String lastMain = ServiceLocator.get().searchHistoryStore().lastQuery("search_history");
        if (searchQuery.length() == 0 && !lastMain.isEmpty()) {
            searchQuery.setText(lastMain);
            searchQuery.setSelection(lastMain.length());
        }
        bindCompactInputRow(searchQueryRow, searchQuery, searchQueryClear);
        bindCompactInputRow(textInsideRow, textInsideFile, textInsideClear);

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
            applySearchDialogWidth(dialog);
            if (scrollView != null) {
                scrollView.post(scrollView::requestLayout);
            }
        });

        modeTrigger.setOnClickListener(v -> showNameModeSelector(selectedMode[0], mode -> {
            selectedMode[0] = mode;
            modeLabel.setText(nameModeHeaderRes(mode));
            searchQuery.setError(null);
        }));

        sizeFilterRow.setOnClickListener(v -> showSizeFilterSelector(
                selectedSizePreset[0], customMinSize[0], customMaxSize[0],
                (preset, minB, maxB, excl) -> {
                    selectedSizePreset[0] = preset;
                    customMinSize[0] = minB;
                    customMaxSize[0] = maxB;
                    customMaxExcl[0] = excl;
                    sizeFilterValue.setText(formatSizeSummary(preset, minB, maxB, excl));
                }));

        timeFilterRow.setOnClickListener(v -> showTimeFilterSelector(
                selectedTimePreset[0], customMinTime[0], customMaxTime[0],
                (preset, minT, maxT) -> {
                    selectedTimePreset[0] = preset;
                    customMinTime[0] = minT;
                    customMaxTime[0] = maxT;
                    timeFilterValue.setText(formatTimeSummary(preset, minT, maxT));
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
            trimSearchDialogVerticalInsets(dialog);
            applySearchDialogWidth(dialog);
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
                    ServiceLocator.get().searchHistoryStore().push("search_history", query);
                }
                if (!textInside.isEmpty()) {
                    ServiceLocator.get().searchHistoryStore().push("search_content_history", textInside);
                }
                saveSearchUiPrefs.run();
                dialog.dismiss();
                executeSearch(criteria, scope, selection);
            });
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    private interface SizeSelectionCallback {
        void onSelected(SizePreset preset, long minBytes, long maxBytes, boolean maxExclusive);
    }

    private interface TimeSelectionCallback {
        void onSelected(TimePreset preset, long minMtimeMs, long maxMtimeMs);
    }

    private static int nameModeHeaderRes(NameMatchMode mode) {
        if (mode == null) return R.string.search_header_contains;
        return switch (mode) {
            case PREFIX -> R.string.search_header_prefix;
            case SUFFIX -> R.string.search_header_suffix;
            case EXACT -> R.string.search_header_exact;
            case WILDCARD -> R.string.search_header_wildcard;
            case REGEX -> R.string.search_header_regex;
            case CONTAINS -> R.string.search_header_contains;
        };
    }

    private void showNameModeSelector(NameMatchMode current, java.util.function.Consumer<NameMatchMode> onPick) {
        NameMatchMode[] modes = NameMatchMode.values();
        CharSequence[] labels = new CharSequence[modes.length];
        int checked = 0;
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == current) checked = i;
            labels[i] = switch (modes[i]) {
                case CONTAINS -> activity.getString(R.string.search_mode_contains);
                case PREFIX -> activity.getString(R.string.search_mode_prefix);
                case SUFFIX -> activity.getString(R.string.search_mode_suffix);
                case EXACT -> activity.getString(R.string.exactly_match);
                case WILDCARD -> activity.getString(R.string.search_mode_wildcard);
                case REGEX -> activity.getString(R.string.search_mode_regex);
            };
        }
        AlertDialog picker = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    onPick.accept(modes[which]);
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(picker);
    }

    private String formatSizeSummary(SizePreset preset, long minB, long maxB, boolean maxExcl) {
        String any = activity.getString(R.string.search_any_size);
        if (preset == null || preset == SizePreset.ANY) return any;
        if (preset == SizePreset.CUSTOM) {
            return FileSearch.formatSizeRange(minB, maxB, maxExcl, any);
        }
        return FileSearch.formatSizeRange(preset.minBytes, preset.maxBytes, preset.maxExclusive, any);
    }

    private void showSizeFilterSelector(SizePreset current, long curMin, long curMax,
            SizeSelectionCallback onPick) {
        SizePreset[] presets = {
                SizePreset.ANY, SizePreset.CUSTOM, SizePreset.ZERO, SizePreset.ZERO_TO_10KB,
                SizePreset.TEN_KB_TO_1MB, SizePreset.ONE_TO_10MB, SizePreset.TEN_TO_100MB,
                SizePreset.HUNDRED_MB_TO_1GB, SizePreset.AT_LEAST_1GB
        };
        CharSequence[] labels = new CharSequence[presets.length];
        int checked = 0;
        for (int i = 0; i < presets.length; i++) {
            if (presets[i] == current) checked = i;
            if (presets[i] == SizePreset.CUSTOM) {
                labels[i] = activity.getString(R.string.customize);
            } else {
                labels[i] = formatSizeSummary(presets[i], -1L, -1L, false);
            }
        }
        AlertDialog picker = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.search_filter_size)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    SizePreset chosen = presets[which];
                    d.dismiss();
                    if (chosen == SizePreset.CUSTOM) {
                        showCustomSizeDialog(curMin, curMax, onPick);
                    } else {
                        onPick.onSelected(chosen, chosen.minBytes, chosen.maxBytes, chosen.maxExclusive);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(picker);
    }

    private void showCustomSizeDialog(long initialMin, long initialMax, SizeSelectionCallback onPick) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, dp(8), pad, 0);

        final CharSequence[] units = {"B", "KB", "MB", "GB"};
        final long[] mults = {1L, 1024L, 1024L * 1024L, 1024L * 1024L * 1024L};
        final int[] minUnitIdx = {bestSizeUnitIndex(initialMin)};
        final int[] maxUnitIdx = {bestSizeUnitIndex(initialMax)};

        TextInputLayout minField = MpFields.outlinedText(
                ctx, ctx.getString(R.string.search_size_from), null, false);
        EditText minEdit = minField.getEditText();
        if (minEdit != null) {
            minEdit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            if (initialMin >= 0L) minEdit.setText(formatForUnit(initialMin, mults[minUnitIdx[0]]));
        }
        TextInputLayout minUnitField = MpFields.exposedSelect(
                ctx, "", units, minUnitIdx[0], idx -> minUnitIdx[0] = idx);
        LinearLayout minRow = buildSizeBoundRow(ctx, minField, minUnitField);
        root.addView(minRow);

        TextInputLayout maxField = MpFields.outlinedText(
                ctx, ctx.getString(R.string.search_size_to), null, false);
        EditText maxEdit = maxField.getEditText();
        if (maxEdit != null) {
            maxEdit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            if (initialMax >= 0L) maxEdit.setText(formatForUnit(initialMax, mults[maxUnitIdx[0]]));
        }
        TextInputLayout maxUnitField = MpFields.exposedSelect(
                ctx, "", units, maxUnitIdx[0], idx -> maxUnitIdx[0] = idx);
        LinearLayout maxRow = buildSizeBoundRow(ctx, maxField, maxUnitField);
        root.addView(maxRow);

        AlertDialog customDialog = builder
                .setTitle(R.string.search_custom_size_title)
                .setView(KeyboardUtil.boundedScroll(ctx, root))
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        customDialog.setOnShowListener(d -> {
            KeyboardUtil.resizeForIme(customDialog);
            customDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String minStr = minEdit != null && minEdit.getText() != null
                        ? minEdit.getText().toString().trim() : "";
                String maxStr = maxEdit != null && maxEdit.getText() != null
                        ? maxEdit.getText().toString().trim() : "";
                long parsedMin = -1L;
                long parsedMax = -1L;
                if (!minStr.isEmpty()) {
                    parsedMin = parseUnitSize(minStr, mults[minUnitIdx[0]]);
                    if (parsedMin < 0L) {
                        minField.setError(ctx.getString(R.string.search_size_invalid));
                        return;
                    }
                }
                minField.setError(null);
                if (!maxStr.isEmpty()) {
                    parsedMax = parseUnitSize(maxStr, mults[maxUnitIdx[0]]);
                    if (parsedMax < 0L) {
                        maxField.setError(ctx.getString(R.string.search_size_invalid));
                        return;
                    }
                }
                maxField.setError(null);
                if (parsedMin == -1L && parsedMax == -1L) {
                    customDialog.dismiss();
                    onPick.onSelected(SizePreset.ANY, -1L, -1L, false);
                    return;
                }
                if (parsedMin != -1L && parsedMax != -1L && parsedMin > parsedMax) {
                    long tmp = parsedMin;
                    parsedMin = parsedMax;
                    parsedMax = tmp;
                }
                customDialog.dismiss();
                onPick.onSelected(SizePreset.CUSTOM, parsedMin, parsedMax, false);
            });
        });
        customDialog.show();
        DialogUtil.keepButtonsHorizontal(customDialog);
        applyChrome(customDialog);
    }

    private LinearLayout buildSizeBoundRow(Context ctx, TextInputLayout valueField, TextInputLayout unitField) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams valLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.8f);
        valLp.setMarginEnd(dp(8));
        valueField.setLayoutParams(valLp);
        LinearLayout.LayoutParams unitLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f);
        unitField.setLayoutParams(unitLp);
        row.addView(valueField);
        row.addView(unitField);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(8);
        row.setLayoutParams(rowLp);
        return row;
    }

    private static int bestSizeUnitIndex(long bytes) {
        if (bytes <= 0L) return 1; // KB default for empty or 0
        if (bytes % (1024L * 1024L * 1024L) == 0L) return 3;
        if (bytes % (1024L * 1024L) == 0L) return 2;
        if (bytes % 1024L == 0L) return 1;
        return 0;
    }

    private static String formatForUnit(long bytes, long mult) {
        if (bytes % mult == 0L) return String.valueOf(bytes / mult);
        return String.format(Locale.US, "%.2f", bytes / (double) mult);
    }

    private static long parseUnitSize(String text, long mult) {
        try {
            double v = Double.parseDouble(text);
            if (v < 0 || Double.isNaN(v) || Double.isInfinite(v)) return -1L;
            double scaled = v * mult;
            if (scaled > Long.MAX_VALUE) return -1L;
            return Math.round(scaled);
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private String formatTimeSummary(TimePreset preset, long minMs, long maxMs) {
        if (preset == null || preset == TimePreset.ANY) return activity.getString(R.string.search_any_time);
        return switch (preset) {
            case TODAY -> activity.getString(R.string.search_time_today);
            case YESTERDAY -> activity.getString(R.string.search_time_yesterday);
            case THIS_WEEK -> activity.getString(R.string.search_time_this_week);
            case LAST_WEEK -> activity.getString(R.string.search_time_last_week);
            case THIS_MONTH -> activity.getString(R.string.search_time_this_month);
            case LAST_MONTH -> activity.getString(R.string.search_time_last_month);
            case THIS_YEAR -> activity.getString(R.string.search_time_this_year);
            case CUSTOM -> formatCustomTimeRange(minMs, maxMs);
            case ANY -> activity.getString(R.string.search_any_time);
        };
    }

    private String formatCustomTimeRange(long minMs, long maxMs) {
        if (minMs <= 0L && maxMs <= 0L) return activity.getString(R.string.search_any_time);
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        if (minMs <= 0L) return "≤ " + fmt.format(new Date(maxMs));
        if (maxMs <= 0L) return "≥ " + fmt.format(new Date(minMs));
        return fmt.format(new Date(minMs)) + " - " + fmt.format(new Date(maxMs));
    }

    private void showTimeFilterSelector(TimePreset current, long curMin, long curMax,
            TimeSelectionCallback onPick) {
        TimePreset[] presets = {
                TimePreset.ANY, TimePreset.CUSTOM, TimePreset.TODAY, TimePreset.YESTERDAY,
                TimePreset.THIS_WEEK, TimePreset.LAST_WEEK, TimePreset.THIS_MONTH,
                TimePreset.LAST_MONTH, TimePreset.THIS_YEAR
        };
        CharSequence[] labels = new CharSequence[presets.length];
        int checked = 0;
        for (int i = 0; i < presets.length; i++) {
            if (presets[i] == current) checked = i;
            labels[i] = presets[i] == TimePreset.CUSTOM
                    ? activity.getString(R.string.customize)
                    : formatTimeSummary(presets[i], -1L, -1L);
        }
        AlertDialog picker = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.search_filter_time)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    TimePreset chosen = presets[which];
                    d.dismiss();
                    if (chosen == TimePreset.CUSTOM) {
                        showCustomTimeDialog(curMin, curMax, onPick);
                    } else {
                        onPick.onSelected(chosen, -1L, -1L);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(picker);
    }

    private void showCustomTimeDialog(long initialMin, long initialMax, TimeSelectionCallback onPick) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context ctx = builder.getContext();
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, dp(8), pad, 0);

        final long[] fromMs = {initialMin};
        final long[] toMs = {initialMax};
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());

        addTimeBoundRow(ctx, root, R.string.search_time_from,
                fromMs[0] > 0L ? fmt.format(new Date(fromMs[0])) : ctx.getString(R.string.search_time_not_set),
                valueView -> pickDateTime(fromMs[0], true, picked -> {
                    fromMs[0] = picked;
                    valueView.setText(fmt.format(new Date(picked)));
                }),
                valueView -> {
                    fromMs[0] = -1L;
                    valueView.setText(R.string.search_time_not_set);
                });

        addTimeBoundRow(ctx, root, R.string.search_time_to,
                toMs[0] > 0L ? fmt.format(new Date(toMs[0])) : ctx.getString(R.string.search_time_not_set),
                valueView -> pickDateTime(toMs[0], false, picked -> {
                    toMs[0] = picked;
                    valueView.setText(fmt.format(new Date(picked)));
                }),
                valueView -> {
                    toMs[0] = -1L;
                    valueView.setText(R.string.search_time_not_set);
                });

        AlertDialog customDialog = DialogUtil.showHorizontal(builder
                .setTitle(R.string.search_custom_time_title)
                .setView(KeyboardUtil.boundedScroll(ctx, root))
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    long f = fromMs[0];
                    long t = toMs[0];
                    if (f <= 0L && t <= 0L) {
                        onPick.onSelected(TimePreset.ANY, -1L, -1L);
                    } else {
                        if (f > 0L && t > 0L && f > t) {
                            long tmp = f;
                            f = t;
                            t = tmp;
                        }
                        onPick.onSelected(TimePreset.CUSTOM, f, t);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(customDialog);
    }

    private void addTimeBoundRow(Context ctx, LinearLayout parent, int labelRes, String initialText,
            java.util.function.Consumer<TextView> onPick, java.util.function.Consumer<TextView> onClear) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        textCol.setPadding(0, dp(6), dp(8), dp(6));

        TextView label = new TextView(ctx);
        label.setText(labelRes);
        label.setTextSize(14);
        AppFont.applyTo(label);
        textCol.addView(label);

        TextView value = new TextView(ctx);
        value.setText(initialText);
        value.setTextSize(12);
        value.setTextColor(MaterialColors.getColor(value, com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(value);
        textCol.addView(value);

        textCol.setOnClickListener(v -> onPick.accept(value));
        row.addView(textCol);

        MaterialButton clearBtn = UiButtons.create(ctx, R.string.clear, 0, UiButtons.Variant.TEXT);
        UiButtons.configureCompactPill(clearBtn);
        clearBtn.setOnClickListener(v -> onClear.accept(value));
        row.addView(clearBtn);

        parent.addView(row);
    }

    private void pickDateTime(long seedMs, boolean startOfDayDefault,
            java.util.function.LongConsumer onPicked) {
        Calendar cal = Calendar.getInstance();
        if (seedMs > 0L) {
            cal.setTimeInMillis(seedMs);
        } else {
            cal.set(Calendar.HOUR_OF_DAY, startOfDayDefault ? 0 : 23);
            cal.set(Calendar.MINUTE, startOfDayDefault ? 0 : 59);
        }
        new DatePickerDialog(activity, (view, year, month, dayOfMonth) -> {
            cal.set(Calendar.YEAR, year);
            cal.set(Calendar.MONTH, month);
            cal.set(Calendar.DAY_OF_MONTH, dayOfMonth);
            new TimePickerDialog(activity, (timeView, hourOfDay, minute) -> {
                cal.set(Calendar.HOUR_OF_DAY, hourOfDay);
                cal.set(Calendar.MINUTE, minute);
                cal.set(Calendar.SECOND, startOfDayDefault ? 0 : 59);
                cal.set(Calendar.MILLISECOND, startOfDayDefault ? 0 : 999);
                onPicked.accept(cal.getTimeInMillis());
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }

    /** Format the localized advanced-search toggle label with a directional chevron. */
    static String formatAdvancedToggleLabel(String label, boolean expanded) {
        String base = label == null ? "" : label;
        return base + (expanded ? " ▲" : " ▼");
    }

    private static void bindCompactInputRow(View row, EditText input, View clearButton) {
        if (input == null) return;
        if (row != null) {
            row.setActivated(input.hasFocus());
            input.setOnFocusChangeListener((v, hasFocus) -> row.setActivated(hasFocus));
        }
        if (clearButton != null) {
            clearButton.setVisibility(input.length() > 0 ? View.VISIBLE : View.GONE);
            clearButton.setOnClickListener(v -> {
                input.setText("");
                input.setError(null);
                input.requestFocus();
            });
            input.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    clearButton.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
                }
            });
        }
    }

    private void trimSearchDialogVerticalInsets(AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        View decor = dialog.getWindow().getDecorView();
        Drawable bg = decor.getBackground();
        if (!(bg instanceof InsetDrawable inset) || inset.getDrawable() == null) return;
        Rect padding = new Rect();
        inset.getPadding(padding);
        int maxVertical = dp(6);
        if (padding.top <= maxVertical && padding.bottom <= maxVertical) return;
        dialog.getWindow().setBackgroundDrawable(new InsetDrawable(
                inset.getDrawable(),
                padding.left,
                Math.min(padding.top, maxVertical),
                padding.right,
                Math.min(padding.bottom, maxVertical)));
    }

    private void applySearchDialogWidth(AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        int screenWidth = activity.getResources().getDisplayMetrics().widthPixels;
        int width = Math.min(dp(560), Math.round(screenWidth * 0.94f));
        dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void executeSearch(String query, boolean subfolders, boolean mCase, boolean regex,
            String textInside, long minSize, long maxSize) {
        NameMatchMode mode = regex ? NameMatchMode.REGEX
                : (query != null && (query.contains("*") || query.contains("?"))
                   ? NameMatchMode.WILDCARD : NameMatchMode.CONTAINS);
        executeSearch(new SearchCriteria(
                query, mode, subfolders, mCase, textInside, regex,
                minSize, maxSize, false, -1L, -1L, true, FileSearch.MAX_HITS));
    }

    private static final class ProgressUi {
        final TextView folderView;
        final TextView checkingView;
        final TextView countView;
        final TextView previewView;

        ProgressUi(TextView folderView, TextView checkingView, TextView countView, TextView previewView) {
            this.folderView = folderView;
            this.checkingView = checkingView;
            this.countView = countView;
            this.previewView = previewView;
        }
    }

    private ProgressUi buildSearchProgressView(Context dialogContext, String headerPath,
            MaterialAlertDialogBuilder builder) {
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * activity.getResources().getDisplayMetrics().density + 0.5f);
        layout.setPadding(pad, pad / 2, pad, pad / 2);

        TextView folderView = new TextView(dialogContext);
        AppFont.applyTo(folderView);
        folderView.setEllipsize(TextUtils.TruncateAt.START);
        folderView.setSingleLine(true);
        folderView.setText(headerPath);
        folderView.setTextSize(13);
        layout.addView(folderView);

        LinearProgressIndicator progressBar = new LinearProgressIndicator(dialogContext);
        progressBar.setIndeterminate(true);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(8);
        barLp.bottomMargin = dp(6);
        progressBar.setLayoutParams(barLp);
        layout.addView(progressBar);

        TextView checkingView = new TextView(dialogContext);
        AppFont.applyTo(checkingView);
        checkingView.setEllipsize(TextUtils.TruncateAt.START);
        checkingView.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        checkingView.setSingleLine(true);
        checkingView.setText(activity.getString(R.string.search_elapsed_scanning, formatElapsedMs(0L)));
        checkingView.setTextSize(12);
        checkingView.setPadding(0, dp(2), 0, dp(6));
        layout.addView(checkingView);

        TextView countView = new TextView(dialogContext);
        countView.setText(activity.getString(R.string.search_found_count, 0));
        countView.setTextSize(14);
        countView.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(countView);
        layout.addView(countView);

        TextView previewView = new TextView(dialogContext);
        AppFont.applyTo(previewView);
        previewView.setTextSize(12);
        previewView.setMaxLines(5);
        previewView.setEllipsize(TextUtils.TruncateAt.END);
        previewView.setPadding(0, dp(6), 0, 0);
        layout.addView(previewView);

        builder.setView(layout);
        builder.setCancelable(false);
        return new ProgressUi(folderView, checkingView, countView, previewView);
    }

    private static String formatElapsedMs(long elapsedMs) {
        long totalSec = Math.max(0L, elapsedMs / 1000L);
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }

    private void executeSearch(SearchCriteria criteria) {
        executeSearch(criteria, SearchScope.CURRENT_PATH,
                new SelectionSnapshot(Collections.emptyList(), Collections.emptyList()));
    }

    private void executeSearch(SearchCriteria criteria, SearchScope scope,
            SelectionSnapshot selection) {
        if (scope == null) scope = SearchScope.CURRENT_PATH;
        if (selection == null) {
            selection = new SelectionSnapshot(Collections.emptyList(), Collections.emptyList());
        }
        boolean isPane1 = activity.lastPaneSelected == 1;
        File startDir = isPane1 ? activity.pane1Folder : activity.pane2Folder;

        RecyclerView.Adapter<?> rawAdapter = activity.getCurrentPane().getAdapter();
        if (!(rawAdapter instanceof MainFilesArrayAdapter adapter)) {
            feedback(R.string.search_ftp_unsupported);
            return;
        }
        if (adapter.isInZip) {
            File zipFile = null;
            if (adapter.values != null && adapter.values.length > 0 && adapter.values[0] instanceof ZipEntryInfo) {
                zipFile = ((ZipEntryInfo) adapter.values[0]).getZipFile();
            }
            if (zipFile == null) {
                feedback(R.string.search_zip_unsupported);
                return;
            }
            executeZipSearch(zipFile, adapter.currentZipPath, criteria, isPane1,
                    scope, selection.zipEntries);
            return;
        }
        if (criteria.matchMode == NameMatchMode.REGEX && criteria.hasNameQuery()) {
            try {
                Pattern.compile(criteria.nameQuery, criteria.matchCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
                return;
            }
        }
        if (criteria.contentRegex && criteria.hasContentFilter()) {
            try {
                Pattern.compile(criteria.textInside, criteria.matchCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
                return;
            }
        }

        boolean selectedOnly = scope == SearchScope.SELECTED_ITEMS;
        List<File> searchRoots = selectedOnly
                ? selection.files : Collections.singletonList(startDir);
        Collection<File> excludedPaths = selectedOnly
                ? Collections.emptyList() : selection.files;

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(activity.rss.getString(R.string.searching));
        ProgressUi progressUi = buildSearchProgressView(builder.getContext(),
                startDir.getAbsolutePath(), builder);

        boolean[] cancelled = {false};
        boolean[] stopped = {false};
        boolean[] finished = {false};
        boolean[] limitReached = {false};

        builder.setPositiveButton(R.string.stop, (d, which) -> {
            stopped[0] = true;
            cancelled[0] = true;
        });

        builder.setNegativeButton(android.R.string.cancel, (d, which) -> cancelled[0] = true);

        AlertDialog progressDialog = builder.create();
        progressDialog.show();
        DialogUtil.keepButtonsHorizontal(progressDialog);
        applyChrome(progressDialog);

        List<String> matchedNames = new ArrayList<>();
        long[] lastUiUpdate = {0};
        AtomicInteger scannedCount = new AtomicInteger(0);
        AtomicReference<String> lastNativeHit = new AtomicReference<>("");
        boolean[] usingNative = {false};
        long searchStartMs = SystemClock.elapsedRealtime();

        Runnable heartbeat = new Runnable() {
            @Override
            public void run() {
                if (finished[0] || cancelled[0]) return;
                String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                int scanned = scannedCount.get();
                if (usingNative[0]) {
                    progressUi.checkingView.setText(formatNativeStatus(searchStartMs, lastNativeHit.get()));
                } else if (scanned == 0) {
                    progressUi.checkingView.setText(
                            activity.getString(R.string.search_elapsed_scanning, elapsed));
                } else {
                    progressUi.checkingView.setText(
                            activity.getString(R.string.search_scanned_elapsed, scanned, elapsed));
                }
                activity.handler.postDelayed(this, 500L);
            }
        };
        progressDialog.setOnDismissListener(d -> {
            finished[0] = true;
            activity.handler.removeCallbacks(heartbeat);
        });
        activity.handler.postDelayed(heartbeat, 500L);

        AppExecutors.io().execute(() -> {
            List<File> results = new ArrayList<>();
            boolean nativeHandled = false;
            String startPath = startDir.getAbsolutePath();
            boolean canUseNative = !selectedOnly && excludedPaths.isEmpty()
                    && !SafFs.isSafPath(startPath)
                    && PrivilegeManager.Native.hasNativeBinary(activity)
                    && FileSearch.canUseNativeSearch(criteria);
            if (canUseNative) {
                usingNative[0] = true;
                String nativeQuery = FileSearch.buildNativeQuery(criteria);
                int flags = FileSearch.buildNativeFlags(criteria);
                long nativeMin = criteria.minSize;
                long nativeMax = (criteria.maxSizeExclusive && criteria.maxSize > 0L)
                        ? criteria.maxSize - 1L : criteria.maxSize;
                boolean needFileOnly = criteria.hasSizeFilter() || criteria.hasContentFilter();
                nativeHandled = PrivilegeManager.Native.find(
                        activity, startPath, nativeQuery, flags, criteria.textInside,
                        nativeMin, nativeMax, FileSearch.MAX_HITS,
                        hit -> {
                            if (needFileOnly && hit.isDirectory()) return;
                            File hitFile = new File(hit.path()) {
                                @Override public boolean isDirectory() { return hit.isDirectory(); }
                                @Override public boolean isFile() { return hit.isFile(); }
                                @Override public long length() { return hit.size(); }
                                @Override public long lastModified() { return hit.mtimeMs(); }
                            };
                            results.add(hitFile);
                            if (results.size() >= FileSearch.MAX_HITS) limitReached[0] = true;
                            String hitName = hitFile.getName();
                            lastNativeHit.set(hitName);
                            publishSearchHit(matchedNames, hitFile, results.size(),
                                    progressUi.checkingView, progressUi.countView, progressUi.previewView,
                                    formatNativeStatus(searchStartMs, hitName));
                        },
                        () -> cancelled[0]);
                if (!nativeHandled && !cancelled[0]) {
                    results.clear();
                    limitReached[0] = false;
                    lastNativeHit.set("");
                    synchronized (matchedNames) {
                        matchedNames.clear();
                    }
                }
            }
            if (!nativeHandled && !cancelled[0]) {
                usingNative[0] = false;
                boolean privOps = PrivilegeManager.Files.fileOpsOn(activity);
                FileSearch.ContentOpener contentOpener = f -> {
                    try {
                        return FileUtils.getInputStream(f);
                    } catch (IOException | SecurityException e) {
                        if (privOps) {
                            return PrivilegeManager.Staging.openInputStream(activity, f);
                        }
                        throw e;
                    }
                };
                results.addAll(FileSearch.searchByName(searchRoots, criteria, excludedPaths,
                        dir -> {
                            try {
                                if (privOps) {
                                    return PrivilegeManager.Files.listWithStat(activity, dir.getAbsolutePath());
                                }
                            } catch (Exception ignored) {
                            }
                            return null;
                        },
                        contentOpener,
                        new FileSearch.SearchCallback() {
                            @Override
                            public void onFolderEntered(File folder) {
                                long now = System.currentTimeMillis();
                                if (now - lastUiUpdate[0] > 100) {
                                    lastUiUpdate[0] = now;
                                    String path = folder.getAbsolutePath();
                                    activity.handler.post(() -> progressUi.folderView.setText(path));
                                }
                            }

                            @Override
                            public void onFileChecking(File file) {
                                int count = scannedCount.incrementAndGet();
                                long now = System.currentTimeMillis();
                                if (now - lastUiUpdate[0] > 100) {
                                    lastUiUpdate[0] = now;
                                    String name = file.getName();
                                    String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                                    activity.handler.post(() -> progressUi.checkingView.setText(
                                            activity.getString(R.string.search_scanned_elapsed, count, elapsed)
                                                    + " · " + name));
                                }
                            }

                            @Override
                            public void onFileFound(File file, int totalFound) {
                                publishSearchHit(matchedNames, file, totalFound,
                                        progressUi.checkingView, progressUi.countView,
                                        progressUi.previewView, null);
                            }

                            @Override
                            public boolean isCancelled() {
                                return cancelled[0];
                            }

                            @Override
                            public void onLimitReached() {
                                limitReached[0] = true;
                            }
                        }));
            }

            activity.handler.post(() -> {
                finished[0] = true;
                activity.handler.removeCallbacks(heartbeat);
                try {
                    progressDialog.dismiss();
                } catch (Exception ignored) {
                }

                if (cancelled[0] && !stopped[0]) {
                    return;
                }
                if (limitReached[0]) {
                    feedback(R.string.search_exceed);
                }

                if (results.isEmpty()) {
                    feedback(R.string.no_files_found);
                } else {
                    lastSearchResults = results;
                    lastSearchStartDir = startDir;
                    lastSearchIsPane1 = isPane1;
                    showSearchResultsDialog(startDir, results, isPane1);
                }
            });
        });
    }

    private String formatNativeStatus(long searchStartMs, String lastHit) {
        String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
        String base = activity.getString(R.string.search_elapsed_scanning, elapsed);
        return (lastHit == null || lastHit.isEmpty()) ? base : base + " · " + lastHit;
    }

    private void publishSearchHit(List<String> matchedNames, File file, int totalFound,
                                  TextView checkingView, TextView countView, TextView previewView,
                                  String checkingStatus) {
        String name = file.getName();
        synchronized (matchedNames) {
            if (matchedNames.size() >= 10) matchedNames.remove(0);
            matchedNames.add(name);
            StringBuilder sb = new StringBuilder();
            for (String n : matchedNames) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("• ").append(n);
            }
            String preview = sb.toString();
            activity.handler.post(() -> {
                if (checkingStatus != null) checkingView.setText(checkingStatus);
                countView.setText(activity.getString(R.string.search_found_count, totalFound));
                previewView.setText(preview);
            });
        }
    }

    public void showSearchResultsDialog(File startDir, List<File> results, boolean isPane1) {
        lastSearchResults = results;
        lastSearchStartDir = startDir;
        lastSearchIsPane1 = isPane1;
        lastSearchType = SearchType.REGULAR;

        List<File> allResults = new ArrayList<>(results);
        List<File> filteredResults = new ArrayList<>(results);
        // Secondary search state. refinedBase stays empty until a refinement is
        // applied, so the plain name/path filter keeps working against the full
        // result set until the user explicitly scopes a search.
        List<File> refinedBase = new ArrayList<>();
        Map<File, String> contentSnippets = new HashMap<>();

        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(16);
        header.setPadding(pad, pad, pad, dp(8));

        TextView titleText = new TextView(dialogContext);
        titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
        titleText.setTextSize(18);
        titleText.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(titleText);
        titleText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        header.addView(titleText);

        MaterialButton filterBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_search_24, dialogContext.getString(R.string.filter));
        header.addView(filterBtn);

        MaterialButton refineBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_manage_search_24,
                dialogContext.getString(R.string.search_within_results));
        header.addView(refineBtn);
        root.addView(header);

        TextInputLayout filterField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.filter), null, false);
        EditText searchInput = filterField.getEditText();
        if (searchInput != null) {
            searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
        }
        filterField.setVisibility(View.GONE);
        root.addView(filterField);

        filterBtn.setOnClickListener(v -> {
            if (filterField.getVisibility() == View.VISIBLE) {
                filterField.setVisibility(View.GONE);
                if (searchInput != null) searchInput.setText("");
            } else {
                filterField.setVisibility(View.VISIBLE);
                if (searchInput != null) searchInput.requestFocus();
            }
        });

        RecyclerView list = new RecyclerView(dialogContext);
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
        list.setLayoutParams(listParams);
        root.addView(list);

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, false);

        MaterialButton expandBtn = UiButtons.create(
                dialogContext, R.string.open_in_pane, R.drawable.fullscreen_24px, UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(expandBtn);
        bottomBar.addView(expandBtn);

        MaterialButton clearBtn = UiButtons.create(dialogContext, R.string.clear, 0, UiButtons.Variant.TEXT);
        UiButtons.configureCompactPill(clearBtn);
        UiButtons.applyErrorStyle(clearBtn, false);
        bottomBar.addView(clearBtn);

        MaterialButton closeBtn = UiButtons.create(dialogContext, R.string.close, 0, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(closeBtn);
        bottomBar.addView(closeBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder.setView(root).create();

        activeSearchDialog = dialog;
        shouldRestoreSearchDialogOnResume = true;

        dialog.setOnDismissListener(d -> {
            if (activeSearchDialog == dialog) {
                activeSearchDialog = null;
            }
        });

        expandBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            dialog.dismiss();
            // Opening the visible (possibly refined) set in the pane keeps the
            // pane consistent with what the results dialog is showing.
            openSearchResultsInPane(startDir, new ArrayList<>(filteredResults), isPane1);
        });

        clearBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            searchResultsScrollState = null;
            clearLastSearchResults();
            dialog.dismiss();
        });

        closeBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            if (list.getLayoutManager() != null) {
                searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
            }
            dialog.dismiss();
        });

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(8), dp(16), dp(8));

                ImageView icon = new ImageView(dialogContext);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(28), dp(28));
                icon.setLayoutParams(iconLp);
                icon.setImageResource(R.drawable.baseline_search_24);
                row.addView(icon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                textLp.setMarginStart(dp(12));
                textCol.setLayoutParams(textLp);

                FileNameTextView title = new FileNameTextView(dialogContext);
                title.setTextSize(14);
                title.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(title);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(title);

                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                sub.setTextColor(MaterialColors.getColor(sub,
                        com.google.android.material.R.attr.colorOnSurfaceVariant));
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.START);
                textCol.addView(sub);

                row.addView(textCol);
                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                File f = filteredResults.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                ImageView icon = (ImageView) row.getChildAt(0);
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);

                FileNameTextView.setFileName(title, f.getName(), f.isDirectory());
                String snippet = contentSnippets.get(f);
                sub.setText(snippet != null ? snippet : (f.getParent() != null ? f.getParent() : ""));
                icon.setColorFilter(null);
                icon.setImageDrawable(
                        FileIconSpec.drawableForPath(activity, f.getPath(), f.isDirectory(), activity.theme));

                row.setOnClickListener(v -> {
                    if (list.getLayoutManager() != null) {
                        searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
                    }
                    if (f.isDirectory()) {
                        activity.clearGreen(isPane1);
                        activity.setSelectedPane(isPane1 ? 1 : 2);
                        activity.loadFolderInPaneAsync(f, isPane1);
                    } else {
                        MainFilesArrayAdapter a = activity.getCurrentFilesAdapter();
                        if (a == null) a = activity.paneFilesAdapter(isPane1);
                        if (a != null && a.getFileOpener() != null) {
                            a.getFileOpener().handleFileClick(f, f.getName());
                        }
                    }
                });

                row.setOnLongClickListener(v -> {
                    showSearchResultRowActions(dialogContext, f, isPane1, dialog,
                            allResults, refinedBase, filteredResults, contentSnippets, titleText, this);
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return filteredResults.size();
            }
        };
        list.setAdapter(adapter);

        if (searchInput != null) {
            searchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                    filteredResults.clear();
                    // After a refinement the filter box narrows the refined set;
                    // before it, it keeps narrowing the full result list.
                    List<File> base = refinedBase.isEmpty() ? allResults : refinedBase;
                    for (File f : base) {
                        if (q.isEmpty() || f.getName().toLowerCase(Locale.ROOT).contains(q)
                                || (f.getParent() != null && f.getParent().toLowerCase(Locale.ROOT).contains(q))) {
                            filteredResults.add(f);
                        }
                    }
                    titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
                    adapter.notifyDataSetChanged();
                }
            });
        }

        refineBtn.setOnClickListener(v -> showRefineResultsDialog(
                allResults, filteredResults, refinedBase, contentSnippets,
                titleText, adapter));

        if (searchResultsScrollState != null) {
            list.post(() -> {
                if (list.getLayoutManager() != null && searchResultsScrollState != null) {
                    list.getLayoutManager().onRestoreInstanceState(searchResultsScrollState);
                }
            });
        }

        activity.dialogUtil.styleAlertDialog(dialog);
        dialog.show();
    }

    private void showSearchResultRowActions(Context dialogContext, File f, boolean isPane1,
            AlertDialog resultsDialog, List<File> allResults, List<File> refinedBase,
            List<File> filteredResults, Map<File, String> contentSnippets, TextView titleText,
            RecyclerView.Adapter<?> adapter) {
        showLocateResultMenu(f.getName(), isPane1,
                () -> {
                    shouldRestoreSearchDialogOnResume = false;
                    resultsDialog.dismiss();
                    activity.locateFileInPane(f, isPane1, true);
                },
                () -> {
                    if (activity.locateFileInPane(f, !isPane1, false)) {
                        String direction = isPane1 ? "->" : "<-";
                        MpFeedback.show(activity,
                                activity.getString(R.string.locate) + ' ' + direction + ": " + f.getName(),
                                null);
                    }
                },
                () -> copyTextToClipboard(f instanceof SafFile
                        ? SafFile.displayPathOf(f) : f.getAbsolutePath()),
                () -> {
                    allResults.remove(f);
                    refinedBase.remove(f);
                    filteredResults.remove(f);
                    contentSnippets.remove(f);
                    lastSearchResults = new ArrayList<>(allResults);
                    titleText.setText(activity.getString(R.string.search_results_count,
                            filteredResults.size()));
                    adapter.notifyDataSetChanged();
                });
    }

    private void showLocateResultMenu(String title, boolean isPane1,
            Runnable onLocateSame, Runnable onLocateOther,
            Runnable onCopyPath, Runnable onRemove) {
        String direction = isPane1 ? "->" : "<-";
        CharSequence[] items = {
                activity.getString(R.string.locate),
                activity.getString(R.string.locate) + ' ' + direction,
                activity.getString(R.string.copy_path),
                activity.getString(R.string.remove_from_results)
        };
        AlertDialog actionDialog = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(title)
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0 -> onLocateSame.run();
                        case 1 -> onLocateOther.run();
                        case 2 -> onCopyPath.run();
                        case 3 -> onRemove.run();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null));
        applyChrome(actionDialog);
    }

    private void copyTextToClipboard(String text) {
        if (text == null) return;
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("path", text));
            feedback(activity.getString(R.string.copied_to_clipboard, text));
        }
    }

    /**
     * Secondary search scoped to the current result list: file content, name or
     * path with the usual regex/wildcard rules, or a size expression. The
     * refined set replaces the visible rows and becomes the base for further
     * refinements until Reset restores the full list.
     */
    private void showRefineResultsDialog(List<File> allResults,
            List<File> filteredResults, List<File> refinedBase,
            Map<File, String> contentSnippets, TextView titleText,
            RecyclerView.Adapter<?> adapter) {
        List<File> scope = new ArrayList<>(filteredResults);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        int pad = Extensions.dp2px(dialogContext, 16);

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, Extensions.dp2px(dialogContext, 4), pad, 0);

        final String[] modeLabels = {
                dialogContext.getString(R.string.refine_mode_content),
                dialogContext.getString(R.string.refine_mode_name),
                dialogContext.getString(R.string.refine_mode_size)
        };

        TextInputLayout queryBox = MpFields.outlinedText(dialogContext,
                dialogContext.getString(R.string.refine_query_content), null, false);
        EditText queryInput = queryBox.getEditText();
        queryInput.setInputType(InputType.TYPE_CLASS_TEXT);
        MpFields.allowLongText(queryBox);
        LinearLayout.LayoutParams queryLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        queryLp.topMargin = Extensions.dp2px(dialogContext, 8);

        TextView sizeHelp = smallLabel(dialogContext);
        sizeHelp.setText(R.string.refine_size_help);
        sizeHelp.setPadding(0, Extensions.dp2px(dialogContext, 4), 0, 0);
        sizeHelp.setVisibility(View.GONE);

        MaterialCheckBox regexCheck = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.regex), false, null);

        MaterialCheckBox caseCheck = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case), false, null);

        final int[] mode = {0};
        TextInputLayout modeLayout = MpFields.exposedSelect(dialogContext,
                dialogContext.getString(R.string.search_type), modeLabels, 0, position -> {
            mode[0] = position;
            boolean size = position == 2;
            queryBox.setHint(dialogContext.getString(size ? R.string.refine_query_size
                    : position == 0 ? R.string.refine_query_content : R.string.refine_query_name));
            sizeHelp.setVisibility(size ? View.VISIBLE : View.GONE);
            regexCheck.setVisibility(size ? View.GONE : View.VISIBLE);
            caseCheck.setVisibility(size ? View.GONE : View.VISIBLE);
        });
        root.addView(modeLayout, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(queryBox, queryLp);
        root.addView(sizeHelp);
        root.addView(regexCheck);
        root.addView(caseCheck);

        // Bound measurement because AppCompat replaces custom-view LayoutParams.
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout initially reserves only the footer minimum.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int backgroundInset = Extensions.dp2px(dialogContext, 24);
        builder.setBackgroundInsetTop(backgroundInset)
                .setBackgroundInsetBottom(backgroundInset);
        AlertDialog dialog = builder
                .setTitle(dialogContext.getString(R.string.refine_scope_count, scope.size()))
                .setView(scroll)
                .setPositiveButton(R.string.refine_search, null)
                .setNeutralButton(R.string.refine_reset, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.show();
        applyChrome(dialog);

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            refinedBase.clear();
            contentSnippets.clear();
            filteredResults.clear();
            filteredResults.addAll(allResults);
            titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
            adapter.notifyDataSetChanged();
            dialog.dismiss();
        });

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            queryBox.setError(null);
            String q = queryInput.getText() != null ? queryInput.getText().toString().trim() : "";
            boolean matchCase = caseCheck.isChecked();
            boolean regex = regexCheck.isChecked();

            if (mode[0] == 2) {
                SizeFilter.Range range;
                try {
                    range = SizeFilter.parse(q);
                } catch (IllegalArgumentException e) {
                    queryBox.setError(dialogContext.getString(R.string.refine_invalid_size));
                    return;
                }
                List<File> matched = new ArrayList<>();
                for (File f : scope) {
                    if (f == null || !f.isFile()) continue;
                    long len = f.length();
                    if (!range.matches(len)) continue;
                    matched.add(f);
                }
                if (matched.isEmpty()) {
                    feedback(R.string.refine_no_matches);
                    return;
                }
                applyRefinement(matched, null, filteredResults, refinedBase,
                        contentSnippets, titleText, adapter);
                dialog.dismiss();
                return;
            }

            if (q.isEmpty()) {
                queryBox.setError(dialogContext.getString(R.string.refine_empty_query));
                return;
            }
            if (regex) {
                try {
                    Pattern.compile(q, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException e) {
                    queryBox.setError(invalidRegexMessage(dialogContext, e));
                    InvalidRegexDialog.show(activity, e);
                    return;
                }
            }

            if (mode[0] == 1) {
                List<File> matched = new ArrayList<>();
                for (File f : scope) {
                    if (FileSearch.nameOrPathMatches(f, q, matchCase, regex)) matched.add(f);
                }
                if (matched.isEmpty()) {
                    feedback(R.string.refine_no_matches);
                    return;
                }
                applyRefinement(matched, null, filteredResults, refinedBase,
                        contentSnippets, titleText, adapter);
                dialog.dismiss();
                return;
            }

            ProgressManager pm = new ProgressManager(activity, true)
                    .setOperation(R.string.searching)
                    .setControllable(true)
                    .setConfirmCancel(false)
                    .show();
            pm.setText(dialogContext.getString(R.string.refine_searching_content, scope.size()));
            TransferControl control = pm.control();
            final String needle = q;
            final boolean fCase = matchCase;
            final boolean fRegex = regex;
            Future<?> future = AppExecutors.io().submit(() -> {
                Map<File, String> matched;
                try {
                    matched = FileSearch.refineByContent(scope, needle, fCase, fRegex,
                            new FileSearch.Progress() {
                                @Override
                                public void onProgress(int scanned) {
                                    pm.setItems(scanned, scope.size());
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
                    if (control.isCancelled()) return;
                    if (matched.isEmpty()) {
                        feedback(R.string.refine_no_matches);
                        return;
                    }
                    applyRefinement(new ArrayList<>(matched.keySet()), matched,
                            filteredResults, refinedBase, contentSnippets, titleText, adapter);
                    dialog.dismiss();
                });
            });
            pm.bindFuture(future);
        });
    }

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static TextView smallLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(label);
        return label;
    }

    private static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private void applyRefinement(List<File> matched, Map<File, String> newSnippets,
            List<File> filteredResults, List<File> refinedBase,
            Map<File, String> contentSnippets, TextView titleText,
            RecyclerView.Adapter<?> adapter) {
        contentSnippets.keySet().retainAll(matched);
        if (newSnippets != null) contentSnippets.putAll(newSnippets);
        refinedBase.clear();
        refinedBase.addAll(matched);
        filteredResults.clear();
        filteredResults.addAll(matched);
        titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
        adapter.notifyDataSetChanged();
    }

    public void openSearchResultsInPane(File startDir, List<File> results, boolean isPane1) {
        lastSearchResults = results;
        lastSearchStartDir = startDir;
        lastSearchIsPane1 = isPane1;
        File[] resArray = results.toArray(new File[0]);
        activity.setCurrentFolder(startDir.getPath() + " - Search results", Arrays.asList(resArray));
        RecyclerView pane = activity.findViewById(isPane1 ? R.id.listViewPane1 : R.id.listViewPane2);
        MainFilesArrayAdapter adapter = new MainFilesArrayAdapter(activity, resArray, startDir, isPane1, false, null);
        adapter.setSearchResultsMode(true);
        pane.setAdapter(adapter);
    }

    private void executeZipSearch(File zipFile, String currentSubPath, SearchCriteria criteria,
            boolean isPane1, SearchScope scope, List<ZipEntryInfo> selectedZipEntries) {
        if (criteria.matchMode == NameMatchMode.REGEX && criteria.hasNameQuery()) {
            try {
                Pattern.compile(criteria.nameQuery, criteria.matchCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
                return;
            }
        }
        if (criteria.contentRegex && criteria.hasContentFilter()) {
            try {
                Pattern.compile(criteria.textInside, criteria.matchCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
                return;
            }
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        builder.setTitle(activity.rss.getString(R.string.searching));
        ProgressUi progressUi = buildSearchProgressView(builder.getContext(),
                ArchiveLocationDisplay.format(zipFile, currentSubPath), builder);

        boolean[] cancelled = {false};
        boolean[] stopped = {false};
        boolean[] finished = {false};
        boolean[] limitReached = {false};

        builder.setPositiveButton(R.string.stop, (d, which) -> {
            stopped[0] = true;
            cancelled[0] = true;
        });

        builder.setNegativeButton(android.R.string.cancel, (d, which) -> cancelled[0] = true);

        AlertDialog progressDialog = builder.create();
        progressDialog.show();
        DialogUtil.keepButtonsHorizontal(progressDialog);
        applyChrome(progressDialog);

        List<String> matchedNames = new ArrayList<>();
        long[] lastUiUpdate = {0};
        AtomicInteger scannedCount = new AtomicInteger(0);
        long searchStartMs = SystemClock.elapsedRealtime();

        Runnable heartbeat = new Runnable() {
            @Override
            public void run() {
                if (finished[0] || cancelled[0]) return;
                String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                int scanned = scannedCount.get();
                progressUi.checkingView.setText(scanned == 0
                        ? activity.getString(R.string.search_elapsed_scanning, elapsed)
                        : activity.getString(R.string.search_scanned_elapsed, scanned, elapsed));
                activity.handler.postDelayed(this, 500L);
            }
        };
        progressDialog.setOnDismissListener(d -> {
            finished[0] = true;
            activity.handler.removeCallbacks(heartbeat);
        });
        activity.handler.postDelayed(heartbeat, 500L);

        List<ZipEntryInfo> scopeSelection = selectedZipEntries == null
                ? Collections.emptyList() : selectedZipEntries;
        boolean selectedOnly = scope == SearchScope.SELECTED_ITEMS;
        AppExecutors.io().execute(() -> {
            FileSearch.SearchCallback callback = new FileSearch.SearchCallback() {
                        @Override
                        public void onFolderEntered(File folder) {
                            long now = System.currentTimeMillis();
                            if (now - lastUiUpdate[0] > 100) {
                                lastUiUpdate[0] = now;
                                String path = folder.getPath();
                                activity.handler.post(() -> progressUi.folderView.setText(path));
                            }
                        }

                        @Override
                        public void onFileChecking(File file) {
                            int count = scannedCount.incrementAndGet();
                            long now = System.currentTimeMillis();
                            if (now - lastUiUpdate[0] > 100) {
                                lastUiUpdate[0] = now;
                                String name = file.getName();
                                String elapsed = formatElapsedMs(SystemClock.elapsedRealtime() - searchStartMs);
                                activity.handler.post(() -> progressUi.checkingView.setText(
                                        activity.getString(R.string.search_scanned_elapsed, count, elapsed)
                                                + " · " + name));
                            }
                        }

                        @Override
                        public void onFileFound(File file, int totalFound) {
                            synchronized (matchedNames) {
                                if (matchedNames.size() >= 10) matchedNames.remove(0);
                                matchedNames.add(file.getName());
                                StringBuilder sb = new StringBuilder();
                                for (String n : matchedNames) {
                                    if (sb.length() > 0) sb.append("\n");
                                    sb.append("• ").append(n);
                                }
                                String preview = sb.toString();
                                activity.handler.post(() -> {
                                    progressUi.countView.setText(
                                            activity.getString(R.string.search_found_count, totalFound));
                                    progressUi.previewView.setText(preview);
                                });
                            }
                        }

                        @Override
                        public boolean isCancelled() {
                            return cancelled[0];
                        }

                        @Override
                        public void onLimitReached() {
                            limitReached[0] = true;
                        }
            };
            List<ZipEntryInfo> results = selectedOnly
                    ? FileSearch.searchZipEntriesInSelection(zipFile, scopeSelection, criteria, callback)
                    : FileSearch.searchZipEntries(zipFile, currentSubPath, criteria, scopeSelection, callback);

            activity.handler.post(() -> {
                finished[0] = true;
                activity.handler.removeCallbacks(heartbeat);
                try {
                    progressDialog.dismiss();
                } catch (Exception ignored) {
                }

                if (cancelled[0] && !stopped[0]) {
                    return;
                }
                if (limitReached[0]) {
                    feedback(R.string.search_exceed);
                }

                if (results.isEmpty()) {
                    feedback(R.string.no_files_found);
                } else {
                    lastZipResults = results;
                    lastZipFile = zipFile;
                    lastZipSubPath = currentSubPath;
                    lastSearchIsPane1 = isPane1;
                    showZipSearchResultsDialog(zipFile, currentSubPath, results, isPane1);
                }
            });
        });
    }

    public void showZipSearchResultsDialog(File zipFile, String currentSubPath, List<ZipEntryInfo> results, boolean isPane1) {
        lastZipResults = results;
        lastZipFile = zipFile;
        lastZipSubPath = currentSubPath;
        lastSearchIsPane1 = isPane1;
        lastSearchType = SearchType.ZIP;

        List<ZipEntryInfo> allResults = new ArrayList<>(results);
        List<ZipEntryInfo> filteredResults = new ArrayList<>(results);

        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(16);
        header.setPadding(pad, pad, pad, dp(8));

        TextView titleText = new TextView(dialogContext);
        titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
        titleText.setTextSize(18);
        titleText.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(titleText);
        titleText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        header.addView(titleText);

        MaterialButton filterBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_search_24, dialogContext.getString(R.string.filter));
        header.addView(filterBtn);
        root.addView(header);

        TextInputLayout filterField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.filter), null, false);
        EditText searchInput = filterField.getEditText();
        if (searchInput != null) {
            searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
            AppFont.applyTo(searchInput);
        }
        filterField.setVisibility(View.GONE);
        root.addView(filterField);

        filterBtn.setOnClickListener(v -> {
            if (filterField.getVisibility() == View.VISIBLE) {
                filterField.setVisibility(View.GONE);
                if (searchInput != null) searchInput.setText("");
            } else {
                filterField.setVisibility(View.VISIBLE);
                if (searchInput != null) searchInput.requestFocus();
            }
        });

        RecyclerView list = new RecyclerView(dialogContext);
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
        list.setLayoutParams(listParams);
        root.addView(list);

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, true);

        MaterialButton clearBtn = UiButtons.create(dialogContext, R.string.clear, 0, UiButtons.Variant.TEXT);
        UiButtons.configureCompactPill(clearBtn);
        UiButtons.applyErrorStyle(clearBtn, false);
        bottomBar.addView(clearBtn);

        MaterialButton closeBtn = UiButtons.create(dialogContext, R.string.close, 0, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(closeBtn);
        bottomBar.addView(closeBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setView(root)
                .create();

        activeSearchDialog = dialog;
        shouldRestoreSearchDialogOnResume = true;

        dialog.setOnDismissListener(d -> {
            if (activeSearchDialog == dialog) {
                activeSearchDialog = null;
            }
        });

        clearBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            searchResultsScrollState = null;
            clearLastSearchResults();
            dialog.dismiss();
        });

        closeBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            if (list.getLayoutManager() != null) {
                searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
            }
            dialog.dismiss();
        });

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(8), dp(16), dp(8));

                ImageView icon = new ImageView(dialogContext);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(28), dp(28));
                icon.setLayoutParams(iconLp);
                icon.setImageResource(R.drawable.baseline_search_24);
                row.addView(icon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                textLp.setMarginStart(dp(12));
                textCol.setLayoutParams(textLp);

                TextView title = new TextView(dialogContext);
                title.setTextSize(14);
                title.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(title);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.START);
                textCol.addView(title);

                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                sub.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.START);
                textCol.addView(sub);

                row.addView(textCol);
                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                ZipEntryInfo entry = filteredResults.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                ImageView icon = (ImageView) row.getChildAt(0);
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);

                title.setText(entry.getName());
                sub.setText(entry.getFullPath());
                icon.setColorFilter(null);
                icon.setImageDrawable(
                        FileIconSpec.drawableForPath(dialogContext, entry.getName(), entry.isDirectory(), activity.theme));

                row.setOnClickListener(v -> {
                    if (list.getLayoutManager() != null) {
                        searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
                    }
                    if (entry.isDirectory()) {
                        activity.clearGreen(isPane1);
                        activity.setSelectedPane(isPane1 ? 1 : 2);
                        activity.loadZipFolderInPane(entry.getZipFile(), entry.getFullPath(), isPane1, false);
                    } else {
                        MainFilesArrayAdapter a = activity.getCurrentFilesAdapter();
                        if (a == null) a = activity.paneFilesAdapter(isPane1);
                        if (a != null && a.getFileOperations() != null) {
                            a.getFileOperations().handleZipEntryClick(entry);
                        }
                    }
                });

                row.setOnLongClickListener(v -> {
                    showZipResultRowActions(entry, isPane1, dialog,
                            allResults, filteredResults, titleText, this);
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return filteredResults.size();
            }
        };
        list.setAdapter(adapter);

        if (searchInput != null) searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                filteredResults.clear();
                for (ZipEntryInfo entry : allResults) {
                    if (q.isEmpty() || entry.getName().toLowerCase(Locale.ROOT).contains(q)
                            || entry.getFullPath().toLowerCase(Locale.ROOT).contains(q)) {
                        filteredResults.add(entry);
                    }
                }
                titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
                adapter.notifyDataSetChanged();
            }
        });

        if (searchResultsScrollState != null) {
            list.post(() -> {
                if (list.getLayoutManager() != null && searchResultsScrollState != null) {
                    list.getLayoutManager().onRestoreInstanceState(searchResultsScrollState);
                }
            });
        }

        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setLayout(
                        (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.94f),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    private void showZipResultRowActions(ZipEntryInfo entry, boolean isPane1,
            AlertDialog resultsDialog, List<ZipEntryInfo> allResults,
            List<ZipEntryInfo> filteredResults, TextView titleText,
            RecyclerView.Adapter<?> adapter) {
        showLocateResultMenu(entry.getName(), isPane1,
                () -> {
                    shouldRestoreSearchDialogOnResume = false;
                    resultsDialog.dismiss();
                    activity.locateZipEntryInPane(
                            entry.getZipFile(), entry.getFullPath(), isPane1, true);
                },
                () -> {
                    if (activity.locateZipEntryInPane(
                            entry.getZipFile(), entry.getFullPath(), !isPane1, false)) {
                        String direction = isPane1 ? "->" : "<-";
                        MpFeedback.show(activity,
                                activity.getString(R.string.locate) + ' ' + direction + ": " + entry.getName(),
                                null);
                    }
                },
                () -> copyTextToClipboard(entry.getFullPath()),
                () -> {
                    allResults.remove(entry);
                    filteredResults.remove(entry);
                    lastZipResults = new ArrayList<>(allResults);
                    titleText.setText(activity.getString(R.string.search_results_count,
                            filteredResults.size()));
                    adapter.notifyDataSetChanged();
                });
    }

    public void showFindInFilesDialog() {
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
        if (targetFile == null) {
            feedback(R.string.find_needs_folder);
            return;
        }
        File startDir = targetFile;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout box = MpFields.outlinedText(
                dialogContext, activity.getString(R.string.text_to_find), null, false);
        EditText queryInput = box.getEditText();
        if (queryInput != null) {
            queryInput.setInputType(InputType.TYPE_CLASS_TEXT);
            MpFields.allowLongText(box);
            AppFont.applyTo(queryInput);
        }
        root.addView(box);
        MaterialCheckBox cbSubfolders = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.search_subfolders), true, null);
        root.addView(cbSubfolders);
        MaterialCheckBox cbCase = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case), false, null);
        MaterialCheckBox cbRegex = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.regex), false, null);
        root.addView(cbCase);
        root.addView(cbRegex);
        TextView scope = new TextView(dialogContext);
        scope.setText(startDir.getPath());
        scope.setTextSize(12);
        AppFont.applyTo(scope);
        root.addView(scope);
        AlertDialog findDialog = builder
                .setTitle(activity.getString(R.string.find_in_files))
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.search_go, null)
                .create();
        KeyboardUtil.focusOnShow(findDialog, queryInput, false);
        findDialog.show();
        applySearchDialogWidth(findDialog);
        DialogUtil.keepButtonsHorizontal(findDialog);
        findDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            box.setError(null);
            String q = queryInput.getText() == null ? "" : queryInput.getText().toString();
            if (q.isEmpty()) {
                box.setError(activity.getString(R.string.search_query_needed));
                return;
            }
            boolean matchCase = cbCase.isChecked();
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
            findDialog.dismiss();
            runFindInFiles(startDir, q, cbSubfolders.isChecked(), matchCase, regex);
        });
    }

    private void runFindInFiles(File startDir, String query, boolean subfolders, boolean matchCase, boolean regex) {
        if (regex) {
            try {
                Pattern.compile(query, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
                return;
            }
        }
        ProgressManager pm = new ProgressManager(activity, true)
                .setOperation(R.string.find_in_files)
                .setText(activity.rss.getString(R.string.searching))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            List<ContentHit> hits;
            try {
                hits = FileSearch.findInFiles(startDir, query, subfolders, matchCase, regex,
                        new FileSearch.Progress() {
                            @Override
                            public void onProgress(int scanned) {
                                if (scanned % 50 == 0) {
                                    pm.setText(scanned + " files…");
                                }
                            }

                            @Override
                            public boolean isCancelled() {
                                return pm.isCancelling() || Thread.currentThread().isInterrupted();
                            }
                        });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            activity.handler.post(() -> {
                if (pm.isCancelling() || activity.isFinishing() || activity.isDestroyed()) return;
                if (hits.isEmpty()) {
                    feedback(R.string.no_files_found);
                    return;
                }
                showContentHitsDialog(hits, query, regex, matchCase);
            });
        });
        pm.bindFuture(future);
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

        TextInputLayout box = UiFields.box(dialogContext, activity.getString(R.string.xml_search_text_to_find));
        EditText queryInput = UiFields.field(box, InputType.TYPE_CLASS_TEXT);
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
        TextInputLayout typeLayout = UiFields.dropdownBox(dialogContext, activity.getString(R.string.search_type));
        MaterialAutoCompleteTextView typeView = new MaterialAutoCompleteTextView(typeLayout.getContext());
        UiFields.ensureInputPadding(typeView);
        typeView.setInputType(InputType.TYPE_NULL);
        typeView.setAdapter(new ArrayAdapter<>(dialogContext, android.R.layout.simple_list_item_1, typeLabels));
        int initialTypeIndex = 0;
        for (int i = 0; i < types.length; i++) {
            if (types[i] == lastXmlSearchType) {
                initialTypeIndex = i;
                break;
            }
        }
        final int[] selectedTypeIndex = {initialTypeIndex};
        typeView.setText(typeLabels[initialTypeIndex], false);
        typeLayout.addView(typeView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
        typeView.setOnItemClickListener((parent, view, position, id) -> {
            selectedTypeIndex[0] = position;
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
        applyChrome(xmlDialog);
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

    private static class XmlFileGroup {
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

    private void showContentHitsDialog(List<ContentHit> hits, String query, boolean regex, boolean matchCase) {
        LinkedHashMap<String, XmlFileGroup> groupsMap = new LinkedHashMap<>();
        for (ContentHit hit : hits) {
            String path = (hit.displayPath() != null && !hit.displayPath().isEmpty()) ? hit.displayPath() : hit.file().getName();
            XmlFileGroup group = groupsMap.get(path);
            if (group == null) {
                group = new XmlFileGroup(path);
                groupsMap.put(path, group);
            }
            group.hits.add(hit);
        }
        List<XmlFileGroup> allGroups = new ArrayList<>(groupsMap.values());
        List<XmlFileGroup> filteredGroups = new ArrayList<>(allGroups);

        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(16);
        header.setPadding(pad, pad, pad, dp(8));

        TextView titleText = new TextView(dialogContext);
        titleText.setText(activity.getString(R.string.search_results_count, filteredGroups.size()));
        titleText.setTextSize(18);
        titleText.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(titleText);
        titleText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        header.addView(titleText);

        MaterialButton filterBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_search_24, dialogContext.getString(R.string.filter));
        header.addView(filterBtn);
        root.addView(header);

        TextInputLayout filterField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.filter), null, false);
        EditText searchInput = filterField.getEditText();
        if (searchInput != null) {
            searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
            AppFont.applyTo(searchInput);
        }
        filterField.setVisibility(View.GONE);
        root.addView(filterField);

        filterBtn.setOnClickListener(v -> {
            if (filterField.getVisibility() == View.VISIBLE) {
                filterField.setVisibility(View.GONE);
                if (searchInput != null) searchInput.setText("");
            } else {
                filterField.setVisibility(View.VISIBLE);
                if (searchInput != null) searchInput.requestFocus();
            }
        });

        RecyclerView list = new RecyclerView(dialogContext);
        list.setLayoutManager(new LinearLayoutManager(dialogContext));
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.0f);
        list.setLayoutParams(listParams);
        root.addView(list);

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, true);

        MaterialButton clearBtn = UiButtons.create(dialogContext, R.string.clear, 0, UiButtons.Variant.TEXT);
        UiButtons.configureCompactPill(clearBtn);
        UiButtons.applyErrorStyle(clearBtn, false);
        bottomBar.addView(clearBtn);

        MaterialButton closeBtn = UiButtons.create(dialogContext, R.string.close, 0, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(closeBtn);
        bottomBar.addView(closeBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setView(root)
                .create();

        clearBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            lastXmlHits = null;
            lastXmlQuery = null;
            dialog.dismiss();
        });

        closeBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            dialog.dismiss();
        });

        activeSearchDialog = dialog;
        shouldRestoreSearchDialogOnResume = true;

        dialog.setOnDismissListener(d -> {
            if (activeSearchDialog == dialog) {
                activeSearchDialog = null;
            }
        });
        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int pad = (int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f);
                row.setPadding(pad, dp(8), pad, dp(8));

                ImageView icon = new ImageView(dialogContext);
                int iconSize = (int) (24 * activity.getResources().getDisplayMetrics().density + 0.5f);
                LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(iconSize, iconSize);
                iconParams.rightMargin = (int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f);
                icon.setLayoutParams(iconParams);
                icon.setImageResource(R.drawable.code_24px);
                icon.setColorFilter(0xFF3860AF);
                row.addView(icon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                textCol.setLayoutParams(colParams);

                TextView title = new TextView(dialogContext);
                title.setTextSize(14);
                title.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(title);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.START);

                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                sub.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.START);

                textCol.addView(title);
                textCol.addView(sub);
                row.addView(textCol);

                return new RecyclerView.ViewHolder(row) {
                };
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                XmlFileGroup group = filteredGroups.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);

                String countSuffix = group.hits.size() > 1 ? " (" + group.hits.size() + ")" : "";
                title.setText(group.fileName + countSuffix);
                sub.setText(group.directoryPath);

                row.setOnClickListener(v -> {
                    if (!group.hits.isEmpty()) {
                        openContentHit(group.hits.get(0), query, regex, matchCase);
                    }
                });
            }

            @Override
            public int getItemCount() {
                return filteredGroups.size();
            }
        };
        list.setAdapter(adapter);

        if (searchInput != null) searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                filteredGroups.clear();
                for (XmlFileGroup g : allGroups) {
                    if (q.isEmpty() || g.fileName.toLowerCase(Locale.ROOT).contains(q)
                            || g.directoryPath.toLowerCase(Locale.ROOT).contains(q)) {
                        filteredGroups.add(g);
                    }
                }
                titleText.setText(activity.getString(R.string.search_results_count, filteredGroups.size()));
                adapter.notifyDataSetChanged();
            }
        });

        activity.dialogUtil.styleAlertDialog(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.94f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void openContentHit(ContentHit hit, String query, boolean regex, boolean matchCase) {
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

                boolean isArchive = readableTarget.isFile() && (target.getName().toLowerCase().endsWith(".apk")
                        || target.getName().toLowerCase().endsWith(".zip"))
                        && entryPath != null && !entryPath.isEmpty() && !entryPath.equals(target.getName());

                if (isArchive) {
                    // ZipCompat resolves the entry by the browsed name with the
                    // archive's legacy charset applied; java.util.zip's decode
                    // would miss legacy Chinese entries entirely.
                    try {
                        File cacheDir = new File(activity.getCacheDir(), "xml_search_" + System.currentTimeMillis());
                        cacheDir.mkdirs();
                        String entryFileName = new File(entryPath).getName();
                        File tempFile = new File(cacheDir, entryFileName);
                        try (InputStream is = ZipCompat.openEntry(readableTarget, entryPath);
                             FileOutputStream fos = new FileOutputStream(tempFile)) {
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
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
                                try (InputStream ris = ZipCompat.openEntry(readableTarget, "resources.arsc");
                                     FileOutputStream rfos = new FileOutputStream(tmpRss)) {
                                    byte[] buf = new byte[8192];
                                    int n;
                                    while ((n = ris.read(buf)) != -1) rfos.write(buf, 0, n);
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

    private int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }
}
