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
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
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
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.android.tools.smali.dexlib2.iface.Annotation;
import com.android.tools.smali.dexlib2.iface.AnnotationElement;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.ExceptionHandler;
import com.android.tools.smali.dexlib2.iface.Field;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.MethodParameter;
import com.android.tools.smali.dexlib2.iface.TryBlock;
import com.android.tools.smali.dexlib2.iface.debug.DebugItem;
import com.android.tools.smali.dexlib2.iface.debug.SetSourceFile;
import com.android.tools.smali.dexlib2.iface.debug.StartLocal;
import com.android.tools.smali.dexlib2.iface.instruction.DualReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.Instruction;
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction;
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction;
import com.android.tools.smali.dexlib2.iface.reference.CallSiteReference;
import com.android.tools.smali.dexlib2.iface.reference.FieldReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodHandleReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodProtoReference;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.iface.reference.Reference;
import com.android.tools.smali.dexlib2.iface.reference.StringReference;
import com.android.tools.smali.dexlib2.iface.reference.TypeReference;
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EncodedValue;
import com.android.tools.smali.dexlib2.iface.value.EnumEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.FieldEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.IntEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.LongEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodHandleEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.MethodTypeEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue;
import com.android.tools.smali.dexlib2.iface.value.TypeEncodedValue;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedClassDef;
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.CopyUtil;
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
    static final long PROGRESS_UPDATE_INTERVAL_MS = 100;

    private LinearLayout layoutSearchInfo;
    private View btnSearchInResults, btnReplaceInResults, btnClearResults;
    private TextView tvSearchInfo;
    List<TreeNode> searchResults = new ArrayList<>();
    TreeAdapter adapter;
    String currentQuery;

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
        FastScrollerRecyclerView recyclerView = view.findViewById(R.id.search_results_rv);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setHasFixedSize(true);
        recyclerView.setItemViewCacheSize(20);

        View headerView = inflater.inflate(R.layout.search_header, recyclerView, false);
        View btnNewSearch = headerView.findViewById(R.id.btn_new_search); btnSearchInResults = headerView.findViewById(R.id.btn_search_in_results); btnReplaceInResults = headerView.findViewById(R.id.btn_replace_in_results); btnClearResults = headerView.findViewById(R.id.btn_clear_results); layoutSearchInfo = headerView.findViewById(R.id.layout_search_info); tvSearchInfo = headerView.findViewById(R.id.tv_search_results_info);
        ImageView treeOptionsButton = headerView.findViewById(R.id.btn_treeview_options);

        DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity != null) {
            searchResults = activity.searchNodes;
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
            adapter.setSearchList(true, currentQuery);
            recyclerView.setAdapter(new ConcatAdapter(new HeaderViewAdapter(headerView), adapter));
        }

        btnNewSearch.setOnClickListener(v -> checkUnsavedAndShowWarning(() -> showSearchDialog(false)));
        btnSearchInResults.setOnClickListener(v -> showSearchDialog(true)); btnReplaceInResults.setOnClickListener(v -> showReplaceDialog()); btnClearResults.setOnClickListener(v -> clearResults()); treeOptionsButton.setOnClickListener(this::showTreeOptionsMenu);

        updateUIState();
        return view;
    }

    @Override
    public void onResume() {
        super.onResume(); DexEditorActivity activity = (DexEditorActivity) getActivity();
        if (activity != null && activity.pendingSearchPath != null) {
            String path = activity.pendingSearchPath; activity.pendingSearchPath = null; showSearchDialogWithPath(path);
        }
        if (activity != null && activity.pendingStringSearchQuery != null) {
            String q = activity.pendingStringSearchQuery; activity.pendingStringSearchQuery = null; runStringSearch(q);
        }
        if (activity != null && activity.pendingUsageSearch != null) {
            Runnable r = activity.pendingUsageSearch; activity.pendingUsageSearch = null; r.run();
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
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
            DialogUtil.showStyled(BaseDialog.builder(requireContext())
                    .setTitle(R.string.info)
                    .setMessage(R.string.save_code)
                    .setPositiveButton(R.string.save_and_continue, (dialog, which) -> {
                        boolean[] checked = new boolean[modifiedTabs.size()]; Arrays.fill(checked, true);
                        if (activity != null) {
                            activity.saveMultipleTabs(modifiedTabs, checked, onProceed);
                        } else {
                            onProceed.run();
                        }
                    })
                    .setNeutralButton(android.R.string.cancel, null));
        } else {
            onProceed.run();
        }
    }


    void updateUIState() {
        boolean hasResults = !searchResults.isEmpty(), hasQuery = currentQuery != null;
        int visibility = hasResults ? View.VISIBLE : View.GONE; btnSearchInResults.setVisibility(visibility);
        btnReplaceInResults.setVisibility(visibility); btnClearResults.setVisibility(visibility);
        layoutSearchInfo.setVisibility(hasQuery || hasResults ? View.VISIBLE : View.GONE);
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
    void updateSearchInfoBar() {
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
        UiStorePort.Store prefs = UiPortsPrefs.uiStore().open("search_prefs");
        String savedExcludes = prefs.getString("exclude_list", "");

        MaterialAlertDialogBuilder builder = BaseDialog.builder(requireContext());
        Context dialogContext = builder.getContext();
        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 20, 50, 20);

        TextInputLayout etExcludesField = MpFields.outlinedText(dialogContext, null, "com/gms/\nandroidx/", true);
        EditText etExcludes = etExcludesField.getEditText();
        etExcludes.setText(savedExcludes);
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
        DialogUtil.showStyled(builder);
    }

    /**
     * Configures and displays the search configuration dialog.
     * @param searchInResults If true, filters the existing results instead of searching all files.
     */
    private void showSearchDialog(boolean searchInResults) {
        showSearchDialog(searchInResults, null);
    }

    private void showSearchDialog(boolean searchInResults, String initialPath) {
        SearchFragmentDialogHelper.showSearchDialog(this, searchInResults, initialPath);
    }

    @SuppressLint("SetTextI18n")
    private void showReplaceDialog() {
        SearchFragmentDialogHelper.showReplaceDialog(this);
    }


    private final SearchUsageEntries searchUsageEntries = new SearchUsageEntries(this);

    public void runStringSearch(String query) { searchUsageEntries.runStringSearch(query); }

    /**
     * SearchTask: A multithreaded task that scans the DEX files for the given query.
     * ENHANCED FOR ULTRA SPEED (MT Manager Style):
     * 1. DEX Pool Filtering: Skips classes instantly if query isn't in the DEX string pool.
     * 2. Object Reuse: Uses ThreadLocal for BaksmaliOptions and String buffers.
     * 3. Efficient Matching: Case-insensitive search without new string allocations.
     */
    static class SearchTask {
        private DexEditorActivity editorActivity;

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
                String savedExcludes = UiPortsPrefs.uiStore().open("search_prefs").getString("exclude_list", "");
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
                    && !SmaliSyntaxCorpus.isPotentialSmaliSyntaxToken(query)
                    && !isCommonSmaliWord(query)
                    && !SmaliSyntaxCorpus.containsNonPoolContextChar(query);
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
                    synchronized (DexPoolPrefilter.POOL_MATCH_CACHE_LOCK) { DexPoolPrefilter.POOL_TEXT_CACHE.keySet().retainAll(live); DexPoolPrefilter.POOL_FILTER_CACHE.keySet().retainAll(live); DexPoolPrefilter.POOL_MATCH_CACHE.keySet().retainAll(live); }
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
                                                        if (matched != null && matched != DexPoolPrefilter.SKIP_REF_FILTER
                                                                && (matched.isEmpty() || !DexReferenceScan.classReferencesAnyString(classDef, matched))) {
                                                            updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                            continue;
                                                        }
                                                    } else if (!DexPoolPrefilter.checkDexPool(dex, query, matchCase)) {
                                                        updateProgress(processedCount.incrementAndGet(), finalTotal);
                                                        continue;
                                                    }
                                                }
                                                String rawSmali = SharedSmaliUtils.disassembleClassRaw(classDef);
                                                if (!isRegex && !queryHasNewline && !SmaliSyntaxCorpus.hasWhitespace(query) && !queryCouldMatchHeader && !checkMatch(rawSmali)) {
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
            if (isStopped || !DexPoolPrefilter.maybeInDexPool(dex, query, matchCase)) {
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
                        return DexPoolPrefilter.SKIP_REF_FILTER;
                    }
                }
            }
            return matched.isEmpty() ? Collections.emptySet() : matched;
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
            int count = 0; int end = Math.min(to, text.length());
            for (int i = Math.max(0, from); i < end; i++)
                if (text.charAt(i) == '\n') count++;
            return count;
        }

        private void preHighlightSnippet(TreeNode node, String query) {
            if (query == null || query.isEmpty()) return; String text = node.getName(); String lowerText = text.toLowerCase(); String lowerQuery = query.toLowerCase(); int firstMatch = lowerText.indexOf(lowerQuery);

            if (firstMatch != -1) {
                // Priority to highlighted part: center it in the snippet
                int contextBefore = 40, contextAfter = 60;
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
            DialogUtil.showStyled(BaseDialog.builder(fragment.requireContext())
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
        }

        private void onPostExecute(final List<TreeNode> tree) {
            if (progressDialog != null) {
                progressDialog.onFinished(); progressDialog.dismiss();
            }
            SearchFragment fragment = fragmentRef.get(); if (fragment == null) return; fragment.currentQuery = query; final DexEditorActivity activity = (DexEditorActivity) fragment.getActivity();
            if (activity != null) {
                activity.searchNodes.clear(); activity.searchNodes.addAll(tree); fragment.updateSearchInfoBar(); fragment.updateUIState();
                if (fragment.adapter != null) {
                    fragment.adapter.setSearchList(true, highlightQuery); fragment.adapter.refreshVisibleNodes(); fragment.adapter.notifyDataSetChanged();
                }
            }
        }

    }

    static List<TreeNode> buildSearchTreeStructure(List<TreeNode> classNodes) {
        Map<String, TreeNode> packageMap = new HashMap<>(); List<TreeNode> roots = new ArrayList<>();
        for (TreeNode classNode : classNodes) {
            String fullName = classNode.getFullName();
            String pkgName = fullName.contains("/") ? fullName.substring(0, fullName.lastIndexOf('/')) : "";
            if (pkgName.isEmpty()) {
                roots.add(classNode);
            } else {
                TreeNode pkgNode = packageMap.get(pkgName);
                if (pkgNode == null) {
                    pkgNode = new TreeNode(pkgName.replace('/', '.'), pkgName, 0, true); pkgNode.setExpanded(true); packageMap.put(pkgName, pkgNode); roots.add(pkgNode);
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
