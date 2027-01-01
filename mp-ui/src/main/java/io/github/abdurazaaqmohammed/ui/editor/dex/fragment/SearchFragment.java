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

    static List<TreeNode> buildSearchTreeStructure(List<TreeNode> classNodes) {
        return SearchTreeOps.buildSearchTreeStructure(classNodes);
    }
}
