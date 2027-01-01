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

/** File search results dialog: chrome, rows, row actions, open in pane. */
public class FileSearchResultsDialogs {

    private final FileSearchController ctrl;
    private final FileSearchRefineDialogs refineDialogs;

    FileSearchResultsDialogs(FileSearchController ctrl) {
        this.ctrl = ctrl;
        this.refineDialogs = new FileSearchRefineDialogs(ctrl);
    }

    public void showSearchResultsDialog(File startDir, List<File> results, boolean isPane1) {
        ctrl.lastSearchResults = results;
        ctrl.lastSearchStartDir = startDir;
        ctrl.lastSearchIsPane1 = isPane1;
        ctrl.lastSearchType = FileSearchController.SearchType.REGULAR;

        List<File> allResults = new ArrayList<>(results);
        List<File> filteredResults = new ArrayList<>(results);
        // Secondary search state. refinedBase stays empty until a refinement is
        // applied, so the plain name/path filter keeps working against the full
        // result set until the user explicitly scopes a search.
        List<File> refinedBase = new ArrayList<>();
        Map<File, String> contentSnippets = new HashMap<>();

        ResultsDialogChrome c = buildResultsDialogChrome(filteredResults.size(), false, false);

        MaterialButton refineBtn = UiButtons.createIcon(
                c.dialogContext, R.drawable.baseline_manage_search_24,
                c.dialogContext.getString(R.string.search_within_results));
        c.header.addView(refineBtn);

        MaterialButton expandBtn = UiButtons.create(
                c.dialogContext, R.string.open_in_pane, R.drawable.fullscreen_24px, UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(expandBtn);
        c.bottomBar.addView(expandBtn, 0);

        expandBtn.setOnClickListener(v -> {
            ctrl.shouldRestoreSearchDialogOnResume = false;
            c.dialog.dismiss();
            // Opening the visible (possibly refined) set in the pane keeps the
            // pane consistent with what the results dialog is showing.
            openSearchResultsInPane(startDir, new ArrayList<>(filteredResults), isPane1);
        });

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new RecyclerView.ViewHolder(createResultsRowView(c.dialogContext, false)) {};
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
                        FileIconSpec.drawableForPath(ctrl.activity, f.getPath(), f.isDirectory(), ctrl.activity.theme));

                row.setOnClickListener(v -> {
                    if (c.list.getLayoutManager() != null) {
                        ctrl.searchResultsScrollState = c.list.getLayoutManager().onSaveInstanceState();
                    }
                    if (f.isDirectory()) {
                        ctrl.activity.clearGreen(isPane1);
                        ctrl.activity.paneStateOps.setSelectedPane(isPane1 ? 1 : 2);
                        ctrl.activity.loadFolderInPaneAsync(f, isPane1);
                    } else {
                        MainFilesArrayAdapter a = ctrl.activity.getCurrentFilesAdapter();
                        if (a == null) a = ctrl.activity.paneFilesAdapter(isPane1);
                        if (a != null && a.getFileOpener() != null) {
                            a.getFileOpener().handleFileClick(f, f.getName());
                        }
                    }
                });

                row.setOnLongClickListener(v -> {
                    showSearchResultRowActions(c.dialogContext, f, isPane1, c.dialog,
                            allResults, refinedBase, filteredResults, contentSnippets, c.titleText, this);
                    return true;
                });
            }

            @Override
            public int getItemCount() {
                return filteredResults.size();
            }
        };
        c.list.setAdapter(adapter);

        // After a refinement the filter box narrows the refined set;
        // before it, it keeps narrowing the full result list.
        addResultsFilterWatcher(c.searchInput, filteredResults,
                () -> refinedBase.isEmpty() ? allResults : refinedBase,
                (q, f) -> f.getName().toLowerCase(Locale.ROOT).contains(q)
                        || (f.getParent() != null && f.getParent().toLowerCase(Locale.ROOT).contains(q)),
                c.titleText, adapter);

        refineBtn.setOnClickListener(v -> refineDialogs.showRefineResultsDialog(
                allResults, filteredResults, refinedBase, contentSnippets,
                c.titleText, adapter));

        restoreResultsListScrollState(c.list);

        ctrl.activity.dialogUtil.styleAlertDialog(c.dialog);
        c.dialog.show();
    }

    private void showSearchResultRowActions(Context dialogContext, File f, boolean isPane1,
            AlertDialog resultsDialog, List<File> allResults, List<File> refinedBase,
            List<File> filteredResults, Map<File, String> contentSnippets, TextView titleText,
            RecyclerView.Adapter<?> adapter) {
        showLocateResultMenu(f.getName(), isPane1,
                () -> {
                    ctrl.shouldRestoreSearchDialogOnResume = false;
                    resultsDialog.dismiss();
                    ctrl.activity.locateDiffOps.locateFileInPane(f, isPane1, true);
                },
                () -> {
                    if (ctrl.activity.locateDiffOps.locateFileInPane(f, !isPane1, false)) {
                        String direction = isPane1 ? "->" : "<-";
                        MpFeedback.show(ctrl.activity,
                                ctrl.activity.getString(R.string.locate) + ' ' + direction + ": " + f.getName(),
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
                    ctrl.lastSearchResults = new ArrayList<>(allResults);
                    titleText.setText(ctrl.activity.getString(R.string.search_results_count,
                            filteredResults.size()));
                    adapter.notifyDataSetChanged();
                });
    }

    void showLocateResultMenu(String title, boolean isPane1,
            Runnable onLocateSame, Runnable onLocateOther,
            Runnable onCopyPath, Runnable onRemove) {
        String direction = isPane1 ? "->" : "<-";
        CharSequence[] items = {
                ctrl.activity.getString(R.string.locate),
                ctrl.activity.getString(R.string.locate) + ' ' + direction,
                ctrl.activity.getString(R.string.copy_path),
                ctrl.activity.getString(R.string.remove_from_results)
        };
        AlertDialog actionDialog = DialogUtil.showStyled(BaseDialog.builder(ctrl.activity)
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
    }

    void copyTextToClipboard(String text) {
        if (text == null) return;
        android.content.ClipboardManager cm = (android.content.ClipboardManager)
                ctrl.activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(android.content.ClipData.newPlainText("path", text));
            ctrl.feedback(ctrl.activity.getString(R.string.copied_to_clipboard, text));
        }
    }

    public void openSearchResultsInPane(File startDir, List<File> results, boolean isPane1) {
        ctrl.lastSearchResults = results;
        ctrl.lastSearchStartDir = startDir;
        ctrl.lastSearchIsPane1 = isPane1;
        File[] resArray = results.toArray(new File[0]);
        ctrl.activity.paneStateOps.setCurrentFolder(startDir.getPath() + " - Search results", Arrays.asList(resArray));
        RecyclerView pane = ctrl.activity.findViewById(isPane1 ? R.id.listViewPane1 : R.id.listViewPane2);
        MainFilesArrayAdapter adapter = new MainFilesArrayAdapter(ctrl.activity, resArray, startDir, isPane1, false, null);
        adapter.setSearchResultsMode(true);
        pane.setAdapter(adapter);
    }

    record ResultsDialogChrome(Context dialogContext, LinearLayout header,
            TextView titleText, EditText searchInput, RecyclerView list,
            ResponsiveButtonBar bottomBar, AlertDialog dialog) {
    }

    /**
     * Builds the shared results dialog chrome: header, filter field, result
     * list, and bottom bar with Clear and Close. Returns the built views.
     */
    ResultsDialogChrome buildResultsDialogChrome(int initialCount,
            boolean alignEndBar, boolean styleInputFont) {
        MaterialAlertDialogBuilder builder = ctrl.activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int pad = ctrl.dp(16);
        header.setPadding(pad, pad, pad, ctrl.dp(8));

        TextView titleText = new TextView(dialogContext);
        titleText.setText(ctrl.activity.getString(R.string.search_results_count, initialCount));
        titleText.setTextSize(18);
        AppFont.bold(titleText);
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
            if (styleInputFont) AppFont.applyTo(searchInput);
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

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, alignEndBar);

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

        ctrl.activeSearchDialog = dialog;
        ctrl.shouldRestoreSearchDialogOnResume = true;

        dialog.setOnDismissListener(d -> {
            if (ctrl.activeSearchDialog == dialog) {
                ctrl.activeSearchDialog = null;
            }
        });

        clearBtn.setOnClickListener(v -> {
            ctrl.shouldRestoreSearchDialogOnResume = false;
            ctrl.searchResultsScrollState = null;
            ctrl.clearLastSearchResults();
            dialog.dismiss();
        });

        closeBtn.setOnClickListener(v -> {
            ctrl.shouldRestoreSearchDialogOnResume = false;
            if (list.getLayoutManager() != null) {
                ctrl.searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
            }
            dialog.dismiss();
        });

        return new ResultsDialogChrome(dialogContext, header, titleText, searchInput, list, bottomBar, dialog);
    }

    /**
     * Builds one result row: icon plus two text lines. Zip rows use a plain
     * title view. File rows use FileNameTextView with end ellipsis.
     */
    LinearLayout createResultsRowView(Context dialogContext, boolean zipRow) {
        LinearLayout row = new LinearLayout(dialogContext);
        if (zipRow) {
            row.setLayoutParams(new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ctrl.dp(16), ctrl.dp(8), ctrl.dp(16), ctrl.dp(8));

        ImageView icon = new ImageView(dialogContext);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(ctrl.dp(28), ctrl.dp(28));
        icon.setLayoutParams(iconLp);
        icon.setImageResource(R.drawable.baseline_search_24);
        row.addView(icon);

        LinearLayout textCol = new LinearLayout(dialogContext);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textLp.setMarginStart(ctrl.dp(12));
        textCol.setLayoutParams(textLp);

        TextView title = zipRow ? new TextView(dialogContext) : new FileNameTextView(dialogContext);
        title.setTextSize(14);
        AppFont.bold(title);
        AppFont.applyTo(title);
        title.setSingleLine(true);
        title.setEllipsize(zipRow ? TextUtils.TruncateAt.START : TextUtils.TruncateAt.END);
        textCol.addView(title);

        TextView sub = new TextView(dialogContext);
        sub.setTextSize(12);
        if (zipRow) {
            sub.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                    sub, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
        } else {
            sub.setTextColor(MaterialColors.getColor(sub,
                    com.google.android.material.R.attr.colorOnSurfaceVariant));
        }
        AppFont.applyTo(sub);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.START);
        textCol.addView(sub);

        row.addView(textCol);
        return row;
    }

    /**
     * Adds the shared name filter to the results dialog. The base supplier
     * yields the list to filter. The match predicate tests one entry against
     * the query.
     */
    <T> void addResultsFilterWatcher(EditText searchInput, List<T> filteredResults,
            java.util.function.Supplier<List<T>> base, java.util.function.BiPredicate<String, T> match,
            TextView titleText, RecyclerView.Adapter<?> adapter) {
        if (searchInput == null) return;
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                filteredResults.clear();
                for (T item : base.get()) {
                    if (q.isEmpty() || match.test(q, item)) {
                        filteredResults.add(item);
                    }
                }
                titleText.setText(ctrl.activity.getString(R.string.search_results_count, filteredResults.size()));
                adapter.notifyDataSetChanged();
            }
        });
    }

    /** Restores the saved scroll position of a results list. */
    void restoreResultsListScrollState(RecyclerView list) {
        if (ctrl.searchResultsScrollState != null) {
            list.post(() -> {
                if (list.getLayoutManager() != null && ctrl.searchResultsScrollState != null) {
                    list.getLayoutManager().onRestoreInstanceState(ctrl.searchResultsScrollState);
                }
            });
        }
    }
}
