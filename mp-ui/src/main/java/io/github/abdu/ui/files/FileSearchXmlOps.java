// Split from FileSearchController: XML search dialog and scan.
package io.github.abdu.ui.files;

import android.text.InputType;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import java.io.File;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import io.github.abdu.domain.files.ContentHit;
import io.github.abdu.domain.files.FileSearch;
import io.github.abdu.domain.files.XmlSearchOptions;
import io.github.abdu.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.ui.common.base.BaseDialog;
import io.github.abdu.ui.common.components.MpFields;
import io.github.abdu.ui.common.util.DialogUtil;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdu.ui.common.util.KeyboardUtil;
import io.github.abdu.ui.common.util.UiButtons;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdu.util.io.ProgressManager;
import io.github.abdu.util.io.TransferControl;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.UiFields;

public final class FileSearchXmlOps {

    private FileSearchXmlOps() {}

    public static void showXmlSearchDialog(FileSearchController host) {
        MainActivity activity = host.activity;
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
        if (host.lastXmlQuery != null && !host.lastXmlQuery.isEmpty()) {
            queryInput.setText(host.lastXmlQuery);
            queryInput.setSelection(host.lastXmlQuery.length());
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
            if (types[i] == host.lastXmlSearchType) {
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
        typeLp.topMargin = UiButtons.dp(activity, 8);
        root.addView(typeLayout, typeLp);

        LinearLayout optionsRow1 = new LinearLayout(dialogContext);
        optionsRow1.setOrientation(LinearLayout.HORIZONTAL);
        MaterialCheckBox cbId2Name = new MaterialCheckBox(dialogContext);
        cbId2Name.setText(R.string.xml_search_id2name);
        cbId2Name.setChecked(host.lastXmlId2Name);
        cbId2Name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(cbId2Name);

        MaterialCheckBox cbMatchCase = new MaterialCheckBox(dialogContext);
        cbMatchCase.setText(R.string.match_case);
        cbMatchCase.setChecked(host.lastXmlMatchCase);
        cbMatchCase.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(cbMatchCase);
        root.addView(optionsRow1);

        LinearLayout optionsRow2 = new LinearLayout(dialogContext);
        optionsRow2.setOrientation(LinearLayout.HORIZONTAL);
        MaterialCheckBox cbRegex = new MaterialCheckBox(dialogContext);
        cbRegex.setText(R.string.translation_regex);
        cbRegex.setChecked(host.lastXmlRegex);
        cbRegex.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow2.addView(cbRegex);

        MaterialCheckBox cbSubfolders = new MaterialCheckBox(dialogContext);
        cbSubfolders.setText(R.string.search_subfolders);
        cbSubfolders.setChecked(host.lastXmlSubfolders);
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
                    box.setError(FileSearchController.invalidRegexMessage(activity, e));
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
            host.lastXmlSearchType = options.type;
            host.lastXmlId2Name = options.id2Name;
            host.lastXmlMatchCase = options.matchCase;
            host.lastXmlRegex = options.regex;
            host.lastXmlSubfolders = options.searchSubfolders;
            xmlDialog.dismiss();
            runXmlSearch(host, searchTarget, q, options);
        });
    }

    static void runXmlSearch(FileSearchController host, File searchTarget, String query,
            XmlSearchOptions options) {
        MainActivity activity = host.activity;
        if (options.regex) {
            try {
                Pattern.compile(query, options.matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                host.feedbackInvalidRegex(e);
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
                    host.feedback(R.string.xml_search_cancelled);
                    return;
                }
                if (hits.isEmpty()) {
                    host.feedback(R.string.no_files_found);
                    return;
                }
                host.lastXmlHits = hits;
                host.lastXmlQuery = query;
                host.lastXmlRegex = options.regex;
                host.lastXmlMatchCase = options.matchCase;
                host.lastSearchType = FileSearchController.SearchType.XML;
                FileSearchContentHitsOps.showContentHitsDialog(host, hits, query, options.regex, options.matchCase);
            });
        });
        pm.bindFuture(future);
    }
}
