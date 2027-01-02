// ArscEditorPlusActivity explorer, history and search pages. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import android.content.SharedPreferences;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.reandroid.arsc.chunk.TypeBlock;

import io.github.abdu.app.UiPortsFiles;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdu.domain.re.ArscLabelFormatRules;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.ui.common.util.SearchHistoryDropdown;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class ArscPlusSearchPageOps {

    private ArscPlusSearchPageOps() {
    }

    public static View buildExplorerPage(ArscEditorPlusActivity host) {
        host.explorerRv = new RecyclerView(host);
        host.explorerRv.setLayoutManager(new LinearLayoutManager(host));
        host.explorerAdapter = new ArscTreeAdapter(host, new ArscTreeAdapter.Listener() {
            public void onNodeClick(ArscDataPort.Node node) {
                if (node.tag instanceof String && ((String) node.tag).startsWith("type-info:")) {
                    ArscPlusEntryDialogOps.openTypeInfo(host, node);
                    return;
                }
                if (node.dir && node.tag instanceof TypeBlock) {
                    ArscPlusEntryDialogOps.openTextPage(host, (TypeBlock) node.tag, null);
                }
            }

            public void onNodeLongClick(ArscDataPort.Node node, View anchor) {
                if (!node.dir) return;
                if (node.tag instanceof TypeBlock) ArscPlusEntryDialogOps.showConfigMenu(host, node, (TypeBlock) node.tag, anchor);
                else ArscPlusEntryDialogOps.showFolderMenu(host, node, anchor);
            }
        });
        host.explorerAdapter.setSelectionWatcher(() -> ArscPlusBatchOps.updateBatchLabel(host));
        host.explorerRv.setAdapter(host.explorerAdapter);
        return host.explorerRv;
    }

    public static View buildHistoryPage(ArscEditorPlusActivity host) {
        host.historyRv = new RecyclerView(host);
        host.historyRv.setLayoutManager(new LinearLayoutManager(host));
        host.historyAdapter = host.new HistoryAdapter();
        host.historyRv.setAdapter(host.historyAdapter);
        return host.historyRv;
    }

    public static View buildSearchPage(ArscEditorPlusActivity host) {
        LinearLayout page = new LinearLayout(host);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = ArscPlusFeedbackOps.dp(host, 12);
        page.setPadding(pad, pad, pad, pad);
        host.searchInfo = new TextView(host);
        host.searchInfo.setTextSize(13);
        page.addView(host.searchInfo);
        MaterialButton goBtn = UiButtons.create(
                host, R.string.new_search, R.drawable.baseline_search_24, UiButtons.Variant.TONAL);
        goBtn.setOnClickListener(v -> openSearchDialog(host, host.lastSearchPath));
        LinearLayout.LayoutParams goParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        goParams.topMargin = ArscPlusFeedbackOps.dp(host, 8);
        page.addView(goBtn, goParams);
        host.searchResultsRv = new RecyclerView(host);
        host.searchResultsRv.setLayoutManager(new LinearLayoutManager(host));
        host.searchAdapter = host.new SearchAdapter();
        host.searchResultsRv.setAdapter(host.searchAdapter);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        listParams.topMargin = ArscPlusFeedbackOps.dp(host, 8);
        page.addView(host.searchResultsRv, listParams);
        updateSearchInfo(host);
        return page;
    }

    public static String[] buildSearchTypes(ArscEditorPlusActivity host) {
        return new String[]{
                "XML",
                host.getString(R.string.resource_id),
                host.getString(R.string.string),
                host.getString(R.string.integer),
                host.getString(R.string.color)
        };
    }

    public static void updateSearchInfo(ArscEditorPlusActivity host) {
        if (host.searchInfo == null) return;
        int n = host.searchAdapter == null ? 0 : host.searchAdapter.getItemCount();
        if (!TextUtils.isEmpty(host.lastSearchQuery)) {
            host.searchInfo.setText(n + " results - " + host.lastSearchQuery + " [" + host.lastSearchType + "]"
                    + (TextUtils.isEmpty(host.lastSearchPath) ? "" : " in " + host.lastSearchPath));
        }
    }

    public static void openSearchDialog(ArscEditorPlusActivity host, String initialPath) {
        MaterialAlertDialogBuilder builder = BaseDialog.builder(host);
        android.content.Context dialogContext = builder.getContext();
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
        View layoutExcludeList = dialogView.findViewById(R.id.layout_exclude_list);
        layoutExcludeList.setVisibility(View.GONE);
        cbExactlyMatch.setVisibility(View.GONE);
        cbHex.setVisibility(View.GONE);
        // Options persist across sessions under arsc_* keys (same file the
        // dex editor uses, values kept separate since the types differ).
        SharedPreferences prefs = host.getSharedPreferences("search_prefs", host.MODE_PRIVATE);
        host.lastMatchCase = prefs.getBoolean("arsc_match_case", host.lastMatchCase);
        host.lastIsRegex = prefs.getBoolean("arsc_is_regex", host.lastIsRegex);
        host.lastSearchSubfolders = prefs.getBoolean("arsc_search_subfolders", host.lastSearchSubfolders);
        String savedType = prefs.getString("arsc_search_type", null);
        if (savedType != null) host.lastSearchType = savedType;
        String savedPath = prefs.getString("arsc_search_path", null);
        if (savedPath != null && !savedPath.isEmpty()) host.lastSearchPath = savedPath;
        if (host.lastSearchQuery == null || host.lastSearchQuery.isEmpty())
            host.lastSearchQuery = UiPortsFiles.searchHistoryStore().lastQuery("arsc_plus_search_history");
        etFind.setText(host.lastSearchQuery == null ? "" : host.lastSearchQuery);
        etPath.setText(initialPath != null ? initialPath : (host.lastSearchPath == null ? "" : host.lastSearchPath));
        cbSearchSubfolders.setVisibility(View.VISIBLE);
        cbSearchSubfolders.setChecked(host.lastSearchSubfolders);
        cbMatchCase.setChecked(host.lastMatchCase);
        cbRegex.setChecked(host.lastIsRegex);
        final String[] SEARCH_TYPES = buildSearchTypes(host);
        int typePos = ArscLabelFormatRules.defaultInstance.findSearchTypePos(SEARCH_TYPES, host.lastSearchType);
        final int[] selectedPos = {typePos};
        java.util.function.Consumer<String> applyTypeVisibility = selected -> {
            boolean textType = ArscLabelFormatRules.defaultInstance.isTextSearchType(selected, SEARCH_TYPES);
            cbMatchCase.setVisibility(textType ? View.VISIBLE : View.GONE);
            cbRegex.setVisibility(textType ? View.VISIBLE : View.GONE);
        };
        com.google.android.material.textfield.TextInputLayout typeBox =
                MpFields.exposedSelect(dialogContext, null, SEARCH_TYPES, typePos, pos -> {
                    selectedPos[0] = pos;
                    applyTypeVisibility.accept(SEARCH_TYPES[pos]);
                });
        spinnerContainer.addView(typeBox);
        applyTypeVisibility.accept(SEARCH_TYPES[typePos]);
        AlertDialog dialog = builder
                .setTitle(R.string.search_resources)
                .setView(dialogView)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null)
                .create();
        historyBtn.setOnClickListener(v -> SearchHistoryDropdown.showForInput(
                host, etFind, etFind, "arsc_plus_search_history", host, dialog));
        KeyboardUtil.focusOnShow(dialog, etFind,
                host.lastSearchQuery != null && !host.lastSearchQuery.isEmpty());
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String q = etFind.getText() == null ? "" : etFind.getText().toString();
            String picked = SEARCH_TYPES[selectedPos[0]];
            if (!Arrays.asList(SEARCH_TYPES).contains(picked)) {
                ArscPlusFeedbackOps.feedback(host, R.string.pick_a_search_type);
                return;
            }
            boolean matchCase = cbMatchCase.isChecked();
            boolean regex = cbRegex.isChecked();
            if (regex && !q.isEmpty() && ArscLabelFormatRules.defaultInstance.isTextSearchType(picked, SEARCH_TYPES)) {
                try {
                    if (matchCase) Pattern.compile(q);
                    else Pattern.compile(q, Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException e) {
                    etFind.setError(ArscPlusStringsPageOps.invalidRegexMessage(host, e));
                    InvalidRegexDialog.show(host, e);
                    return;
                } catch (Exception e) {
                    Extensions.showMessage(dialog, R.string.bad_regex);
                    return;
                }
            }
            host.lastSearchQuery = q;
            host.lastSearchType = picked;
            host.lastSearchPath = etPath.getText() == null ? "" : etPath.getText().toString();
            host.lastSearchSubfolders = cbSearchSubfolders.isChecked();
            host.lastMatchCase = matchCase;
            host.lastIsRegex = regex;
            prefs.edit()
                    .putBoolean("arsc_match_case", matchCase)
                    .putBoolean("arsc_is_regex", regex)
                    .putBoolean("arsc_search_subfolders", host.lastSearchSubfolders)
                    .putString("arsc_search_type", picked)
                    .putString("arsc_search_path", host.lastSearchPath)
                    .apply();
            if (!q.trim().isEmpty()) UiPortsFiles.searchHistoryStore().push("arsc_plus_search_history", q);
            ArscPlusChromeOps.selectPage(host, 2);
            ArscPlusQueryOps.runSearch(host);
            dialog.dismiss();
        });
    }
}
