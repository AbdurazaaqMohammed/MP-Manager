package io.github.abdurazaaqmohammed.ui.editor.dex.fragment;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.components.MpFields;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.PatternSyntaxException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.app.UiPortsFiles;
import io.github.abdurazaaqmohammed.app.UiPortsPrefs;
import io.github.abdurazaaqmohammed.domain.editor.SearchHistoryStore;
import io.github.abdurazaaqmohammed.domain.prefs.UiStorePort;
import io.github.abdurazaaqmohammed.ui.common.util.KeyboardUtil;
import io.github.abdurazaaqmohammed.ui.common.util.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment.ReplaceTask;
import io.github.abdurazaaqmohammed.ui.editor.dex.fragment.SearchFragment.SearchTask;
import io.github.abdurazaaqmohammed.ui.editor.dex.utils.RegexGuard;

/**
 * SearchFragmentDialogHelper: Holds the search and replace configuration
 * dialogs of {@link SearchFragment}. Extracted to shrink SearchFragment.
 * The methods run on the host fragment. They mutate the host fields
 * directly so behavior stays identical to the inlined code.
 */
class SearchFragmentDialogHelper {

    private SearchFragmentDialogHelper() {}

    static void showSearchDialog(SearchFragment host, boolean searchInResults, String initialPath) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.requireContext());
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

        UiStorePort.Store prefs = UiPortsPrefs.uiStore().open("search_prefs");
        // Options persist across sessions (search_prefs), not just this fragment.
        host.lastUseExcludeList = prefs.getBoolean("use_exclude_list", false);
        host.lastIsRegex = prefs.getBoolean("is_regex", false);
        host.lastMatchCase = prefs.getBoolean("match_case", host.lastMatchCase);
        host.lastExactlyMatch = prefs.getBoolean("exactly_match", host.lastExactlyMatch);
        host.lastIsHex = prefs.getBoolean("is_hex", host.lastIsHex);
        host.lastSearchSubfolders = prefs.getBoolean("search_subfolders", host.lastSearchSubfolders);
        String savedType = prefs.getString("search_type", null);
        if (savedType != null) host.lastSearchType = savedType;
        String savedPath = prefs.getString("search_path", null);
        if (savedPath != null && !savedPath.isEmpty()) host.lastSearchPath = savedPath;

        if (host.lastSearchQuery == null || host.lastSearchQuery.isEmpty())
            host.lastSearchQuery = UiPortsFiles.searchHistoryStore().lastQuery(SearchHistoryStore.KEY_DEX);
        etFind.setText(host.lastSearchQuery);
        if (searchInResults) {
            etPath.setText("");
            etPath.setHint("<Current search results>");
            etPath.setEnabled(false);
            tvExcludeList.setEnabled(false);
            cbUseExcludeList.setEnabled(false);
            cbSearchSubfolders.setVisibility(View.GONE);
        } else {
            etPath.setText(initialPath != null ? initialPath : host.lastSearchPath);
            etPath.setEnabled(true);
            tvExcludeList.setEnabled(true);
            cbUseExcludeList.setEnabled(true);
            cbSearchSubfolders.setVisibility(View.VISIBLE);
            cbSearchSubfolders.setChecked(host.lastSearchSubfolders);
        }

        cbMatchCase.setChecked(host.lastMatchCase);
        cbRegex.setChecked(host.lastIsRegex);
        cbExactlyMatch.setChecked(host.lastExactlyMatch);
        cbHex.setChecked(host.lastIsHex);
        cbUseExcludeList.setChecked(host.lastUseExcludeList);

        tvExcludeList.setOnClickListener(v -> host.showExcludeListDialog());

        String[] searchTypes = {"Smali", "Class name", "Field name", "Method name", "String", "Integer"};
        int typePos = 0;
        for (int i = 0; i < searchTypes.length; i++) {
            if (searchTypes[i].equals(host.lastSearchType)) {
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

        int insetV = Math.round(8f * host.requireContext().getResources().getDisplayMetrics().density);
        AlertDialog dialog = builder
                .setBackgroundInsetTop(insetV)
                .setBackgroundInsetBottom(insetV)
                .setTitle(android.R.string.search_go)
                .setView(dialogView)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        historyBtn.setOnClickListener(v -> SearchHistoryDropdown.showForInput(
                host.requireContext(), etFind, etFind, SearchHistoryStore.KEY_DEX, host.getActivity(), dialog));

        KeyboardUtil.focusOnShow(dialog, etFind,
                host.lastSearchQuery != null && !host.lastSearchQuery.isEmpty());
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
                    host.feedback(R.string.dex_search_value_format_error);
                    return; }
            }
            host.lastMatchCase = cbMatchCase.isChecked(); host.lastIsRegex = cbRegex.isChecked(); host.lastIsHex = isHex;
            // "Exactly match" is hidden for Smali (a whole class is never equal to
            // the query), but hiding a checkbox does not uncheck it. It used to
            // stay checked from an earlier "Class name" search and made every
            // Smali search return nothing.
            host.lastExactlyMatch = cbExactlyMatch.isChecked();
            boolean exactlyMatchForType = host.lastExactlyMatch && !type.equals("Smali");
            if (host.lastIsRegex && !type.equals("Integer")) {
                try {
                    RegexGuard.compile(query, host.lastMatchCase);
                } catch (PatternSyntaxException e) {
                    host.showInvalidRegexError(etFind, e);
                    return; }
                if (RegexGuard.mayBacktrackCatastrophically(query))
                    host.feedback(R.string.dex_search_pattern_slow); }
            host.lastSearchQuery = query; host.lastSearchType = type;
            prefs.edit().putBoolean("is_regex", host.lastIsRegex)
                    .putBoolean("match_case", host.lastMatchCase)
                    .putBoolean("exactly_match", host.lastExactlyMatch)
                    .putBoolean("is_hex", host.lastIsHex)
                    .putBoolean("search_subfolders", host.lastSearchSubfolders)
                    .putString("search_type", host.lastSearchType)
                    .putString("search_path", host.lastSearchPath)
                    .apply();
            List<String> scopeClasses = null;
            if (searchInResults) { scopeClasses = new ArrayList<>(); host.collectClassFullNames(host.searchResults, scopeClasses); }
            boolean effectiveSearchSubfolders = !searchInResults
                    ? cbSearchSubfolders.isChecked() : host.lastSearchSubfolders;
            SearchTask task;
            try {
                task = new SearchTask(host, query, path, type,
                        effectiveSearchSubfolders, host.lastMatchCase, host.lastIsRegex,
                        exactlyMatchForType, isHex, scopeClasses, useExcludeList);
            } catch (PatternSyntaxException e) {
                host.showInvalidRegexError(etFind, e);
                return;
            }
            if (!query.trim().isEmpty()) UiPortsFiles.searchHistoryStore().push(SearchHistoryStore.KEY_DEX, query);
            if (!searchInResults) { host.lastSearchPath = path; host.lastSearchSubfolders = effectiveSearchSubfolders; host.lastUseExcludeList = useExcludeList; prefs.edit().putBoolean("use_exclude_list", useExcludeList).apply(); }
            host.searchResults.clear(); host.currentQuery = null; host.adapter.refreshVisibleNodes(); host.updateUIState();
            task.start();
            dialog.dismiss();
        });
    }

    @SuppressLint("SetTextI18n")
    static void showReplaceDialog(SearchFragment host) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host.requireContext());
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

        pathTitleText.setText(R.string.replace_with);
        layoutExcludeList.setVisibility(View.GONE);
        cbSearchSubfolders.setVisibility(View.GONE);
        cbHex.setVisibility(View.GONE);

        // Same persisted options as the search dialog, so a fresh session
        // does not silently reset match case / regex / exactly-match.
        UiStorePort.Store replacePrefs = UiPortsPrefs.uiStore().open("search_prefs");
        host.lastIsRegex = replacePrefs.getBoolean("is_regex", host.lastIsRegex);
        host.lastMatchCase = replacePrefs.getBoolean("match_case", host.lastMatchCase);
        host.lastExactlyMatch = replacePrefs.getBoolean("exactly_match", host.lastExactlyMatch);

        etFind.setText(host.lastSearchQuery);
        etReplaceWith.setText(host.lastReplaceWith);
        cbMatchCase.setChecked(host.lastMatchCase);
        cbRegex.setChecked(host.lastIsRegex);
        cbExactlyMatch.setChecked(host.lastExactlyMatch);

        String[] replaceTypes = {"Smali", "String"};
        int replacePos = "String".equals(host.lastSearchType) ? 1 : 0;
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
        int insetV = Math.round(8f * host.requireContext().getResources().getDisplayMetrics().density);
        AlertDialog replaceDialog = builder
                .setBackgroundInsetTop(insetV)
                .setBackgroundInsetBottom(insetV)
                .setTitle(R.string.replace)
                .setView(dialogView)
                .setPositiveButton(android.R.string.ok, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        historyBtn.setOnClickListener(v -> SearchHistoryDropdown.showForInput(
                host.requireContext(), etFind, etFind, SearchHistoryStore.KEY_DEX, host.getActivity(), replaceDialog));
        KeyboardUtil.focusOnShow(replaceDialog, etFind,
                host.lastSearchQuery != null && !host.lastSearchQuery.isEmpty());
        replaceDialog.show();
        DialogUtil.keepButtonsHorizontal(replaceDialog);

        // Set after show() so an unusable pattern keeps the dialog open instead
        // of dismissing it and losing the typed query.
        replaceDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String find = etFind.getText().toString(), replace = etReplaceWith.getText().toString(), type = replaceTypes[selectedPos[0]];
            if (find.isEmpty()) {
                host.feedback(R.string.dex_search_find_empty);
                return;
            }
            boolean regexMode = cbRegex.isChecked(), matchCaseMode = cbMatchCase.isChecked();
            if (regexMode) {
                try {
                    RegexGuard.compile(find, matchCaseMode);
                } catch (PatternSyntaxException e) {
                    host.showInvalidRegexError(etFind, e);
                    return; }
                if (RegexGuard.mayBacktrackCatastrophically(find))
                    host.feedback(R.string.dex_search_pattern_slow);
            }
            host.lastSearchQuery = find; host.lastReplaceWith = replace; host.lastMatchCase = matchCaseMode; host.lastIsRegex = regexMode; host.lastExactlyMatch = cbExactlyMatch.isChecked();
            replacePrefs.edit()
                    .putBoolean("is_regex", host.lastIsRegex)
                    .putBoolean("match_case", host.lastMatchCase)
                    .putBoolean("exactly_match", host.lastExactlyMatch)
                    .apply();
            // Same rule as the search dialog: "Exactly match" is hidden for Smali
            // and must not leak into the task.
            boolean exactlyMatchForType = host.lastExactlyMatch && !type.equals("Smali");
            List<String> scopeClasses = new ArrayList<>();
            host.collectClassFullNames(host.searchResults, scopeClasses);
            // Construct the task before you dismiss the dialog.
            // Keep the dialog open when pattern construction fails.
            ReplaceTask task;
            try {
                task = new ReplaceTask(host, find, replace, type,
                        host.lastMatchCase, host.lastIsRegex, exactlyMatchForType, scopeClasses);
            } catch (PatternSyntaxException e) {
                host.showInvalidRegexError(etFind, e);
                return;
            }
            if (!find.trim().isEmpty()) UiPortsFiles.searchHistoryStore().push(SearchHistoryStore.KEY_DEX, find);
            replaceDialog.dismiss();
            task.start();
        });
    }
}
