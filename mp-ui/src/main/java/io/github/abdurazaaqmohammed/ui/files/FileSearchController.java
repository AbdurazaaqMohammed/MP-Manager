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

/**
 * File search + find-in-files dialogs extracted from MainActivity.
 * Matching/scanning math lives in domain.files.FileSearch.
 */
public class FileSearchController {


    final MainActivity activity;
    final FileSearchCriteriaDialogs criteriaDialogs;
    final FileSearchDialogChrome dialogChrome;
    public final FileSearchResultsDialogs resultsDialogs;
    final FileSearchZipResultsDialogs zipResultsDialogs;
    private final FileSearchEngines engines;
    private final FileSearchFindInFilesDialogs findInFiles;
    private final XmlSearchDialogs xmlDialogs;
    private final FileSearchDialogUi dialogUi;
    List<File> lastSearchResults = null;
    File lastSearchStartDir = null;
    boolean lastSearchIsPane1 = true;
    Parcelable searchResultsScrollState = null;

    List<ZipEntryInfo> lastZipResults = null;
    File lastZipFile = null;
    String lastZipSubPath = null;

    List<ContentHit> lastXmlHits = null;
    String lastXmlQuery = null;
    boolean lastXmlRegex = false;
    boolean lastXmlMatchCase = false;
    XmlSearchType lastXmlSearchType = XmlSearchType.XML;
    boolean lastXmlId2Name = false;
    boolean lastXmlSubfolders = true;
    enum SearchType { NONE, REGULAR, ZIP, XML }
    SearchType lastSearchType = SearchType.NONE;

    public boolean hasSearchResults() {
        return (lastSearchType == SearchType.REGULAR && lastSearchResults != null && !lastSearchResults.isEmpty())
                || (lastSearchType == SearchType.ZIP && lastZipResults != null && !lastZipResults.isEmpty())
                || (lastSearchType == SearchType.XML && lastXmlHits != null && !lastXmlHits.isEmpty());
    }

    public File getLastSearchStartDir() {
        return lastSearchStartDir != null ? lastSearchStartDir : lastZipFile;
    }

    AlertDialog activeSearchDialog = null;
    boolean shouldRestoreSearchDialogOnResume = false;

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
            zipResultsDialogs.showZipSearchResultsDialog(lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchType == SearchType.REGULAR && lastSearchResults != null && !lastSearchResults.isEmpty()) {
            resultsDialogs.showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        } else if (lastXmlHits != null && !lastXmlHits.isEmpty()) {
            showContentHitsDialog(lastXmlHits, lastXmlQuery, lastXmlRegex, lastXmlMatchCase);
        } else if (lastZipResults != null && !lastZipResults.isEmpty()) {
            zipResultsDialogs.showZipSearchResultsDialog(lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchResults != null && !lastSearchResults.isEmpty()) {
            resultsDialogs.showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        }
    }

    public FileSearchController(MainActivity activity) {
        this.activity = activity;
        this.criteriaDialogs = new FileSearchCriteriaDialogs(this);
        this.dialogChrome = new FileSearchDialogChrome(this);
        this.resultsDialogs = new FileSearchResultsDialogs(this);
        this.zipResultsDialogs = new FileSearchZipResultsDialogs(this);
        this.engines = new FileSearchEngines(this);
        this.findInFiles = new FileSearchFindInFilesDialogs(this);
        this.xmlDialogs = new XmlSearchDialogs(this);
        this.dialogUi = new FileSearchDialogUi(this);
    }

    void feedback(CharSequence message) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        MpFeedback.show(activity, message, activity.findViewById(R.id.bottomBar));
    }

    void feedback(@androidx.annotation.StringRes int resId) {
        feedback(activity.getString(resId));
    }

    // Build the field error text for an invalid regex pattern.
    static String invalidRegexMessage(Context context, PatternSyntaxException e) {
        return e.getIndex() >= 0
                ? context.getString(R.string.invalid_regex_at_index, e.getIndex())
                : context.getString(R.string.invalid_regex);
    }

    // Show the invalid regex error when no field is available.
    void feedbackInvalidRegex(PatternSyntaxException e) {
        feedback(invalidRegexMessage(activity, e));
        InvalidRegexDialog.show(activity, e);
    }

    /** Where a search runs: the current folder, the selection, or the folder minus the selection. */
    enum SearchScope { CURRENT, SELECTED, EXCLUDE_SELECTED }

    public void showSearchDialog() {
        List<File> selected = selectedSearchItems();
        if (selected.isEmpty()) {
            dialogUi.showSearchDialogUi(SearchScope.CURRENT, Collections.emptyList());
            return;
        }
        CharSequence[] options = {
                activity.getString(R.string.search_scope_selected),
                activity.getString(R.string.search_scope_exclude)
        };
        AlertDialog picker = DialogUtil.showStyled(BaseDialog.builder(activity)
                .setTitle(R.string.search_scope_title)
                .setSingleChoiceItems(options, 0, (d, which) -> {
                    d.dismiss();
                    dialogUi.showSearchDialogUi(which == 0 ? SearchScope.SELECTED : SearchScope.EXCLUDE_SELECTED,
                            selected);
                })
                .setNegativeButton(android.R.string.cancel, null));
    }

    /** Selected rows of the current pane, or an empty list when nothing is selected. */
    private List<File> selectedSearchItems() {
        RecyclerView pane = activity.getCurrentPane();
        RecyclerView.Adapter<?> rawAdapter = pane == null ? null : pane.getAdapter();
        if (!(rawAdapter instanceof MainFilesArrayAdapter adapter)
                || adapter.isInZip || !adapter.isMultiSelectMode()) {
            return Collections.emptyList();
        }
        List<File> out = new ArrayList<>();
        for (Object item : adapter.getSelectedFiles()) {
            if (item instanceof File file) out.add(file);
        }
        return out;
    }


    private void executeSearch(String query, boolean subfolders, boolean mCase, boolean regex,
            String textInside, long minSize, long maxSize) {
        NameMatchMode mode = regex ? NameMatchMode.REGEX
                : (query != null && (query.contains("*") || query.contains("?"))
                   ? NameMatchMode.WILDCARD : NameMatchMode.CONTAINS);
        executeSearch(new SearchCriteria(
                query, mode, subfolders, mCase, textInside, regex,
                minSize, maxSize, false, -1L, -1L, true, FileSearch.MAX_HITS),
                SearchScope.CURRENT, Collections.emptyList());
    }


    void executeSearch(SearchCriteria criteria, SearchScope scope, List<File> selected) {
        engines.executeSearch(criteria, scope, selected);
    }

    public void showFindInFilesDialog() {
        findInFiles.showFindInFilesDialog();
    }




    void showContentHitsDialog(List<ContentHit> hits, String query, boolean regex, boolean matchCase) {
        FileSearchFilterDialogHelper.showContentHitsDialog(this, hits, query, regex, matchCase);
    }

    public void showXmlSearchDialog() {
        xmlDialogs.showXmlSearchDialog();
    }

    void openContentHit(ContentHit hit, String query, boolean regex, boolean matchCase) {
        xmlDialogs.openContentHit(hit, query, regex, matchCase);
    }

    int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }
}
