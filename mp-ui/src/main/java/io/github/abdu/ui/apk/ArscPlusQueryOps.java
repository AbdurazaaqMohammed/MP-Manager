// ArscEditorPlusActivity search execution and querier entry point. Bodies move verbatim from ArscEditorPlusActivity.
package io.github.abdu.ui.apk;

import io.github.abdu.app.UiPortsFiles;
import io.github.abdu.domain.editor.arsc.ArscDataPort;
import io.github.abdu.util.misc.AppExecutors;
import io.github.abdu.ui.common.util.InvalidRegexDialog;
import io.github.abdurazaaqmohammed.MPManager.R;

import java.util.List;
import java.util.regex.PatternSyntaxException;

public final class ArscPlusQueryOps {

    private ArscPlusQueryOps() {
    }

    public static void runSearch(ArscEditorPlusActivity host) {
        if (host.data == null) return;
        final String query = host.lastSearchQuery == null ? "" : host.lastSearchQuery;
        final String type = host.lastSearchType == null ? host.getString(R.string.string) : host.lastSearchType;
        final String path = host.lastSearchPath == null ? "" : host.lastSearchPath;
        final boolean subfolders = host.lastSearchSubfolders;
        final boolean matchCase = host.lastMatchCase;
        final boolean regex = host.lastIsRegex;
        ArscPlusFeedbackOps.feedback(host, R.string.arsc_searching);
        AppExecutors.io().execute(() -> {
            final String[] SEARCH_TYPES = ArscPlusSearchPageOps.buildSearchTypes(host);
            List<ArscDataPort.SearchHit> hits;
            try {
                hits = host.data.search(query, type, path, subfolders, matchCase, regex, SEARCH_TYPES);
            } catch (PatternSyntaxException e) {
                // Show the pattern error instead of zero results.
                AppExecutors.runOnUiIfAlive(host,
                        () -> InvalidRegexDialog.show(host, e));
                return;
            }
            AppExecutors.runOnUiIfAlive(host, () -> {
                host.searchAdapter.setHits(hits);
                ArscPlusSearchPageOps.updateSearchInfo(host);
                ArscPlusFeedbackOps.feedback(host, host.getString(R.string.x_results, hits.size()));
            });
        });
    }

    public static void querierStringSearch(ArscEditorPlusActivity host, String query) {
        host.lastSearchQuery = query == null ? "" : query;
        host.lastSearchType = host.getString(R.string.string);
        host.lastSearchPath = "";
        if (!host.lastSearchQuery.trim().isEmpty()) {
            UiPortsFiles.searchHistoryStore().push("arsc_plus_search_history", host.lastSearchQuery);
        }
        ArscPlusChromeOps.selectPage(host, 2);
        runSearch(host);
    }
}
