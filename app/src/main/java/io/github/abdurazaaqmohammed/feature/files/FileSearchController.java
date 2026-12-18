package io.github.abdurazaaqmohammed.feature.files;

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
import io.github.abdurazaaqmohammed.data.prefs.SearchHistoryDropdown;
import io.github.abdurazaaqmohammed.data.prefs.SearchHistoryHelper;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Parcelable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;

import io.github.abdurazaaqmohammed.ui.main.FileIconSpec;
import io.github.abdurazaaqmohammed.ui.common.components.MpFeedback;
import io.github.abdurazaaqmohammed.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.ui.main.MainFilesArrayAdapter;
import io.github.abdurazaaqmohammed.domain.files.ContentHit;
import io.github.abdurazaaqmohammed.domain.files.FileSearch;
import io.github.abdurazaaqmohammed.domain.files.SizeFilter;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions;
import io.github.abdurazaaqmohammed.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdurazaaqmohammed.domain.files.ZipEntryInfo;
import io.github.abdurazaaqmohammed.ui.UiFields;
import io.github.abdurazaaqmohammed.ui.editor.TextEditorActivity;
import io.github.abdurazaaqmohammed.util.io.ProgressManager;
import io.github.abdurazaaqmohammed.util.io.FileUtils;
import io.github.abdurazaaqmohammed.util.io.SafFs;
import io.github.abdurazaaqmohammed.util.io.TransferControl;
import io.github.codehasan.colorpicker.extensions.Extensions;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

import io.github.abdurazaaqmohammed.util.archive.ZipCompat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

/**
 * File search + find-in-files dialogs extracted from MainActivity.
 * Matching/scanning math lives in domain.files.FileSearch.
 */
public class FileSearchController {

    private final MainActivity activity;
    private List<File> lastSearchResults = null;
    private File lastSearchStartDir = null;
    private boolean lastSearchIsPane1 = true;
    private Parcelable searchResultsScrollState = null;

    private List<ZipEntryInfo> lastZipResults = null;
    private File lastZipFile = null;
    private String lastZipSubPath = null;

    private List<ContentHit> lastXmlHits = null;
    private String lastXmlQuery = null;
    private boolean lastXmlRegex = false;
    private boolean lastXmlMatchCase = false;
    private XmlSearchType lastXmlSearchType = XmlSearchType.XML;
    private boolean lastXmlId2Name = false;
    private boolean lastXmlSubfolders = true;
    private enum SearchType { NONE, REGULAR, ZIP, XML }
    private SearchType lastSearchType = SearchType.NONE;

    public boolean hasSearchResults() {
        return (lastSearchType == SearchType.REGULAR && lastSearchResults != null && !lastSearchResults.isEmpty())
                || (lastSearchType == SearchType.ZIP && lastZipResults != null && !lastZipResults.isEmpty())
                || (lastSearchType == SearchType.XML && lastXmlHits != null && !lastXmlHits.isEmpty());
    }

    public File getLastSearchStartDir() {
        return lastSearchStartDir != null ? lastSearchStartDir : lastZipFile;
    }

    private AlertDialog activeSearchDialog = null;
    private boolean shouldRestoreSearchDialogOnResume = false;

    public void onActivityResume() {
        if (shouldRestoreSearchDialogOnResume && hasSearchResults()) {
            if (activeSearchDialog == null || !activeSearchDialog.isShowing()) {
                showLastSearchResultsDialog();
            }
        }
    }

    public void clearLastSearchResults() {
        lastSearchResults = null;
        lastSearchStartDir = null;
        lastZipResults = null;
        lastZipFile = null;
        lastZipSubPath = null;
        lastXmlHits = null;
        lastXmlQuery = null;
        lastSearchType = SearchType.NONE;
        shouldRestoreSearchDialogOnResume = false;
        searchResultsScrollState = null;
        if (activeSearchDialog != null && activeSearchDialog.isShowing()) {
            try {
                activeSearchDialog.dismiss();
            } catch (Exception ignored) {}
        }
        activeSearchDialog = null;
    }

    public void showLastSearchResultsDialog() {
        if (lastSearchType == SearchType.XML && lastXmlHits != null && !lastXmlHits.isEmpty()) {
            showContentHitsDialog(lastXmlHits, lastXmlQuery, lastXmlRegex, lastXmlMatchCase);
        } else if (lastSearchType == SearchType.ZIP && lastZipResults != null && !lastZipResults.isEmpty()) {
            showZipSearchResultsDialog(lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchType == SearchType.REGULAR && lastSearchResults != null && !lastSearchResults.isEmpty()) {
            showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        } else if (lastXmlHits != null && !lastXmlHits.isEmpty()) {
            showContentHitsDialog(lastXmlHits, lastXmlQuery, lastXmlRegex, lastXmlMatchCase);
        } else if (lastZipResults != null && !lastZipResults.isEmpty()) {
            showZipSearchResultsDialog(lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchResults != null && !lastSearchResults.isEmpty()) {
            showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        }
    }

    public FileSearchController(MainActivity activity) {
        this.activity = activity;
    }

    private void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    private void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    // Build the field error text for an invalid regex pattern.
    private static String invalidRegexMessage(Context context, PatternSyntaxException e) {
        return e.getIndex() >= 0
                ? context.getString(R.string.invalid_regex_at_index, e.getIndex())
                : context.getString(R.string.invalid_regex);
    }

    // Show the invalid regex error when no field is available.
    private void feedbackInvalidRegex(PatternSyntaxException e) {
        feedback(invalidRegexMessage(activity, e));
        InvalidRegexDialog.show(activity, e);
    }

    public void showSearchDialog() {
        View dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_search_files, null);
        AutoCompleteTextView searchQuery = dialogView.findViewById(R.id.searchQuery);
        ImageView searchHistoryDropdown = dialogView.findViewById(R.id.searchHistoryDropdown);
        CheckBox searchSubfolders = dialogView.findViewById(R.id.searchSubfolders);
        TextView advancedSearchToggle = dialogView.findViewById(R.id.advancedSearchToggle);
        LinearLayout advancedSearchLayout = dialogView.findViewById(R.id.advancedSearchLayout);
        CheckBox matchCase = dialogView.findViewById(R.id.matchCase);
        CheckBox useRegex = dialogView.findViewById(R.id.useRegex);
        EditText textInsideFile = dialogView.findViewById(R.id.textInsideFile);
        EditText minFileSize = dialogView.findViewById(R.id.minFileSize);
        EditText maxFileSize = dialogView.findViewById(R.id.maxFileSize);

        final String advancedLabel = activity.getString(R.string.advanced_search);
        advancedSearchToggle.setText(formatAdvancedToggleLabel(advancedLabel, false));
        advancedSearchToggle.setOnClickListener(v -> {
            boolean isVisible = advancedSearchLayout.getVisibility() == View.VISIBLE;
            boolean nextVisible = !isVisible;
            advancedSearchLayout.setVisibility(nextVisible ? View.VISIBLE : View.GONE);
            advancedSearchToggle.setText(formatAdvancedToggleLabel(advancedLabel, nextVisible));
        });

        List<SearchHistoryHelper.Item> historyItems =
                SearchHistoryHelper.load(activity, SearchHistoryHelper.KEY_MAIN);

        String lastMain = SearchHistoryHelper.lastQuery(activity, SearchHistoryHelper.KEY_MAIN);
        if (searchQuery.length() == 0 && !lastMain.isEmpty()) {
            searchQuery.setText(lastMain);
            searchQuery.setSelection(lastMain.length());
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_dropdown_item_1line,
                new ArrayList<>());
        searchQuery.setAdapter(adapter);

        searchHistoryDropdown.setOnClickListener(v -> {
            List<SearchHistoryHelper.Item> hist =
                    SearchHistoryHelper.load(activity, SearchHistoryHelper.KEY_MAIN);
            if (hist.isEmpty()) {
                feedback(R.string.no_files_found);
                return;
            }
            SearchHistoryDropdown.show(activity, searchQuery, hist,
                    new SearchHistoryDropdown.Listener() {
                        @Override
                        public void onSelect(String query) {
                            searchQuery.setText(query);
                            searchQuery.setSelection(query.length());
                        }
                        @Override
                        public void onChanged(List<SearchHistoryHelper.Item> items) {
                            SearchHistoryHelper.save(activity, SearchHistoryHelper.KEY_MAIN, items);
                        }
                    });
        });

        AlertDialog dialog = activity.dialogUtil.getDialogBuilder()
                .setTitle(activity.getString(android.R.string.search_go))
                .setView(dialogView)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(activity.getString(android.R.string.search_go), null) // Prevent auto-dismiss
                .create();

        dialog.setOnShowListener(d -> {
            applySearchDialogWidth(dialog);
            searchQuery.requestFocus();
            try {
                if (dialog.getWindow() != null)
                    dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
                KeyboardUtil.resizeForIme(dialog);
                InputMethodManager imm =
                        (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(searchQuery, InputMethodManager.SHOW_IMPLICIT);
            } catch (Exception ignored) {
            }
            Button positiveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            positiveButton.setOnClickListener(v -> {
                CharSequence q = searchQuery.getText();
                if (TextUtils.isEmpty(q)) {
                    feedback(R.string.search_query_needed);
                    return;
                }
                String query = q.toString();

                boolean subfolders = searchSubfolders.isChecked();
                boolean mCase = matchCase.isChecked();
                boolean regex = useRegex.isChecked();
                searchQuery.setError(null);
                if (regex) {
                    try {
                        Pattern.compile(query, mCase ? 0 : Pattern.CASE_INSENSITIVE);
                    } catch (PatternSyntaxException e) {
                        searchQuery.setError(invalidRegexMessage(activity, e));
                        InvalidRegexDialog.show(activity, e);
                        return;
                    }
                }
                // Push history only after the pattern passes validation.
                SearchHistoryHelper.push(activity, SearchHistoryHelper.KEY_MAIN, query);
                String textInside = textInsideFile.getText().toString();
                long minSize = -1;
                long maxSize = -1;
                try {
                    if (!TextUtils.isEmpty(minFileSize.getText()))
                        minSize = Long.parseLong(minFileSize.getText().toString());
                    if (!TextUtils.isEmpty(maxFileSize.getText()))
                        maxSize = Long.parseLong(maxFileSize.getText().toString());
                } catch (NumberFormatException ignored) {
                }

                dialog.dismiss();
                executeSearch(query, subfolders, mCase, regex, textInside, minSize, maxSize);
            });
        });
        dialog.show();
        DialogUtil.keepButtonsHorizontal(dialog);
    }

    /** Format the localized advanced-search toggle label with a directional chevron. */
    static String formatAdvancedToggleLabel(String label, boolean expanded) {
        String base = label == null ? "" : label;
        return base + (expanded ? " ▲" : " ▼");
    }

    private void applySearchDialogWidth(AlertDialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        int screenWidth = activity.getResources().getDisplayMetrics().widthPixels;
        int width = Math.min(dp(560), Math.round(screenWidth * 0.94f));
        dialog.getWindow().setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private void executeSearch(String query, boolean subfolders, boolean mCase, boolean regex,
            String textInside, long minSize, long maxSize) {
        boolean isPane1 = activity.lastPaneSelected == 1;
        File startDir = isPane1 ? activity.pane1Folder : activity.pane2Folder;

        RecyclerView.Adapter a = activity.getCurrentPane().getAdapter();
        if (!(a instanceof MainFilesArrayAdapter adapter)) {
            feedback(R.string.search_ftp_unsupported);
            return;
        }
        if (adapter.isInZip) {
            File zipFile = null;
            if (adapter.values != null && adapter.values.length > 0 && adapter.values[0] instanceof ZipEntryInfo) {
                zipFile = ((ZipEntryInfo) adapter.values[0]).getZipFile();
            }
            if (zipFile == null) {
                feedback(R.string.search_zip_unsupported);
                return;
            }
            executeZipSearch(zipFile, adapter.currentZipPath, query, subfolders, mCase, regex, textInside, minSize, maxSize, isPane1);
            return;
        }
        if (regex) {
            try {
                Pattern.compile(query, mCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
                return;
            }
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        builder.setTitle(activity.rss.getString(R.string.searching));

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * activity.getResources().getDisplayMetrics().density + 0.5f);
        layout.setPadding(pad, pad / 2, pad, pad / 2);

        TextView folderView = new TextView(dialogContext);
        AppFont.applyTo(folderView);
        folderView.setEllipsize(TextUtils.TruncateAt.START);
        folderView.setSingleLine(true);
        folderView.setText(startDir.getAbsolutePath());
        folderView.setTextSize(13);
        layout.addView(folderView);

        TextView checkingView = new TextView(dialogContext);
        AppFont.applyTo(checkingView);
        checkingView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        checkingView.setSingleLine(true);
        checkingView.setText("...");
        checkingView.setTextSize(12);
        checkingView.setPadding(0, 8, 0, 8);
        layout.addView(checkingView);

        TextView countView = new TextView(dialogContext);
        countView.setText("Found: 0");
        countView.setTextSize(14);
        countView.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(countView);
        layout.addView(countView);

        TextView previewView = new TextView(dialogContext);
        AppFont.applyTo(previewView);
        previewView.setTextSize(12);
        previewView.setMaxLines(5);
        previewView.setEllipsize(TextUtils.TruncateAt.END);
        previewView.setPadding(0, 8, 0, 0);
        layout.addView(previewView);

        builder.setView(layout);
        builder.setCancelable(false);

        boolean[] cancelled = {false};
        boolean[] stopped = {false};

        builder.setPositiveButton("Stop", (d, which) -> {
            stopped[0] = true;
            cancelled[0] = true;
        });

        builder.setNegativeButton(android.R.string.cancel, (d, which) -> {
            cancelled[0] = true;
        });

        AlertDialog progressDialog = builder.create();
        progressDialog.show();
        DialogUtil.keepButtonsHorizontal(progressDialog);
        applyChrome(progressDialog);

        final String finalQuery = query;
        List<String> matchedNames = new ArrayList<>();
        long[] lastUiUpdate = {0};

        AppExecutors.io().execute(() -> {
            List<File> results = new ArrayList<>();
            boolean nativeHandled = false;
            String startPath = startDir.getAbsolutePath();
            if (!SafFs.isSafPath(startPath) && PrivilegeManager.Native.hasNativeBinary(activity)) {
                int flags = (subfolders ? 1 : 0)
                        | (mCase ? 2 : 0)
                        | (regex ? 4 : 0)
                        | (!regex && finalQuery != null
                           && (finalQuery.contains("*") || finalQuery.contains("?")) ? 8 : 0);
                nativeHandled = PrivilegeManager.Native.find(
                        activity, startPath, finalQuery, flags, textInside, minSize, maxSize,
                        FileSearch.MAX_HITS,
                        hit -> {
                            File hitFile = new File(hit.path()) {
                                @Override public boolean isDirectory() { return hit.isDirectory(); }
                                @Override public boolean isFile() { return hit.isFile(); }
                                @Override public long length() { return hit.size(); }
                                @Override public long lastModified() { return hit.mtimeMs(); }
                            };
                            results.add(hitFile);
                            publishSearchHit(matchedNames, hitFile, results.size(),
                                    checkingView, countView, previewView, true);
                        },
                        () -> cancelled[0]);
                if (!nativeHandled && !cancelled[0]) {
                    results.clear();
                    synchronized (matchedNames) {
                        matchedNames.clear();
                    }
                }
            }
            if (!nativeHandled && !cancelled[0]) {
                results.addAll(FileSearch.searchByName(startDir, finalQuery, subfolders,
                        mCase, regex, textInside, minSize, maxSize,
                        dir -> {
                            try {
                                if (PrivilegeManager.Files.fileOpsOn(activity)
                                        && !TextUtils.isEmpty(textInside)) {
                                    return null;
                                }
                                if (PrivilegeManager.Files.fileOpsOn(activity)) {
                                    return PrivilegeManager.Files.listWithStat(activity, dir.getAbsolutePath());
                                }
                            } catch (Exception ignored) {
                            }
                            return null;
                        },
                        new FileSearch.SearchCallback() {
                            @Override
                            public void onFolderEntered(File folder) {
                                long now = System.currentTimeMillis();
                                if (now - lastUiUpdate[0] > 100) {
                                    lastUiUpdate[0] = now;
                                    String path = folder.getAbsolutePath();
                                    activity.handler.post(() -> folderView.setText(path));
                                }
                            }

                            @Override
                            public void onFileChecking(File file) {
                                long now = System.currentTimeMillis();
                                if (now - lastUiUpdate[0] > 100) {
                                    lastUiUpdate[0] = now;
                                    String name = file.getName();
                                    activity.handler.post(() -> checkingView.setText(name));
                                }
                            }

                            @Override
                            public void onFileFound(File file, int totalFound) {
                                publishSearchHit(matchedNames, file, totalFound,
                                        checkingView, countView, previewView, false);
                            }

                            @Override
                            public boolean isCancelled() {
                                return cancelled[0];
                            }
                        }));
            }

            activity.handler.post(() -> {
                try {
                    progressDialog.dismiss();
                } catch (Exception ignored) {
                }

                if (cancelled[0] && !stopped[0]) {
                    // Aborted via Cancel
                    return;
                }

                if (results.isEmpty()) {
                    feedback(R.string.no_files_found);
                } else {
                    lastSearchResults = results;
                    lastSearchStartDir = startDir;
                    lastSearchIsPane1 = isPane1;
                    showSearchResultsDialog(startDir, results, isPane1);
                }
            });
        });
    }

    private void publishSearchHit(List<String> matchedNames, File file, int totalFound,
                                  TextView checkingView, TextView countView, TextView previewView,
                                  boolean updateChecking) {
        String name = file.getName();
        synchronized (matchedNames) {
            if (matchedNames.size() >= 10) matchedNames.remove(0);
            matchedNames.add(name);
            StringBuilder sb = new StringBuilder();
            for (String n : matchedNames) {
                if (sb.length() > 0) sb.append("\n");
                sb.append("• ").append(n);
            }
            String preview = sb.toString();
            activity.handler.post(() -> {
                if (updateChecking) checkingView.setText(name);
                countView.setText("Found: " + totalFound);
                previewView.setText(preview);
            });
        }
    }

    public void showSearchResultsDialog(File startDir, List<File> results, boolean isPane1) {
        lastSearchResults = results;
        lastSearchStartDir = startDir;
        lastSearchIsPane1 = isPane1;
        lastSearchType = SearchType.REGULAR;

        List<File> allResults = new ArrayList<>(results);
        List<File> filteredResults = new ArrayList<>(results);
        // Secondary search state. refinedBase stays empty until a refinement is
        // applied, so the plain name/path filter keeps working against the full
        // result set until the user explicitly scopes a search.
        List<File> refinedBase = new ArrayList<>();
        Map<File, String> contentSnippets = new HashMap<>();

        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(16);
        header.setPadding(pad, pad, pad, dp(8));

        TextView titleText = new TextView(dialogContext);
        titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
        titleText.setTextSize(18);
        titleText.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(titleText);
        titleText.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));
        header.addView(titleText);

        MaterialButton filterBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_search_24, dialogContext.getString(R.string.filter));
        header.addView(filterBtn);

        MaterialButton refineBtn = UiButtons.createIcon(
                dialogContext, R.drawable.baseline_manage_search_24,
                dialogContext.getString(R.string.search_within_results));
        header.addView(refineBtn);
        root.addView(header);

        TextInputLayout filterField = MpFields.outlinedText(
                dialogContext, dialogContext.getString(R.string.filter), null, false);
        EditText searchInput = filterField.getEditText();
        if (searchInput != null) {
            searchInput.setInputType(InputType.TYPE_CLASS_TEXT);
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

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, false);

        MaterialButton expandBtn = UiButtons.create(
                dialogContext, R.string.open_in_pane, R.drawable.fullscreen_24px, UiButtons.Variant.OUTLINED);
        UiButtons.configureCompactPill(expandBtn);
        bottomBar.addView(expandBtn);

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

        activeSearchDialog = dialog;
        shouldRestoreSearchDialogOnResume = true;

        dialog.setOnDismissListener(d -> {
            if (activeSearchDialog == dialog) {
                activeSearchDialog = null;
            }
        });

        expandBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            dialog.dismiss();
            // Opening the visible (possibly refined) set in the pane keeps the
            // pane consistent with what the results dialog is showing.
            openSearchResultsInPane(startDir, new ArrayList<>(filteredResults), isPane1);
        });

        clearBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            searchResultsScrollState = null;
            clearLastSearchResults();
            dialog.dismiss();
        });

        closeBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            if (list.getLayoutManager() != null) {
                searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
            }
            dialog.dismiss();
        });

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(8), dp(16), dp(8));

                ImageView icon = new ImageView(dialogContext);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(28), dp(28));
                icon.setLayoutParams(iconLp);
                icon.setImageResource(R.drawable.baseline_search_24);
                row.addView(icon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                textLp.setMarginStart(dp(12));
                textCol.setLayoutParams(textLp);

                TextView title = new TextView(dialogContext);
                title.setTextSize(14);
                title.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(title);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(title);

                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                sub.setTextColor(MaterialColors.getColor(sub,
                        com.google.android.material.R.attr.colorOnSurfaceVariant));
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.START);
                textCol.addView(sub);

                row.addView(textCol);
                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                File f = filteredResults.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                ImageView icon = (ImageView) row.getChildAt(0);
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);

                title.setText(f.getName());
                String snippet = contentSnippets.get(f);
                sub.setText(snippet != null ? snippet : (f.getParent() != null ? f.getParent() : ""));
                icon.setColorFilter(null);
                icon.setImageDrawable(
                        FileIconSpec.forPath(f.getPath(), f.isDirectory(), activity.theme).drawable(activity));

                row.setOnClickListener(v -> {
                    if (list.getLayoutManager() != null) {
                        searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
                    }
                    if (f.isDirectory()) {
                        activity.clearGreen(isPane1);
                        activity.setSelectedPane(isPane1 ? 1 : 2);
                        activity.loadFolderInPaneAsync(f, isPane1);
                    } else {
                        MainFilesArrayAdapter a = activity.getCurrentFilesAdapter();
                        if (a == null) a = activity.paneFilesAdapter(isPane1);
                        if (a != null && a.getFileOpener() != null) {
                            a.getFileOpener().handleFileClick(f, f.getName());
                        }
                    }
                });
            }

            @Override
            public int getItemCount() {
                return filteredResults.size();
            }
        };
        list.setAdapter(adapter);

        if (searchInput != null) {
            searchInput.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
                @Override public void afterTextChanged(Editable s) {
                    String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                    filteredResults.clear();
                    // After a refinement the filter box narrows the refined set;
                    // before it, it keeps narrowing the full result list.
                    List<File> base = refinedBase.isEmpty() ? allResults : refinedBase;
                    for (File f : base) {
                        if (q.isEmpty() || f.getName().toLowerCase(Locale.ROOT).contains(q)
                                || (f.getParent() != null && f.getParent().toLowerCase(Locale.ROOT).contains(q))) {
                            filteredResults.add(f);
                        }
                    }
                    titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
                    adapter.notifyDataSetChanged();
                }
            });
        }

        refineBtn.setOnClickListener(v -> showRefineResultsDialog(
                allResults, filteredResults, refinedBase, contentSnippets,
                titleText, adapter));

        if (searchResultsScrollState != null) {
            list.post(() -> {
                if (list.getLayoutManager() != null && searchResultsScrollState != null) {
                    list.getLayoutManager().onRestoreInstanceState(searchResultsScrollState);
                }
            });
        }

        activity.dialogUtil.styleAlertDialog(dialog);
        dialog.show();
    }

    /**
     * Secondary search scoped to the current result list: file content, name or
     * path with the usual regex/wildcard rules, or a size expression. The
     * refined set replaces the visible rows and becomes the base for further
     * refinements until Reset restores the full list.
     */
    private void showRefineResultsDialog(List<File> allResults,
            List<File> filteredResults, List<File> refinedBase,
            Map<File, String> contentSnippets, TextView titleText,
            RecyclerView.Adapter<?> adapter) {
        List<File> scope = new ArrayList<>(filteredResults);
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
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

        TextView sizeHelp = smallLabel(dialogContext);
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
        NestedScrollView scroll = new NestedScrollView(dialogContext) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int cap55 = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
                int maxHeight = cap55;
                if (MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
                    int available = MeasureSpec.getSize(heightMeasureSpec);
                    View buttons = getRootView().findViewById(androidx.appcompat.R.id.buttonPanel);
                    if (buttons != null && buttons.getVisibility() != View.GONE) {
                        // AlertDialogLayout initially reserves only the footer minimum.
                        available -= Math.max(0, buttons.getMeasuredHeight() - minimumHeight(buttons));
                    }
                    maxHeight = Math.min(maxHeight, Math.max(0, available));
                }
                int minViewport = Math.min(Extensions.dp2px(getContext(), 48),
                        Math.max(1, cap55));
                maxHeight = Math.max(maxHeight, minViewport);
                super.onMeasure(widthMeasureSpec,
                        MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(root, new NestedScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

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
        applyChrome(dialog);

        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            refinedBase.clear();
            contentSnippets.clear();
            filteredResults.clear();
            filteredResults.addAll(allResults);
            titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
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
                    feedback(R.string.refine_no_matches);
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
                    queryBox.setError(invalidRegexMessage(dialogContext, e));
                    InvalidRegexDialog.show(activity, e);
                    return;
                }
            }

            if (mode[0] == 1) {
                List<File> matched = new ArrayList<>();
                for (File f : scope) {
                    if (FileSearch.nameOrPathMatches(f, q, matchCase, regex)) matched.add(f);
                }
                if (matched.isEmpty()) {
                    feedback(R.string.refine_no_matches);
                    return;
                }
                applyRefinement(matched, null, filteredResults, refinedBase,
                        contentSnippets, titleText, adapter);
                dialog.dismiss();
                return;
            }

            ProgressManager pm = new ProgressManager(activity, true)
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
                activity.handler.post(() -> {
                    if (control.isCancelled()) return;
                    if (matched.isEmpty()) {
                        feedback(R.string.refine_no_matches);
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

    // Match AlertDialogLayout's minimum-height lookup through a one-child panel.
    private static int minimumHeight(View view) {
        if (view.getMinimumHeight() > 0) return view.getMinimumHeight();
        if (view instanceof ViewGroup group && group.getChildCount() == 1) {
            return minimumHeight(group.getChildAt(0));
        }
        return 0;
    }

    private static TextView smallLabel(Context context) {
        TextView label = new TextView(context);
        label.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        label.setTextColor(MaterialColors.getColor(label,
                com.google.android.material.R.attr.colorOnSurfaceVariant));
        AppFont.applyTo(label);
        return label;
    }

    private static void applyChrome(AlertDialog dialog) {
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        AppFont.applyTo(dialog.findViewById(android.R.id.message));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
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
        titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
        adapter.notifyDataSetChanged();
    }

    public void openSearchResultsInPane(File startDir, List<File> results, boolean isPane1) {
        lastSearchResults = results;
        lastSearchStartDir = startDir;
        lastSearchIsPane1 = isPane1;
        File[] resArray = results.toArray(new File[0]);
        activity.setCurrentFolder(startDir.getPath() + " - Search results", Arrays.asList(resArray));
        RecyclerView pane = activity.findViewById(isPane1 ? R.id.listViewPane1 : R.id.listViewPane2);
        MainFilesArrayAdapter adapter = new MainFilesArrayAdapter(activity, resArray, startDir, isPane1, false, null);
        adapter.setSearchResultsMode(true);
        pane.setAdapter(adapter);
    }

    private void executeZipSearch(File zipFile, String currentSubPath, String query,
            boolean subfolders, boolean mCase, boolean regex, String textInside,
            long minSize, long maxSize, boolean isPane1) {
        if (regex) {
            try {
                Pattern.compile(query, mCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
                return;
            }
        }

        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        android.content.Context dialogContext = builder.getContext();
        builder.setTitle(activity.rss.getString(R.string.searching));

        LinearLayout layout = new LinearLayout(dialogContext);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * activity.getResources().getDisplayMetrics().density + 0.5f);
        layout.setPadding(pad, pad / 2, pad, pad / 2);

        TextView folderView = new TextView(dialogContext);
        AppFont.applyTo(folderView);
        folderView.setEllipsize(TextUtils.TruncateAt.START);
        folderView.setSingleLine(true);
        folderView.setText(zipFile.getName() + (currentSubPath != null ? "!" + currentSubPath : ""));
        folderView.setTextSize(13);
        layout.addView(folderView);

        TextView checkingView = new TextView(dialogContext);
        AppFont.applyTo(checkingView);
        checkingView.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        checkingView.setSingleLine(true);
        checkingView.setText("...");
        checkingView.setTextSize(12);
        checkingView.setPadding(0, 8, 0, 8);
        layout.addView(checkingView);

        TextView countView = new TextView(dialogContext);
        countView.setText("Found: 0");
        countView.setTextSize(14);
        countView.setTypeface(null, Typeface.BOLD);
        AppFont.applyTo(countView);
        layout.addView(countView);

        TextView previewView = new TextView(dialogContext);
        AppFont.applyTo(previewView);
        previewView.setTextSize(12);
        previewView.setMaxLines(5);
        previewView.setEllipsize(TextUtils.TruncateAt.END);
        previewView.setPadding(0, 8, 0, 0);
        layout.addView(previewView);

        builder.setView(layout);
        builder.setCancelable(false);

        boolean[] cancelled = {false};
        boolean[] stopped = {false};

        builder.setPositiveButton("Stop", (d, which) -> {
            stopped[0] = true;
            cancelled[0] = true;
        });

        builder.setNegativeButton(android.R.string.cancel, (d, which) -> {
            cancelled[0] = true;
        });

        AlertDialog progressDialog = builder.create();
        progressDialog.show();
        DialogUtil.keepButtonsHorizontal(progressDialog);
        applyChrome(progressDialog);

        List<String> matchedNames = new ArrayList<>();
        long[] lastUiUpdate = {0};

        AppExecutors.io().execute(() -> {
            List<ZipEntryInfo> results = FileSearch.searchZipEntries(zipFile, currentSubPath, query,
                    subfolders, mCase, regex, textInside, minSize, maxSize,
                    new FileSearch.SearchCallback() {
                        @Override
                        public void onFolderEntered(File folder) {
                            long now = System.currentTimeMillis();
                            if (now - lastUiUpdate[0] > 100) {
                                lastUiUpdate[0] = now;
                                String path = folder.getPath();
                                activity.handler.post(() -> folderView.setText(path));
                            }
                        }

                        @Override
                        public void onFileChecking(File file) {
                            long now = System.currentTimeMillis();
                            if (now - lastUiUpdate[0] > 100) {
                                lastUiUpdate[0] = now;
                                String name = file.getName();
                                activity.handler.post(() -> checkingView.setText(name));
                            }
                        }

                        @Override
                        public void onFileFound(File file, int totalFound) {
                            synchronized (matchedNames) {
                                if (matchedNames.size() < 10) {
                                    matchedNames.add(file.getName());
                                } else {
                                    matchedNames.remove(0);
                                    matchedNames.add(file.getName());
                                }
                                StringBuilder sb = new StringBuilder();
                                for (String n : matchedNames) {
                                    if (sb.length() > 0) sb.append("\n");
                                    sb.append("• ").append(n);
                                }
                                String preview = sb.toString();
                                activity.handler.post(() -> {
                                    countView.setText("Found: " + totalFound);
                                    previewView.setText(preview);
                                });
                            }
                        }

                        @Override
                        public boolean isCancelled() {
                            return cancelled[0];
                        }
                    });

            activity.handler.post(() -> {
                try {
                    progressDialog.dismiss();
                } catch (Exception ignored) {
                }

                if (cancelled[0] && !stopped[0]) {
                    return;
                }

                if (results.isEmpty()) {
                    feedback(R.string.no_files_found);
                } else {
                    lastZipResults = results;
                    lastZipFile = zipFile;
                    lastZipSubPath = currentSubPath;
                    lastSearchIsPane1 = isPane1;
                    showZipSearchResultsDialog(zipFile, currentSubPath, results, isPane1);
                }
            });
        });
    }

    public void showZipSearchResultsDialog(File zipFile, String currentSubPath, List<ZipEntryInfo> results, boolean isPane1) {
        lastZipResults = results;
        lastZipFile = zipFile;
        lastZipSubPath = currentSubPath;
        lastSearchIsPane1 = isPane1;
        lastSearchType = SearchType.ZIP;

        List<ZipEntryInfo> allResults = new ArrayList<>(results);
        List<ZipEntryInfo> filteredResults = new ArrayList<>(results);

        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(16);
        header.setPadding(pad, pad, pad, dp(8));

        TextView titleText = new TextView(dialogContext);
        titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
        titleText.setTextSize(18);
        titleText.setTypeface(null, Typeface.BOLD);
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
            AppFont.applyTo(searchInput);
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

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, true);

        MaterialButton clearBtn = UiButtons.create(dialogContext, R.string.clear, 0, UiButtons.Variant.TEXT);
        UiButtons.configureCompactPill(clearBtn);
        UiButtons.applyErrorStyle(clearBtn, false);
        bottomBar.addView(clearBtn);

        MaterialButton closeBtn = UiButtons.create(dialogContext, R.string.close, 0, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(closeBtn);
        bottomBar.addView(closeBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setView(root)
                .create();

        activeSearchDialog = dialog;
        shouldRestoreSearchDialogOnResume = true;

        dialog.setOnDismissListener(d -> {
            if (activeSearchDialog == dialog) {
                activeSearchDialog = null;
            }
        });

        clearBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            searchResultsScrollState = null;
            clearLastSearchResults();
            dialog.dismiss();
        });

        closeBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            if (list.getLayoutManager() != null) {
                searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
            }
            dialog.dismiss();
        });

        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(8), dp(16), dp(8));

                ImageView icon = new ImageView(dialogContext);
                LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(28), dp(28));
                icon.setLayoutParams(iconLp);
                icon.setImageResource(R.drawable.baseline_search_24);
                row.addView(icon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                textLp.setMarginStart(dp(12));
                textCol.setLayoutParams(textLp);

                TextView title = new TextView(dialogContext);
                title.setTextSize(14);
                title.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(title);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                textCol.addView(title);

                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                sub.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.START);
                textCol.addView(sub);

                row.addView(textCol);
                return new RecyclerView.ViewHolder(row) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                ZipEntryInfo entry = filteredResults.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                ImageView icon = (ImageView) row.getChildAt(0);
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);

                title.setText(entry.getName());
                sub.setText(entry.getFullPath());
                icon.setColorFilter(null);
                icon.setImageDrawable(
                        FileIconSpec.forPath(entry.getName(), entry.isDirectory(), activity.theme).drawable(dialogContext));

                row.setOnClickListener(v -> {
                    if (list.getLayoutManager() != null) {
                        searchResultsScrollState = list.getLayoutManager().onSaveInstanceState();
                    }
                    if (entry.isDirectory()) {
                        activity.clearGreen(isPane1);
                        activity.setSelectedPane(isPane1 ? 1 : 2);
                        activity.loadZipFolderInPane(entry.getZipFile(), entry.getFullPath(), isPane1, false);
                    } else {
                        MainFilesArrayAdapter a = activity.getCurrentFilesAdapter();
                        if (a == null) a = activity.paneFilesAdapter(isPane1);
                        if (a != null && a.getFileOperations() != null) {
                            a.getFileOperations().handleZipEntryClick(entry);
                        }
                    }
                });
            }

            @Override
            public int getItemCount() {
                return filteredResults.size();
            }
        };
        list.setAdapter(adapter);

        if (searchInput != null) searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                filteredResults.clear();
                for (ZipEntryInfo entry : allResults) {
                    if (q.isEmpty() || entry.getName().toLowerCase(Locale.ROOT).contains(q)
                            || entry.getFullPath().toLowerCase(Locale.ROOT).contains(q)) {
                        filteredResults.add(entry);
                    }
                }
                titleText.setText(activity.getString(R.string.search_results_count, filteredResults.size()));
                adapter.notifyDataSetChanged();
            }
        });

        if (searchResultsScrollState != null) {
            list.post(() -> {
                if (list.getLayoutManager() != null && searchResultsScrollState != null) {
                    list.getLayoutManager().onRestoreInstanceState(searchResultsScrollState);
                }
            });
        }

        activity.dialogUtil.styleAlertDialog(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.94f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    public void showFindInFilesDialog() {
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
        if (targetFile == null) {
            feedback(R.string.find_needs_folder);
            return;
        }
        File startDir = targetFile;
        MaterialAlertDialogBuilder builder = BaseDialog.builder(activity);
        Context dialogContext = builder.getContext();
        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * dialogContext.getResources().getDisplayMetrics().density + 0.5f);
        root.setPadding(pad, pad / 2, pad, 0);
        TextInputLayout box = MpFields.outlinedText(
                dialogContext, activity.getString(R.string.text_to_find), null, false);
        EditText queryInput = box.getEditText();
        if (queryInput != null) {
            queryInput.setInputType(InputType.TYPE_CLASS_TEXT);
            MpFields.allowLongText(box);
            AppFont.applyTo(queryInput);
        }
        root.addView(box);
        MaterialCheckBox cbSubfolders = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.search_subfolders), true, null);
        root.addView(cbSubfolders);
        MaterialCheckBox cbCase = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.match_case), false, null);
        MaterialCheckBox cbRegex = MpFields.checkBox(dialogContext,
                dialogContext.getString(R.string.regex), false, null);
        root.addView(cbCase);
        root.addView(cbRegex);
        TextView scope = new TextView(dialogContext);
        scope.setText(startDir.getPath());
        scope.setTextSize(12);
        AppFont.applyTo(scope);
        root.addView(scope);
        AlertDialog findDialog = builder
                .setTitle(activity.getString(R.string.find_in_files))
                .setView(KeyboardUtil.boundedScroll(dialogContext, root))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.search_go, null)
                .create();
        KeyboardUtil.focusOnShow(findDialog, queryInput, false);
        findDialog.show();
        applySearchDialogWidth(findDialog);
        DialogUtil.keepButtonsHorizontal(findDialog);
        findDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            box.setError(null);
            String q = queryInput.getText() == null ? "" : queryInput.getText().toString();
            if (q.isEmpty()) {
                box.setError(activity.getString(R.string.search_query_needed));
                return;
            }
            boolean matchCase = cbCase.isChecked();
            boolean regex = cbRegex.isChecked();
            if (regex) {
                try {
                    Pattern.compile(q, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException e) {
                    box.setError(invalidRegexMessage(activity, e));
                    InvalidRegexDialog.show(activity, e);
                    return;
                }
            }
            findDialog.dismiss();
            runFindInFiles(startDir, q, cbSubfolders.isChecked(), matchCase, regex);
        });
    }

    private void runFindInFiles(File startDir, String query, boolean subfolders, boolean matchCase, boolean regex) {
        if (regex) {
            try {
                Pattern.compile(query, matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
                return;
            }
        }
        ProgressManager pm = new ProgressManager(activity, true)
                .setOperation(R.string.find_in_files)
                .setText(activity.rss.getString(R.string.searching))
                .setCancellable(true)
                .setHideable(false)
                .show();
        Future<?> future = AppExecutors.io().submit(() -> {
            List<ContentHit> hits;
            try {
                hits = FileSearch.findInFiles(startDir, query, subfolders, matchCase, regex,
                        new FileSearch.Progress() {
                            @Override
                            public void onProgress(int scanned) {
                                if (scanned % 50 == 0) {
                                    pm.setText(scanned + " files…");
                                }
                            }

                            @Override
                            public boolean isCancelled() {
                                return pm.isCancelling() || Thread.currentThread().isInterrupted();
                            }
                        });
            } finally {
                pm.onFinished();
                pm.dismiss();
            }
            activity.handler.post(() -> {
                if (pm.isCancelling() || activity.isFinishing() || activity.isDestroyed()) return;
                if (hits.isEmpty()) {
                    feedback(R.string.no_files_found);
                    return;
                }
                showContentHitsDialog(hits, query, regex, matchCase);
            });
        });
        pm.bindFuture(future);
    }

    public void showXmlSearchDialog() {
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
        if (lastXmlQuery != null && !lastXmlQuery.isEmpty()) {
            queryInput.setText(lastXmlQuery);
            queryInput.setSelection(lastXmlQuery.length());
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
            if (types[i] == lastXmlSearchType) {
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
        typeLp.topMargin = dp(8);
        root.addView(typeLayout, typeLp);

        LinearLayout optionsRow1 = new LinearLayout(dialogContext);
        optionsRow1.setOrientation(LinearLayout.HORIZONTAL);
        MaterialCheckBox cbId2Name = new MaterialCheckBox(dialogContext);
        cbId2Name.setText(R.string.xml_search_id2name);
        cbId2Name.setChecked(lastXmlId2Name);
        cbId2Name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(cbId2Name);

        MaterialCheckBox cbMatchCase = new MaterialCheckBox(dialogContext);
        cbMatchCase.setText(R.string.match_case);
        cbMatchCase.setChecked(lastXmlMatchCase);
        cbMatchCase.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow1.addView(cbMatchCase);
        root.addView(optionsRow1);

        LinearLayout optionsRow2 = new LinearLayout(dialogContext);
        optionsRow2.setOrientation(LinearLayout.HORIZONTAL);
        MaterialCheckBox cbRegex = new MaterialCheckBox(dialogContext);
        cbRegex.setText(R.string.translation_regex);
        cbRegex.setChecked(lastXmlRegex);
        cbRegex.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        optionsRow2.addView(cbRegex);

        MaterialCheckBox cbSubfolders = new MaterialCheckBox(dialogContext);
        cbSubfolders.setText(R.string.search_subfolders);
        cbSubfolders.setChecked(lastXmlSubfolders);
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
        applyChrome(xmlDialog);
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
                    box.setError(invalidRegexMessage(activity, e));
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
            lastXmlSearchType = options.type;
            lastXmlId2Name = options.id2Name;
            lastXmlMatchCase = options.matchCase;
            lastXmlRegex = options.regex;
            lastXmlSubfolders = options.searchSubfolders;
            xmlDialog.dismiss();
            runXmlSearch(searchTarget, q, options);
        });
    }

    private void runXmlSearch(File searchTarget, String query, XmlSearchOptions options) {
        if (options.regex) {
            try {
                Pattern.compile(query, options.matchCase ? 0 : Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                feedbackInvalidRegex(e);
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
                    feedback(R.string.xml_search_cancelled);
                    return;
                }
                if (hits.isEmpty()) {
                    feedback(R.string.no_files_found);
                    return;
                }
                lastXmlHits = hits;
                lastXmlQuery = query;
                lastXmlRegex = options.regex;
                lastXmlMatchCase = options.matchCase;
                lastSearchType = SearchType.XML;
                showContentHitsDialog(hits, query, options.regex, options.matchCase);
            });
        });
        pm.bindFuture(future);
    }

    private static class XmlFileGroup {
        final String displayName;
        final String fileName;
        final String directoryPath;
        final List<ContentHit> hits = new ArrayList<>();

        XmlFileGroup(String displayName) {
            this.displayName = displayName;
            int lastSlash = displayName.lastIndexOf('/');
            if (lastSlash >= 0) {
                this.fileName = displayName.substring(lastSlash + 1);
                this.directoryPath = "/" + displayName.substring(0, lastSlash);
            } else {
                this.fileName = displayName;
                this.directoryPath = "/";
            }
        }
    }

    private void showContentHitsDialog(List<ContentHit> hits, String query, boolean regex, boolean matchCase) {
        LinkedHashMap<String, XmlFileGroup> groupsMap = new LinkedHashMap<>();
        for (ContentHit hit : hits) {
            String path = (hit.displayPath() != null && !hit.displayPath().isEmpty()) ? hit.displayPath() : hit.file().getName();
            XmlFileGroup group = groupsMap.get(path);
            if (group == null) {
                group = new XmlFileGroup(path);
                groupsMap.put(path, group);
            }
            group.hits.add(hit);
        }
        List<XmlFileGroup> allGroups = new ArrayList<>(groupsMap.values());
        List<XmlFileGroup> filteredGroups = new ArrayList<>(allGroups);

        MaterialAlertDialogBuilder builder = activity.dialogUtil.getDialogBuilder();
        Context dialogContext = builder.getContext();

        LinearLayout root = new LinearLayout(dialogContext);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout header = new LinearLayout(dialogContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int pad = dp(16);
        header.setPadding(pad, pad, pad, dp(8));

        TextView titleText = new TextView(dialogContext);
        titleText.setText(activity.getString(R.string.search_results_count, filteredGroups.size()));
        titleText.setTextSize(18);
        titleText.setTypeface(null, Typeface.BOLD);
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
            AppFont.applyTo(searchInput);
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

        ResponsiveButtonBar bottomBar = UiButtons.createResponsiveBar(dialogContext, true);

        MaterialButton clearBtn = UiButtons.create(dialogContext, R.string.clear, 0, UiButtons.Variant.TEXT);
        UiButtons.configureCompactPill(clearBtn);
        UiButtons.applyErrorStyle(clearBtn, false);
        bottomBar.addView(clearBtn);

        MaterialButton closeBtn = UiButtons.create(dialogContext, R.string.close, 0, UiButtons.Variant.TONAL);
        UiButtons.configureCompactPill(closeBtn);
        bottomBar.addView(closeBtn);

        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = builder
                .setView(root)
                .create();

        clearBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            lastXmlHits = null;
            lastXmlQuery = null;
            dialog.dismiss();
        });

        closeBtn.setOnClickListener(v -> {
            shouldRestoreSearchDialogOnResume = false;
            dialog.dismiss();
        });

        activeSearchDialog = dialog;
        shouldRestoreSearchDialogOnResume = true;

        dialog.setOnDismissListener(d -> {
            if (activeSearchDialog == dialog) {
                activeSearchDialog = null;
            }
        });
        RecyclerView.Adapter<?> adapter = new RecyclerView.Adapter<>() {
            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout row = new LinearLayout(dialogContext);
                row.setLayoutParams(new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int pad = (int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f);
                row.setPadding(pad, dp(8), pad, dp(8));

                ImageView icon = new ImageView(dialogContext);
                int iconSize = (int) (24 * activity.getResources().getDisplayMetrics().density + 0.5f);
                LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(iconSize, iconSize);
                iconParams.rightMargin = (int) (12 * activity.getResources().getDisplayMetrics().density + 0.5f);
                icon.setLayoutParams(iconParams);
                icon.setImageResource(R.drawable.code_24px);
                icon.setColorFilter(0xFF3860AF);
                row.addView(icon);

                LinearLayout textCol = new LinearLayout(dialogContext);
                textCol.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                textCol.setLayoutParams(colParams);

                TextView title = new TextView(dialogContext);
                title.setTextSize(14);
                title.setTypeface(null, Typeface.BOLD);
                AppFont.applyTo(title);
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.MIDDLE);

                TextView sub = new TextView(dialogContext);
                sub.setTextSize(12);
                sub.setTextColor(com.google.android.material.color.MaterialColors.getColor(
                        sub, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY));
                AppFont.applyTo(sub);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.START);

                textCol.addView(title);
                textCol.addView(sub);
                row.addView(textCol);

                return new RecyclerView.ViewHolder(row) {
                };
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                XmlFileGroup group = filteredGroups.get(position);
                LinearLayout row = (LinearLayout) holder.itemView;
                LinearLayout textCol = (LinearLayout) row.getChildAt(1);
                TextView title = (TextView) textCol.getChildAt(0);
                TextView sub = (TextView) textCol.getChildAt(1);

                String countSuffix = group.hits.size() > 1 ? " (" + group.hits.size() + ")" : "";
                title.setText(group.fileName + countSuffix);
                sub.setText(group.directoryPath);

                row.setOnClickListener(v -> {
                    if (!group.hits.isEmpty()) {
                        openContentHit(group.hits.get(0), query, regex, matchCase);
                    }
                });
            }

            @Override
            public int getItemCount() {
                return filteredGroups.size();
            }
        };
        list.setAdapter(adapter);

        if (searchInput != null) searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                filteredGroups.clear();
                for (XmlFileGroup g : allGroups) {
                    if (q.isEmpty() || g.fileName.toLowerCase(Locale.ROOT).contains(q)
                            || g.directoryPath.toLowerCase(Locale.ROOT).contains(q)) {
                        filteredGroups.add(g);
                    }
                }
                titleText.setText(activity.getString(R.string.search_results_count, filteredGroups.size()));
                adapter.notifyDataSetChanged();
            }
        });

        activity.dialogUtil.styleAlertDialog(dialog);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    (int) (activity.getResources().getDisplayMetrics().widthPixels * 0.94f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void openContentHit(ContentHit hit, String query, boolean regex, boolean matchCase) {
        AppExecutors.io().execute(() -> {
            try {
                File target = hit.file();
                File readableTarget = PrivilegeManager.Staging.ensureReadable(activity, target);
                String entryPath = hit.displayPath();
                Intent intent = new Intent(activity, TextEditorActivity.class);
                String searchQuery = query;
                boolean isRegex = regex;
                if (!isRegex && (query.contains("*") || query.contains("?"))) {
                    Pattern p = FileSearch.compilePattern(query, matchCase, false);
                    if (p != null) {
                        searchQuery = p.pattern();
                        isRegex = true;
                    }
                }
                intent.putExtra("search", searchQuery);
                intent.putExtra("searchRegex", isRegex);
                intent.putExtra("searchMatchCase", matchCase);

                boolean isArchive = readableTarget.isFile() && (target.getName().toLowerCase().endsWith(".apk")
                        || target.getName().toLowerCase().endsWith(".zip"))
                        && entryPath != null && !entryPath.isEmpty() && !entryPath.equals(target.getName());

                if (isArchive) {
                    // ZipCompat resolves the entry by the browsed name with the
                    // archive's legacy charset applied; java.util.zip's decode
                    // would miss legacy Chinese entries entirely.
                    try {
                        File cacheDir = new File(activity.getCacheDir(), "xml_search_" + System.currentTimeMillis());
                        cacheDir.mkdirs();
                        String entryFileName = new File(entryPath).getName();
                        File tempFile = new File(cacheDir, entryFileName);
                        try (InputStream is = ZipCompat.openEntry(readableTarget, entryPath);
                             FileOutputStream fos = new FileOutputStream(tempFile)) {
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = is.read(buf)) != -1) fos.write(buf, 0, n);
                        }

                        intent.putExtra("path", tempFile.getAbsolutePath());
                        intent.putExtra("zf", target.getAbsolutePath());
                        intent.putExtra("zipEntryPath", entryPath);

                        boolean isAxml = false;
                        try (InputStream is = new FileInputStream(tempFile)) {
                            isAxml = FileUtils.isAxml(is);
                        }
                        if (isAxml) {
                            intent.putExtra("axml", true);
                            try {
                                File tmpRss = new File(cacheDir, "resources.arsc");
                                try (InputStream ris = ZipCompat.openEntry(readableTarget, "resources.arsc");
                                     FileOutputStream rfos = new FileOutputStream(tmpRss)) {
                                    byte[] buf = new byte[8192];
                                    int n;
                                    while ((n = ris.read(buf)) != -1) rfos.write(buf, 0, n);
                                }
                                // rssPath alone is enough: the editor parses the
                                // resource table and decodes the entry itself.
                                intent.putExtra("rssPath", tmpRss.getAbsolutePath());
                            } catch (IOException ignored) {
                                // archives without resources.arsc still open
                            }
                        }
                    } catch (IOException e) {
                        return;
                    }
                } else {
                    File file = readableTarget;
                    intent.putExtra("path", file.getAbsolutePath());
                    if (!file.getAbsolutePath().equals(target.getAbsolutePath())) {
                        intent.putExtra("rootOriginalPath", target.getAbsolutePath());
                    }
                    boolean isAxml = false;
                    boolean isAbx = false;
                    try (InputStream is = FileUtils.getInputStream(file)) {
                        isAbx = FileUtils.isAbx(is);
                    } catch (Exception ignored) {}
                    if (!isAbx) {
                        try (InputStream is = FileUtils.getInputStream(file)) {
                            isAxml = FileUtils.isAxml(is);
                        } catch (Exception ignored) {}
                    }
                    // Flags only: the editor decodes ABX/AXML itself from the
                    // file; pre-decoded text can exceed the intent/binder size
                    // limit on big files (see FileOpener.handleFileClick).
                    if (isAbx) {
                        intent.putExtra("abx", true);
                    } else if (isAxml) {
                        intent.putExtra("axml", true);
                    }
                }
                AppExecutors.runOnUiIfAlive(activity, () -> activity.startActivityForResult(intent, 757));
            } catch (Exception e) {
                new ErrorUtil(activity).showError(e);
            }
        });
    }

    private int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }
}
