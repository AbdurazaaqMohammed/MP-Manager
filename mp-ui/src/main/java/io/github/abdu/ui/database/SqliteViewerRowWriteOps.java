package io.github.abdu.ui.database;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdu.feature.sqlite.SqliteEditor;
import io.github.abdu.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdu.util.Exceptions;
import io.github.abdu.util.misc.AppExecutors;

// SqliteViewerActivity verbatim row duplicate and delete writes. Bodies move verbatim from SqliteViewerActivity.
public final class SqliteViewerRowWriteOps {

    private SqliteViewerRowWriteOps() {
    }

    static void duplicateRow(final SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference) {
        SqliteEditor active = host.editor;
        if (active == null || host.table == null || reference.key == null) return;
        final TableInfo target = host.table;
        SqliteViewerBusyOps.setBusy(host, true);
        AppExecutors.io().execute(() -> {
            try {
                active.duplicateRow(target, reference.key);
                host.dirty = true;
                AppExecutors.runOnUiIfAlive(host, () -> {
                    SqliteViewerBusyOps.updateSaveState(host);
                    SqliteViewerFeedbackOps.feedback(host, R.string.sqlite_duplicated);
                    host.loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    SqliteViewerBusyOps.setBusy(host, false);
                    SqliteViewerFeedbackOps.feedback(host,
                            host.getString(R.string.sqlite_update_failed, message));
                });
            }
        });
    }

    static void deleteRow(final SqliteViewerActivity host, SqliteViewerActivity.RowKeyRef reference) {
        SqliteEditor active = host.editor;
        if (active == null || host.table == null || reference.key == null) return;
        final TableInfo target = host.table;
        SqliteViewerBusyOps.setBusy(host, true);
        AppExecutors.io().execute(() -> {
            try {
                active.deleteRow(target, reference.key);
                host.dirty = true;
                AppExecutors.runOnUiIfAlive(host, () -> {
                    SqliteViewerBusyOps.updateSaveState(host);
                    SqliteViewerFeedbackOps.feedback(host, R.string.sqlite_deleted);
                    host.loadPage();
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    SqliteViewerBusyOps.setBusy(host, false);
                    SqliteViewerFeedbackOps.feedback(host,
                            host.getString(R.string.sqlite_update_failed, message));
                });
            }
        });
    }
}
