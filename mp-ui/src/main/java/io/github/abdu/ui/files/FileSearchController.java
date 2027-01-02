package io.github.abdu.ui.files;

import android.content.Context;
import android.os.Parcelable;

import androidx.appcompat.app.AlertDialog;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.regex.PatternSyntaxException;

import io.github.abdu.domain.files.ContentHit;
import io.github.abdu.domain.files.FileSearch;
import io.github.abdu.domain.files.FileSearch.NameMatchMode;
import io.github.abdu.domain.files.FileSearch.SearchCriteria;
import io.github.abdu.domain.files.XmlSearchOptions.XmlSearchType;
import io.github.abdu.domain.files.ZipEntryInfo;
import io.github.abdu.ui.common.components.MpFeedback;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdu.ui.main.MainActivity;
import io.github.abdurazaaqmohammed.MPManager.R;

/**
 * File search + find-in-files dialogs extracted from MainActivity.
 * Matching/scanning math lives in domain.files.FileSearch.
 */
public class FileSearchController {

    final MainActivity activity;
    final FileSearchDialogChrome dialogChrome;
    final FileSearchResultsDialogs resultsDialogs;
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
            FileSearchContentHitsOps.showContentHitsDialog(this, lastXmlHits, lastXmlQuery, lastXmlRegex, lastXmlMatchCase);
        } else if (lastSearchType == SearchType.ZIP && lastZipResults != null && !lastZipResults.isEmpty()) {
            FileSearchZipOps.showZipSearchResultsDialog(this, lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchType == SearchType.REGULAR && lastSearchResults != null && !lastSearchResults.isEmpty()) {
            resultsDialogs.showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        } else if (lastXmlHits != null && !lastXmlHits.isEmpty()) {
            FileSearchContentHitsOps.showContentHitsDialog(this, lastXmlHits, lastXmlQuery, lastXmlRegex, lastXmlMatchCase);
        } else if (lastZipResults != null && !lastZipResults.isEmpty()) {
            FileSearchZipOps.showZipSearchResultsDialog(this, lastZipFile, lastZipSubPath, lastZipResults, lastSearchIsPane1);
        } else if (lastSearchResults != null && !lastSearchResults.isEmpty()) {
            resultsDialogs.showSearchResultsDialog(lastSearchStartDir, lastSearchResults, lastSearchIsPane1);
        }
    }

    public FileSearchController(MainActivity activity) {
        this.activity = activity;
        this.dialogChrome = new FileSearchDialogChrome(this);
        this.resultsDialogs = new FileSearchResultsDialogs(this);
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

    // --- Delegates to satellites; signatures kept for callers and androidTest reflection. ---

    public void showSearchDialog() { FileSearchCriteriaOps.showSearchDialog(this); }

    public void showSearchResultsDialog(File startDir, List<File> results, boolean isPane1) {
        resultsDialogs.showSearchResultsDialog(startDir, results, isPane1);
    }

    public void openSearchResultsInPane(File startDir, List<File> results, boolean isPane1) {
        resultsDialogs.openSearchResultsInPane(startDir, results, isPane1);
    }

    public void showZipSearchResultsDialog(File zipFile, String currentSubPath,
            List<ZipEntryInfo> results, boolean isPane1) {
        FileSearchZipOps.showZipSearchResultsDialog(this, zipFile, currentSubPath, results, isPane1);
    }

    public void showFindInFilesDialog() { FileSearchFindOps.showFindInFilesDialog(this); }

    public void showXmlSearchDialog() { FileSearchXmlOps.showXmlSearchDialog(this); }

    void showContentHitsDialog(List<ContentHit> hits, String query, boolean regex, boolean matchCase) {
        FileSearchContentHitsOps.showContentHitsDialog(this, hits, query, regex, matchCase);
    }

    private void executeSearch(String query, boolean subfolders, boolean mCase, boolean regex,
            String textInside, long minSize, long maxSize) {
        FileSearchScanOps.executeSearch(this, new SearchCriteria(query,
                regex ? NameMatchMode.REGEX
                        : (query != null && (query.contains("*") || query.contains("?")))
                                ? NameMatchMode.WILDCARD : NameMatchMode.CONTAINS,
                subfolders, mCase, textInside, regex, minSize, maxSize, false, -1L, -1L, true,
                FileSearch.MAX_HITS), SearchScope.CURRENT, Collections.emptyList());
    }

    int dp(int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }
}
