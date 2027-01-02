package io.github.abdu.ui.database;

import android.app.Activity;
import android.text.TextUtils;

import androidx.activity.result.ActivityResult;

// SqliteViewerActivity schema and console result handlers. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerResultOps {

    private SqliteViewerResultOps() {
    }

    static void onSchemaResult(final SqliteViewerActivity host, ActivityResult result) {
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
        String name = result.getData().getStringExtra(SqliteSchemaActivity.EXTRA_OPEN_OBJECT);
        if (TextUtils.isEmpty(name)) return;
        SqliteViewerLaunch.openNamedTable(host, name);
    }

    static void onConsoleResult(final SqliteViewerActivity host, ActivityResult result) {
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) return;
        if (!result.getData().getBooleanExtra(SqliteQueryActivity.EXTRA_CHANGED, false)) return;
        host.dirty = true;
        SqliteViewerBusyOps.updateSaveState(host);
        SqliteViewerLaunch.reloadTables(host);
    }
}
