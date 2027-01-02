package io.github.abdu.ui.database;

import android.os.Bundle;

import androidx.annotation.Nullable;

// SqliteViewerActivity saved-instance-state restore. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerStateOps {

    private SqliteViewerStateOps() {
    }

    static void restoreState(SqliteViewerActivity host, @Nullable Bundle state) {
        if (state == null) return;
        host.restoreTableName = state.getString(host.STATE_TABLE);
        host.restorePage = state.getInt(host.STATE_PAGE, 0);
        host.restoreFilter = state.getString(host.STATE_FILTER, "");
        host.restoreSortColumn = state.getString(host.STATE_SORT_COLUMN);
        host.restoreSortAsc = state.getBoolean(host.STATE_SORT_ASC, true);
        host.restoreTab = state.getInt(host.STATE_TAB, 0);
        host.pendingScrollX = state.getInt(host.STATE_HSCROLL, 0);
        host.pendingScrollY = state.getInt(host.STATE_VSCROLL, 0);
        host.pendingScrollRestore = host.pendingScrollX != 0 || host.pendingScrollY != 0;
        host.originalFingerprint = state.getString(host.STATE_FINGERPRINT);
    }
}
