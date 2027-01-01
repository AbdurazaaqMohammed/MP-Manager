package io.github.abdurazaaqmohammed.ui.database;

import androidx.annotation.Nullable;
import android.text.TextUtils;
import com.google.android.material.tabs.TabLayout;
import android.view.View;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor;
import io.github.abdurazaaqmohammed.util.misc.AppExecutors;
import io.github.abdurazaaqmohammed.util.Exceptions;
import io.github.abdurazaaqmohammed.feature.sqlite.SqliteEditor.TableInfo;

import java.util.List;

/** Table selection helpers for {@link SqliteViewerActivity}. */
final class SqliteViewerPageOps {

    private SqliteViewerPageOps() {
    }

    @Nullable
    static String pickInitialTable(SqliteEditor opened, List<TableInfo> loaded) {
        if (loaded.isEmpty()) return null;
        for (TableInfo candidate : loaded) {
            if ("android_metadata".equals(candidate.name)) continue;
            if (candidate.editable && candidate.rowIdAlias != null
                    && !candidate.primaryKeyColumns.isEmpty() && opened.hasAnyRow(candidate)) {
                return candidate.name;
            }
        }
        for (TableInfo candidate : loaded) {
            if ("android_metadata".equals(candidate.name)) continue;
            if (opened.hasAnyRow(candidate)) return candidate.name;
        }
        return null;
    }

    static TableInfo defaultTable(final SqliteViewerActivity host) {
        TableInfo fallback = null;
        TableInfo rowIdTable = null;
        for (TableInfo candidate : host.tables) {
            if ("android_metadata".equals(candidate.name)) continue;
            if (fallback == null) fallback = candidate;
            if (!candidate.editable || candidate.rowIdAlias == null) continue;
            // Prefer a table with an explicit key: usually the main object,
            // and it supports every row action.
            if (!candidate.primaryKeyColumns.isEmpty()) return candidate;
            if (rowIdTable == null) rowIdTable = candidate;
        }
        if (rowIdTable != null) return rowIdTable;
        return fallback != null ? fallback : host.tables.get(0);
    }

    static void updateTableButton(final SqliteViewerActivity host) {
        if (host.table == null) return;
        String suffix = host.table.view
                ? host.getString(R.string.sqlite_view_suffix)
                : (host.table.editable ? "" : host.getString(R.string.sqlite_read_only_suffix));
        host.tableButton.setText(host.table.name + suffix);
    }
    static void onDatabaseReady(SqliteViewerActivity host, List<TableInfo> loaded, boolean ro, boolean restored) {
        onDatabaseReady(host, loaded, ro, restored, null);
    }

    static void onDatabaseReady(SqliteViewerActivity host, List<TableInfo> loaded, boolean ro, boolean restored,
                                 @Nullable String preferredTable) {
        host.tables = loaded;
        host.tableCount = loaded.size();
        host.readOnly = ro;
        host.readonlyView.setVisibility(ro ? View.VISIBLE : View.GONE);
        host.setBusy(false);

        if (host.tables.isEmpty()) {
            host.tableButton.setText(R.string.sqlite_choose_table);
            host.tableButton.setEnabled(false);
            host.addButton.setEnabled(false);
            host.emptyView.setText(R.string.sqlite_no_tables);
            host.emptyView.setVisibility(View.VISIBLE);
            host.dataScroll.setVisibility(View.GONE);
            host.infoView.setText("");
            host.pageView.setText(host.getString(R.string.sqlite_page_info, 0, 0));
            host.updateSaveState();
            return;
        }
        host.tableButton.setEnabled(true);

        host.table = null;
        if (restored && !TextUtils.isEmpty(host.restoreTableName)) {
            for (TableInfo candidate : host.tables) {
                if (candidate.name.equals(host.restoreTableName)) {
                    host.table = candidate;
                    break;
                }
            }
            host.filter = host.restoreFilter;
            host.sortColumn = host.restoreSortColumn;
            host.sortAsc = host.restoreSortAsc;
            host.pageIndex = host.restorePage;
        }
        if (host.table == null && !TextUtils.isEmpty(preferredTable)) {
            for (TableInfo candidate : host.tables) {
                if (candidate.name.equals(preferredTable)) {
                    host.table = candidate;
                    break;
                }
            }
        }
        if (host.table == null) {
            host.table = SqliteViewerPageOps.defaultTable(host);
            host.filter = "";
            host.sortColumn = null;
            host.sortAsc = true;
            host.pageIndex = 0;
        }
        if (host.searchInput != null && !host.filter.equals(host.searchInput.getText().toString())) {
            host.searchInput.setText(host.filter);
        }
        SqliteViewerPageOps.updateTableButton(host);
        host.updateSaveState();
        loadPage(host);
        if (restored && host.restoreTab > 0 && host.tabLayout != null && host.restoreTab < host.tabLayout.getTabCount()) {
            TabLayout.Tab tab = host.tabLayout.getTabAt(host.restoreTab);
            if (tab != null) tab.select();
        }
    }

    static void loadPage(SqliteViewerActivity host) {
        SqliteEditor active = host.editor;
        if (active == null || host.table == null) return;
        final long token = ++host.loadToken;
        final TableInfo target = host.table;
        final String search = host.filter;
        final String sort = host.sortColumn;
        final boolean asc = host.sortAsc;
        final int requested = host.pageIndex;
        final int size = host.pageSize;
        host.setBusy(true);
        AppExecutors.io().execute(() -> {
            try {
                SqliteEditor.Page loaded = active.loadPage(target, search, sort, asc, requested, size);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    if (token != host.loadToken || host.isFinishing()) return;
                    host.pageIndex = loaded.pageIndex;
                    SqliteViewerGrid.renderPage(host, loaded);
                });
            } catch (Exception e) {
                String message = Exceptions.briefMessage(e);
                AppExecutors.runOnUiIfAlive(host, () -> {
                    if (token != host.loadToken) return;
                    host.setBusy(false);
                    host.feedback( host.getString(R.string.sqlite_query_error, message));
                });
            }
        });
    }

}
