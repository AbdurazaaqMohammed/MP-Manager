package io.github.abdurazaaqmohammed.ui.viewer.elf;

import android.content.Context;
import android.graphics.Typeface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.io.File;
import java.io.RandomAccessFile;

import io.github.abdurazaaqmohammed.nativelib.ElfParser;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.viewer.elf.SOEditorSearchScan.SearchResult;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * Search tab controller for SOEditorActivity: trigger bars, search dialog,
 * result rendering. Byte scanners live in SOEditorSearchScan.
 * Extracted from SOEditorActivity. W-13 pass 1.
 */
final class SOEditorSearchTab {

    static final String PREF_SEARCH_HISTORY = "so_editor_search_history";
    static final int MAX_SEARCH_HISTORY = 20;

    List<SearchResult> allSearchResults = new ArrayList<>();
    List<SearchResult> filteredSearchResults = new ArrayList<>();
    private int searchType = SOEditorSearchScan.SEARCH_TYPE_ASSEMBLY;
    private boolean matchOperandsOnly = false;
    String currentSearchQuery = "";

    // Search tab UI (built lazily). Shell touches these from onTabChanged.
    LinearLayout searchTriggerBar;
    View searchTriggerDiv;
    LinearLayout searchStatusBar;
    View searchStatusDiv;
    private TextView searchStatusText;
    LinearLayout searchResultsContainer;
    TextView searchEmptyView;
    ProgressBar searchProgress;
    private boolean searchTabBuilt = false;

    void buildSearchTabUi(SOEditorActivity activity) {
        if (searchTabBuilt) return;
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        // ---- Search trigger bar ----
        searchTriggerBar = new LinearLayout(activity);
        searchTriggerBar.setOrientation(LinearLayout.HORIZONTAL);
        searchTriggerBar.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        searchTriggerBar.setPadding(activity.dp(16), activity.dp(12), activity.dp(16), activity.dp(12));
        searchTriggerBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageButton searchIcon = new ImageButton(activity);
        searchIcon.setImageResource(R.drawable.baseline_search_24);
        searchIcon.setContentDescription("Search SO file");
        searchIcon.setBackground(null);
        LinearLayout.LayoutParams siLp = new LinearLayout.LayoutParams(activity.dp(40), activity.dp(40));
        siLp.gravity = Gravity.CENTER_VERTICAL;
        siLp.setMarginEnd(activity.dp(8));
        searchIcon.setLayoutParams(siLp);
        DrawableCompat.setTint(searchIcon.getDrawable(), onSurfaceVariant);

        TextView triggerLabel = new TextView(activity);
        triggerLabel.setText(activity.getString(R.string.so_editor_search_tab_trigger));
        triggerLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        triggerLabel.setTextColor(onSurfaceVariant);
        triggerLabel.setGravity(Gravity.CENTER_VERTICAL);
        AppFont.applyTo(triggerLabel);

        searchTriggerBar.addView(searchIcon);
        searchTriggerBar.addView(triggerLabel);
        searchTriggerBar.setClickable(true);
        searchTriggerBar.setFocusable(true);
        searchTriggerBar.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        searchTriggerBar.setOnClickListener(v -> showSearchDialog(activity));

        searchTriggerDiv = new View(activity);
        searchTriggerDiv.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        searchTriggerDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));

        activity.body.addView(searchTriggerBar);
        activity.body.addView(searchTriggerDiv);

        // ---- Search status / filter sub-bar ----
        searchStatusBar = new LinearLayout(activity);
        searchStatusBar.setOrientation(LinearLayout.HORIZONTAL);
        searchStatusBar.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));
        searchStatusBar.setPadding(activity.dp(16), activity.dp(10), activity.dp(16), activity.dp(10));
        searchStatusBar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageButton filterIcon = new ImageButton(activity);
        filterIcon.setImageResource(R.drawable.baseline_filter_list_24);
        filterIcon.setContentDescription("Filter");
        filterIcon.setBackground(null);
        LinearLayout.LayoutParams fiLp = new LinearLayout.LayoutParams(activity.dp(36), activity.dp(36));
        fiLp.setMarginEnd(activity.dp(8));
        filterIcon.setLayoutParams(fiLp);
        DrawableCompat.setTint(filterIcon.getDrawable(), onSurfaceVariant);

        searchStatusText = new TextView(activity);
        searchStatusText.setText(activity.getString(R.string.so_editor_search_status_none));
        searchStatusText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        searchStatusText.setTextColor(onSurfaceVariant);
        searchStatusText.setGravity(Gravity.CENTER_VERTICAL);
        AppFont.applyTo(searchStatusText);

        searchStatusBar.addView(filterIcon);
        searchStatusBar.addView(searchStatusText);

        searchStatusDiv = new View(activity);
        searchStatusDiv.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOutlineVariant, Color.TRANSPARENT));
        searchStatusDiv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 1));

        searchStatusBar.setClickable(true);
        searchStatusBar.setFocusable(true);
        searchStatusBar.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        searchStatusBar.setOnClickListener(v -> showSearchDialog(activity));

        activity.body.addView(searchStatusBar);
        activity.body.addView(searchStatusDiv);

        // ---- Search results container ----
        searchResultsContainer = new LinearLayout(activity);
        searchResultsContainer.setOrientation(LinearLayout.VERTICAL);
        searchResultsContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        activity.body.addView(searchResultsContainer);

        // Empty view
        searchEmptyView = new TextView(activity);
        searchEmptyView.setText(activity.getString(R.string.so_editor_search_empty));
        searchEmptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        searchEmptyView.setTextColor(onSurfaceVariant);
        searchEmptyView.setGravity(Gravity.CENTER);
        searchEmptyView.setPadding(0, activity.dp(48), 0, activity.dp(48));
        AppFont.applyTo(searchEmptyView);
        searchEmptyView.setVisibility(View.GONE);
        activity.body.addView(searchEmptyView);

        // Progress bar (shown while searching)
        searchProgress = new ProgressBar(activity, null, android.R.attr.progressBarStyle);
        searchProgress.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        searchProgress.setVisibility(View.GONE);
        activity.body.addView(searchProgress);

        // Initially GONE until Search tab is selected
        searchTriggerBar.setVisibility(View.GONE);
        searchTriggerDiv.setVisibility(View.GONE);
        searchStatusBar.setVisibility(View.GONE);
        searchStatusDiv.setVisibility(View.GONE);
        searchResultsContainer.setVisibility(View.GONE);
        searchEmptyView.setVisibility(View.GONE);
        searchProgress.setVisibility(View.GONE);

        searchTabBuilt = true;
    }

    void refreshSearchStatus(SOEditorActivity activity) {
        if (searchStatusText == null) return;
        if (currentSearchQuery == null || currentSearchQuery.isEmpty()) {
            searchStatusText.setText(activity.getString(R.string.so_editor_search_status_none));
        } else {
            String typeLabel;
            switch (searchType) {
                case SOEditorSearchScan.SEARCH_TYPE_IMMEDIATE: typeLabel = activity.getString(R.string.so_editor_search_type_immediate); break;
                case SOEditorSearchScan.SEARCH_TYPE_TEXT_BYTES: typeLabel = activity.getString(R.string.so_editor_search_type_text_bytes); break;
                case SOEditorSearchScan.SEARCH_TYPE_HEX: typeLabel = activity.getString(R.string.so_editor_search_type_hex); break;
                case SOEditorSearchScan.SEARCH_TYPE_INTEGER: typeLabel = activity.getString(R.string.so_editor_search_type_integer); break;
                case SOEditorSearchScan.SEARCH_TYPE_ASSEMBLY:
                default: typeLabel = activity.getString(R.string.so_editor_search_type_assembly); break;
            }
            searchStatusText.setText(typeLabel + " · \"" + currentSearchQuery + "\" · "
                    + filteredSearchResults.size() + " matches");
        }
    }

    void showSearchDialog(SOEditorActivity activity) {
        SharedPreferences prefs = activity.getSharedPreferences(PREF_SEARCH_HISTORY, Context.MODE_PRIVATE);
        Set<String> history = prefs.getStringSet(PREF_SEARCH_HISTORY, new java.util.HashSet<>());

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        View dialogView = LayoutInflater.from(activity).inflate(
                android.R.layout.select_dialog_singlechoice, null, false);
        // Build a custom dialog layout instead
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(activity.dp(20), activity.dp(20), activity.dp(20), activity.dp(20));
        root.setBackgroundColor(MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.TRANSPARENT));

        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);
        int colorPrimary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorPrimary, Color.TRANSPARENT);

        // Title
        TextView title = new TextView(dialogContext);
        title.setText(activity.getString(R.string.so_editor_search_dialog_title));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        AppFont.bold(title);
        title.setTextColor(onSurface);
        title.setPadding(0, 0, 0, activity.dp(16));
        AppFont.applyTo(title);
        root.addView(title);

        // Query input + history dropdown
        LinearLayout queryRow = new LinearLayout(dialogContext);
        queryRow.setOrientation(LinearLayout.HORIZONTAL);
        queryRow.setGravity(Gravity.CENTER_VERTICAL);
        queryRow.setPadding(0, 0, 0, activity.dp(16));

        AutoCompleteTextView queryInput = new AutoCompleteTextView(dialogContext);
        queryInput.setHint(activity.getString(R.string.so_editor_search_tab_trigger));
        queryInput.setHintTextColor(onSurfaceVariant);
        queryInput.setTextColor(onSurface);
        queryInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        queryInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        queryInput.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        AppFont.applyTo(queryInput);

        // Load history into adapter
        List<String> historyList = new ArrayList<>(history);
        Collections.reverse(historyList); // most recent first
        ArrayAdapter<String> historyAdapter = new ArrayAdapter<>(dialogContext,
                android.R.layout.simple_dropdown_item_1line, historyList);
        queryInput.setAdapter(historyAdapter);

        ImageButton historyBtn = new ImageButton(dialogContext);
        historyBtn.setImageResource(R.drawable.arrow_drop_down_24px);
        historyBtn.setContentDescription(activity.getString(R.string.so_editor_search_history));
        historyBtn.setBackground(null);
        LinearLayout.LayoutParams hbLp = new LinearLayout.LayoutParams(activity.dp(40), activity.dp(40));
        hbLp.gravity = Gravity.CENTER_VERTICAL;
        historyBtn.setLayoutParams(hbLp);
        DrawableCompat.setTint(historyBtn.getDrawable(), onSurfaceVariant);
        historyBtn.setOnClickListener(v -> queryInput.showDropDown());

        queryRow.addView(queryInput);
        queryRow.addView(historyBtn);
        root.addView(queryRow);

        // Type selector
        LinearLayout typeRow = new LinearLayout(dialogContext);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        typeRow.setGravity(Gravity.CENTER_VERTICAL);
        typeRow.setPadding(0, 0, 0, activity.dp(16));

        TextView typeLabel = new TextView(dialogContext);
        typeLabel.setText(activity.getString(R.string.so_editor_search_type_label));
        typeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        typeLabel.setTextColor(onSurfaceVariant);
        AppFont.applyTo(typeLabel);

        Spinner typeSpinner = new Spinner(dialogContext);
        String[] types = {
                activity.getString(R.string.so_editor_search_type_assembly),
                activity.getString(R.string.so_editor_search_type_immediate),
                activity.getString(R.string.so_editor_search_type_text_bytes),
                activity.getString(R.string.so_editor_search_type_hex),
                activity.getString(R.string.so_editor_search_type_integer)
        };
        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(dialogContext,
                android.R.layout.simple_spinner_item, types);
        typeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        typeSpinner.setAdapter(typeAdapter);
        typeSpinner.setSelection(searchType);
        typeSpinner.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        typeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                searchType = pos;
                updateDialogCheckboxVisibility(matchOperandsCheck, searchType);
                updateDialogHelperText(activity, helperText, searchType);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        typeRow.addView(typeLabel);
        typeRow.addView(typeSpinner);
        root.addView(typeRow);

        // Context-sensitive checkbox
        matchOperandsCheck = new CheckBox(dialogContext);
        matchOperandsCheck.setText(activity.getString(R.string.so_editor_search_operands_checkbox));
        matchOperandsCheck.setChecked(matchOperandsOnly);
        matchOperandsCheck.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        matchOperandsCheck.setTextColor(onSurface);
        matchOperandsCheck.setPadding(0, activity.dp(4), 0, activity.dp(16));
        AppFont.applyTo(matchOperandsCheck);
        updateDialogCheckboxVisibility(matchOperandsCheck, searchType);
        root.addView(matchOperandsCheck);

        matchOperandsCheck.setOnCheckedChangeListener((buttonView, isChecked) -> {
            matchOperandsOnly = isChecked;
        });

        // Helper text
        helperText = new TextView(dialogContext);
        helperText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        helperText.setTextColor(onSurfaceVariant);
        helperText.setPadding(0, activity.dp(4), 0, activity.dp(16));
        helperText.setLineSpacing(activity.dp(2), 1f);
        AppFont.applyTo(helperText);
        updateDialogHelperText(activity, helperText, searchType);
        root.addView(helperText);

        builder.setView(root);
        builder.setPositiveButton(activity.getString(R.string.so_editor_search_ok), (d, w) -> {
            String query = queryInput.getText() != null ? queryInput.getText().toString().trim() : "";
            if (query.isEmpty()) {
                MpFeedback.show(activity, activity.getString(R.string.search_query_needed), null);
                return;
            }
            // Save to history
            Set<String> newHistory = new java.util.LinkedHashSet<>(history);
            newHistory.remove(query);
            newHistory.add(query);
            List<String> ordered = new ArrayList<>(newHistory);
            if (ordered.size() > MAX_SEARCH_HISTORY) {
                ordered = new ArrayList<>(ordered.subList(ordered.size() - MAX_SEARCH_HISTORY, ordered.size()));
            }
            prefs.edit().putStringSet(PREF_SEARCH_HISTORY, new java.util.HashSet<>(ordered)).apply();

            currentSearchQuery = query;
            runSearch(activity, query, searchType, matchOperandsOnly);
            d.dismiss();
        });
        builder.setNegativeButton(activity.getString(R.string.so_editor_search_cancel), (d, w) -> d.dismiss());

        AlertDialog dialog = activity.showDialog(builder);
        // Auto-show keyboard
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
    }

    private CheckBox matchOperandsCheck;
    private TextView helperText;

    void updateDialogCheckboxVisibility(CheckBox check, int type) {
        if (check == null) return;
        check.setVisibility(type == SOEditorSearchScan.SEARCH_TYPE_ASSEMBLY ? View.VISIBLE : View.GONE);
    }

    void updateDialogHelperText(SOEditorActivity activity, TextView helper, int type) {
        if (helper == null) return;
        switch (type) {
            case SOEditorSearchScan.SEARCH_TYPE_IMMEDIATE:
                helper.setText(activity.getString(R.string.so_editor_search_helper_immediate)); break;
            case SOEditorSearchScan.SEARCH_TYPE_TEXT_BYTES:
                helper.setText(activity.getString(R.string.so_editor_search_helper_text_bytes)); break;
            case SOEditorSearchScan.SEARCH_TYPE_HEX:
                helper.setText(activity.getString(R.string.so_editor_search_helper_hex)); break;
            case SOEditorSearchScan.SEARCH_TYPE_INTEGER:
                helper.setText(activity.getString(R.string.so_editor_search_helper_integer)); break;
            case SOEditorSearchScan.SEARCH_TYPE_ASSEMBLY:
            default:
                helper.setText(activity.getString(R.string.so_editor_search_helper_assembly)); break;
        }
    }

    void runSearch(SOEditorActivity activity, String query, int type, boolean matchOperandsOnly) {
        if (activity.soPath == null) {
            MpFeedback.show(activity, "ELF not loaded", null);
            return;
        }
        if (searchProgress != null) searchProgress.setVisibility(View.VISIBLE);
        if (searchResultsContainer != null) searchResultsContainer.setVisibility(View.GONE);
        if (searchEmptyView != null) searchEmptyView.setVisibility(View.GONE);

        final String path = activity.soPath;
        AppExecutors.io().execute(() -> {
            try (RandomAccessFile localRaf = new RandomAccessFile(new File(path), "r");
                 ElfParser localElf = new ElfParser(localRaf)) {
                List<SearchResult> results = new ArrayList<>();
                switch (type) {
                    case SOEditorSearchScan.SEARCH_TYPE_ASSEMBLY:
                        results = SOEditorSearchScan.searchAssembly(activity, localElf, query, matchOperandsOnly);
                        break;
                    case SOEditorSearchScan.SEARCH_TYPE_IMMEDIATE:
                        results = SOEditorSearchScan.searchImmediate(activity, localElf, query);
                        break;
                    case SOEditorSearchScan.SEARCH_TYPE_TEXT_BYTES:
                        results = SOEditorSearchScan.searchTextBytes(activity, localElf, query);
                        break;
                    case SOEditorSearchScan.SEARCH_TYPE_HEX:
                        results = SOEditorSearchScan.searchHex(activity, localElf, query);
                        break;
                    case SOEditorSearchScan.SEARCH_TYPE_INTEGER:
                        results = SOEditorSearchScan.searchInteger(activity, localElf, query);
                        break;
                }
                final List<SearchResult> finalResults = results;
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (searchProgress != null) searchProgress.setVisibility(View.GONE);
                    allSearchResults = finalResults;
                    filteredSearchResults = new ArrayList<>(finalResults);
                    renderSearchResults(activity, filteredSearchResults);
                    refreshSearchStatus(activity);
                });
            } catch (Exception e) {
                final String msg = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(activity, () -> {
                    if (searchProgress != null) searchProgress.setVisibility(View.GONE);
                    if (searchEmptyView != null) {
                        searchEmptyView.setText("Search failed: " + msg);
                        searchEmptyView.setVisibility(View.VISIBLE);
                    }
                    MpFeedback.show(activity, "Search failed: " + msg, null);
                });
            }
        });
    }

    void renderSearchResults(SOEditorActivity activity, List<SearchResult> results) {
        if (searchResultsContainer == null) return;
        searchResultsContainer.removeAllViews();
        int onSurface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurface, Color.TRANSPARENT);
        int onSurfaceVariant = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.TRANSPARENT);

        if (results.isEmpty()) {
            searchResultsContainer.setVisibility(View.GONE);
            if (searchEmptyView != null) {
                searchEmptyView.setText(activity.getString(R.string.so_editor_search_empty));
                searchEmptyView.setVisibility(View.VISIBLE);
            }
            return;
        }
        if (searchEmptyView != null) searchEmptyView.setVisibility(View.GONE);
        searchResultsContainer.setVisibility(View.VISIBLE);

        int limit = Math.min(results.size(), SOEditorSearchScan.SEARCH_MAX_RESULTS);
        if (limit < results.size()) results = new ArrayList<>(results.subList(0, limit));
        for (SOEditorSearchNav.SearchGroup group : SOEditorSearchNav.groupSearchResults(activity, results)) {
            searchResultsContainer.addView(
                    SOEditorSearchNav.makeSearchGroupHeader(activity, group, onSurfaceVariant));
            for (SearchResult r : group.results) {
                searchResultsContainer.addView(makeSearchResultRow(activity, r, onSurface, onSurfaceVariant));
            }
        }
    }

    LinearLayout makeSearchResultRow(SOEditorActivity activity, SearchResult r, int onSurface, int onSurfaceVariant) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(activity.dp(16), activity.dp(10), activity.dp(16), activity.dp(10));
        row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        row.setBackground(ContextCompat.getDrawable(activity, R.drawable.bg_ripple));
        row.setClickable(true);
        row.setFocusable(true);

        TextView tvDisplay = new TextView(activity);
        tvDisplay.setText(r.display);
        tvDisplay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tvDisplay.setTypeface(Typeface.MONOSPACE);
        tvDisplay.setTextColor(onSurface);
        tvDisplay.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(tvDisplay);

        TextView tvSub = new TextView(activity);
        tvSub.setText(r.subtitle);
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSub.setTextColor(onSurfaceVariant);
        tvSub.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        AppFont.applyTo(tvSub);

        row.addView(tvDisplay);
        row.addView(tvSub);

        row.setOnClickListener(v -> SOEditorSearchNav.openSearchResult(activity, r));

        return row;
    }
}
