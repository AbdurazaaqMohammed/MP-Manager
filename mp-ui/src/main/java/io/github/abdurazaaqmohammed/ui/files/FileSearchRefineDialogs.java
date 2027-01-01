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

/** Secondary refinement search over an existing file result set. */
class FileSearchRefineDialogs {

    private final FileSearchController ctrl;

    FileSearchRefineDialogs(FileSearchController ctrl) {
        this.ctrl = ctrl;
    }

    /**
     * Secondary search scoped to the current result list: file content, name or
     * path with the usual regex/wildcard rules, or a size expression. The
     * refined set replaces the visible rows and becomes the base for further
     * refinements until Reset restores the full list.
     */
    void showRefineResultsDialog(List<File> allResults,
            List<File> filteredResults, List<File> refinedBase,
            Map<File, String> contentSnippets, TextView titleText,
            RecyclerView.Adapter<?> adapter) {
        List<File> scope = new ArrayList<>(filteredResults);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(ctrl.activity);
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

        TextView sizeHelp = DialogLabelHelper.smallLabel(dialogContext);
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
        NestedScrollView scroll = KeyboardUtil.boundedScroll(dialogContext, root);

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
        DialogUtil.applyAppFont(dialog);

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            refinedBase.clear();
            contentSnippets.clear();
            filteredResults.clear();
            filteredResults.addAll(allResults);
            titleText.setText(ctrl.activity.getString(R.string.search_results_count, filteredResults.size()));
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
                    ctrl.feedback(R.string.refine_no_matches);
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
                    queryBox.setError(FileSearchController.invalidRegexMessage(dialogContext, e));
                    InvalidRegexDialog.show(ctrl.activity, e);
                    return;
                }
            }

            if (mode[0] == 1) {
                List<File> matched = new ArrayList<>();
                for (File f : scope) {
                    if (FileSearch.nameOrPathMatches(f, q, matchCase, regex)) matched.add(f);
                }
                if (matched.isEmpty()) {
                    ctrl.feedback(R.string.refine_no_matches);
                    return;
                }
                applyRefinement(matched, null, filteredResults, refinedBase,
                        contentSnippets, titleText, adapter);
                dialog.dismiss();
                return;
            }

            ProgressManager pm = new ProgressManager(ctrl.activity, true)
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
                ctrl.activity.handler.post(() -> {
                    if (control.isCancelled()) return;
                    if (matched.isEmpty()) {
                        ctrl.feedback(R.string.refine_no_matches);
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
        titleText.setText(ctrl.activity.getString(R.string.search_results_count, filteredResults.size()));
        adapter.notifyDataSetChanged();
    }
}
