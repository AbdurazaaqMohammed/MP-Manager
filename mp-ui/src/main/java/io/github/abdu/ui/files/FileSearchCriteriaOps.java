// Split from FileSearchController: search dialog UI.
package io.github.abdu.ui.files;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import android.view.inputmethod.InputMethodManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdu.app.UiPortsFiles;
import io.github.abdu.app.UiPortsPrefs;
import io.github.abdu.domain.files.FileSearch;
import io.github.abdu.domain.files.FileSearch.NameMatchMode;
import io.github.abdu.domain.files.FileSearch.SearchCriteria;
import io.github.abdu.domain.files.FileSearch.SizePreset;
import io.github.abdu.domain.files.FileSearch.TimePreset;
import io.github.abdu.domain.prefs.UiStorePort;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.util.AppFont;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdu.ui.common.util.SearchHistoryDropdown;
import io.github.abdu.ui.common.views.DialogScrollView;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;

public final class FileSearchCriteriaOps {

    private FileSearchCriteriaOps() {}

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

    public static void showSearchDialog(FileSearchController host) {
        MainActivity activity = host.activity;
        List<File> selected = selectedSearchItems(activity);
        if (selected.isEmpty()) {
            showSearchDialogUi(host, FileSearchController.SearchScope.CURRENT, Collections.emptyList());
            return;
        }
        CharSequence[] options = {
                activity.getString(R.string.search_scope_selected),
                activity.getString(R.string.search_scope_exclude)
        };
        AlertDialog picker = DialogUtil.showHorizontal(BaseDialog.builder(activity)
                .setTitle(R.string.search_scope_title)
                .setSingleChoiceItems(options, 0, (d, which) -> {
                    d.dismiss();
                    showSearchDialogUi(host, which == 0 ? FileSearchController.SearchScope.SELECTED : FileSearchController.SearchScope.EXCLUDE_SELECTED,
                            selected);
                })
                .setNegativeButton(android.R.string.cancel, null));
        DialogUtil.applyAppFont(picker);
    }

    /** Selected rows of the current pane, or an empty list when nothing is selected. */
    static List<File> selectedSearchItems(MainActivity activity) {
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

    public static void showSearchDialogUi(FileSearchController host, FileSearchController.SearchScope scope, List<File> selected) {
        MainActivity activity = host.activity;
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

        modeLabel.setText(nameModeHeaderRes(selectedMode[0]));
        searchSubfolders.setChecked(prefs.getBoolean(PREF_SEARCH_SUBFOLDERS, true));
        boolean savedAdvanced = prefs.getBoolean(PREF_SEARCH_ADVANCED, false);
        advancedSearchCheck.setChecked(savedAdvanced);
        advancedSearchLayout.setVisibility(savedAdvanced ? View.VISIBLE : View.GONE);
        sizeFilterValue.setText(FileSearchFilterOps.formatSizeSummary(activity, selectedSizePreset[0],
                customMinSize[0], customMaxSize[0], customMaxExcl[0]));
        timeFilterValue.setText(FileSearchFilterOps.formatTimeSummary(activity, selectedTimePreset[0],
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
            host.dialogChrome.applySearchDialogWidth(dialog);
            if (scrollView != null) {
                scrollView.post(scrollView::requestLayout);
            }
        });

        modeTrigger.setOnClickListener(v -> showNameModeSelector(activity, selectedMode[0], mode -> {
            selectedMode[0] = mode;
            modeLabel.setText(nameModeHeaderRes(mode));
            searchQuery.setError(null);
        }));

        sizeFilterRow.setOnClickListener(v -> FileSearchFilterOps.showSizeFilterSelector(host, 
                selectedSizePreset[0], customMinSize[0], customMaxSize[0],
                (preset, minB, maxB, excl) -> {
                    selectedSizePreset[0] = preset;
                    customMinSize[0] = minB;
                    customMaxSize[0] = maxB;
                    customMaxExcl[0] = excl;
                    sizeFilterValue.setText(FileSearchFilterOps.formatSizeSummary(activity, preset, minB, maxB, excl));
                }));

        timeFilterRow.setOnClickListener(v -> FileSearchFilterOps.showTimeFilterSelector(host, 
                selectedTimePreset[0], customMinTime[0], customMaxTime[0],
                (preset, minT, maxT) -> {
                    selectedTimePreset[0] = preset;
                    customMinTime[0] = minT;
                    customMaxTime[0] = maxT;
                    timeFilterValue.setText(FileSearchFilterOps.formatTimeSummary(activity, preset, minT, maxT));
                }));

        searchHistoryDropdown.setOnClickListener(v ->
                SearchHistoryDropdown.showForInput(activity, searchQuery, searchQuery,
                        "search_history", activity, dialog));

        contentHistoryDropdown.setOnClickListener(v ->
                SearchHistoryDropdown.showForInput(activity, textInsideFile, textInsideFile,
                        "search_content_history", activity, dialog));

        lastResultsBtn.setVisibility(host.hasSearchResults() ? View.VISIBLE : View.GONE);
        lastResultsBtn.setOnClickListener(v -> {
            saveSearchUiPrefs.run();
            dialog.dismiss();
            host.showLastSearchResultsDialog();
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
            host.dialogChrome.trimSearchDialogVerticalInsets(dialog);
            host.dialogChrome.applySearchDialogWidth(dialog);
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
                    host.feedback(R.string.search_query_needed);
                    return;
                }
                if (selectedMode[0] == NameMatchMode.REGEX && !query.isEmpty()) {
                    try {
                        Pattern.compile(query, mCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
                    } catch (PatternSyntaxException e) {
                        searchQuery.setError(FileSearchController.invalidRegexMessage(activity, e));
                        InvalidRegexDialog.show(activity, e);
                        return;
                    }
                }
                if (cRegex && !textInside.isEmpty()) {
                    try {
                        Pattern.compile(textInside, mCase ? 0 : FileSearch.CASE_INSENSITIVE_UNICODE);
                    } catch (PatternSyntaxException e) {
                        textInsideFile.setError(FileSearchController.invalidRegexMessage(activity, e));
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
                FileSearchScanOps.executeSearch(host, criteria, scope, selected);
            });
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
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

    static void showNameModeSelector(MainActivity activity, NameMatchMode current, java.util.function.Consumer<NameMatchMode> onPick) {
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
        DialogUtil.applyAppFont(picker);
    }
}
