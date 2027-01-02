/*
 * Dex-Editor-Android an Advanced Dex Editor for Android
 * Copyright 2024-26, developer-krushna
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are
 * met:
 *
 *     * Redistributions of source code must retain the above copyright
 * notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above
 * copyright notice, this list of conditions and the following disclaimer
 * in the documentation and/or other materials provided with the
 * distribution.
 *     * Neither the name of developer-krushna nor the names of its
 * contributors may be used to endorse or promote products derived from
 * this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 * "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
 * LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
 * A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT
 * OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL,
 * SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT
 * LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
 * DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY
 * THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */

package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.BackgroundColorSpan;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ConcatAdapter;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.android.tools.smali.dexlib2.AccessFlags;
import com.android.tools.smali.dexlib2.Opcode;
import com.android.tools.smali.smali2.Smali;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.ui.common.util.PopupMenus;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.android.tools.smali.dexlib2.iface.*;
import com.android.tools.smali.dexlib2.iface.debug.*;
import com.android.tools.smali.dexlib2.iface.instruction.*;
import com.android.tools.smali.dexlib2.iface.reference.*;
import com.android.tools.smali.dexlib2.iface.value.*;
import com.android.tools.smali.dexlib2.dexbacked.*;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.ServiceLocator;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.util.io.CopyUtil;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.ui.editor.dex.activity.DexEditorActivity;
import io.github.abdurazaaqmohammed.ui.editor.dex.adapter.TreeAdapter;
import io.github.abdurazaaqmohammed.ui.editor.dex.model.TreeNode;
import io.github.abdurazaaqmohammed.domain.editor.dex.SharedSmaliUtils;
import io.github.abdurazaaqmohammed.ui.editor.dex.smali.SmaliHelper;
import io.github.abdurazaaqmohammed.domain.editor.dex.SmaliIndentFormatter;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.DexUsageHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.Notify_MT;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.RegexGuard;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.TreeHelper;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.SmaliSearchText;
import io.github.abdurazaaqmohammed.ui.common.widget.FastScrollerRecyclerView;
import io.github.abdurazaaqmohammed.ui.editor.core.UnifiedEditorFragment;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.domain.editor.dex.SearchQueryParseRules;

// Author : @developer-krushna
// Got some LOGICS from AI but thought , idea other resources copied from mt manager interface
// Thanks @Bin

/**
 * SearchFragment: Handles all search and replace operations in the DEX editor.
 * It supports Smali code, class names, methods, fields, and even raw integers/hex.
 */
public class SearchFragment extends Fragment {

    /** Minimum gap between two progress-dialog updates. Shared by both search tasks. */
    private static final long PROGRESS_UPDATE_INTERVAL_MS = 100;

    private FastScrollerRecyclerView recyclerView;
    private LinearLayout layoutSearchInfo;
    private View btnSearchInResults, btnReplaceInResults, btnPrevSearchResults, btnClearResults;
    private TextView tvSearchInfo;
    List<TreeNode> searchResults = new ArrayList<>();
    TreeAdapter adapter;
    String currentQuery;
    String currentHighlightQuery;

    String lastSearchQuery = "", lastSearchPath = "/", lastReplaceWith = "", lastSearchType = "Smali";
    boolean lastSearchSubfolders = true, lastMatchCase = false, lastIsRegex = false, lastExactlyMatch = false, lastIsHex = false, lastUseExcludeList = false;

    private void feedback(CharSequence message) {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, null);
    }

    void feedback(@androidx.annotation.StringRes int resId) {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        feedback(activity.getString(resId));
    }

    /** Shows the field error and the shared regex error dialog. */
    void showInvalidRegexError(EditText field, PatternSyntaxException e) {
        Activity activity = getActivity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        String message = e.getIndex() >= 0
                ? getString(R.string.invalid_regex_at_index, e.getIndex())
                : getString(R.string.invalid_regex);
        if (field != null) field.setError(message);
        InvalidRegexDialog.show(activity, e);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_search, container, false);
        recyclerView = view.findViewById(R.id.search_results_rv);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setHasFixedSize(true);
        recyclerView.setItemViewCacheSize(20);

        View headerView = inflater.inflate(R.layout.search_header, recyclerView, false);
        View btnNewSearch = headerView.findViewById(R.id.btn_new_search);
        btnSearchInResults = headerView.findViewById(R.id.btn_search_in_results);
        btnReplaceInResults = headerView.findViewById(R.id.btn_replace_in_results);
        btnPrevSearchResults = headerView.findViewById(R.id.btn_prev_search_results);
        btnClearResults = headerView.findViewById(R.id.btn_clear_results);
        layoutSearchInfo = headerView.findViewById(R.id.layout_search_info);
        tvSearchInfo = headerView.findViewById(R.id.tv_search_results_info);
        ImageView treeOptionsButton = headerView.findViewById(R.id.btn_treeview_options);

        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity != null) {
            searchResults = activity.searchNodes;
            if (currentQuery == null && activity.searchDisplayQuery != null) {
                currentQuery = activity.searchDisplayQuery;
            }
            if (currentHighlightQuery == null && activity.searchHighlightQuery != null) {
                currentHighlightQuery = activity.searchHighlightQuery;
            }
            adapter = new TreeAdapter(getContext(), searchResults, new TreeAdapter.OnNodeClickListener() {
                @Override
                public void onNodeClick(TreeNode node) {
                    if (node.isSnippet()) {
                        String query = currentQuery;
                        if (query == null || query.isEmpty()) {
                            // Extract literal string if snippet is in format opcode "literal"
                            String name = node.getName();
                            int firstQuote = name.indexOf('"');
                            int lastQuote = name.lastIndexOf('"');
                            if (firstQuote != -1 && lastQuote > firstQuote) {
                                query = name.substring(firstQuote + 1, lastQuote);
                            } else {
                                query = name;
                            }
                        }
                        activity.openSearchResultAtLine(node.getFullName(), node.getLineNumber(), -1, query);
                    } else if (!node.isDirectory()) {
                        activity.openSearchResult(node.getFullName());
                    }
                }

                @Override
                public void onNodeDeleted(TreeNode node) {
                    if (node.isSnippet()) {
                        TreeNode parent = node.getParent();
                        if (parent != null && !parent.isDirectory()) {
                            removeNodeFromSearchResults(parent);
                        } else {
                            removeNodeFromSearchResults(node);
                        }
                    } else {
                        removeNodeFromSearchResults(node);
                    }
                }

                @Override public void onSelectionChanged(int count) {}
                @Override public void onLocate(TreeNode node) {
                    activity.locateClass(node.getFullName());
                }
                @Override public void onCopyName(TreeNode node) {
                    CopyUtil.copyToClipboard(requireActivity(), node.getName());
                }
            }, false);
            adapter.setSearchList(true, currentHighlightQuery != null ? currentHighlightQuery : currentQuery, true);
            recyclerView.setAdapter(new ConcatAdapter(new HeaderViewAdapter(headerView), adapter));
        }

        btnNewSearch.setOnClickListener(v -> checkUnsavedAndShowWarning(() -> showSearchDialog(false)));
        btnSearchInResults.setOnClickListener(v -> showSearchDialog(true));
        btnReplaceInResults.setOnClickListener(v -> showReplaceDialog());
        btnPrevSearchResults.setOnClickListener(v -> {
            if (activity != null) popPreviousSearchSnapshot(activity, true);
        });
        btnClearResults.setOnClickListener(v -> clearResults());
        treeOptionsButton.setOnClickListener(this::showTreeOptionsMenu);

        updateSearchInfoBar();
        updateUIState();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity != null && activity.pendingSearchPath != null) {
            String path = activity.pendingSearchPath;
            activity.pendingSearchPath = null;
            showSearchDialogWithPath(path);
        }
        if (activity != null && activity.pendingStringSearchQuery != null) {
            String q = activity.pendingStringSearchQuery;
            DexEditorActivity.NavEntry origin = activity.pendingStringSearchOrigin;
            activity.pendingStringSearchQuery = null;
            activity.pendingStringSearchOrigin = null;
            runStringSearch(q, origin);
        }
        if (activity != null && activity.pendingUsageSearch != null) {
            Runnable r = activity.pendingUsageSearch;
            activity.pendingUsageSearch = null;
            r.run();
            activity.pendingUsageSearchOrigin = null;
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
        updateSearchInfoBar();
        updateUIState();
    }

    public void refreshUI() {
        if (adapter != null) {
            adapter.refreshVisibleNodes();
            adapter.notifyDataSetChanged();
            updateSearchInfoBar();
        }
    }

    public void showSearchDialogWithPath(String path) {
        showSearchDialog(false, path);
    }

    public static class HeaderViewAdapter extends RecyclerView.Adapter<HeaderViewAdapter.ViewHolder> {
        private final View view;
        public HeaderViewAdapter(View view) {
            this.view = view;
        }
        @NonNull @Override public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ViewHolder(view);
        }
        @Override public void onBindViewHolder(@NonNull ViewHolder holder, int position) {}
        @Override public int getItemCount() {
            return 1;
        }
        static class ViewHolder extends RecyclerView.ViewHolder {
            ViewHolder(View view) {
                super(view);
            }
        }
    }

    /**
     * Checks if there are any unsaved changes in open tabs before performing a search.
     * This prevents potential data loss or search inconsistencies.
     */
    private void checkUnsavedAndShowWarning(Runnable onProceed) {
        List<DexEditorActivity.EditorTab> modifiedTabs = new ArrayList<>();
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity != null) {
            modifiedTabs.addAll(activity.businessDirtyTabs());
        }

        if (!modifiedTabs.isEmpty()) {
            AlertDialog warningDialog = DialogUtil.showHorizontal(BaseDialog.builder(requireContext())
                    .setTitle(R.string.info)
                    .setMessage(R.string.save_code)
                    .setPositiveButton(R.string.save_and_continue, (dialog, which) -> {
                        boolean[] checked = new boolean[modifiedTabs.size()];
                        Arrays.fill(checked, true);
                        if (activity != null) {
                            activity.saveMultipleTabs(modifiedTabs, checked, onProceed);
                        } else {
                            onProceed.run();
                        }
                    })
                    .setNeutralButton(android.R.string.cancel, null));
            DialogUtil.applyAppFont(warningDialog);
        } else {
            onProceed.run();
        }
    }


    void updateUIState() {
        boolean hasResults = !searchResults.isEmpty();
        boolean hasQuery = currentQuery != null;
        int visibility = hasResults ? View.VISIBLE : View.GONE;
        btnSearchInResults.setVisibility(visibility);
        btnReplaceInResults.setVisibility(visibility);
        btnClearResults.setVisibility(visibility);
        if (btnPrevSearchResults != null) {
            DexEditorActivity activity = (DexEditorActivity) getActivity();
            boolean hasPrev = activity != null && !activity.searchStack.isEmpty();
            btnPrevSearchResults.setVisibility(hasPrev ? View.VISIBLE : View.GONE);
        }
        layoutSearchInfo.setVisibility(hasQuery || hasResults ? View.VISIBLE : View.GONE);
    }

    private void pushPreviousSearchSnapshot(DexEditorActivity activity, DexEditorActivity.NavEntry originEntry) {
        if (activity == null) return;
        if (searchResults.isEmpty() && currentQuery == null) return;
        int scrollPos = 0;
        int scrollOffset = 0;
        if (recyclerView != null && recyclerView.getLayoutManager() instanceof LinearLayoutManager lm) {
            scrollPos = lm.findFirstVisibleItemPosition();
            View first = lm.findViewByPosition(scrollPos);
            if (first != null) scrollOffset = first.getTop();
        }
        Set<String> opened = adapter != null ? adapter.getOpenedKeysSnapshot() : Collections.emptySet();
        activity.searchStack.push(new DexEditorActivity.SearchSnapshot(
                new ArrayList<>(searchResults),
                currentQuery,
                currentHighlightQuery,
                opened,
                scrollPos,
                scrollOffset));
        activity.recordSearchSnapshotPushed(originEntry);
    }

    public boolean popPreviousSearchSnapshot(DexEditorActivity activity, boolean fromButton) {
        if (activity == null || activity.searchStack.isEmpty()) return false;
        DexEditorActivity.SearchSnapshot snap = activity.searchStack.pop();
        if (fromButton) activity.clearLatestSearchSnapshotFlag();
        searchResults = activity.searchNodes;
        searchResults.clear();
        searchResults.addAll(snap.nodes);
        currentQuery = snap.displayQuery;
        currentHighlightQuery = snap.highlightQuery;
        activity.searchDisplayQuery = currentQuery;
        activity.searchHighlightQuery = currentHighlightQuery;
        if (adapter != null) {
            adapter.restoreOpenedKeys(snap.openedKeys);
            adapter.setSearchList(true, currentHighlightQuery != null ? currentHighlightQuery : currentQuery, true);
            adapter.refreshVisibleNodes();
            adapter.notifyDataSetChanged();
        }
        updateSearchInfoBar();
        updateUIState();
        if (recyclerView != null && recyclerView.getLayoutManager() instanceof LinearLayoutManager lm && snap.scrollPosition >= 0) {
            recyclerView.post(() -> lm.scrollToPositionWithOffset(snap.scrollPosition, snap.scrollOffset));
        }
        return true;
    }

    private void removeNodeFromSearchResults(TreeNode node) {
        if (node.getParent() != null) {
            node.getParent().getChildren().remove(node);
            if (node.getParent().getChildren().isEmpty()) {
                removeNodeFromSearchResults(node.getParent());
            }
        } else {
            searchResults.remove(node);
        }
        updateSearchInfoBar();
        updateUIState();
        adapter.refreshVisibleNodes();
    }

    private void clearResults() {
        searchResults.clear();
        currentQuery = null;
        currentHighlightQuery = null;
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity != null) {
            activity.searchStack.clear();
            activity.searchDisplayQuery = null;
            activity.searchHighlightQuery = null;
            activity.clearSearchBackMarkers();
        }
        updateSearchInfoBar();
        updateUIState();
        adapter.setSearchList(true, null);
        adapter.refreshVisibleNodes();
    }

    private void showTreeOptionsMenu(View v) {
        PopupMenus.show(v, menu -> {
            menu.add(0, 1, 0, "Collapse all");
            menu.add(0, 2, 0, "Expand all");
            menu.add(0, 3, 0, "Only expand packages");
            menu.add(0, 4, 0, "Copy class names");
        }, item -> {
            switch (item.getItemId()) {
                case 1:
                    TreeHelper.collapseAll(searchResults);
                    adapter.refreshVisibleNodes();
                    return true;
                case 2:
                    TreeHelper.expandAll(searchResults);
                    adapter.refreshVisibleNodes();
                    return true;
                case 3:
                    TreeHelper.onlyExpandPackages(searchResults);
                    adapter.refreshVisibleNodes();
                    return true;
                case 4:
                    copyClassNames();
                    return true;
            }
            return false;
        });
    }

    private void copyClassNames() {
        List<String> names = new ArrayList<>();
        collectClassFullNames(searchResults, names);
        StringBuilder sb = new StringBuilder();
        for (String name : names) sb.append(name.replace('/', '.')).append("\n");
        if (sb.length() > 0) {
            CopyUtil.copyToClipboard(requireActivity(), sb);
        }
    }

    void collectClassFullNames(List<TreeNode> nodes, List<String> out) {
        for (TreeNode node : nodes) {
            if (!node.isDirectory() && !node.isSnippet()) out.add(node.getFullName());
            collectClassFullNames(node.getChildren(), out);
        }
    }

    @SuppressLint("SetTextI18n")
    private void updateSearchInfoBar() {
        boolean hasResults = !searchResults.isEmpty();
        boolean hasQuery = currentQuery != null;
        if (!hasQuery && !hasResults) {
            layoutSearchInfo.setVisibility(View.GONE);
        } else {
            layoutSearchInfo.setVisibility(View.VISIBLE);
            int count = countTotalSnippets(searchResults);
            tvSearchInfo.setText("search results (" + count + ") - " + (currentQuery != null ? currentQuery : ""));
        }
    }

    // count total serach result
    // snippets are basically the tota;l number of highligted region exluding the folder
    private int countTotalSnippets(List<TreeNode> nodes) {
        int count = 0;
        for (TreeNode node : nodes) {
            if (node.isSnippet() || (!node.isDirectory() && node.getChildren().isEmpty())) count++;
            count += countTotalSnippets(node.getChildren());
        }
        return count;
    }

    void showExcludeListDialog() {
        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open("search_prefs");
        String savedExcludes = prefs.getString("exclude_list", "");

        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireContext());
        Context dialogContext = builder.getContext();
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 20, 50, 20);

        TextInputLayout etExcludesField = MpFields.outlinedText(dialogContext, null,
                "com/gms/\nandroidx/", true);
        EditText etExcludes = etExcludesField.getEditText();
        etExcludes.setText(savedExcludes);
        AppFont.applyTo(etExcludes);
        TextView tvExplanation = new TextView(dialogContext);
        tvExplanation.setText(R.string.search_ex_paths);
        tvExplanation.setTextSize(14);
        tvExplanation.setPadding(0, 20, 0, 0);
        AppFont.applyTo(tvExplanation);

        layout.addView(etExcludesField);
        layout.addView(tvExplanation);

        builder.setTitle(R.string.exclude_list);
        builder.setView(layout);
        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> prefs.edit().putString("exclude_list", etExcludes.getText().toString()).apply());
        builder.setNegativeButton(android.R.string.cancel, null);
        AlertDialog excludeDialog = DialogUtil.showHorizontal(builder);
        DialogUtil.applyAppFont(excludeDialog);
    }

    /**
     * Configures and displays the search configuration dialog.
     * @param searchInResults If true, filters the existing results instead of searching all files.
     */
    private void showSearchDialog(boolean searchInResults) {
        showSearchDialog(searchInResults, null);
    }

    /**
     * Holds the search and replace configuration dialogs of
     * {@link SearchFragment}. The methods run on the fragment. They mutate
     * the fragment fields directly so behavior stays identical to the
     * inlined code.
     */
    private void showSearchDialog(boolean searchInResults, String initialPath) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireContext());
        Context dialogContext = builder.getContext();
        View dialogView = LayoutInflater.from(dialogContext).inflate(R.layout.dialog_search_dex, null);
        AutoCompleteTextView etFind = dialogView.findViewById(R.id.et_find);
        ImageView historyBtn = dialogView.findViewById(R.id.btn_history_dropdown);
        EditText etPath = dialogView.findViewById(R.id.et_path);
        ViewGroup spinnerContainer = dialogView.findViewById(R.id.spinner_search_type_container);
        CheckBox cbSearchSubfolders = dialogView.findViewById(R.id.cb_search_subfolders);
        CheckBox cbMatchCase = dialogView.findViewById(R.id.cb_match_case);
        CheckBox cbRegex = dialogView.findViewById(R.id.cb_regex);
        CheckBox cbExactlyMatch = dialogView.findViewById(R.id.cb_exactly_match);
        CheckBox cbHex = dialogView.findViewById(R.id.cb_hex);
        CheckBox cbUseExcludeList = dialogView.findViewById(R.id.cb_use_exclude_list);
        TextView tvExcludeList = dialogView.findViewById(R.id.tv_exclude_list);

        UiStorePort.Store prefs = ServiceLocator.get().uiStore().open("search_prefs");
        // Options persist across sessions (search_prefs), not just this fragment.
        lastUseExcludeList = prefs.getBoolean("use_exclude_list", false);
        lastIsRegex = prefs.getBoolean("is_regex", false);
        lastMatchCase = prefs.getBoolean("match_case", lastMatchCase);
        lastExactlyMatch = prefs.getBoolean("exactly_match", lastExactlyMatch);
        lastIsHex = prefs.getBoolean("is_hex", lastIsHex);
        lastSearchSubfolders = prefs.getBoolean("search_subfolders", lastSearchSubfolders);
        String savedType = prefs.getString("search_type", null);
        if (savedType != null) lastSearchType = savedType;
        String savedPath = prefs.getString("search_path", null);
        if (savedPath != null && !savedPath.isEmpty()) lastSearchPath = savedPath;

        if (lastSearchQuery == null || lastSearchQuery.isEmpty())
            lastSearchQuery = ServiceLocator.get().searchHistoryStore().lastQuery(SearchHistoryStore.KEY_DEX);
        etFind.setText(lastSearchQuery);
        if (searchInResults) {
            etPath.setText("");
            etPath.setHint("<Current search results>");
            etPath.setEnabled(false);
            tvExcludeList.setEnabled(false);
            cbUseExcludeList.setEnabled(false);
            cbSearchSubfolders.setVisibility(View.GONE);
        } else {
            etPath.setText(initialPath != null ? initialPath : lastSearchPath);
            etPath.setEnabled(true);
            tvExcludeList.setEnabled(true);
            cbUseExcludeList.setEnabled(true);
            cbSearchSubfolders.setVisibility(View.VISIBLE);
            cbSearchSubfolders.setChecked(lastSearchSubfolders);
        }

        cbMatchCase.setChecked(lastMatchCase);
        cbRegex.setChecked(lastIsRegex);
        cbExactlyMatch.setChecked(lastExactlyMatch);
        cbHex.setChecked(lastIsHex);
        cbUseExcludeList.setChecked(lastUseExcludeList);

        tvExcludeList.setOnClickListener(v -> showExcludeListDialog());

        String[] searchTypes = {"Smali", "Class name", "Field name", "Method name", "String", "Integer"};
        int typePos = 0;
        for (int i = 0; i < searchTypes.length; i++) {
            if (searchTypes[i].equals(lastSearchType)) {
                typePos = i;
                break;
            }
        }
        final int[] selectedPos = {typePos};
        java.util.function.Consumer<String> applyTypeVisibility = selected -> {
            if (!searchInResults) cbSearchSubfolders.setVisibility(View.VISIBLE);
            cbMatchCase.setVisibility(View.VISIBLE);
            cbRegex.setVisibility(View.VISIBLE);
            cbExactlyMatch.setVisibility(View.VISIBLE);
            cbHex.setVisibility(View.GONE);

            if (selected.equals("Smali")) {
                cbExactlyMatch.setVisibility(View.GONE);
            } else if (selected.equals("Integer")) {
                cbMatchCase.setVisibility(View.GONE);
                cbRegex.setVisibility(View.GONE);
                cbExactlyMatch.setVisibility(View.GONE);
                cbHex.setVisibility(View.VISIBLE);
            }
        };
        TextInputLayout typeBox = MpFields.exposedSelect(dialogContext, null, searchTypes,
                typePos, pos -> {
                    selectedPos[0] = pos;
                    applyTypeVisibility.accept(searchTypes[pos]);
                });
        spinnerContainer.addView(typeBox);
        applyTypeVisibility.accept(searchTypes[typePos]);

        int insetV = Math.round(8f * requireContext().getResources().getDisplayMetrics().density);
        AlertDialog dialog = builder
                .setBackgroundInsetTop(insetV)
                .setBackgroundInsetBottom(insetV)
                .setTitle(android.R.string.search_go)
                .setView(dialogView)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        historyBtn.setOnClickListener(v -> SearchHistoryDropdown.showForInput(
                requireContext(), etFind, etFind, SearchHistoryStore.KEY_DEX, getActivity(), dialog));

        KeyboardUtil.focusOnShow(dialog, etFind,
                lastSearchQuery != null && !lastSearchQuery.isEmpty());
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String rawQuery = etFind.getText().toString(), type = searchTypes[selectedPos[0]], path = searchInResults ? "" : etPath.getText().toString();
            boolean keepWhitespace = type.equals("Smali") || type.equals("String");
            String query = keepWhitespace ? rawQuery : rawQuery.trim();
            boolean isHex = cbHex.isChecked(), useExcludeList = cbUseExcludeList.isChecked();
            if (type.equals("Integer")) {
                try {
                    String q = query;
                    if (isHex) { if (q.startsWith("0x")) q = q.substring(2); Long.parseLong(q, 16); }
                    else { if (q.startsWith("0x")) throw new NumberFormatException(); Long.parseLong(q); }
                } catch (Exception e) {
                    feedback(R.string.dex_search_value_format_error);
                    return; }
            }
            lastMatchCase = cbMatchCase.isChecked(); lastIsRegex = cbRegex.isChecked(); lastIsHex = isHex;
            // "Exactly match" is hidden for Smali (a whole class is never equal to
            // the query), but hiding a checkbox does not uncheck it. It used to
            // stay checked from an earlier "Class name" search and made every
            // Smali search return nothing.
            lastExactlyMatch = cbExactlyMatch.isChecked();
            boolean exactlyMatchForType = lastExactlyMatch && !type.equals("Smali");
            if (lastIsRegex && !type.equals("Integer")) {
                try {
                    RegexGuard.compile(query, lastMatchCase);
                } catch (PatternSyntaxException e) {
                    showInvalidRegexError(etFind, e);
                    return; }
                if (RegexGuard.mayBacktrackCatastrophically(query))
                    feedback(R.string.dex_search_pattern_slow); }
            lastSearchQuery = query; lastSearchType = type;
            prefs.edit().putBoolean("is_regex", lastIsRegex)
                    .putBoolean("match_case", lastMatchCase)
                    .putBoolean("exactly_match", lastExactlyMatch)
                    .putBoolean("is_hex", lastIsHex)
                    .putBoolean("search_subfolders", lastSearchSubfolders)
                    .putString("search_type", lastSearchType)
                    .putString("search_path", lastSearchPath)
                    .apply();
            List<String> scopeClasses = null;
            if (searchInResults) { scopeClasses = new ArrayList<>(); collectClassFullNames(searchResults, scopeClasses); }
            boolean effectiveSearchSubfolders = !searchInResults
                    ? cbSearchSubfolders.isChecked() : lastSearchSubfolders;
            SearchTask task;
            try {
                task = new SearchTask(this, query, path, type,
                        effectiveSearchSubfolders, lastMatchCase, lastIsRegex,
                        exactlyMatchForType, isHex, scopeClasses, useExcludeList);
            } catch (PatternSyntaxException e) {
                showInvalidRegexError(etFind, e);
                return;
            }
            if (!query.trim().isEmpty()) ServiceLocator.get().searchHistoryStore().push(SearchHistoryStore.KEY_DEX, query);
            DexEditorActivity host = (DexEditorActivity) getActivity();
            if (!searchInResults) {
                lastSearchPath = path; lastSearchSubfolders = effectiveSearchSubfolders; lastUseExcludeList = useExcludeList; prefs.edit().putBoolean("use_exclude_list", useExcludeList).apply();
                if (host != null) {
                    host.searchStack.clear();
                    host.clearSearchBackMarkers();
                }
            } else if (host != null) {
                pushPreviousSearchSnapshot(host, null);
            }
            searchResults.clear(); currentQuery = null; currentHighlightQuery = null;
            if (host != null) { host.searchDisplayQuery = null; host.searchHighlightQuery = null; }
            adapter.refreshVisibleNodes(); updateUIState();
            task.start();
            dialog.dismiss();
        });
    }

    @SuppressLint("SetTextI18n")
    private void showReplaceDialog() {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireContext());
        Context dialogContext = builder.getContext();
        View dialogView = LayoutInflater.from(dialogContext).inflate(R.layout.dialog_search_dex, null);
        AutoCompleteTextView etFind = dialogView.findViewById(R.id.et_find);
        ImageView historyBtn = dialogView.findViewById(R.id.btn_history_dropdown);
        EditText etReplaceWith = dialogView.findViewById(R.id.et_path);
        ViewGroup spinnerContainer = dialogView.findViewById(R.id.spinner_search_type_container);
        CheckBox cbSearchSubfolders = dialogView.findViewById(R.id.cb_search_subfolders);
        CheckBox cbMatchCase = dialogView.findViewById(R.id.cb_match_case);
        CheckBox cbRegex = dialogView.findViewById(R.id.cb_regex);
        CheckBox cbExactlyMatch = dialogView.findViewById(R.id.cb_exactly_match);
        CheckBox cbHex = dialogView.findViewById(R.id.cb_hex);
        TextView pathTitleText = dialogView.findViewById(R.id.pathTitle);
        View layoutExcludeList = dialogView.findViewById(R.id.layout_exclude_list);

        pathTitleText.setText("Replace with");
        layoutExcludeList.setVisibility(View.GONE);
        cbSearchSubfolders.setVisibility(View.GONE);
        cbHex.setVisibility(View.GONE);

        // Same persisted options as the search dialog, so a fresh session
        // does not silently reset match case / regex / exactly-match.
        UiStorePort.Store replacePrefs = ServiceLocator.get().uiStore().open("search_prefs");
        lastIsRegex = replacePrefs.getBoolean("is_regex", lastIsRegex);
        lastMatchCase = replacePrefs.getBoolean("match_case", lastMatchCase);
        lastExactlyMatch = replacePrefs.getBoolean("exactly_match", lastExactlyMatch);

        etFind.setText(lastSearchQuery);
        etReplaceWith.setText(lastReplaceWith);
        cbMatchCase.setChecked(lastMatchCase);
        cbRegex.setChecked(lastIsRegex);
        cbExactlyMatch.setChecked(lastExactlyMatch);

        String[] replaceTypes = {"Smali", "String"};
        int replacePos = "String".equals(lastSearchType) ? 1 : 0;
        final int[] selectedPos = {replacePos};
        java.util.function.Consumer<String> applyTypeVisibility = selected -> {
            cbExactlyMatch.setVisibility(selected.equals("String") ? View.VISIBLE : View.GONE);
            cbRegex.setVisibility(selected.equals("Smali") || selected.equals("String") ? View.VISIBLE : View.GONE);
        };
        TextInputLayout typeBox = MpFields.exposedSelect(dialogContext, null, replaceTypes,
                replacePos, pos -> {
                    selectedPos[0] = pos;
                    applyTypeVisibility.accept(replaceTypes[pos]);
                });
        spinnerContainer.addView(typeBox);
        applyTypeVisibility.accept(replaceTypes[replacePos]);

        // Setting up the replace dialog with options like regex and match case
        int insetV = Math.round(8f * requireContext().getResources().getDisplayMetrics().density);
        AlertDialog replaceDialog = builder
                .setBackgroundInsetTop(insetV)
                .setBackgroundInsetBottom(insetV)
                .setTitle(R.string.replace)
                .setView(dialogView)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        historyBtn.setOnClickListener(v -> SearchHistoryDropdown.showForInput(
                requireContext(), etFind, etFind, SearchHistoryStore.KEY_DEX, getActivity(), replaceDialog));
        KeyboardUtil.focusOnShow(replaceDialog, etFind,
                lastSearchQuery != null && !lastSearchQuery.isEmpty());
        replaceDialog.show();
        DialogUtil.keepButtonsHorizontal(replaceDialog);

        // Set after show() so an unusable pattern keeps the dialog open instead
        // of dismissing it and losing the typed query.
        replaceDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String find = etFind.getText().toString(), replace = etReplaceWith.getText().toString(), type = replaceTypes[selectedPos[0]];
            if (find.isEmpty()) {
                feedback(R.string.dex_search_find_empty);
                return;
            }
            boolean regexMode = cbRegex.isChecked(), matchCaseMode = cbMatchCase.isChecked();
            if (regexMode) {
                try {
                    RegexGuard.compile(find, matchCaseMode);
                } catch (PatternSyntaxException e) {
                    showInvalidRegexError(etFind, e);
                    return; }
                if (RegexGuard.mayBacktrackCatastrophically(find))
                    feedback(R.string.dex_search_pattern_slow);
            }
            lastSearchQuery = find; lastReplaceWith = replace; lastMatchCase = matchCaseMode; lastIsRegex = regexMode; lastExactlyMatch = cbExactlyMatch.isChecked();
            replacePrefs.edit()
                    .putBoolean("is_regex", lastIsRegex)
                    .putBoolean("match_case", lastMatchCase)
                    .putBoolean("exactly_match", lastExactlyMatch)
                    .apply();
            // Same rule as the search dialog: "Exactly match" is hidden for Smali
            // and must not leak into the task.
            boolean exactlyMatchForType = lastExactlyMatch && !type.equals("Smali");
            List<String> scopeClasses = new ArrayList<>();
            collectClassFullNames(searchResults, scopeClasses);
            // Construct the task before you dismiss the dialog.
            // Keep the dialog open when pattern construction fails.
            ReplaceTask task;
            try {
                task = new ReplaceTask(this, find, replace, type,
                        lastMatchCase, lastIsRegex, exactlyMatchForType, scopeClasses);
            } catch (PatternSyntaxException e) {
                showInvalidRegexError(etFind, e);
                return;
            }
            if (!find.trim().isEmpty()) ServiceLocator.get().searchHistoryStore().push(SearchHistoryStore.KEY_DEX, find);
            replaceDialog.dismiss();
            task.start();
        });
    }


    /**
     * ReplaceTask: Handles global string/smali replacements.
     * This is a sensitive operation as it involves re-assembling classes.
     * It still carries some bugs which I left open people around
     */
    /**
     * Runs an exact "String" type search for the given text across the whole project.
     * Launched from the Strings tab ("Search" button), so the query is always a whole
     * string literal: searching {@code .json} must not surface {@code example.json}.
     */
    public void runStringSearch(String query) {
        DexEditorActivity host = getActivity() instanceof DexEditorActivity ? (DexEditorActivity) getActivity() : null;
        runStringSearch(query, host != null ? host.pendingStringSearchOrigin : null);
    }

    private void prepareNewSearch(@NonNull DexEditorActivity activity, @Nullable DexEditorActivity.NavEntry originEntry) {
        searchResults = activity.searchNodes;
        pushPreviousSearchSnapshot(activity, originEntry);
        searchResults.clear();
        currentQuery = null;
        currentHighlightQuery = null;
        activity.searchDisplayQuery = null;
        activity.searchHighlightQuery = null;
        if (adapter != null) adapter.refreshVisibleNodes();
        updateUIState();
    }

    private void prepareUsageSearch(@NonNull DexEditorActivity activity) {
        DexEditorActivity.NavEntry origin = activity.pendingUsageSearchOrigin;
        activity.pendingUsageSearchOrigin = null;
        prepareNewSearch(activity, origin);
    }

    public void runStringSearch(String query, DexEditorActivity.NavEntry originEntry) {
        if (!(getActivity() instanceof DexEditorActivity activity) || getView() == null) {
            if (getActivity() instanceof DexEditorActivity host) {
                host.pendingStringSearchQuery = query;
                host.pendingStringSearchOrigin = originEntry;
            }
            return;
        }
        prepareNewSearch(activity, originEntry);
        new SearchTask(this, query, "/", "String", true, true, false, true, false, null, false).start();
    }

    public void runMethodUsageSearch(String slashClass, String methodName, String proto, boolean includeOverrides) {
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity == null || activity.classTree == null || methodName == null || proto == null) return;
        String declaring = DexUsageHelper.toType(slashClass);
        Set<String> defining = new HashSet<>();
        defining.add(declaring);
        if (includeOverrides) {
            try {
                List<ClassDef> all;
                synchronized (activity.classTree) {
                    all = new ArrayList<>(activity.classTree.getClassMap().values());
                }
                for (DexUsageHelper.OverrideEntry e : DexUsageHelper.findOverrides(declaring, methodName, proto, all, activity.classTree.getClassMap())) {
                    try {
                        defining.add(e.holder.getType());
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
            }
        }
        List<String> needles = new ArrayList<>();
        for (String d : defining) needles.add(d + "->" + methodName + "(");
        String display = "usages of " + methodName + proto;
        String highlight = "->" + methodName + "(";
        prepareUsageSearch(activity);
        new UsageSearchTask(this, UsageSearchTask.KIND_METHOD, needles, -1, display, highlight, slashClass, methodName, proto, defining).start();
    }

    public void runOverrideSearch(String slashClass, String methodName, String proto) {
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity == null || activity.classTree == null || methodName == null || proto == null) return;
        String display = "overrides of " + methodName + proto;
        prepareUsageSearch(activity);
        new UsageSearchTask(this, UsageSearchTask.KIND_OVERRIDE, null, -1, display, methodName, slashClass, methodName, proto, null).start();
    }

    public void runFieldUsageSearch(String slashClass, String fieldName, String fieldType, int mode) {
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity == null || activity.classTree == null || fieldName == null) return;
        String declaring = DexUsageHelper.toType(slashClass);
        List<String> needles = new ArrayList<>();
        needles.add(declaring + "->" + fieldName + ":");
        String display = mode == 1 ? "get usages of " + fieldName : mode == 2 ? "put usages of " + fieldName : "usages of " + fieldName;
        String highlight = "->" + fieldName + ":";
        prepareUsageSearch(activity);
        Set<String> defining = new HashSet<>();
        defining.add(declaring);
        new UsageSearchTask(this, UsageSearchTask.KIND_FIELD, needles, mode, display, highlight, slashClass, fieldName, fieldType, defining).start();
    }

    public void runClassUsageSearch(String slashClass) {
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity == null || activity.classTree == null || slashClass == null) return;
        String type = DexUsageHelper.toType(slashClass);
        List<String> needles = new ArrayList<>();
        needles.add(type);
        String display = "usages of " + slashClass.replace('/', '.');
        prepareUsageSearch(activity);
        new UsageSearchTask(this, UsageSearchTask.KIND_CLASS, needles, -1, display, type, slashClass, null, null, null).start();
    }

    public void runSubclassSearch(String slashClass) {
        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity == null || activity.classTree == null || slashClass == null) return;
        String display = "subclasses of " + slashClass.replace('/', '.');
        prepareUsageSearch(activity);
        new UsageSearchTask(this, UsageSearchTask.KIND_SUBCLASS, null, -1, display, DexUsageHelper.toType(slashClass), slashClass, null, null, null).start();
    }

    private static class UsageSearchTask {
        private DexEditorActivity editorActivity;
        static final int KIND_METHOD = 0;
        static final int KIND_FIELD = 1;
        static final int KIND_CLASS = 2;
        static final int KIND_SUBCLASS = 3;
        static final int KIND_OVERRIDE = 4;

        private final WeakReference<SearchFragment> fragmentRef;
        private final int kind;
        private final List<String> needles;
        private final int fieldMode;
        private final String displayQuery;
        private final String highlightQuery;
        private final String targetSlash;
        private final String targetName;
        private final String targetProto;
        private final Set<String> definingTypes;
        private final AtomicInteger foundCount = new AtomicInteger(0);
        private final AtomicInteger processedCount = new AtomicInteger(0);
        private final Handler mainHandler = AppExecutors.mainHandler();
        private final Map<String, String> openEditorsContent = new HashMap<>();
        private final Set<String> pendingSmaliClasses = new HashSet<>();
        private ProgressManager progressDialog;
        private volatile boolean isStopped = false;
        private final AtomicBoolean isFinalized = new AtomicBoolean(false);
        // Written and read by every worker thread -> must be atomic (see SearchTask).
        private final AtomicLong lastProgressUpdateTime = new AtomicLong(0);
        private volatile ExecutorService executor;

        UsageSearchTask(SearchFragment fragment, int kind, List<String> needles, int fieldMode, String displayQuery, String highlightQuery, String targetSlash, String targetName, String targetProto, Set<String> definingTypes) {
            this.fragmentRef = new WeakReference<>(fragment);
            this.kind = kind;
            this.needles = needles;
            this.fieldMode = fieldMode;
            this.displayQuery = displayQuery;
            this.highlightQuery = highlightQuery;
            this.targetSlash = targetSlash;
            this.targetName = targetName;
            this.targetProto = targetProto;
            this.definingTypes = definingTypes;
        }

        void start() {
            SearchFragment fragment = fragmentRef.get();
            if (fragment == null) return;
            DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
            if (activity == null) return;
            final List<TreeNode> results = Collections.synchronizedList(new ArrayList<>());
            progressDialog = new ProgressManager(activity, false)
                    .setOperation(R.string.searching)
                    .setText("Found: 0")
                    .setCancellable(true)
                    .setHideable(false);
            progressDialog.onCancel(() -> {
                if (isFinalized.compareAndSet(false, true)) {
                    isStopped = true;
                    ExecutorService ex = executor;
                    if (ex != null) ex.shutdownNow();
                    AppExecutors.io().execute(() -> finalizeResults(results));
                }
            });
            progressDialog.show();
            editorActivity = activity;
            for (int i = 0; i < activity.tabs.size(); i++) {
                DexEditorActivity.EditorTab tab = activity.tabs.get(i);
                if (tab.type == 0) {
                    UnifiedEditorFragment editorFrag = activity.getFragmentAtIndex(i);
                    if (editorFrag != null && editorFrag.getEditor() != null) {
                        openEditorsContent.put(tab.className, editorFrag.getEditor().getText().toString());
                    } else if (tab.isModified) {
                        openEditorsContent.put(tab.className, tab.content);
                    }
                }
            }
            java.util.concurrent.Future<?> future = AppExecutors.io().submit(() -> {
                if (editorActivity.classTree == null) {
                    mainHandler.post(() -> onPostExecute(new ArrayList<>()));
                    return;
                }
                if (kind == KIND_SUBCLASS || kind == KIND_OVERRIDE) {
                    runHierarchy(results, activity);
                    if (isFinalized.compareAndSet(false, true)) finalizeResults(results);
                    return;
                }
                List<ClassDef> classesToSearch;
                Set<String> pendingKeys = new HashSet<>();
                synchronized (editorActivity.classTree) {
                    classesToSearch = new ArrayList<>(editorActivity.classTree.getClassMap().values());
                    try {
                        pendingKeys.addAll(editorActivity.classTree.getPendingSmaliMap().keySet());
                    } catch (Exception ignored) {
                    }
                }
                pendingSmaliClasses.addAll(pendingKeys);
                final int total = classesToSearch.size();
                int numThreads = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));
                executor = AppExecutors.fixedWorkerPool(numThreads);
                for (final ClassDef classDef : classesToSearch) {
                    if (isStopped) break;
                    executor.execute(() -> {
                        if (isStopped || Thread.currentThread().isInterrupted()) return;
                        try {
                            String fullType;
                            try {
                                fullType = classDef.getType();
                            } catch (Exception e) {
                                updateProgress(processedCount.incrementAndGet(), total);
                                return;
                            }
                            String className = fullType.substring(1, fullType.length() - 1);
                            String openContent = openEditorsContent.get(className);
                            String smali;
                            if (openContent != null) {
                                smali = openContent;
                            } else if (!pendingSmaliClasses.contains(className) && fastReject(classDef, className)) {
                                updateProgress(processedCount.incrementAndGet(), total);
                                return;
                            } else {
                                smali = generateSmaliSafe(classDef);
                            }
                            if (smali == null || smali.isEmpty()) {
                                updateProgress(processedCount.incrementAndGet(), total);
                                return;
                            }
                            List<TreeNode> snippets = snippetsFromSmali(smali, className);
                            if (!snippets.isEmpty()) {
                                String simple = className.contains("/") ? className.substring(className.lastIndexOf('/') + 1) : className;
                                TreeNode classNode = new TreeNode(simple, className, 0, false);
                                classNode.setChildren(snippets);
                                classNode.setExpanded(true);
                                results.add(classNode);
                            }
                        } catch (Exception ignored) {
                        }
                        updateProgress(processedCount.incrementAndGet(), total);
                    });
                }
                executor.shutdown();
                try {
                    executor.awaitTermination(1, TimeUnit.HOURS);
                } catch (InterruptedException ignored) {
                }
                if (isFinalized.compareAndSet(false, true)) finalizeResults(results);
            });
            progressDialog.bindFuture(future);
        }

        private void runHierarchy(List<TreeNode> results, DexEditorActivity activity) {
            try {
                List<ClassDef> all;
                synchronized (activity.classTree) {
                    all = new ArrayList<>(activity.classTree.getClassMap().values());
                }
                if (kind == KIND_SUBCLASS) {
                    String target = DexUsageHelper.toType(targetSlash);
                    List<ClassDef> subs;
                    synchronized (activity.classTree) {
                        subs = DexUsageHelper.findSubclasses(target, all, activity.classTree.getClassMap());
                    }
                    int subTotal = subs.size();
                    int subDone = 0;
                    for (ClassDef c : subs) {
                        if (isStopped) break;
                        try {
                            String fullType = c.getType();
                            String slash = fullType.substring(1, fullType.length() - 1);
                            String simple = slash.contains("/") ? slash.substring(slash.lastIndexOf('/') + 1) : slash;
                            results.add(new TreeNode(simple, slash, 0, false));
                            foundCount.incrementAndGet();
                        } catch (Exception ignored) {
                        }
                        subDone++;
                        if (progressDialog != null) {
                            progressDialog.setProgress(subDone, subTotal);
                            progressDialog.setText("Found: " + foundCount.get());
                        }
                    }
                } else {
                    String declaring = DexUsageHelper.toType(targetSlash);
                    List<DexUsageHelper.OverrideEntry> overrides;
                    synchronized (activity.classTree) {
                        overrides = DexUsageHelper.findOverrides(declaring, targetName, targetProto, all, activity.classTree.getClassMap());
                    }
                    int ovTotal = overrides.size();
                    int ovDone = 0;
                    for (DexUsageHelper.OverrideEntry e : overrides) {
                        if (isStopped) break;
                        try {
                            String fullType = e.holder.getType();
                            String slash = fullType.substring(1, fullType.length() - 1);
                            String simple = slash.contains("/") ? slash.substring(slash.lastIndexOf('/') + 1) : slash;
                            TreeNode classNode = new TreeNode(simple, slash, 0, false);
                            String smali = generateSmaliSafe(e.holder);
                            int lineIdx = findMethodLine(smali, targetName);
                            String snippetText = ".method ..." + targetName + targetProto;
                            TreeNode snippet = new TreeNode(snippetText, slash, 0, false);
                            snippet.setSnippet(true);
                            snippet.setLineNumber(lineIdx != -1 ? lineIdx : 0);
                            classNode.setChildren(new ArrayList<>(Collections.singletonList(snippet)));
                            classNode.setExpanded(true);
                            results.add(classNode);
                            foundCount.incrementAndGet();
                        } catch (Exception ignored) {
                        }
                        ovDone++;
                        if (progressDialog != null) {
                            progressDialog.setProgress(ovDone, ovTotal);
                            progressDialog.setText("Found: " + foundCount.get());
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }

        private List<TreeNode> snippetsFromSmali(String smali, String className) {
            List<TreeNode> snippets = new ArrayList<>();
            int lineIdx = 0;
            int start = 0;
            int end;
            while ((end = smali.indexOf('\n', start)) != -1) {
                if (foundCount.get() >= 250000) {
                    isStopped = true;
                    break;
                }
                String line = smali.substring(start, end);
                if (lineMatches(line)) {
                    if (foundCount.incrementAndGet() >= 250000) {
                        isStopped = true;
                        break;
                    }
                    TreeNode snippet = new TreeNode(line.trim(), className, 0, false);
                    snippet.setSnippet(true);
                    snippet.setLineNumber(lineIdx);
                    snippets.add(snippet);
                }
                start = end + 1;
                lineIdx++;
            }
            return snippets;
        }

        private boolean fastReject(ClassDef classDef, String className) {
            try {
                if (kind == KIND_METHOD) return !hasMethodRef(classDef);
                if (kind == KIND_FIELD) return !hasFieldRef(classDef);
                if (kind == KIND_CLASS) return !usesClass(classDef);
            } catch (Exception ignored) {
                return false;
            }
            return false;
        }

        private boolean hasMethodRef(ClassDef classDef) {
            try {
                for (Method m : classDef.getMethods()) {
                    MethodImplementation impl = m.getImplementation();
                    if (impl == null) continue;
                    for (Instruction inst : impl.getInstructions()) {
                        if (!(inst instanceof ReferenceInstruction)) continue;
                        Reference ref = ((ReferenceInstruction) inst).getReference();
                        if (!(ref instanceof MethodReference)) continue;
                        MethodReference mr = (MethodReference) ref;
                        if (!targetName.equals(mr.getName())) continue;
                        if (!refProtoEquals(mr)) continue;
                        if (definingTypes != null && !definingTypes.contains(mr.getDefiningClass())) continue;
                        return true;
                    }
                }
            } catch (Exception ignored) {
            }
            return false;
        }

        private boolean refProtoEquals(MethodReference mr) {
            try {
                StringBuilder sb = new StringBuilder("(");
                for (CharSequence p : mr.getParameterTypes()) sb.append(p);
                sb.append(")").append(mr.getReturnType());
                return targetProto.equals(sb.toString());
            } catch (Exception e) {
                return false;
            }
        }

        private boolean hasFieldRef(ClassDef classDef) {
            try {
                for (Method m : classDef.getMethods()) {
                    MethodImplementation impl = m.getImplementation();
                    if (impl == null) continue;
                    for (Instruction inst : impl.getInstructions()) {
                        if (!(inst instanceof ReferenceInstruction)) continue;
                        Reference ref = ((ReferenceInstruction) inst).getReference();
                        if (!(ref instanceof FieldReference)) continue;
                        FieldReference fr = (FieldReference) ref;
                        if (!targetName.equals(fr.getName())) continue;
                        if (targetProto != null && !targetProto.isEmpty() && !targetProto.equals(fr.getType())) continue;
                        if (definingTypes != null && !definingTypes.contains(fr.getDefiningClass())) continue;
                        if (!opcodeMatchesFieldMode(inst)) continue;
                        return true;
                    }
                }
            } catch (Exception ignored) {
            }
            return false;
        }

        private boolean opcodeMatchesFieldMode(Instruction inst) {
            if (fieldMode == 0) return true;
            String op;
            try {
                op = inst.getOpcode().name.toLowerCase();
            } catch (Exception e) {
                return false;
            }
            boolean isGet = op.startsWith("sget") || op.startsWith("iget");
            boolean isPut = op.startsWith("sput") || op.startsWith("iput");
            if (fieldMode == 1) return isGet;
            if (fieldMode == 2) return isPut;
            return false;
        }

        private boolean usesClass(ClassDef classDef) {
            String target = DexUsageHelper.toType(targetSlash);
            try {
                if (target.equals(classDef.getSuperclass())) return true;
                for (String iface : classDef.getInterfaces()) {
                    if (target.equals(iface)) return true;
                }
                for (Field f : classDef.getFields()) {
                    if (target.equals(f.getType())) return true;
                    if (annotationsUseClass(f.getAnnotations(), target)) return true;
                }
                for (Method m : classDef.getMethods()) {
                    if (target.equals(m.getReturnType())) return true;
                    for (MethodParameter p : m.getParameters()) {
                        if (target.equals(p.getType())) return true;
                    }
                    if (annotationsUseClass(m.getAnnotations(), target)) return true;
                    MethodImplementation impl = m.getImplementation();
                    if (impl != null) {
                        for (Instruction inst : impl.getInstructions()) {
                            if (!(inst instanceof ReferenceInstruction)) continue;
                            Reference ref = ((ReferenceInstruction) inst).getReference();
                            if (ref instanceof TypeReference) {
                                if (target.equals(((TypeReference) ref).getType())) return true;
                            } else if (ref instanceof MethodReference) {
                                if (target.equals(((MethodReference) ref).getDefiningClass())) return true;
                            } else if (ref instanceof FieldReference) {
                                if (target.equals(((FieldReference) ref).getDefiningClass())
                                        || target.equals(((FieldReference) ref).getType())) return true;
                            }
                        }
                    }
                }
                if (annotationsUseClass(classDef.getAnnotations(), target)) return true;
            } catch (Exception ignored) {
            }
            return false;
        }

        private boolean annotationsUseClass(Set<? extends Annotation> annotations, String target) {
            if (annotations == null) return false;
            try {
                for (Annotation a : annotations) {
                    if (target.equals(a.getType())) return true;
                    for (AnnotationElement e : a.getElements()) {
                        if (encodedValueUsesClass(e.getValue(), target)) return true;
                    }
                }
            } catch (Exception ignored) {
            }
            return false;
        }

        private boolean encodedValueUsesClass(EncodedValue v, String target) {
            if (v == null) return false;
            try {
                if (v instanceof TypeEncodedValue) return target.equals(((TypeEncodedValue) v).getValue());
                if (v instanceof FieldEncodedValue) {
                    FieldReference fr = ((FieldEncodedValue) v).getValue();
                    return target.equals(fr.getDefiningClass()) || target.equals(fr.getType());
                }
                if (v instanceof EnumEncodedValue) {
                    FieldReference fr = ((EnumEncodedValue) v).getValue();
                    return target.equals(fr.getDefiningClass()) || target.equals(fr.getType());
                }
                if (v instanceof MethodEncodedValue) {
                    return target.equals(((MethodEncodedValue) v).getValue().getDefiningClass());
                }
                if (v instanceof MethodTypeEncodedValue) {
                    try {
                        String proto = ((MethodTypeEncodedValue) v).getValue().toString();
                        return proto != null && proto.contains(target.substring(1, target.length() - 1));
                    } catch (Exception ignored) {
                        return false;
                    }
                }
                if (v instanceof AnnotationEncodedValue) {
                    for (AnnotationElement e : ((AnnotationEncodedValue) v).getElements()) {
                        if (encodedValueUsesClass(e.getValue(), target)) return true;
                    }
                }
                if (v instanceof ArrayEncodedValue) {
                    for (EncodedValue sub : ((ArrayEncodedValue) v).getValue()) {
                        if (encodedValueUsesClass(sub, target)) return true;
                    }
                }
            } catch (Exception ignored) {
            }
            return false;
        }

        private boolean lineMatches(String line) {
            if (line == null || needles == null) return false;
            boolean hit = false;
            for (String n : needles) {
                if (line.contains(n)) {
                    hit = true;
                    break;
                }
            }
            if (!hit) return false;
            if (kind == KIND_FIELD && fieldMode != 0) {
                String t = line.trim();
                boolean isGet = t.startsWith("sget") || t.startsWith("iget");
                boolean isPut = t.startsWith("sput") || t.startsWith("iput");
                if (fieldMode == 1) return isGet;
                if (fieldMode == 2) return isPut;
                return false;
            }
            return true;
        }

        private String generateSmaliSafe(ClassDef classDef) {
            try {
                if (editorActivity.classTree != null) return editorActivity.classTree.getSmaliByType(classDef);
            } catch (Exception ignored) {
            }
            return "";
        }

        private int findMethodLine(String smali, String name) {
            if (smali == null || name == null) return -1;
            int idx = 0;
            int start = 0;
            int end;
            while ((end = smali.indexOf('\n', start)) != -1) {
                String line = smali.substring(start, end).trim();
                if (line.startsWith(".method") && line.contains(name + "(")) return idx;
                start = end + 1;
                idx++;
            }
            return -1;
        }

        private void updateProgress(int processed, int total) {
            long now = System.currentTimeMillis();
            long last = lastProgressUpdateTime.get();
            boolean isFinalUpdate = processed >= total;
            if (!isFinalUpdate) {
                if (now - last <= PROGRESS_UPDATE_INTERVAL_MS) return;
                if (!lastProgressUpdateTime.compareAndSet(last, now)) return;
            } else {
                lastProgressUpdateTime.set(now);
            }
            if (progressDialog != null) {
                progressDialog.setProgress(processed, total);
                progressDialog.setText("Found: " + foundCount.get());
            }
        }

        private void finalizeResults(List<TreeNode> results) {
            List<TreeNode> tree;
            if (results.isEmpty()) {
                tree = new ArrayList<>();
            } else {
                List<TreeNode> snapshot = new ArrayList<>(results);
                Collections.sort(snapshot, Comparator.comparing(TreeNode::getFullName));
                tree = buildSearchTreeStructure(snapshot);
                Collections.sort(tree, (n1, n2) -> {
                    if (n1.isDirectory() != n2.isDirectory()) return n1.isDirectory() ? -1 : 1;
                    return n1.getName().compareTo(n2.getName());
                });
            }
            mainHandler.post(() -> onPostExecute(tree));
        }

        private void onPostExecute(final List<TreeNode> tree) {
            if (progressDialog != null) {
                progressDialog.onFinished();
                progressDialog.dismiss();
            }
            SearchFragment fragment = fragmentRef.get();
            if (fragment == null) return;
            fragment.currentQuery = displayQuery;
            fragment.currentHighlightQuery = highlightQuery;
            final DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
            if (activity != null) {
                activity.searchNodes.clear();
                activity.searchNodes.addAll(tree);
                activity.searchDisplayQuery = displayQuery;
                activity.searchHighlightQuery = highlightQuery;
                fragment.updateSearchInfoBar();
                fragment.updateUIState();
                if (fragment.adapter != null) {
                    fragment.adapter.setSearchList(true, highlightQuery);
                    fragment.adapter.refreshVisibleNodes();
                }
                try {
                    activity.revealSearchResultsTab();
                } catch (Exception ignored) {
                }
            }
        }
    }
    static class ReplaceTask {
        private DexEditorActivity editorActivity;
        private final WeakReference<SearchFragment> fragmentRef;
        private final String findQuery;
        private final String replaceWith;
        private final String type;
        private final boolean matchCase;
        private final boolean isRegex;
        private final boolean exactlyMatch;
        private final List<String> scopeClasses;
        private final Pattern compiledPattern;
        private final Pattern stringPattern;
        private final Pattern unescapedStringPattern;
        private final List<String> errorClasses = Collections.synchronizedList(new ArrayList<>());
        private final AtomicInteger replacedCount = new AtomicInteger(0);
        private final AtomicInteger affectedClasses = new AtomicInteger(0);
        private final AtomicInteger processedCount = new AtomicInteger(0);
        private final Map<String, String> openTabsContent = new HashMap<>();
        private final Map<String, String> replacedTabsContent = new ConcurrentHashMap<>();
        private final Handler mainHandler = AppExecutors.mainHandler();
        private String firstErrorClass = null;
        private int firstErrorLine = -1;
        private int firstErrorColumn = -1;
        private volatile boolean isStopped = false;
        private ProgressManager progressDialog;

        ReplaceTask(SearchFragment fragment, String findQuery, String replaceWith, String type, boolean matchCase, boolean isRegex, boolean exactlyMatch, List<String> scopeClasses) {
            this.fragmentRef = new WeakReference<>(fragment);
            this.findQuery = findQuery;
            this.replaceWith = replaceWith;
            this.type = type;
            this.matchCase = matchCase;
            this.isRegex = isRegex;
            this.exactlyMatch = exactlyMatch && !"Smali".equals(type);
            this.scopeClasses = scopeClasses;

            if (isRegex) {
                // The dialog validates first; this second check keeps a task
                // built from any other entry point from crashing the process.
                this.compiledPattern = RegexGuard.compile(findQuery, matchCase);
                String literal = this.exactlyMatch ? "\\A" + RegexGuard.anchorWhole(findQuery) + "\\z" : findQuery;
                this.stringPattern = RegexGuard.compile(literal, matchCase);
                this.unescapedStringPattern = null;
            } else {
                this.compiledPattern = null;
                int flags = matchCase ? 0 : Pattern.CASE_INSENSITIVE;
                this.stringPattern = Pattern.compile(
                        this.exactlyMatch ? "\\A" + Pattern.quote(findQuery) + "\\z" : Pattern.quote(findQuery),
                        flags);
                Pattern alt = null;
                if (findQuery != null && findQuery.indexOf('\\') >= 0) {
                    String unescaped = SmaliSearchText.unescape(findQuery);
                    if (!unescaped.equals(findQuery)) {
                        alt = Pattern.compile(
                                this.exactlyMatch ? "\\A" + Pattern.quote(unescaped) + "\\z" : Pattern.quote(unescaped),
                                flags);
                    }
                }
                this.unescapedStringPattern = alt;
            }
        }

        /* This process is really critical though I made it possible, but I see it unable to replace if
           any classes are being opend by user before using the replace feature, mean if you search and explore some highligted
           results in a class then you thought that I have to replace the result your new value then it will only replace the explored class only.
           I tried my best to fix this, but it's not working.
         */
        void start() {
            SearchFragment fragment = fragmentRef.get();
            if (fragment == null) return;
            DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
            if (activity == null) return;
            if (findQuery == null || findQuery.isEmpty()) return;

            int numThreads = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));
            final ExecutorService executor = AppExecutors.fixedWorkerPool(numThreads);

            progressDialog = new ProgressManager(activity, false)
                    .setOperation(R.string.processing)
                    .setText(activity.getString(R.string.processing))
                    .setCancellable(true)
                    .setHideable(false);
            progressDialog.onCancel(() -> {
                isStopped = true;
                executor.shutdownNow();
            });
            progressDialog.show();

            // Collect open tabs content (must be on UI thread)
            editorActivity = activity;
            for (int i = 0; i < activity.tabs.size(); i++) {
                DexEditorActivity.EditorTab tab = activity.tabs.get(i);
                if (tab.type == 0) { // Smali
                    UnifiedEditorFragment editorFrag = activity.getFragmentAtIndex(i);
                    if (editorFrag != null && editorFrag.getEditor() != null) {
                        openTabsContent.put(tab.className, editorFrag.getEditor().getText().toString());
                    } else if (tab.content != null) {
                        openTabsContent.put(tab.className, tab.content);
                    }
                }
            }

            Runnable replaceWorker = () -> {
                if (editorActivity.classTree == null) {
                    executor.shutdownNow();
                    progressDialog.onFinished();
                    progressDialog.dismiss();
                    return;
                }

                List<String> classesToProcess = new ArrayList<>();
                if (scopeClasses != null) {
                    classesToProcess.addAll(scopeClasses);
                } else {
                    for (ClassDef classDef : editorActivity.classTree.getClassDefList()) {
                        String fullName = classDef.getType();
                        classesToProcess.add(fullName.substring(1, fullName.length() - 1));
                    }
                }

                final int total = classesToProcess.size();
                final int dexVersion = activity.dexVersion;

                for (final String className : classesToProcess) {
                    if (isStopped) break;
                    executor.execute(() -> {
                        if (isStopped) return;

                        try {
                            String originalText = null;
                            if (openTabsContent.containsKey(className)) {
                                originalText = openTabsContent.get(className);
                            } else {
                                ClassDef classDef = editorActivity.classTree.getClassMap().get(className);
                                if (classDef != null) {
                                    originalText = generateSmali(classDef);
                                }
                            }

                            if (originalText != null && type.equals("Smali") && !isRegex
                                    && (matchCase ? !originalText.contains(findQuery) : !containsIgnoreCaseStatic(originalText, findQuery))) {
                                final int processed0 = processedCount.incrementAndGet();
                                progressDialog.setProgress(processed0, total);
                                return;
                            }

                            if (originalText != null) {
                                TextChange change = computeReplacement(className, originalText);
                                if (change != null && change.count > 0) {
                                    String modifiedText = change.text;
                                    boolean isOpenTab = openTabsContent.containsKey(className);
                                    try {
                                        ClassDef newDef = Smali.assemble(modifiedText, SharedSmaliUtils.ASSEMBLE_OPTIONS, dexVersion);
                                        if (!isOpenTab) {
                                            editorActivity.classTree.saveClassDefIfChanged(newDef, modifiedText);
                                        }
                                    } catch (Exception e) {
                                        if (!isOpenTab) {
                                            editorActivity.classTree.saveSmali(className, modifiedText);
                                        }
                                        String errorMsg = e.getMessage();
                                        errorClasses.add(className + (isOpenTab ? " (Open in tab): " : " (Saved as raw): ") + errorMsg);
                                        synchronized (ReplaceTask.this) {
                                            if (firstErrorClass == null) {
                                                firstErrorClass = className;
                                                try {
                                                    Matcher matcher = null;
                                                    if (errorMsg != null) {
                                                        matcher = Pattern.compile("\\[(\\d+),(\\d+)]").matcher(errorMsg);
                                                    }
                                                    if (matcher != null && matcher.find()) {
                                                        firstErrorLine = Integer.parseInt(Objects.requireNonNull(matcher.group(1))) - 1;
                                                        firstErrorColumn = Integer.parseInt(Objects.requireNonNull(matcher.group(2))) - 1;
                                                    }
                                                } catch (Exception ignored) {
                                                }
                                            }
                                        }
                                    }
                                    replacedCount.addAndGet(change.count);
                                    affectedClasses.incrementAndGet();
                                    if (isOpenTab) {
                                        replacedTabsContent.put(className, modifiedText);
                                    }
                                } else if (change == null) {
                                    final int processedErr = processedCount.incrementAndGet();
                                    progressDialog.setProgress(processedErr, total);
                                    return;
                                }
                            }
                        } catch (Exception e) {
                            errorClasses.add(className + ": " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName()));
                        } catch (Throwable t) {
                            // A StackOverflowError inside a nested smali literal or a
                            // backtracking regex must not kill the worker silently:
                            // the task would hang on awaitTermination forever.
                            isStopped = true;
                            errorClasses.add(className + ": " + t);
                            executor.shutdownNow();
                        }

                        final int processed = processedCount.incrementAndGet();
                        progressDialog.setProgress(processed, total);
                    });
                }

                executor.shutdown();
                try {
                    executor.awaitTermination(1, TimeUnit.HOURS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }

                if (progressDialog != null) {
                    progressDialog.onFinished();
                    progressDialog.dismiss();
                }
                mainHandler.post(() -> onPostExecute(activity));
            };
            java.util.concurrent.Future<?> future = AppExecutors.io().submit(replaceWorker);
            progressDialog.bindFuture(future);
        }

        private static final class TextChange {
            final String text;
            final int count;

            TextChange(String text, int count) {
                this.text = text;
                this.count = count;
            }
        }

        private TextChange computeReplacement(String className, String originalText) {
            if (type.equals("String")) {
                try {
                    SmaliSearchText.ReplaceResult repResult = SmaliSearchText.replaceLiterals(originalText, decoded -> {
                        Matcher im = stringPattern.matcher(decoded);
                        StringBuffer inner = new StringBuffer();
                        int hits = 0;
                        while (im.find()) {
                            hits++;
                            if (isRegex) {
                                RegexGuard.appendCustomReplacement(im, inner, replaceWith);
                            } else {
                                im.appendReplacement(inner, Matcher.quoteReplacement(RegexGuard.unescapeReplacement(replaceWith)));
                            }
                        }
                        if (hits == 0 && unescapedStringPattern != null) {
                            im = unescapedStringPattern.matcher(decoded);
                            inner.setLength(0);
                            while (im.find()) {
                                hits++;
                                im.appendReplacement(inner, Matcher.quoteReplacement(RegexGuard.unescapeReplacement(replaceWith)));
                            }
                        }
                        if (hits == 0) return null;
                        im.appendTail(inner);
                        return new SmaliSearchText.LiteralReplacement(inner.toString(), hits);
                    });
                    return new TextChange(repResult.text(), repResult.count());
                } catch (Exception e) {
                    errorClasses.add(className + ": invalid replacement pattern - " + e.getMessage());
                    return null;
                }
            }
            if (isRegex) {
                Matcher m = compiledPattern.matcher(originalText);
                StringBuffer sb = new StringBuffer();
                int countInClass = 0;
                while (m.find()) {
                    countInClass++;
                    try {
                        RegexGuard.appendCustomReplacement(m, sb, replaceWith);
                    } catch (Exception e) {
                        errorClasses.add(className + ": invalid replacement pattern - " + e.getMessage());
                        return null;
                    }
                }
                m.appendTail(sb);
                return new TextChange(sb.toString(), countInClass);
            }
            String search = findQuery;
            String replacement = RegexGuard.unescapeReplacement(replaceWith);
            if (matchCase) {
                int count = countOccurrences(originalText, search);
                return new TextChange(originalText.replace(search, replacement), count);
            }
            Pattern p = Pattern.compile(Pattern.quote(search), Pattern.CASE_INSENSITIVE | Pattern.MULTILINE);
            Matcher m = p.matcher(originalText);
            StringBuffer sb = new StringBuffer();
            int countInClass = 0;
            while (m.find()) {
                countInClass++;
                m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
            }
            m.appendTail(sb);
            return new TextChange(sb.toString(), countInClass);
        }

        private int countOccurrences(String text, String find) {
            if (text == null || find == null || find.isEmpty()) return 0;
            int count = 0;
            int index = 0;
            while ((index = text.indexOf(find, index)) != -1) {
                count++;
                index += find.length();
            }
            return count;
        }

        private static boolean containsIgnoreCaseStatic(String str, String search) {
            if (str == null || search == null) return false;
            final int length = search.length();
            if (length == 0) return true;
            for (int i = str.length() - length; i >= 0; i--)
                if (str.regionMatches(true, i, search, 0, length)) return true;
            return false;
        }

        private String generateSmali(ClassDef classDef) throws Exception {
            if (editorActivity.classTree != null) return editorActivity.classTree.getSmaliByType(classDef);
            return SharedSmaliUtils.disassembleClass(classDef);
        }

        @SuppressLint("NotifyDataSetChanged")
        private void onPostExecute(DexEditorActivity activity) {
            if (progressDialog != null) {
                progressDialog.onFinished();
                progressDialog.dismiss();
            }
            Notify_MT.Notify(activity, "Info", "Total replaced " + replacedCount.get() + " times in " + affectedClasses.get() + " classes." , "Close");
            if (!errorClasses.isEmpty()) {
                showErrorDialog(activity);
            }

            if (!replacedTabsContent.isEmpty()) {
                for (Map.Entry<String, String> entry : replacedTabsContent.entrySet()) {
                    String className = entry.getKey();
                    String newText = entry.getValue();

                    for (int i = 0; i < activity.tabs.size(); i++) {
                        DexEditorActivity.EditorTab tab = activity.tabs.get(i);
                        if (tab.className.equals(className) && tab.type == 0) {
                            UnifiedEditorFragment fragment = activity.getFragmentAtIndex(i);
                            if (fragment != null && fragment.getEditor() != null) {
                                String live = fragment.getEditor().getText().toString();
                                String toApply = newText;
                                String expected = openTabsContent.get(className);
                                if (expected == null || !live.equals(expected)) {
                                    TextChange fresh = computeReplacement(className, live);
                                    if (fresh == null || fresh.count == 0) continue;
                                    toApply = fresh.text;
                                }
                                // One undoable batch replace on the open tab; saving stays with the user.
                                fragment.replaceTextUndoable(toApply);
                            } else {
                                tab.content = newText;
                                tab.isModified = !newText.equals(tab.originalContent);
                            }
                        }
                    }
                }
                activity.handleUndoRedo();
                if (activity.tabsAdapter != null) activity.tabsAdapter.notifyDataSetChanged();
            }

            if (replacedCount.get() > 0) {
                activity.refreshExplorerPage(1);
                activity.isChanged = true;
            }
        }

        // there is some problem with replacement , i have to review this part next time but serach metod you should try
        private void showErrorDialog(DexEditorActivity activity) {
            StringBuilder sb = new StringBuilder("The following classes could not be assembled after replacement:\n\n");
            synchronized (errorClasses) {
                for (int i = 0; i < Math.min(errorClasses.size(), 20); i++) {
                    sb.append(errorClasses.get(i)).append("\n");
                }
                if (errorClasses.size() > 20) {
                    sb.append("\n... and ").append(errorClasses.size() - 20).append(" more.");
                }
            }

            MaterialAlertDialogBuilder builder = BaseDialog.builder(activity)
                    .setTitle(R.string.replacement_errors)
                    .setMessage(sb.toString())
                    .setNegativeButton(android.R.string.cancel, null);

            if (firstErrorClass != null) {
                builder.setPositiveButton(R.string.fix_first, (d, w) -> {
                    if (firstErrorLine != -1) {
                        activity.openClassAtLine(firstErrorClass, firstErrorLine, firstErrorColumn, null);
                    } else {
                        activity.openClass(firstErrorClass);
                    }
                });
            }
            DialogUtil.applyAppFont(DialogUtil.showHorizontal(builder));
        }
    }

    /**
     * SearchTask: A multithreaded task that scans the DEX files for the given query.
     * ENHANCED FOR ULTRA SPEED (MT Manager Style):
     * 1. DEX Pool Filtering: Skips classes instantly if query isn't in the DEX string pool.
     * 2. Object Reuse: Uses ThreadLocal for BaksmaliOptions and String buffers.
     * 3. Efficient Matching: Case-insensitive search without new string allocations.
     */
    static class SearchTask {
        private DexEditorActivity editorActivity;
        private static final Object POOL_MATCH_CACHE_LOCK = new Object();
        /** Lazily materialised pool text: only built when the cheap fingerprint says "maybe". */
        private static final Map<DexBackedDexFile, char[]> POOL_TEXT_CACHE = new java.util.WeakHashMap<>();
        /** Per-dex fingerprint of the string pool, used as an O(1) conservative pre-filter. */
        private static final Map<DexBackedDexFile, DexPoolFingerprint> POOL_FILTER_CACHE = new java.util.WeakHashMap<>();
        private static final Map<DexBackedDexFile, ConcurrentHashMap<String, Boolean>> POOL_MATCH_CACHE = new java.util.WeakHashMap<>();

        private final WeakReference<SearchFragment> fragmentRef;
        private final String query, path, type, highlightQuery;
        private final boolean searchSubfolders, matchCase, isRegex, exactlyMatch, finalIsNumberValid;
        // Hoisted out of the per-class worker loop: these are constant for the whole search.
        private final boolean typeIsInteger, typeIsClassName;
        private final boolean queryHasDotOrSlash, queryHasNewline, poolPrefilterEnabled;
        private final List<String> scopeClasses, excludeList = new ArrayList<>();
        /** excludeList in array form: tight per-class prefix scan without ListIterator overhead. */
        private final String[] excludeArray;
        private final Pattern compiledPattern;
        private final long finalTargetValue;
        private final AtomicInteger foundCount = new AtomicInteger(0), processedCount = new AtomicInteger(0);
        private final Handler mainHandler = AppExecutors.mainHandler();
        private final Map<String, String> openEditorsContent = new HashMap<>();
        private final Set<String> smaliKeywords = new HashSet<>();
        private ProgressManager progressDialog;
        private volatile boolean isStopped = false, warningShown = false, hasConfirmedLargeSearch = false;
        private final AtomicBoolean isFinalized = new AtomicBoolean(false);
        // Written by every worker thread and read by every worker thread -> must be atomic.
        private final AtomicLong lastProgressUpdateTime = new AtomicLong(0);
        private static final Set<String> SKIP_REF_FILTER = Collections.unmodifiableSet(new HashSet<>(0));
        private volatile ExecutorService executor;
        private Map<DexBackedDexFile, Set<String>> dexMatchedStrings = Collections.emptyMap();
        private final boolean queryCouldMatchHeader;

        SearchTask(SearchFragment fragment, String query, String path, String type, boolean searchSubfolders, boolean matchCase, boolean isRegex, boolean exactlyMatch, boolean isHex, List<String> scopeClasses, boolean useExcludeList) {
            this.fragmentRef = new WeakReference<>(fragment);
            this.query = query;
            this.path = path.startsWith("/") ? path : "/" + path;
            this.type = type;
            this.searchSubfolders = searchSubfolders;
            this.matchCase = matchCase;
            this.isRegex = isRegex;
            // A Smali match is a substring of the generated class text, never the
            // whole text, so an "exactly match" flag would match nothing.
            this.exactlyMatch = exactlyMatch && !"Smali".equals(type);
            this.scopeClasses = scopeClasses;

            initSmaliKeywords();

            long targetValue = 0;
            boolean isNumberValid = false;
            String hq = query;
            if (type.equals("Integer")) {
                try {
                    String q = query.trim();
                    if (isHex) {
                        q = SearchQueryParseRules.defaultInstance.stripHexPrefix(query);
                        targetValue = Long.parseLong(q, 16);
                        hq = SearchQueryParseRules.defaultInstance.normalizeHexHighlight(q);
                    } else {
                        targetValue = Long.parseLong(q);
                        hq = "0x" + (targetValue >= Integer.MIN_VALUE && targetValue <= Integer.MAX_VALUE ? Integer.toHexString((int) targetValue) : Long.toHexString(targetValue)).toLowerCase();
                    }
                    isNumberValid = true;
                } catch (Exception ignored) {}
            }
            this.finalTargetValue = targetValue;
            this.finalIsNumberValid = isNumberValid;
            this.highlightQuery = hq;

            SearchFragment frag = fragmentRef.get();
            if (frag != null && useExcludeList && (this.path.equals("/") || this.path.isEmpty())) {
                String savedExcludes = ServiceLocator.get().uiStore().open("search_prefs").getString("exclude_list", "");
                if (!savedExcludes.isEmpty()) {
                    for (String s : savedExcludes.split("\n")) {
                        String t = s.trim();
                        if (!t.isEmpty()) excludeList.add(t);
                    }
                }
            }
            this.compiledPattern = isRegex ? RegexGuard.compile(query, matchCase) : null;

            // Hoist everything the worker loop would otherwise recompute per class.
            // The pool pre-filter is a *conservative* filter (it can only skip a class that provably
            // cannot match), so widening the gate from >= 3 to >= 2 chars only makes it more useful;
            // a 1-char query carries no bigram information so it is left unfiltered.
            // Smali keywords/opcodes are not in the string pool, hence the isCommonSmaliWord exemption.
            this.typeIsInteger = "Integer".equals(this.type);
            this.typeIsClassName = "Class name".equals(this.type);
            this.queryHasDotOrSlash = query.indexOf('.') >= 0 || query.indexOf('/') >= 0;
            this.queryHasNewline = query.indexOf('\n') >= 0;
            String lowerQuery = query.toLowerCase(java.util.Locale.ROOT);
            this.queryCouldMatchHeader = !query.isEmpty()
                    && (lowerQuery.startsWith("#") || lowerQuery.contains("classes") || lowerQuery.contains("dex"));
            this.excludeArray = excludeList.toArray(new String[0]);
            this.poolPrefilterEnabled = "Smali".equals(this.type) && !this.isRegex
                    && !isPotentialSmaliSyntaxToken(query)
                    && !isCommonSmaliWord(query)
                    && !containsNonPoolContextChar(query);
        }

        private void initSmaliKeywords() {
            // Directives, registers, and opcode segments
            String[] words = {
                ".class", ".super", ".implements", ".source", ".field", ".method", ".end", ".registers", ".locals",
                ".array-data", ".packed-switch", ".sparse-switch", ".catch", ".catchall", ".line", ".local", ".prologue",
                ".epilogue", ".param", ".annotation", "move", "return", "const", "monitor", "check-cast", "instance-of",
                "array-length", "new-instance", "new-array", "filled-new-array", "fill-array-data", "throw", "goto",
                "cmpl", "cmpg", "cmp", "if", "aget", "aput", "sget", "sput", "iget", "iput", "invoke", "v0", "v1", "v2",
                "v3", "v4", "v5", "p0", "p1", "p2"
            };
            Collections.addAll(smaliKeywords, words);
        }

        void start() {
            SearchFragment fragment = fragmentRef.get();
            if (fragment == null) return;
            DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
            if (activity == null) return;

            final List<TreeNode> results = Collections.synchronizedList(new ArrayList<>());

            // Prepare the progress dialog
            progressDialog = new ProgressManager(activity, false)
                    .setOperation(R.string.searching)
                    .setText("Found: 0")
                    .setCancellable(true)
                    .setHideable(false);
            progressDialog.onCancel(() -> {
                if (isFinalized.compareAndSet(false, true)) {
                    isStopped = true;
                    ExecutorService ex = executor;
                    if (ex != null) ex.shutdownNow();
                    // On cancel/back press, show what was found so far
                    AppExecutors.io().execute(() -> finalizeResults(results));
                }
            });
            progressDialog.show();

            // Cache the content of open editors only if they have unsaved/modified changes
            editorActivity = activity;
            for (int i = 0; i < activity.tabs.size(); i++) {
                DexEditorActivity.EditorTab tab = activity.tabs.get(i);
                if (tab.type == 0 && tab.isModified) {
                    UnifiedEditorFragment editorFrag = activity.getFragmentAtIndex(i);
                    if (editorFrag != null && editorFrag.getEditor() != null) {
                        String text = editorFrag.getEditor().getText().toString();
                        if (!text.isEmpty()) {
                            openEditorsContent.put(tab.className, text);
                        }
                    } else if (tab.content != null && !tab.content.isEmpty()) {
                        openEditorsContent.put(tab.className, tab.content);
                    }
                }
            }

            Runnable searchWorker = () -> {
                if (editorActivity.classTree == null) {
                    mainHandler.post(() -> onPostExecute(new ArrayList<>()));
                    return;
                }

                try {
                    java.util.Collection<DexBackedDexFile> live = editorActivity.classTree.getDexFiles();
                    synchronized (POOL_MATCH_CACHE_LOCK) { POOL_TEXT_CACHE.keySet().retainAll(live); POOL_FILTER_CACHE.keySet().retainAll(live); POOL_MATCH_CACHE.keySet().retainAll(live); }
                } catch (Exception ignored) {}

                // Building the list of classes to search based on the scope
                List<ClassDef> classesToSearch = new ArrayList<>();
                if (scopeClasses != null) {
                    for (String className : scopeClasses) {
                        synchronized (editorActivity.classTree) {
                            ClassDef classDef = editorActivity.classTree.getClassMap().get(className);
                            if (classDef != null) classesToSearch.add(classDef);
                        }
                    }
                } else {
                    synchronized (editorActivity.classTree) {
                        classesToSearch.addAll(editorActivity.classTree.getClassMap().values());
                    }
                }

                int total = classesToSearch.size();
                String tempFilterPath = path.isEmpty() ? "" : path.substring(1);
                if (tempFilterPath.endsWith("/"))
                    tempFilterPath = tempFilterPath.substring(0, tempFilterPath.length() - 1);
                final String filterPath = tempFilterPath;

                int numThreads = Math.max(2, Math.min(8, Runtime.getRuntime().availableProcessors() - 1));
                executor = AppExecutors.fixedWorkerPool(numThreads);
                final int finalTotal = total;

                if (poolPrefilterEnabled && total > 0) {
                    dexMatchedStrings = buildDexMatchedStrings(classesToSearch, numThreads);
                }

                final AtomicInteger nextIndex = new AtomicInteger(0);
                final int chunkSize = 64;
                for (int worker = 0; worker < numThreads; worker++) {
                    executor.execute(() -> {
                        while (!isStopped && !Thread.currentThread().isInterrupted()) {
                            int chunkStart = nextIndex.getAndAdd(chunkSize);
                            if (chunkStart >= finalTotal) break;
                            int chunkEnd = Math.min(finalTotal, chunkStart + chunkSize);
                            for (int idx = chunkStart; idx < chunkEnd; idx++) {
                                if (isStopped || Thread.currentThread().isInterrupted()) return;
                                final ClassDef classDef = classesToSearch.get(idx);

                                if (typeIsInteger && !finalIsNumberValid) {
                                    updateProgress(processedCount.incrementAndGet(), finalTotal);
                                    continue;
                                }

                                if (foundCount.get() >= 250000) {
                                    stopSearchWithLimit(activity);
                                    return;
                                }

                                if (foundCount.get() >= 1000 && !hasConfirmedLargeSearch) {
                                    synchronized (SearchTask.this) {
                                        if (!hasConfirmedLargeSearch) {
                                            if (!warningShown) {
                                                warningShown = true;
                                                mainHandler.post(SearchTask.this::showWarningDialog);
                                            }
                                            while (warningShown && !isStopped) {
                                                try {
                                                    SearchTask.this.wait();
                                                } catch (InterruptedException e) {
                                                    isStopped = true;
                                                }
                                            }
                                        }
                                    }
                                }
                                if (isStopped) return;

                                String fullType = classDef.getType();
                                String className = fullType.substring(1, fullType.length() - 1);

                                String[] excludes = excludeArray;
                                if (excludes.length > 0) {
                                    boolean excluded = false;
                                    for (String excludePath : excludes) {
                                        if (className.startsWith(excludePath)) {
                                            excluded = true;
                                            break;
                                        }
                                    }
                                    if (excluded) {
                                        updateProgress(processedCount.incrementAndGet(), finalTotal);
                                        continue;
                                    }
                                }

                                if (scopeClasses == null && !filterPath.isEmpty()) {
                                    boolean inPath;
                                    if (searchSubfolders) {
                                        inPath = className.startsWith(filterPath);
                                    } else {
                                        String parentPath = className.contains("/") ? className.substring(0, className.lastIndexOf('/')) : "";
                                        inPath = parentPath.equals(filterPath);
                                    }
                                    if (!inPath) {
                                        updateProgress(processedCount.incrementAndGet(), finalTotal);
                                        continue;
                                    }
                                }

                                if (typeIsClassName) {
                                    String clsNamePart = className.contains("/") ? className.substring(className.lastIndexOf('/') + 1) : className;
                                    boolean matchCls = false;
                                    if (queryHasDotOrSlash) {
                                        if (checkMatch(className) || checkMatch(className.replace('/', '.')))
                                            matchCls = true;
                                    } else {
                                        if (checkMatch(clsNamePart)) matchCls = true;
                                    }
                                    if (matchCls) {
                                        if (foundCount.incrementAndGet() >= 250000) {
                                            stopSearchWithLimit(activity);
                                            return;
                                        }
                                        results.add(new TreeNode(clsNamePart, className, 0, false));
                                    }
                                    updateProgress(processedCount.incrementAndGet(), finalTotal);
                                    continue;
                                }

                                List<TreeNode> snippets = new ArrayList<>();
                                boolean match = false;
                                String smali = null;

                                switch (type) {
                                    case "Smali":
                                        try {
                                            String openContent = openEditorsContent.get(className);
                                            String pendingSmali = (openContent == null && editorActivity.classTree != null)
                                                    ? editorActivity.classTree.getPendingSmaliMap().get(className) : null;

                                            if (openContent != null) {
                                                smali = openContent;
                                            } else if (pendingSmali != null) {
                                                String dexFileName = editorActivity.classTree.findDexFileNameForClass(classDef);
                                                smali = "# " + dexFileName + "\n\n" + SmaliHelper.stripSmaliHeader(pendingSmali);
                                            } else {
                                                if (poolPrefilterEnabled && classDef instanceof DexBackedClassDef) {
                                                    DexBackedDexFile dex = ((DexBackedClassDef) classDef).dexFile;
                                                    if (dexMatchedStrings.containsKey(dex)) {
                                                        Set<String> matched = dexMatchedStrings.get(dex);
                                                        if (matched != null && matched != SKIP_REF_FILTER
                                                                && (matched.isEmpty() || !classReferencesAnyString(classDef, matched))) {
                                                            updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                            continue;
                                                        }
                                                    } else if (!checkDexPool(dex, query, matchCase)) {
                                                        updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                        continue;
                                                    }
                                                }
                                                String rawSmali = SharedSmaliUtils.disassembleClassRaw(classDef);
                                                if (!isRegex && !queryHasNewline && !hasWhitespace(query) && !queryCouldMatchHeader && !checkMatch(rawSmali)) {
                                                    updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                    continue;
                                                }
                                                smali = generateSmaliUnpooled(classDef, rawSmali);
                                            }

                                            if (!isRegex && !queryHasNewline) {
                                                if (!checkMatch(smali)) {
                                                    updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                    continue;
                                                }
                                            }

                                            if (isRegex || queryHasNewline) {
                                                Pattern pattern = isRegex ? compiledPattern : Pattern.compile(Pattern.quote(query), matchCase ? 0 : Pattern.CASE_INSENSITIVE);
                                                Matcher matcher = RegexGuard.boundedMatcher(pattern, smali);
                                                int lastLineStart = 0;
                                                int lineIdx = 0;
                                                while (true) {
                                                    if (isStopped || Thread.currentThread().isInterrupted()) return;
                                                    boolean found;
                                                    try {
                                                        found = matcher.find();
                                                    } catch (StackOverflowError | OutOfMemoryError e) {
                                                        stopSearchWithLimit(activity);
                                                        return;
                                                    }
                                                    if (!found) break;
                                                    if (foundCount.incrementAndGet() >= 250000) {
                                                        stopSearchWithLimit(activity);
                                                        return;
                                                    }
                                                    int startPos = matcher.start();
                                                    int lineStart = smali.lastIndexOf('\n', startPos) + 1;
                                                    int lineEnd = smali.indexOf('\n', startPos);
                                                    if (lineEnd == -1) lineEnd = smali.length();
                                                    if (lineStart != lastLineStart) {
                                                        lineIdx += countNewlines(smali, lastLineStart, lineStart);
                                                        lastLineStart = lineStart;
                                                    }
                                                    String lineText = smali.substring(lineStart, lineEnd);
                                                    TreeNode snippet = new TreeNode(lineText.trim(), className, 0, false);
                                                    snippet.setSnippet(true);
                                                    snippet.setLineNumber(lineIdx);
                                                    snippets.add(snippet);
                                                    match = true;
                                                }
                                            } else {
                                                int start = 0, lineIdx = 0, end;
                                                while ((end = smali.indexOf('\n', start)) != -1) {
                                                    if (checkMatchInRange(smali, start, end)) {
                                                        if (foundCount.incrementAndGet() >= 250000) {
                                                            stopSearchWithLimit(activity);
                                                            return;
                                                        }
                                                        String lineText = smali.substring(start, end);
                                                        TreeNode snippet = new TreeNode(lineText.trim(), className, 0, false);
                                                        snippet.setSnippet(true);
                                                        snippet.setLineNumber(lineIdx);
                                                        snippets.add(snippet);
                                                        match = true;
                                                    }
                                                    start = end + 1;
                                                    lineIdx++;
                                                }
                                                if (start < smali.length() && checkMatchInRange(smali, start, smali.length())) {
                                                    if (foundCount.incrementAndGet() >= 250000) {
                                                        stopSearchWithLimit(activity);
                                                        return;
                                                    }
                                                    String lineText = smali.substring(start);
                                                    TreeNode snippet = new TreeNode(lineText.trim(), className, 0, false);
                                                    snippet.setSnippet(true);
                                                    snippet.setLineNumber(lineIdx);
                                                    snippets.add(snippet);
                                                    match = true;
                                                }
                                            }
                                        } catch (Exception ignored) {
                                        }
                                        break;
                                    case "Field name":
                                        for (Field field : classDef.getFields()) {
                                            if (checkMatch(field.getName())) {
                                                if (foundCount.incrementAndGet() >= 250000) { stopSearchWithLimit(activity); return; }
                                                if (smali == null) smali = generateSmaliSafe(classDef);
                                                String snippetText = ".field " + AccessFlags.formatAccessFlagsForField(field.getAccessFlags()) + " " + field.getName() + ":" + field.getType();
                                                int lineIdx = SmaliSearchText.declarationLine(smali, ".field", field.getName() + ":" + field.getType());
                                                TreeNode snippet = new TreeNode(snippetText, className, 0, false);
                                                snippet.setSnippet(true);
                                                snippet.setLineNumber(lineIdx != -1 ? lineIdx : 0);
                                                preHighlightSnippet(snippet, highlightQuery);
                                                snippets.add(snippet);
                                                match = true;
                                            }
                                        }
                                        break;
                                    case "Method name":
                                        for (Method method : classDef.getMethods()) {
                                            if (checkMatch(method.getName())) {
                                                if (foundCount.incrementAndGet() >= 250000) { stopSearchWithLimit(activity); return; }
                                                if (smali == null) smali = generateSmaliSafe(classDef);
                                                StringBuilder desc = new StringBuilder("(");
                                                for (MethodParameter param : method.getParameters()) desc.append(param.getType());
                                                desc.append(")").append(method.getReturnType());
                                                String snippetText = ".method " + AccessFlags.formatAccessFlagsForMethod(method.getAccessFlags()) + " " + method.getName() + desc;
                                                int lineIdx = SmaliSearchText.declarationLine(smali, ".method", method.getName() + desc);
                                                TreeNode snippet = new TreeNode(snippetText, className, 0, false);
                                                snippet.setSnippet(true);
                                                snippet.setLineNumber(lineIdx != -1 ? lineIdx : 0);
                                                preHighlightSnippet(snippet, highlightQuery);
                                                snippets.add(snippet);
                                                match = true;
                                            }
                                        }
                                        break;
                                    case "String":
                                        String openContentStr = openEditorsContent.get(className);
                                        boolean hasPendingStr = editorActivity.classTree.getPendingSmaliMap().containsKey(className);
                                        if (openContentStr != null || hasPendingStr || hasMatchingString(classDef)) {
                                            smali = openContentStr != null ? openContentStr : generateSmaliSafe(classDef);
                                            for (SmaliSearchText.Literal literal : SmaliSearchText.literals(smali)) {
                                                if (isStopped || Thread.currentThread().isInterrupted()) return;
                                                if (!checkMatch(literal.value())) continue;
                                                if (foundCount.incrementAndGet() >= 250000) { stopSearchWithLimit(activity); return; }
                                                TreeNode snippet = new TreeNode(literal.source(), className, 0, false);
                                                snippet.setSnippet(true);
                                                snippet.setLineNumber(literal.line());
                                                if (literal.enclosingMethod() != null) {
                                                    snippet.setEnclosingMethod(literal.enclosingMethod());
                                                    snippet.setMethodLineNumber(literal.methodStartLine());
                                                    snippet.setSubtitle(literal.enclosingMethod() + " · Line " + (literal.line() + 1));
                                                } else {
                                                    snippet.setSubtitle("Line " + (literal.line() + 1));
                                                }
                                                preHighlightSnippet(snippet, highlightQuery);
                                                snippets.add(snippet);
                                                match = true;
                                            }
                                        }
                                        break;
                                    case "Integer":
                                        boolean hasMatched = false;
                                        for (Method method : classDef.getMethods()) {
                                            MethodImplementation impl = method.getImplementation();
                                            if (impl != null) {
                                                for (Instruction inst : impl.getInstructions()) {
                                                    if (inst instanceof NarrowLiteralInstruction) {
                                                        if (((NarrowLiteralInstruction) inst).getNarrowLiteral() == (int) finalTargetValue) { hasMatched = true; break; }
                                                    } else if (inst instanceof WideLiteralInstruction) {
                                                        if (((WideLiteralInstruction) inst).getWideLiteral() == finalTargetValue) { hasMatched = true; break; }
                                                    }
                                                }
                                            }
                                            if (hasMatched) break;
                                        }
                                        if (!hasMatched) {
                                            for (Field field : classDef.getFields()) {
                                                EncodedValue initialValue = field.getInitialValue();
                                                if (initialValue instanceof IntEncodedValue) {
                                                    if (((IntEncodedValue) initialValue).getValue() == (int) finalTargetValue) { hasMatched = true; break; }
                                                } else if (initialValue instanceof LongEncodedValue) {
                                                    if (((LongEncodedValue) initialValue).getValue() == finalTargetValue) { hasMatched = true; break; }
                                                }
                                            }
                                        }

                                        if (hasMatched) {
                                            try {
                                                smali = generateSmali(classDef);
                                                String[] lines = smali.split("\n");
                                                String pattern = highlightQuery;
                                                for (int i = 0; i < lines.length; i++) {
                                                    String line = lines[i];
                                                    if (line.toLowerCase().contains(pattern)) {
                                                        int idxLine = line.toLowerCase().indexOf(pattern);
                                                        char next = (idxLine + pattern.length() < line.length()) ? line.charAt(idxLine + pattern.length()) : ' ';
                                                        if (Character.isLetterOrDigit(next))
                                                            continue;
                                                        if (foundCount.incrementAndGet() >= 250000) {
                                                            stopSearchWithLimit(activity);
                                                            return;
                                                        }
                                                        TreeNode snippet = new TreeNode(line.trim(), className, 0, false);
                                                        snippet.setSnippet(true);
                                                        snippet.setLineNumber(i);
                                                        preHighlightSnippet(snippet, highlightQuery);
                                                        snippets.add(snippet);
                                                        match = true;
                                                    }
                                                }
                                            } catch (Exception ignored) {
                                            }
                                        }
                                        break;
                                }

                                if (match) {
                                    TreeNode classNode = new TreeNode(className.substring(className.lastIndexOf('/') + 1), className, 0, false);
                                    if (!snippets.isEmpty()) {
                                        classNode.setChildren(snippets);
                                        classNode.setExpanded(true);
                                    }
                                    results.add(classNode);
                                }
                                updateProgress(processedCount.incrementAndGet(), finalTotal);
                            }
                        }
                    });
                }

                executor.shutdown();
                try {
                    executor.awaitTermination(1, TimeUnit.HOURS);
                } catch (InterruptedException ignored) {
                }

                if (isFinalized.compareAndSet(false, true)) {
                    finalizeResults(results);
                }
            };
            java.util.concurrent.Future<?> future = AppExecutors.io().submit(searchWorker);
            progressDialog.bindFuture(future);
        }

        private void finalizeResults(List<TreeNode> results) {
            List<TreeNode> tree;
            if (results.isEmpty()) {
                tree = new ArrayList<>();
            } else {
                List<TreeNode> snapshot;
                synchronized (results) {
                    snapshot = new ArrayList<>(results);
                }
                
                snapshot.sort(Comparator.comparing(TreeNode::getFullName));

                tree = buildSearchTreeStructure(snapshot);
                tree.sort((n1, n2) -> {
                    if (n1.isDirectory() != n2.isDirectory()) return n1.isDirectory() ? -1 : 1;
                    return n1.getName().compareTo(n2.getName());
                });
            }

            mainHandler.post(() -> onPostExecute(tree));
        }

        private void stopSearchWithLimit(final DexEditorActivity activity) {
            if (!isStopped) {
                isStopped = true;
                ExecutorService ex = executor;
                if (ex != null) ex.shutdownNow();
                if (progressDialog != null) {
                    progressDialog.onFinished();
                    progressDialog.dismiss();
                }
                mainHandler.post(() ->
                        MpFeedback.show(activity, activity.getString(R.string.search_exceed), null));
            }
        }

        private void updateProgress(int processed, int total) {
            long now = System.currentTimeMillis();
            long last = lastProgressUpdateTime.get();
            // The final update (processed == total) is always delivered so the dialog reaches 100%.
            boolean isFinalUpdate = processed >= total;
            if (!isFinalUpdate) {
                // Rate limit: at most one UI post per interval, and only one worker wins the window.
                // Previously `isStopped` forced a post for every remaining class, flooding the main thread.
                if (now - last <= PROGRESS_UPDATE_INTERVAL_MS) return;
                if (!lastProgressUpdateTime.compareAndSet(last, now)) return;
            } else {
                lastProgressUpdateTime.set(now);
            }
            if (progressDialog != null) {
                progressDialog.setProgress(processed, total);
                progressDialog.setText("Found: " + foundCount.get());
            }
        }

        private boolean checkMatchInRange(String text, int start, int end) {
            if (isRegex) return compiledPattern != null && RegexGuard.boundedMatcher(compiledPattern, text.subSequence(start, end)).find();
            boolean ignoreCase = !matchCase;
            int len = query.length();
            int lastStart = end - len;
            if (lastStart < start) return false; // range shorter than the query: no match possible
            if (exactlyMatch) return (lastStart == start) && text.regionMatches(ignoreCase, start, query, 0, len);
            if (!ignoreCase) {
                // Fast path: String.indexOf is intrinsified, regionMatches(ignoreCase) is not.
                int at = text.indexOf(query, start);
                return at >= 0 && at <= lastStart;
            }
            for (int i = start; i <= lastStart; i++)
                if (text.regionMatches(ignoreCase, i, query, 0, len)) return true;
            return false;
        }

        private boolean checkMatch(String text) {
            if (isRegex) {
                if (compiledPattern == null) return false;
                try {
                    return RegexGuard.boundedMatcher(compiledPattern, text).find();
                } catch (StackOverflowError | OutOfMemoryError e) {
                    return false;
                }
            }
            if (matchCase) return exactlyMatch ? text.equals(query) : text.contains(query);
            return exactlyMatch ? text.equalsIgnoreCase(query) : containsIgnoreCase(text, query);
        }

        private boolean hasMatchingString(ClassDef def) {
            if (matchingAnnotations(def.getAnnotations())) return true;
            for (Field field : def.getFields()) {
                if (matchingValue(field.getInitialValue()) || matchingAnnotations(field.getAnnotations())) return true;
            }
            for (Method method : def.getMethods()) {
                if (matchingAnnotations(method.getAnnotations())) return true;
                for (MethodParameter parameter : method.getParameters())
                    if (matchingAnnotations(parameter.getAnnotations())) return true;
                MethodImplementation implementation = method.getImplementation();
                if (implementation == null) continue;
                for (Instruction instruction : implementation.getInstructions()) {
                    if (instruction instanceof ReferenceInstruction reference
                            && reference.getReference() instanceof StringReference string
                            && checkMatch(string.getString())) return true;
                }
            }
            return false;
        }

        private boolean matchingAnnotations(Set<? extends Annotation> annotations) {
            for (Annotation annotation : annotations)
                for (AnnotationElement element : annotation.getElements())
                    if (matchingValue(element.getValue())) return true;
            return false;
        }

        private boolean matchingValue(EncodedValue value) {
            if (value instanceof StringEncodedValue string) return checkMatch(string.getValue());
            if (value instanceof ArrayEncodedValue array) {
                for (EncodedValue child : array.getValue()) if (matchingValue(child)) return true;
            } else if (value instanceof AnnotationEncodedValue annotation) {
                for (AnnotationElement element : annotation.getElements())
                    if (matchingValue(element.getValue())) return true;
            }
            return false;
        }

        private static final String SMALI_SYNTAX_CORPUS = buildSmaliSyntaxCorpus();
        private static final Pattern REGISTER_PATTERN = Pattern.compile("^[vp][0-9]+$");
        private static final Pattern NUMERIC_PATTERN = Pattern.compile("^(?:0x)?[0-9a-f]+[lsdft]?$");

        private static String buildSmaliSyntaxCorpus() {
            StringBuilder sb = new StringBuilder(4096);
            for (Opcode op : Opcode.values()) {
                if (op.name != null) {
                    sb.append(op.name.toLowerCase(java.util.Locale.ROOT)).append('\n');
                }
            }
            String[] tokens = {
                    ".class", ".super", ".implements", ".source", ".field", ".end field",
                    ".method", ".end method", ".registers", ".locals", ".param", ".end param",
                    ".prologue", ".epilogue", ".line", ".local", ".end local", ".restart local",
                    ".annotation", ".end annotation", ".subannotation", ".end subannotation",
                    ".array-data", ".end array-data", ".packed-switch", ".end packed-switch",
                    ".sparse-switch", ".end sparse-switch", ".catch", ".catchall", ".enum",
                    "public", "private", "protected", "static", "final", "synchronized",
                    "volatile", "bridge", "transient", "varargs", "native", "interface",
                    "abstract", "strictfp", "synthetic", "annotation", "enum", "constructor",
                    "declared-synchronized",
                    "build", "runtime", "system",
                    "cond_", "goto_", "try_start_", "try_end_", "catch_", "catchall_",
                    "pswitch_", "pswitch_data_", "sswitch_", "sswitch_data_", "array_",
                    "true", "false", "null", "nan", "infinity", "classes", ".dex",
                    "fields", "methods", "annotations"
            };
            for (String token : tokens) {
                sb.append(token).append('\n');
            }
            return sb.toString();
        }

        private static boolean isPotentialSmaliSyntaxToken(String query) {
            if (query == null || query.length() < 3) return true;
            String lower = query.toLowerCase(java.util.Locale.ROOT);
            if (SMALI_SYNTAX_CORPUS.contains(lower)) return true;
            return REGISTER_PATTERN.matcher(lower).matches() || NUMERIC_PATTERN.matcher(lower).matches();
        }

        private Map<DexBackedDexFile, Set<String>> buildDexMatchedStrings(List<ClassDef> classes, int numThreads) {
            if (isStopped) return Collections.emptyMap();
            Set<DexBackedDexFile> uniqueDex = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (ClassDef cd : classes) {
                if (cd instanceof DexBackedClassDef) {
                    uniqueDex.add(((DexBackedClassDef) cd).dexFile);
                }
            }
            if (uniqueDex.isEmpty() || isStopped) return Collections.emptyMap();

            Map<DexBackedDexFile, Set<String>> result = new ConcurrentHashMap<>();
            List<DexBackedDexFile> dexList = new ArrayList<>(uniqueDex);
            if (dexList.size() == 1) {
                DexBackedDexFile dex = dexList.get(0);
                result.put(dex, scanDexMatchedStrings(dex));
                return result;
            }
            ExecutorService pool = AppExecutors.fixedWorkerPool(Math.min(numThreads, dexList.size()));
            for (DexBackedDexFile dex : dexList) {
                pool.execute(() -> result.put(dex, scanDexMatchedStrings(dex)));
            }
            pool.shutdown();
            try {
                pool.awaitTermination(5, TimeUnit.MINUTES);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            return result;
        }

        private Set<String> scanDexMatchedStrings(DexBackedDexFile dex) {
            if (isStopped || !maybeInDexPool(dex, query, matchCase)) {
                return Collections.emptySet();
            }
            List<String> pool = dex.getStringSection();
            int poolSize = pool.size();
            Set<String> matched = new HashSet<>();
            for (int i = 0; i < poolSize; i++) {
                if ((i & 255) == 0 && isStopped) {
                    return Collections.emptySet();
                }
                String s = pool.get(i);
                if (s != null && contains(s, query, matchCase)) {
                    matched.add(s);
                    if (matched.size() * 4 > poolSize) {
                        // Too common in this DEX; skip per-class reference scan and disassemble directly.
                        return SKIP_REF_FILTER;
                    }
                }
            }
            return matched.isEmpty() ? Collections.emptySet() : matched;
        }

        private boolean classReferencesAnyString(ClassDef classDef, Set<String> matched) {
            try {
                if (matched.contains(classDef.getType())) return true;
                String sup = classDef.getSuperclass();
                if (sup != null && matched.contains(sup)) return true;
                String src = classDef.getSourceFile();
                if (src != null && matched.contains(src)) return true;
                for (String iface : classDef.getInterfaces()) {
                    if (matched.contains(iface)) return true;
                }
                if (annotationsContainAny(classDef.getAnnotations(), matched)) return true;

                for (Field field : classDef.getFields()) {
                    if (matched.contains(field.getName()) || matched.contains(field.getType())) return true;
                    if (encodedValueContainsAny(field.getInitialValue(), matched)) return true;
                    if (annotationsContainAny(field.getAnnotations(), matched)) return true;
                }

                for (Method method : classDef.getMethods()) {
                    if (matched.contains(method.getName()) || matched.contains(method.getReturnType())) return true;
                    for (MethodParameter param : method.getParameters()) {
                        if (matched.contains(param.getType())) return true;
                        String pName = param.getName();
                        if (pName != null && matched.contains(pName)) return true;
                        if (annotationsContainAny(param.getAnnotations(), matched)) return true;
                    }
                    if (annotationsContainAny(method.getAnnotations(), matched)) return true;
                    MethodImplementation impl = method.getImplementation();
                    if (impl != null) {
                        for (Instruction inst : impl.getInstructions()) {
                            if (inst instanceof ReferenceInstruction refInst) {
                                if (referenceContainsAny(refInst.getReference(), matched)) return true;
                            }
                            if (inst instanceof DualReferenceInstruction dual) {
                                if (referenceContainsAny(dual.getReference2(), matched)) return true;
                            }
                        }
                        for (TryBlock<? extends ExceptionHandler> tb : impl.getTryBlocks()) {
                            for (ExceptionHandler eh : tb.getExceptionHandlers()) {
                                String exType = eh.getExceptionType();
                                if (exType != null && matched.contains(exType)) return true;
                            }
                        }
                        for (DebugItem dbg : impl.getDebugItems()) {
                            if (dbg instanceof StartLocal local) {
                                String ln = local.getName();
                                String lt = local.getType();
                                String ls = local.getSignature();
                                if ((ln != null && matched.contains(ln))
                                        || (lt != null && matched.contains(lt))
                                        || (ls != null && matched.contains(ls))) {
                                    return true;
                                }
                            } else if (dbg instanceof SetSourceFile ssf) {
                                String sf = ssf.getSourceFile();
                                if (sf != null && matched.contains(sf)) return true;
                            }
                        }
                    }
                }
                return false;
            } catch (Exception ignored) {
                return true;
            }
        }

        private static boolean annotationsContainAny(Set<? extends Annotation> annotations, Set<String> matched) {
            if (annotations == null) return false;
            for (Annotation a : annotations) {
                if (matched.contains(a.getType())) return true;
                for (AnnotationElement e : a.getElements()) {
                    if (matched.contains(e.getName())) return true;
                    if (encodedValueContainsAny(e.getValue(), matched)) return true;
                }
            }
            return false;
        }

        private static boolean encodedValueContainsAny(EncodedValue v, Set<String> matched) {
            if (v == null) return false;
            if (v instanceof StringEncodedValue sv) return matched.contains(sv.getValue());
            if (v instanceof TypeEncodedValue tv) return matched.contains(tv.getValue());
            if (v instanceof FieldEncodedValue fv) return referenceContainsAny(fv.getValue(), matched);
            if (v instanceof EnumEncodedValue ev) return referenceContainsAny(ev.getValue(), matched);
            if (v instanceof MethodEncodedValue mv) return referenceContainsAny(mv.getValue(), matched);
            if (v instanceof MethodTypeEncodedValue mtv) return referenceContainsAny(mtv.getValue(), matched);
            if (v instanceof MethodHandleEncodedValue) return true;
            if (v instanceof AnnotationEncodedValue av) {
                if (matched.contains(av.getType())) return true;
                for (AnnotationElement e : av.getElements()) {
                    if (matched.contains(e.getName())) return true;
                    if (encodedValueContainsAny(e.getValue(), matched)) return true;
                }
                return false;
            }
            if (v instanceof ArrayEncodedValue arr) {
                for (EncodedValue sub : arr.getValue()) {
                    if (encodedValueContainsAny(sub, matched)) return true;
                }
                return false;
            }
            return false;
        }

        private static boolean referenceContainsAny(Reference ref, Set<String> matched) {
            if (ref == null) return false;
            if (ref instanceof StringReference sr) return matched.contains(sr.getString());
            if (ref instanceof TypeReference tr) return matched.contains(tr.getType());
            if (ref instanceof FieldReference fr) {
                return matched.contains(fr.getDefiningClass())
                        || matched.contains(fr.getName())
                        || matched.contains(fr.getType());
            }
            if (ref instanceof MethodReference mr) {
                if (matched.contains(mr.getDefiningClass())
                        || matched.contains(mr.getName())
                        || matched.contains(mr.getReturnType())) {
                    return true;
                }
                for (CharSequence p : mr.getParameterTypes()) {
                    if (matched.contains(p.toString())) return true;
                }
                return false;
            }
            if (ref instanceof MethodProtoReference pr) {
                if (matched.contains(pr.getReturnType())) return true;
                for (CharSequence p : pr.getParameterTypes()) {
                    if (matched.contains(p.toString())) return true;
                }
                return false;
            }
            return ref instanceof CallSiteReference || ref instanceof MethodHandleReference;
        }

        private static boolean hasWhitespace(String s) {
            for (int i = 0; i < s.length(); i++) {
                if (Character.isWhitespace(s.charAt(i))) return true;
            }
            return false;
        }

        private String generateSmaliUnpooled(ClassDef classDef, String rawSmali) {
            String body = SmaliIndentFormatter.format(rawSmali);
            String dexFileName = "unknown.dex";
            if (editorActivity.classTree != null) {
                dexFileName = editorActivity.classTree.findDexFileNameForClass(classDef);
            }
            return "# " + dexFileName + "\n\n" + body;
        }

        private boolean isCommonSmaliWord(String query) {
            if (query.contains(" ") || query.contains(",") || query.contains("{")) return true;
            String lower = query.toLowerCase();
            if (smaliKeywords.contains(lower)) return true;
            // Literals or register ranges
            char first = query.charAt(0);
            return !Character.isLetter(first) && first != 'L';
        }

        /**
         * The pool pre-filter can only skip a class when the whole query provably occurs
         * inside the dex string pool. The generated smali text also contains characters
         * produced by the writer that never live in the pool, so a query carrying one of
         * them may span a pool string and a generated token (e.g. {@code renameTo(} joins
         * the pooled method name with the generated parameter list). Such queries must be
         * matched against the smali text itself instead of being skipped.
         */
        private static final String NON_POOL_CONTEXT_CHARS = "(){}<>-,. \t\r\n\"'|:\\#";

        private static boolean containsNonPoolContextChar(String query) {
            final int n = query.length();
            for (int i = 0; i < n; i++)
                if (NON_POOL_CONTEXT_CHARS.indexOf(query.charAt(i)) >= 0) return true;
            return false;
        }

        private boolean checkDexPool(DexBackedDexFile dex, String query, boolean matchCase) {
            ConcurrentHashMap<String, Boolean> matchCache;
            synchronized (POOL_MATCH_CACHE_LOCK) {
                matchCache = POOL_MATCH_CACHE.computeIfAbsent(dex, k -> new ConcurrentHashMap<>());
            }
            String key = matchCase + "\u0000" + query;
            Boolean cached = matchCache.get(key);
            if (cached != null) return cached;

            // Step 1 (cheap): fingerprint the dex string pool once and test |query| bits.
            // A clear bit means the query provably cannot occur inside the pool text, so the
            // class can be skipped without ever materialising or scanning the pool blob.
            boolean found = maybeInDexPool(dex, query, matchCase);

            // Step 2 (exact): only when the filter says "maybe" do we build the concatenated
            // pool text (lazily, once per dex) and verify exactly.
            if (found) {
                char[] text; synchronized (POOL_MATCH_CACHE_LOCK) { text = POOL_TEXT_CACHE.get(dex); }
                if (text == null) { text = DexPoolFingerprint.buildPoolText(dex); synchronized (POOL_MATCH_CACHE_LOCK) { POOL_TEXT_CACHE.putIfAbsent(dex, text); } }
                found = regionContains(text, query, matchCase);
            }
            if (matchCache.size() >= 512) matchCache.clear();
            matchCache.put(key, found); return found;
        }
        private static boolean maybeInDexPool(DexBackedDexFile dex, String query, boolean matchCase) {
            DexPoolFingerprint fp; synchronized (POOL_MATCH_CACHE_LOCK) { fp = POOL_FILTER_CACHE.get(dex); }
            if (fp == null) { fp = new DexPoolFingerprint(dex); synchronized (POOL_MATCH_CACHE_LOCK) { POOL_FILTER_CACHE.putIfAbsent(dex, fp); } }
            return fp.maybeContains(query, matchCase);
        }

        /**
         * A compact, conservative fingerprint of a DEX string pool.
         * <p>
         * For every string in the pool it records the adjacent character pairs (bigrams) that occur
         * inside it. A query can only be a substring of the concatenated pool text if all of its
         * bigrams occur inside some pooled string, so a missing bigram proves the query is absent.
         * <p>
         * This may produce false positives (never false negatives); those are resolved by the exact
         * {@link #regionContains(char[], String, boolean)} verification.
         * <p>
         * Memory is O(pool size) bits (~8-32 KB for a typical APK) instead of the multi-megabyte
         * {@code char[]} blob built by the old implementation, and building it is a single linear
         * pass over the pool with no intermediate StringBuilder/String/char[] copies.
         * <p>
         * Case-insensitivity is handled safely by storing, for each bigram, the hash of its
         * lowercased and uppercased forms as well, and accepting a query bigram if any of those
         * forms is present. That is a superset of every comparison
         * {@link #regionMatchesAt(char[], int, String, boolean)} can accept, so the filter stays
         * conservative. A case-sensitive query only tests the exact form.
         */
        private static final class DexPoolFingerprint {
            private final BitSet bits;
            private final int mask;

            DexPoolFingerprint(DexBackedDexFile dex) {
                List<String> pool = dex.getStringSection();
                int count = pool.size();

                // Size the filter so even a string-heavy dex keeps a low collision rate,
                // but never exceed 2^21 bits (256 KB) per dex.
                long target = Math.min(1L << 21, Math.max(1L << 16, (long) count * 64L));
                int bitsCount = 1 << 16;
                while (bitsCount < target) bitsCount <<= 1;

                BitSet set = new BitSet(bitsCount);
                int m = bitsCount - 1;

                for (int i = 0; i < count; i++) {
                    String s = pool.get(i);
                    if (s == null) continue;
                    int len = s.length();
                    for (int j = 0; j + 1 < len; j++) {
                        char a = s.charAt(j), b = s.charAt(j + 1);
                        set.set(hashPair(a, b) & m);
                        char la = Character.toLowerCase(a), lb = Character.toLowerCase(b);
                        if (la != a || lb != b) set.set(hashPair(la, lb) & m);
                        char ua = Character.toUpperCase(a), ub = Character.toUpperCase(b);
                        if (ua != a || ub != b) set.set(hashPair(ua, ub) & m);
                    }
                }
                this.bits = set;
                this.mask = m;
            }

            /**
             * @return false only when the query is provably absent from this dex's string pool.
             */
            boolean maybeContains(String query, boolean matchCase) {
                int len = query.length();
                if (len < 2) return true; // a single char carries no bigram information
                // A query containing '\n' can match across the '\n' separators of the concatenated
                // pool text, which the per-string fingerprint cannot see. Fall back to the exact
                // scan for those (they were also exact-scanned before, so behaviour is unchanged).
                if (query.indexOf('\n') >= 0) return true;
                for (int j = 0; j + 1 < len; j++) {
                    char a = query.charAt(j), b = query.charAt(j + 1);
                    if (bits.get(hashPair(a, b) & mask)) continue;
                    if (matchCase) return false;
                    if (bits.get(hashPair(Character.toLowerCase(a), Character.toLowerCase(b)) & mask)) continue;
                    if (bits.get(hashPair(Character.toUpperCase(a), Character.toUpperCase(b)) & mask)) continue;
                    return false;
                }
                return true;
            }

            /** FNV-1a over a character pair, with a final avalanche mix for bit distribution. */
            private static int hashPair(char a, char b) {
                int h = 0x811C9DC5;
                h = (h ^ a) * 0x01000193;
                h = (h ^ b) * 0x01000193;
                return h ^ (h >>> 15);
            }

            /** Original pool-text builder, now only reached on the exact-verification path. */
            static char[] buildPoolText(DexBackedDexFile dex) {
                List<String> pool = dex.getStringSection();
                int count = pool.size();
                StringBuilder sb = new StringBuilder(Math.max(1024, count * 32));
                for (int i = 0; i < count; i++) {
                    String s = pool.get(i);
                    if (s != null) {
                        sb.append(s).append('\n');
                    }
                }
                return sb.toString().toCharArray();
            }
        }

        private static boolean regionContains(char[] text, String query, boolean matchCase) {
            int len = query.length();
            int limit = text.length - len;
            if (limit < 0) return false;
            char first = query.charAt(0);
            char firstLower = Character.toLowerCase(first);
            char firstUpper = Character.toUpperCase(first);
            for (int i = 0; i <= limit; i++) {
                char c = text[i];
                if (c != first && c != firstLower && c != firstUpper) continue;
                if (regionMatchesAt(text, i, query, matchCase)) return true;
            }
            return false;
        }

        private static boolean regionMatchesAt(char[] text, int offset, String query, boolean matchCase) {
            int len = query.length();
            for (int j = 0; j < len; j++) {
                char a = text[offset + j];
                char b = query.charAt(j);
                if (a != b) {
                    if (matchCase) return false;
                    if (Character.toLowerCase(a) != Character.toLowerCase(b) && Character.toUpperCase(a) != Character.toUpperCase(b)) {
                        return false;
                    }
                }
            }
            return true;
        }

        private boolean contains(String text, String query, boolean matchCase) {
            return text != null && (matchCase ? text.contains(query) : containsIgnoreCase(text, query));
        }

        private String generateSmaliOptimized(ClassDef classDef) throws Exception {
            String body = SharedSmaliUtils.disassembleClass(classDef);

            String dexFileName = "unknown.dex";
            if (editorActivity.classTree != null) {
                dexFileName = editorActivity.classTree.findDexFileNameForClass(classDef);
            }
            StringBuilder sb = new StringBuilder(body.length() + 32);
            sb.append("# ").append(dexFileName).append("\n\n").append(body);
            return sb.toString();
        }

        private String generateSmali(ClassDef classDef) throws Exception {
            if (editorActivity.classTree != null) {
                String type = classDef.getType();
                String typeKey = type.substring(1, type.length() - 1);
                // Declaration searches must use the same source the editor
                // displays, including unsaved whitespace and added lines.
                String edited = openEditorsContent.get(typeKey);
                if (edited != null) return edited;
                String pending = editorActivity.classTree.getPendingSmaliMap().get(typeKey);
                if (pending != null) {
                    pending = SmaliHelper.stripSmaliHeader(pending);
                    String dexFileName = editorActivity.classTree.findDexFileNameForClass(classDef);
                    return "# " + dexFileName + "\n\n" + pending;
                }
                return editorActivity.classTree.getSmaliByType(classDef);
            }
            return generateSmaliOptimized(classDef);
        }

        private String generateSmaliSafe(ClassDef classDef) {
            try {
                return generateSmali(classDef);
            } catch (Exception e) {
                return "";
            }
        }

        private static int countNewlines(String text, int from, int to) {
            int count = 0;
            int end = Math.min(to, text.length());
            for (int i = Math.max(0, from); i < end; i++)
                if (text.charAt(i) == '\n') count++;
            return count;
        }

        private void preHighlightSnippet(TreeNode node, String query) {
            if (query == null || query.isEmpty()) return;
            String text = node.getName();
            String lowerText = text.toLowerCase();
            String lowerQuery = query.toLowerCase();
            int firstMatch = lowerText.indexOf(lowerQuery);

            if (firstMatch != -1) {
                // Priority to highlighted part: center it in the snippet
                int contextBefore = 40;
                int contextAfter = 60;
                int startLimit = Math.max(0, firstMatch - contextBefore);
                int endLimit = Math.min(text.length(), firstMatch + query.length() + contextAfter);

                String prefix = (startLimit > 0) ? "..." : "";
                String suffix = (endLimit < text.length()) ? "..." : "";
                String displayText = prefix + text.substring(startLimit, endLimit).replace("\n", " ").replace("\r", " ") + suffix;
                
                SpannableString spannable = new SpannableString(displayText);
                String lowerDisplay = displayText.toLowerCase();
                int s = 0;
                while ((s = lowerDisplay.indexOf(lowerQuery, s)) != -1) {
                    spannable.setSpan(new BackgroundColorSpan(0xFFB3E5FC), s, s + query.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                    s += query.length();
                }
                node.setCachedSpannedName(spannable);
            } else {
                String cleanText = text.replace("\n", " ").replace("\r", " ");
                node.setCachedSpannedName(cleanText);
            }
        }

        private boolean containsIgnoreCase(String str, String searchStr) {
            if (str == null || searchStr == null) return false;
            final int length = searchStr.length();
            if (length == 0) return true;
            for (int i = str.length() - length; i >= 0; i--)
                if (str.regionMatches(true, i, searchStr, 0, length)) return true;
            return false;
        }

        private void showWarningDialog() {
            SearchFragment fragment = fragmentRef.get();
            if (fragment == null) return;
            AlertDialog largeSearchDialog = DialogUtil.showHorizontal(BaseDialog.builder(fragment.requireContext())
                    .setTitle(R.string.warning)
                    .setMessage(R.string.kres)
                    .setPositiveButton(R.string.cont, (dialog, which) -> {
                        synchronized (SearchTask.this) {
                            hasConfirmedLargeSearch = true;
                            warningShown = false;
                            SearchTask.this.notifyAll();
                        }
                    })
                    .setNegativeButton(android.R.string.cancel, (dialog, which) -> {
                        isStopped = true;
                        synchronized (SearchTask.this) {
                            warningShown = false;
                            SearchTask.this.notifyAll();
                        }
                    })
                    .setCancelable(false));
            DialogUtil.applyAppFont(largeSearchDialog);
        }

        private void onPostExecute(final List<TreeNode> tree) {
            if (progressDialog != null) {
                progressDialog.onFinished();
                progressDialog.dismiss();
            }
            SearchFragment fragment = fragmentRef.get();
            if (fragment == null) return;
            fragment.currentQuery = query;
            fragment.currentHighlightQuery = highlightQuery;
            final DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
            if (activity != null) {
                activity.searchNodes.clear();
                activity.searchNodes.addAll(tree);
                activity.searchDisplayQuery = query;
                activity.searchHighlightQuery = highlightQuery;
                fragment.updateSearchInfoBar();
                fragment.updateUIState();
                if (fragment.adapter != null) {
                    fragment.adapter.setSearchList(true, highlightQuery);
                    fragment.adapter.refreshVisibleNodes();
                    fragment.adapter.notifyDataSetChanged();
                }
            }
        }

    }

    static List<TreeNode> buildSearchTreeStructure(List<TreeNode> classNodes) {
        Map<String, TreeNode> packageMap = new HashMap<>();
        List<TreeNode> roots = new ArrayList<>();
        for (TreeNode classNode : classNodes) {
            String fullName = classNode.getFullName();
            String pkgName = fullName.contains("/") ? fullName.substring(0, fullName.lastIndexOf('/')) : "";
            if (pkgName.isEmpty()) {
                roots.add(classNode);
            } else {
                TreeNode pkgNode = packageMap.get(pkgName);
                if (pkgNode == null) {
                    pkgNode = new TreeNode(pkgName.replace('/', '.'), pkgName, 0, true);
                    pkgNode.setExpanded(true);
                    packageMap.put(pkgName, pkgNode);
                    roots.add(pkgNode);
                }
                pkgNode.addChild(classNode);
            }
        }
        for (TreeNode root : roots) sortSearchTreeChildren(root);
        return roots;
    }

    static void sortSearchTreeChildren(TreeNode node) {
        if (node.isDirectory()) {
            Collections.sort(node.getChildren(), (n1, n2) -> {
                if (n1.isDirectory() != n2.isDirectory()) return n1.isDirectory() ? -1 : 1;
                return n1.getName().compareTo(n2.getName());
            });
            for (TreeNode child : node.getChildren()) sortSearchTreeChildren(child);
        }
    }
}
