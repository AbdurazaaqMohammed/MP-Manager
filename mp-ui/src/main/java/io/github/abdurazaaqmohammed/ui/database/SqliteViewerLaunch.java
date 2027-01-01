package io.github.abdurazaaqmohammed.ui.database;

import android.content.Intent;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;

import java.util.List;

/** Schema console launch flows for {@link SqliteViewerActivity}. */
final class SqliteViewerLaunch {

    private SqliteViewerLaunch() {
    }

    static void showSchema(final SqliteViewerActivity host) {
        if (host.busy || host.workingFile == null) return;
        Intent intent = new Intent(host, SqliteSchemaActivity.class)
                .putExtra(SqliteSchemaActivity.EXTRA_DB_PATH, host.workingFile.getAbsolutePath())
                .putExtra(SqliteSchemaActivity.EXTRA_DISPLAY_NAME, SqliteViewerUiBuilder.safeName(host))
                .putExtra(SqliteSchemaActivity.EXTRA_PASSPHRASE, host.passphrase);
        host.schemaLauncher.launch(intent);
    }

    static void openNamedTable(final SqliteViewerActivity host, String name) {
        SqliteEditor active = host.editor;
        if (active == null || host.busy) return;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            TableInfo selected = null;
            String failure = null;
            try {
                selected = active.loadTable(name);
            } catch (Exception e) {
                failure = Exceptions.briefMessage(e);
            }
            final TableInfo loaded = selected;
            final String error = failure;
            AppExecutors.runOnUiIfAlive(host, () -> {
                host.setBusy(false);
                if (loaded == null) {
                    host.feedback( host.getString(R.string.sqlite_query_error,
                            error == null ? name : error));
                    return;
                }
                SqliteViewerCellOps.selectTable(host, loaded);
            });
        });
    }

    static void openConsole(final SqliteViewerActivity host) {
        if (host.busy || host.workingFile == null) return;
        Intent intent = new Intent(host, SqliteQueryActivity.class)
                .putExtra(SqliteQueryActivity.EXTRA_DB_PATH, host.workingFile.getAbsolutePath())
                .putExtra(SqliteQueryActivity.EXTRA_DISPLAY_NAME, SqliteViewerUiBuilder.safeName(host))
                .putExtra(SqliteQueryActivity.EXTRA_PASSPHRASE, host.passphrase)
                .putExtra(SqliteQueryActivity.EXTRA_ORIGINAL_PATH, host.originalPath);
        host.consoleLauncher.launch(intent);
    }

    static void reloadTables(final SqliteViewerActivity host) {
        SqliteEditor active = host.editor;
        if (active == null) return;
        final String current = host.table == null ? null : host.table.name;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                List<TableInfo> loaded = active.loadTables();
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.tables = loaded;
                    host.tableCount = loaded.size();
                    host.setBusy(false);
                    if (host.tables.isEmpty()) {
                        SqliteViewerPageOps.onDatabaseReady(host, loaded, host.readOnly, false);
                        return;
                    }
                    TableInfo replacement = host.tables.get(0);
                    if (current != null) {
                        for (TableInfo candidate : host.tables) {
                            if (candidate.name.equals(current)) {
                                replacement = candidate;
                                break;
                            }
                        }
                    }
                    host.pageIndex = 0;
                    host.table = replacement;
                    SqliteViewerPageOps.updateTableButton(host);
                    SqliteViewerPageOps.loadPage(host);
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    host.setBusy(false);
                    host.feedback( host.getString(R.string.sqlite_query_error, message));
                });
            }
        });
    }
}
