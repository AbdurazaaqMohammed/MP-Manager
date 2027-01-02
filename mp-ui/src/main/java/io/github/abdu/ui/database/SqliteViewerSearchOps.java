package io.github.abdu.ui.database;

import io.github.abdu.util.misc.AppExecutors;

// SqliteViewerActivity debounced filter search. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerSearchOps {

    private SqliteViewerSearchOps() {
    }

    static void scheduleSearch(final SqliteViewerActivity host, String value) {
        if (host.pendingSearch != null) AppExecutors.mainHandler().removeCallbacks(host.pendingSearch);
        String next = value == null ? "" : value.trim();
        if (next.equals(host.filter)) return;
        host.pendingSearch = () -> {
            if (next.equals(host.filter)) return;
            host.filter = next;
            host.pageIndex = 0;
            host.loadPage();
        };
        AppExecutors.mainHandler().postDelayed(host.pendingSearch, 320);
    }
}
